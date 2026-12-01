package com.panda.kit.rate.testing

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.View
import com.panda.kit.core.PandaKitAnalytics
import com.panda.kit.core.PandaKitError
import com.panda.kit.core.PandaKitResult
import com.panda.kit.rate.PandaRateCallbacks
import com.panda.kit.rate.PandaRateConfig
import com.panda.kit.rate.PandaRateDialogRenderer
import com.panda.kit.rate.RateDialogContent
import com.panda.kit.rate.RateDismissSource
import com.panda.kit.rate.RateEvent
import com.panda.kit.rate.RateSkipReason
import com.panda.kit.rate.RateUiActions
import com.panda.kit.rate.RateUiState
import com.panda.kit.rate.StoreFlowType
import com.panda.kit.rate.StoreReviewMode
import com.panda.kit.rate.pandaRateConfig
import java.util.Locale
import kotlinx.coroutines.flow.StateFlow
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

public class FakePandaRateTest {
    private var simulatedClockMillis: Long = INITIAL_CLOCK_MILLIS
    private lateinit var fakeRate: FakePandaRate
    private lateinit var stubContext: ContextWrapper
    private lateinit var stubActivity: Activity

    @Before
    public fun setUp() {
        simulatedClockMillis = INITIAL_CLOCK_MILLIS
        fakeRate = FakePandaRate(nowMillisProvider = { simulatedClockMillis })
        stubContext = ContextWrapper(null)
        stubActivity = Activity()
    }

    @After
    public fun tearDown() {
        PandaKitAnalytics.clearTrackers()
    }

    @Test
    public fun `showDialog and simulateUserSubmit routes high stars to store review`() {
        var externalFlowCount = 0
        val finishedStoreFlows = mutableListOf<StoreFlowType>()
        val lowRatingFeedbackStars = mutableListOf<Int>()
        val submittedCallbackStars = mutableListOf<Int>()
        val callbackOrder = mutableListOf<String>()

        fakeRate.configure(
            context = stubContext,
            config = pandaRateConfig {
                minStarsForStoreReview = 4
                storeReviewMode = StoreReviewMode.IN_APP_REVIEW_THEN_STORE
                callbacks = PandaRateCallbacks(
                    onStoreFlowFinished = { flowType, isSuccess ->
                        if (isSuccess) {
                            finishedStoreFlows.add(flowType)
                            callbackOrder.add("onStoreFlowFinished:${flowType.name}")
                        }
                    },
                )
                onBeforeExternalFlow = {
                    externalFlowCount += 1
                    callbackOrder.add("onBeforeExternalFlow")
                }
                onLowRatingFeedback = { stars -> lowRatingFeedbackStars.add(stars) }
            },
        )

        val showResult = fakeRate.showDialog(
            activity = stubActivity,
            onSubmitted = { stars ->
                submittedCallbackStars.add(stars)
                callbackOrder.add("onSubmitted")
            },
        )

        assertEquals(PandaKitResult.Success(true), showResult)
        assertEquals(1, fakeRate.showDialogCallCount)

        fakeRate.simulateUserStarChange(4)
        fakeRate.simulateUserStarChange(5)
        fakeRate.simulateUserSubmit(5)

        assertTrue(fakeRate.hasRated(stubContext))
        assertEquals(5, fakeRate.lastSubmittedStars)
        assertEquals(1, externalFlowCount)
        assertEquals(listOf(StoreFlowType.IN_APP_REVIEW), finishedStoreFlows)
        assertTrue(lowRatingFeedbackStars.isEmpty())
        assertEquals(listOf(5), submittedCallbackStars)
        assertEquals(
            listOf("onSubmitted", "onBeforeExternalFlow", "onStoreFlowFinished:IN_APP_REVIEW"),
            callbackOrder,
        )
        assertEquals(
            listOf(
                RateEvent.Shown,
                RateEvent.StarChanged(selectedStars = 4),
                RateEvent.StarChanged(selectedStars = 5),
                RateEvent.Submitted(selectedStars = 5, isRoutedToStoreReview = true),
            ),
            fakeRate.recordedEvents,
        )
    }

