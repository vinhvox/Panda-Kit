package com.panda.kit.rate

import android.app.Activity
import android.view.View
import com.panda.kit.core.PandaKitAnalytics
import com.panda.kit.core.PandaKitError
import com.panda.kit.rate.internal.RateAnalyticsTracker
import com.panda.kit.rate.internal.RateStore
import com.panda.kit.rate.ui.RateDialogPalette
import com.panda.kit.rate.ui.RateDialogThemeStyler
import kotlinx.coroutines.flow.StateFlow
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

public class RateAnalyticsAndCallbacksTest {

    private data class RecordedAnalyticsEvent(
        val eventName: String,
        val params: Map<String, Any>,
    )

    private val recordedEvents: MutableList<RecordedAnalyticsEvent> = mutableListOf()

    @Before
    public fun setUp() {
        recordedEvents.clear()
        PandaKitAnalytics.setTracker { eventName, params ->
            recordedEvents.add(RecordedAnalyticsEvent(eventName = eventName, params = params))
        }
    }

    @After
    public fun tearDown() {
        PandaKitAnalytics.clearTrackers()
        PandaRate.setDialogRenderer(null)
    }

    @Test
    public fun `mergeStyles and applyStyleOverlay preserve 3-stop gradient by default and support solid or 2-stop overrides`() {
        val basePalette = RateDialogPalette(
            surfaceColor = 0xFF0C142F.toInt(),
            borderColor = 0x14FFFFFF,
            logoFrameColor = 0x00000000,
            textPrimaryColor = 0xFFFFFFFF.toInt(),
            textSecondaryColor = 0xFF1EC8E8.toInt(),
            starStatusTextColor = 0xFF1EC8E8.toInt(),
            primaryCtaBgColor = 0xFF08CEFF.toInt(),
            primaryCtaMidColor = 0xFF447FFF.toInt(),
            primaryCtaEndColor = 0xFF7F2FFF.toInt(),
            primaryCtaTextColor = 0xFFFFFFFF.toInt(),
            primaryCtaDisabledBgColor = 0xFF334155.toInt(),
            secondaryBtnBgColor = 0x42FFFFFF,
            secondaryBtnTextColor = 0xFFFFFFFF.toInt(),
            primaryRippleColor = 0x33FFFFFF,
            secondaryRippleColor = 0x33FFFFFF,
            starOutlineColor = 0xFF9DA3B4.toInt(),
            filledStarDrawableResId = 101,
            outlineStarDrawableResId = 102,
        )

        // Default un-overridden style preserves full 3-color gradient (#08CEFF -> #447FFF -> #7F2FFF)
        val untouchedPalette = RateDialogThemeStyler.applyStyleOverlay(
            basePalette = basePalette,
            style = PandaRateStyle(),
        )
        assertEquals(0xFF08CEFF.toInt(), untouchedPalette.primaryCtaBgColor)
        assertEquals(0xFF447FFF.toInt(), untouchedPalette.primaryCtaMidColor)
        assertEquals(0xFF7F2FFF.toInt(), untouchedPalette.primaryCtaEndColor)

        // Solid primaryButtonColor override clears gradient mid/end colors
        val configStyle = PandaRateStyle(
            dialogSurfaceColor = 0xFF111827.toInt(),
            primaryButtonColor = 0xFF10B981.toInt(),
            filledStarDrawableResId = 201,
        )
        val contentOverrideStyle = PandaRateStyle(
            primaryButtonColor = 0xFFF59E0B.toInt(),
            secondaryButtonTextColor = 0xFFE2E8F0.toInt(),
            outlineStarDrawableResId = 302,
        )
        val mergedSolidStyle = RateDialogThemeStyler.mergeStyles(
            baseStyle = configStyle,
            overrideStyle = contentOverrideStyle,
        )
        val resolvedSolidPalette = RateDialogThemeStyler.applyStyleOverlay(
            basePalette = basePalette,
            style = mergedSolidStyle,
        )
        assertEquals(0xFF111827.toInt(), resolvedSolidPalette.surfaceColor)
        assertEquals(0x14FFFFFF, resolvedSolidPalette.borderColor)
        assertEquals(0xFFF59E0B.toInt(), resolvedSolidPalette.primaryCtaBgColor)
        assertNull(resolvedSolidPalette.primaryCtaMidColor)
        assertNull(resolvedSolidPalette.primaryCtaEndColor)
        assertEquals(0xFFE2E8F0.toInt(), resolvedSolidPalette.secondaryBtnTextColor)
        assertEquals(201, resolvedSolidPalette.filledStarDrawableResId)
        assertEquals(302, resolvedSolidPalette.outlineStarDrawableResId)

        // Two-stop custom gradient when primaryButtonEndColor is also supplied
        val twoStopStyle = RateDialogThemeStyler.mergeStyles(
            baseStyle = configStyle,
            overrideStyle = PandaRateStyle(primaryButtonEndColor = 0xFF6366F1.toInt()),
        )
        val resolvedTwoStopPalette = RateDialogThemeStyler.applyStyleOverlay(
            basePalette = basePalette,
            style = twoStopStyle,
        )
        assertEquals(0xFF10B981.toInt(), resolvedTwoStopPalette.primaryCtaBgColor)
        assertNull(resolvedTwoStopPalette.primaryCtaMidColor)
        assertEquals(0xFF6366F1.toInt(), resolvedTwoStopPalette.primaryCtaEndColor)
    }

