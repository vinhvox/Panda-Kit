package com.panda.kit.permission

import androidx.annotation.Keep

@Keep
public sealed interface PandaPermissionType {
    public val id: String

    @Keep
    public data object Notifications : PandaPermissionType {
        override val id: String = "notifications"
    }

    @Keep
    public data object Camera : PandaPermissionType {
        override val id: String = "camera"
    }

    @Keep
    public data object RecordAudio : PandaPermissionType {
        override val id: String = "record_audio"
    }

    @Keep
    public data object ReadContacts : PandaPermissionType {
        override val id: String = "read_contacts"
    }

    @Keep
    public data object FineLocation : PandaPermissionType {
        override val id: String = "fine_location"
    }

    @Keep
    public data object CoarseLocation : PandaPermissionType {
        override val id: String = "coarse_location"
    }

    @Keep
    public data object MediaImages : PandaPermissionType {
        override val id: String = "media_images"
    }

    @Keep
    public data object MediaVideo : PandaPermissionType {
        override val id: String = "media_video"
    }

    @Keep
    public data object MediaVisual : PandaPermissionType {
        override val id: String = "media_visual"
    }

    @Keep
    public data object MediaAudio : PandaPermissionType {
        override val id: String = "media_audio"
    }

    @Keep
    public data class CustomRuntime(
        public val permissions: List<String>,
        override val id: String = permissions.joinToString(separator = ",").ifBlank { "custom_runtime" },
    ) : PandaPermissionType

    @Keep
    public data object AllFilesAccess : PandaPermissionType {
        override val id: String = "all_files_access"
    }

    @Keep
    public data object UsageStats : PandaPermissionType {
        override val id: String = "usage_stats"
    }

    @Keep
    public data object SystemOverlay : PandaPermissionType {
        override val id: String = "system_overlay"
    }

    @Keep
    public data object WriteSystemSettings : PandaPermissionType {
        override val id: String = "write_system_settings"
    }

    @Keep
    public data object InstallUnknownApps : PandaPermissionType {
        override val id: String = "install_unknown_apps"
    }

    @Keep
    public data object ExactAlarm : PandaPermissionType {
        override val id: String = "exact_alarm"
    }

    @Keep
    public data object FullScreenIntent : PandaPermissionType {
        override val id: String = "full_screen_intent"
    }

    @Keep
    public data object NotificationListener : PandaPermissionType {
        override val id: String = "notification_listener"
    }

    @Keep
    public data object IgnoreBatteryOptimizations : PandaPermissionType {
        override val id: String = "ignore_battery_optimizations"
    }

    public val isSpecialSettingsAccess: Boolean
        get() = when (this) {
            AllFilesAccess,
            UsageStats,
            SystemOverlay,
            WriteSystemSettings,
            InstallUnknownApps,
            ExactAlarm,
            FullScreenIntent,
            NotificationListener,
            IgnoreBatteryOptimizations,
            -> true
            else -> false
        }
}
