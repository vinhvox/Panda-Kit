package com.panda.kit.rate.internal

import com.panda.kit.rate.PandaRateConfig
import com.panda.kit.rate.RateSkipReason
import com.panda.kit.rate.RateStatusSnapshot

internal object RateEligibilityEvaluator {
    private const val MIN_VALID_TIMESTAMP_MILLIS: Long = 0L
    private const val MIN_NON_NEGATIVE_INT: Int = 0

    internal fun evaluateEligibility(
        status: RateStatusSnapshot,
        config: PandaRateConfig,
        nowMillis: Long,
        isDialogShowing: Boolean = false,
    ): RateSkipReason? {
        if (!status.isEnabled) {
            return RateSkipReason.DISABLED
        }
        if (status.hasRated) {
            return RateSkipReason.ALREADY_RATED
        }
        if (isDialogShowing) {
            return RateSkipReason.DIALOG_ALREADY_SHOWING
        }

        val effectiveMaxDismissCount = config.maxDismissCount.coerceAtLeast(MIN_NON_NEGATIVE_INT)
        if (effectiveMaxDismissCount > PandaRateConfig.UNLIMITED_DISMISS_COUNT &&
            status.dismissCount >= effectiveMaxDismissCount
        ) {
            return RateSkipReason.MAX_DISMISS_COUNT_REACHED
        }

        val effectiveCooldownMillis = config.cooldownMillis.coerceAtLeast(MIN_VALID_TIMESTAMP_MILLIS)
        if (status.lastShownAtMillis > MIN_VALID_TIMESTAMP_MILLIS &&
            effectiveCooldownMillis > MIN_VALID_TIMESTAMP_MILLIS
        ) {
            val elapsedMillis = nowMillis - status.lastShownAtMillis
            // Guard against wall-clock rollback: negative elapsedMillis must not block forever.
            if (elapsedMillis in MIN_VALID_TIMESTAMP_MILLIS until effectiveCooldownMillis) {
                return RateSkipReason.COOLDOWN_ACTIVE
            }
        }

        return null
    }
}
