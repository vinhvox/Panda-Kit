package com.panda.kit.update

import android.app.Activity
import android.content.Context
import androidx.annotation.Keep
import com.panda.kit.core.PandaKitResult
import com.panda.kit.core.map
import com.panda.kit.update.internal.PlayStoreUpdateLauncher
import com.panda.kit.update.internal.StoreAvailabilityGate
import com.panda.kit.update.internal.StoreSnapshot
import com.panda.kit.update.internal.UpdateAnalyticsTracker
import com.panda.kit.update.internal.UpdateEligibilityEvaluator
import com.panda.kit.update.internal.UpdatePolicyCodec
import com.panda.kit.update.internal.UpdatePresenter
import com.panda.kit.update.internal.UpdateStore
import com.panda.kit.update.ui.PandaUpdateDialogController
import java.lang.ref.WeakReference

@Keep
public object PandaUpdate : PandaUpdateController {
    private const val NO_STORE_VERSION: Long = 0L

    private val store: UpdateStore = UpdateStore()
    private val playStoreUpdateLauncher: PlayStoreUpdateLauncher = PlayStoreUpdateLauncher()
    private val dialogController: PandaUpdateDialogController = PandaUpdateDialogController(
        store = store,
        playStoreUpdateLauncher = playStoreUpdateLauncher,
    )
    private val updatePresenter: UpdatePresenter = UpdatePresenter(
        store = store,
        playStoreUpdateLauncher = playStoreUpdateLauncher,
        dialogController = dialogController,
        onFlexibleUpdateDownloaded = ::notifyFlexibleUpdateDownloaded,
    )
    private var storeCheckActivityRef: WeakReference<Activity> = WeakReference(null)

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
            storeVersionCode = readOfferedVersionCode(context),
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

        // Checked before any bookkeeping so a repeated call is not counted as another app launch.
        if (storeCheckActivityRef.get() === activity) return PandaKitResult.Success(false)

