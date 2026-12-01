package com.panda.kit.rate.ui

import android.app.Activity
import android.app.Dialog
import android.content.Context
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.view.View
import android.view.ViewGroup
import android.view.animation.OvershootInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.annotation.DrawableRes
import com.panda.kit.rate.PandaRateConfig
import com.panda.kit.rate.PandaRateStyle
import com.panda.kit.rate.R
import com.panda.kit.rate.RateDialogContent
import com.panda.kit.rate.RateThemeMode
import com.panda.kit.rate.RateUiState
import java.util.Locale
import kotlin.math.roundToInt

internal data class RateDialogPalette(
    val surfaceColor: Int,
    val borderColor: Int,
    val logoFrameColor: Int,
    val textPrimaryColor: Int,
    val textSecondaryColor: Int,
    val starStatusTextColor: Int,
    val primaryCtaBgColor: Int,
    val primaryCtaTextColor: Int,
    val primaryCtaDisabledBgColor: Int,
    val secondaryBtnBgColor: Int,
    val secondaryBtnTextColor: Int,
    val primaryRippleColor: Int,
    val secondaryRippleColor: Int,
    val starOutlineColor: Int,
    val primaryCtaMidColor: Int? = DEFAULT_CTA_GRADIENT_MID_COLOR,
    val primaryCtaEndColor: Int? = DEFAULT_CTA_GRADIENT_END_COLOR,
    val filledStarDrawableResId: Int = R.drawable.pandakit_ic_star_filled,
    val outlineStarDrawableResId: Int = R.drawable.pandakit_ic_star_outline,
) {
    internal companion object {
        internal const val DEFAULT_CTA_GRADIENT_START_COLOR: Int = 0xFF08CEFF.toInt()
        internal const val DEFAULT_CTA_GRADIENT_MID_COLOR: Int = 0xFF447FFF.toInt()
        internal const val DEFAULT_CTA_GRADIENT_END_COLOR: Int = 0xFF7F2FFF.toInt()
    }
}

internal object RateDialogThemeStyler {
    private const val HAIRLINE_BORDER_DP: Float = 0.5f
    private const val MIN_HAIRLINE_PX: Int = 1
    private const val HORIZONTAL_MARGIN_SIDES: Int = 2
    private const val STAR_TAP_INITIAL_SCALE: Float = 0.85f
    private const val STAR_TAP_PEAK_SCALE: Float = 1.14f
    private const val STAR_RESTING_SCALE: Float = 1.0f
    private const val STAR_TAP_EXPAND_DURATION_MS: Long = 80L
    private const val STAR_TAP_SETTLE_DURATION_MS: Long = 100L
    private const val EMOTION_POP_INITIAL_SCALE: Float = 0.88f
    private const val EMOTION_POP_DURATION_MS: Long = 180L
    private const val STAR_OVERSHOOT_TENSION: Float = 2.0f
    private const val NO_RES_ID: Int = 0

