package com.panda.kit.reminder.internal

import com.panda.kit.reminder.ReminderSchedule
import java.util.Calendar
import java.util.TimeZone

internal data class V2RuntimeState(
    val lastYearDayKey: Int = UNSET_YEAR_DAY_KEY,
    val displayCountToday: Int = 0,
    val nextContentIndex: Int = 0,
) {
    companion object {
        internal const val UNSET_YEAR_DAY_KEY: Int = -1
    }
}

internal sealed interface V2TurnDecision {
    data object DisabledOrEmpty : V2TurnDecision

    data class SkippedDailyCap(
        val updatedState: V2RuntimeState,
        val displayedToday: Int,
        val maxDisplayPerDay: Int,
        val nextTriggerAtMillis: Long,
    ) : V2TurnDecision

    data class ShowContent(
        val item: V2ContentItem,
        val updatedState: V2RuntimeState,
        val nextTriggerAtMillis: Long,
    ) : V2TurnDecision
}

internal object ReminderTimeCalculator {
    internal const val DEFAULT_MORNING_HOUR: Int = 8

    private const val MIN_HOUR: Int = 0
    private const val MAX_HOUR: Int = 23
    private const val MIN_MINUTE: Int = 0
    private const val MAX_MINUTE: Int = 59
    private const val MIN_INTERVAL_DAYS: Int = 1
    private const val DAYS_PER_WEEK: Int = 7
    private const val MIN_DAY_OF_MONTH: Int = 1
    private const val MAX_DAY_OF_MONTH: Int = 31
    private const val MIN_REPEAT_INTERVAL_MINUTES: Int = 1
    private const val MILLIS_PER_MINUTE: Long = 60_000L
    private const val MILLIS_PER_DAY: Long = 86_400_000L
    private const val FAST_FORWARD_MIN_STEPS: Long = 10L
    private const val FAST_FORWARD_SAFETY_MARGIN_STEPS: Long = 2L
    private const val YEAR_DAY_MULTIPLIER: Int = 1_000

    internal fun computeNextTriggerMillis(
        schedule: ReminderSchedule,
        nowMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault(),
    ): Long = when (schedule) {
        is ReminderSchedule.Daily -> computeDailyTriggerMillis(
            schedule = schedule,
            nowMillis = nowMillis,
            timeZone = timeZone,
        )
        is ReminderSchedule.IntervalDays -> computeIntervalDaysTriggerMillis(
            schedule = schedule,
            nowMillis = nowMillis,
            timeZone = timeZone,
        )
        is ReminderSchedule.Weekly -> computeWeeklyTriggerMillis(
            schedule = schedule,
            nowMillis = nowMillis,
            timeZone = timeZone,
        )
        is ReminderSchedule.Monthly -> computeMonthlyTriggerMillis(
            schedule = schedule,
            nowMillis = nowMillis,
            timeZone = timeZone,
        )
    }

    internal fun computeNextV2TriggerMillis(
        targetHours: List<Int>,
        repeatIntervalMinutes: Int,
        shouldTriggerAfterInterval: Boolean,
        nowMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault(),
    ): Long {
        if (shouldTriggerAfterInterval) {
            val safeIntervalMinutes = repeatIntervalMinutes.coerceAtLeast(MIN_REPEAT_INTERVAL_MINUTES)
            return nowMillis + safeIntervalMinutes * MILLIS_PER_MINUTE
        }

        val sortedValidHours = sanitizeTargetHours(targetHours)
        val calendar = Calendar.getInstance(timeZone).apply {
            timeInMillis = nowMillis
        }
        val currentHour = calendar.get(Calendar.HOUR_OF_DAY)
        val nextHourToday = sortedValidHours.firstOrNull { candidateHour ->
            candidateHour > currentHour
        }

        if (nextHourToday != null) {
            calendar.set(Calendar.HOUR_OF_DAY, nextHourToday)
            calendar.set(Calendar.MINUTE, 0)
            calendar.set(Calendar.SECOND, 0)
            calendar.set(Calendar.MILLISECOND, 0)
            return calendar.timeInMillis
        }

        return computeNextDayMorningTriggerMillis(
            sortedValidHours = sortedValidHours,
            nowMillis = nowMillis,
            timeZone = timeZone,
        )
    }

