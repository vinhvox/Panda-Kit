package com.panda.kit.sample

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.panda.kit.feedback.FeedbackEvent
import com.panda.kit.feedback.FeedbackUiActions
import com.panda.kit.feedback.FeedbackUiState

private val FeedbackSheetSurface = Color(0xFF0F1F2E)
private val FeedbackSheetElevated = Color(0xFF172D42)
private val FeedbackTealAccent = Color(0xFF14B8A6)
private val FeedbackTealSubtle = Color(0x2614B8A6)
private val FeedbackTealBorder = Color(0x6614B8A6)
private val FeedbackTealLabel = Color(0xFF5EEAD4)

@Immutable
internal data class FeedbackSnapshotUiModel(
    val lastRatingStars: Int? = null,
    val lastReasonsSummary: String = "No feedback submitted yet.",
    val lastMessage: String = "",
    val lastDeviceSummary: String = "",
    val totalSubmittedCount: Int = 0,
)

internal fun describeFeedbackEvent(event: FeedbackEvent): FormattedLogDetails = when (event) {
    is FeedbackEvent.Shown -> FormattedLogDetails(
        badgeLabel = "FB_SHOWN",
        tone = EventLogTone.DISPLAYED,
        detailMessage = "Feedback sheet shown (stars=${event.ratingStars ?: "general"}, reasons=${event.reasonCount})",
    )
    is FeedbackEvent.ReasonToggled -> FormattedLogDetails(
        badgeLabel = "FB_REASON",
        tone = EventLogTone.INFO,
        detailMessage = "Reason \"${event.reasonId}\" -> selected=${event.isSelected}",
    )
    is FeedbackEvent.Submitted -> FormattedLogDetails(
        badgeLabel = "FB_SUBMIT",
        tone = EventLogTone.OPENED,
        detailMessage = "Submitted id=${event.submission.submissionId} | stars=${event.submission.ratingStars ?: "none"} | reasons=${event.submission.selectedReasonIds.joinToString().ifBlank { "none" }}",
    )
    is FeedbackEvent.Dispatched -> FormattedLogDetails(
        badgeLabel = "FB_DISPATCH",
        tone = if (event.isSuccess) EventLogTone.OPENED else EventLogTone.ERROR,
        detailMessage = "Dispatched ${event.submissionId} -> ${event.destinationCount} destination(s) | success=${event.isSuccess}",
    )
    is FeedbackEvent.Cancelled -> FormattedLogDetails(
        badgeLabel = "FB_CANCEL",
        tone = EventLogTone.DISMISSED,
        detailMessage = "Cancelled feedback (stars=${event.ratingStars ?: "general"}, source=${event.source})",
    )
    is FeedbackEvent.Error -> FormattedLogDetails(
        badgeLabel = "FB_ERROR",
        tone = EventLogTone.ERROR,
        detailMessage = "code=${event.error.code} | message=${event.error.message}",
    )
}

