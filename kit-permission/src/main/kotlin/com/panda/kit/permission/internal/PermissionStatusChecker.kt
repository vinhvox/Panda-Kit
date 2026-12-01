package com.panda.kit.permission.internal

import android.Manifest
import android.app.Activity
import android.app.AlarmManager
import android.app.AppOpsManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Environment
import android.os.PowerManager
import android.os.Process
import android.provider.Settings
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.panda.kit.core.PandaKitLog
import com.panda.kit.permission.PandaPermissionType
import com.panda.kit.permission.PermissionStatus
import kotlin.coroutines.cancellation.CancellationException

internal object PermissionStatusChecker {
    private const val LOG_TAG: String = "PermissionStatusChecker"

    internal fun checkStatus(
        context: Context,
        permission: PandaPermissionType,
        store: PermissionStore,
    ): PermissionStatus = when (permission) {
        PandaPermissionType.Notifications -> checkNotifications(context = context, store = store)
        PandaPermissionType.Camera -> checkSingleRuntime(
            context = context,
            manifestPermission = Manifest.permission.CAMERA,
            permissionId = permission.id,
            store = store,
        )
        PandaPermissionType.RecordAudio -> checkSingleRuntime(
            context = context,
            manifestPermission = Manifest.permission.RECORD_AUDIO,
            permissionId = permission.id,
            store = store,
        )
        PandaPermissionType.ReadContacts -> checkSingleRuntime(
            context = context,
            manifestPermission = Manifest.permission.READ_CONTACTS,
            permissionId = permission.id,
            store = store,
        )
        PandaPermissionType.FineLocation -> checkSingleRuntime(
            context = context,
            manifestPermission = Manifest.permission.ACCESS_FINE_LOCATION,
            permissionId = permission.id,
            store = store,
        )
        PandaPermissionType.CoarseLocation -> checkSingleRuntime(
            context = context,
            manifestPermission = Manifest.permission.ACCESS_COARSE_LOCATION,
            permissionId = permission.id,
            store = store,
        )
        PandaPermissionType.MediaImages -> checkMediaImages(context = context, store = store)
        PandaPermissionType.MediaVideo -> checkMediaVideo(context = context, store = store)
        PandaPermissionType.MediaVisual -> checkMediaVisual(context = context, store = store)
        PandaPermissionType.MediaAudio -> checkMediaAudio(context = context, store = store)
        is PandaPermissionType.CustomRuntime -> checkMultiRuntime(
            context = context,
            permissions = permission.permissions,
            permissionId = permission.id,
            store = store,
        )
        PandaPermissionType.AllFilesAccess -> checkAllFilesAccess(context = context, store = store)
        PandaPermissionType.UsageStats -> checkUsageStats(context = context)
        PandaPermissionType.SystemOverlay -> checkSystemOverlay(context = context)
        PandaPermissionType.WriteSystemSettings -> checkWriteSystemSettings(context = context)
        PandaPermissionType.InstallUnknownApps -> checkInstallUnknownApps(context = context)
        PandaPermissionType.ExactAlarm -> checkExactAlarm(context = context)
        PandaPermissionType.FullScreenIntent -> checkFullScreenIntent(context = context)
        PandaPermissionType.NotificationListener -> checkNotificationListener(context = context)
        PandaPermissionType.IgnoreBatteryOptimizations -> checkIgnoreBatteryOptimizations(context = context)
    }

