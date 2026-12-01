package com.panda.kit.rate.testing

import android.app.Activity
import android.content.Context
import android.content.res.Configuration
import com.panda.kit.rate.PandaRateConfig
import com.panda.kit.rate.RateDialogContent
import com.panda.kit.rate.RateSkipReason
import com.panda.kit.rate.RateStatusSnapshot
import java.util.Locale
import kotlin.coroutines.cancellation.CancellationException

internal data class ResolvedDialogPresentation(
    val content: RateDialogContent,
    val resolvedLocale: Locale?,
)

internal object FakeRateEvaluator {
    internal const val DEFAULT_SUBMITTED_STARS: Int = 0
    internal const val DEFAULT_DISMISS_COUNT: Int = 0
    internal const val UNSET_TIMESTAMP_MILLIS: Long = 0L
    private const val ZERO_COOLDOWN_MILLIS: Long = 0L
    private const val NO_RESOURCE_ID: Int = 0

    internal fun evaluateSkipReason(
        statusSnapshot: RateStatusSnapshot,
        configuredConfig: PandaRateConfig?,
        nowMillis: Long,
        isDialogShowing: Boolean,
    ): RateSkipReason? {
        if (!statusSnapshot.isEnabled) {
            return RateSkipReason.DISABLED
        }
        if (statusSnapshot.hasRated) {
            return RateSkipReason.ALREADY_RATED
        }
        if (isDialogShowing) {
            return RateSkipReason.DIALOG_ALREADY_SHOWING
        }

        val effectiveConfig = configuredConfig ?: PandaRateConfig()
        val effectiveMaxDismissCount = effectiveConfig.maxDismissCount
            .coerceAtLeast(PandaRateConfig.UNLIMITED_DISMISS_COUNT)
        if (
            effectiveMaxDismissCount > PandaRateConfig.UNLIMITED_DISMISS_COUNT &&
            statusSnapshot.dismissCount >= effectiveMaxDismissCount
        ) {
            return RateSkipReason.MAX_DISMISS_COUNT_REACHED
        }

        val effectiveCooldownMillis = effectiveConfig.cooldownMillis
            .coerceAtLeast(ZERO_COOLDOWN_MILLIS)
        if (
            statusSnapshot.lastShownAtMillis > UNSET_TIMESTAMP_MILLIS &&
            effectiveCooldownMillis > ZERO_COOLDOWN_MILLIS
        ) {
            val elapsedSinceLastShown = nowMillis - statusSnapshot.lastShownAtMillis
            if (elapsedSinceLastShown in ZERO_COOLDOWN_MILLIS until effectiveCooldownMillis) {
                return RateSkipReason.COOLDOWN_ACTIVE
            }
        }

        return null
    }

