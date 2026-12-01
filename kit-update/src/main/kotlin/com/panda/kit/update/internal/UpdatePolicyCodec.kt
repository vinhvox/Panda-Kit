package com.panda.kit.update.internal

import com.panda.kit.core.PandaKitError
import com.panda.kit.core.PandaKitResult
import com.panda.kit.update.LocalizedUpdateText
import com.panda.kit.update.UpdateDeliveryMode
import com.panda.kit.update.UpdatePolicy
import com.panda.kit.update.UpdatePolicyMode
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import java.util.Locale
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.roundToLong

internal object UpdatePolicyCodec {
    private const val MILLIS_PER_HOUR: Long = 60L * 60L * 1_000L
    private const val MIN_NON_NEGATIVE_LONG: Long = 0L
    private const val MIN_NON_NEGATIVE_INT: Int = 0
    private const val DEFAULT_IS_ENABLED: Boolean = true
    private const val DEFAULT_LOCALE_KEY: String = "default"
    private const val UNKNOWN_LANGUAGE_TAG: String = "und"
    private const val INDONESIAN_LEGACY_CODE: String = "in"
    private const val INDONESIAN_MODERN_CODE: String = "id"

    private val jsonCodec: Json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    internal fun decodePolicy(rawJson: String): PandaKitResult<UpdatePolicy> {
        if (rawJson.isBlank()) {
            return PandaKitResult.Failure(
                PandaKitError(
                    code = PandaKitError.Code.INVALID_JSON,
                    message = "Remote config JSON is blank.",
                ),
            )
        }

        val rootObject = try {
            jsonCodec.parseToJsonElement(rawJson) as? JsonObject
        } catch (throwable: Throwable) {
            if (throwable is CancellationException) throw throwable
            return PandaKitResult.Failure(
                PandaKitError(
                    code = PandaKitError.Code.INVALID_JSON,
                    message = throwable.message ?: "Failed to parse remote config JSON.",
                    cause = throwable,
                ),
            )
        } ?: return PandaKitResult.Failure(
            PandaKitError(
                code = PandaKitError.Code.INVALID_JSON,
                message = "Remote config root JSON element must be an object.",
            ),
        )

        val isEnabled = readBoolean(
            jsonObject = rootObject,
            defaultValue = DEFAULT_IS_ENABLED,
            "enabled",
            "isEnabled",
            "is_enabled",
        )
        val minSupportedVersionCode = readLongOrNull(
            jsonObject = rootObject,
            "min_supported_version_code",
            "minSupportedVersionCode",
            "min_version_code",
            "minVersionCode",
        )?.coerceAtLeast(MIN_NON_NEGATIVE_LONG) ?: MIN_NON_NEGATIVE_LONG

        val latestVersionCode = readLongOrNull(
            jsonObject = rootObject,
            "latest_version_code",
            "latestVersionCode",
            "version_code",
            "versionCode",
        )?.coerceAtLeast(MIN_NON_NEGATIVE_LONG) ?: MIN_NON_NEGATIVE_LONG

        val latestVersionName = readTrimmedString(
            jsonObject = rootObject,
            "latest_version_name",
            "latestVersionName",
            "version_name",
            "versionName",
        )
        val mode = parsePolicyMode(
            rawMode = readTrimmedString(
                jsonObject = rootObject,
                "mode",
                "update_mode",
                "updateMode",
                "policy_mode",
                "policyMode",
            ),
        )
        val appLaunchIntervalOverride = readIntOrNull(
            jsonObject = rootObject,
            "app_launch_interval",
            "appLaunchInterval",
            "show_every_n_launches",
            "showEveryNLaunches",
            "launch_interval",
            "launchInterval",
            "app_launch_interval_override",
            "appLaunchIntervalOverride",
        )?.coerceAtLeast(UpdatePolicy.DEFAULT_APP_LAUNCH_INTERVAL)
        val deliveryMode = parseDeliveryMode(
            rawDeliveryMode = readTrimmedString(jsonObject = rootObject, "delivery_mode", "deliveryMode"),
        )
        val cooldownMillisOverride = resolveCooldownMillisOverride(rootObject)
        val maxDismissCountOverride = readIntOrNull(
            jsonObject = rootObject,
            "max_dismiss_count",
            "maxDismissCount",
            "max_dismiss_count_override",
            "maxDismissCountOverride",
        )?.coerceAtLeast(MIN_NON_NEGATIVE_INT)

        return PandaKitResult.Success(
            UpdatePolicy(
                isEnabled = isEnabled,
                minSupportedVersionCode = minSupportedVersionCode,
                latestVersionCode = latestVersionCode,
                latestVersionName = latestVersionName,
                mode = mode,
                appLaunchIntervalOverride = appLaunchIntervalOverride,
                deliveryMode = deliveryMode,
                cooldownMillisOverride = cooldownMillisOverride,
                maxDismissCountOverride = maxDismissCountOverride,
                title = readTrimmedString(jsonObject = rootObject, "title"),
                description = readTrimmedString(jsonObject = rootObject, "description", "message"),
                whatsNewItems = parseWhatsNewItems(rootObject),
                updateButtonText = readTrimmedString(jsonObject = rootObject, "update_button_text", "updateButtonText"),
                laterButtonText = readTrimmedString(
                    jsonObject = rootObject,
                    "later_button_text",
                    "laterButtonText",
                    "cancel_button_text",
                    "cancelButtonText",
                ),
                localizedTexts = parseLocalizedTexts(rootObject),
                customStoreUrl = readTrimmedString(jsonObject = rootObject, "store_url", "customStoreUrl", "custom_store_url"),
                customPackageName = readTrimmedString(
                    jsonObject = rootObject,
                    "package_name",
                    "customPackageName",
                    "custom_package_name",
                ),
            ),
        )
    }

