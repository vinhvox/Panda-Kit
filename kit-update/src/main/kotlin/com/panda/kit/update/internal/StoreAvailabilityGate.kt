package com.panda.kit.update.internal

import android.content.pm.ApplicationInfo
import com.google.android.play.core.install.model.InstallStatus
import com.google.android.play.core.install.model.UpdateAvailability
import com.panda.kit.update.PandaUpdateConfig
import com.panda.kit.update.UpdatePolicy
import com.panda.kit.update.UpdatePolicyMode
import com.panda.kit.update.UpdateStatusSnapshot

internal data class StoreSnapshot(
    val updateAvailability: Int,
    val availableVersionCode: Long,
    val installStatus: Int,
)

internal object StoreAvailabilityGate {
    /** Play only knows about its own listing, so custom store destinations cannot be verified. */
    internal fun shouldVerifyWithPlay(
        appPackageName: String,
        config: PandaUpdateConfig,
        policy: UpdatePolicy,
    ): Boolean {
        val targetPackageName = policy.customPackageName.trim()
            .ifBlank { config.customPackageNameForStore.trim() }
        return config.shouldVerifyStoreAvailability &&
            policy.customStoreUrl.isBlank() &&
            config.customStoreUrl.isBlank() &&
            (targetPackageName.isBlank() || targetPackageName == appPackageName)
    }

    /** The update target is whatever Play offers this device. */
    internal fun followsStoreVersion(
        appPackageName: String,
        config: PandaUpdateConfig,
        status: UpdateStatusSnapshot,
        isStoreSimulated: Boolean = false,
    ): Boolean {
        val policy = status.activePolicy
        return status.isEnabled &&
            policy.isEnabled &&
            policy.mode != UpdatePolicyMode.OFF &&
            (isStoreSimulated || shouldVerifyWithPlay(appPackageName, config, policy))
    }

    /** Stands in for Play's answer, only in a debuggable host app. */
    internal fun resolveDebugSnapshot(
        config: PandaUpdateConfig,
        applicationFlags: Int,
    ): StoreSnapshot? = config.debugStoreVersionCode
        ?.takeIf { applicationFlags and ApplicationInfo.FLAG_DEBUGGABLE != 0 }
        ?.let { versionCode ->
            StoreSnapshot(
                updateAvailability = UpdateAvailability.UPDATE_AVAILABLE,
                availableVersionCode = versionCode,
                installStatus = InstallStatus.UNKNOWN,
            )
        }

    /**
     * The version to prompt for, or null when there is nothing newer. [snapshot] is null when Google Play
     * could not be queried; a force gate must not be bypassed that way, so the last version Play reported stands in.
     */
    internal fun resolveStoreVersionCode(
        snapshot: StoreSnapshot?,
        installedVersionCode: Long,
        policyMode: UpdatePolicyMode,
        lastReportedVersionCode: Long,
    ): Long? {
        if (snapshot == null) {
            return lastReportedVersionCode.takeIf { policyMode == UpdatePolicyMode.FORCE && it > installedVersionCode }
        }
        val isOffered = snapshot.installStatus == InstallStatus.DOWNLOADED ||
            snapshot.updateAvailability == UpdateAvailability.DEVELOPER_TRIGGERED_UPDATE_IN_PROGRESS ||
            snapshot.updateAvailability == UpdateAvailability.UPDATE_AVAILABLE
        return snapshot.availableVersionCode.takeIf { isOffered && it > installedVersionCode }
    }
}
