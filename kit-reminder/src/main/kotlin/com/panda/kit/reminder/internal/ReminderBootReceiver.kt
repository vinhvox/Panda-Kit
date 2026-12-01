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
internal class ReminderBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context?, intent: Intent?) {
        if (context == null) return
        val action = intent?.action ?: return
        if (action !in SUPPORTED_ACTIONS) return

        val appContext = context.applicationContext
        val pendingResult = goAsync()
        PandaReminder.internalScope.launch {
            try {
                PandaReminder.restoreSchedules(appContext)
            } catch (throwable: Throwable) {
                if (throwable is CancellationException) throw throwable
                PandaKitLog.error(
                    tag = TAG,
                    message = "Unhandled error while restoring schedules on action=$action.",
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
        private const val TAG: String = "ReminderBootReceiver"

        private val SUPPORTED_ACTIONS: Set<String> = setOf(
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
        )
    }
}
