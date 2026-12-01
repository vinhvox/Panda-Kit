package com.panda.kit.permission

import androidx.annotation.DrawableRes
import androidx.annotation.Keep
import androidx.annotation.LayoutRes
import androidx.annotation.StringRes
import com.panda.kit.core.PandaKitError

@Keep
public enum class PermissionStatus {
    GRANTED,
    PARTIAL_GRANTED,
    DENIED,
    PERMANENTLY_DENIED;

    public val isGrantedOrPartial: Boolean
        get() = this == GRANTED || this == PARTIAL_GRANTED
}

@Keep
public enum class DisclosurePolicy {
    AUTO,
    ALWAYS,
    NEVER,
}

@Keep
public enum class PermissionThemeMode {
    SYSTEM,
    LIGHT,
    DARK,
}

@Keep
public enum class PermissionDismissSource {
    CANCEL_BUTTON,
    BACK_PRESS,
    TOUCH_OUTSIDE,
}

@Keep
public enum class PermissionDialogStep {
    PROMINENT_DISCLOSURE,
    SETTINGS_RATIONALE,
}

@Keep
public data class PermissionResult(
    public val permission: PandaPermissionType,
    public val status: PermissionStatus,
    public val wasAutoReturnedFromSettings: Boolean = false,
) {
    public val isGranted: Boolean
        get() = status.isGrantedOrPartial

    public val isFullGrant: Boolean
        get() = status == PermissionStatus.GRANTED

    public val isPartialGrant: Boolean
        get() = status == PermissionStatus.PARTIAL_GRANTED

    public val isPermanentlyDenied: Boolean
        get() = status == PermissionStatus.PERMANENTLY_DENIED
}

@Keep
public data class MultiPermissionResult(
    public val results: Map<PandaPermissionType, PermissionResult>,
) {
    public val areAllGranted: Boolean
        get() = results.values.all { result -> result.isGranted }

    public val isAnyGranted: Boolean
        get() = results.values.any { result -> result.isGranted }

    public val deniedPermissions: List<PandaPermissionType>
        get() = results.filterValues { result -> !result.isGranted }.keys.toList()
}

@Keep
public data class PermissionDialogContent(
    @DrawableRes public val iconResId: Int = 0,
    public val badgeText: String = "",
    @StringRes public val badgeResId: Int = 0,
    public val title: String = "",
    @StringRes public val titleResId: Int = 0,
    public val description: String = "",
    @StringRes public val descriptionResId: Int = 0,
    public val stepsHeaderText: String = "",
    @StringRes public val stepsHeaderResId: Int = 0,
    public val stepItems: List<String> = emptyList(),
    public val confirmButtonText: String = "",
    @StringRes public val confirmButtonResId: Int = 0,
    public val cancelButtonText: String = "",
    @StringRes public val cancelButtonResId: Int = 0,
    public val isCancelable: Boolean = true,
    @LayoutRes public val customLayoutResId: Int = 0,
    public val xmlBinder: PandaPermissionXmlBinder? = null,
    public val styleOverride: PandaPermissionStyle? = null,
)

@Keep
public sealed interface PermissionEvent {
    @Keep
    public data class DisclosureShown(
        public val permission: PandaPermissionType,
        public val step: PermissionDialogStep,
    ) : PermissionEvent

    @Keep
    public data class DisclosureAccepted(
        public val permission: PandaPermissionType,
        public val step: PermissionDialogStep,
    ) : PermissionEvent

    @Keep
    public data class DisclosureCancelled(
        public val permission: PandaPermissionType,
        public val step: PermissionDialogStep,
        public val source: PermissionDismissSource,
    ) : PermissionEvent

    @Keep
    public data class SettingsOpened(
        public val permission: PandaPermissionType,
    ) : PermissionEvent

    @Keep
    public data class AutoReturnedFromSettings(
        public val permission: PandaPermissionType,
        public val elapsedMillis: Long,
    ) : PermissionEvent

    @Keep
    public data class ResultResolved(
        public val result: PermissionResult,
    ) : PermissionEvent

    @Keep
    public data class Error(
        public val error: PandaKitError,
    ) : PermissionEvent
}

public fun interface PandaPermissionListener {
    public fun onEvent(event: PermissionEvent)
}
