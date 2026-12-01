package com.panda.kit.sample

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.panda.kit.rate.PandaRateXmlBinder
import com.panda.kit.rate.R as RateR
import com.panda.kit.rate.RateDialogContent
import com.panda.kit.rate.RateUiActions
import com.panda.kit.rate.RateUiState
import com.panda.kit.reminder.ReminderUiActions
import com.panda.kit.reminder.ReminderUiModel
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private const val XML_CARD_BG_COLOR: Int = 0xFF0F1F2E.toInt()
private const val XML_CARD_BORDER_COLOR: Int = 0x5910B981
private const val XML_BADGE_BG_COLOR: Int = 0x2610B981
private const val XML_LOGO_BG_COLOR: Int = 0xFF162C42.toInt()
private const val XML_STARS_ROW_BG_COLOR: Int = 0xFF13263A.toInt()
private const val XML_SUBTLE_STROKE_COLOR: Int = 0x26FFFFFF
private const val XML_PRIMARY_ENABLED_COLOR: Int = 0xFF10B981.toInt()
private const val XML_PRIMARY_DISABLED_COLOR: Int = 0xFF1E3A3A.toInt()
private const val XML_PRIMARY_ENABLED_TEXT_COLOR: Int = 0xFF042F2E.toInt()
private const val XML_PRIMARY_DISABLED_TEXT_COLOR: Int = 0xFF64748B.toInt()
private const val XML_SECONDARY_BG_COLOR: Int = 0xFF1B2E44.toInt()
private const val XML_STAR_OUTLINE_TINT: Int = 0xFF475569.toInt()

private const val CARD_CORNER_DP: Float = 22f
private const val INNER_CORNER_DP: Float = 14f
private const val PILL_CORNER_DP: Float = 999f
private const val BORDER_WIDTH_DP: Float = 1f
private const val ENABLED_ALPHA: Float = 1f
private const val DISABLED_ALPHA: Float = 0.55f
private const val BACKDROP_IMAGE_ALPHA: Float = 0.35f

private const val STAR_POINTS: Int = 5
private const val FULL_CIRCLE_DEGREES: Double = 360.0
private const val START_ANGLE_DEGREES: Double = -90.0
private const val DEGREES_TO_RADIANS: Double = PI / 180.0
private const val INNER_STAR_RADIUS_RATIO: Float = 0.44f

private val ComposeSheetSurface = Color(0xFF17153B)
private val ComposeSheetElevated = Color(0xFF231F54)
private val ComposeVioletAccent = Color(0xFF8B5CF6)
private val ComposeVioletSubtle = Color(0x2E8B5CF6)
private val ComposeVioletBorder = Color(0x738B5CF6)
private val ComposeVioletLabel = Color(0xFFC4B5FD)
private val ComposeGoldStar = Color(0xFFFBBF24)
private val ComposeLockTop = Color(0xFF090D16)
private val ComposeLockMid = Color(0xFF131C31)
private val ComposeLockBottom = Color(0xFF0A192F)
private val EmeraldDarkText = Color(0xFF042F2E)

internal fun createSampleCustomXmlRateContent(): RateDialogContent = RateDialogContent(
    logoResId = R.drawable.ic_sample_launcher,
    initialSelectedStars = RateDialogContent.UNSELECTED_STARS,
    customLayoutResId = R.layout.sample_dialog_rate_custom,
    xmlBinder = sampleCustomRateXmlBinder,
)

internal fun createSampleCustomComposeRateContent(): RateDialogContent = RateDialogContent(
    logoResId = R.drawable.ic_sample_launcher,
    initialSelectedStars = RateDialogContent.DEFAULT_INITIAL_STARS,
)

