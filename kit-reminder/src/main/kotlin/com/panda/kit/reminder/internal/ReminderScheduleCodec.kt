package com.panda.kit.reminder.internal

import com.panda.kit.core.PandaKitError
import com.panda.kit.core.PandaKitLog
import com.panda.kit.core.PandaKitResult
import com.panda.kit.core.safePandaCatching
import com.panda.kit.reminder.ReminderDisplayType
import com.panda.kit.reminder.ReminderSchedule
import java.util.Calendar
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

internal data class V2RemoteConfig(
    val isEnabled: Boolean,
    val maxDisplayPerDay: Int,
    val repeatIntervalMinutes: Int,
    val targetHours: List<Int>,
    val contents: List<V2ContentItem>,
)

internal data class V2ContentItem(
    val id: Int,
    val title: String,
    val content: String,
    val imageUrl: String,
    val backgroundUrl: String,
    val buttonText: String,
    val event: String,
    val displayType: ReminderDisplayType,
)

internal object ReminderScheduleCodec {
    private const val TAG: String = "ReminderScheduleCodec"

    private const val DEFAULT_HOUR: Int = 0
    private const val DEFAULT_MINUTE: Int = 0
    private const val MIN_HOUR: Int = 0
    private const val MAX_HOUR: Int = 23
    private const val MIN_MINUTE: Int = 0
    private const val MAX_MINUTE: Int = 59
    private const val MIN_INTERVAL_DAYS: Int = 1
    private const val MIN_DAY_OF_MONTH: Int = 1
    private const val MAX_DAY_OF_MONTH: Int = 31

    private const val DEFAULT_V2_MAX_DISPLAY_PER_DAY: Int = 5
    private const val DEFAULT_V2_REPEAT_INTERVAL_MINUTES: Int = 60
    private const val MIN_V2_REPEAT_INTERVAL_MINUTES: Int = 1

    private const val KIND_DAILY: String = "daily"
    private const val KIND_INTERVAL_DAYS: String = "interval_days"
    private const val KIND_WEEKLY: String = "weekly"
    private const val KIND_MONTHLY: String = "monthly"

    private val jsonCodec: Json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private data class CommonScheduleFields(
        val id: Int,
        val title: String,
        val content: String,
        val buttonText: String,
        val hour: Int,
        val minute: Int,
        val imageUrl: String,
        val backgroundUrl: String,
        val fallbackImageResId: Int?,
        val event: String,
        val isRepeating: Boolean,
        val displayType: ReminderDisplayType,
    )

    internal fun parseRemoteConfig(rawJson: String): PandaKitResult<V2RemoteConfig> {
        val trimmedJson = rawJson.trim()
        if (trimmedJson.isEmpty()) {
            return PandaKitResult.Failure(
                PandaKitError(
                    code = PandaKitError.Code.INVALID_JSON,
                    message = "Remote config JSON must not be blank.",
                ),
            )
        }

        return safePandaCatching(defaultErrorCode = PandaKitError.Code.INVALID_JSON) {
            when (val rootElement = jsonCodec.parseToJsonElement(trimmedJson)) {
                is JsonObject -> parseV2Object(jsonObject = rootElement)
                else -> throw IllegalArgumentException(
                    "Remote config root must be a V2 JSON object.",
                )
            }
        }
    }

    internal fun encodeSchedules(schedules: List<ReminderSchedule>): String =
        buildJsonArray { schedules.forEach { schedule -> add(encodeScheduleObject(schedule)) } }
            .toString()

    internal fun decodeSchedules(rawJson: String): List<ReminderSchedule> {
        if (rawJson.isBlank()) return emptyList()
        return try {
            jsonCodec.parseToJsonElement(rawJson).jsonArray.mapNotNull { element ->
                (element as? JsonObject)?.let(::decodeScheduleObject)
            }
        } catch (throwable: Throwable) {
            if (throwable is kotlin.coroutines.cancellation.CancellationException) throw throwable
            PandaKitLog.warn(
                tag = TAG,
                message = "Failed to decode persisted schedules.",
                throwable = throwable,
            )
            emptyList()
        }
    }

