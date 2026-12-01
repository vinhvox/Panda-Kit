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
import com.panda.kit.update.PandaUpdateConfig
import com.panda.kit.update.UpdateEvent
import com.panda.kit.update.UpdatePolicyMode
import com.panda.kit.update.UpdateSkipReason
import com.panda.kit.update.UpdateStatusSnapshot

internal const val SAMPLE_FORCE_UPDATE_JSON: String =
    """{"mode":"FORCE","min_supported_version_code":99,"latest_version_code":99,"latest_version_name":"2.5.0"}"""

internal const val SAMPLE_OPTION_INTERVAL_3_JSON: String =
    """{"enabled":true,"latest_version_code":99,"latest_version_name":"2.5.0","mode":"OPTION","app_launch_interval":3,"delivery_mode":"CUSTOM_DIALOG_THEN_STORE","i18n":{"vi":{"whats_new":["Chu kỳ nhắc cập nhật thông minh mỗi 3 lần mở App","Tự động dịch 100% theo ngôn ngữ đang chọn của App","Đóng hộp thoại thoải mái để dùng tiếp mọi tính năng"]},"en":{"whats_new":["Smart reminder cycle every 3 app launches","100% automatic localization matching active App language","Cancelable dialog so users continue using all features"]},"es":{"whats_new":["Ciclo de recordatorio cada 3 aperturas de la app","Traducción automática al idioma activo de la aplicación","Diálogo cancelable para seguir usando todas las funciones"]},"ja":{"whats_new":["3回起動ごとのスマートな更新リマインダー","選択中のアプリ言語に合わせた100%自動ローカライズ","あとで閉じてすべての機能を引き続き利用可能"]}}}"""

internal const val SAMPLE_OFF_UPDATE_JSON: String =
    """{"mode":"OFF"}"""

internal const val SAMPLE_FLEXIBLE_UPDATE_JSON: String =
    """{"enabled":true,"min_supported_version_code":1,"latest_version_code":99,"latest_version_name":"2.5.0","mode":"FLEXIBLE","delivery_mode":"CUSTOM_DIALOG_THEN_STORE","cooldown_hours":24,"max_dismiss_count":3}"""

internal enum class UpdateGateBadgeState {
    UP_TO_DATE,
    OPTION_READY,
    FORCE_REQUIRED,
    DISABLED,
}

@Immutable
internal data class UpdateSnapshotUiModel(
    val gateBadgeState: UpdateGateBadgeState = UpdateGateBadgeState.UP_TO_DATE,
    val policyMode: UpdatePolicyMode = UpdatePolicyMode.AUTO,
    val appLaunchInterval: Int = PandaUpdateConfig.DEFAULT_APP_LAUNCH_INTERVAL,
    val appLaunchCount: Int = 0,
    val installedVersionCode: Long = 1L,
    val latestVersionCode: Long = 0L,
    val latestVersionName: String = "",
    val dismissCount: Int = 0,
)

private data class UpdateBadgePalette(
    val label: String,
    val textColor: Color,
    val backgroundColor: Color,
    val borderColor: Color,
)

internal fun UpdateStatusSnapshot.toUpdateSnapshotUiModel(
    defaultAppLaunchInterval: Int = PandaUpdateConfig.DEFAULT_APP_LAUNCH_INTERVAL,
): UpdateSnapshotUiModel {
    val effectiveLaunchInterval = (activePolicy.appLaunchIntervalOverride ?: defaultAppLaunchInterval)
        .coerceAtLeast(PandaUpdateConfig.DEFAULT_APP_LAUNCH_INTERVAL)
    val targetVersionCode = maxOf(activePolicy.latestVersionCode, activePolicy.minSupportedVersionCode)
    val badgeState = when {
        !isEnabled || !activePolicy.isEnabled || activePolicy.mode == UpdatePolicyMode.OFF ->
            UpdateGateBadgeState.DISABLED
        activePolicy.mode == UpdatePolicyMode.FORCE && targetVersionCode > installedVersionCode ->
            UpdateGateBadgeState.FORCE_REQUIRED
        activePolicy.minSupportedVersionCode > installedVersionCode ->
            UpdateGateBadgeState.FORCE_REQUIRED
        activePolicy.latestVersionCode > installedVersionCode ->
            UpdateGateBadgeState.OPTION_READY
        else -> UpdateGateBadgeState.UP_TO_DATE
    }
    return UpdateSnapshotUiModel(
        gateBadgeState = badgeState,
        policyMode = activePolicy.mode,
        appLaunchInterval = effectiveLaunchInterval,
        appLaunchCount = appLaunchCount,
        installedVersionCode = installedVersionCode,
        latestVersionCode = targetVersionCode,
        latestVersionName = activePolicy.latestVersionName,
        dismissCount = dismissCount,
    )
}

