package com.panda.kit.update.internal

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.google.android.play.core.appupdate.AppUpdateInfo
import com.google.android.play.core.appupdate.AppUpdateManager
import com.google.android.play.core.appupdate.AppUpdateManagerFactory
import com.google.android.play.core.appupdate.AppUpdateOptions
import com.google.android.play.core.install.InstallStateUpdatedListener
import com.google.android.play.core.install.model.AppUpdateType
import com.google.android.play.core.install.model.InstallStatus
import com.google.android.play.core.install.model.UpdateAvailability
import com.panda.kit.core.PandaKit
import com.panda.kit.core.PandaKitError
import com.panda.kit.core.PandaKitLog
import com.panda.kit.core.PandaKitResult
import com.panda.kit.core.safePandaCatching
import com.panda.kit.update.PandaUpdateConfig
import com.panda.kit.update.UpdatePolicy
import com.panda.kit.update.UpdatePriorityMode
import com.panda.kit.update.UpdateStoreFlowType
import java.lang.ref.WeakReference
import kotlin.coroutines.cancellation.CancellationException

internal class PlayStoreUpdateLauncher {
    private val listenerLock: Any = Any()
    private var activeInstallManager: AppUpdateManager? = null
    private var activeInstallListener: InstallStateUpdatedListener? = null

    internal fun openStoreDestination(
        context: Context,
        config: PandaUpdateConfig,
        policy: UpdatePolicy,
    ): PandaKitResult<Unit> {
        invokeBeforeExternalHookSafely(config.onBeforeExternalFlow)

        val resolvedCustomStoreUrl = policy.customStoreUrl.trim().ifBlank {
            config.customStoreUrl.trim()
        }
        val resolvedPackageName = policy.customPackageName.trim()
            .ifBlank { config.customPackageNameForStore.trim() }
            .ifBlank { context.packageName.orEmpty().trim() }

        if (resolvedCustomStoreUrl.isNotBlank()) {
            val customIntentResult = try {
                val customIntent = buildViewIntent(context = context, uriString = resolvedCustomStoreUrl)
                context.startActivity(customIntent)
                PandaKitResult.Success(Unit)
            } catch (customThrowable: Throwable) {
                if (customThrowable is CancellationException) throw customThrowable
                PandaKitLog.warn(
                    tag = LOG_TAG,
                    message = "Custom store URL intent failed; falling back to Play Store listing.",
                    throwable = customThrowable,
                )
                null
            }
            if (customIntentResult != null) {
                return customIntentResult
            }
        }

        if (resolvedPackageName.isBlank()) {
            return PandaKitResult.Failure(
                PandaKitError(
                    code = PandaKitError.Code.INVALID_ARGUMENT,
                    message = "Cannot open Play Store listing because target package name is blank.",
                ),
            )
        }

        return openPlayStoreListingInternal(
            context = context,
            resolvedPackageName = resolvedPackageName,
        )
    }

    internal fun queryStoreSnapshot(
        context: Context,
        onResult: (StoreSnapshot?) -> Unit,
    ) {
        val applicationContext = context.applicationContext ?: context
        try {
            AppUpdateManagerFactory.create(applicationContext)
                .appUpdateInfo
                .addOnCompleteListener { infoTask ->
                    onResult(
                        if (infoTask.isSuccessful) infoTask.result?.toStoreSnapshot() else null,
                    )
                }
        } catch (throwable: Throwable) {
            if (throwable is CancellationException) throw throwable
            PandaKitLog.warn(
                tag = LOG_TAG,
                message = "Unable to verify update availability with Google Play.",
                throwable = throwable,
            )
            onResult(null)
        }
    }

    private fun AppUpdateInfo.toStoreSnapshot(): StoreSnapshot = StoreSnapshot(
        updateAvailability = updateAvailability(),
        availableVersionCode = availableVersionCode().toLong(),
        installStatus = installStatus(),
    )

