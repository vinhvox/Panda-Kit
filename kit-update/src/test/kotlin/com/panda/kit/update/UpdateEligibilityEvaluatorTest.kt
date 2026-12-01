package com.panda.kit.update

import com.panda.kit.update.internal.UpdateEligibilityEvaluator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

public class UpdateEligibilityEvaluatorTest {

    @Test
    public fun `returns DISABLED when sdk status or policy is disabled or mode is OFF`() {
        val disabledStatus = UpdateStatusSnapshot(
            isEnabled = false,
            installedVersionCode = 10L,
            activePolicy = UpdatePolicy(
                isEnabled = true,
                minSupportedVersionCode = 20L,
                latestVersionCode = 30L,
            ),
            dismissCount = 0,
            skippedVersionCode = 0L,
            lastShownAtMillis = 0L,
        )

        val sdkDisabledEval = UpdateEligibilityEvaluator.evaluate(
            status = disabledStatus,
            config = PandaUpdateConfig(),
            nowMillis = 100_000L,
        )
        assertEquals(UpdateRequirement.None, sdkDisabledEval.requirement)
        assertEquals(UpdateSkipReason.DISABLED, sdkDisabledEval.skipReason)
        assertFalse(sdkDisabledEval.shouldPrompt)

        val policyDisabledEval = UpdateEligibilityEvaluator.evaluate(
            status = disabledStatus.copy(
                isEnabled = true,
                activePolicy = disabledStatus.activePolicy.copy(isEnabled = false),
            ),
            config = PandaUpdateConfig(),
            nowMillis = 100_000L,
        )
        assertEquals(UpdateRequirement.None, policyDisabledEval.requirement)
        assertEquals(UpdateSkipReason.DISABLED, policyDisabledEval.skipReason)

        val modeOffEval = UpdateEligibilityEvaluator.evaluate(
            status = disabledStatus.copy(
                isEnabled = true,
                activePolicy = disabledStatus.activePolicy.copy(
                    isEnabled = true,
                    mode = UpdatePolicyMode.OFF,
                ),
            ),
            config = PandaUpdateConfig(),
            nowMillis = 100_000L,
        )
        assertEquals(UpdateRequirement.None, modeOffEval.requirement)
        assertEquals(UpdateSkipReason.DISABLED, modeOffEval.skipReason)
        assertFalse(modeOffEval.shouldPrompt)

        val factoryDisabledEval = UpdateEligibilityEvaluator.evaluate(
            status = disabledStatus.copy(
                isEnabled = true,
                activePolicy = UpdatePolicy.disabled(),
            ),
            config = PandaUpdateConfig(),
            nowMillis = 100_000L,
        )
        assertEquals(UpdateRequirement.None, factoryDisabledEval.requirement)
        assertEquals(UpdateSkipReason.DISABLED, factoryDisabledEval.skipReason)
    }

    @Test
    public fun `requires FORCE when installed is below minSupportedVersionCode and ignores cooldown dismiss and skip`() {
        val status = UpdateStatusSnapshot(
            isEnabled = true,
            installedVersionCode = 15L,
            activePolicy = UpdatePolicy(
                isEnabled = true,
                minSupportedVersionCode = 20L,
                latestVersionCode = 25L,
                latestVersionName = "2.5.0",
                mode = UpdatePolicyMode.AUTO,
            ),
            dismissCount = 99,
            skippedVersionCode = 25L,
            lastShownAtMillis = 99_999L,
        )
        val config = PandaUpdateConfig(
            cooldownMillis = 86_400_000L,
            maxDismissCount = 1,
        )

        val evaluation = UpdateEligibilityEvaluator.evaluate(
            status = status,
            config = config,
            nowMillis = 100_000L,
        )

        assertTrue(evaluation.shouldPrompt)
        assertNull(evaluation.skipReason)
        assertEquals(
            UpdateRequirement.Required(
                priorityMode = UpdatePriorityMode.FORCE,
                targetVersionCode = 25L,
                targetVersionName = "2.5.0",
            ),
            evaluation.requirement,
        )
    }