internal fun describeUpdateEvent(updateEvent: UpdateEvent): FormattedLogDetails = when (updateEvent) {
    is UpdateEvent.RemoteConfigApplied -> FormattedLogDetails(
        badgeLabel = "UPD_CONFIG",
        tone = EventLogTone.INFO,
        detailMessage = "RemoteConfig applied | mode=${updateEvent.policy.mode} | enabled=${updateEvent.policy.isEnabled} | latest=${updateEvent.policy.latestVersionCode} | i18n=${updateEvent.policy.localizedTexts.keys}",
    )
    is UpdateEvent.Shown -> FormattedLogDetails(
        badgeLabel = "UPD_SHOWN",
        tone = EventLogTone.DISPLAYED,
        detailMessage = "Update dialog shown | priority=${updateEvent.priorityMode} | targetVersion=${updateEvent.targetVersionCode}",
    )
    is UpdateEvent.UpdateClicked -> FormattedLogDetails(
        badgeLabel = "UPD_CLICK",
        tone = EventLogTone.OPENED,
        detailMessage = "Update CTA clicked | priority=${updateEvent.priorityMode} | routedToStore=${updateEvent.isRoutedToStore}",
    )
    is UpdateEvent.Cancelled -> FormattedLogDetails(
        badgeLabel = "UPD_CANCEL",
        tone = EventLogTone.DISMISSED,
        detailMessage = "Dismissed Update dialog | source=${updateEvent.dismissSource} | dismissCount=${updateEvent.dismissCount}",
    )
    is UpdateEvent.Skipped -> FormattedLogDetails(
        badgeLabel = "UPD_SKIP",
        tone = EventLogTone.DAILY_CAP,
        detailMessage = "checkAndShow skipped | reason=${describeUpdateSkipReason(updateEvent.reason)}",
    )
    UpdateEvent.FlexibleUpdateDownloaded -> FormattedLogDetails(
        badgeLabel = "UPD_READY",
        tone = EventLogTone.OPENED,
        detailMessage = "Play In-App Flexible update downloaded & ready to install.",
    )
    is UpdateEvent.StoreFlowFinished -> FormattedLogDetails(
        badgeLabel = "UPD_STORE",
        tone = EventLogTone.INFO,
        detailMessage = "Store flow finished | flowType=${updateEvent.flowType} | isSuccess=${updateEvent.isSuccess}",
    )
    is UpdateEvent.Error -> FormattedLogDetails(
        badgeLabel = "UPD_ERROR",
        tone = EventLogTone.ERROR,
        detailMessage = "code=${updateEvent.error.code} | message=${updateEvent.error.message}",
    )
}

private fun describeUpdateSkipReason(reason: UpdateSkipReason): String = when (reason) {
    UpdateSkipReason.DISABLED -> "DISABLED (Update turned OFF)"
    UpdateSkipReason.UP_TO_DATE -> "UP_TO_DATE (Installed >= target)"
    UpdateSkipReason.VERSION_SKIPPED -> "VERSION_SKIPPED (Target version skipped)"
    UpdateSkipReason.LAUNCH_INTERVAL_NOT_REACHED -> "LAUNCH_INTERVAL_NOT_REACHED (Waiting for N-launch cycle)"
    UpdateSkipReason.MAX_DISMISS_COUNT_REACHED -> "MAX_DISMISS_COUNT_REACHED (Dismiss limit reached)"
    UpdateSkipReason.COOLDOWN_ACTIVE -> "COOLDOWN_ACTIVE (Cooldown window active)"
    UpdateSkipReason.ACTIVITY_NOT_READY -> "ACTIVITY_NOT_READY (Activity finishing/destroyed)"
    UpdateSkipReason.DIALOG_ALREADY_SHOWING -> "DIALOG_ALREADY_SHOWING (Dialog already visible)"
}

