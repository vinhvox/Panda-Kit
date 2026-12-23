package com.panda.kit.update

import android.content.SharedPreferences
import com.panda.kit.core.PandaKitAnalytics
import com.panda.kit.core.PandaKitError
import com.panda.kit.update.internal.UpdateAnalyticsTracker
import com.panda.kit.update.internal.UpdateStore
import com.panda.kit.update.ui.UpdateDialogPalette
import com.panda.kit.update.ui.UpdateDialogThemeStyler
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

public class UpdateStoreAndAnalyticsTest {

    private data class RecordedAnalyticsEvent(
        val eventName: String,
        val params: Map<String, Any>,
    )

    private val recordedEvents: MutableList<RecordedAnalyticsEvent> = mutableListOf()

    @Before
    public fun setUp() {
        recordedEvents.clear()
        PandaKitAnalytics.setTracker { eventName, params ->
            recordedEvents.add(RecordedAnalyticsEvent(eventName = eventName, params = params))
        }
    }

    @After
    public fun tearDown() {
        PandaKitAnalytics.clearTrackers()
        PandaUpdate.setDialogRenderer(null)
    }

    @Test
    public fun `a simulated version resets counters but is never stored as a play report`() {
        val store = UpdateStore(customPreferences = InMemorySharedPreferences())
        store.recordCancelled()

        store.trackTargetVersion(versionCode = 999L, isSimulated = true)

        assertEquals(0L, store.readStoreReportedVersionCode())
        assertEquals(0, store.readStatus().dismissCount)
    }

    @Test
    public fun `version tracked by 0_1_0 from remote config is not treated as a play report`() {
        val preferences = InMemorySharedPreferences()
        preferences.edit().putLong(UpdateStore.KEY_LAST_TRACKED_TARGET_VERSION_CODE, 99L).apply()

        assertEquals(0L, UpdateStore(customPreferences = preferences).readStoreReportedVersionCode())
    }

    @Test
    public fun `a withdrawn release clears the report without resetting the counters on resume`() {
        val store = UpdateStore(customPreferences = InMemorySharedPreferences())
        store.trackTargetVersion(versionCode = 12L)
        store.recordCancelled()

        store.clearStoreReportedVersion()
        assertEquals(0L, store.readStoreReportedVersionCode())

        store.trackTargetVersion(versionCode = 12L)
        assertEquals(12L, store.readStoreReportedVersionCode())
        assertEquals(1, store.readStatus().dismissCount)
    }

    @Test
    public fun `store resets dismiss count when play offers a newer release`() {
        val store = UpdateStore(customPreferences = InMemorySharedPreferences())
        store.trackTargetVersion(versionCode = 10L)
        store.recordCancelled()

        store.trackTargetVersion(versionCode = 10L)
        assertEquals(1, store.readStatus().dismissCount)

        store.trackTargetVersion(versionCode = 11L)
        assertEquals(0, store.readStatus().dismissCount)
        assertEquals(11L, store.readStoreReportedVersionCode())
    }

    @Test
    public fun `a lower play version still counts as a different release`() {
        val store = UpdateStore(customPreferences = InMemorySharedPreferences())
        store.trackTargetVersion(versionCode = 50L)
        store.recordCancelled()

        store.trackTargetVersion(versionCode = 49L)

        assertEquals(49L, store.readStoreReportedVersionCode())
        assertEquals(0, store.readStatus().dismissCount)
    }

