package com.panda.kit.update.testing

import android.app.Activity
import android.content.Context
import com.panda.kit.core.PandaKitAnalytics
import com.panda.kit.core.PandaKitError
import com.panda.kit.core.PandaKitResult
import com.panda.kit.update.PandaUpdateConfig
import com.panda.kit.update.PandaUpdateController
import com.panda.kit.update.PandaUpdateDialogRenderer
import com.panda.kit.update.UpdateDeliveryMode
import com.panda.kit.update.UpdateDialogContent
import com.panda.kit.update.UpdateDismissSource
import com.panda.kit.update.UpdateEvaluation
import com.panda.kit.update.UpdateEvent
import com.panda.kit.update.UpdatePolicy
import com.panda.kit.update.UpdatePriorityMode
import com.panda.kit.update.UpdateRequirement
import com.panda.kit.update.UpdateSkipReason
import com.panda.kit.update.UpdateStatusSnapshot
import com.panda.kit.update.UpdateStoreFlowType
import java.util.Locale

public class FakePandaUpdate(
    public var installedVersionCode: Long = DEFAULT_INSTALLED_VERSION_CODE,
    public var nowMillisProvider: () -> Long = { System.currentTimeMillis() },
) : PandaUpdateController {
    private val mutableRecordedEvents: MutableList<UpdateEvent> = mutableListOf()
    private var statusSnapshot: UpdateStatusSnapshot = FakeUpdateEvaluator.createInitialSnapshot(
        installedVersionCode = installedVersionCode.coerceAtLeast(FakeUpdateEvaluator.MIN_VERSION_CODE),
    )
    private var policySource: PolicySource = PolicySource.Default
    private var lastTrackedTargetVersionCode: Long = FakeUpdateEvaluator.MIN_VERSION_CODE
    private var storeReportedVersionCode: Long = FakeUpdateEvaluator.MIN_VERSION_CODE
    private var dialogSessionState: DialogSessionState = DialogSessionState.Idle
    private var activeDialogRenderer: PandaUpdateDialogRenderer? = null

    public var configuredConfig: PandaUpdateConfig? = null
        private set
    public val dialogRenderer: PandaUpdateDialogRenderer?
        get() = activeDialogRenderer
    public val recordedEvents: List<UpdateEvent>
        get() = mutableRecordedEvents.toList()
    public var forcedError: PandaKitError? = null

    /** The versionCode Google Play offers this device; 0 means it has nothing to offer. */
    public var storeVersionCode: Long = FakeUpdateEvaluator.MIN_VERSION_CODE
    public var lastShownContent: UpdateDialogContent? = null
        private set
    public var lastShownPriorityMode: UpdatePriorityMode? = null
        private set
    public var checkAndShowCallCount: Int = 0
        private set
    public var showDialogCallCount: Int = 0
        private set
    public var resumePendingCallCount: Int = 0
        private set
    public var completeFlexibleUpdateCallCount: Int = 0
        private set
    public var openPlayStoreCallCount: Int = 0
        private set
    public var appLaunchCount: Int
        get() = statusSnapshot.appLaunchCount
        set(value) {
            statusSnapshot = statusSnapshot.copy(
                appLaunchCount = value.coerceAtLeast(FakeUpdateEvaluator.DEFAULT_APP_LAUNCH_COUNT),
            )
        }

    public override fun configure(
        context: Context,
        config: PandaUpdateConfig,
    ) {
        configuredConfig = config
        syncStatusSnapshotPolicy()
    }

    public override fun setDialogRenderer(
        renderer: PandaUpdateDialogRenderer?,
    ) {
        activeDialogRenderer = renderer
    }

    public override fun applyRemoteConfig(
        context: Context,
        remoteConfigJson: String,
    ): PandaKitResult<UpdatePolicy> {
        failIfForcedError()?.let { failure -> return failure }

        return when (val parseResult = UpdatePolicyJsonParser.parse(remoteConfigJson)) {
            is PandaKitResult.Success -> {
                val sanitizedPolicy = UpdatePolicyJsonParser.sanitizePolicy(parseResult.value)
                policySource = PolicySource.Explicit(sanitizedPolicy)
                syncStatusSnapshotPolicy()
                val effectiveConfig = configuredConfig ?: PandaUpdateConfig()
                val effectiveLaunchInterval = (sanitizedPolicy.appLaunchIntervalOverride ?: effectiveConfig.appLaunchInterval)
                    .coerceAtLeast(UpdatePolicy.DEFAULT_APP_LAUNCH_INTERVAL)
                trackAnalytics(
                    suffix = "remote_config_applied",
                    params = mapOf(
                        "is_enabled" to sanitizedPolicy.isEnabled,
                        "mode" to sanitizedPolicy.mode.name.lowercase(Locale.ROOT),
                        "app_launch_interval" to effectiveLaunchInterval,
                    ),
                )
                recordAndDispatchEvent(UpdateEvent.RemoteConfigApplied(policy = sanitizedPolicy))
                PandaKitResult.Success(sanitizedPolicy)
            }
            is PandaKitResult.Failure -> {
                trackErrorAnalytics(parseResult.error)
                recordAndDispatchEvent(UpdateEvent.Error(parseResult.error))
                parseResult
            }
        }
    }

    public override fun setPolicy(
        context: Context,
        policy: UpdatePolicy,
    ) {
        val sanitizedPolicy = UpdatePolicyJsonParser.sanitizePolicy(policy)
        policySource = PolicySource.Explicit(sanitizedPolicy)
        syncStatusSnapshotPolicy()
    }

    public override fun evaluateEligibility(
        context: Context,
        installedVersionCodeOverride: Long?,
    ): UpdateEvaluation {
        val effectiveInstalledVersion = (installedVersionCodeOverride ?: installedVersionCode)
            .coerceAtLeast(FakeUpdateEvaluator.MIN_VERSION_CODE)
        // Like the real SDK, this uses the last version the store reported instead of asking it again.
        return evaluateWith(effectiveInstalledVersion, storeReportedVersionCode)
    }

    private fun evaluateWith(
        effectiveInstalledVersion: Long,
        offeredVersionCode: Long,
    ): UpdateEvaluation {
        return FakeUpdateEvaluator.evaluate(
            effectiveInstalledVersion = effectiveInstalledVersion,
            statusSnapshot = statusSnapshot,
            policy = resolveActivePolicy(),
            configuredConfig = configuredConfig,
            nowMillis = nowMillisProvider(),
            isDialogShowing = dialogSessionState is DialogSessionState.Showing,
            storeVersionCode = offeredVersionCode,
        )
    }

    public override fun checkAndShow(
        activity: Activity,
        contentOverride: UpdateDialogContent?,
        onUpdateClicked: ((priorityMode: UpdatePriorityMode) -> Unit)?,
        onCancelled: (() -> Unit)?,
    ): PandaKitResult<Boolean> {
        checkAndShowCallCount += 1
        failIfForcedError()?.let { failure -> return failure }

        if (!FakeUpdateEvaluator.isActivityUsable(activity)) {
            trackSkippedAnalytics(UpdateSkipReason.ACTIVITY_NOT_READY)
            recordAndDispatchEvent(UpdateEvent.Skipped(UpdateSkipReason.ACTIVITY_NOT_READY))
            return PandaKitResult.Success(false)
        }

        if (dialogSessionState is DialogSessionState.Showing) {
            trackSkippedAnalytics(UpdateSkipReason.DIALOG_ALREADY_SHOWING)
            recordAndDispatchEvent(UpdateEvent.Skipped(UpdateSkipReason.DIALOG_ALREADY_SHOWING))
            return PandaKitResult.Success(false)
        }

        val offeredVersionCode = resolveOfferedVersionCode(activity)
        trackStoreVersion(offeredVersionCode, canFollowStore(activity))
        val evaluation = evaluateWith(installedVersionCode, offeredVersionCode)
        val requiredUpdate = evaluation.requirement as? UpdateRequirement.Required
        val isStoreUnavailable = evaluation.skipReason == UpdateSkipReason.UP_TO_DATE &&
            canFollowStore(activity)
        val skipReason = if (isStoreUnavailable) UpdateSkipReason.STORE_UPDATE_UNAVAILABLE else evaluation.skipReason

        if (
            requiredUpdate != null &&
            requiredUpdate.priorityMode == UpdatePriorityMode.FLEXIBLE &&
            (skipReason == null || skipReason == UpdateSkipReason.LAUNCH_INTERVAL_NOT_REACHED)
        ) {
            val incrementedLaunchCount = if (statusSnapshot.appLaunchCount < Int.MAX_VALUE) {
                statusSnapshot.appLaunchCount.coerceAtLeast(FakeUpdateEvaluator.DEFAULT_APP_LAUNCH_COUNT) +
                    LAUNCH_INCREMENT_STEP
            } else {
                Int.MAX_VALUE
            }
            statusSnapshot = statusSnapshot.copy(appLaunchCount = incrementedLaunchCount)
        }

        if (skipReason != null) {
            trackSkippedAnalytics(skipReason)
            recordAndDispatchEvent(UpdateEvent.Skipped(skipReason))
            return PandaKitResult.Success(false)
        }

        if (requiredUpdate == null) {
            trackSkippedAnalytics(UpdateSkipReason.UP_TO_DATE)
            recordAndDispatchEvent(UpdateEvent.Skipped(UpdateSkipReason.UP_TO_DATE))
            return PandaKitResult.Success(false)
        }

        presentSimulatedDialog(
            context = activity,
            priorityMode = requiredUpdate.priorityMode,
            targetVersionCode = requiredUpdate.targetVersionCode,
            contentOverride = contentOverride,
            onUpdateClicked = onUpdateClicked,
            onCancelled = onCancelled,
        )
        return PandaKitResult.Success(true)
    }

    public override fun showDialog(
        activity: Activity,
        priorityMode: UpdatePriorityMode,
        contentOverride: UpdateDialogContent?,
        onUpdateClicked: ((priorityMode: UpdatePriorityMode) -> Unit)?,
        onCancelled: (() -> Unit)?,
    ): PandaKitResult<Boolean> {
        showDialogCallCount += 1
        failIfForcedError()?.let { failure -> return failure }

        if (!FakeUpdateEvaluator.isActivityUsable(activity)) {
            trackSkippedAnalytics(UpdateSkipReason.ACTIVITY_NOT_READY)
            recordAndDispatchEvent(UpdateEvent.Skipped(UpdateSkipReason.ACTIVITY_NOT_READY))
            return PandaKitResult.Success(false)
        }

        if (dialogSessionState is DialogSessionState.Showing) {
            trackSkippedAnalytics(UpdateSkipReason.DIALOG_ALREADY_SHOWING)
            recordAndDispatchEvent(UpdateEvent.Skipped(UpdateSkipReason.DIALOG_ALREADY_SHOWING))
            return PandaKitResult.Success(false)
        }

        val targetVersionCode = storeReportedVersionCode

        presentSimulatedDialog(
            context = activity,
            priorityMode = priorityMode,
            targetVersionCode = targetVersionCode,
            contentOverride = contentOverride,
            onUpdateClicked = onUpdateClicked,
            onCancelled = onCancelled,
        )
        return PandaKitResult.Success(true)
    }

    public override fun resumePendingUpdateIfNeeded(
        activity: Activity,
    ): PandaKitResult<Boolean> {
        resumePendingCallCount += 1
        failIfForcedError()?.let { failure -> return failure }

        if (!FakeUpdateEvaluator.isActivityUsable(activity)) {
            trackSkippedAnalytics(UpdateSkipReason.ACTIVITY_NOT_READY)
            recordAndDispatchEvent(UpdateEvent.Skipped(UpdateSkipReason.ACTIVITY_NOT_READY))
            return PandaKitResult.Success(false)
        }

        if (statusSnapshot.isFlexibleUpdateDownloaded) {
            if (configuredConfig?.shouldAutoCompleteFlexibleUpdate == true) {
                completeFlexibleUpdateCallCount += 1
                statusSnapshot = statusSnapshot.copy(isFlexibleUpdateDownloaded = false)
            }
            return PandaKitResult.Success(true)
        }

        val offeredVersionCode = resolveOfferedVersionCode(activity)
        trackStoreVersion(offeredVersionCode, canFollowStore(activity))
        val evaluation = evaluateWith(installedVersionCode, offeredVersionCode)
        val requiredUpdate = evaluation.requirement as? UpdateRequirement.Required
        if (
            evaluation.skipReason == null &&
            requiredUpdate != null &&
            requiredUpdate.priorityMode == UpdatePriorityMode.FORCE
        ) {
            presentSimulatedDialog(
                context = activity,
                priorityMode = UpdatePriorityMode.FORCE,
                targetVersionCode = requiredUpdate.targetVersionCode,
                contentOverride = null,
                onUpdateClicked = null,
                onCancelled = null,
            )
            return PandaKitResult.Success(true)
        }

        return PandaKitResult.Success(false)
    }

    public override fun completeFlexibleUpdate(context: Context): PandaKitResult<Unit> {
        failIfForcedError()?.let { failure -> return failure }
        completeFlexibleUpdateCallCount += 1
        statusSnapshot = statusSnapshot.copy(isFlexibleUpdateDownloaded = false)
        trackAnalytics(
            suffix = "flexible_complete",
            params = mapOf("is_success" to true),
        )
        return PandaKitResult.Success(Unit)
    }

    public override fun openPlayStoreListing(context: Context): PandaKitResult<Unit> {
        failIfForcedError()?.let { failure -> return failure }
        openPlayStoreCallCount += 1
        FakeUpdateEvaluator.notifyStoreDestinationOpened(
            effectiveConfig = configuredConfig ?: PandaUpdateConfig(),
            onDispatchEvent = ::recordAndDispatchEvent,
        )
        trackStoreResultAnalytics()
        return PandaKitResult.Success(Unit)
    }

    public override fun skipCurrentLatestVersion(context: Context) {
        val targetVersion = storeReportedVersionCode
        if (targetVersion > FakeUpdateEvaluator.MIN_VERSION_CODE) {
            statusSnapshot = statusSnapshot.copy(skippedVersionCode = targetVersion)
        }
        trackAnalytics(
            suffix = "version_skipped",
            params = mapOf("latest_version_code" to targetVersion),
        )
    }

    public override fun setEnabled(context: Context, isEnabled: Boolean) {
        statusSnapshot = statusSnapshot.copy(isEnabled = isEnabled)
    }

    public override fun readStatus(context: Context): UpdateStatusSnapshot = statusSnapshot.copy(
        installedVersionCode = installedVersionCode.coerceAtLeast(FakeUpdateEvaluator.MIN_VERSION_CODE),
        activePolicy = resolveActivePolicy(),
    )

    public override fun resetState(context: Context) {
        policySource = PolicySource.Default
        val activeDefaultPolicy = resolveActivePolicy()
        statusSnapshot = FakeUpdateEvaluator.createInitialSnapshot(
            isEnabled = true,
            installedVersionCode = installedVersionCode.coerceAtLeast(FakeUpdateEvaluator.MIN_VERSION_CODE),
            activePolicy = activeDefaultPolicy,
        )
        lastTrackedTargetVersionCode = FakeUpdateEvaluator.MIN_VERSION_CODE
        storeReportedVersionCode = FakeUpdateEvaluator.MIN_VERSION_CODE
        dialogSessionState = DialogSessionState.Idle
        lastShownContent = null
        lastShownPriorityMode = null
    }

    public fun simulateUserUpdateClick() {
        val activeSession = dialogSessionState as? DialogSessionState.Showing
        val effectiveConfig = configuredConfig ?: PandaUpdateConfig()
        val policy = resolveActivePolicy()
        val resolvedPriorityMode = activeSession?.priorityMode
            ?: lastShownPriorityMode
            ?: UpdatePriorityMode.FLEXIBLE

        if (resolvedPriorityMode != UpdatePriorityMode.FORCE) {
            dialogSessionState = DialogSessionState.Idle
        }

        val effectiveDeliveryMode = policy.deliveryMode ?: effectiveConfig.deliveryMode
        val willRouteToStore = effectiveDeliveryMode != UpdateDeliveryMode.CALLBACK_ONLY

        FakeUpdateEvaluator.invokeSafely { activeSession?.onUpdateClicked?.invoke(resolvedPriorityMode) }
        val isConsumedByHost = FakeUpdateEvaluator.invokeBooleanSafely {
            effectiveConfig.callbacks.onUpdateClicked
                ?.invoke(resolvedPriorityMode, willRouteToStore) == true
        }
        val isRoutedToStore = willRouteToStore && !isConsumedByHost

        trackAnalytics(
            suffix = "cta_click",
            params = mapOf(
                "priority_mode" to resolvedPriorityMode.name.lowercase(Locale.ROOT),
                "delivery_mode" to effectiveDeliveryMode.name.lowercase(Locale.ROOT),
                "routed_to_store" to isRoutedToStore,
                "ui_mode" to resolveUiMode(),
            ),
        )
        recordAndDispatchEvent(
            UpdateEvent.UpdateClicked(
                priorityMode = resolvedPriorityMode,
                isRoutedToStore = isRoutedToStore,
            ),
        )

        if (isRoutedToStore) {
            openPlayStoreCallCount += 1
            FakeUpdateEvaluator.notifyStoreDestinationOpened(
                effectiveConfig = effectiveConfig,
                onDispatchEvent = ::recordAndDispatchEvent,
            )
            trackStoreResultAnalytics()
        }
    }

    public fun simulateUserCancel(
        dismissSource: UpdateDismissSource = UpdateDismissSource.LATER_BUTTON,
    ) {
        val activeSession = dialogSessionState as? DialogSessionState.Showing
        if (activeSession?.priorityMode == UpdatePriorityMode.FORCE) {
            return
        }

        dialogSessionState = DialogSessionState.Idle
        val updatedDismissCount = statusSnapshot.dismissCount + 1
        statusSnapshot = statusSnapshot.copy(dismissCount = updatedDismissCount)

        FakeUpdateEvaluator.invokeSafely { activeSession?.onCancelled?.invoke() }
        FakeUpdateEvaluator.invokeSafely {
            configuredConfig?.callbacks?.onCancelClicked?.invoke(
                dismissSource,
                updatedDismissCount,
            )
        }
        recordAndDispatchEvent(
            UpdateEvent.Cancelled(
                dismissCount = updatedDismissCount,
                dismissSource = dismissSource,
            ),
        )
        val targetVersionCode = storeReportedVersionCode
        trackAnalytics(
            suffix = "cancel_click",
            params = mapOf(
                "dismiss_source" to dismissSource.name.lowercase(Locale.ROOT),
                "dismiss_count" to updatedDismissCount,
                "latest_version_code" to targetVersionCode,
                "ui_mode" to resolveUiMode(),
            ),
        )
    }

    public fun simulateFlexibleUpdateDownloaded() {
        statusSnapshot = statusSnapshot.copy(isFlexibleUpdateDownloaded = true)
        FakeUpdateEvaluator.invokeSafely { configuredConfig?.callbacks?.onFlexibleUpdateDownloaded?.invoke() }
        val targetVersionCode = storeReportedVersionCode
        trackAnalytics(
            suffix = "flexible_downloaded",
            params = mapOf(
                "latest_version_code" to targetVersionCode,
            ),
        )
        recordAndDispatchEvent(UpdateEvent.FlexibleUpdateDownloaded)

        if (configuredConfig?.shouldAutoCompleteFlexibleUpdate == true) {
            completeFlexibleUpdateCallCount += 1
        }
    }

    public fun reset() {
        configuredConfig = null
        activeDialogRenderer = null
        policySource = PolicySource.Default
        lastTrackedTargetVersionCode = FakeUpdateEvaluator.MIN_VERSION_CODE
        storeReportedVersionCode = FakeUpdateEvaluator.MIN_VERSION_CODE
        statusSnapshot = FakeUpdateEvaluator.createInitialSnapshot(
            installedVersionCode = installedVersionCode.coerceAtLeast(FakeUpdateEvaluator.MIN_VERSION_CODE),
        )
        dialogSessionState = DialogSessionState.Idle
        forcedError = null
        storeVersionCode = FakeUpdateEvaluator.MIN_VERSION_CODE
        lastShownContent = null
        lastShownPriorityMode = null
        checkAndShowCallCount = 0
        showDialogCallCount = 0
        resumePendingCallCount = 0
        completeFlexibleUpdateCallCount = 0
        openPlayStoreCallCount = 0
        mutableRecordedEvents.clear()
    }

    private fun failIfForcedError(): PandaKitResult.Failure? {
        val activeError = forcedError ?: return null
        trackErrorAnalytics(activeError)
        recordAndDispatchEvent(UpdateEvent.Error(activeError))
        return PandaKitResult.Failure(activeError)
    }

    private fun resolveActivePolicy(): UpdatePolicy = when (val currentSource = policySource) {
        is PolicySource.Default -> UpdatePolicyJsonParser.sanitizePolicy(
            configuredConfig?.defaultPolicy ?: UpdatePolicy(),
        )
        is PolicySource.Explicit -> currentSource.policy
    }

    private fun syncStatusSnapshotPolicy() {
        statusSnapshot = statusSnapshot.copy(activePolicy = resolveActivePolicy())
    }

    /** Mirrors the real SDK: a custom store destination or disabled verification never asks Play. */
    private fun canFollowStore(context: Context): Boolean {
        val config = configuredConfig ?: PandaUpdateConfig()
        val policy = resolveActivePolicy()
        val targetPackageName = policy.customPackageName.trim()
            .ifBlank { config.customPackageNameForStore.trim() }
        return config.shouldVerifyStoreAvailability &&
            policy.customStoreUrl.isBlank() &&
            config.customStoreUrl.isBlank() &&
            (targetPackageName.isBlank() || targetPackageName == context.packageName.orEmpty())
    }

    private fun resolveOfferedVersionCode(context: Context): Long =
        if (canFollowStore(context)) storeVersionCode else FakeUpdateEvaluator.MIN_VERSION_CODE

    private fun trackStoreVersion(
        offeredVersionCode: Long,
        canAskStore: Boolean,
    ) {
        val isNewer = offeredVersionCode > installedVersionCode
        if (canAskStore) {
            storeReportedVersionCode = if (isNewer) offeredVersionCode else FakeUpdateEvaluator.MIN_VERSION_CODE
        }
        if (!isNewer || offeredVersionCode == lastTrackedTargetVersionCode) return
        lastTrackedTargetVersionCode = offeredVersionCode
        statusSnapshot = statusSnapshot.copy(
            appLaunchCount = FakeUpdateEvaluator.DEFAULT_APP_LAUNCH_COUNT,
            dismissCount = FakeUpdateEvaluator.DEFAULT_DISMISS_COUNT,
            isFlexibleUpdateDownloaded = false,
        )
    }

    private fun presentSimulatedDialog(
        context: Context,
        priorityMode: UpdatePriorityMode,
        targetVersionCode: Long,
        contentOverride: UpdateDialogContent?,
        onUpdateClicked: ((priorityMode: UpdatePriorityMode) -> Unit)?,
        onCancelled: (() -> Unit)?,
    ) {
        val effectiveContent = FakeUpdateEvaluator.resolveEffectiveContent(
            context = context,
            configuredConfig = configuredConfig,
            contentOverride = contentOverride,
            policy = resolveActivePolicy(),
            priorityMode = priorityMode,
        )
        val shownTimestamp = nowMillisProvider()
            .coerceAtLeast(FakeUpdateEvaluator.UNSET_TIMESTAMP_MILLIS)
        statusSnapshot = statusSnapshot.copy(lastShownAtMillis = shownTimestamp)
        lastShownContent = effectiveContent
        lastShownPriorityMode = priorityMode
        dialogSessionState = DialogSessionState.Showing(
            priorityMode = priorityMode,
            content = effectiveContent,
            onUpdateClicked = onUpdateClicked,
            onCancelled = onCancelled,
        )
        FakeUpdateEvaluator.invokeSafely { configuredConfig?.callbacks?.onDialogShown?.invoke(priorityMode) }
        trackAnalytics(
            suffix = "dialog_shown",
            params = mapOf(
                "priority_mode" to priorityMode.name.lowercase(Locale.ROOT),
                "latest_version_code" to targetVersionCode,
                "installed_version_code" to installedVersionCode.coerceAtLeast(FakeUpdateEvaluator.MIN_VERSION_CODE),
                "ui_mode" to resolveUiMode(),
            ),
        )
        recordAndDispatchEvent(
            UpdateEvent.Shown(
                priorityMode = priorityMode,
                targetVersionCode = targetVersionCode,
            ),
        )
    }

    private fun resolveUiMode(): String =
        if (activeDialogRenderer != null) UI_MODE_COMPOSE_RENDERER else UI_MODE_DEFAULT_XML

    private fun trackSkippedAnalytics(reason: UpdateSkipReason) {
        trackAnalytics(
            suffix = "skipped",
            params = mapOf("reason" to reason.name.lowercase(Locale.ROOT)),
        )
    }

    private fun trackStoreResultAnalytics() {
        trackAnalytics(
            suffix = "store_result",
            params = mapOf(
                "flow_type" to UpdateStoreFlowType.PLAY_STORE_LISTING.name.lowercase(Locale.ROOT),
                "is_success" to true,
            ),
        )
    }

    private fun trackErrorAnalytics(error: PandaKitError) {
        trackAnalytics(
            suffix = "error",
            params = mapOf(
                "error_code" to error.code.name.lowercase(Locale.ROOT),
                "message" to error.message,
            ),
        )
    }

    private fun trackAnalytics(
        suffix: String,
        params: Map<String, Any>,
    ) {
        val currentConfig = configuredConfig
        if (currentConfig?.isAnalyticsEnabled == false) return
        val prefix = currentConfig?.analyticsEventPrefix
            ?.trim()
            ?.ifBlank { PandaUpdateConfig.DEFAULT_ANALYTICS_PREFIX }
            ?: PandaUpdateConfig.DEFAULT_ANALYTICS_PREFIX
        PandaKitAnalytics.track(
            eventName = "${prefix}_$suffix",
            params = params,
        )
    }

    private fun recordAndDispatchEvent(event: UpdateEvent) {
        mutableRecordedEvents.add(event)
        FakeUpdateEvaluator.invokeSafely { configuredConfig?.listener?.onEvent(event) }
    }

    private sealed interface PolicySource {
        data object Default : PolicySource
        data class Explicit(val policy: UpdatePolicy) : PolicySource
    }

    private sealed interface DialogSessionState {
        data object Idle : DialogSessionState

        data class Showing(
            val priorityMode: UpdatePriorityMode,
            val content: UpdateDialogContent,
            val onUpdateClicked: ((priorityMode: UpdatePriorityMode) -> Unit)?,
            val onCancelled: (() -> Unit)?,
        ) : DialogSessionState
    }

    public companion object {
        public const val DEFAULT_INSTALLED_VERSION_CODE: Long = 1L
        private const val LAUNCH_INCREMENT_STEP: Int = 1
        private const val UI_MODE_DEFAULT_XML: String = "default_xml"
        private const val UI_MODE_COMPOSE_RENDERER: String = "compose_renderer"
    }
}
