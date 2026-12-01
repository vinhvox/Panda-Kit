package com.panda.kit.sample

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.panda.kit.rate.PandaRateConfig
import com.panda.kit.rate.RateDialogContent
import com.panda.kit.rate.RateEvent
import com.panda.kit.rate.RateSkipReason
import com.panda.kit.rate.RateStatusSnapshot
import com.panda.kit.reminder.ReminderEvent

internal const val SAMPLE_V2_REMOTE_CONFIG_JSON: String =
    """{"enabled":true,"max_display_per_day":3,"repeat_interval_minutes":120,"target_hours":[9,13,20],"contents":[{"id":401,"title":"Storage Boost Ready","content":"One tap to reclaim unused temporary cache.","button_text":"Boost Now","event":"v2_smart_storage_boost","display_type":"FULL_SCREEN"},{"id":402,"title":"Background App Check","content":"Save battery by closing idle background tasks.","button_text":"Review","event":"v2_smart_battery_guard","display_type":"NOTIFICATION_ONLY"}]}"""

internal enum class RateGateBadgeState {
    RATED,
    DISABLED,
    ELIGIBLE,
}

@Immutable
internal data class RateSnapshotUiModel(
    val badgeState: RateGateBadgeState = RateGateBadgeState.ELIGIBLE,
    val minStarsForStore: Int = PandaRateConfig.DEFAULT_MIN_STARS_FOR_STORE,
    val lastSubmittedStars: Int = 0,
    val dismissCount: Int = 0,
    val maxDismissCount: Int = PandaRateConfig.DEFAULT_MAX_DISMISS_COUNT,
)

private data class RateBadgePalette(
    val label: String,
    val textColor: Color,
    val backgroundColor: Color,
    val borderColor: Color,
)

internal fun RateStatusSnapshot.toRateSnapshotUiModel(
    defaultMinStarsForStore: Int = PandaRateConfig.DEFAULT_MIN_STARS_FOR_STORE,
    defaultMaxDismissCount: Int = PandaRateConfig.DEFAULT_MAX_DISMISS_COUNT,
): RateSnapshotUiModel {
    val sanitizedMinStarsForStore = defaultMinStarsForStore.coerceIn(
        RateDialogContent.MIN_STARS,
        RateDialogContent.MAX_STARS,
    )
    val sanitizedMaxDismissCount = defaultMaxDismissCount.coerceAtLeast(
        PandaRateConfig.UNLIMITED_DISMISS_COUNT,
    )
    val resolvedBadgeState = when {
        hasRated -> RateGateBadgeState.RATED
        !isEnabled -> RateGateBadgeState.DISABLED
        else -> RateGateBadgeState.ELIGIBLE
    }
    return RateSnapshotUiModel(
        badgeState = resolvedBadgeState,
        minStarsForStore = sanitizedMinStarsForStore,
        lastSubmittedStars = lastSubmittedStars,
        dismissCount = dismissCount,
        maxDismissCount = sanitizedMaxDismissCount,
    )
}

internal fun describeRateEvent(rateEvent: RateEvent): FormattedLogDetails = when (rateEvent) {
    RateEvent.Shown -> FormattedLogDetails(
        badgeLabel = "RATE_SHOWN",
        tone = EventLogTone.DISPLAYED,
        detailMessage = "Rate App dialog displayed to user.",
    )
    is RateEvent.StarChanged -> FormattedLogDetails(
        badgeLabel = "RATE_STARS",
        tone = EventLogTone.INFO,
        detailMessage = "Selected ${rateEvent.selectedStars}/5 Stars.",
    )
    is RateEvent.Submitted -> FormattedLogDetails(
        badgeLabel = "RATE_SUBMIT",
        tone = EventLogTone.OPENED,
        detailMessage = "Submitted ${rateEvent.selectedStars}/5 Stars | storeReview=${rateEvent.isRoutedToStoreReview}",
    )
    is RateEvent.Cancelled -> FormattedLogDetails(
        badgeLabel = "RATE_CANCEL",
        tone = EventLogTone.DISMISSED,
        detailMessage = "Dismissed Rate dialog | source=${rateEvent.dismissSource} | dismissCount=${rateEvent.dismissCount}",
    )
    is RateEvent.Skipped -> FormattedLogDetails(
        badgeLabel = "RATE_SKIP",
        tone = EventLogTone.DAILY_CAP,
        detailMessage = "showIfEligible skipped | reason=${describeRateSkipReason(rateEvent.reason)}",
    )
    is RateEvent.Error -> FormattedLogDetails(
        badgeLabel = "RATE_ERROR",
        tone = EventLogTone.ERROR,
        detailMessage = "code=${rateEvent.error.code} | message=${rateEvent.error.message}",
    )
}

