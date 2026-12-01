package com.panda.kit.reminder.testing

import android.content.Context
import android.content.Intent
import com.panda.kit.core.PandaKitAnalytics
import com.panda.kit.core.PandaKitError
import com.panda.kit.core.PandaKitResult
import com.panda.kit.reminder.PandaReminderConfig
import com.panda.kit.reminder.PandaReminderController
import com.panda.kit.reminder.PandaReminderFullscreenRenderer
import com.panda.kit.reminder.ReminderDismissSource
import com.panda.kit.reminder.ReminderDisplayType
import com.panda.kit.reminder.ReminderEvent
import com.panda.kit.reminder.ReminderIntentKeys
import com.panda.kit.reminder.ReminderLaunchPayload
import com.panda.kit.reminder.ReminderSchedule
import com.panda.kit.reminder.ReminderUiModel
import java.util.Locale

public class FakePandaReminder : PandaReminderController {
    private val recordedRemoteConfigs: MutableList<String> = mutableListOf()
    private val persistedSchedules: MutableMap<Int, ReminderSchedule> = LinkedHashMap()
    private val activeSchedules: MutableMap<Int, ReminderSchedule> = LinkedHashMap()
    private val recordedEvents: MutableList<ReminderEvent> = mutableListOf()

    private var activeFullscreenRenderer: PandaReminderFullscreenRenderer? = null

    public var configuredConfig: PandaReminderConfig? = null
        private set

    public val fullscreenRenderer: PandaReminderFullscreenRenderer?
        get() = activeFullscreenRenderer

    public var lastTargetActivityClass: Class<*>? = null
        private set

    public var restoreCallCount: Int = 0
        private set

    public val appliedRemoteConfigs: List<String>
        get() = recordedRemoteConfigs.toList()

    public val scheduledReminders: Map<Int, ReminderSchedule>
        get() = activeSchedules.toMap()

    public val emittedEvents: List<ReminderEvent>
        get() = recordedEvents.toList()

    public var isEnabled: Boolean = true
        private set

    public var areNotificationsPermitted: Boolean = true
    public var areExactAlarmsPermitted: Boolean = true
    public var isFullScreenIntentPermitted: Boolean = true
    public var forcedError: PandaKitError? = null

    public val simulatedLaunchPayloads: MutableMap<String, ReminderLaunchPayload> = LinkedHashMap()
    public var defaultLaunchPayload: ReminderLaunchPayload? = null

    public override fun configure(
        context: Context,
        config: PandaReminderConfig,
    ) {
        configuredConfig = config
        if (config.targetActivityClass != null) {
            lastTargetActivityClass = config.targetActivityClass
        }
    }

    public override fun setFullscreenRenderer(
        renderer: PandaReminderFullscreenRenderer?,
    ) {
        activeFullscreenRenderer = renderer
    }

    public override fun init(
        context: Context,
        remoteConfigJson: String,
        targetActivity: Class<*>?,
    ) {
        if (targetActivity != null) {
            lastTargetActivityClass = targetActivity
        }
        applyRemoteConfig(
            context = context,
            remoteConfigJson = remoteConfigJson,
            targetActivity = targetActivity,
        )
    }

    public override fun applyRemoteConfig(
        context: Context,
        remoteConfigJson: String,
        targetActivity: Class<*>?,
    ): PandaKitResult<Int> {
        if (targetActivity != null) {
            lastTargetActivityClass = targetActivity
        }
        val activeError = forcedError
        if (activeError != null) {
            recordAndDispatchEvent(ReminderEvent.Error(activeError))
            return PandaKitResult.Failure(activeError)
        }

        val trimmedJson = remoteConfigJson.trim()
        if (!isPlausibleV2JsonObject(trimmedJson)) {
            val jsonError = PandaKitError(
                code = PandaKitError.Code.INVALID_JSON,
                message = "Remote config JSON must be a non-blank V2 JSON object.",
            )
            recordAndDispatchEvent(ReminderEvent.Error(jsonError))
            return PandaKitResult.Failure(jsonError)
        }

        recordedRemoteConfigs.add(remoteConfigJson)
        val parsedScheduleCount = ID_FIELD_REGEX.findAll(trimmedJson).count()
        trackAnalyticsIfEnabled(
            suffix = SUFFIX_REMOTE_CONFIG_APPLIED,
            params = mapOf(
                PARAM_IS_ENABLED to (extractBooleanField(trimmedJson, ENABLED_FIELD_REGEX) ?: true),
                PARAM_MAX_PER_DAY to (extractIntField(trimmedJson, MAX_PER_DAY_FIELD_REGEX) ?: 0),
                PARAM_INTERVAL_MIN to (extractIntField(trimmedJson, INTERVAL_MIN_FIELD_REGEX) ?: 0),
                PARAM_CONTENT_COUNT to parsedScheduleCount,
            ),
        )
        return PandaKitResult.Success(parsedScheduleCount)
    }