@Composable
internal fun SampleFeedbackSectionCard(
    selectedAppLanguage: SampleAppLanguage,
    feedbackSnapshot: FeedbackSnapshotUiModel,
    onOpenDefaultXmlTwoStars: () -> Unit,
    onOpenDefaultComposeOneStar: () -> Unit,
    onOpenGeneralBugReport: () -> Unit,
    onOpenCustomComposeSheet: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val starsLabel = feedbackSnapshot.lastRatingStars?.let { "$it/5★" } ?: "General"
    val countBadgeLabel = "${feedbackSnapshot.totalSubmittedCount} SENT"

    SlateCard(modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            BasicText(
                text = "Feedback Kit (:kit-feedback + :compose)",
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = TextStyle(color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.SemiBold),
            )
            PillBadge(
                label = countBadgeLabel,
                textColor = EmeraldGreen,
                backgroundColor = EmeraldSubtle,
                borderColor = EmeraldBorder,
            )
            PillBadge(
                label = selectedAppLanguage.tag.uppercase(),
                textColor = ElectricBlue,
                backgroundColor = ElectricBlueSubtle,
                borderColor = ElectricBlueBorder,
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(BadgeCornerShape)
                .background(SlateBackground)
                .border(width = 0.5.dp, color = SubtleBorderColor, shape = BadgeCornerShape)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            BasicText(
                text = "Latest ($starsLabel | total=${feedbackSnapshot.totalSubmittedCount}): ${feedbackSnapshot.lastReasonsSummary}",
                style = TextStyle(color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium, lineHeight = 17.sp),
            )
            if (feedbackSnapshot.lastMessage.isNotBlank()) {
                BasicText(
                    text = "Note: \"${feedbackSnapshot.lastMessage}\"",
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    style = TextStyle(color = TextSecondary, fontSize = 12.sp, lineHeight = 17.sp),
                )
            }
            if (feedbackSnapshot.lastDeviceSummary.isNotBlank()) {
                BasicText(
                    text = "Device: ${feedbackSnapshot.lastDeviceSummary}",
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    style = TextStyle(
                        color = TextMuted,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        lineHeight = 15.sp,
                    ),
                )
            }
        }

        PlaygroundActionButton(
            title = "1. Open Feedback Sheet (Default XML — 2★)",
            subtitle = "Clears Compose override & opens XML sheet for 2★ in ${selectedAppLanguage.label}",
            buttonStyle = ActionButtonStyle.PRIMARY,
            onClick = onOpenDefaultXmlTwoStars,
        )
        PlaygroundActionButton(
            title = "2. Open Feedback Sheet (Default Compose — 1★)",
            subtitle = "Uses PandaFeedbackCompose.useDefaultComposeSheet() for 1★ in ${selectedAppLanguage.label}",
            buttonStyle = ActionButtonStyle.PRIMARY,
            onClick = onOpenDefaultComposeOneStar,
        )
        PlaygroundActionButton(
            title = "3. Open General Bug Report (No Stars)",
            subtitle = "Opens XML sheet with ratingStars = null for Settings -> Report a Bug",
            buttonStyle = ActionButtonStyle.SECONDARY,
            onClick = onOpenGeneralBugReport,
        )
        PlaygroundActionButton(
            title = "Show Custom Compose Feedback Sheet",
            subtitle = "Sets CustomComposeFeedbackSheet override & opens for 2★",
            buttonStyle = ActionButtonStyle.SECONDARY,
            onClick = onOpenCustomComposeSheet,
        )
    }
}

