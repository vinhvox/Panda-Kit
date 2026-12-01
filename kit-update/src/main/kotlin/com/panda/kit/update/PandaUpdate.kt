package com.panda.kit.update

import android.app.Activity
import android.content.Context
import androidx.annotation.Keep
import com.panda.kit.core.PandaKitResult
import com.panda.kit.core.map
import com.panda.kit.update.internal.PlayStoreUpdateLauncher
import com.panda.kit.update.internal.UpdateAnalyticsTracker
import com.panda.kit.update.internal.UpdateEligibilityEvaluator
import com.panda.kit.update.internal.UpdatePolicyCodec
import com.panda.kit.update.internal.UpdateStore
import com.panda.kit.update.ui.PandaUpdateDialogController
import java.lang.ref.WeakReference

@Keep
public object PandaUpdate : PandaUpdateController {
    private const val MIN_NON_NEGATIVE_LONG: Long = 0L

    private val store: UpdateStore = UpdateStore()
    private val playStoreUpdateLauncher: PlayStoreUpdateLauncher = PlayStoreUpdateLauncher()
    private val dialogController: PandaUpdateDialogController = PandaUpdateDialogController(
        store = store,
        playStoreUpdateLauncher = playStoreUpdateLauncher,
    )

    public override fun configure(
        context: Context,
        config: PandaUpdateConfig,
    ) {
        store.updateConfig(config = config, context = context)
    }

    public override fun setDialogRenderer(
        renderer: PandaUpdateDialogRenderer?,
    ) {
        store.setDialogRenderer(renderer = renderer)
    }

    public override fun applyRemoteConfig(
        context: Context,
        remoteConfigJson: String,
    ): PandaKitResult<UpdatePolicy> {
        val currentConfig = store.readConfig()
        val decodedResult = UpdatePolicyCodec.decodePolicy(rawJson = remoteConfigJson)
        return when (decodedResult) {
            is PandaKitResult.Success -> {
                val parsedPolicy = decodedResult.value
                store.savePolicy(policy = parsedPolicy, context = context)
                UpdateAnalyticsTracker.trackRemoteConfigApplied(
                    config = currentConfig,
                    policy = parsedPolicy,
                )
                UpdateAnalyticsTracker.emitListenerEventSafely(
                    config = currentConfig,
                    event = UpdateEvent.RemoteConfigApplied(policy = parsedPolicy),
                )
                PandaKitResult.Success(parsedPolicy)
            }
            is PandaKitResult.Failure -> {
                UpdateAnalyticsTracker.trackError(
                    config = currentConfig,
                    error = decodedResult.error,
                )
                UpdateAnalyticsTracker.emitListenerEventSafely(
                    config = currentConfig,
                    event = UpdateEvent.Error(error = decodedResult.error),
                )
                decodedResult
            }
        }
    }

    public override fun setPolicy(
        context: Context,
        policy: UpdatePolicy,
    ) {
        store.savePolicy(policy = policy, context = context)
    }

    public override fun evaluateEligibility(
        context: Context,
        installedVersionCodeOverride: Long?,
    ): UpdateEvaluation {
        val currentConfig = store.readConfig()
        val statusSnapshot = store.readStatus(
            context = context,
            installedVersionCodeOverride = installedVersionCodeOverride,
        )
        return UpdateEligibilityEvaluator.evaluate(
            status = statusSnapshot,
            config = currentConfig,
            nowMillis = System.currentTimeMillis(),
            isDialogShowing = dialogController.isDialogShowing(),
        )
    }

