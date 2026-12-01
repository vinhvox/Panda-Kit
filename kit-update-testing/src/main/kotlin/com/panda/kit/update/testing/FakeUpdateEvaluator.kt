package com.panda.kit.update.testing

import android.app.Activity
import android.content.Context
import com.panda.kit.update.LocalizedUpdateText
import com.panda.kit.update.PandaUpdateConfig
import com.panda.kit.update.UpdateDialogContent
import com.panda.kit.update.UpdateEvaluation
import com.panda.kit.update.UpdateEvent
import com.panda.kit.update.UpdatePolicy
import com.panda.kit.update.UpdatePolicyMode
import com.panda.kit.update.UpdatePriorityMode
import com.panda.kit.update.UpdateRequirement
import com.panda.kit.update.UpdateSkipReason
import com.panda.kit.update.UpdateStatusSnapshot
import com.panda.kit.update.UpdateStoreFlowType
import java.util.Locale
import kotlin.coroutines.cancellation.CancellationException

internal object FakeUpdateEvaluator {
    internal const val MIN_VERSION_CODE: Long = 0L
    internal const val DEFAULT_APP_LAUNCH_COUNT: Int = 0
    internal const val DEFAULT_DISMISS_COUNT: Int = 0
    internal const val UNSET_TIMESTAMP_MILLIS: Long = 0L
    private const val ZERO_COOLDOWN_MILLIS: Long = 0L
    private const val LAUNCH_INCREMENT_STEP: Int = 1
    private const val LAUNCH_ORDINAL_OFFSET: Int = 1
    private const val ZERO_REMAINDER: Int = 0
    private const val UNKNOWN_LANGUAGE_TAG: String = "und"
    private const val DEFAULT_LOCALE_KEY: String = "default"

    internal fun evaluate(
        effectiveInstalledVersion: Long,
        statusSnapshot: UpdateStatusSnapshot,
        policy: UpdatePolicy,
        configuredConfig: PandaUpdateConfig?,
        nowMillis: Long,
        isDialogShowing: Boolean,
    ): UpdateEvaluation {
        if (!statusSnapshot.isEnabled || !policy.isEnabled || policy.mode == UpdatePolicyMode.OFF) {
            return UpdateEvaluation(
                installedVersionCode = effectiveInstalledVersion,
                requirement = UpdateRequirement.None,
                skipReason = UpdateSkipReason.DISABLED,
            )
        }

        val requirement = resolveRequirement(
            policy = policy,
            effectiveInstalledVersion = effectiveInstalledVersion,
        )

        val requiredUpdate = requirement as? UpdateRequirement.Required
            ?: return UpdateEvaluation(
                installedVersionCode = effectiveInstalledVersion,
                requirement = UpdateRequirement.None,
                skipReason = UpdateSkipReason.UP_TO_DATE,
            )

        if (isDialogShowing) {
            return UpdateEvaluation(
                installedVersionCode = effectiveInstalledVersion,
                requirement = requiredUpdate,
                skipReason = UpdateSkipReason.DIALOG_ALREADY_SHOWING,
            )
        }

        if (requiredUpdate.priorityMode == UpdatePriorityMode.FLEXIBLE) {
            val flexibleSkipReason = evaluateFlexibleSkipReason(
                statusSnapshot = statusSnapshot,
                policy = policy,
                configuredConfig = configuredConfig,
                targetVersionCode = requiredUpdate.targetVersionCode,
                nowMillis = nowMillis,
            )
            if (flexibleSkipReason != null) {
                return UpdateEvaluation(
                    installedVersionCode = effectiveInstalledVersion,
                    requirement = requiredUpdate,
                    skipReason = flexibleSkipReason,
                )
            }
        }

        return UpdateEvaluation(
            installedVersionCode = effectiveInstalledVersion,
            requirement = requiredUpdate,
            skipReason = null,
        )
    }

