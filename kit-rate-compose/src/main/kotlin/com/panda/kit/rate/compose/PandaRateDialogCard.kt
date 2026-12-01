package com.panda.kit.rate.compose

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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.panda.kit.core.PandaKitAnalytics
import com.panda.kit.rate.PandaRateConfig
import com.panda.kit.rate.R as RateR
import com.panda.kit.rate.RateDialogContent
import com.panda.kit.rate.RateDismissSource
import com.panda.kit.rate.RateUiActions
import com.panda.kit.rate.RateUiState
import java.util.Locale

private const val COMPOSE_ACTION_DEBOUNCE_MILLIS: Long = 400L
private const val UNSET_ELAPSED_MILLIS: Long = 0L
private const val UI_MODE_COMPOSE_STANDALONE: String = "compose_standalone"

@Composable
public fun PandaRateDialogCard(
    state: RateUiState,
    actions: RateUiActions,
    modifier: Modifier = Modifier,
    headerSlot: (@Composable (RateUiState) -> Unit)? = null,
    starsSlot: (@Composable (RateUiState, (Int) -> Unit) -> Unit)? = null,
    buttonsSlot: (@Composable (RateUiState, RateUiActions) -> Unit)? = null,
) {
    val colors = PandaRateComposeTokens.resolveColors()
    val cardShape = RoundedCornerShape(PandaRateComposeTokens.CARD_CORNER_RADIUS)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(cardShape)
                .background(colors.cardSurface)
                .let { baseModifier ->
                    if (colors.cardBorder.alpha > 0f) {
                        baseModifier.border(
                            width = PandaRateComposeTokens.HAIRLINE_BORDER_WIDTH,
                            color = colors.cardBorder,
                            shape = cardShape,
                        )
                    } else {
                        baseModifier
                    }
                }
                .padding(
                    start = PandaRateComposeTokens.CARD_HORIZONTAL_PADDING,
                    top = PandaRateComposeTokens.CARD_TOP_PADDING,
                    end = PandaRateComposeTokens.CARD_HORIZONTAL_PADDING,
                    bottom = PandaRateComposeTokens.CARD_BOTTOM_PADDING,
                ),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (headerSlot != null) {
                headerSlot(state)
            } else {
                PandaRateComposeComponents.DefaultHeaderSection(
                    state = state,
                    colors = colors,
                )
            }

            Spacer(modifier = Modifier.height(PandaRateComposeTokens.HINT_TO_STARS_SPACING))

            if (starsSlot != null) {
                starsSlot(state, actions.onSelectStars)
            } else {
                PandaRateComposeComponents.DefaultStarsSection(
                    state = state,
                    colors = colors,
                    onSelectStars = actions.onSelectStars,
                )
            }

            Spacer(modifier = Modifier.height(PandaRateComposeTokens.STARS_TO_CTA_SPACING))

            if (buttonsSlot != null) {
                buttonsSlot(state, actions)
            } else {
                PandaRateComposeComponents.DefaultButtonsSection(
                    state = state,
                    actions = actions,
                    colors = colors,
                )
            }
        }

        Spacer(modifier = Modifier.height(PandaRateComposeTokens.CARD_TO_CLOSE_SPACING))

        PandaRateComposeComponents.FloatingCloseButton(
            state = state,
            onCloseClick = actions.onCancelClick,
            colors = colors,
        )
    }
}

