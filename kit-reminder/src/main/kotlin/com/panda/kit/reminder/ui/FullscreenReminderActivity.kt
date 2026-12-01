package com.panda.kit.reminder.ui

import android.app.KeyguardManager
import android.app.NotificationManager
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.core.view.WindowCompat
import androidx.lifecycle.lifecycleScope
import com.panda.kit.core.PandaKitLog
import com.panda.kit.reminder.PandaReminderConfig
import com.panda.kit.reminder.ReminderDismissSource
import com.panda.kit.reminder.ReminderEvent
import com.panda.kit.reminder.ReminderIntentHelper
import com.panda.kit.reminder.ReminderLaunchPayload
import com.panda.kit.reminder.ReminderUiActions
import com.panda.kit.reminder.ReminderUiModel
import com.panda.kit.reminder.internal.FullscreenPayload
import com.panda.kit.reminder.internal.PersistedReminderConfig
import com.panda.kit.reminder.internal.ReminderImageLoader
import com.panda.kit.reminder.internal.ReminderInternalContract
import com.panda.kit.reminder.internal.ReminderStore
import java.util.Locale
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

public class FullscreenReminderActivity : ComponentActivity() {
    private var currentPayload: FullscreenPayload? = null
    private var activeUiMode: FullscreenUiMode = FullscreenUiMode.DEFAULT_XML
    private var modelStateFlow: MutableStateFlow<ReminderUiModel>? = null
    private var imageLoadJob: Job? = null
    private var lastActionElapsedRealtimeMs: Long = 0L

    private val uiActions: ReminderUiActions = ReminderUiActions(
        onOpenClick = ::handleCtaAction,
        onDismissClick = { handleDismissAction(ReminderDismissSource.CLOSE_BUTTON) },
    )

    protected override fun onCreate(savedInstanceState: Bundle?) {
        configureLockscreenWindow()
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)

