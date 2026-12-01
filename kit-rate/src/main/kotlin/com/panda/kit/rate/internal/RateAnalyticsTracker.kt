package com.panda.kit.rate.internal

import com.panda.kit.core.PandaKitAnalytics
import com.panda.kit.core.PandaKitError
import com.panda.kit.core.PandaKitLog
import com.panda.kit.rate.PandaRateConfig
import com.panda.kit.rate.RateDismissSource
import com.panda.kit.rate.RateEvent
import com.panda.kit.rate.RateSkipReason
import com.panda.kit.rate.StoreFlowType
import com.panda.kit.rate.StoreReviewMode
import java.util.Locale
import kotlin.coroutines.cancellation.CancellationException

internal object RateAnalyticsTracker {
    internal const val UI_MODE_DEFAULT_XML: String = "default_xml"
    internal const val UI_MODE_CUSTOM_XML: String = "custom_xml"
    internal const val UI_MODE_COMPOSE_RENDERER: String = "compose_renderer"

    private const val SUFFIX_SKIPPED: String = "skipped"
    private const val SUFFIX_DIALOG_SHOWN: String = "dialog_shown"
    private const val SUFFIX_STAR_CLICK: String = "star_click"
    private const val SUFFIX_SUBMIT_CLICK: String = "submit_click"
    private const val SUFFIX_CANCEL_CLICK: String = "cancel_click"
    private const val SUFFIX_STORE_RESULT: String = "store_result"
    private const val SUFFIX_LOW_RATING_INTERCEPTED: String = "low_rating_intercepted"
    private const val SUFFIX_ERROR: String = "error"

    private const val PARAM_REASON: String = "reason"
    private const val PARAM_INITIAL_STARS: String = "initial_stars"
    private const val PARAM_UI_MODE: String = "ui_mode"
    private const val PARAM_SELECTED_STARS: String = "selected_stars"
    private const val PARAM_PREVIOUS_STARS: String = "previous_stars"
    private const val PARAM_ROUTED_TO_STORE: String = "routed_to_store"
    private const val PARAM_STORE_MODE: String = "store_mode"
    private const val PARAM_DISMISS_SOURCE: String = "dismiss_source"
    private const val PARAM_DISMISS_COUNT: String = "dismiss_count"
    private const val PARAM_FLOW_TYPE: String = "flow_type"
    private const val PARAM_IS_SUCCESS: String = "is_success"
    private const val PARAM_ERROR_CODE: String = "error_code"
    private const val PARAM_MESSAGE: String = "message"

    private const val LOG_TAG: String = "PandaRateAnalytics"

    internal fun trackSkipped(
        config: PandaRateConfig,
        reason: RateSkipReason,
    ) {
        if (!config.isAnalyticsEnabled) return
        PandaKitAnalytics.track(
            eventName = resolveEventName(config = config, suffix = SUFFIX_SKIPPED),
            params = mapOf(
                PARAM_REASON to reason.name.lowercase(Locale.ROOT),
            ),
        )
    }

    internal fun trackDialogShown(
        config: PandaRateConfig,
        initialStars: Int,
        uiMode: String,
    ) {
        if (!config.isAnalyticsEnabled) return
        PandaKitAnalytics.track(
            eventName = resolveEventName(config = config, suffix = SUFFIX_DIALOG_SHOWN),
            params = mapOf(
                PARAM_INITIAL_STARS to initialStars,
                PARAM_UI_MODE to uiMode,
            ),
        )
    }

    internal fun trackStarClick(
        config: PandaRateConfig,
        selectedStars: Int,
        previousStars: Int,
        uiMode: String = UI_MODE_DEFAULT_XML,
    ) {
        if (!config.isAnalyticsEnabled) return
        PandaKitAnalytics.track(
            eventName = resolveEventName(config = config, suffix = SUFFIX_STAR_CLICK),
            params = mapOf(
                PARAM_SELECTED_STARS to selectedStars,
                PARAM_PREVIOUS_STARS to previousStars,
                PARAM_UI_MODE to uiMode,
            ),
        )
    }

    internal fun trackSubmitClick(
        config: PandaRateConfig,
        selectedStars: Int,
        isRoutedToStore: Boolean,
        storeMode: StoreReviewMode,
        uiMode: String,
    ) {
        if (!config.isAnalyticsEnabled) return
        PandaKitAnalytics.track(
            eventName = resolveEventName(config = config, suffix = SUFFIX_SUBMIT_CLICK),
            params = mapOf(
                PARAM_SELECTED_STARS to selectedStars,
                PARAM_ROUTED_TO_STORE to isRoutedToStore,
                PARAM_STORE_MODE to storeMode.name.lowercase(Locale.ROOT),
                PARAM_UI_MODE to uiMode,
            ),
        )
    }