    public override fun checkAndShow(
        activity: Activity,
        contentOverride: UpdateDialogContent?,
        onUpdateClicked: ((priorityMode: UpdatePriorityMode) -> Unit)?,
        onCancelled: (() -> Unit)?,
    ): PandaKitResult<Boolean> {
        val currentConfig = store.readConfig()
        if (activity.isFinishing || activity.isDestroyed) {
            UpdateAnalyticsTracker.trackSkipped(
                config = currentConfig,
                reason = UpdateSkipReason.ACTIVITY_NOT_READY,
            )
            UpdateAnalyticsTracker.emitListenerEventSafely(
                config = currentConfig,
                event = UpdateEvent.Skipped(reason = UpdateSkipReason.ACTIVITY_NOT_READY),
            )
            return PandaKitResult.Success(false)
        }
        if (dialogController.isDialogShowing()) {
            UpdateAnalyticsTracker.trackSkipped(
                config = currentConfig,
                reason = UpdateSkipReason.DIALOG_ALREADY_SHOWING,
            )
            UpdateAnalyticsTracker.emitListenerEventSafely(
                config = currentConfig,
                event = UpdateEvent.Skipped(reason = UpdateSkipReason.DIALOG_ALREADY_SHOWING),
            )
            return PandaKitResult.Success(false)
        }

        val statusSnapshot = store.readStatus(context = activity)
        val evaluation = UpdateEligibilityEvaluator.evaluate(
            status = statusSnapshot,
            config = currentConfig,
            nowMillis = System.currentTimeMillis(),
        )
        val requirement = evaluation.requirement
        if (requirement is UpdateRequirement.Required &&
            requirement.priorityMode == UpdatePriorityMode.FLEXIBLE &&
            (evaluation.skipReason == null ||
                evaluation.skipReason == UpdateSkipReason.LAUNCH_INTERVAL_NOT_REACHED)
        ) {
            store.recordAppLaunch(context = activity)
        }
        if (requirement !is UpdateRequirement.Required || evaluation.skipReason != null) {
            val skipReason = evaluation.skipReason ?: UpdateSkipReason.UP_TO_DATE
            UpdateAnalyticsTracker.trackSkipped(
                config = currentConfig,
                reason = skipReason,
            )
            UpdateAnalyticsTracker.emitListenerEventSafely(
                config = currentConfig,
                event = UpdateEvent.Skipped(reason = skipReason),
            )
            return PandaKitResult.Success(false)
        }

        val activePolicy = statusSnapshot.activePolicy
        val effectiveDeliveryMode = activePolicy.deliveryMode ?: currentConfig.deliveryMode

        return when (effectiveDeliveryMode) {
            UpdateDeliveryMode.PLAY_STORE_DIRECT -> {
                store.recordShown(
                    nowMillis = System.currentTimeMillis(),
                    context = activity,
                )
                val openResult = playStoreUpdateLauncher.openStoreDestination(
                    context = activity,
                    config = currentConfig,
                    policy = activePolicy,
                )
                openResult.errorOrNull()?.let { storeError ->
                    UpdateAnalyticsTracker.trackError(
                        config = currentConfig,
                        error = storeError,
                    )
                    UpdateAnalyticsTracker.emitListenerEventSafely(
                        config = currentConfig,
                        event = UpdateEvent.Error(error = storeError),
                    )
                }
                UpdateAnalyticsTracker.notifyStoreFlowFinished(
                    config = currentConfig,
                    flowType = UpdateStoreFlowType.PLAY_STORE_LISTING,
                    isSuccess = openResult.isSuccess,
                )
                openResult.map { true }
            }

            UpdateDeliveryMode.PLAY_IN_APP_THEN_CUSTOM_DIALOG -> {
                val applicationContext = activity.applicationContext ?: activity
                val activityRef = WeakReference(activity)
                playStoreUpdateLauncher.launchPlayInAppUpdate(
                    activity = activity,
                    priorityMode = requirement.priorityMode,
                    config = currentConfig,
                    policy = activePolicy,
                    onFallbackRequired = {
                        UpdateAnalyticsTracker.trackInAppFallback(
                            config = currentConfig,
                            priorityMode = requirement.priorityMode,
                        )
                        val activeActivity = activityRef.get()
                        if (activeActivity != null && !activeActivity.isFinishing && !activeActivity.isDestroyed) {
                            dialogController.show(
                                activity = activeActivity,
                                config = currentConfig,
                                policy = activePolicy,
                                priorityMode = requirement.priorityMode,
                                installedVersionCode = evaluation.installedVersionCode,
                                contentOverride = contentOverride,
                                onUpdateClicked = onUpdateClicked,
                                onCancelled = onCancelled,
                            )
                        }
                    },
                    onFlexibleDownloaded = {
                        notifyFlexibleUpdateDownloaded(
                            context = applicationContext,
                            config = currentConfig,
                            latestVersionCode = requirement.targetVersionCode,
                        )
                    },
                    onStoreFlowFinished = { flowType, isSuccess ->
                        if (isSuccess) {
                            store.recordShown(
                                nowMillis = System.currentTimeMillis(),
                                context = applicationContext,
                            )
                        }
                        UpdateAnalyticsTracker.notifyStoreFlowFinished(
                            config = currentConfig,
                            flowType = flowType,
                            isSuccess = isSuccess,
                        )
                    },
                )
                PandaKitResult.Success(true)
            }

            UpdateDeliveryMode.CUSTOM_DIALOG_THEN_STORE,
            UpdateDeliveryMode.CALLBACK_ONLY,
            -> {
                dialogController.show(
                    activity = activity,
                    config = currentConfig,
                    policy = activePolicy,
                    priorityMode = requirement.priorityMode,
                    installedVersionCode = evaluation.installedVersionCode,
                    contentOverride = contentOverride,
                    onUpdateClicked = onUpdateClicked,
                    onCancelled = onCancelled,
                )
            }
        }
    }

