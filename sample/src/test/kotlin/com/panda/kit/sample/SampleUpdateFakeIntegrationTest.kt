package com.panda.kit.sample

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import com.panda.kit.core.PandaKitResult
import com.panda.kit.update.LocalizedUpdateText
import com.panda.kit.update.PandaUpdateController
import com.panda.kit.update.UpdateDismissSource
import com.panda.kit.update.UpdateEvent
import com.panda.kit.update.UpdatePolicy
import com.panda.kit.update.UpdatePolicyMode
import com.panda.kit.update.UpdatePriorityMode
import com.panda.kit.update.UpdateSkipReason
import com.panda.kit.update.pandaUpdateConfig
import com.panda.kit.update.testing.FakePandaUpdate
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class SampleUpdateFakeIntegrationTest {
    private var currentTestMillis: Long = INITIAL_TEST_EPOCH_MILLIS
    private var selectedLanguage: SampleAppLanguage = SampleAppLanguage.VI
    private lateinit var fakeUpdate: FakePandaUpdate
    private lateinit var hostContext: ContextWrapper
    private lateinit var hostActivity: Activity
    private lateinit var updateCoordinator: HostAppUpdateCoordinator

    @Before
    fun setUp() {
        currentTestMillis = INITIAL_TEST_EPOCH_MILLIS
        selectedLanguage = SampleAppLanguage.VI
        fakeUpdate = FakePandaUpdate(
            installedVersionCode = INSTALLED_APP_VERSION_CODE,
            nowMillisProvider = { currentTestMillis },
        )
        hostContext = ContextWrapper(null)
        hostActivity = Activity()
        updateCoordinator = HostAppUpdateCoordinator(
            context = hostContext,
            updateController = fakeUpdate,
        )
    }

    @Test
    fun `updateCoordinator cycles option update every 3 app launches and closes cleanly on cancel or store click`() {
        var appOpenSkipCount = 0
        updateCoordinator.configureUpdateSdk(
            localeProvider = { Locale.forLanguageTag(selectedLanguage.tag) },
            onPauseAppOpenAd = { appOpenSkipCount += 1 },
        )

        val optionPolicyResult = updateCoordinator.syncRemoteUpdatePolicy(SAMPLE_OPTION_INTERVAL_3_JSON)
        assertTrue(optionPolicyResult.isSuccess)
        val activePolicy = fakeUpdate.readStatus(hostContext).activePolicy
        assertEquals(UpdatePolicyMode.OPTION, activePolicy.mode)
        assertEquals(OPTION_LAUNCH_INTERVAL, activePolicy.appLaunchIntervalOverride)
        assertEquals(REMOTE_TARGET_VERSION_CODE, activePolicy.latestVersionCode)
        assertEquals("", activePolicy.title)
        assertEquals("", activePolicy.description)
        assertEquals(setOf("vi", "en", "es", "ja"), activePolicy.localizedTexts.keys)

        // Launch #1 -> Shown immediately; OPTION dialog closes cleanly on Later click so user continues using App
        assertEquals(PandaKitResult.Success(true), updateCoordinator.checkAndPromptIfNeeded(activity = hostActivity))
        assertEquals(1, fakeUpdate.readStatus(hostContext).appLaunchCount)
        assertEquals(
            UpdateSkipReason.DIALOG_ALREADY_SHOWING,
            fakeUpdate.evaluateEligibility(context = hostContext).skipReason,
        )
        fakeUpdate.simulateUserCancel(dismissSource = UpdateDismissSource.LATER_BUTTON)
        assertEquals(1, fakeUpdate.readStatus(hostContext).dismissCount)
        assertNotEquals(
            UpdateSkipReason.DIALOG_ALREADY_SHOWING,
            fakeUpdate.evaluateEligibility(context = hostContext).skipReason,
        )

        // Launch #2 & #3 -> Skipped (LAUNCH_INTERVAL_NOT_REACHED)
        assertEquals(PandaKitResult.Success(false), updateCoordinator.checkAndPromptIfNeeded(activity = hostActivity))
        assertEquals(2, fakeUpdate.readStatus(hostContext).appLaunchCount)
        assertTrue(
            fakeUpdate.recordedEvents.contains(
                UpdateEvent.Skipped(UpdateSkipReason.LAUNCH_INTERVAL_NOT_REACHED),
            ),
        )
        assertEquals(PandaKitResult.Success(false), updateCoordinator.checkAndPromptIfNeeded(activity = hostActivity))
        assertEquals(3, fakeUpdate.readStatus(hostContext).appLaunchCount)

        // Launch #4 -> Shown again; clicking Update in OPTION mode routes to Store AND closes dialog cleanly
        assertEquals(PandaKitResult.Success(true), updateCoordinator.checkAndPromptIfNeeded(activity = hostActivity))
        assertEquals(4, fakeUpdate.readStatus(hostContext).appLaunchCount)

        fakeUpdate.simulateUserUpdateClick()
        assertEquals(1, appOpenSkipCount)
        assertEquals(1, fakeUpdate.openPlayStoreCallCount)
        assertNotEquals(
            UpdateSkipReason.DIALOG_ALREADY_SHOWING,
            fakeUpdate.evaluateEligibility(context = hostContext).skipReason,
        )
        assertTrue(
            fakeUpdate.recordedEvents.any { event ->
                event is UpdateEvent.UpdateClicked && event.priorityMode == UpdatePriorityMode.FLEXIBLE
            },
        )

        fakeUpdate.simulateFlexibleUpdateDownloaded()
        assertTrue(fakeUpdate.recordedEvents.contains(UpdateEvent.FlexibleUpdateDownloaded))
    }

    @Test
    fun `updateCoordinator disables prompts when mode is OFF and keeps FORCE dialog unconditionally locked`() {
        var appOpenSkipCount = 0
        updateCoordinator.configureUpdateSdk(
            localeProvider = { Locale.forLanguageTag(selectedLanguage.tag) },
            onPauseAppOpenAd = { appOpenSkipCount += 1 },
        )

        // 1. Mode = OFF disables update completely
        val offPolicyResult = updateCoordinator.syncRemoteUpdatePolicy(SAMPLE_OFF_UPDATE_JSON)
        assertTrue(offPolicyResult.isSuccess)
        assertEquals(UpdatePolicyMode.OFF, fakeUpdate.readStatus(hostContext).activePolicy.mode)
        assertEquals(PandaKitResult.Success(false), updateCoordinator.checkAndPromptIfNeeded(activity = hostActivity))
        assertTrue(
            fakeUpdate.recordedEvents.contains(UpdateEvent.Skipped(UpdateSkipReason.DISABLED)),
        )

        // 2. Mode = FORCE shows non-cancelable hard gate with zero English text overrides
        val forcePolicyResult = updateCoordinator.syncRemoteUpdatePolicy(SAMPLE_FORCE_UPDATE_JSON)
        assertTrue(forcePolicyResult.isSuccess)
        val forcePolicy = fakeUpdate.readStatus(hostContext).activePolicy
        assertEquals("", forcePolicy.title)
        assertEquals("", forcePolicy.description)
        assertTrue(fakeUpdate.evaluateEligibility(context = hostContext).shouldPrompt)

        assertEquals(PandaKitResult.Success(true), updateCoordinator.checkAndPromptIfNeeded(activity = hostActivity))
        assertTrue(
            fakeUpdate.recordedEvents.contains(
                UpdateEvent.Shown(
                    priorityMode = UpdatePriorityMode.FORCE,
                    targetVersionCode = REMOTE_TARGET_VERSION_CODE,
                ),
            ),
        )

        // Back press and outside touch are strictly blocked in FORCE mode
        fakeUpdate.simulateUserCancel(dismissSource = UpdateDismissSource.BACK_PRESS)
        fakeUpdate.simulateUserCancel(dismissSource = UpdateDismissSource.TOUCH_OUTSIDE)
        assertEquals(0, fakeUpdate.readStatus(hostContext).dismissCount)
        assertEquals(
            UpdateSkipReason.DIALOG_ALREADY_SHOWING,
            fakeUpdate.evaluateEligibility(context = hostContext).skipReason,
        )

        // Clicking Update in FORCE mode opens Play Store while keeping the FORCE dialog strictly locked open!
        fakeUpdate.simulateUserUpdateClick()
        assertEquals(1, appOpenSkipCount)
        assertEquals(1, fakeUpdate.openPlayStoreCallCount)
        assertTrue(
            fakeUpdate.recordedEvents.contains(
                UpdateEvent.UpdateClicked(
                    priorityMode = UpdatePriorityMode.FORCE,
                    isRoutedToStore = true,
                ),
            ),
        )
        assertEquals(
            UpdateSkipReason.DIALOG_ALREADY_SHOWING,
            fakeUpdate.evaluateEligibility(context = hostContext).skipReason,
        )
        assertEquals(PandaKitResult.Success(false), updateCoordinator.checkAndPromptIfNeeded(activity = hostActivity))
    }

    @Test
    fun `updateCoordinator parses multi-language i18n JSON and syncs host app localeProvider`() {
        updateCoordinator.configureUpdateSdk(
            localeProvider = { Locale.forLanguageTag(selectedLanguage.tag) },
            onPauseAppOpenAd = {},
        )

        val multiLanguageJson = """
            {
              "mode": "OPTION",
              "latest_version_code": 99,
              "latest_version_name": "2.5.0",
              "i18n": {
                "vi": {
                  "title": "Đã có bản cập nhật 2.5.0",
                  "description": "Tối ưu tốc độ và tiết kiệm pin vượt trội.",
                  "whats_new": ["Tăng tốc khởi động 40%"],
                  "update_button_text": "Cập nhật ngay",
                  "later_button_text": "Để sau"
                },
                "ja": {
                  "title": "バージョン 2.5.0 が利用可能です",
                  "description": "パフォーマンスと省電力性を大幅に改善しました。",
                  "whats_new": ["起動速度を40%向上"],
                  "update_button_text": "今すぐ更新",
                  "later_button_text": "あとで"
                }
              }
            }
        """.trimIndent()

        val parseResult = updateCoordinator.syncRemoteUpdatePolicy(multiLanguageJson)
        assertTrue(parseResult.isSuccess)

        val activePolicy = fakeUpdate.readStatus(hostContext).activePolicy
        assertEquals(
            LocalizedUpdateText(
                title = "Đã có bản cập nhật 2.5.0",
                description = "Tối ưu tốc độ và tiết kiệm pin vượt trội.",
                whatsNewItems = listOf("Tăng tốc khởi động 40%"),
                updateButtonText = "Cập nhật ngay",
                laterButtonText = "Để sau",
            ),
            activePolicy.localizedTexts["vi"],
        )
        assertEquals(
            LocalizedUpdateText(
                title = "バージョン 2.5.0 が利用可能です",
                description = "パフォーマンスと省電力性を大幅に改善しました。",
                whatsNewItems = listOf("起動速度を40%向上"),
                updateButtonText = "今すぐ更新",
                laterButtonText = "あとで",
            ),
            activePolicy.localizedTexts["ja"],
        )

        assertEquals("vi", fakeUpdate.configuredConfig?.localeProvider?.invoke(hostContext)?.language)
        selectedLanguage = SampleAppLanguage.JA
        assertEquals("ja", fakeUpdate.configuredConfig?.localeProvider?.invoke(hostContext)?.language)
    }

    @Test
    fun `updateCoordinator respects explicit cooldown_hours when configured in remote JSON`() {
        updateCoordinator.configureUpdateSdk(
            localeProvider = { Locale.forLanguageTag(selectedLanguage.tag) },
            onPauseAppOpenAd = {},
        )

        assertTrue(updateCoordinator.syncRemoteUpdatePolicy(SAMPLE_FLEXIBLE_UPDATE_JSON).isSuccess)
        assertEquals(PandaKitResult.Success(true), updateCoordinator.checkAndPromptIfNeeded(activity = hostActivity))
        fakeUpdate.simulateUserCancel(dismissSource = UpdateDismissSource.LATER_BUTTON)

        assertEquals(PandaKitResult.Success(false), updateCoordinator.checkAndPromptIfNeeded(activity = hostActivity))
        assertTrue(fakeUpdate.recordedEvents.contains(UpdateEvent.Skipped(UpdateSkipReason.COOLDOWN_ACTIVE)))

        currentTestMillis += TWENTY_FIVE_HOURS_MILLIS
        assertEquals(PandaKitResult.Success(true), updateCoordinator.checkAndPromptIfNeeded(activity = hostActivity))
    }

    private class HostAppUpdateCoordinator(
        private val context: Context,
        private val updateController: PandaUpdateController,
    ) {
        fun configureUpdateSdk(
            localeProvider: (Context) -> Locale?,
            onPauseAppOpenAd: () -> Unit,
        ) {
            updateController.configure(
                context = context,
                config = pandaUpdateConfig {
                    this.localeProvider = localeProvider
                    onBeforeExternalFlow = onPauseAppOpenAd
                },
            )
        }

        fun syncRemoteUpdatePolicy(remoteConfigJson: String): PandaKitResult<UpdatePolicy> =
            updateController.applyRemoteConfig(
                context = context,
                remoteConfigJson = remoteConfigJson,
            )

        fun checkAndPromptIfNeeded(activity: Activity): PandaKitResult<Boolean> =
            updateController.checkAndShow(activity = activity)
    }

    private companion object {
        private const val INSTALLED_APP_VERSION_CODE: Long = 10L
        private const val REMOTE_TARGET_VERSION_CODE: Long = 99L
        private const val OPTION_LAUNCH_INTERVAL: Int = 3
        private const val INITIAL_TEST_EPOCH_MILLIS: Long = 1_700_000_000_000L
        private const val TWENTY_FIVE_HOURS_MILLIS: Long = 25L * 60L * 60L * 1_000L
    }
}
