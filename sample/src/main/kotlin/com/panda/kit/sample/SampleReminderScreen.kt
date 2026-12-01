package com.panda.kit.sample

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

internal enum class CapabilityGrantStatus { GRANTED, NEEDS_ACTION }

internal enum class EventLogTone { SCHEDULED, DISPLAYED, OPENED, DISMISSED, DAILY_CAP, ERROR, INFO, ANALYTICS }

@Immutable
internal data class CapabilitySnapshotUiModel(
    val notificationsStatus: CapabilityGrantStatus = CapabilityGrantStatus.NEEDS_ACTION,
    val exactAlarmStatus: CapabilityGrantStatus = CapabilityGrantStatus.NEEDS_ACTION,
    val fullScreenIntentStatus: CapabilityGrantStatus = CapabilityGrantStatus.NEEDS_ACTION,
)

@Immutable
internal data class LaunchPayloadBannerUiModel(
    val scheduleId: Int,
    val eventName: String,
    val receivedAtLabel: String,
)

@Immutable
internal data class EventLogEntryUiModel(
    val entryId: Long,
    val timestampLabel: String,
    val badgeLabel: String,
    val tone: EventLogTone,
    val detailMessage: String,
)

@Immutable
internal data class SamplePlaygroundUiState(
    val selectedAppLanguage: SampleAppLanguage = SampleAppLanguage.fromDeviceLocale(),
    val capabilities: CapabilitySnapshotUiModel = CapabilitySnapshotUiModel(),
    val permissionSnapshot: PermissionSnapshotUiModel = PermissionSnapshotUiModel(),
    val updateSnapshot: UpdateSnapshotUiModel = UpdateSnapshotUiModel(),
    val rateSnapshot: RateSnapshotUiModel = RateSnapshotUiModel(),
    val feedbackSnapshot: FeedbackSnapshotUiModel = FeedbackSnapshotUiModel(),
    val lockscreenUiMode: LockscreenUiMode = LockscreenUiMode.DEFAULT_XML,
    val launchBanner: LaunchPayloadBannerUiModel? = null,
    val statusBannerText: String = "Ready - switch App Language (VI/EN/ES/JA) & tap Update or Rate actions to test localization.",
    val eventLogs: List<EventLogEntryUiModel> = emptyList(),
)

