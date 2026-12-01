package com.panda.kit.permission.internal

import android.content.Context
import android.content.SharedPreferences
import com.panda.kit.core.PandaKitLog
import com.panda.kit.permission.PandaPermissionConfig
import com.panda.kit.permission.PandaPermissionDialogRenderer
import kotlin.coroutines.cancellation.CancellationException

internal class PermissionStore(
    private val customPreferences: SharedPreferences? = null,
) {
    private val lock: Any = Any()

    @Volatile
    private var config: PandaPermissionConfig = PandaPermissionConfig()

    @Volatile
    private var dialogRenderer: PandaPermissionDialogRenderer? = null

    @Volatile
    private var cachedPreferences: SharedPreferences? = customPreferences

    internal fun init(context: Context?) {
        resolvePreferences(context)
    }

    internal fun updateConfig(newConfig: PandaPermissionConfig) {
        synchronized(lock) {
            config = newConfig
        }
    }

    internal fun readConfig(): PandaPermissionConfig = config

    internal fun setDialogRenderer(renderer: PandaPermissionDialogRenderer?) {
        synchronized(lock) {
            dialogRenderer = renderer
        }
    }

    internal fun readDialogRenderer(): PandaPermissionDialogRenderer? = dialogRenderer

    internal fun hasRequestedBefore(
        context: Context?,
        permissionId: String,
    ): Boolean {
        val prefs = resolvePreferences(context) ?: return false
        return try {
            prefs.getBoolean(requestedKey(permissionId), false)
        } catch (throwable: Throwable) {
            if (throwable is CancellationException) throw throwable
            PandaKitLog.warn(
                tag = LOG_TAG,
                message = "Failed to read permission history for $permissionId.",
                throwable = throwable,
            )
            false
        }
    }

    internal fun markRequested(
        context: Context?,
        permissionId: String,
    ) {
        val prefs = resolvePreferences(context) ?: return
        try {
            prefs.edit().putBoolean(requestedKey(permissionId), true).apply()
        } catch (throwable: Throwable) {
            if (throwable is CancellationException) throw throwable
            PandaKitLog.warn(
                tag = LOG_TAG,
                message = "Failed to persist permission history for $permissionId.",
                throwable = throwable,
            )
        }
    }

    internal fun reset(context: Context?) {
        synchronized(lock) {
            config = PandaPermissionConfig()
            dialogRenderer = null
            val prefs = resolvePreferences(context)
            if (prefs != null) {
                try {
                    prefs.edit().clear().apply()
                } catch (throwable: Throwable) {
                    if (throwable is CancellationException) throw throwable
                    PandaKitLog.warn(
                        tag = LOG_TAG,
                        message = "Failed to clear permission store.",
                        throwable = throwable,
                    )
                }
            }
        }
    }

    private fun resolvePreferences(context: Context?): SharedPreferences? {
        customPreferences?.let { return it }
        cachedPreferences?.let { return it }
        if (context == null) return null
        val appContext = try {
            context.applicationContext ?: context
        } catch (throwable: Throwable) {
            if (throwable is CancellationException) throw throwable
            context
        }
        return synchronized(lock) {
            cachedPreferences ?: try {
                appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).also { created ->
                    cachedPreferences = created
                }
            } catch (throwable: Throwable) {
                if (throwable is CancellationException) throw throwable
                PandaKitLog.warn(
                    tag = LOG_TAG,
                    message = "Failed to open SharedPreferences $PREFS_NAME.",
                    throwable = throwable,
                )
                null
            }
        }
    }

    private fun requestedKey(permissionId: String): String = "$KEY_PREFIX_REQUESTED$permissionId"

    internal companion object {
        internal const val PREFS_NAME: String = "pandakit_permission_store"
        internal const val KEY_PREFIX_REQUESTED: String = "requested_"
        private const val LOG_TAG: String = "PermissionStore"
    }
}