    @Test
    public fun `store persists fields and falls back to defaultPolicy until remote policy is saved`() {
        val preferences = InMemorySharedPreferences()
        val store = UpdateStore(customPreferences = preferences)
        val defaultPolicy = UpdatePolicy(latestVersionName = "1.0.0")
        store.updateConfig(config = PandaUpdateConfig(defaultPolicy = defaultPolicy))

        val initialStatus = store.readStatus(installedVersionCodeOverride = 8L)
        assertTrue(initialStatus.isEnabled)
        assertEquals(8L, initialStatus.installedVersionCode)
        assertEquals(defaultPolicy, initialStatus.activePolicy)
        assertEquals(0, initialStatus.appLaunchCount)
        assertEquals(0, initialStatus.dismissCount)
        assertEquals(0L, initialStatus.skippedVersionCode)
        assertEquals(0L, initialStatus.lastShownAtMillis)
        assertFalse(initialStatus.isFlexibleUpdateDownloaded)

        assertEquals(1, store.recordAppLaunch())
        assertEquals(2, store.recordAppLaunch())
        store.recordShown(nowMillis = 55_000L)
        store.recordCancelled()
        store.skipVersion(versionCode = 10L)
        store.setFlexibleUpdateDownloaded(isDownloaded = true)
        store.setEnabled(isEnabled = false)

        val updatedStatus = store.readStatus(installedVersionCodeOverride = 8L)
        assertFalse(updatedStatus.isEnabled)
        assertEquals(2, updatedStatus.appLaunchCount)
        assertEquals(1, updatedStatus.dismissCount)
        assertEquals(10L, updatedStatus.skippedVersionCode)
        assertEquals(55_000L, updatedStatus.lastShownAtMillis)
        assertTrue(updatedStatus.isFlexibleUpdateDownloaded)

        store.resetState()
        val resetStatus = store.readStatus(installedVersionCodeOverride = 8L)
        assertTrue(resetStatus.isEnabled)
        assertEquals(0, resetStatus.appLaunchCount)
        assertEquals(0, resetStatus.dismissCount)
        assertEquals(0L, resetStatus.skippedVersionCode)
        assertEquals(0L, resetStatus.lastShownAtMillis)
        assertFalse(resetStatus.isFlexibleUpdateDownloaded)
        assertEquals(defaultPolicy, resetStatus.activePolicy)
    }

    @Test
    public fun `saving a policy keeps the counters and a newer play release resets them`() {
        val store = UpdateStore(customPreferences = InMemorySharedPreferences())
        store.trackTargetVersion(versionCode = 10L)
        assertEquals(1, store.recordAppLaunch())
        assertEquals(1, store.recordCancelled())
        store.setFlexibleUpdateDownloaded(isDownloaded = true)

        store.savePolicy(policy = UpdatePolicy(title = "Updated Copy"))
        val savedStatus = store.readStatus()
        assertEquals(1, savedStatus.appLaunchCount)
        assertEquals(1, savedStatus.dismissCount)
        assertTrue(savedStatus.isFlexibleUpdateDownloaded)
        assertEquals("Updated Copy", savedStatus.activePolicy.title)

        store.trackTargetVersion(versionCode = 12L)
        val newerReleaseStatus = store.readStatus()
        assertEquals(0, newerReleaseStatus.appLaunchCount)
        assertEquals(0, newerReleaseStatus.dismissCount)
        assertFalse(newerReleaseStatus.isFlexibleUpdateDownloaded)
    }

