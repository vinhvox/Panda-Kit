package com.panda.kit.update.ui

import android.app.Activity
import android.app.Dialog
import android.content.Context
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Build
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.panda.kit.core.PandaKit
import com.panda.kit.core.PandaKitLog
import com.panda.kit.update.PandaUpdateConfig
import com.panda.kit.update.PandaUpdateStyle
import com.panda.kit.update.R
import com.panda.kit.update.UpdateDialogContent
import com.panda.kit.update.UpdatePolicy
import com.panda.kit.update.UpdatePriorityMode
import com.panda.kit.update.UpdateThemeMode
import com.panda.kit.update.UpdateUiState
import com.panda.kit.update.internal.UpdatePolicyCodec
import java.util.Locale
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.roundToInt

internal data class UpdateDialogPalette(
    val surfaceColor: Int,
    val borderColor: Int,
    val logoFrameColor: Int,
    val badgeBgColor: Int,
    val badgeTextColor: Int,
    val textPrimaryColor: Int,
    val textSecondaryColor: Int,
    val versionTextColor: Int,
    val whatsNewBgColor: Int,
    val whatsNewTextColor: Int,
    val primaryCtaBgColor: Int,
    val primaryCtaTextColor: Int,
    val secondaryBtnBgColor: Int,
    val secondaryBtnTextColor: Int,
    val primaryRippleColor: Int,
    val secondaryRippleColor: Int,
    val badgeIconResId: Int = R.drawable.pandakit_ic_update_rocket,
)

internal object UpdateDialogThemeStyler {
    private const val HAIRLINE_BORDER_DP: Float = 0.5f
    private const val MIN_HAIRLINE_PX: Int = 1
    private const val ZERO_STROKE_PX: Int = 0
    private const val HORIZONTAL_MARGIN_SIDES: Int = 2
    private const val BULLET_PREFIX: String = "• "
    private const val LOG_TAG: String = "PandaUpdateDialog"

    internal fun mergeStyles(
        baseStyle: PandaUpdateStyle,
        overrideStyle: PandaUpdateStyle?,
    ): PandaUpdateStyle {
        if (overrideStyle == null) return baseStyle
        return PandaUpdateStyle(
            dialogSurfaceColor = overrideStyle.dialogSurfaceColor ?: baseStyle.dialogSurfaceColor,
            dialogBorderColor = overrideStyle.dialogBorderColor ?: baseStyle.dialogBorderColor,
            logoFrameBackgroundColor = overrideStyle.logoFrameBackgroundColor ?: baseStyle.logoFrameBackgroundColor,
            badgeBackgroundColor = overrideStyle.badgeBackgroundColor ?: baseStyle.badgeBackgroundColor,
            badgeTextColor = overrideStyle.badgeTextColor ?: baseStyle.badgeTextColor,
            titleTextColor = overrideStyle.titleTextColor ?: baseStyle.titleTextColor,
            descriptionTextColor = overrideStyle.descriptionTextColor ?: baseStyle.descriptionTextColor,
            whatsNewBackgroundColor = overrideStyle.whatsNewBackgroundColor ?: baseStyle.whatsNewBackgroundColor,
            whatsNewTextColor = overrideStyle.whatsNewTextColor ?: baseStyle.whatsNewTextColor,
            primaryButtonColor = overrideStyle.primaryButtonColor ?: baseStyle.primaryButtonColor,
            primaryButtonTextColor = overrideStyle.primaryButtonTextColor ?: baseStyle.primaryButtonTextColor,
            secondaryButtonColor = overrideStyle.secondaryButtonColor ?: baseStyle.secondaryButtonColor,
            secondaryButtonTextColor = overrideStyle.secondaryButtonTextColor ?: baseStyle.secondaryButtonTextColor,
            badgeIconResId = if (overrideStyle.badgeIconResId != 0) overrideStyle.badgeIconResId else baseStyle.badgeIconResId,
        )
    }

