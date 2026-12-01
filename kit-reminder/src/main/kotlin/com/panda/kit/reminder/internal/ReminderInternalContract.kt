package com.panda.kit.reminder.internal

import android.content.Intent
import com.panda.kit.core.PandaKitAnalytics
import com.panda.kit.core.PandaKitError
import com.panda.kit.reminder.PandaReminderConfig
import com.panda.kit.reminder.PandaReminderFullscreenRenderer
import com.panda.kit.reminder.ReminderEvent
import java.util.concurrent.atomic.AtomicReference
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

internal data class FullscreenPayload(
    val scheduleId: Int,
    val title: String,
    val content: String,
    val buttonText: String,
    val imageUrl: String,
    val backgroundUrl: String,
    val fallbackImageResId: Int,
    val defaultBackgroundResId: Int,
    val targetActivityClassName: String,
    val event: String,
    val notificationId: Int,
)

internal object ReminderInternalContract {
    internal const val EXTRA_FULLSCREEN_PAYLOAD_JSON: String = "pandakit_fullscreen_payload_json"
    internal const val EXTRA_ALARM_SCHEDULE_ID: String = "pandakit_alarm_schedule_id"
    internal const val EXTRA_ALARM_IS_V2_DYNAMIC: String = "pandakit_alarm_is_v2_dynamic"

    internal const val V2_DYNAMIC_ALARM_ID: Int = 999_901
    internal const val COALESCED_NOTIFICATION_ID: Int = 199_999
    internal const val NOTIFICATION_ID_BASE: Int = 200_000

    internal const val ANALYTICS_SUFFIX_SCHEDULED: String = "scheduled"
    internal const val ANALYTICS_SUFFIX_DISPLAYED: String = "displayed"
    internal const val ANALYTICS_SUFFIX_SKIPPED_CAP: String = "skipped_cap"
    internal const val ANALYTICS_SUFFIX_FULLSCREEN_SHOWN: String = "fullscreen_shown"
    internal const val ANALYTICS_SUFFIX_CTA_CLICK: String = "cta_click"
    internal const val ANALYTICS_SUFFIX_DISMISS_CLICK: String = "dismiss_click"
    internal const val ANALYTICS_SUFFIX_REMOTE_CONFIG_APPLIED: String = "remote_config_applied"
    internal const val ANALYTICS_SUFFIX_CANCELLED: String = "cancelled"
    internal const val ANALYTICS_SUFFIX_NOTIFICATION_OPEN: String = "notification_open"
    internal const val ANALYTICS_SUFFIX_SKIPPED_PERMISSION: String = "skipped_permission"
    internal const val ANALYTICS_SUFFIX_ERROR: String = "error"

    internal const val PARAM_SCHEDULE_ID: String = "schedule_id"
    internal const val PARAM_TRIGGER_AT_MS: String = "trigger_at_ms"
    internal const val PARAM_SOURCE: String = "source"
    internal const val PARAM_EVENT: String = "event"
    internal const val PARAM_DISPLAY_TYPE: String = "display_type"
    internal const val PARAM_FULL_SCREEN_LAUNCHED: String = "full_screen_launched"
    internal const val PARAM_DISPLAYED_TODAY: String = "displayed_today"
    internal const val PARAM_MAX_PER_DAY: String = "max_per_day"
    internal const val PARAM_UI_MODE: String = "ui_mode"
    internal const val PARAM_CONTENT_LOCK_TYPE: String = "content_lock_type"
    internal const val PARAM_DISMISS_SOURCE: String = "dismiss_source"
    internal const val PARAM_IS_ENABLED: String = "is_enabled"
    internal const val PARAM_INTERVAL_MIN: String = "interval_min"
    internal const val PARAM_CONTENT_COUNT: String = "content_count"
    internal const val PARAM_REASON: String = "reason"
    internal const val PARAM_SCOPE: String = "scope"
    internal const val PARAM_ERROR_CODE: String = "error_code"
    internal const val PARAM_ERROR_MESSAGE: String = "message"

    internal const val SOURCE_LOCAL: String = "local"
    internal const val SOURCE_REMOTE_V2: String = "remote_v2"

