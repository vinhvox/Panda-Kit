package com.panda.kit.rate.compose

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.panda.kit.rate.R
import com.panda.kit.rate.RateDialogContent
import com.panda.kit.rate.RateUiActions
import com.panda.kit.rate.RateUiState

internal object PandaRateComposeComponents {
    private const val STAR_INDEX_OFFSET: Int = 1

    @Composable
    internal fun DefaultHeaderSection(
        state: RateUiState,
        colors: RateComposeColors,
    ) {
        val context = LocalContext.current
        LocalConfiguration.current
        val density = LocalDensity.current
        val shouldRenderCustomLogo = state.logoResId != PandaRateComposeTokens.NO_RESOURCE_ID &&
            state.logoDrawable != null
        val targetLogoPx = with(density) { PandaRateComposeTokens.CUSTOM_LOGO_SIZE.roundToPx() }
        val customLogoBitmap = remember(shouldRenderCustomLogo, state.logoDrawable, state.logoResId, targetLogoPx) {
            if (shouldRenderCustomLogo) {
                PandaRateComposeTokens.renderLogoBitmapSafely(
                    context = context,
                    logoDrawable = state.logoDrawable,
                    logoResId = state.logoResId,
                    targetSizePx = targetLogoPx,
                )
            } else {
                null
            }
        }
        val resolvedFaceResId = if (state.emotionDrawableResId != PandaRateComposeTokens.NO_RESOURCE_ID) {
            state.emotionDrawableResId
        } else {
            PandaRateComposeTokens.resolveFaceDrawableForStars(state.selectedStars)
        }
        val resolvedTitle = state.title.ifBlank {
            PandaRateComposeTokens.resolveDynamicTitle(
                context = context,
                selectedStars = state.selectedStars,
                appName = state.appName,
            )
        }

        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (customLogoBitmap != null) {
                val resolvedLogoDescription = state.logoContentDescription.ifBlank {
                    context.getString(R.string.pandakit_rate_logo_cd)
                }
                Image(
                    bitmap = customLogoBitmap,
                    contentDescription = resolvedLogoDescription,
                    modifier = Modifier.size(PandaRateComposeTokens.CUSTOM_LOGO_SIZE),
                    contentScale = ContentScale.Fit,
                )
            } else {
                Image(
                    painter = painterResource(id = resolvedFaceResId),
                    contentDescription = state.starStatusLabel.takeIf { label -> label.isNotBlank() },
                    modifier = Modifier.size(
                        width = PandaRateComposeTokens.EMOTICON_WIDTH,
                        height = PandaRateComposeTokens.EMOTICON_HEIGHT,
                    ),
                    contentScale = ContentScale.Fit,
                )
            }

            Spacer(modifier = Modifier.height(PandaRateComposeTokens.HEADER_TO_TITLE_SPACING))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = PandaRateComposeTokens.TITLE_MIN_HEIGHT)
                    .padding(horizontal = PandaRateComposeTokens.TITLE_HORIZONTAL_PADDING),
                contentAlignment = Alignment.Center,
            ) {
                BasicText(
                    text = resolvedTitle,
                    modifier = Modifier.fillMaxWidth(),
                    style = TextStyle(
                        color = colors.titleText,
                        fontSize = PandaRateComposeTokens.TITLE_FONT_SIZE,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center,
                        lineHeight = PandaRateComposeTokens.TITLE_LINE_HEIGHT,
                    ),
                    maxLines = PandaRateComposeTokens.TITLE_MAX_LINES,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (state.description.isNotBlank()) {
                Spacer(modifier = Modifier.height(PandaRateComposeTokens.TITLE_TO_HINT_SPACING))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            start = PandaRateComposeTokens.INNER_CONTENT_INSET,
                            end = PandaRateComposeTokens.INNER_CONTENT_INSET + PandaRateComposeTokens.BEST_HINT_END_PADDING,
                        ),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.Top,
                ) {
                    BasicText(
                        text = state.description,
                        modifier = Modifier.weight(weight = 1f, fill = false),
                        style = TextStyle(
                            color = colors.hintText,
                            fontSize = PandaRateComposeTokens.HINT_FONT_SIZE,
                            fontWeight = FontWeight.Normal,
                            textAlign = TextAlign.End,
                            lineHeight = PandaRateComposeTokens.HINT_LINE_HEIGHT,
                        ),
                        maxLines = PandaRateComposeTokens.HINT_MAX_LINES,
                        overflow = TextOverflow.Ellipsis,
                    )

                    Spacer(modifier = Modifier.width(PandaRateComposeTokens.BEST_HINT_TO_ARROW_SPACING))

                    Image(
                        painter = painterResource(id = R.drawable.pandakit_ic_rate_best_arrow),
                        contentDescription = null,
                        modifier = Modifier
                            .padding(top = PandaRateComposeTokens.BEST_ARROW_TOP_OFFSET)
                            .size(
                                width = PandaRateComposeTokens.BEST_ARROW_WIDTH,
                                height = PandaRateComposeTokens.BEST_ARROW_HEIGHT,
                            ),
                        contentScale = ContentScale.Fit,
                    )
                }
            }
        }
    }

    @Composable
    internal fun DefaultStarsSection(
        state: RateUiState,
        colors: RateComposeColors,
        onSelectStars: (Int) -> Unit,
    ) {
        val context = LocalContext.current
        LocalConfiguration.current

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = PandaRateComposeTokens.INNER_CONTENT_INSET),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            for (starNumber in RateDialogContent.MIN_STARS..RateDialogContent.MAX_STARS) {
                val isStarFilled = starNumber <= state.selectedStars
                val starDescription = state.starContentDescriptions
                    .getOrNull(starNumber - STAR_INDEX_OFFSET)
                    ?.takeIf { label -> label.isNotBlank() }
                    ?: context.getString(R.string.pandakit_rate_star_cd, starNumber)
                val animatedScale by animateFloatAsState(
                    targetValue = if (isStarFilled) {
                        PandaRateComposeTokens.SELECTED_STAR_SCALE
                    } else {
                        PandaRateComposeTokens.UNSELECTED_STAR_SCALE
                    },
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessMediumLow,
                    ),
                    label = "star_scale",
                )

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = PandaRateComposeTokens.MIN_TOUCH_TARGET_SIZE)
                        .clip(RoundedCornerShape(PandaRateComposeTokens.STAR_TOUCH_RADIUS))
                        .clickable(
                            role = Role.Button,
                            onClick = { onSelectStars(starNumber) },
                        )
                        .semantics {
                            contentDescription = starDescription
                            selected = isStarFilled
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    VectorStarIcon(
                        isFilled = isStarFilled,
                        filledColor = colors.starFilled,
                        outlineColor = colors.starOutline,
                        scale = animatedScale,
                    )
                }
            }
        }
    }

    @Composable
    private fun VectorStarIcon(
        isFilled: Boolean,
        filledColor: Color,
        outlineColor: Color,
        scale: Float,
    ) {
        val cachedPath = remember { Path() }
        Box(
            modifier = Modifier
                .size(PandaRateComposeTokens.STAR_ICON_SIZE)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .drawWithCache {
                    PandaRateComposeTokens.buildStarPath(
                        targetPath = cachedPath,
                        widthPx = size.width,
                        heightPx = size.height,
                    )
                    val strokeWidthPx = PandaRateComposeTokens.STAR_STROKE_DP.dp.toPx()
                    val strokeStyle = Stroke(
                        width = strokeWidthPx,
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round,
                    )
                    val fillJoinStyle = Stroke(
                        width = strokeWidthPx * 0.8f,
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round,
                    )
                    onDrawBehind {
                        if (isFilled) {
                            drawPath(path = cachedPath, color = filledColor, style = Fill)
                            drawPath(path = cachedPath, color = filledColor, style = fillJoinStyle)
                        } else {
                            drawPath(path = cachedPath, color = outlineColor, style = strokeStyle)
                        }
                    }
                },
        )
    }

    @Composable
    internal fun DefaultButtonsSection(
        state: RateUiState,
        actions: RateUiActions,
        colors: RateComposeColors,
    ) {
        val context = LocalContext.current
        LocalConfiguration.current
        val resolvedRateButtonText = state.rateButtonText.ifBlank {
            PandaRateComposeTokens.resolveDynamicCtaText(
                context = context,
                selectedStars = state.selectedStars,
            )
        }
        val ctaBrush = remember(colors, state.isSubmitEnabled) {
            if (state.isSubmitEnabled) {
                Brush.horizontalGradient(
                    colors = listOf(
                        colors.ctaGradientStart,
                        colors.ctaGradientMiddle,
                        colors.ctaGradientEnd,
                    ),
                )
            } else {
                SolidColor(colors.ctaDisabledBackground)
            }
        }
        val buttonAlpha = if (state.isSubmitEnabled) {
            PandaRateComposeTokens.ENABLED_BUTTON_ALPHA
        } else {
            PandaRateComposeTokens.DISABLED_BUTTON_ALPHA
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = PandaRateComposeTokens.INNER_CONTENT_INSET)
                .heightIn(min = PandaRateComposeTokens.MIN_TOUCH_TARGET_SIZE)
                .clickable(
                    enabled = state.isSubmitEnabled,
                    role = Role.Button,
                    onClick = actions.onSubmitClick,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(PandaRateComposeTokens.CTA_VISUAL_HEIGHT)
                    .alpha(buttonAlpha)
                    .clip(CircleShape)
                    .background(brush = ctaBrush, shape = CircleShape)
                    .padding(horizontal = PandaRateComposeTokens.CTA_HORIZONTAL_PADDING),
                contentAlignment = Alignment.Center,
            ) {
                BasicText(
                    text = resolvedRateButtonText,
                    style = TextStyle(
                        color = colors.ctaText,
                        fontSize = PandaRateComposeTokens.CTA_FONT_SIZE,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center,
                    ),
                    maxLines = PandaRateComposeTokens.CTA_MAX_LINES,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }

    @Composable
    internal fun FloatingCloseButton(
        state: RateUiState,
        onCloseClick: () -> Unit,
        colors: RateComposeColors,
    ) {
        val context = LocalContext.current
        LocalConfiguration.current
        val resolvedCloseDescription = state.closeContentDescription.ifBlank {
            context.getString(R.string.pandakit_rate_close_cd)
        }

        Box(
            modifier = Modifier
                .size(PandaRateComposeTokens.MIN_TOUCH_TARGET_SIZE)
                .clip(CircleShape)
                .clickable(
                    role = Role.Button,
                    onClick = onCloseClick,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(PandaRateComposeTokens.CLOSE_CIRCLE_SIZE)
                    .clip(CircleShape)
                    .background(colors.closeButtonSurface),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    painter = painterResource(id = R.drawable.pandakit_ic_rate_close),
                    contentDescription = resolvedCloseDescription,
                    modifier = Modifier.size(PandaRateComposeTokens.CLOSE_ICON_SIZE),
                    contentScale = ContentScale.Fit,
                )
            }
        }
    }
}
