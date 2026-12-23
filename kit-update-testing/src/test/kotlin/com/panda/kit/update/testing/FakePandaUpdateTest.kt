package com.panda.kit.update.testing

import android.app.Activity
import android.content.ContextWrapper
import android.view.View
import com.panda.kit.core.PandaKitAnalytics
import com.panda.kit.core.PandaKitError
import com.panda.kit.core.PandaKitResult
import com.panda.kit.update.LocalizedUpdateText
import com.panda.kit.update.PandaUpdateCallbacks
import com.panda.kit.update.PandaUpdateDialogRenderer
import com.panda.kit.update.UpdateDeliveryMode
import com.panda.kit.update.UpdateDismissSource
import com.panda.kit.update.UpdateEvent
import com.panda.kit.update.UpdatePolicy
import com.panda.kit.update.UpdatePolicyMode
import com.panda.kit.update.UpdatePriorityMode
import com.panda.kit.update.UpdateRequirement
import com.panda.kit.update.UpdateSkipReason
import com.panda.kit.update.UpdateStoreFlowType
import com.panda.kit.update.UpdateUiActions
import com.panda.kit.update.UpdateUiState
import com.panda.kit.update.pandaUpdateConfig
import java.util.Locale
import kotlinx.coroutines.flow.StateFlow
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

public class FakePandaUpdateTest {
    private var simulatedClockMillis: Long = INITIAL_CLOCK_MILLIS
    private lateinit var fakeUpdate: FakePandaUpdate
    private lateinit var stubContext: ContextWrapper
    private lateinit var stubActivity: Activity

    @Before
    public fun setUp() {
        simulatedClockMillis = INITIAL_CLOCK_MILLIS
        fakeUpdate = FakePandaUpdate(
            installedVersionCode = INSTALLED_VERSION_CODE_10,
            nowMillisProvider = { simulatedClockMillis },
        )
        stubContext = ContextWrapper(null)
        stubActivity = Activity()
    }

    @After
    public fun tearDown() {
        PandaKitAnalytics.clearTrackers()
    }

    @Test
    public fun `applyRemoteConfig parses cooldown_hours app_launch_interval store_url newline whats_new and kill-switch`() {
        fakeUpdate.configure(
            context = stubContext,
            config = pandaUpdateConfig {
                defaultPolicy = UpdatePolicy(latestVersionName = "0.9.0", title = "Stale Default Title")
            },
        )
        val remoteJson = """
            {
                "enabled": "1",
                "latest_version_name": " 2.4.0 ",
                "mode": "OPTION",
                "show_every_n_launches": 4,
                "delivery_mode": "CUSTOM_DIALOG_THEN_STORE",
                "cooldown_hours": 1.5,
                "max_dismiss_count": 5,
                "title": " Critical Update v2.4 ",
                "description": " Includes security patches. ",
                "whats_new": "  120fps Compose rendering \n\n Battery optimizations  ",
                "update_button_text": " Upgrade Now ",
                "cancel_button_text": " Remind Later ",
                "store_url": " https://play.google.com/store/apps/details?id=com.panda.app ",
                "package_name": " com.panda.app "
            }
        """.trimIndent()

        val parsedPolicy = fakeUpdate.applyRemoteConfig(stubContext, remoteJson).getOrNull()
        assertEquals(true, parsedPolicy?.isEnabled)
        assertEquals("2.4.0", parsedPolicy?.latestVersionName)
        assertEquals(UpdatePolicyMode.OPTION, parsedPolicy?.mode)
        assertEquals(4, parsedPolicy?.appLaunchIntervalOverride)
        assertEquals(UpdateDeliveryMode.CUSTOM_DIALOG_THEN_STORE, parsedPolicy?.deliveryMode)
        assertEquals(5_400_000L, parsedPolicy?.cooldownMillisOverride)
        assertEquals(5, parsedPolicy?.maxDismissCountOverride)
        assertEquals("Critical Update v2.4", parsedPolicy?.title)
        assertEquals("Includes security patches.", parsedPolicy?.description)
        assertEquals(listOf("120fps Compose rendering", "Battery optimizations"), parsedPolicy?.whatsNewItems)
        assertEquals("Upgrade Now", parsedPolicy?.updateButtonText)
        assertEquals("Remind Later", parsedPolicy?.laterButtonText)
        assertEquals("https://play.google.com/store/apps/details?id=com.panda.app", parsedPolicy?.customStoreUrl)
        assertEquals("com.panda.app", parsedPolicy?.customPackageName)
        assertEquals(UpdateEvent.RemoteConfigApplied(parsedPolicy ?: UpdatePolicy()), fakeUpdate.recordedEvents.firstOrNull())

        assertEquals(UpdatePolicyMode.FORCE, fakeUpdate.applyRemoteConfig(stubContext, """{"update_mode": 2}""").getOrNull()?.mode)
        assertEquals(UpdatePolicyMode.OPTION, fakeUpdate.applyRemoteConfig(stubContext, """{"policy_mode": "OPTION"}""").getOrNull()?.mode)
        assertEquals(UpdatePolicyMode.OFF, fakeUpdate.applyRemoteConfig(stubContext, """{"updateMode": "OFF"}""").getOrNull()?.mode)

        val killSwitchPolicy = fakeUpdate.applyRemoteConfig(stubContext, """{"enabled": false}""").getOrNull()
        assertEquals(false, killSwitchPolicy?.isEnabled)
        assertEquals(PandaKitError.Code.INVALID_JSON, fakeUpdate.applyRemoteConfig(stubContext, "{ broken_json: ").errorOrNull()?.code)
    }

