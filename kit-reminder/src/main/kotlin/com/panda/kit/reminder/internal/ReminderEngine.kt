package com.panda.kit.reminder.internal

import android.content.Context
import com.panda.kit.core.PandaKitError
import com.panda.kit.core.PandaKitLog
import com.panda.kit.core.PandaKitResult
import com.panda.kit.core.fold
import com.panda.kit.core.safePandaCatching
import com.panda.kit.reminder.ReminderEvent
import com.panda.kit.reminder.ReminderSchedule

internal class ReminderEngine(context: Context) {
    private val appContext: Context = context.applicationContext
    private val store: ReminderStore = ReminderStore(appContext)
    private val alarmScheduler: ReminderAlarmScheduler = ReminderAlarmScheduler(appContext)
    private val notificationPoster: ReminderNotificationPoster = ReminderNotificationPoster(appContext)

    internal fun syncLatestConfig() {
        synchronized(engineLock) {
            store.flushLatestVolatileConfig()
        }
    }

    internal fun applyRemoteConfig(
        remoteConfigJson: String,
        targetActivity: Class<*>? = null,
        nowMillis: Long = System.currentTimeMillis(),
    ): PandaKitResult<Int> = synchronized(engineLock) {
        store.updateTargetActivity(targetActivity)
        ReminderScheduleCodec.parseRemoteConfig(remoteConfigJson).fold(
            onSuccess = { v2Config -> applyV2RemoteConfig(v2Config, nowMillis) },
            onFailure = { error ->
                PandaKitLog.warn(TAG, "Failed to apply remote config: ${error.message}", error.cause)
                reportError(error)
                PandaKitResult.Failure(error)
            },
        )
    }

    internal fun schedule(
        schedule: ReminderSchedule,
        targetActivity: Class<*>? = null,
        nowMillis: Long = System.currentTimeMillis(),
    ): PandaKitResult<Unit> = synchronized(engineLock) {
        if (schedule.title.isBlank() && schedule.content.isBlank()) {
            val validationError = PandaKitError(
                code = PandaKitError.Code.INVALID_ARGUMENT,
                message = "Reminder title and content must not both be blank.",
            )
            reportError(validationError)
            return@synchronized PandaKitResult.Failure(validationError)
        }

        val outerResult = safePandaCatching(defaultErrorCode = PandaKitError.Code.SCHEDULE_ERROR) {
            store.updateTargetActivity(targetActivity)
            store.upsertLocalSchedule(schedule)
            if (!store.isEnabled()) return@safePandaCatching PandaKitResult.Success(Unit)

            val persistedConfig = store.readConfig()
            val triggerAtMillis = ReminderTimeCalculator.computeNextTriggerMillis(schedule, nowMillis)
            alarmScheduler.scheduleAlarm(schedule.id, triggerAtMillis, isV2Dynamic = false).fold(
                onSuccess = {
                    emitScheduledState(
                        persistedConfig = persistedConfig,
                        scheduleId = schedule.id,
                        triggerAtMillis = triggerAtMillis,
                        source = ReminderInternalContract.SOURCE_LOCAL,
                    )
                    PandaKitResult.Success(Unit)
                },
                onFailure = { error -> PandaKitResult.Failure(error) },
            )
        }
        outerResult.fold(
            onSuccess = { innerResult ->
                innerResult.errorOrNull()?.let { error -> reportError(error) }
                innerResult
            },
            onFailure = { outerError ->
                reportError(outerError)
                PandaKitResult.Failure(outerError)
            },
        )
    }

    internal fun scheduleBatch(
        schedules: List<ReminderSchedule>,
        targetActivity: Class<*>? = null,
        nowMillis: Long = System.currentTimeMillis(),
    ): PandaKitResult<Int> = synchronized(engineLock) {
        store.updateTargetActivity(targetActivity)
        if (schedules.isEmpty()) return@synchronized PandaKitResult.Success(0)

        val validDeduplicatedSchedules = schedules
            .filterNot { candidate -> candidate.title.isBlank() && candidate.content.isBlank() }
            .associateBy { candidate -> candidate.id }
            .values
            .toList()
        if (validDeduplicatedSchedules.isEmpty()) {
            val validationError = PandaKitError(
                code = PandaKitError.Code.INVALID_ARGUMENT,
                message = "All provided schedules had blank title and content.",
            )
            reportError(validationError)
            return@synchronized PandaKitResult.Failure(validationError)
        }

        safePandaCatching(defaultErrorCode = PandaKitError.Code.SCHEDULE_ERROR) {
            store.upsertLocalSchedules(validDeduplicatedSchedules)
            if (!store.isEnabled()) return@safePandaCatching 0
            scheduleStaticList(
                schedules = validDeduplicatedSchedules,
                persistedConfig = store.readConfig(),
                source = ReminderInternalContract.SOURCE_LOCAL,
                nowMillis = nowMillis,
            )
        }
    }

