package com.panda.kit.feedback

import androidx.annotation.DrawableRes
import androidx.annotation.Keep
import androidx.annotation.LayoutRes
import androidx.annotation.StringRes
import com.panda.kit.core.PandaKitError
import com.panda.kit.core.PandaKitResult

@Keep
public enum class BuiltInFeedbackReason(
    public val reasonId: String,
) {
    SLOW_OR_LAG("slow_or_lag"),
    TOO_MANY_ADS("too_many_ads"),
    MISSING_FEATURE("missing_feature"),
    BUG_OR_CRASH("bug_or_crash"),
    HARD_TO_USE("hard_to_use"),
}

@Keep
public data class FeedbackReasonOption(
    public val id: String,
    public val label: String = "",
    @StringRes public val labelResId: Int = 0,
)

@Keep
public data class FeedbackDeviceMetadata(
    public val appPackageName: String,
    public val appVersionName: String,
    public val appVersionCode: Long,
    public val deviceManufacturer: String,
    public val deviceModel: String,
    public val androidRelease: String,
    public val sdkInt: Int,
    public val totalRamMb: Long,
    public val availableRamMb: Long,
    public val freeStorageMb: Long,
    public val localeTag: String,
) {
    public val summaryLine: String
        get() = "$deviceManufacturer $deviceModel • Android $androidRelease (API $sdkInt) • RAM ${availableRamMb}/${totalRamMb}MB • v$appVersionName ($appVersionCode)"
}

@Keep
public data class FeedbackSubmission(
    public val submissionId: String,
    public val createdAtMillis: Long,
    public val ratingStars: Int?,
    public val selectedReasonIds: List<String>,
    public val selectedReasonLabels: List<String>,
    public val message: String,
    public val deviceMetadata: FeedbackDeviceMetadata?,
    public val customMetadata: Map<String, String> = emptyMap(),
)

@Keep
public sealed interface FeedbackDestination {
    @Keep
    public data class Telegram(
        public val botToken: String,
        public val chatId: String,
    ) : FeedbackDestination

    @Keep
    public data class Slack(
        public val webhookUrl: String,
    ) : FeedbackDestination

    @Keep
    public data class Discord(
        public val webhookUrl: String,
    ) : FeedbackDestination

    @Keep
    public data class Firestore(
        public val projectId: String,
        public val collectionName: String = DEFAULT_COLLECTION,
        public val apiKey: String = "",
    ) : FeedbackDestination {
        @Keep
        public companion object {
            public const val DEFAULT_COLLECTION: String = "panda_feedback"
        }
    }

    @Keep
    public data class RestWebhook(
        public val endpointUrl: String,
        public val headers: Map<String, String> = emptyMap(),
    ) : FeedbackDestination
}

@Keep
public fun interface FeedbackTransport {
    public suspend fun send(submission: FeedbackSubmission): PandaKitResult<Unit>
}

@Keep
public enum class FeedbackThemeMode {
    SYSTEM,
    LIGHT,
    DARK,
}

@Keep
public enum class FeedbackDismissSource {
    CANCEL_BUTTON,
    BACK_PRESS,
    TOUCH_OUTSIDE,
}

@Keep
public data class FeedbackDialogContent(
    @DrawableRes public val iconResId: Int = 0,
    public val badgeText: String = "",
    @StringRes public val badgeResId: Int = 0,
    public val title: String = "",
    @StringRes public val titleResId: Int = 0,
    public val description: String = "",
    @StringRes public val descriptionResId: Int = 0,
    public val reasonSectionLabel: String = "",
    @StringRes public val reasonSectionLabelResId: Int = 0,
    public val messageHint: String = "",
    @StringRes public val messageHintResId: Int = 0,
    public val deviceInfoLabel: String = "",
    @StringRes public val deviceInfoLabelResId: Int = 0,
    public val submitButtonText: String = "",
    @StringRes public val submitButtonResId: Int = 0,
    public val cancelButtonText: String = "",
    @StringRes public val cancelButtonResId: Int = 0,
    public val isCancelable: Boolean = true,
    @LayoutRes public val customLayoutResId: Int = 0,
    public val xmlBinder: PandaFeedbackXmlBinder? = null,
    public val styleOverride: PandaFeedbackStyle? = null,
)

@Keep
public sealed interface FeedbackEvent {
    @Keep
    public data class Shown(
        public val ratingStars: Int?,
        public val reasonCount: Int,
    ) : FeedbackEvent

    @Keep
    public data class ReasonToggled(
        public val reasonId: String,
        public val isSelected: Boolean,
    ) : FeedbackEvent

    @Keep
    public data class Submitted(
        public val submission: FeedbackSubmission,
    ) : FeedbackEvent

    @Keep
    public data class Dispatched(
        public val submissionId: String,
        public val destinationCount: Int,
        public val isSuccess: Boolean,
    ) : FeedbackEvent

    @Keep
    public data class Cancelled(
        public val ratingStars: Int?,
        public val source: FeedbackDismissSource,
    ) : FeedbackEvent

    @Keep
    public data class Error(
        public val error: PandaKitError,
    ) : FeedbackEvent
}

public fun interface PandaFeedbackListener {
    public fun onEvent(event: FeedbackEvent)
}
