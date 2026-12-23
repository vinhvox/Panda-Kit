package com.panda.kit.sample

import android.Manifest
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.panda.kit.core.PandaKitAnalytics
import com.panda.kit.core.PandaKitResult
import com.panda.kit.core.fold
import com.panda.kit.core.map
import com.panda.kit.feedback.PandaFeedback
import com.panda.kit.feedback.compose.PandaFeedbackCompose
import com.panda.kit.permission.DisclosurePolicy
import com.panda.kit.permission.PandaPermission
import com.panda.kit.permission.PandaPermissionType
import com.panda.kit.permission.PermissionResult
import com.panda.kit.permission.compose.PandaPermissionCompose
import com.panda.kit.rate.PandaRate
import com.panda.kit.rate.RateDialogContent
import com.panda.kit.rate.compose.PandaRateCompose
import com.panda.kit.reminder.PandaReminder
import com.panda.kit.reminder.ReminderDisplayType
import com.panda.kit.reminder.ReminderSchedule
import com.panda.kit.update.PandaUpdate
import com.panda.kit.update.UpdateSkipReason
import com.panda.kit.update.PandaUpdateConfig
import com.panda.kit.update.UpdatePriorityMode
import com.panda.kit.update.compose.PandaUpdateCompose

class MainActivity : ComponentActivity() {

    private val notificationPermissionLauncher: ActivityResultLauncher<String> =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { isGranted ->
            SamplePlaygroundStore.refreshCapabilities(applicationContext)
            val statusMessage = if (isGranted) {
                "POST_NOTIFICATIONS permission granted."
            } else {
                "POST_NOTIFICATIONS permission denied - notifications stay silent until enabled."
            }
            SamplePlaygroundStore.updateStatusBanner(statusMessage)
            SamplePlaygroundStore.appendSystemLog(
                badgeLabel = "PERMISSION",
                tone = if (isGranted) EventLogTone.INFO else EventLogTone.DAILY_CAP,
                detailMessage = statusMessage,
            )
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)

        SamplePlaygroundStore.ensureSdkConfigured(applicationContext)
        PandaKitAnalytics.trackScreen(
            screenName = SCREEN_NAME_HOME,
            screenClass = SCREEN_CLASS_MAIN,
        )
        SamplePlaygroundStore.refreshAllStatuses(applicationContext)
        PandaReminder.observeLaunchPayload(this) { payload ->
            SamplePlaygroundStore.recordLaunchPayload(scheduleId = payload.scheduleId, eventName = payload.event)
        }
        requestNotificationPermissionOnFirstLaunchIfNeeded()

