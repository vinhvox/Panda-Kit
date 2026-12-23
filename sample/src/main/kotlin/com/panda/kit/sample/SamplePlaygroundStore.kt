package com.panda.kit.sample

import android.content.Context
import com.panda.kit.core.PandaKit
import com.panda.kit.core.PandaKitAnalytics
import com.panda.kit.core.PandaKitResult
import com.panda.kit.feedback.FeedbackEvent
import com.panda.kit.feedback.FeedbackThemeMode
import com.panda.kit.feedback.FeedbackTransport
import com.panda.kit.feedback.PandaFeedback
import com.panda.kit.feedback.PandaFeedbackCallbacks
import com.panda.kit.permission.DisclosurePolicy
import com.panda.kit.permission.PandaPermission
import com.panda.kit.permission.PandaPermissionCallbacks
import com.panda.kit.permission.PandaPermissionListener
import com.panda.kit.permission.PandaPermissionType
import com.panda.kit.permission.PermissionEvent
import com.panda.kit.permission.PermissionThemeMode
import com.panda.kit.rate.PandaRate
import com.panda.kit.rate.PandaRateCallbacks
import com.panda.kit.rate.PandaRateConfig
import com.panda.kit.rate.PandaRateListener
import com.panda.kit.rate.RateDialogContent
import com.panda.kit.rate.RateEvent
import com.panda.kit.rate.RateThemeMode
import com.panda.kit.rate.StoreReviewMode
import com.panda.kit.reminder.PandaReminder
import com.panda.kit.reminder.PandaReminderCallbacks
import com.panda.kit.reminder.PandaReminderListener
import com.panda.kit.reminder.ReminderEvent
import com.panda.kit.reminder.compose.PandaReminderCompose
import com.panda.kit.update.PandaUpdate
import com.panda.kit.update.PandaUpdateCallbacks
import com.panda.kit.update.PandaUpdateConfig
import com.panda.kit.update.PandaUpdateListener
import com.panda.kit.update.UpdateDeliveryMode
import com.panda.kit.update.UpdateDialogContent
import com.panda.kit.update.UpdateEvent
import com.panda.kit.update.UpdateThemeMode
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

private enum class SdkBootstrapPhase { UNINITIALIZED, CONFIGURED }
private enum class PermissionPromptPhase { NOT_PROMPTED, PROMPTED }

internal enum class SampleAppLanguage(
    val tag: String,
    val label: String,
) {
    EN(tag = "en", label = "English"),
    VI(tag = "vi", label = "Tiếng Việt"),
    ES(tag = "es", label = "Español"),
    JA(tag = "ja", label = "日本語"),
    ;

    companion object {
        fun fromDeviceLocale(locale: Locale = Locale.getDefault()): SampleAppLanguage =
            when (locale.language.lowercase(Locale.ROOT)) {
                VI.tag -> VI
                ES.tag -> ES
                JA.tag -> JA
                else -> EN
            }
    }
}

internal object SamplePlaygroundStore {
    private const val DEMO_CHANNEL_NAME: String = "Panda Kit Demo"
    private const val PLAYGROUND_SCREEN_NAME: String = "panda_playground_home"
    private const val MAX_LOG_ENTRIES: Int = 100
    private const val TIME_PATTERN: String = "HH:mm:ss"
    private const val DEMO_RATE_MIN_STARS_FOR_STORE: Int = PandaRateConfig.DEFAULT_MIN_STARS_FOR_STORE
    private const val DEMO_RATE_MAX_DISMISS_COUNT: Int = PandaRateConfig.DEFAULT_MAX_DISMISS_COUNT
    private const val DEMO_UPDATE_APP_LAUNCH_INTERVAL: Int = PandaUpdateConfig.DEFAULT_APP_LAUNCH_INTERVAL
    private const val DEMO_UPDATE_STORE_VERSION_CODE: Long = 999L
    private const val DEMO_UPDATE_MAX_DISMISS_COUNT: Int = PandaUpdateConfig.DEFAULT_MAX_DISMISS_COUNT

