package com.panda.kit.update.testing

import com.panda.kit.core.PandaKitError
import com.panda.kit.core.PandaKitResult
import com.panda.kit.update.LocalizedUpdateText
import com.panda.kit.update.UpdateDeliveryMode
import com.panda.kit.update.UpdatePolicy
import com.panda.kit.update.UpdatePolicyMode
import java.util.Locale
import kotlin.math.roundToLong

internal object UpdatePolicyJsonParser {

    internal fun parse(
        rawJson: String,
    ): PandaKitResult<UpdatePolicy> {
        val trimmedJson = rawJson.trim()
        if (trimmedJson.isEmpty() || !trimmedJson.startsWith('{') || !trimmedJson.endsWith('}')) {
            return invalidJsonFailure("Remote config JSON must be a valid JSON object.")
        }

        val parsedEntries = try {
            JsonObjectTokenizer(trimmedJson).parseRootObject()
        } catch (exception: IllegalArgumentException) {
            return invalidJsonFailure(
                exception.message ?: "Malformed remote config JSON.",
            )
        }

        val defaultPolicy = UpdatePolicy()
        val resolvedIsEnabled = parsedEntries.readBoolean(
            keys = KEYS_IS_ENABLED,
            fallback = defaultPolicy.isEnabled,
        )
        val resolvedMinSupportedVersion = parsedEntries.readNullableLong(KEYS_MIN_SUPPORTED_VERSION_CODE)
            ?.coerceAtLeast(MIN_NON_NEGATIVE_LONG)
            ?: MIN_NON_NEGATIVE_LONG
        val resolvedLatestVersionCode = parsedEntries.readNullableLong(KEYS_LATEST_VERSION_CODE)
            ?.coerceAtLeast(MIN_NON_NEGATIVE_LONG)
            ?: MIN_NON_NEGATIVE_LONG
        val resolvedLatestVersionName = parsedEntries.readTrimmedString(KEYS_LATEST_VERSION_NAME)
        val resolvedMode = parsePolicyMode(parsedEntries.readTrimmedString(KEYS_MODE))
        val resolvedAppLaunchIntervalOverride = parsedEntries
            .readNullableInt(KEYS_APP_LAUNCH_INTERVAL_OVERRIDE)
            ?.coerceAtLeast(UpdatePolicy.DEFAULT_APP_LAUNCH_INTERVAL)
        val resolvedDeliveryMode = parseDeliveryModeOrNull(
            parsedEntries.readTrimmedString(KEYS_DELIVERY_MODE),
        )
        val resolvedCooldownOverride = parsedEntries.resolveCooldownMillisOverride()
        val resolvedMaxDismissOverride = parsedEntries.readNullableInt(KEYS_MAX_DISMISS_OVERRIDE)
            ?.coerceAtLeast(MIN_NON_NEGATIVE_INT)
        val resolvedTitle = parsedEntries.readTrimmedString(KEYS_TITLE)
        val resolvedDescription = parsedEntries.readTrimmedString(KEYS_DESCRIPTION)
        val resolvedWhatsNewItems = parsedEntries.readWhatsNewItems(KEYS_WHATS_NEW_ITEMS)
        val resolvedUpdateButtonText = parsedEntries.readTrimmedString(KEYS_UPDATE_BUTTON_TEXT)
        val resolvedLaterButtonText = parsedEntries.readTrimmedString(KEYS_LATER_BUTTON_TEXT)
        val resolvedLocalizedTexts = parsedEntries.readLocalizedTexts(KEYS_LOCALIZED_TEXTS)
        val resolvedCustomStoreUrl = parsedEntries.readTrimmedString(KEYS_CUSTOM_STORE_URL)
        val resolvedCustomPackageName = parsedEntries.readTrimmedString(KEYS_CUSTOM_PACKAGE_NAME)

        return PandaKitResult.Success(
            UpdatePolicy(
                isEnabled = resolvedIsEnabled,
                minSupportedVersionCode = resolvedMinSupportedVersion,
                latestVersionCode = resolvedLatestVersionCode,
                latestVersionName = resolvedLatestVersionName,
                mode = resolvedMode,
                appLaunchIntervalOverride = resolvedAppLaunchIntervalOverride,
                deliveryMode = resolvedDeliveryMode,
                cooldownMillisOverride = resolvedCooldownOverride,
                maxDismissCountOverride = resolvedMaxDismissOverride,
                title = resolvedTitle,
                description = resolvedDescription,
                whatsNewItems = resolvedWhatsNewItems,
                updateButtonText = resolvedUpdateButtonText,
                laterButtonText = resolvedLaterButtonText,
                localizedTexts = resolvedLocalizedTexts,
                customStoreUrl = resolvedCustomStoreUrl,
                customPackageName = resolvedCustomPackageName,
            ),
        )
    }

