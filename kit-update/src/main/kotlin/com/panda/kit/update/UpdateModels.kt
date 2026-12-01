package com.panda.kit.update

import androidx.annotation.DrawableRes
import androidx.annotation.Keep
import androidx.annotation.LayoutRes
import androidx.annotation.StringRes
import com.panda.kit.core.PandaKitError

@Keep
public enum class UpdatePriorityMode {
    FLEXIBLE,
    FORCE,
}

@Keep
public enum class UpdatePolicyMode {
    OFF,
    AUTO,
    OPTION,
    FLEXIBLE,
    FORCE,
}

@Keep
public enum class UpdateDeliveryMode {
    CUSTOM_DIALOG_THEN_STORE,
    PLAY_IN_APP_THEN_CUSTOM_DIALOG,
    PLAY_STORE_DIRECT,
    CALLBACK_ONLY,
}

@Keep
public enum class UpdateThemeMode {
    SYSTEM,
    LIGHT,
    DARK,
}

@Keep
public enum class UpdateDismissSource {
    LATER_BUTTON,
    BACK_PRESS,
    TOUCH_OUTSIDE,
}

@Keep
public enum class UpdateStoreFlowType {
    PLAY_IN_APP_IMMEDIATE,
    PLAY_IN_APP_FLEXIBLE,
    PLAY_STORE_LISTING,
}

@Keep
public enum class UpdateSkipReason {
    DISABLED,
    UP_TO_DATE,
    VERSION_SKIPPED,
    LAUNCH_INTERVAL_NOT_REACHED,
    MAX_DISMISS_COUNT_REACHED,
    COOLDOWN_ACTIVE,
    ACTIVITY_NOT_READY,
    DIALOG_ALREADY_SHOWING,
}

@Keep
public data class LocalizedUpdateText(
    public val title: String = "",
    public val description: String = "",
    public val whatsNewItems: List<String> = emptyList(),
    public val updateButtonText: String = "",
    public val laterButtonText: String = "",
)

@Keep
public data class UpdatePolicy(
    public val isEnabled: Boolean = true,
    public val minSupportedVersionCode: Long = 0L,
    public val latestVersionCode: Long = 0L,
    public val latestVersionName: String = "",
    public val mode: UpdatePolicyMode = UpdatePolicyMode.AUTO,
    public val appLaunchIntervalOverride: Int? = null,
    public val deliveryMode: UpdateDeliveryMode? = null,
    public val cooldownMillisOverride: Long? = null,
    public val maxDismissCountOverride: Int? = null,
    public val title: String = "",
    public val description: String = "",
    public val whatsNewItems: List<String> = emptyList(),
    public val updateButtonText: String = "",
    public val laterButtonText: String = "",
    public val localizedTexts: Map<String, LocalizedUpdateText> = emptyMap(),
    public val customStoreUrl: String = "",
    public val customPackageName: String = "",
) {
    public companion object {
        public const val DEFAULT_APP_LAUNCH_INTERVAL: Int = 1

        public fun disabled(): UpdatePolicy = UpdatePolicy(
            isEnabled = false,
            mode = UpdatePolicyMode.OFF,
        )

        public fun forceUpdate(
            targetVersionCode: Long,
            latestVersionName: String = "",
            title: String = "",
            description: String = "",
            whatsNewItems: List<String> = emptyList(),
            updateButtonText: String = "",
            localizedTexts: Map<String, LocalizedUpdateText> = emptyMap(),
        ): UpdatePolicy {
            val sanitizedTarget = targetVersionCode.coerceAtLeast(0L)
            return UpdatePolicy(
                isEnabled = true,
                minSupportedVersionCode = sanitizedTarget,
                latestVersionCode = sanitizedTarget,
                latestVersionName = latestVersionName,
                mode = UpdatePolicyMode.FORCE,
                title = title,
                description = description,
                whatsNewItems = whatsNewItems,
                updateButtonText = updateButtonText,
                localizedTexts = localizedTexts,
            )
        }

        public fun optionUpdate(
            latestVersionCode: Long,
            appLaunchInterval: Int = DEFAULT_APP_LAUNCH_INTERVAL,
            maxDismissCount: Int = PandaUpdateConfig.UNLIMITED_DISMISS_COUNT,
            latestVersionName: String = "",
            title: String = "",
            description: String = "",
            whatsNewItems: List<String> = emptyList(),
            updateButtonText: String = "",
            laterButtonText: String = "",
            localizedTexts: Map<String, LocalizedUpdateText> = emptyMap(),
        ): UpdatePolicy = UpdatePolicy(
            isEnabled = true,
            minSupportedVersionCode = 0L,
            latestVersionCode = latestVersionCode.coerceAtLeast(0L),
            latestVersionName = latestVersionName,
            mode = UpdatePolicyMode.OPTION,
            appLaunchIntervalOverride = appLaunchInterval.coerceAtLeast(DEFAULT_APP_LAUNCH_INTERVAL),
            maxDismissCountOverride = maxDismissCount.coerceAtLeast(PandaUpdateConfig.UNLIMITED_DISMISS_COUNT),
            title = title,
            description = description,
            whatsNewItems = whatsNewItems,
            updateButtonText = updateButtonText,
            laterButtonText = laterButtonText,
            localizedTexts = localizedTexts,
        )
    }
}

