package com.panda.kit.feedback.compose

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
internal data class FeedbackComposeColors(
    val surface: Color,
    val border: Color,
    val handleColor: Color,
    val iconFrame: Color,
    val iconAccent: Color,
    val iconHalo: Color,
    val badgeBg: Color,
    val badgeBorder: Color,
    val badgeText: Color,
    val badgeDot: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val sectionLabelText: Color,
    val chipUnselectedBg: Color,
    val chipUnselectedBorder: Color,
    val chipUnselectedText: Color,
    val chipSelectedBg: Color,
    val chipSelectedBorder: Color,
    val chipSelectedText: Color,
    val inputBg: Color,
    val inputBorder: Color,
    val inputFocusedBorder: Color,
    val inputText: Color,
    val inputHint: Color,
    val charCountText: Color,
    val deviceBoxBg: Color,
    val deviceBoxBorder: Color,
    val toggleTrackOn: Color,
    val toggleTrackOff: Color,
    val toggleThumb: Color,
    val primaryButtonBg: Color,
    val primaryButtonText: Color,
    val secondaryButtonBg: Color,
    val secondaryButtonText: Color,
)

internal object PandaFeedbackComposeTokens {
    internal val HAIRLINE_BORDER_WIDTH: Dp = 0.5.dp
    internal val CHIP_BORDER_WIDTH: Dp = 1.dp
    internal val CARD_CORNER_RADIUS: Dp = 24.dp
    internal val HANDLE_WIDTH: Dp = 36.dp
    internal val HANDLE_HEIGHT: Dp = 4.dp
    internal val ICON_FRAME_SIZE: Dp = 56.dp
    internal val ICON_FRAME_RADIUS: Dp = 16.dp
    internal val BUBBLE_CANVAS_SIZE: Dp = 32.dp
    internal val BADGE_DOT_SIZE: Dp = 6.dp
    internal val CHIP_CORNER_RADIUS: Dp = 12.dp
    internal val CHIP_MIN_HEIGHT: Dp = 40.dp
    internal val INPUT_CORNER_RADIUS: Dp = 14.dp
    internal val INPUT_MIN_HEIGHT: Dp = 96.dp
    internal val DEVICE_BOX_CORNER_RADIUS: Dp = 14.dp
    internal val TOGGLE_WIDTH: Dp = 44.dp
    internal val TOGGLE_HEIGHT: Dp = 24.dp
    internal val TOGGLE_THUMB_SIZE: Dp = 18.dp
    internal val TOGGLE_THUMB_PADDING: Dp = 3.dp
    internal val BUTTON_CORNER_RADIUS: Dp = 14.dp
    internal val MIN_TOUCH_TARGET_SIZE: Dp = 48.dp

    internal val CARD_SHAPE: RoundedCornerShape = RoundedCornerShape(CARD_CORNER_RADIUS)
    internal val HANDLE_SHAPE: RoundedCornerShape = RoundedCornerShape(percent = 50)
    internal val ICON_FRAME_SHAPE: RoundedCornerShape = RoundedCornerShape(ICON_FRAME_RADIUS)
    internal val BADGE_SHAPE: RoundedCornerShape = RoundedCornerShape(percent = 50)
    internal val CHIP_SHAPE: RoundedCornerShape = RoundedCornerShape(CHIP_CORNER_RADIUS)
    internal val INPUT_SHAPE: RoundedCornerShape = RoundedCornerShape(INPUT_CORNER_RADIUS)
    internal val DEVICE_BOX_SHAPE: RoundedCornerShape = RoundedCornerShape(DEVICE_BOX_CORNER_RADIUS)
    internal val TOGGLE_SHAPE: RoundedCornerShape = RoundedCornerShape(percent = 50)
    internal val BUTTON_SHAPE: RoundedCornerShape = RoundedCornerShape(BUTTON_CORNER_RADIUS)

