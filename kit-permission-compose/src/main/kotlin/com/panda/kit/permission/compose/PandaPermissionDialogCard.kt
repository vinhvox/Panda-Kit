package com.panda.kit.permission.compose

import android.os.SystemClock
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.panda.kit.permission.PermissionUiActions
import com.panda.kit.permission.PermissionUiState

private const val COMPOSE_ACTION_DEBOUNCE_MILLIS: Long = 400L
private const val UNSET_ELAPSED_MILLIS: Long = 0L
private const val SHIELD_HALO_RADIUS_RATIO: Float = 0.48f
private const val CHECK_START_X_RATIO: Float = 0.36f
private const val CHECK_START_Y_RATIO: Float = 0.50f
private const val CHECK_MID_X_RATIO: Float = 0.46f
private const val CHECK_MID_Y_RATIO: Float = 0.60f
private const val CHECK_END_X_RATIO: Float = 0.65f
private const val CHECK_END_Y_RATIO: Float = 0.40f
private const val STEP_ITEM_MAX_LINES: Int = 3

@Composable
public fun PandaPermissionDialogCard(
    state: PermissionUiState,
    actions: PermissionUiActions,
    modifier: Modifier = Modifier,
) {
    val colors = PandaPermissionComposeTokens.resolveColors()
    val visibleSteps = remember(state.stepItems) {
        state.stepItems.filter { stepItem -> stepItem.isNotBlank() }
    }
    var lastActionElapsedMillis by remember { mutableLongStateOf(UNSET_ELAPSED_MILLIS) }
    val runDebouncedAction: (() -> Unit) -> Unit = { callback ->
        val now = SystemClock.elapsedRealtime()
        if (now - lastActionElapsedMillis >= COMPOSE_ACTION_DEBOUNCE_MILLIS) {
            lastActionElapsedMillis = now
            callback()
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(PandaPermissionComposeTokens.CARD_SHAPE)
            .background(colors.surface)
            .border(
                width = PandaPermissionComposeTokens.HAIRLINE_BORDER_WIDTH,
                color = colors.border,
                shape = PandaPermissionComposeTokens.CARD_SHAPE,
            )
            .verticalScroll(rememberScrollState())
            .padding(
                start = 24.dp,
                top = 24.dp,
                end = 24.dp,
                bottom = 20.dp,
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        ShieldHeaderIcon(
            contentDescription = state.iconContentDescription,
            colors = colors,
        )

        if (state.badgeText.isNotBlank()) {
            Spacer(modifier = Modifier.height(14.dp))
            BadgePill(
                text = state.badgeText,
                colors = colors,
            )
        }

        if (state.title.isNotBlank()) {
            Spacer(modifier = Modifier.height(14.dp))
            BasicText(
                text = state.title,
                style = TextStyle(
                    color = colors.textPrimary,
                    fontSize = PandaPermissionComposeTokens.TITLE_FONT_SIZE,
                    lineHeight = PandaPermissionComposeTokens.TITLE_LINE_HEIGHT,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                ),
            )
        }

        if (state.description.isNotBlank()) {
            Spacer(modifier = Modifier.height(8.dp))
            BasicText(
                text = state.description,
                style = TextStyle(
                    color = colors.textSecondary,
                    fontSize = PandaPermissionComposeTokens.DESCRIPTION_FONT_SIZE,
                    lineHeight = PandaPermissionComposeTokens.DESCRIPTION_LINE_HEIGHT,
                    fontWeight = FontWeight.Normal,
                    textAlign = TextAlign.Center,
                ),
            )
        }

        if (visibleSteps.isNotEmpty()) {
            Spacer(modifier = Modifier.height(18.dp))
            StepsBox(
                headerText = state.stepsHeaderText,
                steps = visibleSteps,
                colors = colors,
            )
        }

        Spacer(modifier = Modifier.height(22.dp))

        PrimaryActionButton(
            text = state.confirmButtonText,
            colors = colors,
            onClick = { runDebouncedAction(actions.onConfirmClick) },
        )

        if (state.isCancelable && state.cancelButtonText.isNotBlank()) {
            Spacer(modifier = Modifier.height(10.dp))
            SecondaryActionButton(
                text = state.cancelButtonText,
                colors = colors,
                onClick = { runDebouncedAction(actions.onCancelClick) },
            )
        }
    }
}

@Composable
private fun ShieldHeaderIcon(
    contentDescription: String,
    colors: PermissionComposeColors,
) {
    val semanticsModifier = if (contentDescription.isNotBlank()) {
        Modifier.semantics {
            this.contentDescription = contentDescription
        }
    } else {
        Modifier
    }

    Box(
        modifier = semanticsModifier
            .size(PandaPermissionComposeTokens.ICON_FRAME_SIZE)
            .clip(PandaPermissionComposeTokens.ICON_FRAME_SHAPE)
            .background(colors.iconFrame),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(PandaPermissionComposeTokens.SHIELD_CANVAS_SIZE)
                .drawWithCache {
                    val shieldPath = Path()
                    PandaPermissionComposeTokens.buildShieldPath(
                        targetPath = shieldPath,
                        widthPx = size.width,
                        heightPx = size.height,
                    )
                    val checkPath = Path().apply {
                        moveTo(
                            x = size.width * CHECK_START_X_RATIO,
                            y = size.height * CHECK_START_Y_RATIO,
                        )
                        lineTo(
                            x = size.width * CHECK_MID_X_RATIO,
                            y = size.height * CHECK_MID_Y_RATIO,
                        )
                        lineTo(
                            x = size.width * CHECK_END_X_RATIO,
                            y = size.height * CHECK_END_Y_RATIO,
                        )
                    }
                    val stroke = Stroke(
                        width = PandaPermissionComposeTokens.SHIELD_STROKE_DP.dp.toPx(),
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round,
                    )
                    val haloCenter = Offset(x = size.width / 2f, y = size.height / 2f)
                    val haloRadius = size.minDimension * SHIELD_HALO_RADIUS_RATIO

                    onDrawBehind {
                        drawCircle(
                            color = colors.iconHalo,
                            radius = haloRadius,
                            center = haloCenter,
                        )
                        drawPath(
                            path = shieldPath,
                            color = colors.iconAccent,
                            style = stroke,
                        )
                        drawPath(
                            path = checkPath,
                            color = colors.iconAccent,
                            style = stroke,
                        )
                    }
                },
        )
    }
}

@Composable
private fun BadgePill(
    text: String,
    colors: PermissionComposeColors,
) {
    Row(
        modifier = Modifier
            .clip(PandaPermissionComposeTokens.BADGE_SHAPE)
            .background(colors.badgeBg)
            .border(
                width = PandaPermissionComposeTokens.HAIRLINE_BORDER_WIDTH,
                color = colors.badgeBorder,
                shape = PandaPermissionComposeTokens.BADGE_SHAPE,
            )
            .padding(horizontal = 12.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier = Modifier
                .size(PandaPermissionComposeTokens.BADGE_DOT_SIZE)
                .clip(PandaPermissionComposeTokens.BADGE_SHAPE)
                .background(colors.badgeDot),
        )
        Spacer(modifier = Modifier.width(6.dp))
        BasicText(
            text = text,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = TextStyle(
                color = colors.badgeText,
                fontSize = PandaPermissionComposeTokens.BADGE_FONT_SIZE,
                fontWeight = FontWeight.Medium,
            ),
        )
    }
}

@Composable
private fun StepsBox(
    headerText: String,
    steps: List<String>,
    colors: PermissionComposeColors,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(PandaPermissionComposeTokens.STEPS_BOX_SHAPE)
            .background(colors.stepsBoxBg)
            .border(
                width = PandaPermissionComposeTokens.HAIRLINE_BORDER_WIDTH,
                color = colors.border,
                shape = PandaPermissionComposeTokens.STEPS_BOX_SHAPE,
            )
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (headerText.isNotBlank()) {
            BasicText(
                text = headerText,
                style = TextStyle(
                    color = colors.stepsHeaderText,
                    fontSize = PandaPermissionComposeTokens.STEPS_HEADER_FONT_SIZE,
                    fontWeight = FontWeight.SemiBold,
                ),
            )
        }

        steps.forEachIndexed { index, stepText ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
            ) {
                Box(
                    modifier = Modifier
                        .size(PandaPermissionComposeTokens.STEP_NUMBER_SIZE)
                        .clip(PandaPermissionComposeTokens.STEP_NUMBER_SHAPE)
                        .background(colors.stepBadgeBg),
                    contentAlignment = Alignment.Center,
                ) {
                    BasicText(
                        text = (index + 1).toString(),
                        maxLines = 1,
                        style = TextStyle(
                            color = colors.stepBadgeText,
                            fontSize = PandaPermissionComposeTokens.STEP_NUMBER_FONT_SIZE,
                            fontWeight = FontWeight.Bold,
                        ),
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                BasicText(
                    text = stepText,
                    modifier = Modifier.weight(1f),
                    maxLines = STEP_ITEM_MAX_LINES,
                    overflow = TextOverflow.Ellipsis,
                    style = TextStyle(
                        color = colors.stepsItemText,
                        fontSize = PandaPermissionComposeTokens.STEP_ITEM_FONT_SIZE,
                        lineHeight = PandaPermissionComposeTokens.STEP_ITEM_LINE_HEIGHT,
                        fontWeight = FontWeight.Normal,
                    ),
                )
            }
        }
    }
}

@Composable
private fun PrimaryActionButton(
    text: String,
    colors: PermissionComposeColors,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = PandaPermissionComposeTokens.MIN_TOUCH_TARGET_SIZE)
            .clip(PandaPermissionComposeTokens.BUTTON_SHAPE)
            .background(colors.primaryButtonBg)
            .clickable(
                role = Role.Button,
                onClick = onClick,
            )
            .padding(horizontal = 16.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = text,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = TextStyle(
                color = colors.primaryButtonText,
                fontSize = PandaPermissionComposeTokens.BUTTON_FONT_SIZE,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
            ),
        )
    }
}

@Composable
private fun SecondaryActionButton(
    text: String,
    colors: PermissionComposeColors,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = PandaPermissionComposeTokens.MIN_TOUCH_TARGET_SIZE)
            .clip(PandaPermissionComposeTokens.BUTTON_SHAPE)
            .background(colors.secondaryButtonBg)
            .clickable(
                role = Role.Button,
                onClick = onClick,
            )
            .padding(horizontal = 16.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = text,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = TextStyle(
                color = colors.secondaryButtonText,
                fontSize = PandaPermissionComposeTokens.BUTTON_FONT_SIZE,
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.Center,
            ),
        )
    }
}
