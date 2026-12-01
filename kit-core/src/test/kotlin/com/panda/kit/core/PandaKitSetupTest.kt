package com.panda.kit.core

import android.content.ContextWrapper
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class PandaKitSetupTest {
    private val stubContext = ContextWrapper(null)

    @Before
    fun setUp() {
        PandaKit.reset()
    }

    @After
    fun tearDown() {
        PandaKit.reset()
    }

    @Test
    fun `setup configures debug logging, brandColor, languageTag, analytics, and external flow hook`() {
        var capturedEventName = ""
        var capturedValue = 0
        var sharedHookCount = 0

        PandaKit.setup {
            isDebugLogging = true
            brandColor = 0xFF10B981.toInt()
            languageTag { "vi" }
            onBeforeExternalFlow = { sharedHookCount += 1 }
            onAnalyticsEvent { eventName, params ->
                capturedEventName = eventName
                capturedValue = params["stars"] as? Int ?: 0
            }
        }

        assertTrue(PandaKitLog.isEnabled)
        assertEquals(0xFF10B981.toInt(), PandaKit.sharedConfig.brandColor)
        assertEquals("vi", PandaKit.resolveLocale(stubContext)?.language)

        PandaKitAnalytics.track("panda_rate_submit", mapOf("stars" to 5))
        assertEquals("panda_rate_submit", capturedEventName)
        assertEquals(5, capturedValue)

        PandaKit.invokeBeforeExternalFlowSafely(moduleHook = null)
        assertEquals(1, sharedHookCount)

        var moduleHookCount = 0
        PandaKit.invokeBeforeExternalFlowSafely { moduleHookCount += 1 }
        assertEquals(1, sharedHookCount)
        assertEquals(1, moduleHookCount)
    }

    @Test
    fun `brand color utilities compute alpha and WCAG contrast text without Android Color class`() {
        val emerald = 0xFF10B981.toInt()
        val transparentEmerald = PandaKitBrandColors.withAlpha(emerald, 0x4D)
        assertEquals(0x4D10B981, transparentEmerald)

        val lightYellow = 0xFFFACC15.toInt()
        assertEquals(0xFF0F172A.toInt(), PandaKitBrandColors.contrastTextOn(lightYellow))

        val deepIndigo = 0xFF1E1B4B.toInt()
        assertEquals(0xFFFFFFFF.toInt(), PandaKitBrandColors.contrastTextOn(deepIndigo))
    }

    @Test
    fun `reset clears shared config, debug logging, and analytics trackers`() {
        var eventsCount = 0
        PandaKit.setup {
            isDebugLogging = true
            brandColor = 0xFF3B82F6.toInt()
            languageTag { "es" }
            onAnalyticsEvent { _, _ -> eventsCount += 1 }
        }

        PandaKit.reset()

        assertFalse(PandaKitLog.isEnabled)
        assertNull(PandaKit.sharedConfig.brandColor)
        assertNull(PandaKit.resolveLocale(stubContext))

        PandaKitAnalytics.track("after_reset")
        assertEquals(0, eventsCount)
    }
}