    internal val BADGE_FONT_SIZE: TextUnit = 12.sp
    internal val TITLE_FONT_SIZE: TextUnit = 20.sp
    internal val TITLE_LINE_HEIGHT: TextUnit = 26.sp
    internal val DESCRIPTION_FONT_SIZE: TextUnit = 14.sp
    internal val DESCRIPTION_LINE_HEIGHT: TextUnit = 20.sp
    internal val SECTION_LABEL_FONT_SIZE: TextUnit = 12.sp
    internal val CHIP_FONT_SIZE: TextUnit = 13.sp
    internal val INPUT_FONT_SIZE: TextUnit = 14.sp
    internal val INPUT_LINE_HEIGHT: TextUnit = 20.sp
    internal val CHAR_COUNT_FONT_SIZE: TextUnit = 11.sp
    internal val DEVICE_LABEL_FONT_SIZE: TextUnit = 13.sp
    internal val DEVICE_SUMMARY_FONT_SIZE: TextUnit = 11.sp
    internal val DEVICE_SUMMARY_LINE_HEIGHT: TextUnit = 15.sp
    internal val BUTTON_FONT_SIZE: TextUnit = 15.sp

    internal const val BUBBLE_STROKE_DP: Float = 2.0f
    internal const val DISABLED_CTA_ALPHA: Float = 0.45f

    private const val BRAND_HALO_ALPHA: Int = 0x22
    private const val BRAND_BADGE_BG_ALPHA: Int = 0x1F
    private const val BRAND_BADGE_BORDER_ALPHA: Int = 0x4D
    private const val BRAND_CHIP_BG_ALPHA: Int = 0x1F

    private const val BUBBLE_LEFT_RATIO: Float = 0.14f
    private const val BUBBLE_RIGHT_RATIO: Float = 0.86f
    private const val BUBBLE_TOP_RATIO: Float = 0.18f
    private const val BUBBLE_BODY_BOTTOM_RATIO: Float = 0.72f
    private const val BUBBLE_CORNER_RATIO: Float = 0.14f
    private const val BUBBLE_TAIL_START_X_RATIO: Float = 0.36f
    private const val BUBBLE_TAIL_TIP_X_RATIO: Float = 0.22f
    private const val BUBBLE_TAIL_TIP_Y_RATIO: Float = 0.86f
    private const val BUBBLE_TAIL_END_X_RATIO: Float = 0.26f

    private val LightColors: FeedbackComposeColors = FeedbackComposeColors(
        surface = Color(0xFFFFFFFF),
        border = Color(0x240F172A),
        handleColor = Color(0xFFCBD5E1),
        iconFrame = Color(0xFFF1F5F9),
        iconAccent = Color(0xFF2563EB),
        iconHalo = Color(0x1F2563EB),
        badgeBg = Color(0xFFEFF6FF),
        badgeBorder = Color(0x402563EB),
        badgeText = Color(0xFF1D4ED8),
        badgeDot = Color(0xFF2563EB),
        textPrimary = Color(0xFF0F172A),
        textSecondary = Color(0xFF475569),
        sectionLabelText = Color(0xFF334155),
        chipUnselectedBg = Color(0xFFF8FAFC),
        chipUnselectedBorder = Color(0x240F172A),
        chipUnselectedText = Color(0xFF334155),
        chipSelectedBg = Color(0x1F2563EB),
        chipSelectedBorder = Color(0xFF2563EB),
        chipSelectedText = Color(0xFF1D4ED8),
        inputBg = Color(0xFFF8FAFC),
        inputBorder = Color(0x240F172A),
        inputFocusedBorder = Color(0xFF2563EB),
        inputText = Color(0xFF0F172A),
        inputHint = Color(0xFF94A3B8),
        charCountText = Color(0xFF64748B),
        deviceBoxBg = Color(0xFFF8FAFC),
        deviceBoxBorder = Color(0x1F0F172A),
        toggleTrackOn = Color(0xFF2563EB),
        toggleTrackOff = Color(0xFFCBD5E1),
        toggleThumb = Color(0xFFFFFFFF),
        primaryButtonBg = Color(0xFF2563EB),
        primaryButtonText = Color(0xFFFFFFFF),
        secondaryButtonBg = Color(0xFFF1F5F9),
        secondaryButtonText = Color(0xFF334155),
    )