    internal fun computeYearDayKey(
        nowMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault(),
    ): Int {
        val calendar = Calendar.getInstance(timeZone).apply {
            timeInMillis = nowMillis
        }
        return calendar.get(Calendar.YEAR) * YEAR_DAY_MULTIPLIER + calendar.get(Calendar.DAY_OF_YEAR)
    }

    internal fun evaluateV2AlarmTurn(
        config: V2RemoteConfig,
        currentState: V2RuntimeState,
        nowMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault(),
    ): V2TurnDecision {
        if (!config.isEnabled || config.contents.isEmpty()) {
            return V2TurnDecision.DisabledOrEmpty
        }

        val contentCount = config.contents.size
        val safeCurrentIndex = ((currentState.nextContentIndex % contentCount) + contentCount) % contentCount
        val todayYearDayKey = computeYearDayKey(nowMillis = nowMillis, timeZone = timeZone)
        val effectiveCountToday = if (currentState.lastYearDayKey == todayYearDayKey) {
            currentState.displayCountToday.coerceAtLeast(0)
        } else {
            0
        }

        val safeMaxPerDay = config.maxDisplayPerDay.coerceAtLeast(0)
        if (effectiveCountToday >= safeMaxPerDay) {
            val sortedValidHours = sanitizeTargetHours(config.targetHours)
            val tomorrowTriggerAtMillis = computeNextDayMorningTriggerMillis(
                sortedValidHours = sortedValidHours,
                nowMillis = nowMillis,
                timeZone = timeZone,
            )
            val updatedState = V2RuntimeState(
                lastYearDayKey = todayYearDayKey,
                displayCountToday = effectiveCountToday,
                nextContentIndex = safeCurrentIndex,
            )
            return V2TurnDecision.SkippedDailyCap(
                updatedState = updatedState,
                displayedToday = effectiveCountToday,
                maxDisplayPerDay = safeMaxPerDay,
                nextTriggerAtMillis = tomorrowTriggerAtMillis,
            )
        }

        val selectedItem = config.contents.getOrNull(safeCurrentIndex)
            ?: return V2TurnDecision.DisabledOrEmpty
        val rotatedNextIndex = (safeCurrentIndex + 1) % contentCount
        val incrementedCountToday = effectiveCountToday + 1
        val updatedState = V2RuntimeState(
            lastYearDayKey = todayYearDayKey,
            displayCountToday = incrementedCountToday,
            nextContentIndex = rotatedNextIndex,
        )
        val nextIntervalTriggerMillis = computeNextV2TriggerMillis(
            targetHours = config.targetHours,
            repeatIntervalMinutes = config.repeatIntervalMinutes,
            shouldTriggerAfterInterval = true,
            nowMillis = nowMillis,
            timeZone = timeZone,
        )
        return V2TurnDecision.ShowContent(
            item = selectedItem,
            updatedState = updatedState,
            nextTriggerAtMillis = nextIntervalTriggerMillis,
        )
    }