    public override fun schedule(
        context: Context,
        schedule: ReminderSchedule,
        targetActivity: Class<*>?,
    ): PandaKitResult<Unit> {
        if (targetActivity != null) {
            lastTargetActivityClass = targetActivity
        }
        val activeError = forcedError
        if (activeError != null) {
            recordAndDispatchEvent(ReminderEvent.Error(activeError))
            return PandaKitResult.Failure(activeError)
        }

        persistedSchedules[schedule.id] = schedule
        if (isEnabled) {
            activeSchedules[schedule.id] = schedule
            val triggerAtMillis = resolveRepresentativeTriggerMillis(schedule)
            recordAndDispatchEvent(
                ReminderEvent.Scheduled(
                    scheduleId = schedule.id,
                    triggerAtMillis = triggerAtMillis,
                ),
            )
            trackAnalyticsIfEnabled(
                suffix = SUFFIX_SCHEDULED,
                params = mapOf(
                    PARAM_SCHEDULE_ID to schedule.id,
                    PARAM_TRIGGER_AT_MS to triggerAtMillis,
                    PARAM_SOURCE to SOURCE_LOCAL,
                ),
            )
        }
        return PandaKitResult.Success(Unit)
    }

    public override fun scheduleBatch(
        context: Context,
        schedules: List<ReminderSchedule>,
        targetActivity: Class<*>?,
    ): PandaKitResult<Int> {
        if (targetActivity != null) {
            lastTargetActivityClass = targetActivity
        }
        val activeError = forcedError
        if (activeError != null) {
            recordAndDispatchEvent(ReminderEvent.Error(activeError))
            return PandaKitResult.Failure(activeError)
        }

        var scheduledCount = 0
        for (schedule in schedules) {
            persistedSchedules[schedule.id] = schedule
            if (isEnabled) {
                activeSchedules[schedule.id] = schedule
                scheduledCount += 1
                val triggerAtMillis = resolveRepresentativeTriggerMillis(schedule)
                recordAndDispatchEvent(
                    ReminderEvent.Scheduled(
                        scheduleId = schedule.id,
                        triggerAtMillis = triggerAtMillis,
                    ),
                )
                trackAnalyticsIfEnabled(
                    suffix = SUFFIX_SCHEDULED,
                    params = mapOf(
                        PARAM_SCHEDULE_ID to schedule.id,
                        PARAM_TRIGGER_AT_MS to triggerAtMillis,
                        PARAM_SOURCE to SOURCE_LOCAL,
                    ),
                )
            }
        }
        return PandaKitResult.Success(scheduledCount)
    }

    public override fun cancel(
        context: Context,
        scheduleId: Int,
    ): PandaKitResult<Unit> {
        val activeError = forcedError
        if (activeError != null) {
            recordAndDispatchEvent(ReminderEvent.Error(activeError))
            return PandaKitResult.Failure(activeError)
        }

        persistedSchedules.remove(scheduleId)
        activeSchedules.remove(scheduleId)
        trackAnalyticsIfEnabled(
            suffix = SUFFIX_CANCELLED,
            params = mapOf(PARAM_SCHEDULE_ID to scheduleId),
        )
        return PandaKitResult.Success(Unit)
    }

    public override fun cancelAll(
        context: Context,
    ): PandaKitResult<Unit> {
        val activeError = forcedError
        if (activeError != null) {
            recordAndDispatchEvent(ReminderEvent.Error(activeError))
            return PandaKitResult.Failure(activeError)
        }

        persistedSchedules.clear()
        activeSchedules.clear()
        trackAnalyticsIfEnabled(
            suffix = SUFFIX_CANCELLED,
            params = mapOf(PARAM_SCOPE to "all"),
        )
        return PandaKitResult.Success(Unit)
    }

