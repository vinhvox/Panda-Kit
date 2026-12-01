package com.panda.kit.update.compose

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.drawable.Drawable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.dp
import com.panda.kit.core.PandaKit
import com.panda.kit.core.PandaKitBrandColors
import kotlin.coroutines.cancellation.CancellationException

@Immutable
internal data class UpdateComposeColors(
    val surface: Color,
    val border: Color,
    val logoFrame: Color,
    val flexibleIconAccent: Color,
    val flexibleIconHalo: Color,
    val forceIconAccent: Color,
    val forceIconHalo: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val flexibleBadgeBg: Color,
    val flexibleBadgeBorder: Color,
    val flexibleBadgeText: Color,
    val flexibleBadgeDot: Color,
    val forceBadgeBg: Color,
    val forceBadgeBorder: Color,
    val forceBadgeText: Color,
    val forceBadgeDot: Color,
    val versionPillBg: Color,
    val versionPillText: Color,
    val whatsNewBoxBg: Color,
    val whatsNewHeaderText: Color,
    val whatsNewItemText: Color,
    val whatsNewBullet: Color,
    val primaryButtonBg: Color,
    val primaryButtonText: Color,
    val secondaryButtonBg: Color,
    val secondaryButtonText: Color,
)

internal object PandaUpdateComposeTokens {
    internal val HAIRLINE_BORDER_WIDTH = 0.5.dp
    internal val CARD_CORNER_RADIUS = 24.dp
    internal val LOGO_FRAME_SIZE = 60.dp
    internal val LOGO_ICON_SIZE = 40.dp
    internal val CANVAS_ICON_SIZE = 34.dp
    internal val LOGO_FRAME_RADIUS = 16.dp
    internal val WHATS_NEW_CORNER_RADIUS = 16.dp
    internal val BUTTON_CORNER_RADIUS = 14.dp
    internal val MIN_TOUCH_TARGET_SIZE = 48.dp
    internal val BADGE_DOT_SIZE = 6.dp
    internal val BULLET_DOT_SIZE = 6.dp
    internal val DIALOG_HORIZONTAL_PADDING = 24.dp
    internal val DIALOG_MIN_WIDTH = 280.dp
    internal val DIALOG_MAX_WIDTH = 380.dp

    internal const val PILL_CORNER_PERCENT: Int = 50
    internal const val ROCKET_STROKE_DP: Float = 2.0f

    private const val MAX_ICON_BITMAP_PX: Int = 192
    private const val MIN_ICON_BITMAP_PX: Int = 1
    private const val ROCKET_NOSE_TOP_RATIO: Float = 0.14f
    private const val ROCKET_SHOULDER_Y_RATIO: Float = 0.42f
    private const val ROCKET_BODY_BOTTOM_RATIO: Float = 0.68f
    private const val ROCKET_WING_BOTTOM_RATIO: Float = 0.76f
    private const val ROCKET_HALF_BODY_WIDTH_RATIO: Float = 0.16f
    private const val ROCKET_HALF_WING_WIDTH_RATIO: Float = 0.30f
    private const val CENTER_RATIO: Float = 0.50f

    private val LightColors: UpdateComposeColors = UpdateComposeColors(
        surface = Color(0xFFFFFFFF),
        border = Color(0x240F172A),
        logoFrame = Color(0xFFF1F5F9),
        flexibleIconAccent = Color(0xFF2563EB),
        flexibleIconHalo = Color(0x1F2563EB),
        forceIconAccent = Color(0xFFE11D48),
        forceIconHalo = Color(0x1FE11D48),
        textPrimary = Color(0xFF0F172A),
        textSecondary = Color(0xFF475569),
        flexibleBadgeBg = Color(0xFFEFF6FF),
        flexibleBadgeBorder = Color(0x402563EB),
        flexibleBadgeText = Color(0xFF1D4ED8),
        flexibleBadgeDot = Color(0xFF10B981),
        forceBadgeBg = Color(0xFFFFF1F2),
        forceBadgeBorder = Color(0x4DE11D48),
        forceBadgeText = Color(0xFFBE123C),
        forceBadgeDot = Color(0xFFF59E0B),
        versionPillBg = Color(0xFFF1F5F9),
        versionPillText = Color(0xFF475569),
        whatsNewBoxBg = Color(0xFFF8FAFC),
        whatsNewHeaderText = Color(0xFF334155),
        whatsNewItemText = Color(0xFF475569),
        whatsNewBullet = Color(0xFF2563EB),
        primaryButtonBg = Color(0xFF2563EB),
        primaryButtonText = Color(0xFFFFFFFF),
        secondaryButtonBg = Color(0xFFF1F5F9),
        secondaryButtonText = Color(0xFF334155),
    )