    private val entrySequence: AtomicLong = AtomicLong(1L)
    private val mutableUiState: MutableStateFlow<SamplePlaygroundUiState> = MutableStateFlow(SamplePlaygroundUiState())

    @Volatile
    private var bootstrapPhase: SdkBootstrapPhase = SdkBootstrapPhase.UNINITIALIZED

    @Volatile
    private var permissionPromptPhase: PermissionPromptPhase = PermissionPromptPhase.NOT_PROMPTED

    val uiState: StateFlow<SamplePlaygroundUiState> = mutableUiState.asStateFlow()

    fun ensureSdkConfigured(hostContext: Context) {
        if (bootstrapPhase == SdkBootstrapPhase.CONFIGURED) return
        synchronized(this) {
            if (bootstrapPhase == SdkBootstrapPhase.CONFIGURED) return
            val applicationContext = hostContext.applicationContext
            PandaKit.setup {
                isDebugLogging = true
                languageTag { mutableUiState.value.selectedAppLanguage.tag }
                onAnalyticsEvent { eventName, params ->
                    val formattedParams = if (params.isEmpty()) {
                        "{}"
                    } else {
                        params.entries.joinToString(prefix = "{", postfix = "}") { (key, value) -> "$key=$value" }
                    }
                    appendSystemLog(
                        badgeLabel = "ANALYTICS",
                        tone = EventLogTone.ANALYTICS,
                        detailMessage = "$eventName $formattedParams",
                    )
                }
            }

            configureReminderSdk(applicationContext)
            configureRateSdk(applicationContext)
            configureFeedbackSdk(applicationContext)
            configureUpdateSdk(applicationContext)
            configurePermissionSdk(applicationContext)

            bootstrapPhase = SdkBootstrapPhase.CONFIGURED
        }
    }

    private fun configureReminderSdk(applicationContext: Context) {
        PandaReminder.configure(applicationContext) {
            targetActivityClass = MainActivity::class.java
            channelName = DEMO_CHANNEL_NAME
            smallIconResId = R.drawable.ic_sample_launcher
            callbacks = PandaReminderCallbacks(
                onFullscreenShown = { model ->
                    appendSystemLog(
                        badgeLabel = "CB_REM_SHOWN",
                        tone = EventLogTone.INFO,
                        detailMessage = "onFullscreenShown(id=${model.scheduleId}, event=\"${model.event}\")",
                    )
                },
                onCtaClicked = { model ->
                    appendSystemLog(
                        badgeLabel = "CB_REM_CTA",
                        tone = EventLogTone.OPENED,
                        detailMessage = "onCtaClicked(id=${model.scheduleId}, event=\"${model.event}\")",
                    )
                    false
                },
                onDismissClicked = { model, source ->
                    appendSystemLog(
                        badgeLabel = "CB_REM_DISMISS",
                        tone = EventLogTone.DISMISSED,
                        detailMessage = "onDismissClicked(id=${model.scheduleId}, source=$source)",
                    )
                },
                onNotificationPosted = { scheduleId, event, displayType ->
                    appendSystemLog(
                        badgeLabel = "CB_REM_POST",
                        tone = EventLogTone.INFO,
                        detailMessage = "onNotificationPosted(id=$scheduleId, event=\"$event\", type=$displayType)",
                    )
                },
            )
            listener = PandaReminderListener { reminderEvent -> onSdkReminderEvent(reminderEvent) }
        }
    }