    @Test
    public fun `applyRemoteConfig parses i18n multi-language overrides normalizes locale keys and resolves via localeProvider`() {
        fakeUpdate.storeVersionCode = 20L
        var activeLocale: Locale = Locale.forLanguageTag("vi-VN")
        fakeUpdate.configure(stubContext, pandaUpdateConfig { localeProvider = { activeLocale } })

        val remoteJson = """
            {
                "mode": "OPTION",
                "title": "New Update",
                "description": "Default English description.",
                "whats_new": ["Faster startup"],
                "update_button_text": "Update Now",
                "later_button_text": "Later",
                "i18n": {
                    " VI ": {
                        "title": " Bản cập nhật mới ",
                        "message": " Tối ưu hiệu năng và sửa lỗi. ",
                        "whats_new": [" Khởi động nhanh hơn ", "", " Giao diện mượt 120fps "],
                        "update_button_text": " Cập nhật ngay ",
                        "cancel_button_text": " Để sau "
                    },
                    "zh_CN": {
                        "title": " 发现新版本 ",
                        "description": " 提升稳定性与性能体验 ",
                        "whatsNew": " 启动速度提升 \n 修复已知问题 ",
                        "updateButtonText": " 立即更新 ",
                        "laterButtonText": " 稍后再说 "
                    }
                }
            }
        """.trimIndent()

        val parsedPolicy = fakeUpdate.applyRemoteConfig(stubContext, remoteJson).getOrNull()
        assertEquals(
            mapOf(
                "vi" to LocalizedUpdateText(
                    title = "Bản cập nhật mới",
                    description = "Tối ưu hiệu năng và sửa lỗi.",
                    whatsNewItems = listOf("Khởi động nhanh hơn", "Giao diện mượt 120fps"),
                    updateButtonText = "Cập nhật ngay",
                    laterButtonText = "Để sau",
                ),
                "zh-cn" to LocalizedUpdateText(
                    title = "发现新版本",
                    description = "提升稳定性与性能体验",
                    whatsNewItems = listOf("启动速度提升", "修复已知问题"),
                    updateButtonText = "立即更新",
                    laterButtonText = "稍后再说",
                ),
            ),
            parsedPolicy?.localizedTexts,
        )

        assertEquals(PandaKitResult.Success(true), fakeUpdate.checkAndShow(stubActivity))
        assertEquals("Bản cập nhật mới", fakeUpdate.lastShownContent?.title)
        assertEquals("Tối ưu hiệu năng và sửa lỗi.", fakeUpdate.lastShownContent?.description)
        assertEquals(listOf("Khởi động nhanh hơn", "Giao diện mượt 120fps"), fakeUpdate.lastShownContent?.whatsNewItems)
        assertEquals("Cập nhật ngay", fakeUpdate.lastShownContent?.updateButtonText)
        assertEquals("Để sau", fakeUpdate.lastShownContent?.laterButtonText)
        fakeUpdate.simulateUserCancel()

        activeLocale = Locale.SIMPLIFIED_CHINESE
        assertEquals(PandaKitResult.Success(true), fakeUpdate.checkAndShow(stubActivity))
        assertEquals("发现新版本", fakeUpdate.lastShownContent?.title)
        assertEquals("立即更新", fakeUpdate.lastShownContent?.updateButtonText)
        fakeUpdate.simulateUserCancel()

        val localesAliasPolicy = fakeUpdate.applyRemoteConfig(
            stubContext,
            """{"locales": {"en_US": {"title": "US Release"}}}""",
        ).getOrNull()
        assertEquals("US Release", localesAliasPolicy?.localizedTexts?.get("en-us")?.title)
    }

