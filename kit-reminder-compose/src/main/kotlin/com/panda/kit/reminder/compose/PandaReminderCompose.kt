package com.panda.kit.reminder.compose

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.annotation.Keep
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.panda.kit.reminder.PandaReminder
import com.panda.kit.reminder.PandaReminderController
import com.panda.kit.reminder.PandaReminderFullscreenRenderer
import com.panda.kit.reminder.ReminderUiActions
import com.panda.kit.reminder.ReminderUiModel
import kotlinx.coroutines.flow.StateFlow

@Keep
public object PandaReminderCompose {
    public fun setFullscreenContent(
        controller: PandaReminderController = PandaReminder,
        content: @Composable (model: ReminderUiModel, actions: ReminderUiActions) -> Unit,
    ) {
        controller.setFullscreenRenderer(
            object : PandaReminderFullscreenRenderer {
                override fun render(
                    activity: ComponentActivity,
                    initialModel: ReminderUiModel,
                    modelFlow: StateFlow<ReminderUiModel>,
                    actions: ReminderUiActions,
                ) {
                    activity.setContent {
                        val model by modelFlow.collectAsStateWithLifecycle()
                        content(model, actions)
                    }
                }
            },
        )
    }

    public fun useDefaultComposeFullscreen(
        controller: PandaReminderController = PandaReminder,
    ) {
        setFullscreenContent(controller = controller) { model, actions ->
            PandaFullscreenReminderScreen(
                model = model,
                actions = actions,
            )
        }
    }

    public fun clearFullscreenContent(
        controller: PandaReminderController = PandaReminder,
    ) {
        controller.setFullscreenRenderer(null)
    }
}