    @Test
    public fun `requires FORCE when policy mode is FORCE and installed is below latestVersionCode`() {
        val status = UpdateStatusSnapshot(
            isEnabled = true,
            installedVersionCode = 22L,
            activePolicy = UpdatePolicy(
                minSupportedVersionCode = 20L,
                latestVersionCode = 25L,
                latestVersionName = "2.5.0",
                mode = UpdatePolicyMode.FORCE,
            ),
            dismissCount = 10,
            skippedVersionCode = 25L,
            lastShownAtMillis = 50_000L,
        )

        val evaluation = UpdateEligibilityEvaluator.evaluate(
            status = status,
            config = PandaUpdateConfig(cooldownMillis = 60_000L, maxDismissCount = 2),
            nowMillis = 55_000L,
        )

        assertTrue(evaluation.shouldPrompt)
        assertNull(evaluation.skipReason)
        assertEquals(
            UpdateRequirement.Required(
                priorityMode = UpdatePriorityMode.FORCE,
                targetVersionCode = 25L,
                targetVersionName = "2.5.0",
            ),
            evaluation.requirement,
        )
    }

    @Test
    public fun `requires FLEXIBLE when installed is at least minSupported but below latestVersionCode`() {
        val status = UpdateStatusSnapshot(
            isEnabled = true,
            installedVersionCode = 20L,
            activePolicy = UpdatePolicy(
                minSupportedVersionCode = 20L,
                latestVersionCode = 25L,
                latestVersionName = "2.5.0",
                mode = UpdatePolicyMode.AUTO,
            ),
            dismissCount = 1,
            skippedVersionCode = 0L,
            lastShownAtMillis = 10_000L,
        )

        val evaluation = UpdateEligibilityEvaluator.evaluate(
            status = status,
            config = PandaUpdateConfig(cooldownMillis = 5_000L, maxDismissCount = 3),
            nowMillis = 20_000L,
        )

        assertTrue(evaluation.shouldPrompt)
        assertNull(evaluation.skipReason)
        assertEquals(
            UpdateRequirement.Required(
                priorityMode = UpdatePriorityMode.FLEXIBLE,
                targetVersionCode = 25L,
                targetVersionName = "2.5.0",
            ),
            evaluation.requirement,
        )
    }

    @Test
    public fun `returns UP_TO_DATE when installed meets or exceeds targetVersionCode`() {
        val status = UpdateStatusSnapshot(
            isEnabled = true,
            installedVersionCode = 25L,
            activePolicy = UpdatePolicy(
                minSupportedVersionCode = 20L,
                latestVersionCode = 25L,
                mode = UpdatePolicyMode.FORCE,
            ),
            dismissCount = 0,
            skippedVersionCode = 0L,
            lastShownAtMillis = 0L,
        )

        val evaluation = UpdateEligibilityEvaluator.evaluate(
            status = status,
            config = PandaUpdateConfig(),
            nowMillis = 100_000L,
        )

        assertFalse(evaluation.shouldPrompt)
        assertEquals(UpdateRequirement.None, evaluation.requirement)
        assertEquals(UpdateSkipReason.UP_TO_DATE, evaluation.skipReason)
    }

    @Test
    public fun `returns UP_TO_DATE when policy version codes are unset zero even if mode is FORCE`() {
        val unsetForceStatus = UpdateStatusSnapshot(
            isEnabled = true,
            installedVersionCode = 10L,
            activePolicy = UpdatePolicy(
                isEnabled = true,
                minSupportedVersionCode = 0L,
                latestVersionCode = 0L,
                mode = UpdatePolicyMode.FORCE,
            ),
            dismissCount = 0,
            skippedVersionCode = 0L,
            lastShownAtMillis = 0L,
        )

        val evaluation = UpdateEligibilityEvaluator.evaluate(
            status = unsetForceStatus,
            config = PandaUpdateConfig(),
            nowMillis = 100_000L,
        )

        assertFalse(evaluation.shouldPrompt)
        assertEquals(UpdateRequirement.None, evaluation.requirement)
        assertEquals(UpdateSkipReason.UP_TO_DATE, evaluation.skipReason)
    }