    @Test
    public fun `mode OFF and UpdatePolicy disabled skip with DISABLED across string and numeric mode aliases`() {
        fakeUpdate.storeVersionCode = 25L
        val offModePayloads = listOf(
            """{"mode": "OFF"}""",
            """{"mode": "DISABLED"}""",
            """{"mode": "NONE"}""",
            """{"mode": "0"}""",
            """{"mode": 0}""",
        )
        for (rawPayload in offModePayloads) {
            assertEquals(UpdatePolicyMode.OFF, fakeUpdate.applyRemoteConfig(stubContext, rawPayload).getOrNull()?.mode)
            val evaluation = fakeUpdate.evaluateEligibility(stubContext)
            assertFalse(evaluation.shouldPrompt)
            assertEquals(UpdateRequirement.None, evaluation.requirement)
            assertEquals(UpdateSkipReason.DISABLED, evaluation.skipReason)
            assertEquals(PandaKitResult.Success(false), fakeUpdate.checkAndShow(stubActivity))
            assertEquals(0, fakeUpdate.appLaunchCount)
        }

        fakeUpdate.setPolicy(stubContext, UpdatePolicy.forceUpdate())
        fakeUpdate.setEnabled(stubContext, false)
        assertEquals(UpdateSkipReason.DISABLED, fakeUpdate.evaluateEligibility(stubContext).skipReason)
        fakeUpdate.setEnabled(stubContext, true)

        fakeUpdate.setPolicy(stubContext, UpdatePolicy.disabled())
        assertEquals(UpdateSkipReason.DISABLED, fakeUpdate.evaluateEligibility(stubContext).skipReason)
        assertEquals(PandaKitResult.Success(false), fakeUpdate.checkAndShow(stubActivity))
        assertEquals(UpdateEvent.Skipped(UpdateSkipReason.DISABLED), fakeUpdate.recordedEvents.lastOrNull())
    }

    @Test
    public fun `mode OPTION with app_launch_interval 1 closes cleanly on cancel and update click`() {
        fakeUpdate.storeVersionCode = 15L
        fakeUpdate.applyRemoteConfig(
            context = stubContext,
            remoteConfigJson = """{"mode": "OPTION", "app_launch_interval": 1}""",
        )

        assertEquals(PandaKitResult.Success(true), fakeUpdate.checkAndShow(stubActivity))
        assertEquals(UpdatePriorityMode.FLEXIBLE, fakeUpdate.lastShownPriorityMode)
        assertEquals(1, fakeUpdate.appLaunchCount)
        fakeUpdate.simulateUserCancel(dismissSource = UpdateDismissSource.LATER_BUTTON)
        assertEquals(1, fakeUpdate.readStatus(stubContext).dismissCount)

        assertEquals(PandaKitResult.Success(true), fakeUpdate.checkAndShow(stubActivity))
        assertEquals(2, fakeUpdate.appLaunchCount)
        fakeUpdate.simulateUserUpdateClick()
        assertEquals(1, fakeUpdate.openPlayStoreCallCount)

        assertEquals(PandaKitResult.Success(true), fakeUpdate.checkAndShow(stubActivity))
        assertEquals(3, fakeUpdate.appLaunchCount)
        fakeUpdate.simulateUserCancel(dismissSource = UpdateDismissSource.TOUCH_OUTSIDE)
        assertEquals(2, fakeUpdate.readStatus(stubContext).dismissCount)
    }

