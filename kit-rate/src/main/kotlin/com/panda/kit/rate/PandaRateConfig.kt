package com.panda.kit.rate

import android.app.Activity
import android.content.Context
import androidx.annotation.ColorInt
import androidx.annotation.Keep
import androidx.annotation.LayoutRes
import java.util.Locale

@Keep
public data class PandaRateConfig(
    public val minStarsForStoreReview: Int = DEFAULT_MIN_STARS_FOR_STORE,
    public val storeReviewMode: StoreReviewMode = StoreReviewMode.IN_APP_REVIEW_THEN_STORE,
    public val themeMode: RateThemeMode = RateThemeMode.DARK,
    public val cooldownMillis: Long = DEFAULT_COOLDOWN_MILLIS,
    public val maxDismissCount: Int = DEFAULT_MAX_DISMISS_COUNT,
    public val localeProvider: ((Context) -> Locale?)? = null,
    public val customPackageNameForStore: String = "",
    public val defaultContent: RateDialogContent = RateDialogContent(),
    @LayoutRes public val customDialogLayoutResId: Int = 0,
    public val xmlBinder: PandaRateXmlBinder? = null,
    public val style: PandaRateStyle = PandaRateStyle(),
    public val callbacks: PandaRateCallbacks = PandaRateCallbacks(),
    public val isAnalyticsEnabled: Boolean = true,
    public val analyticsEventPrefix: String = DEFAULT_ANALYTICS_PREFIX,
    public val onBeforeExternalFlow: (() -> Unit)? = null,
    public val onLowRatingFeedback: ((selectedStars: Int) -> Unit)? = null,
    public val onLowRatingWithActivity: ((activity: Activity, selectedStars: Int) -> Unit)? = null,
    public val listener: PandaRateListener? = null,
) {
    public class Builder {
        public var minStarsForStoreReview: Int = DEFAULT_MIN_STARS_FOR_STORE
        public var storeReviewMode: StoreReviewMode = StoreReviewMode.IN_APP_REVIEW_THEN_STORE
        public var themeMode: RateThemeMode = RateThemeMode.DARK
        public var cooldownMillis: Long = DEFAULT_COOLDOWN_MILLIS
        public var maxDismissCount: Int = DEFAULT_MAX_DISMISS_COUNT
        public var localeProvider: ((Context) -> Locale?)? = null
        public var customPackageNameForStore: String = ""
        public var defaultContent: RateDialogContent = RateDialogContent()

        @LayoutRes
        public var customDialogLayoutResId: Int = 0

        public var xmlBinder: PandaRateXmlBinder? = null
        public var style: PandaRateStyle = PandaRateStyle()
        public var callbacks: PandaRateCallbacks = PandaRateCallbacks()
        public var isAnalyticsEnabled: Boolean = true
        public var analyticsEventPrefix: String = DEFAULT_ANALYTICS_PREFIX
        public var onBeforeExternalFlow: (() -> Unit)? = null
        public var onLowRatingFeedback: ((selectedStars: Int) -> Unit)? = null
        public var onLowRatingWithActivity: ((activity: Activity, selectedStars: Int) -> Unit)? = null
        public var listener: PandaRateListener? = null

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

        public fun brandColor(@ColorInt accentColor: Int) {
            style = PandaRateStyle.brand(accentColor)
        }

        public fun onEvent(block: (RateEvent) -> Unit) {
            listener = PandaRateListener(block)
        }

        public fun build(): PandaRateConfig = PandaRateConfig(
            minStarsForStoreReview = minStarsForStoreReview.coerceIn(
                RateDialogContent.MIN_STARS,
                RateDialogContent.MAX_STARS,
            ),
            storeReviewMode = storeReviewMode,
            themeMode = themeMode,
            cooldownMillis = cooldownMillis.coerceAtLeast(0L),
            maxDismissCount = maxDismissCount.coerceAtLeast(UNLIMITED_DISMISS_COUNT),
            localeProvider = localeProvider,
            customPackageNameForStore = customPackageNameForStore.trim(),
            defaultContent = defaultContent,
            customDialogLayoutResId = customDialogLayoutResId,
            xmlBinder = xmlBinder,
            style = style,
            callbacks = callbacks,
            isAnalyticsEnabled = isAnalyticsEnabled,
            analyticsEventPrefix = analyticsEventPrefix.ifBlank { DEFAULT_ANALYTICS_PREFIX },
            onBeforeExternalFlow = onBeforeExternalFlow,
            onLowRatingFeedback = onLowRatingFeedback,
            onLowRatingWithActivity = onLowRatingWithActivity,
            listener = listener,
        )
    }

    @Keep
    public companion object {
        public const val DEFAULT_MIN_STARS_FOR_STORE: Int = 4
        public const val DEFAULT_COOLDOWN_MILLIS: Long = 24L * 60L * 60L * 1_000L
        public const val UNLIMITED_DISMISS_COUNT: Int = 0
        public const val DEFAULT_MAX_DISMISS_COUNT: Int = 3
        public const val DEFAULT_ANALYTICS_PREFIX: String = "panda_rate"
    }
}

public inline fun pandaRateConfig(
    block: PandaRateConfig.Builder.() -> Unit,
): PandaRateConfig = PandaRateConfig.Builder().apply(block).build()
