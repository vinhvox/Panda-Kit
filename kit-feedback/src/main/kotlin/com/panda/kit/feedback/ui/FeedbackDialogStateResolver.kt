package com.panda.kit.feedback.ui

import android.app.Activity
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import com.panda.kit.core.PandaKit
import com.panda.kit.core.PandaKitLog
import com.panda.kit.feedback.BuiltInFeedbackReason
import com.panda.kit.feedback.FeedbackDeviceMetadata
import com.panda.kit.feedback.FeedbackDialogContent
import com.panda.kit.feedback.FeedbackReasonChipUiModel
import com.panda.kit.feedback.FeedbackReasonOption
import com.panda.kit.feedback.FeedbackUiState
import com.panda.kit.feedback.PandaFeedbackConfig
import com.panda.kit.feedback.R
import java.util.Locale
import kotlin.coroutines.cancellation.CancellationException

internal object FeedbackDialogStateResolver {
    private const val NO_RES_ID: Int = 0
    private const val LOG_TAG: String = "PandaFeedbackDialog"

    internal fun resolveActiveLocale(
        activity: Activity,
        config: PandaFeedbackConfig,
    ): Locale {
        val providerLocale = try {
            config.localeProvider?.invoke(activity)
        } catch (throwable: Throwable) {
            if (throwable is CancellationException) throw throwable
            PandaKitLog.warn(
                tag = LOG_TAG,
                message = "Custom localeProvider threw an exception; falling back to Activity configuration locale.",
                throwable = throwable,
            )
            null
        }
        if (providerLocale != null) return providerLocale

        if (config.localeProvider == null) {
            val sharedLocale = PandaKit.resolveLocale(activity)
            if (sharedLocale != null) return sharedLocale
        }

        val configurationLocale = try {
            val configuration = activity.resources?.configuration
            if (configuration != null) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                    val localeList = configuration.locales
                    if (!localeList.isEmpty) localeList.get(0) else null
                } else {
                    @Suppress("DEPRECATION")
                    configuration.locale
                }
            } else {
                null
            }
        } catch (throwable: Throwable) {
            if (throwable is CancellationException) throw throwable
            null
        }
        return configurationLocale ?: Locale.getDefault()
    }

    internal fun resolveLocalizedContext(
        activity: Activity,
        activeLocale: Locale,
    ): Context = try {
        val baseConfiguration = activity.resources?.configuration
        if (baseConfiguration != null) {
            val localizedConfiguration = Configuration(baseConfiguration).apply { setLocale(activeLocale) }
            activity.createConfigurationContext(localizedConfiguration) ?: activity
        } else {
            activity
        }
    } catch (throwable: Throwable) {
        if (throwable is CancellationException) throw throwable
        activity
    }

    internal fun resolveInitialUiState(
        localizedContext: Context,
        config: PandaFeedbackConfig,
        contentOverride: FeedbackDialogContent?,
        ratingStars: Int?,
        deviceMetadata: FeedbackDeviceMetadata,
    ): FeedbackUiState {
        val defaultContent = config.defaultContent
        val iconResId = resolveResId(
            overrideResId = contentOverride?.iconResId,
            defaultResId = defaultContent.iconResId,
            fallbackResId = R.drawable.pandakit_ic_feedback_chat,
        )

        val defaultBadgeText = if (ratingStars != null && ratingStars > 0) {
            localizedContext.getString(R.string.pandakit_feedback_badge_rating, ratingStars)
        } else {
            localizedContext.getString(R.string.pandakit_feedback_badge_default)
        }
        val badgeText = resolveText(
            context = localizedContext,
            overrideText = contentOverride?.badgeText,
            overrideResId = contentOverride?.badgeResId,
            defaultText = defaultContent.badgeText,
            defaultResId = defaultContent.badgeResId,
            fallbackText = defaultBadgeText,
        )
        val title = resolveText(
            context = localizedContext,
            overrideText = contentOverride?.title,
            overrideResId = contentOverride?.titleResId,
            defaultText = defaultContent.title,
            defaultResId = defaultContent.titleResId,
            fallbackText = localizedContext.getString(R.string.pandakit_feedback_title),
        )
        val description = resolveText(
            context = localizedContext,
            overrideText = contentOverride?.description,
            overrideResId = contentOverride?.descriptionResId,
            defaultText = defaultContent.description,
            defaultResId = defaultContent.descriptionResId,
            fallbackText = localizedContext.getString(R.string.pandakit_feedback_description),
        )
        val reasonSectionLabel = resolveText(
            context = localizedContext,
            overrideText = contentOverride?.reasonSectionLabel,
            overrideResId = contentOverride?.reasonSectionLabelResId,
            defaultText = defaultContent.reasonSectionLabel,
            defaultResId = defaultContent.reasonSectionLabelResId,
            fallbackText = localizedContext.getString(R.string.pandakit_feedback_reason_section_label),
        )
        val messageHint = resolveText(
            context = localizedContext,
            overrideText = contentOverride?.messageHint,
            overrideResId = contentOverride?.messageHintResId,
            defaultText = defaultContent.messageHint,
            defaultResId = defaultContent.messageHintResId,
            fallbackText = localizedContext.getString(R.string.pandakit_feedback_message_hint),
        )
        val deviceInfoLabel = resolveText(
            context = localizedContext,
            overrideText = contentOverride?.deviceInfoLabel,
            overrideResId = contentOverride?.deviceInfoLabelResId,
            defaultText = defaultContent.deviceInfoLabel,
            defaultResId = defaultContent.deviceInfoLabelResId,
            fallbackText = localizedContext.getString(R.string.pandakit_feedback_device_info_label),
        )
        val submitButtonText = resolveText(
            context = localizedContext,
            overrideText = contentOverride?.submitButtonText,
            overrideResId = contentOverride?.submitButtonResId,
            defaultText = defaultContent.submitButtonText,
            defaultResId = defaultContent.submitButtonResId,
            fallbackText = localizedContext.getString(R.string.pandakit_feedback_submit_btn),
        )
        val cancelButtonText = resolveText(
            context = localizedContext,
            overrideText = contentOverride?.cancelButtonText,
            overrideResId = contentOverride?.cancelButtonResId,
            defaultText = defaultContent.cancelButtonText,
            defaultResId = defaultContent.cancelButtonResId,
            fallbackText = localizedContext.getString(R.string.pandakit_feedback_cancel_btn),
        )

        val reasons = resolveReasonChips(
            localizedContext = localizedContext,
            customOptions = config.reasonOptions,
        )
        val maxMessageLength = config.maxMessageLength
        val isCancelable = contentOverride?.isCancelable ?: defaultContent.isCancelable

        return FeedbackUiState(
            ratingStars = ratingStars,
            iconResId = iconResId,
            badgeText = badgeText,
            title = title,
            description = description,
            reasonSectionLabel = reasonSectionLabel,
            reasons = reasons,
            message = "",
            messageHint = messageHint,
            maxMessageLength = maxMessageLength,
            charCountLabel = "0/$maxMessageLength",
            showDeviceInfoToggle = config.showDeviceInfoToggle,
            includeDeviceInfo = config.includeDeviceInfoByDefault,
            deviceInfoLabel = deviceInfoLabel,
            deviceSummaryLine = deviceMetadata.summaryLine,
            submitButtonText = submitButtonText,
            cancelButtonText = cancelButtonText,
            iconContentDescription = localizedContext.getString(R.string.pandakit_feedback_icon_cd),
            isSubmitEnabled = false,
            isCancelable = isCancelable,
        )
    }

    internal fun updateWithToggledReason(
        currentState: FeedbackUiState,
        reasonId: String,
        allowMultipleReasons: Boolean,
    ): FeedbackUiState {
        val updatedReasons = currentState.reasons.map { chip ->
            if (allowMultipleReasons) {
                if (chip.id == reasonId) chip.copy(isSelected = !chip.isSelected) else chip
            } else {
                if (chip.id == reasonId) {
                    chip.copy(isSelected = !chip.isSelected)
                } else {
                    chip.copy(isSelected = false)
                }
            }
        }
        return currentState.copy(
            reasons = updatedReasons,
            isSubmitEnabled = computeIsSubmitEnabled(reasons = updatedReasons, message = currentState.message),
        )
    }

    internal fun updateWithMessage(
        currentState: FeedbackUiState,
        rawMessage: String,
    ): FeedbackUiState {
        val clampedMessage = if (rawMessage.length > currentState.maxMessageLength) {
            rawMessage.take(currentState.maxMessageLength)
        } else {
            rawMessage
        }
        return currentState.copy(
            message = clampedMessage,
            charCountLabel = "${clampedMessage.length}/${currentState.maxMessageLength}",
            isSubmitEnabled = computeIsSubmitEnabled(reasons = currentState.reasons, message = clampedMessage),
        )
    }

    internal fun updateWithDeviceInfo(
        currentState: FeedbackUiState,
        includeDeviceInfo: Boolean,
    ): FeedbackUiState = currentState.copy(includeDeviceInfo = includeDeviceInfo)

    internal fun resolveBuiltInReasonLabel(
        localizedContext: Context,
        reason: BuiltInFeedbackReason,
    ): String {
        val resId = when (reason) {
            BuiltInFeedbackReason.SLOW_OR_LAG -> R.string.pandakit_feedback_reason_slow_or_lag
            BuiltInFeedbackReason.TOO_MANY_ADS -> R.string.pandakit_feedback_reason_too_many_ads
            BuiltInFeedbackReason.MISSING_FEATURE -> R.string.pandakit_feedback_reason_missing_feature
            BuiltInFeedbackReason.BUG_OR_CRASH -> R.string.pandakit_feedback_reason_bug_or_crash
            BuiltInFeedbackReason.HARD_TO_USE -> R.string.pandakit_feedback_reason_hard_to_use
        }
        return localizedContext.getString(resId)
    }

    private fun resolveReasonChips(
        localizedContext: Context,
        customOptions: List<FeedbackReasonOption>?,
    ): List<FeedbackReasonChipUiModel> {
        if (!customOptions.isNullOrEmpty()) {
            return customOptions.map { option ->
                val resolvedLabel = when {
                    option.label.isNotBlank() -> option.label
                    option.labelResId != NO_RES_ID -> safeGetString(localizedContext, option.labelResId, option.id)
                    else -> option.id
                }
                FeedbackReasonChipUiModel(
                    id = option.id,
                    label = resolvedLabel,
                    isSelected = false,
                )
            }
        }
        return BuiltInFeedbackReason.entries.map { reason ->
            FeedbackReasonChipUiModel(
                id = reason.reasonId,
                label = resolveBuiltInReasonLabel(localizedContext, reason),
                isSelected = false,
            )
        }
    }

    private fun computeIsSubmitEnabled(
        reasons: List<FeedbackReasonChipUiModel>,
        message: String,
    ): Boolean = reasons.any { it.isSelected } || message.isNotBlank()

    private fun resolveResId(
        overrideResId: Int?,
        defaultResId: Int,
        fallbackResId: Int,
    ): Int = when {
        overrideResId != null && overrideResId != NO_RES_ID -> overrideResId
        defaultResId != NO_RES_ID -> defaultResId
        else -> fallbackResId
    }

    private fun resolveText(
        context: Context,
        overrideText: String?,
        overrideResId: Int?,
        defaultText: String,
        defaultResId: Int,
        fallbackText: String,
    ): String {
        if (!overrideText.isNullOrBlank()) return overrideText
        if (overrideResId != null && overrideResId != NO_RES_ID) {
            return safeGetString(context, overrideResId, fallbackText)
        }
        if (defaultText.isNotBlank()) return defaultText
        if (defaultResId != NO_RES_ID) {
            return safeGetString(context, defaultResId, fallbackText)
        }
        return fallbackText
    }

    private fun safeGetString(
        context: Context,
        resId: Int,
        fallback: String,
    ): String = try {
        context.getString(resId)
    } catch (_: Throwable) {
        fallback
    }
}
