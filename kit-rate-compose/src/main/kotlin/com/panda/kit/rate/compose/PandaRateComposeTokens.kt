package com.panda.kit.rate.compose

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.drawable.Drawable
import androidx.annotation.DrawableRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.panda.kit.core.PandaKit
import com.panda.kit.core.PandaKitBrandColors
import com.panda.kit.rate.PandaRateConfig
import com.panda.kit.rate.R
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Immutable
internal data class RateComposeColors(
    val cardSurface: Color,
    val cardBorder: Color,
    val titleText: Color,
    val hintText: Color,
    val starFilled: Color,
    val starOutline: Color,
    val ctaGradientStart: Color,
    val ctaGradientMiddle: Color,
    val ctaGradientEnd: Color,
    val ctaDisabledBackground: Color,
    val ctaText: Color,
    val closeButtonSurface: Color,
)

internal object PandaRateComposeTokens {
    internal val HAIRLINE_BORDER_WIDTH = 0.5.dp
    internal val CARD_CORNER_RADIUS = 18.dp
    internal val CARD_HORIZONTAL_PADDING = 22.dp
    internal val CARD_TOP_PADDING = 18.dp
    internal val CARD_BOTTOM_PADDING = 24.dp
    internal val INNER_CONTENT_INSET = 16.dp

    internal val EMOTICON_WIDTH = 148.dp
    internal val EMOTICON_HEIGHT = 130.dp
    internal val CUSTOM_LOGO_SIZE = 88.dp
    internal val HEADER_TO_TITLE_SPACING = 12.dp
    internal val TITLE_MIN_HEIGHT = 50.dp
    internal val TITLE_HORIZONTAL_PADDING = 10.dp
    internal val TITLE_TO_HINT_SPACING = 14.dp

    internal val BEST_HINT_END_PADDING = 17.dp
    internal val BEST_HINT_TO_ARROW_SPACING = 1.dp
    internal val BEST_ARROW_TOP_OFFSET = 5.dp
    internal val BEST_ARROW_WIDTH = 33.dp
    internal val BEST_ARROW_HEIGHT = 21.dp

    internal val HINT_TO_STARS_SPACING = 2.dp
    internal val STARS_TO_CTA_SPACING = 14.dp
    internal val CARD_TO_CLOSE_SPACING = 10.dp

    internal val MIN_TOUCH_TARGET_SIZE = 48.dp
    internal val CTA_VISUAL_HEIGHT = 43.dp
    internal val CLOSE_CIRCLE_SIZE = 35.dp
    internal val CLOSE_ICON_SIZE = 12.dp

    internal val STAR_ICON_SIZE = 28.dp
    internal val STAR_TOUCH_RADIUS = 12.dp
    internal val CTA_HORIZONTAL_PADDING = 18.dp

    internal val DIALOG_HORIZONTAL_PADDING = 32.dp
    internal val DIALOG_MIN_WIDTH = 272.dp
    internal val DIALOG_MAX_WIDTH = 300.dp

    internal val TITLE_FONT_SIZE = 16.5.sp
    internal val TITLE_LINE_HEIGHT = 23.sp
    internal val HINT_FONT_SIZE = 12.sp
    internal val HINT_LINE_HEIGHT = 16.sp
    internal val CTA_FONT_SIZE = 14.sp

    internal const val TITLE_MAX_LINES: Int = 3
    internal const val HINT_MAX_LINES: Int = 2
    internal const val CTA_MAX_LINES: Int = 1

    internal const val NO_RESOURCE_ID: Int = 0
    internal const val ENABLED_BUTTON_ALPHA: Float = 1.0f
    internal const val DISABLED_BUTTON_ALPHA: Float = 0.48f
    internal const val STAR_STROKE_DP: Float = 1.15f
    internal const val SELECTED_STAR_SCALE: Float = 1.06f
    internal const val UNSELECTED_STAR_SCALE: Float = 1.0f