    private fun configureRateSdk(applicationContext: Context) {
        PandaRate.configure(applicationContext) {
            minStarsForStoreReview = DEMO_RATE_MIN_STARS_FOR_STORE
            storeReviewMode = StoreReviewMode.IN_APP_REVIEW_THEN_STORE
            themeMode = RateThemeMode.DARK
            maxDismissCount = DEMO_RATE_MAX_DISMISS_COUNT
            defaultContent = RateDialogContent()
            callbacks = PandaRateCallbacks(
                onDialogShown = {
                    appendSystemLog(
                        badgeLabel = "CB_RATE_SHOWN",
                        tone = EventLogTone.INFO,
                        detailMessage = "onDialogShown(lang=${mutableUiState.value.selectedAppLanguage.tag})",
                    )
                },
                onStarClicked = { selectedStars, previousStars ->
                    appendSystemLog(
                        badgeLabel = "CB_RATE_STAR",
                        tone = EventLogTone.INFO,
                        detailMessage = "onStarClicked($previousStars -> $selectedStars)",
                    )
                },
                onRateClicked = { selectedStars, isRoutedToStore ->
                    appendSystemLog(
                        badgeLabel = "CB_RATE_SUBMIT",
                        tone = EventLogTone.OPENED,
                        detailMessage = "onRateClicked(stars=$selectedStars, store=$isRoutedToStore)",
                    )
                    false
                },
                onCancelClicked = { dismissSource, selectedStars, dismissCount ->
                    appendSystemLog(
                        badgeLabel = "CB_RATE_CANCEL",
                        tone = EventLogTone.DISMISSED,
                        detailMessage = "onCancelClicked(source=$dismissSource, stars=$selectedStars, count=$dismissCount)",
                    )
                },
                onStoreFlowFinished = { flowType, isSuccess ->
                    appendSystemLog(
                        badgeLabel = "CB_RATE_STORE",
                        tone = EventLogTone.INFO,
                        detailMessage = "onStoreFlowFinished(flowType=$flowType, isSuccess=$isSuccess)",
                    )
                },
            )
            onBeforeExternalFlow = {
                appendSystemLog(
                    badgeLabel = "RATE_EXT_FLOW",
                    tone = EventLogTone.INFO,
                    detailMessage = "onBeforeExternalFlow invoked (pause AppOpen ad).",
                )
            }
            onLowRatingFeedback = { selectedStars ->
                updateStatusBanner("Captured $selectedStars/5 Stars feedback internally (Play Store skipped).")
                appendSystemLog(
                    badgeLabel = "RATE_FEEDBACK",
                    tone = EventLogTone.DAILY_CAP,
                    detailMessage = "onLowRatingFeedback(selectedStars=$selectedStars)",
                )
            }
            listener = PandaRateListener { rateEvent -> onSdkRateEvent(applicationContext, rateEvent) }
        }
    }

    private fun configureFeedbackSdk(applicationContext: Context) {
        PandaFeedback.configure(applicationContext) {
            themeMode = FeedbackThemeMode.SYSTEM
            bindToPandaRate = true
            customTransport = FeedbackTransport { submission ->
                appendSystemLog(
                    badgeLabel = "FB_TRANSPORT",
                    tone = EventLogTone.OPENED,
                    detailMessage = "Delivered ${submission.submissionId} (stars=${submission.ratingStars ?: "general"}, reasons=${submission.selectedReasonIds.size})",
                )
                PandaKitResult.Success(Unit)
            }
            callbacks = PandaFeedbackCallbacks(
                onDialogShown = { ratingStars ->
                    appendSystemLog(
                        badgeLabel = "CB_FB_SHOWN",
                        tone = EventLogTone.INFO,
                        detailMessage = "onDialogShown(stars=${ratingStars ?: "general"}, lang=${mutableUiState.value.selectedAppLanguage.tag})",
                    )
                },
                onSubmitted = { submission ->
                    appendSystemLog(
                        badgeLabel = "CB_FB_SUBMIT",
                        tone = EventLogTone.OPENED,
                        detailMessage = "onSubmitted(id=${submission.submissionId}, stars=${submission.ratingStars ?: "none"})",
                    )
                },
                onDispatchFinished = { submissionId, isSuccess ->
                    appendSystemLog(
                        badgeLabel = "CB_FB_DISPATCH",
                        tone = if (isSuccess) EventLogTone.OPENED else EventLogTone.ERROR,
                        detailMessage = "onDispatchFinished(id=$submissionId, isSuccess=$isSuccess)",
                    )
                },
                onCancelled = { ratingStars, source ->
                    appendSystemLog(
                        badgeLabel = "CB_FB_CANCEL",
                        tone = EventLogTone.DISMISSED,
                        detailMessage = "onCancelled(stars=${ratingStars ?: "general"}, source=$source)",
                    )
                },
            )
            onEvent { feedbackEvent -> onSdkFeedbackEvent(applicationContext, feedbackEvent) }
        }
    }