    internal fun cancel(scheduleId: Int): PandaKitResult<Unit> = synchronized(engineLock) {
        safePandaCatching(defaultErrorCode = PandaKitError.Code.STORAGE_ERROR) {
            store.removeScheduleEverywhere(scheduleId)
            alarmScheduler.cancelAlarm(scheduleId)
            ReminderInternalContract.trackReminderAnalytics(
                persistedConfig = store.readConfig(),
                suffix = ReminderInternalContract.ANALYTICS_SUFFIX_CANCELLED,
                params = mapOf(
                    ReminderInternalContract.PARAM_SCHEDULE_ID to scheduleId,
                ),
            )
        }
    }

    internal fun cancelAll(): PandaKitResult<Unit> = synchronized(engineLock) {
        safePandaCatching(defaultErrorCode = PandaKitError.Code.STORAGE_ERROR) {
            val clearedSnapshot = store.clearAllSchedules()
            clearedSnapshot.allScheduleIds.forEach { scheduleId -> alarmScheduler.cancelAlarm(scheduleId) }
            alarmScheduler.cancelAlarm(ReminderInternalContract.V2_DYNAMIC_ALARM_ID)
            ReminderInternalContract.trackReminderAnalytics(
                persistedConfig = store.readConfig(),
                suffix = ReminderInternalContract.ANALYTICS_SUFFIX_CANCELLED,
                params = mapOf(
                    ReminderInternalContract.PARAM_SCOPE to "all",
                ),
            )
        }
    }

    internal fun syncLatestEnabledState() {
        synchronized(engineLock) {
            val currentEnabled = store.flushLatestVolatileEnabled()
            if (!currentEnabled) {
                val activeIds = store.collectAllActiveScheduleIds()
                val legacyV1Ids = store.drainLegacyV1TrackedIds()
                (activeIds + legacyV1Ids).forEach { scheduleId -> alarmScheduler.cancelAlarm(scheduleId) }
                alarmScheduler.cancelAlarm(ReminderInternalContract.V2_DYNAMIC_ALARM_ID)
            } else {
                restoreSchedules()
            }
        }
    }

    internal fun restoreSchedules(
        nowMillis: Long = System.currentTimeMillis(),
    ): PandaKitResult<Int> = synchronized(engineLock) {
        safePandaCatching(defaultErrorCode = PandaKitError.Code.SCHEDULE_ERROR) {
            if (!store.isEnabled()) return@safePandaCatching 0

            val persistedConfig = store.readConfig()
            val localSchedules = store.readLocalSchedules()
            val localScheduleIds = localSchedules.map { schedule -> schedule.id }.toSet()
            val legacyV1Ids = store.drainLegacyV1TrackedIds()
            (legacyV1Ids - localScheduleIds).forEach { staleId -> alarmScheduler.cancelAlarm(staleId) }
            var restoredCount = 0

            when (store.readRemoteMode()) {
                RemoteConfigMode.V2 -> {
                    val v2Config = store.readV2Config()
                    if (v2Config != null && v2Config.isEnabled && v2Config.contents.isNotEmpty()) {
                        val nextTriggerMillis = ReminderTimeCalculator.computeNextV2TriggerMillis(
                            targetHours = v2Config.targetHours,
                            repeatIntervalMinutes = v2Config.repeatIntervalMinutes,
                            shouldTriggerAfterInterval = false,
                            nowMillis = nowMillis,
                        )
                        val scheduleResult = alarmScheduler.scheduleAlarm(
                            scheduleId = ReminderInternalContract.V2_DYNAMIC_ALARM_ID,
                            triggerAtMillis = nextTriggerMillis,
                            isV2Dynamic = true,
                        )
                        if (scheduleResult.isSuccess) {
                            restoredCount += 1
                            emitScheduledState(
                                persistedConfig = persistedConfig,
                                scheduleId = ReminderInternalContract.V2_DYNAMIC_ALARM_ID,
                                triggerAtMillis = nextTriggerMillis,
                                source = ReminderInternalContract.SOURCE_REMOTE_V2,
                            )
                        }
                    }
                }
                RemoteConfigMode.NONE -> Unit
            }

            restoredCount += scheduleStaticList(
                schedules = localSchedules,
                persistedConfig = persistedConfig,
                source = ReminderInternalContract.SOURCE_LOCAL,
                nowMillis = nowMillis,
            )
            restoredCount
        }
    }