    public override fun setEnabled(
        context: Context,
        isEnabled: Boolean,
    ) {
        this.isEnabled = isEnabled
        if (!isEnabled) {
            activeSchedules.clear()
        } else {
            activeSchedules.clear()
            activeSchedules.putAll(persistedSchedules)
        }
    }

    public override fun restoreSchedules(
        context: Context,
    ): PandaKitResult<Int> {
        val activeError = forcedError
        if (activeError != null) {
            recordAndDispatchEvent(ReminderEvent.Error(activeError))
            return PandaKitResult.Failure(activeError)
        }

        restoreCallCount += 1
        if (!isEnabled) {
            activeSchedules.clear()
            return PandaKitResult.Success(0)
        }

        activeSchedules.clear()
        activeSchedules.putAll(persistedSchedules)
        return PandaKitResult.Success(activeSchedules.size)
    }

    public override fun canPostNotifications(
        context: Context,
    ): Boolean = areNotificationsPermitted

    public override fun canScheduleExactAlarms(
        context: Context,
    ): Boolean = areExactAlarmsPermitted

    public override fun canUseFullScreenIntent(
        context: Context,
    ): Boolean = isFullScreenIntentPermitted

    public override fun readLaunchPayload(
        intent: Intent?,
    ): ReminderLaunchPayload? {
        if (intent == null) {
            return defaultLaunchPayload
        }

        val intentAction = try {
            intent.action
        } catch (throwable: Throwable) {
            if (throwable is kotlin.coroutines.cancellation.CancellationException) throw throwable
            null
        }
        if (intentAction != null) {
            simulatedLaunchPayloads[intentAction]?.let { simulatedPayload ->
                return simulatedPayload
            }
        }

        defaultLaunchPayload?.let { fallbackPayload ->
            return fallbackPayload
        }

        return try {
            val isFromLegacy = intent.getBooleanExtra(ReminderIntentKeys.EXTRA_IS_FROM_LOCK_SCREEN, false)
            val isFromReminder = intent.getBooleanExtra(ReminderIntentKeys.EXTRA_FROM_REMINDER, false)
            if (!isFromLegacy && !isFromReminder) {
                null
            } else {
                ReminderLaunchPayload(
                    isFromReminder = true,
                    event = intent.getStringExtra(ReminderIntentKeys.EXTRA_EVENT).orEmpty(),
                    scheduleId = intent.getIntExtra(ReminderIntentKeys.EXTRA_SCHEDULE_ID, DEFAULT_MISSING_SCHEDULE_ID),
                )
            }
        } catch (throwable: Throwable) {
            if (throwable is kotlin.coroutines.cancellation.CancellationException) throw throwable
            null
        }
    }

    public override fun consumeLaunchPayload(
        intent: Intent?,
    ): ReminderLaunchPayload? {
        val payload = readLaunchPayload(intent) ?: return null
        if (payload.isFromReminder) {
            try {
                intent?.removeExtra(ReminderIntentKeys.EXTRA_IS_FROM_LOCK_SCREEN)
                intent?.removeExtra(ReminderIntentKeys.EXTRA_FROM_REMINDER)
                intent?.removeExtra(ReminderIntentKeys.EXTRA_EVENT)
                intent?.removeExtra(ReminderIntentKeys.EXTRA_SCHEDULE_ID)
            } catch (throwable: Throwable) {
                if (throwable is kotlin.coroutines.cancellation.CancellationException) throw throwable
            }
            trackAnalyticsIfEnabled(
                suffix = SUFFIX_NOTIFICATION_OPEN,
                params = mapOf(
                    PARAM_SCHEDULE_ID to payload.scheduleId,
                    PARAM_EVENT to payload.event,
                ),
            )
        }
        return payload
    }

    public fun simulateFullscreenShown(model: ReminderUiModel) {
        invokeSafely { configuredConfig?.callbacks?.onFullscreenShown?.invoke(model) }
        recordAndDispatchEvent(
            ReminderEvent.Displayed(
                scheduleId = model.scheduleId,
                event = model.event,
                displayType = ReminderDisplayType.FULL_SCREEN,
                isFullScreenLaunched = true,
            ),
        )
        trackAnalyticsIfEnabled(
            suffix = SUFFIX_FULLSCREEN_SHOWN,
            params = mapOf(
                PARAM_SCHEDULE_ID to model.scheduleId,
                PARAM_EVENT to model.event,
                PARAM_UI_MODE to resolveSimulatedUiMode(),
            ),
        )
    }