    internal fun resolvePresentation(
        context: Context,
        configuredConfig: PandaRateConfig?,
        contentOverride: RateDialogContent?,
    ): ResolvedDialogPresentation {
        val (localizedContext, targetLocale) = resolveLocalizedContext(
            context = context,
            configuredConfig = configuredConfig,
        )
        val defaultContent = configuredConfig?.defaultContent ?: RateDialogContent()
        val baseContent = contentOverride ?: defaultContent

        val resolvedTitle = contentOverride?.title.nonBlankOrNull()
            ?: resolveStringResSafely(
                context = localizedContext,
                stringResId = contentOverride?.titleResId ?: NO_RESOURCE_ID,
            ).nonBlankOrNull()
            ?: defaultContent.title.nonBlankOrNull()
            ?: resolveStringResSafely(
                context = localizedContext,
                stringResId = defaultContent.titleResId,
            ).nonBlankOrNull()
            ?: ""

        val resolvedDescription = contentOverride?.description.nonBlankOrNull()
            ?: resolveStringResSafely(
                context = localizedContext,
                stringResId = contentOverride?.descriptionResId ?: NO_RESOURCE_ID,
            ).nonBlankOrNull()
            ?: defaultContent.description.nonBlankOrNull()
            ?: resolveStringResSafely(
                context = localizedContext,
                stringResId = defaultContent.descriptionResId,
            ).nonBlankOrNull()
            ?: ""

        val resolvedRateButtonText = contentOverride?.rateButtonText.nonBlankOrNull()
            ?: resolveStringResSafely(
                context = localizedContext,
                stringResId = contentOverride?.rateButtonResId ?: NO_RESOURCE_ID,
            ).nonBlankOrNull()
            ?: defaultContent.rateButtonText.nonBlankOrNull()
            ?: resolveStringResSafely(
                context = localizedContext,
                stringResId = defaultContent.rateButtonResId,
            ).nonBlankOrNull()
            ?: ""

        val resolvedCancelButtonText = contentOverride?.cancelButtonText.nonBlankOrNull()
            ?: resolveStringResSafely(
                context = localizedContext,
                stringResId = contentOverride?.cancelButtonResId ?: NO_RESOURCE_ID,
            ).nonBlankOrNull()
            ?: defaultContent.cancelButtonText.nonBlankOrNull()
            ?: resolveStringResSafely(
                context = localizedContext,
                stringResId = defaultContent.cancelButtonResId,
            ).nonBlankOrNull()
            ?: ""

        val resolvedInitialStars = baseContent.initialSelectedStars.coerceIn(
            RateDialogContent.UNSELECTED_STARS,
            RateDialogContent.MAX_STARS,
        )

        return ResolvedDialogPresentation(
            content = baseContent.copy(
                title = resolvedTitle,
                description = resolvedDescription,
                rateButtonText = resolvedRateButtonText,
                cancelButtonText = resolvedCancelButtonText,
                initialSelectedStars = resolvedInitialStars,
            ),
            resolvedLocale = targetLocale,
        )
    }

    internal fun isActivityUsable(activity: Activity): Boolean = try {
        !activity.isFinishing && !activity.isDestroyed
    } catch (throwable: Throwable) {
        if (throwable is CancellationException) throw throwable
        true
    }

    internal fun createInitialSnapshot(
        isEnabled: Boolean = true,
    ): RateStatusSnapshot = RateStatusSnapshot(
        isEnabled = isEnabled,
        hasRated = false,
        lastSubmittedStars = DEFAULT_SUBMITTED_STARS,
        dismissCount = DEFAULT_DISMISS_COUNT,
        lastShownAtMillis = UNSET_TIMESTAMP_MILLIS,
    )

    internal inline fun invokeSafely(action: () -> Unit) {
        try {
            action()
        } catch (throwable: Throwable) {
            if (throwable is CancellationException) throw throwable
        }
    }

    internal inline fun invokeBooleanSafely(action: () -> Boolean): Boolean = try {
        action()
    } catch (throwable: Throwable) {
        if (throwable is CancellationException) throw throwable
        false
    }

    private fun resolveLocalizedContext(
        context: Context,
        configuredConfig: PandaRateConfig?,
    ): Pair<Context, Locale?> {
        val localeProvider = configuredConfig?.localeProvider ?: return context to null
        val targetLocale = try {
            localeProvider.invoke(context)
        } catch (throwable: Throwable) {
            if (throwable is CancellationException) throw throwable
            null
        } ?: return context to null

        val localizedContext = try {
            val baseResources = context.resources
            val baseConfiguration = baseResources?.configuration
            if (baseConfiguration != null) {
                val localizedConfiguration = Configuration(baseConfiguration)
                localizedConfiguration.setLocale(targetLocale)
                context.createConfigurationContext(localizedConfiguration) ?: context
            } else {
                context
            }
        } catch (throwable: Throwable) {
            if (throwable is CancellationException) throw throwable
            context
        }
        return localizedContext to targetLocale
    }

    private fun resolveStringResSafely(
        context: Context,
        stringResId: Int,
    ): String {
        if (stringResId == NO_RESOURCE_ID) return ""
        return try {
            context.resources?.getString(stringResId)?.trim().orEmpty()
        } catch (throwable: Throwable) {
            if (throwable is CancellationException) throw throwable
            ""
        }
    }

    private fun String?.nonBlankOrNull(): String? = this?.takeIf { candidate -> candidate.isNotBlank() }
}
