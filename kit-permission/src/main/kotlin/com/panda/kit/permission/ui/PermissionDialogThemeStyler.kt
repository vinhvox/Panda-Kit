package com.panda.kit.permission.ui

import android.app.Activity
import android.content.Context
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.panda.kit.core.PandaKit
import com.panda.kit.core.PandaKitBrandColors
import com.panda.kit.permission.PandaPermissionConfig
import com.panda.kit.permission.PandaPermissionStyle
import com.panda.kit.permission.PermissionDialogContent
import com.panda.kit.permission.PermissionThemeMode
import com.panda.kit.permission.R
import kotlin.math.roundToInt

internal data class PermissionDialogPalette(
    val surfaceColor: Int,
    val borderColor: Int,
    val iconFrameBgColor: Int,
    val badgeBgColor: Int,
    val badgeTextColor: Int,
    val titleTextColor: Int,
    val descriptionTextColor: Int,
    val stepsBoxBgColor: Int,
    val stepsTextColor: Int,
    val primaryBtnColor: Int,
    val primaryBtnTextColor: Int,
    val secondaryBtnColor: Int,
    val secondaryBtnTextColor: Int,
    val rippleColor: Int,
)

internal object PermissionDialogThemeStyler {
    private const val HAIRLINE_BORDER_DP: Float = 0.5f
    private const val MIN_BORDER_PX: Int = 1
    private const val HORIZONTAL_MARGIN_SIDES: Int = 2
    private const val RIPPLE_ALPHA: Int = 0x33

    internal fun resolveEffectiveStyle(
        config: PandaPermissionConfig,
        contentOverride: PermissionDialogContent?,
    ): PandaPermissionStyle {
        val sharedBrandStyle = PandaKit.sharedConfig.brandColor?.let(PandaPermissionStyle::brand)
        val withConfig = mergeStyles(
            baseStyle = sharedBrandStyle ?: PandaPermissionStyle(),
            overrideStyle = config.style,
        )
        return mergeStyles(
            baseStyle = withConfig,
            overrideStyle = contentOverride?.styleOverride,
        )
    }

    internal fun mergeStyles(
        baseStyle: PandaPermissionStyle,
        overrideStyle: PandaPermissionStyle?,
    ): PandaPermissionStyle {
        if (overrideStyle == null) return baseStyle
        return PandaPermissionStyle(
            dialogSurfaceColor = overrideStyle.dialogSurfaceColor ?: baseStyle.dialogSurfaceColor,
            dialogBorderColor = overrideStyle.dialogBorderColor ?: baseStyle.dialogBorderColor,
            iconFrameBackgroundColor = overrideStyle.iconFrameBackgroundColor
                ?: baseStyle.iconFrameBackgroundColor,
            badgeBackgroundColor = overrideStyle.badgeBackgroundColor ?: baseStyle.badgeBackgroundColor,
            badgeTextColor = overrideStyle.badgeTextColor ?: baseStyle.badgeTextColor,
            titleTextColor = overrideStyle.titleTextColor ?: baseStyle.titleTextColor,
            descriptionTextColor = overrideStyle.descriptionTextColor ?: baseStyle.descriptionTextColor,
            stepsBoxBackgroundColor = overrideStyle.stepsBoxBackgroundColor ?: baseStyle.stepsBoxBackgroundColor,
            stepsTextColor = overrideStyle.stepsTextColor ?: baseStyle.stepsTextColor,
            primaryButtonColor = overrideStyle.primaryButtonColor ?: baseStyle.primaryButtonColor,
            primaryButtonTextColor = overrideStyle.primaryButtonTextColor ?: baseStyle.primaryButtonTextColor,
            secondaryButtonColor = overrideStyle.secondaryButtonColor ?: baseStyle.secondaryButtonColor,
            secondaryButtonTextColor = overrideStyle.secondaryButtonTextColor
                ?: baseStyle.secondaryButtonTextColor,
        )
    }

