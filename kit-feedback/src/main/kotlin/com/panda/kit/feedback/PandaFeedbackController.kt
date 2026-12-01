package com.panda.kit.feedback

import android.app.Activity
import android.content.Context
import com.panda.kit.core.PandaKitResult

public interface PandaFeedbackController {
    public fun configure(
        context: Context,
        config: PandaFeedbackConfig,
    )

    public fun configure(
        context: Context,
        block: PandaFeedbackConfig.Builder.() -> Unit,
    ) {
        configure(context = context, config = pandaFeedbackConfig(block))
    }

    public fun bindToPandaRate()

    public fun unbindFromPandaRate()

    public fun setDialogRenderer(
        renderer: PandaFeedbackDialogRenderer?,
    )

    public fun showDialog(
        activity: Activity,
        ratingStars: Int? = null,
        contentOverride: FeedbackDialogContent? = null,
        onSubmitted: ((submission: FeedbackSubmission) -> Unit)? = null,
        onCancelled: (() -> Unit)? = null,
    ): PandaKitResult<Boolean>

    public fun showFromLowRating(
        activity: Activity,
        selectedStars: Int,
    ) {
        showDialog(
            activity = activity,
            ratingStars = selectedStars,
        )
    }

    public fun submitFeedback(
        context: Context,
        ratingStars: Int? = null,
        selectedReasonIds: List<String> = emptyList(),
        selectedReasonLabels: List<String> = emptyList(),
        message: String = "",
        includeDeviceInfo: Boolean = true,
    ): PandaKitResult<FeedbackSubmission>

    public fun collectDeviceMetadata(
        context: Context,
    ): FeedbackDeviceMetadata

    public fun isDialogShowing(): Boolean
}