    @Test
    public fun `mode OPTION with app_launch_interval 3 prompts on 1st and 4th launches and resets on version bump`() {
        fakeUpdate.storeVersionCode = 15L
        fakeUpdate.applyRemoteConfig(stubContext, """{"mode": 1, "app_launch_interval": 3}""")
        assertEquals(UpdatePolicyMode.OPTION, fakeUpdate.readStatus(stubContext).activePolicy.mode)

        assertEquals(PandaKitResult.Success(true), fakeUpdate.checkAndShow(stubActivity))
        assertEquals(1, fakeUpdate.appLaunchCount)
        fakeUpdate.simulateUserCancel(dismissSource = UpdateDismissSource.LATER_BUTTON)

        for (expectedLaunch in 2..3) {
            assertEquals(PandaKitResult.Success(false), fakeUpdate.checkAndShow(stubActivity))
            assertEquals(expectedLaunch, fakeUpdate.appLaunchCount)
            assertEquals(UpdateEvent.Skipped(UpdateSkipReason.LAUNCH_INTERVAL_NOT_REACHED), fakeUpdate.recordedEvents.lastOrNull())
        }

        assertEquals(PandaKitResult.Success(true), fakeUpdate.checkAndShow(stubActivity))
        assertEquals(4, fakeUpdate.appLaunchCount)
        assertEquals(PandaKitResult.Success(false), fakeUpdate.checkAndShow(stubActivity))
        assertEquals(4, fakeUpdate.appLaunchCount)
        assertEquals(UpdateEvent.Skipped(UpdateSkipReason.DIALOG_ALREADY_SHOWING), fakeUpdate.recordedEvents.lastOrNull())
        fakeUpdate.simulateUserCancel(dismissSource = UpdateDismissSource.LATER_BUTTON)

        assertEquals(PandaKitResult.Success(false), fakeUpdate.checkAndShow(stubActivity))
        assertEquals(5, fakeUpdate.appLaunchCount)

        fakeUpdate.applyRemoteConfig(stubContext, """{"mode": "OPTIONAL", "appLaunchInterval": 3}""")
        fakeUpdate.storeVersionCode = 16L
        assertEquals(PandaKitResult.Success(true), fakeUpdate.checkAndShow(stubActivity))
        assertEquals(1, fakeUpdate.appLaunchCount)
    }

    @Test
    public fun `checkAndShow ignores the store version when the store cannot be verified`() {
        fakeUpdate.storeVersionCode = 15L
        val unverifiableConfigs = listOf(
            pandaUpdateConfig { shouldVerifyStoreAvailability = false },
            pandaUpdateConfig { customStoreUrl = "https://example.com/app" },
        )

        for (config in unverifiableConfigs) {
            fakeUpdate.configure(stubContext, config)

            assertEquals(PandaKitResult.Success(false), fakeUpdate.checkAndShow(stubActivity))
            assertEquals(UpdateEvent.Skipped(UpdateSkipReason.UP_TO_DATE), fakeUpdate.recordedEvents.lastOrNull())
        }
    }

