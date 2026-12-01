package com.panda.kit.update

import android.app.Activity
import android.graphics.drawable.Drawable
import android.view.View
import androidx.annotation.ColorInt
import androidx.annotation.DrawableRes
import androidx.annotation.Keep
import com.panda.kit.core.PandaKitBrandColors
import kotlinx.coroutines.flow.StateFlow

@Keep
public data class UpdateUiState(
    public val priorityMode: UpdatePriorityMode,
    public val badgeText: String,
    public val title: String,
    public val description: String,
    public val versionLabel: String,
    public val whatsNewHeaderText: String = "",
    public val whatsNewItems: List<String>,
    public val updateButtonText: String,
    public val laterButtonText: String,
    public val isCancelable: Boolean,
    public val appName: String,
    public val logoDrawable: Drawable? = null,
    @DrawableRes public val logoResId: Int = 0,
)

@Keep
public class UpdateUiActions(
    public val onUpdateClick: () -> Unit,
    public val onCancelClick: () -> Unit,
)

@Keep
public data class PandaUpdateStyle(
    @ColorInt public val dialogSurfaceColor: Int? = null,
    @ColorInt public val dialogBorderColor: Int? = null,
    @ColorInt public val logoFrameBackgroundColor: Int? = null,
    @ColorInt public val badgeBackgroundColor: Int? = null,
    @ColorInt public val badgeTextColor: Int? = null,
    @ColorInt public val titleTextColor: Int? = null,
    @ColorInt public val descriptionTextColor: Int? = null,
    @ColorInt public val whatsNewBackgroundColor: Int? = null,
    @ColorInt public val whatsNewTextColor: Int? = null,
    @ColorInt public val primaryButtonColor: Int? = null,
    @ColorInt public val primaryButtonTextColor: Int? = null,
    @ColorInt public val secondaryButtonColor: Int? = null,
    @ColorInt public val secondaryButtonTextColor: Int? = null,
    @DrawableRes public val badgeIconResId: Int = 0,
) {
    @Keep
    public companion object {
        private const val BRAND_BORDER_ALPHA: Int = 0x4D

        public fun brand(@ColorInt accentColor: Int): PandaUpdateStyle = PandaUpdateStyle(
            dialogBorderColor = PandaKitBrandColors.withAlpha(color = accentColor, alpha = BRAND_BORDER_ALPHA),
            primaryButtonColor = accentColor,
            primaryButtonTextColor = PandaKitBrandColors.contrastTextOn(backgroundColor = accentColor),
        )
    }
}

public fun interface PandaUpdateXmlBinder {
    public fun onBind(
        rootView: View,
        state: UpdateUiState,
        actions: UpdateUiActions,
    )
}

public interface PandaUpdateDialogRenderer {
    public fun createContentView(
        activity: Activity,
        stateFlow: StateFlow<UpdateUiState>,
        actions: UpdateUiActions,
    ): View
}

@Keep
public data class PandaUpdateCallbacks(
    public val onDialogShown: ((priorityMode: UpdatePriorityMode) -> Unit)? = null,
    public val onUpdateClicked: ((priorityMode: UpdatePriorityMode, willRouteToStore: Boolean) -> Boolean)? = null,
    public val onCancelClicked: ((dismissSource: UpdateDismissSource, dismissCount: Int) -> Unit)? = null,
    public val onFlexibleUpdateDownloaded: (() -> Unit)? = null,
    public val onStoreFlowFinished: ((flowType: UpdateStoreFlowType, isSuccess: Boolean) -> Unit)? = null,
)
