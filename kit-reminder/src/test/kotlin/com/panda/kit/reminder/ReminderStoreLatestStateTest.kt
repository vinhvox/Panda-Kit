package com.panda.kit.reminder

import android.content.ContextWrapper
import android.content.SharedPreferences
import com.panda.kit.reminder.internal.ReminderInternalContract
import com.panda.kit.reminder.internal.ReminderStore
import com.panda.kit.reminder.internal.RemoteConfigMode
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class ReminderStoreLatestStateTest {
    private lateinit var memoryPreferences: InMemorySharedPreferences
    private lateinit var store: ReminderStore

    @Before
    fun setUp() {
        ReminderStore.resetVolatileOverridesForTesting()
        memoryPreferences = InMemorySharedPreferences()
        store = ReminderStore(
            context = ContextWrapper(null),
            customPreferences = memoryPreferences,
        )
    }

    @After
    fun tearDown() {
        ReminderStore.resetVolatileOverridesForTesting()
    }

    @Test
    fun `rapid setEnabledImmediate toggles flush latest state without stale overwrite`() {
        store.setEnabledImmediate(false)
        store.setEnabledImmediate(true)

        // Simulates two queued background flushes running after both main-thread calls completed.
        val firstFlushValue = store.flushLatestVolatileEnabled()
        val secondFlushValue = store.flushLatestVolatileEnabled()

        assertTrue(firstFlushValue)
        assertTrue(secondFlushValue)
        assertTrue(store.isEnabled())
        assertTrue(memoryPreferences.getBoolean("is_enabled", false))

        store.setEnabledImmediate(true)
        store.setEnabledImmediate(false)
        assertFalse(store.flushLatestVolatileEnabled())
        assertFalse(store.isEnabled())
        assertFalse(memoryPreferences.getBoolean("is_enabled", true))
    }

    @Test
    fun `rapid saveConfigImmediate calls preserve latest config and listener`() {
        val receivedFromFirst = mutableListOf<ReminderEvent>()
        val receivedFromSecond = mutableListOf<ReminderEvent>()

        val firstConfig = pandaReminderConfig {
            channelId = "channel_alpha"
            channelName = "Alpha"
            onEvent { event -> receivedFromFirst.add(event) }
        }
        val secondConfig = pandaReminderConfig {
            channelId = "channel_beta"
            channelName = "Beta"
            shouldCoalesceNotifications = true
            onEvent { event -> receivedFromSecond.add(event) }
        }

        store.saveConfigImmediate(firstConfig)
        store.saveConfigImmediate(secondConfig)

        val flushedFirstPass = store.flushLatestVolatileConfig()
        val flushedSecondPass = store.flushLatestVolatileConfig()

        assertEquals("channel_beta", flushedFirstPass.channelId)
        assertEquals("channel_beta", flushedSecondPass.channelId)
        assertEquals("Beta", memoryPreferences.getString("channel_name", null))
        assertTrue(memoryPreferences.getBoolean("coalesce_notifications", false))

        ReminderInternalContract.dispatchEvent(
            ReminderEvent.Dismissed(scheduleId = 9, event = "dismiss_check"),
        )
        assertTrue(receivedFromFirst.isEmpty())
        assertEquals(1, receivedFromSecond.size)
    }

    @Test
    fun `drainLegacyV1TrackedIds returns stored ids removes legacy keys and resets V1 mode to NONE`() {
        memoryPreferences.edit()
            .putString("remote_mode", "V1")
            .putString("v1_schedules_json", """[{"id":11}]""")
            .putStringSet("tracked_v1_ids", mutableSetOf("11", "22", "not_an_int"))
            .apply()

        val drainedIds = store.drainLegacyV1TrackedIds()

        assertEquals(setOf(11, 22), drainedIds)
        assertFalse(memoryPreferences.contains("v1_schedules_json"))
        assertFalse(memoryPreferences.contains("tracked_v1_ids"))
        assertEquals(RemoteConfigMode.NONE.name, memoryPreferences.getString("remote_mode", null))
        assertEquals(RemoteConfigMode.NONE, store.readRemoteMode())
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