    public fun simulateCtaClick(model: ReminderUiModel): Boolean {
        recordAndDispatchEvent(
            ReminderEvent.Opened(
                scheduleId = model.scheduleId,
                event = model.event,
            ),
        )
        trackAnalyticsIfEnabled(
            suffix = SUFFIX_CTA_CLICK,
            params = mapOf(
                PARAM_SCHEDULE_ID to model.scheduleId,
                PARAM_EVENT to model.event,
                PARAM_CONTENT_LOCK_TYPE to model.event,
                PARAM_UI_MODE to resolveSimulatedUiMode(),
            ),
        )
        return try {
            configuredConfig?.callbacks?.onCtaClicked?.invoke(model) == true
        } catch (throwable: Throwable) {
            if (throwable is kotlin.coroutines.cancellation.CancellationException) throw throwable
            false
        }
    }

    public fun simulateDismissClick(
        model: ReminderUiModel,
        source: ReminderDismissSource = ReminderDismissSource.CLOSE_BUTTON,
    ) {
        recordAndDispatchEvent(
            ReminderEvent.Dismissed(
                scheduleId = model.scheduleId,
                event = model.event,
            ),
        )
        invokeSafely { configuredConfig?.callbacks?.onDismissClicked?.invoke(model, source) }
        trackAnalyticsIfEnabled(
            suffix = SUFFIX_DISMISS_CLICK,
            params = mapOf(
                PARAM_SCHEDULE_ID to model.scheduleId,
                PARAM_EVENT to model.event,
                PARAM_DISMISS_SOURCE to source.name.lowercase(Locale.ROOT),
                PARAM_UI_MODE to resolveSimulatedUiMode(),
            ),
        )
    }

    public fun simulateNotificationPosted(
        scheduleId: Int,
        event: String,
        displayType: ReminderDisplayType = ReminderDisplayType.NOTIFICATION_ONLY,
    ) {
        invokeSafely {
            configuredConfig?.callbacks?.onNotificationPosted?.invoke(scheduleId, event, displayType)
        }
        recordAndDispatchEvent(
            ReminderEvent.Displayed(
                scheduleId = scheduleId,
                event = event,
                displayType = displayType,
                isFullScreenLaunched = false,
            ),
        )
        trackAnalyticsIfEnabled(
            suffix = SUFFIX_DISPLAYED,
            params = mapOf(
                PARAM_SCHEDULE_ID to scheduleId,
                PARAM_EVENT to event,
                PARAM_DISPLAY_TYPE to displayType.name.lowercase(Locale.ROOT),
                PARAM_FULL_SCREEN_LAUNCHED to false,
            ),
        )
    }

    public fun reset() {
        configuredConfig = null
        activeFullscreenRenderer = null
        lastTargetActivityClass = null
        restoreCallCount = 0
        recordedRemoteConfigs.clear()
        persistedSchedules.clear()
        activeSchedules.clear()
        recordedEvents.clear()
        isEnabled = true
        areNotificationsPermitted = true
        areExactAlarmsPermitted = true
        isFullScreenIntentPermitted = true
        forcedError = null
        simulatedLaunchPayloads.clear()
        defaultLaunchPayload = null
    }

    private fun recordAndDispatchEvent(event: ReminderEvent) {
        recordedEvents.add(event)
        if (event is ReminderEvent.Error) {
            trackAnalyticsIfEnabled(
                suffix = SUFFIX_ERROR,
                params = mapOf(
                    PARAM_ERROR_CODE to event.error.code.name,
                    PARAM_ERROR_MESSAGE to event.error.message,
                ),
            )
        }
        invokeSafely { configuredConfig?.listener?.onEvent(event) }
    }

    private fun trackAnalyticsIfEnabled(
        suffix: String,
        params: Map<String, Any>,
    ) {
        val config = configuredConfig
        if (config != null && !config.isAnalyticsEnabled) return
        val prefix = config?.analyticsEventPrefix
            ?.ifBlank { PandaReminderConfig.DEFAULT_ANALYTICS_PREFIX }
            ?: PandaReminderConfig.DEFAULT_ANALYTICS_PREFIX
        PandaKitAnalytics.track(
            eventName = "${prefix}_$suffix",
            params = params,
        )
    }

