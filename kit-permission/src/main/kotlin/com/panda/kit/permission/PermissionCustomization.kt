package com.panda.kit.permission

import android.app.Activity
import android.view.View
import androidx.annotation.ColorInt
import androidx.annotation.DrawableRes
import androidx.annotation.Keep
import com.panda.kit.core.PandaKitBrandColors
import kotlinx.coroutines.flow.StateFlow

@Keep
public data class PermissionUiState(
    public val permissionId: String,
    public val step: PermissionDialogStep,
    @DrawableRes public val iconResId: Int,
    public val badgeText: String,
    public val title: String,
    public val description: String,
    public val stepsHeaderText: String,
    public val stepItems: List<String>,
    public val confirmButtonText: String,
    public val cancelButtonText: String,
    public val iconContentDescription: String,
    public val isCancelable: Boolean,
    public val isSpecialAccess: Boolean,
)

@Keep
public class PermissionUiActions(
    public val onConfirmClick: () -> Unit,
    public val onCancelClick: () -> Unit,
)

@Keep
public data class PandaPermissionStyle(
    @ColorInt public val dialogSurfaceColor: Int? = null,
    @ColorInt public val dialogBorderColor: Int? = null,
    @ColorInt public val iconFrameBackgroundColor: Int? = null,
    @ColorInt public val badgeBackgroundColor: Int? = null,
    @ColorInt public val badgeTextColor: Int? = null,
    @ColorInt public val titleTextColor: Int? = null,
    @ColorInt public val descriptionTextColor: Int? = null,
    @ColorInt public val stepsBoxBackgroundColor: Int? = null,
    @ColorInt public val stepsTextColor: Int? = null,
    @ColorInt public val primaryButtonColor: Int? = null,
    @ColorInt public val primaryButtonTextColor: Int? = null,
    @ColorInt public val secondaryButtonColor: Int? = null,
    @ColorInt public val secondaryButtonTextColor: Int? = null,
) {
    @Keep
    public companion object {
        private const val BRAND_BORDER_ALPHA: Int = 0x4D
        private const val BRAND_BADGE_ALPHA: Int = 0x24

        public fun brand(@ColorInt accentColor: Int): PandaPermissionStyle = PandaPermissionStyle(
            dialogBorderColor = PandaKitBrandColors.withAlpha(accentColor, BRAND_BORDER_ALPHA),
            badgeBackgroundColor = PandaKitBrandColors.withAlpha(accentColor, BRAND_BADGE_ALPHA),
            badgeTextColor = accentColor,
            primaryButtonColor = accentColor,
            primaryButtonTextColor = PandaKitBrandColors.contrastTextOn(accentColor),
        )
    }
}

public fun interface PandaPermissionXmlBinder {
    public fun onBind(
        rootView: View,
        state: PermissionUiState,
        actions: PermissionUiActions,
    )
}

public interface PandaPermissionDialogRenderer {
    public fun createContentView(
        activity: Activity,
        stateFlow: StateFlow<PermissionUiState>,
        actions: PermissionUiActions,
    ): View
}

@Keep
public data class PandaPermissionCallbacks(
    public val onDisclosureShown: ((permission: PandaPermissionType, step: PermissionDialogStep) -> Unit)? = null,
    public val onDisclosureConfirmed: ((permission: PandaPermissionType, step: PermissionDialogStep) -> Unit)? = null,
    public val onDisclosureCancelled: ((permission: PandaPermissionType, step: PermissionDialogStep, source: PermissionDismissSource) -> Unit)? = null,
    public val onSettingsOpened: ((permission: PandaPermissionType) -> Unit)? = null,
    public val onPermissionResult: ((result: PermissionResult) -> Unit)? = null,
)
