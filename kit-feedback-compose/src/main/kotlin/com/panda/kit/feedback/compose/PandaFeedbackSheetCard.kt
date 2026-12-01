package com.panda.kit.feedback.compose

import android.os.SystemClock
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.panda.kit.feedback.FeedbackReasonChipUiModel
import com.panda.kit.feedback.FeedbackUiActions
import com.panda.kit.feedback.FeedbackUiState

private const val COMPOSE_ACTION_DEBOUNCE_MILLIS: Long = 400L
private const val UNSET_ELAPSED_MILLIS: Long = 0L
private const val BUBBLE_HALO_RADIUS_RATIO: Float = 0.48f
private const val BUBBLE_LINE_START_X_RATIO: Float = 0.30f
private const val BUBBLE_TOP_LINE_END_X_RATIO: Float = 0.70f
private const val BUBBLE_BOTTOM_LINE_END_X_RATIO: Float = 0.56f
private const val BUBBLE_TOP_LINE_Y_RATIO: Float = 0.38f
private const val BUBBLE_BOTTOM_LINE_Y_RATIO: Float = 0.52f
private const val DEVICE_SUMMARY_MAX_LINES: Int = 2

@OptIn(ExperimentalLayoutApi::class)
@Composable
public fun PandaFeedbackSheetCard(
    state: FeedbackUiState,
    actions: FeedbackUiActions,
    modifier: Modifier = Modifier,
) {
    val colors = PandaFeedbackComposeTokens.resolveColors()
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
            .clip(PandaFeedbackComposeTokens.CARD_SHAPE)
            .background(colors.surface)
            .border(
                width = PandaFeedbackComposeTokens.HAIRLINE_BORDER_WIDTH,
                color = colors.border,
                shape = PandaFeedbackComposeTokens.CARD_SHAPE,
            )
            .verticalScroll(rememberScrollState())
            .padding(
                start = 20.dp,
                top = 12.dp,
                end = 20.dp,
                bottom = 20.dp,
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .width(PandaFeedbackComposeTokens.HANDLE_WIDTH)
                .height(PandaFeedbackComposeTokens.HANDLE_HEIGHT)
                .clip(PandaFeedbackComposeTokens.HANDLE_SHAPE)
                .background(colors.handleColor),
        )

        Spacer(modifier = Modifier.height(16.dp))

        FeedbackHeaderIcon(
            contentDescription = state.iconContentDescription,
            colors = colors,
        )

        if (state.badgeText.isNotBlank()) {
            Spacer(modifier = Modifier.height(12.dp))
            FeedbackBadgePill(
                text = state.badgeText,
                colors = colors,
            )
        }

        if (state.title.isNotBlank()) {
            Spacer(modifier = Modifier.height(12.dp))
            BasicText(
                text = state.title,
                style = TextStyle(
                    color = colors.textPrimary,
                    fontSize = PandaFeedbackComposeTokens.TITLE_FONT_SIZE,
                    lineHeight = PandaFeedbackComposeTokens.TITLE_LINE_HEIGHT,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                ),
            )
        }

        if (state.description.isNotBlank()) {
            Spacer(modifier = Modifier.height(6.dp))
            BasicText(
                text = state.description,
                style = TextStyle(
                    color = colors.textSecondary,
                    fontSize = PandaFeedbackComposeTokens.DESCRIPTION_FONT_SIZE,
                    lineHeight = PandaFeedbackComposeTokens.DESCRIPTION_LINE_HEIGHT,
                    fontWeight = FontWeight.Normal,
                    textAlign = TextAlign.Center,
                ),
            )
        }

        if (state.reasons.isNotEmpty()) {
            Spacer(modifier = Modifier.height(18.dp))
            FeedbackReasonSection(
                sectionLabel = state.reasonSectionLabel,
                reasons = state.reasons,
                colors = colors,
                onToggleReason = actions.onToggleReason,
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        FeedbackMessageInput(
            message = state.message,
            hint = state.messageHint,
            charCountLabel = state.charCountLabel,
            maxMessageLength = state.maxMessageLength,
            colors = colors,
            onMessageChanged = actions.onMessageChanged,
        )

        if (state.showDeviceInfoToggle) {
            Spacer(modifier = Modifier.height(14.dp))
            DeviceDiagnosticsRow(
                label = state.deviceInfoLabel,
                summaryLine = state.deviceSummaryLine,
                checked = state.includeDeviceInfo,
                colors = colors,
                onToggle = { actions.onToggleDeviceInfo(!state.includeDeviceInfo) },
            )
        }

        Spacer(modifier = Modifier.height(20.dp))

        PrimarySubmitButton(
            text = state.submitButtonText,
            enabled = state.isSubmitEnabled,
            colors = colors,
            onClick = { runDebouncedAction(actions.onSubmitClick) },
        )

        if (state.isCancelable && state.cancelButtonText.isNotBlank()) {
            Spacer(modifier = Modifier.height(10.dp))
            SecondaryCancelButton(
                text = state.cancelButtonText,
                colors = colors,
                onClick = { runDebouncedAction(actions.onCancelClick) },
            )
        }
    }
}

@Composable
private fun FeedbackHeaderIcon(
    contentDescription: String,
    colors: FeedbackComposeColors,
) {
    Box(
        modifier = Modifier
            .size(PandaFeedbackComposeTokens.ICON_FRAME_SIZE)
            .clip(PandaFeedbackComposeTokens.ICON_FRAME_SHAPE)
            .background(colors.iconFrame)
            .semantics {
                if (contentDescription.isNotBlank()) {
                    this.contentDescription = contentDescription
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(PandaFeedbackComposeTokens.BUBBLE_CANVAS_SIZE)
                .drawWithCache {
                    val bubblePath = Path()
                    PandaFeedbackComposeTokens.buildFeedbackBubblePath(
                        targetPath = bubblePath,
                        widthPx = size.width,
                        heightPx = size.height,
                    )
                    val strokeStyle = Stroke(
                        width = PandaFeedbackComposeTokens.BUBBLE_STROKE_DP.dp.toPx(),
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round,
                    )
                    val haloRadius = size.minDimension * BUBBLE_HALO_RADIUS_RATIO
                    val lineStartX = size.width * BUBBLE_LINE_START_X_RATIO
                    val topLineEndX = size.width * BUBBLE_TOP_LINE_END_X_RATIO
                    val bottomLineEndX = size.width * BUBBLE_BOTTOM_LINE_END_X_RATIO
                    val topLineY = size.height * BUBBLE_TOP_LINE_Y_RATIO
                    val bottomLineY = size.height * BUBBLE_BOTTOM_LINE_Y_RATIO
                    val lineStrokePx = PandaFeedbackComposeTokens.BUBBLE_STROKE_DP.dp.toPx()

                    onDrawBehind {
                        drawCircle(
                            color = colors.iconHalo,
                            radius = haloRadius,
                        )
                        drawPath(
                            path = bubblePath,
                            color = colors.iconAccent,
                            style = strokeStyle,
                        )
                        drawLine(
                            color = colors.iconAccent,
                            start = Offset(lineStartX, topLineY),
                            end = Offset(topLineEndX, topLineY),
                            strokeWidth = lineStrokePx,
                            cap = StrokeCap.Round,
                        )
                        drawLine(
                            color = colors.iconAccent,
                            start = Offset(lineStartX, bottomLineY),
                            end = Offset(bottomLineEndX, bottomLineY),
                            strokeWidth = lineStrokePx,
                            cap = StrokeCap.Round,
                        )
                    }
                },
        )
    }
}

@Composable
private fun FeedbackBadgePill(
    text: String,
    colors: FeedbackComposeColors,
) {
    Row(
        modifier = Modifier
            .clip(PandaFeedbackComposeTokens.BADGE_SHAPE)
            .background(colors.badgeBg)
            .border(
                width = PandaFeedbackComposeTokens.HAIRLINE_BORDER_WIDTH,
                color = colors.badgeBorder,
                shape = PandaFeedbackComposeTokens.BADGE_SHAPE,
            )
            .padding(horizontal = 12.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(PandaFeedbackComposeTokens.BADGE_DOT_SIZE)
                .clip(PandaFeedbackComposeTokens.BADGE_SHAPE)
                .background(colors.badgeDot),
        )
        Spacer(modifier = Modifier.width(6.dp))
        BasicText(
            text = text,
            style = TextStyle(
                color = colors.badgeText,
                fontSize = PandaFeedbackComposeTokens.BADGE_FONT_SIZE,
                fontWeight = FontWeight.SemiBold,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FeedbackReasonSection(
    sectionLabel: String,
    reasons: List<FeedbackReasonChipUiModel>,
    colors: FeedbackComposeColors,
    onToggleReason: (reasonId: String) -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.Start,
    ) {
        if (sectionLabel.isNotBlank()) {
            BasicText(
                text = sectionLabel,
                style = TextStyle(
                    color = colors.sectionLabelText,
                    fontSize = PandaFeedbackComposeTokens.SECTION_LABEL_FONT_SIZE,
                    fontWeight = FontWeight.SemiBold,
                ),
            )
            Spacer(modifier = Modifier.height(10.dp))
        }

        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            for (reason in reasons) {
                ReasonChip(
                    chip = reason,
                    colors = colors,
                    onClick = { onToggleReason(reason.id) },
                )
            }
        }
    }
}

@Composable
private fun ReasonChip(
    chip: FeedbackReasonChipUiModel,
    colors: FeedbackComposeColors,
    onClick: () -> Unit,
) {
    val backgroundColor = if (chip.isSelected) colors.chipSelectedBg else colors.chipUnselectedBg
    val borderColor = if (chip.isSelected) colors.chipSelectedBorder else colors.chipUnselectedBorder
    val borderWidth = if (chip.isSelected) {
        PandaFeedbackComposeTokens.CHIP_BORDER_WIDTH
    } else {
        PandaFeedbackComposeTokens.HAIRLINE_BORDER_WIDTH
    }
    val textColor = if (chip.isSelected) colors.chipSelectedText else colors.chipUnselectedText

    Box(
        modifier = Modifier
            .heightIn(min = PandaFeedbackComposeTokens.CHIP_MIN_HEIGHT)
            .clip(PandaFeedbackComposeTokens.CHIP_SHAPE)
            .background(backgroundColor)
            .border(
                width = borderWidth,
                color = borderColor,
                shape = PandaFeedbackComposeTokens.CHIP_SHAPE,
            )
            .semantics {
                selected = chip.isSelected
            }
            .clickable(
                role = Role.Checkbox,
                onClick = onClick,
            )
            .padding(horizontal = 14.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = chip.label,
            style = TextStyle(
                color = textColor,
                fontSize = PandaFeedbackComposeTokens.CHIP_FONT_SIZE,
                fontWeight = if (chip.isSelected) FontWeight.SemiBold else FontWeight.Medium,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun FeedbackMessageInput(
    message: String,
    hint: String,
    charCountLabel: String,
    maxMessageLength: Int,
    colors: FeedbackComposeColors,
    onMessageChanged: (String) -> Unit,
) {
    var isFocused by remember { mutableStateOf(false) }
    val borderColor = if (isFocused) colors.inputFocusedBorder else colors.inputBorder
    val borderWidth = if (isFocused) {
        PandaFeedbackComposeTokens.CHIP_BORDER_WIDTH
    } else {
        PandaFeedbackComposeTokens.HAIRLINE_BORDER_WIDTH
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(PandaFeedbackComposeTokens.INPUT_SHAPE)
            .background(colors.inputBg)
            .border(
                width = borderWidth,
                color = borderColor,
                shape = PandaFeedbackComposeTokens.INPUT_SHAPE,
            )
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        BasicTextField(
            value = message,
            onValueChange = { updated ->
                val bounded = if (maxMessageLength > 0 && updated.length > maxMessageLength) {
                    updated.take(maxMessageLength)
                } else {
                    updated
                }
                onMessageChanged(bounded)
            },
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = PandaFeedbackComposeTokens.INPUT_MIN_HEIGHT)
                .onFocusChanged { focusState ->
                    isFocused = focusState.isFocused
                },
            textStyle = TextStyle(
                color = colors.inputText,
                fontSize = PandaFeedbackComposeTokens.INPUT_FONT_SIZE,
                lineHeight = PandaFeedbackComposeTokens.INPUT_LINE_HEIGHT,
            ),
            cursorBrush = SolidColor(colors.iconAccent),
            decorationBox = { innerTextField ->
                Box(modifier = Modifier.fillMaxWidth()) {
                    if (message.isEmpty() && hint.isNotBlank()) {
                        BasicText(
                            text = hint,
                            style = TextStyle(
                                color = colors.inputHint,
                                fontSize = PandaFeedbackComposeTokens.INPUT_FONT_SIZE,
                                lineHeight = PandaFeedbackComposeTokens.INPUT_LINE_HEIGHT,
                            ),
                        )
                    }
                    innerTextField()
                }
            },
        )

        if (charCountLabel.isNotBlank()) {
            Spacer(modifier = Modifier.height(6.dp))
            BasicText(
                text = charCountLabel,
                modifier = Modifier.fillMaxWidth(),
                style = TextStyle(
                    color = colors.charCountText,
                    fontSize = PandaFeedbackComposeTokens.CHAR_COUNT_FONT_SIZE,
                    textAlign = TextAlign.End,
                ),
            )
        }
    }
}

@Composable
private fun DeviceDiagnosticsRow(
    label: String,
    summaryLine: String,
    checked: Boolean,
    colors: FeedbackComposeColors,
    onToggle: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = PandaFeedbackComposeTokens.MIN_TOUCH_TARGET_SIZE)
            .clip(PandaFeedbackComposeTokens.DEVICE_BOX_SHAPE)
            .background(colors.deviceBoxBg)
            .border(
                width = PandaFeedbackComposeTokens.HAIRLINE_BORDER_WIDTH,
                color = colors.deviceBoxBorder,
                shape = PandaFeedbackComposeTokens.DEVICE_BOX_SHAPE,
            )
            .clickable(
                role = Role.Switch,
                onClick = onToggle,
            )
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            if (label.isNotBlank()) {
                BasicText(
                    text = label,
                    style = TextStyle(
                        color = colors.textPrimary,
                        fontSize = PandaFeedbackComposeTokens.DEVICE_LABEL_FONT_SIZE,
                        fontWeight = FontWeight.Medium,
                    ),
                )
            }
            if (summaryLine.isNotBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                BasicText(
                    text = summaryLine,
                    style = TextStyle(
                        color = colors.textSecondary,
                        fontSize = PandaFeedbackComposeTokens.DEVICE_SUMMARY_FONT_SIZE,
                        lineHeight = PandaFeedbackComposeTokens.DEVICE_SUMMARY_LINE_HEIGHT,
                    ),
                    maxLines = DEVICE_SUMMARY_MAX_LINES,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Spacer(modifier = Modifier.width(12.dp))

        Box(
            modifier = Modifier
                .width(PandaFeedbackComposeTokens.TOGGLE_WIDTH)
                .height(PandaFeedbackComposeTokens.TOGGLE_HEIGHT)
                .clip(PandaFeedbackComposeTokens.TOGGLE_SHAPE)
                .background(if (checked) colors.toggleTrackOn else colors.toggleTrackOff)
                .padding(PandaFeedbackComposeTokens.TOGGLE_THUMB_PADDING),
            contentAlignment = if (checked) Alignment.CenterEnd else Alignment.CenterStart,
        ) {
            Box(
                modifier = Modifier
                    .size(PandaFeedbackComposeTokens.TOGGLE_THUMB_SIZE)
                    .clip(PandaFeedbackComposeTokens.TOGGLE_SHAPE)
                    .background(colors.toggleThumb),
            )
        }
    }
}

@Composable
private fun PrimarySubmitButton(
    text: String,
    enabled: Boolean,
    colors: FeedbackComposeColors,
    onClick: () -> Unit,
) {
    val contentAlpha = if (enabled) 1f else PandaFeedbackComposeTokens.DISABLED_CTA_ALPHA
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = PandaFeedbackComposeTokens.MIN_TOUCH_TARGET_SIZE)
            .alpha(contentAlpha)
            .clip(PandaFeedbackComposeTokens.BUTTON_SHAPE)
            .background(colors.primaryButtonBg)
            .clickable(
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(horizontal = 20.dp, vertical = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = text,
            style = TextStyle(
                color = colors.primaryButtonText,
                fontSize = PandaFeedbackComposeTokens.BUTTON_FONT_SIZE,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun SecondaryCancelButton(
    text: String,
    colors: FeedbackComposeColors,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = PandaFeedbackComposeTokens.MIN_TOUCH_TARGET_SIZE)
            .clip(PandaFeedbackComposeTokens.BUTTON_SHAPE)
            .background(colors.secondaryButtonBg)
            .clickable(
                role = Role.Button,
                onClick = onClick,
            )
            .padding(horizontal = 20.dp, vertical = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = text,
            style = TextStyle(
                color = colors.secondaryButtonText,
                fontSize = PandaFeedbackComposeTokens.BUTTON_FONT_SIZE,
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.Center,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
