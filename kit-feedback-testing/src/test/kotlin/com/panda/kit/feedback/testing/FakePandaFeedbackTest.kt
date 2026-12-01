package com.panda.kit.feedback.testing

import android.app.Activity
import android.content.ContextWrapper
import android.view.View
import com.panda.kit.core.PandaKit
import com.panda.kit.core.PandaKitAnalytics
import com.panda.kit.core.PandaKitError
import com.panda.kit.core.PandaKitEventTracker
import com.panda.kit.core.PandaKitResult
import com.panda.kit.feedback.BuiltInFeedbackReason
import com.panda.kit.feedback.FeedbackDismissSource
import com.panda.kit.feedback.FeedbackEvent
import com.panda.kit.feedback.FeedbackReasonOption
import com.panda.kit.feedback.FeedbackSubmission
import com.panda.kit.feedback.FeedbackUiActions
import com.panda.kit.feedback.FeedbackUiState
import com.panda.kit.feedback.PandaFeedbackCallbacks
import com.panda.kit.feedback.PandaFeedbackDialogRenderer
import com.panda.kit.feedback.pandaFeedbackConfig
import com.panda.kit.rate.StoreReviewMode
import com.panda.kit.rate.pandaRateConfig
import com.panda.kit.rate.testing.FakePandaRate
import kotlinx.coroutines.flow.StateFlow
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

public class FakePandaFeedbackTest {
    private var simulatedClockMillis: Long = INITIAL_CLOCK_MILLIS
    private lateinit var fakeRate: FakePandaRate
    private lateinit var fakeFeedback: FakePandaFeedback
    private lateinit var stubContext: ContextWrapper
    private lateinit var stubActivity: Activity

    @Before
    public fun setUp() {
        PandaKit.reset()
        simulatedClockMillis = INITIAL_CLOCK_MILLIS
        fakeRate = FakePandaRate(nowMillisProvider = { simulatedClockMillis })
        fakeFeedback = FakePandaFeedback(nowMillisProvider = { simulatedClockMillis })
        stubContext = ContextWrapper(null)
        stubActivity = Activity()
    }

    @After
    public fun tearDown() {
        fakeFeedback.reset()
        fakeRate.reset()
        PandaKit.reset()
    }

    @Test
    public fun `end to end low rating on FakePandaRate automatically opens FakePandaFeedback and records submission`() {
        val listenerEvents = mutableListOf<FeedbackEvent>()
        val callbackSubmissions = mutableListOf<FeedbackSubmission>()
        val dispatchedIds = mutableListOf<String>()

        fakeRate.configure(
            context = stubContext,
            config = pandaRateConfig {
                minStarsForStoreReview = 4
                storeReviewMode = StoreReviewMode.IN_APP_REVIEW_THEN_STORE
            },
        )
        fakeFeedback.configure(
            context = stubContext,
            config = pandaFeedbackConfig {
                bindToPandaRate = true
                slack("https://hooks.slack.com/services/test")
                callbacks = PandaFeedbackCallbacks(
                    onSubmitted = { submission -> callbackSubmissions.add(submission) },
                    onDispatchFinished = { submissionId, isSuccess ->
                        if (isSuccess) {
                            dispatchedIds.add(submissionId)
                        }
                    },
                )
                onEvent { event -> listenerEvents.add(event) }
            },
        )

        val rateShowResult = fakeRate.showDialog(activity = stubActivity)
        assertEquals(PandaKitResult.Success(true), rateShowResult)

        fakeRate.simulateUserSubmit(stars = 2)

        assertTrue(fakeFeedback.isDialogShowing())
        assertTrue(fakeFeedback.isDialogShowingState)
        assertEquals(1, fakeFeedback.shownCount)
        assertEquals(2, fakeFeedback.lastShownRatingStars)
        assertEquals(0, fakeRate.openPlayStoreCallCount)

        fakeFeedback.simulateUserToggleReason(BuiltInFeedbackReason.SLOW_OR_LAG.reasonId)
        fakeFeedback.simulateUserToggleReason(BuiltInFeedbackReason.TOO_MANY_ADS.reasonId)
        fakeFeedback.simulateUserMessage("App lags when opening export screen")

        assertEquals(
            listOf(
                BuiltInFeedbackReason.SLOW_OR_LAG.reasonId,
                BuiltInFeedbackReason.TOO_MANY_ADS.reasonId,
            ),
            fakeFeedback.selectedReasonIds,
        )
        assertEquals("App lags when opening export screen", fakeFeedback.currentMessage)

        val submitResult = fakeFeedback.simulateUserSubmit()
        assertTrue(submitResult is PandaKitResult.Success)
        val submission = (submitResult as PandaKitResult.Success).value

        assertFalse(fakeFeedback.isDialogShowing())
        assertEquals(2, submission.ratingStars)
        assertEquals(
            listOf("slow_or_lag", "too_many_ads"),
            submission.selectedReasonIds,
        )
        assertEquals("App lags when opening export screen", submission.message)
        assertNotNull(submission.deviceMetadata)
        assertEquals(listOf(submission), fakeFeedback.recordedSubmissions)
        assertEquals(listOf(submission), callbackSubmissions)
        assertEquals(listOf(submission.submissionId), dispatchedIds)

        assertTrue(listenerEvents.any { it is FeedbackEvent.Submitted && it.submission == submission })
        assertTrue(
            listenerEvents.any {
                it is FeedbackEvent.Dispatched &&
                    it.submissionId == submission.submissionId &&
                    it.destinationCount == 1 &&
                    it.isSuccess
            },
        )
        assertEquals(fakeFeedback.emittedEvents, listenerEvents)
    }