    internal fun mergeStyles(
        baseStyle: PandaRateStyle,
        overrideStyle: PandaRateStyle?,
    ): PandaRateStyle {
        if (overrideStyle == null) return baseStyle
        return PandaRateStyle(
            dialogSurfaceColor = overrideStyle.dialogSurfaceColor ?: baseStyle.dialogSurfaceColor,
            dialogBorderColor = overrideStyle.dialogBorderColor ?: baseStyle.dialogBorderColor,
            logoFrameBackgroundColor = overrideStyle.logoFrameBackgroundColor ?: baseStyle.logoFrameBackgroundColor,
            titleTextColor = overrideStyle.titleTextColor ?: baseStyle.titleTextColor,
            descriptionTextColor = overrideStyle.descriptionTextColor ?: baseStyle.descriptionTextColor,
            starStatusTextColor = overrideStyle.starStatusTextColor ?: baseStyle.starStatusTextColor,
            primaryButtonColor = overrideStyle.primaryButtonColor ?: baseStyle.primaryButtonColor,
            primaryButtonEndColor = overrideStyle.primaryButtonEndColor ?: baseStyle.primaryButtonEndColor,
            primaryButtonDisabledColor = overrideStyle.primaryButtonDisabledColor
                ?: baseStyle.primaryButtonDisabledColor,
            primaryButtonTextColor = overrideStyle.primaryButtonTextColor ?: baseStyle.primaryButtonTextColor,
            secondaryButtonColor = overrideStyle.secondaryButtonColor ?: baseStyle.secondaryButtonColor,
            secondaryButtonTextColor = overrideStyle.secondaryButtonTextColor ?: baseStyle.secondaryButtonTextColor,
            filledStarDrawableResId = if (overrideStyle.filledStarDrawableResId != NO_RES_ID) {
                overrideStyle.filledStarDrawableResId
            } else {
                baseStyle.filledStarDrawableResId
            },
            outlineStarDrawableResId = if (overrideStyle.outlineStarDrawableResId != NO_RES_ID) {
                overrideStyle.outlineStarDrawableResId
            } else {
                baseStyle.outlineStarDrawableResId
            },
        )
    }

    internal fun applyStyleOverlay(
        basePalette: RateDialogPalette,
        style: PandaRateStyle,
    ): RateDialogPalette {
        val resolvedMidColor = when {
            style.primaryButtonColor != null || style.primaryButtonEndColor != null -> null
            else -> basePalette.primaryCtaMidColor
        }
        val resolvedEndColor = when {
            style.primaryButtonEndColor != null -> style.primaryButtonEndColor
            style.primaryButtonColor != null -> null
            else -> basePalette.primaryCtaEndColor
        }
        return basePalette.copy(
            surfaceColor = style.dialogSurfaceColor ?: basePalette.surfaceColor,
            borderColor = style.dialogBorderColor ?: basePalette.borderColor,
            logoFrameColor = style.logoFrameBackgroundColor ?: basePalette.logoFrameColor,
            textPrimaryColor = style.titleTextColor ?: basePalette.textPrimaryColor,
            textSecondaryColor = style.descriptionTextColor ?: basePalette.textSecondaryColor,
            starStatusTextColor = style.starStatusTextColor ?: basePalette.starStatusTextColor,
            primaryCtaBgColor = style.primaryButtonColor ?: basePalette.primaryCtaBgColor,
            primaryCtaMidColor = resolvedMidColor,
            primaryCtaEndColor = resolvedEndColor,
            primaryCtaDisabledBgColor = style.primaryButtonDisabledColor ?: basePalette.primaryCtaDisabledBgColor,
            primaryCtaTextColor = style.primaryButtonTextColor ?: basePalette.primaryCtaTextColor,
            secondaryBtnBgColor = style.secondaryButtonColor ?: basePalette.secondaryBtnBgColor,
            secondaryBtnTextColor = style.secondaryButtonTextColor ?: basePalette.secondaryBtnTextColor,
            filledStarDrawableResId = if (style.filledStarDrawableResId != NO_RES_ID) {
                style.filledStarDrawableResId
            } else {
                basePalette.filledStarDrawableResId
            },
            outlineStarDrawableResId = if (style.outlineStarDrawableResId != NO_RES_ID) {
                style.outlineStarDrawableResId
            } else {
                basePalette.outlineStarDrawableResId
            },
        )
    }

