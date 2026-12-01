package com.panda.kit.update

import com.panda.kit.core.PandaKitError
import com.panda.kit.core.PandaKitResult
import com.panda.kit.update.internal.UpdatePolicyCodec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

public class UpdatePolicyCodecTest {

    @Test
    public fun `decodes snake_case remote config json with whats_new array and cooldown_hours`() {
        val rawJson = """
            {
                "enabled": true,
                "min_supported_version_code": 120,
                "latest_version_code": 145,
                "latest_version_name": " 2.4.5 ",
                "mode": "flexible",
                "delivery_mode": "play_in_app_then_custom_dialog",
                "cooldown_hours": 12,
                "max_dismiss_count": 4,
                "title": " Big Speed Boost ",
                "message": " Faster startup and lower memory usage. ",
                "whats_new": ["  Fast scan  ", "", "Android 16 support"],
                "update_button_text": " Upgrade ",
                "cancel_button_text": " Remind Later ",
                "store_url": " https://example.com/store ",
                "package_name": " com.panda.sample ",
                "unknown_extra_field": 999
            }
        """.trimIndent()

        val result = UpdatePolicyCodec.decodePolicy(rawJson)
        assertTrue(result.isSuccess)
        val policy = requireNotNull(result.getOrNull())

        assertTrue(policy.isEnabled)
        assertEquals(120L, policy.minSupportedVersionCode)
        assertEquals(145L, policy.latestVersionCode)
        assertEquals("2.4.5", policy.latestVersionName)
        assertEquals(UpdatePolicyMode.FLEXIBLE, policy.mode)
        assertEquals(UpdateDeliveryMode.PLAY_IN_APP_THEN_CUSTOM_DIALOG, policy.deliveryMode)
        assertEquals(12L * 60L * 60L * 1_000L, policy.cooldownMillisOverride)
        assertEquals(4, policy.maxDismissCountOverride)
        assertEquals("Big Speed Boost", policy.title)
        assertEquals("Faster startup and lower memory usage.", policy.description)
        assertEquals(listOf("Fast scan", "Android 16 support"), policy.whatsNewItems)
        assertEquals("Upgrade", policy.updateButtonText)
        assertEquals("Remind Later", policy.laterButtonText)
        assertEquals("https://example.com/store", policy.customStoreUrl)
        assertEquals("com.panda.sample", policy.customPackageName)
    }

    @Test
    public fun `decodes camelCase remote config json with newline whatsNew string and clamps negatives`() {
        val rawJson = """
            {
                "isEnabled": false,
                "minSupportedVersionCode": -10,
                "latestVersionCode": 200,
                "latestVersionName": "3.0.0",
                "mode": "FORCE",
                "deliveryMode": "CUSTOM_DIALOG_THEN_STORE",
                "cooldownMillis": 90000,
                "maxDismissCount": -2,
                "title": "Critical Security Update",
                "description": "Please update immediately.",
                "whatsNew": "  Patch CVE-123 \n\n  Offline sync fix  \n ",
                "updateButtonText": "Update Now",
                "laterButtonText": "Later",
                "customStoreUrl": "market://details?id=com.panda.pro",
                "customPackageName": "com.panda.pro"
            }
        """.trimIndent()

        val result = UpdatePolicyCodec.decodePolicy(rawJson)
        val policy = requireNotNull(result.getOrNull())

        assertFalse(policy.isEnabled)
        assertEquals(0L, policy.minSupportedVersionCode)
        assertEquals(200L, policy.latestVersionCode)
        assertEquals("3.0.0", policy.latestVersionName)
        assertEquals(UpdatePolicyMode.FORCE, policy.mode)
        assertEquals(UpdateDeliveryMode.CUSTOM_DIALOG_THEN_STORE, policy.deliveryMode)
        assertEquals(90_000L, policy.cooldownMillisOverride)
        assertEquals(0, policy.maxDismissCountOverride)
        assertEquals(listOf("Patch CVE-123", "Offline sync fix"), policy.whatsNewItems)
        assertEquals("market://details?id=com.panda.pro", policy.customStoreUrl)
        assertEquals("com.panda.pro", policy.customPackageName)
    }

    @Test
    public fun `returns INVALID_JSON failure on blank malformed or array json without crashing`() {
        val blankResult = UpdatePolicyCodec.decodePolicy("   ")
        assertTrue(blankResult is PandaKitResult.Failure)
        assertEquals(PandaKitError.Code.INVALID_JSON, blankResult.errorOrNull()?.code)

        val malformedResult = UpdatePolicyCodec.decodePolicy("{ broken_json: [1, 2 ")
        assertTrue(malformedResult is PandaKitResult.Failure)
        assertEquals(PandaKitError.Code.INVALID_JSON, malformedResult.errorOrNull()?.code)

        val arrayRootResult = UpdatePolicyCodec.decodePolicy("""["not", "an", "object"]""")
        assertTrue(arrayRootResult is PandaKitResult.Failure)
        assertEquals(PandaKitError.Code.INVALID_JSON, arrayRootResult.errorOrNull()?.code)
    }

