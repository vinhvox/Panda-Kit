package com.panda.kit.rate

import android.app.Activity
import android.content.Context
import com.panda.kit.core.PandaKitResult

public interface PandaRateController {
    public fun configure(
        context: Context,
        config: PandaRateConfig,
    )

    public fun configure(
        context: Context,
        block: PandaRateConfig.Builder.() -> Unit,
    ): Unit = configure(context = context, config = pandaRateConfig(block))

    public fun setDialogRenderer(
        renderer: PandaRateDialogRenderer?,
    )

    public fun showDialog(
        activity: Activity,
        contentOverride: RateDialogContent? = null,
        onSubmitted: ((selectedStars: Int) -> Unit)? = null,
        onCancelled: (() -> Unit)? = null,
    ): PandaKitResult<Boolean>

    public fun showIfEligible(
        activity: Activity,
        contentOverride: RateDialogContent? = null,
        onSubmitted: ((selectedStars: Int) -> Unit)? = null,
        onCancelled: (() -> Unit)? = null,
    ): PandaKitResult<Boolean>

    public fun openPlayStoreListing(
        context: Context,
    ): PandaKitResult<Unit>

    public fun setEnabled(
        context: Context,
        isEnabled: Boolean,
    )

    public fun readStatus(
        context: Context,
    ): RateStatusSnapshot

    public fun hasRated(
        context: Context,
    ): Boolean

    public fun resetState(
        context: Context,
    )
}
