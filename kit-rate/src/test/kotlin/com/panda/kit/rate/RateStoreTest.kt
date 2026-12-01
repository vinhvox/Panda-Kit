package com.panda.kit.rate

import android.content.SharedPreferences
import com.panda.kit.rate.internal.RateStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

public class RateStoreTest {

    @Test
    public fun `initial snapshot has expected default values`() {
        val store = RateStore(customPreferences = InMemorySharedPreferences())

        val status = store.readStatus()

        assertTrue(status.isEnabled)
        assertFalse(status.hasRated)
        assertEquals(0, status.lastSubmittedStars)
        assertEquals(0, status.dismissCount)
        assertEquals(0L, status.lastShownAtMillis)
    }

    @Test
    public fun `recordShown persists sanitized timestamp`() {
        val store = RateStore(customPreferences = InMemorySharedPreferences())

        store.recordShown(nowMillis = 123_456L)
        assertEquals(123_456L, store.readStatus().lastShownAtMillis)

        store.recordShown(nowMillis = -500L)
        assertEquals(0L, store.readStatus().lastShownAtMillis)
    }

    @Test
    public fun `recordCancelled increments dismissCount and saturates at Int MAX_VALUE`() {
        val preferences = InMemorySharedPreferences()
        val store = RateStore(customPreferences = preferences)

        val firstDismissCount = store.recordCancelled()
        val secondDismissCount = store.recordCancelled()

        assertEquals(1, firstDismissCount)
        assertEquals(2, secondDismissCount)
        assertEquals(2, store.readStatus().dismissCount)

        preferences.edit().putInt(RateStore.KEY_DISMISS_COUNT, Int.MAX_VALUE).apply()
        assertEquals(Int.MAX_VALUE, store.recordCancelled())
        assertEquals(Int.MAX_VALUE, store.readStatus().dismissCount)
    }

    @Test
    public fun `recordSubmitted marks hasRated true and clamps stars within 1 to 5`() {
        val store = RateStore(customPreferences = InMemorySharedPreferences())

        store.recordSubmitted(stars = 5)
        val statusAfterValidSubmit = store.readStatus()
        assertTrue(statusAfterValidSubmit.hasRated)
        assertEquals(5, statusAfterValidSubmit.lastSubmittedStars)

        store.recordSubmitted(stars = 99)
        assertEquals(5, store.readStatus().lastSubmittedStars)

        store.recordSubmitted(stars = 0)
        assertEquals(1, store.readStatus().lastSubmittedStars)
    }

    @Test
    public fun `setEnabled toggles persisted enabled flag and updateConfig stores config`() {
        val store = RateStore(customPreferences = InMemorySharedPreferences())
        val customConfig = pandaRateConfig {
            minStarsForStoreReview = 5
            maxDismissCount = 2
            cooldownMillis = 120_000L
        }

        store.updateConfig(config = customConfig)
        assertSame(customConfig, store.readConfig())

        store.setEnabled(isEnabled = false)
        assertFalse(store.readStatus().isEnabled)

        store.setEnabled(isEnabled = true)
        assertTrue(store.readStatus().isEnabled)
    }

    @Test
    public fun `resetState restores all persisted rate fields back to defaults`() {
        val store = RateStore(customPreferences = InMemorySharedPreferences())
        store.setEnabled(isEnabled = false)
        store.recordShown(nowMillis = 777_000L)
        store.recordCancelled()
        store.recordSubmitted(stars = 4)

        store.resetState()
        val resetSnapshot = store.readStatus()

        assertTrue(resetSnapshot.isEnabled)
        assertFalse(resetSnapshot.hasRated)
        assertEquals(0, resetSnapshot.lastSubmittedStars)
        assertEquals(0, resetSnapshot.dismissCount)
        assertEquals(0L, resetSnapshot.lastShownAtMillis)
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
        ): Unit = Unit

        override fun unregisterOnSharedPreferenceChangeListener(
            listener: SharedPreferences.OnSharedPreferenceChangeListener?,
        ): Unit = Unit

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
