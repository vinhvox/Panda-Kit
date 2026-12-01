package com.panda.kit.rate

import android.app.Activity
import android.content.ContextWrapper
import com.panda.kit.core.PandaKit
import com.panda.kit.core.PandaKitBrandColors
import com.panda.kit.rate.internal.PlayStoreReviewLauncher
import com.panda.kit.rate.ui.RateDialogStateResolver
import com.panda.kit.rate.ui.RateDialogThemeStyler
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import java.util.Locale

public class RateQuickSetupTest {

    @Before
    public fun setUp() {
        PandaKit.reset()
    }

    @After
    public fun tearDown() {
        PandaKit.reset()
        PandaRate.configure(ContextWrapper(null)) { }
    }

    @Test
    public fun `configure DSL block configures PandaRate with languageTag and brandColor`() {
        val accentColor = 0xFF10B981.toInt()
        val context = ContextWrapper(null)

        PandaRate.configure(context) {
            minStarsForStoreReview = 5
            languageTag { "vi-VN" }
            brandColor(accentColor)
        }

        val config = pandaRateConfig {
            languageTag { "vi-VN" }
            brandColor(accentColor)
        }
        assertEquals(Locale.forLanguageTag("vi-VN"), config.localeProvider?.invoke(context))
        assertEquals(PandaRateStyle.brand(accentColor), config.style)
    }

    @Test
    public fun `builder languageTagWithContext and blank tags handle locale resolution`() {
        val context = ContextWrapper(null)
        val blankConfig = pandaRateConfig {
            languageTag { "   " }
        }
        assertNull(blankConfig.localeProvider?.invoke(context))

        val contextConfig = pandaRateConfig {
            languageTagWithContext { "ja-JP" }
        }
        assertEquals(Locale.forLanguageTag("ja-JP"), contextConfig.localeProvider?.invoke(context))
    }

    @Test
    public fun `PandaRateStyle brand computes border and contrast text colors`() {
        val darkAccent = 0xFF1D4ED8.toInt()
        val darkStyle = PandaRateStyle.brand(darkAccent)
        assertEquals(PandaKitBrandColors.withAlpha(darkAccent, 0x4D), darkStyle.dialogBorderColor)
        assertEquals(darkAccent, darkStyle.primaryButtonColor)
        assertEquals(darkAccent, darkStyle.primaryButtonEndColor)
        assertEquals(PandaKitBrandColors.contrastTextOn(darkAccent), darkStyle.primaryButtonTextColor)

        val lightAccent = 0xFFFDE047.toInt()
        val lightStyle = PandaRateStyle.brand(lightAccent)
        assertEquals(PandaKitBrandColors.contrastTextOn(lightAccent), lightStyle.primaryButtonTextColor)
    }

    @Test
    public fun `resolveActiveLocale inherits shared PandaKit locale and respects module override`() {
        val activity = Activity()
        PandaKit.setup {
            languageTag { "fr-FR" }
        }

        val inheritedLocale = RateDialogStateResolver.resolveActiveLocale(
            activity = activity,
            config = PandaRateConfig(),
        )
        assertEquals(Locale.forLanguageTag("fr-FR"), inheritedLocale)

        val moduleConfig = pandaRateConfig {
            languageTag { "es-ES" }
        }
        val overriddenLocale = RateDialogStateResolver.resolveActiveLocale(
            activity = activity,
            config = moduleConfig,
        )
        assertEquals(Locale.forLanguageTag("es-ES"), overriddenLocale)
    }

    @Test
    public fun `PlayStoreReviewLauncher inherits shared onBeforeExternalFlow and respects module override`() {
        val launcher = PlayStoreReviewLauncher()
        val context = ContextWrapper(null)
        var sharedCalls = 0
        var moduleCalls = 0

        PandaKit.setup {
            onBeforeExternalFlow = { sharedCalls += 1 }
        }

        launcher.openPlayStoreListing(
            context = context,
            customPackageName = "com.example.app",
            onBeforeExternalFlow = null,
        )
        assertEquals(1, sharedCalls)
        assertEquals(0, moduleCalls)

        launcher.openPlayStoreListing(
            context = context,
            customPackageName = "com.example.app",
            onBeforeExternalFlow = { moduleCalls += 1 },
        )
        assertEquals(1, sharedCalls)
        assertEquals(1, moduleCalls)
    }

    @Test
    public fun `shared brandColor style acts as base beneath module style override`() {
        val sharedAccent = 0xFF6366F1.toInt()
        val moduleAccent = 0xFFEF4444.toInt()

        val sharedBrandStyle = PandaRateStyle.brand(sharedAccent)
        val moduleStyle = PandaRateStyle(primaryButtonColor = moduleAccent)

        val merged = RateDialogThemeStyler.mergeStyles(
            baseStyle = sharedBrandStyle,
            overrideStyle = moduleStyle,
        )

        assertEquals(PandaKitBrandColors.withAlpha(sharedAccent, 0x4D), merged.dialogBorderColor)
        assertEquals(moduleAccent, merged.primaryButtonColor)
        assertEquals(sharedAccent, merged.primaryButtonEndColor)
        assertEquals(PandaKitBrandColors.contrastTextOn(sharedAccent), merged.primaryButtonTextColor)
    }
}