        setContent {
            val playgroundState by SamplePlaygroundStore.uiState.collectAsStateWithLifecycle()
            SampleReminderScreen(
                state = playgroundState,
                onSelectAppLanguage = SamplePlaygroundStore::selectAppLanguage,
                onRequestNotificationPermission = ::requestNotificationPermissionExplicitly,
                onOpenFullScreenIntentSettings = ::openFullScreenIntentSettings,
                onRefreshCapabilities = {
                    SamplePlaygroundStore.refreshAllStatuses(applicationContext)
                    SamplePlaygroundStore.updateStatusBanner("Refreshed runtime capability, permission, rate, and update statuses.")
                },
                onRequestAllFilesXml = ::requestAllFilesXmlPermission,
                onRequestUsageStatsCompose = ::requestUsageStatsComposePermission,
                onRequestMediaVisualRuntime = ::requestMediaVisualRuntimePermission,
                onRequestSystemOverlayCustomCompose = ::requestSystemOverlayCustomComposePermission,
                onRefreshPermissions = ::refreshPermissionStatusesManually,
                onDismissLaunchBanner = SamplePlaygroundStore::dismissLaunchBanner,
                onApplyForceUpdateAndCheck = ::applySampleForceUpdateAndCheck,
                onApplyOptionIntervalUpdateAndCheck = ::applySampleOptionIntervalUpdateAndCheck,
                onSimulateNextAppLaunch = ::simulateNextAppLaunchUpdateCheck,
                onApplyOffUpdateAndCheck = ::applySampleOffUpdateAndCheck,
                onShowCustomXmlUpdate = ::showCustomXmlOverrideUpdateDialog,
                onShowCustomComposeUpdate = ::showCustomComposeOverrideUpdateDialog,
                onResetUpdateState = ::resetDemoUpdateState,
                onShowDefaultXmlDialog = ::showDefaultXmlRateDialog,
                onShowOneStarInitialXmlDialog = ::showOneStarInitialXmlRateDialog,
                onShowDefaultComposeDialog = ::showDefaultComposeRateDialog,
                onShowCustomXmlOverrideDialog = ::showCustomXmlOverrideRateDialog,
                onShowCustomComposeOverrideDialog = ::showCustomComposeOverrideRateDialog,
                onShowRateIfEligible = ::showRateIfEligible,
                onResetRateState = ::resetDemoRateState,
                onOpenFeedbackDefaultXmlTwoStars = ::openFeedbackDefaultXmlTwoStars,
                onOpenFeedbackDefaultComposeOneStar = ::openFeedbackDefaultComposeOneStar,
                onOpenFeedbackGeneralBugReport = ::openFeedbackGeneralBugReport,
                onOpenFeedbackCustomCompose = ::openFeedbackCustomCompose,
                onSelectLockscreenUiMode = SamplePlaygroundStore::selectLockscreenUiMode,
                onTriggerFullscreenReminder = ::triggerFullscreenDemoReminder,
                onTriggerHeadsUpNotification = ::triggerHeadsUpDemoReminder,
                onApplyV2RemoteConfig = ::applySampleV2RemoteConfig,
                onCancelAllSchedules = ::cancelAllDemoSchedules,
                onClearEventLogs = SamplePlaygroundStore::clearEventLogs,
            )
        }
    }

    override fun onResume() {
        super.onResume()
        PandaUpdate.resumePendingUpdateIfNeeded(this)
        SamplePlaygroundStore.refreshAllStatuses(applicationContext)
    }

    private fun requestNotificationPermissionOnFirstLaunchIfNeeded() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        if (PandaReminder.canPostNotifications(applicationContext)) return
        if (!SamplePlaygroundStore.consumeInitialPermissionPromptSlot()) return
        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    private fun requestNotificationPermissionExplicitly() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            SamplePlaygroundStore.refreshCapabilities(applicationContext)
        }
    }

    private fun openFullScreenIntentSettings() {
        val packageUri = Uri.fromParts("package", packageName, null)
        val settingsIntent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, packageUri)
        } else {
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, packageUri)
        }
        val didLaunchPrimary = try {
            startActivity(settingsIntent)
            true
        } catch (throwable: Throwable) {
            if (throwable is kotlin.coroutines.cancellation.CancellationException) throw throwable
            false
        }
        if (!didLaunchPrimary) {
            try {
                startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, packageUri))
            } catch (throwable: Throwable) {
                if (throwable is kotlin.coroutines.cancellation.CancellationException) throw throwable
            }
        }
    }

    private fun applySampleForceUpdateAndCheck() {
        trackPlaygroundClick(elementName = "apply_force_update")
        PandaUpdateCompose.clearDialogContent()
        PandaUpdate.applyRemoteConfig(applicationContext, SAMPLE_FORCE_UPDATE_JSON).fold(
            onSuccess = { policy ->
                SamplePlaygroundStore.refreshUpdateStatus(applicationContext)
                val activeLanguage = SamplePlaygroundStore.uiState.value.selectedAppLanguage
                reportUpdateDialogOutcome(
                    result = PandaUpdate.checkAndShow(activity = this).map { isUpdateDialogShowing() },
                    shownMessage = "Applied FORCE Update (v${policy.latestVersionName}, lang=${activeLanguage.tag}) -> Hard gate locked open!",
                    notShownMessage = "Applied FORCE Update, but no dialog was shown (see event log).",
                )
            },
            onFailure = { error ->
                SamplePlaygroundStore.updateStatusBanner("Force Update Remote Config failed (${error.code}): ${error.message}")
            },
        )
    }

    private fun applySampleOptionIntervalUpdateAndCheck() {
        trackPlaygroundClick(elementName = "apply_option_update")
        PandaUpdateCompose.clearDialogContent()
        PandaUpdate.resetState(applicationContext)
        PandaUpdate.applyRemoteConfig(applicationContext, SAMPLE_OPTION_INTERVAL_3_JSON).fold(
            onSuccess = { policy ->
                SamplePlaygroundStore.refreshUpdateStatus(applicationContext)
                val interval = policy.appLaunchIntervalOverride ?: PandaUpdateConfig.DEFAULT_APP_LAUNCH_INTERVAL
                val activeLanguage = SamplePlaygroundStore.uiState.value.selectedAppLanguage
                reportUpdateDialogOutcome(
                    result = PandaUpdate.checkAndShow(activity = this).map { isUpdateDialogShowing() },
                    shownMessage = "Option Update (every $interval launches, lang=${activeLanguage.tag}) -> Launch #1 shown! Close it to continue using App.",
                    notShownMessage = "Applied Option Update, but checkAndShow skipped.",
                )
            },
            onFailure = { error ->
                SamplePlaygroundStore.updateStatusBanner("Option Update Remote Config failed (${error.code}): ${error.message}")
            },
        )
    }

    private fun simulateNextAppLaunchUpdateCheck() {
        PandaUpdate.checkAndShow(activity = this).map { isUpdateDialogShowing() }.fold(
            onSuccess = { didShow ->
                SamplePlaygroundStore.refreshUpdateStatus(applicationContext)
                val launchNumber = SamplePlaygroundStore.uiState.value.updateSnapshot.appLaunchCount
                val message = if (didShow) {
                    "Simulated Launch #$launchNumber -> Update dialog shown!"
                } else {
                    "Simulated Launch #$launchNumber -> Skipped checkAndShow (see Live Event Log)."
                }
                SamplePlaygroundStore.updateStatusBanner(message)
            },
            onFailure = { error ->
                SamplePlaygroundStore.updateStatusBanner("Simulate App Launch failed (${error.code}): ${error.message}")
            },
        )
    }

    private fun isUpdateDialogShowing(): Boolean =
        PandaUpdate.evaluateEligibility(applicationContext).skipReason == UpdateSkipReason.DIALOG_ALREADY_SHOWING

    private fun applySampleOffUpdateAndCheck() {
        PandaUpdateCompose.clearDialogContent()
        PandaUpdate.applyRemoteConfig(applicationContext, SAMPLE_OFF_UPDATE_JSON).fold(
            onSuccess = {
                SamplePlaygroundStore.refreshUpdateStatus(applicationContext)
                reportUpdateDialogOutcome(
                    result = PandaUpdate.checkAndShow(activity = this),
                    shownMessage = "Update unexpectedly shown.",
                    notShownMessage = "Applied mode = OFF -> Update disabled (logged Skipped(DISABLED)).",
                )
            },
            onFailure = { error ->
                SamplePlaygroundStore.updateStatusBanner("Off Update Remote Config failed (${error.code}): ${error.message}")
            },
        )
    }

    private fun showCustomXmlOverrideUpdateDialog() {
        PandaUpdateCompose.clearDialogContent()
        val activeLanguage = SamplePlaygroundStore.uiState.value.selectedAppLanguage
        reportUpdateDialogOutcome(
            result = PandaUpdate.showDialog(
                activity = this,
                priorityMode = UpdatePriorityMode.FLEXIBLE,
                contentOverride = createSampleCustomXmlUpdateContent(language = activeLanguage),
            ),
            shownMessage = "Opened Custom XML Update Dialog (${activeLanguage.label}).",
            notShownMessage = "Update Dialog already showing.",
        )
    }

    private fun showCustomComposeOverrideUpdateDialog() {
        PandaUpdateCompose.setDialogContent { state, actions ->
            CustomComposeUpdateSheet(state = state, actions = actions)
        }
        val activeLanguage = SamplePlaygroundStore.uiState.value.selectedAppLanguage
        reportUpdateDialogOutcome(
            result = PandaUpdate.showDialog(
                activity = this,
                priorityMode = UpdatePriorityMode.FLEXIBLE,
                contentOverride = createSampleCustomComposeUpdateContent(language = activeLanguage),
            ),
            shownMessage = "Opened Custom Compose Update Sheet (${activeLanguage.label}).",
            notShownMessage = "Update Dialog already showing.",
        )
    }

    private fun reportUpdateDialogOutcome(
        result: PandaKitResult<Boolean>,
        shownMessage: String,
        notShownMessage: String,
    ) {
        result.fold(
            onSuccess = { didShow ->
                SamplePlaygroundStore.refreshUpdateStatus(applicationContext)
                SamplePlaygroundStore.updateStatusBanner(if (didShow) shownMessage else notShownMessage)
            },
            onFailure = { error ->
                SamplePlaygroundStore.updateStatusBanner("Update Dialog failed (${error.code}): ${error.message}")
            },
        )
    }

    private fun resetDemoUpdateState() {
        trackPlaygroundClick(elementName = "reset_update_state")
        PandaUpdate.resetState(applicationContext)
        SamplePlaygroundStore.refreshUpdateStatus(applicationContext)
        SamplePlaygroundStore.updateStatusBanner("Reset PandaUpdate state (policy, appLaunchCount, cooldown, and dismissCount cleared).")
        SamplePlaygroundStore.appendSystemLog(
            badgeLabel = "UPD_RESET",
            tone = EventLogTone.INFO,
            detailMessage = "Cleared persisted PandaUpdate state.",
        )
    }

    private fun showDefaultXmlRateDialog() {
        PandaRateCompose.clearDialogContent()
        val activeLanguage = SamplePlaygroundStore.uiState.value.selectedAppLanguage
        reportRateDialogOutcome(
            result = PandaRate.showDialog(activity = this),
            shownMessage = "Opened Default XML Rate Dialog — Rate.png UI (${activeLanguage.label}, 5/5 Stars).",
            notShownMessage = "Rate Dialog already showing.",
        )
    }

    private fun showOneStarInitialXmlRateDialog() {
        PandaRateCompose.clearDialogContent()
        val activeLanguage = SamplePlaygroundStore.uiState.value.selectedAppLanguage
        reportRateDialogOutcome(
            result = PandaRate.showDialog(
                activity = this,
                contentOverride = RateDialogContent(initialSelectedStars = RateDialogContent.MIN_STARS),
            ),
            shownMessage = "Opened Rate.png Card 1 — 1-Star Crying Face (${activeLanguage.label}).",
            notShownMessage = "Rate Dialog already showing.",
        )
    }

    private fun showDefaultComposeRateDialog() {
        PandaRateCompose.useDefaultComposeDialog()
        val activeLanguage = SamplePlaygroundStore.uiState.value.selectedAppLanguage
        reportRateDialogOutcome(
            result = PandaRate.showDialog(activity = this),
            shownMessage = "Opened Default Compose Rate Dialog — Rate.png UI (${activeLanguage.label}).",
            notShownMessage = "Rate Dialog already showing.",
        )
    }

    private fun showCustomXmlOverrideRateDialog() {
        PandaRateCompose.clearDialogContent()
        val activeLanguage = SamplePlaygroundStore.uiState.value.selectedAppLanguage
        reportRateDialogOutcome(
            result = PandaRate.showDialog(activity = this, contentOverride = createSampleCustomXmlRateContent()),
            shownMessage = "Opened Custom XML Override Dialog (${activeLanguage.label}, 0 Stars).",
            notShownMessage = "Rate Dialog already showing.",
        )
    }

    private fun showCustomComposeOverrideRateDialog() {
        PandaRateCompose.setDialogContent { state, actions ->
            CustomComposeRateSheet(state = state, actions = actions)
        }
        val activeLanguage = SamplePlaygroundStore.uiState.value.selectedAppLanguage
        reportRateDialogOutcome(
            result = PandaRate.showDialog(activity = this, contentOverride = createSampleCustomComposeRateContent()),
            shownMessage = "Opened Custom Compose Rate Sheet (${activeLanguage.label}).",
            notShownMessage = "Rate Dialog already showing.",
        )
    }

    private fun showRateIfEligible() {
        PandaRateCompose.clearDialogContent()
        val activeLanguage = SamplePlaygroundStore.uiState.value.selectedAppLanguage
        PandaRate.showIfEligible(activity = this).fold(
            onSuccess = { didShow ->
                SamplePlaygroundStore.refreshRateStatus(applicationContext)
                val message = if (didShow) {
                    "showIfEligible shown in ${activeLanguage.label}!"
                } else {
                    "showIfEligible skipped (see Live Event Log for skip reason)."
                }
                SamplePlaygroundStore.updateStatusBanner(message)
            },
            onFailure = { error ->
                SamplePlaygroundStore.updateStatusBanner("showIfEligible failed (${error.code}): ${error.message}")
            },
        )
    }

    private fun reportRateDialogOutcome(
        result: PandaKitResult<Boolean>,
        shownMessage: String,
        notShownMessage: String,
    ) {
        result.fold(
            onSuccess = { didShow ->
                SamplePlaygroundStore.refreshRateStatus(applicationContext)
                SamplePlaygroundStore.updateStatusBanner(if (didShow) shownMessage else notShownMessage)
            },
            onFailure = { error ->
                SamplePlaygroundStore.updateStatusBanner("Rate Dialog failed (${error.code}): ${error.message}")
            },
        )
    }

    private fun resetDemoRateState() {
        trackPlaygroundClick(elementName = "reset_rate_state")
        PandaRate.resetState(applicationContext)
        SamplePlaygroundStore.refreshRateStatus(applicationContext)
        SamplePlaygroundStore.updateStatusBanner("Reset PandaRate state (hasRated, lastSubmittedStars, cooldown, and dismissCount cleared).")
        SamplePlaygroundStore.appendSystemLog(
            badgeLabel = "RATE_RESET",
            tone = EventLogTone.INFO,
            detailMessage = "Cleared persisted PandaRate state.",
        )
    }

    private fun openFeedbackDefaultXmlTwoStars() {
        PandaFeedbackCompose.clearDialogContent()
        PandaFeedback.showDialog(this, ratingStars = 2).fold(
            onSuccess = { shown ->
                if (!shown) {
                    SamplePlaygroundStore.updateStatusBanner("Feedback sheet skipped (already showing or Activity not ready).")
                }
            },
            onFailure = { error -> SamplePlaygroundStore.updateStatusBanner("Feedback error (${error.code}): ${error.message}") },
        )
    }

    private fun openFeedbackDefaultComposeOneStar() {
        PandaFeedbackCompose.useDefaultComposeSheet()
        PandaFeedback.showDialog(this, ratingStars = 1).fold(
            onSuccess = { shown ->
                if (!shown) {
                    SamplePlaygroundStore.updateStatusBanner("Feedback sheet skipped (already showing or Activity not ready).")
                }
            },
            onFailure = { error -> SamplePlaygroundStore.updateStatusBanner("Feedback error (${error.code}): ${error.message}") },
        )
    }

    private fun openFeedbackGeneralBugReport() {
        PandaFeedbackCompose.clearDialogContent()
        PandaFeedback.showDialog(this, ratingStars = null).fold(
            onSuccess = { shown ->
                if (!shown) {
                    SamplePlaygroundStore.updateStatusBanner("Feedback sheet skipped (already showing or Activity not ready).")
                }
            },
            onFailure = { error -> SamplePlaygroundStore.updateStatusBanner("Feedback error (${error.code}): ${error.message}") },
        )
    }

    private fun openFeedbackCustomCompose() {
        PandaFeedbackCompose.setDialogContent { state, actions ->
            CustomComposeFeedbackSheet(state = state, actions = actions)
        }
        PandaFeedback.showDialog(this, ratingStars = 2).fold(
            onSuccess = { shown ->
                if (!shown) {
                    SamplePlaygroundStore.updateStatusBanner("Feedback sheet skipped (already showing or Activity not ready).")
                }
            },
            onFailure = { error -> SamplePlaygroundStore.updateStatusBanner("Feedback error (${error.code}): ${error.message}") },
        )
    }

    private fun requestAllFilesXmlPermission() {
        PandaPermissionCompose.clearDialogContent()
        PandaPermission.request(
            activity = this,
            permission = PandaPermissionType.AllFilesAccess,
            disclosurePolicy = DisclosurePolicy.ALWAYS,
        ) { result ->
            reportPermissionResult(result)
        }
    }

    private fun requestUsageStatsComposePermission() {
        PandaPermissionCompose.useDefaultComposeDialog()
        PandaPermission.request(
            activity = this,
            permission = PandaPermissionType.UsageStats,
            disclosurePolicy = DisclosurePolicy.ALWAYS,
        ) { result ->
            reportPermissionResult(result)
        }
    }

    private fun requestMediaVisualRuntimePermission() {
        PandaPermission.request(
            activity = this,
            permission = PandaPermissionType.MediaVisual,
        ) { result ->
            reportPermissionResult(result)
        }
    }

    private fun requestSystemOverlayCustomComposePermission() {
        PandaPermissionCompose.setDialogContent { state, actions ->
            CustomComposePermissionSheet(state = state, actions = actions)
        }
        PandaPermission.request(
            activity = this,
            permission = PandaPermissionType.SystemOverlay,
            disclosurePolicy = DisclosurePolicy.ALWAYS,
        ) { result ->
            reportPermissionResult(result)
        }
    }

    private fun refreshPermissionStatusesManually() {
        trackPlaygroundClick(elementName = "refresh_permissions")
        SamplePlaygroundStore.refreshPermissionStatuses(applicationContext)
        SamplePlaygroundStore.updatePermissionOutcome("Refreshed all 5 permission statuses.")
        SamplePlaygroundStore.updateStatusBanner("Refreshed permission statuses.")
    }

    private fun reportPermissionResult(result: PermissionResult) {
        SamplePlaygroundStore.refreshPermissionStatuses(applicationContext)
        val summary = "${result.permission.id} -> ${result.status}" +
            if (result.wasAutoReturnedFromSettings) " (auto-returned from Settings)" else ""
        SamplePlaygroundStore.updatePermissionOutcome("Last result: $summary")
        SamplePlaygroundStore.updateStatusBanner("Permission result: $summary")
    }

    private fun triggerFullscreenDemoReminder() {
        trackPlaygroundClick(elementName = "trigger_fullscreen_reminder")
        val schedule = ReminderSchedule.afterDelay(
            id = DEMO_FULLSCREEN_SCHEDULE_ID,
            delayMillis = DEMO_TRIGGER_DELAY_MILLIS,
            title = "Panda Lockscreen Alert",
            content = "5s Fullscreen Reminder fired! Tap Open Demo to verify deep-link launch payload.",
            buttonText = "Open Demo",
            event = DEMO_FULLSCREEN_EVENT,
            displayType = ReminderDisplayType.FULL_SCREEN,
        )
        PandaReminder.schedule(applicationContext, schedule, MainActivity::class.java).fold(
            onSuccess = {
                val activeMode = SamplePlaygroundStore.uiState.value.lockscreenUiMode
                SamplePlaygroundStore.updateStatusBanner("Scheduled Fullscreen #101 ($activeMode) in 5s - lock screen now!")
            },
            onFailure = { error -> SamplePlaygroundStore.updateStatusBanner("Schedule #101 failed (${error.code}): ${error.message}") },
        )
    }

    private fun triggerHeadsUpDemoReminder() {
        trackPlaygroundClick(elementName = "trigger_headsup_reminder")
        val schedule = ReminderSchedule.afterDelay(
            id = DEMO_HEADS_UP_SCHEDULE_ID,
            delayMillis = DEMO_TRIGGER_DELAY_MILLIS,
            title = "Panda Heads-Up Notification",
            content = "5s Notification-Only alert triggered without lockscreen takeover.",
            buttonText = "Open App",
            event = DEMO_HEADS_UP_EVENT,
            displayType = ReminderDisplayType.NOTIFICATION_ONLY,
        )
        PandaReminder.schedule(applicationContext, schedule, MainActivity::class.java).fold(
            onSuccess = { SamplePlaygroundStore.updateStatusBanner("Scheduled Heads-Up Notification #102 in 5s.") },
            onFailure = { error -> SamplePlaygroundStore.updateStatusBanner("Schedule #102 failed (${error.code}): ${error.message}") },
        )
    }

    private fun applySampleV2RemoteConfig() {
        trackPlaygroundClick(elementName = "apply_v2_reminder")
        PandaReminder.applyRemoteConfig(applicationContext, SAMPLE_V2_REMOTE_CONFIG_JSON, MainActivity::class.java).fold(
            onSuccess = { count -> SamplePlaygroundStore.updateStatusBanner("Applied V2 Smart Rotation: $count active slot(s).") },
            onFailure = { error -> SamplePlaygroundStore.updateStatusBanner("V2 Config error (${error.code}): ${error.message}") },
        )
    }

    private fun cancelAllDemoSchedules() {
        trackPlaygroundClick(elementName = "cancel_all_reminders")
        PandaReminder.cancelAll(applicationContext).fold(
            onSuccess = {
                SamplePlaygroundStore.updateStatusBanner("Cancelled all pending reminder schedules.")
                SamplePlaygroundStore.appendSystemLog(
                    badgeLabel = "CANCEL_ALL",
                    tone = EventLogTone.DISMISSED,
                    detailMessage = "Cleared all scheduled alarms.",
                )
            },
            onFailure = { error -> SamplePlaygroundStore.updateStatusBanner("Cancel all failed (${error.code}): ${error.message}") },
        )
    }

    private fun trackPlaygroundClick(elementName: String) {
        PandaKitAnalytics.trackClick(
            elementName = elementName,
            screenName = SCREEN_NAME_HOME,
        )
    }

    private companion object {
        private const val SCREEN_NAME_HOME: String = "panda_playground_home"
        private const val SCREEN_CLASS_MAIN: String = "MainActivity"
        private const val DEMO_FULLSCREEN_SCHEDULE_ID: Int = 101
        private const val DEMO_HEADS_UP_SCHEDULE_ID: Int = 102
        private const val DEMO_TRIGGER_DELAY_MILLIS: Long = 5_000L
        private const val DEMO_FULLSCREEN_EVENT: String = "demo_fullscreen_5s"
        private const val DEMO_HEADS_UP_EVENT: String = "demo_heads_up_5s"
    }
}