private fun describeRateSkipReason(reason: RateSkipReason): String = when (reason) {
    RateSkipReason.ALREADY_RATED -> "ALREADY_RATED (User already submitted rating)"
    RateSkipReason.DISABLED -> "DISABLED (Rate turned OFF via setEnabled)"
    RateSkipReason.MAX_DISMISS_COUNT_REACHED -> "MAX_DISMISS_COUNT_REACHED (Dismiss limit reached)"
    RateSkipReason.COOLDOWN_ACTIVE -> "COOLDOWN_ACTIVE (Cooldown window active)"
    RateSkipReason.ACTIVITY_NOT_READY -> "ACTIVITY_NOT_READY (Activity finishing/destroyed)"
    RateSkipReason.DIALOG_ALREADY_SHOWING -> "DIALOG_ALREADY_SHOWING (Dialog already visible)"
}

internal fun describeReminderEvent(
    reminderEvent: ReminderEvent,
    formatTime: (Long) -> String,
): FormattedLogDetails = when (reminderEvent) {
    is ReminderEvent.Scheduled -> FormattedLogDetails(
        badgeLabel = "SCHEDULED",
        tone = EventLogTone.SCHEDULED,
        detailMessage = "scheduleId=${reminderEvent.scheduleId} | triggerAt=${formatTime(reminderEvent.triggerAtMillis)}",
    )
    is ReminderEvent.Displayed -> FormattedLogDetails(
        badgeLabel = "DISPLAYED",
        tone = EventLogTone.DISPLAYED,
        detailMessage = "scheduleId=${reminderEvent.scheduleId} | event=\"${reminderEvent.event}\" | type=${reminderEvent.displayType} | fullscreen=${reminderEvent.isFullScreenLaunched}",
    )
    is ReminderEvent.Opened -> FormattedLogDetails(
        badgeLabel = "OPENED",
        tone = EventLogTone.OPENED,
        detailMessage = "scheduleId=${reminderEvent.scheduleId} | event=\"${reminderEvent.event}\"",
    )
    is ReminderEvent.Dismissed -> FormattedLogDetails(
        badgeLabel = "DISMISSED",
        tone = EventLogTone.DISMISSED,
        detailMessage = "scheduleId=${reminderEvent.scheduleId} | event=\"${reminderEvent.event}\"",
    )
    is ReminderEvent.SkippedDailyCap -> FormattedLogDetails(
        badgeLabel = "SKIPPED_CAP",
        tone = EventLogTone.DAILY_CAP,
        detailMessage = "Daily cap reached: ${reminderEvent.displayedToday}/${reminderEvent.maxDisplayPerDay}",
    )
    is ReminderEvent.Error -> FormattedLogDetails(
        badgeLabel = "ERROR",
        tone = EventLogTone.ERROR,
        detailMessage = "code=${reminderEvent.error.code} | message=${reminderEvent.error.message}",
    )
}

