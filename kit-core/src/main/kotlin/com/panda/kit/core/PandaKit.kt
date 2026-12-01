package com.panda.kit.core

import android.app.Activity
import android.content.Context
import android.os.Bundle
import androidx.annotation.ColorInt
import androidx.annotation.Keep
import java.util.Locale
import kotlin.coroutines.cancellation.CancellationException

@Keep
public object PandaKitBrandColors {
    private const val BYTE_MASK: Int = 0xFF
    private const val ALPHA_SHIFT: Int = 24
    private const val RED_SHIFT: Int = 16
    private const val GREEN_SHIFT: Int = 8
    private const val RGB_MASK: Int = 0x00FF_FFFF
    private const val MIN_BYTE: Int = 0
    private const val MAX_BYTE: Int = 255
    private const val MAX_CHANNEL_FLOAT: Double = 255.0
    private const val LUMA_RED_WEIGHT: Double = 0.299
    private const val LUMA_GREEN_WEIGHT: Double = 0.587
    private const val LUMA_BLUE_WEIGHT: Double = 0.114
    private const val LIGHT_SURFACE_THRESHOLD: Double = 0.62
    private const val DARK_CONTRAST_TEXT_COLOR: Int = 0xFF0F_172A.toInt()
    private const val LIGHT_CONTRAST_TEXT_COLOR: Int = 0xFFFF_FFFF.toInt()

    @ColorInt
    public fun withAlpha(
        @ColorInt color: Int,
        alpha: Int,
    ): Int {
        val clampedAlpha = alpha.coerceIn(MIN_BYTE, MAX_BYTE)
        return (clampedAlpha shl ALPHA_SHIFT) or (color and RGB_MASK)
    }

    @ColorInt
    public fun contrastTextOn(
        @ColorInt backgroundColor: Int,
    ): Int {
        val red = (backgroundColor ushr RED_SHIFT) and BYTE_MASK
        val green = (backgroundColor ushr GREEN_SHIFT) and BYTE_MASK
        val blue = backgroundColor and BYTE_MASK
        val perceptualLuminance = (
            LUMA_RED_WEIGHT * red +
                LUMA_GREEN_WEIGHT * green +
                LUMA_BLUE_WEIGHT * blue
            ) / MAX_CHANNEL_FLOAT
        return if (perceptualLuminance > LIGHT_SURFACE_THRESHOLD) {
            DARK_CONTRAST_TEXT_COLOR
        } else {
            LIGHT_CONTRAST_TEXT_COLOR
        }
    }
}

@Keep
public data class PandaKitSharedConfig(
    public val isDebugLogging: Boolean = false,
    @ColorInt public val brandColor: Int? = null,
    public val localeProvider: ((Context) -> Locale?)? = null,
    public val onBeforeExternalFlow: (() -> Unit)? = null,
) {
    @Keep
    public class Builder {
        public var isDebugLogging: Boolean = false

        @ColorInt
        public var brandColor: Int? = null

        public var localeProvider: ((Context) -> Locale?)? = null
        public var onBeforeExternalFlow: (() -> Unit)? = null

        internal var analyticsTracker: PandaKitEventTracker? = null
        internal var hasConfiguredTracker: Boolean = false

        public fun languageTag(provider: () -> String?) {
            localeProvider = {
                val rawTag = provider()?.trim().orEmpty()
                if (rawTag.isBlank()) null else Locale.forLanguageTag(rawTag)
            }
        }

        public fun languageTagWithContext(provider: (Context) -> String?) {
            localeProvider = { context ->
                val rawTag = provider(context)?.trim().orEmpty()
                if (rawTag.isBlank()) null else Locale.forLanguageTag(rawTag)
            }
        }

        public fun onAnalyticsEvent(tracker: PandaKitEventTracker) {
            analyticsTracker = tracker
            hasConfiguredTracker = true
        }

        public fun onAnalyticsBundle(handler: (eventName: String, params: Bundle) -> Unit) {
            analyticsTracker = PandaKitEventTracker { eventName, params ->
                handler(eventName, params.toAndroidBundle())
            }
            hasConfiguredTracker = true
        }

        public fun build(): PandaKitSharedConfig = PandaKitSharedConfig(
            isDebugLogging = isDebugLogging,
            brandColor = brandColor,
            localeProvider = localeProvider,
            onBeforeExternalFlow = onBeforeExternalFlow,
        )
    }
}

@Keep
public fun interface PandaLowRatingHandler {
    public fun onLowRating(
        activity: Activity,
        selectedStars: Int,
    )
}

@Keep
public object PandaKit {
    private const val LOG_TAG: String = "PandaKit"

    @Volatile
    public var sharedConfig: PandaKitSharedConfig = PandaKitSharedConfig()
        private set

    @Volatile
    private var lowRatingHandler: PandaLowRatingHandler? = null

    public fun setLowRatingHandler(handler: PandaLowRatingHandler?) {
        lowRatingHandler = handler
    }

    public fun clearLowRatingHandlerIfMatches(handler: PandaLowRatingHandler) {
        if (lowRatingHandler === handler) {
            lowRatingHandler = null
        }
    }

    public fun invokeLowRatingHandlerSafely(
        activity: Activity,
        selectedStars: Int,
    ): Boolean {
        val handler = lowRatingHandler ?: return false
        return try {
            handler.onLowRating(activity = activity, selectedStars = selectedStars)
            true
        } catch (throwable: Throwable) {
            if (throwable is CancellationException) throw throwable
            PandaKitLog.warn(
                tag = LOG_TAG,
                message = "PandaLowRatingHandler threw an exception.",
                throwable = throwable,
            )
            false
        }
    }

    public fun setup(config: PandaKitSharedConfig) {
        sharedConfig = config
        PandaKitLog.isEnabled = config.isDebugLogging
    }

    public fun setup(block: PandaKitSharedConfig.Builder.() -> Unit) {
        val builder = PandaKitSharedConfig.Builder().apply(block)
        val builtConfig = builder.build()
        setup(builtConfig)
        if (builder.hasConfiguredTracker) {
            PandaKitAnalytics.setTracker(builder.analyticsTracker)
        }
    }

    public fun resolveLocale(context: Context): Locale? {
        val provider = sharedConfig.localeProvider ?: return null
        return try {
            provider.invoke(context)
        } catch (throwable: Throwable) {
            if (throwable is CancellationException) throw throwable
            PandaKitLog.warn(
                tag = LOG_TAG,
                message = "Shared PandaKit localeProvider threw an exception.",
                throwable = throwable,
            )
            null
        }
    }

    public fun invokeBeforeExternalFlowSafely(moduleHook: (() -> Unit)?) {
        val hook = moduleHook ?: sharedConfig.onBeforeExternalFlow ?: return
        try {
            hook.invoke()
        } catch (throwable: Throwable) {
            if (throwable is CancellationException) throw throwable
            PandaKitLog.warn(
                tag = LOG_TAG,
                message = "onBeforeExternalFlow hook threw an exception.",
                throwable = throwable,
            )
        }
    }

    public fun reset() {
        sharedConfig = PandaKitSharedConfig()
        lowRatingHandler = null
        PandaKitLog.isEnabled = false
        PandaKitAnalytics.clearTrackers()
        PandaKitAnalytics.clearRecentEvents()
    }
}
