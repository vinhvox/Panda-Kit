package com.panda.kit.feedback.internal

import android.app.ActivityManager
import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import android.os.StatFs
import com.panda.kit.core.PandaKit
import com.panda.kit.core.PandaKitLog
import com.panda.kit.feedback.FeedbackDeviceMetadata
import com.panda.kit.feedback.PandaFeedbackConfig
import java.util.Locale
import kotlin.coroutines.cancellation.CancellationException

internal object FeedbackDeviceCollector {
    private const val LOG_TAG: String = "PandaFeedbackDevice"
    private const val BYTES_PER_MB: Long = 1024L * 1024L
    private const val DEFAULT_ZERO: Long = 0L

    internal fun collect(
        context: Context,
        config: PandaFeedbackConfig,
    ): FeedbackDeviceMetadata {
        val packageName = resolvePackageName(context)
        val packageInfo = resolvePackageInfo(context, packageName)
        val appVersionName = packageInfo?.versionName.orEmpty()
        val appVersionCode = resolveVersionCode(packageInfo)
        val (totalRamMb, availableRamMb) = resolveRamMb(context)
        val freeStorageMb = resolveFreeStorageMb(context)
        val localeTag = resolveLocaleTag(context = context, config = config)

        return FeedbackDeviceMetadata(
            appPackageName = packageName,
            appVersionName = appVersionName,
            appVersionCode = appVersionCode,
            deviceManufacturer = Build.MANUFACTURER.orEmpty(),
            deviceModel = Build.MODEL.orEmpty(),
            androidRelease = Build.VERSION.RELEASE.orEmpty(),
            sdkInt = Build.VERSION.SDK_INT,
            totalRamMb = totalRamMb,
            availableRamMb = availableRamMb,
            freeStorageMb = freeStorageMb,
            localeTag = localeTag,
        )
    }

    internal fun collectCustomMetadata(
        context: Context,
        config: PandaFeedbackConfig,
    ): Map<String, String> {
        val provider = config.customMetadataProvider ?: return emptyMap()
        return try {
            provider.invoke(context).toMap()
        } catch (throwable: Throwable) {
            if (throwable is CancellationException) throw throwable
            PandaKitLog.warn(
                tag = LOG_TAG,
                message = "customMetadataProvider threw an exception.",
                throwable = throwable,
            )
            emptyMap()
        }
    }

    private fun resolvePackageName(context: Context): String = try {
        context.packageName.orEmpty()
    } catch (throwable: Throwable) {
        if (throwable is CancellationException) throw throwable
        ""
    }

    private fun resolvePackageInfo(
        context: Context,
        packageName: String,
    ): PackageInfo? {
        if (packageName.isBlank()) return null
        return try {
            val packageManager = context.packageManager ?: return null
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                packageManager.getPackageInfo(
                    packageName,
                    PackageManager.PackageInfoFlags.of(0L),
                )
            } else {
                @Suppress("DEPRECATION")
                packageManager.getPackageInfo(packageName, 0)
            }
        } catch (throwable: Throwable) {
            if (throwable is CancellationException) throw throwable
            PandaKitLog.warn(
                tag = LOG_TAG,
                message = "Failed to resolve PackageInfo for feedback metadata.",
                throwable = throwable,
            )
            null
        }
    }

    private fun resolveVersionCode(packageInfo: PackageInfo?): Long {
        if (packageInfo == null) return DEFAULT_ZERO
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                packageInfo.longVersionCode
            } else {
                @Suppress("DEPRECATION")
                packageInfo.versionCode.toLong()
            }
        } catch (throwable: Throwable) {
            if (throwable is CancellationException) throw throwable
            DEFAULT_ZERO
        }
    }

    private fun resolveRamMb(context: Context): Pair<Long, Long> = try {
        val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        if (activityManager == null) {
            DEFAULT_ZERO to DEFAULT_ZERO
        } else {
            val memoryInfo = ActivityManager.MemoryInfo()
            activityManager.getMemoryInfo(memoryInfo)
            (memoryInfo.totalMem / BYTES_PER_MB) to (memoryInfo.availMem / BYTES_PER_MB)
        }
    } catch (throwable: Throwable) {
        if (throwable is CancellationException) throw throwable
        DEFAULT_ZERO to DEFAULT_ZERO
    }

    private fun resolveFreeStorageMb(context: Context): Long = try {
        val filesDirPath = context.filesDir?.absolutePath
        if (filesDirPath.isNullOrBlank()) {
            DEFAULT_ZERO
        } else {
            val statFs = StatFs(filesDirPath)
            statFs.availableBytes / BYTES_PER_MB
        }
    } catch (throwable: Throwable) {
        if (throwable is CancellationException) throw throwable
        DEFAULT_ZERO
    }

    private fun resolveLocaleTag(
        context: Context,
        config: PandaFeedbackConfig,
    ): String {
        val customLocale = try {
            config.localeProvider?.invoke(context)
        } catch (throwable: Throwable) {
            if (throwable is CancellationException) throw throwable
            null
        }
        val resolvedLocale = customLocale ?: PandaKit.resolveLocale(context) ?: Locale.getDefault()
        return resolvedLocale.toLanguageTag()
    }
}
