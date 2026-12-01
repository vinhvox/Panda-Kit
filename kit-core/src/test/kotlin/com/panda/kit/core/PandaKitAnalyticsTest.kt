package com.panda.kit.core

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class PandaKitAnalyticsTest {

    @Before
    fun setUp() {
        PandaKitAnalytics.clearTrackers()
        PandaKitAnalytics.clearRecentEvents()
        PandaKitAnalytics.isBreadcrumbHistoryEnabled = true
    }

    @After
    fun tearDown() {
        PandaKitAnalytics.clearTrackers()
        PandaKitAnalytics.clearRecentEvents()
    }

    @Test
    fun `track dispatches immutable params to registered trackers and isolates tracker failures`() {
        val recordedEvents = mutableListOf<Pair<String, Map<String, Any>>>()

        PandaKitAnalytics.addTracker { _, _ ->
            throw IllegalStateException("Simulated faulty analytics SDK")
        }
        PandaKitAnalytics.addTracker { eventName, params ->
            recordedEvents.add(eventName to params)
        }

        PandaKitAnalytics.track(
            eventName = "panda_rate_submit_click",
            params = mapOf(
                "selected_stars" to 5,
                "routed_to_store" to true,
            ),
        )

        assertEquals(1, recordedEvents.size)
        assertEquals("panda_rate_submit_click", recordedEvents.firstOrNull()?.first)
        assertEquals(5, recordedEvents.firstOrNull()?.second?.get("selected_stars"))
        assertEquals(true, recordedEvents.firstOrNull()?.second?.get("routed_to_store"))
    }

    @Test
    fun `setTracker replaces existing trackers and clearTrackers stops delivery`() {
        var callCount = 0
        PandaKitAnalytics.setTracker { _, _ -> callCount += 1 }
        PandaKitAnalytics.track("test_event")
        assertEquals(1, callCount)

        PandaKitAnalytics.clearTrackers()
        PandaKitAnalytics.track("test_event_after_clear")
        assertTrue(callCount == 1)
    }

    @Test
    fun `sanitizes GA4 event names, param keys, reserved prefixes, and caps ring buffer at 50`() {
        val recorded = mutableListOf<Pair<String, Map<String, Any>>>()
        PandaKitAnalytics.setTracker { name, params -> recorded.add(name to params) }

        assertEquals("e_123_my_event", PandaKitAnalytics.sanitizeEventName("123-My Event!"))
        assertEquals("app_firebase_custom", PandaKitAnalytics.sanitizeEventName("firebase_custom"))
        assertEquals(40, PandaKitAnalytics.sanitizeEventName("a".repeat(60)).length)
        assertEquals("p_9_key", PandaKitAnalytics.sanitizeParamKey("9-Key"))
        assertEquals(40, PandaKitAnalytics.sanitizeParamKey("k".repeat(55)).length)

        PandaKitAnalytics.trackScreen(screenName = "home_tab", screenClass = "MainActivity")
        PandaKitAnalytics.trackClick(elementName = "btn_upgrade", screenName = "home_tab")
        assertEquals("screen_view", recorded[0].first)
        assertEquals("home_tab", recorded[0].second[PandaTrackingParams.SCREEN_NAME])
        assertEquals("ui_click", recorded[1].first)
        assertEquals("btn_upgrade", recorded[1].second[PandaTrackingParams.ELEMENT_NAME])

        PandaKitAnalytics.clearRecentEvents()
        for (index in 1..60) {
            PandaKitAnalytics.track("event_$index")
        }
        val history = PandaKitAnalytics.getRecentEvents()
        assertEquals(50, history.size)
        assertEquals("event_11", history.first().eventName)
        assertEquals("event_60", history.last().eventName)
        assertFalse(history.any { it.eventName == "event_1" })
    }
}