    internal fun encodePolicy(policy: UpdatePolicy): String {
        val sanitizedLocalizedTexts = sanitizeLocalizedTexts(policy.localizedTexts)
        val jsonObject = buildJsonObject {
            put("isEnabled", policy.isEnabled)
            put("minSupportedVersionCode", policy.minSupportedVersionCode.coerceAtLeast(MIN_NON_NEGATIVE_LONG))
            put("latestVersionCode", policy.latestVersionCode.coerceAtLeast(MIN_NON_NEGATIVE_LONG))
            put("latestVersionName", policy.latestVersionName.trim())
            put("mode", policy.mode.name)
            policy.appLaunchIntervalOverride?.let { appLaunchInterval ->
                put("appLaunchInterval", appLaunchInterval.coerceAtLeast(UpdatePolicy.DEFAULT_APP_LAUNCH_INTERVAL))
            }
            policy.deliveryMode?.let { deliveryMode -> put("deliveryMode", deliveryMode.name) }
            policy.cooldownMillisOverride?.let { cooldownMillis ->
                put("cooldownMillis", cooldownMillis.coerceAtLeast(MIN_NON_NEGATIVE_LONG))
            }
            policy.maxDismissCountOverride?.let { maxDismiss ->
                put("maxDismissCount", maxDismiss.coerceAtLeast(MIN_NON_NEGATIVE_INT))
            }
            put("title", policy.title.trim())
            put("description", policy.description.trim())
            put(
                "whatsNew",
                JsonArray(sanitizeWhatsNewItems(policy.whatsNewItems).map { item -> JsonPrimitive(item) }),
            )
            put("updateButtonText", policy.updateButtonText.trim())
            put("laterButtonText", policy.laterButtonText.trim())
            if (sanitizedLocalizedTexts.isNotEmpty()) {
                put(
                    "i18n",
                    buildJsonObject {
                        for ((localeKey, localizedText) in sanitizedLocalizedTexts) {
                            put(
                                localeKey,
                                buildJsonObject {
                                    put("title", localizedText.title)
                                    put("description", localizedText.description)
                                    put(
                                        "whatsNew",
                                        JsonArray(localizedText.whatsNewItems.map { item -> JsonPrimitive(item) }),
                                    )
                                    put("updateButtonText", localizedText.updateButtonText)
                                    put("laterButtonText", localizedText.laterButtonText)
                                },
                            )
                        }
                    },
                )
            }
            put("customStoreUrl", policy.customStoreUrl.trim())
            put("customPackageName", policy.customPackageName.trim())
        }
        return jsonCodec.encodeToString(JsonObject.serializer(), jsonObject)
    }