@Composable
internal fun SampleUpdateSectionCard(
    selectedAppLanguage: SampleAppLanguage,
    updateSnapshot: UpdateSnapshotUiModel,
    onSelectAppLanguage: (SampleAppLanguage) -> Unit,
    onApplyForceUpdateAndCheck: () -> Unit,
    onApplyOptionIntervalUpdateAndCheck: () -> Unit,
    onSimulateNextAppLaunch: () -> Unit,
    onApplyOffUpdateAndCheck: () -> Unit,
    onShowCustomXmlUpdate: () -> Unit,
    onShowCustomComposeUpdate: () -> Unit,
    onResetUpdateState: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = when (updateSnapshot.gateBadgeState) {
        UpdateGateBadgeState.FORCE_REQUIRED -> UpdateBadgePalette(
            label = "FORCE MODE",
            textColor = RoseDanger,
            backgroundColor = RoseSubtle,
            borderColor = RoseBorder,
        )
        UpdateGateBadgeState.OPTION_READY -> UpdateBadgePalette(
            label = "OPTION (EVERY ${updateSnapshot.appLaunchInterval})",
            textColor = AmberWarning,
            backgroundColor = AmberSubtle,
            borderColor = AmberBorder,
        )
        UpdateGateBadgeState.DISABLED -> UpdateBadgePalette(
            label = "DISABLED (OFF)",
            textColor = TextSecondary,
            backgroundColor = SlateElevatedSurface,
            borderColor = SubtleBorderColor,
        )
        UpdateGateBadgeState.UP_TO_DATE -> UpdateBadgePalette(
            label = "UP TO DATE",
            textColor = EmeraldGreen,
            backgroundColor = EmeraldSubtle,
            borderColor = EmeraldBorder,
        )
    }
    val policyIntervalLabel = when (updateSnapshot.gateBadgeState) {
        UpdateGateBadgeState.DISABLED -> "OFF"
        UpdateGateBadgeState.FORCE_REQUIRED -> "FORCE"
        UpdateGateBadgeState.OPTION_READY -> "OPTION • Every ${updateSnapshot.appLaunchInterval}"
        UpdateGateBadgeState.UP_TO_DATE -> "${updateSnapshot.policyMode.name} • Every ${updateSnapshot.appLaunchInterval}"
    }
    val appLaunchesLabel = "Launch #${updateSnapshot.appLaunchCount} (Dismissed: ${updateSnapshot.dismissCount})"

    SlateCard(modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            BasicText(
                text = "App Update Kit (:kit-update + :compose)",
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = TextStyle(color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.SemiBold),
            )
            PillBadge(
                label = palette.label,
                textColor = palette.textColor,
                backgroundColor = palette.backgroundColor,
                borderColor = palette.borderColor,
            )
        }
        AppLanguageSelectorRow(
            selectedAppLanguage = selectedAppLanguage,
            onSelectAppLanguage = onSelectAppLanguage,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            UpdateMetricChip(
                label = "Policy / Interval",
                valueText = policyIntervalLabel,
                modifier = Modifier.weight(1f),
            )
            UpdateMetricChip(
                label = "App Launches",
                valueText = appLaunchesLabel,
                modifier = Modifier.weight(1f),
            )
        }
        PlaygroundActionButton(
            title = "1. Force Update (mode = FORCE)",
            subtitle = "Hard gate in ${selectedAppLanguage.label}: blocks Back & outside touch, hides Later, and stays locked open even after Play Store click",
            buttonStyle = ActionButtonStyle.PRIMARY,
            onClick = onApplyForceUpdateAndCheck,
        )
        PlaygroundActionButton(
            title = "2. Option Update (interval = 3 + i18n)",
            subtitle = "Cancelable in ${selectedAppLanguage.label}: close via Later / Back / outside touch to continue using App; prompts Launch #1, #4, #7...",
            buttonStyle = ActionButtonStyle.PRIMARY,
            onClick = onApplyOptionIntervalUpdateAndCheck,
        )
        PlaygroundActionButton(
            title = "Simulate Next App Launch (checkAndShow)",
            subtitle = "Tap repeatedly: Launch #1 shows -> #2 & #3 skip (LAUNCH_INTERVAL_NOT_REACHED) -> #4 shows!",
            buttonStyle = ActionButtonStyle.SECONDARY,
            onClick = onSimulateNextAppLaunch,
        )
        PlaygroundActionButton(
            title = "3. Turn Off Update (mode = OFF)",
            subtitle = "Applies SAMPLE_OFF_UPDATE_JSON & calls checkAndShow() (logs Skipped(DISABLED))",
            buttonStyle = ActionButtonStyle.SECONDARY,
            onClick = onApplyOffUpdateAndCheck,
        )
        PlaygroundActionButton(
            title = "Show Custom XML Override (${selectedAppLanguage.tag.uppercase()})",
            subtitle = "Inflates R.layout.sample_dialog_update_custom + localized state.whatsNewHeaderText & CTAs",
            buttonStyle = ActionButtonStyle.SECONDARY,
            onClick = onShowCustomXmlUpdate,
        )
        PlaygroundActionButton(
            title = "Show Custom Compose Override (${selectedAppLanguage.tag.uppercase()})",
            subtitle = "Renders CustomComposeUpdateSheet with localized title, description, whatsNewHeaderText & CTAs",
            buttonStyle = ActionButtonStyle.SECONDARY,
            onClick = onShowCustomComposeUpdate,
        )
        PlaygroundActionButton(
            title = "Reset Update State",
            subtitle = "Clears active policy, appLaunchCount, cooldown, skippedVersionCode, and dismissCount",
            buttonStyle = ActionButtonStyle.DESTRUCTIVE,
            onClick = onResetUpdateState,
        )
    }
}