    private val DarkColors: UpdateComposeColors = UpdateComposeColors(
        surface = Color(0xFF1E293B),
        border = Color(0x2EFFFFFF),
        logoFrame = Color(0xFF0F172A),
        flexibleIconAccent = Color(0xFF60A5FA),
        flexibleIconHalo = Color(0x2E3B82F6),
        forceIconAccent = Color(0xFFFB7185),
        forceIconHalo = Color(0x2EF43F5E),
        textPrimary = Color(0xFFF8FAFC),
        textSecondary = Color(0xFF94A3B8),
        flexibleBadgeBg = Color(0x293B82F6),
        flexibleBadgeBorder = Color(0x5960A5FA),
        flexibleBadgeText = Color(0xFF93C5FD),
        flexibleBadgeDot = Color(0xFF34D399),
        forceBadgeBg = Color(0x33F43F5E),
        forceBadgeBorder = Color(0x66FB7185),
        forceBadgeText = Color(0xFFFDA4AF),
        forceBadgeDot = Color(0xFFFBBF24),
        versionPillBg = Color(0xFF0F172A),
        versionPillText = Color(0xFFCBD5E1),
        whatsNewBoxBg = Color(0xFF0F172A),
        whatsNewHeaderText = Color(0xFFE2E8F0),
        whatsNewItemText = Color(0xFFCBD5E1),
        whatsNewBullet = Color(0xFF38BDF8),
        primaryButtonBg = Color(0xFF3B82F6),
        primaryButtonText = Color(0xFFFFFFFF),
        secondaryButtonBg = Color(0xFF0F172A),
        secondaryButtonText = Color(0xFFCBD5E1),
    )

    @Composable
    internal fun resolveColors(): UpdateComposeColors {
        val baseColors = if (isSystemInDarkTheme()) DarkColors else LightColors
        val brand = PandaKit.sharedConfig.brandColor ?: return baseColors
        return baseColors.copy(
            flexibleIconAccent = Color(brand),
            whatsNewBullet = Color(brand),
            primaryButtonBg = Color(brand),
            primaryButtonText = Color(PandaKitBrandColors.contrastTextOn(brand)),
        )
    }

    internal fun buildUpwardRocketArrowPath(
        targetPath: Path,
        widthPx: Float,
        heightPx: Float,
    ) {
        targetPath.reset()
        val centerX = widthPx * CENTER_RATIO
        val noseTopY = heightPx * ROCKET_NOSE_TOP_RATIO
        val shoulderY = heightPx * ROCKET_SHOULDER_Y_RATIO
        val bodyBottomY = heightPx * ROCKET_BODY_BOTTOM_RATIO
        val wingBottomY = heightPx * ROCKET_WING_BOTTOM_RATIO
        val halfBodyWidth = widthPx * ROCKET_HALF_BODY_WIDTH_RATIO
        val halfWingWidth = widthPx * ROCKET_HALF_WING_WIDTH_RATIO

        targetPath.moveTo(centerX, noseTopY)
        targetPath.lineTo(centerX + halfBodyWidth, shoulderY)
        targetPath.lineTo(centerX + halfWingWidth, wingBottomY)
        targetPath.lineTo(centerX + halfBodyWidth, bodyBottomY)
        targetPath.lineTo(centerX - halfBodyWidth, bodyBottomY)
        targetPath.lineTo(centerX - halfWingWidth, wingBottomY)
        targetPath.lineTo(centerX - halfBodyWidth, shoulderY)
        targetPath.close()
    }

    internal fun renderLogoBitmapSafely(
        context: Context,
        logoDrawable: Drawable?,
        logoResId: Int,
        targetSizePx: Int,
    ): ImageBitmap? {
        val boundedPx = targetSizePx.coerceIn(MIN_ICON_BITMAP_PX, MAX_ICON_BITMAP_PX)
        val resolvedDrawable = logoDrawable ?: loadDrawableFromResOrNull(context, logoResId) ?: return null
        return try {
            val bitmap = Bitmap.createBitmap(boundedPx, boundedPx, Bitmap.Config.ARGB_8888)
            val canvas = AndroidCanvas(bitmap)
            val drawableCopy = resolvedDrawable.constantState?.newDrawable(context.resources)?.mutate()
                ?: resolvedDrawable
            drawableCopy.setBounds(0, 0, boundedPx, boundedPx)
            drawableCopy.draw(canvas)
            bitmap.asImageBitmap()
        } catch (throwable: Throwable) {
            if (throwable is CancellationException) throw throwable
            null
        }
    }

    internal fun resolveAppName(context: Context): String = try {
        context.applicationInfo
            .loadLabel(context.packageManager)
            ?.toString()
            ?.trim()
            .orEmpty()
    } catch (throwable: Throwable) {
        if (throwable is CancellationException) throw throwable
        ""
    }

    private fun loadDrawableFromResOrNull(
        context: Context,
        logoResId: Int,
    ): Drawable? {
        if (logoResId == 0) return null
        return try {
            context.getDrawable(logoResId)
        } catch (throwable: Throwable) {
            if (throwable is CancellationException) throw throwable
            null
        }
    }
}