internal val sampleCustomRateXmlBinder: PandaRateXmlBinder = PandaRateXmlBinder { rootView, state, actions ->
    val context = rootView.context
    rootView.findViewById<LinearLayout>(R.id.sample_custom_rate_card)?.background =
        createRoundedShape(context = context, fillColor = XML_CARD_BG_COLOR, strokeColor = XML_CARD_BORDER_COLOR, cornerDp = CARD_CORNER_DP)
    rootView.findViewById<TextView>(R.id.sample_custom_rate_badge)?.background =
        createRoundedShape(context = context, fillColor = XML_BADGE_BG_COLOR, strokeColor = XML_CARD_BORDER_COLOR, cornerDp = PILL_CORNER_DP)
    rootView.findViewById<FrameLayout>(R.id.sample_custom_rate_logo_box)?.background =
        createRoundedShape(context = context, fillColor = XML_LOGO_BG_COLOR, strokeColor = XML_SUBTLE_STROKE_COLOR, cornerDp = INNER_CORNER_DP)
    rootView.findViewById<LinearLayout>(R.id.sample_custom_rate_stars_row)?.background =
        createRoundedShape(context = context, fillColor = XML_STARS_ROW_BG_COLOR, strokeColor = XML_SUBTLE_STROKE_COLOR, cornerDp = INNER_CORNER_DP)

    val logoImageView = rootView.findViewById<ImageView>(R.id.sample_custom_rate_logo)
    logoImageView?.contentDescription = state.logoContentDescription.ifBlank {
        context.getString(R.string.app_name)
    }
    if (state.logoResId != 0) {
        logoImageView?.setImageResource(state.logoResId)
    } else if (state.logoDrawable != null) {
        logoImageView?.setImageDrawable(state.logoDrawable)
    }

    rootView.findViewById<TextView>(R.id.sample_custom_rate_title)?.text = state.title
    rootView.findViewById<TextView>(R.id.sample_custom_rate_subtitle)?.text = state.description
    rootView.findViewById<TextView>(R.id.sample_custom_rate_status)?.text = state.starStatusLabel

    rootView.findViewById<TextView>(R.id.sample_custom_btn_cancel)?.apply {
        text = state.cancelButtonText
        background = createRoundedShape(
            context = context,
            fillColor = XML_SECONDARY_BG_COLOR,
            strokeColor = XML_SUBTLE_STROKE_COLOR,
            cornerDp = INNER_CORNER_DP,
        )
        setOnClickListener { actions.onCancelClick() }
    }

    rootView.findViewById<TextView>(R.id.sample_custom_btn_submit)?.apply {
        val fill = if (state.isSubmitEnabled) XML_PRIMARY_ENABLED_COLOR else XML_PRIMARY_DISABLED_COLOR
        text = state.rateButtonText
        background = createRoundedShape(context = context, fillColor = fill, strokeColor = XML_CARD_BORDER_COLOR, cornerDp = INNER_CORNER_DP)
        setTextColor(if (state.isSubmitEnabled) XML_PRIMARY_ENABLED_TEXT_COLOR else XML_PRIMARY_DISABLED_TEXT_COLOR)
        isEnabled = state.isSubmitEnabled
        isClickable = state.isSubmitEnabled
        alpha = if (state.isSubmitEnabled) ENABLED_ALPHA else DISABLED_ALPHA
        setOnClickListener { if (state.isSubmitEnabled) actions.onSubmitClick() }
    }

    val starBindings = listOf(
        R.id.sample_custom_star_1 to R.id.sample_custom_iv_star_1,
        R.id.sample_custom_star_2 to R.id.sample_custom_iv_star_2,
        R.id.sample_custom_star_3 to R.id.sample_custom_iv_star_3,
        R.id.sample_custom_star_4 to R.id.sample_custom_iv_star_4,
        R.id.sample_custom_star_5 to R.id.sample_custom_iv_star_5,
    )
    starBindings.forEachIndexed { index, (cellId, iconId) ->
        val starNumber = index + 1
        val isFilled = starNumber <= state.selectedStars
        rootView.findViewById<FrameLayout>(cellId)?.apply {
            contentDescription = state.starContentDescriptions.getOrNull(index)
                ?.takeIf { label -> label.isNotBlank() }
                ?: "$starNumber / ${RateDialogContent.MAX_STARS}"
            setOnClickListener { actions.onSelectStars(starNumber) }
        }
        rootView.findViewById<ImageView>(iconId)?.apply {
            if (isFilled) {
                setImageResource(RateR.drawable.pandakit_ic_star_filled)
                imageTintList = null
            } else {
                setImageResource(RateR.drawable.pandakit_ic_star_outline)
                imageTintList = ColorStateList.valueOf(XML_STAR_OUTLINE_TINT)
            }
        }
    }
}