    internal fun encodeV2Config(config: V2RemoteConfig): String = buildJsonObject {
        put("enabled", JsonPrimitive(config.isEnabled))
        put("max_display_per_day", JsonPrimitive(config.maxDisplayPerDay))
        put("repeat_interval_minutes", JsonPrimitive(config.repeatIntervalMinutes))
        put(
            "target_hours",
            buildJsonArray { config.targetHours.forEach { hour -> add(JsonPrimitive(hour)) } },
        )
        put(
            "contents",
            buildJsonArray {
                config.contents.forEach { contentItem ->
                    add(
                        buildJsonObject {
                            put("id", JsonPrimitive(contentItem.id))
                            put("title", JsonPrimitive(contentItem.title))
                            put("content", JsonPrimitive(contentItem.content))
                            put("imageUrl", JsonPrimitive(contentItem.imageUrl))
                            put("backgroundUrl", JsonPrimitive(contentItem.backgroundUrl))
                            put("buttonText", JsonPrimitive(contentItem.buttonText))
                            put("event", JsonPrimitive(contentItem.event))
                            put("displayType", JsonPrimitive(contentItem.displayType.name))
                        },
                    )
                }
            },
        )
    }.toString()

    internal fun decodeV2Config(rawJson: String): V2RemoteConfig? {
        if (rawJson.isBlank()) return null
        return try {
            parseV2Object(jsonCodec.parseToJsonElement(rawJson).jsonObject)
        } catch (throwable: Throwable) {
            if (throwable is kotlin.coroutines.cancellation.CancellationException) throw throwable
            PandaKitLog.warn(
                tag = TAG,
                message = "Failed to decode persisted V2 config.",
                throwable = throwable,
            )
            null
        }
    }

    private fun parseV2Object(jsonObject: JsonObject): V2RemoteConfig {
        val rawEnabled = readBoolean(jsonObject, "enabled", defaultValue = true)
        val maxDisplayPerDay = readInt(
            jsonObject,
            "max_display_per_day",
            defaultValue = DEFAULT_V2_MAX_DISPLAY_PER_DAY,
        ).coerceAtLeast(0)
        val repeatIntervalMinutes = readInt(
            jsonObject,
            "repeat_interval_minutes",
            defaultValue = DEFAULT_V2_REPEAT_INTERVAL_MINUTES,
        ).coerceAtLeast(MIN_V2_REPEAT_INTERVAL_MINUTES)

        val targetHours = (jsonObject["target_hours"] as? JsonArray)
            ?.mapNotNull { hourElement -> (hourElement as? JsonPrimitive)?.intOrNull }
            ?.filter { hour -> hour in MIN_HOUR..MAX_HOUR }
            ?.distinct()
            ?.sorted()
            .orEmpty()

        val parsedContents = mutableListOf<V2ContentItem>()
        (jsonObject["contents"] as? JsonArray)?.forEachIndexed { index, element ->
            val contentObject = element as? JsonObject ?: return@forEachIndexed
            parsedContents.add(
                V2ContentItem(
                    id = readInt(contentObject, "id", defaultValue = index + 1),
                    title = readString(contentObject, "title"),
                    content = readString(contentObject, "content"),
                    imageUrl = readString(contentObject, "imageUrl")
                        .ifBlank { readString(contentObject, "image_url") }
                        .ifBlank { readString(contentObject, "image") },
                    backgroundUrl = readString(contentObject, "backgroundUrl")
                        .ifBlank { readString(contentObject, "background_url") }
                        .ifBlank { readString(contentObject, "background") },
                    buttonText = readString(contentObject, "buttonText")
                        .ifBlank { readString(contentObject, "button_text") }
                        .ifBlank { readString(contentObject, "buttonContent") }
                        .ifBlank { ReminderSchedule.DEFAULT_BUTTON_TEXT },
                    event = readString(contentObject, "event"),
                    displayType = ReminderDisplayType.fromWireValue(
                        readStringOrNull(contentObject, "displayType")
                            ?: readStringOrNull(contentObject, "display_type"),
                    ),
                ),
            )
        }

        return V2RemoteConfig(
            isEnabled = rawEnabled && parsedContents.isNotEmpty(),
            maxDisplayPerDay = maxDisplayPerDay,
            repeatIntervalMinutes = repeatIntervalMinutes,
            targetHours = targetHours,
            contents = parsedContents,
        )
    }

