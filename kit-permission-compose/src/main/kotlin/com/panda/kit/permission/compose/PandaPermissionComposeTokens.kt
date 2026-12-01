package com.panda.kit.permission.compose

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.panda.kit.core.PandaKit
import com.panda.kit.core.PandaKitBrandColors

@Immutable
internal data class PermissionComposeColors(
    val surface: Color,
    val border: Color,
    val iconFrame: Color,
    val iconAccent: Color,
    val iconHalo: Color,
    val badgeBg: Color,
    val badgeBorder: Color,
    val badgeText: Color,
    val badgeDot: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val stepsBoxBg: Color,
    val stepsHeaderText: Color,
    val stepsItemText: Color,
    val stepBadgeBg: Color,
    val stepBadgeText: Color,
    val primaryButtonBg: Color,
    val primaryButtonText: Color,
    val secondaryButtonBg: Color,
    val secondaryButtonText: Color,
)

internal object PandaPermissionComposeTokens {
    internal val HAIRLINE_BORDER_WIDTH: Dp = 0.5.dp
    internal val CARD_CORNER_RADIUS: Dp = 24.dp
    internal val ICON_FRAME_SIZE: Dp = 60.dp
    internal val ICON_FRAME_RADIUS: Dp = 16.dp
    internal val SHIELD_CANVAS_SIZE: Dp = 34.dp
    internal val STEPS_BOX_CORNER_RADIUS: Dp = 16.dp
    internal val BUTTON_CORNER_RADIUS: Dp = 14.dp
    internal val MIN_TOUCH_TARGET_SIZE: Dp = 48.dp
    internal val BADGE_DOT_SIZE: Dp = 6.dp
    internal val STEP_NUMBER_SIZE: Dp = 22.dp

    internal val CARD_SHAPE: RoundedCornerShape = RoundedCornerShape(CARD_CORNER_RADIUS)
    internal val ICON_FRAME_SHAPE: RoundedCornerShape = RoundedCornerShape(ICON_FRAME_RADIUS)
    internal val BADGE_SHAPE: RoundedCornerShape = RoundedCornerShape(percent = 50)
    internal val STEPS_BOX_SHAPE: RoundedCornerShape = RoundedCornerShape(STEPS_BOX_CORNER_RADIUS)
    internal val STEP_NUMBER_SHAPE: RoundedCornerShape = RoundedCornerShape(percent = 50)
    internal val BUTTON_SHAPE: RoundedCornerShape = RoundedCornerShape(BUTTON_CORNER_RADIUS)

    internal val BADGE_FONT_SIZE: TextUnit = 12.sp
    internal val TITLE_FONT_SIZE: TextUnit = 20.sp
    internal val TITLE_LINE_HEIGHT: TextUnit = 26.sp
    internal val DESCRIPTION_FONT_SIZE: TextUnit = 14.sp
    internal val DESCRIPTION_LINE_HEIGHT: TextUnit = 20.sp
    internal val STEPS_HEADER_FONT_SIZE: TextUnit = 12.sp
    internal val STEP_NUMBER_FONT_SIZE: TextUnit = 11.sp
    internal val STEP_ITEM_FONT_SIZE: TextUnit = 13.sp
    internal val STEP_ITEM_LINE_HEIGHT: TextUnit = 18.sp
    internal val BUTTON_FONT_SIZE: TextUnit = 15.sp

    internal const val SHIELD_STROKE_DP: Float = 2.0f
    private const val BRAND_HALO_ALPHA: Int = 0x22
    private const val BRAND_BADGE_BG_ALPHA: Int = 0x1F
    private const val BRAND_BADGE_BORDER_ALPHA: Int = 0x4D
    private const val BRAND_STEP_BG_ALPHA: Int = 0x24

    private const val CENTER_RATIO: Float = 0.50f
    private const val SHIELD_TOP_RATIO: Float = 0.12f
    private const val SHIELD_SHOULDER_Y_RATIO: Float = 0.24f
    private const val SHIELD_SIDE_X_LEFT_RATIO: Float = 0.20f
    private const val SHIELD_SIDE_X_RIGHT_RATIO: Float = 0.80f
    private const val SHIELD_MID_Y_RATIO: Float = 0.52f
    private const val SHIELD_CURVE_Y_RATIO: Float = 0.74f
    private const val SHIELD_BOTTOM_Y_RATIO: Float = 0.88f
    private const val SHIELD_CURVE_CTRL_X_OFFSET_RATIO: Float = 0.22f