    internal fun applyStyleOverlay(
        basePalette: UpdateDialogPalette,
        style: PandaUpdateStyle,
    ): UpdateDialogPalette = basePalette.copy(
        surfaceColor = style.dialogSurfaceColor ?: basePalette.surfaceColor,
        borderColor = style.dialogBorderColor ?: basePalette.borderColor,
        logoFrameColor = style.logoFrameBackgroundColor ?: basePalette.logoFrameColor,
        badgeBgColor = style.badgeBackgroundColor ?: basePalette.badgeBgColor,
        badgeTextColor = style.badgeTextColor ?: basePalette.badgeTextColor,
        textPrimaryColor = style.titleTextColor ?: basePalette.textPrimaryColor,
        textSecondaryColor = style.descriptionTextColor ?: basePalette.textSecondaryColor,
        whatsNewBgColor = style.whatsNewBackgroundColor ?: basePalette.whatsNewBgColor,
        whatsNewTextColor = style.whatsNewTextColor ?: basePalette.whatsNewTextColor,
        primaryCtaBgColor = style.primaryButtonColor ?: basePalette.primaryCtaBgColor,
        primaryCtaTextColor = style.primaryButtonTextColor ?: basePalette.primaryCtaTextColor,
        secondaryBtnBgColor = style.secondaryButtonColor ?: basePalette.secondaryBtnBgColor,
        secondaryBtnTextColor = style.secondaryButtonTextColor ?: basePalette.secondaryBtnTextColor,
        badgeIconResId = if (style.badgeIconResId != 0) style.badgeIconResId else basePalette.badgeIconResId,
    )

    internal fun resolvePalette(
        activity: Activity,
        themeMode: UpdateThemeMode,
        priorityMode: UpdatePriorityMode,
    ): UpdateDialogPalette {
        val isDarkTheme = when (themeMode) {
            UpdateThemeMode.LIGHT -> false
            UpdateThemeMode.DARK -> true
            UpdateThemeMode.SYSTEM -> {
                val nightModeFlags = activity.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
                nightModeFlags == Configuration.UI_MODE_NIGHT_YES
            }
        }
        val isForceMode = priorityMode == UpdatePriorityMode.FORCE
        fun pickColor(darkResId: Int, lightResId: Int): Int =
            activity.getColor(if (isDarkTheme) darkResId else lightResId)

        return UpdateDialogPalette(
            surfaceColor = pickColor(darkResId = R.color.pandakit_update_dark_surface, lightResId = R.color.pandakit_update_light_surface),
            borderColor = pickColor(darkResId = R.color.pandakit_update_dark_border, lightResId = R.color.pandakit_update_light_border),
            logoFrameColor = pickColor(darkResId = R.color.pandakit_update_dark_logo_frame, lightResId = R.color.pandakit_update_light_logo_frame),
            badgeBgColor = if (isForceMode) {
                pickColor(darkResId = R.color.pandakit_update_dark_badge_force_bg, lightResId = R.color.pandakit_update_light_badge_force_bg)
            } else {
                pickColor(darkResId = R.color.pandakit_update_dark_badge_bg, lightResId = R.color.pandakit_update_light_badge_bg)
            },
            badgeTextColor = if (isForceMode) {
                pickColor(darkResId = R.color.pandakit_update_dark_badge_force_text, lightResId = R.color.pandakit_update_light_badge_force_text)
            } else {
                pickColor(darkResId = R.color.pandakit_update_dark_badge_text, lightResId = R.color.pandakit_update_light_badge_text)
            },
            textPrimaryColor = pickColor(darkResId = R.color.pandakit_update_dark_text_primary, lightResId = R.color.pandakit_update_light_text_primary),
            textSecondaryColor = pickColor(darkResId = R.color.pandakit_update_dark_text_secondary, lightResId = R.color.pandakit_update_light_text_secondary),
            versionTextColor = pickColor(darkResId = R.color.pandakit_update_dark_version_text, lightResId = R.color.pandakit_update_light_version_text),
            whatsNewBgColor = pickColor(darkResId = R.color.pandakit_update_dark_whats_new_bg, lightResId = R.color.pandakit_update_light_whats_new_bg),
            whatsNewTextColor = pickColor(darkResId = R.color.pandakit_update_dark_whats_new_text, lightResId = R.color.pandakit_update_light_whats_new_text),
            primaryCtaBgColor = pickColor(darkResId = R.color.pandakit_update_dark_primary_cta_bg, lightResId = R.color.pandakit_update_light_primary_cta_bg),
            primaryCtaTextColor = pickColor(darkResId = R.color.pandakit_update_dark_primary_cta_text, lightResId = R.color.pandakit_update_light_primary_cta_text),
            secondaryBtnBgColor = pickColor(darkResId = R.color.pandakit_update_dark_secondary_btn_bg, lightResId = R.color.pandakit_update_light_secondary_btn_bg),
            secondaryBtnTextColor = pickColor(darkResId = R.color.pandakit_update_dark_secondary_btn_text, lightResId = R.color.pandakit_update_light_secondary_btn_text),
            primaryRippleColor = pickColor(darkResId = R.color.pandakit_update_dark_ripple_primary, lightResId = R.color.pandakit_update_light_ripple_primary),
            secondaryRippleColor = pickColor(darkResId = R.color.pandakit_update_dark_ripple_secondary, lightResId = R.color.pandakit_update_light_ripple_secondary),
        )
    }