    private const val STAR_COUNT_ONE: Int = 1
    private const val STAR_COUNT_TWO: Int = 2
    private const val STAR_COUNT_THREE: Int = 3
    private const val STAR_COUNT_FOUR: Int = 4
    private const val STAR_COUNT_FIVE: Int = 5

    private const val STAR_POINTS: Int = 5
    private const val STAR_VERTICES: Int = STAR_POINTS * 2
    private const val HALF_DIMENSION_RATIO: Float = 0.5f
    private const val STAR_OUTER_RADIUS_RATIO: Float = 0.44f
    private const val STAR_INNER_RADIUS_RATIO: Float = 0.215f
    private const val STAR_START_ANGLE_RAD: Double = -PI / 2.0
    private const val EVEN_VERTEX_DIVISOR: Int = 2
    private const val EVEN_VERTEX_REMAINDER: Int = 0
    private const val FIRST_VERTEX_INDEX: Int = 0
    private const val MAX_ICON_BITMAP_PX: Int = 256
    private const val MIN_ICON_BITMAP_PX: Int = 1

    private val MidnightNavyPalette: RateComposeColors = RateComposeColors(
        cardSurface = Color(0xFF0C142F),
        cardBorder = Color(0x00000000),
        titleText = Color(0xFFFFFFFF),
        hintText = Color(0xFF18C4DC),
        starFilled = Color(0xFFFFC709),
        starOutline = Color(0xFFB8BEC9),
        ctaGradientStart = Color(0xFF07D0FF),
        ctaGradientMiddle = Color(0xFF477EFF),
        ctaGradientEnd = Color(0xFF7F2EFF),
        ctaDisabledBackground = Color(0xFF334155),
        ctaText = Color(0xFFFFFFFF),
        closeButtonSurface = Color(0xE6555555),
    )

    @Composable
    internal fun resolveColors(): RateComposeColors {
        val brand = PandaKit.sharedConfig.brandColor
        return if (brand != null) {
            MidnightNavyPalette.copy(
                cardBorder = Color(PandaKitBrandColors.withAlpha(brand, 0x4D)),
                ctaGradientStart = Color(brand),
                ctaGradientMiddle = Color(brand),
                ctaGradientEnd = Color(brand),
                ctaText = Color(PandaKitBrandColors.contrastTextOn(brand)),
            )
        } else {
            MidnightNavyPalette
        }
    }

    @DrawableRes
    internal fun resolveFaceDrawableForStars(selectedStars: Int): Int = when (selectedStars) {
        STAR_COUNT_ONE -> R.drawable.pandakit_ic_rate_face_1
        STAR_COUNT_TWO -> R.drawable.pandakit_ic_rate_face_2
        STAR_COUNT_THREE -> R.drawable.pandakit_ic_rate_face_3
        STAR_COUNT_FOUR -> R.drawable.pandakit_ic_rate_face_4
        STAR_COUNT_FIVE -> R.drawable.pandakit_ic_rate_face_5
        else -> R.drawable.pandakit_ic_rate_face_0
    }

    internal fun resolveDynamicTitle(
        context: Context,
        selectedStars: Int,
        appName: String,
    ): String = when (selectedStars) {
        STAR_COUNT_ONE -> context.getString(R.string.pandakit_rate_title_star_1)
        STAR_COUNT_TWO -> context.getString(R.string.pandakit_rate_title_star_2)
        STAR_COUNT_THREE -> context.getString(R.string.pandakit_rate_title_star_3)
        STAR_COUNT_FOUR -> context.getString(R.string.pandakit_rate_title_star_4)
        STAR_COUNT_FIVE -> context.getString(R.string.pandakit_rate_title_star_5)
        else -> if (appName.isNotBlank()) {
            try {
                context.getString(R.string.pandakit_rate_title_star_0, appName)
            } catch (throwable: Throwable) {
                if (throwable is CancellationException) throw throwable
                context.getString(R.string.pandakit_rate_title_star_0_generic)
            }
        } else {
            context.getString(R.string.pandakit_rate_title_star_0_generic)
        }
    }