        val statusSnapshot = store.readStatus(context = activity)
        val evaluateAndPresent: (Activity, UpdateStatusSnapshot, Long) -> PandaKitResult<Boolean> =
            { targetActivity, status, storeVersionCode ->
                evaluateAndPresent(
                    activity = targetActivity,
                    config = currentConfig,
                    statusSnapshot = status,
                    storeVersionCode = storeVersionCode,
                    contentOverride = contentOverride,
                    onUpdateClicked = onUpdateClicked,
                    onCancelled = onCancelled,
                )
            }
        val isStoreSimulated = debugSnapshot(activity, currentConfig) != null
        if (!StoreAvailabilityGate.followsStoreVersion(activity.packageName.orEmpty(), currentConfig, statusSnapshot, isStoreSimulated)) {
            return evaluateAndPresent(activity, statusSnapshot, NO_STORE_VERSION)
        }
        return queryStoreFor(activity, currentConfig) { activeActivity, snapshot ->
            val storeVersionCode = resolveStoreVersion(activeActivity, statusSnapshot, snapshot)
            if (storeVersionCode == null) {
                reportSkipped(currentConfig, UpdateSkipReason.STORE_UPDATE_UNAVAILABLE)
            } else {
                evaluateAndPresent(
                    activeActivity,
                    store.readStatus(context = activeActivity).copy(activePolicy = statusSnapshot.activePolicy),
                    storeVersionCode,
                )
            }
        }
    }

    private fun resolveStoreVersion(
        context: Context,
        statusSnapshot: UpdateStatusSnapshot,
        snapshot: StoreSnapshot?,
    ): Long? {
        val isSimulated = debugSnapshot(context, store.readConfig()) != null
        val versionCode = StoreAvailabilityGate.resolveStoreVersionCode(
            snapshot = snapshot,
            installedVersionCode = statusSnapshot.installedVersionCode,
            policyMode = statusSnapshot.activePolicy.mode,
            lastReportedVersionCode = store.readStoreReportedVersionCode(context = context),
        )
        when {
            versionCode != null ->
                store.trackTargetVersion(versionCode = versionCode, context = context, isSimulated = isSimulated)
            snapshot != null && !isSimulated -> store.clearStoreReportedVersion(context = context)
        }
        return versionCode
    }

    /** The simulated version while debugging, otherwise the last one Play really reported. */
    private fun readOfferedVersionCode(context: Context): Long =
        debugSnapshot(context, store.readConfig())?.availableVersionCode
            ?: store.readStoreReportedVersionCode(context = context)

    private fun evaluateAndPresent(
        activity: Activity,
        config: PandaUpdateConfig,
        statusSnapshot: UpdateStatusSnapshot,
        storeVersionCode: Long,
        contentOverride: UpdateDialogContent?,
        onUpdateClicked: ((priorityMode: UpdatePriorityMode) -> Unit)?,
        onCancelled: (() -> Unit)?,
    ): PandaKitResult<Boolean> {
        val evaluation = UpdateEligibilityEvaluator.evaluate(
            status = statusSnapshot,
            config = config,
            nowMillis = System.currentTimeMillis(),
            storeVersionCode = storeVersionCode,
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
                config = config,
                reason = skipReason,
            )
            UpdateAnalyticsTracker.emitListenerEventSafely(
                config = config,
                event = UpdateEvent.Skipped(reason = skipReason),
            )
            return PandaKitResult.Success(false)
        }

        return updatePresenter.present(
            activity = activity,
            config = config,
            policy = statusSnapshot.activePolicy,
            requirement = requirement,
            installedVersionCode = evaluation.installedVersionCode,
            contentOverride = contentOverride,
            onUpdateClicked = onUpdateClicked,
            onCancelled = onCancelled,
        )
    }

    /** Success(true) means the check was started; the prompt appears once Google Play answers. */
    private fun queryStoreFor(
        activity: Activity,
        config: PandaUpdateConfig,
        onAnswer: (Activity, StoreSnapshot?) -> Unit,
    ): PandaKitResult<Boolean> {
        debugSnapshot(activity, config)?.let { simulatedSnapshot ->
            onAnswer(activity, simulatedSnapshot)
            return PandaKitResult.Success(true)
        }
        storeCheckActivityRef = WeakReference(activity)

        val activityRef = WeakReference(activity)
        playStoreUpdateLauncher.queryStoreSnapshot(context = activity) { snapshot ->
            storeCheckActivityRef = WeakReference(null)
            val activeActivity = activityRef.get()
            when {
                activeActivity == null || activeActivity.isFinishing || activeActivity.isDestroyed ->
                    reportSkipped(config, UpdateSkipReason.ACTIVITY_NOT_READY)
                dialogController.isDialogShowing() ->
                    reportSkipped(config, UpdateSkipReason.DIALOG_ALREADY_SHOWING)
                else -> onAnswer(activeActivity, snapshot)
            }
        }
        return PandaKitResult.Success(true)
    }

    private fun debugSnapshot(
        context: Context,
        config: PandaUpdateConfig,
    ): StoreSnapshot? = StoreAvailabilityGate.resolveDebugSnapshot(
        config = config,
        applicationFlags = context.applicationInfo?.flags ?: 0,
    )

    private fun reportSkipped(
        config: PandaUpdateConfig,
        reason: UpdateSkipReason,
    ) {
        UpdateAnalyticsTracker.trackSkipped(config = config, reason = reason)
        UpdateAnalyticsTracker.emitListenerEventSafely(
            config = config,
            event = UpdateEvent.Skipped(reason = reason),
        )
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
            targetVersionCode = readOfferedVersionCode(activity),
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
        debugSnapshot(activity, currentConfig)?.let { simulatedSnapshot ->
            showForceGateIfNeeded(activity, currentConfig, statusSnapshot, simulatedSnapshot)
            return PandaKitResult.Success(true)
        }
        val targetVersionCode = readOfferedVersionCode(activity)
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
            onNoImmediateUpdateResumed = { snapshot ->
                activityRef.get()?.let { activeActivity ->
                    showForceGateIfNeeded(activeActivity, currentConfig, statusSnapshot, snapshot)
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
        val targetVersionCode = readOfferedVersionCode(context)
        store.skipVersion(versionCode = targetVersionCode, context = context)
        UpdateAnalyticsTracker.trackVersionSkipped(
            config = currentConfig,
            latestVersionCode = targetVersionCode,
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

    private fun showForceGateIfNeeded(
        activity: Activity,
        config: PandaUpdateConfig,
        statusSnapshot: UpdateStatusSnapshot,
        snapshot: StoreSnapshot?,
    ) {
        if (activity.isFinishing || activity.isDestroyed || dialogController.isDialogShowing()) return
        val isStoreSimulated = debugSnapshot(activity, config) != null
        if (!StoreAvailabilityGate.followsStoreVersion(activity.packageName.orEmpty(), config, statusSnapshot, isStoreSimulated)) return
        val storeVersionCode = resolveStoreVersion(activity, statusSnapshot, snapshot) ?: return
        val policy = statusSnapshot.activePolicy
        val evaluation = UpdateEligibilityEvaluator.evaluate(
            status = statusSnapshot,
            config = config,
            nowMillis = System.currentTimeMillis(),
            storeVersionCode = storeVersionCode,
        )
        val requirement = evaluation.requirement as? UpdateRequirement.Required ?: return
        if (requirement.priorityMode != UpdatePriorityMode.FORCE || evaluation.skipReason != null) return
        dialogController.show(
            activity = activity,
            config = config,
            policy = policy,
            priorityMode = UpdatePriorityMode.FORCE,
            installedVersionCode = evaluation.installedVersionCode,
            targetVersionCode = requirement.targetVersionCode,
            contentOverride = null,
            onUpdateClicked = null,
            onCancelled = null,
        )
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
