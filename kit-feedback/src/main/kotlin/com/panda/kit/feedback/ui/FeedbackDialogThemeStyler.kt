package com.panda.kit.feedback.ui

import android.app.Activity
import android.app.Dialog
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.panda.kit.core.PandaKit
import com.panda.kit.feedback.FeedbackThemeMode
import com.panda.kit.feedback.PandaFeedbackStyle
import com.panda.kit.feedback.R
import kotlin.math.roundToInt

internal data class FeedbackDialogPalette(
    val surfaceColor: Int,
    val borderColor: Int,
    val iconFrameColor: Int,
    val badgeBgColor: Int,
    val badgeTextColor: Int,
    val textPrimaryColor: Int,
    val textSecondaryColor: Int,
    val chipUnselectedBgColor: Int,
    val chipUnselectedBorderColor: Int,
    val chipUnselectedTextColor: Int,
    val chipSelectedBgColor: Int,
    val chipSelectedBorderColor: Int,
    val chipSelectedTextColor: Int,
    val inputBgColor: Int,
    val inputBorderColor: Int,
    val inputTextColor: Int,
    val inputHintColor: Int,
    val primaryButtonColor: Int,
    val primaryButtonTextColor: Int,
    val primaryButtonDisabledColor: Int,
    val secondaryButtonColor: Int,
    val secondaryButtonTextColor: Int,
    val primaryRippleColor: Int,
    val secondaryRippleColor: Int,
)

internal object FeedbackDialogThemeStyler {
    private const val HAIRLINE_BORDER_DP: Float = 0.5f
    private const val CHIP_BORDER_DP: Float = 1.0f
    private const val MIN_BORDER_PX: Int = 1

    internal fun resolveEffectiveStyle(
        configStyle: PandaFeedbackStyle,
        overrideStyle: PandaFeedbackStyle?,
    ): PandaFeedbackStyle {
        val brandBase = PandaKit.sharedConfig.brandColor?.let(PandaFeedbackStyle::brand) ?: PandaFeedbackStyle()
        val configMerged = mergeStyles(baseStyle = brandBase, overrideStyle = configStyle)
        return mergeStyles(baseStyle = configMerged, overrideStyle = overrideStyle)
    }

    internal fun mergeStyles(
        baseStyle: PandaFeedbackStyle,
        overrideStyle: PandaFeedbackStyle?,
    ): PandaFeedbackStyle {
        if (overrideStyle == null) return baseStyle
        return PandaFeedbackStyle(
            dialogSurfaceColor = overrideStyle.dialogSurfaceColor ?: baseStyle.dialogSurfaceColor,
            dialogBorderColor = overrideStyle.dialogBorderColor ?: baseStyle.dialogBorderColor,
            iconFrameBackgroundColor = overrideStyle.iconFrameBackgroundColor ?: baseStyle.iconFrameBackgroundColor,
            badgeBackgroundColor = overrideStyle.badgeBackgroundColor ?: baseStyle.badgeBackgroundColor,
            badgeTextColor = overrideStyle.badgeTextColor ?: baseStyle.badgeTextColor,
            titleTextColor = overrideStyle.titleTextColor ?: baseStyle.titleTextColor,
            descriptionTextColor = overrideStyle.descriptionTextColor ?: baseStyle.descriptionTextColor,
            chipUnselectedBackgroundColor = overrideStyle.chipUnselectedBackgroundColor
                ?: baseStyle.chipUnselectedBackgroundColor,
            chipUnselectedBorderColor = overrideStyle.chipUnselectedBorderColor ?: baseStyle.chipUnselectedBorderColor,
            chipUnselectedTextColor = overrideStyle.chipUnselectedTextColor ?: baseStyle.chipUnselectedTextColor,
            chipSelectedBackgroundColor = overrideStyle.chipSelectedBackgroundColor
                ?: baseStyle.chipSelectedBackgroundColor,
            chipSelectedBorderColor = overrideStyle.chipSelectedBorderColor ?: baseStyle.chipSelectedBorderColor,
            chipSelectedTextColor = overrideStyle.chipSelectedTextColor ?: baseStyle.chipSelectedTextColor,
            inputBackgroundColor = overrideStyle.inputBackgroundColor ?: baseStyle.inputBackgroundColor,
            inputBorderColor = overrideStyle.inputBorderColor ?: baseStyle.inputBorderColor,
            inputTextColor = overrideStyle.inputTextColor ?: baseStyle.inputTextColor,
            primaryButtonColor = overrideStyle.primaryButtonColor ?: baseStyle.primaryButtonColor,
            primaryButtonTextColor = overrideStyle.primaryButtonTextColor ?: baseStyle.primaryButtonTextColor,
            secondaryButtonColor = overrideStyle.secondaryButtonColor ?: baseStyle.secondaryButtonColor,
            secondaryButtonTextColor = overrideStyle.secondaryButtonTextColor ?: baseStyle.secondaryButtonTextColor,
        )
    }

