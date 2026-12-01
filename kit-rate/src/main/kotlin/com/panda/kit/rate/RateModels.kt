package com.panda.kit.rate

import androidx.annotation.DrawableRes
import androidx.annotation.Keep
import androidx.annotation.LayoutRes
import androidx.annotation.StringRes
import com.panda.kit.core.PandaKitError

@Keep
public enum class StoreReviewMode {
    IN_APP_REVIEW_THEN_STORE,
    PLAY_STORE_DIRECT,
    CALLBACK_ONLY,
}

@Keep
public enum class RateThemeMode {
    SYSTEM,
    LIGHT,
    DARK,
}

@Keep
public enum class RateSkipReason {
    ALREADY_RATED,
    DISABLED,
    MAX_DISMISS_COUNT_REACHED,
    COOLDOWN_ACTIVE,
    ACTIVITY_NOT_READY,
    DIALOG_ALREADY_SHOWING,
}

@Keep
public data class RateDialogContent(
    @DrawableRes public val logoResId: Int = 0,
    public val title: String = "",
    @StringRes public val titleResId: Int = 0,
    public val description: String = "",
    @StringRes public val descriptionResId: Int = 0,
    public val rateButtonText: String = "",
    @StringRes public val rateButtonResId: Int = 0,
    public val cancelButtonText: String = "",
    @StringRes public val cancelButtonResId: Int = 0,
    public val initialSelectedStars: Int = DEFAULT_INITIAL_STARS,
    public val isCancelableOnTouchOutside: Boolean = true,
    @LayoutRes public val customLayoutResId: Int = 0,
    public val xmlBinder: PandaRateXmlBinder? = null,
    public val styleOverride: PandaRateStyle? = null,
) {
    public companion object {
        public const val MIN_STARS: Int = 1
        public const val MAX_STARS: Int = 5
        public const val UNSELECTED_STARS: Int = 0
        public const val DEFAULT_INITIAL_STARS: Int = 5
    }
}

@Keep
public sealed interface RateEvent {
    @Keep
    public data object Shown : RateEvent

    @Keep
    public data class StarChanged(
        public val selectedStars: Int,
    ) : RateEvent

    @Keep
    public data class Submitted(
        public val selectedStars: Int,
        public val isRoutedToStoreReview: Boolean,
    ) : RateEvent

    @Keep
    public data class Cancelled(
        public val dismissCount: Int,
        public val dismissSource: RateDismissSource = RateDismissSource.CANCEL_BUTTON,
    ) : RateEvent

    @Keep
    public data class Skipped(
        public val reason: RateSkipReason,
    ) : RateEvent

    @Keep
    public data class Error(
        public val error: PandaKitError,
    ) : RateEvent
}

public fun interface PandaRateListener {
    public fun onEvent(event: RateEvent)
}

@Keep
public data class RateStatusSnapshot(
    public val isEnabled: Boolean,
    public val hasRated: Boolean,
    public val lastSubmittedStars: Int,
    public val dismissCount: Int,
    public val lastShownAtMillis: Long,
)