@Composable
internal fun SampleReminderScreen(
    state: SamplePlaygroundUiState,
    onSelectAppLanguage: (SampleAppLanguage) -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onOpenFullScreenIntentSettings: () -> Unit,
    onRefreshCapabilities: () -> Unit,
    onRequestAllFilesXml: () -> Unit,
    onRequestUsageStatsCompose: () -> Unit,
    onRequestMediaVisualRuntime: () -> Unit,
    onRequestSystemOverlayCustomCompose: () -> Unit,
    onRefreshPermissions: () -> Unit,
    onDismissLaunchBanner: () -> Unit,
    onApplyForceUpdateAndCheck: () -> Unit,
    onApplyOptionIntervalUpdateAndCheck: () -> Unit,
    onSimulateNextAppLaunch: () -> Unit,
    onApplyOffUpdateAndCheck: () -> Unit,
    onShowCustomXmlUpdate: () -> Unit,
    onShowCustomComposeUpdate: () -> Unit,
    onResetUpdateState: () -> Unit,
    onShowDefaultXmlDialog: () -> Unit,
    onShowOneStarInitialXmlDialog: () -> Unit,
    onShowDefaultComposeDialog: () -> Unit,
    onShowCustomXmlOverrideDialog: () -> Unit,
    onShowCustomComposeOverrideDialog: () -> Unit,
    onShowRateIfEligible: () -> Unit,
    onResetRateState: () -> Unit,
    onOpenFeedbackDefaultXmlTwoStars: () -> Unit,
    onOpenFeedbackDefaultComposeOneStar: () -> Unit,
    onOpenFeedbackGeneralBugReport: () -> Unit,
    onOpenFeedbackCustomCompose: () -> Unit,
    onSelectLockscreenUiMode: (LockscreenUiMode) -> Unit,
    onTriggerFullscreenReminder: () -> Unit,
    onTriggerHeadsUpNotification: () -> Unit,
    onApplyV2RemoteConfig: () -> Unit,
    onCancelAllSchedules: () -> Unit,
    onClearEventLogs: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(SlateBackground)
            .windowInsetsPadding(WindowInsets.safeDrawing),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item(key = "header") { PlaygroundHeaderCard() }
        state.launchBanner?.let { banner ->
            item(key = "launch_payload_banner") {
                LaunchPayloadBannerCard(banner = banner, onDismiss = onDismissLaunchBanner)
            }
        }
        item(key = "update_section_card") {
            SampleUpdateSectionCard(
                selectedAppLanguage = state.selectedAppLanguage,
                updateSnapshot = state.updateSnapshot,
                onSelectAppLanguage = onSelectAppLanguage,
                onApplyForceUpdateAndCheck = onApplyForceUpdateAndCheck,
                onApplyOptionIntervalUpdateAndCheck = onApplyOptionIntervalUpdateAndCheck,
                onSimulateNextAppLaunch = onSimulateNextAppLaunch,
                onApplyOffUpdateAndCheck = onApplyOffUpdateAndCheck,
                onShowCustomXmlUpdate = onShowCustomXmlUpdate,
                onShowCustomComposeUpdate = onShowCustomComposeUpdate,
                onResetUpdateState = onResetUpdateState,
            )
        }
        item(key = "rate_section_card") {
            SampleRateSectionCard(
                selectedAppLanguage = state.selectedAppLanguage,
                rateSnapshot = state.rateSnapshot,
                onSelectAppLanguage = onSelectAppLanguage,
                onShowDefaultXmlDialog = onShowDefaultXmlDialog,
                onShowOneStarInitialXmlDialog = onShowOneStarInitialXmlDialog,
                onShowDefaultComposeDialog = onShowDefaultComposeDialog,
                onShowCustomXmlOverrideDialog = onShowCustomXmlOverrideDialog,
                onShowCustomComposeOverrideDialog = onShowCustomComposeOverrideDialog,
                onShowIfEligible = onShowRateIfEligible,
                onResetRateState = onResetRateState,
            )
        }
        item(key = "feedback_section_card") {
            SampleFeedbackSectionCard(
                selectedAppLanguage = state.selectedAppLanguage,
                feedbackSnapshot = state.feedbackSnapshot,
                onOpenDefaultXmlTwoStars = onOpenFeedbackDefaultXmlTwoStars,
                onOpenDefaultComposeOneStar = onOpenFeedbackDefaultComposeOneStar,
                onOpenGeneralBugReport = onOpenFeedbackGeneralBugReport,
                onOpenCustomComposeSheet = onOpenFeedbackCustomCompose,
            )
        }
        item(key = "capabilities_card") {
            CapabilitiesSectionCard(
                capabilities = state.capabilities,
                onRequestNotificationPermission = onRequestNotificationPermission,
                onOpenFullScreenIntentSettings = onOpenFullScreenIntentSettings,
                onRefreshCapabilities = onRefreshCapabilities,
            )
        }
        item(key = "permission_section_card") {
            SamplePermissionSectionCard(
                selectedAppLanguage = state.selectedAppLanguage,
                permissionSnapshot = state.permissionSnapshot,
                onRequestAllFilesXml = onRequestAllFilesXml,
                onRequestUsageStatsCompose = onRequestUsageStatsCompose,
                onRequestMediaVisualRuntime = onRequestMediaVisualRuntime,
                onRequestSystemOverlayCustomCompose = onRequestSystemOverlayCustomCompose,
                onRefreshPermissions = onRefreshPermissions,
            )
        }
        item(key = "actions_card") {
            ActionsSectionCard(
                statusBannerText = state.statusBannerText,
                lockscreenUiMode = state.lockscreenUiMode,
                onSelectLockscreenUiMode = onSelectLockscreenUiMode,
                onTriggerFullscreenReminder = onTriggerFullscreenReminder,
                onTriggerHeadsUpNotification = onTriggerHeadsUpNotification,
                onApplyV2RemoteConfig = onApplyV2RemoteConfig,
                onCancelAllSchedules = onCancelAllSchedules,
            )
        }
        item(key = "event_log_header") {
            SectionTitleWithAction(
                title = "Live Event & Analytics Log (${state.eventLogs.size})",
                actionLabel = "Clear",
                onActionClick = onClearEventLogs,
            )
        }
        if (state.eventLogs.isEmpty()) {
            item(key = "event_log_empty") { EmptyEventLogCard() }
        } else {
            items(items = state.eventLogs, key = { logEntry -> logEntry.entryId }) { logEntry ->
                EventLogItemCard(entry = logEntry)
            }
        }
    }
}

@Composable
private fun PlaygroundHeaderCard(modifier: Modifier = Modifier) {
    SlateCard(modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            BasicText(
                text = "Panda Kit Playground",
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = TextStyle(color = TextPrimary, fontSize = 20.sp, fontWeight = FontWeight.Bold),
            )
            PillBadge(label = "XML + COMPOSE", textColor = EmeraldGreen, backgroundColor = EmeraldSubtle, borderColor = EmeraldBorder)
            PillBadge(label = "ANALYTICS", textColor = VioletTelemetry, backgroundColor = VioletTelemetrySubtle)
        }
        BasicText(
            text = "Test XML & Jetpack Compose UI Overrides, Rate.png 5-emoticon Rate UI, Click Callbacks, Play Store routing, 5s Lockscreen alerts, and live PandaKitAnalytics events.",
            style = TextStyle(color = TextSecondary, fontSize = 13.sp, lineHeight = 18.sp),
        )
    }
}