    internal fun launchPlayInAppUpdate(
        activity: Activity,
        priorityMode: UpdatePriorityMode,
        config: PandaUpdateConfig,
        policy: UpdatePolicy,
        onFallbackRequired: () -> Unit,
        onFlexibleDownloaded: () -> Unit,
        onStoreFlowFinished: (UpdateStoreFlowType, Boolean) -> Unit,
    ) {
        if (activity.isFinishing || activity.isDestroyed) {
            onFallbackRequired()
            return
        }

        val applicationContext = activity.applicationContext ?: activity
        val activityRef = WeakReference(activity)
        val appUpdateType = if (priorityMode == UpdatePriorityMode.FORCE) {
            AppUpdateType.IMMEDIATE
        } else {
            AppUpdateType.FLEXIBLE
        }
        val storeFlowType = if (priorityMode == UpdatePriorityMode.FORCE) {
            UpdateStoreFlowType.PLAY_IN_APP_IMMEDIATE
        } else {
            UpdateStoreFlowType.PLAY_IN_APP_FLEXIBLE
        }

        try {
            val appUpdateManager = AppUpdateManagerFactory.create(applicationContext)
            appUpdateManager.appUpdateInfo.addOnCompleteListener { infoTask ->
                try {
                    val currentActivity = activityRef.get()
                    val appUpdateInfo = if (infoTask.isSuccessful) infoTask.result else null

                    if (appUpdateInfo != null &&
                        priorityMode == UpdatePriorityMode.FLEXIBLE &&
                        appUpdateInfo.installStatus() == InstallStatus.DOWNLOADED
                    ) {
                        onFlexibleDownloaded()
                        if (config.shouldAutoCompleteFlexibleUpdate) {
                            completeUpdateSafely(appUpdateManager)
                        }
                        onStoreFlowFinished(storeFlowType, true)
                        return@addOnCompleteListener
                    }

                    val availability = appUpdateInfo?.updateAvailability()
                    val isUpdateAvailable = availability == UpdateAvailability.UPDATE_AVAILABLE ||
                        (priorityMode == UpdatePriorityMode.FORCE &&
                            availability == UpdateAvailability.DEVELOPER_TRIGGERED_UPDATE_IN_PROGRESS)
                    val isTypeAllowed = appUpdateInfo?.isUpdateTypeAllowed(appUpdateType) == true

                    if (appUpdateInfo != null &&
                        currentActivity != null &&
                        !currentActivity.isFinishing &&
                        !currentActivity.isDestroyed &&
                        isUpdateAvailable &&
                        isTypeAllowed
                    ) {
                        invokeBeforeExternalHookSafely(config.onBeforeExternalFlow)

                        if (priorityMode == UpdatePriorityMode.FLEXIBLE) {
                            registerSingleFlexibleInstallListener(
                                appUpdateManager = appUpdateManager,
                                shouldAutoComplete = config.shouldAutoCompleteFlexibleUpdate,
                                onFlexibleDownloaded = onFlexibleDownloaded,
                            )
                        }

                        val updateOptions = AppUpdateOptions.newBuilder(appUpdateType).build()
                        val didStartFlow = appUpdateManager.startUpdateFlowForResult(
                            appUpdateInfo,
                            currentActivity,
                            updateOptions,
                            REQUEST_CODE_IN_APP_UPDATE,
                        )
                        if (didStartFlow) {
                            onStoreFlowFinished(storeFlowType, true)
                        } else {
                            if (priorityMode == UpdatePriorityMode.FLEXIBLE) {
                                clearActiveInstallListener()
                            }
                            PandaKitLog.info(
                                tag = LOG_TAG,
                                message = "Play In-App Update flow returned false; invoking fallback.",
                            )
                            onFallbackRequired()
                        }
                    } else {
                        PandaKitLog.info(
                            tag = LOG_TAG,
                            message = "Play In-App Update unavailable; falling back to custom dialog.",
                        )
                        onFallbackRequired()
                    }
                } catch (throwable: Throwable) {
                    if (throwable is CancellationException) throw throwable
                    PandaKitLog.warn(
                        tag = LOG_TAG,
                        message = "Play In-App Update callback threw an exception; invoking fallback.",
                        throwable = throwable,
                    )
                    onFallbackRequired()
                }
            }
        } catch (throwable: Throwable) {
            if (throwable is CancellationException) throw throwable
            PandaKitLog.warn(
                tag = LOG_TAG,
                message = "Unable to start Play In-App Update check; invoking fallback.",
                throwable = throwable,
            )
            onFallbackRequired()
        }
    }

