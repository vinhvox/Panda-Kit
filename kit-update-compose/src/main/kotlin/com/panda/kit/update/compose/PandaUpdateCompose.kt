package com.panda.kit.update.compose

import android.app.Activity
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.panda.kit.update.PandaUpdate
import com.panda.kit.update.PandaUpdateController
import com.panda.kit.update.PandaUpdateDialogRenderer
import com.panda.kit.update.UpdateUiActions
import com.panda.kit.update.UpdateUiState
import kotlinx.coroutines.flow.StateFlow

public object PandaUpdateCompose {
    public fun setDialogContent(
        controller: PandaUpdateController = PandaUpdate,
        content: @Composable (state: UpdateUiState, actions: UpdateUiActions) -> Unit,
    ) {
        controller.setDialogRenderer(
            renderer = ComposeUpdateDialogRenderer(content = content),
        )
    }

    public fun useDefaultComposeDialog(
        controller: PandaUpdateController = PandaUpdate,
    ) {
        setDialogContent(controller = controller) { currentState, currentActions ->
            PandaUpdateDialogCard(
                state = currentState,
                actions = currentActions,
            )
        }
    }

    public fun clearDialogContent(
        controller: PandaUpdateController = PandaUpdate,
    ) {
        controller.setDialogRenderer(renderer = null)
    }
}

internal class ComposeUpdateDialogRenderer(
    private val content: @Composable (state: UpdateUiState, actions: UpdateUiActions) -> Unit,
) : PandaUpdateDialogRenderer {
    override fun createContentView(
        activity: Activity,
        stateFlow: StateFlow<UpdateUiState>,
        actions: UpdateUiActions,
    ): View = ComposeView(activity).apply {
        setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
        setContent {
            val currentState by stateFlow.collectAsStateWithLifecycle()
            content(currentState, actions)
        }
    }
}
