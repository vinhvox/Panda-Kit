package com.panda.kit.permission

import android.content.Context
import androidx.annotation.ColorInt
import androidx.annotation.Keep
import java.util.Locale

@Keep
public data class PandaPermissionConfig(
    public val themeMode: PermissionThemeMode = PermissionThemeMode.SYSTEM,
    public val defaultDisclosurePolicy: DisclosurePolicy = DisclosurePolicy.AUTO,
    public val isAutoReturnFromSettingsEnabled: Boolean = true,
    public val autoReturnPollIntervalMillis: Long = DEFAULT_AUTO_RETURN_POLL_MS,
    public val autoReturnMaxDurationMillis: Long = DEFAULT_AUTO_RETURN_MAX_MS,
    public val localeProvider: ((Context) -> Locale?)? = null,
    public val style: PandaPermissionStyle = PandaPermissionStyle(),
    public val callbacks: PandaPermissionCallbacks = PandaPermissionCallbacks(),
    public val isAnalyticsEnabled: Boolean = true,
    public val analyticsEventPrefix: String = DEFAULT_ANALYTICS_PREFIX,
    public val onBeforeExternalFlow: (() -> Unit)? = null,
    public val listener: PandaPermissionListener? = null,
) {
    @Keep
    public class Builder {
        public var themeMode: PermissionThemeMode = PermissionThemeMode.SYSTEM
        public var defaultDisclosurePolicy: DisclosurePolicy = DisclosurePolicy.AUTO
        public var isAutoReturnFromSettingsEnabled: Boolean = true
        public var autoReturnPollIntervalMillis: Long = DEFAULT_AUTO_RETURN_POLL_MS
        public var autoReturnMaxDurationMillis: Long = DEFAULT_AUTO_RETURN_MAX_MS
        public var localeProvider: ((Context) -> Locale?)? = null
        public var style: PandaPermissionStyle = PandaPermissionStyle()
        public var callbacks: PandaPermissionCallbacks = PandaPermissionCallbacks()
        public var isAnalyticsEnabled: Boolean = true
        public var analyticsEventPrefix: String = DEFAULT_ANALYTICS_PREFIX
        public var onBeforeExternalFlow: (() -> Unit)? = null
        public var listener: PandaPermissionListener? = null

        public fun languageTag(provider: () -> String?) {
            localeProvider = {
                val rawTag = provider()?.trim().orEmpty()
                if (rawTag.isBlank()) null else Locale.forLanguageTag(rawTag)
            }
        }

        public fun languageTagWithContext(provider: (Context) -> String?) {
            localeProvider = { context ->
                val rawTag = provider(context)?.trim().orEmpty()
                if (rawTag.isBlank()) null else Locale.forLanguageTag(rawTag)
            }
        }

        public fun brandColor(@ColorInt accentColor: Int) {
            style = PandaPermissionStyle.brand(accentColor)
        }

        public fun onEvent(block: (PermissionEvent) -> Unit) {
            listener = PandaPermissionListener(block)
        }

        public fun build(): PandaPermissionConfig = PandaPermissionConfig(
            themeMode = themeMode,
            defaultDisclosurePolicy = defaultDisclosurePolicy,
            isAutoReturnFromSettingsEnabled = isAutoReturnFromSettingsEnabled,
            autoReturnPollIntervalMillis = autoReturnPollIntervalMillis.coerceAtLeast(MIN_POLL_INTERVAL_MS),
            autoReturnMaxDurationMillis = autoReturnMaxDurationMillis.coerceAtLeast(MIN_POLL_DURATION_MS),
            localeProvider = localeProvider,
            style = style,
            callbacks = callbacks,
            isAnalyticsEnabled = isAnalyticsEnabled,
            analyticsEventPrefix = analyticsEventPrefix.ifBlank { DEFAULT_ANALYTICS_PREFIX },
            onBeforeExternalFlow = onBeforeExternalFlow,
            listener = listener,
        )
    }

    @Keep
    public companion object {
        public const val DEFAULT_AUTO_RETURN_POLL_MS: Long = 350L
        public const val DEFAULT_AUTO_RETURN_MAX_MS: Long = 60_000L
        private const val MIN_POLL_INTERVAL_MS: Long = 100L
        private const val MIN_POLL_DURATION_MS: Long = 1_000L
        public const val DEFAULT_ANALYTICS_PREFIX: String = "panda_permission"
    }
}

public inline fun pandaPermissionConfig(
    block: PandaPermissionConfig.Builder.() -> Unit,
): PandaPermissionConfig = PandaPermissionConfig.Builder().apply(block).build()
