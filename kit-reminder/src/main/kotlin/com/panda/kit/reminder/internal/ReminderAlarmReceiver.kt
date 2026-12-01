package com.panda.kit.reminder.internal

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.annotation.Keep
import com.panda.kit.core.PandaKitLog
import com.panda.kit.reminder.PandaReminder
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.launch

@Keep
internal class ReminderAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context?, intent: Intent?) {
        if (context == null || intent == null) return

        val isV2Dynamic = try {
            intent.getBooleanExtra(ReminderInternalContract.EXTRA_ALARM_IS_V2_DYNAMIC, false)
        } catch (throwable: Throwable) {
            if (throwable is CancellationException) throw throwable
            false
        }
        val fallbackScheduleId = if (isV2Dynamic) {
            ReminderInternalContract.V2_DYNAMIC_ALARM_ID
        } else {
            INVALID_SCHEDULE_ID
        }
        val scheduleId = try {
            intent.getIntExtra(ReminderInternalContract.EXTRA_ALARM_SCHEDULE_ID, fallbackScheduleId)
        } catch (throwable: Throwable) {
            if (throwable is CancellationException) throw throwable
            fallbackScheduleId
        }
        if (!isV2Dynamic && scheduleId == INVALID_SCHEDULE_ID) return

        val appContext = context.applicationContext
        val pendingResult = goAsync()
        PandaReminder.internalScope.launch {
            try {
                ReminderEngine(appContext).handleAlarmFired(
                    scheduleId = scheduleId,
                    isV2Dynamic = isV2Dynamic,
                )
            } catch (throwable: Throwable) {
                if (throwable is CancellationException) throw throwable
                PandaKitLog.error(
                    tag = TAG,
                    message = "Unhandled error while handling reminder alarm id=$scheduleId.",
                    throwable = throwable,
                )
            } finally {
                try {
                    pendingResult?.finish()
                } catch (finishThrowable: Throwable) {
                    if (finishThrowable is CancellationException) throw finishThrowable
                    // Guard against OEM or unit-test stub PendingResult exceptions.
                }
            }
        }
    }

    companion object {
        private const val TAG: String = "ReminderAlarmReceiver"
        private const val INVALID_SCHEDULE_ID: Int = Int.MIN_VALUE
    }
}
