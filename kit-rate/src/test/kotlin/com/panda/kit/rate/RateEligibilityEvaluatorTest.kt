package com.panda.kit.rate

import com.panda.kit.rate.internal.RateEligibilityEvaluator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

public class RateEligibilityEvaluatorTest {

    @Test
    public fun `returns DISABLED when status is disabled`() {
        val disabledStatus = RateStatusSnapshot(
            isEnabled = false,
            hasRated = true,
            lastSubmittedStars = 5,
            dismissCount = 10,
            lastShownAtMillis = 10_000L,
        )
        val config = PandaRateConfig(
            cooldownMillis = 60_000L,
            maxDismissCount = 3,
        )

        assertEquals(
            RateSkipReason.DISABLED,
            RateEligibilityEvaluator.evaluateEligibility(
                status = disabledStatus,
                config = config,
                nowMillis = 15_000L,
            ),
        )
    }

    @Test
    public fun `returns ALREADY_RATED when user has previously submitted rating`() {
        val ratedStatus = RateStatusSnapshot(
            isEnabled = true,
            hasRated = true,
            lastSubmittedStars = 4,
            dismissCount = 0,
            lastShownAtMillis = 1_000L,
        )

        val reason = RateEligibilityEvaluator.evaluateEligibility(
            status = ratedStatus,
            config = PandaRateConfig(),
            nowMillis = 999_999_999L,
        )

        assertEquals(RateSkipReason.ALREADY_RATED, reason)
    }

    @Test
    public fun `returns DIALOG_ALREADY_SHOWING when dialog is currently visible`() {
        val readyStatus = RateStatusSnapshot(
            isEnabled = true,
            hasRated = false,
            lastSubmittedStars = 0,
            dismissCount = 0,
            lastShownAtMillis = 0L,
        )

        val reason = RateEligibilityEvaluator.evaluateEligibility(
            status = readyStatus,
            config = PandaRateConfig(),
            nowMillis = 50_000L,
            isDialogShowing = true,
        )

        assertEquals(RateSkipReason.DIALOG_ALREADY_SHOWING, reason)
    }

    @Test
    public fun `maxDismissCount 0 allows unlimited dismissals while positive threshold skips when reached`() {
        val highDismissStatus = RateStatusSnapshot(
            isEnabled = true,
            hasRated = false,
            lastSubmittedStars = 0,
            dismissCount = 50,
            lastShownAtMillis = 0L,
        )

        assertNull(
            RateEligibilityEvaluator.evaluateEligibility(
                status = highDismissStatus,
                config = PandaRateConfig(maxDismissCount = PandaRateConfig.UNLIMITED_DISMISS_COUNT),
                nowMillis = 50_000L,
            ),
        )

        val statusAtThreshold = highDismissStatus.copy(dismissCount = 3)
        assertEquals(
            RateSkipReason.MAX_DISMISS_COUNT_REACHED,
            RateEligibilityEvaluator.evaluateEligibility(
                status = statusAtThreshold,
                config = PandaRateConfig(maxDismissCount = 3),
                nowMillis = 50_000L,
            ),
        )
    }

    @Test
    public fun `returns COOLDOWN_ACTIVE when elapsed time is below cooldownMillis and allows zero cooldown`() {
        val shownStatus = RateStatusSnapshot(
            isEnabled = true,
            hasRated = false,
            lastSubmittedStars = 0,
            dismissCount = 1,
            lastShownAtMillis = 100_000L,
        )
        val cooldownConfig = PandaRateConfig(
            cooldownMillis = 60_000L,
            maxDismissCount = 3,
        )

        assertEquals(
            RateSkipReason.COOLDOWN_ACTIVE,
            RateEligibilityEvaluator.evaluateEligibility(
                status = shownStatus,
                config = cooldownConfig,
                nowMillis = 159_999L,
            ),
        )

        assertNull(
            RateEligibilityEvaluator.evaluateEligibility(
                status = shownStatus,
                config = PandaRateConfig(cooldownMillis = 0L, maxDismissCount = 3),
                nowMillis = 100_000L,
            ),
        )
    }

    @Test
    public fun `does not block forever when system clock rolls backward before lastShownAtMillis`() {
        val status = RateStatusSnapshot(
            isEnabled = true,
            hasRated = false,
            lastSubmittedStars = 0,
            dismissCount = 1,
            lastShownAtMillis = 500_000L,
        )
        val config = PandaRateConfig(
            cooldownMillis = 86_400_000L,
            maxDismissCount = 3,
        )

        val reason = RateEligibilityEvaluator.evaluateEligibility(
            status = status,
            config = config,
            nowMillis = 100_000L,
        )

        assertNull(reason)
    }

    @Test
    public fun `returns null when enabled not rated below dismiss limit and cooldown elapsed`() {
        val status = RateStatusSnapshot(
            isEnabled = true,
            hasRated = false,
            lastSubmittedStars = 0,
            dismissCount = 2,
            lastShownAtMillis = 100_000L,
        )
        val config = PandaRateConfig(
            cooldownMillis = 60_000L,
            maxDismissCount = 3,
        )

        val reason = RateEligibilityEvaluator.evaluateEligibility(
            status = status,
            config = config,
            nowMillis = 160_000L,
        )

        assertNull(reason)
    }
}