    internal fun handleAlarmFired(
        scheduleId: Int,
        isV2Dynamic: Boolean,
        nowMillis: Long = System.currentTimeMillis(),
    ) {
        synchronized(engineLock) {
            if (!store.isEnabled()) return
            val persistedConfig = store.readConfig()
            if (isV2Dynamic) {
                handleV2AlarmFired(persistedConfig, nowMillis)
            } else {
                handleStaticAlarmFired(scheduleId, persistedConfig, nowMillis)
            }
        }
    }

    private fun applyV2RemoteConfig(
        config: V2RemoteConfig,
        nowMillis: Long,
    ): PandaKitResult<Int> {
        val outerResult = safePandaCatching(defaultErrorCode = PandaKitError.Code.SCHEDULE_ERROR) {
            val localScheduleIds = store.readLocalSchedules().map { schedule -> schedule.id }.toSet()
            val previousV1Ids = store.saveV2RemoteConfig(config)
            (previousV1Ids - localScheduleIds).forEach { staleId -> alarmScheduler.cancelAlarm(staleId) }

            val persistedConfig = store.readConfig()
            ReminderInternalContract.trackReminderAnalytics(
                persistedConfig = persistedConfig,
                suffix = ReminderInternalContract.ANALYTICS_SUFFIX_REMOTE_CONFIG_APPLIED,
                params = mapOf(
                    ReminderInternalContract.PARAM_IS_ENABLED to config.isEnabled,
                    ReminderInternalContract.PARAM_MAX_PER_DAY to config.maxDisplayPerDay,
                    ReminderInternalContract.PARAM_INTERVAL_MIN to config.repeatIntervalMinutes,
                    ReminderInternalContract.PARAM_CONTENT_COUNT to config.contents.size,
                ),
            )

            if (!config.isEnabled || config.contents.isEmpty() || !store.isEnabled()) {
                alarmScheduler.cancelAlarm(ReminderInternalContract.V2_DYNAMIC_ALARM_ID)
                return@safePandaCatching PandaKitResult.Success(0)
            }

            val triggerAtMillis = ReminderTimeCalculator.computeNextV2TriggerMillis(
                targetHours = config.targetHours,
                repeatIntervalMinutes = config.repeatIntervalMinutes,
                shouldTriggerAfterInterval = false,
                nowMillis = nowMillis,
            )
            alarmScheduler.scheduleAlarm(
                scheduleId = ReminderInternalContract.V2_DYNAMIC_ALARM_ID,
                triggerAtMillis = triggerAtMillis,
                isV2Dynamic = true,
            ).fold(
                onSuccess = {
                    emitScheduledState(
                        persistedConfig = persistedConfig,
                        scheduleId = ReminderInternalContract.V2_DYNAMIC_ALARM_ID,
                        triggerAtMillis = triggerAtMillis,
                        source = ReminderInternalContract.SOURCE_REMOTE_V2,
                    )
                    PandaKitResult.Success(1)
                },
                onFailure = { error -> PandaKitResult.Failure(error) },
            )
        }
        return outerResult.fold(
            onSuccess = { innerResult ->
                innerResult.errorOrNull()?.let { error -> reportError(error) }
                innerResult
            },
            onFailure = { outerError ->
                reportError(outerError)
                PandaKitResult.Failure(outerError)
            },
        )
    }

    private fun handleV2AlarmFired(
        persistedConfig: PersistedReminderConfig,
        nowMillis: Long,
    ) {
        val v2Config = store.readV2Config() ?: run {
            alarmScheduler.cancelAlarm(ReminderInternalContract.V2_DYNAMIC_ALARM_ID)
            return
        }

        val currentState = store.readV2RuntimeState()
        when (val decision = ReminderTimeCalculator.evaluateV2AlarmTurn(v2Config, currentState, nowMillis)) {
            V2TurnDecision.DisabledOrEmpty -> {
                alarmScheduler.cancelAlarm(ReminderInternalContract.V2_DYNAMIC_ALARM_ID)
            }
            is V2TurnDecision.SkippedDailyCap -> {
                store.saveV2RuntimeState(decision.updatedState)
                ReminderInternalContract.dispatchEvent(
                    ReminderEvent.SkippedDailyCap(decision.displayedToday, decision.maxDisplayPerDay),
                )
                ReminderInternalContract.trackReminderAnalytics(
                    persistedConfig = persistedConfig,
                    suffix = ReminderInternalContract.ANALYTICS_SUFFIX_SKIPPED_CAP,
                    params = mapOf(
                        ReminderInternalContract.PARAM_DISPLAYED_TODAY to decision.displayedToday,
                        ReminderInternalContract.PARAM_MAX_PER_DAY to decision.maxDisplayPerDay,
                    ),
                )
                scheduleNextV2Alarm(persistedConfig, decision.nextTriggerAtMillis)
            }
            is V2TurnDecision.ShowContent -> {
                notificationPoster.postV2Notification(decision.item, persistedConfig)
                store.saveV2RuntimeState(decision.updatedState)
                scheduleNextV2Alarm(persistedConfig, decision.nextTriggerAtMillis)
            }
        }
    }