    @Test
    public fun `resume records the store version and a withdrawn release clears it`() {
        fakeUpdate.storeVersionCode = 15L
        fakeUpdate.setPolicy(stubContext, UpdatePolicy(latestVersionName = "1.5.0", mode = UpdatePolicyMode.FORCE))

        fakeUpdate.resumePendingUpdateIfNeeded(stubActivity)
        assertEquals(
            UpdateRequirement.Required(UpdatePriorityMode.FORCE, 15L, "1.5.0"),
            fakeUpdate.evaluateEligibility(stubContext).requirement,
        )

        fakeUpdate.storeVersionCode = 0L
        fakeUpdate.resumePendingUpdateIfNeeded(stubActivity)
        assertEquals(UpdateRequirement.None, fakeUpdate.evaluateEligibility(stubContext).requirement)
    }

    @Test
    public fun `evaluateEligibility only knows the version the store already reported`() {
        fakeUpdate.storeVersionCode = 15L
        fakeUpdate.setPolicy(stubContext, UpdatePolicy(latestVersionName = "1.5.0", mode = UpdatePolicyMode.FORCE))
        assertEquals(UpdateSkipReason.UP_TO_DATE, fakeUpdate.evaluateEligibility(stubContext).skipReason)

        fakeUpdate.checkAndShow(stubActivity)

        assertEquals(
            UpdateRequirement.Required(UpdatePriorityMode.FORCE, 15L, "1.5.0"),
            fakeUpdate.evaluateEligibility(stubContext).requirement,
        )
    }

    @Test
    public fun `checkAndShow takes the target from the store and reports when it has nothing newer`() {
        fakeUpdate.setPolicy(stubContext, UpdatePolicy(mode = UpdatePolicyMode.OPTION))
        assertEquals(PandaKitResult.Success(false), fakeUpdate.checkAndShow(stubActivity))
        assertEquals(
            UpdateEvent.Skipped(UpdateSkipReason.STORE_UPDATE_UNAVAILABLE),
            fakeUpdate.recordedEvents.lastOrNull(),
        )

        fakeUpdate.storeVersionCode = 15L
        assertEquals(PandaKitResult.Success(true), fakeUpdate.checkAndShow(stubActivity))
        assertEquals(UpdateEvent.Shown(UpdatePriorityMode.FLEXIBLE, 15L), fakeUpdate.recordedEvents.lastOrNull())
    }

    @Test
    public fun `FORCE session unconditionally stays locked open across simulateUserCancel and simulateUserUpdateClick`() {
        fakeUpdate.storeVersionCode = 25L
        var cancelCallbackInvocations = 0
        val clickedPriorities = mutableListOf<UpdatePriorityMode>()
        var beforeExternalFlowCount = 0
        val storeFlowResults = mutableListOf<Pair<UpdateStoreFlowType, Boolean>>()

        fakeUpdate.configure(
            context = stubContext,
            config = pandaUpdateConfig {
                defaultPolicy = UpdatePolicy.forceUpdate(latestVersionName = "2.0.0")
                callbacks = PandaUpdateCallbacks(
                    onCancelClicked = { _, _ -> cancelCallbackInvocations += 1 },
                    onStoreFlowFinished = { flowType, isSuccess -> storeFlowResults.add(flowType to isSuccess) },
                )
                onBeforeExternalFlow = { beforeExternalFlowCount += 1 }
            },
        )

        val showResult = fakeUpdate.checkAndShow(
            activity = stubActivity,
            onUpdateClicked = { priority -> clickedPriorities.add(priority) },
            onCancelled = { cancelCallbackInvocations += 1 },
        )
        assertEquals(PandaKitResult.Success(true), showResult)
        assertEquals(UpdatePriorityMode.FORCE, fakeUpdate.lastShownPriorityMode)
        assertFalse(fakeUpdate.lastShownContent?.isCancelableOnTouchOutside ?: true)

        fakeUpdate.simulateUserCancel(dismissSource = UpdateDismissSource.BACK_PRESS)
        fakeUpdate.simulateUserCancel(dismissSource = UpdateDismissSource.TOUCH_OUTSIDE)
        fakeUpdate.simulateUserCancel(dismissSource = UpdateDismissSource.LATER_BUTTON)
        assertEquals(0, cancelCallbackInvocations)
        assertEquals(0, fakeUpdate.readStatus(stubContext).dismissCount)
        assertFalse(fakeUpdate.recordedEvents.any { event -> event is UpdateEvent.Cancelled })

        fakeUpdate.simulateUserUpdateClick()
        assertEquals(listOf(UpdatePriorityMode.FORCE), clickedPriorities)
        assertEquals(1, beforeExternalFlowCount)
        assertEquals(1, fakeUpdate.openPlayStoreCallCount)
        assertEquals(listOf(UpdateStoreFlowType.PLAY_STORE_LISTING to true), storeFlowResults)
        assertTrue(fakeUpdate.recordedEvents.contains(UpdateEvent.StoreFlowFinished(UpdateStoreFlowType.PLAY_STORE_LISTING, true)))

        assertEquals(PandaKitResult.Success(false), fakeUpdate.checkAndShow(stubActivity))
        assertEquals(UpdateEvent.Skipped(UpdateSkipReason.DIALOG_ALREADY_SHOWING), fakeUpdate.recordedEvents.lastOrNull())
        fakeUpdate.simulateUserCancel(dismissSource = UpdateDismissSource.BACK_PRESS)
        assertEquals(0, cancelCallbackInvocations)

        fakeUpdate.simulateUserUpdateClick()
        assertEquals(2, fakeUpdate.openPlayStoreCallCount)
    }