@Composable
internal fun CustomComposeRateSheet(
    state: RateUiState,
    actions: RateUiActions,
    modifier: Modifier = Modifier,
) {
    val sheetShape = RoundedCornerShape(24.dp)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(sheetShape)
            .background(ComposeSheetSurface)
            .border(width = 1.dp, color = ComposeVioletBorder, shape = sheetShape)
            .padding(22.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        PillBadge(
            label = "CUSTOM COMPOSE OVERRIDE",
            textColor = ComposeVioletLabel,
            backgroundColor = ComposeVioletSubtle,
            borderColor = ComposeVioletBorder,
        )
        BasicText(
            text = state.title,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            style = TextStyle(color = TextPrimary, fontSize = 19.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center),
        )
        BasicText(
            text = state.description,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
            style = TextStyle(color = TextSecondary, fontSize = 13.sp, lineHeight = 18.sp, textAlign = TextAlign.Center),
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(ButtonCornerShape)
                .background(ComposeSheetElevated)
                .border(width = 0.5.dp, color = SubtleBorderColor, shape = ButtonCornerShape)
                .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            for (starNumber in RateDialogContent.MIN_STARS..RateDialogContent.MAX_STARS) {
                val isStarSelected = starNumber <= state.selectedStars
                val resolvedStarDescription = state.starContentDescriptions.getOrNull(starNumber - 1)
                    ?.takeIf { label -> label.isNotBlank() }
                    ?: "$starNumber / ${RateDialogContent.MAX_STARS}"
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .semantics {
                            contentDescription = resolvedStarDescription
                            selected = isStarSelected
                        }
                        .clickable(role = Role.Button) { actions.onSelectStars(starNumber) },
                    contentAlignment = Alignment.Center,
                ) {
                    ComposeStarVector(isFilled = isStarSelected, modifier = Modifier.size(28.dp))
                }
            }
        }
        BasicText(
            text = state.starStatusLabel,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = TextStyle(color = ComposeVioletLabel, fontSize = 12.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Medium),
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clip(ButtonCornerShape)
                .background(if (state.isSubmitEnabled) ComposeVioletAccent else ComposeSheetElevated)
                .clickable(enabled = state.isSubmitEnabled, role = Role.Button, onClick = actions.onSubmitClick)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            contentAlignment = Alignment.Center,
        ) {
            BasicText(
                text = state.rateButtonText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = TextStyle(
                    color = if (state.isSubmitEnabled) TextOnPrimary else TextMuted,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                ),
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clip(ButtonCornerShape)
                .background(ComposeSheetElevated)
                .border(width = 0.5.dp, color = SubtleBorderColor, shape = ButtonCornerShape)
                .clickable(role = Role.Button, onClick = actions.onCancelClick)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            contentAlignment = Alignment.Center,
        ) {
            BasicText(
                text = state.cancelButtonText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = TextStyle(color = TextSecondary, fontSize = 13.sp, fontWeight = FontWeight.Medium),
            )
        }
    }
}