    internal fun applyDialogPalette(
        activity: Activity,
        palette: UpdateDialogPalette,
        cardContainer: LinearLayout,
        logoFrame: FrameLayout,
        badgeTextView: TextView,
        versionTextView: TextView,
        titleTextView: TextView,
        descriptionTextView: TextView,
        whatsNewBox: LinearLayout,
        whatsNewHeaderTextView: TextView?,
        whatsNewTextView: TextView,
        submitButton: TextView,
        cancelButton: TextView,
    ) {
        val resources = activity.resources
        val hairlineWidthPx = (HAIRLINE_BORDER_DP * resources.displayMetrics.density)
            .roundToInt()
            .coerceAtLeast(MIN_HAIRLINE_PX)
        val dialogCornerRadiusPx = resources.getDimension(R.dimen.pandakit_update_dialog_corner_radius)
        val logoCornerRadiusPx = resources.getDimension(R.dimen.pandakit_update_logo_frame_radius)
        val badgeCornerRadiusPx = resources.getDimension(R.dimen.pandakit_update_badge_corner_radius)
        val whatsNewCornerRadiusPx = resources.getDimension(R.dimen.pandakit_update_whats_new_corner_radius)
        val buttonCornerRadiusPx = resources.getDimension(R.dimen.pandakit_update_button_corner_radius)
        val badgeIconSizePx = resources.getDimensionPixelSize(R.dimen.pandakit_update_badge_icon_size)

        cardContainer.background = createRoundedBox(fillColor = palette.surfaceColor, cornerRadiusPx = dialogCornerRadiusPx, strokeWidthPx = hairlineWidthPx, strokeColor = palette.borderColor)
        logoFrame.background = createRoundedBox(fillColor = palette.logoFrameColor, cornerRadiusPx = logoCornerRadiusPx, strokeWidthPx = hairlineWidthPx, strokeColor = palette.borderColor)
        badgeTextView.background = createRoundedBox(fillColor = palette.badgeBgColor, cornerRadiusPx = badgeCornerRadiusPx, strokeWidthPx = ZERO_STROKE_PX, strokeColor = ZERO_STROKE_PX)
        badgeTextView.setTextColor(palette.badgeTextColor)
        val badgeIcon = loadTintedBadgeDrawable(
            activity = activity,
            drawableResId = palette.badgeIconResId,
            tintColor = palette.badgeTextColor,
            sizePx = badgeIconSizePx,
        )
        badgeTextView.setCompoundDrawablesRelative(badgeIcon, null, null, null)

        versionTextView.setTextColor(palette.versionTextColor)
        titleTextView.setTextColor(palette.textPrimaryColor)
        descriptionTextView.setTextColor(palette.textSecondaryColor)

        whatsNewBox.background = createRoundedBox(fillColor = palette.whatsNewBgColor, cornerRadiusPx = whatsNewCornerRadiusPx, strokeWidthPx = hairlineWidthPx, strokeColor = palette.borderColor)
        whatsNewHeaderTextView?.setTextColor(palette.textPrimaryColor)
        whatsNewTextView.setTextColor(palette.whatsNewTextColor)

        val primaryButtonShape = createRoundedBox(fillColor = palette.primaryCtaBgColor, cornerRadiusPx = buttonCornerRadiusPx, strokeWidthPx = ZERO_STROKE_PX, strokeColor = ZERO_STROKE_PX)
        submitButton.background = RippleDrawable(ColorStateList.valueOf(palette.primaryRippleColor), primaryButtonShape, null)
        submitButton.setTextColor(palette.primaryCtaTextColor)

        val secondaryButtonShape = createRoundedBox(fillColor = palette.secondaryBtnBgColor, cornerRadiusPx = buttonCornerRadiusPx, strokeWidthPx = hairlineWidthPx, strokeColor = palette.borderColor)
        cancelButton.background = RippleDrawable(ColorStateList.valueOf(palette.secondaryRippleColor), secondaryButtonShape, null)
        cancelButton.setTextColor(palette.secondaryBtnTextColor)
    }

