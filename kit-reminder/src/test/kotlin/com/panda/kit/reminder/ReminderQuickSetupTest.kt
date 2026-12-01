package com.panda.kit.reminder

import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.SharedPreferences
import com.panda.kit.core.PandaKit
import com.panda.kit.core.PandaKitBrandColors
import com.panda.kit.core.PandaKitError
import com.panda.kit.core.PandaKitResult
import com.panda.kit.reminder.internal.ReminderInternalContract
import com.panda.kit.reminder.internal.ReminderStore
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class ReminderQuickSetupTest {
    private lateinit var testContext: Context

    @Before
    fun setUp() {
        PandaKit.reset()
        ReminderStore.resetVolatileOverridesForTesting()
        testContext = FakePreferencesContext()
    }

    @After
    fun tearDown() {
        PandaKit.reset()
        ReminderStore.resetVolatileOverridesForTesting()
    }

    @Test
    fun `configure dsl applies config and brandColor style to activeRuntimeConfig`() {
        val accentColor = 0xFF2563EB.toInt()

        PandaReminder.configure(testContext) {
            channelId = "quick_setup_channel"
            brandColor(accentColor)
        }

        val activeConfig = ReminderInternalContract.activeRuntimeConfig.get()
        assertEquals("quick_setup_channel", activeConfig.channelId)
        assertEquals(PandaReminderStyle.brand(accentColor), activeConfig.style)
    }

    @Test
    fun `syncRemoteConfig returns Success 0 when fetchString returns blank or null`() {
        var requestedKey: String? = null
        val blankResult = PandaReminder.syncRemoteConfig(testContext) { key ->
            requestedKey = key
            "   "
        }
        val nullResult = PandaReminder.syncRemoteConfig(testContext) { null }

        assertEquals(PandaReminderConfig.DEFAULT_REMOTE_CONFIG_KEY, requestedKey)
        assertEquals(PandaKitResult.Success(0), blankResult)
        assertEquals(PandaKitResult.Success(0), nullResult)
    }

    @Test
    fun `syncRemoteConfig returns Failure UNKNOWN when fetchString throws`() {
        val result = PandaReminder.syncRemoteConfig(testContext) {
            error("remote config unavailable")
        }

        assertTrue(result is PandaKitResult.Failure)
        val failure = result as PandaKitResult.Failure
        assertEquals(PandaKitError.Code.UNKNOWN, failure.error.code)
        assertEquals("remote config unavailable", failure.error.message)
    }

    @Test
    fun `consumeLaunchPayload returns payload once and clears extras so second read is null`() {
        val launchIntent = MapBackedIntent().apply {
            ReminderIntentHelper.attachLaunchExtras(
                intent = this,
                scheduleId = 42,
                event = "morning_stretch",
            )
        }

        val firstRead = PandaReminder.consumeLaunchPayload(launchIntent)
        val secondRead = PandaReminder.consumeLaunchPayload(launchIntent)
        val rawReadAfterConsume = PandaReminder.readLaunchPayload(launchIntent)

        assertNotNull(firstRead)
        assertEquals(true, firstRead?.isFromReminder)
        assertEquals(42, firstRead?.scheduleId)
        assertEquals("morning_stretch", firstRead?.event)
        assertNull(secondRead)
        assertNull(rawReadAfterConsume)
    }

    @Test
    fun `PandaReminderStyle brand computes border, cta background, and contrast text`() {
        val darkAccent = 0xFF1E293B.toInt()
        val brandStyle = PandaReminderStyle.brand(darkAccent)

        assertEquals(PandaKitBrandColors.withAlpha(darkAccent, 0x4D), brandStyle.cardBorderColor)
        assertEquals(darkAccent, brandStyle.ctaBackgroundColor)
        assertEquals(PandaKitBrandColors.contrastTextOn(darkAccent), brandStyle.ctaTextColor)

        val customOverride = PandaReminderStyle(ctaBackgroundColor = 0xFF10B981.toInt())
        val merged = customOverride.mergeWithFallback(brandStyle)
        assertEquals(0xFF10B981.toInt(), merged.ctaBackgroundColor)
        assertEquals(brandStyle.cardBorderColor, merged.cardBorderColor)
        assertEquals(brandStyle.ctaTextColor, merged.ctaTextColor)
    }

    private class MapBackedIntent : Intent() {
        private val extrasMap: MutableMap<String, Any?> = mutableMapOf()

        override fun putExtra(name: String?, value: Boolean): Intent = apply {
            if (name != null) extrasMap[name] = value
        }

        override fun putExtra(name: String?, value: String?): Intent = apply {
            if (name != null) extrasMap[name] = value
        }

        override fun putExtra(name: String?, value: Int): Intent = apply {
            if (name != null) extrasMap[name] = value
        }

        override fun getBooleanExtra(name: String?, defaultValue: Boolean): Boolean =
            (extrasMap[name] as? Boolean) ?: defaultValue

        override fun getStringExtra(name: String?): String? =
            extrasMap[name] as? String

        override fun getIntExtra(name: String?, defaultValue: Int): Int =
            (extrasMap[name] as? Int) ?: defaultValue

        override fun removeExtra(name: String?) {
            if (name != null) extrasMap.remove(name)
        }
    }

    private class FakePreferencesContext : ContextWrapper(null) {
        private val prefs = InMemorySharedPreferences()

        override fun getApplicationContext(): Context = this

        override fun getSharedPreferences(name: String?, mode: Int): SharedPreferences = prefs
    }

    private class InMemorySharedPreferences : SharedPreferences {
        private val values: MutableMap<String, Any?> = mutableMapOf()

        override fun getAll(): MutableMap<String, *> = values.toMutableMap()

        override fun getString(key: String?, defValue: String?): String? =
            (values[key] as? String) ?: defValue

        @Suppress("UNCHECKED_CAST")
        override fun getStringSet(key: String?, defValues: MutableSet<String>?): MutableSet<String>? =
            (values[key] as? Set<String>)?.toMutableSet() ?: defValues

        override fun getInt(key: String?, defValue: Int): Int =
            (values[key] as? Int) ?: defValue

        override fun getLong(key: String?, defValue: Long): Long =
            (values[key] as? Long) ?: defValue

        override fun getFloat(key: String?, defValue: Float): Float =
            (values[key] as? Float) ?: defValue

        override fun getBoolean(key: String?, defValue: Boolean): Boolean =
            (values[key] as? Boolean) ?: defValue

        override fun contains(key: String?): Boolean = key != null && values.containsKey(key)

        override fun registerOnSharedPreferenceChangeListener(
            listener: SharedPreferences.OnSharedPreferenceChangeListener?,
        ) = Unit

        override fun unregisterOnSharedPreferenceChangeListener(
            listener: SharedPreferences.OnSharedPreferenceChangeListener?,
        ) = Unit

        override fun edit(): SharedPreferences.Editor = object : SharedPreferences.Editor {
            private val staged: MutableMap<String, Any?> = mutableMapOf()
            private val removed: MutableSet<String> = mutableSetOf()
            private var clearAll: Boolean = false

            override fun putString(key: String?, value: String?): SharedPreferences.Editor = apply {
                if (key != null) staged[key] = value
            }

            override fun putStringSet(key: String?, values: MutableSet<String>?): SharedPreferences.Editor = apply {
                if (key != null) staged[key] = values?.toSet()
            }

            override fun putInt(key: String?, value: Int): SharedPreferences.Editor = apply {
                if (key != null) staged[key] = value
            }

            override fun putLong(key: String?, value: Long): SharedPreferences.Editor = apply {
                if (key != null) staged[key] = value
            }

            override fun putFloat(key: String?, value: Float): SharedPreferences.Editor = apply {
                if (key != null) staged[key] = value
            }

            override fun putBoolean(key: String?, value: Boolean): SharedPreferences.Editor = apply {
                if (key != null) staged[key] = value
            }

            override fun remove(key: String?): SharedPreferences.Editor = apply {
                if (key != null) removed.add(key)
            }

            override fun clear(): SharedPreferences.Editor = apply {
                clearAll = true
            }

            override fun commit(): Boolean {
                apply()
                return true
            }

            override fun apply() {
                if (clearAll) values.clear()
                removed.forEach { values.remove(it) }
                staged.forEach { (k, v) ->
                    if (v == null) values.remove(k) else values[k] = v
                }
            }
        }
    }
}
