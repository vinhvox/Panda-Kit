package com.panda.kit.reminder.compose

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.text.format.DateFormat
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.panda.kit.core.PandaKit
import com.panda.kit.core.PandaKitBrandColors
import com.panda.kit.reminder.R
import com.panda.kit.reminder.ReminderUiActions
import com.panda.kit.reminder.ReminderUiModel
import java.util.Date
import kotlinx.coroutines.delay

@Composable
public fun PandaFullscreenReminderScreen(
    model: ReminderUiModel,
    actions: ReminderUiActions,
    modifier: Modifier = Modifier,
    customCardContent: (@Composable (model: ReminderUiModel, actions: ReminderUiActions) -> Unit)? = null,
) {
    val context = LocalContext.current
    val clockText by produceState(initialValue = formatCurrentClockTime(context), key1 = context) {
        while (true) {
            value = formatCurrentClockTime(context)
            delay(CLOCK_UPDATE_INTERVAL_MS)
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(COLOR_PURE_BLACK)),
    ) {
        ReminderFullscreenBackground(
            backgroundBitmap = model.backgroundBitmap,
            defaultBackgroundResId = model.defaultBackgroundResId,
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(COLOR_BACKGROUND_SCRIM)),
        )
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .verticalScroll(rememberScrollState())
                .padding(
                    start = SCREEN_HORIZONTAL_PADDING_DP.dp,
                    top = SCREEN_TOP_PADDING_DP.dp,
                    end = SCREEN_HORIZONTAL_PADDING_DP.dp,
                    bottom = SCREEN_BOTTOM_PADDING_DP.dp,
                ),
        ) {
            LockscreenClockHeader(formattedDate = model.formattedDate, clockText = clockText)
            Spacer(modifier = Modifier.weight(1f).heightIn(min = MIN_CLOCK_TO_CARD_GAP_DP.dp))
            if (customCardContent != null) {
                customCardContent(model, actions)
            } else {
                DefaultReminderCard(model = model, actions = actions)
            }
        }
    }
}

