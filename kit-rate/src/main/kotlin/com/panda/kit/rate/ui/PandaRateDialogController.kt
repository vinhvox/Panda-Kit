package com.panda.kit.rate.ui

import android.app.Activity
import android.app.Dialog
import android.os.Looper
import android.os.SystemClock
import androidx.activity.ComponentDialog
import androidx.activity.OnBackPressedCallback
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import com.panda.kit.core.PandaKit
import com.panda.kit.core.PandaKitError
import com.panda.kit.core.PandaKitLog
import com.panda.kit.core.PandaKitResult
import com.panda.kit.rate.PandaRateConfig
import com.panda.kit.rate.R
import com.panda.kit.rate.RateDialogContent
import com.panda.kit.rate.RateDismissSource
import com.panda.kit.rate.RateEvent
import com.panda.kit.rate.RateSkipReason
import com.panda.kit.rate.RateUiActions
import com.panda.kit.rate.RateUiState
import com.panda.kit.rate.StoreReviewMode
import com.panda.kit.rate.internal.PlayStoreReviewLauncher
import com.panda.kit.rate.internal.RateAnalyticsTracker
import com.panda.kit.rate.internal.RateStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.lang.ref.WeakReference
import kotlin.coroutines.cancellation.CancellationException

internal class PandaRateDialogController(
    private val store: RateStore,
    private val playStoreReviewLauncher: PlayStoreReviewLauncher,
) {
    private val dialogLock: Any = Any()

    @Volatile
    private var activeDialogRef: WeakReference<Dialog> = WeakReference(null)

    private class PresentedDialogResult(
        val dialog: Dialog,
        val initialStars: Int,
        val uiMode: String,
    )

    internal fun isDialogShowing(): Boolean = synchronized(dialogLock) {
        activeDialogRef.get()?.isShowing == true
    }

    internal fun show(
        activity: Activity,
        config: PandaRateConfig,
        contentOverride: RateDialogContent?,
        onSubmitted: ((selectedStars: Int) -> Unit)?,
        onCancelled: (() -> Unit)?,
    ): PandaKitResult<Boolean> {
        val mainLooper = Looper.getMainLooper()
        if (mainLooper != null && Looper.myLooper() != mainLooper) {
            val threadError = PandaKitError(
                code = PandaKitError.Code.INVALID_ARGUMENT,
                message = "PandaRate dialog must be shown from the main thread.",
            )
            RateAnalyticsTracker.trackError(config = config, error = threadError)
            RateAnalyticsTracker.emitListenerEventSafely(
                config = config,
                event = RateEvent.Error(threadError),
            )
            return PandaKitResult.Failure(threadError)
        }

        if (activity.isFinishing || activity.isDestroyed) {
            RateAnalyticsTracker.trackSkipped(
                config = config,
                reason = RateSkipReason.ACTIVITY_NOT_READY,
            )
            RateAnalyticsTracker.emitListenerEventSafely(
                config = config,
                event = RateEvent.Skipped(RateSkipReason.ACTIVITY_NOT_READY),
            )
            return PandaKitResult.Success(false)
        }

        synchronized(dialogLock) {
            val existingDialog = activeDialogRef.get()
            if (existingDialog != null && existingDialog.isShowing) {
                RateAnalyticsTracker.trackSkipped(
                    config = config,
                    reason = RateSkipReason.DIALOG_ALREADY_SHOWING,
                )
                RateAnalyticsTracker.emitListenerEventSafely(
                    config = config,
                    event = RateEvent.Skipped(RateSkipReason.DIALOG_ALREADY_SHOWING),
                )
                return PandaKitResult.Success(false)
            }
        }

        return try {
            val presented = buildAndPresentDialog(
                activity = activity,
                config = config,
                contentOverride = contentOverride,
                onSubmitted = onSubmitted,
                onCancelled = onCancelled,
            )
            synchronized(dialogLock) {
                activeDialogRef = WeakReference(presented.dialog)
            }
            store.recordShown(
                nowMillis = System.currentTimeMillis(),
                context = activity,
            )
            RateAnalyticsTracker.invokeCallbackSafely(callbackName = "onDialogShown") {
                config.callbacks.onDialogShown?.invoke()
            }
            RateAnalyticsTracker.trackDialogShown(
                config = config,
                initialStars = presented.initialStars,
                uiMode = presented.uiMode,
            )
            RateAnalyticsTracker.emitListenerEventSafely(config = config, event = RateEvent.Shown)
            PandaKitResult.Success(true)
        } catch (throwable: Throwable) {
            if (throwable is CancellationException) throw throwable
            val showError = PandaKitError(
                code = PandaKitError.Code.UNKNOWN,
                message = throwable.message ?: "Failed to present PandaRate dialog.",
                cause = throwable,
            )
            PandaKitLog.error(
                tag = LOG_TAG,
                message = "Failed to show PandaRate dialog.",
                throwable = throwable,
            )
            RateAnalyticsTracker.trackError(config = config, error = showError)
            RateAnalyticsTracker.emitListenerEventSafely(
                config = config,
                event = RateEvent.Error(showError),
            )
            PandaKitResult.Failure(showError)
        }
    }

    private fun buildAndPresentDialog(
        activity: Activity,
        config: PandaRateConfig,
        contentOverride: RateDialogContent?,
        onSubmitted: ((selectedStars: Int) -> Unit)?,
        onCancelled: (() -> Unit)?,
    ): PresentedDialogResult {
        val effectiveContent = contentOverride ?: config.defaultContent
        val activeLocale = RateDialogThemeStyler.resolveActiveLocale(activity = activity, config = config)
        val localizedContext = RateDialogThemeStyler.resolveLocalizedContext(
            activity = activity,
            activeLocale = activeLocale,
        )

        val dialog = ComponentDialog(activity, R.style.Theme_PandaKit_Rate_Dialog)
        dialog.setCancelable(true)
        dialog.setCanceledOnTouchOutside(effectiveContent.isCancelableOnTouchOutside)

        val initialUiState = RateDialogThemeStyler.resolveInitialUiState(
            activity = activity,
            config = config,
            contentOverride = contentOverride,
            activeLocale = activeLocale,
            localizedContext = localizedContext,
        )
        val uiStateFlow: MutableStateFlow<RateUiState> = MutableStateFlow(initialUiState)

        val effectiveMinStars = config.minStarsForStoreReview.coerceIn(
            RateDialogContent.MIN_STARS,
            RateDialogContent.MAX_STARS,
        )
        val effectiveStoreReviewMode = config.storeReviewMode

        var isActionHandled = false
        var lastActionElapsedMillis = UNSET_ELAPSED_MILLIS
        var pendingDismissSource: RateDismissSource? = null
        var boundSessionRef: BoundDialogSession? = null

        fun isClickDebounced(): Boolean {
            val nowElapsedMillis = SystemClock.elapsedRealtime()
            if (lastActionElapsedMillis > UNSET_ELAPSED_MILLIS &&
                nowElapsedMillis - lastActionElapsedMillis < ACTION_DEBOUNCE_MILLIS
            ) {
                return true
            }
            lastActionElapsedMillis = nowElapsedMillis
            return false
        }

        fun resolveUiMode(): String =
            boundSessionRef?.uiMode ?: RateAnalyticsTracker.UI_MODE_DEFAULT_XML

        fun handleCancellationOnce(dismissSource: RateDismissSource) {
            if (isActionHandled) return
            isActionHandled = true
            val currentStars = uiStateFlow.value.selectedStars
            val updatedDismissCount = store.recordCancelled(context = activity)
            val currentUiMode = resolveUiMode()

            RateAnalyticsTracker.invokeCallbackSafely(callbackName = "onCancelled") {
                onCancelled?.invoke()
            }
            RateAnalyticsTracker.invokeCallbackSafely(callbackName = "onCancelClicked") {
                config.callbacks.onCancelClicked?.invoke(dismissSource, currentStars, updatedDismissCount)
            }
            RateAnalyticsTracker.emitListenerEventSafely(
                config = config,
                event = RateEvent.Cancelled(
                    dismissCount = updatedDismissCount,
                    dismissSource = dismissSource,
                ),
            )
            RateAnalyticsTracker.trackCancelClick(
                config = config,
                selectedStars = currentStars,
                dismissSource = dismissSource,
                dismissCount = updatedDismissCount,
                uiMode = currentUiMode,
            )
        }

        val uiActions = RateUiActions(
            onSelectStars = { rawStars ->
                if (!isActionHandled) {
                    val clampedStars = rawStars.coerceIn(
                        RateDialogContent.MIN_STARS,
                        RateDialogContent.MAX_STARS,
                    )
                    val previousStars = uiStateFlow.value.selectedStars
                    val updatedState = RateDialogThemeStyler.updateUiStateStars(
                        localizedContext = localizedContext,
                        currentState = uiStateFlow.value,
                        selectedStars = clampedStars,
                        config = config,
                        contentOverride = contentOverride,
                    )
                    uiStateFlow.value = updatedState
                    boundSessionRef?.onStateChanged?.invoke(updatedState)

                    RateAnalyticsTracker.invokeCallbackSafely(callbackName = "onStarClicked") {
                        config.callbacks.onStarClicked?.invoke(clampedStars, previousStars)
                    }
                    RateAnalyticsTracker.emitListenerEventSafely(
                        config = config,
                        event = RateEvent.StarChanged(selectedStars = clampedStars),
                    )
                    RateAnalyticsTracker.trackStarClick(
                        config = config,
                        selectedStars = clampedStars,
                        previousStars = previousStars,
                        uiMode = resolveUiMode(),
                    )
                }
            },
            onSubmitClick = {
                val submittedStars = uiStateFlow.value.selectedStars
                if (!isActionHandled &&
                    submittedStars in RateDialogContent.MIN_STARS..RateDialogContent.MAX_STARS &&
                    !isClickDebounced()
                ) {
                    isActionHandled = true
                    val meetsStoreThreshold = submittedStars >= effectiveMinStars
                    val willRouteToStore = meetsStoreThreshold &&
                        effectiveStoreReviewMode != StoreReviewMode.CALLBACK_ONLY
                    val currentUiMode = resolveUiMode()

                    store.recordSubmitted(stars = submittedStars, context = activity)
                    dismissDialogSafely(dialog)

                    RateAnalyticsTracker.invokeCallbackSafely(callbackName = "onSubmitted") {
                        onSubmitted?.invoke(submittedStars)
                    }
                    val isConsumedByHost = RateAnalyticsTracker.invokeBooleanCallbackSafely(
                        callbackName = "onRateClicked",
                    ) {
                        config.callbacks.onRateClicked?.invoke(submittedStars, willRouteToStore) == true
                    }
                    val finalRoutedToStore = willRouteToStore && !isConsumedByHost

                    RateAnalyticsTracker.trackSubmitClick(
                        config = config,
                        selectedStars = submittedStars,
                        isRoutedToStore = finalRoutedToStore,
                        storeMode = effectiveStoreReviewMode,
                        uiMode = currentUiMode,
                    )
                    RateAnalyticsTracker.emitListenerEventSafely(
                        config = config,
                        event = RateEvent.Submitted(
                            selectedStars = submittedStars,
                            isRoutedToStoreReview = finalRoutedToStore,
                        ),
                    )

                    if (!isConsumedByHost) {
                        if (meetsStoreThreshold) {
                            if (willRouteToStore) {
                                playStoreReviewLauncher.launchStoreReview(
                                    activity = activity,
                                    config = config,
                                    storeReviewMode = effectiveStoreReviewMode,
                                    onError = { reviewError ->
                                        RateAnalyticsTracker.trackError(config = config, error = reviewError)
                                        RateAnalyticsTracker.emitListenerEventSafely(
                                            config = config,
                                            event = RateEvent.Error(reviewError),
                                        )
                                    },
                                    onStoreFlowFinished = { flowType, isSuccess ->
                                        RateAnalyticsTracker.notifyStoreFlowFinished(
                                            config = config,
                                            flowType = flowType,
                                            isSuccess = isSuccess,
                                        )
                                    },
                                )
                            }
                        } else {
                            RateAnalyticsTracker.trackLowRatingIntercepted(
                                config = config,
                                selectedStars = submittedStars,
                                uiMode = currentUiMode,
                            )
                            RateAnalyticsTracker.invokeCallbackSafely(callbackName = "onLowRatingFeedback") {
                                config.onLowRatingFeedback?.invoke(submittedStars)
                            }
                            if (config.onLowRatingWithActivity != null) {
                                RateAnalyticsTracker.invokeCallbackSafely(callbackName = "onLowRatingWithActivity") {
                                    config.onLowRatingWithActivity.invoke(activity, submittedStars)
                                }
                            } else {
                                PandaKit.invokeLowRatingHandlerSafely(
                                    activity = activity,
                                    selectedStars = submittedStars,
                                )
                            }
                        }
                    }
                }
            },
            onCancelClick = {
                if (!isActionHandled && !isClickDebounced()) {
                    pendingDismissSource = RateDismissSource.CANCEL_BUTTON
                    handleCancellationOnce(RateDismissSource.CANCEL_BUTTON)
                    dismissDialogSafely(dialog)
                }
            },
        )

        val boundSession = RateDialogViewBinder.bindDialogContent(
            activity = activity,
            localizedContext = localizedContext,
            dialog = dialog,
            config = config,
            contentOverride = contentOverride,
            stateFlow = uiStateFlow.asStateFlow(),
            actions = uiActions,
            dialogRenderer = store.readDialogRenderer(),
        )
        boundSessionRef = boundSession

        dialog.onBackPressedDispatcher.addCallback(
            dialog,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() {
                    if (isActionHandled) return
                    pendingDismissSource = RateDismissSource.BACK_PRESS
                    dialog.cancel()
                }
            },
        )

        val lifecycleOwner = activity as? LifecycleOwner
        val lifecycleObserver = object : DefaultLifecycleObserver {
            override fun onDestroy(owner: LifecycleOwner) {
                owner.lifecycle.removeObserver(this)
                isActionHandled = true
                clearActiveDialogReference(dialog)
                dismissDialogSafely(dialog)
            }
        }
        lifecycleOwner?.lifecycle?.addObserver(lifecycleObserver)

        dialog.setOnCancelListener {
            val resolvedSource = pendingDismissSource ?: RateDismissSource.TOUCH_OUTSIDE
            handleCancellationOnce(resolvedSource)
        }

        dialog.setOnDismissListener {
            boundSession.onDismissCleanup()
            lifecycleOwner?.lifecycle?.removeObserver(lifecycleObserver)
            clearActiveDialogReference(dialog)
        }

        dialog.show()
        RateDialogThemeStyler.configureDialogWindowBounds(activity = activity, dialog = dialog)

        return PresentedDialogResult(
            dialog = dialog,
            initialStars = initialUiState.selectedStars,
            uiMode = boundSession.uiMode,
        )
    }

    private fun clearActiveDialogReference(dialog: Dialog) {
        synchronized(dialogLock) {
            if (activeDialogRef.get() === dialog) {
                activeDialogRef = WeakReference(null)
            }
        }
    }

    private fun dismissDialogSafely(dialog: Dialog) {
        try {
            if (dialog.isShowing) {
                dialog.dismiss()
            }
        } catch (throwable: Throwable) {
            if (throwable is CancellationException) throw throwable
            PandaKitLog.warn(
                tag = LOG_TAG,
                message = "Ignored exception while dismissing rate dialog.",
                throwable = throwable,
            )
        }
    }

    private companion object {
        private const val ACTION_DEBOUNCE_MILLIS: Long = 400L
        private const val UNSET_ELAPSED_MILLIS: Long = 0L
        private const val LOG_TAG: String = "PandaRateDialog"
    }
}