        val initialPayload = ReminderInternalContract.readFullscreenPayload(intent)
        if (initialPayload == null) {
            PandaKitLog.warn(LOG_TAG, "Missing FullscreenPayload in intent; finishing gracefully.")
            finish()
            return
        }
        registerBackPressDismissal()
        presentPayload(payload = initialPayload, shouldInstallUi = true)
    }

    protected override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val updatedPayload = ReminderInternalContract.readFullscreenPayload(intent)
        if (updatedPayload == null) {
            if (currentPayload == null) finish()
            return
        }
        presentPayload(payload = updatedPayload, shouldInstallUi = modelStateFlow == null)
    }

    private fun presentPayload(payload: FullscreenPayload, shouldInstallUi: Boolean) {
        val persistedConfig = ReminderStore(applicationContext).readConfig()
        val runtimeConfig = ReminderInternalContract.activeRuntimeConfig.get()
        val nextModel = FullscreenReminderXmlRenderer.buildInitialUiModel(this, payload)
        currentPayload = payload
        val stateFlow = modelStateFlow?.also { existing -> existing.value = nextModel }
            ?: MutableStateFlow(nextModel).also { created -> modelStateFlow = created }
        if (shouldInstallUi) {
            activeUiMode = installFullscreenUi(
                initialModel = nextModel,
                stateFlow = stateFlow,
                persistedConfig = persistedConfig,
                runtimeConfig = runtimeConfig,
            )
        }
        notifyFullscreenShown(nextModel, persistedConfig, runtimeConfig)
        startAsyncBitmapLoading(payload, stateFlow)
    }

    private fun installFullscreenUi(
        initialModel: ReminderUiModel,
        stateFlow: MutableStateFlow<ReminderUiModel>,
        persistedConfig: PersistedReminderConfig,
        runtimeConfig: PandaReminderConfig,
    ): FullscreenUiMode {
        val customRenderer = ReminderInternalContract.fullscreenRendererRef.get()
        if (customRenderer != null) {
            val isRendered = try {
                customRenderer.render(
                    activity = this,
                    initialModel = initialModel,
                    modelFlow = stateFlow.asStateFlow(),
                    actions = uiActions,
                )
                true
            } catch (throwable: Throwable) {
                if (throwable is kotlin.coroutines.cancellation.CancellationException) throw throwable
                PandaKitLog.error(LOG_TAG, "Custom fullscreen renderer failed; falling back to XML.", throwable)
                false
            }
            if (isRendered) return FullscreenUiMode.CUSTOM_RENDERER
        }
        return FullscreenReminderXmlRenderer.mountXmlLayout(
            activity = this,
            modelFlow = stateFlow.asStateFlow(),
            actions = uiActions,
            persistedConfig = persistedConfig,
            runtimeConfig = runtimeConfig,
        )
    }

    private fun notifyFullscreenShown(
        model: ReminderUiModel,
        persistedConfig: PersistedReminderConfig,
        runtimeConfig: PandaReminderConfig,
    ) {
        try {
            runtimeConfig.callbacks.onFullscreenShown?.invoke(model)
        } catch (throwable: Throwable) {
            if (throwable is kotlin.coroutines.cancellation.CancellationException) throw throwable
            PandaKitLog.warn(LOG_TAG, "Host onFullscreenShown callback threw", throwable)
        }
        ReminderInternalContract.trackReminderAnalytics(
            persistedConfig = persistedConfig,
            suffix = ReminderInternalContract.ANALYTICS_SUFFIX_FULLSCREEN_SHOWN,
            params = mapOf(
                ReminderInternalContract.PARAM_SCHEDULE_ID to model.scheduleId,
                ReminderInternalContract.PARAM_EVENT to model.event,
                ReminderInternalContract.PARAM_UI_MODE to activeUiMode.analyticsValue,
            ),
        )
    }

    private fun startAsyncBitmapLoading(payload: FullscreenPayload, stateFlow: MutableStateFlow<ReminderUiModel>) {
        imageLoadJob?.cancel()
        if (payload.imageUrl.isBlank() && payload.backgroundUrl.isBlank()) return
        imageLoadJob = lifecycleScope.launch {
            if (payload.imageUrl.isNotBlank()) {
                launch {
                    val hero = ReminderImageLoader.loadBitmap(applicationContext, payload.imageUrl, ReminderImageLoader.DEFAULT_HERO_MAX_DIMENSION_PX)
                    if (hero != null && !hero.isRecycled) stateFlow.update { it.copy(heroBitmap = hero) }
                }
            }
            if (payload.backgroundUrl.isNotBlank()) {
                launch {
                    val background = ReminderImageLoader.loadBitmap(applicationContext, payload.backgroundUrl, ReminderImageLoader.DEFAULT_BACKGROUND_MAX_DIMENSION_PX)
                    if (background != null && !background.isRecycled) stateFlow.update { it.copy(backgroundBitmap = background) }
                }
            }
        }
    }

    private fun configureLockscreenWindow() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
                    WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD,
            )
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        requestKeyguardDismissal(onlyWhenNonSecure = true)
    }

    private fun requestKeyguardDismissal(onlyWhenNonSecure: Boolean) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        try {
            val keyguardManager = getSystemService(KeyguardManager::class.java) ?: return
            if (keyguardManager.isKeyguardLocked && (!onlyWhenNonSecure || !keyguardManager.isDeviceLocked)) {
                keyguardManager.requestDismissKeyguard(this, null)
            }
        } catch (throwable: Throwable) {
            if (throwable is kotlin.coroutines.cancellation.CancellationException) throw throwable
            PandaKitLog.warn(LOG_TAG, "Unable to request keyguard dismissal", throwable)
        }
    }

    private fun registerBackPressDismissal() {
        onBackPressedDispatcher.addCallback(
            this,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() {
                    handleDismissAction(ReminderDismissSource.BACK_PRESS)
                }
            },
        )
    }

    private fun canPerformUserAction(): Boolean {
        val nowElapsedMs = SystemClock.elapsedRealtime()
        if (nowElapsedMs - lastActionElapsedRealtimeMs < CLICK_DEBOUNCE_MS) return false
        lastActionElapsedRealtimeMs = nowElapsedMs
        return true
    }

    private fun handleCtaAction() {
        if (!canPerformUserAction()) return
        val activePayload = currentPayload ?: run { finish(); return }
        val currentModel = modelStateFlow?.value ?: FullscreenReminderXmlRenderer.buildInitialUiModel(this, activePayload)
        val persistedConfig = ReminderStore(applicationContext).readConfig()
        val runtimeConfig = ReminderInternalContract.activeRuntimeConfig.get()

        cancelActiveNotification(activePayload.notificationId)
        ReminderInternalContract.dispatchEvent(ReminderEvent.Opened(activePayload.scheduleId, activePayload.event))
        ReminderInternalContract.trackReminderAnalytics(
            persistedConfig = persistedConfig,
            suffix = ReminderInternalContract.ANALYTICS_SUFFIX_CTA_CLICK,
            params = mapOf(
                ReminderInternalContract.PARAM_SCHEDULE_ID to activePayload.scheduleId,
                ReminderInternalContract.PARAM_EVENT to activePayload.event,
                ReminderInternalContract.PARAM_CONTENT_LOCK_TYPE to activePayload.event,
                ReminderInternalContract.PARAM_UI_MODE to activeUiMode.analyticsValue,
            ),
        )
        requestKeyguardDismissal(onlyWhenNonSecure = false)

        val isConsumedByHost = try {
            runtimeConfig.callbacks.onCtaClicked?.invoke(currentModel) == true
        } catch (throwable: Throwable) {
            if (throwable is kotlin.coroutines.cancellation.CancellationException) throw throwable
            PandaKitLog.warn(LOG_TAG, "Host onCtaClicked callback threw; proceeding with default launch", throwable)
            false
        }
        if (!isConsumedByHost) launchHostTargetActivity(activePayload, runtimeConfig)
        finish()
    }

    private fun handleDismissAction(source: ReminderDismissSource) {
        if (!canPerformUserAction()) return
        val activePayload = currentPayload
        if (activePayload != null) {
            val currentModel = modelStateFlow?.value ?: FullscreenReminderXmlRenderer.buildInitialUiModel(this, activePayload)
            val persistedConfig = ReminderStore(applicationContext).readConfig()
            val runtimeConfig = ReminderInternalContract.activeRuntimeConfig.get()

            cancelActiveNotification(activePayload.notificationId)
            ReminderInternalContract.dispatchEvent(ReminderEvent.Dismissed(activePayload.scheduleId, activePayload.event))
            try {
                runtimeConfig.callbacks.onDismissClicked?.invoke(currentModel, source)
            } catch (throwable: Throwable) {
                if (throwable is kotlin.coroutines.cancellation.CancellationException) throw throwable
                PandaKitLog.warn(LOG_TAG, "Host onDismissClicked callback threw", throwable)
            }
            ReminderInternalContract.trackReminderAnalytics(
                persistedConfig = persistedConfig,
                suffix = ReminderInternalContract.ANALYTICS_SUFFIX_DISMISS_CLICK,
                params = mapOf(
                    ReminderInternalContract.PARAM_SCHEDULE_ID to activePayload.scheduleId,
                    ReminderInternalContract.PARAM_EVENT to activePayload.event,
                    ReminderInternalContract.PARAM_DISMISS_SOURCE to source.name.lowercase(Locale.ROOT),
                    ReminderInternalContract.PARAM_UI_MODE to activeUiMode.analyticsValue,
                ),
            )
        }
        finish()
    }

    private fun launchHostTargetActivity(
        payload: FullscreenPayload,
        runtimeConfig: PandaReminderConfig,
    ) {
        val launchPayload = ReminderLaunchPayload(isFromReminder = true, event = payload.event, scheduleId = payload.scheduleId)
        val factoryIntent = try {
            runtimeConfig.intentFactory?.createTargetIntent(this, launchPayload)
        } catch (throwable: Throwable) {
            if (throwable is kotlin.coroutines.cancellation.CancellationException) throw throwable
            PandaKitLog.warn(LOG_TAG, "Host intentFactory threw on CTA click; falling back", throwable)
            null
        }
        val primaryIntent = factoryIntent
            ?: resolveExplicitTargetIntent(payload.targetActivityClassName)
            ?: resolvePackageLauncherIntent()
            ?: return
        prepareAndStartTargetIntent(primaryIntent, payload, allowLauncherFallback = true)
    }

    private fun prepareAndStartTargetIntent(
        targetIntent: Intent,
        payload: FullscreenPayload,
        allowLauncherFallback: Boolean,
    ) {
        ReminderIntentHelper.attachLaunchExtras(targetIntent, payload.scheduleId, payload.event)
        targetIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        try {
            startActivity(targetIntent)
        } catch (throwable: Throwable) {
            if (throwable is kotlin.coroutines.cancellation.CancellationException) throw throwable
            PandaKitLog.warn(LOG_TAG, "Failed to start target activity; attempting launcher fallback", throwable)
            if (allowLauncherFallback) {
                val fallbackIntent = resolvePackageLauncherIntent() ?: return
                prepareAndStartTargetIntent(fallbackIntent, payload, allowLauncherFallback = false)
            }
        }
    }

    private fun resolveExplicitTargetIntent(targetActivityClassName: String): Intent? {
        if (targetActivityClassName.isBlank()) return null
        return try {
            Intent(this, Class.forName(targetActivityClassName))
        } catch (throwable: Throwable) {
            if (throwable is kotlin.coroutines.cancellation.CancellationException) throw throwable
            PandaKitLog.warn(LOG_TAG, "Could not resolve targetActivityClassName=$targetActivityClassName", throwable)
            null
        }
    }

    private fun resolvePackageLauncherIntent(): Intent? = try {
        packageManager.getLaunchIntentForPackage(packageName)
    } catch (throwable: Throwable) {
        if (throwable is kotlin.coroutines.cancellation.CancellationException) throw throwable
        PandaKitLog.warn(LOG_TAG, "Could not resolve host package launch intent", throwable)
        null
    }

    private fun cancelActiveNotification(notificationId: Int) {
        try {
            getSystemService(NotificationManager::class.java)?.cancel(notificationId)
        } catch (throwable: Throwable) {
            if (throwable is kotlin.coroutines.cancellation.CancellationException) throw throwable
            PandaKitLog.warn(LOG_TAG, "Failed to cancel active notification $notificationId", throwable)
        }
    }

    private companion object {
        private const val LOG_TAG: String = "FullscreenReminderAct"
        private const val CLICK_DEBOUNCE_MS: Long = 400L
    }
}
