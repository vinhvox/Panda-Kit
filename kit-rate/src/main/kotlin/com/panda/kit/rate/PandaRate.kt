package com.panda.kit.rate

import android.app.Activity
import android.content.Context
import androidx.annotation.Keep
import com.panda.kit.core.PandaKitResult
import com.panda.kit.rate.internal.PlayStoreReviewLauncher
import com.panda.kit.rate.internal.RateAnalyticsTracker
import com.panda.kit.rate.internal.RateEligibilityEvaluator
import com.panda.kit.rate.internal.RateStore
import com.panda.kit.rate.ui.PandaRateDialogController

@Keep
public object PandaRate : PandaRateController {
    private val store: RateStore = RateStore()
    private val playStoreReviewLauncher: PlayStoreReviewLauncher = PlayStoreReviewLauncher()
    private val dialogController: PandaRateDialogController = PandaRateDialogController(
        store = store,
        playStoreReviewLauncher = playStoreReviewLauncher,
    )

    public override fun configure(
        context: Context,
        config: PandaRateConfig,
    ): Unit {
        store.updateConfig(config = config, context = context)
    }

    public override fun setDialogRenderer(
        renderer: PandaRateDialogRenderer?,
    ): Unit {
        store.setDialogRenderer(renderer = renderer)
    }

    public override fun showDialog(
        activity: Activity,
        contentOverride: RateDialogContent?,
        onSubmitted: ((selectedStars: Int) -> Unit)?,
        onCancelled: (() -> Unit)?,
    ): PandaKitResult<Boolean> {
        val currentConfig = store.readConfig()
        return dialogController.show(
            activity = activity,
            config = currentConfig,
            contentOverride = contentOverride,
            onSubmitted = onSubmitted,
            onCancelled = onCancelled,
        )
    }

    public override fun showIfEligible(
        activity: Activity,
        contentOverride: RateDialogContent?,
        onSubmitted: ((selectedStars: Int) -> Unit)?,
        onCancelled: (() -> Unit)?,
    ): PandaKitResult<Boolean> {
        val currentConfig = store.readConfig()
        if (activity.isFinishing || activity.isDestroyed) {
            RateAnalyticsTracker.trackSkipped(
                config = currentConfig,
                reason = RateSkipReason.ACTIVITY_NOT_READY,
            )
            RateAnalyticsTracker.emitListenerEventSafely(
                config = currentConfig,
                event = RateEvent.Skipped(reason = RateSkipReason.ACTIVITY_NOT_READY),
            )
            return PandaKitResult.Success(false)
        }
        if (dialogController.isDialogShowing()) {
            RateAnalyticsTracker.trackSkipped(
                config = currentConfig,
                reason = RateSkipReason.DIALOG_ALREADY_SHOWING,
            )
            RateAnalyticsTracker.emitListenerEventSafely(
                config = currentConfig,
                event = RateEvent.Skipped(reason = RateSkipReason.DIALOG_ALREADY_SHOWING),
            )
            return PandaKitResult.Success(false)
        }

        val statusSnapshot = store.readStatus(context = activity)
        val skipReason = RateEligibilityEvaluator.evaluateEligibility(
            status = statusSnapshot,
            config = currentConfig,
            nowMillis = System.currentTimeMillis(),
            isDialogShowing = false,
        )
        if (skipReason != null) {
            RateAnalyticsTracker.trackSkipped(
                config = currentConfig,
                reason = skipReason,
            )
            RateAnalyticsTracker.emitListenerEventSafely(
                config = currentConfig,
                event = RateEvent.Skipped(reason = skipReason),
            )
            return PandaKitResult.Success(false)
        }
        return dialogController.show(
            activity = activity,
            config = currentConfig,
            contentOverride = contentOverride,
            onSubmitted = onSubmitted,
            onCancelled = onCancelled,
        )
    }

    public override fun openPlayStoreListing(
        context: Context,
    ): PandaKitResult<Unit> {
        val currentConfig = store.readConfig()
        val openResult = playStoreReviewLauncher.openPlayStoreListing(
            context = context,
            customPackageName = currentConfig.customPackageNameForStore,
            onBeforeExternalFlow = currentConfig.onBeforeExternalFlow,
        )
        openResult.errorOrNull()?.let { error ->
            RateAnalyticsTracker.trackError(
                config = currentConfig,
                error = error,
            )
            RateAnalyticsTracker.emitListenerEventSafely(
                config = currentConfig,
                event = RateEvent.Error(error = error),
            )
        }
        RateAnalyticsTracker.notifyStoreFlowFinished(
            config = currentConfig,
            flowType = StoreFlowType.PLAY_STORE_LISTING,
            isSuccess = openResult is PandaKitResult.Success,
        )
        return openResult
    }

    public override fun setEnabled(
        context: Context,
        isEnabled: Boolean,
    ): Unit {
        store.setEnabled(isEnabled = isEnabled, context = context)
    }

    public override fun readStatus(
        context: Context,
    ): RateStatusSnapshot = store.readStatus(context = context)

    public override fun hasRated(
        context: Context,
    ): Boolean = store.readStatus(context = context).hasRated

    public override fun resetState(
        context: Context,
    ): Unit {
        store.resetState(context = context)
    }
}