    internal fun resolvePalette(
        activity: Activity,
        themeMode: FeedbackThemeMode,
    ): FeedbackDialogPalette {
        val isDarkTheme = when (themeMode) {
            FeedbackThemeMode.LIGHT -> false
            FeedbackThemeMode.DARK -> true
            FeedbackThemeMode.SYSTEM -> {
                val nightModeFlags = activity.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
                nightModeFlags == Configuration.UI_MODE_NIGHT_YES
            }
        }
        fun pickColor(darkResId: Int, lightResId: Int): Int =
            activity.getColor(if (isDarkTheme) darkResId else lightResId)

        return FeedbackDialogPalette(
            surfaceColor = pickColor(
                darkResId = R.color.pandakit_feedback_dark_surface,
                lightResId = R.color.pandakit_feedback_light_surface,
            ),
            borderColor = pickColor(
                darkResId = R.color.pandakit_feedback_dark_border,
                lightResId = R.color.pandakit_feedback_light_border,
            ),
            iconFrameColor = pickColor(
                darkResId = R.color.pandakit_feedback_dark_icon_frame,
                lightResId = R.color.pandakit_feedback_light_icon_frame,
            ),
            badgeBgColor = pickColor(
                darkResId = R.color.pandakit_feedback_dark_badge_bg,
                lightResId = R.color.pandakit_feedback_light_badge_bg,
            ),
            badgeTextColor = pickColor(
                darkResId = R.color.pandakit_feedback_dark_badge_text,
                lightResId = R.color.pandakit_feedback_light_badge_text,
            ),
            textPrimaryColor = pickColor(
                darkResId = R.color.pandakit_feedback_dark_text_primary,
                lightResId = R.color.pandakit_feedback_light_text_primary,
            ),
            textSecondaryColor = pickColor(
                darkResId = R.color.pandakit_feedback_dark_text_secondary,
                lightResId = R.color.pandakit_feedback_light_text_secondary,
            ),
            chipUnselectedBgColor = pickColor(
                darkResId = R.color.pandakit_feedback_dark_chip_unselected_bg,
                lightResId = R.color.pandakit_feedback_light_chip_unselected_bg,
            ),
            chipUnselectedBorderColor = pickColor(
                darkResId = R.color.pandakit_feedback_dark_chip_unselected_border,
                lightResId = R.color.pandakit_feedback_light_chip_unselected_border,
            ),
            chipUnselectedTextColor = pickColor(
                darkResId = R.color.pandakit_feedback_dark_chip_unselected_text,
                lightResId = R.color.pandakit_feedback_light_chip_unselected_text,
            ),
            chipSelectedBgColor = pickColor(
                darkResId = R.color.pandakit_feedback_dark_chip_selected_bg,
                lightResId = R.color.pandakit_feedback_light_chip_selected_bg,
            ),
            chipSelectedBorderColor = pickColor(
                darkResId = R.color.pandakit_feedback_dark_chip_selected_border,
                lightResId = R.color.pandakit_feedback_light_chip_selected_border,
            ),
            chipSelectedTextColor = pickColor(
                darkResId = R.color.pandakit_feedback_dark_chip_selected_text,
                lightResId = R.color.pandakit_feedback_light_chip_selected_text,
            ),
            inputBgColor = pickColor(
                darkResId = R.color.pandakit_feedback_dark_input_bg,
                lightResId = R.color.pandakit_feedback_light_input_bg,
            ),
            inputBorderColor = pickColor(
                darkResId = R.color.pandakit_feedback_dark_input_border,
                lightResId = R.color.pandakit_feedback_light_input_border,
            ),
            inputTextColor = pickColor(
                darkResId = R.color.pandakit_feedback_dark_input_text,
                lightResId = R.color.pandakit_feedback_light_input_text,
            ),
            inputHintColor = pickColor(
                darkResId = R.color.pandakit_feedback_dark_input_hint,
                lightResId = R.color.pandakit_feedback_light_input_hint,
            ),
            primaryButtonColor = pickColor(
                darkResId = R.color.pandakit_feedback_dark_primary_btn_bg,
                lightResId = R.color.pandakit_feedback_light_primary_btn_bg,
            ),
            primaryButtonTextColor = pickColor(
                darkResId = R.color.pandakit_feedback_dark_primary_btn_text,
                lightResId = R.color.pandakit_feedback_light_primary_btn_text,
            ),
            primaryButtonDisabledColor = pickColor(
                darkResId = R.color.pandakit_feedback_dark_primary_btn_disabled_bg,
                lightResId = R.color.pandakit_feedback_light_primary_btn_disabled_bg,
            ),
            secondaryButtonColor = pickColor(
                darkResId = R.color.pandakit_feedback_dark_secondary_btn_bg,
                lightResId = R.color.pandakit_feedback_light_secondary_btn_bg,
            ),
            secondaryButtonTextColor = pickColor(
                darkResId = R.color.pandakit_feedback_dark_secondary_btn_text,
                lightResId = R.color.pandakit_feedback_light_secondary_btn_text,
            ),
            primaryRippleColor = pickColor(
                darkResId = R.color.pandakit_feedback_dark_ripple_primary,
                lightResId = R.color.pandakit_feedback_light_ripple_primary,
            ),
            secondaryRippleColor = pickColor(
                darkResId = R.color.pandakit_feedback_dark_ripple_secondary,
                lightResId = R.color.pandakit_feedback_light_ripple_secondary,
            ),
        )
    }