    @Test
    public fun `FLEXIBLE session enforces cooldown maxDismissCount skipCurrentLatestVersion and auto-resets on version bump`() {
        var cancelCallbackCount = 0
        fakeUpdate.configure(
            context = stubContext,
            config = pandaUpdateConfig {
                cooldownMillis = ONE_HOUR_MILLIS
                maxDismissCount = 2
                defaultPolicy = UpdatePolicy(latestVersionName = "1.5.0", mode = UpdatePolicyMode.FLEXIBLE)
                callbacks = PandaUpdateCallbacks(onCancelClicked = { _, _ -> cancelCallbackCount += 1 })
            },
        )

        fakeUpdate.storeVersionCode = 15L
        assertEquals(PandaKitResult.Success(true), fakeUpdate.checkAndShow(stubActivity))
        fakeUpdate.simulateUserCancel(dismissSource = UpdateDismissSource.LATER_BUTTON)
        assertEquals(1, cancelCallbackCount)
        assertEquals(1, fakeUpdate.readStatus(stubContext).dismissCount)

        simulatedClockMillis += THIRTY_MINUTES_MILLIS
        assertEquals(PandaKitResult.Success(false), fakeUpdate.checkAndShow(stubActivity))
        assertTrue(fakeUpdate.recordedEvents.contains(UpdateEvent.Skipped(UpdateSkipReason.COOLDOWN_ACTIVE)))

        simulatedClockMillis += ONE_HOUR_MILLIS
        assertEquals(PandaKitResult.Success(true), fakeUpdate.checkAndShow(stubActivity))
        fakeUpdate.simulateUserCancel(dismissSource = UpdateDismissSource.TOUCH_OUTSIDE)
        assertEquals(2, fakeUpdate.readStatus(stubContext).dismissCount)

        simulatedClockMillis += TWO_HOURS_MILLIS
        assertEquals(PandaKitResult.Success(false), fakeUpdate.checkAndShow(stubActivity))
        assertTrue(fakeUpdate.recordedEvents.contains(UpdateEvent.Skipped(UpdateSkipReason.MAX_DISMISS_COUNT_REACHED)))

        fakeUpdate.simulateFlexibleUpdateDownloaded()
        assertTrue(fakeUpdate.readStatus(stubContext).isFlexibleUpdateDownloaded)

        fakeUpdate.storeVersionCode = 16L
        assertEquals(PandaKitResult.Success(true), fakeUpdate.checkAndShow(stubActivity))
        assertEquals(0, fakeUpdate.readStatus(stubContext).dismissCount)
        assertEquals(1, fakeUpdate.appLaunchCount)
        assertFalse(fakeUpdate.readStatus(stubContext).isFlexibleUpdateDownloaded)
        fakeUpdate.simulateUserCancel(dismissSource = UpdateDismissSource.LATER_BUTTON)

        simulatedClockMillis += TWO_HOURS_MILLIS
        fakeUpdate.skipCurrentLatestVersion(stubContext)
        assertEquals(16L, fakeUpdate.readStatus(stubContext).skippedVersionCode)
        assertEquals(PandaKitResult.Success(false), fakeUpdate.checkAndShow(stubActivity))
        assertTrue(fakeUpdate.recordedEvents.contains(UpdateEvent.Skipped(UpdateSkipReason.VERSION_SKIPPED)))
    }