    internal fun sanitizePolicy(policy: UpdatePolicy): UpdatePolicy = policy.copy(
        minSupportedVersionCode = policy.minSupportedVersionCode.coerceAtLeast(MIN_NON_NEGATIVE_LONG),
        latestVersionCode = policy.latestVersionCode.coerceAtLeast(MIN_NON_NEGATIVE_LONG),
        latestVersionName = policy.latestVersionName.trim(),
        appLaunchIntervalOverride = policy.appLaunchIntervalOverride?.coerceAtLeast(
            UpdatePolicy.DEFAULT_APP_LAUNCH_INTERVAL,
        ),
        cooldownMillisOverride = policy.cooldownMillisOverride?.coerceAtLeast(MIN_NON_NEGATIVE_LONG),
        maxDismissCountOverride = policy.maxDismissCountOverride?.coerceAtLeast(MIN_NON_NEGATIVE_INT),
        title = policy.title.trim(),
        description = policy.description.trim(),
        whatsNewItems = sanitizeWhatsNewItems(policy.whatsNewItems),
        updateButtonText = policy.updateButtonText.trim(),
        laterButtonText = policy.laterButtonText.trim(),
        localizedTexts = sanitizeLocalizedTexts(policy.localizedTexts),
        customStoreUrl = policy.customStoreUrl.trim(),
        customPackageName = policy.customPackageName.trim(),
    )

    internal fun resolveLocalizedPolicyText(
        policy: UpdatePolicy,
        locale: Locale,
    ): LocalizedUpdateText? {
        if (policy.localizedTexts.isEmpty()) return null

        val normalizedMap = LinkedHashMap<String, LocalizedUpdateText>(policy.localizedTexts.size)
        for ((rawKey, localizedText) in policy.localizedTexts) {
            val normalizedKey = normalizeLocaleKey(rawKey)
            if (normalizedKey.isNotBlank()) {
                normalizedMap[normalizedKey] = localizedText
            }
        }
        if (normalizedMap.isEmpty()) return null

        val fullLanguageTag = normalizeLocaleKey(locale.toLanguageTag())
        if (fullLanguageTag.isNotBlank() && fullLanguageTag != UNKNOWN_LANGUAGE_TAG) {
            normalizedMap[fullLanguageTag]?.let { matchedText -> return matchedText }
        }

        val baseLanguage = locale.language.trim().lowercase(Locale.ROOT)
        val countryCode = locale.country.trim().lowercase(Locale.ROOT)
        val indonesianAliasLanguage = resolveIndonesianAlias(baseLanguage)

        if (baseLanguage.isNotBlank() && countryCode.isNotBlank()) {
            normalizedMap["$baseLanguage-$countryCode"]?.let { matchedText -> return matchedText }
            if (indonesianAliasLanguage != null) {
                normalizedMap["$indonesianAliasLanguage-$countryCode"]?.let { matchedText -> return matchedText }
            }
        }

        if (baseLanguage.isNotBlank()) {
            normalizedMap[baseLanguage]?.let { matchedText -> return matchedText }
            if (indonesianAliasLanguage != null) {
                normalizedMap[indonesianAliasLanguage]?.let { matchedText -> return matchedText }
            }
        }

        return normalizedMap[DEFAULT_LOCALE_KEY]
    }