@Composable
internal fun SampleRateSectionCard(
    selectedAppLanguage: SampleAppLanguage,
    rateSnapshot: RateSnapshotUiModel,
    onSelectAppLanguage: (SampleAppLanguage) -> Unit,
    onShowDefaultXmlDialog: () -> Unit,
    onShowOneStarInitialXmlDialog: () -> Unit,
    onShowDefaultComposeDialog: () -> Unit,
    onShowCustomXmlOverrideDialog: () -> Unit,
    onShowCustomComposeOverrideDialog: () -> Unit,
    onShowIfEligible: () -> Unit,
    onResetRateState: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = when (rateSnapshot.badgeState) {
        RateGateBadgeState.RATED -> RateBadgePalette(
            label = "RATED",
            textColor = EmeraldGreen,
            backgroundColor = EmeraldSubtle,
            borderColor = EmeraldBorder,
        )
        RateGateBadgeState.DISABLED -> RateBadgePalette(
            label = "DISABLED",
            textColor = TextSecondary,
            backgroundColor = SlateElevatedSurface,
            borderColor = SubtleBorderColor,
        )
        RateGateBadgeState.ELIGIBLE -> RateBadgePalette(
            label = "READY",
            textColor = ElectricBlue,
            backgroundColor = ElectricBlueSubtle,
            borderColor = ElectricBlueBorder,
        )
    }
    val statusStarsLabel = when (rateSnapshot.badgeState) {
        RateGateBadgeState.RATED -> "RATED (${rateSnapshot.lastSubmittedStars}/5 Stars)"
        RateGateBadgeState.DISABLED -> "DISABLED"
        RateGateBadgeState.ELIGIBLE -> "READY (>=${rateSnapshot.minStarsForStore} Stars -> Store)"
    }
    val dismissLimitText = if (rateSnapshot.maxDismissCount == PandaRateConfig.UNLIMITED_DISMISS_COUNT) {
        "UNLIMITED"
    } else {
        rateSnapshot.maxDismissCount.toString()
    }
    val dismissStatusLabel = "${rateSnapshot.dismissCount} / $dismissLimitText"

    SlateCard(modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            BasicText(
                text = "Rate App Kit (:kit-rate + :compose)",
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
            RateMetricChip(
                label = "Status / Store Gate",
                valueText = statusStarsLabel,
                modifier = Modifier.weight(1f),
            )
            RateMetricChip(
                label = "Dismissed / Max",
                valueText = dismissStatusLabel,
                modifier = Modifier.weight(1f),
            )
        }

        PlaygroundActionButton(
            title = "Show Rate Dialog (Default XML — Rate.png UI)",
            subtitle = "Opens with 5/5 Stars (hearts face) in ${selectedAppLanguage.label}; tap 1..5 stars to see all 5 emoticon faces, curved arrow & localized copy!",
            buttonStyle = ActionButtonStyle.PRIMARY,
            onClick = onShowDefaultXmlDialog,
        )
        PlaygroundActionButton(
            title = "Show Rate Dialog (1-Star Initial — Crying Face)",
            subtitle = "Previews Card 1 of Rate.png immediately (initialSelectedStars = 1, crying face & \"Rate us\" CTA in ${selectedAppLanguage.label})",
            buttonStyle = ActionButtonStyle.PRIMARY,
            onClick = onShowOneStarInitialXmlDialog,
        )
        PlaygroundActionButton(
            title = "Show Default Compose Dialog (Rate.png UI)",
            subtitle = "Calls PandaRateCompose.useDefaultComposeDialog() + showDialog(this) in ${selectedAppLanguage.label}",
            buttonStyle = ActionButtonStyle.PRIMARY,
            onClick = onShowDefaultComposeDialog,
        )
        PlaygroundActionButton(
            title = "Show Custom XML Override (${selectedAppLanguage.tag.uppercase()})",
            subtitle = "Inflates R.layout.sample_dialog_rate_custom (0 stars) + localized title, description, star hints & CTAs",
            buttonStyle = ActionButtonStyle.SECONDARY,
            onClick = onShowCustomXmlOverrideDialog,
        )
        PlaygroundActionButton(
            title = "Show Custom Compose Override (${selectedAppLanguage.tag.uppercase()})",
            subtitle = "Renders CustomComposeRateSheet with localized title, description, star hints & CTAs",
            buttonStyle = ActionButtonStyle.SECONDARY,
            onClick = onShowCustomComposeOverrideDialog,
        )
        PlaygroundActionButton(
            title = "Show If Eligible (${selectedAppLanguage.tag.uppercase()})",
            subtitle = "Calls PandaRate.showIfEligible(this) — checks hasRated, isEnabled, cooldown (24h), and maxDismissCount",
            buttonStyle = ActionButtonStyle.SECONDARY,
            onClick = onShowIfEligible,
        )
        PlaygroundActionButton(
            title = "Reset Rate State",
            subtitle = "Clears hasRated, lastSubmittedStars, cooldown timestamp, and dismissCount",
            buttonStyle = ActionButtonStyle.DESTRUCTIVE,
            onClick = onResetRateState,
        )
    }
}

@Composable
private fun RateMetricChip(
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