    @Test
    public fun `simulateFlexibleUpdateDownloaded and forcedError and reset maintain deterministic state`() {
        var downloadedCallbackCount = 0
        val customRenderer = object : PandaUpdateDialogRenderer {
            override fun createContentView(activity: Activity, stateFlow: StateFlow<UpdateUiState>, actions: UpdateUiActions): View = View(activity)
        }
        fakeUpdate.setDialogRenderer(customRenderer)
        assertSame(customRenderer, fakeUpdate.dialogRenderer)

        fakeUpdate.configure(
            stubContext,
            pandaUpdateConfig {
                shouldAutoCompleteFlexibleUpdate = false
                callbacks = PandaUpdateCallbacks(onFlexibleUpdateDownloaded = { downloadedCallbackCount += 1 })
            },
        )
        fakeUpdate.simulateFlexibleUpdateDownloaded()
        assertTrue(fakeUpdate.readStatus(stubContext).isFlexibleUpdateDownloaded)
        assertEquals(1, downloadedCallbackCount)
        assertEquals(0, fakeUpdate.completeFlexibleUpdateCallCount)
        assertEquals(PandaKitResult.Success(true), fakeUpdate.resumePendingUpdateIfNeeded(stubActivity))
        assertEquals(PandaKitResult.Success(Unit), fakeUpdate.completeFlexibleUpdate(stubContext))
        assertEquals(1, fakeUpdate.completeFlexibleUpdateCallCount)
        assertFalse(fakeUpdate.readStatus(stubContext).isFlexibleUpdateDownloaded)

        fakeUpdate.configure(stubContext, pandaUpdateConfig { shouldAutoCompleteFlexibleUpdate = true })
        fakeUpdate.simulateFlexibleUpdateDownloaded()
        assertEquals(2, fakeUpdate.completeFlexibleUpdateCallCount)

        fakeUpdate.appLaunchCount = 5
        fakeUpdate.setEnabled(stubContext, false)
        fakeUpdate.resetState(stubContext)
        assertEquals(0, fakeUpdate.appLaunchCount)
        assertTrue(fakeUpdate.readStatus(stubContext).isEnabled)

        val simulatedFailure = PandaKitError(PandaKitError.Code.STORAGE_ERROR, "Simulated Play Core failure")
        fakeUpdate.forcedError = simulatedFailure
        assertEquals(simulatedFailure, fakeUpdate.applyRemoteConfig(stubContext, """{"latest_version_code":20}""").errorOrNull())
        assertEquals(simulatedFailure, fakeUpdate.checkAndShow(stubActivity).errorOrNull())
        assertEquals(simulatedFailure, fakeUpdate.showDialog(stubActivity).errorOrNull())
        assertEquals(simulatedFailure, fakeUpdate.resumePendingUpdateIfNeeded(stubActivity).errorOrNull())
        assertEquals(simulatedFailure, fakeUpdate.completeFlexibleUpdate(stubContext).errorOrNull())
        assertEquals(simulatedFailure, fakeUpdate.openPlayStoreListing(stubContext).errorOrNull())

        fakeUpdate.reset()
        assertNull(fakeUpdate.configuredConfig)
        assertNull(fakeUpdate.dialogRenderer)
        assertNull(fakeUpdate.forcedError)
        assertNull(fakeUpdate.lastShownContent)
        assertNull(fakeUpdate.lastShownPriorityMode)
        assertEquals(0, fakeUpdate.appLaunchCount)
        assertTrue(fakeUpdate.recordedEvents.isEmpty())
        assertEquals(PandaKitResult.Success(Unit), fakeUpdate.openPlayStoreListing(stubContext))
        assertEquals(1, fakeUpdate.openPlayStoreCallCount)
    }