    @Test
    public fun `showDialog and simulateUserSubmit routes low stars to feedback callback without store`() {
        var externalFlowCount = 0
        val lowRatingFeedbackStars = mutableListOf<Int>()

        fakeRate.configure(
            context = stubContext,
            config = pandaRateConfig {
                minStarsForStoreReview = 4
                storeReviewMode = StoreReviewMode.PLAY_STORE_DIRECT
                onBeforeExternalFlow = { externalFlowCount += 1 }
                onLowRatingFeedback = { stars -> lowRatingFeedbackStars.add(stars) }
            },
        )

        val showResult = fakeRate.showDialog(
            activity = stubActivity,
            contentOverride = RateDialogContent(
                initialSelectedStars = RateDialogContent.UNSELECTED_STARS,
                title = "How was your session?",
                description = "The best we can get :\">",
            ),
        )

        assertEquals(PandaKitResult.Success(true), showResult)
        assertEquals("How was your session?", fakeRate.lastShownContent?.title)
        assertEquals("The best we can get :\">", fakeRate.lastShownContent?.description)

        fakeRate.simulateUserStarChange(3)
        fakeRate.simulateUserSubmit(3)

        assertTrue(fakeRate.hasRatedFlag)
        assertEquals(3, fakeRate.lastSubmittedStars)
        assertEquals(0, externalFlowCount)
        assertEquals(0, fakeRate.openPlayStoreCallCount)
        assertEquals(listOf(3), lowRatingFeedbackStars)
        assertEquals(
            RateEvent.Submitted(selectedStars = 3, isRoutedToStoreReview = false),
            fakeRate.recordedEvents.lastOrNull(),
        )
    }

    @Test
    public fun `showIfEligible enforces disabled cooldown maxDismissCount alreadyRated and active dialog guards`() {
        var cancelCallbackCount = 0
        fakeRate.configure(
            context = stubContext,
            config = pandaRateConfig {
                cooldownMillis = ONE_HOUR_MILLIS
                maxDismissCount = 2
                storeReviewMode = StoreReviewMode.PLAY_STORE_DIRECT
            },
        )

        fakeRate.setEnabled(stubContext, isEnabled = false)
        assertEquals(PandaKitResult.Success(false), fakeRate.showIfEligible(stubActivity))
        assertEquals(RateEvent.Skipped(RateSkipReason.DISABLED), fakeRate.recordedEvents.getOrNull(0))
        fakeRate.setEnabled(stubContext, isEnabled = true)

        assertEquals(
            PandaKitResult.Success(true),
            fakeRate.showIfEligible(
                activity = stubActivity,
                onCancelled = { cancelCallbackCount += 1 },
            ),
        )
        assertEquals(PandaKitResult.Success(false), fakeRate.showIfEligible(stubActivity))
        assertEquals(
            RateEvent.Skipped(RateSkipReason.DIALOG_ALREADY_SHOWING),
            fakeRate.recordedEvents.lastOrNull(),
        )

        fakeRate.simulateUserCancel()
        assertEquals(1, cancelCallbackCount)
        assertEquals(1, fakeRate.dismissCount)

        simulatedClockMillis += THIRTY_MINUTES_MILLIS
        assertEquals(PandaKitResult.Success(false), fakeRate.showIfEligible(stubActivity))
        assertEquals(
            RateEvent.Skipped(RateSkipReason.COOLDOWN_ACTIVE),
            fakeRate.recordedEvents.lastOrNull(),
        )

        simulatedClockMillis += ONE_HOUR_MILLIS
        assertEquals(PandaKitResult.Success(true), fakeRate.showIfEligible(stubActivity))
        fakeRate.simulateUserCancel(dismissSource = RateDismissSource.TOUCH_OUTSIDE)
        assertEquals(2, fakeRate.dismissCount)

        simulatedClockMillis += TWO_HOURS_MILLIS
        assertEquals(PandaKitResult.Success(false), fakeRate.showIfEligible(stubActivity))
        assertEquals(
            RateEvent.Skipped(RateSkipReason.MAX_DISMISS_COUNT_REACHED),
            fakeRate.recordedEvents.lastOrNull(),
        )

        fakeRate.resetState(stubContext)
        assertEquals(0, fakeRate.dismissCount)
        assertFalse(fakeRate.hasRated(stubContext))

        assertEquals(PandaKitResult.Success(true), fakeRate.showIfEligible(stubActivity))
        fakeRate.simulateUserSubmit(4)
        assertEquals(1, fakeRate.openPlayStoreCallCount)

        simulatedClockMillis += TWO_HOURS_MILLIS
        assertEquals(PandaKitResult.Success(false), fakeRate.showIfEligible(stubActivity))
        assertEquals(
            RateEvent.Skipped(RateSkipReason.ALREADY_RATED),
            fakeRate.recordedEvents.lastOrNull(),
        )
    }