@Composable
public fun PandaRateDialog(
    isVisible: Boolean,
    onDismissRequest: () -> Unit,
    initialSelectedStars: Int = RateDialogContent.DEFAULT_INITIAL_STARS,
    title: String = "",
    description: String = "",
    rateButtonText: String = "",
    cancelButtonText: String = "",
    onStarSelected: ((Int) -> Unit)? = null,
    onRateClick: (selectedStars: Int) -> Unit,
    onCancelClick: (() -> Unit)? = null,
    customContent: (@Composable (state: RateUiState, actions: RateUiActions) -> Unit)? = null,
) {
    if (!isVisible) return

    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val sanitizedInitialStars = initialSelectedStars.coerceIn(
        RateDialogContent.UNSELECTED_STARS,
        RateDialogContent.MAX_STARS,
    )
    var selectedStars by remember(isVisible, sanitizedInitialStars) {
        mutableIntStateOf(sanitizedInitialStars)
    }
    var lastActionElapsedMillis by remember(isVisible) {
        mutableLongStateOf(UNSET_ELAPSED_MILLIS)
    }

    LaunchedEffect(Unit) {
        PandaKitAnalytics.track(
            eventName = "panda_rate_dialog_shown",
            params = mapOf(
                "initial_stars" to sanitizedInitialStars,
                "ui_mode" to UI_MODE_COMPOSE_STANDALONE,
            ),
        )
    }

    val appName = remember(configuration, context) {
        PandaRateComposeTokens.resolveAppName(context)
    }
    val emotionDrawableResId = PandaRateComposeTokens.resolveFaceDrawableForStars(selectedStars)
    val starStatusLabel = remember(configuration, context, selectedStars) {
        PandaRateComposeTokens.resolveStarStatusLabel(
            context = context,
            selectedStars = selectedStars,
        )
    }
    val resolvedTitle = remember(configuration, context, title, appName, selectedStars) {
        title.ifBlank {
            PandaRateComposeTokens.resolveDynamicTitle(
                context = context,
                selectedStars = selectedStars,
                appName = appName,
            )
        }
    }
    val resolvedDescription = remember(configuration, context, description) {
        description.ifBlank {
            context.getString(RateR.string.pandakit_rate_best_hint)
        }
    }
    val resolvedRateButtonText = remember(configuration, context, rateButtonText, selectedStars) {
        rateButtonText.ifBlank {
            PandaRateComposeTokens.resolveDynamicCtaText(
                context = context,
                selectedStars = selectedStars,
            )
        }
    }
    val resolvedCancelButtonText = remember(configuration, context, cancelButtonText) {
        cancelButtonText.ifBlank {
            context.getString(RateR.string.pandakit_rate_default_cancel)
        }
    }
    val resolvedLogoContentDescription = remember(configuration, context) {
        context.getString(RateR.string.pandakit_rate_logo_cd)
    }
    val resolvedCloseContentDescription = remember(configuration, context) {
        context.getString(RateR.string.pandakit_rate_close_cd)
    }
    val resolvedStarContentDescriptions = remember(configuration, context) {
        (RateDialogContent.MIN_STARS..RateDialogContent.MAX_STARS).map { starNumber ->
            context.getString(RateR.string.pandakit_rate_star_cd, starNumber)
        }
    }

    val currentUiState = RateUiState(
        selectedStars = selectedStars,
        title = resolvedTitle,
        description = resolvedDescription,
        rateButtonText = resolvedRateButtonText,
        cancelButtonText = resolvedCancelButtonText,
        starStatusLabel = starStatusLabel,
        isSubmitEnabled = selectedStars in RateDialogContent.MIN_STARS..RateDialogContent.MAX_STARS,
        isRoutingToStore = selectedStars >= PandaRateConfig.DEFAULT_MIN_STARS_FOR_STORE,
        appName = appName,
        emotionDrawableResId = emotionDrawableResId,
        logoDrawable = null,
        logoResId = PandaRateComposeTokens.NO_RESOURCE_ID,
        logoContentDescription = resolvedLogoContentDescription,
        closeContentDescription = resolvedCloseContentDescription,
        starContentDescriptions = resolvedStarContentDescriptions,
    )

    fun canTriggerAction(): Boolean {
        val nowElapsedMillis = SystemClock.elapsedRealtime()
        if (lastActionElapsedMillis > UNSET_ELAPSED_MILLIS &&
            nowElapsedMillis - lastActionElapsedMillis < COMPOSE_ACTION_DEBOUNCE_MILLIS
        ) {
            return false
        }
        lastActionElapsedMillis = nowElapsedMillis
        return true
    }

    val dialogActions = RateUiActions(
        onSelectStars = { rawStars ->
            val previousStars = selectedStars
            val clampedStars = rawStars.coerceIn(
                RateDialogContent.MIN_STARS,
                RateDialogContent.MAX_STARS,
            )
            selectedStars = clampedStars
            PandaKitAnalytics.track(
                eventName = "panda_rate_star_click",
                params = mapOf(
                    "selected_stars" to clampedStars,
                    "previous_stars" to previousStars,
                    "ui_mode" to UI_MODE_COMPOSE_STANDALONE,
                ),
            )
            onStarSelected?.invoke(clampedStars)
        },
        onSubmitClick = {
            if (selectedStars in RateDialogContent.MIN_STARS..RateDialogContent.MAX_STARS &&
                canTriggerAction()
            ) {
                PandaKitAnalytics.track(
                    eventName = "panda_rate_submit_click",
                    params = mapOf(
                        "selected_stars" to selectedStars,
                        "routed_to_store" to (selectedStars >= PandaRateConfig.DEFAULT_MIN_STARS_FOR_STORE),
                        "ui_mode" to UI_MODE_COMPOSE_STANDALONE,
                    ),
                )
                onRateClick(selectedStars)
                onDismissRequest()
            }
        },
        onCancelClick = {
            if (canTriggerAction()) {
                PandaKitAnalytics.track(
                    eventName = "panda_rate_cancel_click",
                    params = mapOf(
                        "selected_stars" to selectedStars,
                        "dismiss_source" to RateDismissSource.CANCEL_BUTTON.name.lowercase(Locale.ROOT),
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
            if (canTriggerAction()) {
                PandaKitAnalytics.track(
                    eventName = "panda_rate_cancel_click",
                    params = mapOf(
                        "selected_stars" to selectedStars,
                        "dismiss_source" to RateDismissSource.TOUCH_OUTSIDE.name.lowercase(Locale.ROOT),
                        "ui_mode" to UI_MODE_COMPOSE_STANDALONE,
                    ),
                )
                onCancelClick?.invoke()
                onDismissRequest()
            }
        },
        properties = DialogProperties(
            dismissOnBackPress = true,
            dismissOnClickOutside = true,
            usePlatformDefaultWidth = false,
        ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = PandaRateComposeTokens.DIALOG_HORIZONTAL_PADDING),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier.widthIn(
                    min = PandaRateComposeTokens.DIALOG_MIN_WIDTH,
                    max = PandaRateComposeTokens.DIALOG_MAX_WIDTH,
                ),
            ) {
                if (customContent != null) {
                    customContent(currentUiState, dialogActions)
                } else {
                    PandaRateDialogCard(
                        state = currentUiState,
                        actions = dialogActions,
                    )
                }
            }
        }
    }
}