    internal fun configureDialogWindowBounds(activity: Activity, dialog: Dialog) {
        val dialogWindow = dialog.window ?: return
        val resources = activity.resources
        val screenWidthPx = resources.displayMetrics.widthPixels
        val horizontalMarginPx = resources.getDimensionPixelSize(R.dimen.pandakit_update_dialog_horizontal_margin)
        val maxWidthPx = resources.getDimensionPixelSize(R.dimen.pandakit_update_dialog_max_width)
        val minWidthPx = resources.getDimensionPixelSize(R.dimen.pandakit_update_dialog_min_width)
        val availableWidthPx = (screenWidthPx - (horizontalMarginPx * HORIZONTAL_MARGIN_SIDES))
            .coerceAtLeast(minWidthPx.coerceAtMost(screenWidthPx))
        dialogWindow.setLayout(availableWidthPx.coerceAtMost(maxWidthPx), ViewGroup.LayoutParams.WRAP_CONTENT)
    }

    internal fun resolveInitialUiState(
        activity: Activity,
        config: PandaUpdateConfig,
        priorityMode: UpdatePriorityMode,
        policy: UpdatePolicy,
        contentOverride: UpdateDialogContent?,
    ): UpdateUiState {
        val defaultContent = config.defaultContent
        val activeLocale = resolveActiveLocale(activity = activity, config = config)
        val localizedContext = resolveLocalizedContext(activity = activity, activeLocale = activeLocale)
        val appName = resolveAppLabel(activity)
        val requestedLogoResId = contentOverride?.logoResId?.takeIf { resId -> resId != 0 } ?: defaultContent.logoResId
        val (resolvedLogoDrawable, resolvedLogoResId) = resolveLogoDrawable(activity, requestedLogoResId)

        val isForceMode = priorityMode == UpdatePriorityMode.FORCE
        val shouldAllowRemoteText = !config.shouldIgnoreRemoteTextOverrides
        val matchedLocalizedText = if (shouldAllowRemoteText) {
            UpdatePolicyCodec.resolveLocalizedPolicyText(policy = policy, locale = activeLocale)
        } else {
            null
        }

        fun pickModeRes(normalResId: Int, forceResId: Int): String? =
            resolveResString(localizedContext, if (isForceMode && forceResId != 0) forceResId else normalResId).nonBlankOrNull()

        val resolvedBadgeText = contentOverride?.badgeText.nonBlankOrNull()
            ?: pickModeRes(normalResId = contentOverride?.badgeResId ?: 0, forceResId = contentOverride?.forceBadgeResId ?: 0)
            ?: defaultContent.badgeText.nonBlankOrNull()
            ?: pickModeRes(normalResId = defaultContent.badgeResId, forceResId = defaultContent.forceBadgeResId)
            ?: localizedContext.getString(if (isForceMode) R.string.pandakit_update_badge_force else R.string.pandakit_update_badge_flexible)

        val resolvedTitle = contentOverride?.title.nonBlankOrNull()
            ?: pickModeRes(normalResId = contentOverride?.titleResId ?: 0, forceResId = contentOverride?.forceTitleResId ?: 0)
            ?: matchedLocalizedText?.title.nonBlankOrNull()
            ?: (if (shouldAllowRemoteText) policy.title else "").nonBlankOrNull()
            ?: defaultContent.title.nonBlankOrNull()
            ?: pickModeRes(normalResId = defaultContent.titleResId, forceResId = defaultContent.forceTitleResId)
            ?: resolveDefaultTitle(localizedContext = localizedContext, appName = appName, isForceMode = isForceMode)

        val resolvedDescription = contentOverride?.description.nonBlankOrNull()
            ?: pickModeRes(normalResId = contentOverride?.descriptionResId ?: 0, forceResId = contentOverride?.forceDescriptionResId ?: 0)
            ?: matchedLocalizedText?.description.nonBlankOrNull()
            ?: (if (shouldAllowRemoteText) policy.description else "").nonBlankOrNull()
            ?: defaultContent.description.nonBlankOrNull()
            ?: pickModeRes(normalResId = defaultContent.descriptionResId, forceResId = defaultContent.forceDescriptionResId)
            ?: localizedContext.getString(
                if (isForceMode) R.string.pandakit_update_default_description_force else R.string.pandakit_update_default_description_flexible,
            )

        val resolvedVersionLabel = contentOverride?.versionNameLabel.nonBlankOrNull()
            ?: policy.latestVersionName.nonBlankOrNull()?.let { rawVersion -> formatVersionLabel(localizedContext, rawVersion) }
            ?: defaultContent.versionNameLabel.nonBlankOrNull()
            ?: ""

        val resolvedWhatsNewHeaderText = contentOverride?.whatsNewHeaderText.nonBlankOrNull()
            ?: resolveResString(localizedContext, contentOverride?.whatsNewHeaderResId ?: 0).nonBlankOrNull()
            ?: defaultContent.whatsNewHeaderText.nonBlankOrNull()
            ?: resolveResString(localizedContext, defaultContent.whatsNewHeaderResId).nonBlankOrNull()
            ?: localizedContext.getString(R.string.pandakit_update_whats_new_header)

        val resolvedWhatsNewItems = contentOverride?.whatsNewItems?.takeIf { items -> items.isNotEmpty() }
            ?: matchedLocalizedText?.whatsNewItems?.takeIf { items -> items.isNotEmpty() }
            ?: (if (shouldAllowRemoteText) policy.whatsNewItems else emptyList()).takeIf { items -> items.isNotEmpty() }
            ?: defaultContent.whatsNewItems

        val resolvedUpdateButtonText = contentOverride?.updateButtonText.nonBlankOrNull()
            ?: resolveResString(localizedContext, contentOverride?.updateButtonResId ?: 0).nonBlankOrNull()
            ?: matchedLocalizedText?.updateButtonText.nonBlankOrNull()
            ?: (if (shouldAllowRemoteText) policy.updateButtonText else "").nonBlankOrNull()
            ?: defaultContent.updateButtonText.nonBlankOrNull()
            ?: resolveResString(localizedContext, defaultContent.updateButtonResId).nonBlankOrNull()
            ?: localizedContext.getString(R.string.pandakit_update_default_submit)

        val resolvedLaterButtonText = contentOverride?.laterButtonText.nonBlankOrNull()
            ?: resolveResString(localizedContext, contentOverride?.laterButtonResId ?: 0).nonBlankOrNull()
            ?: matchedLocalizedText?.laterButtonText.nonBlankOrNull()
            ?: (if (shouldAllowRemoteText) policy.laterButtonText else "").nonBlankOrNull()
            ?: defaultContent.laterButtonText.nonBlankOrNull()
            ?: resolveResString(localizedContext, defaultContent.laterButtonResId).nonBlankOrNull()
            ?: localizedContext.getString(R.string.pandakit_update_default_cancel)

        return UpdateUiState(
            priorityMode = priorityMode,
            badgeText = resolvedBadgeText,
            title = resolvedTitle,
            description = resolvedDescription,
            versionLabel = resolvedVersionLabel,
            whatsNewHeaderText = resolvedWhatsNewHeaderText,
            whatsNewItems = resolvedWhatsNewItems,
            updateButtonText = resolvedUpdateButtonText,
            laterButtonText = resolvedLaterButtonText,
            isCancelable = !isForceMode,
            appName = appName,
            logoDrawable = resolvedLogoDrawable,
            logoResId = resolvedLogoResId,
        )
    }