    private fun encodeScheduleObject(schedule: ReminderSchedule): JsonObject = buildJsonObject {
        put("id", JsonPrimitive(schedule.id))
        put("title", JsonPrimitive(schedule.title))
        put("content", JsonPrimitive(schedule.content))
        put("buttonText", JsonPrimitive(schedule.buttonText))
        put("imageUrl", JsonPrimitive(schedule.imageUrl))
        put("backgroundUrl", JsonPrimitive(schedule.backgroundUrl))
        schedule.fallbackImageResId?.let { resId -> put("fallbackImageResId", JsonPrimitive(resId)) }
        put("event", JsonPrimitive(schedule.event))
        put("isRepeating", JsonPrimitive(schedule.isRepeating))
        put("displayType", JsonPrimitive(schedule.displayType.name))

        when (schedule) {
            is ReminderSchedule.Daily -> {
                put("kind", JsonPrimitive(KIND_DAILY))
                put("hour", JsonPrimitive(schedule.hour))
                put("minute", JsonPrimitive(schedule.minute))
                put("exactTriggerAtMillis", JsonPrimitive(schedule.exactTriggerAtMillis))
            }
            is ReminderSchedule.IntervalDays -> {
                put("kind", JsonPrimitive(KIND_INTERVAL_DAYS))
                put("intervalDays", JsonPrimitive(schedule.intervalDays))
                put("hour", JsonPrimitive(schedule.hour))
                put("minute", JsonPrimitive(schedule.minute))
                put("anchorTimeMillis", JsonPrimitive(schedule.anchorTimeMillis))
            }
            is ReminderSchedule.Weekly -> {
                put("kind", JsonPrimitive(KIND_WEEKLY))
                put("dayOfWeek", JsonPrimitive(schedule.dayOfWeek))
                put("hour", JsonPrimitive(schedule.hour))
                put("minute", JsonPrimitive(schedule.minute))
            }
            is ReminderSchedule.Monthly -> {
                put("kind", JsonPrimitive(KIND_MONTHLY))
                put("dayOfMonth", JsonPrimitive(schedule.dayOfMonth))
                put("hour", JsonPrimitive(schedule.hour))
                put("minute", JsonPrimitive(schedule.minute))
            }
        }
    }

    private fun decodeScheduleObject(itemObject: JsonObject): ReminderSchedule? {
        val scheduleId = readIntOrNull(itemObject, "id") ?: return null
        val common = CommonScheduleFields(
            id = scheduleId,
            title = readString(itemObject, "title"),
            content = readString(itemObject, "content"),
            buttonText = readString(itemObject, "buttonText")
                .ifBlank { ReminderSchedule.DEFAULT_BUTTON_TEXT },
            hour = readInt(itemObject, "hour", defaultValue = DEFAULT_HOUR)
                .coerceIn(MIN_HOUR, MAX_HOUR),
            minute = readInt(itemObject, "minute", defaultValue = DEFAULT_MINUTE)
                .coerceIn(MIN_MINUTE, MAX_MINUTE),
            imageUrl = readString(itemObject, "imageUrl"),
            backgroundUrl = readString(itemObject, "backgroundUrl"),
            fallbackImageResId = readIntOrNull(itemObject, "fallbackImageResId"),
            event = readString(itemObject, "event"),
            isRepeating = readBoolean(itemObject, "isRepeating", defaultValue = true),
            displayType = ReminderDisplayType.fromWireValue(readStringOrNull(itemObject, "displayType")),
        )

        return when (readString(itemObject, "kind")) {
            KIND_DAILY -> buildDaily(
                common = common,
                exactTriggerAtMillis = readLong(itemObject, "exactTriggerAtMillis", defaultValue = 0L),
            )
            KIND_INTERVAL_DAYS -> buildIntervalDays(
                common = common,
                intervalDays = readInt(itemObject, "intervalDays", defaultValue = MIN_INTERVAL_DAYS)
                    .coerceAtLeast(MIN_INTERVAL_DAYS),
                anchorTimeMillis = readLong(
                    itemObject,
                    "anchorTimeMillis",
                    defaultValue = System.currentTimeMillis(),
                ),
            )
            KIND_WEEKLY -> buildWeekly(
                common = common,
                dayOfWeek = readInt(itemObject, "dayOfWeek", defaultValue = Calendar.MONDAY)
                    .coerceIn(Calendar.SUNDAY, Calendar.SATURDAY),
            )
            KIND_MONTHLY -> buildMonthly(
                common = common,
                dayOfMonth = readInt(itemObject, "dayOfMonth", defaultValue = MIN_DAY_OF_MONTH)
                    .coerceIn(MIN_DAY_OF_MONTH, MAX_DAY_OF_MONTH),
            )
            else -> null
        }
    }

