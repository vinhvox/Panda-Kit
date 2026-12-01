package com.panda.kit.feedback

import android.app.Activity
import android.view.View
import androidx.annotation.ColorInt
import androidx.annotation.DrawableRes
import androidx.annotation.Keep
import com.panda.kit.core.PandaKitBrandColors
import kotlinx.coroutines.flow.StateFlow

@Keep
public data class FeedbackReasonChipUiModel(
    public val id: String,
    public val label: String,
    public val isSelected: Boolean,
)

@Keep
public data class FeedbackUiState(
    public val ratingStars: Int?,
    @DrawableRes public val iconResId: Int,
    public val badgeText: String,
    public val title: String,
    public val description: String,
    public val reasonSectionLabel: String,
    public val reasons: List<FeedbackReasonChipUiModel>,
    public val message: String,
    public val messageHint: String,
    public val maxMessageLength: Int,
    public val charCountLabel: String,
    public val showDeviceInfoToggle: Boolean,
    public val includeDeviceInfo: Boolean,
    public val deviceInfoLabel: String,
    public val deviceSummaryLine: String,
    public val submitButtonText: String,
    public val cancelButtonText: String,
    public val iconContentDescription: String,
    public val isSubmitEnabled: Boolean,
    public val isCancelable: Boolean,
)

@Keep
public class FeedbackUiActions(
    public val onToggleReason: (reasonId: String) -> Unit,
    public val onMessageChanged: (message: String) -> Unit,
    public val onToggleDeviceInfo: (includeDeviceInfo: Boolean) -> Unit,
    public val onSubmitClick: () -> Unit,
    public val onCancelClick: () -> Unit,
)

@Keep
public data class PandaFeedbackStyle(
    @ColorInt public val dialogSurfaceColor: Int? = null,
    @ColorInt public val dialogBorderColor: Int? = null,
    @ColorInt public val iconFrameBackgroundColor: Int? = null,
    @ColorInt public val badgeBackgroundColor: Int? = null,
    @ColorInt public val badgeTextColor: Int? = null,
    @ColorInt public val titleTextColor: Int? = null,
    @ColorInt public val descriptionTextColor: Int? = null,
    @ColorInt public val chipUnselectedBackgroundColor: Int? = null,
    @ColorInt public val chipUnselectedBorderColor: Int? = null,
    @ColorInt public val chipUnselectedTextColor: Int? = null,
    @ColorInt public val chipSelectedBackgroundColor: Int? = null,
    @ColorInt public val chipSelectedBorderColor: Int? = null,
    @ColorInt public val chipSelectedTextColor: Int? = null,
    @ColorInt public val inputBackgroundColor: Int? = null,
    @ColorInt public val inputBorderColor: Int? = null,
    @ColorInt public val inputTextColor: Int? = null,
    @ColorInt public val primaryButtonColor: Int? = null,
    @ColorInt public val primaryButtonTextColor: Int? = null,
    @ColorInt public val secondaryButtonColor: Int? = null,
    @ColorInt public val secondaryButtonTextColor: Int? = null,
) {
    @Keep
    public companion object {
        private const val BRAND_BORDER_ALPHA: Int = 0x4D
        private const val BRAND_BADGE_ALPHA: Int = 0x24
        private const val BRAND_CHIP_BG_ALPHA: Int = 0x22

        public fun brand(@ColorInt accentColor: Int): PandaFeedbackStyle = PandaFeedbackStyle(
            dialogBorderColor = PandaKitBrandColors.withAlpha(accentColor, BRAND_BORDER_ALPHA),
            badgeBackgroundColor = PandaKitBrandColors.withAlpha(accentColor, BRAND_BADGE_ALPHA),
            badgeTextColor = accentColor,
            chipSelectedBackgroundColor = PandaKitBrandColors.withAlpha(accentColor, BRAND_CHIP_BG_ALPHA),
            chipSelectedBorderColor = accentColor,
            chipSelectedTextColor = accentColor,
            primaryButtonColor = accentColor,
            primaryButtonTextColor = PandaKitBrandColors.contrastTextOn(accentColor),
        )
    }
}

public fun interface PandaFeedbackXmlBinder {
    public fun onBind(
        rootView: View,
        state: FeedbackUiState,
        actions: FeedbackUiActions,
    )
}

public interface PandaFeedbackDialogRenderer {
    public fun createContentView(
        activity: Activity,
        stateFlow: StateFlow<FeedbackUiState>,
        actions: FeedbackUiActions,
    ): View
}

@Keep
public data class PandaFeedbackCallbacks(
    public val onDialogShown: ((ratingStars: Int?) -> Unit)? = null,
    public val onSubmitted: ((submission: FeedbackSubmission) -> Unit)? = null,
    public val onDispatchFinished: ((submissionId: String, isSuccess: Boolean) -> Unit)? = null,
    public val onCancelled: ((ratingStars: Int?, source: FeedbackDismissSource) -> Unit)? = null,
)
