package com.panda.kit.rate

import android.app.Activity
import android.graphics.drawable.Drawable
import android.view.View
import androidx.annotation.ColorInt
import androidx.annotation.DrawableRes
import androidx.annotation.Keep
import com.panda.kit.core.PandaKitBrandColors
import kotlinx.coroutines.flow.StateFlow

@Keep
public enum class RateDismissSource {
    CANCEL_BUTTON,
    BACK_PRESS,
    TOUCH_OUTSIDE,
}

@Keep
public enum class StoreFlowType {
    IN_APP_REVIEW,
    PLAY_STORE_LISTING,
}

@Keep
public data class RateUiState(
    public val selectedStars: Int,
    public val title: String,
    public val description: String,
    public val rateButtonText: String,
    public val cancelButtonText: String,
    public val starStatusLabel: String,
    public val isSubmitEnabled: Boolean,
    public val isRoutingToStore: Boolean = false,
    public val appName: String,
    @DrawableRes public val emotionDrawableResId: Int = 0,
    public val logoDrawable: Drawable? = null,
    @DrawableRes public val logoResId: Int = 0,
    public val logoContentDescription: String = "",
    public val closeContentDescription: String = "",
    public val starContentDescriptions: List<String> = emptyList(),
)

@Keep
public class RateUiActions(
    public val onSelectStars: (stars: Int) -> Unit,
    public val onSubmitClick: () -> Unit,
    public val onCancelClick: () -> Unit,
)

@Keep
public data class PandaRateStyle(
    @ColorInt public val dialogSurfaceColor: Int? = null,
    @ColorInt public val dialogBorderColor: Int? = null,
    @ColorInt public val logoFrameBackgroundColor: Int? = null,
    @ColorInt public val titleTextColor: Int? = null,
    @ColorInt public val descriptionTextColor: Int? = null,
    @ColorInt public val starStatusTextColor: Int? = null,
    @ColorInt public val primaryButtonColor: Int? = null,
    @ColorInt public val primaryButtonEndColor: Int? = null,
    @ColorInt public val primaryButtonDisabledColor: Int? = null,
    @ColorInt public val primaryButtonTextColor: Int? = null,
    @ColorInt public val secondaryButtonColor: Int? = null,
    @ColorInt public val secondaryButtonTextColor: Int? = null,
    @DrawableRes public val filledStarDrawableResId: Int = 0,
    @DrawableRes public val outlineStarDrawableResId: Int = 0,
) {
    @Keep
    public companion object {
        public fun brand(@ColorInt accentColor: Int): PandaRateStyle = PandaRateStyle(
            dialogBorderColor = PandaKitBrandColors.withAlpha(accentColor, 0x4D),
            primaryButtonColor = accentColor,
            primaryButtonEndColor = accentColor,
            primaryButtonTextColor = PandaKitBrandColors.contrastTextOn(accentColor),
        )
    }
}

public fun interface PandaRateXmlBinder {
    public fun onBind(
        rootView: View,
        state: RateUiState,
        actions: RateUiActions,
    )
}

public interface PandaRateDialogRenderer {
    public fun createContentView(
        activity: Activity,
        stateFlow: StateFlow<RateUiState>,
        actions: RateUiActions,
    ): View
}

@Keep
public data class PandaRateCallbacks(
    public val onDialogShown: (() -> Unit)? = null,
    public val onStarClicked: ((selectedStars: Int, previousStars: Int) -> Unit)? = null,
    public val onRateClicked: ((selectedStars: Int, willRouteToStore: Boolean) -> Boolean)? = null,
    public val onCancelClicked: ((dismissSource: RateDismissSource, selectedStars: Int, dismissCount: Int) -> Unit)? = null,
    public val onStoreFlowFinished: ((flowType: StoreFlowType, isSuccess: Boolean) -> Unit)? = null,
)