    private fun parseLocalizedTexts(rootObject: JsonObject): Map<String, LocalizedUpdateText> {
        val rawLocalesObject = findFirstElement(
            jsonObject = rootObject,
            "i18n",
            "locales",
            "localized_texts",
            "localizedTexts",
        ) as? JsonObject ?: return emptyMap()

        val result = LinkedHashMap<String, LocalizedUpdateText>(rawLocalesObject.size)
        for ((rawKey, element) in rawLocalesObject) {
            val normalizedKey = normalizeLocaleKey(rawKey)
            val entryObject = element as? JsonObject
            if (normalizedKey.isBlank() || entryObject == null) continue

            result[normalizedKey] = LocalizedUpdateText(
                title = readTrimmedString(jsonObject = entryObject, "title"),
                description = readTrimmedString(jsonObject = entryObject, "description", "message"),
                whatsNewItems = parseWhatsNewItems(entryObject),
                updateButtonText = readTrimmedString(
                    jsonObject = entryObject,
                    "update_button_text",
                    "updateButtonText",
                    "cta",
                ),
                laterButtonText = readTrimmedString(
                    jsonObject = entryObject,
                    "later_button_text",
                    "laterButtonText",
                    "cancel_button_text",
                    "cancelButtonText",
                ),
            )
        }
        return result
    }

    private fun sanitizeLocalizedTexts(
        localizedTexts: Map<String, LocalizedUpdateText>,
    ): Map<String, LocalizedUpdateText> {
        if (localizedTexts.isEmpty()) return emptyMap()
        val sanitizedMap = LinkedHashMap<String, LocalizedUpdateText>(localizedTexts.size)
        for ((rawKey, localizedText) in localizedTexts) {
            val normalizedKey = normalizeLocaleKey(rawKey)
            if (normalizedKey.isBlank()) continue
            sanitizedMap[normalizedKey] = LocalizedUpdateText(
                title = localizedText.title.trim(),
                description = localizedText.description.trim(),
                whatsNewItems = sanitizeWhatsNewItems(localizedText.whatsNewItems),
                updateButtonText = localizedText.updateButtonText.trim(),
                laterButtonText = localizedText.laterButtonText.trim(),
            )
        }
        return sanitizedMap
    }

    private fun sanitizeWhatsNewItems(items: List<String>): List<String> =
        items.map { item -> item.trim() }.filter { item -> item.isNotBlank() }

    private fun normalizeLocaleKey(rawKey: String): String =
        rawKey.trim().replace('_', '-').lowercase(Locale.ROOT)

    private fun resolveIndonesianAlias(languageCode: String): String? = when (languageCode) {
        INDONESIAN_LEGACY_CODE -> INDONESIAN_MODERN_CODE
        INDONESIAN_MODERN_CODE -> INDONESIAN_LEGACY_CODE
        else -> null
    }

    private fun resolveCooldownMillisOverride(jsonObject: JsonObject): Long? {
        val explicitMillis = readLongOrNull(
            jsonObject = jsonObject,
            "cooldown_millis",
            "cooldownMillis",
            "cooldown_millis_override",
            "cooldownMillisOverride",
        )
        if (explicitMillis != null) {
            return explicitMillis.coerceAtLeast(MIN_NON_NEGATIVE_LONG)
        }

        val hoursElement = findFirstElement(jsonObject = jsonObject, "cooldown_hours", "cooldownHours")
            as? JsonPrimitive ?: return null

        val exactHoursLong = hoursElement.longOrNull
        if (exactHoursLong != null) {
            return (exactHoursLong * MILLIS_PER_HOUR).coerceAtLeast(MIN_NON_NEGATIVE_LONG)
        }
        val fractionalHours = hoursElement.doubleOrNull ?: return null
        return (fractionalHours * MILLIS_PER_HOUR).roundToLong().coerceAtLeast(MIN_NON_NEGATIVE_LONG)
    }