    internal fun resumePendingUpdateIfNeeded(
        activity: Activity,
        config: PandaUpdateConfig,
        onFlexibleDownloaded: () -> Unit,
        onStoreFlowFinished: (UpdateStoreFlowType, Boolean) -> Unit,
        onNoImmediateUpdateResumed: (StoreSnapshot?) -> Unit = {},
    ): PandaKitResult<Boolean> {
        if (activity.isFinishing || activity.isDestroyed) {
            return PandaKitResult.Success(false)
        }

        val applicationContext = activity.applicationContext ?: activity
        val activityRef = WeakReference(activity)

        return try {
            val appUpdateManager = AppUpdateManagerFactory.create(applicationContext)
            appUpdateManager.appUpdateInfo.addOnCompleteListener { infoTask ->
                try {
                    val appUpdateInfo = if (infoTask.isSuccessful) infoTask.result else null
                    if (appUpdateInfo != null && appUpdateInfo.installStatus() == InstallStatus.DOWNLOADED) {
                        onFlexibleDownloaded()
                        if (config.shouldAutoCompleteFlexibleUpdate) {
                            completeUpdateSafely(appUpdateManager)
                        }
                    }

                    val currentActivity = activityRef.get()
                    var didResumeImmediate = false
                    if (appUpdateInfo != null &&
                        appUpdateInfo.updateAvailability() == UpdateAvailability.DEVELOPER_TRIGGERED_UPDATE_IN_PROGRESS &&
                        currentActivity != null &&
                        !currentActivity.isFinishing &&
                        !currentActivity.isDestroyed &&
                        appUpdateInfo.isUpdateTypeAllowed(AppUpdateType.IMMEDIATE)
                    ) {
                        invokeBeforeExternalHookSafely(config.onBeforeExternalFlow)
                        didResumeImmediate = appUpdateManager.startUpdateFlowForResult(
                            appUpdateInfo,
                            currentActivity,
                            AppUpdateOptions.newBuilder(AppUpdateType.IMMEDIATE).build(),
                            REQUEST_CODE_IN_APP_UPDATE,
                        )
                        onStoreFlowFinished(UpdateStoreFlowType.PLAY_IN_APP_IMMEDIATE, didResumeImmediate)
                    }

                    if (!didResumeImmediate) {
                        onNoImmediateUpdateResumed(appUpdateInfo?.toStoreSnapshot())
                    }
                } catch (throwable: Throwable) {
                    if (throwable is CancellationException) throw throwable
                    PandaKitLog.warn(
                        tag = LOG_TAG,
                        message = "Failed while resuming pending Google Play update.",
                        throwable = throwable,
                    )
                    onNoImmediateUpdateResumed(null)
                }
            }
            PandaKitResult.Success(true)
        } catch (throwable: Throwable) {
            if (throwable is CancellationException) throw throwable
            PandaKitLog.warn(
                tag = LOG_TAG,
                message = "Unable to query Google Play pending update info.",
                throwable = throwable,
            )
            onNoImmediateUpdateResumed(null)
            PandaKitResult.Failure(
                PandaKitError(
                    code = PandaKitError.Code.UNKNOWN,
                    message = throwable.message ?: throwable::class.java.simpleName,
                    cause = throwable,
                ),
            )
        }
    }

    internal fun completeFlexibleUpdate(context: Context): PandaKitResult<Unit> =
        safePandaCatching(defaultErrorCode = PandaKitError.Code.UNKNOWN) {
            val applicationContext = context.applicationContext ?: context
            clearActiveInstallListener()
            AppUpdateManagerFactory.create(applicationContext).completeUpdate()
            Unit
        }

