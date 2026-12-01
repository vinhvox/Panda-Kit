package com.panda.kit.reminder

import com.panda.kit.core.PandaKitError
import com.panda.kit.reminder.internal.ReminderScheduleCodec
import com.panda.kit.reminder.internal.V2ContentItem
import com.panda.kit.reminder.internal.V2RemoteConfig
import java.util.Calendar
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReminderScheduleCodecTest {
    @Test
    fun `parseRemoteConfig rejects legacy V1 JSON array with INVALID_JSON`() {
        val legacyV1Json = """[{"id":1,"type":"day","hour":9,"minutes":0,"title":"T","content":"C"}]"""

        val parseResult = ReminderScheduleCodec.parseRemoteConfig(rawJson = legacyV1Json)

        assertTrue(parseResult.isFailure)
        assertEquals(PandaKitError.Code.INVALID_JSON, parseResult.errorOrNull()?.code)
    }

    @Test
    fun `parseRemoteConfig parses V2 object and sanitizes target hours`() {
        val rawJson = """
            {
              "enabled": true,
              "max_display_per_day": 4,
              "repeat_interval_minutes": 45,
              "target_hours": [20, 8, -3, 25, 14, 8],
              "contents": [
                {
                  "id": 101,
                  "title": "Flash Alert",
                  "content": "Clean up storage now",
                  "imageUrl": "https://cdn.panda/v2.webp",
                  "backgroundUrl": "https://cdn.panda/v2_bg.webp",
                  "buttonText": "Clean Now",
                  "event": "v2_clean",
                  "display_type": "NOTIFICATION_ONLY"
                }
              ]
            }
        """.trimIndent()

        val parseResult = ReminderScheduleCodec.parseRemoteConfig(rawJson = rawJson)

        assertTrue(parseResult.isSuccess)
        val v2Config = parseResult.getOrNull()
        assertNotNull(v2Config)
        assertEquals(true, v2Config?.isEnabled)
        assertEquals(4, v2Config?.maxDisplayPerDay)
        assertEquals(45, v2Config?.repeatIntervalMinutes)
        assertEquals(listOf(8, 14, 20), v2Config?.targetHours)
        assertEquals(1, v2Config?.contents?.size)
        assertEquals(
            ReminderDisplayType.NOTIFICATION_ONLY,
            v2Config?.contents?.firstOrNull()?.displayType,
        )
    }

    @Test
    fun `parseRemoteConfig disables V2 cleanly when contents is missing or empty`() {
        val rawJson = """{"enabled": true, "max_display_per_day": 3, "contents": []}"""

        val parseResult = ReminderScheduleCodec.parseRemoteConfig(rawJson = rawJson)

        assertTrue(parseResult.isSuccess)
        val v2Config = parseResult.getOrNull()
        assertNotNull(v2Config)
        assertFalse(v2Config?.isEnabled ?: true)
        assertTrue(v2Config?.contents?.isEmpty() ?: false)
    }

    @Test
    fun `parseRemoteConfig returns INVALID_JSON failure on blank or malformed JSON`() {
        val blankResult = ReminderScheduleCodec.parseRemoteConfig(rawJson = "   ")
        assertTrue(blankResult.isFailure)
        assertEquals(PandaKitError.Code.INVALID_JSON, blankResult.errorOrNull()?.code)

        val malformedResult = ReminderScheduleCodec.parseRemoteConfig(rawJson = "{broken_json:[")
        assertTrue(malformedResult.isFailure)
        assertEquals(PandaKitError.Code.INVALID_JSON, malformedResult.errorOrNull()?.code)

        val primitiveRootResult = ReminderScheduleCodec.parseRemoteConfig(rawJson = "\"just_a_string\"")
        assertTrue(primitiveRootResult.isFailure)
        assertEquals(PandaKitError.Code.INVALID_JSON, primitiveRootResult.errorOrNull()?.code)
    }

    @Test
    fun `encode and decode round-trips all ReminderSchedule subtypes and V2RemoteConfig`() {
        val originalSchedules = listOf(
            ReminderSchedule.afterDelay(
                id = 1,
                delayMillis = 30_000L,
                title = "Delayed",
                content = "One-shot delay",
                fallbackImageResId = 12345,
                event = "delay_evt",
                displayType = ReminderDisplayType.NOTIFICATION_ONLY,
                nowMillis = 1_700_000_000_000L,
            ),
            ReminderBuilders.everyNDays(
                id = 2,
                intervalDays = 4,
                hour = 10,
                minute = 20,
                title = "Interval",
                content = "Every 4 days",
                anchorTimeMillis = 1_700_000_000_000L,
            ),
            ReminderBuilders.weekly(
                id = 3,
                dayOfWeek = Calendar.WEDNESDAY,
                hour = 19,
                minute = 5,
                title = "Weekly",
                content = "Midweek ping",
            ),
            ReminderBuilders.monthly(
                id = 4,
                dayOfMonth = 29,
                hour = 8,
                minute = 0,
                title = "Monthly",
                content = "End of month",
            ),
        )

        val encodedSchedules = ReminderScheduleCodec.encodeSchedules(originalSchedules)
        val decodedSchedules = ReminderScheduleCodec.decodeSchedules(encodedSchedules)
        assertEquals(originalSchedules, decodedSchedules)

        val originalV2 = V2RemoteConfig(
            isEnabled = true,
            maxDisplayPerDay = 6,
            repeatIntervalMinutes = 90,
            targetHours = listOf(9, 15, 21),
            contents = listOf(
                V2ContentItem(
                    id = 7,
                    title = "Boost",
                    content = "Tap to optimize",
                    imageUrl = "https://cdn.panda/item.webp",
                    backgroundUrl = "https://cdn.panda/bg.webp",
                    buttonText = "Optimize",
                    event = "boost_event",
                    displayType = ReminderDisplayType.FULL_SCREEN,
                ),
            ),
        )
        val encodedV2 = ReminderScheduleCodec.encodeV2Config(originalV2)
        val decodedV2 = ReminderScheduleCodec.decodeV2Config(encodedV2)
        assertEquals(originalV2, decodedV2)
    }

    @Test
    fun `deduplicateWeeklyRandom keeps one schedule per duplicated dayOfWeek`() {
        val candidates = listOf(
            ReminderBuilders.weekly(id = 1, dayOfWeek = Calendar.MONDAY, hour = 9, minute = 0, title = "M1", content = "C1"),
            ReminderBuilders.weekly(id = 2, dayOfWeek = Calendar.MONDAY, hour = 18, minute = 0, title = "M2", content = "C2"),
            ReminderBuilders.weekly(id = 3, dayOfWeek = Calendar.FRIDAY, hour = 12, minute = 0, title = "F1", content = "C3"),
        )

        val deduplicated = ReminderBuilders.deduplicateWeeklyRandom(
            candidates = candidates,
            random = Random(42),
        )

        assertEquals(2, deduplicated.size)
        assertEquals(
            setOf(Calendar.MONDAY, Calendar.FRIDAY),
            deduplicated.map { item -> item.dayOfWeek }.toSet(),
        )
    }
}