@Keep
public sealed interface UpdateRequirement {
    @Keep
    public data object None : UpdateRequirement

    @Keep
    public data class Required(
        public val priorityMode: UpdatePriorityMode,
        public val targetVersionCode: Long,
        public val targetVersionName: String,
    ) : UpdateRequirement
}

@Keep
public data class UpdateEvaluation(
    public val installedVersionCode: Long,
    public val requirement: UpdateRequirement,
    public val skipReason: UpdateSkipReason? = null,
) {
    public val shouldPrompt: Boolean
        get() = requirement is UpdateRequirement.Required && skipReason == null
}

@Keep
public data class UpdateDialogContent(
    @DrawableRes public val logoResId: Int = 0,
    public val badgeText: String = "",
    @StringRes public val badgeResId: Int = 0,
    @StringRes public val forceBadgeResId: Int = 0,
    public val title: String = "",
    @StringRes public val titleResId: Int = 0,
    @StringRes public val forceTitleResId: Int = 0,
    public val description: String = "",
    @StringRes public val descriptionResId: Int = 0,
    @StringRes public val forceDescriptionResId: Int = 0,
    public val versionNameLabel: String = "",
    public val whatsNewHeaderText: String = "",
    @StringRes public val whatsNewHeaderResId: Int = 0,
    public val whatsNewItems: List<String> = emptyList(),
    public val updateButtonText: String = "",
    @StringRes public val updateButtonResId: Int = 0,
    public val laterButtonText: String = "",
    @StringRes public val laterButtonResId: Int = 0,
    public val isCancelableOnTouchOutside: Boolean = true,
    @LayoutRes public val customLayoutResId: Int = 0,
    public val xmlBinder: PandaUpdateXmlBinder? = null,
    public val styleOverride: PandaUpdateStyle? = null,
)

@Keep
public sealed interface UpdateEvent {
    @Keep
    public data class RemoteConfigApplied(
        public val policy: UpdatePolicy,
    ) : UpdateEvent

    @Keep
    public data class Shown(
        public val priorityMode: UpdatePriorityMode,
        public val targetVersionCode: Long,
    ) : UpdateEvent

    @Keep
    public data class UpdateClicked(
        public val priorityMode: UpdatePriorityMode,
        public val isRoutedToStore: Boolean,
    ) : UpdateEvent

    @Keep
    public data class Cancelled(
        public val dismissCount: Int,
        public val dismissSource: UpdateDismissSource = UpdateDismissSource.LATER_BUTTON,
    ) : UpdateEvent

    @Keep
    public data class Skipped(
        public val reason: UpdateSkipReason,
    ) : UpdateEvent

    @Keep
    public data object FlexibleUpdateDownloaded : UpdateEvent

    @Keep
    public data class StoreFlowFinished(
        public val flowType: UpdateStoreFlowType,
        public val isSuccess: Boolean,
    ) : UpdateEvent

    @Keep
    public data class Error(
        public val error: PandaKitError,
    ) : UpdateEvent
}

public fun interface PandaUpdateListener {
    public fun onEvent(event: UpdateEvent)
}

@Keep
public data class UpdateStatusSnapshot(
    public val isEnabled: Boolean,
    public val installedVersionCode: Long,
    public val activePolicy: UpdatePolicy,
    public val appLaunchCount: Int = 0,
    public val dismissCount: Int,
    public val skippedVersionCode: Long,
    public val lastShownAtMillis: Long,
    public val isFlexibleUpdateDownloaded: Boolean = false,
)
