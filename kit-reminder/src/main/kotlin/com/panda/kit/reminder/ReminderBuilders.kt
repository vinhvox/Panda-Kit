package com.panda.kit.reminder

import androidx.annotation.DrawableRes
import androidx.annotation.Keep
import java.util.Calendar
import kotlin.random.Random

@Keep
public object ReminderBuilders {
    private const val MIN_HOUR: Int = 0
    private const val MAX_HOUR: Int = 23
    private const val MIN_MINUTE: Int = 0
    private const val MAX_MINUTE: Int = 59
    private const val MIN_INTERVAL_DAYS: Int = 1
    private const val MIN_DAY_OF_MONTH: Int = 1
    private const val MAX_DAY_OF_MONTH: Int = 31

    public fun daily(
        id: Int,
        hour: Int,
        minute: Int,
        title: String,
        content: String,
        buttonText: String = ReminderSchedule.DEFAULT_BUTTON_TEXT,
        imageUrl: String = "",
        backgroundUrl: String = "",
        @DrawableRes fallbackImageResId: Int? = null,
        event: String = "",
        isRepeating: Boolean = true,
        displayType: ReminderDisplayType = ReminderDisplayType.FULL_SCREEN,
    ): ReminderSchedule.Daily = ReminderSchedule.Daily(
        id = id,
        title = title,
        content = content,
        buttonText = buttonText.ifBlank { ReminderSchedule.DEFAULT_BUTTON_TEXT },
        hour = hour.coerceIn(MIN_HOUR, MAX_HOUR),
        minute = minute.coerceIn(MIN_MINUTE, MAX_MINUTE),
        imageUrl = imageUrl,
        backgroundUrl = backgroundUrl,
        fallbackImageResId = fallbackImageResId,
        event = event,
        isRepeating = isRepeating,
        displayType = displayType,
    )

    public fun everyNDays(
        id: Int,
        intervalDays: Int,
        hour: Int,
        minute: Int,
        title: String,
        content: String,
        buttonText: String = ReminderSchedule.DEFAULT_BUTTON_TEXT,
        anchorTimeMillis: Long = System.currentTimeMillis(),
        imageUrl: String = "",
        backgroundUrl: String = "",
        @DrawableRes fallbackImageResId: Int? = null,
        event: String = "",
        isRepeating: Boolean = true,
        displayType: ReminderDisplayType = ReminderDisplayType.FULL_SCREEN,
    ): ReminderSchedule.IntervalDays = ReminderSchedule.IntervalDays(
        id = id,
        title = title,
        content = content,
        buttonText = buttonText.ifBlank { ReminderSchedule.DEFAULT_BUTTON_TEXT },
        intervalDays = intervalDays.coerceAtLeast(MIN_INTERVAL_DAYS),
        hour = hour.coerceIn(MIN_HOUR, MAX_HOUR),
        minute = minute.coerceIn(MIN_MINUTE, MAX_MINUTE),
        anchorTimeMillis = anchorTimeMillis,
        imageUrl = imageUrl,
        backgroundUrl = backgroundUrl,
        fallbackImageResId = fallbackImageResId,
        event = event,
        isRepeating = isRepeating,
        displayType = displayType,
    )

    public fun weekly(
        id: Int,
        dayOfWeek: Int,
        hour: Int,
        minute: Int,
        title: String,
        content: String,
        buttonText: String = ReminderSchedule.DEFAULT_BUTTON_TEXT,
        imageUrl: String = "",
        backgroundUrl: String = "",
        @DrawableRes fallbackImageResId: Int? = null,
        event: String = "",
        isRepeating: Boolean = true,
        displayType: ReminderDisplayType = ReminderDisplayType.FULL_SCREEN,
    ): ReminderSchedule.Weekly = ReminderSchedule.Weekly(
        id = id,
        title = title,
        content = content,
        buttonText = buttonText.ifBlank { ReminderSchedule.DEFAULT_BUTTON_TEXT },
        dayOfWeek = dayOfWeek.coerceIn(Calendar.SUNDAY, Calendar.SATURDAY),
        hour = hour.coerceIn(MIN_HOUR, MAX_HOUR),
        minute = minute.coerceIn(MIN_MINUTE, MAX_MINUTE),
        imageUrl = imageUrl,
        backgroundUrl = backgroundUrl,
        fallbackImageResId = fallbackImageResId,
        event = event,
        isRepeating = isRepeating,
        displayType = displayType,
    )

    public fun monthly(
        id: Int,
        dayOfMonth: Int,
        hour: Int,
        minute: Int,
        title: String,
        content: String,
        buttonText: String = ReminderSchedule.DEFAULT_BUTTON_TEXT,
        imageUrl: String = "",
        backgroundUrl: String = "",
        @DrawableRes fallbackImageResId: Int? = null,
        event: String = "",
        isRepeating: Boolean = true,
        displayType: ReminderDisplayType = ReminderDisplayType.FULL_SCREEN,
    ): ReminderSchedule.Monthly = ReminderSchedule.Monthly(
        id = id,
        title = title,
        content = content,
        buttonText = buttonText.ifBlank { ReminderSchedule.DEFAULT_BUTTON_TEXT },
        dayOfMonth = dayOfMonth.coerceIn(MIN_DAY_OF_MONTH, MAX_DAY_OF_MONTH),
        hour = hour.coerceIn(MIN_HOUR, MAX_HOUR),
        minute = minute.coerceIn(MIN_MINUTE, MAX_MINUTE),
        imageUrl = imageUrl,
        backgroundUrl = backgroundUrl,
        fallbackImageResId = fallbackImageResId,
        event = event,
        isRepeating = isRepeating,
        displayType = displayType,
    )

    public fun afterDelay(
        id: Int,
        delayMillis: Long,
        title: String,
        content: String,
        buttonText: String = ReminderSchedule.DEFAULT_BUTTON_TEXT,
        imageUrl: String = "",
        backgroundUrl: String = "",
        @DrawableRes fallbackImageResId: Int? = null,
        event: String = "",
        displayType: ReminderDisplayType = ReminderDisplayType.FULL_SCREEN,
        nowMillis: Long = System.currentTimeMillis(),
    ): ReminderSchedule.Daily = ReminderSchedule.afterDelay(
        id = id,
        delayMillis = delayMillis,
        title = title,
        content = content,
        buttonText = buttonText,
        imageUrl = imageUrl,
        backgroundUrl = backgroundUrl,
        fallbackImageResId = fallbackImageResId,
        event = event,
        displayType = displayType,
        nowMillis = nowMillis,
    )

    public fun deduplicateWeeklyRandom(
        candidates: List<ReminderSchedule.Weekly>,
        random: Random = Random.Default,
    ): List<ReminderSchedule.Weekly> {
        if (candidates.size <= 1) return candidates.toList()
        val groupedByDay = candidates.groupBy { candidate ->
            candidate.dayOfWeek.coerceIn(Calendar.SUNDAY, Calendar.SATURDAY)
        }
        return groupedByDay.values.mapNotNull { sameDayGroup ->
            if (sameDayGroup.size == 1) {
                sameDayGroup.firstOrNull()
            } else {
                sameDayGroup.getOrNull(random.nextInt(sameDayGroup.size))
            }
        }
    }
}
