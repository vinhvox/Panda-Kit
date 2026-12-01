package com.panda.kit.feedback.ui

import android.app.Activity
import android.app.Dialog
import android.os.Looper
import android.os.SystemClock
import androidx.activity.ComponentDialog
import androidx.activity.OnBackPressedCallback
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import com.panda.kit.core.PandaKitError
import com.panda.kit.core.PandaKitLog
import com.panda.kit.core.PandaKitResult
import com.panda.kit.feedback.FeedbackDialogContent
import com.panda.kit.feedback.FeedbackDismissSource
import com.panda.kit.feedback.FeedbackEvent
import com.panda.kit.feedback.FeedbackSubmission
import com.panda.kit.feedback.FeedbackUiActions
import com.panda.kit.feedback.FeedbackUiState
import com.panda.kit.feedback.PandaFeedbackConfig
import com.panda.kit.feedback.R
import com.panda.kit.feedback.internal.FeedbackAnalyticsTracker
import com.panda.kit.feedback.internal.FeedbackDeviceCollector
import com.panda.kit.feedback.internal.FeedbackStore
import com.panda.kit.feedback.internal.FeedbackWebhookDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.lang.ref.WeakReference
import java.util.UUID
import kotlin.coroutines.cancellation.CancellationException

internal class PandaFeedbackDialogController(
    private val store: FeedbackStore,
) {
    private val dialogLock: Any = Any()

    @Volatile
    private var activeDialogRef: WeakReference<Dialog> = WeakReference(null)

    private class PresentedDialogResult(
        val dialog: Dialog,
        val reasonCount: Int,
        val uiMode: String,
    )

    internal fun isDialogShowing(): Boolean = synchronized(dialogLock) {
        activeDialogRef.get()?.isShowing == true
    }

    internal fun show(
        activity: Activity,
        config: PandaFeedbackConfig,
        ratingStars: Int?,
        contentOverride: FeedbackDialogContent?,
        onSubmitted: ((submission: FeedbackSubmission) -> Unit)?,
        onCancelled: (() -> Unit)?,
    ): PandaKitResult<Boolean> {
        val mainLooper = Looper.getMainLooper()
        if (mainLooper != null && Looper.myLooper() != mainLooper) {
            val threadError = PandaKitError(
                code = PandaKitError.Code.INVALID_ARGUMENT,
                message = "PandaFeedback dialog must be shown from the main thread.",
            )
            FeedbackAnalyticsTracker.trackError(config = config, error = threadError)
            FeedbackAnalyticsTracker.emitListenerEventSafely(
                config = config,
                event = FeedbackEvent.Error(threadError),
            )
            return PandaKitResult.Failure(threadError)
        }

        if (activity.isFinishing || activity.isDestroyed) {
            FeedbackAnalyticsTracker.trackSkipped(config = config, reason = "activity_not_usable")
            return PandaKitResult.Success(false)
        }

        synchronized(dialogLock) {
            val existingDialog = activeDialogRef.get()
            if (existingDialog != null && existingDialog.isShowing) {
                FeedbackAnalyticsTracker.trackSkipped(config = config, reason = "dialog_already_showing")
                return PandaKitResult.Success(false)
            }
        }

        return try {
            val presented = buildAndPresentDialog(
                activity = activity,
                config = config,
                ratingStars = ratingStars,
                contentOverride = contentOverride,
                onSubmitted = onSubmitted,
                onCancelled = onCancelled,
            )
            synchronized(dialogLock) {
                activeDialogRef = WeakReference(presented.dialog)
            }
            FeedbackAnalyticsTracker.invokeCallbackSafely(callbackName = "onDialogShown") {
                config.callbacks.onDialogShown?.invoke(ratingStars)
            }
            FeedbackAnalyticsTracker.trackShown(
                config = config,
                ratingStars = ratingStars,
                reasonCount = presented.reasonCount,
                uiMode = presented.uiMode,
            )
            FeedbackAnalyticsTracker.emitListenerEventSafely(
                config = config,
                event = FeedbackEvent.Shown(
                    ratingStars = ratingStars,
                    reasonCount = presented.reasonCount,
                ),
            )
            PandaKitResult.Success(true)
        } catch (throwable: Throwable) {
            if (throwable is CancellationException) throw throwable
            val showError = PandaKitError(
                code = PandaKitError.Code.UNKNOWN,
                message = throwable.message ?: "Failed to present PandaFeedback dialog.",
                cause = throwable,
            )
            PandaKitLog.error(
                tag = LOG_TAG,
                message = "Failed to show PandaFeedback dialog.",
                throwable = throwable,
            )
            FeedbackAnalyticsTracker.trackError(config = config, error = showError)
            FeedbackAnalyticsTracker.emitListenerEventSafely(
                config = config,
                event = FeedbackEvent.Error(showError),
            )
            PandaKitResult.Failure(showError)
        }
    }

    private fun buildAndPresentDialog(
        activity: Activity,
        config: PandaFeedbackConfig,
        ratingStars: Int?,
        contentOverride: FeedbackDialogContent?,
        onSubmitted: ((submission: FeedbackSubmission) -> Unit)?,
        onCancelled: (() -> Unit)?,
    ): PresentedDialogResult {
        val activeLocale = FeedbackDialogStateResolver.resolveActiveLocale(activity = activity, config = config)
        val localizedContext = FeedbackDialogStateResolver.resolveLocalizedContext(
            activity = activity,
            activeLocale = activeLocale,
        )
        val deviceMetadata = FeedbackDeviceCollector.collect(context = activity, config = config)
        val initialUiState = FeedbackDialogStateResolver.resolveInitialUiState(
            localizedContext = localizedContext,
            config = config,
            contentOverride = contentOverride,
            ratingStars = ratingStars,
            deviceMetadata = deviceMetadata,
        )
        val uiStateFlow: MutableStateFlow<FeedbackUiState> = MutableStateFlow(initialUiState)

        val dialog = ComponentDialog(activity, R.style.Theme_PandaKit_Feedback_Dialog)
        dialog.setCancelable(initialUiState.isCancelable)
        dialog.setCanceledOnTouchOutside(initialUiState.isCancelable)

        var isActionHandled = false
        var lastActionElapsedMillis = UNSET_ELAPSED_MILLIS
        var pendingDismissSource: FeedbackDismissSource? = null
        var boundSessionRef: BoundFeedbackDialogSession? = null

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

        fun handleCancellationOnce(source: FeedbackDismissSource) {
            if (isActionHandled) return
            isActionHandled = true
            FeedbackAnalyticsTracker.invokeCallbackSafely(callbackName = "onCancelled") {
                onCancelled?.invoke()
            }
            FeedbackAnalyticsTracker.invokeCallbackSafely(callbackName = "callbacks.onCancelled") {
                config.callbacks.onCancelled?.invoke(ratingStars, source)
            }
            val uiMode = boundSessionRef?.uiMode ?: FeedbackAnalyticsTracker.UI_MODE_DEFAULT_XML
            FeedbackAnalyticsTracker.trackCancelled(
                config = config,
                ratingStars = ratingStars,
                source = source,
                uiMode = uiMode,
            )
            FeedbackAnalyticsTracker.emitListenerEventSafely(
                config = config,
                event = FeedbackEvent.Cancelled(
                    ratingStars = ratingStars,
                    source = source,
                ),
            )
        }

        val uiActions = FeedbackUiActions(
            onToggleReason = { reasonId ->
                if (!isActionHandled) {
                    val updatedState = FeedbackDialogStateResolver.updateWithToggledReason(
                        currentState = uiStateFlow.value,
                        reasonId = reasonId,
                        allowMultipleReasons = config.allowMultipleReasons,
                    )
                    uiStateFlow.value = updatedState
                    boundSessionRef?.onStateChanged?.invoke(updatedState)
                    val isSelected = updatedState.reasons.firstOrNull { it.id == reasonId }?.isSelected == true
                    FeedbackAnalyticsTracker.trackReasonToggled(
                        config = config,
                        reasonId = reasonId,
                        isSelected = isSelected,
                    )
                    FeedbackAnalyticsTracker.emitListenerEventSafely(
                        config = config,
                        event = FeedbackEvent.ReasonToggled(
                            reasonId = reasonId,
                            isSelected = isSelected,
                        ),
                    )
                }
            },
            onMessageChanged = { rawMessage ->
                if (!isActionHandled) {
                    val updatedState = FeedbackDialogStateResolver.updateWithMessage(
                        currentState = uiStateFlow.value,
                        rawMessage = rawMessage,
                    )
                    uiStateFlow.value = updatedState
                    boundSessionRef?.onStateChanged?.invoke(updatedState)
                }
            },
            onToggleDeviceInfo = { includeDeviceInfo ->
                if (!isActionHandled) {
                    val updatedState = FeedbackDialogStateResolver.updateWithDeviceInfo(
                        currentState = uiStateFlow.value,
                        includeDeviceInfo = includeDeviceInfo,
                    )
                    uiStateFlow.value = updatedState
                    boundSessionRef?.onStateChanged?.invoke(updatedState)
                    FeedbackAnalyticsTracker.trackDeviceInfoToggled(
                        config = config,
                        includeDeviceInfo = includeDeviceInfo,
                    )
                }
            },
            onSubmitClick = {
                val snapshot = uiStateFlow.value
                if (!isActionHandled && snapshot.isSubmitEnabled && !isClickDebounced()) {
                    isActionHandled = true
                    val selectedChips = snapshot.reasons.filter { it.isSelected }
                    val submission = FeedbackSubmission(
                        submissionId = UUID.randomUUID().toString(),
                        createdAtMillis = System.currentTimeMillis(),
                        ratingStars = snapshot.ratingStars,
                        selectedReasonIds = selectedChips.map { it.id },
                        selectedReasonLabels = selectedChips.map { it.label },
                        message = snapshot.message.trim(),
                        deviceMetadata = if (snapshot.includeDeviceInfo) deviceMetadata else null,
                        customMetadata = FeedbackDeviceCollector.collectCustomMetadata(
                            context = activity,
                            config = config,
                        ),
                    )
                    val uiMode = boundSessionRef?.uiMode ?: FeedbackAnalyticsTracker.UI_MODE_DEFAULT_XML

                    // Optimistic instant dismiss so the host UI is immediately responsive.
                    dismissDialogSafely(dialog)

                    FeedbackAnalyticsTracker.invokeCallbackSafely(callbackName = "onSubmitted") {
                        onSubmitted?.invoke(submission)
                    }
                    FeedbackAnalyticsTracker.invokeCallbackSafely(callbackName = "callbacks.onSubmitted") {
                        config.callbacks.onSubmitted?.invoke(submission)
                    }
                    FeedbackAnalyticsTracker.trackSubmitted(
                        config = config,
                        submission = submission,
                        uiMode = uiMode,
                    )
                    FeedbackAnalyticsTracker.emitListenerEventSafely(
                        config = config,
                        event = FeedbackEvent.Submitted(submission),
                    )

                    FeedbackWebhookDispatcher.dispatchAsync(
                        config = config,
                        submission = submission,
                    )
                }
            },
            onCancelClick = {
                if (!isActionHandled && !isClickDebounced()) {
                    pendingDismissSource = FeedbackDismissSource.CANCEL_BUTTON
                    handleCancellationOnce(FeedbackDismissSource.CANCEL_BUTTON)
                    dismissDialogSafely(dialog)
                }
            },
        )

        val boundSession = FeedbackDialogViewBinder.bindDialogContent(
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
                    if (isActionHandled || !initialUiState.isCancelable) return
                    pendingDismissSource = FeedbackDismissSource.BACK_PRESS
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
            val resolvedSource = pendingDismissSource ?: FeedbackDismissSource.TOUCH_OUTSIDE
            handleCancellationOnce(resolvedSource)
        }

        dialog.setOnDismissListener {
            boundSession.onDismissCleanup()
            lifecycleOwner?.lifecycle?.removeObserver(lifecycleObserver)
            clearActiveDialogReference(dialog)
        }

        dialog.show()
        FeedbackDialogThemeStyler.configureBottomSheetWindow(activity = activity, dialog = dialog)

        return PresentedDialogResult(
            dialog = dialog,
            reasonCount = initialUiState.reasons.size,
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
                message = "Ignored exception while dismissing feedback dialog.",
                throwable = throwable,
            )
        }
    }

    private companion object {
        private const val ACTION_DEBOUNCE_MILLIS: Long = 400L
        private const val UNSET_ELAPSED_MILLIS: Long = 0L
        private const val LOG_TAG: String = "PandaFeedbackDialog"
    }
}