    internal fun runtimePermissionsFor(permission: PandaPermissionType): List<String> = when (permission) {
        PandaPermissionType.Notifications -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            listOf(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            emptyList()
        }
        PandaPermissionType.Camera -> listOf(Manifest.permission.CAMERA)
        PandaPermissionType.RecordAudio -> listOf(Manifest.permission.RECORD_AUDIO)
        PandaPermissionType.ReadContacts -> listOf(Manifest.permission.READ_CONTACTS)
        PandaPermissionType.FineLocation -> listOf(Manifest.permission.ACCESS_FINE_LOCATION)
        PandaPermissionType.CoarseLocation -> listOf(Manifest.permission.ACCESS_COARSE_LOCATION)
        PandaPermissionType.MediaImages -> when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> listOf(
                Manifest.permission.READ_MEDIA_IMAGES,
                Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED,
            )
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> listOf(
                Manifest.permission.READ_MEDIA_IMAGES,
            )
            else -> listOf(Manifest.permission.READ_EXTERNAL_STORAGE)
        }
        PandaPermissionType.MediaVideo -> when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> listOf(
                Manifest.permission.READ_MEDIA_VIDEO,
                Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED,
            )
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> listOf(
                Manifest.permission.READ_MEDIA_VIDEO,
            )
            else -> listOf(Manifest.permission.READ_EXTERNAL_STORAGE)
        }
        PandaPermissionType.MediaVisual -> when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> listOf(
                Manifest.permission.READ_MEDIA_IMAGES,
                Manifest.permission.READ_MEDIA_VIDEO,
                Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED,
            )
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> listOf(
                Manifest.permission.READ_MEDIA_IMAGES,
                Manifest.permission.READ_MEDIA_VIDEO,
            )
            else -> listOf(Manifest.permission.READ_EXTERNAL_STORAGE)
        }
        PandaPermissionType.MediaAudio -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            listOf(Manifest.permission.READ_MEDIA_AUDIO)
        } else {
            listOf(Manifest.permission.READ_EXTERNAL_STORAGE)
        }
        is PandaPermissionType.CustomRuntime -> permission.permissions.filter { it.isNotBlank() }
        PandaPermissionType.AllFilesAccess -> if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            listOf(
                Manifest.permission.READ_EXTERNAL_STORAGE,
                Manifest.permission.WRITE_EXTERNAL_STORAGE,
            )
        } else {
            emptyList()
        }
        else -> emptyList()
    }

    internal fun isSpecialSettingsFlow(permission: PandaPermissionType): Boolean = when (permission) {
        PandaPermissionType.AllFilesAccess -> Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
        PandaPermissionType.Notifications -> Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU
        else -> permission.isSpecialSettingsAccess
    }

    private fun checkNotifications(
        context: Context,
        store: PermissionStore,
    ): PermissionStatus {
        val areEnabled = try {
            NotificationManagerCompat.from(context).areNotificationsEnabled()
        } catch (throwable: Throwable) {
            if (throwable is CancellationException) throw throwable
            false
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val runtimeGranted = isRuntimePermissionGranted(context, Manifest.permission.POST_NOTIFICATIONS)
            if (runtimeGranted && areEnabled) {
                return PermissionStatus.GRANTED
            }
            if (runtimeGranted && !areEnabled) {
                return PermissionStatus.DENIED
            }
            return resolveDeniedStatus(
                context = context,
                manifestPermissions = listOf(Manifest.permission.POST_NOTIFICATIONS),
                permissionId = PandaPermissionType.Notifications.id,
                store = store,
            )
        }
        return if (areEnabled) PermissionStatus.GRANTED else PermissionStatus.DENIED
    }

    private fun checkMediaImages(
        context: Context,
        store: PermissionStore,
    ): PermissionStatus {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            if (isRuntimePermissionGranted(context, Manifest.permission.READ_MEDIA_IMAGES)) {
                return PermissionStatus.GRANTED
            }
            if (isRuntimePermissionGranted(context, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)) {
                return PermissionStatus.PARTIAL_GRANTED
            }
            return resolveDeniedStatus(
                context = context,
                manifestPermissions = listOf(Manifest.permission.READ_MEDIA_IMAGES),
                permissionId = PandaPermissionType.MediaImages.id,
                store = store,
            )
        }
        val targetPerm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_IMAGES
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }
        return checkSingleRuntime(
            context = context,
            manifestPermission = targetPerm,
            permissionId = PandaPermissionType.MediaImages.id,
            store = store,
        )
    }

    private fun checkMediaVideo(
        context: Context,
        store: PermissionStore,
    ): PermissionStatus {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            if (isRuntimePermissionGranted(context, Manifest.permission.READ_MEDIA_VIDEO)) {
                return PermissionStatus.GRANTED
            }
            if (isRuntimePermissionGranted(context, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)) {
                return PermissionStatus.PARTIAL_GRANTED
            }
            return resolveDeniedStatus(
                context = context,
                manifestPermissions = listOf(Manifest.permission.READ_MEDIA_VIDEO),
                permissionId = PandaPermissionType.MediaVideo.id,
                store = store,
            )
        }
        val targetPerm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_VIDEO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }
        return checkSingleRuntime(
            context = context,
            manifestPermission = targetPerm,
            permissionId = PandaPermissionType.MediaVideo.id,
            store = store,
        )
    }

    private fun checkMediaVisual(
        context: Context,
        store: PermissionStore,
    ): PermissionStatus {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val imagesGranted = isRuntimePermissionGranted(context, Manifest.permission.READ_MEDIA_IMAGES)
            val videoGranted = isRuntimePermissionGranted(context, Manifest.permission.READ_MEDIA_VIDEO)
            if (imagesGranted && videoGranted) {
                return PermissionStatus.GRANTED
            }
            if (imagesGranted ||
                videoGranted ||
                isRuntimePermissionGranted(context, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
            ) {
                return PermissionStatus.PARTIAL_GRANTED
            }
            return resolveDeniedStatus(
                context = context,
                manifestPermissions = listOf(
                    Manifest.permission.READ_MEDIA_IMAGES,
                    Manifest.permission.READ_MEDIA_VIDEO,
                ),
                permissionId = PandaPermissionType.MediaVisual.id,
                store = store,
            )
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            return checkMultiRuntime(
                context = context,
                permissions = listOf(
                    Manifest.permission.READ_MEDIA_IMAGES,
                    Manifest.permission.READ_MEDIA_VIDEO,
                ),
                permissionId = PandaPermissionType.MediaVisual.id,
                store = store,
            )
        }
        return checkSingleRuntime(
            context = context,
            manifestPermission = Manifest.permission.READ_EXTERNAL_STORAGE,
            permissionId = PandaPermissionType.MediaVisual.id,
            store = store,
        )
    }

    private fun checkMediaAudio(
        context: Context,
        store: PermissionStore,
    ): PermissionStatus {
        val targetPerm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_AUDIO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }
        return checkSingleRuntime(
            context = context,
            manifestPermission = targetPerm,
            permissionId = PandaPermissionType.MediaAudio.id,
            store = store,
        )
    }

    private fun checkAllFilesAccess(
        context: Context,
        store: PermissionStore,
    ): PermissionStatus {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val granted = try {
                Environment.isExternalStorageManager()
            } catch (throwable: Throwable) {
                if (throwable is CancellationException) throw throwable
                false
            }
            return if (granted) PermissionStatus.GRANTED else PermissionStatus.DENIED
        }
        return checkMultiRuntime(
            context = context,
            permissions = listOf(
                Manifest.permission.READ_EXTERNAL_STORAGE,
                Manifest.permission.WRITE_EXTERNAL_STORAGE,
            ),
            permissionId = PandaPermissionType.AllFilesAccess.id,
            store = store,
        )
    }

    private fun checkUsageStats(context: Context): PermissionStatus = try {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager
        val mode = if (appOps != null) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                appOps.unsafeCheckOpNoThrow(
                    AppOpsManager.OPSTR_GET_USAGE_STATS,
                    Process.myUid(),
                    context.packageName,
                )
            } else {
                @Suppress("DEPRECATION")
                appOps.checkOpNoThrow(
                    AppOpsManager.OPSTR_GET_USAGE_STATS,
                    Process.myUid(),
                    context.packageName,
                )
            }
        } else {
            AppOpsManager.MODE_ERRORED
        }
        when (mode) {
            AppOpsManager.MODE_ALLOWED -> PermissionStatus.GRANTED
            AppOpsManager.MODE_DEFAULT -> {
                val pmGranted = context.checkCallingOrSelfPermission(
                    Manifest.permission.PACKAGE_USAGE_STATS,
                ) == PackageManager.PERMISSION_GRANTED
                if (pmGranted) PermissionStatus.GRANTED else PermissionStatus.DENIED
            }
            else -> PermissionStatus.DENIED
        }
    } catch (throwable: Throwable) {
        if (throwable is CancellationException) throw throwable
        PandaKitLog.warn(tag = LOG_TAG, message = "UsageStats check failed.", throwable = throwable)
        PermissionStatus.DENIED
    }

    private fun checkSystemOverlay(context: Context): PermissionStatus = try {
        if (Settings.canDrawOverlays(context)) PermissionStatus.GRANTED else PermissionStatus.DENIED
    } catch (throwable: Throwable) {
        if (throwable is CancellationException) throw throwable
        PermissionStatus.DENIED
    }

    private fun checkWriteSystemSettings(context: Context): PermissionStatus = try {
        if (Settings.System.canWrite(context)) PermissionStatus.GRANTED else PermissionStatus.DENIED
    } catch (throwable: Throwable) {
        if (throwable is CancellationException) throw throwable
        PermissionStatus.DENIED
    }

    private fun checkInstallUnknownApps(context: Context): PermissionStatus = try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            if (context.packageManager.canRequestPackageInstalls()) {
                PermissionStatus.GRANTED
            } else {
                PermissionStatus.DENIED
            }
        } else {
            PermissionStatus.GRANTED
        }
    } catch (throwable: Throwable) {
        if (throwable is CancellationException) throw throwable
        PermissionStatus.DENIED
    }

    private fun checkExactAlarm(context: Context): PermissionStatus = try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
            if (alarmManager?.canScheduleExactAlarms() == true) {
                PermissionStatus.GRANTED
            } else {
                PermissionStatus.DENIED
            }
        } else {
            PermissionStatus.GRANTED
        }
    } catch (throwable: Throwable) {
        if (throwable is CancellationException) throw throwable
        PermissionStatus.DENIED
    }

    private fun checkFullScreenIntent(context: Context): PermissionStatus = try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            if (NotificationManagerCompat.from(context).canUseFullScreenIntent()) {
                PermissionStatus.GRANTED
            } else {
                PermissionStatus.DENIED
            }
        } else {
            PermissionStatus.GRANTED
        }
    } catch (throwable: Throwable) {
        if (throwable is CancellationException) throw throwable
        PermissionStatus.DENIED
    }

    private fun checkNotificationListener(context: Context): PermissionStatus = try {
        val enabledPackages = NotificationManagerCompat.getEnabledListenerPackages(context)
        if (enabledPackages.contains(context.packageName)) {
            PermissionStatus.GRANTED
        } else {
            PermissionStatus.DENIED
        }
    } catch (throwable: Throwable) {
        if (throwable is CancellationException) throw throwable
        PermissionStatus.DENIED
    }

    private fun checkIgnoreBatteryOptimizations(context: Context): PermissionStatus = try {
        val powerManager = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        if (powerManager?.isIgnoringBatteryOptimizations(context.packageName) == true) {
            PermissionStatus.GRANTED
        } else {
            PermissionStatus.DENIED
        }
    } catch (throwable: Throwable) {
        if (throwable is CancellationException) throw throwable
        PermissionStatus.DENIED
    }

    private fun checkSingleRuntime(
        context: Context,
        manifestPermission: String,
        permissionId: String,
        store: PermissionStore,
    ): PermissionStatus {
        if (isRuntimePermissionGranted(context, manifestPermission)) {
            return PermissionStatus.GRANTED
        }
        return resolveDeniedStatus(
            context = context,
            manifestPermissions = listOf(manifestPermission),
            permissionId = permissionId,
            store = store,
        )
    }

    private fun checkMultiRuntime(
        context: Context,
        permissions: List<String>,
        permissionId: String,
        store: PermissionStore,
    ): PermissionStatus {
        val cleanPermissions = permissions.filter { it.isNotBlank() }
        if (cleanPermissions.isEmpty()) return PermissionStatus.GRANTED
        val missing = cleanPermissions.filterNot { perm -> isRuntimePermissionGranted(context, perm) }
        if (missing.isEmpty()) return PermissionStatus.GRANTED
        return resolveDeniedStatus(
            context = context,
            manifestPermissions = missing,
            permissionId = permissionId,
            store = store,
        )
    }

    private fun resolveDeniedStatus(
        context: Context,
        manifestPermissions: List<String>,
        permissionId: String,
        store: PermissionStore,
    ): PermissionStatus {
        val activity = context as? Activity ?: return PermissionStatus.DENIED
        if (!store.hasRequestedBefore(context = context, permissionId = permissionId)) {
            return PermissionStatus.DENIED
        }
        val shouldShowRationale = manifestPermissions.any { perm ->
            try {
                ActivityCompat.shouldShowRequestPermissionRationale(activity, perm)
            } catch (throwable: Throwable) {
                if (throwable is CancellationException) throw throwable
                false
            }
        }
        return if (!shouldShowRationale) {
            PermissionStatus.PERMANENTLY_DENIED
        } else {
            PermissionStatus.DENIED
        }
    }

    private fun isRuntimePermissionGranted(
        context: Context,
        manifestPermission: String,
    ): Boolean = try {
        ContextCompat.checkSelfPermission(context, manifestPermission) == PackageManager.PERMISSION_GRANTED
    } catch (throwable: Throwable) {
        if (throwable is CancellationException) throw throwable
        false
    }
}
