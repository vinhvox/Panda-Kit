package com.panda.kit.feedback.internal

import com.panda.kit.feedback.PandaFeedbackConfig
import com.panda.kit.feedback.PandaFeedbackDialogRenderer

internal class FeedbackStore {
    @Volatile
    private var currentConfig: PandaFeedbackConfig = PandaFeedbackConfig()

    @Volatile
    private var customRenderer: PandaFeedbackDialogRenderer? = null

    internal fun readConfig(): PandaFeedbackConfig = currentConfig

    internal fun updateConfig(config: PandaFeedbackConfig) {
        currentConfig = config
    }

    internal fun setDialogRenderer(renderer: PandaFeedbackDialogRenderer?) {
        customRenderer = renderer
    }

    internal fun readDialogRenderer(): PandaFeedbackDialogRenderer? = customRenderer
}