    @Test
    public fun `decodes string and numeric policy modes plus appLaunchInterval aliases`() {
        val modeExpectations = listOf(
            """{"mode":"OFF"}""" to UpdatePolicyMode.OFF,
            """{"mode":"disabled"}""" to UpdatePolicyMode.OFF,
            """{"mode":"NONE"}""" to UpdatePolicyMode.OFF,
            """{"mode":"0"}""" to UpdatePolicyMode.OFF,
            """{"mode":0}""" to UpdatePolicyMode.OFF,
            """{"mode":"OPTION"}""" to UpdatePolicyMode.OPTION,
            """{"mode":"optional"}""" to UpdatePolicyMode.OPTION,
            """{"mode":"1"}""" to UpdatePolicyMode.OPTION,
            """{"mode":1}""" to UpdatePolicyMode.OPTION,
            """{"mode":"FLEXIBLE"}""" to UpdatePolicyMode.FLEXIBLE,
            """{"mode":"FORCE"}""" to UpdatePolicyMode.FORCE,
            """{"mode":"2"}""" to UpdatePolicyMode.FORCE,
            """{"mode":2}""" to UpdatePolicyMode.FORCE,
            """{"update_mode":"OPTION"}""" to UpdatePolicyMode.OPTION,
            """{"updateMode":"FORCE"}""" to UpdatePolicyMode.FORCE,
            """{"policy_mode":"OFF"}""" to UpdatePolicyMode.OFF,
            """{"policyMode":"FLEXIBLE"}""" to UpdatePolicyMode.FLEXIBLE,
            """{"mode":"AUTO"}""" to UpdatePolicyMode.AUTO,
            """{"mode":""}""" to UpdatePolicyMode.AUTO,
        )

        for ((rawJson, expectedMode) in modeExpectations) {
            val decoded = requireNotNull(UpdatePolicyCodec.decodePolicy(rawJson).getOrNull())
            assertEquals(expectedMode, decoded.mode)
        }

        val intervalAliasPayloads = listOf(
            """{"app_launch_interval": 3}""" to 3,
            """{"appLaunchInterval": 4}""" to 4,
            """{"show_every_n_launches": 5}""" to 5,
            """{"showEveryNLaunches": 6}""" to 6,
            """{"launch_interval": 2}""" to 2,
            """{"app_launch_interval_override": 7}""" to 7,
            """{"appLaunchIntervalOverride": 8}""" to 8,
            """{"launchInterval": 0}""" to 1,
            """{"app_launch_interval": -5}""" to 1,
        )

        for ((rawJson, expectedInterval) in intervalAliasPayloads) {
            val decoded = requireNotNull(UpdatePolicyCodec.decodePolicy(rawJson).getOrNull())
            assertEquals(expectedInterval, decoded.appLaunchIntervalOverride)
        }

        val shorthandVersionDecoded = requireNotNull(
            UpdatePolicyCodec.decodePolicy(
                """{"minVersionCode": 110, "versionCode": 130, "versionName": "1.3.0"}""",
            ).getOrNull(),
        )
        assertEquals(110L, shorthandVersionDecoded.minSupportedVersionCode)
        assertEquals(130L, shorthandVersionDecoded.latestVersionCode)
        assertEquals("1.3.0", shorthandVersionDecoded.latestVersionName)
    }

    @Test
    public fun `round-trips policy through encodePolicy and decodePolicy`() {
        val originalPolicy = UpdatePolicy(
            isEnabled = true,
            minSupportedVersionCode = 50L,
            latestVersionCode = 75L,
            latestVersionName = "1.7.5",
            mode = UpdatePolicyMode.OPTION,
            appLaunchIntervalOverride = 3,
            deliveryMode = UpdateDeliveryMode.PLAY_STORE_DIRECT,
            cooldownMillisOverride = 3_600_000L,
            maxDismissCountOverride = 2,
            title = "Release 1.7.5",
            description = "Stability improvements",
            whatsNewItems = listOf("Dark mode polish", "Faster export"),
            updateButtonText = "Get Update",
            laterButtonText = "Not Now",
            localizedTexts = mapOf(
                "vi" to LocalizedUpdateText(
                    title = "Bản cập nhật 1.7.5",
                    description = "Tăng độ ổn định và hiệu năng",
                    whatsNewItems = listOf("Giao diện tối mới", "Xuất tệp nhanh hơn"),
                    updateButtonText = "Cập nhật ngay",
                    laterButtonText = "Để sau",
                ),
                "zh-cn" to LocalizedUpdateText(
                    title = "1.7.5 版本更新",
                    description = "稳定性与性能优化",
                    whatsNewItems = listOf("深色模式优化"),
                    updateButtonText = "立即更新",
                    laterButtonText = "稍后",
                ),
            ),
            customStoreUrl = "https://play.google.com/store/apps/details?id=com.panda.app",
            customPackageName = "com.panda.app",
        )

        val encodedJson = UpdatePolicyCodec.encodePolicy(originalPolicy)
        val decodedPolicy = UpdatePolicyCodec.decodePolicy(encodedJson).getOrNull()

        assertEquals(originalPolicy, decodedPolicy)

        val minimalPolicy = UpdatePolicy()
        val decodedMinimal = UpdatePolicyCodec.decodePolicy(UpdatePolicyCodec.encodePolicy(minimalPolicy)).getOrNull()
        assertEquals(minimalPolicy, decodedMinimal)
        assertNull(decodedMinimal?.appLaunchIntervalOverride)
        assertNull(decodedMinimal?.deliveryMode)
        assertNull(decodedMinimal?.cooldownMillisOverride)
        assertNull(decodedMinimal?.maxDismissCountOverride)
        assertTrue(decodedMinimal?.localizedTexts?.isEmpty() == true)
    }

