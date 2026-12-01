package com.panda.kit.feedback

import android.app.Activity
import android.content.Context
import androidx.annotation.Keep
import com.panda.kit.core.PandaKit
import com.panda.kit.core.PandaKitResult
import com.panda.kit.core.PandaLowRatingHandler
import com.panda.kit.core.safePandaCatching
import com.panda.kit.feedback.internal.FeedbackAnalyticsTracker
import com.panda.kit.feedback.internal.FeedbackDeviceCollector
import com.panda.kit.feedback.internal.FeedbackStore
import com.panda.kit.feedback.internal.FeedbackWebhookDispatcher
import com.panda.kit.feedback.ui.PandaFeedbackDialogController
import java.util.UUID

@Keep
public object PandaFeedback : PandaFeedbackController {
    private val store: FeedbackStore = FeedbackStore()
    private val dialogController: PandaFeedbackDialogController = PandaFeedbackDialogController(store)
    private val lowRatingHandler: PandaLowRatingHandler = PandaLowRatingHandler { activity, selectedStars ->
        showFromLowRating(activity = activity, selectedStars = selectedStars)
    }

    public override fun configure(
        context: Context,
        config: PandaFeedbackConfig,
    ): Unit {
        store.updateConfig(config)
        if (config.bindToPandaRate) {
            bindToPandaRate()
        } else {
            unbindFromPandaRate()
        }
    }

    public override fun bindToPandaRate(): Unit {
        PandaKit.setLowRatingHandler(lowRatingHandler)
    }

    public override fun unbindFromPandaRate(): Unit {
        PandaKit.clearLowRatingHandlerIfMatches(lowRatingHandler)
    }

    public override fun setDialogRenderer(
        renderer: PandaFeedbackDialogRenderer?,
    ): Unit {
        store.setDialogRenderer(renderer)
    }

    public override fun showDialog(
        activity: Activity,
        ratingStars: Int?,
        contentOverride: FeedbackDialogContent?,
        onSubmitted: ((submission: FeedbackSubmission) -> Unit)?,
        onCancelled: (() -> Unit)?,
    ): PandaKitResult<Boolean> = dialogController.show(
        activity = activity,
        config = store.readConfig(),
        ratingStars = ratingStars,
        contentOverride = contentOverride,
        onSubmitted = onSubmitted,
        onCancelled = onCancelled,
    )

    public override fun submitFeedback(
        context: Context,
        ratingStars: Int?,
        selectedReasonIds: List<String>,
        selectedReasonLabels: List<String>,
        message: String,
        includeDeviceInfo: Boolean,
    ): PandaKitResult<FeedbackSubmission> = safePandaCatching {
        val config = store.readConfig()
        val deviceMetadata = if (includeDeviceInfo) {
            FeedbackDeviceCollector.collect(context = context, config = config)
        } else {
            null
        }
        val customMetadata = FeedbackDeviceCollector.collectCustomMetadata(
            context = context,
            config = config,
        )
        val submission = FeedbackSubmission(
            submissionId = UUID.randomUUID().toString(),
            createdAtMillis = System.currentTimeMillis(),
            ratingStars = ratingStars,
            selectedReasonIds = selectedReasonIds.toList(),
            selectedReasonLabels = selectedReasonLabels.toList(),
            message = message.trim(),
            deviceMetadata = deviceMetadata,
            customMetadata = customMetadata,
        )
        FeedbackAnalyticsTracker.invokeCallbackSafely(callbackName = "callbacks.onSubmitted") {
            config.callbacks.onSubmitted?.invoke(submission)
        }
        FeedbackAnalyticsTracker.trackSubmitted(
            config = config,
            submission = submission,
            uiMode = "programmatic",
        )
        FeedbackAnalyticsTracker.emitListenerEventSafely(
            config = config,
            event = FeedbackEvent.Submitted(submission),
        )
        FeedbackWebhookDispatcher.dispatchAsync(
            config = config,
            submission = submission,
        )
        submission
    }

    public override fun collectDeviceMetadata(
        context: Context,
    ): FeedbackDeviceMetadata = FeedbackDeviceCollector.collect(
        context = context,
        config = store.readConfig(),
    )

    public override fun isDialogShowing(): Boolean = dialogController.isDialogShowing()
}