@Composable
private fun LaunchPayloadBannerCard(
    banner: LaunchPayloadBannerUiModel,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    SlateCard(modifier = modifier, backgroundColor = EmeraldSubtle, borderColor = EmeraldBorder) {
        SectionTitleWithAction(
            title = "Opened from Reminder Payload",
            actionLabel = "Dismiss",
            onActionClick = onDismiss,
            titleColor = EmeraldGreen,
        )
        BasicText(
            text = "event = \"${banner.eventName.ifBlank { "(empty)" }}\" | scheduleId = ${banner.scheduleId} | at ${banner.receivedAtLabel}",
            style = TextStyle(color = TextPrimary, fontSize = 13.sp, fontFamily = FontFamily.Monospace, lineHeight = 18.sp),
        )
    }
}

@Composable
private fun CapabilitiesSectionCard(
    capabilities: CapabilitySnapshotUiModel,
    onRequestNotificationPermission: () -> Unit,
    onOpenFullScreenIntentSettings: () -> Unit,
    onRefreshCapabilities: () -> Unit,
    modifier: Modifier = Modifier,
) {
    SlateCard(modifier = modifier) {
        SectionTitleWithAction(title = "Runtime Capabilities", actionLabel = "Refresh", onActionClick = onRefreshCapabilities)
        CapabilityPillRow(
            label = "POST_NOTIFICATIONS",
            status = capabilities.notificationsStatus,
            grantedText = "GRANTED",
            actionNeededText = "TAP TO GRANT",
            onClick = onRequestNotificationPermission.takeIf { capabilities.notificationsStatus == CapabilityGrantStatus.NEEDS_ACTION },
        )
        CapabilityPillRow(
            label = "Exact Alarm",
            status = capabilities.exactAlarmStatus,
            grantedText = "EXACT READY",
            actionNeededText = "INEXACT FALLBACK",
            onClick = null,
        )
        CapabilityPillRow(
            label = "Full-Screen Intent",
            status = capabilities.fullScreenIntentStatus,
            grantedText = "ALLOWED",
            actionNeededText = "REVOKED",
            onClick = null,
        )
        if (capabilities.fullScreenIntentStatus == CapabilityGrantStatus.NEEDS_ACTION) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clip(ButtonCornerShape)
                    .background(ElectricBlueSubtle)
                    .border(width = 0.5.dp, color = ElectricBlueBorder, shape = ButtonCornerShape)
                    .clickable(role = Role.Button, onClick = onOpenFullScreenIntentSettings)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                BasicText(
                    text = "Open Full-Screen Intent Settings (Android 14+)",
                    style = TextStyle(color = ElectricBlue, fontSize = 13.sp, fontWeight = FontWeight.SemiBold),
                )
            }
        }
    }
}

@Composable
private fun CapabilityPillRow(
    label: String,
    status: CapabilityGrantStatus,
    grantedText: String,
    actionNeededText: String,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val isGranted = status == CapabilityGrantStatus.GRANTED
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(ButtonCornerShape)
            .background(SlateElevatedSurface)
            .border(width = 0.5.dp, color = SubtleBorderColor, shape = ButtonCornerShape)
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        BasicText(
            text = label,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = TextStyle(color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium, fontFamily = FontFamily.Monospace),
        )
        PillBadge(
            label = if (isGranted) grantedText else actionNeededText,
            textColor = if (isGranted) EmeraldGreen else AmberWarning,
            backgroundColor = if (isGranted) EmeraldSubtle else AmberSubtle,
        )
    }
}