@Composable
internal fun AppLanguageSelectorRow(
    selectedAppLanguage: SampleAppLanguage,
    onSelectAppLanguage: (SampleAppLanguage) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        BasicText(
            text = "App Language (localeProvider -> 100% Localized Dialog & i18n):",
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = TextStyle(color = TextSecondary, fontSize = 12.sp, fontWeight = FontWeight.Medium),
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            SampleAppLanguage.entries.forEach { languageOption ->
                val isSelected = languageOption == selectedAppLanguage
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .clip(ButtonCornerShape)
                        .background(if (isSelected) EmeraldSubtle else SlateElevatedSurface)
                        .border(
                            width = 0.5.dp,
                            color = if (isSelected) EmeraldBorder else SubtleBorderColor,
                            shape = ButtonCornerShape,
                        )
                        .clickable(
                            role = Role.RadioButton,
                            onClick = { onSelectAppLanguage(languageOption) },
                        )
                        .padding(horizontal = 6.dp, vertical = 10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    BasicText(
                        text = languageOption.label,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = TextStyle(
                            color = if (isSelected) EmeraldGreen else TextSecondary,
                            fontSize = 12.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            textAlign = TextAlign.Center,
                        ),
                    )
                }
            }
        }
    }
}

@Composable
private fun UpdateMetricChip(
    label: String,
    valueText: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(BadgeCornerShape)
            .background(SlateElevatedSurface)
            .border(width = 0.5.dp, color = SubtleBorderColor, shape = BadgeCornerShape)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        BasicText(
            text = label,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = TextStyle(color = TextSecondary, fontSize = 11.sp),
        )
        BasicText(
            text = valueText,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = TextStyle(
                color = TextPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                fontFamily = FontFamily.Monospace,
            ),
        )
    }
}