    private fun configureUpdateSdk(applicationContext: Context) {
        PandaUpdate.configure(applicationContext) {
            deliveryMode = UpdateDeliveryMode.CUSTOM_DIALOG_THEN_STORE
            themeMode = UpdateThemeMode.SYSTEM
            appLaunchInterval = DEMO_UPDATE_APP_LAUNCH_INTERVAL
            maxDismissCount = DEMO_UPDATE_MAX_DISMISS_COUNT
            // The sample is never installed from Google Play; this only works in the debug build.
            debugStoreVersionCode = DEMO_UPDATE_STORE_VERSION_CODE
            defaultContent = UpdateDialogContent(
                logoResId = R.drawable.ic_sample_launcher,
            )
            callbacks = PandaUpdateCallbacks(
                onDialogShown = { priorityMode ->
                    appendSystemLog(
                        badgeLabel = "CB_UPD_SHOWN",
                        tone = EventLogTone.INFO,
                        detailMessage = "onDialogShown(priorityMode=$priorityMode, lang=${mutableUiState.value.selectedAppLanguage.tag})",
                    )
                },
                onUpdateClicked = { priorityMode, isRoutedToStore ->
                    appendSystemLog(
                        badgeLabel = "CB_UPD_CLICK",
                        tone = EventLogTone.OPENED,
                        detailMessage = "onUpdateClicked(priorityMode=$priorityMode, store=$isRoutedToStore)",
                    )
                    false
                },
                onCancelClicked = { dismissSource, dismissCount ->
                    appendSystemLog(
                        badgeLabel = "CB_UPD_CANCEL",
                        tone = EventLogTone.DISMISSED,
                        detailMessage = "onCancelClicked(source=$dismissSource, dismissCount=$dismissCount)",
                    )
                },
                onFlexibleUpdateDownloaded = {
                    appendSystemLog(
                        badgeLabel = "CB_UPD_DL",
                        tone = EventLogTone.OPENED,
                        detailMessage = "onFlexibleUpdateDownloaded()",
                    )
                },
                onStoreFlowFinished = { flowType, isSuccess ->
                    appendSystemLog(
                        badgeLabel = "CB_UPD_STORE",
                        tone = EventLogTone.INFO,
                        detailMessage = "onStoreFlowFinished(flowType=$flowType, isSuccess=$isSuccess)",
                    )
                },
            )
            onBeforeExternalFlow = {
                appendSystemLog(
                    badgeLabel = "UPD_EXT_FLOW",
                    tone = EventLogTone.INFO,
                    detailMessage = "PandaUpdate onBeforeExternalFlow invoked (pause AppOpen ad).",
                )
            }
            listener = PandaUpdateListener { updateEvent -> onSdkUpdateEvent(applicationContext, updateEvent) }
        }
    }

