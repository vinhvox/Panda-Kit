package com.panda.kit.update.internal

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import com.panda.kit.core.PandaKitLog
import com.panda.kit.update.PandaUpdateConfig
import com.panda.kit.update.UpdateEvaluation
import com.panda.kit.update.UpdatePolicy
import com.panda.kit.update.UpdatePolicyMode
import com.panda.kit.update.UpdatePriorityMode
import com.panda.kit.update.UpdateRequirement
import com.panda.kit.update.UpdateSkipReason
import com.panda.kit.update.UpdateStatusSnapshot
import kotlin.coroutines.cancellation.CancellationException

internal object UpdateEligibilityEvaluator {
    private const val FALLBACK_VERSION_CODE: Long = 0L
    private const val MIN_NON_NEGATIVE_LONG: Long = 0L
    private const val MIN_NON_NEGATIVE_INT: Int = 0
    private const val LAUNCH_NUMBER_OFFSET: Int = 1
    private const val LAUNCH_INTERVAL_MATCH_REMAINDER: Int = 0
    private const val PACKAGE_INFO_ZERO_FLAGS_LONG: Long = 0L
    private const val PACKAGE_INFO_ZERO_FLAGS_INT: Int = 0
    private const val LOG_TAG: String = "PandaUpdateEligibility"