    public override fun showDialog(
        activity: Activity,
        priorityMode: UpdatePriorityMode,
        contentOverride: UpdateDialogContent?,
        onUpdateClicked: ((priorityMode: UpdatePriorityMode) -> Unit)?,
        onCancelled: (() -> Unit)?,
    ): PandaKitResult<Boolean> {
        val currentConfig = store.readConfig()
        val statusSnapshot = store.readStatus(context = activity)
        return dialogController.show(
            activity = activity,
            config = currentConfig,
            policy = statusSnapshot.activePolicy,
            priorityMode = priorityMode,
            installedVersionCode = statusSnapshot.installedVersionCode,
            contentOverride = contentOverride,
            onUpdateClicked = onUpdateClicked,
            onCancelled = onCancelled,
        )
    }

    public override fun resumePendingUpdateIfNeeded(
        activity: Activity,
    ): PandaKitResult<Boolean> {
        val currentConfig = store.readConfig()
        val statusSnapshot = store.readStatus(context = activity)
        val evaluation = UpdateEligibilityEvaluator.evaluate(
            status = statusSnapshot,
            config = currentConfig,
            nowMillis = System.currentTimeMillis(),
            isDialogShowing = false,
        )
        val forceRequirement = (evaluation.requirement as? UpdateRequirement.Required)?.takeIf { requirement ->
            requirement.priorityMode == UpdatePriorityMode.FORCE && evaluation.skipReason == null
        }
        val targetVersionCode = maxOf(
            statusSnapshot.activePolicy.latestVersionCode.coerceAtLeast(MIN_NON_NEGATIVE_LONG),
            statusSnapshot.activePolicy.minSupportedVersionCode.coerceAtLeast(MIN_NON_NEGATIVE_LONG),
        )
        val applicationContext = activity.applicationContext ?: activity
        val activityRef = WeakReference(activity)
        val resumeResult = playStoreUpdateLauncher.resumePendingUpdateIfNeeded(
            activity = activity,
            config = currentConfig,
            onFlexibleDownloaded = {
                notifyFlexibleUpdateDownloaded(
                    context = applicationContext,
                    config = currentConfig,
                    latestVersionCode = targetVersionCode,
                )
            },
            onStoreFlowFinished = { flowType, isSuccess ->
                UpdateAnalyticsTracker.notifyStoreFlowFinished(
                    config = currentConfig,
                    flowType = flowType,
                    isSuccess = isSuccess,
                )
            },
            onNoImmediateUpdateResumed = {
                val activeActivity = activityRef.get()
                if (forceRequirement != null &&
                    !dialogController.isDialogShowing() &&
                    activeActivity != null &&
                    !activeActivity.isFinishing &&
                    !activeActivity.isDestroyed
                ) {
                    dialogController.show(
                        activity = activeActivity,
                        config = currentConfig,
                        policy = statusSnapshot.activePolicy,
                        priorityMode = UpdatePriorityMode.FORCE,
                        installedVersionCode = evaluation.installedVersionCode,
                        contentOverride = null,
                        onUpdateClicked = null,
                        onCancelled = null,
                    )
                }
            },
        )
        resumeResult.errorOrNull()?.let { resumeError ->
            UpdateAnalyticsTracker.trackError(
                config = currentConfig,
                error = resumeError,
            )
            UpdateAnalyticsTracker.emitListenerEventSafely(
                config = currentConfig,
                event = UpdateEvent.Error(error = resumeError),
            )
        }
        return resumeResult
    }