    private fun resolveSimulatedUiMode(): String =
        if (activeFullscreenRenderer != null) UI_MODE_CUSTOM_RENDERER else UI_MODE_DEFAULT_XML

    private fun extractBooleanField(json: String, regex: Regex): Boolean? =
        regex.find(json)?.groupValues?.getOrNull(1)?.toBooleanStrictOrNull()

    private fun extractIntField(json: String, regex: Regex): Int? =
        regex.find(json)?.groupValues?.getOrNull(1)?.toIntOrNull()

    private inline fun invokeSafely(action: () -> Unit) {
        try {
            action()
        } catch (throwable: Throwable) {
            if (throwable is kotlin.coroutines.cancellation.CancellationException) throw throwable
            // Never crash tests due to listener/callback exceptions.
        }
    }

    private fun resolveRepresentativeTriggerMillis(schedule: ReminderSchedule): Long {
        return when (schedule) {
            is ReminderSchedule.Daily -> schedule.exactTriggerAtMillis
            is ReminderSchedule.IntervalDays -> schedule.anchorTimeMillis
            is ReminderSchedule.Weekly -> 0L
            is ReminderSchedule.Monthly -> 0L
        }
    }

    private fun isPlausibleV2JsonObject(trimmedJson: String): Boolean {
        return trimmedJson.length >= MIN_JSON_CONTAINER_LENGTH &&
            trimmedJson.startsWith('{') &&
            trimmedJson.endsWith('}')
    }

    private companion object {
        private const val DEFAULT_MISSING_SCHEDULE_ID: Int = -1
        private const val MIN_JSON_CONTAINER_LENGTH: Int = 2
        private const val SUFFIX_SCHEDULED: String = "scheduled"
        private const val SUFFIX_REMOTE_CONFIG_APPLIED: String = "remote_config_applied"
        private const val SUFFIX_CANCELLED: String = "cancelled"
        private const val SUFFIX_NOTIFICATION_OPEN: String = "notification_open"
        private const val SUFFIX_DISPLAYED: String = "displayed"
        private const val SUFFIX_FULLSCREEN_SHOWN: String = "fullscreen_shown"
        private const val SUFFIX_CTA_CLICK: String = "cta_click"
        private const val SUFFIX_DISMISS_CLICK: String = "dismiss_click"
        private const val SUFFIX_ERROR: String = "error"
        private const val PARAM_SCHEDULE_ID: String = "schedule_id"
        private const val PARAM_TRIGGER_AT_MS: String = "trigger_at_ms"
        private const val PARAM_SOURCE: String = "source"
        private const val PARAM_EVENT: String = "event"
        private const val PARAM_DISPLAY_TYPE: String = "display_type"
        private const val PARAM_FULL_SCREEN_LAUNCHED: String = "full_screen_launched"
        private const val PARAM_UI_MODE: String = "ui_mode"
        private const val PARAM_CONTENT_LOCK_TYPE: String = "content_lock_type"
        private const val PARAM_DISMISS_SOURCE: String = "dismiss_source"
        private const val PARAM_IS_ENABLED: String = "is_enabled"
        private const val PARAM_MAX_PER_DAY: String = "max_per_day"
        private const val PARAM_INTERVAL_MIN: String = "interval_min"
        private const val PARAM_CONTENT_COUNT: String = "content_count"
        private const val PARAM_SCOPE: String = "scope"
        private const val PARAM_ERROR_CODE: String = "error_code"
        private const val PARAM_ERROR_MESSAGE: String = "message"
        private const val SOURCE_LOCAL: String = "local"
        private const val UI_MODE_CUSTOM_RENDERER: String = "custom_renderer"
        private const val UI_MODE_DEFAULT_XML: String = "default_xml"
        private val ID_FIELD_REGEX: Regex = Regex("\"id\"\\s*:")
        private val ENABLED_FIELD_REGEX: Regex = Regex("\"enabled\"\\s*:\\s*(true|false)")
        private val MAX_PER_DAY_FIELD_REGEX: Regex = Regex("\"max_display_per_day\"\\s*:\\s*(\\d+)")
        private val INTERVAL_MIN_FIELD_REGEX: Regex = Regex("\"repeat_interval_minutes\"\\s*:\\s*(\\d+)")
    }
}