    private fun buildDaily(
        common: CommonScheduleFields,
        exactTriggerAtMillis: Long,
    ): ReminderSchedule.Daily = ReminderSchedule.Daily(
        id = common.id, title = common.title, content = common.content,
        buttonText = common.buttonText, hour = common.hour, minute = common.minute,
        exactTriggerAtMillis = exactTriggerAtMillis,
        imageUrl = common.imageUrl, backgroundUrl = common.backgroundUrl,
        fallbackImageResId = common.fallbackImageResId, event = common.event,
        isRepeating = common.isRepeating, displayType = common.displayType,
    )

    private fun buildIntervalDays(
        common: CommonScheduleFields,
        intervalDays: Int,
        anchorTimeMillis: Long,
    ): ReminderSchedule.IntervalDays = ReminderSchedule.IntervalDays(
        id = common.id, title = common.title, content = common.content,
        buttonText = common.buttonText, intervalDays = intervalDays,
        hour = common.hour, minute = common.minute, anchorTimeMillis = anchorTimeMillis,
        imageUrl = common.imageUrl, backgroundUrl = common.backgroundUrl,
        fallbackImageResId = common.fallbackImageResId, event = common.event,
        isRepeating = common.isRepeating, displayType = common.displayType,
    )

    private fun buildWeekly(
        common: CommonScheduleFields,
        dayOfWeek: Int,
    ): ReminderSchedule.Weekly = ReminderSchedule.Weekly(
        id = common.id, title = common.title, content = common.content,
        buttonText = common.buttonText, dayOfWeek = dayOfWeek,
        hour = common.hour, minute = common.minute,
        imageUrl = common.imageUrl, backgroundUrl = common.backgroundUrl,
        fallbackImageResId = common.fallbackImageResId, event = common.event,
        isRepeating = common.isRepeating, displayType = common.displayType,
    )

    private fun buildMonthly(
        common: CommonScheduleFields,
        dayOfMonth: Int,
    ): ReminderSchedule.Monthly = ReminderSchedule.Monthly(
        id = common.id, title = common.title, content = common.content,
        buttonText = common.buttonText, dayOfMonth = dayOfMonth,
        hour = common.hour, minute = common.minute,
        imageUrl = common.imageUrl, backgroundUrl = common.backgroundUrl,
        fallbackImageResId = common.fallbackImageResId, event = common.event,
        isRepeating = common.isRepeating, displayType = common.displayType,
    )

    private fun readStringOrNull(jsonObject: JsonObject, key: String): String? =
        (jsonObject[key] as? JsonPrimitive)?.contentOrNull

    private fun readString(jsonObject: JsonObject, key: String): String =
        readStringOrNull(jsonObject, key).orEmpty()

    private fun readIntOrNull(jsonObject: JsonObject, key: String): Int? =
        (jsonObject[key] as? JsonPrimitive)?.intOrNull

    private fun readInt(jsonObject: JsonObject, key: String, defaultValue: Int): Int =
        readIntOrNull(jsonObject, key) ?: defaultValue

    private fun readLong(jsonObject: JsonObject, key: String, defaultValue: Long): Long =
        (jsonObject[key] as? JsonPrimitive)?.longOrNull ?: defaultValue

    private fun readBoolean(jsonObject: JsonObject, key: String, defaultValue: Boolean): Boolean =
        (jsonObject[key] as? JsonPrimitive)?.booleanOrNull ?: defaultValue
}