    private val jsonCodec: Json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    internal val activeRuntimeConfig: AtomicReference<PandaReminderConfig> =
        AtomicReference(PandaReminderConfig())

    internal val fullscreenRendererRef: AtomicReference<PandaReminderFullscreenRenderer?> =
        AtomicReference(null)

    internal val eventSink: AtomicReference<((ReminderEvent) -> Unit)?> =
        AtomicReference(null)

    internal fun dispatchEvent(event: ReminderEvent) {
        val callback = eventSink.get() ?: return
        try {
            callback.invoke(event)
        } catch (throwable: Throwable) {
            if (throwable is kotlin.coroutines.cancellation.CancellationException) throw throwable
            // Never allow host listener exceptions to crash SDK components.
        }
    }

    internal fun trackReminderAnalytics(
        persistedConfig: PersistedReminderConfig,
        suffix: String,
        params: Map<String, Any>,
    ) {
        if (!persistedConfig.isAnalyticsEnabled) return
        val resolvedPrefix = persistedConfig.analyticsEventPrefix
            .ifBlank { PandaReminderConfig.DEFAULT_ANALYTICS_PREFIX }
        PandaKitAnalytics.track(
            eventName = "${resolvedPrefix}_$suffix",
            params = params,
        )
    }

    internal fun trackReminderError(
        persistedConfig: PersistedReminderConfig,
        error: PandaKitError,
    ) {
        trackReminderAnalytics(
            persistedConfig = persistedConfig,
            suffix = ANALYTICS_SUFFIX_ERROR,
            params = mapOf(
                PARAM_ERROR_CODE to error.code.name,
                PARAM_ERROR_MESSAGE to error.message,
            ),
        )
    }

    internal fun putFullscreenPayload(
        intent: Intent,
        payload: FullscreenPayload,
    ) {
        val jsonString = buildJsonObject {
            put("scheduleId", JsonPrimitive(payload.scheduleId))
            put("title", JsonPrimitive(payload.title))
            put("content", JsonPrimitive(payload.content))
            put("buttonText", JsonPrimitive(payload.buttonText))
            put("imageUrl", JsonPrimitive(payload.imageUrl))
            put("backgroundUrl", JsonPrimitive(payload.backgroundUrl))
            put("fallbackImageResId", JsonPrimitive(payload.fallbackImageResId))
            put("defaultBackgroundResId", JsonPrimitive(payload.defaultBackgroundResId))
            put("targetActivityClassName", JsonPrimitive(payload.targetActivityClassName))
            put("event", JsonPrimitive(payload.event))
            put("notificationId", JsonPrimitive(payload.notificationId))
        }.toString()
        intent.putExtra(EXTRA_FULLSCREEN_PAYLOAD_JSON, jsonString)
    }

    internal fun readFullscreenPayload(intent: Intent?): FullscreenPayload? {
        if (intent == null) return null
        val rawJson = try {
            intent.getStringExtra(EXTRA_FULLSCREEN_PAYLOAD_JSON)
        } catch (throwable: Throwable) {
            if (throwable is kotlin.coroutines.cancellation.CancellationException) throw throwable
            null
        } ?: return null
        if (rawJson.isBlank()) return null

        return try {
            val root = jsonCodec.parseToJsonElement(rawJson).jsonObject
            FullscreenPayload(
                scheduleId = root["scheduleId"]?.jsonPrimitive?.intOrNull ?: 0,
                title = root["title"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                content = root["content"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                buttonText = root["buttonText"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                imageUrl = root["imageUrl"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                backgroundUrl = root["backgroundUrl"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                fallbackImageResId = root["fallbackImageResId"]?.jsonPrimitive?.intOrNull ?: 0,
                defaultBackgroundResId = root["defaultBackgroundResId"]?.jsonPrimitive?.intOrNull ?: 0,
                targetActivityClassName = root["targetActivityClassName"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                event = root["event"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                notificationId = root["notificationId"]?.jsonPrimitive?.intOrNull ?: COALESCED_NOTIFICATION_ID,
            )
        } catch (throwable: Throwable) {
            if (throwable is kotlin.coroutines.cancellation.CancellationException) throw throwable
            null
        }
    }
}