    @Test
    public fun `resolveEmotionDrawableResId maps 0 through 5 stars to exact 3D emotion vector drawables`() {
        assertEquals(R.drawable.pandakit_ic_rate_face_0, RateDialogThemeStyler.resolveEmotionDrawableResId(0))
        assertEquals(R.drawable.pandakit_ic_rate_face_1, RateDialogThemeStyler.resolveEmotionDrawableResId(1))
        assertEquals(R.drawable.pandakit_ic_rate_face_2, RateDialogThemeStyler.resolveEmotionDrawableResId(2))
        assertEquals(R.drawable.pandakit_ic_rate_face_3, RateDialogThemeStyler.resolveEmotionDrawableResId(3))
        assertEquals(R.drawable.pandakit_ic_rate_face_4, RateDialogThemeStyler.resolveEmotionDrawableResId(4))
        assertEquals(R.drawable.pandakit_ic_rate_face_5, RateDialogThemeStyler.resolveEmotionDrawableResId(5))
    }

    @Test
    public fun `RateAnalyticsTracker emits skipped shown star submit cancel and store events with custom prefix`() {
        var storeCallbackResult: Pair<StoreFlowType, Boolean>? = null
        val receivedEvents = mutableListOf<RateEvent>()
        val config = pandaRateConfig {
            analyticsEventPrefix = "host_rate"
            storeReviewMode = StoreReviewMode.IN_APP_REVIEW_THEN_STORE
            callbacks = PandaRateCallbacks(
                onStoreFlowFinished = { flowType, isSuccess ->
                    storeCallbackResult = flowType to isSuccess
                },
            )
            onEvent { event -> receivedEvents.add(event) }
        }

        RateAnalyticsTracker.trackSkipped(
            config = config,
            reason = RateSkipReason.COOLDOWN_ACTIVE,
        )
        RateAnalyticsTracker.emitListenerEventSafely(
            config = config,
            event = RateEvent.Skipped(reason = RateSkipReason.COOLDOWN_ACTIVE),
        )
        RateAnalyticsTracker.trackDialogShown(
            config = config,
            initialStars = 5,
            uiMode = RateAnalyticsTracker.UI_MODE_COMPOSE_RENDERER,
        )
        RateAnalyticsTracker.trackStarClick(
            config = config,
            selectedStars = 4,
            previousStars = 5,
        )
        RateAnalyticsTracker.trackSubmitClick(
            config = config,
            selectedStars = 4,
            isRoutedToStore = true,
            storeMode = config.storeReviewMode,
            uiMode = RateAnalyticsTracker.UI_MODE_COMPOSE_RENDERER,
        )
        RateAnalyticsTracker.trackCancelClick(
            config = config,
            selectedStars = 3,
            dismissSource = RateDismissSource.BACK_PRESS,
            dismissCount = 2,
            uiMode = RateAnalyticsTracker.UI_MODE_CUSTOM_XML,
        )
        RateAnalyticsTracker.notifyStoreFlowFinished(
            config = config,
            flowType = StoreFlowType.IN_APP_REVIEW,
            isSuccess = true,
        )

        assertEquals(6, recordedEvents.size)

        assertEquals("host_rate_skipped", recordedEvents[0].eventName)
        assertEquals("cooldown_active", recordedEvents[0].params["reason"])
        assertEquals(listOf(RateEvent.Skipped(reason = RateSkipReason.COOLDOWN_ACTIVE)), receivedEvents)

        assertEquals("host_rate_dialog_shown", recordedEvents[1].eventName)
        assertEquals(5, recordedEvents[1].params["initial_stars"])
        assertEquals("compose_renderer", recordedEvents[1].params["ui_mode"])

        assertEquals("host_rate_star_click", recordedEvents[2].eventName)
        assertEquals(4, recordedEvents[2].params["selected_stars"])
        assertEquals(5, recordedEvents[2].params["previous_stars"])

        assertEquals("host_rate_submit_click", recordedEvents[3].eventName)
        assertEquals(4, recordedEvents[3].params["selected_stars"])
        assertEquals(true, recordedEvents[3].params["routed_to_store"])
        assertEquals("in_app_review_then_store", recordedEvents[3].params["store_mode"])
        assertEquals("compose_renderer", recordedEvents[3].params["ui_mode"])

        assertEquals("host_rate_cancel_click", recordedEvents[4].eventName)
        assertEquals(3, recordedEvents[4].params["selected_stars"])
        assertEquals("back_press", recordedEvents[4].params["dismiss_source"])
        assertEquals(2, recordedEvents[4].params["dismiss_count"])
        assertEquals("custom_xml", recordedEvents[4].params["ui_mode"])

        assertEquals("host_rate_store_result", recordedEvents[5].eventName)
        assertEquals("in_app_review", recordedEvents[5].params["flow_type"])
        assertEquals(true, recordedEvents[5].params["is_success"])
        assertEquals(StoreFlowType.IN_APP_REVIEW to true, storeCallbackResult)
    }

