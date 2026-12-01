package com.panda.kit.rate.ui

import android.app.Activity
import android.content.Context
import android.content.res.Configuration
import android.graphics.drawable.Drawable
import android.os.Build
import androidx.annotation.DrawableRes
import com.panda.kit.core.PandaKit
import com.panda.kit.core.PandaKitLog
import com.panda.kit.rate.PandaRateConfig
import com.panda.kit.rate.R
import com.panda.kit.rate.RateDialogContent
import com.panda.kit.rate.RateUiState
import java.util.Locale
import kotlin.coroutines.cancellation.CancellationException

internal object RateDialogStateResolver {
    private const val NO_RES_ID: Int = 0
    private const val LOG_TAG: String = "PandaRateDialog"

    internal fun resolveActiveLocale(activity: Activity, config: PandaRateConfig): Locale {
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

    internal fun resolveLocalizedContext(activity: Activity, activeLocale: Locale): Context = try {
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

    @DrawableRes
    internal fun resolveEmotionDrawableResId(selectedStars: Int): Int = when (selectedStars) {
        1 -> R.drawable.pandakit_ic_rate_face_1
        2 -> R.drawable.pandakit_ic_rate_face_2
        3 -> R.drawable.pandakit_ic_rate_face_3
        4 -> R.drawable.pandakit_ic_rate_face_4
        5 -> R.drawable.pandakit_ic_rate_face_5
        else -> R.drawable.pandakit_ic_rate_face_0
    }

    internal fun resolveInitialUiState(
        activity: Activity,
        config: PandaRateConfig,
        contentOverride: RateDialogContent?,
        activeLocale: Locale = resolveActiveLocale(activity = activity, config = config),
        localizedContext: Context = resolveLocalizedContext(activity = activity, activeLocale = activeLocale),
    ): RateUiState {
        val defaultContent = config.defaultContent
        val rawSelectedStars = contentOverride?.initialSelectedStars ?: defaultContent.initialSelectedStars
        val selectedStars = rawSelectedStars.coerceIn(
            RateDialogContent.UNSELECTED_STARS,
            RateDialogContent.MAX_STARS,
        )
        val appName = resolveAppLabel(activity)
        val requestedLogoResId = contentOverride?.logoResId?.takeIf { resId -> resId != NO_RES_ID }
            ?: defaultContent.logoResId
        val (resolvedLogoDrawable, resolvedLogoResId) = resolveCustomLogoDrawable(
            activity = activity,
            requestedLogoResId = requestedLogoResId,
        )

        val minStarsForStore = config.minStarsForStoreReview.coerceIn(
            RateDialogContent.MIN_STARS,
            RateDialogContent.MAX_STARS,
        )
        val isRoutingToStore = selectedStars >= minStarsForStore

        val resolvedTitle = resolveEffectiveTitle(
            localizedContext = localizedContext,
            defaultContent = defaultContent,
            contentOverride = contentOverride,
            selectedStars = selectedStars,
            appName = appName,
        )
        val resolvedDescription = resolveEffectiveDescription(
            localizedContext = localizedContext,
            defaultContent = defaultContent,
            contentOverride = contentOverride,
        )
        val resolvedRateButtonText = resolveEffectiveRateButtonText(
            localizedContext = localizedContext,
            defaultContent = defaultContent,
            contentOverride = contentOverride,
            isRoutingToStore = isRoutingToStore,
        )
        val resolvedCancelButtonText = contentOverride?.cancelButtonText.nonBlankOrNull()
            ?: resolveResString(
                context = localizedContext,
                resId = contentOverride?.cancelButtonResId ?: NO_RES_ID,
            ).nonBlankOrNull()
            ?: defaultContent.cancelButtonText.nonBlankOrNull()
            ?: resolveResString(
                context = localizedContext,
                resId = defaultContent.cancelButtonResId,
            ).nonBlankOrNull()
            ?: localizedContext.getString(R.string.pandakit_rate_default_cancel)

        val resolvedLogoContentDescription = localizedContext.getString(R.string.pandakit_rate_logo_cd)
        val resolvedCloseContentDescription = localizedContext.getString(R.string.pandakit_rate_close_cd)
        val resolvedStarContentDescriptions = (RateDialogContent.MIN_STARS..RateDialogContent.MAX_STARS)
            .map { starNumber ->
                localizedContext.getString(R.string.pandakit_rate_star_cd, starNumber)
            }

        return RateUiState(
            selectedStars = selectedStars,
            title = resolvedTitle,
            description = resolvedDescription,
            rateButtonText = resolvedRateButtonText,
            cancelButtonText = resolvedCancelButtonText,
            starStatusLabel = resolveStarStatusText(context = localizedContext, selectedStars = selectedStars),
            isSubmitEnabled = selectedStars in RateDialogContent.MIN_STARS..RateDialogContent.MAX_STARS,
            isRoutingToStore = isRoutingToStore,
            appName = appName,
            emotionDrawableResId = resolveEmotionDrawableResId(selectedStars),
            logoDrawable = resolvedLogoDrawable,
            logoResId = resolvedLogoResId,
            logoContentDescription = resolvedLogoContentDescription,
            closeContentDescription = resolvedCloseContentDescription,
            starContentDescriptions = resolvedStarContentDescriptions,
        )
    }

    internal fun updateUiStateStars(
        localizedContext: Context,
        currentState: RateUiState,
        selectedStars: Int,
        config: PandaRateConfig = PandaRateConfig(),
        contentOverride: RateDialogContent? = null,
    ): RateUiState {
        val clampedStars = selectedStars.coerceIn(
            RateDialogContent.UNSELECTED_STARS,
            RateDialogContent.MAX_STARS,
        )
        val minStarsForStore = config.minStarsForStoreReview.coerceIn(
            RateDialogContent.MIN_STARS,
            RateDialogContent.MAX_STARS,
        )
        val isRoutingToStore = clampedStars >= minStarsForStore
        val defaultContent = config.defaultContent

        return currentState.copy(
            selectedStars = clampedStars,
            title = resolveEffectiveTitle(
                localizedContext = localizedContext,
                defaultContent = defaultContent,
                contentOverride = contentOverride,
                selectedStars = clampedStars,
                appName = currentState.appName,
            ),
            description = resolveEffectiveDescription(
                localizedContext = localizedContext,
                defaultContent = defaultContent,
                contentOverride = contentOverride,
            ),
            rateButtonText = resolveEffectiveRateButtonText(
                localizedContext = localizedContext,
                defaultContent = defaultContent,
                contentOverride = contentOverride,
                isRoutingToStore = isRoutingToStore,
            ),
            starStatusLabel = resolveStarStatusText(context = localizedContext, selectedStars = clampedStars),
            isSubmitEnabled = clampedStars in RateDialogContent.MIN_STARS..RateDialogContent.MAX_STARS,
            isRoutingToStore = isRoutingToStore,
            emotionDrawableResId = resolveEmotionDrawableResId(clampedStars),
        )
    }

    internal fun resolveStarStatusText(
        context: Context,
        selectedStars: Int,
    ): String {
        val stringResId = when (selectedStars) {
            1 -> R.string.pandakit_rate_star_hint_1
            2 -> R.string.pandakit_rate_star_hint_2
            3 -> R.string.pandakit_rate_star_hint_3
            4 -> R.string.pandakit_rate_star_hint_4
            5 -> R.string.pandakit_rate_star_hint_5
            else -> R.string.pandakit_rate_star_hint_0
        }
        return context.getString(stringResId)
    }

    private fun resolveEffectiveTitle(
        localizedContext: Context,
        defaultContent: RateDialogContent,
        contentOverride: RateDialogContent?,
        selectedStars: Int,
        appName: String,
    ): String = contentOverride?.title.nonBlankOrNull()
        ?: resolveResString(
            context = localizedContext,
            resId = contentOverride?.titleResId ?: NO_RES_ID,
        ).nonBlankOrNull()
        ?: defaultContent.title.nonBlankOrNull()
        ?: resolveResString(
            context = localizedContext,
            resId = defaultContent.titleResId,
        ).nonBlankOrNull()
        ?: resolveDynamicStarTitle(
            localizedContext = localizedContext,
            selectedStars = selectedStars,
            appName = appName,
        )

    private fun resolveEffectiveDescription(
        localizedContext: Context,
        defaultContent: RateDialogContent,
        contentOverride: RateDialogContent?,
    ): String = contentOverride?.description.nonBlankOrNull()
        ?: resolveResString(
            context = localizedContext,
            resId = contentOverride?.descriptionResId ?: NO_RES_ID,
        ).nonBlankOrNull()
        ?: defaultContent.description.nonBlankOrNull()
        ?: resolveResString(
            context = localizedContext,
            resId = defaultContent.descriptionResId,
        ).nonBlankOrNull()
        ?: localizedContext.getString(R.string.pandakit_rate_best_hint)

    private fun resolveEffectiveRateButtonText(
        localizedContext: Context,
        defaultContent: RateDialogContent,
        contentOverride: RateDialogContent?,
        isRoutingToStore: Boolean,
    ): String = contentOverride?.rateButtonText.nonBlankOrNull()
        ?: resolveResString(
            context = localizedContext,
            resId = contentOverride?.rateButtonResId ?: NO_RES_ID,
        ).nonBlankOrNull()
        ?: defaultContent.rateButtonText.nonBlankOrNull()
        ?: resolveResString(
            context = localizedContext,
            resId = defaultContent.rateButtonResId,
        ).nonBlankOrNull()
        ?: localizedContext.getString(
            if (isRoutingToStore) {
                R.string.pandakit_rate_cta_play_store
            } else {
                R.string.pandakit_rate_cta_feedback
            },
        )

    private fun resolveDynamicStarTitle(
        localizedContext: Context,
        selectedStars: Int,
        appName: String,
    ): String = when (selectedStars) {
        1 -> localizedContext.getString(R.string.pandakit_rate_title_star_1)
        2 -> localizedContext.getString(R.string.pandakit_rate_title_star_2)
        3 -> localizedContext.getString(R.string.pandakit_rate_title_star_3)
        4 -> localizedContext.getString(R.string.pandakit_rate_title_star_4)
        5 -> localizedContext.getString(R.string.pandakit_rate_title_star_5)
        else -> if (appName.isNotBlank()) {
            localizedContext.getString(R.string.pandakit_rate_title_star_0, appName)
        } else {
            localizedContext.getString(R.string.pandakit_rate_title_star_0_generic)
        }
    }

    private fun String?.nonBlankOrNull(): String? = this?.takeIf { text -> text.isNotBlank() }

    private fun resolveResString(context: Context, resId: Int): String {
        if (resId == NO_RES_ID) return ""
        return try {
            context.getString(resId).trim()
        } catch (throwable: Throwable) {
            if (throwable is CancellationException) throw throwable
            PandaKitLog.warn(
                tag = LOG_TAG,
                message = "Unable to resolve string resource ($resId) for rate dialog.",
                throwable = throwable,
            )
            ""
        }
    }

    private fun resolveAppLabel(activity: Activity): String = try {
        activity.applicationInfo
            .loadLabel(activity.packageManager)
            ?.toString()
            ?.trim()
            .orEmpty()
    } catch (throwable: Throwable) {
        if (throwable is CancellationException) throw throwable
        ""
    }

    private fun resolveCustomLogoDrawable(
        activity: Activity,
        requestedLogoResId: Int,
    ): Pair<Drawable?, Int> {
        if (requestedLogoResId == NO_RES_ID) {
            return null to NO_RES_ID
        }
        return try {
            val customDrawable = activity.getDrawable(requestedLogoResId)
            if (customDrawable != null) {
                customDrawable to requestedLogoResId
            } else {
                null to NO_RES_ID
            }
        } catch (throwable: Throwable) {
            if (throwable is CancellationException) throw throwable
            PandaKitLog.warn(
                tag = LOG_TAG,
                message = "Custom logoResId could not be loaded; falling back to 3D emotion icon.",
                throwable = throwable,
            )
            null to NO_RES_ID
        }
    }
}