    internal fun formatWhatsNewBullets(items: List<String>): String =
        items.map { item -> item.trim() }.filter { item -> item.isNotBlank() }.joinToString(separator = "\n") { item -> "$BULLET_PREFIX$item" }

    private fun String?.nonBlankOrNull(): String? = this?.takeIf { text -> text.isNotBlank() }

    private fun createRoundedBox(
        fillColor: Int,
        cornerRadiusPx: Float,
        strokeWidthPx: Int,
        strokeColor: Int,
    ): GradientDrawable = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        cornerRadius = cornerRadiusPx
        setColor(fillColor)
        if (strokeWidthPx > ZERO_STROKE_PX) {
            setStroke(strokeWidthPx, strokeColor)
        }
    }

    private fun resolveActiveLocale(activity: Activity, config: PandaUpdateConfig): Locale {
        val providerLocale = if (config.localeProvider != null) {
            try {
                config.localeProvider.invoke(activity)
            } catch (throwable: Throwable) {
                if (throwable is CancellationException) throw throwable
                PandaKitLog.warn(
                    tag = LOG_TAG,
                    message = "Custom localeProvider threw an exception; falling back to Activity configuration locale.",
                    throwable = throwable,
                )
                null
            }
        } else {
            PandaKit.resolveLocale(activity)
        }
        if (providerLocale != null) return providerLocale

        val configurationLocale = try {
            val configuration = activity.resources?.configuration
            if (configuration != null) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                    val localeList = configuration.locales
                    if (!localeList.isEmpty) localeList.get(0) else null
                } else {
                    @Suppress("DEPRECATION")
                    configuration.locale
                }
            } else {
                null
            }
        } catch (throwable: Throwable) {
            if (throwable is CancellationException) throw throwable
            null
        }
        return configurationLocale ?: Locale.getDefault()
    }

    private fun resolveLocalizedContext(activity: Activity, activeLocale: Locale): Context = try {
        val baseConfiguration = activity.resources?.configuration
        if (baseConfiguration != null) {
            val localizedConfiguration = Configuration(baseConfiguration).apply { setLocale(activeLocale) }
            activity.createConfigurationContext(localizedConfiguration) ?: activity
        } else {
            activity
        }
    } catch (throwable: Throwable) {
        if (throwable is CancellationException) throw throwable
        activity
    }

    private fun resolveResString(context: Context, resId: Int): String {
        if (resId == 0) return ""
        return try {
            context.getString(resId).trim()
        } catch (throwable: Throwable) {
            if (throwable is CancellationException) throw throwable
            PandaKitLog.warn(
                tag = LOG_TAG,
                message = "Unable to resolve string resource ($resId) for update dialog.",
                throwable = throwable,
            )
            ""
        }
    }

    private fun resolveDefaultTitle(
        localizedContext: Context,
        appName: String,
        isForceMode: Boolean,
    ): String = if (isForceMode) {
        if (appName.isNotBlank()) {
            localizedContext.getString(R.string.pandakit_update_default_title_force, appName)
        } else {
            localizedContext.getString(R.string.pandakit_update_default_title_force_generic)
        }
    } else {
        if (appName.isNotBlank()) {
            localizedContext.getString(R.string.pandakit_update_default_title_flexible, appName)
        } else {
            localizedContext.getString(R.string.pandakit_update_default_title_flexible_generic)
        }
    }

    private fun formatVersionLabel(localizedContext: Context, rawVersion: String): String {
        val trimmed = rawVersion.trim()
        if (trimmed.isBlank()) return ""
        if (trimmed.startsWith("version", ignoreCase = true)) return trimmed
        val cleanNumber = trimmed.removePrefix("v").removePrefix("V").trim()
        return if (cleanNumber.isNotBlank()) {
            localizedContext.getString(R.string.pandakit_update_version_prefix, cleanNumber)
        } else {
            trimmed
        }
    }

    private fun loadTintedBadgeDrawable(
        activity: Activity,
        drawableResId: Int,
        tintColor: Int,
        sizePx: Int,
    ): Drawable? = try {
        val baseDrawable = activity.getDrawable(drawableResId)
            ?: activity.getDrawable(R.drawable.pandakit_ic_update_rocket)
        baseDrawable?.mutate()?.apply {
            setTint(tintColor)
            setBounds(0, 0, sizePx, sizePx)
        }
    } catch (throwable: Throwable) {
        if (throwable is CancellationException) throw throwable
        null
    }

    private fun resolveAppLabel(activity: Activity): String = try {
        activity.applicationInfo.loadLabel(activity.packageManager)?.toString()?.trim().orEmpty()
    } catch (throwable: Throwable) {
        if (throwable is CancellationException) throw throwable
        ""
    }

    private fun resolveLogoDrawable(activity: Activity, requestedLogoResId: Int): Pair<Drawable?, Int> {
        if (requestedLogoResId != 0) {
            try {
                val customDrawable = activity.getDrawable(requestedLogoResId)
                if (customDrawable != null) return customDrawable to requestedLogoResId
            } catch (throwable: Throwable) {
                if (throwable is CancellationException) throw throwable
                PandaKitLog.warn(
                    tag = LOG_TAG,
                    message = "Custom logoResId could not be loaded; falling back to application icon.",
                    throwable = throwable,
                )
            }
        }
        val appIcon = try {
            activity.applicationInfo.loadIcon(activity.packageManager)
        } catch (throwable: Throwable) {
            if (throwable is CancellationException) throw throwable
            PandaKitLog.warn(
                tag = LOG_TAG,
                message = "Unable to load application icon for update dialog.",
                throwable = throwable,
            )
            null
        }
        return appIcon to 0
    }
}
