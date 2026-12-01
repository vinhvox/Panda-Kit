package com.panda.kit.reminder

import androidx.annotation.ColorInt
import androidx.annotation.DrawableRes
import androidx.annotation.Keep
import androidx.annotation.LayoutRes

@Keep
public data class PandaReminderConfig(
    public val targetActivityClass: Class<*>? = null,
    public val channelId: String = DEFAULT_CHANNEL_ID,
    public val channelName: String = DEFAULT_CHANNEL_NAME,
    public val channelDescription: String = DEFAULT_CHANNEL_DESCRIPTION,
    @DrawableRes public val smallIconResId: Int = 0,
    @DrawableRes public val defaultBackgroundResId: Int = 0,
    @DrawableRes public val defaultPlaceholderImageResId: Int = 0,
    public val shouldCoalesceNotifications: Boolean = false,
    @LayoutRes public val customFullscreenLayoutResId: Int = 0,
    public val xmlBinder: PandaReminderXmlBinder? = null,
    public val style: PandaReminderStyle = PandaReminderStyle(),
    public val callbacks: PandaReminderCallbacks = PandaReminderCallbacks(),
    public val intentFactory: PandaReminderIntentFactory? = null,
    public val isAnalyticsEnabled: Boolean = true,
    public val analyticsEventPrefix: String = DEFAULT_ANALYTICS_PREFIX,
    public val listener: PandaReminderListener? = null,
) {
    public class Builder {
        public var targetActivityClass: Class<*>? = null
        public var channelId: String = DEFAULT_CHANNEL_ID
        public var channelName: String = DEFAULT_CHANNEL_NAME
        public var channelDescription: String = DEFAULT_CHANNEL_DESCRIPTION

        @DrawableRes
        public var smallIconResId: Int = 0

        @DrawableRes
        public var defaultBackgroundResId: Int = 0

        @DrawableRes
        public var defaultPlaceholderImageResId: Int = 0

        public var shouldCoalesceNotifications: Boolean = false

        @LayoutRes
        public var customFullscreenLayoutResId: Int = 0

        public var xmlBinder: PandaReminderXmlBinder? = null
        public var style: PandaReminderStyle = PandaReminderStyle()
        public var callbacks: PandaReminderCallbacks = PandaReminderCallbacks()
        public var intentFactory: PandaReminderIntentFactory? = null
        public var isAnalyticsEnabled: Boolean = true
        public var analyticsEventPrefix: String = DEFAULT_ANALYTICS_PREFIX
        public var listener: PandaReminderListener? = null

        public fun brandColor(@ColorInt accentColor: Int): Unit {
            style = PandaReminderStyle.brand(accentColor)
        }

        public fun onEvent(block: (ReminderEvent) -> Unit) {
            listener = PandaReminderListener(block)
        }

        public fun build(): PandaReminderConfig = PandaReminderConfig(
            targetActivityClass = targetActivityClass,
            channelId = channelId.ifBlank { DEFAULT_CHANNEL_ID },
            channelName = channelName.ifBlank { DEFAULT_CHANNEL_NAME },
            channelDescription = channelDescription,
            smallIconResId = smallIconResId,
            defaultBackgroundResId = defaultBackgroundResId,
            defaultPlaceholderImageResId = defaultPlaceholderImageResId,
            shouldCoalesceNotifications = shouldCoalesceNotifications,
            customFullscreenLayoutResId = customFullscreenLayoutResId,
            xmlBinder = xmlBinder,
            style = style,
            callbacks = callbacks,
            intentFactory = intentFactory,
            isAnalyticsEnabled = isAnalyticsEnabled,
            analyticsEventPrefix = analyticsEventPrefix.ifBlank { DEFAULT_ANALYTICS_PREFIX },
            listener = listener,
        )
    }

    @Keep
    public companion object {
        public const val DEFAULT_CHANNEL_ID: String = "panda_reminder_channel"
        public const val DEFAULT_CHANNEL_NAME: String = "Reminders"
        public const val DEFAULT_CHANNEL_DESCRIPTION: String = "Scheduled reminders and lockscreen alerts"
        public const val DEFAULT_ANALYTICS_PREFIX: String = "panda_reminder"
        public const val DEFAULT_REMOTE_CONFIG_KEY: String = "panda_reminder_config"
    }
}

public inline fun pandaReminderConfig(
    block: PandaReminderConfig.Builder.() -> Unit,
): PandaReminderConfig = PandaReminderConfig.Builder().apply(block).build()