    private fun configurePermissionSdk(applicationContext: Context) {
        PandaPermission.configure(applicationContext) {
            themeMode = PermissionThemeMode.SYSTEM
            defaultDisclosurePolicy = DisclosurePolicy.AUTO
            isAutoReturnFromSettingsEnabled = true
            callbacks = PandaPermissionCallbacks(
                onDisclosureShown = { permission, step ->
                    appendSystemLog(
                        badgeLabel = "CB_PERM_SHOWN",
                        tone = EventLogTone.INFO,
                        detailMessage = "onDisclosureShown(permission=${permission.id}, step=$step)",
                    )
                },
                onDisclosureConfirmed = { permission, step ->
                    appendSystemLog(
                        badgeLabel = "CB_PERM_CONFIRM",
                        tone = EventLogTone.INFO,
                        detailMessage = "onDisclosureConfirmed(permission=${permission.id}, step=$step)",
                    )
                },
                onDisclosureCancelled = { permission, step, source ->
                    appendSystemLog(
                        badgeLabel = "CB_PERM_CANCEL",
                        tone = EventLogTone.DISMISSED,
                        detailMessage = "onDisclosureCancelled(permission=${permission.id}, step=$step, source=$source)",
                    )
                },
                onSettingsOpened = { permission ->
                    appendSystemLog(
                        badgeLabel = "CB_PERM_SETTINGS",
                        tone = EventLogTone.INFO,
                        detailMessage = "onSettingsOpened(permission=${permission.id})",
                    )
                },
                onPermissionResult = { result ->
                    appendSystemLog(
                        badgeLabel = "CB_PERM_RESULT",
                        tone = if (result.isGranted) EventLogTone.OPENED else EventLogTone.DAILY_CAP,
                        detailMessage = "onPermissionResult(${result.permission.id} -> ${result.status})",
                    )
                },
            )
            listener = PandaPermissionListener { permissionEvent ->
                onSdkPermissionEvent(applicationContext, permissionEvent)
            }
        }
    }

    fun selectAppLanguage(language: SampleAppLanguage) {
        mutableUiState.update { currentState -> currentState.copy(selectedAppLanguage = language) }
        PandaKitAnalytics.trackClick(
            elementName = "select_language",
            screenName = PLAYGROUND_SCREEN_NAME,
            extraParams = mapOf("language_tag" to language.tag),
        )
        updateStatusBanner(
            "App language switched to ${language.label} (${language.tag}). Tap Update or Rate actions to preview localized UI!",
        )
        appendSystemLog(
            badgeLabel = "APP_LOCALE",
            tone = EventLogTone.INFO,
            detailMessage = "localeProvider -> ${language.label} (tag=\"${language.tag}\")",
        )
    }

    fun selectLockscreenUiMode(mode: LockscreenUiMode) {
        when (mode) {
            LockscreenUiMode.DEFAULT_XML -> {
                PandaReminderCompose.clearFullscreenContent()
                updateStatusBanner("Lockscreen UI switched to Default XML.")
            }
            LockscreenUiMode.CUSTOM_COMPOSE -> {
                PandaReminderCompose.setFullscreenContent { model, actions ->
                    CustomComposeLockscreenReminder(model = model, actions = actions)
                }
                updateStatusBanner("Lockscreen UI switched to Custom Compose Override.")
            }
        }
        mutableUiState.update { currentState -> currentState.copy(lockscreenUiMode = mode) }
        PandaKitAnalytics.trackClick(
            elementName = "select_lockscreen_ui",
            screenName = PLAYGROUND_SCREEN_NAME,
            extraParams = mapOf("mode" to mode.name.lowercase(Locale.ROOT)),
        )
        appendSystemLog(
            badgeLabel = "LOCKSCREEN_UI",
            tone = EventLogTone.INFO,
            detailMessage = "Configured FullscreenReminderActivity mode -> $mode",
        )
    }

    fun consumeInitialPermissionPromptSlot(): Boolean {
        if (permissionPromptPhase == PermissionPromptPhase.PROMPTED) return false
        permissionPromptPhase = PermissionPromptPhase.PROMPTED
        return true
    }

    fun refreshAllStatuses(context: Context) {
        refreshCapabilities(context)
        refreshPermissionStatuses(context)
        refreshRateStatus(context)
        refreshFeedbackDeviceSummary(context)
        refreshUpdateStatus(context)
    }

    private fun refreshFeedbackDeviceSummary(context: Context) {
        val currentSummary = mutableUiState.value.feedbackSnapshot.lastDeviceSummary
        if (currentSummary.isNotBlank()) return
        val metadataSummary = PandaFeedback.collectDeviceMetadata(context.applicationContext).summaryLine
        mutableUiState.update { currentState ->
            currentState.copy(
                feedbackSnapshot = currentState.feedbackSnapshot.copy(lastDeviceSummary = metadataSummary),
            )
        }
    }