    @Test
    public fun `showIfEligible permits prompt when device clock rolls backward`() {
        fakeRate.configure(
            context = stubContext,
            config = pandaRateConfig {
                cooldownMillis = ONE_HOUR_MILLIS
                maxDismissCount = 3
            },
        )

        assertEquals(PandaKitResult.Success(true), fakeRate.showIfEligible(stubActivity))
        fakeRate.simulateUserCancel()

        simulatedClockMillis -= FIVE_MINUTES_MILLIS
        assertEquals(PandaKitResult.Success(true), fakeRate.showIfEligible(stubActivity))
    }

    @Test
    public fun `maxDismissCount 0 permits unlimited dismissals and resetState restores clean status`() {
        fakeRate.configure(
            context = stubContext,
            config = pandaRateConfig {
                cooldownMillis = 0L
                maxDismissCount = PandaRateConfig.UNLIMITED_DISMISS_COUNT
            },
        )

        for (dismissIteration in 1..6) {
            assertEquals(PandaKitResult.Success(true), fakeRate.showIfEligible(stubActivity))
            fakeRate.simulateUserCancel()
            assertEquals(dismissIteration, fakeRate.dismissCount)
        }

        fakeRate.configure(
            context = stubContext,
            config = pandaRateConfig {
                cooldownMillis = 0L
                maxDismissCount = 6
            },
        )
        assertEquals(PandaKitResult.Success(false), fakeRate.showIfEligible(stubActivity))
        assertEquals(
            RateEvent.Skipped(RateSkipReason.MAX_DISMISS_COUNT_REACHED),
            fakeRate.recordedEvents.lastOrNull(),
        )

        fakeRate.setEnabled(stubContext, isEnabled = false)
        assertFalse(fakeRate.isEnabled)

        fakeRate.resetState(stubContext)
        val restoredStatus = fakeRate.readStatus(stubContext)
        assertTrue(restoredStatus.isEnabled)
        assertFalse(restoredStatus.hasRated)
        assertEquals(0, restoredStatus.lastSubmittedStars)
        assertEquals(0, restoredStatus.dismissCount)
        assertEquals(0L, restoredStatus.lastShownAtMillis)
    }

    @Test
    public fun `localeProvider resolves dynamic locale on each presentation and degrades safely on failure`() {
        val observedContexts = mutableListOf<Context>()
        var activeLocale: Locale? = Locale.forLanguageTag("vi-VN")
        var shouldThrowFromProvider = false

        fakeRate.configure(
            context = stubContext,
            config = pandaRateConfig {
                cooldownMillis = 0L
                maxDismissCount = PandaRateConfig.UNLIMITED_DISMISS_COUNT
                localeProvider = { incomingContext ->
                    observedContexts.add(incomingContext)
                    if (shouldThrowFromProvider) {
                        throw IllegalStateException("Locale store unavailable")
                    }
                    activeLocale
                }
                defaultContent = RateDialogContent(
                    title = "Fallback Title",
                    descriptionResId = TEST_DESCRIPTION_RES_ID,
                    rateButtonResId = TEST_RATE_BUTTON_RES_ID,
                    cancelButtonResId = TEST_CANCEL_BUTTON_RES_ID,
                    initialSelectedStars = 5,
                )
            },
        )

        assertEquals(PandaKitResult.Success(true), fakeRate.showIfEligible(stubActivity))
        assertEquals(Locale.forLanguageTag("vi-VN"), fakeRate.lastResolvedLocale)
        assertSame(stubActivity, observedContexts.lastOrNull())
        assertEquals("Fallback Title", fakeRate.lastShownContent?.title)
        assertEquals("", fakeRate.lastShownContent?.description)
        fakeRate.simulateUserCancel()

        activeLocale = Locale.JAPAN
        assertEquals(PandaKitResult.Success(true), fakeRate.showDialog(stubActivity))
        assertEquals(Locale.JAPAN, fakeRate.lastResolvedLocale)
        fakeRate.simulateUserCancel()

        shouldThrowFromProvider = true
        assertEquals(PandaKitResult.Success(true), fakeRate.showDialog(stubActivity))
        assertNull(fakeRate.lastResolvedLocale)
        fakeRate.simulateUserCancel()
    }