    internal fun resolvePalette(
        context: Context,
        themeMode: PermissionThemeMode,
        style: PandaPermissionStyle,
    ): PermissionDialogPalette {
        val isNight = when (themeMode) {
            PermissionThemeMode.DARK -> true
            PermissionThemeMode.LIGHT -> false
            PermissionThemeMode.SYSTEM -> isSystemNightMode(context)
        }
        val base = if (isNight) {
            PermissionDialogPalette(
                surfaceColor = ContextCompat.getColor(context, R.color.pandakit_perm_dark_surface),
                borderColor = ContextCompat.getColor(context, R.color.pandakit_perm_dark_border),
                iconFrameBgColor = ContextCompat.getColor(context, R.color.pandakit_perm_dark_icon_frame_bg),
                badgeBgColor = ContextCompat.getColor(context, R.color.pandakit_perm_dark_badge_bg),
                badgeTextColor = ContextCompat.getColor(context, R.color.pandakit_perm_dark_badge_text),
                titleTextColor = ContextCompat.getColor(context, R.color.pandakit_perm_dark_title_text),
                descriptionTextColor = ContextCompat.getColor(context, R.color.pandakit_perm_dark_desc_text),
                stepsBoxBgColor = ContextCompat.getColor(context, R.color.pandakit_perm_dark_steps_bg),
                stepsTextColor = ContextCompat.getColor(context, R.color.pandakit_perm_dark_steps_text),
                primaryBtnColor = ContextCompat.getColor(context, R.color.pandakit_perm_dark_primary_btn_bg),
                primaryBtnTextColor = ContextCompat.getColor(context, R.color.pandakit_perm_dark_primary_btn_text),
                secondaryBtnColor = ContextCompat.getColor(context, R.color.pandakit_perm_dark_secondary_btn_bg),
                secondaryBtnTextColor = ContextCompat.getColor(context, R.color.pandakit_perm_dark_secondary_btn_text),
                rippleColor = ContextCompat.getColor(context, R.color.pandakit_perm_ripple),
            )
        } else {
            PermissionDialogPalette(
                surfaceColor = ContextCompat.getColor(context, R.color.pandakit_perm_light_surface),
                borderColor = ContextCompat.getColor(context, R.color.pandakit_perm_light_border),
                iconFrameBgColor = ContextCompat.getColor(context, R.color.pandakit_perm_light_icon_frame_bg),
                badgeBgColor = ContextCompat.getColor(context, R.color.pandakit_perm_light_badge_bg),
                badgeTextColor = ContextCompat.getColor(context, R.color.pandakit_perm_light_badge_text),
                titleTextColor = ContextCompat.getColor(context, R.color.pandakit_perm_light_title_text),
                descriptionTextColor = ContextCompat.getColor(context, R.color.pandakit_perm_light_desc_text),
                stepsBoxBgColor = ContextCompat.getColor(context, R.color.pandakit_perm_light_steps_bg),
                stepsTextColor = ContextCompat.getColor(context, R.color.pandakit_perm_light_steps_text),
                primaryBtnColor = ContextCompat.getColor(context, R.color.pandakit_perm_light_primary_btn_bg),
                primaryBtnTextColor = ContextCompat.getColor(context, R.color.pandakit_perm_light_primary_btn_text),
                secondaryBtnColor = ContextCompat.getColor(context, R.color.pandakit_perm_light_secondary_btn_bg),
                secondaryBtnTextColor = ContextCompat.getColor(context, R.color.pandakit_perm_light_secondary_btn_text),
                rippleColor = ContextCompat.getColor(context, R.color.pandakit_perm_ripple),
            )
        }

        return base.copy(
            surfaceColor = style.dialogSurfaceColor ?: base.surfaceColor,
            borderColor = style.dialogBorderColor ?: base.borderColor,
            iconFrameBgColor = style.iconFrameBackgroundColor ?: base.iconFrameBgColor,
            badgeBgColor = style.badgeBackgroundColor ?: base.badgeBgColor,
            badgeTextColor = style.badgeTextColor ?: base.badgeTextColor,
            titleTextColor = style.titleTextColor ?: base.titleTextColor,
            descriptionTextColor = style.descriptionTextColor ?: base.descriptionTextColor,
            stepsBoxBgColor = style.stepsBoxBackgroundColor ?: base.stepsBoxBgColor,
            stepsTextColor = style.stepsTextColor ?: base.stepsTextColor,
            primaryBtnColor = style.primaryButtonColor ?: base.primaryBtnColor,
            primaryBtnTextColor = style.primaryButtonTextColor ?: base.primaryBtnTextColor,
            secondaryBtnColor = style.secondaryButtonColor ?: base.secondaryBtnColor,
            secondaryBtnTextColor = style.secondaryButtonTextColor ?: base.secondaryBtnTextColor,
        )
    }

