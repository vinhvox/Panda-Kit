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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.panda.kit.permission.PermissionEvent
import com.panda.kit.permission.PermissionStatus
import com.panda.kit.permission.PermissionUiActions
import com.panda.kit.permission.PermissionUiState

private val PermissionSheetSurface = Color(0xFF17153B)
private val PermissionSheetElevated = Color(0xFF231F54)
private val PermissionVioletAccent = Color(0xFF8B5CF6)
private val PermissionVioletSubtle = Color(0x2E8B5CF6)
private val PermissionVioletBorder = Color(0x738B5CF6)
private val PermissionVioletLabel = Color(0xFFC4B5FD)

@Immutable
internal data class PermissionSnapshotUiModel(
    val allFilesStatus: PermissionStatus = PermissionStatus.DENIED,
    val usageStatsStatus: PermissionStatus = PermissionStatus.DENIED,
    val overlayStatus: PermissionStatus = PermissionStatus.DENIED,
    val mediaVisualStatus: PermissionStatus = PermissionStatus.DENIED,
    val notificationsStatus: PermissionStatus = PermissionStatus.DENIED,
    val lastOutcomeText: String = "No permission flow run yet.",
)

private data class PermissionStatusBadgeStyle(
    val label: String,
    val textColor: Color,
    val backgroundColor: Color,
)

internal fun describePermissionEvent(
    event: PermissionEvent,
    formatTime: (Long) -> String,
): FormattedLogDetails = when (event) {
    is PermissionEvent.DisclosureShown -> FormattedLogDetails(
        badgeLabel = "PERM_DISCLOSURE",
        tone = EventLogTone.DISPLAYED,
        detailMessage = "Shown ${event.step} for ${event.permission.id}",
    )
    is PermissionEvent.DisclosureAccepted -> FormattedLogDetails(
        badgeLabel = "PERM_ACCEPTED",
        tone = EventLogTone.INFO,
        detailMessage = "Accepted ${event.step} for ${event.permission.id}",
    )
    is PermissionEvent.DisclosureCancelled -> FormattedLogDetails(
        badgeLabel = "PERM_CANCELLED",
        tone = EventLogTone.DISMISSED,
        detailMessage = "Cancelled ${event.step} (${event.permission.id}) via ${event.source}",
    )
    is PermissionEvent.SettingsOpened -> FormattedLogDetails(
        badgeLabel = "PERM_SETTINGS",
        tone = EventLogTone.INFO,
        detailMessage = "Opened system Settings for ${event.permission.id}",
    )
    is PermissionEvent.AutoReturnedFromSettings -> FormattedLogDetails(
        badgeLabel = "PERM_AUTORETURN",
        tone = EventLogTone.OPENED,
        detailMessage = "Auto-returned from Settings for ${event.permission.id} in ${event.elapsedMillis}ms (at ${formatTime(System.currentTimeMillis())})",
    )
    is PermissionEvent.ResultResolved -> FormattedLogDetails(
        badgeLabel = "PERM_RESULT",
        tone = if (event.result.isGranted) EventLogTone.OPENED else EventLogTone.DAILY_CAP,
        detailMessage = "${event.result.permission.id} -> ${event.result.status} (autoReturn=${event.result.wasAutoReturnedFromSettings})",
    )
    is PermissionEvent.Error -> FormattedLogDetails(
        badgeLabel = "PERM_ERROR",
        tone = EventLogTone.ERROR,
        detailMessage = "code=${event.error.code} | message=${event.error.message}",
    )
}

@Composable
internal fun SamplePermissionSectionCard(
    selectedAppLanguage: SampleAppLanguage,
    permissionSnapshot: PermissionSnapshotUiModel,
    onRequestAllFilesXml: () -> Unit,
    onRequestUsageStatsCompose: () -> Unit,
    onRequestMediaVisualRuntime: () -> Unit,
    onRequestSystemOverlayCustomCompose: () -> Unit,
    onRefreshPermissions: () -> Unit,
    modifier: Modifier = Modifier,
) {
    SlateCard(modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            BasicText(
                text = "Permission Kit (:kit-permission + :compose)",
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = TextStyle(color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.SemiBold),
            )
            PillBadge(
                label = selectedAppLanguage.tag.uppercase(),
                textColor = ElectricBlue,
                backgroundColor = ElectricBlueSubtle,
                borderColor = ElectricBlueBorder,
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(BadgeCornerShape)
                .background(SlateBackground)
                .border(width = 0.5.dp, color = SubtleBorderColor, shape = BadgeCornerShape)
                .padding(horizontal = 12.dp, vertical = 10.dp),
        ) {
            BasicText(
                text = permissionSnapshot.lastOutcomeText,
                style = TextStyle(color = TextSecondary, fontSize = 12.sp, lineHeight = 17.sp),
            )
        }

        PermissionStatusPillRow(label = "All Files Access", status = permissionSnapshot.allFilesStatus)
        PermissionStatusPillRow(label = "Usage Stats", status = permissionSnapshot.usageStatsStatus)
        PermissionStatusPillRow(label = "System Overlay", status = permissionSnapshot.overlayStatus)
        PermissionStatusPillRow(label = "Photos & Videos", status = permissionSnapshot.mediaVisualStatus)
        PermissionStatusPillRow(label = "Notifications", status = permissionSnapshot.notificationsStatus)

        PlaygroundActionButton(
            title = "1. All Files Access (Prominent Disclosure XML)",
            subtitle = "Shows XML Prominent Disclosure (${selectedAppLanguage.label}) -> Settings + Auto-Return",
            buttonStyle = ActionButtonStyle.PRIMARY,
            onClick = onRequestAllFilesXml,
        )
        PlaygroundActionButton(
            title = "2. Usage Access (Default Compose Disclosure)",
            subtitle = "Uses PandaPermissionCompose.useDefaultComposeDialog() -> Settings + Auto-Return",
            buttonStyle = ActionButtonStyle.PRIMARY,
            onClick = onRequestUsageStatsCompose,
        )
        PlaygroundActionButton(
            title = "3. Photos & Videos (Runtime Permission)",
            subtitle = "Requests MediaVisual (READ_MEDIA_IMAGES/VIDEO + Android 14 partial access)",
            buttonStyle = ActionButtonStyle.SECONDARY,
            onClick = onRequestMediaVisualRuntime,
        )
        PlaygroundActionButton(
            title = "Show Custom Compose Permission Sheet",
            subtitle = "Sets CustomComposePermissionSheet override & requests System Overlay",
            buttonStyle = ActionButtonStyle.SECONDARY,
            onClick = onRequestSystemOverlayCustomCompose,
        )
        PlaygroundActionButton(
            title = "Refresh Permission Statuses",
            subtitle = "Re-checks all 5 permission statuses via PandaPermission.checkStatus()",
            buttonStyle = ActionButtonStyle.SECONDARY,
            onClick = onRefreshPermissions,
        )
    }
}

