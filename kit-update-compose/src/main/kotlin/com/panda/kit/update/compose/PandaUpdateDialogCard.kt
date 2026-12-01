package com.panda.kit.update.compose

import android.content.Context
import android.os.SystemClock
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.panda.kit.core.PandaKitAnalytics
import com.panda.kit.update.R as UpdateR
import com.panda.kit.update.UpdateDismissSource
import com.panda.kit.update.UpdatePriorityMode
import com.panda.kit.update.UpdateUiActions
import com.panda.kit.update.UpdateUiState
import java.util.Locale

private const val COMPOSE_ACTION_DEBOUNCE_MILLIS: Long = 400L
private const val UNSET_ELAPSED_MILLIS: Long = 0L
private const val UI_MODE_COMPOSE_STANDALONE: String = "compose_standalone"

@Composable
public fun PandaUpdateDialogCard(
    state: UpdateUiState,
    actions: UpdateUiActions,
    modifier: Modifier = Modifier,
    headerSlot: (@Composable (UpdateUiState) -> Unit)? = null,
    whatsNewSlot: (@Composable (List<String>) -> Unit)? = null,
    buttonsSlot: (@Composable (UpdateUiState, UpdateUiActions) -> Unit)? = null,
) {
    val colors = PandaUpdateComposeTokens.resolveColors()
    val cardShape = RoundedCornerShape(PandaUpdateComposeTokens.CARD_CORNER_RADIUS)
    val hasWhatsNewContent = remember(state.whatsNewItems) {
        state.whatsNewItems.any { itemText -> itemText.isNotBlank() }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(cardShape)
            .background(colors.surface)
            .border(
                width = PandaUpdateComposeTokens.HAIRLINE_BORDER_WIDTH,
                color = colors.border,
                shape = cardShape,
            )
            .verticalScroll(rememberScrollState())
            .padding(
                start = 24.dp,
                top = 24.dp,
                end = 24.dp,
                bottom = 20.dp,
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (headerSlot != null) {
            headerSlot(state)
        } else {
            PandaUpdateComposeComponents.DefaultHeaderSection(
                state = state,
                colors = colors,
            )
        }

        if (whatsNewSlot != null) {
            if (state.whatsNewItems.isNotEmpty()) {
                Spacer(modifier = Modifier.height(18.dp))
                whatsNewSlot(state.whatsNewItems)
            }
        } else if (hasWhatsNewContent) {
            Spacer(modifier = Modifier.height(18.dp))
            PandaUpdateComposeComponents.DefaultWhatsNewSection(
                state = state,
                colors = colors,
            )
        }

        Spacer(modifier = Modifier.height(22.dp))

        if (buttonsSlot != null) {
            buttonsSlot(state, actions)
        } else {
            PandaUpdateComposeComponents.DefaultButtonsSection(
                state = state,
                actions = actions,
                colors = colors,
            )
        }
    }
}

@Composable
public fun PandaUpdateDialog(
    isVisible: Boolean,
    onDismissRequest: () -> Unit,
    priorityMode: UpdatePriorityMode = UpdatePriorityMode.FLEXIBLE,
    badgeText: String = "",
    title: String = "",
    description: String = "",
    versionLabel: String = "",
    whatsNewHeaderText: String = "",
    whatsNewItems: List<String> = emptyList(),
    updateButtonText: String = "",
    laterButtonText: String = "",
    onUpdateClick: () -> Unit,
    onCancelClick: (() -> Unit)? = null,
    customContent: (@Composable (state: UpdateUiState, actions: UpdateUiActions) -> Unit)? = null,
) {
    if (!isVisible) return

    val context = LocalContext.current
    LocalConfiguration.current
    val isForceMode = priorityMode == UpdatePriorityMode.FORCE
    val isCancelable = !isForceMode
    var lastActionElapsedMillis by remember(isVisible) {
        mutableLongStateOf(UNSET_ELAPSED_MILLIS)
    }

    LaunchedEffect(Unit) {
        PandaKitAnalytics.track(
            eventName = "panda_update_dialog_shown",
            params = mapOf(
                "priority_mode" to priorityMode.name.lowercase(Locale.ROOT),
                "ui_mode" to UI_MODE_COMPOSE_STANDALONE,
            ),
        )
    }

    val appName = remember(context) {
        PandaUpdateComposeTokens.resolveAppName(context)
    }
    val immutableWhatsNewItems = remember(whatsNewItems) {
        whatsNewItems.toList()
    }

    val resolvedBadgeText = badgeText.ifBlank {
        context.getString(
            if (isForceMode) {
                UpdateR.string.pandakit_update_badge_force
            } else {
                UpdateR.string.pandakit_update_badge_flexible
            },
        )
    }
    val resolvedTitle = title.ifBlank {
        resolveDefaultDialogTitle(
            context = context,
            appName = appName,
            isForceMode = isForceMode,
        )
    }
    val resolvedDescription = description.ifBlank {
        context.getString(
            if (isForceMode) {
                UpdateR.string.pandakit_update_default_description_force
            } else {
                UpdateR.string.pandakit_update_default_description_flexible
            },
        )
    }
    val resolvedWhatsNewHeaderText = whatsNewHeaderText.ifBlank {
        context.getString(UpdateR.string.pandakit_update_whats_new_header)
    }
    val resolvedUpdateButtonText = updateButtonText.ifBlank {
        context.getString(UpdateR.string.pandakit_update_default_submit)
    }
    val resolvedLaterButtonText = laterButtonText.ifBlank {
        context.getString(UpdateR.string.pandakit_update_default_cancel)
    }

    val currentUiState = UpdateUiState(
        priorityMode = priorityMode,
        badgeText = resolvedBadgeText,
        title = resolvedTitle,
        description = resolvedDescription,
        versionLabel = versionLabel,
        whatsNewHeaderText = resolvedWhatsNewHeaderText,
        whatsNewItems = immutableWhatsNewItems,
        updateButtonText = resolvedUpdateButtonText,
        laterButtonText = resolvedLaterButtonText,
        isCancelable = isCancelable,
        appName = appName,
        logoDrawable = null,
        logoResId = 0,
    )

    fun canTriggerAction(): Boolean {
        val nowElapsedMillis = SystemClock.elapsedRealtime()
        if (
            lastActionElapsedMillis > UNSET_ELAPSED_MILLIS &&
            nowElapsedMillis - lastActionElapsedMillis < COMPOSE_ACTION_DEBOUNCE_MILLIS
        ) {
            return false
        }
        lastActionElapsedMillis = nowElapsedMillis
        return true
    }

    val dialogActions = UpdateUiActions(
        onUpdateClick = {
            if (canTriggerAction()) {
                PandaKitAnalytics.track(
                    eventName = "panda_update_cta_click",
                    params = mapOf(
                        "priority_mode" to priorityMode.name.lowercase(Locale.ROOT),
                        "ui_mode" to UI_MODE_COMPOSE_STANDALONE,
                    ),
                )
                onUpdateClick()
                if (priorityMode == UpdatePriorityMode.FLEXIBLE) {
                    onDismissRequest()
                }
            }
        },
        onCancelClick = {
            if (isCancelable && canTriggerAction()) {
                PandaKitAnalytics.track(
                    eventName = "panda_update_cancel_click",
                    params = mapOf(
                        "dismiss_source" to UpdateDismissSource.LATER_BUTTON.name.lowercase(Locale.ROOT),
                        "ui_mode" to UI_MODE_COMPOSE_STANDALONE,
                    ),
                )
                onCancelClick?.invoke()
                onDismissRequest()
            }
        },
    )

    Dialog(
        onDismissRequest = {
            if (!isCancelable) return@Dialog
            if (canTriggerAction()) {
                PandaKitAnalytics.track(
                    eventName = "panda_update_cancel_click",
                    params = mapOf(
                        "dismiss_source" to UpdateDismissSource.TOUCH_OUTSIDE.name.lowercase(Locale.ROOT),
                        "ui_mode" to UI_MODE_COMPOSE_STANDALONE,
                    ),
                )
                onCancelClick?.invoke()
                onDismissRequest()
            }
        },
        properties = DialogProperties(
            dismissOnBackPress = isCancelable,
            dismissOnClickOutside = isCancelable,
            usePlatformDefaultWidth = false,
        ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = PandaUpdateComposeTokens.DIALOG_HORIZONTAL_PADDING),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier.widthIn(
                    min = PandaUpdateComposeTokens.DIALOG_MIN_WIDTH,
                    max = PandaUpdateComposeTokens.DIALOG_MAX_WIDTH,
                ),
            ) {
                if (customContent != null) {
                    customContent(currentUiState, dialogActions)
                } else {
                    PandaUpdateDialogCard(
                        state = currentUiState,
                        actions = dialogActions,
                    )
                }
            }
        }
    }
}

private fun resolveDefaultDialogTitle(
    context: Context,
    appName: String,
    isForceMode: Boolean,
): String = if (isForceMode) {
    if (appName.isNotBlank()) {
        context.getString(UpdateR.string.pandakit_update_default_title_force, appName)
    } else {
        context.getString(UpdateR.string.pandakit_update_default_title_force_generic)
    }
} else {
    if (appName.isNotBlank()) {
        context.getString(UpdateR.string.pandakit_update_default_title_flexible, appName)
    } else {
        context.getString(UpdateR.string.pandakit_update_default_title_flexible_generic)
    }
}