    internal fun applyToDefaultViews(
        context: Context,
        rootView: View,
        palette: PermissionDialogPalette,
    ) {
        val density = context.resources.displayMetrics.density
        val borderWidthPx = (HAIRLINE_BORDER_DP * density).roundToInt().coerceAtLeast(MIN_BORDER_PX)

        val card = rootView.findViewById<LinearLayout>(R.id.pandakit_perm_card_container)
        val dialogRadius = context.resources.getDimension(R.dimen.pandakit_perm_dialog_corner_radius)
        card?.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dialogRadius
            setColor(palette.surfaceColor)
            setStroke(borderWidthPx, palette.borderColor)
        }

        val iconFrame = rootView.findViewById<FrameLayout>(R.id.pandakit_perm_icon_frame)
        val iconFrameRadius = context.resources.getDimension(R.dimen.pandakit_perm_icon_frame_radius)
        iconFrame?.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = iconFrameRadius
            setColor(palette.iconFrameBgColor)
        }

        val badgeView = rootView.findViewById<TextView>(R.id.pandakit_perm_tv_badge)
        val badgeRadius = context.resources.getDimension(R.dimen.pandakit_perm_badge_corner_radius)
        badgeView?.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = badgeRadius
            setColor(palette.badgeBgColor)
        }
        badgeView?.setTextColor(palette.badgeTextColor)

        rootView.findViewById<TextView>(R.id.pandakit_perm_tv_title)
            ?.setTextColor(palette.titleTextColor)
        rootView.findViewById<TextView>(R.id.pandakit_perm_tv_description)
            ?.setTextColor(palette.descriptionTextColor)

        val stepsBox = rootView.findViewById<LinearLayout>(R.id.pandakit_perm_ll_steps_box)
        val stepsRadius = context.resources.getDimension(R.dimen.pandakit_perm_steps_corner_radius)
        stepsBox?.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = stepsRadius
            setColor(palette.stepsBoxBgColor)
            setStroke(borderWidthPx, palette.borderColor)
        }
        rootView.findViewById<TextView>(R.id.pandakit_perm_tv_steps_header)
            ?.setTextColor(palette.titleTextColor)

        val btnRadius = context.resources.getDimension(R.dimen.pandakit_perm_button_corner_radius)
        val primaryBtn = rootView.findViewById<TextView>(R.id.pandakit_perm_btn_confirm)
        if (primaryBtn != null) {
            val contentShape = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = btnRadius
                setColor(palette.primaryBtnColor)
            }
            val rippleColor = PandaKitBrandColors.withAlpha(palette.primaryBtnTextColor, RIPPLE_ALPHA)
            primaryBtn.background = RippleDrawable(
                ColorStateList.valueOf(rippleColor),
                contentShape,
                null,
            )
            primaryBtn.setTextColor(palette.primaryBtnTextColor)
        }

        val secondaryBtn = rootView.findViewById<TextView>(R.id.pandakit_perm_btn_cancel)
        if (secondaryBtn != null) {
            val contentShape = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = btnRadius
                setColor(palette.secondaryBtnColor)
                setStroke(borderWidthPx, palette.borderColor)
            }
            secondaryBtn.background = RippleDrawable(
                ColorStateList.valueOf(palette.rippleColor),
                contentShape,
                null,
            )
            secondaryBtn.setTextColor(palette.secondaryBtnTextColor)
        }
    }

    internal fun computeDialogWindowWidth(activity: Activity): Int {
        val displayMetrics = activity.resources.displayMetrics
        val horizontalMargin = activity.resources.getDimensionPixelSize(R.dimen.pandakit_perm_dialog_horizontal_margin)
        val maxWidth = activity.resources.getDimensionPixelSize(R.dimen.pandakit_perm_dialog_max_width)
        val availableWidth = (displayMetrics.widthPixels - horizontalMargin * HORIZONTAL_MARGIN_SIDES)
            .coerceAtLeast(0)
        return if (availableWidth > 0) availableWidth.coerceAtMost(maxWidth) else ViewGroup.LayoutParams.WRAP_CONTENT
    }

    private fun isSystemNightMode(context: Context): Boolean {
        val uiMode = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
        return uiMode == Configuration.UI_MODE_NIGHT_YES
    }
}