    internal fun sanitizePolicy(policy: UpdatePolicy): UpdatePolicy = policy.copy(
        minSupportedVersionCode = policy.minSupportedVersionCode.coerceAtLeast(MIN_NON_NEGATIVE_LONG),
        latestVersionCode = policy.latestVersionCode.coerceAtLeast(MIN_NON_NEGATIVE_LONG),
        latestVersionName = policy.latestVersionName.trim(),
        appLaunchIntervalOverride = policy.appLaunchIntervalOverride
            ?.coerceAtLeast(UpdatePolicy.DEFAULT_APP_LAUNCH_INTERVAL),
        cooldownMillisOverride = policy.cooldownMillisOverride?.coerceAtLeast(MIN_NON_NEGATIVE_LONG),
        maxDismissCountOverride = policy.maxDismissCountOverride?.coerceAtLeast(MIN_NON_NEGATIVE_INT),
        title = policy.title.trim(),
        description = policy.description.trim(),
        whatsNewItems = sanitizeWhatsNewList(policy.whatsNewItems),
        updateButtonText = policy.updateButtonText.trim(),
        laterButtonText = policy.laterButtonText.trim(),
        localizedTexts = sanitizeLocalizedTexts(policy.localizedTexts),
        customStoreUrl = policy.customStoreUrl.trim(),
        customPackageName = policy.customPackageName.trim(),
    )

    internal fun normalizeLocaleKey(rawLocaleKey: String): String =
        rawLocaleKey.trim().replace('_', '-').lowercase(Locale.ROOT)

    private fun sanitizeWhatsNewList(rawItems: List<String>): List<String> =
        rawItems
            .map { itemText -> itemText.trim() }
            .filter { itemText -> itemText.isNotBlank() }

    private fun sanitizeLocalizedText(rawLocalizedText: LocalizedUpdateText): LocalizedUpdateText =
        LocalizedUpdateText(
            title = rawLocalizedText.title.trim(),
            description = rawLocalizedText.description.trim(),
            whatsNewItems = sanitizeWhatsNewList(rawLocalizedText.whatsNewItems),
            updateButtonText = rawLocalizedText.updateButtonText.trim(),
            laterButtonText = rawLocalizedText.laterButtonText.trim(),
        )

    private fun sanitizeLocalizedTexts(
        rawLocalizedTexts: Map<String, LocalizedUpdateText>,
    ): Map<String, LocalizedUpdateText> {
        if (rawLocalizedTexts.isEmpty()) return emptyMap()
        val sanitizedMap = LinkedHashMap<String, LocalizedUpdateText>(rawLocalizedTexts.size)
        for ((rawLocaleKey, rawLocalizedText) in rawLocalizedTexts) {
            val normalizedKey = normalizeLocaleKey(rawLocaleKey)
            if (normalizedKey.isBlank()) continue
            sanitizedMap[normalizedKey] = sanitizeLocalizedText(rawLocalizedText)
        }
        return sanitizedMap
    }

    private fun parsePolicyMode(rawMode: String): UpdatePolicyMode =
        when (rawMode.trim().uppercase(Locale.ROOT)) {
            "OFF", "DISABLED", "NONE", "0" -> UpdatePolicyMode.OFF
            "OPTION", "OPTIONAL", "1" -> UpdatePolicyMode.OPTION
            "FLEXIBLE" -> UpdatePolicyMode.FLEXIBLE
            "FORCE", "2" -> UpdatePolicyMode.FORCE
            "AUTO", "" -> UpdatePolicyMode.AUTO
            else -> UpdatePolicyMode.AUTO
        }

    private fun parseDeliveryModeOrNull(rawDelivery: String): UpdateDeliveryMode? =
        when (rawDelivery.uppercase(Locale.ROOT)) {
            "CUSTOM_DIALOG_THEN_STORE" -> UpdateDeliveryMode.CUSTOM_DIALOG_THEN_STORE
            "PLAY_IN_APP_THEN_CUSTOM_DIALOG" -> UpdateDeliveryMode.PLAY_IN_APP_THEN_CUSTOM_DIALOG
            "PLAY_STORE_DIRECT" -> UpdateDeliveryMode.PLAY_STORE_DIRECT
            "CALLBACK_ONLY" -> UpdateDeliveryMode.CALLBACK_ONLY
            else -> null
        }

