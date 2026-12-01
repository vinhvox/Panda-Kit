package com.panda.kit.rate.testing

import android.app.Activity
import android.content.Context
import com.panda.kit.core.PandaKit
import com.panda.kit.core.PandaKitAnalytics
import com.panda.kit.core.PandaKitError
import com.panda.kit.core.PandaKitResult
import com.panda.kit.rate.PandaRateConfig
import com.panda.kit.rate.PandaRateController
import com.panda.kit.rate.PandaRateDialogRenderer
import com.panda.kit.rate.RateDialogContent
import com.panda.kit.rate.RateDismissSource
import com.panda.kit.rate.RateEvent
import com.panda.kit.rate.RateSkipReason
import com.panda.kit.rate.RateStatusSnapshot
import com.panda.kit.rate.StoreFlowType
import com.panda.kit.rate.StoreReviewMode
import java.util.Locale

public class FakePandaRate(
    public var nowMillisProvider: () -> Long = { System.currentTimeMillis() },
) : PandaRateController {
    private val mutableRecordedEvents: MutableList<RateEvent> = mutableListOf()
    private var statusSnapshot: RateStatusSnapshot = FakeRateEvaluator.createInitialSnapshot()
    private var dialogSessionState: DialogSessionState = DialogSessionState.Idle
    private var activeDialogRenderer: PandaRateDialogRenderer? = null

    public var configuredConfig: PandaRateConfig? = null
        private set

    public val dialogRenderer: PandaRateDialogRenderer?
        get() = activeDialogRenderer

    public var isEnabled: Boolean
        get() = statusSnapshot.isEnabled
        set(value) {
            statusSnapshot = statusSnapshot.copy(isEnabled = value)
        }

    public var hasRatedFlag: Boolean
        get() = statusSnapshot.hasRated
        set(value) {
            statusSnapshot = statusSnapshot.copy(hasRated = value)
        }

    public var lastSubmittedStars: Int
        get() = statusSnapshot.lastSubmittedStars
        set(value) {
            statusSnapshot = statusSnapshot.copy(lastSubmittedStars = value)
        }

    public var dismissCount: Int
        get() = statusSnapshot.dismissCount
        set(value) {
            statusSnapshot = statusSnapshot.copy(
                dismissCount = value.coerceAtLeast(FakeRateEvaluator.DEFAULT_DISMISS_COUNT),
            )
        }

    public var lastShownAtMillis: Long
        get() = statusSnapshot.lastShownAtMillis
        set(value) {
            statusSnapshot = statusSnapshot.copy(
                lastShownAtMillis = value.coerceAtLeast(FakeRateEvaluator.UNSET_TIMESTAMP_MILLIS),
            )
        }

    public var showDialogCallCount: Int = 0
        private set

    public var showIfEligibleCallCount: Int = 0
        private set

    public var openPlayStoreCallCount: Int = 0
        private set

    public val recordedEvents: List<RateEvent>
        get() = mutableRecordedEvents.toList()

    public var forcedError: PandaKitError? = null

    public var lastShownContent: RateDialogContent? = null
        private set

    public var lastResolvedLocale: Locale? = null
        private set

    public override fun configure(
        context: Context,
        config: PandaRateConfig,
    ) {
        configuredConfig = config
    }

    public override fun setDialogRenderer(
        renderer: PandaRateDialogRenderer?,
    ) {
        activeDialogRenderer = renderer
    }

    public override fun showDialog(
        activity: Activity,
        contentOverride: RateDialogContent?,
        onSubmitted: ((selectedStars: Int) -> Unit)?,
        onCancelled: (() -> Unit)?,
    ): PandaKitResult<Boolean> {
        showDialogCallCount += COUNT_INCREMENT_STEP
        failIfForcedError()?.let { failure -> return failure }

        if (!FakeRateEvaluator.isActivityUsable(activity)) {
            trackSkippedAnalytics(RateSkipReason.ACTIVITY_NOT_READY)
            recordAndDispatchEvent(RateEvent.Skipped(RateSkipReason.ACTIVITY_NOT_READY))
            return PandaKitResult.Success(false)
        }

        if (dialogSessionState is DialogSessionState.Showing) {
            trackSkippedAnalytics(RateSkipReason.DIALOG_ALREADY_SHOWING)
            recordAndDispatchEvent(RateEvent.Skipped(RateSkipReason.DIALOG_ALREADY_SHOWING))
            return PandaKitResult.Success(false)
        }

        presentSimulatedDialog(
            activity = activity,
            contentOverride = contentOverride,
            onSubmitted = onSubmitted,
            onCancelled = onCancelled,
        )
        return PandaKitResult.Success(true)
    }

    public override fun showIfEligible(
        activity: Activity,
        contentOverride: RateDialogContent?,
        onSubmitted: ((selectedStars: Int) -> Unit)?,
        onCancelled: (() -> Unit)?,
    ): PandaKitResult<Boolean> {
        showIfEligibleCallCount += COUNT_INCREMENT_STEP
        failIfForcedError()?.let { failure -> return failure }

        if (!FakeRateEvaluator.isActivityUsable(activity)) {
            trackSkippedAnalytics(RateSkipReason.ACTIVITY_NOT_READY)
            recordAndDispatchEvent(RateEvent.Skipped(RateSkipReason.ACTIVITY_NOT_READY))
            return PandaKitResult.Success(false)
        }

        val skipReason = FakeRateEvaluator.evaluateSkipReason(
            statusSnapshot = statusSnapshot,
            configuredConfig = configuredConfig,
            nowMillis = nowMillisProvider(),
            isDialogShowing = dialogSessionState is DialogSessionState.Showing,
        )
        if (skipReason != null) {
            trackSkippedAnalytics(skipReason)
            recordAndDispatchEvent(RateEvent.Skipped(skipReason))
            return PandaKitResult.Success(false)
        }

        presentSimulatedDialog(
            activity = activity,
            contentOverride = contentOverride,
            onSubmitted = onSubmitted,
            onCancelled = onCancelled,
        )
        return PandaKitResult.Success(true)
    }

    public override fun openPlayStoreListing(
        context: Context,
    ): PandaKitResult<Unit> {
        failIfForcedError()?.let { failure -> return failure }

        openPlayStoreCallCount += COUNT_INCREMENT_STEP
        val currentConfig = configuredConfig
        FakeRateEvaluator.invokeSafely { currentConfig?.onBeforeExternalFlow?.invoke() }
        FakeRateEvaluator.invokeSafely {
            currentConfig?.callbacks?.onStoreFlowFinished?.invoke(
                StoreFlowType.PLAY_STORE_LISTING,
                true,
            )
        }
        trackAnalytics(
            suffix = "store_result",
            params = mapOf(
                "flow_type" to StoreFlowType.PLAY_STORE_LISTING.name.lowercase(Locale.ROOT),
                "is_success" to true,
            ),
        )
        return PandaKitResult.Success(Unit)
    }

    public override fun setEnabled(
        context: Context,
        isEnabled: Boolean,
    ) {
        this.isEnabled = isEnabled
    }

    public override fun readStatus(
        context: Context,
    ): RateStatusSnapshot = statusSnapshot

    public override fun hasRated(
        context: Context,
    ): Boolean = statusSnapshot.hasRated

    public override fun resetState(
        context: Context,
    ) {
        statusSnapshot = FakeRateEvaluator.createInitialSnapshot(isEnabled = true)
        dialogSessionState = DialogSessionState.Idle
        lastShownContent = null
        lastResolvedLocale = null
    }

    public fun simulateUserStarChange(stars: Int) {
        val clampedStars = stars.coerceIn(RateDialogContent.MIN_STARS, RateDialogContent.MAX_STARS)
        val activeSession = dialogSessionState as? DialogSessionState.Showing
        val previousStars = activeSession?.selectedStars ?: resolveFallbackInitialStars()

        if (activeSession != null) {
            dialogSessionState = activeSession.copy(selectedStars = clampedStars)
        }

        val currentConfig = configuredConfig
        FakeRateEvaluator.invokeSafely {
            currentConfig?.callbacks?.onStarClicked?.invoke(clampedStars, previousStars)
        }
        trackAnalytics(
            suffix = "star_click",
            params = mapOf(
                "selected_stars" to clampedStars,
                "previous_stars" to previousStars,
                "ui_mode" to resolveUiMode(),
            ),
        )
        recordAndDispatchEvent(RateEvent.StarChanged(selectedStars = clampedStars))
    }

    public fun simulateUserSubmit(stars: Int) {
        val clampedStars = stars.coerceIn(RateDialogContent.MIN_STARS, RateDialogContent.MAX_STARS)
        val activeSession = dialogSessionState as? DialogSessionState.Showing
        dialogSessionState = DialogSessionState.Idle

        statusSnapshot = statusSnapshot.copy(
            hasRated = true,
            lastSubmittedStars = clampedStars,
        )

        val effectiveConfig = configuredConfig ?: PandaRateConfig()
        val effectiveMinStars = effectiveConfig.minStarsForStoreReview.coerceIn(
            RateDialogContent.MIN_STARS,
            RateDialogContent.MAX_STARS,
        )
        val effectiveStoreReviewMode = effectiveConfig.storeReviewMode
        val meetsStoreThreshold = clampedStars >= effectiveMinStars
        val willRouteToStore = meetsStoreThreshold &&
            effectiveStoreReviewMode != StoreReviewMode.CALLBACK_ONLY

        FakeRateEvaluator.invokeSafely { activeSession?.onSubmitted?.invoke(clampedStars) }
        val isConsumedByHost = FakeRateEvaluator.invokeBooleanSafely {
            effectiveConfig.callbacks.onRateClicked?.invoke(clampedStars, willRouteToStore) == true
        }
        val isRoutedToStoreReview = willRouteToStore && !isConsumedByHost
        val currentUiMode = resolveUiMode()

        trackAnalytics(
            suffix = "submit_click",
            params = mapOf(
                "selected_stars" to clampedStars,
                "routed_to_store" to isRoutedToStoreReview,
                "store_mode" to effectiveStoreReviewMode.name.lowercase(Locale.ROOT),
                "ui_mode" to currentUiMode,
            ),
        )
        recordAndDispatchEvent(
            RateEvent.Submitted(
                selectedStars = clampedStars,
                isRoutedToStoreReview = isRoutedToStoreReview,
            ),
        )

        if (!isConsumedByHost) {
            if (isRoutedToStoreReview) {
                FakeRateEvaluator.invokeSafely { effectiveConfig.onBeforeExternalFlow?.invoke() }
                if (effectiveStoreReviewMode == StoreReviewMode.PLAY_STORE_DIRECT) {
                    openPlayStoreCallCount += COUNT_INCREMENT_STEP
                    FakeRateEvaluator.invokeSafely {
                        effectiveConfig.callbacks.onStoreFlowFinished?.invoke(
                            StoreFlowType.PLAY_STORE_LISTING,
                            true,
                        )
                    }
                    trackAnalytics(
                        suffix = "store_result",
                        params = mapOf(
                            "flow_type" to StoreFlowType.PLAY_STORE_LISTING.name.lowercase(Locale.ROOT),
                            "is_success" to true,
                        ),
                    )
                } else if (effectiveStoreReviewMode == StoreReviewMode.IN_APP_REVIEW_THEN_STORE) {
                    FakeRateEvaluator.invokeSafely {
                        effectiveConfig.callbacks.onStoreFlowFinished?.invoke(
                            StoreFlowType.IN_APP_REVIEW,
                            true,
                        )
                    }
                    trackAnalytics(
                        suffix = "store_result",
                        params = mapOf(
                            "flow_type" to StoreFlowType.IN_APP_REVIEW.name.lowercase(Locale.ROOT),
                            "is_success" to true,
                        ),
                    )
                }
            } else if (!meetsStoreThreshold) {
                trackAnalytics(
                    suffix = "low_rating_intercepted",
                    params = mapOf(
                        "selected_stars" to clampedStars,
                        "ui_mode" to currentUiMode,
                    ),
                )
                FakeRateEvaluator.invokeSafely { effectiveConfig.onLowRatingFeedback?.invoke(clampedStars) }
                if (activeSession != null) {
                    if (effectiveConfig.onLowRatingWithActivity != null) {
                        FakeRateEvaluator.invokeSafely {
                            effectiveConfig.onLowRatingWithActivity?.invoke(activeSession.activity, clampedStars)
                        }
                    } else {
                        PandaKit.invokeLowRatingHandlerSafely(
                            activity = activeSession.activity,
                            selectedStars = clampedStars,
                        )
                    }
                }
            }
        }
    }

    public fun simulateUserCancel(
        dismissSource: RateDismissSource = RateDismissSource.CANCEL_BUTTON,
    ) {
        val activeSession = dialogSessionState as? DialogSessionState.Showing
        val currentStars = activeSession?.selectedStars ?: resolveFallbackInitialStars()
        dialogSessionState = DialogSessionState.Idle

        val updatedDismissCount = statusSnapshot.dismissCount + COUNT_INCREMENT_STEP
        statusSnapshot = statusSnapshot.copy(dismissCount = updatedDismissCount)

        val currentConfig = configuredConfig
        FakeRateEvaluator.invokeSafely { activeSession?.onCancelled?.invoke() }
        FakeRateEvaluator.invokeSafely {
            currentConfig?.callbacks?.onCancelClicked?.invoke(
                dismissSource,
                currentStars,
                updatedDismissCount,
            )
        }
        recordAndDispatchEvent(
            RateEvent.Cancelled(
                dismissCount = updatedDismissCount,
                dismissSource = dismissSource,
            ),
        )
        trackAnalytics(
            suffix = "cancel_click",
            params = mapOf(
                "selected_stars" to currentStars,
                "dismiss_source" to dismissSource.name.lowercase(Locale.ROOT),
                "dismiss_count" to updatedDismissCount,
                "ui_mode" to resolveUiMode(),
            ),
        )
    }

    public fun reset() {
        configuredConfig = null
        activeDialogRenderer = null
        statusSnapshot = FakeRateEvaluator.createInitialSnapshot()
        dialogSessionState = DialogSessionState.Idle
        showDialogCallCount = 0
        showIfEligibleCallCount = 0
        openPlayStoreCallCount = 0
        mutableRecordedEvents.clear()
        forcedError = null
        lastShownContent = null
        lastResolvedLocale = null
    }

    private fun failIfForcedError(): PandaKitResult.Failure? {
        val activeError = forcedError ?: return null
        trackAnalytics(
            suffix = "error",
            params = mapOf(
                "error_code" to activeError.code.name.lowercase(Locale.ROOT),
                "message" to activeError.message,
            ),
        )
        recordAndDispatchEvent(RateEvent.Error(activeError))
        return PandaKitResult.Failure(activeError)
    }

    private fun resolveFallbackInitialStars(): Int {
        val rawInitialStars = configuredConfig?.defaultContent?.initialSelectedStars
            ?: RateDialogContent.DEFAULT_INITIAL_STARS
        return rawInitialStars.coerceIn(
            RateDialogContent.UNSELECTED_STARS,
            RateDialogContent.MAX_STARS,
        )
    }

    private fun presentSimulatedDialog(
        activity: Activity,
        contentOverride: RateDialogContent?,
        onSubmitted: ((selectedStars: Int) -> Unit)?,
        onCancelled: (() -> Unit)?,
    ) {
        val presentation = FakeRateEvaluator.resolvePresentation(
            context = activity,
            configuredConfig = configuredConfig,
            contentOverride = contentOverride,
        )
        val effectiveContent = presentation.content
        val initialStars = effectiveContent.initialSelectedStars.coerceIn(
            RateDialogContent.UNSELECTED_STARS,
            RateDialogContent.MAX_STARS,
        )
        val shownTimestamp = nowMillisProvider()
            .coerceAtLeast(FakeRateEvaluator.UNSET_TIMESTAMP_MILLIS)
        statusSnapshot = statusSnapshot.copy(lastShownAtMillis = shownTimestamp)
        lastShownContent = effectiveContent
        lastResolvedLocale = presentation.resolvedLocale
        dialogSessionState = DialogSessionState.Showing(
            activity = activity,
            content = effectiveContent,
            selectedStars = initialStars,
            onSubmitted = onSubmitted,
            onCancelled = onCancelled,
        )
        val currentConfig = configuredConfig
        FakeRateEvaluator.invokeSafely { currentConfig?.callbacks?.onDialogShown?.invoke() }
        trackAnalytics(
            suffix = "dialog_shown",
            params = mapOf(
                "initial_stars" to initialStars,
                "ui_mode" to resolveUiMode(),
            ),
        )
        recordAndDispatchEvent(RateEvent.Shown)
    }

    private fun resolveUiMode(): String =
        if (activeDialogRenderer != null) UI_MODE_COMPOSE_RENDERER else UI_MODE_DEFAULT_XML

    private fun trackSkippedAnalytics(reason: RateSkipReason) {
        trackAnalytics(
            suffix = "skipped",
            params = mapOf(
                "reason" to reason.name.lowercase(Locale.ROOT),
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
            ?.ifBlank { PandaRateConfig.DEFAULT_ANALYTICS_PREFIX }
            ?: PandaRateConfig.DEFAULT_ANALYTICS_PREFIX
        PandaKitAnalytics.track(
            eventName = "${prefix}_$suffix",
            params = params,
        )
    }

    private fun recordAndDispatchEvent(event: RateEvent) {
        mutableRecordedEvents.add(event)
        val currentConfig = configuredConfig
        FakeRateEvaluator.invokeSafely { currentConfig?.listener?.onEvent(event) }
    }

    private sealed interface DialogSessionState {
        data object Idle : DialogSessionState

        data class Showing(
            val activity: Activity,
            val content: RateDialogContent,
            val selectedStars: Int,
            val onSubmitted: ((selectedStars: Int) -> Unit)?,
            val onCancelled: (() -> Unit)?,
        ) : DialogSessionState
    }

    private companion object {
        private const val COUNT_INCREMENT_STEP: Int = 1
        private const val UI_MODE_DEFAULT_XML: String = "default_xml"
        private const val UI_MODE_COMPOSE_RENDERER: String = "compose_renderer"
    }
}