    @Test
    public fun `RateAnalyticsTracker emits star ui_mode low_rating_intercepted and error events`() {
        val config = pandaRateConfig {
            analyticsEventPrefix = "host_rate"
        }
        val error = PandaKitError(
            code = PandaKitError.Code.STORAGE_ERROR,
            message = "Play Store unavailable",
        )

        RateAnalyticsTracker.trackStarClick(
            config = config,
            selectedStars = 2,
            previousStars = 5,
            uiMode = RateAnalyticsTracker.UI_MODE_COMPOSE_RENDERER,
        )
        RateAnalyticsTracker.trackLowRatingIntercepted(
            config = config,
            selectedStars = 2,
            uiMode = RateAnalyticsTracker.UI_MODE_COMPOSE_RENDERER,
        )
        RateAnalyticsTracker.trackError(
            config = config,
            error = error,
        )

        assertEquals(3, recordedEvents.size)

        assertEquals("host_rate_star_click", recordedEvents[0].eventName)
        assertEquals(2, recordedEvents[0].params["selected_stars"])
        assertEquals(5, recordedEvents[0].params["previous_stars"])
        assertEquals("compose_renderer", recordedEvents[0].params["ui_mode"])

        assertEquals("host_rate_low_rating_intercepted", recordedEvents[1].eventName)
        assertEquals(2, recordedEvents[1].params["selected_stars"])
        assertEquals("compose_renderer", recordedEvents[1].params["ui_mode"])

        assertEquals("host_rate_error", recordedEvents[2].eventName)
        assertEquals("storage_error", recordedEvents[2].params["error_code"])
        assertEquals("Play Store unavailable", recordedEvents[2].params["message"])
    }

    @Test
    public fun `RateAnalyticsTracker suppresses tracking when isAnalyticsEnabled is false`() {
        val disabledConfig = pandaRateConfig {
            isAnalyticsEnabled = false
        }

        RateAnalyticsTracker.trackSkipped(
            config = disabledConfig,
            reason = RateSkipReason.ALREADY_RATED,
        )
        RateAnalyticsTracker.trackStarClick(
            config = disabledConfig,
            selectedStars = 5,
            previousStars = 3,
        )

        assertTrue(recordedEvents.isEmpty())
    }

    @Test
    public fun `invokeBooleanCallbackSafely and emitListenerEventSafely isolate host exceptions`() {
        val didConsume = RateAnalyticsTracker.invokeBooleanCallbackSafely("onRateClicked") {
            throw IllegalStateException("Simulated host callback crash")
        }
        assertFalse(didConsume)

        val throwingListenerConfig = pandaRateConfig {
            onEvent { throw IllegalArgumentException("Simulated listener crash") }
        }
        RateAnalyticsTracker.emitListenerEventSafely(
            config = throwingListenerConfig,
            event = RateEvent.Shown,
        )
    }

    @Test
    public fun `RateStore and PandaRate store and clear PandaRateDialogRenderer`() {
        val store = RateStore()
        assertNull(store.readDialogRenderer())

        val fakeRenderer = object : PandaRateDialogRenderer {
            override fun createContentView(
                activity: Activity,
                stateFlow: StateFlow<RateUiState>,
                actions: RateUiActions,
            ): View = throw UnsupportedOperationException("Not invoked in unit test")
        }

        store.setDialogRenderer(fakeRenderer)
        assertSame(fakeRenderer, store.readDialogRenderer())

        store.setDialogRenderer(null)
        assertNull(store.readDialogRenderer())

        PandaRate.setDialogRenderer(fakeRenderer)
        PandaRate.setDialogRenderer(null)
    }
}