    @Test
    public fun `UpdateAnalyticsTracker tracks all update events with custom prefix and notifies listeners`() {
        val receivedEvents = mutableListOf<UpdateEvent>()
        var storeCallbackInvocation: Pair<UpdateStoreFlowType, Boolean>? = null
        val config = pandaUpdateConfig {
            analyticsEventPrefix = "host_update"
            callbacks = PandaUpdateCallbacks(
                onStoreFlowFinished = { flowType, isSuccess ->
                    storeCallbackInvocation = flowType to isSuccess
                },
            )
            onEvent { event ->
                receivedEvents.add(event)
            }
        }
        val policy = UpdatePolicy(
            isEnabled = true,
            mode = UpdatePolicyMode.FORCE,
            appLaunchIntervalOverride = 3,
        )

        UpdateAnalyticsTracker.trackRemoteConfigApplied(config = config, policy = policy)
        UpdateAnalyticsTracker.trackDialogShown(
            config = config,
            priorityMode = UpdatePriorityMode.FORCE,
            latestVersionCode = 20L,
            installedVersionCode = 12L,
            uiMode = UpdateAnalyticsTracker.UI_MODE_DEFAULT_XML,
        )
        UpdateAnalyticsTracker.trackCtaClick(
            config = config,
            priorityMode = UpdatePriorityMode.FORCE,
            deliveryMode = UpdateDeliveryMode.CUSTOM_DIALOG_THEN_STORE,
            isRoutedToStore = true,
            uiMode = UpdateAnalyticsTracker.UI_MODE_DEFAULT_XML,
        )
        UpdateAnalyticsTracker.trackCancelClick(
            config = config,
            dismissSource = UpdateDismissSource.LATER_BUTTON,
            dismissCount = 1,
            latestVersionCode = 20L,
            uiMode = UpdateAnalyticsTracker.UI_MODE_COMPOSE_RENDERER,
        )
        UpdateAnalyticsTracker.trackSkipped(
            config = config,
            reason = UpdateSkipReason.COOLDOWN_ACTIVE,
        )
        UpdateAnalyticsTracker.notifyStoreFlowFinished(
            config = config,
            flowType = UpdateStoreFlowType.PLAY_IN_APP_IMMEDIATE,
            isSuccess = true,
        )
        UpdateAnalyticsTracker.trackFlexibleDownloaded(
            config = config,
            latestVersionCode = 20L,
        )

        assertEquals(7, recordedEvents.size)

        val remoteConfigEvent = requireNotNull(recordedEvents.getOrNull(0))
        assertEquals("host_update_remote_config_applied", remoteConfigEvent.eventName)
        assertEquals(true, remoteConfigEvent.params["is_enabled"])
        assertEquals("force", remoteConfigEvent.params["mode"])
        assertEquals(3, remoteConfigEvent.params["app_launch_interval"])

        val shownEvent = requireNotNull(recordedEvents.getOrNull(1))
        assertEquals("host_update_dialog_shown", shownEvent.eventName)
        assertEquals("force", shownEvent.params["priority_mode"])
        assertEquals(20L, shownEvent.params["latest_version_code"])
        assertEquals(12L, shownEvent.params["installed_version_code"])
        assertEquals("default_xml", shownEvent.params["ui_mode"])

        val ctaEvent = requireNotNull(recordedEvents.getOrNull(2))
        assertEquals("host_update_cta_click", ctaEvent.eventName)
        assertEquals("force", ctaEvent.params["priority_mode"])
        assertEquals("custom_dialog_then_store", ctaEvent.params["delivery_mode"])
        assertEquals(true, ctaEvent.params["routed_to_store"])

        val cancelEvent = requireNotNull(recordedEvents.getOrNull(3))
        assertEquals("host_update_cancel_click", cancelEvent.eventName)
        assertEquals("later_button", cancelEvent.params["dismiss_source"])
        assertEquals(1, cancelEvent.params["dismiss_count"])
        assertEquals(20L, cancelEvent.params["latest_version_code"])

        val skippedEvent = requireNotNull(recordedEvents.getOrNull(4))
        assertEquals("host_update_skipped", skippedEvent.eventName)
        assertEquals("cooldown_active", skippedEvent.params["reason"])

        val storeResultEvent = requireNotNull(recordedEvents.getOrNull(5))
        assertEquals("host_update_store_result", storeResultEvent.eventName)
        assertEquals("play_in_app_immediate", storeResultEvent.params["flow_type"])
        assertEquals(true, storeResultEvent.params["is_success"])
        assertEquals(UpdateStoreFlowType.PLAY_IN_APP_IMMEDIATE to true, storeCallbackInvocation)
        assertEquals(
            listOf(UpdateEvent.StoreFlowFinished(UpdateStoreFlowType.PLAY_IN_APP_IMMEDIATE, true)),
            receivedEvents,
        )

        val flexibleDownloadedEvent = requireNotNull(recordedEvents.getOrNull(6))
        assertEquals("host_update_flexible_downloaded", flexibleDownloadedEvent.eventName)
        assertEquals(20L, flexibleDownloadedEvent.params["latest_version_code"])
    }