    internal fun resolvePalette(
        activity: Activity,
        themeMode: RateThemeMode,
    ): RateDialogPalette {
        val isDarkTheme = when (themeMode) {
            RateThemeMode.LIGHT -> false
            RateThemeMode.DARK -> true
            RateThemeMode.SYSTEM -> {
                val nightModeFlags = activity.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
                nightModeFlags == Configuration.UI_MODE_NIGHT_YES
            }
        }
        fun pickColor(darkResId: Int, lightResId: Int): Int =
            activity.getColor(if (isDarkTheme) darkResId else lightResId)

        return RateDialogPalette(
            surfaceColor = pickColor(
                darkResId = R.color.pandakit_rate_dark_surface,
                lightResId = R.color.pandakit_rate_light_surface,
            ),
            borderColor = pickColor(
                darkResId = R.color.pandakit_rate_dark_border,
                lightResId = R.color.pandakit_rate_light_border,
            ),
            logoFrameColor = pickColor(
                darkResId = R.color.pandakit_rate_dark_logo_frame,
                lightResId = R.color.pandakit_rate_light_logo_frame,
            ),
            textPrimaryColor = pickColor(
                darkResId = R.color.pandakit_rate_dark_text_primary,
                lightResId = R.color.pandakit_rate_light_text_primary,
            ),
            textSecondaryColor = pickColor(
                darkResId = R.color.pandakit_rate_dark_text_secondary,
                lightResId = R.color.pandakit_rate_light_text_secondary,
            ),
            starStatusTextColor = pickColor(
                darkResId = R.color.pandakit_rate_dark_star_status_text,
                lightResId = R.color.pandakit_rate_light_star_status_text,
            ),
            primaryCtaBgColor = pickColor(
                darkResId = R.color.pandakit_rate_dark_primary_cta_bg,
                lightResId = R.color.pandakit_rate_light_primary_cta_bg,
            ),
            primaryCtaMidColor = pickColor(
                darkResId = R.color.pandakit_rate_dark_primary_cta_mid_bg,
                lightResId = R.color.pandakit_rate_light_primary_cta_mid_bg,
            ),
            primaryCtaEndColor = pickColor(
                darkResId = R.color.pandakit_rate_dark_primary_cta_end_bg,
                lightResId = R.color.pandakit_rate_light_primary_cta_end_bg,
            ),
            primaryCtaTextColor = pickColor(
                darkResId = R.color.pandakit_rate_dark_primary_cta_text,
                lightResId = R.color.pandakit_rate_light_primary_cta_text,
            ),
            primaryCtaDisabledBgColor = pickColor(
                darkResId = R.color.pandakit_rate_dark_primary_cta_disabled_bg,
                lightResId = R.color.pandakit_rate_light_primary_cta_disabled_bg,
            ),
            secondaryBtnBgColor = pickColor(
                darkResId = R.color.pandakit_rate_dark_secondary_btn_bg,
                lightResId = R.color.pandakit_rate_light_secondary_btn_bg,
            ),
            secondaryBtnTextColor = pickColor(
                darkResId = R.color.pandakit_rate_dark_secondary_btn_text,
                lightResId = R.color.pandakit_rate_light_secondary_btn_text,
            ),
            primaryRippleColor = pickColor(
                darkResId = R.color.pandakit_rate_dark_ripple_primary,
                lightResId = R.color.pandakit_rate_light_ripple_primary,
            ),
            secondaryRippleColor = pickColor(
                darkResId = R.color.pandakit_rate_dark_ripple_secondary,
                lightResId = R.color.pandakit_rate_light_ripple_secondary,
            ),
            starOutlineColor = pickColor(
                darkResId = R.color.pandakit_rate_dark_star_outline,
                lightResId = R.color.pandakit_rate_light_star_outline,
            ),
        )
    }

    internal fun applyDialogPalette(
        activity: Activity,
        palette: RateDialogPalette,
        cardContainer: LinearLayout,
        logoFrame: FrameLayout,
        titleTextView: TextView,
        descriptionTextView: TextView,
        starStatusTextView: TextView?,
        bestArrowImageView: ImageView?,
        submitButton: TextView,
        cancelButton: View,
        closeCircleView: View?,
        closeIconView: ImageView?,
    ): GradientDrawable {
        val resources = activity.resources
        val density = resources.displayMetrics.density
        val hairlineWidthPx = (HAIRLINE_BORDER_DP * density).roundToInt().coerceAtLeast(MIN_HAIRLINE_PX)
        val dialogCornerRadiusPx = resources.getDimension(R.dimen.pandakit_rate_dialog_corner_radius)
        val logoCornerRadiusPx = resources.getDimension(R.dimen.pandakit_rate_logo_frame_radius)
        val buttonCornerRadiusPx = resources.getDimension(R.dimen.pandakit_rate_button_corner_radius)

        cardContainer.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dialogCornerRadiusPx
            setColor(palette.surfaceColor)
            if (Color.alpha(palette.borderColor) > 0) {
                setStroke(hairlineWidthPx, palette.borderColor)
            }
        }