    private fun parseWhatsNewItems(jsonObject: JsonObject): List<String> {
        val rawElement = findFirstElement(
            jsonObject = jsonObject,
            "whats_new",
            "whatsNew",
            "whats_new_items",
            "whatsNewItems",
        ) ?: return emptyList()

        return when (rawElement) {
            is JsonArray -> rawElement.mapNotNull { element ->
                (element as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { item -> item.isNotBlank() }
            }
            is JsonPrimitive -> rawElement.contentOrNull
                ?.lines()
                ?.map { line -> line.trim() }
                ?.filter { line -> line.isNotBlank() }
                .orEmpty()
            else -> emptyList()
        }
    }

    private fun parsePolicyMode(rawMode: String): UpdatePolicyMode = when (rawMode.uppercase(Locale.ROOT)) {
        "OFF", "DISABLED", "NONE", "0" -> UpdatePolicyMode.OFF
        "OPTION", "OPTIONAL", "1" -> UpdatePolicyMode.OPTION
        "FLEXIBLE" -> UpdatePolicyMode.FLEXIBLE
        "FORCE", "2" -> UpdatePolicyMode.FORCE
        "AUTO", "" -> UpdatePolicyMode.AUTO
        else -> UpdatePolicyMode.AUTO
    }

    private fun parseDeliveryMode(rawDeliveryMode: String): UpdateDeliveryMode? =
        when (rawDeliveryMode.uppercase(Locale.ROOT)) {
            "CUSTOM_DIALOG_THEN_STORE" -> UpdateDeliveryMode.CUSTOM_DIALOG_THEN_STORE
            "PLAY_IN_APP_THEN_CUSTOM_DIALOG" -> UpdateDeliveryMode.PLAY_IN_APP_THEN_CUSTOM_DIALOG
            "PLAY_STORE_DIRECT" -> UpdateDeliveryMode.PLAY_STORE_DIRECT
            "CALLBACK_ONLY" -> UpdateDeliveryMode.CALLBACK_ONLY
            else -> null
        }

    private fun readBoolean(
        jsonObject: JsonObject,
        defaultValue: Boolean,
        vararg keys: String,
    ): Boolean {
        val primitive = findFirstElement(jsonObject, *keys) as? JsonPrimitive ?: return defaultValue
        primitive.booleanOrNull?.let { parsedBoolean -> return parsedBoolean }
        return when (primitive.contentOrNull?.trim()?.lowercase(Locale.ROOT)) {
            "1", "true" -> true
            "0", "false" -> false
            else -> defaultValue
        }
    }

    private fun readLongOrNull(jsonObject: JsonObject, vararg keys: String): Long? {
        val primitive = findFirstElement(jsonObject, *keys) as? JsonPrimitive ?: return null
        return primitive.longOrNull ?: primitive.doubleOrNull?.toLong()
    }

    private fun readIntOrNull(jsonObject: JsonObject, vararg keys: String): Int? {
        val primitive = findFirstElement(jsonObject, *keys) as? JsonPrimitive ?: return null
        return primitive.intOrNull
            ?: primitive.longOrNull?.coerceIn(Int.MIN_VALUE.toLong(), Int.MAX_VALUE.toLong())?.toInt()
    }

    private fun readTrimmedString(jsonObject: JsonObject, vararg keys: String): String {
        val primitive = findFirstElement(jsonObject, *keys) as? JsonPrimitive ?: return ""
        return primitive.contentOrNull?.trim().orEmpty()
    }

    private fun findFirstElement(jsonObject: JsonObject, vararg keys: String): JsonElement? {
        for (key in keys) {
            val candidate = jsonObject[key]
            if (candidate != null && candidate !is JsonNull) {
                return candidate
            }
        }
        return null
    }
}
