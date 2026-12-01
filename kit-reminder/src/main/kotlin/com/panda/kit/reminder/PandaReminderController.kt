package com.panda.kit.reminder

import android.app.Activity
import android.content.Context
import android.content.Intent
import com.panda.kit.core.PandaKitAnalytics
import com.panda.kit.core.PandaKitError
import com.panda.kit.core.PandaKitResult
import com.panda.kit.reminder.internal.ReminderInternalContract
import com.panda.kit.reminder.internal.ReminderLaunchObserver
import kotlin.coroutines.cancellation.CancellationException

public interface PandaReminderController {
    public fun configure(
        context: Context,
        config: PandaReminderConfig,
    )

    public fun configure(
        context: Context,
        block: PandaReminderConfig.Builder.() -> Unit,
    ): Unit = configure(
        context = context,
        config = pandaReminderConfig(block),
    )

    public fun setFullscreenRenderer(
        renderer: PandaReminderFullscreenRenderer?,
    )

    public fun init(
        context: Context,
        remoteConfigJson: String,
        targetActivity: Class<*>? = null,
    )

    public fun applyRemoteConfig(
        context: Context,
        remoteConfigJson: String,
        targetActivity: Class<*>? = null,
    ): PandaKitResult<Int>

    public fun schedule(
        context: Context,
        schedule: ReminderSchedule,
        targetActivity: Class<*>? = null,
    ): PandaKitResult<Unit>

    public fun scheduleBatch(
        context: Context,
        schedules: List<ReminderSchedule>,
        targetActivity: Class<*>? = null,
    ): PandaKitResult<Int>

    public fun cancel(
        context: Context,
        scheduleId: Int,
    ): PandaKitResult<Unit>

    public fun cancelAll(
        context: Context,
    ): PandaKitResult<Unit>

    public fun setEnabled(
        context: Context,
        isEnabled: Boolean,
    )

    public fun restoreSchedules(
        context: Context,
    ): PandaKitResult<Int>

    public fun canPostNotifications(
        context: Context,
    ): Boolean

    public fun canScheduleExactAlarms(
        context: Context,
    ): Boolean

    public fun canUseFullScreenIntent(
        context: Context,
    ): Boolean

    public fun readLaunchPayload(
        intent: Intent?,
    ): ReminderLaunchPayload?

    public fun syncRemoteConfig(
        context: Context,
        key: String = PandaReminderConfig.DEFAULT_REMOTE_CONFIG_KEY,
        targetActivity: Class<*>? = null,
        fetchString: (String) -> String?,
    ): PandaKitResult<Int> {
        val rawJson = try {
            fetchString(key)
        } catch (throwable: Throwable) {
            if (throwable is CancellationException) throw throwable
            return PandaKitResult.Failure(
                PandaKitError(
                    code = PandaKitError.Code.UNKNOWN,
                    message = throwable.message ?: throwable::class.java.simpleName,
                    cause = throwable,
                ),
            )
        }
        if (rawJson.isNullOrBlank()) {
            return PandaKitResult.Success(0)
        }
        return applyRemoteConfig(
            context = context,
            remoteConfigJson = rawJson,
            targetActivity = targetActivity,
        )
    }

    public fun consumeLaunchPayload(
        intent: Intent?,
    ): ReminderLaunchPayload? {
        val payload = readLaunchPayload(intent) ?: return null
        if (payload.isFromReminder) {
            ReminderIntentHelper.clearLaunchExtras(intent)
            val runtimeConfig = ReminderInternalContract.activeRuntimeConfig.get()
            if (runtimeConfig.isAnalyticsEnabled) {
                val resolvedPrefix = runtimeConfig.analyticsEventPrefix
                    .ifBlank { PandaReminderConfig.DEFAULT_ANALYTICS_PREFIX }
                PandaKitAnalytics.track(
                    eventName = "${resolvedPrefix}_${ReminderInternalContract.ANALYTICS_SUFFIX_NOTIFICATION_OPEN}",
                    params = mapOf(
                        ReminderInternalContract.PARAM_SCHEDULE_ID to payload.scheduleId,
                        ReminderInternalContract.PARAM_EVENT to payload.event,
                    ),
                )
            }
        }
        return payload
    }

    public fun observeLaunchPayload(
        activity: Activity,
        onPayload: (ReminderLaunchPayload) -> Unit,
    ): Unit = ReminderLaunchObserver.observe(
        controller = this,
        activity = activity,
        onPayload = onPayload,
    )
}
