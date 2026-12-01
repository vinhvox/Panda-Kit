package com.panda.kit.permission.internal

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import com.panda.kit.core.PandaKit
import com.panda.kit.core.PandaKitError
import com.panda.kit.core.PandaKitLog
import com.panda.kit.core.PandaKitResult
import com.panda.kit.permission.PandaPermissionConfig
import com.panda.kit.permission.PandaPermissionType
import com.panda.kit.permission.PermissionResult
import com.panda.kit.permission.PermissionStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.lang.ref.WeakReference
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.cancellation.CancellationException

internal class PermissionSettingsRouter {
    private val scope: CoroutineScope by lazy {
        CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    }
    private val sessionLock: Any = Any()

    @Volatile
    private var activePollingJob: Job? = null

    @Volatile
    private var activeLifecycleRef: WeakReference<Lifecycle> = WeakReference(null)

    @Volatile
    private var activeObserver: LifecycleEventObserver? = null

    internal fun openSettings(
        context: Context,
        permission: PandaPermissionType,
        config: PandaPermissionConfig,
    ): PandaKitResult<Unit> {
        val candidateIntents = buildCandidateIntents(context = context, permission = permission)
        PandaKit.invokeBeforeExternalFlowSafely(config.onBeforeExternalFlow)

        var lastThrowable: Throwable? = null
        for (intent in candidateIntents) {
            if (context !is Activity) {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            try {
                context.startActivity(intent)
                return PandaKitResult.Success(Unit)
            } catch (throwable: Throwable) {
                if (throwable is CancellationException) throw throwable
                lastThrowable = throwable
            }
        }

        val error = PandaKitError(
            code = PandaKitError.Code.UNKNOWN,
            message = "Unable to open system settings for ${permission.id}.",
            cause = lastThrowable,
        )
        return PandaKitResult.Failure(error)
    }

    internal fun launchSettingsWithAutoReturn(
        activity: Activity,
        permission: PandaPermissionType,
        config: PandaPermissionConfig,
        store: PermissionStore,
        onResolved: (PermissionResult) -> Unit,
    ) {
        cancelAutoReturn()

        val openResult = openSettings(
            context = activity,
            permission = permission,
            config = config,
        )
        if (openResult is PandaKitResult.Failure) {
            val status = PermissionStatusChecker.checkStatus(
                context = activity,
                permission = permission,
                store = store,
            )
            onResolved(
                PermissionResult(
                    permission = permission,
                    status = status,
                    wasAutoReturnedFromSettings = false,
                ),
            )
            return
        }

        PermissionAnalyticsTracker.trackSettingsOpened(
            config = config,
            permission = permission,
        )

        val isDelivered = AtomicBoolean(false)
        val hasAutoReturned = AtomicBoolean(false)
        val startedAtMs = SystemClock.elapsedRealtime()
        val activityRef = WeakReference(activity)
        val lifecycle = (activity as? LifecycleOwner)?.lifecycle

        val deliverOnce: (Boolean) -> Unit = { autoReturned ->
            if (isDelivered.compareAndSet(false, true)) {
                cancelAutoReturn()
                val hostActivity = activityRef.get()
                val finalStatus = if (hostActivity != null && !hostActivity.isDestroyed) {
                    PermissionStatusChecker.checkStatus(
                        context = hostActivity,
                        permission = permission,
                        store = store,
                    )
                } else {
                    PermissionStatus.DENIED
                }
                onResolved(
                    PermissionResult(
                        permission = permission,
                        status = finalStatus,
                        wasAutoReturnedFromSettings = autoReturned,
                    ),
                )
            }
        }

        if (lifecycle != null) {
            val observer = object : LifecycleEventObserver {
                private var hasLeftForeground: Boolean = false

                override fun onStateChanged(source: LifecycleOwner, event: Lifecycle.Event) {
                    when (event) {
                        Lifecycle.Event.ON_PAUSE,
                        Lifecycle.Event.ON_STOP,
                        -> {
                            hasLeftForeground = true
                        }
                        Lifecycle.Event.ON_RESUME -> {
                            if (hasLeftForeground || hasAutoReturned.get()) {
                                deliverOnce(hasAutoReturned.get())
                            }
                        }
                        Lifecycle.Event.ON_DESTROY -> {
                            deliverOnce(hasAutoReturned.get())
                        }
                        else -> Unit
                    }
                }
            }
            synchronized(sessionLock) {
                activeLifecycleRef = WeakReference(lifecycle)
                activeObserver = observer
            }
            lifecycle.addObserver(observer)
        }

        if (config.isAutoReturnFromSettingsEnabled) {
            val pollIntervalMs = config.autoReturnPollIntervalMillis
            val maxDurationMs = config.autoReturnMaxDurationMillis
            val pollingJob = scope.launch {
                while (isActive) {
                    delay(pollIntervalMs)
                    val hostActivity = activityRef.get()
                    if (hostActivity == null || hostActivity.isFinishing || hostActivity.isDestroyed) {
                        deliverOnce(false)
                        break
                    }
                    val currentStatus = PermissionStatusChecker.checkStatus(
                        context = hostActivity,
                        permission = permission,
                        store = store,
                    )
                    if (currentStatus.isGrantedOrPartial) {
                        if (hasAutoReturned.compareAndSet(false, true)) {
                            val elapsed = SystemClock.elapsedRealtime() - startedAtMs
                            PermissionAnalyticsTracker.trackAutoReturned(
                                config = config,
                                permission = permission,
                                elapsedMillis = elapsed,
                            )
                            bringHostActivityToFront(hostActivity)
                        }
                        deliverOnce(true)
                        break
                    }
                    if (SystemClock.elapsedRealtime() - startedAtMs >= maxDurationMs) {
                        break
                    }
                }
            }
            synchronized(sessionLock) {
                activePollingJob = pollingJob
            }
        }
    }

    internal fun cancelAutoReturn() {
        val jobToCancel: Job?
        val lifecycle: Lifecycle?
        val observer: LifecycleEventObserver?
        synchronized(sessionLock) {
            jobToCancel = activePollingJob
            activePollingJob = null
            lifecycle = activeLifecycleRef.get()
            activeLifecycleRef = WeakReference(null)
            observer = activeObserver
            activeObserver = null
        }
        jobToCancel?.cancel()
        if (lifecycle != null && observer != null) {
            try {
                lifecycle.removeObserver(observer)
            } catch (throwable: Throwable) {
                if (throwable is CancellationException) throw throwable
            }
        }
    }

    private fun bringHostActivityToFront(activity: Activity) {
        try {
            val returnIntent = Intent(activity, activity::class.java).apply {
                addFlags(
                    Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP,
                )
            }
            activity.startActivity(returnIntent)
        } catch (throwable: Throwable) {
            if (throwable is CancellationException) throw throwable
            PandaKitLog.warn(
                tag = LOG_TAG,
                message = "Failed to bring host Activity to front after settings grant.",
                throwable = throwable,
            )
        }
    }

    private fun buildCandidateIntents(
        context: Context,
        permission: PandaPermissionType,
    ): List<Intent> {
        val packageName = context.packageName
        val packageUri = Uri.fromParts(SCHEME_PACKAGE, packageName, null)
        val candidates = ArrayList<Intent>(3)

        when (permission) {
            PandaPermissionType.AllFilesAccess -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    candidates += Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, packageUri)
                    candidates += Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)
                }
            }
            PandaPermissionType.UsageStats -> {
                candidates += Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS, packageUri)
                candidates += Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)
            }
            PandaPermissionType.SystemOverlay -> {
                candidates += Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, packageUri)
            }
            PandaPermissionType.WriteSystemSettings -> {
                candidates += Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, packageUri)
            }
            PandaPermissionType.InstallUnknownApps -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    candidates += Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, packageUri)
                }
            }
            PandaPermissionType.ExactAlarm -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    candidates += Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, packageUri)
                }
            }
            PandaPermissionType.FullScreenIntent -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    candidates += Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, packageUri)
                }
            }
            PandaPermissionType.NotificationListener -> {
                candidates += Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
            }
            PandaPermissionType.IgnoreBatteryOptimizations -> {
                candidates += Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, packageUri)
                candidates += Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
            }
            PandaPermissionType.Notifications -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    candidates += Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                        putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
                    }
                }
            }
            else -> Unit
        }

        candidates += Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, packageUri)
        candidates += Intent(Settings.ACTION_SETTINGS)
        return candidates
    }

    private companion object {
        private const val SCHEME_PACKAGE: String = "package"
        private const val LOG_TAG: String = "PermissionSettingsRouter"
    }
}