@Composable
internal fun CustomComposeLockscreenReminder(
    model: ReminderUiModel,
    actions: ReminderUiActions,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(ComposeLockTop, ComposeLockMid, ComposeLockBottom))),
    ) {
        model.backgroundBitmap?.takeIf { bitmap -> !bitmap.isRecycled }?.let { backdropBitmap ->
            val composeBackdrop = remember(backdropBitmap) { backdropBitmap.asImageBitmap() }
            Image(
                bitmap = composeBackdrop,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                alpha = BACKDROP_IMAGE_ALPHA,
                modifier = Modifier.fillMaxSize(),
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 20.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    PillBadge(
                        label = "COMPOSE LOCKSCREEN OVERRIDE",
                        textColor = EmeraldGreen,
                        backgroundColor = EmeraldSubtle,
                        borderColor = EmeraldBorder,
                    )
                    BasicText(
                        text = model.formattedDate.ifBlank { model.hostAppName },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = TextStyle(color = TextSecondary, fontSize = 13.sp, fontFamily = FontFamily.Monospace),
                    )
                }
                Box(
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(CircleShape)
                        .background(SlateSurface)
                        .border(width = 0.5.dp, color = SubtleBorderColor, shape = CircleShape)
                        .clickable(role = Role.Button, onClick = actions.onDismissClick)
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    BasicText(text = "Close", style = TextStyle(color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold))
                }
            }

            SlateCard(backgroundColor = SlateSurface, borderColor = EmeraldBorder) {
                BasicText(
                    text = model.hostAppName.ifBlank { "Panda Kit" }.uppercase(),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = TextStyle(color = EmeraldGreen, fontSize = 11.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace),
                )
                BasicText(
                    text = model.title,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    style = TextStyle(color = TextPrimary, fontSize = 22.sp, fontWeight = FontWeight.Bold),
                )
                BasicText(
                    text = model.content,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis,
                    style = TextStyle(color = TextSecondary, fontSize = 14.sp, lineHeight = 20.sp),
                )
                model.heroBitmap?.takeIf { bitmap -> !bitmap.isRecycled }?.let { heroBitmap ->
                    val composeHero = remember(heroBitmap) { heroBitmap.asImageBitmap() }
                    Image(
                        bitmap = composeHero,
                        contentDescription = model.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(160.dp)
                            .clip(ButtonCornerShape),
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .clip(ButtonCornerShape)
                        .background(EmeraldGreen)
                        .clickable(role = Role.Button, onClick = actions.onOpenClick)
                        .padding(horizontal = 18.dp, vertical = 14.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    BasicText(
                        text = model.buttonText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = TextStyle(color = EmeraldDarkText, fontSize = 15.sp, fontWeight = FontWeight.Bold),
                    )
                }
            }
        }
    }
}

@Composable
private fun ComposeStarVector(
    isFilled: Boolean,
    modifier: Modifier = Modifier,
) {
    val starPath = remember { Path() }
    Canvas(modifier = modifier) {
        val outerRadius = size.minDimension / 2f
        val innerRadius = outerRadius * INNER_STAR_RADIUS_RATIO
        val centerX = size.width / 2f
        val centerY = size.height / 2f
        val stepDegrees = FULL_CIRCLE_DEGREES / (STAR_POINTS * 2)
        starPath.reset()
        for (vertexIndex in 0 until STAR_POINTS * 2) {
            val radius = if (vertexIndex % 2 == 0) outerRadius else innerRadius
            val angleRadians = (START_ANGLE_DEGREES + vertexIndex * stepDegrees) * DEGREES_TO_RADIANS
            val pointX = centerX + (radius * cos(angleRadians)).toFloat()
            val pointY = centerY + (radius * sin(angleRadians)).toFloat()
            if (vertexIndex == 0) starPath.moveTo(pointX, pointY) else starPath.lineTo(pointX, pointY)
        }
        starPath.close()
        if (isFilled) {
            drawPath(path = starPath, color = ComposeGoldStar)
        } else {
            drawPath(path = starPath, color = TextMuted, style = Stroke(width = 2.dp.toPx()))
        }
    }
}

private fun createRoundedShape(
    context: Context,
    fillColor: Int,
    strokeColor: Int,
    cornerDp: Float,
): GradientDrawable = GradientDrawable().apply {
    shape = GradientDrawable.RECTANGLE
    cornerRadius = dpToPx(context, cornerDp)
    setColor(fillColor)
    setStroke(dpToPx(context, BORDER_WIDTH_DP).toInt().coerceAtLeast(1), strokeColor)
}

private fun dpToPx(context: Context, dpValue: Float): Float =
    TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, dpValue, context.resources.displayMetrics)