    @Test
    public fun `setDialogRenderer and PandaRateCallbacks execute in production order and allow host interception`() {
        val executionLog = mutableListOf<String>()
        val customRenderer = object : PandaRateDialogRenderer {
            override fun createContentView(
                activity: Activity,
                stateFlow: StateFlow<RateUiState>,
                actions: RateUiActions,
            ): View = View(activity)
        }
        var shouldInterceptSubmitFlow = false

        fakeRate.setDialogRenderer(customRenderer)
        assertSame(customRenderer, fakeRate.dialogRenderer)

        fakeRate.configure(
            context = stubContext,
            config = pandaRateConfig {
                minStarsForStoreReview = 4
                storeReviewMode = StoreReviewMode.PLAY_STORE_DIRECT
                defaultContent = RateDialogContent(initialSelectedStars = 5)
                callbacks = PandaRateCallbacks(
                    onDialogShown = { executionLog.add("callback:onDialogShown") },
                    onStarClicked = { selectedStars, previousStars ->
                        executionLog.add("callback:onStarClicked:$previousStars->$selectedStars")
                    },
                    onRateClicked = { selectedStars, willRouteToStore ->
                        executionLog.add("callback:onRateClicked:$selectedStars:store=$willRouteToStore")
                        shouldInterceptSubmitFlow
                    },
                    onCancelClicked = { dismissSource, selectedStars, dismissCount ->
                        executionLog.add("callback:onCancelClicked:${dismissSource.name}:stars=$selectedStars:count=$dismissCount")
                    },
                )
                onBeforeExternalFlow = { executionLog.add("config:onBeforeExternalFlow") }
                onEvent { event ->
                    when (event) {
                        RateEvent.Shown -> executionLog.add("event:Shown")
                        is RateEvent.StarChanged -> executionLog.add("event:StarChanged:${event.selectedStars}")
                        is RateEvent.Submitted -> executionLog.add("event:Submitted:${event.selectedStars}:routed=${event.isRoutedToStoreReview}")
                        is RateEvent.Cancelled -> executionLog.add("event:Cancelled:${event.dismissSource.name}:count=${event.dismissCount}")
                        is RateEvent.Skipped, is RateEvent.Error -> Unit
                    }
                }
            },
        )

        fakeRate.showDialog(
            activity = stubActivity,
            onCancelled = { executionLog.add("call:onCancelled") },
        )
        fakeRate.simulateUserStarChange(2)
        fakeRate.simulateUserStarChange(4)
        fakeRate.simulateUserCancel(dismissSource = RateDismissSource.BACK_PRESS)

        assertEquals(
            listOf(
                "callback:onDialogShown",
                "event:Shown",
                "callback:onStarClicked:5->2",
                "event:StarChanged:2",
                "callback:onStarClicked:2->4",
                "event:StarChanged:4",
                "call:onCancelled",
                "callback:onCancelClicked:BACK_PRESS:stars=4:count=1",
                "event:Cancelled:BACK_PRESS:count=1",
            ),
            executionLog,
        )

        executionLog.clear()
        shouldInterceptSubmitFlow = true
        fakeRate.showDialog(
            activity = stubActivity,
            onSubmitted = { stars -> executionLog.add("call:onSubmitted:$stars") },
        )
        fakeRate.simulateUserSubmit(5)

        assertEquals(0, fakeRate.openPlayStoreCallCount)
        assertEquals(
            listOf(
                "callback:onDialogShown",
                "event:Shown",
                "call:onSubmitted:5",
                "callback:onRateClicked:5:store=true",
                "event:Submitted:5:routed=false",
            ),
            executionLog,
        )

        fakeRate.reset()
        assertNull(fakeRate.dialogRenderer)
    }

