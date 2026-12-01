package com.panda.kit.reminder

import com.panda.kit.reminder.internal.ReminderTimeCalculator
import com.panda.kit.reminder.internal.V2ContentItem
import com.panda.kit.reminder.internal.V2RemoteConfig
import com.panda.kit.reminder.internal.V2RuntimeState
import com.panda.kit.reminder.internal.V2TurnDecision
import java.util.Calendar
import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReminderV2EvaluatorTest {
    private val utcZone: TimeZone = TimeZone.getTimeZone("UTC")

    @Test
    fun `evaluateV2AlarmTurn rotates contents, enforces daily cap, and schedules tomorrow on cap`() {
        val config = sampleV2Config(maxDisplayPerDay = 2, repeatIntervalMinutes = 30)
        val day1Morning = utcMillis(year = 2026, month = Calendar.AUGUST, day = 5, hour = 9, minute = 0)

        // Turn 1: shows item 0, count becomes 1, next index becomes 1.
        val turn1 = ReminderTimeCalculator.evaluateV2AlarmTurn(
            config = config,
            currentState = V2RuntimeState(),
            nowMillis = day1Morning,
            timeZone = utcZone,
        ) as? V2TurnDecision.ShowContent
        assertNotNull(turn1)
        assertEquals(101, turn1?.item?.id)
        assertEquals(1, turn1?.updatedState?.displayCountToday)
        assertEquals(1, turn1?.updatedState?.nextContentIndex)
        assertEquals(day1Morning + 30L * 60_000L, turn1?.nextTriggerAtMillis)

        // Turn 2: shows item 1, count becomes 2 (hits cap on next turn), next index wraps to 0.
        val day1Midday = day1Morning + 30L * 60_000L
        val turn2 = ReminderTimeCalculator.evaluateV2AlarmTurn(
            config = config,
            currentState = turn1?.updatedState ?: V2RuntimeState(),
            nowMillis = day1Midday,
            timeZone = utcZone,
        ) as? V2TurnDecision.ShowContent
        assertNotNull(turn2)
        assertEquals(102, turn2?.item?.id)
        assertEquals(2, turn2?.updatedState?.displayCountToday)
        assertEquals(0, turn2?.updatedState?.nextContentIndex)

        // Turn 3 (same day): hits daily cap (2 >= 2) -> emits SkippedDailyCap and schedules tomorrow 09:00.
        val day1Afternoon = day1Midday + 30L * 60_000L
        val turn3 = ReminderTimeCalculator.evaluateV2AlarmTurn(
            config = config,
            currentState = turn2?.updatedState ?: V2RuntimeState(),
            nowMillis = day1Afternoon,
            timeZone = utcZone,
        ) as? V2TurnDecision.SkippedDailyCap
        assertNotNull(turn3)
        assertEquals(2, turn3?.displayedToday)
        assertEquals(2, turn3?.maxDisplayPerDay)
        assertEquals(
            utcMillis(year = 2026, month = Calendar.AUGUST, day = 6, hour = 9, minute = 0),
            turn3?.nextTriggerAtMillis,
        )
    }

    @Test
    fun `evaluateV2AlarmTurn resets daily counter on new day and across same DAY_OF_YEAR in next year`() {
        val config = sampleV2Config(maxDisplayPerDay = 1, repeatIntervalMinutes = 60)
        val march15Year2026 = utcMillis(year = 2026, month = Calendar.MARCH, day = 15, hour = 10, minute = 0)
        val march15Year2027 = utcMillis(year = 2027, month = Calendar.MARCH, day = 15, hour = 10, minute = 0)

        val key2026 = ReminderTimeCalculator.computeYearDayKey(
            nowMillis = march15Year2026,
            timeZone = utcZone,
        )
        val key2027 = ReminderTimeCalculator.computeYearDayKey(
            nowMillis = march15Year2027,
            timeZone = utcZone,
        )
        assertNotEquals(key2026, key2027)

        val capped2026State = V2RuntimeState(
            lastYearDayKey = key2026,
            displayCountToday = 1,
            nextContentIndex = 1,
        )

        val turnIn2027 = ReminderTimeCalculator.evaluateV2AlarmTurn(
            config = config,
            currentState = capped2026State,
            nowMillis = march15Year2027,
            timeZone = utcZone,
        ) as? V2TurnDecision.ShowContent

        assertNotNull(turnIn2027)
        assertEquals(102, turnIn2027?.item?.id)
        assertEquals(1, turnIn2027?.updatedState?.displayCountToday)
        assertEquals(key2027, turnIn2027?.updatedState?.lastYearDayKey)
    }

    @Test
    fun `evaluateV2AlarmTurn returns DisabledOrEmpty when config is disabled or contents is empty`() {
        val nowMillis = utcMillis(year = 2026, month = Calendar.OCTOBER, day = 1, hour = 9, minute = 0)
        val disabledConfig = sampleV2Config(maxDisplayPerDay = 3, repeatIntervalMinutes = 60)
            .copy(isEnabled = false)

        val disabledDecision = ReminderTimeCalculator.evaluateV2AlarmTurn(
            config = disabledConfig,
            currentState = V2RuntimeState(),
            nowMillis = nowMillis,
            timeZone = utcZone,
        )
        assertTrue(disabledDecision is V2TurnDecision.DisabledOrEmpty)

        val emptyContentsConfig = sampleV2Config(maxDisplayPerDay = 3, repeatIntervalMinutes = 60)
            .copy(contents = emptyList())
        val emptyDecision = ReminderTimeCalculator.evaluateV2AlarmTurn(
            config = emptyContentsConfig,
            currentState = V2RuntimeState(),
            nowMillis = nowMillis,
            timeZone = utcZone,
        )
        assertTrue(emptyDecision is V2TurnDecision.DisabledOrEmpty)
    }

    private fun sampleV2Config(
        maxDisplayPerDay: Int,
        repeatIntervalMinutes: Int,
    ): V2RemoteConfig = V2RemoteConfig(
        isEnabled = true,
        maxDisplayPerDay = maxDisplayPerDay,
        repeatIntervalMinutes = repeatIntervalMinutes,
        targetHours = listOf(9, 18),
        contents = listOf(
            V2ContentItem(
                id = 101,
                title = "Item One",
                content = "First body",
                imageUrl = "",
                backgroundUrl = "",
                buttonText = "Open",
                event = "evt_1",
                displayType = ReminderDisplayType.FULL_SCREEN,
            ),
            V2ContentItem(
                id = 102,
                title = "Item Two",
                content = "Second body",
                imageUrl = "",
                backgroundUrl = "",
                buttonText = "Open",
                event = "evt_2",
                displayType = ReminderDisplayType.NOTIFICATION_ONLY,
            ),
        ),
    )

    private fun utcMillis(
        year: Int,
        month: Int,
        day: Int,
        hour: Int,
        minute: Int,
    ): Long = Calendar.getInstance(utcZone).apply {
        set(Calendar.YEAR, year)
        set(Calendar.MONTH, month)
        set(Calendar.DAY_OF_MONTH, day)
        set(Calendar.HOUR_OF_DAY, hour)
        set(Calendar.MINUTE, minute)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis
}