    private fun handleStaticAlarmFired(
        scheduleId: Int,
        persistedConfig: PersistedReminderConfig,
        nowMillis: Long,
    ) {
        val schedule = store.findScheduleById(scheduleId) ?: return
        notificationPoster.postScheduleNotification(schedule, persistedConfig)

        if (schedule.isRepeating) {
            val nextTriggerAtMillis = ReminderTimeCalculator.computeNextTriggerMillis(schedule, nowMillis)
            val rescheduleResult = alarmScheduler.scheduleAlarm(schedule.id, nextTriggerAtMillis, isV2Dynamic = false)
            if (rescheduleResult.isSuccess) {
                emitScheduledState(
                    persistedConfig = persistedConfig,
                    scheduleId = schedule.id,
                    triggerAtMillis = nextTriggerAtMillis,
                    source = ReminderInternalContract.SOURCE_LOCAL,
                )
            }
        } else {
            store.removeScheduleEverywhere(schedule.id)
        }
    }

    private fun scheduleStaticList(
        schedules: List<ReminderSchedule>,
        persistedConfig: PersistedReminderConfig,
        source: String,
        nowMillis: Long,
    ): Int {
        var scheduledCount = 0
        schedules.associateBy { schedule -> schedule.id }.values.forEach { schedule ->
            val triggerAtMillis = ReminderTimeCalculator.computeNextTriggerMillis(schedule, nowMillis)
            alarmScheduler.scheduleAlarm(schedule.id, triggerAtMillis, isV2Dynamic = false).fold(
                onSuccess = {
                    scheduledCount += 1
                    emitScheduledState(
                        persistedConfig = persistedConfig,
                        scheduleId = schedule.id,
                        triggerAtMillis = triggerAtMillis,
                        source = source,
                    )
                },
                onFailure = { error -> reportError(error, persistedConfig) },
            )
        }
        return scheduledCount
    }

    private fun scheduleNextV2Alarm(
        persistedConfig: PersistedReminderConfig,
        nextTriggerAtMillis: Long,
    ) {
        alarmScheduler.scheduleAlarm(
            scheduleId = ReminderInternalContract.V2_DYNAMIC_ALARM_ID,
            triggerAtMillis = nextTriggerAtMillis,
            isV2Dynamic = true,
        ).fold(
            onSuccess = {
                emitScheduledState(
                    persistedConfig = persistedConfig,
                    scheduleId = ReminderInternalContract.V2_DYNAMIC_ALARM_ID,
                    triggerAtMillis = nextTriggerAtMillis,
                    source = ReminderInternalContract.SOURCE_REMOTE_V2,
                )
            },
            onFailure = { error -> reportError(error, persistedConfig) },
        )
    }

    private fun reportError(
        error: PandaKitError,
        persistedConfig: PersistedReminderConfig = store.readConfig(),
    ) {
        ReminderInternalContract.dispatchEvent(ReminderEvent.Error(error))
        ReminderInternalContract.trackReminderError(persistedConfig, error)
    }

    private fun emitScheduledState(
        persistedConfig: PersistedReminderConfig,
        scheduleId: Int,
        triggerAtMillis: Long,
        source: String,
    ) {
        ReminderInternalContract.dispatchEvent(
            ReminderEvent.Scheduled(scheduleId = scheduleId, triggerAtMillis = triggerAtMillis),
        )
        ReminderInternalContract.trackReminderAnalytics(
            persistedConfig = persistedConfig,
            suffix = ReminderInternalContract.ANALYTICS_SUFFIX_SCHEDULED,
            params = mapOf(
                ReminderInternalContract.PARAM_SCHEDULE_ID to scheduleId,
                ReminderInternalContract.PARAM_TRIGGER_AT_MS to triggerAtMillis,
                ReminderInternalContract.PARAM_SOURCE to source,
            ),
        )
    }

    companion object {
        private const val TAG: String = "ReminderEngine"
        private val engineLock: Any = Any()
    }
}
