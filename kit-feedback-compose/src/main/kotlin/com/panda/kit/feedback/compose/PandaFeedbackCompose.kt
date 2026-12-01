package com.panda.kit.feedback.compose

import android.app.Activity
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.panda.kit.feedback.FeedbackUiActions
import com.panda.kit.feedback.FeedbackUiState
import com.panda.kit.feedback.PandaFeedback
import com.panda.kit.feedback.PandaFeedbackController
import com.panda.kit.feedback.PandaFeedbackDialogRenderer
import kotlinx.coroutines.flow.StateFlow

public object PandaFeedbackCompose {
    public fun setDialogContent(
        controller: PandaFeedbackController = PandaFeedback,
        content: @Composable (state: FeedbackUiState, actions: FeedbackUiActions) -> Unit,
    ) {
        controller.setDialogRenderer(
            renderer = object : PandaFeedbackDialogRenderer {
                override fun createContentView(
                    activity: Activity,
                    stateFlow: StateFlow<FeedbackUiState>,
                    actions: FeedbackUiActions,
                ): View = ComposeView(activity).apply {
                    setViewCompositionStrategy(
                        ViewCompositionStrategy.DisposeOnDetachedFromWindow,
                    )
                    setContent {
                        val uiState by stateFlow.collectAsStateWithLifecycle()
                        content(uiState, actions)
                    }
                }
            },
        )
    }

    public fun useDefaultComposeSheet(
        controller: PandaFeedbackController = PandaFeedback,
    ) {
        setDialogContent(controller = controller) { state, actions ->
            PandaFeedbackSheetCard(
                state = state,
                actions = actions,
            )
        }
    }

    public fun clearDialogContent(
        controller: PandaFeedbackController = PandaFeedback,
    ) {
        controller.setDialogRenderer(renderer = null)
    }
}