    private fun registerSingleFlexibleInstallListener(
        appUpdateManager: AppUpdateManager,
        shouldAutoComplete: Boolean,
        onFlexibleDownloaded: () -> Unit,
    ) {
        synchronized(listenerLock) {
            clearActiveInstallListenerLocked()
            val installListener = InstallStateUpdatedListener { installState ->
                when (installState.installStatus()) {
                    InstallStatus.DOWNLOADED -> {
                        clearActiveInstallListener()
                        onFlexibleDownloaded()
                        if (shouldAutoComplete) {
                            completeUpdateSafely(appUpdateManager)
                        }
                    }
                    InstallStatus.INSTALLED,
                    InstallStatus.FAILED,
                    InstallStatus.CANCELED,
                    -> {
                        clearActiveInstallListener()
                    }
                    else -> Unit
                }
            }
            activeInstallManager = appUpdateManager
            activeInstallListener = installListener
            appUpdateManager.registerListener(installListener)
        }
    }

    private fun clearActiveInstallListener() {
        synchronized(listenerLock) {
            clearActiveInstallListenerLocked()
        }
    }

    private fun clearActiveInstallListenerLocked() {
        val manager = activeInstallManager
        val listener = activeInstallListener
        activeInstallManager = null
        activeInstallListener = null
        if (manager != null && listener != null) {
            try {
                manager.unregisterListener(listener)
            } catch (throwable: Throwable) {
                if (throwable is CancellationException) throw throwable
                PandaKitLog.warn(
                    tag = LOG_TAG,
                    message = "Ignored exception while unregistering InstallStateUpdatedListener.",
                    throwable = throwable,
                )
            }
        }
    }

    private fun completeUpdateSafely(appUpdateManager: AppUpdateManager) {
        try {
            appUpdateManager.completeUpdate()
        } catch (throwable: Throwable) {
            if (throwable is CancellationException) throw throwable
            PandaKitLog.warn(
                tag = LOG_TAG,
                message = "Failed to auto-complete downloaded flexible update.",
                throwable = throwable,
            )
        }
    }

    private fun openPlayStoreListingInternal(
        context: Context,
        resolvedPackageName: String,
    ): PandaKitResult<Unit> {
        val marketIntent = buildViewIntent(
            context = context,
            uriString = "$MARKET_DETAILS_URI_PREFIX$resolvedPackageName",
        )
        return try {
            context.startActivity(marketIntent)
            PandaKitResult.Success(Unit)
        } catch (marketThrowable: Throwable) {
            if (marketThrowable is CancellationException) throw marketThrowable
            PandaKitLog.info(
                tag = LOG_TAG,
                message = "Play Store market:// intent unavailable; falling back to HTTPS store URL.",
            )
            val webIntent = buildViewIntent(
                context = context,
                uriString = "$HTTPS_STORE_URI_PREFIX$resolvedPackageName",
            )
            safePandaCatching(defaultErrorCode = PandaKitError.Code.UNKNOWN) {
                context.startActivity(webIntent)
            }
        }
    }

    private fun buildViewIntent(
        context: Context,
        uriString: String,
    ): Intent {
        val viewIntent = Intent(Intent.ACTION_VIEW, Uri.parse(uriString))
        val shouldAddNewTaskFlag = context !is Activity || context.isFinishing || context.isDestroyed
        if (shouldAddNewTaskFlag) {
            viewIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return viewIntent
    }

    private fun invokeBeforeExternalHookSafely(
        onBeforeExternalFlow: (() -> Unit)?,
    ) {
        PandaKit.invokeBeforeExternalFlowSafely(onBeforeExternalFlow)
    }

    private companion object {
        private const val REQUEST_CODE_IN_APP_UPDATE: Int = 49_210
        private const val MARKET_DETAILS_URI_PREFIX: String = "market://details?id="
        private const val HTTPS_STORE_URI_PREFIX: String = "https://play.google.com/store/apps/details?id="
        private const val LOG_TAG: String = "PandaUpdatePlayStore"
    }
}
