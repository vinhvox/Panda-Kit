package com.panda.kit.reminder

import android.content.Intent

public object ReminderIntentKeys {
    // Legacy keys kept 100% compatible with reminderlockscreen consumers (e.g. HomeActivity).
    public const val EXTRA_IS_FROM_LOCK_SCREEN: String = "isFromLockScreen"
    public const val EXTRA_EVENT: String = "event"

    // Structured Panda Kit keys.
    public const val EXTRA_FROM_REMINDER: String = "pandakit_from_reminder"
    public const val EXTRA_SCHEDULE_ID: String = "pandakit_schedule_id"
}

internal object ReminderIntentHelper {
    internal fun attachLaunchExtras(
        intent: Intent,
        scheduleId: Int,
        event: String,
    ) {
        intent.putExtra(ReminderIntentKeys.EXTRA_IS_FROM_LOCK_SCREEN, true)
        intent.putExtra(ReminderIntentKeys.EXTRA_FROM_REMINDER, true)
        intent.putExtra(ReminderIntentKeys.EXTRA_EVENT, event)
        intent.putExtra(ReminderIntentKeys.EXTRA_SCHEDULE_ID, scheduleId)
    }

    internal fun readLaunchPayload(intent: Intent?): ReminderLaunchPayload? {
        if (intent == null) return null
        return try {
            val isFromLegacy = intent.getBooleanExtra(ReminderIntentKeys.EXTRA_IS_FROM_LOCK_SCREEN, false)
            val isFromReminder = intent.getBooleanExtra(ReminderIntentKeys.EXTRA_FROM_REMINDER, false)
            if (!isFromLegacy && !isFromReminder) {
                null
            } else {
                val event = intent.getStringExtra(ReminderIntentKeys.EXTRA_EVENT).orEmpty()
                val scheduleId = intent.getIntExtra(ReminderIntentKeys.EXTRA_SCHEDULE_ID, -1)
                ReminderLaunchPayload(
                    isFromReminder = true,
                    event = event,
                    scheduleId = scheduleId,
                )
            }
        } catch (throwable: Throwable) {
            if (throwable is kotlin.coroutines.cancellation.CancellationException) throw throwable
            null
        }
    }

    internal fun clearLaunchExtras(intent: Intent?) {
        if (intent == null) return
        try {
            intent.removeExtra(ReminderIntentKeys.EXTRA_IS_FROM_LOCK_SCREEN)
            intent.removeExtra(ReminderIntentKeys.EXTRA_FROM_REMINDER)
            intent.removeExtra(ReminderIntentKeys.EXTRA_EVENT)
            intent.removeExtra(ReminderIntentKeys.EXTRA_SCHEDULE_ID)
        } catch (throwable: Throwable) {
            if (throwable is kotlin.coroutines.cancellation.CancellationException) throw throwable
        }
    }
}
