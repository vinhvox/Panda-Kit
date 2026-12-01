package com.panda.kit.reminder.internal

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.panda.kit.core.PandaKitError
import com.panda.kit.core.PandaKitLog
import com.panda.kit.core.PandaKitResult

internal class ReminderAlarmScheduler(context: Context) {
    private val appContext: Context = context.applicationContext

    internal fun scheduleAlarm(
        scheduleId: Int,
        triggerAtMillis: Long,
        isV2Dynamic: Boolean,
    ): PandaKitResult<Unit> {
        val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
            ?: return PandaKitResult.Failure(
                PandaKitError(
                    code = PandaKitError.Code.SCHEDULE_ERROR,
                    message = "AlarmManager service is unavailable.",
                ),
            )

        val requestCode = if (isV2Dynamic) {
            ReminderInternalContract.V2_DYNAMIC_ALARM_ID
        } else {
            scheduleId
        }
        val alarmIntent = buildAlarmIntent(
            scheduleId = scheduleId,
            isV2Dynamic = isV2Dynamic,
        )
        val pendingIntent = try {
            PendingIntent.getBroadcast(
                appContext,
                requestCode,
                alarmIntent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
        } catch (throwable: Throwable) {
            if (throwable is kotlin.coroutines.cancellation.CancellationException) throw throwable
            PandaKitLog.error(
                tag = TAG,
                message = "Failed to build PendingIntent for reminder id=$scheduleId.",
                throwable = throwable,
            )
            return PandaKitResult.Failure(
                PandaKitError(
                    code = PandaKitError.Code.SCHEDULE_ERROR,
                    message = throwable.message ?: "Failed to create alarm PendingIntent.",
                    cause = throwable,
                ),
            )
        } ?: return PandaKitResult.Failure(
            PandaKitError(
                code = PandaKitError.Code.SCHEDULE_ERROR,
                message = "PendingIntent.getBroadcast returned null for reminder id=$scheduleId.",
            ),
        )

        val canUseExact = canScheduleExactAlarms(appContext)
        return try {
            if (canUseExact) {
                alarmManager.setExactAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerAtMillis,
                    pendingIntent,
                )
            } else {
                alarmManager.setAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerAtMillis,
                    pendingIntent,
                )
            }
            PandaKitResult.Success(Unit)
        } catch (securityException: SecurityException) {
            PandaKitLog.warn(
                tag = TAG,
                message = "Exact alarm denied for reminder id=$scheduleId; falling back to inexact alarm.",
                throwable = securityException,
            )
            scheduleInexactFallback(
                alarmManager = alarmManager,
                scheduleId = scheduleId,
                triggerAtMillis = triggerAtMillis,
                pendingIntent = pendingIntent,
            )
        } catch (throwable: Throwable) {
            if (throwable is kotlin.coroutines.cancellation.CancellationException) throw throwable
            PandaKitLog.error(
                tag = TAG,
                message = "Failed to schedule alarm for reminder id=$scheduleId.",
                throwable = throwable,
            )
            PandaKitResult.Failure(
                PandaKitError(
                    code = PandaKitError.Code.SCHEDULE_ERROR,
                    message = throwable.message ?: "Failed to schedule alarm.",
                    cause = throwable,
                ),
            )
        }
    }

    internal fun cancelAlarm(scheduleId: Int) {
        val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val isV2Dynamic = scheduleId == ReminderInternalContract.V2_DYNAMIC_ALARM_ID
        val alarmIntent = buildAlarmIntent(
            scheduleId = scheduleId,
            isV2Dynamic = isV2Dynamic,
        )
        try {
            val existingPendingIntent = PendingIntent.getBroadcast(
                appContext,
                scheduleId,
                alarmIntent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_NO_CREATE,
            )
            if (existingPendingIntent != null) {
                alarmManager.cancel(existingPendingIntent)
                existingPendingIntent.cancel()
            }
        } catch (throwable: Throwable) {
            if (throwable is kotlin.coroutines.cancellation.CancellationException) throw throwable
            PandaKitLog.warn(
                tag = TAG,
                message = "Failed to cancel alarm for reminder id=$scheduleId.",
                throwable = throwable,
            )
        }
    }

    private fun scheduleInexactFallback(
        alarmManager: AlarmManager,
        scheduleId: Int,
        triggerAtMillis: Long,
        pendingIntent: PendingIntent,
    ): PandaKitResult<Unit> = try {
        alarmManager.setAndAllowWhileIdle(
            AlarmManager.RTC_WAKEUP,
            triggerAtMillis,
            pendingIntent,
        )
        PandaKitResult.Success(Unit)
    } catch (fallbackThrowable: Throwable) {
        if (fallbackThrowable is kotlin.coroutines.cancellation.CancellationException) throw fallbackThrowable
        PandaKitLog.error(
            tag = TAG,
            message = "Fallback inexact alarm failed for reminder id=$scheduleId.",
            throwable = fallbackThrowable,
        )
        PandaKitResult.Failure(
            PandaKitError(
                code = PandaKitError.Code.SCHEDULE_ERROR,
                message = fallbackThrowable.message ?: "Fallback inexact alarm failed.",
                cause = fallbackThrowable,
            ),
        )
    }

    private fun buildAlarmIntent(
        scheduleId: Int,
        isV2Dynamic: Boolean,
    ): Intent = Intent(appContext, ReminderAlarmReceiver::class.java).apply {
        action = ACTION_REMINDER_ALARM
        putExtra(ReminderInternalContract.EXTRA_ALARM_SCHEDULE_ID, scheduleId)
        putExtra(ReminderInternalContract.EXTRA_ALARM_IS_V2_DYNAMIC, isV2Dynamic)
    }

    companion object {
        private const val TAG: String = "ReminderAlarmScheduler"
        internal const val ACTION_REMINDER_ALARM: String = "com.panda.kit.reminder.ACTION_ALARM_TRIGGER"

        internal fun canScheduleExactAlarms(context: Context): Boolean {
            val appContext = context.applicationContext
            val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
                ?: return false
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                try {
                    alarmManager.canScheduleExactAlarms()
                } catch (throwable: Throwable) {
                    if (throwable is kotlin.coroutines.cancellation.CancellationException) throw throwable
                    false
                }
            } else {
                true
            }
        }
    }
}
