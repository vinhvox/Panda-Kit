package com.panda.kit.update

import android.content.Context
import androidx.annotation.ColorInt
import androidx.annotation.Keep
import androidx.annotation.LayoutRes
import java.util.Locale

@Keep
public data class PandaUpdateConfig(
    public val defaultPolicy: UpdatePolicy = UpdatePolicy(),
    public val deliveryMode: UpdateDeliveryMode = UpdateDeliveryMode.CUSTOM_DIALOG_THEN_STORE,
    public val themeMode: UpdateThemeMode = UpdateThemeMode.SYSTEM,
    public val appLaunchInterval: Int = DEFAULT_APP_LAUNCH_INTERVAL,
    public val cooldownMillis: Long = DEFAULT_COOLDOWN_MILLIS,
    public val maxDismissCount: Int = DEFAULT_MAX_DISMISS_COUNT,
    public val shouldAutoCompleteFlexibleUpdate: Boolean = false,
    public val shouldIgnoreRemoteTextOverrides: Boolean = false,
    public val localeProvider: ((Context) -> Locale?)? = null,
    public val customPackageNameForStore: String = "",
    public val customStoreUrl: String = "",
    public val defaultContent: UpdateDialogContent = UpdateDialogContent(),
    @LayoutRes public val customDialogLayoutResId: Int = 0,
    public val xmlBinder: PandaUpdateXmlBinder? = null,
    public val style: PandaUpdateStyle = PandaUpdateStyle(),
    public val callbacks: PandaUpdateCallbacks = PandaUpdateCallbacks(),
    public val isAnalyticsEnabled: Boolean = true,
    public val analyticsEventPrefix: String = DEFAULT_ANALYTICS_PREFIX,
    public val onBeforeExternalFlow: (() -> Unit)? = null,
    public val listener: PandaUpdateListener? = null,
    public val shouldVerifyStoreAvailability: Boolean = true,
    public val debugStoreVersionCode: Long? = null,
) {
    public class Builder {
        public var defaultPolicy: UpdatePolicy = UpdatePolicy()
        public var deliveryMode: UpdateDeliveryMode = UpdateDeliveryMode.CUSTOM_DIALOG_THEN_STORE
        public var themeMode: UpdateThemeMode = UpdateThemeMode.SYSTEM
        public var appLaunchInterval: Int = DEFAULT_APP_LAUNCH_INTERVAL
        public var cooldownMillis: Long = DEFAULT_COOLDOWN_MILLIS
        public var maxDismissCount: Int = DEFAULT_MAX_DISMISS_COUNT
        public var shouldAutoCompleteFlexibleUpdate: Boolean = false
        public var shouldIgnoreRemoteTextOverrides: Boolean = false
        public var localeProvider: ((Context) -> Locale?)? = null
        public var customPackageNameForStore: String = ""
        public var customStoreUrl: String = ""
        public var defaultContent: UpdateDialogContent = UpdateDialogContent()

        @LayoutRes
        public var customDialogLayoutResId: Int = 0

        public var xmlBinder: PandaUpdateXmlBinder? = null
        public var style: PandaUpdateStyle = PandaUpdateStyle()
        public var callbacks: PandaUpdateCallbacks = PandaUpdateCallbacks()
        public var isAnalyticsEnabled: Boolean = true
        public var analyticsEventPrefix: String = DEFAULT_ANALYTICS_PREFIX
        public var onBeforeExternalFlow: (() -> Unit)? = null
        public var listener: PandaUpdateListener? = null
        public var shouldVerifyStoreAvailability: Boolean = true

        /**
         * Pretends Google Play offers this versionCode, so the whole `checkAndShow` flow can be tried on
         * a build Play knows nothing about. Ignored unless the host app is debuggable.
         */
        public var debugStoreVersionCode: Long? = null

        public fun languageTag(provider: () -> String?): Unit {
            localeProvider = {
                val rawTag = provider()?.trim().orEmpty()
                if (rawTag.isBlank()) null else Locale.forLanguageTag(rawTag)
            }
        }

        public fun languageTagWithContext(provider: (Context) -> String?): Unit {
            localeProvider = { context ->
                val rawTag = provider(context)?.trim().orEmpty()
                if (rawTag.isBlank()) null else Locale.forLanguageTag(rawTag)
            }
        }

        public fun brandColor(@ColorInt accentColor: Int): Unit {
            style = PandaUpdateStyle.brand(accentColor)
        }

        public fun onEvent(block: (UpdateEvent) -> Unit) {
            listener = PandaUpdateListener(block)
        }

        public fun build(): PandaUpdateConfig = PandaUpdateConfig(
            defaultPolicy = defaultPolicy,
            deliveryMode = deliveryMode,
            themeMode = themeMode,
            appLaunchInterval = appLaunchInterval.coerceAtLeast(DEFAULT_APP_LAUNCH_INTERVAL),
            cooldownMillis = cooldownMillis.coerceAtLeast(0L),
            maxDismissCount = maxDismissCount.coerceAtLeast(UNLIMITED_DISMISS_COUNT),
            shouldAutoCompleteFlexibleUpdate = shouldAutoCompleteFlexibleUpdate,
            shouldIgnoreRemoteTextOverrides = shouldIgnoreRemoteTextOverrides,
            localeProvider = localeProvider,
            customPackageNameForStore = customPackageNameForStore.trim(),
            customStoreUrl = customStoreUrl.trim(),
            defaultContent = defaultContent,
            customDialogLayoutResId = customDialogLayoutResId,
            xmlBinder = xmlBinder,
            style = style,
            callbacks = callbacks,
            isAnalyticsEnabled = isAnalyticsEnabled,
            analyticsEventPrefix = analyticsEventPrefix.ifBlank { DEFAULT_ANALYTICS_PREFIX },
            onBeforeExternalFlow = onBeforeExternalFlow,
            listener = listener,
            shouldVerifyStoreAvailability = shouldVerifyStoreAvailability,
            debugStoreVersionCode = debugStoreVersionCode,
        )
    }

    @Keep
    public companion object {
        public const val DEFAULT_APP_LAUNCH_INTERVAL: Int = 1
        public const val DEFAULT_COOLDOWN_MILLIS: Long = 0L
        public const val UNLIMITED_DISMISS_COUNT: Int = 0
        public const val DEFAULT_MAX_DISMISS_COUNT: Int = UNLIMITED_DISMISS_COUNT
        public const val DEFAULT_ANALYTICS_PREFIX: String = "panda_update"
        public const val DEFAULT_REMOTE_CONFIG_KEY: String = "panda_update_policy"
    }
}

public inline fun pandaUpdateConfig(
    block: PandaUpdateConfig.Builder.() -> Unit,
): PandaUpdateConfig = PandaUpdateConfig.Builder().apply(block).build()