    internal fun applyStyleOverlay(
        basePalette: FeedbackDialogPalette,
        style: PandaFeedbackStyle,
    ): FeedbackDialogPalette = basePalette.copy(
        surfaceColor = style.dialogSurfaceColor ?: basePalette.surfaceColor,
        borderColor = style.dialogBorderColor ?: basePalette.borderColor,
        iconFrameColor = style.iconFrameBackgroundColor ?: basePalette.iconFrameColor,
        badgeBgColor = style.badgeBackgroundColor ?: basePalette.badgeBgColor,
        badgeTextColor = style.badgeTextColor ?: basePalette.badgeTextColor,
        textPrimaryColor = style.titleTextColor ?: basePalette.textPrimaryColor,
        textSecondaryColor = style.descriptionTextColor ?: basePalette.textSecondaryColor,
        chipUnselectedBgColor = style.chipUnselectedBackgroundColor ?: basePalette.chipUnselectedBgColor,
        chipUnselectedBorderColor = style.chipUnselectedBorderColor ?: basePalette.chipUnselectedBorderColor,
        chipUnselectedTextColor = style.chipUnselectedTextColor ?: basePalette.chipUnselectedTextColor,
        chipSelectedBgColor = style.chipSelectedBackgroundColor ?: basePalette.chipSelectedBgColor,
        chipSelectedBorderColor = style.chipSelectedBorderColor ?: basePalette.chipSelectedBorderColor,
        chipSelectedTextColor = style.chipSelectedTextColor ?: basePalette.chipSelectedTextColor,
        inputBgColor = style.inputBackgroundColor ?: basePalette.inputBgColor,
        inputBorderColor = style.inputBorderColor ?: basePalette.inputBorderColor,
        inputTextColor = style.inputTextColor ?: basePalette.inputTextColor,
        primaryButtonColor = style.primaryButtonColor ?: basePalette.primaryButtonColor,
        primaryButtonTextColor = style.primaryButtonTextColor ?: basePalette.primaryButtonTextColor,
        secondaryButtonColor = style.secondaryButtonColor ?: basePalette.secondaryButtonColor,
        secondaryButtonTextColor = style.secondaryButtonTextColor ?: basePalette.secondaryButtonTextColor,
    )

    internal fun applySheetPalette(
        activity: Activity,
        palette: FeedbackDialogPalette,
        cardContainer: LinearLayout,
        dragHandleView: View,
        iconFrame: FrameLayout,
        iconImageView: ImageView,
        badgeTextView: TextView,
        titleTextView: TextView,
        descriptionTextView: TextView,
        reasonSectionLabelView: TextView,
        messageEditText: EditText,
        charCountTextView: TextView,
        deviceInfoLabelView: TextView,
        deviceSummaryTextView: TextView,
        cancelButton: TextView,
        submitButton: TextView,
    ): GradientDrawable {
        val resources = activity.resources
        val density = resources.displayMetrics.density
        val hairlineWidthPx = (HAIRLINE_BORDER_DP * density).roundToInt().coerceAtLeast(MIN_BORDER_PX)
        val sheetCornerRadiusPx = resources.getDimension(R.dimen.pandakit_feedback_sheet_corner_radius)
        val iconFrameRadiusPx = resources.getDimension(R.dimen.pandakit_feedback_icon_frame_radius)
        val badgeRadiusPx = resources.getDimension(R.dimen.pandakit_feedback_badge_corner_radius)
        val inputRadiusPx = resources.getDimension(R.dimen.pandakit_feedback_input_corner_radius)
        val buttonRadiusPx = resources.getDimension(R.dimen.pandakit_feedback_button_corner_radius)

        cardContainer.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadii = floatArrayOf(
                sheetCornerRadiusPx, sheetCornerRadiusPx,
                sheetCornerRadiusPx, sheetCornerRadiusPx,
                0f, 0f,
                0f, 0f,
            )
            setColor(palette.surfaceColor)
            if (Color.alpha(palette.borderColor) > 0) {
                setStroke(hairlineWidthPx, palette.borderColor)
            }
        }

