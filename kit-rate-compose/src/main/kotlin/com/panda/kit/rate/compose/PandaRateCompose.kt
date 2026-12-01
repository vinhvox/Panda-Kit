package com.panda.kit.rate.compose

import android.app.Activity
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.panda.kit.rate.PandaRate
import com.panda.kit.rate.PandaRateController
import com.panda.kit.rate.PandaRateDialogRenderer
import com.panda.kit.rate.RateUiActions
import com.panda.kit.rate.RateUiState
import kotlinx.coroutines.flow.StateFlow

public object PandaRateCompose {
    public fun setDialogContent(
        controller: PandaRateController = PandaRate,
        content: @Composable (state: RateUiState, actions: RateUiActions) -> Unit,
    ) {
        controller.setDialogRenderer(
            renderer = ComposeRateDialogRenderer(content = content),
        )
    }

    public fun useDefaultComposeDialog(
        controller: PandaRateController = PandaRate,
    ) {
        setDialogContent(controller = controller) { state, actions ->
            PandaRateDialogCard(
                state = state,
                actions = actions,
            )
        }
    }

    public fun clearDialogContent(
        controller: PandaRateController = PandaRate,
    ) {
        controller.setDialogRenderer(renderer = null)
    }
}

internal class ComposeRateDialogRenderer(
    private val content: @Composable (state: RateUiState, actions: RateUiActions) -> Unit,
) : PandaRateDialogRenderer {
    override fun createContentView(
        activity: Activity,
        stateFlow: StateFlow<RateUiState>,
        actions: RateUiActions,
    ): View = ComposeView(activity).apply {
        setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
        setContent {
            val currentState by stateFlow.collectAsStateWithLifecycle()
            content(currentState, actions)
        }
    }
}