@Composable
private fun PermissionStatusPillRow(
    label: String,
    status: PermissionStatus,
    modifier: Modifier = Modifier,
) {
    val badgeStyle = when (status) {
        PermissionStatus.GRANTED -> PermissionStatusBadgeStyle(
            label = "GRANTED",
            textColor = EmeraldGreen,
            backgroundColor = EmeraldSubtle,
        )
        PermissionStatus.PARTIAL_GRANTED -> PermissionStatusBadgeStyle(
            label = "PARTIAL",
            textColor = ElectricBlue,
            backgroundColor = ElectricBlueSubtle,
        )
        PermissionStatus.DENIED -> PermissionStatusBadgeStyle(
            label = "DENIED",
            textColor = AmberWarning,
            backgroundColor = AmberSubtle,
        )
        PermissionStatus.PERMANENTLY_DENIED -> PermissionStatusBadgeStyle(
            label = "PERM DENIED",
            textColor = RoseDanger,
            backgroundColor = RoseSubtle,
        )
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 42.dp)
            .clip(ButtonCornerShape)
            .background(SlateElevatedSurface)
            .border(width = 0.5.dp, color = SubtleBorderColor, shape = ButtonCornerShape)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        BasicText(
            text = label,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = TextStyle(
                color = TextPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                fontFamily = FontFamily.Monospace,
            ),
        )
        PillBadge(
            label = badgeStyle.label,
            textColor = badgeStyle.textColor,
            backgroundColor = badgeStyle.backgroundColor,
        )
    }
}

@Composable
internal fun CustomComposePermissionSheet(
    state: PermissionUiState,
    actions: PermissionUiActions,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(CardCornerShape)
            .background(PermissionSheetSurface)
            .border(width = 1.dp, color = PermissionVioletBorder, shape = CardCornerShape)
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        PillBadge(
            label = state.badgeText.ifBlank { "CUSTOM COMPOSE SHEET" },
            textColor = PermissionVioletLabel,
            backgroundColor = PermissionVioletSubtle,
            borderColor = PermissionVioletBorder,
        )
        BasicText(
            text = state.title,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            style = TextStyle(
                color = TextPrimary,
                fontSize = 19.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
            ),
        )
        BasicText(
            text = state.description,
            maxLines = 4,
            overflow = TextOverflow.Ellipsis,
            style = TextStyle(
                color = TextSecondary,
                fontSize = 13.sp,
                lineHeight = 18.sp,
                textAlign = TextAlign.Center,
            ),
        )
        if (state.stepItems.isNotEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(ButtonCornerShape)
                    .background(PermissionSheetElevated)
                    .border(width = 0.5.dp, color = SubtleBorderColor, shape = ButtonCornerShape)
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (state.stepsHeaderText.isNotBlank()) {
                    BasicText(
                        text = state.stepsHeaderText,
                        style = TextStyle(
                            color = PermissionVioletLabel,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                        ),
                    )
                }
                state.stepItems.forEachIndexed { index, stepItem ->
                    BasicText(
                        text = "${index + 1}. $stepItem",
                        style = TextStyle(color = TextPrimary, fontSize = 12.sp, lineHeight = 17.sp),
                    )
                }
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clip(ButtonCornerShape)
                .background(PermissionVioletAccent)
                .clickable(role = Role.Button, onClick = actions.onConfirmClick)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            contentAlignment = Alignment.Center,
        ) {
            BasicText(
                text = state.confirmButtonText.ifBlank { "Continue" },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = TextStyle(color = TextOnPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold),
            )
        }
        if (state.isCancelable) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clip(ButtonCornerShape)
                    .background(PermissionSheetElevated)
                    .border(width = 0.5.dp, color = SubtleBorderColor, shape = ButtonCornerShape)
                    .clickable(role = Role.Button, onClick = actions.onCancelClick)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                BasicText(
                    text = state.cancelButtonText.ifBlank { "Not Now" },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = TextStyle(color = TextSecondary, fontSize = 13.sp, fontWeight = FontWeight.Medium),
                )
            }
        }
    }
}
