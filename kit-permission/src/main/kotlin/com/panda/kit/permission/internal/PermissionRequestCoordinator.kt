package com.panda.kit.permission.internal

import android.app.Activity
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.app.ActivityCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import com.panda.kit.core.PandaKitError
import com.panda.kit.core.PandaKitLog
import com.panda.kit.permission.DisclosurePolicy
import com.panda.kit.permission.MultiPermissionResult
import com.panda.kit.permission.PandaPermissionConfig
import com.panda.kit.permission.PandaPermissionType
import com.panda.kit.permission.PermissionDialogContent
import com.panda.kit.permission.PermissionDialogStep
import com.panda.kit.permission.PermissionEvent
import com.panda.kit.permission.PermissionResult
import com.panda.kit.permission.PermissionStatus
import com.panda.kit.permission.ui.PandaPermissionDialogController
import kotlinx.coroutines.suspendCancellableCoroutine
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.cancellation.CancellationException
import kotlin.coroutines.resume

internal class PermissionRequestCoordinator(
    private val store: PermissionStore,
    private val dialogController: PandaPermissionDialogController,
    private val settingsRouter: PermissionSettingsRouter,
) {
    private val requestSequence: AtomicInteger = AtomicInteger(0)
    private val activeLauncherLock: Any = Any()

    @Volatile
    private var activeCleanupAction: (() -> Unit)? = null

    internal fun request(
        activity: Activity,
        permission: PandaPermissionType,
        disclosurePolicy: DisclosurePolicy?,
        contentOverride: PermissionDialogContent?,
        onResult: (PermissionResult) -> Unit,
    ) {
        store.init(activity)
        val config = store.readConfig()

        val mainLooper = Looper.getMainLooper()
        if (mainLooper != null && Looper.myLooper() != mainLooper) {
            val error = PandaKitError(
                code = PandaKitError.Code.INVALID_ARGUMENT,
                message = "PandaPermission.request must be called on the main thread.",
            )
            PermissionAnalyticsTracker.trackError(config = config, error = error)
            PermissionAnalyticsTracker.emitListenerEventSafely(
                config = config,
                event = PermissionEvent.Error(error),
            )
            val fallbackStatus = PermissionStatusChecker.checkStatus(
                context = activity,
                permission = permission,
                store = store,
            )
            onResult(PermissionResult(permission = permission, status = fallbackStatus))
            return
        }

        if (activity.isFinishing || activity.isDestroyed) {
            val currentStatus = PermissionStatusChecker.checkStatus(
                context = activity,
                permission = permission,
                store = store,
            )
            onResult(PermissionResult(permission = permission, status = currentStatus))
            return
        }

        val currentStatus = PermissionStatusChecker.checkStatus(
            context = activity,
            permission = permission,
            store = store,
        )
        if (currentStatus.isGrantedOrPartial) {
            val grantedResult = PermissionResult(permission = permission, status = currentStatus)
            PermissionAnalyticsTracker.trackResultResolved(config = config, result = grantedResult)
            onResult(grantedResult)
            return
        }

        val effectivePolicy = disclosurePolicy ?: config.defaultDisclosurePolicy
        val isSettingsFlow = currentStatus == PermissionStatus.PERMANENTLY_DENIED ||
            PermissionStatusChecker.isSpecialSettingsFlow(permission)

        val shouldShowDisclosure = when (effectivePolicy) {
            DisclosurePolicy.ALWAYS -> true
            DisclosurePolicy.NEVER -> false
            DisclosurePolicy.AUTO -> isSettingsFlow || shouldShowAnyRationale(activity, permission)
        }

        val deliverFinalResult: (PermissionResult) -> Unit = { result ->
            PermissionAnalyticsTracker.trackResultResolved(config = config, result = result)
            onResult(result)
        }

        if (shouldShowDisclosure) {
            val step = if (currentStatus == PermissionStatus.PERMANENTLY_DENIED ||
                PermissionStatusChecker.isSpecialSettingsFlow(permission)
            ) {
                PermissionDialogStep.SETTINGS_RATIONALE
            } else {
                PermissionDialogStep.PROMINENT_DISCLOSURE
            }

            dialogController.show(
                activity = activity,
                config = config,
                permission = permission,
                step = step,
                contentOverride = contentOverride,
                dialogRenderer = store.readDialogRenderer(),
                onConfirmed = {
                    proceedToSystemFlow(
                        activity = activity,
                        permission = permission,
                        config = config,
                        isSettingsFlow = isSettingsFlow,
                        onResolved = deliverFinalResult,
                    )
                },
                onCancelled = {
                    val latestStatus = PermissionStatusChecker.checkStatus(
                        context = activity,
                        permission = permission,
                        store = store,
                    )
                    deliverFinalResult(
                        PermissionResult(
                            permission = permission,
                            status = latestStatus,
                        ),
                    )
                },
            )
        } else {
            proceedToSystemFlow(
                activity = activity,
                permission = permission,
                config = config,
                isSettingsFlow = isSettingsFlow,
                onResolved = deliverFinalResult,
            )
        }
    }

    internal suspend fun requestSuspend(
        activity: Activity,
        permission: PandaPermissionType,
        disclosurePolicy: DisclosurePolicy?,
        contentOverride: PermissionDialogContent?,
    ): PermissionResult = suspendCancellableCoroutine { continuation ->
        val resumed = AtomicBoolean(false)
        continuation.invokeOnCancellation {
            cancelActiveFlows()
        }
        request(
            activity = activity,
            permission = permission,
            disclosurePolicy = disclosurePolicy,
            contentOverride = contentOverride,
        ) { result ->
            if (resumed.compareAndSet(false, true) && continuation.isActive) {
                continuation.resume(result)
            }
        }
    }

    internal fun requestMultiple(
        activity: Activity,
        permissions: List<PandaPermissionType>,
        disclosurePolicy: DisclosurePolicy?,
        contentOverride: PermissionDialogContent?,
        onResult: (MultiPermissionResult) -> Unit,
    ) {
        if (permissions.isEmpty()) {
            onResult(MultiPermissionResult(results = emptyMap()))
            return
        }
        val collected = LinkedHashMap<PandaPermissionType, PermissionResult>(permissions.size)
        requestNextSequential(
            activity = activity,
            permissions = permissions,
            index = 0,
            disclosurePolicy = disclosurePolicy,
            contentOverride = contentOverride,
            collected = collected,
            onAllCompleted = {
                val multiResult = MultiPermissionResult(results = collected)
                PermissionAnalyticsTracker.trackBatchResolved(
                    config = store.readConfig(),
                    totalCount = collected.size,
                    grantedCount = collected.values.count { it.isGranted },
                    allGranted = multiResult.areAllGranted,
                )
                onResult(multiResult)
            },
        )
    }

    internal fun cancelActiveFlows() {
        val cleanup = synchronized(activeLauncherLock) {
            activeCleanupAction.also { activeCleanupAction = null }
        }
        cleanup?.invoke()
    }

    private fun requestNextSequential(
        activity: Activity,
        permissions: List<PandaPermissionType>,
        index: Int,
        disclosurePolicy: DisclosurePolicy?,
        contentOverride: PermissionDialogContent?,
        collected: MutableMap<PandaPermissionType, PermissionResult>,
        onAllCompleted: () -> Unit,
    ) {
        if (index >= permissions.size) {
            onAllCompleted()
            return
        }
        val currentPermission = permissions[index]
        request(
            activity = activity,
            permission = currentPermission,
            disclosurePolicy = disclosurePolicy,
            contentOverride = contentOverride,
        ) { result ->
            collected[currentPermission] = result
            if (activity.isFinishing || activity.isDestroyed) {
                onAllCompleted()
            } else {
                requestNextSequential(
                    activity = activity,
                    permissions = permissions,
                    index = index + 1,
                    disclosurePolicy = disclosurePolicy,
                    contentOverride = contentOverride,
                    collected = collected,
                    onAllCompleted = onAllCompleted,
                )
            }
        }
    }

    private fun proceedToSystemFlow(
        activity: Activity,
        permission: PandaPermissionType,
        config: PandaPermissionConfig,
        isSettingsFlow: Boolean,
        onResolved: (PermissionResult) -> Unit,
    ) {
        if (isSettingsFlow) {
            PermissionAnalyticsTracker.trackPromptLaunched(
                config = config,
                permission = permission,
                launchType = PermissionAnalyticsTracker.LAUNCH_TYPE_SYSTEM_SETTINGS,
            )
            settingsRouter.launchSettingsWithAutoReturn(
                activity = activity,
                permission = permission,
                config = config,
                store = store,
                onResolved = onResolved,
            )
            return
        }

        val runtimePermissions = PermissionStatusChecker.runtimePermissionsFor(permission)
        if (runtimePermissions.isEmpty()) {
            val status = PermissionStatusChecker.checkStatus(
                context = activity,
                permission = permission,
                store = store,
            )
            onResolved(PermissionResult(permission = permission, status = status))
            return
        }

        val componentActivity = activity as? ComponentActivity
        if (componentActivity == null) {
            val error = PandaKitError(
                code = PandaKitError.Code.INVALID_ARGUMENT,
                message = "Runtime permission requests require a ComponentActivity.",
            )
            PermissionAnalyticsTracker.trackError(config = config, error = error)
            PermissionAnalyticsTracker.emitListenerEventSafely(
                config = config,
                event = PermissionEvent.Error(error),
            )
            val status = PermissionStatusChecker.checkStatus(
                context = activity,
                permission = permission,
                store = store,
            )
            onResolved(PermissionResult(permission = permission, status = status))
            return
        }

        launchRuntimePermissions(
            activity = componentActivity,
            config = config,
            permission = permission,
            runtimePermissions = runtimePermissions,
            onResolved = onResolved,
        )
    }

    private fun launchRuntimePermissions(
        activity: ComponentActivity,
        config: PandaPermissionConfig,
        permission: PandaPermissionType,
        runtimePermissions: List<String>,
        onResolved: (PermissionResult) -> Unit,
    ) {
        cancelActiveFlows()
        store.markRequested(context = activity, permissionId = permission.id)

        val uniqueKey = "pandakit_perm_${requestSequence.incrementAndGet()}_${permission.id}"
        val isCompleted = AtomicBoolean(false)
        var launcher: ActivityResultLauncher<Array<String>>? = null
        var destroyObserver: LifecycleEventObserver? = null

        val cleanup: () -> Unit = {
            val currentLauncher = launcher
            launcher = null
            if (currentLauncher != null) {
                try {
                    currentLauncher.unregister()
                } catch (throwable: Throwable) {
                    if (throwable is CancellationException) throw throwable
                }
            }
            val currentObserver = destroyObserver
            destroyObserver = null
            if (currentObserver != null) {
                try {
                    activity.lifecycle.removeObserver(currentObserver)
                } catch (throwable: Throwable) {
                    if (throwable is CancellationException) throw throwable
                }
            }
        }

        synchronized(activeLauncherLock) {
            activeCleanupAction = cleanup
        }

        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_DESTROY) {
                cleanup()
                if (isCompleted.compareAndSet(false, true)) {
                    onResolved(
                        PermissionResult(
                            permission = permission,
                            status = PermissionStatus.DENIED,
                        ),
                    )
                }
            }
        }
        destroyObserver = observer
        activity.lifecycle.addObserver(observer)

        val registeredLauncher = activity.activityResultRegistry.register(
            uniqueKey,
            ActivityResultContracts.RequestMultiplePermissions(),
        ) {
            cleanup()
            if (isCompleted.compareAndSet(false, true)) {
                val resolvedStatus = PermissionStatusChecker.checkStatus(
                    context = activity,
                    permission = permission,
                    store = store,
                )
                onResolved(
                    PermissionResult(
                        permission = permission,
                        status = resolvedStatus,
                    ),
                )
            }
        }
        launcher = registeredLauncher

        try {
            registeredLauncher.launch(runtimePermissions.toTypedArray())
            PermissionAnalyticsTracker.trackPromptLaunched(
                config = config,
                permission = permission,
                launchType = PermissionAnalyticsTracker.LAUNCH_TYPE_RUNTIME_DIALOG,
            )
        } catch (throwable: Throwable) {
            if (throwable is CancellationException) throw throwable
            cleanup()
            PandaKitLog.warn(
                tag = LOG_TAG,
                message = "Failed to launch runtime permission prompt for ${permission.id}.",
                throwable = throwable,
            )
            val error = PandaKitError(
                code = PandaKitError.Code.UNKNOWN,
                message = "Failed to launch runtime permission prompt for ${permission.id}.",
                cause = throwable,
            )
            PermissionAnalyticsTracker.trackError(config = config, error = error)
            PermissionAnalyticsTracker.emitListenerEventSafely(
                config = config,
                event = PermissionEvent.Error(error),
            )
            if (isCompleted.compareAndSet(false, true)) {
                val status = PermissionStatusChecker.checkStatus(
                    context = activity,
                    permission = permission,
                    store = store,
                )
                onResolved(PermissionResult(permission = permission, status = status))
            }
        }
    }

    private fun shouldShowAnyRationale(
        activity: Activity,
        permission: PandaPermissionType,
    ): Boolean {
        val runtimePermissions = PermissionStatusChecker.runtimePermissionsFor(permission)
        return runtimePermissions.any { perm ->
            try {
                ActivityCompat.shouldShowRequestPermissionRationale(activity, perm)
            } catch (throwable: Throwable) {
                if (throwable is CancellationException) throw throwable
                false
            }
        }
    }

    private companion object {
        private const val LOG_TAG: String = "PermissionRequestCoordinator"
    }
}