    @Test
    public fun `unbindFromPandaRate stops auto-popup on low rating`() {
        fakeRate.configure(
            context = stubContext,
            config = pandaRateConfig {
                minStarsForStoreReview = 4
            },
        )
        fakeFeedback.configure(
            context = stubContext,
            config = pandaFeedbackConfig {
                bindToPandaRate = true
            },
        )

        fakeFeedback.unbindFromPandaRate()

        fakeRate.showDialog(activity = stubActivity)
        fakeRate.simulateUserSubmit(stars = 1)

        assertFalse(fakeFeedback.isDialogShowing())
        assertEquals(0, fakeFeedback.shownCount)
        assertNull(fakeFeedback.lastShownRatingStars)
    }

    @Test
    public fun `submitFeedback records submission with resolved labels and optional device info`() {
        fakeFeedback.configure(
            context = stubContext,
            config = pandaFeedbackConfig {
                bindToPandaRate = false
                reasonOptions = listOf(
                    FeedbackReasonOption(id = "bug", label = "Bug or Crash"),
                    FeedbackReasonOption(id = "ui", label = "Hard to use"),
                )
                customMetadataProvider = { mapOf("tier" to "pro") }
                telegram(botToken = "token", chatId = "chat")
                discord(webhookUrl = "https://discord.com/api/webhooks/test")
            },
        )

        val result = fakeFeedback.submitFeedback(
            context = stubContext,
            ratingStars = 3,
            selectedReasonIds = listOf("bug"),
            message = "Crash on PDF export",
            includeDeviceInfo = false,
        )

        assertTrue(result is PandaKitResult.Success)
        val submission = (result as PandaKitResult.Success).value
        assertEquals(3, submission.ratingStars)
        assertEquals(listOf("bug"), submission.selectedReasonIds)
        assertEquals(listOf("Bug or Crash"), submission.selectedReasonLabels)
        assertEquals("Crash on PDF export", submission.message)
        assertNull(submission.deviceMetadata)
        assertEquals(mapOf("tier" to "pro"), submission.customMetadata)
        assertEquals(listOf(submission), fakeFeedback.recordedSubmissions)
        assertEquals(
            listOf(
                FeedbackEvent.Submitted(submission),
                FeedbackEvent.Dispatched(
                    submissionId = submission.submissionId,
                    destinationCount = 2,
                    isSuccess = true,
                ),
            ),
            fakeFeedback.emittedEvents,
        )
    }

    @Test
    public fun `simulateUserCancel dismisses dialog and emits Cancelled event`() {
        var sessionCancelledCalled = false
        val callbackCancellations = mutableListOf<Pair<Int?, FeedbackDismissSource>>()

        fakeFeedback.configure(
            context = stubContext,
            config = pandaFeedbackConfig {
                callbacks = PandaFeedbackCallbacks(
                    onCancelled = { stars, source ->
                        callbackCancellations.add(stars to source)
                    },
                )
            },
        )

        fakeFeedback.showDialog(
            activity = stubActivity,
            ratingStars = 2,
            onCancelled = { sessionCancelledCalled = true },
        )
        assertTrue(fakeFeedback.isDialogShowing())

        fakeFeedback.simulateUserCancel(source = FeedbackDismissSource.BACK_PRESS)

        assertFalse(fakeFeedback.isDialogShowing())
        assertTrue(sessionCancelledCalled)
        assertEquals(listOf(2 to FeedbackDismissSource.BACK_PRESS), callbackCancellations)
        assertEquals(
            FeedbackEvent.Cancelled(
                ratingStars = 2,
                source = FeedbackDismissSource.BACK_PRESS,
            ),
            fakeFeedback.emittedEvents.lastOrNull(),
        )
    }

    @Test
    public fun `forcedError returns Failure and emits Error event across dialog and submit flows`() {
        val expectedError = PandaKitError(
            code = PandaKitError.Code.STORAGE_ERROR,
            message = "Simulated feedback failure",
        )
        fakeFeedback.forcedError = expectedError

        val showResult = fakeFeedback.showDialog(activity = stubActivity, ratingStars = 1)
        assertEquals(PandaKitResult.Failure(expectedError), showResult)
        assertFalse(fakeFeedback.isDialogShowing())

        val directSubmitResult = fakeFeedback.submitFeedback(
            context = stubContext,
            message = "Should fail",
        )
        assertEquals(PandaKitResult.Failure(expectedError), directSubmitResult)

        fakeFeedback.forcedError = null
        assertEquals(
            PandaKitResult.Success(true),
            fakeFeedback.showDialog(activity = stubActivity, ratingStars = 2),
        )
        fakeFeedback.forcedError = expectedError

        val userSubmitResult = fakeFeedback.simulateUserSubmit()
        assertEquals(PandaKitResult.Failure(expectedError), userSubmitResult)
        assertEquals(
            listOf(
                FeedbackEvent.Error(expectedError),
                FeedbackEvent.Error(expectedError),
                FeedbackEvent.Shown(ratingStars = 2, reasonCount = 5),
                FeedbackEvent.Error(expectedError),
            ),
            fakeFeedback.emittedEvents,
        )
    }