        dragHandleView.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = buttonRadiusPx
            setColor(palette.borderColor)
        }

        iconFrame.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = iconFrameRadiusPx
            setColor(palette.iconFrameColor)
        }
        iconImageView.imageTintList = ColorStateList.valueOf(palette.badgeTextColor)

        badgeTextView.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = badgeRadiusPx
            setColor(palette.badgeBgColor)
        }
        badgeTextView.setTextColor(palette.badgeTextColor)

        titleTextView.setTextColor(palette.textPrimaryColor)
        descriptionTextView.setTextColor(palette.textSecondaryColor)
        reasonSectionLabelView.setTextColor(palette.textPrimaryColor)
        charCountTextView.setTextColor(palette.textSecondaryColor)
        deviceInfoLabelView.setTextColor(palette.textPrimaryColor)
        deviceSummaryTextView.setTextColor(palette.textSecondaryColor)

        messageEditText.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = inputRadiusPx
            setColor(palette.inputBgColor)
            setStroke(hairlineWidthPx, palette.inputBorderColor)
        }
        messageEditText.setTextColor(palette.inputTextColor)
        messageEditText.setHintTextColor(palette.inputHintColor)

        val cancelShape = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = buttonRadiusPx
            setColor(palette.secondaryButtonColor)
            if (Color.alpha(palette.borderColor) > 0) {
                setStroke(hairlineWidthPx, palette.borderColor)
            }
        }
        cancelButton.background = RippleDrawable(
            ColorStateList.valueOf(palette.secondaryRippleColor),
            cancelShape,
            null,
        )
        cancelButton.setTextColor(palette.secondaryButtonTextColor)

        val primaryShape = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = buttonRadiusPx
            setColor(palette.primaryButtonDisabledColor)
        }
        submitButton.background = RippleDrawable(
            ColorStateList.valueOf(palette.primaryRippleColor),
            primaryShape,
            null,
        )
        submitButton.setTextColor(palette.primaryButtonTextColor)
        return primaryShape
    }

    internal fun applyChipStyle(
        chipView: TextView,
        palette: FeedbackDialogPalette,
        isSelected: Boolean,
    ) {
        val resources = chipView.resources
        val density = resources.displayMetrics.density
        val borderPx = (CHIP_BORDER_DP * density).roundToInt().coerceAtLeast(MIN_BORDER_PX)
        val chipRadiusPx = resources.getDimension(R.dimen.pandakit_feedback_chip_corner_radius)
        val shape = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = chipRadiusPx
            setColor(if (isSelected) palette.chipSelectedBgColor else palette.chipUnselectedBgColor)
            setStroke(
                borderPx,
                if (isSelected) palette.chipSelectedBorderColor else palette.chipUnselectedBorderColor,
            )
        }
        chipView.background = RippleDrawable(
            ColorStateList.valueOf(palette.secondaryRippleColor),
            shape,
            null,
        )
        chipView.setTextColor(if (isSelected) palette.chipSelectedTextColor else palette.chipUnselectedTextColor)
    }

    internal fun updatePrimaryButtonEnabled(
        primaryShape: GradientDrawable,
        submitButton: TextView,
        palette: FeedbackDialogPalette,
        isEnabled: Boolean,
    ) {
        submitButton.isEnabled = isEnabled
        primaryShape.setColor(if (isEnabled) palette.primaryButtonColor else palette.primaryButtonDisabledColor)
        submitButton.alpha = if (isEnabled) 1.0f else 0.55f
    }

    internal fun configureBottomSheetWindow(
        activity: Activity,
        dialog: Dialog,
    ) {
        val window = dialog.window ?: return
        val screenWidthPx = activity.resources.displayMetrics.widthPixels
        val maxWidthPx = activity.resources.getDimensionPixelSize(R.dimen.pandakit_feedback_dialog_max_width)
        val targetWidthPx = if (screenWidthPx > maxWidthPx) {
            maxWidthPx
        } else {
            ViewGroup.LayoutParams.MATCH_PARENT
        }
        window.setGravity(Gravity.BOTTOM)
        window.setLayout(targetWidthPx, ViewGroup.LayoutParams.WRAP_CONTENT)
        @Suppress("DEPRECATION")
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
    }
}