    @Test
    public fun `UpdateAnalyticsTracker tracks flexible_complete version_skipped in_app_fallback and error events`() {
        val config = pandaUpdateConfig {
            analyticsEventPrefix = "host_update"
        }
        val error = PandaKitError(
            code = PandaKitError.Code.INVALID_JSON,
            message = "Malformed policy JSON",
        )

        UpdateAnalyticsTracker.trackFlexibleComplete(config = config, isSuccess = true)
        UpdateAnalyticsTracker.trackVersionSkipped(config = config, latestVersionCode = 42L)
        UpdateAnalyticsTracker.trackInAppFallback(config = config, priorityMode = UpdatePriorityMode.FORCE)
        UpdateAnalyticsTracker.trackError(config = config, error = error)

        assertEquals(4, recordedEvents.size)

        assertEquals("host_update_flexible_complete", recordedEvents[0].eventName)
        assertEquals(true, recordedEvents[0].params["is_success"])

        assertEquals("host_update_version_skipped", recordedEvents[1].eventName)
        assertEquals(42L, recordedEvents[1].params["latest_version_code"])

        assertEquals("host_update_in_app_fallback", recordedEvents[2].eventName)
        assertEquals("force", recordedEvents[2].params["priority_mode"])

        assertEquals("host_update_error", recordedEvents[3].eventName)
        assertEquals("invalid_json", recordedEvents[3].params["error_code"])
        assertEquals("Malformed policy JSON", recordedEvents[3].params["message"])
    }

    @Test
    public fun `UpdateAnalyticsTracker suppresses analytics when disabled and isolates callback crashes`() {
        val disabledConfig = pandaUpdateConfig {
            isAnalyticsEnabled = false
        }
        UpdateAnalyticsTracker.trackSkipped(disabledConfig, UpdateSkipReason.UP_TO_DATE)
        assertTrue(recordedEvents.isEmpty())

        val didConsume = UpdateAnalyticsTracker.invokeBooleanCallbackSafely("onUpdateClicked") {
            throw IllegalStateException("Host callback failure")
        }
        assertFalse(didConsume)
    }

    @Test
    public fun `UpdateDialogThemeStyler merges styles and formats bullets cleanly`() {
        val basePalette = UpdateDialogPalette(
            surfaceColor = 1,
            borderColor = 2,
            logoFrameColor = 3,
            badgeBgColor = 4,
            badgeTextColor = 5,
            textPrimaryColor = 6,
            textSecondaryColor = 7,
            versionTextColor = 8,
            whatsNewBgColor = 9,
            whatsNewTextColor = 10,
            primaryCtaBgColor = 11,
            primaryCtaTextColor = 12,
            secondaryBtnBgColor = 13,
            secondaryBtnTextColor = 14,
            primaryRippleColor = 15,
            secondaryRippleColor = 16,
            badgeIconResId = 100,
        )
        val mergedStyle = UpdateDialogThemeStyler.mergeStyles(
            baseStyle = PandaUpdateStyle(dialogSurfaceColor = 99, primaryButtonColor = 77),
            overrideStyle = PandaUpdateStyle(primaryButtonColor = 88, badgeIconResId = 200),
        )
        val styledPalette = UpdateDialogThemeStyler.applyStyleOverlay(basePalette, mergedStyle)

        assertEquals(99, styledPalette.surfaceColor)
        assertEquals(88, styledPalette.primaryCtaBgColor)
        assertEquals(200, styledPalette.badgeIconResId)
        assertEquals(
            "• Faster startup\n• Material 3 polish",
            UpdateDialogThemeStyler.formatWhatsNewBullets(listOf(" Faster startup ", "", "Material 3 polish")),
        )
    }