    internal fun trackCancelClick(
        config: PandaRateConfig,
        selectedStars: Int,
        dismissSource: RateDismissSource,
        dismissCount: Int,
        uiMode: String,
    ) {
        if (!config.isAnalyticsEnabled) return
        PandaKitAnalytics.track(
            eventName = resolveEventName(config = config, suffix = SUFFIX_CANCEL_CLICK),
            params = mapOf(
                PARAM_SELECTED_STARS to selectedStars,
                PARAM_DISMISS_SOURCE to dismissSource.name.lowercase(Locale.ROOT),
                PARAM_DISMISS_COUNT to dismissCount,
                PARAM_UI_MODE to uiMode,
            ),
        )
    }

    internal fun trackStoreResult(
        config: PandaRateConfig,
        flowType: StoreFlowType,
        isSuccess: Boolean,
    ) {
        if (!config.isAnalyticsEnabled) return
        PandaKitAnalytics.track(
            eventName = resolveEventName(config = config, suffix = SUFFIX_STORE_RESULT),
            params = mapOf(
                PARAM_FLOW_TYPE to flowType.name.lowercase(Locale.ROOT),
                PARAM_IS_SUCCESS to isSuccess,
            ),
        )
    }

    internal fun trackLowRatingIntercepted(
        config: PandaRateConfig,
        selectedStars: Int,
        uiMode: String,
    ) {
        if (!config.isAnalyticsEnabled) return
        PandaKitAnalytics.track(
            eventName = resolveEventName(config = config, suffix = SUFFIX_LOW_RATING_INTERCEPTED),
            params = mapOf(
                PARAM_SELECTED_STARS to selectedStars,
                PARAM_UI_MODE to uiMode,
            ),
        )
    }

    internal fun trackError(
        config: PandaRateConfig,
        error: PandaKitError,
    ) {
        if (!config.isAnalyticsEnabled) return
        PandaKitAnalytics.track(
            eventName = resolveEventName(config = config, suffix = SUFFIX_ERROR),
            params = mapOf(
                PARAM_ERROR_CODE to error.code.name.lowercase(Locale.ROOT),
                PARAM_MESSAGE to error.message,
            ),
        )
    }

    internal fun notifyStoreFlowFinished(
        config: PandaRateConfig,
        flowType: StoreFlowType,
        isSuccess: Boolean,
    ) {
        invokeCallbackSafely(callbackName = "onStoreFlowFinished") {
            config.callbacks.onStoreFlowFinished?.invoke(flowType, isSuccess)
        }
        trackStoreResult(
            config = config,
            flowType = flowType,
            isSuccess = isSuccess,
        )
    }

    internal fun invokeCallbackSafely(
        callbackName: String,
        block: () -> Unit,
    ) {
        try {
            block()
        } catch (throwable: Throwable) {
            if (throwable is CancellationException) throw throwable
            PandaKitLog.warn(
                tag = LOG_TAG,
                message = "Host $callbackName callback threw an exception.",
                throwable = throwable,
            )
        }
    }

    internal fun invokeBooleanCallbackSafely(
        callbackName: String,
        block: () -> Boolean,
    ): Boolean = try {
        block()
    } catch (throwable: Throwable) {
        if (throwable is CancellationException) throw throwable
        PandaKitLog.warn(
            tag = LOG_TAG,
            message = "Host $callbackName callback threw an exception; defaulting to false.",
            throwable = throwable,
        )
        false
    }

    internal fun emitListenerEventSafely(
        config: PandaRateConfig,
        event: RateEvent,
    ) {
        val listener = config.listener ?: return
        try {
            listener.onEvent(event)
        } catch (throwable: Throwable) {
            if (throwable is CancellationException) throw throwable
            PandaKitLog.warn(
                tag = LOG_TAG,
                message = "PandaRateListener threw an exception for event $event.",
                throwable = throwable,
            )
        }
    }

    private fun resolveEventName(
        config: PandaRateConfig,
        suffix: String,
    ): String {
        val sanitizedPrefix = config.analyticsEventPrefix.trim().ifBlank {
            PandaRateConfig.DEFAULT_ANALYTICS_PREFIX
        }
        return "${sanitizedPrefix}_$suffix"
    }
}