        if (Color.alpha(palette.logoFrameColor) > 0) {
            logoFrame.background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = logoCornerRadiusPx
                setColor(palette.logoFrameColor)
                setStroke(hairlineWidthPx, palette.borderColor)
            }
        } else {
            logoFrame.background = null
        }

        titleTextView.setTextColor(palette.textPrimaryColor)
        descriptionTextView.setTextColor(palette.textSecondaryColor)
        starStatusTextView?.setTextColor(palette.starStatusTextColor)
        bestArrowImageView?.imageTintList = ColorStateList.valueOf(palette.textSecondaryColor)

        val primaryButtonShape = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = buttonCornerRadiusPx
        }
        applyPrimaryButtonGradient(
            primaryButtonShape = primaryButtonShape,
            palette = palette,
            isSubmitEnabled = true,
        )
        submitButton.background = RippleDrawable(
            ColorStateList.valueOf(palette.primaryRippleColor),
            primaryButtonShape,
            null,
        )
        submitButton.setTextColor(palette.primaryCtaTextColor)

        if (closeCircleView != null) {
            val circleShape = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(palette.secondaryBtnBgColor)
            }
            closeCircleView.background = RippleDrawable(
                ColorStateList.valueOf(palette.secondaryRippleColor),
                circleShape,
                null,
            )
            closeIconView?.imageTintList = ColorStateList.valueOf(palette.secondaryBtnTextColor)
        } else if (cancelButton is TextView) {
            val secondaryButtonShape = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = buttonCornerRadiusPx
                setColor(palette.secondaryBtnBgColor)
                setStroke(hairlineWidthPx, palette.borderColor)
            }
            cancelButton.background = RippleDrawable(
                ColorStateList.valueOf(palette.secondaryRippleColor),
                secondaryButtonShape,
                null,
            )
            cancelButton.setTextColor(palette.secondaryBtnTextColor)
        }

        return primaryButtonShape
    }

    internal fun applyPrimaryButtonGradient(
        primaryButtonShape: GradientDrawable,
        palette: RateDialogPalette,
        isSubmitEnabled: Boolean,
    ) {
        if (!isSubmitEnabled) {
            primaryButtonShape.setColor(palette.primaryCtaDisabledBgColor)
            return
        }
        val midColor = palette.primaryCtaMidColor
        val endColor = palette.primaryCtaEndColor
        when {
            midColor != null && endColor != null -> {
                primaryButtonShape.orientation = GradientDrawable.Orientation.LEFT_RIGHT
                primaryButtonShape.colors = intArrayOf(palette.primaryCtaBgColor, midColor, endColor)
            }
            endColor != null -> {
                primaryButtonShape.orientation = GradientDrawable.Orientation.LEFT_RIGHT
                primaryButtonShape.colors = intArrayOf(palette.primaryCtaBgColor, endColor)
            }
            else -> {
                primaryButtonShape.setColor(palette.primaryCtaBgColor)
            }
        }
    }

    internal fun configureDialogWindowBounds(
        activity: Activity,
        dialog: Dialog,
    ) {
        val dialogWindow = dialog.window ?: return
        val resources = activity.resources
        val screenWidthPx = resources.displayMetrics.widthPixels
        val horizontalMarginPx = resources.getDimensionPixelSize(R.dimen.pandakit_rate_dialog_horizontal_margin)
        val maxWidthPx = resources.getDimensionPixelSize(R.dimen.pandakit_rate_dialog_max_width)
        val minWidthPx = resources.getDimensionPixelSize(R.dimen.pandakit_rate_dialog_min_width)
        val availableWidthPx = (screenWidthPx - (horizontalMarginPx * HORIZONTAL_MARGIN_SIDES))
            .coerceAtLeast(minWidthPx.coerceAtMost(screenWidthPx))
        val targetWidthPx = availableWidthPx.coerceAtMost(maxWidthPx)
        dialogWindow.setLayout(targetWidthPx, ViewGroup.LayoutParams.WRAP_CONTENT)
    }

    internal fun resolveActiveLocale(
        activity: Activity,
        config: PandaRateConfig,
    ): Locale = RateDialogStateResolver.resolveActiveLocale(
        activity = activity,
        config = config,
    )

    internal fun resolveLocalizedContext(
        activity: Activity,
        activeLocale: Locale,
    ): Context = RateDialogStateResolver.resolveLocalizedContext(
        activity = activity,
        activeLocale = activeLocale,
    )

    @DrawableRes
    internal fun resolveEmotionDrawableResId(selectedStars: Int): Int =
        RateDialogStateResolver.resolveEmotionDrawableResId(selectedStars = selectedStars)

    internal fun resolveInitialUiState(
        activity: Activity,
        config: PandaRateConfig,
        contentOverride: RateDialogContent?,
        activeLocale: Locale = resolveActiveLocale(activity = activity, config = config),
        localizedContext: Context = resolveLocalizedContext(activity = activity, activeLocale = activeLocale),
    ): RateUiState = RateDialogStateResolver.resolveInitialUiState(
        activity = activity,
        config = config,
        contentOverride = contentOverride,
        activeLocale = activeLocale,
        localizedContext = localizedContext,
    )

    internal fun updateUiStateStars(
        localizedContext: Context,
        currentState: RateUiState,
        selectedStars: Int,
        config: PandaRateConfig = PandaRateConfig(),
        contentOverride: RateDialogContent? = null,
    ): RateUiState = RateDialogStateResolver.updateUiStateStars(
        localizedContext = localizedContext,
        currentState = currentState,
        selectedStars = selectedStars,
        config = config,
        contentOverride = contentOverride,
    )

    internal fun resolveStarStatusText(
        context: Context,
        selectedStars: Int,
    ): String = RateDialogStateResolver.resolveStarStatusText(
        context = context,
        selectedStars = selectedStars,
    )

    internal fun animateStarSelection(starImageView: ImageView) {
        starImageView.animate().cancel()
        starImageView.scaleX = STAR_TAP_INITIAL_SCALE
        starImageView.scaleY = STAR_TAP_INITIAL_SCALE
        starImageView.animate()
            .scaleX(STAR_TAP_PEAK_SCALE)
            .scaleY(STAR_TAP_PEAK_SCALE)
            .setDuration(STAR_TAP_EXPAND_DURATION_MS)
            .withEndAction {
                starImageView.animate()
                    .scaleX(STAR_RESTING_SCALE)
                    .scaleY(STAR_RESTING_SCALE)
                    .setDuration(STAR_TAP_SETTLE_DURATION_MS)
                    .setInterpolator(OvershootInterpolator(STAR_OVERSHOOT_TENSION))
                    .start()
            }
            .start()
    }

    internal fun animateEmotionChange(emotionImageView: ImageView) {
        emotionImageView.animate().cancel()
        emotionImageView.scaleX = EMOTION_POP_INITIAL_SCALE
        emotionImageView.scaleY = EMOTION_POP_INITIAL_SCALE
        emotionImageView.animate()
            .scaleX(STAR_RESTING_SCALE)
            .scaleY(STAR_RESTING_SCALE)
            .setDuration(EMOTION_POP_DURATION_MS)
            .setInterpolator(OvershootInterpolator(STAR_OVERSHOOT_TENSION))
            .start()
    }
}
