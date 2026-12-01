package com.panda.kit.reminder

import com.panda.kit.reminder.internal.ReminderTimeCalculator
import java.util.Calendar
import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReminderTimeCalculatorTest {
    private val utcZone: TimeZone = TimeZone.getTimeZone("UTC")

    @Test
    fun `Daily schedule triggers today when target time is ahead of now and tomorrow when passed`() {
        val nowMillis = utcMillis(year = 2026, month = Calendar.MAY, day = 10, hour = 10, minute = 30)

        val afternoonSchedule = ReminderBuilders.daily(
            id = 1,
            hour = 14,
            minute = 15,
            title = "Afternoon",
            content = "Check in",
        )
        val afternoonTrigger = ReminderTimeCalculator.computeNextTriggerMillis(
            schedule = afternoonSchedule,
            nowMillis = nowMillis,
            timeZone = utcZone,
        )
        assertEquals(
            utcMillis(year = 2026, month = Calendar.MAY, day = 10, hour = 14, minute = 15),
            afternoonTrigger,
        )

        val passedMorningSchedule = ReminderBuilders.daily(
            id = 2,
            hour = 9,
            minute = 0,
            title = "Morning",
            content = "Start",
        )
        val morningTrigger = ReminderTimeCalculator.computeNextTriggerMillis(
            schedule = passedMorningSchedule,
            nowMillis = nowMillis,
            timeZone = utcZone,
        )
        assertEquals(
            utcMillis(year = 2026, month = Calendar.MAY, day = 11, hour = 9, minute = 0),
            morningTrigger,
        )
    }

    @Test
    fun `Daily one-shot afterDelay preserves exactTriggerAtMillis when still in the future`() {
        val nowMillis = utcMillis(year = 2026, month = Calendar.MAY, day = 10, hour = 10, minute = 30)
        val delayedSchedule = ReminderSchedule.afterDelay(
            id = 99,
            delayMillis = 45_000L,
            title = "Quick Reminder",
            content = "45 seconds later",
            nowMillis = nowMillis,
        )

        val triggerAtMillis = ReminderTimeCalculator.computeNextTriggerMillis(
            schedule = delayedSchedule,
            nowMillis = nowMillis,
            timeZone = utcZone,
        )

        assertEquals(nowMillis + 45_000L, triggerAtMillis)
    }

    @Test
    fun `IntervalDays advances multiple steps strictly past nowMillis to prevent immediate refire loop`() {
        val anchorMillis = utcMillis(year = 2026, month = Calendar.JANUARY, day = 1, hour = 8, minute = 0)
        val nowMillis = utcMillis(year = 2026, month = Calendar.JANUARY, day = 10, hour = 9, minute = 0)

        val intervalSchedule = ReminderBuilders.everyNDays(
            id = 3,
            intervalDays = 3,
            hour = 8,
            minute = 0,
            title = "Every 3 Days",
            content = "Anchor Jan 1 -> Jan 4 -> Jan 7 -> Jan 10 (passed at 09:00) -> Jan 13",
            anchorTimeMillis = anchorMillis,
        )

        val nextTriggerMillis = ReminderTimeCalculator.computeNextTriggerMillis(
            schedule = intervalSchedule,
            nowMillis = nowMillis,
            timeZone = utcZone,
        )

        assertTrue(nextTriggerMillis > nowMillis)
        assertEquals(
            utcMillis(year = 2026, month = Calendar.JANUARY, day = 13, hour = 8, minute = 0),
            nextTriggerMillis,
        )
    }

    @Test
    fun `Weekly schedule wraps cleanly to next week when target day and time have passed`() {
        // 2026-05-13 is a Wednesday.
        val wednesdayNoonMillis = utcMillis(year = 2026, month = Calendar.MAY, day = 13, hour = 12, minute = 0)
        val mondaySchedule = ReminderBuilders.weekly(
            id = 4,
            dayOfWeek = Calendar.MONDAY,
            hour = 9,
            minute = 30,
            title = "Monday Kickoff",
            content = "Next Monday is May 18",
        )

        val nextTriggerMillis = ReminderTimeCalculator.computeNextTriggerMillis(
            schedule = mondaySchedule,
            nowMillis = wednesdayNoonMillis,
            timeZone = utcZone,
        )

        assertEquals(
            utcMillis(year = 2026, month = Calendar.MAY, day = 18, hour = 9, minute = 30),
            nextTriggerMillis,
        )
    }

    @Test
    fun `Monthly schedule clamps Jan 31 to Feb 28 in non-leap year and Feb 29 in leap year`() {
        val monthlyDay31 = ReminderBuilders.monthly(
            id = 5,
            dayOfMonth = 31,
            hour = 10,
            minute = 0,
            title = "Month End",
            content = "Bill reminder",
        )

        // Non-leap year 2026: Jan 31 12:00 -> advances to Feb 2026 clamped at Feb 28 10:00.
        val jan31NonLeapNoon = utcMillis(year = 2026, month = Calendar.JANUARY, day = 31, hour = 12, minute = 0)
        val febNonLeapTrigger = ReminderTimeCalculator.computeNextTriggerMillis(
            schedule = monthlyDay31,
            nowMillis = jan31NonLeapNoon,
            timeZone = utcZone,
        )
        assertEquals(
            utcMillis(year = 2026, month = Calendar.FEBRUARY, day = 28, hour = 10, minute = 0),
            febNonLeapTrigger,
        )

        // Leap year 2028: Jan 31 12:00 -> advances to Feb 2028 clamped at Feb 29 10:00.
        val jan31LeapNoon = utcMillis(year = 2028, month = Calendar.JANUARY, day = 31, hour = 12, minute = 0)
        val febLeapTrigger = ReminderTimeCalculator.computeNextTriggerMillis(
            schedule = monthlyDay31,
            nowMillis = jan31LeapNoon,
            timeZone = utcZone,
        )
        assertEquals(
            utcMillis(year = 2028, month = Calendar.FEBRUARY, day = 29, hour = 10, minute = 0),
            febLeapTrigger,
        )
    }

    @Test
    fun `V2 trigger calculation handles interval mode, same-day target hour, and tomorrow rollover`() {
        val nowAt1130 = utcMillis(year = 2026, month = Calendar.JULY, day = 20, hour = 11, minute = 30)
        val targetHours = listOf(8, 14, 20)

        val intervalTrigger = ReminderTimeCalculator.computeNextV2TriggerMillis(
            targetHours = targetHours,
            repeatIntervalMinutes = 45,
            shouldTriggerAfterInterval = true,
            nowMillis = nowAt1130,
            timeZone = utcZone,
        )
        assertEquals(nowAt1130 + 45L * 60_000L, intervalTrigger)

        val sameDayTargetTrigger = ReminderTimeCalculator.computeNextV2TriggerMillis(
            targetHours = targetHours,
            repeatIntervalMinutes = 45,
            shouldTriggerAfterInterval = false,
            nowMillis = nowAt1130,
            timeZone = utcZone,
        )
        assertEquals(
            utcMillis(year = 2026, month = Calendar.JULY, day = 20, hour = 14, minute = 0),
            sameDayTargetTrigger,
        )

        val nowAt2130 = utcMillis(year = 2026, month = Calendar.JULY, day = 20, hour = 21, minute = 30)
        val tomorrowTargetTrigger = ReminderTimeCalculator.computeNextV2TriggerMillis(
            targetHours = targetHours,
            repeatIntervalMinutes = 45,
            shouldTriggerAfterInterval = false,
            nowMillis = nowAt2130,
            timeZone = utcZone,
        )
        assertEquals(
            utcMillis(year = 2026, month = Calendar.JULY, day = 21, hour = 8, minute = 0),
            tomorrowTargetTrigger,
        )
    }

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
