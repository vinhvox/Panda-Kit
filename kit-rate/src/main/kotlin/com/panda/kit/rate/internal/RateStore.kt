package com.panda.kit.rate.internal

import android.content.Context
import android.content.SharedPreferences
import com.panda.kit.core.PandaKitLog
import com.panda.kit.rate.PandaRateConfig
import com.panda.kit.rate.PandaRateDialogRenderer
import com.panda.kit.rate.RateDialogContent
import com.panda.kit.rate.RateStatusSnapshot
import java.util.concurrent.atomic.AtomicReference
import kotlin.coroutines.cancellation.CancellationException

internal class RateStore(
    private val customPreferences: SharedPreferences? = null,
) {
    private val rateLock: Any = Any()
    private val configRef: AtomicReference<PandaRateConfig> = AtomicReference(PandaRateConfig())
    private val dialogRendererRef: AtomicReference<PandaRateDialogRenderer?> = AtomicReference(null)

    @Volatile
    private var cachedPreferences: SharedPreferences? = customPreferences

    internal fun setDialogRenderer(renderer: PandaRateDialogRenderer?) {
        dialogRendererRef.set(renderer)
    }

    internal fun readDialogRenderer(): PandaRateDialogRenderer? = dialogRendererRef.get()

    internal fun updateConfig(
        config: PandaRateConfig,
        context: Context? = null,
    ) {
        synchronized(rateLock) {
            configRef.set(config)
            if (context != null) {
                resolvePreferencesLocked(context)
            }
        }
    }

    internal fun readConfig(): PandaRateConfig = configRef.get()

    internal fun recordShown(
        nowMillis: Long,
        context: Context? = null,
    ) {
        synchronized(rateLock) {
            val preferences = resolvePreferencesLocked(context) ?: return
            val sanitizedTimestamp = nowMillis.coerceAtLeast(DEFAULT_LAST_SHOWN_AT_MILLIS)
            try {
                preferences.edit()
                    .putLong(KEY_LAST_SHOWN_AT_MILLIS, sanitizedTimestamp)
                    .apply()
            } catch (throwable: Throwable) {
                if (throwable is CancellationException) throw throwable
                PandaKitLog.warn(
                    tag = LOG_TAG,
                    message = "Failed to persist rate lastShownAtMillis.",
                    throwable = throwable,
                )
            }
        }
    }

    internal fun recordSubmitted(
        stars: Int,
        context: Context? = null,
    ) {
        synchronized(rateLock) {
            val preferences = resolvePreferencesLocked(context) ?: return
            val sanitizedStars = stars.coerceIn(
                RateDialogContent.MIN_STARS,
                RateDialogContent.MAX_STARS,
            )
            try {
                preferences.edit()
                    .putBoolean(KEY_HAS_RATED, true)
                    .putInt(KEY_LAST_SUBMITTED_STARS, sanitizedStars)
                    .apply()
            } catch (throwable: Throwable) {
                if (throwable is CancellationException) throw throwable
                PandaKitLog.warn(
                    tag = LOG_TAG,
                    message = "Failed to persist submitted rate status.",
                    throwable = throwable,
                )
            }
        }
    }

    internal fun recordCancelled(
        context: Context? = null,
    ): Int {
        synchronized(rateLock) {
            val preferences = resolvePreferencesLocked(context) ?: return DEFAULT_DISMISS_COUNT
            return try {
                val currentDismissCount = preferences
                    .getInt(KEY_DISMISS_COUNT, DEFAULT_DISMISS_COUNT)
                    .coerceAtLeast(DEFAULT_DISMISS_COUNT)
                val updatedDismissCount = if (currentDismissCount < Int.MAX_VALUE) {
                    currentDismissCount + COUNTER_INCREMENT
                } else {
                    Int.MAX_VALUE
                }
                preferences.edit()
                    .putInt(KEY_DISMISS_COUNT, updatedDismissCount)
                    .apply()
                updatedDismissCount
            } catch (throwable: Throwable) {
                if (throwable is CancellationException) throw throwable
                PandaKitLog.warn(
                    tag = LOG_TAG,
                    message = "Failed to persist rate dismissCount.",
                    throwable = throwable,
                )
                DEFAULT_DISMISS_COUNT
            }
        }
    }

    internal fun setEnabled(
        isEnabled: Boolean,
        context: Context? = null,
    ) {
        synchronized(rateLock) {
            val preferences = resolvePreferencesLocked(context) ?: return
            try {
                preferences.edit()
                    .putBoolean(KEY_IS_ENABLED, isEnabled)
                    .apply()
            } catch (throwable: Throwable) {
                if (throwable is CancellationException) throw throwable
                PandaKitLog.warn(
                    tag = LOG_TAG,
                    message = "Failed to persist rate isEnabled flag.",
                    throwable = throwable,
                )
            }
        }
    }

    internal fun readStatus(
        context: Context? = null,
    ): RateStatusSnapshot {
        synchronized(rateLock) {
            val preferences = resolvePreferencesLocked(context) ?: return defaultStatusSnapshot()
            return try {
                RateStatusSnapshot(
                    isEnabled = preferences.getBoolean(KEY_IS_ENABLED, DEFAULT_IS_ENABLED),
                    hasRated = preferences.getBoolean(KEY_HAS_RATED, DEFAULT_HAS_RATED),
                    lastSubmittedStars = preferences
                        .getInt(KEY_LAST_SUBMITTED_STARS, DEFAULT_LAST_SUBMITTED_STARS)
                        .coerceIn(RateDialogContent.UNSELECTED_STARS, RateDialogContent.MAX_STARS),
                    dismissCount = preferences
                        .getInt(KEY_DISMISS_COUNT, DEFAULT_DISMISS_COUNT)
                        .coerceAtLeast(DEFAULT_DISMISS_COUNT),
                    lastShownAtMillis = preferences
                        .getLong(KEY_LAST_SHOWN_AT_MILLIS, DEFAULT_LAST_SHOWN_AT_MILLIS)
                        .coerceAtLeast(DEFAULT_LAST_SHOWN_AT_MILLIS),
                )
            } catch (throwable: Throwable) {
                if (throwable is CancellationException) throw throwable
                PandaKitLog.warn(
                    tag = LOG_TAG,
                    message = "Failed to read rate status snapshot; returning defaults.",
                    throwable = throwable,
                )
                defaultStatusSnapshot()
            }
        }
    }

    internal fun resetState(
        context: Context? = null,
    ) {
        synchronized(rateLock) {
            val preferences = resolvePreferencesLocked(context) ?: return
            try {
                preferences.edit()
                    .putBoolean(KEY_IS_ENABLED, DEFAULT_IS_ENABLED)
                    .putBoolean(KEY_HAS_RATED, DEFAULT_HAS_RATED)
                    .putInt(KEY_LAST_SUBMITTED_STARS, DEFAULT_LAST_SUBMITTED_STARS)
                    .putInt(KEY_DISMISS_COUNT, DEFAULT_DISMISS_COUNT)
                    .putLong(KEY_LAST_SHOWN_AT_MILLIS, DEFAULT_LAST_SHOWN_AT_MILLIS)
                    .apply()
            } catch (throwable: Throwable) {
                if (throwable is CancellationException) throw throwable
                PandaKitLog.warn(
                    tag = LOG_TAG,
                    message = "Failed to reset rate store state.",
                    throwable = throwable,
                )
            }
        }
    }

    private fun resolvePreferencesLocked(context: Context?): SharedPreferences? {
        val existingPreferences = cachedPreferences
        if (existingPreferences != null) {
            return existingPreferences
        }
        if (context == null) {
            return null
        }
        return try {
            val applicationContext = context.applicationContext ?: context
            val createdPreferences = applicationContext.getSharedPreferences(
                PREFS_FILE_NAME,
                Context.MODE_PRIVATE,
            )
            cachedPreferences = createdPreferences
            createdPreferences
        } catch (throwable: Throwable) {
            if (throwable is CancellationException) throw throwable
            PandaKitLog.warn(
                tag = LOG_TAG,
                message = "Unable to initialize SharedPreferences for rate store.",
                throwable = throwable,
            )
            null
        }
    }

    private fun defaultStatusSnapshot(): RateStatusSnapshot = RateStatusSnapshot(
        isEnabled = DEFAULT_IS_ENABLED,
        hasRated = DEFAULT_HAS_RATED,
        lastSubmittedStars = DEFAULT_LAST_SUBMITTED_STARS,
        dismissCount = DEFAULT_DISMISS_COUNT,
        lastShownAtMillis = DEFAULT_LAST_SHOWN_AT_MILLIS,
    )

    internal companion object {
        internal const val PREFS_FILE_NAME: String = "pandakit_rate_store"
        internal const val KEY_IS_ENABLED: String = "is_enabled"
        internal const val KEY_HAS_RATED: String = "has_rated"
        internal const val KEY_LAST_SUBMITTED_STARS: String = "last_submitted_stars"
        internal const val KEY_DISMISS_COUNT: String = "dismiss_count"
        internal const val KEY_LAST_SHOWN_AT_MILLIS: String = "last_shown_at_millis"

        private const val DEFAULT_IS_ENABLED: Boolean = true
        private const val DEFAULT_HAS_RATED: Boolean = false
        private const val DEFAULT_LAST_SUBMITTED_STARS: Int = 0
        private const val DEFAULT_DISMISS_COUNT: Int = 0
        private const val DEFAULT_LAST_SHOWN_AT_MILLIS: Long = 0L
        private const val COUNTER_INCREMENT: Int = 1
        private const val LOG_TAG: String = "PandaRateStore"
    }
}
