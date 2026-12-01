package com.panda.kit.permission

import android.app.Activity
import android.content.ContextWrapper
import android.content.SharedPreferences
import android.view.View
import com.panda.kit.core.PandaKit
import com.panda.kit.core.PandaKitAnalytics
import com.panda.kit.core.PandaKitBrandColors
import com.panda.kit.core.PandaKitError
import com.panda.kit.core.PandaKitEventTracker
import com.panda.kit.permission.internal.PermissionAnalyticsTracker
import com.panda.kit.permission.internal.PermissionStore
import kotlinx.coroutines.flow.StateFlow
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.Locale

public class PermissionKitTest {

    @Before
    public fun setUp() {
        PandaKit.reset()
        PandaPermission.resetState(ContextWrapper(null))
    }

    @After
    public fun tearDown() {
        PandaPermission.resetState(ContextWrapper(null))
        PandaKit.reset()
    }

    @Test
    public fun `pandaPermissionConfig DSL applies values and clamps minimums`() {
        val context = ContextWrapper(null)
        val accentColor = 0xFF10B981.toInt()
        val capturedEvents = mutableListOf<PermissionEvent>()

        val config = pandaPermissionConfig {
            themeMode = PermissionThemeMode.DARK
            defaultDisclosurePolicy = DisclosurePolicy.ALWAYS
            isAutoReturnFromSettingsEnabled = false
            autoReturnPollIntervalMillis = 10L
            autoReturnMaxDurationMillis = 200L
            analyticsEventPrefix = "   "
            languageTag { "vi-VN" }
            brandColor(accentColor)
            onEvent { event -> capturedEvents += event }
        }

        assertEquals(PermissionThemeMode.DARK, config.themeMode)
        assertEquals(DisclosurePolicy.ALWAYS, config.defaultDisclosurePolicy)
        assertFalse(config.isAutoReturnFromSettingsEnabled)
        assertEquals(100L, config.autoReturnPollIntervalMillis)
        assertEquals(1_000L, config.autoReturnMaxDurationMillis)
        assertEquals(PandaPermissionConfig.DEFAULT_ANALYTICS_PREFIX, config.analyticsEventPrefix)
        assertEquals(Locale.forLanguageTag("vi-VN"), config.localeProvider?.invoke(context))
        assertEquals(PandaPermissionStyle.brand(accentColor), config.style)
        assertNotNull(config.listener)

        val sampleEvent = PermissionEvent.SettingsOpened(PandaPermissionType.SystemOverlay)
        config.listener?.onEvent(sampleEvent)
        assertEquals(listOf(sampleEvent), capturedEvents)
    }

    @Test
    public fun `PandaPermissionStyle brand derives border badge and button contrast colors`() {
        val lightAccent = 0xFFFDE047.toInt()
        val style = PandaPermissionStyle.brand(lightAccent)

        assertEquals(PandaKitBrandColors.withAlpha(lightAccent, 0x4D), style.dialogBorderColor)
        assertEquals(PandaKitBrandColors.withAlpha(lightAccent, 0x24), style.badgeBackgroundColor)
        assertEquals(lightAccent, style.badgeTextColor)
        assertEquals(lightAccent, style.primaryButtonColor)
        assertEquals(PandaKitBrandColors.contrastTextOn(lightAccent), style.primaryButtonTextColor)
    }

    @Test
    public fun `PermissionResult computed flags reflect all PermissionStatus variants`() {
        val granted = PermissionResult(PandaPermissionType.Camera, PermissionStatus.GRANTED)
        assertTrue(granted.isGranted)
        assertTrue(granted.isFullGrant)
        assertFalse(granted.isPartialGrant)
        assertFalse(granted.isPermanentlyDenied)

        val partial = PermissionResult(PandaPermissionType.MediaVisual, PermissionStatus.PARTIAL_GRANTED)
        assertTrue(partial.isGranted)
        assertFalse(partial.isFullGrant)
        assertTrue(partial.isPartialGrant)
        assertFalse(partial.isPermanentlyDenied)

        val denied = PermissionResult(PandaPermissionType.RecordAudio, PermissionStatus.DENIED)
        assertFalse(denied.isGranted)
        assertFalse(denied.isFullGrant)
        assertFalse(denied.isPartialGrant)
        assertFalse(denied.isPermanentlyDenied)

        val permDenied = PermissionResult(PandaPermissionType.FineLocation, PermissionStatus.PERMANENTLY_DENIED)
        assertFalse(permDenied.isGranted)
        assertFalse(permDenied.isFullGrant)
        assertFalse(permDenied.isPartialGrant)
        assertTrue(permDenied.isPermanentlyDenied)
    }