    @Test
    public fun `forcedError injects failures and reset clears all in-memory state`() {
        val injectedError = PandaKitError(
            code = PandaKitError.Code.STORAGE_ERROR,
            message = "Simulated SharedPreferences failure",
        )
        fakeRate.forcedError = injectedError

        assertEquals(injectedError, fakeRate.showDialog(stubActivity).errorOrNull())
        assertEquals(injectedError, fakeRate.showIfEligible(stubActivity).errorOrNull())
        assertEquals(injectedError, fakeRate.openPlayStoreListing(stubContext).errorOrNull())
        assertEquals(3, fakeRate.recordedEvents.size)

        fakeRate.reset()

        assertNull(fakeRate.configuredConfig)
        assertNull(fakeRate.dialogRenderer)
        assertNull(fakeRate.forcedError)
        assertNull(fakeRate.lastShownContent)
        assertNull(fakeRate.lastResolvedLocale)
        assertTrue(fakeRate.isEnabled)
        assertFalse(fakeRate.hasRatedFlag)
        assertEquals(0, fakeRate.lastSubmittedStars)
        assertEquals(0, fakeRate.dismissCount)
        assertEquals(0L, fakeRate.lastShownAtMillis)
        assertEquals(0, fakeRate.showDialogCallCount)
        assertEquals(0, fakeRate.showIfEligibleCallCount)
        assertEquals(0, fakeRate.openPlayStoreCallCount)
        assertTrue(fakeRate.recordedEvents.isEmpty())
    }

    @Test
    public fun `FakePandaRate emits PandaKitAnalytics events matching RateAnalyticsTracker and respects isAnalyticsEnabled`() {
        val trackedEvents = mutableListOf<Pair<String, Map<String, Any>>>()
        PandaKitAnalytics.setTracker { eventName, params ->
            trackedEvents.add(eventName to params)
        }

        fakeRate.configure(
            context = stubContext,
            config = pandaRateConfig {
                analyticsEventPrefix = "custom_rate"
                minStarsForStoreReview = 4
                storeReviewMode = StoreReviewMode.PLAY_STORE_DIRECT
            },
        )

        fakeRate.setEnabled(stubContext, isEnabled = false)
        fakeRate.showIfEligible(stubActivity)
        fakeRate.setEnabled(stubContext, isEnabled = true)

        fakeRate.showDialog(stubActivity)
        fakeRate.simulateUserStarChange(2)
        fakeRate.simulateUserSubmit(2)

        fakeRate.showDialog(stubActivity)
        fakeRate.simulateUserCancel(RateDismissSource.BACK_PRESS)

        fakeRate.openPlayStoreListing(stubContext)

        fakeRate.forcedError = PandaKitError(PandaKitError.Code.UNKNOWN, "Simulated failure")
        fakeRate.showDialog(stubActivity)

        val eventNames = trackedEvents.map { it.first }
        assertEquals(
            listOf(
                "custom_rate_skipped",
                "custom_rate_dialog_shown",
                "custom_rate_star_click",
                "custom_rate_submit_click",
                "custom_rate_low_rating_intercepted",
                "custom_rate_dialog_shown",
                "custom_rate_cancel_click",
                "custom_rate_store_result",
                "custom_rate_error",
            ),
            eventNames,
        )
        assertEquals("disabled", trackedEvents[0].second["reason"])
        assertEquals("default_xml", trackedEvents[1].second["ui_mode"])
        assertEquals(2, trackedEvents[2].second["selected_stars"])
        assertEquals(2, trackedEvents[4].second["selected_stars"])
        assertEquals("back_press", trackedEvents[6].second["dismiss_source"])
        assertEquals("play_store_listing", trackedEvents[7].second["flow_type"])
        assertEquals("unknown", trackedEvents[8].second["error_code"])

        trackedEvents.clear()
        fakeRate.forcedError = null
        fakeRate.configure(
            context = stubContext,
            config = pandaRateConfig { isAnalyticsEnabled = false },
        )
        fakeRate.showDialog(stubActivity)
        fakeRate.simulateUserStarChange(5)
        fakeRate.simulateUserSubmit(5)
        assertTrue(trackedEvents.isEmpty())
    }

    private companion object {
        private const val INITIAL_CLOCK_MILLIS: Long = 1_700_000_000_000L
        private const val FIVE_MINUTES_MILLIS: Long = 5L * 60L * 1_000L
        private const val THIRTY_MINUTES_MILLIS: Long = 30L * 60L * 1_000L
        private const val ONE_HOUR_MILLIS: Long = 60L * 60L * 1_000L
        private const val TWO_HOURS_MILLIS: Long = 2L * ONE_HOUR_MILLIS
        private const val TEST_DESCRIPTION_RES_ID: Int = 1001
        private const val TEST_RATE_BUTTON_RES_ID: Int = 1002
        private const val TEST_CANCEL_BUTTON_RES_ID: Int = 1003
    }
}