    private fun computeDailyTriggerMillis(
        schedule: ReminderSchedule.Daily,
        nowMillis: Long,
        timeZone: TimeZone,
    ): Long {
        if (!schedule.isRepeating && schedule.exactTriggerAtMillis > nowMillis) {
            return schedule.exactTriggerAtMillis
        }
        val calendar = Calendar.getInstance(timeZone).apply {
            timeInMillis = nowMillis
            set(Calendar.HOUR_OF_DAY, schedule.hour.coerceIn(MIN_HOUR, MAX_HOUR))
            set(Calendar.MINUTE, schedule.minute.coerceIn(MIN_MINUTE, MAX_MINUTE))
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        if (calendar.timeInMillis <= nowMillis) {
            calendar.add(Calendar.DAY_OF_YEAR, 1)
        }
        return calendar.timeInMillis
    }

    private fun computeIntervalDaysTriggerMillis(
        schedule: ReminderSchedule.IntervalDays,
        nowMillis: Long,
        timeZone: TimeZone,
    ): Long {
        val safeStepDays = schedule.intervalDays.coerceAtLeast(MIN_INTERVAL_DAYS)
        val calendar = Calendar.getInstance(timeZone).apply {
            timeInMillis = schedule.anchorTimeMillis
            set(Calendar.HOUR_OF_DAY, schedule.hour.coerceIn(MIN_HOUR, MAX_HOUR))
            set(Calendar.MINUTE, schedule.minute.coerceIn(MIN_MINUTE, MAX_MINUTE))
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            add(Calendar.DAY_OF_YEAR, safeStepDays)
        }

        if (calendar.timeInMillis <= nowMillis) {
            val approximateStepMillis = safeStepDays * MILLIS_PER_DAY
            val elapsedMillis = (nowMillis - calendar.timeInMillis).coerceAtLeast(0L)
            val totalStepsBehind = elapsedMillis / approximateStepMillis
            if (totalStepsBehind > FAST_FORWARD_MIN_STEPS) {
                val safeFastForwardSteps = totalStepsBehind - FAST_FORWARD_SAFETY_MARGIN_STEPS
                val daysToJump = (safeFastForwardSteps * safeStepDays)
                    .coerceAtMost(Int.MAX_VALUE.toLong())
                    .toInt()
                calendar.add(Calendar.DAY_OF_YEAR, daysToJump)
            }
            while (calendar.timeInMillis <= nowMillis) {
                calendar.add(Calendar.DAY_OF_YEAR, safeStepDays)
            }
        }
        return calendar.timeInMillis
    }

    private fun computeWeeklyTriggerMillis(
        schedule: ReminderSchedule.Weekly,
        nowMillis: Long,
        timeZone: TimeZone,
    ): Long {
        val calendar = Calendar.getInstance(timeZone).apply {
            timeInMillis = nowMillis
            set(
                Calendar.DAY_OF_WEEK,
                schedule.dayOfWeek.coerceIn(Calendar.SUNDAY, Calendar.SATURDAY),
            )
            set(Calendar.HOUR_OF_DAY, schedule.hour.coerceIn(MIN_HOUR, MAX_HOUR))
            set(Calendar.MINUTE, schedule.minute.coerceIn(MIN_MINUTE, MAX_MINUTE))
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        while (calendar.timeInMillis <= nowMillis) {
            calendar.add(Calendar.DAY_OF_YEAR, DAYS_PER_WEEK)
        }
        return calendar.timeInMillis
    }

    private fun computeMonthlyTriggerMillis(
        schedule: ReminderSchedule.Monthly,
        nowMillis: Long,
        timeZone: TimeZone,
    ): Long {
        val safeDesiredDay = schedule.dayOfMonth.coerceIn(MIN_DAY_OF_MONTH, MAX_DAY_OF_MONTH)
        val calendar = Calendar.getInstance(timeZone).apply {
            timeInMillis = nowMillis
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, schedule.hour.coerceIn(MIN_HOUR, MAX_HOUR))
            set(Calendar.MINUTE, schedule.minute.coerceIn(MIN_MINUTE, MAX_MINUTE))
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val maxDayCurrentMonth = calendar.getActualMaximum(Calendar.DAY_OF_MONTH)
        calendar.set(Calendar.DAY_OF_MONTH, safeDesiredDay.coerceAtMost(maxDayCurrentMonth))

        if (calendar.timeInMillis <= nowMillis) {
            calendar.set(Calendar.DAY_OF_MONTH, 1)
            calendar.add(Calendar.MONTH, 1)
            val maxDayNextMonth = calendar.getActualMaximum(Calendar.DAY_OF_MONTH)
            calendar.set(Calendar.DAY_OF_MONTH, safeDesiredDay.coerceAtMost(maxDayNextMonth))
        }
        return calendar.timeInMillis
    }

    private fun sanitizeTargetHours(targetHours: List<Int>): List<Int> =
        targetHours
            .filter { hour -> hour in MIN_HOUR..MAX_HOUR }
            .distinct()
            .sorted()

    private fun computeNextDayMorningTriggerMillis(
        sortedValidHours: List<Int>,
        nowMillis: Long,
        timeZone: TimeZone,
    ): Long {
        val morningHour = sortedValidHours.firstOrNull() ?: DEFAULT_MORNING_HOUR
        val calendar = Calendar.getInstance(timeZone).apply {
            timeInMillis = nowMillis
            add(Calendar.DAY_OF_YEAR, 1)
            set(Calendar.HOUR_OF_DAY, morningHour)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return calendar.timeInMillis
    }
}
