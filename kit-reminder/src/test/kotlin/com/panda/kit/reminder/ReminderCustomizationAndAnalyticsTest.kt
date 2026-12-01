package com.panda.kit.reminder

import android.content.ContextWrapper
import android.content.Intent
import android.content.SharedPreferences
import androidx.activity.ComponentActivity
import com.panda.kit.core.PandaKitAnalytics
import com.panda.kit.core.PandaKitError
import com.panda.kit.reminder.internal.PersistedReminderConfig
import com.panda.kit.reminder.internal.ReminderInternalContract
import com.panda.kit.reminder.internal.ReminderStore
import kotlinx.coroutines.flow.StateFlow
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class ReminderCustomizationAndAnalyticsTest {
    private lateinit var memoryPreferences: InMemorySharedPreferences
    private lateinit var store: ReminderStore
    private val trackedEvents: MutableList<Pair<String, Map<String, Any>>> = mutableListOf()

    @Before
    fun setUp() {
        ReminderStore.resetVolatileOverridesForTesting()
        PandaKitAnalytics.clearTrackers()
        trackedEvents.clear()
        PandaKitAnalytics.setTracker { eventName, params ->
            trackedEvents.add(eventName to params)
        }
        memoryPreferences = InMemorySharedPreferences()
        store = ReminderStore(
            context = ContextWrapper(null),
            customPreferences = memoryPreferences,
        )
    }

    @After
    fun tearDown() {
        PandaKitAnalytics.clearTrackers()
        ReminderStore.resetVolatileOverridesForTesting()
    }

    @Test
    fun `setFullscreenRenderer stores and clears renderer in ReminderInternalContract`() {
        val fakeRenderer = object : PandaReminderFullscreenRenderer {
            override fun render(
                activity: ComponentActivity,
                initialModel: ReminderUiModel,
                modelFlow: StateFlow<ReminderUiModel>,
                actions: ReminderUiActions,
            ) = Unit
        }

        assertNull(ReminderInternalContract.fullscreenRendererRef.get())

        PandaReminder.setFullscreenRenderer(fakeRenderer)
        assertSame(fakeRenderer, ReminderInternalContract.fullscreenRendererRef.get())

        PandaReminder.setFullscreenRenderer(null)
        assertNull(ReminderInternalContract.fullscreenRendererRef.get())
    }

    @Test
    fun `store persists customFullscreenLayoutResId analytics flags and updates activeRuntimeConfig`() {
        val customBinder = PandaReminderXmlBinder { _, _, _ -> }
        val customIntentFactory = PandaReminderIntentFactory { _, _ -> Intent("ACTION_DEEP_LINK") }
        val customConfig = pandaReminderConfig {
            customFullscreenLayoutResId = 42_001
            isAnalyticsEnabled = false
            analyticsEventPrefix = "host_lock_reminder"
            xmlBinder = customBinder
            intentFactory = customIntentFactory
            style = PandaReminderStyle(
                cardBackgroundColor = 0xFF112233.toInt(),
                ctaTextColor = 0xFFFFFFFF.toInt(),
            )
        }

        store.saveConfigImmediate(customConfig)

        val runtimeSnapshot = ReminderInternalContract.activeRuntimeConfig.get()
        assertSame(customBinder, runtimeSnapshot.xmlBinder)
        assertSame(customIntentFactory, runtimeSnapshot.intentFactory)
        assertEquals(0xFF112233.toInt(), runtimeSnapshot.style.cardBackgroundColor)

        val flushedConfig = store.flushLatestVolatileConfig()
        assertEquals(42_001, flushedConfig.customFullscreenLayoutResId)
        assertFalse(flushedConfig.isAnalyticsEnabled)
        assertEquals("host_lock_reminder", flushedConfig.analyticsEventPrefix)

        // Simulate process death by clearing volatile in-memory state and reading solely from SharedPreferences.
        ReminderStore.resetVolatileOverridesForTesting()
        val coldBootStore = ReminderStore(
            context = ContextWrapper(null),
            customPreferences = memoryPreferences,
        )
        val restoredConfig = coldBootStore.readConfig()

        assertEquals(42_001, restoredConfig.customFullscreenLayoutResId)
        assertFalse(restoredConfig.isAnalyticsEnabled)
        assertEquals("host_lock_reminder", restoredConfig.analyticsEventPrefix)
        assertEquals(0xFF112233.toInt(), restoredConfig.style.cardBackgroundColor)
        assertEquals(0xFFFFFFFF.toInt(), restoredConfig.style.ctaTextColor)
    }

    @Test
    fun `trackReminderAnalytics emits prefixed events when enabled and suppresses when disabled`() {
        val enabledConfig = PersistedReminderConfig(
            isAnalyticsEnabled = true,
            analyticsEventPrefix = "custom_rem",
        )
        ReminderInternalContract.trackReminderAnalytics(
            persistedConfig = enabledConfig,
            suffix = ReminderInternalContract.ANALYTICS_SUFFIX_SCHEDULED,
            params = mapOf(
                ReminderInternalContract.PARAM_SCHEDULE_ID to 108,
                ReminderInternalContract.PARAM_TRIGGER_AT_MS to 1_700_000_000_000L,
                ReminderInternalContract.PARAM_SOURCE to ReminderInternalContract.SOURCE_LOCAL,
            ),
        )
        ReminderInternalContract.trackReminderAnalytics(
            persistedConfig = enabledConfig,
            suffix = ReminderInternalContract.ANALYTICS_SUFFIX_CTA_CLICK,
            params = mapOf(
                ReminderInternalContract.PARAM_SCHEDULE_ID to 108,
                ReminderInternalContract.PARAM_EVENT to "vip_promo",
                ReminderInternalContract.PARAM_CONTENT_LOCK_TYPE to "vip_promo",
                ReminderInternalContract.PARAM_UI_MODE to "custom_renderer",
            ),
        )

        assertEquals(2, trackedEvents.size)
        assertEquals("custom_rem_scheduled", trackedEvents[0].first)
        assertEquals(108, trackedEvents[0].second["schedule_id"])
        assertEquals("local", trackedEvents[0].second["source"])

        assertEquals("custom_rem_cta_click", trackedEvents[1].first)
        assertEquals("vip_promo", trackedEvents[1].second["content_lock_type"])
        assertEquals("custom_renderer", trackedEvents[1].second["ui_mode"])

        val disabledConfig = enabledConfig.copy(isAnalyticsEnabled = false)
        ReminderInternalContract.trackReminderAnalytics(
            persistedConfig = disabledConfig,
            suffix = ReminderInternalContract.ANALYTICS_SUFFIX_DISMISS_CLICK,
            params = mapOf("dismiss_source" to "close_button"),
        )
        assertEquals(2, trackedEvents.size)
    }

    @Test
    fun `blank analytics prefix falls back to default panda_reminder prefix`() {
        val blankPrefixConfig = pandaReminderConfig {
            isAnalyticsEnabled = true
            analyticsEventPrefix = "   "
        }
        assertEquals(PandaReminderConfig.DEFAULT_ANALYTICS_PREFIX, blankPrefixConfig.analyticsEventPrefix)

        store.saveConfigImmediate(blankPrefixConfig)
        val persistedConfig = store.flushLatestVolatileConfig()
        ReminderInternalContract.trackReminderAnalytics(
            persistedConfig = persistedConfig,
            suffix = ReminderInternalContract.ANALYTICS_SUFFIX_SKIPPED_CAP,
            params = mapOf(
                ReminderInternalContract.PARAM_DISPLAYED_TODAY to 3,
                ReminderInternalContract.PARAM_MAX_PER_DAY to 3,
            ),
        )

        assertTrue(trackedEvents.isNotEmpty())
        assertEquals("panda_reminder_skipped_cap", trackedEvents[0].first)
        assertEquals(3, trackedEvents[0].second["displayed_today"])
        assertEquals(3, trackedEvents[0].second["max_per_day"])
    }

    @Test
    fun `trackReminderError emits error event with code and message and respects enabled flag`() {
        val error = PandaKitError(
            code = PandaKitError.Code.SCHEDULE_ERROR,
            message = "AlarmManager failed",
        )
        val enabledConfig = PersistedReminderConfig(
            isAnalyticsEnabled = true,
            analyticsEventPrefix = "custom_rem",
        )
        ReminderInternalContract.trackReminderError(
            persistedConfig = enabledConfig,
            error = error,
        )

        assertEquals(1, trackedEvents.size)
        assertEquals("custom_rem_error", trackedEvents[0].first)
        assertEquals("SCHEDULE_ERROR", trackedEvents[0].second[ReminderInternalContract.PARAM_ERROR_CODE])
        assertEquals("AlarmManager failed", trackedEvents[0].second[ReminderInternalContract.PARAM_ERROR_MESSAGE])

        ReminderInternalContract.trackReminderError(
            persistedConfig = enabledConfig.copy(isAnalyticsEnabled = false),
            error = error,
        )
        assertEquals(1, trackedEvents.size)
    }

    @Test
    fun `new ReminderInternalContract analytics constants match expected wire names`() {
        assertEquals("remote_config_applied", ReminderInternalContract.ANALYTICS_SUFFIX_REMOTE_CONFIG_APPLIED)
        assertEquals("cancelled", ReminderInternalContract.ANALYTICS_SUFFIX_CANCELLED)
        assertEquals("notification_open", ReminderInternalContract.ANALYTICS_SUFFIX_NOTIFICATION_OPEN)
        assertEquals("skipped_permission", ReminderInternalContract.ANALYTICS_SUFFIX_SKIPPED_PERMISSION)
        assertEquals("error", ReminderInternalContract.ANALYTICS_SUFFIX_ERROR)
        assertEquals("is_enabled", ReminderInternalContract.PARAM_IS_ENABLED)
        assertEquals("interval_min", ReminderInternalContract.PARAM_INTERVAL_MIN)
        assertEquals("content_count", ReminderInternalContract.PARAM_CONTENT_COUNT)
        assertEquals("reason", ReminderInternalContract.PARAM_REASON)
        assertEquals("scope", ReminderInternalContract.PARAM_SCOPE)
        assertEquals("error_code", ReminderInternalContract.PARAM_ERROR_CODE)
        assertEquals("message", ReminderInternalContract.PARAM_ERROR_MESSAGE)
    }

    @Test
    fun `consumeLaunchPayload tracks notification_open when payload is from reminder`() {
        ReminderInternalContract.activeRuntimeConfig.set(
            pandaReminderConfig {
                isAnalyticsEnabled = true
                analyticsEventPrefix = "host_rem"
            },
        )
        val extras = HashMap<String, Any?>()
        val launchIntent = object : Intent() {
            override fun putExtra(name: String?, value: Boolean): Intent {
                if (name != null) extras[name] = value
                return this
            }

            override fun putExtra(name: String?, value: Int): Intent {
                if (name != null) extras[name] = value
                return this
            }

            override fun putExtra(name: String?, value: String?): Intent {
                if (name != null) extras[name] = value
                return this
            }

            override fun getBooleanExtra(name: String?, defaultValue: Boolean): Boolean =
                (extras[name] as? Boolean) ?: defaultValue

            override fun getIntExtra(name: String?, defaultValue: Int): Int =
                (extras[name] as? Int) ?: defaultValue

            override fun getStringExtra(name: String?): String? =
                extras[name] as? String

            override fun removeExtra(name: String?) {
                extras.remove(name)
            }
        }.apply {
            putExtra(ReminderIntentKeys.EXTRA_FROM_REMINDER, true)
            putExtra(ReminderIntentKeys.EXTRA_SCHEDULE_ID, 777)
            putExtra(ReminderIntentKeys.EXTRA_EVENT, "evening_check")
        }

        val consumed = PandaReminder.consumeLaunchPayload(launchIntent)
        assertEquals(
            ReminderLaunchPayload(
                isFromReminder = true,
                event = "evening_check",
                scheduleId = 777,
            ),
            consumed,
        )
        assertEquals(1, trackedEvents.size)
        assertEquals("host_rem_notification_open", trackedEvents[0].first)
        assertEquals(777, trackedEvents[0].second["schedule_id"])
        assertEquals("evening_check", trackedEvents[0].second["event"])
    }

    private class InMemorySharedPreferences : SharedPreferences {
        private val entries: MutableMap<String, Any?> = LinkedHashMap()

        override fun getAll(): MutableMap<String, *> = LinkedHashMap(entries)

        override fun getString(key: String?, defValue: String?): String? =
            (entries[key] as? String) ?: defValue

        @Suppress("UNCHECKED_CAST")
        override fun getStringSet(key: String?, defValues: MutableSet<String>?): MutableSet<String>? =
            (entries[key] as? Set<String>)?.toMutableSet() ?: defValues

        override fun getInt(key: String?, defValue: Int): Int =
            (entries[key] as? Int) ?: defValue

        override fun getLong(key: String?, defValue: Long): Long =
            (entries[key] as? Long) ?: defValue

        override fun getFloat(key: String?, defValue: Float): Float =
            (entries[key] as? Float) ?: defValue

        override fun getBoolean(key: String?, defValue: Boolean): Boolean =
            (entries[key] as? Boolean) ?: defValue

        override fun contains(key: String?): Boolean = entries.containsKey(key)

        override fun edit(): SharedPreferences.Editor = EditorImpl(entries)

        override fun registerOnSharedPreferenceChangeListener(
            listener: SharedPreferences.OnSharedPreferenceChangeListener?,
        ) = Unit

        override fun unregisterOnSharedPreferenceChangeListener(
            listener: SharedPreferences.OnSharedPreferenceChangeListener?,
        ) = Unit

        private class EditorImpl(
            private val targetMap: MutableMap<String, Any?>,
        ) : SharedPreferences.Editor {
            private val stagedUpdates: MutableMap<String, Any?> = LinkedHashMap()
            private val removedKeys: MutableSet<String> = LinkedHashSet()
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
                if (key != null) removedKeys.add(key)
            }

            override fun clear(): SharedPreferences.Editor = apply {
                shouldClearAll = true
            }

            override fun commit(): Boolean {
                apply()
                return true
            }

            override fun apply() {
                if (shouldClearAll) {
                    targetMap.clear()
                }
                removedKeys.forEach { key -> targetMap.remove(key) }
                stagedUpdates.forEach { (key, value) ->
                    if (value == null) {
                        targetMap.remove(key)
                    } else {
                        targetMap[key] = value
                    }
                }
            }
        }
    }
}