    internal fun resolveRequirement(
        policy: UpdatePolicy,
        effectiveInstalledVersion: Long,
    ): UpdateRequirement {
        if (!policy.isEnabled || policy.mode == UpdatePolicyMode.OFF) {
            return UpdateRequirement.None
        }
        val minSupportedVersion = policy.minSupportedVersionCode.coerceAtLeast(MIN_VERSION_CODE)
        val latestVersion = policy.latestVersionCode.coerceAtLeast(MIN_VERSION_CODE)
        val highestTargetVersion = maxOf(latestVersion, minSupportedVersion)
        if (highestTargetVersion <= MIN_VERSION_CODE) {
            return UpdateRequirement.None
        }

        return when {
            effectiveInstalledVersion < minSupportedVersion -> UpdateRequirement.Required(
                priorityMode = UpdatePriorityMode.FORCE,
                targetVersionCode = highestTargetVersion,
                targetVersionName = policy.latestVersionName,
            )
            effectiveInstalledVersion < latestVersion -> {
                val priorityMode = if (policy.mode == UpdatePolicyMode.FORCE) {
                    UpdatePriorityMode.FORCE
                } else {
                    UpdatePriorityMode.FLEXIBLE
                }
                UpdateRequirement.Required(
                    priorityMode = priorityMode,
                    targetVersionCode = highestTargetVersion,
                    targetVersionName = policy.latestVersionName,
                )
            }
            else -> UpdateRequirement.None
        }
    }

    internal fun resolveEffectiveContent(
        context: Context,
        configuredConfig: PandaUpdateConfig?,
        contentOverride: UpdateDialogContent?,
        policy: UpdatePolicy,
        priorityMode: UpdatePriorityMode,
    ): UpdateDialogContent {
        val defaultContent = configuredConfig?.defaultContent ?: UpdateDialogContent()
        val baseContent = contentOverride ?: defaultContent
        val shouldUseRemoteTexts = configuredConfig?.shouldIgnoreRemoteTextOverrides != true
        val localizedPolicyText = if (shouldUseRemoteTexts && policy.localizedTexts.isNotEmpty()) {
            resolveLocalizedPolicyText(
                locale = resolveEffectiveLocale(context = context, configuredConfig = configuredConfig),
                localizedTexts = policy.localizedTexts,
            )
        } else {
            null
        }
        val remoteTitle = if (shouldUseRemoteTexts) {
            localizedPolicyText?.title?.ifBlank { policy.title } ?: policy.title
        } else {
            ""
        }
        val remoteDescription = if (shouldUseRemoteTexts) {
            localizedPolicyText?.description?.ifBlank { policy.description } ?: policy.description
        } else {
            ""
        }
        val remoteWhatsNew = if (shouldUseRemoteTexts) {
            val localizedItems = localizedPolicyText?.whatsNewItems.orEmpty()
            localizedItems.ifEmpty { policy.whatsNewItems }
        } else {
            emptyList()
        }
        val remoteUpdateButtonText = if (shouldUseRemoteTexts) {
            localizedPolicyText?.updateButtonText?.ifBlank { policy.updateButtonText }
                ?: policy.updateButtonText
        } else {
            ""
        }
        val remoteLaterButtonText = if (shouldUseRemoteTexts) {
            localizedPolicyText?.laterButtonText?.ifBlank { policy.laterButtonText }
                ?: policy.laterButtonText
        } else {
            ""
        }

        val resolvedTitle = baseContent.title.ifBlank {
            remoteTitle.ifBlank { defaultContent.title }
        }
        val resolvedDescription = baseContent.description.ifBlank {
            remoteDescription.ifBlank { defaultContent.description }
        }
        val resolvedVersionLabel = baseContent.versionNameLabel.ifBlank {
            policy.latestVersionName.ifBlank { defaultContent.versionNameLabel }
        }
        val resolvedWhatsNewHeader = baseContent.whatsNewHeaderText.ifBlank {
            defaultContent.whatsNewHeaderText
        }
        val resolvedWhatsNew = when {
            baseContent.whatsNewItems.isNotEmpty() -> baseContent.whatsNewItems
            remoteWhatsNew.isNotEmpty() -> remoteWhatsNew
            else -> defaultContent.whatsNewItems
        }
        val resolvedUpdateText = baseContent.updateButtonText.ifBlank {
            remoteUpdateButtonText.ifBlank { defaultContent.updateButtonText }
        }
        val resolvedLaterText = baseContent.laterButtonText.ifBlank {
            remoteLaterButtonText.ifBlank { defaultContent.laterButtonText }
        }
        val isCancelableOutside = priorityMode != UpdatePriorityMode.FORCE &&
            baseContent.isCancelableOnTouchOutside

        return baseContent.copy(
            title = resolvedTitle,
            description = resolvedDescription,
            versionNameLabel = resolvedVersionLabel,
            whatsNewHeaderText = resolvedWhatsNewHeader,
            whatsNewItems = resolvedWhatsNew,
            updateButtonText = resolvedUpdateText,
            laterButtonText = resolvedLaterText,
            isCancelableOnTouchOutside = isCancelableOutside,
        )
    }

