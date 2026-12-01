package com.panda.kit.feedback.internal

import com.panda.kit.core.PandaKitAnalytics
import com.panda.kit.core.PandaKitError
import com.panda.kit.core.PandaKitLog
import com.panda.kit.feedback.FeedbackDismissSource
import com.panda.kit.feedback.FeedbackEvent
import com.panda.kit.feedback.FeedbackSubmission
import com.panda.kit.feedback.PandaFeedbackConfig
import java.util.Locale
import kotlin.coroutines.cancellation.CancellationException

internal object FeedbackAnalyticsTracker {
    private const val LOG_TAG: String = "PandaFeedbackAnalytics"

    internal const val UI_MODE_DEFAULT_XML: String = "default_xml"
    internal const val UI_MODE_CUSTOM_XML: String = "custom_xml"
    internal const val UI_MODE_COMPOSE_RENDERER: String = "compose_renderer"

    internal fun trackShown(
        config: PandaFeedbackConfig,
        ratingStars: Int?,
        reasonCount: Int,
        uiMode: String,
    ) {
        if (!config.isAnalyticsEnabled) return
        val params = LinkedHashMap<String, Any>(3).apply {
            put("reason_count", reasonCount)
            put("ui_mode", uiMode)
            if (ratingStars != null) {
                put("rating_stars", ratingStars)
            }
        }
        PandaKitAnalytics.track(
            eventName = "${config.analyticsEventPrefix}_shown",
            params = params,
        )
    }

    internal fun trackReasonToggled(
        config: PandaFeedbackConfig,
        reasonId: String,
        isSelected: Boolean,
    ) {
        if (!config.isAnalyticsEnabled) return
        PandaKitAnalytics.track(
            eventName = "${config.analyticsEventPrefix}_reason_toggled",
            params = mapOf(
                "reason_id" to reasonId,
                "is_selected" to isSelected,
            ),
        )
    }

    internal fun trackSubmitted(
        config: PandaFeedbackConfig,
        submission: FeedbackSubmission,
        uiMode: String,
    ) {
        if (!config.isAnalyticsEnabled) return
        val params = LinkedHashMap<String, Any>(5).apply {
            put("reason_count", submission.selectedReasonIds.size)
            put("has_message", submission.message.isNotBlank())
            put("include_device_info", submission.deviceMetadata != null)
            put("ui_mode", uiMode)
            submission.ratingStars?.let { stars -> put("rating_stars", stars) }
        }
        PandaKitAnalytics.track(
            eventName = "${config.analyticsEventPrefix}_submitted",
            params = params,
        )
    }

    internal fun trackDispatched(
        config: PandaFeedbackConfig,
        submissionId: String,
        destinationCount: Int,
        isSuccess: Boolean,
    ) {
        if (!config.isAnalyticsEnabled) return
        PandaKitAnalytics.track(
            eventName = "${config.analyticsEventPrefix}_dispatched",
            params = mapOf(
                "submission_id" to submissionId,
                "destination_count" to destinationCount,
                "is_success" to isSuccess,
            ),
        )
    }

    internal fun trackCancelled(
        config: PandaFeedbackConfig,
        ratingStars: Int?,
        source: FeedbackDismissSource,
        uiMode: String = UI_MODE_DEFAULT_XML,
    ) {
        if (!config.isAnalyticsEnabled) return
        val params = LinkedHashMap<String, Any>(3).apply {
            put("dismiss_source", source.name.lowercase(Locale.ROOT))
            put("ui_mode", uiMode)
            if (ratingStars != null) {
                put("rating_stars", ratingStars)
            }
        }
        PandaKitAnalytics.track(
            eventName = "${config.analyticsEventPrefix}_cancelled",
            params = params,
        )
    }

    internal fun trackDeviceInfoToggled(
        config: PandaFeedbackConfig,
        includeDeviceInfo: Boolean,
    ) {
        if (!config.isAnalyticsEnabled) return
        PandaKitAnalytics.track(
            eventName = "${config.analyticsEventPrefix}_device_info_toggled",
            params = mapOf("include_device_info" to includeDeviceInfo),
        )
    }

    internal fun trackSkipped(
        config: PandaFeedbackConfig,
        reason: String,
    ) {
        if (!config.isAnalyticsEnabled) return
        PandaKitAnalytics.track(
            eventName = "${config.analyticsEventPrefix}_skipped",
            params = mapOf("reason" to reason),
        )
    }

    internal fun trackError(
        config: PandaFeedbackConfig,
        error: PandaKitError,
    ) {
        if (!config.isAnalyticsEnabled) return
        PandaKitAnalytics.track(
            eventName = "${config.analyticsEventPrefix}_error",
            params = mapOf(
                "error_code" to error.code.name.lowercase(Locale.ROOT),
                "message" to error.message,
            ),
        )
    }

    internal fun emitListenerEventSafely(
        config: PandaFeedbackConfig,
        event: FeedbackEvent,
    ) {
        val listener = config.listener ?: return
        try {
            listener.onEvent(event)
        } catch (throwable: Throwable) {
            if (throwable is CancellationException) throw throwable
            PandaKitLog.warn(
                tag = LOG_TAG,
                message = "PandaFeedbackListener threw while handling event=$event.",
                throwable = throwable,
            )
        }
    }

    internal inline fun invokeCallbackSafely(
        callbackName: String,
        block: () -> Unit,
    ) {
        try {
            block()
        } catch (throwable: Throwable) {
            if (throwable is CancellationException) throw throwable
            PandaKitLog.warn(
                tag = LOG_TAG,
                message = "PandaFeedback callback '$callbackName' threw an exception.",
                throwable = throwable,
            )
        }
    }
}