    private val LightColors: PermissionComposeColors = PermissionComposeColors(
        surface = Color(0xFFFFFFFF),
        border = Color(0x240F172A),
        iconFrame = Color(0xFFF1F5F9),
        iconAccent = Color(0xFF2563EB),
        iconHalo = Color(0x1F2563EB),
        badgeBg = Color(0xFFEFF6FF),
        badgeBorder = Color(0x402563EB),
        badgeText = Color(0xFF1D4ED8),
        badgeDot = Color(0xFF2563EB),
        textPrimary = Color(0xFF0F172A),
        textSecondary = Color(0xFF475569),
        stepsBoxBg = Color(0xFFF8FAFC),
        stepsHeaderText = Color(0xFF334155),
        stepsItemText = Color(0xFF475569),
        stepBadgeBg = Color(0xFFE0E7FF),
        stepBadgeText = Color(0xFF1D4ED8),
        primaryButtonBg = Color(0xFF2563EB),
        primaryButtonText = Color(0xFFFFFFFF),
        secondaryButtonBg = Color(0xFFF1F5F9),
        secondaryButtonText = Color(0xFF334155),
    )

    private val DarkColors: PermissionComposeColors = PermissionComposeColors(
        surface = Color(0xFF1E293B),
        border = Color(0x2EFFFFFF),
        iconFrame = Color(0xFF0F172A),
        iconAccent = Color(0xFF60A5FA),
        iconHalo = Color(0x2E3B82F6),
        badgeBg = Color(0x293B82F6),
        badgeBorder = Color(0x5960A5FA),
        badgeText = Color(0xFF93C5FD),
        badgeDot = Color(0xFF60A5FA),
        textPrimary = Color(0xFFF8FAFC),
        textSecondary = Color(0xFF94A3B8),
        stepsBoxBg = Color(0xFF0F172A),
        stepsHeaderText = Color(0xFFE2E8F0),
        stepsItemText = Color(0xFFCBD5E1),
        stepBadgeBg = Color(0x333B82F6),
        stepBadgeText = Color(0xFF93C5FD),
        primaryButtonBg = Color(0xFF3B82F6),
        primaryButtonText = Color(0xFFFFFFFF),
        secondaryButtonBg = Color(0xFF0F172A),
        secondaryButtonText = Color(0xFFCBD5E1),
    )

    @Composable
    internal fun resolveColors(): PermissionComposeColors {
        val baseColors = if (isSystemInDarkTheme()) DarkColors else LightColors
        val brand = PandaKit.sharedConfig.brandColor ?: return baseColors
        val brandColor = Color(brand)
        return baseColors.copy(
            iconAccent = brandColor,
            iconHalo = Color(PandaKitBrandColors.withAlpha(brand, BRAND_HALO_ALPHA)),
            badgeBg = Color(PandaKitBrandColors.withAlpha(brand, BRAND_BADGE_BG_ALPHA)),
            badgeBorder = Color(PandaKitBrandColors.withAlpha(brand, BRAND_BADGE_BORDER_ALPHA)),
            badgeText = brandColor,
            badgeDot = brandColor,
            stepBadgeBg = Color(PandaKitBrandColors.withAlpha(brand, BRAND_STEP_BG_ALPHA)),
            stepBadgeText = brandColor,
            primaryButtonBg = brandColor,
            primaryButtonText = Color(PandaKitBrandColors.contrastTextOn(brand)),
        )
    }

    internal fun buildShieldPath(
        targetPath: Path,
        widthPx: Float,
        heightPx: Float,
    ) {
        targetPath.reset()
        val centerX = widthPx * CENTER_RATIO
        val topY = heightPx * SHIELD_TOP_RATIO
        val shoulderY = heightPx * SHIELD_SHOULDER_Y_RATIO
        val leftX = widthPx * SHIELD_SIDE_X_LEFT_RATIO
        val rightX = widthPx * SHIELD_SIDE_X_RIGHT_RATIO
        val midY = heightPx * SHIELD_MID_Y_RATIO
        val curveY = heightPx * SHIELD_CURVE_Y_RATIO
        val bottomY = heightPx * SHIELD_BOTTOM_Y_RATIO
        val ctrlOffset = widthPx * SHIELD_CURVE_CTRL_X_OFFSET_RATIO

        targetPath.moveTo(centerX, topY)
        targetPath.lineTo(rightX, shoulderY)
        targetPath.lineTo(rightX, midY)
        targetPath.quadraticTo(
            rightX - ctrlOffset * 0.25f,
            curveY,
            centerX,
            bottomY,
        )
        targetPath.quadraticTo(
            leftX + ctrlOffset * 0.25f,
            curveY,
            leftX,
            midY,
        )
        targetPath.lineTo(leftX, shoulderY)
        targetPath.close()
    }
}