    private fun resolveEffectiveLocale(
        context: Context,
        configuredConfig: PandaUpdateConfig?,
    ): Locale {
        val providerLocale = try {
            configuredConfig?.localeProvider?.invoke(context)
        } catch (throwable: Throwable) {
            if (throwable is CancellationException) throw throwable
            null
        }
        if (providerLocale != null) return providerLocale

        val configurationLocale = try {
            context.resources?.configuration?.locales?.get(0)
        } catch (throwable: Throwable) {
            if (throwable is CancellationException) throw throwable
            null
        }
        return configurationLocale ?: Locale.getDefault()
    }

    private fun resolveLocalizedPolicyText(
        locale: Locale,
        localizedTexts: Map<String, LocalizedUpdateText>,
    ): LocalizedUpdateText? {
        val normalizedMap = LinkedHashMap<String, LocalizedUpdateText>(localizedTexts.size)
        for ((rawKey, localizedValue) in localizedTexts) {
            val normalizedKey = UpdatePolicyJsonParser.normalizeLocaleKey(rawKey)
            if (normalizedKey.isNotBlank()) {
                normalizedMap[normalizedKey] = localizedValue
            }
        }
        val languageTag = UpdatePolicyJsonParser.normalizeLocaleKey(locale.toLanguageTag())
        val baseLanguage = UpdatePolicyJsonParser.normalizeLocaleKey(locale.language)
        val countryCode = UpdatePolicyJsonParser.normalizeLocaleKey(locale.country)
        val scriptCode = UpdatePolicyJsonParser.normalizeLocaleKey(locale.script)

        val candidateKeys = buildList {
            if (languageTag.isNotBlank() && languageTag != UNKNOWN_LANGUAGE_TAG) add(languageTag)
            if (baseLanguage.isNotBlank() && scriptCode.isNotBlank() && countryCode.isNotBlank()) {
                add("$baseLanguage-$scriptCode-$countryCode")
            }
            if (baseLanguage.isNotBlank() && countryCode.isNotBlank()) {
                add("$baseLanguage-$countryCode")
                when (baseLanguage) {
                    "id" -> add("in-$countryCode")
                    "in" -> add("id-$countryCode")
                }
            }
            if (baseLanguage.isNotBlank() && scriptCode.isNotBlank()) {
                add("$baseLanguage-$scriptCode")
            }
            if (baseLanguage.isNotBlank()) {
                add(baseLanguage)
                when (baseLanguage) {
                    "id" -> add("in")
                    "in" -> add("id")
                    "he" -> add("iw")
                    "iw" -> add("he")
                    "yi" -> add("ji")
                    "ji" -> add("yi")
                }
            }
            add(DEFAULT_LOCALE_KEY)
        }

        for (candidateKey in candidateKeys) {
            val matchedText = normalizedMap[candidateKey]
            if (matchedText != null) return matchedText
        }
        return null
    }

    internal fun isActivityUsable(activity: Activity): Boolean {
        return try {
            !activity.isFinishing && !activity.isDestroyed
        } catch (throwable: Throwable) {
            if (throwable is CancellationException) throw throwable
            true
        }
    }

    internal fun createInitialSnapshot(
        isEnabled: Boolean = true,
        installedVersionCode: Long = 1L,
        activePolicy: UpdatePolicy = UpdatePolicy(),
    ): UpdateStatusSnapshot = UpdateStatusSnapshot(
        isEnabled = isEnabled,
        installedVersionCode = installedVersionCode,
        activePolicy = activePolicy,
        appLaunchCount = DEFAULT_APP_LAUNCH_COUNT,
        dismissCount = DEFAULT_DISMISS_COUNT,
        skippedVersionCode = MIN_VERSION_CODE,
        lastShownAtMillis = UNSET_TIMESTAMP_MILLIS,
        isFlexibleUpdateDownloaded = false,
    )