@Composable
internal fun CustomComposeFeedbackSheet(
    state: FeedbackUiState,
    actions: FeedbackUiActions,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(CardCornerShape)
            .background(FeedbackSheetSurface)
            .border(width = 1.dp, color = FeedbackTealBorder, shape = CardCornerShape)
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            PillBadge(
                label = state.badgeText.ifBlank { "CUSTOM COMPOSE FEEDBACK" },
                textColor = FeedbackTealLabel,
                backgroundColor = FeedbackTealSubtle,
                borderColor = FeedbackTealBorder,
            )
            state.ratingStars?.let { stars ->
                PillBadge(
                    label = "$stars/5 ★",
                    textColor = AmberWarning,
                    backgroundColor = AmberSubtle,
                    borderColor = AmberBorder,
                )
            }
        }

        BasicText(
            text = state.title,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            style = TextStyle(
                color = TextPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
            ),
        )
        BasicText(
            text = state.description,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
            style = TextStyle(
                color = TextSecondary,
                fontSize = 13.sp,
                lineHeight = 18.sp,
            ),
        )

        if (state.reasonSectionLabel.isNotBlank()) {
            BasicText(
                text = state.reasonSectionLabel,
                style = TextStyle(
                    color = FeedbackTealLabel,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                ),
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            state.reasons.chunked(2).forEach { rowChips ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    rowChips.forEach { chip ->
                        val chipBg = if (chip.isSelected) FeedbackTealSubtle else FeedbackSheetElevated
                        val chipBorder = if (chip.isSelected) FeedbackTealAccent else SubtleBorderColor
                        val chipText = if (chip.isSelected) FeedbackTealLabel else TextPrimary
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 42.dp)
                                .clip(ButtonCornerShape)
                                .background(chipBg)
                                .border(width = 1.dp, color = chipBorder, shape = ButtonCornerShape)
                                .clickable(role = Role.Checkbox) { actions.onToggleReason(chip.id) }
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            BasicText(
                                text = chip.label,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = TextStyle(
                                    color = chipText,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    textAlign = TextAlign.Center,
                                ),
                            )
                        }
                    }
                    if (rowChips.size == 1) {
                        Box(modifier = Modifier.weight(1f))
                    }
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(ButtonCornerShape)
                .background(FeedbackSheetElevated)
                .border(width = 0.5.dp, color = SubtleBorderColor, shape = ButtonCornerShape)
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp)) {
                if (state.message.isEmpty()) {
                    BasicText(
                        text = state.messageHint,
                        style = TextStyle(color = TextMuted, fontSize = 13.sp, lineHeight = 18.sp),
                    )
                }
                BasicTextField(
                    value = state.message,
                    onValueChange = actions.onMessageChanged,
                    modifier = Modifier.fillMaxWidth(),
                    textStyle = TextStyle(color = TextPrimary, fontSize = 13.sp, lineHeight = 18.sp),
                    cursorBrush = SolidColor(FeedbackTealAccent),
                )
            }
            BasicText(
                text = state.charCountLabel,
                modifier = Modifier.fillMaxWidth(),
                style = TextStyle(
                    color = TextMuted,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                    textAlign = TextAlign.End,
                ),
            )
        }

        if (state.showDeviceInfoToggle) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(ButtonCornerShape)
                    .background(FeedbackSheetElevated)
                    .border(
                        width = 0.5.dp,
                        color = if (state.includeDeviceInfo) FeedbackTealBorder else SubtleBorderColor,
                        shape = ButtonCornerShape,
                    )
                    .clickable(role = Role.Switch) {
                        actions.onToggleDeviceInfo(!state.includeDeviceInfo)
                    }
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    BasicText(
                        text = state.deviceInfoLabel,
                        style = TextStyle(color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium),
                    )
                    if (state.deviceSummaryLine.isNotBlank()) {
                        BasicText(
                            text = state.deviceSummaryLine,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            style = TextStyle(color = TextMuted, fontSize = 11.sp, fontFamily = FontFamily.Monospace),
                        )
                    }
                }
                PillBadge(
                    label = if (state.includeDeviceInfo) "ON" else "OFF",
                    textColor = if (state.includeDeviceInfo) FeedbackTealLabel else TextSecondary,
                    backgroundColor = if (state.includeDeviceInfo) FeedbackTealSubtle else SlateBackground,
                    borderColor = if (state.includeDeviceInfo) FeedbackTealBorder else SubtleBorderColor,
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clip(ButtonCornerShape)
                .background(if (state.isSubmitEnabled) FeedbackTealAccent else SlateElevatedSurface)
                .clickable(enabled = state.isSubmitEnabled, role = Role.Button, onClick = actions.onSubmitClick)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            contentAlignment = Alignment.Center,
        ) {
            BasicText(
                text = state.submitButtonText.ifBlank { "Submit Feedback" },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = TextStyle(
                    color = if (state.isSubmitEnabled) SlateBackground else TextMuted,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                ),
            )
        }

        if (state.isCancelable) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 46.dp)
                    .clip(ButtonCornerShape)
                    .background(FeedbackSheetElevated)
                    .border(width = 0.5.dp, color = SubtleBorderColor, shape = ButtonCornerShape)
                    .clickable(role = Role.Button, onClick = actions.onCancelClick)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                BasicText(
                    text = state.cancelButtonText.ifBlank { "Cancel" },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = TextStyle(color = TextSecondary, fontSize = 13.sp, fontWeight = FontWeight.Medium),
                )
            }
        }
    }
}