    internal fun resolveInstalledVersionCode(context: Context): Long = try {
        val packageName = context.packageName.orEmpty().trim()
        if (packageName.isBlank()) {
            FALLBACK_VERSION_CODE
        } else {
            val packageManager = context.packageManager
            val packageInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                packageManager.getPackageInfo(
                    packageName,
                    PackageManager.PackageInfoFlags.of(PACKAGE_INFO_ZERO_FLAGS_LONG),
                )
            } else {
                @Suppress("DEPRECATION")
                packageManager.getPackageInfo(packageName, PACKAGE_INFO_ZERO_FLAGS_INT)
            }
            val rawVersionCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                packageInfo.longVersionCode
            } else {
                @Suppress("DEPRECATION")
                packageInfo.versionCode.toLong()
            }
            rawVersionCode.coerceAtLeast(FALLBACK_VERSION_CODE)
        }
    } catch (throwable: Throwable) {
        if (throwable is CancellationException) throw throwable
        PandaKitLog.warn(
            tag = LOG_TAG,
            message = "Unable to resolve installed version code; defaulting to 0L.",
            throwable = throwable,
        )
        FALLBACK_VERSION_CODE
    }

    internal fun evaluate(
        status: UpdateStatusSnapshot,
        config: PandaUpdateConfig,
        nowMillis: Long,
        isDialogShowing: Boolean = false,
    ): UpdateEvaluation {
        val policy = status.activePolicy
        val installedVersionCode = status.installedVersionCode.coerceAtLeast(MIN_NON_NEGATIVE_LONG)

        if (!status.isEnabled || !policy.isEnabled || policy.mode == UpdatePolicyMode.OFF) {
            return UpdateEvaluation(
                installedVersionCode = installedVersionCode,
                requirement = UpdateRequirement.None,
                skipReason = UpdateSkipReason.DISABLED,
            )
        }

        val minSupportedVersionCode = policy.minSupportedVersionCode.coerceAtLeast(MIN_NON_NEGATIVE_LONG)
        val latestVersionCode = policy.latestVersionCode.coerceAtLeast(MIN_NON_NEGATIVE_LONG)
        val targetVersionCode = maxOf(latestVersionCode, minSupportedVersionCode)

        if (targetVersionCode <= MIN_NON_NEGATIVE_LONG) {
            return UpdateEvaluation(
                installedVersionCode = installedVersionCode,
                requirement = UpdateRequirement.None,
                skipReason = UpdateSkipReason.UP_TO_DATE,
            )
        }

        val requirement: UpdateRequirement.Required = when {
            installedVersionCode < minSupportedVersionCode -> UpdateRequirement.Required(
                priorityMode = UpdatePriorityMode.FORCE,
                targetVersionCode = targetVersionCode,
                targetVersionName = policy.latestVersionName,
            )
            installedVersionCode < latestVersionCode -> {
                val priorityMode = if (policy.mode == UpdatePolicyMode.FORCE) {
                    UpdatePriorityMode.FORCE
                } else {
                    UpdatePriorityMode.FLEXIBLE
                }
                UpdateRequirement.Required(
                    priorityMode = priorityMode,
                    targetVersionCode = targetVersionCode,
                    targetVersionName = policy.latestVersionName,
                )
            }
            else -> return UpdateEvaluation(
                installedVersionCode = installedVersionCode,
                requirement = UpdateRequirement.None,
                skipReason = UpdateSkipReason.UP_TO_DATE,
            )
        }

        if (isDialogShowing) {
            return UpdateEvaluation(
                installedVersionCode = installedVersionCode,
                requirement = requirement,
                skipReason = UpdateSkipReason.DIALOG_ALREADY_SHOWING,
            )
        }

        if (requirement.priorityMode == UpdatePriorityMode.FORCE) {
            return UpdateEvaluation(
                installedVersionCode = installedVersionCode,
                requirement = requirement,
                skipReason = null,
            )
        }

        if (status.skippedVersionCode > MIN_NON_NEGATIVE_LONG &&
            status.skippedVersionCode >= requirement.targetVersionCode
        ) {
            return UpdateEvaluation(
                installedVersionCode = installedVersionCode,
                requirement = requirement,
                skipReason = UpdateSkipReason.VERSION_SKIPPED,
            )
        }

        val effectiveMaxDismissCount = (policy.maxDismissCountOverride ?: config.maxDismissCount)
            .coerceAtLeast(MIN_NON_NEGATIVE_INT)
        if (effectiveMaxDismissCount > PandaUpdateConfig.UNLIMITED_DISMISS_COUNT &&
            status.dismissCount >= effectiveMaxDismissCount
        ) {
            return UpdateEvaluation(
                installedVersionCode = installedVersionCode,
                requirement = requirement,
                skipReason = UpdateSkipReason.MAX_DISMISS_COUNT_REACHED,
            )
        }

        val effectiveCooldownMillis = (policy.cooldownMillisOverride ?: config.cooldownMillis)
            .coerceAtLeast(MIN_NON_NEGATIVE_LONG)
        if (status.lastShownAtMillis > MIN_NON_NEGATIVE_LONG &&
            effectiveCooldownMillis > MIN_NON_NEGATIVE_LONG
        ) {
            val elapsedMillis = nowMillis - status.lastShownAtMillis
            if (elapsedMillis in MIN_NON_NEGATIVE_LONG until effectiveCooldownMillis) {
                return UpdateEvaluation(
                    installedVersionCode = installedVersionCode,
                    requirement = requirement,
                    skipReason = UpdateSkipReason.COOLDOWN_ACTIVE,
                )
            }
        }

        val effectiveLaunchInterval = (policy.appLaunchIntervalOverride ?: config.appLaunchInterval)
            .coerceAtLeast(UpdatePolicy.DEFAULT_APP_LAUNCH_INTERVAL)
        val sanitizedLaunchCount = status.appLaunchCount.coerceAtLeast(MIN_NON_NEGATIVE_INT)
        val nextLaunchNumber = if (sanitizedLaunchCount < Int.MAX_VALUE) {
            sanitizedLaunchCount + LAUNCH_NUMBER_OFFSET
        } else {
            Int.MAX_VALUE
        }
        if ((nextLaunchNumber - LAUNCH_NUMBER_OFFSET) % effectiveLaunchInterval != LAUNCH_INTERVAL_MATCH_REMAINDER) {
            return UpdateEvaluation(
                installedVersionCode = installedVersionCode,
                requirement = requirement,
                skipReason = UpdateSkipReason.LAUNCH_INTERVAL_NOT_REACHED,
            )
        }

        return UpdateEvaluation(
            installedVersionCode = installedVersionCode,
            requirement = requirement,
            skipReason = null,
        )
    }
}