    private class InMemorySharedPreferences : SharedPreferences {
        private val lock: Any = Any()
        private val entries: MutableMap<String, Any?> = LinkedHashMap()

        override fun getAll(): MutableMap<String, *> = synchronized(lock) {
            LinkedHashMap(entries)
        }

        override fun getString(key: String?, defValue: String?): String? = synchronized(lock) {
            (entries[key] as? String) ?: defValue
        }

        override fun getStringSet(
            key: String?,
            defValues: MutableSet<String>?,
        ): MutableSet<String>? = synchronized(lock) {
            @Suppress("UNCHECKED_CAST")
            (entries[key] as? Set<String>)?.toMutableSet() ?: defValues
        }

        override fun getInt(key: String?, defValue: Int): Int = synchronized(lock) {
            (entries[key] as? Int) ?: defValue
        }

        override fun getLong(key: String?, defValue: Long): Long = synchronized(lock) {
            (entries[key] as? Long) ?: defValue
        }

        override fun getFloat(key: String?, defValue: Float): Float = synchronized(lock) {
            (entries[key] as? Float) ?: defValue
        }

        override fun getBoolean(key: String?, defValue: Boolean): Boolean = synchronized(lock) {
            (entries[key] as? Boolean) ?: defValue
        }

        override fun contains(key: String?): Boolean = synchronized(lock) {
            entries.containsKey(key)
        }

        override fun edit(): SharedPreferences.Editor = EditorImpl()

        override fun registerOnSharedPreferenceChangeListener(
            listener: SharedPreferences.OnSharedPreferenceChangeListener?,
        ) = Unit

        override fun unregisterOnSharedPreferenceChangeListener(
            listener: SharedPreferences.OnSharedPreferenceChangeListener?,
        ) = Unit

        private inner class EditorImpl : SharedPreferences.Editor {
            private val stagedUpdates: MutableMap<String, Any?> = LinkedHashMap()
            private var shouldClearAll: Boolean = false

            override fun putString(key: String?, value: String?): SharedPreferences.Editor = apply {
                if (key != null) stagedUpdates[key] = value
            }

            override fun putStringSet(
                key: String?,
                values: MutableSet<String>?,
            ): SharedPreferences.Editor = apply {
                if (key != null) stagedUpdates[key] = values?.toSet()
            }

            override fun putInt(key: String?, value: Int): SharedPreferences.Editor = apply {
                if (key != null) stagedUpdates[key] = value
            }

            override fun putLong(key: String?, value: Long): SharedPreferences.Editor = apply {
                if (key != null) stagedUpdates[key] = value
            }

            override fun putFloat(key: String?, value: Float): SharedPreferences.Editor = apply {
                if (key != null) stagedUpdates[key] = value
            }

            override fun putBoolean(key: String?, value: Boolean): SharedPreferences.Editor = apply {
                if (key != null) stagedUpdates[key] = value
            }

            override fun remove(key: String?): SharedPreferences.Editor = apply {
                if (key != null) stagedUpdates[key] = REMOVED_SENTINEL
            }

            override fun clear(): SharedPreferences.Editor = apply {
                shouldClearAll = true
            }

            override fun commit(): Boolean {
                applyChanges()
                return true
            }

            override fun apply() {
                applyChanges()
            }

            private fun applyChanges() {
                synchronized(lock) {
                    if (shouldClearAll) {
                        entries.clear()
                    }
                    for ((key, value) in stagedUpdates) {
                        if (value === REMOVED_SENTINEL || value == null) {
                            entries.remove(key)
                        } else {
                            entries[key] = value
                        }
                    }
                }
            }
        }

        private companion object {
            private val REMOVED_SENTINEL: Any = Any()
        }
    }
}