@Composable
private fun ActionsSectionCard(
    statusBannerText: String,
    lockscreenUiMode: LockscreenUiMode,
    onSelectLockscreenUiMode: (LockscreenUiMode) -> Unit,
    onTriggerFullscreenReminder: () -> Unit,
    onTriggerHeadsUpNotification: () -> Unit,
    onApplyV2RemoteConfig: () -> Unit,
    onCancelAllSchedules: () -> Unit,
    modifier: Modifier = Modifier,
) {
    SlateCard(modifier = modifier) {
        BasicText(
            text = "Reminder Kit (:kit-reminder + :compose)",
            style = TextStyle(color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.SemiBold),
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(BadgeCornerShape)
                .background(SlateBackground)
                .border(width = 0.5.dp, color = SubtleBorderColor, shape = BadgeCornerShape)
                .padding(horizontal = 12.dp, vertical = 10.dp),
        ) {
            BasicText(text = statusBannerText, style = TextStyle(color = TextSecondary, fontSize = 12.sp, lineHeight = 17.sp))
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LockscreenModePillButton(
                label = "Lockscreen UI: Default XML",
                isSelected = lockscreenUiMode == LockscreenUiMode.DEFAULT_XML,
                onClick = { onSelectLockscreenUiMode(LockscreenUiMode.DEFAULT_XML) },
                modifier = Modifier.weight(1f),
            )
            LockscreenModePillButton(
                label = "Lockscreen UI: Custom Compose",
                isSelected = lockscreenUiMode == LockscreenUiMode.CUSTOM_COMPOSE,
                onClick = { onSelectLockscreenUiMode(LockscreenUiMode.CUSTOM_COMPOSE) },
                modifier = Modifier.weight(1f),
            )
        }
        PlaygroundActionButton(
            title = "Trigger Fullscreen Reminder (5s)",
            subtitle = "Schedules ID #101 (FULL_SCREEN) - lock device within 5s to preview selected Lockscreen UI",
            buttonStyle = ActionButtonStyle.PRIMARY,
            onClick = onTriggerFullscreenReminder,
        )
        PlaygroundActionButton(
            title = "Trigger Heads-Up Notification (5s)",
            subtitle = "Schedules ID #102 (NOTIFICATION_ONLY) - standard notification banner",
            buttonStyle = ActionButtonStyle.PRIMARY,
            onClick = onTriggerHeadsUpNotification,
        )
        PlaygroundActionButton(
            title = "Apply V2 Smart Rotation JSON (Object)",
            subtitle = "Configures max_display_per_day, target_hours and rotating content pool",
            buttonStyle = ActionButtonStyle.SECONDARY,
            onClick = onApplyV2RemoteConfig,
        )
        PlaygroundActionButton(
            title = "Cancel All Schedules",
            subtitle = "Cancels all pending alarms and clears persisted reminder state",
            buttonStyle = ActionButtonStyle.DESTRUCTIVE,
            onClick = onCancelAllSchedules,
        )
    }
}

@Composable
private fun LockscreenModePillButton(
    label: String,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(ButtonCornerShape)
            .background(if (isSelected) EmeraldSubtle else SlateElevatedSurface)
            .border(width = 0.5.dp, color = if (isSelected) EmeraldBorder else SubtleBorderColor, shape = ButtonCornerShape)
            .clickable(role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = label,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            style = TextStyle(
                color = if (isSelected) EmeraldGreen else TextSecondary,
                fontSize = 12.sp,
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
            ),
        )
    }
}

@Composable
private fun EmptyEventLogCard(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 72.dp)
            .clip(CardCornerShape)
            .background(SlateSurface)
            .border(width = 0.5.dp, color = SubtleBorderColor, shape = CardCornerShape)
            .padding(16.dp),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = "No SDK callbacks or analytics events yet. Open a Rate dialog or trigger a 5s reminder above.",
            style = TextStyle(color = TextMuted, fontSize = 13.sp, lineHeight = 18.sp),
        )
    }
}

@Composable
private fun EventLogItemCard(entry: EventLogEntryUiModel, modifier: Modifier = Modifier) {
    val (badgeColor, badgeBackground) = when (entry.tone) {
        EventLogTone.SCHEDULED, EventLogTone.INFO -> ElectricBlue to ElectricBlueSubtle
        EventLogTone.DISPLAYED, EventLogTone.OPENED -> EmeraldGreen to EmeraldSubtle
        EventLogTone.ANALYTICS -> VioletTelemetry to VioletTelemetrySubtle
        EventLogTone.DISMISSED -> TextSecondary to SlateElevatedSurface
        EventLogTone.DAILY_CAP -> AmberWarning to AmberSubtle
        EventLogTone.ERROR -> RoseDanger to RoseSubtle
    }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(ButtonCornerShape)
            .background(SlateSurface)
            .border(width = 0.5.dp, color = SubtleBorderColor, shape = ButtonCornerShape)
            .padding(12.dp),
    ) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .clip(BadgeCornerShape)
                    .background(badgeBackground)
                    .padding(horizontal = 8.dp, vertical = 3.dp),
            ) {
                BasicText(
                    text = entry.badgeLabel,
                    style = TextStyle(color = badgeColor, fontSize = 11.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace),
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            BasicText(
                text = entry.timestampLabel,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = TextStyle(color = TextMuted, fontSize = 11.sp, fontFamily = FontFamily.Monospace),
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        BasicText(
            text = entry.detailMessage,
            style = TextStyle(color = TextPrimary, fontSize = 12.sp, fontFamily = FontFamily.Monospace, lineHeight = 17.sp),
        )
    }
}