    internal fun applyVersionTrackingToSnapshot(
        currentSnapshot: UpdateStatusSnapshot,
        rawPolicy: UpdatePolicy,
        previousTrackedVersionCode: Long,
    ): Pair<UpdateStatusSnapshot, Long> {
        val sanitizedPolicy = UpdatePolicyJsonParser.sanitizePolicy(rawPolicy)
        val incomingLatestVersionCode = sanitizedPolicy.latestVersionCode
            .coerceAtLeast(MIN_VERSION_CODE)
        return if (incomingLatestVersionCode > previousTrackedVersionCode) {
            currentSnapshot.copy(
                activePolicy = sanitizedPolicy,
                appLaunchCount = DEFAULT_APP_LAUNCH_COUNT,
                dismissCount = DEFAULT_DISMISS_COUNT,
                isFlexibleUpdateDownloaded = false,
            ) to incomingLatestVersionCode
        } else {
            currentSnapshot.copy(activePolicy = sanitizedPolicy) to previousTrackedVersionCode
        }
    }

    internal fun notifyStoreDestinationOpened(
        effectiveConfig: PandaUpdateConfig,
        onDispatchEvent: (UpdateEvent) -> Unit,
    ) {
        invokeSafely { effectiveConfig.onBeforeExternalFlow?.invoke() }
        invokeSafely {
            effectiveConfig.callbacks.onStoreFlowFinished?.invoke(
                UpdateStoreFlowType.PLAY_STORE_LISTING,
                true,
            )
        }
        onDispatchEvent(
            UpdateEvent.StoreFlowFinished(
                flowType = UpdateStoreFlowType.PLAY_STORE_LISTING,
                isSuccess = true,
            ),
        )
    }

    internal inline fun invokeSafely(action: () -> Unit) {
        try {
            action()
        } catch (throwable: Throwable) {
            if (throwable is CancellationException) throw throwable
        }
    }

    internal inline fun invokeBooleanSafely(action: () -> Boolean): Boolean {
        return try {
            action()
        } catch (throwable: Throwable) {
            if (throwable is CancellationException) throw throwable
            false
        }
    }

    private fun evaluateFlexibleSkipReason(
        statusSnapshot: UpdateStatusSnapshot,
        policy: UpdatePolicy,
        configuredConfig: PandaUpdateConfig?,
        targetVersionCode: Long,
        nowMillis: Long,
    ): UpdateSkipReason? {
        if (
            statusSnapshot.skippedVersionCode > MIN_VERSION_CODE &&
            statusSnapshot.skippedVersionCode >= targetVersionCode
        ) {
            return UpdateSkipReason.VERSION_SKIPPED
        }

        val effectiveConfig = configuredConfig ?: PandaUpdateConfig()
        val effectiveMaxDismiss = (policy.maxDismissCountOverride ?: effectiveConfig.maxDismissCount)
            .coerceAtLeast(DEFAULT_DISMISS_COUNT)
        if (
            effectiveMaxDismiss > PandaUpdateConfig.UNLIMITED_DISMISS_COUNT &&
            statusSnapshot.dismissCount >= effectiveMaxDismiss
        ) {
            return UpdateSkipReason.MAX_DISMISS_COUNT_REACHED
        }

        val effectiveCooldown = (policy.cooldownMillisOverride ?: effectiveConfig.cooldownMillis)
            .coerceAtLeast(ZERO_COOLDOWN_MILLIS)
        if (
            statusSnapshot.lastShownAtMillis > UNSET_TIMESTAMP_MILLIS &&
            effectiveCooldown > ZERO_COOLDOWN_MILLIS &&
            (nowMillis - statusSnapshot.lastShownAtMillis) in ZERO_COOLDOWN_MILLIS until effectiveCooldown
        ) {
            return UpdateSkipReason.COOLDOWN_ACTIVE
        }

        val effectiveLaunchInterval = (policy.appLaunchIntervalOverride ?: effectiveConfig.appLaunchInterval)
            .coerceAtLeast(UpdatePolicy.DEFAULT_APP_LAUNCH_INTERVAL)
        val nextLaunchNumber = if (statusSnapshot.appLaunchCount < Int.MAX_VALUE) {
            statusSnapshot.appLaunchCount.coerceAtLeast(DEFAULT_APP_LAUNCH_COUNT) + LAUNCH_INCREMENT_STEP
        } else {
            Int.MAX_VALUE
        }
        if (((nextLaunchNumber - LAUNCH_ORDINAL_OFFSET) % effectiveLaunchInterval) != ZERO_REMAINDER) {
            return UpdateSkipReason.LAUNCH_INTERVAL_NOT_REACHED
        }

        return null
    }
}