    public override fun completeFlexibleUpdate(
        context: Context,
    ): PandaKitResult<Unit> {
        val currentConfig = store.readConfig()
        val completeResult = playStoreUpdateLauncher.completeFlexibleUpdate(context = context)
        if (completeResult.isSuccess) {
            store.setFlexibleUpdateDownloaded(isDownloaded = false, context = context)
        }
        UpdateAnalyticsTracker.trackFlexibleComplete(
            config = currentConfig,
            isSuccess = completeResult.isSuccess,
        )
        completeResult.errorOrNull()?.let { completeError ->
            UpdateAnalyticsTracker.trackError(
                config = currentConfig,
                error = completeError,
            )
            UpdateAnalyticsTracker.emitListenerEventSafely(
                config = currentConfig,
                event = UpdateEvent.Error(error = completeError),
            )
        }
        return completeResult
    }

    public override fun openPlayStoreListing(
        context: Context,
    ): PandaKitResult<Unit> {
        val currentConfig = store.readConfig()
        val statusSnapshot = store.readStatus(context = context)
        val openResult = playStoreUpdateLauncher.openStoreDestination(
            context = context,
            config = currentConfig,
            policy = statusSnapshot.activePolicy,
        )
        openResult.errorOrNull()?.let { openError ->
            UpdateAnalyticsTracker.trackError(
                config = currentConfig,
                error = openError,
            )
            UpdateAnalyticsTracker.emitListenerEventSafely(
                config = currentConfig,
                event = UpdateEvent.Error(error = openError),
            )
        }
        UpdateAnalyticsTracker.notifyStoreFlowFinished(
            config = currentConfig,
            flowType = UpdateStoreFlowType.PLAY_STORE_LISTING,
            isSuccess = openResult.isSuccess,
        )
        return openResult
    }

    public override fun skipCurrentLatestVersion(
        context: Context,
    ) {
        val currentConfig = store.readConfig()
        val activePolicy = store.readStatus(context = context).activePolicy
        val targetVersionCode = maxOf(
            activePolicy.latestVersionCode.coerceAtLeast(MIN_NON_NEGATIVE_LONG),
            activePolicy.minSupportedVersionCode.coerceAtLeast(MIN_NON_NEGATIVE_LONG),
        )
        store.skipVersion(versionCode = targetVersionCode, context = context)
        UpdateAnalyticsTracker.trackVersionSkipped(
            config = currentConfig,
            latestVersionCode = activePolicy.latestVersionCode,
        )
    }

    public override fun setEnabled(
        context: Context,
        isEnabled: Boolean,
    ) {
        store.setEnabled(isEnabled = isEnabled, context = context)
    }

    public override fun readStatus(
        context: Context,
    ): UpdateStatusSnapshot = store.readStatus(context = context)

    public override fun resetState(
        context: Context,
    ) {
        store.resetState(context = context)
    }

    private fun notifyFlexibleUpdateDownloaded(
        context: Context,
        config: PandaUpdateConfig,
        latestVersionCode: Long,
    ) {
        store.setFlexibleUpdateDownloaded(isDownloaded = true, context = context)
        UpdateAnalyticsTracker.invokeCallbackSafely(callbackName = "onFlexibleUpdateDownloaded") {
            config.callbacks.onFlexibleUpdateDownloaded?.invoke()
        }
        UpdateAnalyticsTracker.trackFlexibleDownloaded(
            config = config,
            latestVersionCode = latestVersionCode,
        )
        UpdateAnalyticsTracker.emitListenerEventSafely(
            config = config,
            event = UpdateEvent.FlexibleUpdateDownloaded,
        )
    }
}