    @Test
    public fun `FakePandaUpdate emits PandaKitAnalytics events matching UpdateAnalyticsTracker and respects isAnalyticsEnabled`() {
        fakeUpdate.storeVersionCode = 20L
        val trackedEvents = mutableListOf<Pair<String, Map<String, Any>>>()
        PandaKitAnalytics.setTracker { eventName, params ->
            trackedEvents.add(eventName to params)
        }

        fakeUpdate.configure(
            context = stubContext,
            config = pandaUpdateConfig {
                analyticsEventPrefix = "custom_upd"
                shouldAutoCompleteFlexibleUpdate = false
            },
        )

        fakeUpdate.applyRemoteConfig(
            stubContext,
            """{"mode": "OPTION", "app_launch_interval": 1}""",
        )
        fakeUpdate.checkAndShow(stubActivity)
        fakeUpdate.simulateUserUpdateClick()

        fakeUpdate.checkAndShow(stubActivity)
        fakeUpdate.simulateUserCancel(UpdateDismissSource.LATER_BUTTON)

        fakeUpdate.simulateFlexibleUpdateDownloaded()
        fakeUpdate.completeFlexibleUpdate(stubContext)
        fakeUpdate.skipCurrentLatestVersion(stubContext)
        fakeUpdate.checkAndShow(stubActivity)

        fakeUpdate.forcedError = PandaKitError(PandaKitError.Code.STORAGE_ERROR, "Store failure")
        fakeUpdate.openPlayStoreListing(stubContext)

        assertEquals(
            listOf(
                "custom_upd_remote_config_applied",
                "custom_upd_dialog_shown",
                "custom_upd_cta_click",
                "custom_upd_store_result",
                "custom_upd_dialog_shown",
                "custom_upd_cancel_click",
                "custom_upd_flexible_downloaded",
                "custom_upd_flexible_complete",
                "custom_upd_version_skipped",
                "custom_upd_skipped",
                "custom_upd_error",
            ),
            trackedEvents.map { it.first },
        )
        assertEquals("flexible", trackedEvents[1].second["priority_mode"])
        assertEquals(true, trackedEvents[2].second["routed_to_store"])
        assertEquals("play_store_listing", trackedEvents[3].second["flow_type"])
        assertEquals("later_button", trackedEvents[5].second["dismiss_source"])
        assertEquals(true, trackedEvents[7].second["is_success"])
        assertEquals(20L, trackedEvents[8].second["latest_version_code"])
        assertEquals("version_skipped", trackedEvents[9].second["reason"])
        assertEquals("storage_error", trackedEvents[10].second["error_code"])

        trackedEvents.clear()
        fakeUpdate.forcedError = null
        fakeUpdate.configure(
            context = stubContext,
            config = pandaUpdateConfig { isAnalyticsEnabled = false },
        )
        fakeUpdate.applyRemoteConfig(stubContext, """{"latest_version_code": 25}""")
        fakeUpdate.checkAndShow(stubActivity)
        fakeUpdate.simulateUserUpdateClick()
        assertTrue(trackedEvents.isEmpty())
    }

    private companion object {
        private const val INSTALLED_VERSION_CODE_10: Long = 10L
        private const val INITIAL_CLOCK_MILLIS: Long = 1_750_000_000_000L
        private const val THIRTY_MINUTES_MILLIS: Long = 30L * 60L * 1_000L
        private const val ONE_HOUR_MILLIS: Long = 60L * 60L * 1_000L
        private const val TWO_HOURS_MILLIS: Long = 2L * ONE_HOUR_MILLIS
    }
}
