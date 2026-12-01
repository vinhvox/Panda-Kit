package com.panda.kit.update.ui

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
import com.panda.kit.update.PandaUpdateConfig
import com.panda.kit.update.R
import com.panda.kit.update.UpdateDeliveryMode
import com.panda.kit.update.UpdateDialogContent
import com.panda.kit.update.UpdateDismissSource
import com.panda.kit.update.UpdateEvent
import com.panda.kit.update.UpdatePolicy
import com.panda.kit.update.UpdatePriorityMode
import com.panda.kit.update.UpdateSkipReason
import com.panda.kit.update.UpdateStoreFlowType
import com.panda.kit.update.UpdateUiActions
import com.panda.kit.update.UpdateUiState
import com.panda.kit.update.internal.PlayStoreUpdateLauncher
import com.panda.kit.update.internal.UpdateAnalyticsTracker
import com.panda.kit.update.internal.UpdateStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.lang.ref.WeakReference
import kotlin.coroutines.cancellation.CancellationException

internal class PandaUpdateDialogController(
    private val store: UpdateStore,
    private val playStoreUpdateLauncher: PlayStoreUpdateLauncher,
) {
    private val dialogLock: Any = Any()

    @Volatile
    private var activeDialogRef: WeakReference<Dialog> = WeakReference(null)

    private class PresentedDialogResult(
        val dialog: Dialog,
        val uiMode: String,
    )

    internal fun isDialogShowing(): Boolean = synchronized(dialogLock) {
        activeDialogRef.get()?.isShowing == true
    }

    internal fun show(
        activity: Activity,
        config: PandaUpdateConfig,
        policy: UpdatePolicy,
        priorityMode: UpdatePriorityMode,
        installedVersionCode: Long,
        contentOverride: UpdateDialogContent?,
        onUpdateClicked: ((priorityMode: UpdatePriorityMode) -> Unit)?,
        onCancelled: (() -> Unit)?,
    ): PandaKitResult<Boolean> {
        val mainLooper = Looper.getMainLooper()
        if (mainLooper != null && Looper.myLooper() != mainLooper) {
            val threadError = PandaKitError(
                code = PandaKitError.Code.INVALID_ARGUMENT,
                message = "PandaUpdate dialog must be shown from the main thread.",
            )
            UpdateAnalyticsTracker.trackError(config = config, error = threadError)
            UpdateAnalyticsTracker.emitListenerEventSafely(
                config = config,
                event = UpdateEvent.Error(error = threadError),
            )
            return PandaKitResult.Failure(threadError)
        }

        if (activity.isFinishing || activity.isDestroyed) {
            UpdateAnalyticsTracker.trackSkipped(
                config = config,
                reason = UpdateSkipReason.ACTIVITY_NOT_READY,
            )
            UpdateAnalyticsTracker.emitListenerEventSafely(
                config = config,
                event = UpdateEvent.Skipped(reason = UpdateSkipReason.ACTIVITY_NOT_READY),
            )
            return PandaKitResult.Success(false)
        }

        synchronized(dialogLock) {
            val existingDialog = activeDialogRef.get()
            if (existingDialog != null && existingDialog.isShowing) {
                UpdateAnalyticsTracker.trackSkipped(
                    config = config,
                    reason = UpdateSkipReason.DIALOG_ALREADY_SHOWING,
                )
                UpdateAnalyticsTracker.emitListenerEventSafely(
                    config = config,
                    event = UpdateEvent.Skipped(reason = UpdateSkipReason.DIALOG_ALREADY_SHOWING),
                )
                return PandaKitResult.Success(false)
            }
        }

        val targetVersionCode = maxOf(
            policy.latestVersionCode.coerceAtLeast(MIN_NON_NEGATIVE_LONG),
            policy.minSupportedVersionCode.coerceAtLeast(MIN_NON_NEGATIVE_LONG),
        )

        return try {
            val presented = buildAndPresentDialog(
                activity = activity,
                config = config,
                policy = policy,
                priorityMode = priorityMode,
                targetVersionCode = targetVersionCode,
                contentOverride = contentOverride,
                onUpdateClicked = onUpdateClicked,
                onCancelled = onCancelled,
            )
            synchronized(dialogLock) {
                activeDialogRef = WeakReference(presented.dialog)
            }
            store.recordShown(
                nowMillis = System.currentTimeMillis(),
                context = activity,
            )
            UpdateAnalyticsTracker.invokeCallbackSafely(callbackName = "onDialogShown") {
                config.callbacks.onDialogShown?.invoke(priorityMode)
            }
            UpdateAnalyticsTracker.trackDialogShown(
                config = config,
                priorityMode = priorityMode,
                latestVersionCode = targetVersionCode,
                installedVersionCode = installedVersionCode,
                uiMode = presented.uiMode,
            )
            UpdateAnalyticsTracker.emitListenerEventSafely(
                config = config,
                event = UpdateEvent.Shown(
                    priorityMode = priorityMode,
                    targetVersionCode = targetVersionCode,
                ),
            )
            PandaKitResult.Success(true)
        } catch (throwable: Throwable) {
            if (throwable is CancellationException) throw throwable
            val showError = PandaKitError(
                code = PandaKitError.Code.UNKNOWN,
                message = throwable.message ?: "Failed to present PandaUpdate dialog.",
                cause = throwable,
            )
            PandaKitLog.error(
                tag = LOG_TAG,
                message = "Failed to show PandaUpdate dialog.",
                throwable = throwable,
            )
            UpdateAnalyticsTracker.trackError(config = config, error = showError)
            UpdateAnalyticsTracker.emitListenerEventSafely(
                config = config,
                event = UpdateEvent.Error(error = showError),
            )
            PandaKitResult.Failure(showError)
        }
    }

    private fun buildAndPresentDialog(
        activity: Activity,
        config: PandaUpdateConfig,
        policy: UpdatePolicy,
        priorityMode: UpdatePriorityMode,
        targetVersionCode: Long,
        contentOverride: UpdateDialogContent?,
        onUpdateClicked: ((priorityMode: UpdatePriorityMode) -> Unit)?,
        onCancelled: (() -> Unit)?,
    ): PresentedDialogResult {
        val isForceMode = priorityMode == UpdatePriorityMode.FORCE
        val isCancelable = !isForceMode
        val effectiveContent = contentOverride ?: config.defaultContent
        val effectiveDeliveryMode = policy.deliveryMode ?: config.deliveryMode

        val dialog = ComponentDialog(activity, R.style.Theme_PandaKit_Update_Dialog)
        dialog.setCancelable(isCancelable)
        dialog.setCanceledOnTouchOutside(
            if (isCancelable) effectiveContent.isCancelableOnTouchOutside else false,
        )

        val initialUiState = UpdateDialogThemeStyler.resolveInitialUiState(
            activity = activity,
            config = config,
            priorityMode = priorityMode,
            policy = policy,
            contentOverride = contentOverride,
        )
        val uiStateFlow: MutableStateFlow<UpdateUiState> = MutableStateFlow(initialUiState)

        var isDialogFinalized = false
        var lastActionElapsedMillis = 0L
        var pendingDismissSource: UpdateDismissSource? = null
        var boundSessionRef: BoundUpdateDialogSession? = null

        fun isClickDebounced(): Boolean {
            val nowElapsedMillis = SystemClock.elapsedRealtime()
            if (lastActionElapsedMillis > 0L &&
                nowElapsedMillis - lastActionElapsedMillis < ACTION_DEBOUNCE_MILLIS
            ) {
                return true
            }
            lastActionElapsedMillis = nowElapsedMillis
            return false
        }

        fun resolveUiMode(): String =
            boundSessionRef?.uiMode ?: UpdateAnalyticsTracker.UI_MODE_DEFAULT_XML

        fun handleCancellationOnce(dismissSource: UpdateDismissSource) {
            if (!isCancelable || isDialogFinalized) return
            isDialogFinalized = true
            val updatedDismissCount = store.recordCancelled(context = activity)
            val currentUiMode = resolveUiMode()

            UpdateAnalyticsTracker.invokeCallbackSafely(callbackName = "onCancelled") {
                onCancelled?.invoke()
            }
            UpdateAnalyticsTracker.invokeCallbackSafely(callbackName = "onCancelClicked") {
                config.callbacks.onCancelClicked?.invoke(dismissSource, updatedDismissCount)
            }
            UpdateAnalyticsTracker.emitListenerEventSafely(
                config = config,
                event = UpdateEvent.Cancelled(
                    dismissCount = updatedDismissCount,
                    dismissSource = dismissSource,
                ),
            )
            UpdateAnalyticsTracker.trackCancelClick(
                config = config,
                dismissSource = dismissSource,
                dismissCount = updatedDismissCount,
                latestVersionCode = targetVersionCode,
                uiMode = currentUiMode,
            )
        }

        val uiActions = UpdateUiActions(
            onUpdateClick = {
                if (!isDialogFinalized && !isClickDebounced()) {
                    if (!isForceMode) {
                        isDialogFinalized = true
                        dismissDialogSafely(dialog)
                    }

                    val willRouteToStore = effectiveDeliveryMode != UpdateDeliveryMode.CALLBACK_ONLY
                    val currentUiMode = resolveUiMode()

                    UpdateAnalyticsTracker.invokeCallbackSafely(callbackName = "onUpdateClicked") {
                        onUpdateClicked?.invoke(priorityMode)
                    }
                    val isConsumedByHost = UpdateAnalyticsTracker.invokeBooleanCallbackSafely(
                        callbackName = "onUpdateClickedCallback",
                    ) {
                        config.callbacks.onUpdateClicked?.invoke(priorityMode, willRouteToStore) == true
                    }
                    val finalRoutedToStore = willRouteToStore && !isConsumedByHost

                    UpdateAnalyticsTracker.trackCtaClick(
                        config = config,
                        priorityMode = priorityMode,
                        deliveryMode = effectiveDeliveryMode,
                        isRoutedToStore = finalRoutedToStore,
                        uiMode = currentUiMode,
                    )
                    UpdateAnalyticsTracker.emitListenerEventSafely(
                        config = config,
                        event = UpdateEvent.UpdateClicked(
                            priorityMode = priorityMode,
                            isRoutedToStore = finalRoutedToStore,
                        ),
                    )

                    if (finalRoutedToStore) {
                        val openResult = playStoreUpdateLauncher.openStoreDestination(
                            context = activity,
                            config = config,
                            policy = policy,
                        )
                        openResult.errorOrNull()?.let { storeError ->
                            UpdateAnalyticsTracker.trackError(config = config, error = storeError)
                            UpdateAnalyticsTracker.emitListenerEventSafely(
                                config = config,
                                event = UpdateEvent.Error(error = storeError),
                            )
                        }
                        UpdateAnalyticsTracker.notifyStoreFlowFinished(
                            config = config,
                            flowType = UpdateStoreFlowType.PLAY_STORE_LISTING,
                            isSuccess = openResult.isSuccess,
                        )
                    }
                }
            },
            onCancelClick = {
                if (isCancelable && !isDialogFinalized && !isClickDebounced()) {
                    pendingDismissSource = UpdateDismissSource.LATER_BUTTON
                    handleCancellationOnce(UpdateDismissSource.LATER_BUTTON)
                    dismissDialogSafely(dialog)
                }
            },
        )

        val boundSession = UpdateDialogViewBinder.bindDialogContent(
            activity = activity,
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
                    if (!isCancelable || isDialogFinalized) return
                    pendingDismissSource = UpdateDismissSource.BACK_PRESS
                    dialog.cancel()
                }
            },
        )

        val lifecycleOwner = activity as? LifecycleOwner
        val lifecycleObserver = object : DefaultLifecycleObserver {
            override fun onDestroy(owner: LifecycleOwner) {
                owner.lifecycle.removeObserver(this)
                isDialogFinalized = true
                clearActiveDialogReference(dialog)
                dismissDialogSafely(dialog)
            }
        }
        lifecycleOwner?.lifecycle?.addObserver(lifecycleObserver)

        dialog.setOnCancelListener {
            if (isCancelable) {
                val resolvedSource = pendingDismissSource ?: UpdateDismissSource.TOUCH_OUTSIDE
                handleCancellationOnce(resolvedSource)
            }
        }

        dialog.setOnDismissListener {
            boundSession.onDismissCleanup()
            lifecycleOwner?.lifecycle?.removeObserver(lifecycleObserver)
            clearActiveDialogReference(dialog)
        }

        dialog.show()
        UpdateDialogThemeStyler.configureDialogWindowBounds(activity = activity, dialog = dialog)

        return PresentedDialogResult(
            dialog = dialog,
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
                message = "Ignored exception while dismissing update dialog.",
                throwable = throwable,
            )
        }
    }

    private companion object {
        private const val ACTION_DEBOUNCE_MILLIS: Long = 400L
        private const val MIN_NON_NEGATIVE_LONG: Long = 0L
        private const val LOG_TAG: String = "PandaUpdateDialog"
    }
}