    private fun invalidJsonFailure(message: String): PandaKitResult.Failure =
        PandaKitResult.Failure(
            PandaKitError(
                code = PandaKitError.Code.INVALID_JSON,
                message = message,
            ),
        )

    private fun Map<String, JsonValue>.firstMatchingNonNullValue(keys: List<String>): JsonValue? {
        for (keyName in keys) {
            val candidate = this[keyName]
            if (candidate != null && candidate !is JsonValue.NullValue) {
                return candidate
            }
        }
        return null
    }

    private fun Map<String, JsonValue>.readBoolean(
        keys: List<String>,
        fallback: Boolean,
    ): Boolean = when (val matched = firstMatchingNonNullValue(keys)) {
        is JsonValue.BooleanValue -> matched.value
        is JsonValue.NumberValue -> when (matched.rawNumber.trim()) {
            "1" -> true
            "0" -> false
            else -> fallback
        }
        is JsonValue.StringValue -> when (matched.value.trim().lowercase(Locale.ROOT)) {
            "1", "true" -> true
            "0", "false" -> false
            else -> fallback
        }
        else -> fallback
    }

    private fun Map<String, JsonValue>.readNullableLong(keys: List<String>): Long? =
        when (val matched = firstMatchingNonNullValue(keys)) {
            is JsonValue.NumberValue -> matched.rawNumber.toLongOrNull()
                ?: matched.rawNumber.toDoubleOrNull()?.toLong()
            is JsonValue.StringValue -> {
                val trimmedNumber = matched.value.trim()
                trimmedNumber.toLongOrNull() ?: trimmedNumber.toDoubleOrNull()?.toLong()
            }
            else -> null
        }

    private fun Map<String, JsonValue>.readNullableInt(keys: List<String>): Int? =
        readNullableLong(keys)
            ?.coerceIn(Int.MIN_VALUE.toLong(), Int.MAX_VALUE.toLong())
            ?.toInt()

    private fun Map<String, JsonValue>.resolveCooldownMillisOverride(): Long? {
        val explicitMillis = readNullableLong(KEYS_COOLDOWN_OVERRIDE)
        if (explicitMillis != null) {
            return explicitMillis.coerceAtLeast(MIN_NON_NEGATIVE_LONG)
        }
        val hoursMatched = firstMatchingNonNullValue(KEYS_COOLDOWN_HOURS) ?: return null
        val rawHoursText = when (hoursMatched) {
            is JsonValue.NumberValue -> hoursMatched.rawNumber.trim()
            is JsonValue.StringValue -> hoursMatched.value.trim()
            else -> return null
        }
        val exactHoursLong = rawHoursText.toLongOrNull()
        if (exactHoursLong != null) {
            return (exactHoursLong * MILLIS_PER_HOUR).coerceAtLeast(MIN_NON_NEGATIVE_LONG)
        }
        val fractionalHours = rawHoursText.toDoubleOrNull() ?: return null
        return (fractionalHours * MILLIS_PER_HOUR).roundToLong().coerceAtLeast(MIN_NON_NEGATIVE_LONG)
    }

    private fun Map<String, JsonValue>.readTrimmedString(keys: List<String>): String =
        when (val matched = firstMatchingNonNullValue(keys)) {
            is JsonValue.StringValue -> matched.value.trim()
            is JsonValue.NumberValue -> matched.rawNumber.trim()
            is JsonValue.BooleanValue -> matched.value.toString()
            else -> ""
        }

    private fun Map<String, JsonValue>.readWhatsNewItems(keys: List<String>): List<String> =
        when (val matched = firstMatchingNonNullValue(keys)) {
            is JsonValue.ArrayValue -> matched.elements.mapNotNull { element ->
                val rawItem = when (element) {
                    is JsonValue.StringValue -> element.value
                    is JsonValue.NumberValue -> element.rawNumber
                    is JsonValue.BooleanValue -> element.value.toString()
                    else -> null
                }
                rawItem?.trim()?.takeIf { itemText -> itemText.isNotBlank() }
            }
            is JsonValue.StringValue -> matched.value
                .lines()
                .map { lineText -> lineText.trim() }
                .filter { lineText -> lineText.isNotBlank() }
            else -> emptyList()
        }

