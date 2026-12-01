package com.panda.kit.reminder

import androidx.annotation.DrawableRes
import androidx.annotation.Keep
import java.util.Calendar

@Keep
public sealed class ReminderSchedule {
    public abstract val id: Int
    public abstract val title: String
    public abstract val content: String
    public abstract val buttonText: String
    public abstract val imageUrl: String
    public abstract val backgroundUrl: String

    @get:DrawableRes
    public abstract val fallbackImageResId: Int?
    public abstract val event: String
    public abstract val isRepeating: Boolean
    public abstract val displayType: ReminderDisplayType

    @Keep
    public data class Daily(
        override val id: Int,
        override val title: String,
        override val content: String,
        override val buttonText: String = DEFAULT_BUTTON_TEXT,
        public val hour: Int,
        public val minute: Int,
        public val exactTriggerAtMillis: Long = 0L,
        override val imageUrl: String = "",
        override val backgroundUrl: String = "",
        @DrawableRes override val fallbackImageResId: Int? = null,
        override val event: String = "",
        override val isRepeating: Boolean = true,
        override val displayType: ReminderDisplayType = ReminderDisplayType.FULL_SCREEN,
    ) : ReminderSchedule()

    @Keep
    public data class IntervalDays(
        override val id: Int,
        override val title: String,
        override val content: String,
        override val buttonText: String = DEFAULT_BUTTON_TEXT,
        public val intervalDays: Int,
        public val hour: Int,
        public val minute: Int,
        public val anchorTimeMillis: Long = System.currentTimeMillis(),
        override val imageUrl: String = "",
        override val backgroundUrl: String = "",
        @DrawableRes override val fallbackImageResId: Int? = null,
        override val event: String = "",
        override val isRepeating: Boolean = true,
        override val displayType: ReminderDisplayType = ReminderDisplayType.FULL_SCREEN,
    ) : ReminderSchedule()

    @Keep
    public data class Weekly(
        override val id: Int,
        override val title: String,
        override val content: String,
        override val buttonText: String = DEFAULT_BUTTON_TEXT,
        public val dayOfWeek: Int,
        public val hour: Int,
        public val minute: Int,
        override val imageUrl: String = "",
        override val backgroundUrl: String = "",
        @DrawableRes override val fallbackImageResId: Int? = null,
        override val event: String = "",
        override val isRepeating: Boolean = true,
        override val displayType: ReminderDisplayType = ReminderDisplayType.FULL_SCREEN,
    ) : ReminderSchedule()

    @Keep
    public data class Monthly(
        override val id: Int,
        override val title: String,
        override val content: String,
        override val buttonText: String = DEFAULT_BUTTON_TEXT,
        public val dayOfMonth: Int,
        public val hour: Int,
        public val minute: Int,
        override val imageUrl: String = "",
        override val backgroundUrl: String = "",
        @DrawableRes override val fallbackImageResId: Int? = null,
        override val event: String = "",
        override val isRepeating: Boolean = true,
        override val displayType: ReminderDisplayType = ReminderDisplayType.FULL_SCREEN,
    ) : ReminderSchedule()

    public companion object {
        public const val DEFAULT_BUTTON_TEXT: String = "Open"

        public fun afterDelay(
            id: Int,
            delayMillis: Long,
            title: String,
            content: String,
            buttonText: String = DEFAULT_BUTTON_TEXT,
            imageUrl: String = "",
            backgroundUrl: String = "",
            @DrawableRes fallbackImageResId: Int? = null,
            event: String = "",
            displayType: ReminderDisplayType = ReminderDisplayType.FULL_SCREEN,
            nowMillis: Long = System.currentTimeMillis(),
        ): Daily {
            val safeDelayMillis = delayMillis.coerceAtLeast(1_000L)
            val triggerAtMillis = nowMillis + safeDelayMillis
            val calendar = Calendar.getInstance().apply { timeInMillis = triggerAtMillis }
            return Daily(
                id = id,
                title = title,
                content = content,
                buttonText = buttonText,
                hour = calendar.get(Calendar.HOUR_OF_DAY),
                minute = calendar.get(Calendar.MINUTE),
                exactTriggerAtMillis = triggerAtMillis,
                imageUrl = imageUrl,
                backgroundUrl = backgroundUrl,
                fallbackImageResId = fallbackImageResId,
                event = event,
                isRepeating = false,
                displayType = displayType,
            )
        }
    }
}
