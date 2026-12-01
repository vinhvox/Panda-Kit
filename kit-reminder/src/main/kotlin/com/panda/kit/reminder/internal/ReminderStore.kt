package com.panda.kit.reminder.internal

import android.content.Context
import android.content.SharedPreferences
import com.panda.kit.reminder.PandaReminderConfig
import com.panda.kit.reminder.PandaReminderStyle
import com.panda.kit.reminder.ReminderSchedule
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

internal enum class RemoteConfigMode {
    NONE,
    V2;

    companion object {
        internal fun fromStoredValue(rawValue: String?): RemoteConfigMode =
            entries.firstOrNull { entry -> entry.name == rawValue } ?: NONE
    }
}

internal data class PersistedReminderConfig(
    val targetActivityClassName: String = "",
    val channelId: String = PandaReminderConfig.DEFAULT_CHANNEL_ID,
    val channelName: String = PandaReminderConfig.DEFAULT_CHANNEL_NAME,
    val channelDescription: String = PandaReminderConfig.DEFAULT_CHANNEL_DESCRIPTION,
    val smallIconResId: Int = 0,
    val defaultBackgroundResId: Int = 0,
    val defaultPlaceholderImageResId: Int = 0,
    val shouldCoalesceNotifications: Boolean = false,
    val customFullscreenLayoutResId: Int = 0,
    val style: PandaReminderStyle = PandaReminderStyle(),
    val isAnalyticsEnabled: Boolean = true,
    val analyticsEventPrefix: String = PandaReminderConfig.DEFAULT_ANALYTICS_PREFIX,
)

internal data class ClearedSchedulesSnapshot(
    val allScheduleIds: Set<Int>,
)