    @Test
    public fun `decodes i18n and locales aliases and resolves localized text across vi zh-CN in-id and default`() {
        val rawJson = """
            {
                "mode": "OPTION",
                "latest_version_code": 300,
                "i18n": {
                    " VI ": {
                        "title": " Đã có bản mới ",
                        "message": " Nhanh hơn và mượt hơn ",
                        "whats_new": [" Tối ưu RAM ", ""],
                        "update_button_text": " Cập nhật ngay ",
                        "cancel_button_text": " Để sau "
                    },
                    "zh_CN": {
                        "title": "发现新版本",
                        "description": "性能提升",
                        "whatsNew": ["启动加速"],
                        "updateButtonText": "立即更新",
                        "laterButtonText": "稍后再说"
                    },
                    "zh_TW": {
                        "title": "發現新版本",
                        "description": "效能提升"
                    },
                    "id": {
                        "title": "Pembaruan Tersedia",
                        "description": "Peningkatan stabilitas"
                    },
                    "default": {
                        "title": "Default Update Title",
                        "description": "Default Update Description"
                    }
                }
            }
        """.trimIndent()

        val policy = requireNotNull(UpdatePolicyCodec.decodePolicy(rawJson).getOrNull())
        assertEquals(5, policy.localizedTexts.size)

        val vietnameseMatch = UpdatePolicyCodec.resolveLocalizedPolicyText(
            policy = policy,
            locale = Locale.forLanguageTag("vi-VN"),
        )
        assertEquals("Đã có bản mới", vietnameseMatch?.title)
        assertEquals("Nhanh hơn và mượt hơn", vietnameseMatch?.description)
        assertEquals(listOf("Tối ưu RAM"), vietnameseMatch?.whatsNewItems)
        assertEquals("Cập nhật ngay", vietnameseMatch?.updateButtonText)
        assertEquals("Để sau", vietnameseMatch?.laterButtonText)

        val simplifiedChineseMatch = UpdatePolicyCodec.resolveLocalizedPolicyText(
            policy = policy,
            locale = Locale.SIMPLIFIED_CHINESE,
        )
        assertEquals("发现新版本", simplifiedChineseMatch?.title)

        val traditionalChineseMatch = UpdatePolicyCodec.resolveLocalizedPolicyText(
            policy = policy,
            locale = Locale.TRADITIONAL_CHINESE,
        )
        assertEquals("發現新版本", traditionalChineseMatch?.title)

        // Both legacy "in" and modern "id" Indonesian locales must match "id" (and vice-versa)
        val indonesianFromLegacyLocale = UpdatePolicyCodec.resolveLocalizedPolicyText(
            policy = policy,
            locale = Locale("in", "ID"),
        )
        assertEquals("Pembaruan Tersedia", indonesianFromLegacyLocale?.title)

        val policyWithLegacyInKey = UpdatePolicy(
            localizedTexts = mapOf(
                "in" to LocalizedUpdateText(title = "Pembaruan dari kode IN"),
            ),
        )
        val indonesianFromModernLocale = UpdatePolicyCodec.resolveLocalizedPolicyText(
            policy = policyWithLegacyInKey,
            locale = Locale.forLanguageTag("id-ID"),
        )
        assertEquals("Pembaruan dari kode IN", indonesianFromModernLocale?.title)

        // Unmatched locale falls back to "default" entry when present
        val germanFallbackMatch = UpdatePolicyCodec.resolveLocalizedPolicyText(
            policy = policy,
            locale = Locale.GERMANY,
        )
        assertEquals("Default Update Title", germanFallbackMatch?.title)

        // Unmatched locale returns null when "default" is absent
        assertNull(
            UpdatePolicyCodec.resolveLocalizedPolicyText(
                policy = policyWithLegacyInKey,
                locale = Locale.GERMANY,
            ),
        )

        // Verify "localized_texts" alias and sanitizePolicy normalization
        val localizedTextsAliasDecoded = requireNotNull(
            UpdatePolicyCodec.decodePolicy(
                """{"localized_texts": {"pt_BR": {"title": "Nova versão"}}}""",
            ).getOrNull(),
        )
        assertEquals(
            "Nova versão",
            UpdatePolicyCodec.resolveLocalizedPolicyText(
                policy = localizedTextsAliasDecoded,
                locale = Locale("pt", "BR"),
            )?.title,
        )
    }
}