    fun refreshPermissionStatuses(context: Context) {
        val applicationContext = context.applicationContext
        mutableUiState.update { currentState ->
            currentState.copy(
                permissionSnapshot = currentState.permissionSnapshot.copy(
                    allFilesStatus = PandaPermission.checkStatus(applicationContext, PandaPermissionType.AllFilesAccess),
                    usageStatsStatus = PandaPermission.checkStatus(applicationContext, PandaPermissionType.UsageStats),
                    overlayStatus = PandaPermission.checkStatus(applicationContext, PandaPermissionType.SystemOverlay),
                    mediaVisualStatus = PandaPermission.checkStatus(applicationContext, PandaPermissionType.MediaVisual),
                    notificationsStatus = PandaPermission.checkStatus(applicationContext, PandaPermissionType.Notifications),
                ),
            )
        }
    }

    fun updatePermissionOutcome(message: String) {
        mutableUiState.update { currentState ->
            currentState.copy(
                permissionSnapshot = currentState.permissionSnapshot.copy(lastOutcomeText = message),
            )
        }
    }

    fun refreshCapabilities(context: Context) {
        val applicationContext = context.applicationContext
        val snapshot = CapabilitySnapshotUiModel(
            notificationsStatus = toCapabilityStatus(PandaReminder.canPostNotifications(applicationContext)),
            exactAlarmStatus = toCapabilityStatus(PandaReminder.canScheduleExactAlarms(applicationContext)),
            fullScreenIntentStatus = toCapabilityStatus(PandaReminder.canUseFullScreenIntent(applicationContext)),
        )
        mutableUiState.update { currentState -> currentState.copy(capabilities = snapshot) }
    }

    fun refreshRateStatus(context: Context) {
        val status = PandaRate.readStatus(context.applicationContext)
        val rateUiModel = status.toRateSnapshotUiModel(
            defaultMinStarsForStore = DEMO_RATE_MIN_STARS_FOR_STORE,
            defaultMaxDismissCount = DEMO_RATE_MAX_DISMISS_COUNT,
        )
        mutableUiState.update { currentState -> currentState.copy(rateSnapshot = rateUiModel) }
    }

    fun refreshUpdateStatus(context: Context) {
        val status = PandaUpdate.readStatus(context.applicationContext)
        val updateUiModel = status.toUpdateSnapshotUiModel(
            defaultAppLaunchInterval = DEMO_UPDATE_APP_LAUNCH_INTERVAL,
        )
        mutableUiState.update { currentState -> currentState.copy(updateSnapshot = updateUiModel) }
    }

    fun recordLaunchPayload(scheduleId: Int, eventName: String) {
        val banner = LaunchPayloadBannerUiModel(
            scheduleId = scheduleId,
            eventName = eventName,
            receivedAtLabel = formatTimestamp(System.currentTimeMillis()),
        )
        mutableUiState.update { currentState ->
            currentState.copy(
                launchBanner = banner,
                statusBannerText = "App opened from Reminder (event=\"$eventName\", id=$scheduleId).",
            )
        }
        appendSystemLog(
            badgeLabel = "LAUNCH_PAYLOAD",
            tone = EventLogTone.OPENED,
            detailMessage = "ReminderLaunchPayload(scheduleId=$scheduleId, event=\"$eventName\")",
        )
    }

    fun dismissLaunchBanner() = mutableUiState.update { currentState -> currentState.copy(launchBanner = null) }

    fun updateStatusBanner(message: String) = mutableUiState.update { currentState -> currentState.copy(statusBannerText = message) }

    fun clearEventLogs() = mutableUiState.update { currentState -> currentState.copy(eventLogs = emptyList()) }

