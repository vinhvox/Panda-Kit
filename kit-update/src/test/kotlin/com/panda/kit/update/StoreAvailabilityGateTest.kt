package com.panda.kit.update

import android.content.pm.ApplicationInfo
import com.google.android.play.core.install.model.InstallStatus
import com.google.android.play.core.install.model.UpdateAvailability
import com.panda.kit.update.internal.StoreAvailabilityGate
import com.panda.kit.update.internal.StoreSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StoreAvailabilityGateTest {

    @Test
    fun `takes the newer version play offers as the target`() {
        assertEquals(12L, resolve(snapshot(UpdateAvailability.UPDATE_AVAILABLE, availableVersionCode = 12L)))
    }

    @Test
    fun `has no target when play offers nothing newer even in force mode`() {
        val none = snapshot(UpdateAvailability.UPDATE_NOT_AVAILABLE, availableVersionCode = 0L)
        val installed = snapshot(UpdateAvailability.UPDATE_AVAILABLE, availableVersionCode = 10L)

        for (mode in listOf(UpdatePolicyMode.OPTION, UpdatePolicyMode.FORCE)) {
            assertNull(resolve(none, mode, lastReportedVersionCode = 12L))
            assertNull(resolve(installed, mode, lastReportedVersionCode = 12L))
        }
    }

    @Test
    fun `keeps the target while an update is in progress or downloaded`() {
        val inProgress = snapshot(UpdateAvailability.DEVELOPER_TRIGGERED_UPDATE_IN_PROGRESS, 11L)
        val downloaded = StoreSnapshot(
            updateAvailability = UpdateAvailability.UNKNOWN,
            availableVersionCode = 11L,
            installStatus = InstallStatus.DOWNLOADED,
        )

        assertEquals(11L, resolve(inProgress))
        assertEquals(11L, resolve(downloaded))
    }

    @Test
    fun `failed query keeps only a force gate play already reported`() {
        assertEquals(12L, resolve(null, UpdatePolicyMode.FORCE, lastReportedVersionCode = 12L))
        assertNull(resolve(null, UpdatePolicyMode.FORCE, lastReportedVersionCode = 10L))
        assertNull(resolve(null, UpdatePolicyMode.FORCE, lastReportedVersionCode = 0L))
        assertNull(resolve(null, UpdatePolicyMode.OPTION, lastReportedVersionCode = 12L))
    }

    @Test
    fun `only the app's own play listing can be verified`() {
        assertTrue(canVerify())
        assertTrue(canVerify(policy = UpdatePolicy(customPackageName = APP_PACKAGE)))
        assertFalse(canVerify(config = PandaUpdateConfig(shouldVerifyStoreAvailability = false)))
        assertFalse(canVerify(config = PandaUpdateConfig(customStoreUrl = "https://example.com/app")))
        assertFalse(canVerify(policy = UpdatePolicy(customStoreUrl = "https://example.com/app")))
        assertFalse(canVerify(policy = UpdatePolicy(customPackageName = "com.other.app")))
        assertFalse(canVerify(config = PandaUpdateConfig(customPackageNameForStore = "com.other.app")))
    }

    @Test
    fun `follows play only for an active policy`() {
        assertTrue(followsStore(UpdatePolicy()))
        assertFalse(followsStore(UpdatePolicy(mode = UpdatePolicyMode.OFF)))
        assertFalse(followsStore(UpdatePolicy(isEnabled = false)))
        assertFalse(followsStore(UpdatePolicy(), isSdkEnabled = false))
    }

    @Test
    fun `debug store version only stands in for play in a debuggable app`() {
        val config = PandaUpdateConfig(debugStoreVersionCode = 999L)

        val simulated = StoreAvailabilityGate.resolveDebugSnapshot(config, ApplicationInfo.FLAG_DEBUGGABLE)

        assertEquals(999L, resolve(simulated))
        assertNull(StoreAvailabilityGate.resolveDebugSnapshot(config, applicationFlags = 0))
        assertNull(StoreAvailabilityGate.resolveDebugSnapshot(PandaUpdateConfig(), ApplicationInfo.FLAG_DEBUGGABLE))
    }

    private fun canVerify(
        config: PandaUpdateConfig = PandaUpdateConfig(),
        policy: UpdatePolicy = UpdatePolicy(),
    ): Boolean = StoreAvailabilityGate.shouldVerifyWithPlay(
        appPackageName = APP_PACKAGE,
        config = config,
        policy = policy,
    )

    private fun followsStore(
        policy: UpdatePolicy,
        isSdkEnabled: Boolean = true,
    ): Boolean = StoreAvailabilityGate.followsStoreVersion(
        appPackageName = APP_PACKAGE,
        config = PandaUpdateConfig(),
        status = UpdateStatusSnapshot(
            isEnabled = isSdkEnabled,
            installedVersionCode = 10L,
            activePolicy = policy,
            dismissCount = 0,
            skippedVersionCode = 0L,
            lastShownAtMillis = 0L,
        ),
    )

    private fun resolve(
        snapshot: StoreSnapshot?,
        policyMode: UpdatePolicyMode = UpdatePolicyMode.OPTION,
        lastReportedVersionCode: Long = 0L,
    ): Long? = StoreAvailabilityGate.resolveStoreVersionCode(
        snapshot = snapshot,
        installedVersionCode = 10L,
        policyMode = policyMode,
        lastReportedVersionCode = lastReportedVersionCode,
    )

    private fun snapshot(availability: Int, availableVersionCode: Long) = StoreSnapshot(
        updateAvailability = availability,
        availableVersionCode = availableVersionCode,
        installStatus = InstallStatus.UNKNOWN,
    )

    private companion object {
        const val APP_PACKAGE = "com.panda.kit.sample"
    }
}
