package com.panda.kit.reminder

import androidx.annotation.Keep

@Keep
public enum class ReminderDisplayType {
    FULL_SCREEN,
    NOTIFICATION_ONLY;

    public companion object {
        public fun fromWireValue(rawValue: String?): ReminderDisplayType {
            if (rawValue.isNullOrBlank()) return FULL_SCREEN
            return entries.firstOrNull { entry ->
                entry.name.equals(rawValue.trim(), ignoreCase = true)
            } ?: FULL_SCREEN
        }
    }
}