internal class ReminderStore(
    context: Context,
    customPreferences: SharedPreferences? = null,
) {
    private val appContext: Context? = context.applicationContext

    private val preferences: SharedPreferences by lazy {
        customPreferences ?: requireNotNull(appContext) {
            "Application Context is required when customPreferences is not supplied."
        }.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    internal fun isEnabled(): Boolean = synchronized(storeLock) {
        volatileEnabledOverride ?: preferences.getBoolean(KEY_IS_ENABLED, true)
    }

    internal fun setEnabledImmediate(isEnabled: Boolean) {
        synchronized(storeLock) {
            volatileEnabledOverride = isEnabled
        }
    }

    internal fun flushLatestVolatileEnabled(): Boolean = synchronized(storeLock) {
        val latestEnabled = volatileEnabledOverride ?: preferences.getBoolean(KEY_IS_ENABLED, true)
        volatileEnabledOverride = latestEnabled
        preferences.edit().putBoolean(KEY_IS_ENABLED, latestEnabled).apply()
        latestEnabled
    }

    internal fun saveConfigImmediate(config: PandaReminderConfig) {
        synchronized(storeLock) {
            ReminderInternalContract.activeRuntimeConfig.set(config)
            ReminderInternalContract.eventSink.set(config.listener?.let { listener -> listener::onEvent })
            val previousTargetClassName = volatileConfigOverride?.targetActivityClassName.orEmpty()
            val resolvedTargetClassName = config.targetActivityClass?.name
                ?.takeIf { className -> className.isNotBlank() }
                ?: previousTargetClassName
            volatileConfigOverride = PersistedReminderConfig(
                targetActivityClassName = resolvedTargetClassName,
                channelId = config.channelId.ifBlank { PandaReminderConfig.DEFAULT_CHANNEL_ID },
                channelName = config.channelName.ifBlank { PandaReminderConfig.DEFAULT_CHANNEL_NAME },
                channelDescription = config.channelDescription,
                smallIconResId = config.smallIconResId,
                defaultBackgroundResId = config.defaultBackgroundResId,
                defaultPlaceholderImageResId = config.defaultPlaceholderImageResId,
                shouldCoalesceNotifications = config.shouldCoalesceNotifications,
                customFullscreenLayoutResId = config.customFullscreenLayoutResId,
                style = config.style,
                isAnalyticsEnabled = config.isAnalyticsEnabled,
                analyticsEventPrefix = config.analyticsEventPrefix.ifBlank {
                    PandaReminderConfig.DEFAULT_ANALYTICS_PREFIX
                },
            )
        }
    }

    internal fun flushLatestVolatileConfig(): PersistedReminderConfig = synchronized(storeLock) {
        val currentSnapshot = volatileConfigOverride ?: return@synchronized readConfigLocked()
        val existingTargetClassName = preferences.getString(KEY_TARGET_ACTIVITY_CLASS, "").orEmpty()
        val resolvedTargetClassName = currentSnapshot.targetActivityClassName
            .ifBlank { existingTargetClassName }
        val mergedConfig = currentSnapshot.copy(targetActivityClassName = resolvedTargetClassName)
        volatileConfigOverride = mergedConfig

        preferences.edit()
            .putString(KEY_TARGET_ACTIVITY_CLASS, mergedConfig.targetActivityClassName)
            .putString(KEY_CHANNEL_ID, mergedConfig.channelId)
            .putString(KEY_CHANNEL_NAME, mergedConfig.channelName)
            .putString(KEY_CHANNEL_DESCRIPTION, mergedConfig.channelDescription)
            .putInt(KEY_SMALL_ICON_RES_ID, mergedConfig.smallIconResId)
            .putInt(KEY_DEFAULT_BACKGROUND_RES_ID, mergedConfig.defaultBackgroundResId)
            .putInt(KEY_DEFAULT_PLACEHOLDER_RES_ID, mergedConfig.defaultPlaceholderImageResId)
            .putBoolean(KEY_COALESCE_NOTIFICATIONS, mergedConfig.shouldCoalesceNotifications)
            .putInt(KEY_CUSTOM_FULLSCREEN_LAYOUT_RES_ID, mergedConfig.customFullscreenLayoutResId)
            .putString(KEY_STYLE_JSON, encodeReminderStyle(mergedConfig.style))
            .putBoolean(KEY_IS_ANALYTICS_ENABLED, mergedConfig.isAnalyticsEnabled)
            .putString(KEY_ANALYTICS_EVENT_PREFIX, mergedConfig.analyticsEventPrefix)
            .apply()
        mergedConfig
    }

    internal fun updateTargetActivity(targetActivity: Class<*>?) {
        val className = targetActivity?.name?.takeIf { candidate -> candidate.isNotBlank() } ?: return
        synchronized(storeLock) {
            val currentConfig = readConfigLocked()
            volatileConfigOverride = currentConfig.copy(targetActivityClassName = className)
            preferences.edit().putString(KEY_TARGET_ACTIVITY_CLASS, className).apply()
        }
    }

    internal fun readConfig(): PersistedReminderConfig = synchronized(storeLock) {
        readConfigLocked()
    }

    internal fun readRemoteMode(): RemoteConfigMode = synchronized(storeLock) {
        RemoteConfigMode.fromStoredValue(preferences.getString(KEY_REMOTE_MODE, null))
    }

    internal fun drainLegacyV1TrackedIds(): Set<Int> = synchronized(storeLock) {
        val legacyIds = readLegacyTrackedV1IdsLocked()
        val hasLegacyState = legacyIds.isNotEmpty() ||
            preferences.contains(LEGACY_KEY_V1_SCHEDULES_JSON) ||
            preferences.contains(LEGACY_KEY_TRACKED_V1_IDS) ||
            preferences.getString(KEY_REMOTE_MODE, null) == LEGACY_REMOTE_MODE_V1
        if (hasLegacyState) {
            val editor = preferences.edit()
                .remove(LEGACY_KEY_V1_SCHEDULES_JSON)
                .remove(LEGACY_KEY_TRACKED_V1_IDS)
            if (preferences.getString(KEY_REMOTE_MODE, null) == LEGACY_REMOTE_MODE_V1) {
                editor.putString(KEY_REMOTE_MODE, RemoteConfigMode.NONE.name)
            }
            editor.apply()
        }
        legacyIds
    }

    internal fun readV2Config(): V2RemoteConfig? = synchronized(storeLock) {
        val rawJson = preferences.getString(KEY_V2_CONFIG_JSON, "").orEmpty()
        ReminderScheduleCodec.decodeV2Config(rawJson)
    }

    internal fun saveV2RemoteConfig(config: V2RemoteConfig): Set<Int> = synchronized(storeLock) {
        val previousTrackedIds = readLegacyTrackedV1IdsLocked()
        preferences.edit()
            .putString(KEY_REMOTE_MODE, RemoteConfigMode.V2.name)
            .putString(KEY_V2_CONFIG_JSON, ReminderScheduleCodec.encodeV2Config(config))
            .remove(LEGACY_KEY_V1_SCHEDULES_JSON)
            .remove(LEGACY_KEY_TRACKED_V1_IDS)
            .apply()
        previousTrackedIds
    }

    internal fun readV2RuntimeState(): V2RuntimeState = synchronized(storeLock) {
        V2RuntimeState(
            lastYearDayKey = preferences.getInt(
                KEY_V2_LAST_YEAR_DAY_KEY,
                V2RuntimeState.UNSET_YEAR_DAY_KEY,
            ),
            displayCountToday = preferences.getInt(KEY_V2_DISPLAY_COUNT_TODAY, 0),
            nextContentIndex = preferences.getInt(KEY_V2_NEXT_CONTENT_INDEX, 0),
        )
    }

    internal fun saveV2RuntimeState(state: V2RuntimeState) {
        synchronized(storeLock) {
            preferences.edit()
                .putInt(KEY_V2_LAST_YEAR_DAY_KEY, state.lastYearDayKey)
                .putInt(KEY_V2_DISPLAY_COUNT_TODAY, state.displayCountToday)
                .putInt(KEY_V2_NEXT_CONTENT_INDEX, state.nextContentIndex)
                .apply()
        }
    }

    internal fun readLocalSchedules(): List<ReminderSchedule> = synchronized(storeLock) {
        readLocalSchedulesLocked()
    }

    internal fun isLocalSchedule(scheduleId: Int): Boolean = synchronized(storeLock) {
        readLocalSchedulesLocked().any { schedule -> schedule.id == scheduleId }
    }

    internal fun upsertLocalSchedule(schedule: ReminderSchedule) {
        upsertLocalSchedules(listOf(schedule))
    }

    internal fun upsertLocalSchedules(schedules: List<ReminderSchedule>) {
        if (schedules.isEmpty()) return
        synchronized(storeLock) {
            val scheduleMap = LinkedHashMap<Int, ReminderSchedule>()
            readLocalSchedulesLocked().forEach { existingSchedule ->
                scheduleMap[existingSchedule.id] = existingSchedule
            }
            schedules.forEach { incomingSchedule ->
                scheduleMap[incomingSchedule.id] = incomingSchedule
            }
            preferences.edit()
                .putString(
                    KEY_LOCAL_SCHEDULES_JSON,
                    ReminderScheduleCodec.encodeSchedules(scheduleMap.values.toList()),
                )
                .apply()
        }
    }

    internal fun removeScheduleEverywhere(scheduleId: Int) {
        synchronized(storeLock) {
            val remainingLocal = readLocalSchedulesLocked()
                .filterNot { schedule -> schedule.id == scheduleId }

            preferences.edit()
                .putString(KEY_LOCAL_SCHEDULES_JSON, ReminderScheduleCodec.encodeSchedules(remainingLocal))
                .apply()
        }
    }

    internal fun findScheduleById(scheduleId: Int): ReminderSchedule? = synchronized(storeLock) {
        readLocalSchedulesLocked().firstOrNull { schedule -> schedule.id == scheduleId }
    }

    internal fun collectAllActiveScheduleIds(): Set<Int> = synchronized(storeLock) {
        val localIds = readLocalSchedulesLocked().map { schedule -> schedule.id }
        val legacyTrackedV1Ids = readLegacyTrackedV1IdsLocked()
        (localIds + legacyTrackedV1Ids).toSet()
    }

    internal fun clearAllSchedules(): ClearedSchedulesSnapshot = synchronized(storeLock) {
        val localIds = readLocalSchedulesLocked().map { schedule -> schedule.id }
        val legacyTrackedV1Ids = readLegacyTrackedV1IdsLocked()
        val combinedIds = (localIds + legacyTrackedV1Ids).toSet()

        preferences.edit()
            .putString(KEY_REMOTE_MODE, RemoteConfigMode.NONE.name)
            .remove(KEY_LOCAL_SCHEDULES_JSON)
            .remove(LEGACY_KEY_V1_SCHEDULES_JSON)
            .remove(LEGACY_KEY_TRACKED_V1_IDS)
            .remove(KEY_V2_CONFIG_JSON)
            .apply()

        ClearedSchedulesSnapshot(allScheduleIds = combinedIds)
    }

    private fun readConfigLocked(): PersistedReminderConfig {
        val inMemoryConfig = volatileConfigOverride
        if (inMemoryConfig != null) return inMemoryConfig
        return PersistedReminderConfig(
            targetActivityClassName = preferences.getString(KEY_TARGET_ACTIVITY_CLASS, "").orEmpty(),
            channelId = preferences.getString(KEY_CHANNEL_ID, PandaReminderConfig.DEFAULT_CHANNEL_ID)
                .orEmpty()
                .ifBlank { PandaReminderConfig.DEFAULT_CHANNEL_ID },
            channelName = preferences.getString(KEY_CHANNEL_NAME, PandaReminderConfig.DEFAULT_CHANNEL_NAME)
                .orEmpty()
                .ifBlank { PandaReminderConfig.DEFAULT_CHANNEL_NAME },
            channelDescription = preferences.getString(
                KEY_CHANNEL_DESCRIPTION,
                PandaReminderConfig.DEFAULT_CHANNEL_DESCRIPTION,
            ).orEmpty(),
            smallIconResId = preferences.getInt(KEY_SMALL_ICON_RES_ID, 0),
            defaultBackgroundResId = preferences.getInt(KEY_DEFAULT_BACKGROUND_RES_ID, 0),
            defaultPlaceholderImageResId = preferences.getInt(KEY_DEFAULT_PLACEHOLDER_RES_ID, 0),
            shouldCoalesceNotifications = preferences.getBoolean(KEY_COALESCE_NOTIFICATIONS, false),
            customFullscreenLayoutResId = preferences.getInt(KEY_CUSTOM_FULLSCREEN_LAYOUT_RES_ID, 0),
            style = decodeReminderStyle(preferences.getString(KEY_STYLE_JSON, "").orEmpty()),
            isAnalyticsEnabled = preferences.getBoolean(KEY_IS_ANALYTICS_ENABLED, true),
            analyticsEventPrefix = preferences.getString(
                KEY_ANALYTICS_EVENT_PREFIX,
                PandaReminderConfig.DEFAULT_ANALYTICS_PREFIX,
            ).orEmpty().ifBlank { PandaReminderConfig.DEFAULT_ANALYTICS_PREFIX },
        )
    }

    private fun encodeReminderStyle(style: PandaReminderStyle): String = buildJsonObject {
        style.cardBackgroundColor?.let { color -> put("cardBackgroundColor", JsonPrimitive(color)) }
        style.cardBorderColor?.let { color -> put("cardBorderColor", JsonPrimitive(color)) }
        style.titleTextColor?.let { color -> put("titleTextColor", JsonPrimitive(color)) }
        style.contentTextColor?.let { color -> put("contentTextColor", JsonPrimitive(color)) }
        style.ctaBackgroundColor?.let { color -> put("ctaBackgroundColor", JsonPrimitive(color)) }
        style.ctaTextColor?.let { color -> put("ctaTextColor", JsonPrimitive(color)) }
        if (style.ctaBackgroundResId != 0) put("ctaBackgroundResId", JsonPrimitive(style.ctaBackgroundResId))
        if (style.closeIconResId != 0) put("closeIconResId", JsonPrimitive(style.closeIconResId))
    }.toString()

    private fun decodeReminderStyle(rawJson: String): PandaReminderStyle {
        if (rawJson.isBlank()) return PandaReminderStyle()
        return try {
            val root = styleJsonCodec.parseToJsonElement(rawJson).jsonObject
            PandaReminderStyle(
                cardBackgroundColor = root["cardBackgroundColor"]?.jsonPrimitive?.intOrNull,
                cardBorderColor = root["cardBorderColor"]?.jsonPrimitive?.intOrNull,
                titleTextColor = root["titleTextColor"]?.jsonPrimitive?.intOrNull,
                contentTextColor = root["contentTextColor"]?.jsonPrimitive?.intOrNull,
                ctaBackgroundColor = root["ctaBackgroundColor"]?.jsonPrimitive?.intOrNull,
                ctaTextColor = root["ctaTextColor"]?.jsonPrimitive?.intOrNull,
                ctaBackgroundResId = root["ctaBackgroundResId"]?.jsonPrimitive?.intOrNull ?: 0,
                closeIconResId = root["closeIconResId"]?.jsonPrimitive?.intOrNull ?: 0,
            )
        } catch (throwable: Throwable) {
            if (throwable is kotlin.coroutines.cancellation.CancellationException) throw throwable
            PandaReminderStyle()
        }
    }

    private fun readLocalSchedulesLocked(): List<ReminderSchedule> {
        val rawJson = preferences.getString(KEY_LOCAL_SCHEDULES_JSON, "").orEmpty()
        return ReminderScheduleCodec.decodeSchedules(rawJson)
    }

    private fun readLegacyTrackedV1IdsLocked(): Set<Int> {
        val storedStrings = preferences.getStringSet(LEGACY_KEY_TRACKED_V1_IDS, emptySet()).orEmpty()
        return storedStrings.mapNotNull { rawId -> rawId.toIntOrNull() }.toSet()
    }

    companion object {
        private const val PREFS_NAME: String = "pandakit_reminder_store"

        private const val KEY_IS_ENABLED: String = "is_enabled"
        private const val KEY_TARGET_ACTIVITY_CLASS: String = "target_activity_class"
        private const val KEY_CHANNEL_ID: String = "channel_id"
        private const val KEY_CHANNEL_NAME: String = "channel_name"
        private const val KEY_CHANNEL_DESCRIPTION: String = "channel_description"
        private const val KEY_SMALL_ICON_RES_ID: String = "small_icon_res_id"
        private const val KEY_DEFAULT_BACKGROUND_RES_ID: String = "default_background_res_id"
        private const val KEY_DEFAULT_PLACEHOLDER_RES_ID: String = "default_placeholder_res_id"
        private const val KEY_COALESCE_NOTIFICATIONS: String = "coalesce_notifications"
        private const val KEY_CUSTOM_FULLSCREEN_LAYOUT_RES_ID: String = "custom_fullscreen_layout_res_id"
        private const val KEY_STYLE_JSON: String = "reminder_style_json"
        private const val KEY_IS_ANALYTICS_ENABLED: String = "is_analytics_enabled"
        private const val KEY_ANALYTICS_EVENT_PREFIX: String = "analytics_event_prefix"
        private val styleJsonCodec: Json = Json {
            ignoreUnknownKeys = true
            isLenient = true
        }

        private const val KEY_REMOTE_MODE: String = "remote_mode"
        private const val LEGACY_REMOTE_MODE_V1: String = "V1"
        private const val LEGACY_KEY_V1_SCHEDULES_JSON: String = "v1_schedules_json"
        private const val LEGACY_KEY_TRACKED_V1_IDS: String = "tracked_v1_ids"
        private const val KEY_V2_CONFIG_JSON: String = "v2_config_json"
        private const val KEY_V2_LAST_YEAR_DAY_KEY: String = "v2_last_year_day_key"
        private const val KEY_V2_DISPLAY_COUNT_TODAY: String = "v2_display_count_today"
        private const val KEY_V2_NEXT_CONTENT_INDEX: String = "v2_next_content_index"
        private const val KEY_LOCAL_SCHEDULES_JSON: String = "local_schedules_json"

        private val storeLock: Any = Any()

        @Volatile
        private var volatileEnabledOverride: Boolean? = null

        @Volatile
        private var volatileConfigOverride: PersistedReminderConfig? = null

        internal fun resetVolatileOverridesForTesting() {
            synchronized(storeLock) {
                volatileEnabledOverride = null
                volatileConfigOverride = null
                ReminderInternalContract.activeRuntimeConfig.set(PandaReminderConfig())
                ReminderInternalContract.fullscreenRendererRef.set(null)
                ReminderInternalContract.eventSink.set(null)
            }
        }
    }
}