    @Test
    public fun `PandaKitAnalytics tracks feedback lifecycle events with configured prefix`() {
        val trackedEvents = mutableListOf<Pair<String, Map<String, Any>>>()
        PandaKitAnalytics.setTracker(
            PandaKitEventTracker { eventName, params ->
                trackedEvents.add(eventName to params)
            },
        )

        fakeFeedback.configure(
            context = stubContext,
            config = pandaFeedbackConfig {
                isAnalyticsEnabled = true
                analyticsEventPrefix = "custom_fb"
            },
        )

        fakeFeedback.showDialog(activity = stubActivity, ratingStars = 2)
        fakeFeedback.simulateUserToggleReason("slow_or_lag")
        fakeFeedback.simulateUserToggleDeviceInfo(false)
        assertFalse(fakeFeedback.includeDeviceInfo)
        val submitResult = fakeFeedback.simulateUserSubmit()
        val submissionId = requireNotNull(submitResult.getOrNull()).submissionId

        assertEquals(
            listOf(
                "custom_fb_shown",
                "custom_fb_reason_toggled",
                "custom_fb_device_info_toggled",
                "custom_fb_submitted",
                "custom_fb_dispatched",
            ),
            trackedEvents.map { it.first },
        )
        assertEquals("default_xml", trackedEvents[0].second["ui_mode"])
        assertEquals(false, trackedEvents[2].second["include_device_info"])
        assertEquals(false, trackedEvents[3].second["include_device_info"])
        assertEquals("default_xml", trackedEvents[3].second["ui_mode"])
        assertEquals(submissionId, trackedEvents[4].second["submission_id"])

        trackedEvents.clear()
        fakeFeedback.showDialog(activity = stubActivity, ratingStars = 1)
        fakeFeedback.simulateUserCancel(source = FeedbackDismissSource.BACK_PRESS)
        assertEquals("custom_fb_cancelled", trackedEvents[1].first)
        assertEquals("back_press", trackedEvents[1].second["dismiss_source"])
        assertEquals("default_xml", trackedEvents[1].second["ui_mode"])

        trackedEvents.clear()
        fakeFeedback.forcedError = PandaKitError(
            code = PandaKitError.Code.STORAGE_ERROR,
            message = "Disk full",
        )
        fakeFeedback.showDialog(activity = stubActivity, ratingStars = 1)
        assertEquals("custom_fb_error", trackedEvents[0].first)
        assertEquals("storage_error", trackedEvents[0].second["error_code"])
        assertEquals("Disk full", trackedEvents[0].second["message"])
    }

    @Test
    public fun `reset clears state, renderer, submissions, events, and unbinds from PandaRate`() {
        val renderer = object : PandaFeedbackDialogRenderer {
            override fun createContentView(
                activity: Activity,
                stateFlow: StateFlow<FeedbackUiState>,
                actions: FeedbackUiActions,
            ): View = View(activity)
        }
        fakeFeedback.setDialogRenderer(renderer)
        fakeFeedback.configure(
            context = stubContext,
            config = pandaFeedbackConfig {
                bindToPandaRate = true
            },
        )
        assertSame(renderer, fakeFeedback.activeDialogRenderer)
        assertNotNull(fakeFeedback.configuredConfig)

        fakeFeedback.showDialog(activity = stubActivity, ratingStars = 3)
        fakeFeedback.simulateUserToggleReason("missing_feature")
        fakeFeedback.simulateUserMessage("Need dark mode")
        fakeFeedback.simulateUserSubmit()

        fakeFeedback.reset()

        assertNull(fakeFeedback.configuredConfig)
        assertNull(fakeFeedback.activeDialogRenderer)
        assertEquals(0, fakeFeedback.shownCount)
        assertNull(fakeFeedback.lastShownRatingStars)
        assertFalse(fakeFeedback.isDialogShowingState)
        assertTrue(fakeFeedback.selectedReasonIds.isEmpty())
        assertEquals("", fakeFeedback.currentMessage)
        assertTrue(fakeFeedback.includeDeviceInfo)
        assertTrue(fakeFeedback.recordedSubmissions.isEmpty())
        assertTrue(fakeFeedback.emittedEvents.isEmpty())
        assertNull(fakeFeedback.forcedError)

        // Verify unbind on reset stopped low-rating auto-popup
        fakeRate.showDialog(activity = stubActivity)
        fakeRate.simulateUserSubmit(stars = 1)
        assertEquals(0, fakeFeedback.shownCount)
    }

    private companion object {
        private const val INITIAL_CLOCK_MILLIS: Long = 1_700_000_000_000L
    }
}