    internal fun resolveDynamicCtaText(
        context: Context,
        selectedStars: Int,
    ): String {
        val stringResId = if (selectedStars >= PandaRateConfig.DEFAULT_MIN_STARS_FOR_STORE) {
            R.string.pandakit_rate_cta_play_store
        } else {
            R.string.pandakit_rate_cta_feedback
        }
        return context.getString(stringResId)
    }

    internal fun resolveStarStatusLabel(
        context: Context,
        selectedStars: Int,
    ): String {
        val stringResId = when (selectedStars) {
            STAR_COUNT_ONE -> R.string.pandakit_rate_star_hint_1
            STAR_COUNT_TWO -> R.string.pandakit_rate_star_hint_2
            STAR_COUNT_THREE -> R.string.pandakit_rate_star_hint_3
            STAR_COUNT_FOUR -> R.string.pandakit_rate_star_hint_4
            STAR_COUNT_FIVE -> R.string.pandakit_rate_star_hint_5
            else -> R.string.pandakit_rate_star_hint_0
        }
        return context.getString(stringResId)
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

    internal fun buildStarPath(
        targetPath: Path,
        widthPx: Float,
        heightPx: Float,
    ) {
        targetPath.reset()
        val centerX = widthPx * HALF_DIMENSION_RATIO
        val centerY = heightPx * HALF_DIMENSION_RATIO
        val minDimension = minOf(widthPx, heightPx)
        val outerRadius = minDimension * STAR_OUTER_RADIUS_RATIO
        val innerRadius = minDimension * STAR_INNER_RADIUS_RATIO
        val angleStep = PI / STAR_POINTS

        for (vertexIndex in FIRST_VERTEX_INDEX until STAR_VERTICES) {
            val radius = if (vertexIndex % EVEN_VERTEX_DIVISOR == EVEN_VERTEX_REMAINDER) {
                outerRadius
            } else {
                innerRadius
            }
            val angle = STAR_START_ANGLE_RAD + (vertexIndex * angleStep)
            val pointX = centerX + (radius * cos(angle)).toFloat()
            val pointY = centerY + (radius * sin(angle)).toFloat()
            if (vertexIndex == FIRST_VERTEX_INDEX) {
                targetPath.moveTo(pointX, pointY)
            } else {
                targetPath.lineTo(pointX, pointY)
            }
        }
        targetPath.close()
    }

    internal fun renderLogoBitmapSafely(
        context: Context,
        logoDrawable: Drawable?,
        logoResId: Int,
        targetSizePx: Int,
    ): ImageBitmap? {
        val boundedPx = targetSizePx.coerceIn(MIN_ICON_BITMAP_PX, MAX_ICON_BITMAP_PX)
        val resolvedDrawable = logoDrawable ?: loadCustomDrawable(context = context, drawableResId = logoResId) ?: return null
        return try {
            val bitmap = Bitmap.createBitmap(boundedPx, boundedPx, Bitmap.Config.ARGB_8888)
            val canvas = AndroidCanvas(bitmap)
            val drawableCopy = resolvedDrawable.constantState?.newDrawable(context.resources)?.mutate()
                ?: resolvedDrawable
            drawableCopy.setBounds(FIRST_VERTEX_INDEX, FIRST_VERTEX_INDEX, boundedPx, boundedPx)
            drawableCopy.draw(canvas)
            bitmap.asImageBitmap()
        } catch (throwable: Throwable) {
            if (throwable is CancellationException) throw throwable
            null
        }
    }

    private fun loadCustomDrawable(
        context: Context,
        drawableResId: Int,
    ): Drawable? {
        if (drawableResId == NO_RESOURCE_ID) return null
        return try {
            context.getDrawable(drawableResId)
        } catch (throwable: Throwable) {
            if (throwable is CancellationException) throw throwable
            null
        }
    }
}