    @Test
    public fun `skips FLEXIBLE update for VERSION_SKIPPED MAX_DISMISS_COUNT_REACHED and COOLDOWN_ACTIVE`() {
        val baseStatus = UpdateStatusSnapshot(
            isEnabled = true,
            installedVersionCode = 10L,
            activePolicy = UpdatePolicy(
                minSupportedVersionCode = 5L,
                latestVersionCode = 15L,
                mode = UpdatePolicyMode.FLEXIBLE,
            ),
            dismissCount = 0,
            skippedVersionCode = 0L,
            lastShownAtMillis = 0L,
        )
        val config = PandaUpdateConfig(
            cooldownMillis = 60_000L,
            maxDismissCount = 3,
        )

        val skippedVersionEval = UpdateEligibilityEvaluator.evaluate(
            status = baseStatus.copy(skippedVersionCode = 15L),
            config = config,
            nowMillis = 200_000L,
        )
        assertFalse(skippedVersionEval.shouldPrompt)
        assertEquals(UpdateSkipReason.VERSION_SKIPPED, skippedVersionEval.skipReason)

        val maxDismissEval = UpdateEligibilityEvaluator.evaluate(
            status = baseStatus.copy(dismissCount = 3),
            config = config,
            nowMillis = 200_000L,
        )
        assertFalse(maxDismissEval.shouldPrompt)
        assertEquals(UpdateSkipReason.MAX_DISMISS_COUNT_REACHED, maxDismissEval.skipReason)

        val cooldownEval = UpdateEligibilityEvaluator.evaluate(
            status = baseStatus.copy(lastShownAtMillis = 150_000L),
            config = config,
            nowMillis = 190_000L,
        )
        assertFalse(cooldownEval.shouldPrompt)
        assertEquals(UpdateSkipReason.COOLDOWN_ACTIVE, cooldownEval.skipReason)

        val clockRollbackEval = UpdateEligibilityEvaluator.evaluate(
            status = baseStatus.copy(lastShownAtMillis = 500_000L),
            config = config,
            nowMillis = 100_000L,
        )
        assertTrue(clockRollbackEval.shouldPrompt)
        assertNull(clockRollbackEval.skipReason)
    }

    @Test
    public fun `policy cooldown and maxDismiss overrides take precedence over config defaults`() {
        val status = UpdateStatusSnapshot(
            isEnabled = true,
            installedVersionCode = 10L,
            activePolicy = UpdatePolicy(
                latestVersionCode = 20L,
                cooldownMillisOverride = 120_000L,
                maxDismissCountOverride = 1,
            ),
            dismissCount = 1,
            skippedVersionCode = 0L,
            lastShownAtMillis = 100_000L,
        )
        val permissiveConfig = PandaUpdateConfig(
            cooldownMillis = 1_000L,
            maxDismissCount = 10,
        )

        val dismissOverrideEval = UpdateEligibilityEvaluator.evaluate(
            status = status,
            config = permissiveConfig,
            nowMillis = 500_000L,
        )
        assertEquals(UpdateSkipReason.MAX_DISMISS_COUNT_REACHED, dismissOverrideEval.skipReason)

        val cooldownOverrideEval = UpdateEligibilityEvaluator.evaluate(
            status = status.copy(dismissCount = 0),
            config = permissiveConfig,
            nowMillis = 150_000L,
        )
        assertEquals(UpdateSkipReason.COOLDOWN_ACTIVE, cooldownOverrideEval.skipReason)
    }

    @Test
    public fun `option update with appLaunchInterval 1 shows every launch and allows unlimited dismissals when maxDismissCount is 0`() {
        val policy = UpdatePolicy.optionUpdate(
            latestVersionCode = 30L,
            appLaunchInterval = 1,
            maxDismissCount = PandaUpdateConfig.UNLIMITED_DISMISS_COUNT,
            latestVersionName = "3.0.0",
        )
        val config = PandaUpdateConfig()

        for (launchCount in listOf(0, 1, 2, 5, 25)) {
            val evaluation = UpdateEligibilityEvaluator.evaluate(
                status = UpdateStatusSnapshot(
                    isEnabled = true,
                    installedVersionCode = 20L,
                    activePolicy = policy,
                    appLaunchCount = launchCount,
                    dismissCount = 50,
                    skippedVersionCode = 0L,
                    lastShownAtMillis = 99_000L,
                ),
                config = config,
                nowMillis = 100_000L,
            )
            assertTrue("Expected prompt on launchCount=$launchCount", evaluation.shouldPrompt)
            assertNull(evaluation.skipReason)
            assertEquals(
                UpdateRequirement.Required(
                    priorityMode = UpdatePriorityMode.FLEXIBLE,
                    targetVersionCode = 30L,
                    targetVersionName = "3.0.0",
                ),
                evaluation.requirement,
            )
        }
    }

