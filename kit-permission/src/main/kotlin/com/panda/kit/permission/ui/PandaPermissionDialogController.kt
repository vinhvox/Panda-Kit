package com.panda.kit.permission.ui

import android.app.Activity
import android.app.Dialog
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.view.Gravity
import android.view.ViewGroup
import android.view.Window
import androidx.activity.ComponentDialog
import androidx.activity.OnBackPressedCallback
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import com.panda.kit.core.PandaKitLog
import com.panda.kit.permission.PandaPermissionConfig
import com.panda.kit.permission.PandaPermissionDialogRenderer
import com.panda.kit.permission.PandaPermissionType
import com.panda.kit.permission.PermissionDialogContent
import com.panda.kit.permission.PermissionDialogStep
import com.panda.kit.permission.PermissionDismissSource
import com.panda.kit.permission.PermissionUiActions
import com.panda.kit.permission.internal.PermissionAnalyticsTracker
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.lang.ref.WeakReference
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.cancellation.CancellationException

internal class PandaPermissionDialogController {
    private val dialogLock: Any = Any()

    @Volatile
    private var activeDialogRef: WeakReference<Dialog> = WeakReference(null)

    internal fun show(
        activity: Activity,
        config: PandaPermissionConfig,
        permission: PandaPermissionType,
        step: PermissionDialogStep,
        contentOverride: PermissionDialogContent?,
        dialogRenderer: PandaPermissionDialogRenderer?,
        onConfirmed: () -> Unit,
        onCancelled: () -> Unit,
    ) {
        if (activity.isFinishing || activity.isDestroyed) {
            onCancelled()
            return
        }

        synchronized(dialogLock) {
            val existing = activeDialogRef.get()
            if (existing != null && existing.isShowing) {
                onCancelled()
                return
            }
        }

        val activeLocale = PermissionDialogStateResolver.resolveActiveLocale(
            activity = activity,
            config = config,
        )
        val localizedContext = PermissionDialogStateResolver.resolveLocalizedContext(
            activity = activity,
            activeLocale = activeLocale,
        )
        val initialState = PermissionDialogStateResolver.resolveUiState(
            activity = activity,
            config = config,
            permission = permission,
            step = step,
            contentOverride = contentOverride,
            activeLocale = activeLocale,
            localizedContext = localizedContext,
        )

        val stateFlow = MutableStateFlow(initialState)
        val dialog = ComponentDialog(activity)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        dialog.setCancelable(initialState.isCancelable)
        dialog.setCanceledOnTouchOutside(initialState.isCancelable)

        val isTerminalHandled = AtomicBoolean(false)
        var resolvedUiMode: String = PermissionAnalyticsTracker.UI_MODE_DEFAULT_XML
        val lifecycleOwner = activity as? LifecycleOwner
        var lifecycleObserver: DefaultLifecycleObserver? = null

        val detachObserver: () -> Unit = {
            val observer = lifecycleObserver
            lifecycleObserver = null
            if (lifecycleOwner != null && observer != null) {
                try {
                    lifecycleOwner.lifecycle.removeObserver(observer)
                } catch (throwable: Throwable) {
                    if (throwable is CancellationException) throw throwable
                }
            }
            synchronized(dialogLock) {
                if (activeDialogRef.get() === dialog) {
                    activeDialogRef = WeakReference(null)
                }
            }
        }

        val handleConfirm: () -> Unit = {
            if (isTerminalHandled.compareAndSet(false, true)) {
                detachObserver()
                safeDismiss(dialog)
                PermissionAnalyticsTracker.trackDisclosureAccepted(
                    config = config,
                    permission = permission,
                    step = step,
                    uiMode = resolvedUiMode,
                )
                onConfirmed()
            }
        }

        val handleCancel: (PermissionDismissSource) -> Unit = { source ->
            if (isTerminalHandled.compareAndSet(false, true)) {
                detachObserver()
                safeDismiss(dialog)
                PermissionAnalyticsTracker.trackDisclosureCancelled(
                    config = config,
                    permission = permission,
                    step = step,
                    source = source,
                    uiMode = resolvedUiMode,
                )
                onCancelled()
            }
        }

        val actions = PermissionUiActions(
            onConfirmClick = handleConfirm,
            onCancelClick = { handleCancel(PermissionDismissSource.CANCEL_BUTTON) },
        )

        resolvedUiMode = PermissionDialogViewBinder.bindDialogContent(
            activity = activity,
            localizedContext = localizedContext,
            dialog = dialog,
            config = config,
            contentOverride = contentOverride,
            stateFlow = stateFlow.asStateFlow(),
            actions = actions,
            dialogRenderer = dialogRenderer,
        )

        dialog.onBackPressedDispatcher.addCallback(
            dialog,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() {
                    if (initialState.isCancelable) {
                        handleCancel(PermissionDismissSource.BACK_PRESS)
                    }
                }
            },
        )

        dialog.setOnCancelListener {
            handleCancel(PermissionDismissSource.TOUCH_OUTSIDE)
        }

        dialog.setOnDismissListener {
            detachObserver()
        }

        if (lifecycleOwner != null) {
            val observer = object : DefaultLifecycleObserver {
                override fun onDestroy(owner: LifecycleOwner) {
                    if (isTerminalHandled.compareAndSet(false, true)) {
                        detachObserver()
                        safeDismiss(dialog)
                        onCancelled()
                    }
                }
            }
            lifecycleObserver = observer
            lifecycleOwner.lifecycle.addObserver(observer)
        }

        try {
            dialog.show()
            dialog.window?.apply {
                setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
                setLayout(
                    PermissionDialogThemeStyler.computeDialogWindowWidth(activity),
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                )
                setGravity(Gravity.CENTER)
            }
            synchronized(dialogLock) {
                activeDialogRef = WeakReference(dialog)
            }
            PermissionAnalyticsTracker.trackDisclosureShown(
                config = config,
                permission = permission,
                step = step,
                uiMode = resolvedUiMode,
            )
        } catch (throwable: Throwable) {
            if (throwable is CancellationException) throw throwable
            PandaKitLog.warn(
                tag = LOG_TAG,
                message = "Failed to show permission dialog.",
                throwable = throwable,
            )
            if (isTerminalHandled.compareAndSet(false, true)) {
                detachObserver()
                safeDismiss(dialog)
                onCancelled()
            }
        }
    }

    internal fun dismissActiveDialog() {
        val dialog = synchronized(dialogLock) {
            activeDialogRef.get().also { activeDialogRef = WeakReference(null) }
        }
        if (dialog != null) {
            safeDismiss(dialog)
        }
    }

    private fun safeDismiss(dialog: Dialog) {
        try {
            if (dialog.isShowing) {
                dialog.dismiss()
            }
        } catch (throwable: Throwable) {
            if (throwable is CancellationException) throw throwable
        }
    }

    private companion object {
        private const val LOG_TAG: String = "PandaPermissionDialog"
    }
}