    fun appendSystemLog(badgeLabel: String, tone: EventLogTone, detailMessage: String) {
        val newEntry = EventLogEntryUiModel(
            entryId = entrySequence.getAndIncrement(),
            timestampLabel = formatTimestamp(System.currentTimeMillis()),
            badgeLabel = badgeLabel,
            tone = tone,
            detailMessage = detailMessage,
        )
        mutableUiState.update { currentState ->
            currentState.copy(eventLogs = listOf(newEntry) + currentState.eventLogs.take(MAX_LOG_ENTRIES - 1))
        }
    }

    private fun onSdkRateEvent(applicationContext: Context, rateEvent: RateEvent) {
        refreshRateStatus(applicationContext)
        val formatted = describeRateEvent(rateEvent)
        appendSystemLog(badgeLabel = formatted.badgeLabel, tone = formatted.tone, detailMessage = formatted.detailMessage)
    }

    private fun onSdkFeedbackEvent(applicationContext: Context, feedbackEvent: FeedbackEvent) {
        if (feedbackEvent is FeedbackEvent.Submitted) {
            val submission = feedbackEvent.submission
            val reasonsSummary = submission.selectedReasonLabels
                .ifEmpty { submission.selectedReasonIds }
                .joinToString(separator = ", ")
                .ifBlank { "No reason chips selected" }
            val deviceSummary = submission.deviceMetadata?.summaryLine
                ?: PandaFeedback.collectDeviceMetadata(applicationContext).summaryLine
            mutableUiState.update { currentState ->
                currentState.copy(
                    feedbackSnapshot = FeedbackSnapshotUiModel(
                        lastRatingStars = submission.ratingStars,
                        lastReasonsSummary = reasonsSummary,
                        lastMessage = submission.message,
                        lastDeviceSummary = deviceSummary,
                        totalSubmittedCount = currentState.feedbackSnapshot.totalSubmittedCount + 1,
                    ),
                )
            }
            updateStatusBanner("Feedback submitted (${submission.ratingStars ?: "General"}★, reasons=$reasonsSummary).")
        }
        val formatted = describeFeedbackEvent(feedbackEvent)
        appendSystemLog(badgeLabel = formatted.badgeLabel, tone = formatted.tone, detailMessage = formatted.detailMessage)
    }

    private fun onSdkUpdateEvent(applicationContext: Context, updateEvent: UpdateEvent) {
        refreshUpdateStatus(applicationContext)
        val formatted = describeUpdateEvent(updateEvent)
        appendSystemLog(badgeLabel = formatted.badgeLabel, tone = formatted.tone, detailMessage = formatted.detailMessage)
    }

    private fun onSdkReminderEvent(reminderEvent: ReminderEvent) {
        val formatted = describeReminderEvent(reminderEvent, ::formatTimestamp)
        appendSystemLog(badgeLabel = formatted.badgeLabel, tone = formatted.tone, detailMessage = formatted.detailMessage)
    }

    private fun onSdkPermissionEvent(applicationContext: Context, permissionEvent: PermissionEvent) {
        if (permissionEvent is PermissionEvent.ResultResolved) {
            val outcome = "${permissionEvent.result.permission.id}: ${permissionEvent.result.status}" +
                if (permissionEvent.result.wasAutoReturnedFromSettings) " (auto-returned)" else ""
            updatePermissionOutcome("Last result -> $outcome")
            refreshPermissionStatuses(applicationContext)
        } else if (permissionEvent is PermissionEvent.AutoReturnedFromSettings) {
            refreshPermissionStatuses(applicationContext)
        }
        val formatted = describePermissionEvent(permissionEvent, ::formatTimestamp)
        appendSystemLog(badgeLabel = formatted.badgeLabel, tone = formatted.tone, detailMessage = formatted.detailMessage)
    }

    private fun toCapabilityStatus(isPermitted: Boolean): CapabilityGrantStatus =
        if (isPermitted) CapabilityGrantStatus.GRANTED else CapabilityGrantStatus.NEEDS_ACTION

    private fun formatTimestamp(epochMillis: Long): String =
        if (epochMillis <= 0L) "--:--:--" else SimpleDateFormat(TIME_PATTERN, Locale.US).format(Date(epochMillis))
}