    @Test
    public fun `MultiPermissionResult summarizes granted and denied permissions`() {
        val allGranted = MultiPermissionResult(
            results = mapOf(
                PandaPermissionType.Camera to PermissionResult(
                    PandaPermissionType.Camera,
                    PermissionStatus.GRANTED,
                ),
                PandaPermissionType.MediaImages to PermissionResult(
                    PandaPermissionType.MediaImages,
                    PermissionStatus.PARTIAL_GRANTED,
                ),
            ),
        )
        assertTrue(allGranted.areAllGranted)
        assertTrue(allGranted.isAnyGranted)
        assertTrue(allGranted.deniedPermissions.isEmpty())

        val mixed = MultiPermissionResult(
            results = mapOf(
                PandaPermissionType.Camera to PermissionResult(
                    PandaPermissionType.Camera,
                    PermissionStatus.GRANTED,
                ),
                PandaPermissionType.RecordAudio to PermissionResult(
                    PandaPermissionType.RecordAudio,
                    PermissionStatus.DENIED,
                ),
            ),
        )
        assertFalse(mixed.areAllGranted)
        assertTrue(mixed.isAnyGranted)
        assertEquals(listOf(PandaPermissionType.RecordAudio), mixed.deniedPermissions)
    }

    @Test
    public fun `PermissionStore persists request history config and dialog renderer`() {
        val prefs = InMemorySharedPreferences()
        val store = PermissionStore(customPreferences = prefs)

        assertFalse(store.hasRequestedBefore(context = null, permissionId = PandaPermissionType.Camera.id))
        store.markRequested(context = null, permissionId = PandaPermissionType.Camera.id)
        assertTrue(store.hasRequestedBefore(context = null, permissionId = PandaPermissionType.Camera.id))

        val customConfig = pandaPermissionConfig {
            themeMode = PermissionThemeMode.LIGHT
            analyticsEventPrefix = "custom_perm"
        }
        store.updateConfig(customConfig)
        assertSame(customConfig, store.readConfig())

        val renderer = object : PandaPermissionDialogRenderer {
            override fun createContentView(
                activity: Activity,
                stateFlow: StateFlow<PermissionUiState>,
                actions: PermissionUiActions,
            ): View = View(activity)
        }
        store.setDialogRenderer(renderer)
        assertSame(renderer, store.readDialogRenderer())

        store.reset(context = null)
        assertFalse(store.hasRequestedBefore(context = null, permissionId = PandaPermissionType.Camera.id))
        assertNull(store.readDialogRenderer())
        assertEquals(PermissionThemeMode.SYSTEM, store.readConfig().themeMode)
    }

    @Test
    public fun `PermissionAnalyticsTracker emits analytics listener events and isolates throwing callbacks`() {
        val trackedAnalytics = mutableListOf<Pair<String, Map<String, Any>>>()
        PandaKitAnalytics.setTracker(
            PandaKitEventTracker { eventName, params ->
                trackedAnalytics += eventName to params
            },
        )
        val listenerEvents = mutableListOf<PermissionEvent>()
        val config = pandaPermissionConfig {
            analyticsEventPrefix = "app_perm"
            callbacks = PandaPermissionCallbacks(
                onDisclosureShown = { _, _ -> throw IllegalStateException("Host callback failure") },
                onDisclosureConfirmed = { _, _ -> },
                onDisclosureCancelled = { _, _, _ -> },
                onSettingsOpened = { _ -> },
                onPermissionResult = { _ -> },
            )
            onEvent { event -> listenerEvents += event }
        }

        val perm = PandaPermissionType.UsageStats
        val step = PermissionDialogStep.SETTINGS_RATIONALE
        PermissionAnalyticsTracker.trackDisclosureShown(
            config,
            perm,
            step,
            uiMode = PermissionAnalyticsTracker.UI_MODE_COMPOSE_RENDERER,
        )
        PermissionAnalyticsTracker.trackDisclosureAccepted(
            config,
            perm,
            step,
            uiMode = PermissionAnalyticsTracker.UI_MODE_CUSTOM_XML,
        )
        PermissionAnalyticsTracker.trackDisclosureCancelled(
            config,
            perm,
            step,
            PermissionDismissSource.BACK_PRESS,
            uiMode = PermissionAnalyticsTracker.UI_MODE_DEFAULT_XML,
        )
        PermissionAnalyticsTracker.trackPromptLaunched(
            config,
            perm,
            launchType = PermissionAnalyticsTracker.LAUNCH_TYPE_SYSTEM_SETTINGS,
        )
        PermissionAnalyticsTracker.trackSettingsOpened(config, perm)
        PermissionAnalyticsTracker.trackAutoReturned(config, perm, elapsedMillis = 1_250L)
        PermissionAnalyticsTracker.trackResultResolved(
            config,
            PermissionResult(perm, PermissionStatus.GRANTED, wasAutoReturnedFromSettings = true),
        )
        PermissionAnalyticsTracker.trackBatchResolved(
            config = config,
            totalCount = 2,
            grantedCount = 1,
            allGranted = false,
        )
        PermissionAnalyticsTracker.trackError(
            config = config,
            error = PandaKitError(code = PandaKitError.Code.UNKNOWN, message = "Boom"),
        )

        assertEquals(
            listOf(
                "app_perm_disclosure_shown",
                "app_perm_disclosure_accepted",
                "app_perm_disclosure_cancelled",
                "app_perm_prompt_launched",
                "app_perm_settings_opened",
                "app_perm_auto_returned",
                "app_perm_result_resolved",
                "app_perm_batch_resolved",
                "app_perm_error",
            ),
            trackedAnalytics.map { it.first },
        )
        assertEquals("compose_renderer", trackedAnalytics[0].second["ui_mode"])
        assertEquals("custom_xml", trackedAnalytics[1].second["ui_mode"])
        assertEquals("default_xml", trackedAnalytics[2].second["ui_mode"])
        assertEquals("system_settings", trackedAnalytics[3].second["launch_type"])
        assertEquals(2, trackedAnalytics[7].second["total_count"])
        assertEquals(1, trackedAnalytics[7].second["granted_count"])
        assertEquals(false, trackedAnalytics[7].second["all_granted"])
        assertEquals("unknown", trackedAnalytics[8].second["error_code"])
        assertEquals("Boom", trackedAnalytics[8].second["message"])
        assertEquals(6, listenerEvents.size)
        assertTrue(listenerEvents[0] is PermissionEvent.DisclosureShown)
        assertTrue(listenerEvents[1] is PermissionEvent.DisclosureAccepted)
        assertTrue(listenerEvents[2] is PermissionEvent.DisclosureCancelled)
        assertTrue(listenerEvents[3] is PermissionEvent.SettingsOpened)
        assertTrue(listenerEvents[4] is PermissionEvent.AutoReturnedFromSettings)
        assertTrue(listenerEvents[5] is PermissionEvent.ResultResolved)
    }