    private val DarkColors: FeedbackComposeColors = FeedbackComposeColors(
        surface = Color(0xFF1E293B),
        border = Color(0x2EFFFFFF),
        handleColor = Color(0xFF475569),
        iconFrame = Color(0xFF0F172A),
        iconAccent = Color(0xFF60A5FA),
        iconHalo = Color(0x2E3B82F6),
        badgeBg = Color(0x293B82F6),
        badgeBorder = Color(0x5960A5FA),
        badgeText = Color(0xFF93C5FD),
        badgeDot = Color(0xFF60A5FA),
        textPrimary = Color(0xFFF8FAFC),
        textSecondary = Color(0xFF94A3B8),
        sectionLabelText = Color(0xFFCBD5E1),
        chipUnselectedBg = Color(0xFF0F172A),
        chipUnselectedBorder = Color(0x2EFFFFFF),
        chipUnselectedText = Color(0xFFCBD5E1),
        chipSelectedBg = Color(0x2E3B82F6),
        chipSelectedBorder = Color(0xFF60A5FA),
        chipSelectedText = Color(0xFF93C5FD),
        inputBg = Color(0xFF0F172A),
        inputBorder = Color(0x2EFFFFFF),
        inputFocusedBorder = Color(0xFF60A5FA),
        inputText = Color(0xFFF8FAFC),
        inputHint = Color(0xFF64748B),
        charCountText = Color(0xFF94A3B8),
        deviceBoxBg = Color(0xFF0F172A),
        deviceBoxBorder = Color(0x24FFFFFF),
        toggleTrackOn = Color(0xFF3B82F6),
        toggleTrackOff = Color(0xFF334155),
        toggleThumb = Color(0xFFF8FAFC),
        primaryButtonBg = Color(0xFF3B82F6),
        primaryButtonText = Color(0xFFFFFFFF),
        secondaryButtonBg = Color(0xFF0F172A),
        secondaryButtonText = Color(0xFFCBD5E1),
    )

    @Composable
    internal fun resolveColors(): FeedbackComposeColors {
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
            chipSelectedBg = Color(PandaKitBrandColors.withAlpha(brand, BRAND_CHIP_BG_ALPHA)),
            chipSelectedBorder = brandColor,
            chipSelectedText = brandColor,
            inputFocusedBorder = brandColor,
            toggleTrackOn = brandColor,
            primaryButtonBg = brandColor,
            primaryButtonText = Color(PandaKitBrandColors.contrastTextOn(brand)),
        )
    }

    internal fun buildFeedbackBubblePath(
        targetPath: Path,
        widthPx: Float,
        heightPx: Float,
    ) {
        targetPath.reset()
        val left = widthPx * BUBBLE_LEFT_RATIO
        val right = widthPx * BUBBLE_RIGHT_RATIO
        val top = heightPx * BUBBLE_TOP_RATIO
        val bottom = heightPx * BUBBLE_BODY_BOTTOM_RATIO
        val radius = widthPx * BUBBLE_CORNER_RATIO
        val tailStartX = widthPx * BUBBLE_TAIL_START_X_RATIO
        val tailTipX = widthPx * BUBBLE_TAIL_TIP_X_RATIO
        val tailTipY = heightPx * BUBBLE_TAIL_TIP_Y_RATIO
        val tailEndX = widthPx * BUBBLE_TAIL_END_X_RATIO

        targetPath.moveTo(left + radius, top)
        targetPath.lineTo(right - radius, top)
        targetPath.quadraticTo(right, top, right, top + radius)
        targetPath.lineTo(right, bottom - radius)
        targetPath.quadraticTo(right, bottom, right - radius, bottom)
        targetPath.lineTo(tailStartX, bottom)
        targetPath.lineTo(tailTipX, tailTipY)
        targetPath.lineTo(tailEndX, bottom)
        targetPath.lineTo(left + radius, bottom)
        targetPath.quadraticTo(left, bottom, left, bottom - radius)
        targetPath.lineTo(left, top + radius)
        targetPath.quadraticTo(left, top, left + radius, top)
        targetPath.close()
    }
}