@Composable
private fun ReminderFullscreenBackground(
    backgroundBitmap: Bitmap?,
    defaultBackgroundResId: Int,
) {
    val context = LocalContext.current
    val validBitmap = backgroundBitmap?.takeIf { candidate -> !candidate.isRecycled }
    if (validBitmap != null) {
        val composeBitmap = remember(validBitmap) { validBitmap.asImageBitmap() }
        Image(
            bitmap = composeBitmap,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
    } else {
        val customFallbackBitmap = remember(context, defaultBackgroundResId) {
            loadCustomDrawableAsImageBitmapOrNull(
                context = context,
                drawableResId = defaultBackgroundResId,
                maxDimensionPx = BACKGROUND_FALLBACK_MAX_RASTER_PX,
            )
        }
        if (customFallbackBitmap != null) {
            Image(
                bitmap = customFallbackBitmap,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Image(
                painter = painterResource(id = R.drawable.pandakit_bg_full_screen),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
private fun LockscreenClockHeader(
    formattedDate: String,
    clockText: String,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.fillMaxWidth().padding(top = HEADER_TOP_MARGIN_DP.dp),
    ) {
        if (formattedDate.isNotBlank()) {
            BasicText(
                text = formattedDate,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = TextStyle(
                    color = Color(COLOR_DATE_TEXT),
                    fontSize = DATE_TEXT_SIZE_SP.sp,
                    textAlign = TextAlign.Center,
                    shadow = Shadow(color = Color(COLOR_TEXT_SHADOW), blurRadius = DATE_SHADOW_BLUR_PX),
                ),
            )
        }
        BasicText(
            text = clockText,
            maxLines = 1,
            overflow = TextOverflow.Clip,
            style = TextStyle(
                color = Color(COLOR_PURE_WHITE),
                fontSize = CLOCK_TEXT_SIZE_SP.sp,
                fontWeight = FontWeight.Light,
                textAlign = TextAlign.Center,
                shadow = Shadow(color = Color(COLOR_TEXT_SHADOW), blurRadius = CLOCK_SHADOW_BLUR_PX),
            ),
        )
    }
}

@Composable
private fun DefaultReminderCard(
    model: ReminderUiModel,
    actions: ReminderUiActions,
) {
    val cardShape = RoundedCornerShape(CARD_CORNER_RADIUS_DP.dp)
    val closeDescription = stringResource(id = R.string.pandakit_reminder_close_cd)
    val appIconDescription = stringResource(id = R.string.pandakit_reminder_app_icon_cd)
    val heroDescription = stringResource(id = R.string.pandakit_reminder_image_cd)
    val defaultCtaLabel = stringResource(id = R.string.pandakit_reminder_default_cta)
    val appIconBitmap = remember(model.hostAppIcon) {
        model.hostAppIcon?.toComposeImageBitmapOrNull(APP_ICON_MAX_RASTER_PX)
    }
    val brand = PandaKit.sharedConfig.brandColor
    val cardBorderColor = if (brand != null) {
        Color(PandaKitBrandColors.withAlpha(brand, BRAND_BORDER_ALPHA))
    } else {
        Color(COLOR_CARD_BORDER)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(cardShape)
            .background(Color(COLOR_CARD_SURFACE))
            .border(SUBTLE_BORDER_WIDTH_DP.dp, cardBorderColor, cardShape)
            .padding(CARD_PADDING_DP.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            if (appIconBitmap != null) {
                Image(
                    bitmap = appIconBitmap,
                    contentDescription = appIconDescription,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .size(APP_ICON_SIZE_DP.dp)
                        .clip(RoundedCornerShape(APP_ICON_CORNER_RADIUS_DP.dp)),
                )
            }
            BasicText(
                text = model.hostAppName,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = TextStyle(
                    color = Color(COLOR_PURE_WHITE),
                    fontSize = APP_NAME_TEXT_SIZE_SP.sp,
                    fontWeight = FontWeight.Bold,
                ),
                modifier = Modifier
                    .weight(1f)
                    .padding(
                        start = if (appIconBitmap != null) APP_NAME_START_MARGIN_DP.dp else 0.dp,
                        end = APP_NAME_END_MARGIN_DP.dp,
                    ),
            )
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(MIN_TOUCH_TARGET_DP.dp)
                    .clip(CircleShape)
                    .semantics { contentDescription = closeDescription }
                    .clickable(role = Role.Button, onClick = actions.onDismissClick),
            ) {
                Image(
                    painter = painterResource(id = R.drawable.pandakit_ic_close),
                    contentDescription = null,
                    modifier = Modifier.size(CLOSE_ICON_SIZE_DP.dp),
                )
            }
        }

        if (model.title.isNotBlank()) {
            Spacer(modifier = Modifier.height(TITLE_TOP_MARGIN_DP.dp))
            BasicText(
                text = model.title,
                maxLines = TITLE_MAX_LINES,
                overflow = TextOverflow.Ellipsis,
                style = TextStyle(
                    color = Color(COLOR_PURE_WHITE),
                    fontSize = TITLE_TEXT_SIZE_SP.sp,
                    fontWeight = FontWeight.Bold,
                ),
                modifier = Modifier.fillMaxWidth(),
            )
        }

        if (model.content.isNotBlank()) {
            Spacer(modifier = Modifier.height(CONTENT_TOP_MARGIN_DP.dp))
            BasicText(
                text = model.content,
                maxLines = CONTENT_MAX_LINES,
                overflow = TextOverflow.Ellipsis,
                style = TextStyle(
                    color = Color(COLOR_CONTENT_SECONDARY),
                    fontSize = CONTENT_TEXT_SIZE_SP.sp,
                    lineHeight = CONTENT_LINE_HEIGHT_SP.sp,
                ),
                modifier = Modifier.fillMaxWidth(),
            )
        }

        Spacer(modifier = Modifier.height(HERO_TOP_MARGIN_DP.dp))
        ReminderHeroPreview(
            heroBitmap = model.heroBitmap,
            fallbackImageResId = model.fallbackImageResId,
            contentDescription = heroDescription,
        )

        Spacer(modifier = Modifier.height(CTA_TOP_MARGIN_DP.dp))
        val ctaShape = RoundedCornerShape(percent = CTA_PILL_CORNER_PERCENT)
        val ctaBrush = remember {
            Brush.horizontalGradient(listOf(Color(COLOR_CTA_GRADIENT_START), Color(COLOR_CTA_GRADIENT_END)))
        }
        val ctaBackgroundModifier = if (brand != null) {
            Modifier.background(color = Color(brand), shape = ctaShape)
        } else {
            Modifier.background(brush = ctaBrush, shape = ctaShape)
        }
        val ctaTextColor = if (brand != null) {
            Color(PandaKitBrandColors.contrastTextOn(brand))
        } else {
            Color(COLOR_PURE_WHITE)
        }
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = MIN_TOUCH_TARGET_DP.dp)
                .clip(ctaShape)
                .then(ctaBackgroundModifier)
                .clickable(role = Role.Button, onClick = actions.onOpenClick)
                .padding(horizontal = CTA_HORIZONTAL_PADDING_DP.dp, vertical = CTA_VERTICAL_PADDING_DP.dp),
        ) {
            BasicText(
                text = model.buttonText.ifBlank { defaultCtaLabel },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = TextStyle(
                    color = ctaTextColor,
                    fontSize = CTA_TEXT_SIZE_SP.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                ),
            )
        }
    }
}

@Composable
private fun ReminderHeroPreview(
    heroBitmap: Bitmap?,
    fallbackImageResId: Int,
    contentDescription: String,
) {
    val context = LocalContext.current
    val heroShape = RoundedCornerShape(HERO_CORNER_RADIUS_DP.dp)
    val heroModifier = Modifier
        .fillMaxWidth()
        .heightIn(min = HERO_MIN_HEIGHT_DP.dp, max = HERO_MAX_HEIGHT_DP.dp)
        .clip(heroShape)
        .background(Color(COLOR_HERO_FRAME_BG))
        .border(SUBTLE_BORDER_WIDTH_DP.dp, Color(COLOR_HERO_FRAME_BORDER), heroShape)

    val validHero = heroBitmap?.takeIf { candidate -> !candidate.isRecycled }
    if (validHero != null) {
        val composeHero = remember(validHero) { validHero.asImageBitmap() }
        Image(
            bitmap = composeHero,
            contentDescription = contentDescription,
            contentScale = ContentScale.Crop,
            modifier = heroModifier,
        )
    } else {
        val customHeroFallbackBitmap = remember(context, fallbackImageResId) {
            loadCustomDrawableAsImageBitmapOrNull(
                context = context,
                drawableResId = fallbackImageResId,
                maxDimensionPx = HERO_FALLBACK_MAX_RASTER_PX,
            )
        }
        if (customHeroFallbackBitmap != null) {
            Image(
                bitmap = customHeroFallbackBitmap,
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                modifier = heroModifier,
            )
        } else {
            Image(
                painter = painterResource(id = R.drawable.pandakit_img_reminder_placeholder),
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                modifier = heroModifier,
            )
        }
    }
}

private fun loadCustomDrawableAsImageBitmapOrNull(
    context: Context,
    drawableResId: Int,
    maxDimensionPx: Int,
): ImageBitmap? {
    if (drawableResId == 0) return null
    val loadedDrawable = try {
        context.getDrawable(drawableResId)
    } catch (throwable: Throwable) {
        if (throwable is kotlin.coroutines.cancellation.CancellationException) throw throwable
        null
    } ?: return null
    return loadedDrawable.toComposeImageBitmapOrNull(maxDimensionPx)
}

private fun formatCurrentClockTime(context: Context): String = try {
    val pattern = if (DateFormat.is24HourFormat(context)) PATTERN_24_HOUR else PATTERN_12_HOUR
    DateFormat.format(pattern, Date()).toString()
} catch (throwable: Throwable) {
    if (throwable is kotlin.coroutines.cancellation.CancellationException) throw throwable
    ""
}

private fun Drawable.toComposeImageBitmapOrNull(maxDimensionPx: Int): ImageBitmap? {
    try {
        if (this is BitmapDrawable) {
            val existingBitmap = bitmap
            if (existingBitmap != null && !existingBitmap.isRecycled) return existingBitmap.asImageBitmap()
        }
        val targetWidth = intrinsicWidth.takeIf { width -> width > 0 }?.coerceIn(1, maxDimensionPx) ?: maxDimensionPx
        val targetHeight = intrinsicHeight.takeIf { height -> height > 0 }?.coerceIn(1, maxDimensionPx) ?: maxDimensionPx
        val renderedBitmap = Bitmap.createBitmap(targetWidth, targetHeight, Bitmap.Config.ARGB_8888)
        val drawableCopy = constantState?.newDrawable()?.mutate() ?: mutate()
        val canvas = Canvas(renderedBitmap)
        drawableCopy.setBounds(0, 0, canvas.width, canvas.height)
        drawableCopy.draw(canvas)
        return renderedBitmap.asImageBitmap()
    } catch (throwable: Throwable) {
        if (throwable is kotlin.coroutines.cancellation.CancellationException) throw throwable
        return null
    }
}

private const val CLOCK_UPDATE_INTERVAL_MS: Long = 15_000L
private const val PATTERN_24_HOUR: String = "HH:mm"
private const val PATTERN_12_HOUR: String = "hh:mm"
private const val SCREEN_HORIZONTAL_PADDING_DP: Int = 16
private const val SCREEN_TOP_PADDING_DP: Int = 40
private const val SCREEN_BOTTOM_PADDING_DP: Int = 24
private const val HEADER_TOP_MARGIN_DP: Int = 16
private const val MIN_CLOCK_TO_CARD_GAP_DP: Int = 24
private const val CARD_CORNER_RADIUS_DP: Int = 20
private const val CARD_PADDING_DP: Int = 16
private const val SUBTLE_BORDER_WIDTH_DP: Float = 0.5f
private const val APP_ICON_SIZE_DP: Int = 36
private const val APP_ICON_CORNER_RADIUS_DP: Int = 8
private const val APP_ICON_MAX_RASTER_PX: Int = 144
private const val HERO_FALLBACK_MAX_RASTER_PX: Int = 720
private const val BACKGROUND_FALLBACK_MAX_RASTER_PX: Int = 1080
private const val APP_NAME_START_MARGIN_DP: Int = 12
private const val APP_NAME_END_MARGIN_DP: Int = 8
private const val MIN_TOUCH_TARGET_DP: Int = 48
private const val CLOSE_ICON_SIZE_DP: Int = 24
private const val TITLE_TOP_MARGIN_DP: Int = 10
private const val TITLE_MAX_LINES: Int = 3
private const val CONTENT_TOP_MARGIN_DP: Int = 6
private const val CONTENT_MAX_LINES: Int = 4
private const val HERO_TOP_MARGIN_DP: Int = 14
private const val HERO_CORNER_RADIUS_DP: Int = 14
private const val HERO_MIN_HEIGHT_DP: Int = 140
private const val HERO_MAX_HEIGHT_DP: Int = 220
private const val CTA_TOP_MARGIN_DP: Int = 16
private const val CTA_PILL_CORNER_PERCENT: Int = 50
private const val CTA_HORIZONTAL_PADDING_DP: Int = 20
private const val CTA_VERTICAL_PADDING_DP: Int = 12
private const val DATE_TEXT_SIZE_SP: Int = 18
private const val CLOCK_TEXT_SIZE_SP: Int = 68
private const val APP_NAME_TEXT_SIZE_SP: Int = 17
private const val TITLE_TEXT_SIZE_SP: Int = 17
private const val CONTENT_TEXT_SIZE_SP: Int = 14
private const val CONTENT_LINE_HEIGHT_SP: Int = 20
private const val CTA_TEXT_SIZE_SP: Int = 16
private const val DATE_SHADOW_BLUR_PX: Float = 6f
private const val CLOCK_SHADOW_BLUR_PX: Float = 8f
private const val COLOR_PURE_BLACK: Long = 0xFF000000
private const val COLOR_PURE_WHITE: Long = 0xFFFFFFFF
private const val COLOR_BACKGROUND_SCRIM: Long = 0x66000000
private const val COLOR_TEXT_SHADOW: Long = 0x66000000
private const val COLOR_DATE_TEXT: Long = 0xE6FFFFFF
private const val COLOR_CARD_SURFACE: Long = 0xFF262626
private const val COLOR_CARD_BORDER: Long = 0x33FFFFFF
private const val COLOR_CONTENT_SECONDARY: Long = 0xFFA3A3A3
private const val COLOR_HERO_FRAME_BG: Long = 0xFF1F1F1F
private const val COLOR_HERO_FRAME_BORDER: Long = 0x26FFFFFF
private const val COLOR_CTA_GRADIENT_START: Long = 0xFF3B82F6
private const val COLOR_CTA_GRADIENT_END: Long = 0xFF2563EB
private const val BRAND_BORDER_ALPHA: Int = 0x4D