    @Test
    public fun `option update with appLaunchInterval 3 prompts on 1st 4th and 7th launches and skips intermediate launches`() {
        val policy = UpdatePolicy.optionUpdate(
            latestVersionCode = 40L,
            appLaunchInterval = 3,
            latestVersionName = "4.0.0",
        )
        val config = PandaUpdateConfig()

        val expectedShouldPromptByLaunchCount = listOf(
            0 to true,
            1 to false,
            2 to false,
            3 to true,
            4 to false,
            5 to false,
            6 to true,
        )

        for ((appLaunchCount, expectedShouldPrompt) in expectedShouldPromptByLaunchCount) {
            val evaluation = UpdateEligibilityEvaluator.evaluate(
                status = UpdateStatusSnapshot(
                    isEnabled = true,
                    installedVersionCode = 25L,
                    activePolicy = policy,
                    appLaunchCount = appLaunchCount,
                    dismissCount = 4,
                    skippedVersionCode = 0L,
                    lastShownAtMillis = 0L,
                ),
                config = config,
                nowMillis = 200_000L,
            )
            assertEquals(
                "Unexpected shouldPrompt for appLaunchCount=$appLaunchCount",
                expectedShouldPrompt,
                evaluation.shouldPrompt,
            )
            if (expectedShouldPrompt) {
                assertNull(evaluation.skipReason)
            } else {
                assertEquals(UpdateSkipReason.LAUNCH_INTERVAL_NOT_REACHED, evaluation.skipReason)
            }
            assertEquals(
                UpdateRequirement.Required(
                    priorityMode = UpdatePriorityMode.FLEXIBLE,
                    targetVersionCode = 40L,
                    targetVersionName = "4.0.0",
                ),
                evaluation.requirement,
            )
        }
    }

    @Test
    public fun `forceUpdate factory ignores appLaunchInterval and always requires FORCE`() {
        val forcePolicy = UpdatePolicy.forceUpdate(
            targetVersionCode = 50L,
            latestVersionName = "5.0.0",
        )
        val evaluation = UpdateEligibilityEvaluator.evaluate(
            status = UpdateStatusSnapshot(
                isEnabled = true,
                installedVersionCode = 40L,
                activePolicy = forcePolicy,
                appLaunchCount = 1,
                dismissCount = 10,
                skippedVersionCode = 50L,
                lastShownAtMillis = 99_999L,
            ),
            config = PandaUpdateConfig(appLaunchInterval = 5, maxDismissCount = 1, cooldownMillis = 60_000L),
            nowMillis = 100_000L,
        )
        assertTrue(evaluation.shouldPrompt)
        assertNull(evaluation.skipReason)
        assertEquals(
            UpdateRequirement.Required(
                priorityMode = UpdatePriorityMode.FORCE,
                targetVersionCode = 50L,
                targetVersionName = "5.0.0",
            ),
            evaluation.requirement,
        )
    }

    @Test
    public fun `returns DIALOG_ALREADY_SHOWING when isDialogShowing is true for both FLEXIBLE and FORCE`() {
        val flexibleStatus = UpdateStatusSnapshot(
            isEnabled = true,
            installedVersionCode = 10L,
            activePolicy = UpdatePolicy.optionUpdate(
                latestVersionCode = 20L,
                latestVersionName = "2.0.0",
            ),
            dismissCount = 0,
            skippedVersionCode = 0L,
            lastShownAtMillis = 0L,
        )
        val flexibleEval = UpdateEligibilityEvaluator.evaluate(
            status = flexibleStatus,
            config = PandaUpdateConfig(),
            nowMillis = 100_000L,
            isDialogShowing = true,
        )
        assertFalse(flexibleEval.shouldPrompt)
        assertEquals(UpdateSkipReason.DIALOG_ALREADY_SHOWING, flexibleEval.skipReason)
        assertEquals(
            UpdateRequirement.Required(
                priorityMode = UpdatePriorityMode.FLEXIBLE,
                targetVersionCode = 20L,
                targetVersionName = "2.0.0",
            ),
            flexibleEval.requirement,
        )

        val forceStatus = flexibleStatus.copy(
            activePolicy = UpdatePolicy.forceUpdate(
                targetVersionCode = 20L,
                latestVersionName = "2.0.0",
            ),
        )
        val forceEval = UpdateEligibilityEvaluator.evaluate(
            status = forceStatus,
            config = PandaUpdateConfig(),
            nowMillis = 100_000L,
            isDialogShowing = true,
        )
        assertFalse(forceEval.shouldPrompt)
        assertEquals(UpdateSkipReason.DIALOG_ALREADY_SHOWING, forceEval.skipReason)
        assertEquals(
            UpdateRequirement.Required(
                priorityMode = UpdatePriorityMode.FORCE,
                targetVersionCode = 20L,
                targetVersionName = "2.0.0",
            ),
            forceEval.requirement,
        )
    }
}
