package com.panda.kit.reminder

import android.content.Context
import android.content.Intent
import androidx.annotation.Keep
import com.panda.kit.core.PandaKitLog
import com.panda.kit.core.PandaKitResult
import com.panda.kit.reminder.internal.ReminderAlarmScheduler
import com.panda.kit.reminder.internal.ReminderEngine
import com.panda.kit.reminder.internal.ReminderInternalContract
import com.panda.kit.reminder.internal.ReminderNotificationPoster
import com.panda.kit.reminder.internal.ReminderStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

@Keep
public object PandaReminder : PandaReminderController {
    private const val TAG: String = "PandaReminder"
    private const val SERIAL_PARALLELISM: Int = 1

    internal val internalScope: CoroutineScope = CoroutineScope(
        SupervisorJob() + Dispatchers.IO.limitedParallelism(SERIAL_PARALLELISM),
    )

    public override fun configure(
        context: Context,
        config: PandaReminderConfig,
    ) {
        val appContext = context.applicationContext
        ReminderStore(appContext).saveConfigImmediate(config)
        internalScope.launch {
            try {
                ReminderEngine(appContext).syncLatestConfig()
            } catch (throwable: Throwable) {
                if (throwable is kotlin.coroutines.cancellation.CancellationException) throw throwable
                PandaKitLog.error(
                    tag = TAG,
                    message = "Failed to persist PandaReminderConfig.",
                    throwable = throwable,
                )
            }
        }
    }

    public override fun setFullscreenRenderer(
        renderer: PandaReminderFullscreenRenderer?,
    ) {
        ReminderInternalContract.fullscreenRendererRef.set(renderer)
    }

    public override fun init(
        context: Context,
        remoteConfigJson: String,
        targetActivity: Class<*>?,
    ) {
        val appContext = context.applicationContext
        internalScope.launch {
            try {
                ReminderEngine(appContext).applyRemoteConfig(
                    remoteConfigJson = remoteConfigJson,
                    targetActivity = targetActivity,
                )
            } catch (throwable: Throwable) {
                if (throwable is kotlin.coroutines.cancellation.CancellationException) throw throwable
                PandaKitLog.error(
                    tag = TAG,
                    message = "Failed to initialize PandaReminder from remote config.",
                    throwable = throwable,
                )
            }
        }
    }

    public override fun applyRemoteConfig(
        context: Context,
        remoteConfigJson: String,
        targetActivity: Class<*>?,
    ): PandaKitResult<Int> = ReminderEngine(context.applicationContext).applyRemoteConfig(
        remoteConfigJson = remoteConfigJson,
        targetActivity = targetActivity,
    )

    public override fun schedule(
        context: Context,
        schedule: ReminderSchedule,
        targetActivity: Class<*>?,
    ): PandaKitResult<Unit> = ReminderEngine(context.applicationContext).schedule(
        schedule = schedule,
        targetActivity = targetActivity,
    )

    public override fun scheduleBatch(
        context: Context,
        schedules: List<ReminderSchedule>,
        targetActivity: Class<*>?,
    ): PandaKitResult<Int> = ReminderEngine(context.applicationContext).scheduleBatch(
        schedules = schedules,
        targetActivity = targetActivity,
    )

    public override fun cancel(
        context: Context,
        scheduleId: Int,
    ): PandaKitResult<Unit> = ReminderEngine(context.applicationContext).cancel(
        scheduleId = scheduleId,
    )

    public override fun cancelAll(
        context: Context,
    ): PandaKitResult<Unit> = ReminderEngine(context.applicationContext).cancelAll()

    public override fun setEnabled(
        context: Context,
        isEnabled: Boolean,
    ) {
        val appContext = context.applicationContext
        ReminderStore(appContext).setEnabledImmediate(isEnabled)
        internalScope.launch {
            try {
                ReminderEngine(appContext).syncLatestEnabledState()
            } catch (throwable: Throwable) {
                if (throwable is kotlin.coroutines.cancellation.CancellationException) throw throwable
                PandaKitLog.error(
                    tag = TAG,
                    message = "Failed to sync PandaReminder enabled state.",
                    throwable = throwable,
                )
            }
        }
    }

    public override fun restoreSchedules(
        context: Context,
    ): PandaKitResult<Int> = ReminderEngine(context.applicationContext).restoreSchedules()

    public override fun canPostNotifications(
        context: Context,
    ): Boolean = ReminderNotificationPoster.canPostNotifications(context.applicationContext)

    public override fun canScheduleExactAlarms(
        context: Context,
    ): Boolean = ReminderAlarmScheduler.canScheduleExactAlarms(context.applicationContext)

    public override fun canUseFullScreenIntent(
        context: Context,
    ): Boolean = ReminderNotificationPoster.canUseFullScreenIntent(context.applicationContext)

    public override fun readLaunchPayload(
        intent: Intent?,
    ): ReminderLaunchPayload? = ReminderIntentHelper.readLaunchPayload(intent)
}