    private fun Map<String, JsonValue>.readLocalizedTexts(
        keys: List<String>,
    ): Map<String, LocalizedUpdateText> {
        val containerObject = firstMatchingNonNullValue(keys) as? JsonValue.ObjectValue
            ?: return emptyMap()
        val parsedLocales = LinkedHashMap<String, LocalizedUpdateText>(containerObject.entries.size)
        for ((rawLocaleKey, localeEntry) in containerObject.entries) {
            val localeObject = localeEntry as? JsonValue.ObjectValue ?: continue
            val normalizedKey = normalizeLocaleKey(rawLocaleKey)
            if (normalizedKey.isBlank()) continue
            parsedLocales[normalizedKey] = LocalizedUpdateText(
                title = localeObject.entries.readTrimmedString(KEYS_TITLE),
                description = localeObject.entries.readTrimmedString(KEYS_DESCRIPTION),
                whatsNewItems = localeObject.entries.readWhatsNewItems(KEYS_WHATS_NEW_ITEMS),
                updateButtonText = localeObject.entries.readTrimmedString(KEYS_LOCALIZED_UPDATE_BUTTON_TEXT),
                laterButtonText = localeObject.entries.readTrimmedString(KEYS_LATER_BUTTON_TEXT),
            )
        }
        return parsedLocales
    }

    private const val MILLIS_PER_HOUR: Long = 3_600_000L
    private const val MIN_NON_NEGATIVE_LONG: Long = 0L
    private const val MIN_NON_NEGATIVE_INT: Int = 0

    private val KEYS_IS_ENABLED: List<String> = listOf("enabled", "isEnabled", "is_enabled")
    private val KEYS_MIN_SUPPORTED_VERSION_CODE: List<String> = listOf(
        "min_supported_version_code",
        "minSupportedVersionCode",
        "min_version_code",
        "minVersionCode",
    )
    private val KEYS_LATEST_VERSION_CODE: List<String> = listOf(
        "latest_version_code",
        "latestVersionCode",
        "version_code",
        "versionCode",
    )
    private val KEYS_LATEST_VERSION_NAME: List<String> = listOf(
        "latest_version_name",
        "latestVersionName",
        "version_name",
        "versionName",
    )
    private val KEYS_MODE: List<String> = listOf(
        "mode",
        "update_mode",
        "updateMode",
        "policy_mode",
        "policyMode",
    )
    private val KEYS_APP_LAUNCH_INTERVAL_OVERRIDE: List<String> = listOf(
        "app_launch_interval",
        "appLaunchInterval",
        "show_every_n_launches",
        "showEveryNLaunches",
        "launch_interval",
        "launchInterval",
        "app_launch_interval_override",
        "appLaunchIntervalOverride",
    )
    private val KEYS_DELIVERY_MODE: List<String> = listOf("delivery_mode", "deliveryMode")
    private val KEYS_COOLDOWN_OVERRIDE: List<String> = listOf(
        "cooldown_millis",
        "cooldownMillis",
        "cooldown_millis_override",
        "cooldownMillisOverride",
    )
    private val KEYS_COOLDOWN_HOURS: List<String> = listOf("cooldown_hours", "cooldownHours")
    private val KEYS_MAX_DISMISS_OVERRIDE: List<String> = listOf(
        "max_dismiss_count",
        "maxDismissCount",
        "max_dismiss_count_override",
        "maxDismissCountOverride",
    )
    private val KEYS_TITLE: List<String> = listOf("title")
    private val KEYS_DESCRIPTION: List<String> = listOf("description", "message")
    private val KEYS_WHATS_NEW_ITEMS: List<String> = listOf(
        "whats_new",
        "whatsNew",
        "whats_new_items",
        "whatsNewItems",
    )
    private val KEYS_UPDATE_BUTTON_TEXT: List<String> = listOf(
        "update_button_text",
        "updateButtonText",
    )
    private val KEYS_LOCALIZED_UPDATE_BUTTON_TEXT: List<String> = listOf(
        "update_button_text",
        "updateButtonText",
        "cta",
    )
    private val KEYS_LATER_BUTTON_TEXT: List<String> = listOf(
        "later_button_text",
        "laterButtonText",
        "cancel_button_text",
        "cancelButtonText",
    )
    private val KEYS_LOCALIZED_TEXTS: List<String> = listOf(
        "i18n",
        "locales",
        "localized_texts",
        "localizedTexts",
    )
    private val KEYS_CUSTOM_STORE_URL: List<String> = listOf(
        "store_url",
        "customStoreUrl",
        "custom_store_url",
    )
    private val KEYS_CUSTOM_PACKAGE_NAME: List<String> = listOf(
        "package_name",
        "customPackageName",
        "custom_package_name",
    )
}
