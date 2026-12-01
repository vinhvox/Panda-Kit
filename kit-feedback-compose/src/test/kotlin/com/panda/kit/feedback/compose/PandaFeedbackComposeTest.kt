package com.panda.kit.feedback.compose

import android.app.Activity
import android.content.Context
import com.panda.kit.core.PandaKitResult
import com.panda.kit.feedback.FeedbackDeviceMetadata
import com.panda.kit.feedback.FeedbackDialogContent
import com.panda.kit.feedback.FeedbackSubmission
import com.panda.kit.feedback.PandaFeedbackConfig
import com.panda.kit.feedback.PandaFeedbackController
import com.panda.kit.feedback.PandaFeedbackDialogRenderer
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class PandaFeedbackComposeTest {
    @Test
    fun `useDefaultComposeSheet sets renderer and clearDialogContent clears it to null`() {
        val fakeController = FakeFeedbackController()

        PandaFeedbackCompose.useDefaultComposeSheet(controller = fakeController)
        assertNotNull(fakeController.assignedRenderer)

        PandaFeedbackCompose.clearDialogContent(controller = fakeController)
        assertNull(fakeController.assignedRenderer)
    }

    private class FakeFeedbackController : PandaFeedbackController {
        var assignedRenderer: PandaFeedbackDialogRenderer? = null

        override fun configure(
            context: Context,
            config: PandaFeedbackConfig,
        ) = Unit

        override fun bindToPandaRate() = Unit

        override fun unbindFromPandaRate() = Unit

        override fun setDialogRenderer(
            renderer: PandaFeedbackDialogRenderer?,
        ) {
            assignedRenderer = renderer
        }

        override fun showDialog(
            activity: Activity,
            ratingStars: Int?,
            contentOverride: FeedbackDialogContent?,
            onSubmitted: ((submission: FeedbackSubmission) -> Unit)?,
            onCancelled: (() -> Unit)?,
        ): PandaKitResult<Boolean> = PandaKitResult.Success(true)

        override fun submitFeedback(
            context: Context,
            ratingStars: Int?,
            selectedReasonIds: List<String>,
            selectedReasonLabels: List<String>,
            message: String,
            includeDeviceInfo: Boolean,
        ): PandaKitResult<FeedbackSubmission> = PandaKitResult.Success(
            FeedbackSubmission(
                submissionId = "test-id",
                createdAtMillis = 0L,
                ratingStars = ratingStars,
                selectedReasonIds = selectedReasonIds,
                selectedReasonLabels = selectedReasonLabels,
                message = message,
                deviceMetadata = null,
            ),
        )

        override fun collectDeviceMetadata(
            context: Context,
        ): FeedbackDeviceMetadata = FeedbackDeviceMetadata(
            appPackageName = "com.panda.kit.test",
            appVersionName = "1.0.0",
            appVersionCode = 1L,
            deviceManufacturer = "Panda",
            deviceModel = "Test",
            androidRelease = "15",
            sdkInt = 35,
            totalRamMb = 4096L,
            availableRamMb = 2048L,
            freeStorageMb = 8192L,
            localeTag = "en-US",
        )

        override fun isDialogShowing(): Boolean = false
    }
}
