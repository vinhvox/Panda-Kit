package com.panda.kit.feedback

import android.content.Context
import androidx.annotation.ColorInt
import androidx.annotation.Keep
import java.util.Locale

@Keep
public data class PandaFeedbackConfig(
    public val themeMode: FeedbackThemeMode = FeedbackThemeMode.SYSTEM,
    public val bindToPandaRate: Boolean = true,
    public val allowMultipleReasons: Boolean = true,
    public val includeDeviceInfoByDefault: Boolean = true,
    public val showDeviceInfoToggle: Boolean = true,
    public val maxMessageLength: Int = DEFAULT_MAX_MESSAGE_LENGTH,
    public val destinations: List<FeedbackDestination> = emptyList(),
    public val customTransport: FeedbackTransport? = null,
    public val reasonOptions: List<FeedbackReasonOption>? = null,
    public val customMetadataProvider: ((Context) -> Map<String, String>)? = null,
    public val localeProvider: ((Context) -> Locale?)? = null,
    public val defaultContent: FeedbackDialogContent = FeedbackDialogContent(),
    public val customDialogLayoutResId: Int = 0,
    public val xmlBinder: PandaFeedbackXmlBinder? = null,
    public val style: PandaFeedbackStyle = PandaFeedbackStyle(),
    public val callbacks: PandaFeedbackCallbacks = PandaFeedbackCallbacks(),
    public val isAnalyticsEnabled: Boolean = true,
    public val analyticsEventPrefix: String = DEFAULT_ANALYTICS_PREFIX,
    public val listener: PandaFeedbackListener? = null,
) {
    @Keep
    public class Builder {
        public var themeMode: FeedbackThemeMode = FeedbackThemeMode.SYSTEM
        public var bindToPandaRate: Boolean = true
        public var allowMultipleReasons: Boolean = true
        public var includeDeviceInfoByDefault: Boolean = true
        public var showDeviceInfoToggle: Boolean = true
        public var maxMessageLength: Int = DEFAULT_MAX_MESSAGE_LENGTH
        public val destinations: MutableList<FeedbackDestination> = mutableListOf()
        public var customTransport: FeedbackTransport? = null
        public var reasonOptions: List<FeedbackReasonOption>? = null
        public var customMetadataProvider: ((Context) -> Map<String, String>)? = null
        public var localeProvider: ((Context) -> Locale?)? = null
        public var defaultContent: FeedbackDialogContent = FeedbackDialogContent()
        public var customDialogLayoutResId: Int = 0
        public var xmlBinder: PandaFeedbackXmlBinder? = null
        public var style: PandaFeedbackStyle = PandaFeedbackStyle()
        public var callbacks: PandaFeedbackCallbacks = PandaFeedbackCallbacks()
        public var isAnalyticsEnabled: Boolean = true
        public var analyticsEventPrefix: String = DEFAULT_ANALYTICS_PREFIX
        public var listener: PandaFeedbackListener? = null

        public fun telegram(
            botToken: String,
            chatId: String,
        ) {
            destinations.add(FeedbackDestination.Telegram(botToken = botToken, chatId = chatId))
        }

        public fun slack(webhookUrl: String) {
            destinations.add(FeedbackDestination.Slack(webhookUrl = webhookUrl))
        }

        public fun discord(webhookUrl: String) {
            destinations.add(FeedbackDestination.Discord(webhookUrl = webhookUrl))
        }

        public fun firestore(
            projectId: String,
            collectionName: String = FeedbackDestination.Firestore.DEFAULT_COLLECTION,
            apiKey: String = "",
        ) {
            destinations.add(
                FeedbackDestination.Firestore(
                    projectId = projectId,
                    collectionName = collectionName,
                    apiKey = apiKey,
                ),
            )
        }

        public fun webhook(
            endpointUrl: String,
            headers: Map<String, String> = emptyMap(),
        ) {
            destinations.add(FeedbackDestination.RestWebhook(endpointUrl = endpointUrl, headers = headers))
        }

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
            style = PandaFeedbackStyle.brand(accentColor)
        }

        public fun onEvent(block: (FeedbackEvent) -> Unit) {
            listener = PandaFeedbackListener(block)
        }

        public fun build(): PandaFeedbackConfig = PandaFeedbackConfig(
            themeMode = themeMode,
            bindToPandaRate = bindToPandaRate,
            allowMultipleReasons = allowMultipleReasons,
            includeDeviceInfoByDefault = includeDeviceInfoByDefault,
            showDeviceInfoToggle = showDeviceInfoToggle,
            maxMessageLength = maxMessageLength.coerceIn(MIN_MESSAGE_LENGTH, MAX_ALLOWED_MESSAGE_LENGTH),
            destinations = destinations.toList(),
            customTransport = customTransport,
            reasonOptions = reasonOptions?.toList(),
            customMetadataProvider = customMetadataProvider,
            localeProvider = localeProvider,
            defaultContent = defaultContent,
            customDialogLayoutResId = customDialogLayoutResId,
            xmlBinder = xmlBinder,
            style = style,
            callbacks = callbacks,
            isAnalyticsEnabled = isAnalyticsEnabled,
            analyticsEventPrefix = analyticsEventPrefix.ifBlank { DEFAULT_ANALYTICS_PREFIX },
            listener = listener,
        )
    }

    @Keep
    public companion object {
        public const val DEFAULT_MAX_MESSAGE_LENGTH: Int = 500
        private const val MIN_MESSAGE_LENGTH: Int = 50
        private const val MAX_ALLOWED_MESSAGE_LENGTH: Int = 5_000
        public const val DEFAULT_ANALYTICS_PREFIX: String = "panda_feedback"
    }
}

public inline fun pandaFeedbackConfig(
    block: PandaFeedbackConfig.Builder.() -> Unit,
): PandaFeedbackConfig = PandaFeedbackConfig.Builder().apply(block).build()
