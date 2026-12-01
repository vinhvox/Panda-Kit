package com.panda.kit.reminder

import androidx.annotation.Keep
import com.panda.kit.core.PandaKitError

@Keep
public sealed interface ReminderEvent {
    @Keep
    public data class Scheduled(
        public val scheduleId: Int,
        public val triggerAtMillis: Long,
    ) : ReminderEvent

    @Keep
    public data class Displayed(
        public val scheduleId: Int,
        public val event: String,
        public val displayType: ReminderDisplayType,
        public val isFullScreenLaunched: Boolean,
    ) : ReminderEvent

    @Keep
    public data class Opened(
        public val scheduleId: Int,
        public val event: String,
    ) : ReminderEvent

    @Keep
    public data class Dismissed(
        public val scheduleId: Int,
        public val event: String,
    ) : ReminderEvent

    @Keep
    public data class SkippedDailyCap(
        public val displayedToday: Int,
        public val maxDisplayPerDay: Int,
    ) : ReminderEvent

    @Keep
    public data class Error(
        public val error: PandaKitError,
    ) : ReminderEvent
}

public fun interface PandaReminderListener {
    public fun onEvent(event: ReminderEvent)
}

@Keep
public data class ReminderLaunchPayload(
    public val isFromReminder: Boolean,
    public val event: String,
    public val scheduleId: Int,
)
