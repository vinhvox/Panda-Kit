package com.panda.kit.update.internal

import android.content.Context
import android.content.SharedPreferences
import com.panda.kit.core.PandaKitLog
import com.panda.kit.update.PandaUpdateConfig
import com.panda.kit.update.PandaUpdateDialogRenderer
import com.panda.kit.update.UpdatePolicy
import com.panda.kit.update.UpdateStatusSnapshot
import java.util.concurrent.atomic.AtomicReference
import kotlin.coroutines.cancellation.CancellationException

internal class UpdateStore(
    private val customPreferences: SharedPreferences? = null,
) {
    private val updateLock: Any = Any()
    private val configRef: AtomicReference<PandaUpdateConfig> = AtomicReference(PandaUpdateConfig())
    private val dialogRendererRef: AtomicReference<PandaUpdateDialogRenderer?> = AtomicReference(null)

    @Volatile
    private var cachedPreferences: SharedPreferences? = customPreferences

    internal fun setDialogRenderer(renderer: PandaUpdateDialogRenderer?) {
        dialogRendererRef.set(renderer)
    }

    internal fun readDialogRenderer(): PandaUpdateDialogRenderer? = dialogRendererRef.get()

    internal fun updateConfig(
        config: PandaUpdateConfig,
        context: Context? = null,
    ) {
        synchronized(updateLock) {
            configRef.set(config)
            // Caches the preferences for later calls that have no Context.
            resolvePreferencesLocked(context)
        }
    }

    internal fun readConfig(): PandaUpdateConfig = configRef.get()

    internal fun savePolicy(
        policy: UpdatePolicy,
        context: Context? = null,
    ) {
        synchronized(updateLock) {
            val sanitizedPolicy = UpdatePolicyCodec.sanitizePolicy(policy)
            val preferences = resolvePreferencesLocked(context) ?: return
            try {
                val encodedPolicyJson = UpdatePolicyCodec.encodePolicy(sanitizedPolicy)
                preferences.edit()
                    .putString(KEY_PERSISTED_POLICY_JSON, encodedPolicyJson)
                    .apply()
            } catch (throwable: Throwable) {
                if (throwable is CancellationException) throw throwable
                PandaKitLog.warn(
                    tag = LOG_TAG,
                    message = "Failed to persist UpdatePolicy in UpdateStore.",
                    throwable = throwable,
                )
            }
        }
    }

    /**
     * [versionCode] is what Play offers this device. A different release resets the counters so it is
     * not muted by dismissals of the previous one.
     */
    internal fun trackTargetVersion(
        versionCode: Long,
        context: Context? = null,
        isSimulated: Boolean = false,
    ) {
        synchronized(updateLock) {
            val preferences = resolvePreferencesLocked(context) ?: return
            try {
                val previousTrackedVersionCode = preferences
                    .getLong(KEY_LAST_TRACKED_TARGET_VERSION_CODE, DEFAULT_VERSION_CODE)
                // A simulated version must not outlive the debuggable build that made it up.
                if (!isSimulated) preferences.edit().putLong(KEY_STORE_REPORTED_VERSION_CODE, versionCode).apply()
                if (versionCode == previousTrackedVersionCode) return
                preferences.edit()
                    .putLong(KEY_LAST_TRACKED_TARGET_VERSION_CODE, versionCode)
                    .putInt(KEY_APP_LAUNCH_COUNT, DEFAULT_APP_LAUNCH_COUNT)
                    .putInt(KEY_DISMISS_COUNT, DEFAULT_DISMISS_COUNT)
                    .putBoolean(KEY_IS_FLEXIBLE_UPDATE_DOWNLOADED, DEFAULT_IS_FLEXIBLE_DOWNLOADED)
                    .apply()
            } catch (throwable: Throwable) {
                if (throwable is CancellationException) throw throwable
                PandaKitLog.warn(tag = LOG_TAG, message = "Failed to track update target version.", throwable = throwable)
            }
        }
    }

    /** Play answered that it has nothing newer, for example because the rollout was halted. */
    internal fun clearStoreReportedVersion(
        context: Context? = null,
    ) {
        synchronized(updateLock) {
            resolvePreferencesLocked(context)?.edit()?.remove(KEY_STORE_REPORTED_VERSION_CODE)?.apply()
        }
    }

    internal fun readStoreReportedVersionCode(
        context: Context? = null,
    ): Long = synchronized(updateLock) {
        resolvePreferencesLocked(context)
            ?.getLong(KEY_STORE_REPORTED_VERSION_CODE, DEFAULT_VERSION_CODE)
            ?.coerceAtLeast(DEFAULT_VERSION_CODE)
            ?: DEFAULT_VERSION_CODE
    }

    internal fun recordAppLaunch(
        context: Context? = null,
    ): Int {
        synchronized(updateLock) {
            val preferences = resolvePreferencesLocked(context) ?: return DEFAULT_APP_LAUNCH_COUNT
            return try {
                val currentLaunchCount = preferences
                    .getInt(KEY_APP_LAUNCH_COUNT, DEFAULT_APP_LAUNCH_COUNT)
                    .coerceAtLeast(DEFAULT_APP_LAUNCH_COUNT)
                val updatedLaunchCount = if (currentLaunchCount < Int.MAX_VALUE) {
                    currentLaunchCount + DISMISS_INCREMENT
                } else {
                    Int.MAX_VALUE
                }
                preferences.edit()
                    .putInt(KEY_APP_LAUNCH_COUNT, updatedLaunchCount)
                    .apply()
                updatedLaunchCount
            } catch (throwable: Throwable) {
                if (throwable is CancellationException) throw throwable
                PandaKitLog.warn(
                    tag = LOG_TAG,
                    message = "Failed to persist update appLaunchCount.",
                    throwable = throwable,
                )
                DEFAULT_APP_LAUNCH_COUNT
            }
        }
    }

    internal fun recordShown(
        nowMillis: Long,
        context: Context? = null,
    ) {
        synchronized(updateLock) {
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
                    message = "Failed to persist update lastShownAtMillis.",
                    throwable = throwable,
                )
            }
        }
    }

    internal fun recordCancelled(
        context: Context? = null,
    ): Int {
        synchronized(updateLock) {
            val preferences = resolvePreferencesLocked(context) ?: return DEFAULT_DISMISS_COUNT
            return try {
                val currentDismissCount = preferences
                    .getInt(KEY_DISMISS_COUNT, DEFAULT_DISMISS_COUNT)
                    .coerceAtLeast(DEFAULT_DISMISS_COUNT)
                val updatedDismissCount = if (currentDismissCount < Int.MAX_VALUE) {
                    currentDismissCount + DISMISS_INCREMENT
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
                    message = "Failed to persist update dismissCount.",
                    throwable = throwable,
                )
                DEFAULT_DISMISS_COUNT
            }
        }
    }

    internal fun skipVersion(
        versionCode: Long,
        context: Context? = null,
    ) {
        synchronized(updateLock) {
            val sanitizedVersionCode = versionCode.coerceAtLeast(DEFAULT_VERSION_CODE)
            if (sanitizedVersionCode <= DEFAULT_VERSION_CODE) return
            val preferences = resolvePreferencesLocked(context) ?: return
            try {
                preferences.edit()
                    .putLong(KEY_SKIPPED_VERSION_CODE, sanitizedVersionCode)
                    .apply()
            } catch (throwable: Throwable) {
                if (throwable is CancellationException) throw throwable
                PandaKitLog.warn(
                    tag = LOG_TAG,
                    message = "Failed to persist skippedVersionCode.",
                    throwable = throwable,
                )
            }
        }
    }

    internal fun setFlexibleUpdateDownloaded(
        isDownloaded: Boolean,
        context: Context? = null,
    ) {
        synchronized(updateLock) {
            val preferences = resolvePreferencesLocked(context) ?: return
            try {
                preferences.edit()
                    .putBoolean(KEY_IS_FLEXIBLE_UPDATE_DOWNLOADED, isDownloaded)
                    .apply()
            } catch (throwable: Throwable) {
                if (throwable is CancellationException) throw throwable
                PandaKitLog.warn(
                    tag = LOG_TAG,
                    message = "Failed to persist isFlexibleUpdateDownloaded flag.",
                    throwable = throwable,
                )
            }
        }
    }

    internal fun setEnabled(
        isEnabled: Boolean,
        context: Context? = null,
    ) {
        synchronized(updateLock) {
            val preferences = resolvePreferencesLocked(context) ?: return
            try {
                preferences.edit()
                    .putBoolean(KEY_IS_ENABLED, isEnabled)
                    .apply()
            } catch (throwable: Throwable) {
                if (throwable is CancellationException) throw throwable
                PandaKitLog.warn(
                    tag = LOG_TAG,
                    message = "Failed to persist update isEnabled flag.",
                    throwable = throwable,
                )
            }
        }
    }

    internal fun readStatus(
        context: Context? = null,
        installedVersionCodeOverride: Long? = null,
    ): UpdateStatusSnapshot {
        val resolvedInstalledVersionCode = (
            installedVersionCodeOverride
                ?: context?.let { currentContext ->
                    UpdateEligibilityEvaluator.resolveInstalledVersionCode(currentContext)
                }
                ?: DEFAULT_VERSION_CODE
            ).coerceAtLeast(DEFAULT_VERSION_CODE)

        synchronized(updateLock) {
            val currentConfig = configRef.get()
            val preferences = resolvePreferencesLocked(context) ?: return defaultStatusSnapshot(
                installedVersionCode = resolvedInstalledVersionCode,
                defaultPolicy = currentConfig.defaultPolicy,
            )
            return try {
                val activePolicy = resolveActivePolicyLocked(
                    preferences = preferences,
                    fallbackPolicy = currentConfig.defaultPolicy,
                )
                UpdateStatusSnapshot(
                    isEnabled = preferences.getBoolean(KEY_IS_ENABLED, DEFAULT_IS_ENABLED),
                    installedVersionCode = resolvedInstalledVersionCode,
                    activePolicy = activePolicy,
                    appLaunchCount = preferences
                        .getInt(KEY_APP_LAUNCH_COUNT, DEFAULT_APP_LAUNCH_COUNT)
                        .coerceAtLeast(DEFAULT_APP_LAUNCH_COUNT),
                    dismissCount = preferences
                        .getInt(KEY_DISMISS_COUNT, DEFAULT_DISMISS_COUNT)
                        .coerceAtLeast(DEFAULT_DISMISS_COUNT),
                    skippedVersionCode = preferences
                        .getLong(KEY_SKIPPED_VERSION_CODE, DEFAULT_VERSION_CODE)
                        .coerceAtLeast(DEFAULT_VERSION_CODE),
                    lastShownAtMillis = preferences
                        .getLong(KEY_LAST_SHOWN_AT_MILLIS, DEFAULT_LAST_SHOWN_AT_MILLIS)
                        .coerceAtLeast(DEFAULT_LAST_SHOWN_AT_MILLIS),
                    isFlexibleUpdateDownloaded = preferences.getBoolean(
                        KEY_IS_FLEXIBLE_UPDATE_DOWNLOADED,
                        DEFAULT_IS_FLEXIBLE_DOWNLOADED,
                    ),
                )
            } catch (throwable: Throwable) {
                if (throwable is CancellationException) throw throwable
                PandaKitLog.warn(
                    tag = LOG_TAG,
                    message = "Failed to read update status snapshot; returning defaults.",
                    throwable = throwable,
                )
                defaultStatusSnapshot(
                    installedVersionCode = resolvedInstalledVersionCode,
                    defaultPolicy = currentConfig.defaultPolicy,
                )
            }
        }
    }

    internal fun resetState(
        context: Context? = null,
    ) {
        synchronized(updateLock) {
            val preferences = resolvePreferencesLocked(context) ?: return
            try {
                preferences.edit()
                    .putBoolean(KEY_IS_ENABLED, DEFAULT_IS_ENABLED)
                    .putInt(KEY_APP_LAUNCH_COUNT, DEFAULT_APP_LAUNCH_COUNT)
                    .putInt(KEY_DISMISS_COUNT, DEFAULT_DISMISS_COUNT)
                    .putLong(KEY_SKIPPED_VERSION_CODE, DEFAULT_VERSION_CODE)
                    .putLong(KEY_LAST_SHOWN_AT_MILLIS, DEFAULT_LAST_SHOWN_AT_MILLIS)
                    .putBoolean(KEY_IS_FLEXIBLE_UPDATE_DOWNLOADED, DEFAULT_IS_FLEXIBLE_DOWNLOADED)
                    .remove(KEY_PERSISTED_POLICY_JSON)
                    .remove(KEY_LAST_TRACKED_TARGET_VERSION_CODE)
                    .remove(KEY_STORE_REPORTED_VERSION_CODE)
                    .apply()
            } catch (throwable: Throwable) {
                if (throwable is CancellationException) throw throwable
                PandaKitLog.warn(
                    tag = LOG_TAG,
                    message = "Failed to reset update store state.",
                    throwable = throwable,
                )
            }
        }
    }

    private fun resolveActivePolicyLocked(
        preferences: SharedPreferences,
        fallbackPolicy: UpdatePolicy,
    ): UpdatePolicy {
        val persistedPolicyJson = preferences.getString(KEY_PERSISTED_POLICY_JSON, null)
        if (persistedPolicyJson.isNullOrBlank()) {
            return UpdatePolicyCodec.sanitizePolicy(fallbackPolicy)
        }
        return UpdatePolicyCodec.decodePolicy(persistedPolicyJson).getOrNull()
            ?: UpdatePolicyCodec.sanitizePolicy(fallbackPolicy)
    }

    private fun resolvePreferencesLocked(context: Context?): SharedPreferences? {
        val existing = cachedPreferences
        if (existing != null) {
            return existing
        }
        if (context == null) {
            return null
        }
        return try {
            val applicationContext = context.applicationContext ?: context
            val created = applicationContext.getSharedPreferences(PREFS_FILE_NAME, Context.MODE_PRIVATE)
            cachedPreferences = created
            created
        } catch (throwable: Throwable) {
            if (throwable is CancellationException) throw throwable
            PandaKitLog.warn(
                tag = LOG_TAG,
                message = "Unable to initialize SharedPreferences for update store.",
                throwable = throwable,
            )
            null
        }
    }

    private fun defaultStatusSnapshot(
        installedVersionCode: Long,
        defaultPolicy: UpdatePolicy,
    ): UpdateStatusSnapshot = UpdateStatusSnapshot(
        isEnabled = DEFAULT_IS_ENABLED,
        installedVersionCode = installedVersionCode,
        activePolicy = UpdatePolicyCodec.sanitizePolicy(defaultPolicy),
        appLaunchCount = DEFAULT_APP_LAUNCH_COUNT,
        dismissCount = DEFAULT_DISMISS_COUNT,
        skippedVersionCode = DEFAULT_VERSION_CODE,
        lastShownAtMillis = DEFAULT_LAST_SHOWN_AT_MILLIS,
        isFlexibleUpdateDownloaded = DEFAULT_IS_FLEXIBLE_DOWNLOADED,
    )

    internal companion object {
        internal const val PREFS_FILE_NAME: String = "pandakit_update_store"
        internal const val KEY_IS_ENABLED: String = "is_enabled"
        internal const val KEY_APP_LAUNCH_COUNT: String = "app_launch_count"
        internal const val KEY_DISMISS_COUNT: String = "dismiss_count"
        internal const val KEY_SKIPPED_VERSION_CODE: String = "skipped_version_code"
        internal const val KEY_LAST_SHOWN_AT_MILLIS: String = "last_shown_at_millis"
        internal const val KEY_IS_FLEXIBLE_UPDATE_DOWNLOADED: String = "is_flexible_update_downloaded"
        internal const val KEY_PERSISTED_POLICY_JSON: String = "persisted_policy_json"
        internal const val KEY_LAST_TRACKED_TARGET_VERSION_CODE: String = "last_tracked_target_version_code"

        // Separate from the reset marker above: 0.1.0 also wrote remote-config versions into that one.
        internal const val KEY_STORE_REPORTED_VERSION_CODE: String = "store_reported_version_code"

        private const val DEFAULT_IS_ENABLED: Boolean = true
        private const val DEFAULT_APP_LAUNCH_COUNT: Int = 0
        private const val DEFAULT_DISMISS_COUNT: Int = 0
        private const val DEFAULT_VERSION_CODE: Long = 0L
        private const val DEFAULT_LAST_SHOWN_AT_MILLIS: Long = 0L
        private const val DEFAULT_IS_FLEXIBLE_DOWNLOADED: Boolean = false
        private const val DISMISS_INCREMENT: Int = 1
        private const val LOG_TAG: String = "PandaUpdateStore"
    }
}