    @Test
    public fun `PandaPermission configure DSL succeeds on stub Context`() {
        val context = ContextWrapper(null)
        PandaPermission.configure(context) {
            themeMode = PermissionThemeMode.LIGHT
            defaultDisclosurePolicy = DisclosurePolicy.AUTO
            languageTagWithContext { "en-US" }
        }
        PandaPermission.setDialogRenderer(null)
    }

    private class InMemorySharedPreferences : SharedPreferences {
        private val data: LinkedHashMap<String, Any?> = LinkedHashMap()

        override fun getAll(): MutableMap<String, *> = LinkedHashMap(data)

        override fun getString(key: String?, defValue: String?): String? = data[key] as? String ?: defValue

        override fun getStringSet(key: String?, defValues: MutableSet<String>?): MutableSet<String>? {
            @Suppress("UNCHECKED_CAST")
            return (data[key] as? Set<String>)?.toMutableSet() ?: defValues
        }

        override fun getInt(key: String?, defValue: Int): Int = data[key] as? Int ?: defValue

        override fun getLong(key: String?, defValue: Long): Long = data[key] as? Long ?: defValue

        override fun getFloat(key: String?, defValue: Float): Float = data[key] as? Float ?: defValue

        override fun getBoolean(key: String?, defValue: Boolean): Boolean = data[key] as? Boolean ?: defValue

        override fun contains(key: String?): Boolean = data.containsKey(key)

        override fun edit(): SharedPreferences.Editor = EditorImpl()

        override fun registerOnSharedPreferenceChangeListener(
            listener: SharedPreferences.OnSharedPreferenceChangeListener?,
        ) = Unit

        override fun unregisterOnSharedPreferenceChangeListener(
            listener: SharedPreferences.OnSharedPreferenceChangeListener?,
        ) = Unit

        private inner class EditorImpl : SharedPreferences.Editor {
            private val pending: LinkedHashMap<String, Any?> = LinkedHashMap()
            private var clearRequested: Boolean = false

            override fun putString(key: String?, value: String?): SharedPreferences.Editor = apply {
                if (key != null) pending[key] = value
            }

            override fun putStringSet(key: String?, values: MutableSet<String>?): SharedPreferences.Editor = apply {
                if (key != null) pending[key] = values?.toSet()
            }

            override fun putInt(key: String?, value: Int): SharedPreferences.Editor = apply {
                if (key != null) pending[key] = value
            }

            override fun putLong(key: String?, value: Long): SharedPreferences.Editor = apply {
                if (key != null) pending[key] = value
            }

            override fun putFloat(key: String?, value: Float): SharedPreferences.Editor = apply {
                if (key != null) pending[key] = value
            }

            override fun putBoolean(key: String?, value: Boolean): SharedPreferences.Editor = apply {
                if (key != null) pending[key] = value
            }

            override fun remove(key: String?): SharedPreferences.Editor = apply {
                if (key != null) pending[key] = null
            }

            override fun clear(): SharedPreferences.Editor = apply {
                clearRequested = true
            }

            override fun commit(): Boolean {
                apply()
                return true
            }

            override fun apply() {
                if (clearRequested) {
                    data.clear()
                    clearRequested = false
                }
                for ((key, value) in pending) {
                    if (value == null) data.remove(key) else data[key] = value
                }
                pending.clear()
            }
        }
    }
}
