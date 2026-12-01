package com.panda.kit.sample

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import com.panda.kit.core.PandaKit
import com.panda.kit.core.PandaKitAnalytics
import com.panda.kit.core.PandaKitError
import com.panda.kit.core.PandaKitResult
import com.panda.kit.core.fold
import com.panda.kit.feedback.BuiltInFeedbackReason
import com.panda.kit.feedback.FeedbackEvent
import com.panda.kit.feedback.FeedbackSubmission
import com.panda.kit.feedback.FeedbackTransport
import com.panda.kit.feedback.testing.FakePandaFeedback
import com.panda.kit.permission.DisclosurePolicy
import com.panda.kit.permission.MultiPermissionResult
import com.panda.kit.permission.PandaPermissionType
import com.panda.kit.permission.PermissionEvent
import com.panda.kit.permission.PermissionStatus
import com.panda.kit.permission.compose.PandaPermissionCompose
import com.panda.kit.permission.testing.FakePandaPermission
import com.panda.kit.rate.PandaRateCallbacks
import com.panda.kit.rate.PandaRateController
import com.panda.kit.rate.RateDialogContent
import com.panda.kit.rate.RateDismissSource
import com.panda.kit.rate.RateEvent
import com.panda.kit.rate.RateSkipReason
import com.panda.kit.rate.compose.PandaRateCompose
import com.panda.kit.rate.pandaRateConfig
import com.panda.kit.rate.testing.FakePandaRate
import com.panda.kit.reminder.PandaReminderController
import com.panda.kit.reminder.ReminderDisplayType
import com.panda.kit.reminder.ReminderEvent
import com.panda.kit.reminder.ReminderLaunchPayload
import com.panda.kit.reminder.ReminderSchedule
import com.panda.kit.reminder.compose.PandaReminderCompose
import com.panda.kit.reminder.pandaReminderConfig
import com.panda.kit.reminder.testing.FakePandaReminder
import com.panda.kit.update.compose.PandaUpdateCompose
import com.panda.kit.update.testing.FakePandaUpdate
import java.util.Locale
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class SampleFakeIntegrationTest {
    private var currentTestMillis: Long = INITIAL_TEST_EPOCH_MILLIS
    private var selectedLanguage: SampleAppLanguage = SampleAppLanguage.VI
    private lateinit var fakeReminder: FakePandaReminder
    private lateinit var fakeRate: FakePandaRate
    private lateinit var fakeFeedback: FakePandaFeedback
    private lateinit var fakeUpdate: FakePandaUpdate
    private lateinit var fakePermission: FakePandaPermission
    private lateinit var hostContext: ContextWrapper
    private lateinit var hostActivity: Activity
    private lateinit var coordinator: HostAppReminderCoordinator
    private lateinit var rateCoordinator: HostAppRateCoordinator

    @Before
    fun setUp() {
        PandaKit.reset()
        currentTestMillis = INITIAL_TEST_EPOCH_MILLIS
        selectedLanguage = SampleAppLanguage.VI
        fakeReminder = FakePandaReminder()
        fakeRate = FakePandaRate(nowMillisProvider = { currentTestMillis })
        fakeFeedback = FakePandaFeedback(nowMillisProvider = { currentTestMillis })
        fakeUpdate = FakePandaUpdate()
        fakePermission = FakePandaPermission()
        hostContext = ContextWrapper(null)
        hostActivity = Activity()
        coordinator = HostAppReminderCoordinator(
            context = hostContext,
            reminderController = fakeReminder,
        )
        rateCoordinator = HostAppRateCoordinator(
            context = hostContext,
            rateController = fakeRate,
        )
    }

    @After
    fun tearDown() {
        PandaKit.reset()
    }

    @Test
    fun `configureSdk registers target activity channel and event listener`() {
        val capturedEvents = mutableListOf<ReminderEvent>()

        coordinator.configureSdk(onReminderEvent = { reminderEvent ->
            capturedEvents.add(reminderEvent)
        })
        val scheduleOutcome = coordinator.scheduleRetentionReminder()

        assertTrue(scheduleOutcome.isSuccess)
        assertEquals(MainActivity::class.java, fakeReminder.lastTargetActivityClass)
        assertEquals(DEMO_CHANNEL_NAME, fakeReminder.configuredConfig?.channelName)
        assertEquals(1, capturedEvents.size)
        assertTrue(capturedEvents.firstOrNull() is ReminderEvent.Scheduled)
    }

    @Test
    fun `scheduleRetentionReminder downgrades to notification only when fullscreen intent is revoked`() {
        fakeReminder.isFullScreenIntentPermitted = false

        val scheduleResult = coordinator.scheduleRetentionReminder()

        assertTrue(scheduleResult.isSuccess)
        val scheduledEntry = fakeReminder.scheduledReminders[RETENTION_SCHEDULE_ID]
        assertNotNull(scheduledEntry)
        assertEquals(ReminderDisplayType.NOTIFICATION_ONLY, scheduledEntry?.displayType)
    }

    @Test
    fun `syncRemoteConfig records JSON payload and surfaces failure cleanly when SDK returns error`() {
        val sampleRemoteJson = """
            {
              "enabled": true,
              "max_display_per_day": 3,
              "repeat_interval_minutes": 120,
              "target_hours": [9, 20],
              "contents": [
                {"id": 1, "title": "Check in", "content": "Tap to open"}
              ]
            }
        """.trimIndent()

        val successSyncMessage = coordinator.syncRemoteConfig(remoteConfigJson = sampleRemoteJson)
        assertEquals("Synced 1 remote schedule(s)", successSyncMessage)
        assertEquals(1, fakeReminder.appliedRemoteConfigs.size)

        fakeReminder.forcedError = PandaKitError(
            code = PandaKitError.Code.SCHEDULE_ERROR,
            message = "Simulated AlarmManager failure",
        )
        val failureSyncMessage = coordinator.syncRemoteConfig(remoteConfigJson = sampleRemoteJson)
        assertEquals("Sync failed: SCHEDULE_ERROR", failureSyncMessage)
    }

    @Test
    fun `enableVipQuietMode pauses active reminders and readAttribution extracts launch event`() {
        coordinator.scheduleRetentionReminder()
        assertEquals(1, fakeReminder.scheduledReminders.size)

        coordinator.setVipQuietMode(isVipUser = true)
        assertFalse(fakeReminder.isEnabled)
        assertTrue(fakeReminder.scheduledReminders.isEmpty())

        fakeReminder.defaultLaunchPayload = ReminderLaunchPayload(
            isFromReminder = true,
            event = RETENTION_EVENT_NAME,
            scheduleId = RETENTION_SCHEDULE_ID,
        )
        val attributionRoute = coordinator.resolveLaunchAttribution(incomingIntent = Intent())
        assertEquals("reminder:$RETENTION_EVENT_NAME#$RETENTION_SCHEDULE_ID", attributionRoute)
    }

    @Test
    fun `rateCoordinator routes 5 stars to store pauses app open ad and guards repeat prompts`() {
        var appOpenSkipCount = 0
        val lowFeedbackStars = mutableListOf<Int>()

        rateCoordinator.configureRateSdk(
            localeProvider = { Locale.forLanguageTag(selectedLanguage.tag) },
            onPauseAppOpenAd = { appOpenSkipCount += 1 },
            onLowStarFeedback = { stars -> lowFeedbackStars.add(stars) },
        )

        val firstPromptOutcome = rateCoordinator.promptAfterSuccessfulSession(activity = hostActivity)
        assertEquals(PandaKitResult.Success(true), firstPromptOutcome)

        fakeRate.simulateUserSubmit(5)

        assertTrue(fakeRate.hasRated(hostContext))
        assertEquals(5, fakeRate.readStatus(hostContext).lastSubmittedStars)
        assertEquals(1, appOpenSkipCount)
        assertTrue(lowFeedbackStars.isEmpty())

        val repeatPromptOutcome = rateCoordinator.promptAfterSuccessfulSession(activity = hostActivity)
        assertEquals(PandaKitResult.Success(false), repeatPromptOutcome)
        assertTrue(
            fakeRate.recordedEvents.contains(RateEvent.Skipped(RateSkipReason.ALREADY_RATED)),
        )
    }

    @Test
    fun `rateCoordinator routes low stars to internal feedback without store launch`() {
        var appOpenSkipCount = 0
        val lowFeedbackStars = mutableListOf<Int>()

        rateCoordinator.configureRateSdk(
            localeProvider = { Locale.forLanguageTag(selectedLanguage.tag) },
            onPauseAppOpenAd = { appOpenSkipCount += 1 },
            onLowStarFeedback = { stars -> lowFeedbackStars.add(stars) },
        )

        assertEquals(
            PandaKitResult.Success(true),
            rateCoordinator.promptAfterSuccessfulSession(activity = hostActivity),
        )
        fakeRate.simulateUserSubmit(2)

        assertTrue(fakeRate.hasRated(hostContext))
        assertEquals(0, appOpenSkipCount)
        assertEquals(listOf(2), lowFeedbackStars)
        assertTrue(
            fakeRate.recordedEvents.contains(
                RateEvent.Submitted(selectedStars = 2, isRoutedToStoreReview = false),
            ),
        )
    }

    @Test
    fun `rateCoordinator enforces cooldown maxDismissCount disabled gate direct showDialog and localeProvider`() {
        rateCoordinator.configureRateSdk(
            localeProvider = { Locale.forLanguageTag(selectedLanguage.tag) },
            maxDismissCount = MAX_TEST_DISMISS_COUNT,
            cooldownMillis = TWENTY_FOUR_HOURS_MILLIS,
            onPauseAppOpenAd = {},
            onLowStarFeedback = {},
        )

        // Default content stays completely blank so SDK renders localized Rate.png 5-emoticon UI
        val configuredDefaultContent = fakeRate.configuredConfig?.defaultContent
        assertEquals(0, configuredDefaultContent?.logoResId)
        assertEquals("", configuredDefaultContent?.title)
        assertEquals("", configuredDefaultContent?.description)

        // 1. First prompt shows -> dismiss via Back press -> immediate re-check skips on cooldown
        assertEquals(PandaKitResult.Success(true), rateCoordinator.promptAfterSuccessfulSession(activity = hostActivity))
        fakeRate.simulateUserCancel(dismissSource = RateDismissSource.BACK_PRESS)
        assertEquals(1, fakeRate.readStatus(hostContext).dismissCount)
        assertTrue(
            fakeRate.recordedEvents.contains(
                RateEvent.Cancelled(dismissCount = 1, dismissSource = RateDismissSource.BACK_PRESS),
            ),
        )

        assertEquals(PandaKitResult.Success(false), rateCoordinator.promptAfterSuccessfulSession(activity = hostActivity))
        assertTrue(fakeRate.recordedEvents.contains(RateEvent.Skipped(RateSkipReason.COOLDOWN_ACTIVE)))

        // 2. Advance past cooldown -> second prompt shows -> dismiss via outside touch reaches maxDismissCount
        currentTestMillis += TWENTY_FIVE_HOURS_MILLIS
        assertEquals(PandaKitResult.Success(true), rateCoordinator.promptAfterSuccessfulSession(activity = hostActivity))
        fakeRate.simulateUserCancel(dismissSource = RateDismissSource.TOUCH_OUTSIDE)
        assertEquals(2, fakeRate.readStatus(hostContext).dismissCount)

        currentTestMillis += TWENTY_FIVE_HOURS_MILLIS
        assertEquals(PandaKitResult.Success(false), rateCoordinator.promptAfterSuccessfulSession(activity = hostActivity))
        assertTrue(fakeRate.recordedEvents.contains(RateEvent.Skipped(RateSkipReason.MAX_DISMISS_COUNT_REACHED)))

        // 3. Direct showDialog (e.g., 1-star Rate.png preview or Settings button) always opens cleanly
        assertEquals(
            PandaKitResult.Success(true),
            rateCoordinator.openRateDialogDirectly(
                activity = hostActivity,
                contentOverride = RateDialogContent(initialSelectedStars = RateDialogContent.MIN_STARS),
            ),
        )
        assertEquals(RateDialogContent.MIN_STARS, fakeRate.lastShownContent?.initialSelectedStars)
        fakeRate.simulateUserCancel(dismissSource = RateDismissSource.CANCEL_BUTTON)

        // 4. resetState clears dismissCount & setEnabled(false) gates showIfEligible cleanly
        fakeRate.resetState(hostContext)
        assertEquals(0, fakeRate.readStatus(hostContext).dismissCount)
        fakeRate.setEnabled(hostContext, isEnabled = false)
        assertEquals(PandaKitResult.Success(false), rateCoordinator.promptAfterSuccessfulSession(activity = hostActivity))
        assertTrue(fakeRate.recordedEvents.contains(RateEvent.Skipped(RateSkipReason.DISABLED)))

        // 5. Dynamic App-language switching via localeProvider
        assertEquals("vi", fakeRate.configuredConfig?.localeProvider?.invoke(hostContext)?.language)
        selectedLanguage = SampleAppLanguage.ES
        assertEquals("es", fakeRate.configuredConfig?.localeProvider?.invoke(hostContext)?.language)
        selectedLanguage = SampleAppLanguage.JA
        assertEquals("ja", fakeRate.configuredConfig?.localeProvider?.invoke(hostContext)?.language)
    }

    @Test
    fun `compose UI overrides default compose dialog callbacks and PandaKitAnalytics tracker integrate cleanly`() {
        val trackedAnalytics = mutableListOf<Pair<String, Map<String, Any>>>()
        val starClickHistory = mutableListOf<Pair<Int, Int>>()

        PandaKitAnalytics.setTracker { eventName, params ->
            trackedAnalytics.add(eventName to params)
        }

        PandaRateCompose.useDefaultComposeDialog(controller = fakeRate)
        assertNotNull(fakeRate.dialogRenderer)

        PandaRateCompose.setDialogContent(controller = fakeRate) { state, actions ->
            CustomComposeRateSheet(state = state, actions = actions)
        }
        assertNotNull(fakeRate.dialogRenderer)

        PandaReminderCompose.setFullscreenContent(controller = fakeReminder) { model, actions ->
            CustomComposeLockscreenReminder(model = model, actions = actions)
        }
        assertNotNull(fakeReminder.fullscreenRenderer)

        PandaUpdateCompose.setDialogContent(controller = fakeUpdate) { state, actions ->
            CustomComposeUpdateSheet(state = state, actions = actions)
        }
        assertNotNull(fakeUpdate.dialogRenderer)

        fakeRate.configure(
            context = hostContext,
            config = pandaRateConfig {
                callbacks = PandaRateCallbacks(
                    onStarClicked = { selectedStars, previousStars ->
                        starClickHistory.add(previousStars to selectedStars)
                    },
                )
            },
        )

        fakeRate.showDialog(activity = hostActivity)
        fakeRate.simulateUserStarChange(4)

        assertEquals(listOf(5 to 4), starClickHistory)
        val starClickEvent = trackedAnalytics.firstOrNull { (name, _) -> name == "panda_rate_star_click" }
        assertEquals("panda_rate_star_click", starClickEvent?.first)
        assertEquals(4, starClickEvent?.second?.get("selected_stars"))
        assertTrue(trackedAnalytics.any { (name, _) -> name == "panda_rate_dialog_shown" })

        PandaRateCompose.clearDialogContent(controller = fakeRate)
        PandaReminderCompose.clearFullscreenContent(controller = fakeReminder)
        PandaUpdateCompose.clearDialogContent(controller = fakeUpdate)
        assertNull(fakeRate.dialogRenderer)
        assertNull(fakeReminder.fullscreenRenderer)
        assertNull(fakeUpdate.dialogRenderer)
    }

    @Test
    fun `quick setup DSL syncRemoteConfig and consumeLaunchPayload streamline host integration`() {
        val trackedEvents = mutableListOf<String>()
        var externalFlowCount = 0

        try {
            PandaKit.setup {
                isDebugLogging = true
                brandColor = 0xFF10B981.toInt()
                languageTag { selectedLanguage.tag }
                onBeforeExternalFlow = { externalFlowCount += 1 }
                onAnalyticsEvent { eventName, _ -> trackedEvents.add(eventName) }
            }

            assertEquals("vi", PandaKit.resolveLocale(hostContext)?.language)
            assertEquals(0xFF10B981.toInt(), PandaKit.sharedConfig.brandColor)
            PandaKit.invokeBeforeExternalFlowSafely(moduleHook = null)
            assertEquals(1, externalFlowCount)

            fakeRate.configure(hostContext) {
                minStarsForStoreReview = MIN_STORE_REVIEW_STARS
            }
            assertEquals(MIN_STORE_REVIEW_STARS, fakeRate.configuredConfig?.minStarsForStoreReview)

            val updateSyncResult = fakeUpdate.syncRemoteConfig(hostContext) { "" }
            assertEquals(PandaKitResult.Success(null), updateSyncResult)

            val reminderSyncResult = fakeReminder.syncRemoteConfig(hostContext) { "" }
            assertEquals(PandaKitResult.Success(0), reminderSyncResult)

            PandaKitAnalytics.track(eventName = "quick_setup_verified")
            assertEquals(listOf("quick_setup_verified"), trackedEvents)

            fakeReminder.defaultLaunchPayload = ReminderLaunchPayload(
                isFromReminder = true,
                event = RETENTION_EVENT_NAME,
                scheduleId = RETENTION_SCHEDULE_ID,
            )
            val consumedPayload = fakeReminder.consumeLaunchPayload(Intent())
            assertEquals(RETENTION_EVENT_NAME, consumedPayload?.event)
            assertEquals(RETENTION_SCHEDULE_ID, consumedPayload?.scheduleId)
        } finally {
            PandaKit.reset()
        }
    }

    @Test
    fun `permissionFlow verifies FakePandaPermission Compose renderer override and requestMultiple`() {
        fakePermission.configure(hostContext) {
            defaultDisclosurePolicy = DisclosurePolicy.AUTO
            isAutoReturnFromSettingsEnabled = true
        }

        PandaPermissionCompose.setDialogContent(controller = fakePermission) { state, actions ->
            CustomComposePermissionSheet(state = state, actions = actions)
        }
        assertNotNull(fakePermission.activeDialogRenderer)

        PandaPermissionCompose.clearDialogContent(controller = fakePermission)
        assertNull(fakePermission.activeDialogRenderer)

        fakePermission.setNextRequestOutcome(
            permission = PandaPermissionType.Notifications,
            status = PermissionStatus.GRANTED,
        )
        fakePermission.setNextRequestOutcome(
            permission = PandaPermissionType.AllFilesAccess,
            status = PermissionStatus.GRANTED,
            wasAutoReturnedFromSettings = true,
        )

        var capturedMultiResult: MultiPermissionResult? = null
        fakePermission.requestMultiple(
            activity = hostActivity,
            permissions = listOf(
                PandaPermissionType.Notifications,
                PandaPermissionType.AllFilesAccess,
            ),
        ) { result ->
            capturedMultiResult = result
        }

        assertNotNull(capturedMultiResult)
        assertTrue(capturedMultiResult?.areAllGranted == true)
        assertEquals(
            true,
            capturedMultiResult?.results?.get(PandaPermissionType.AllFilesAccess)?.wasAutoReturnedFromSettings,
        )
        assertTrue(fakePermission.emittedEvents.any { event -> event is PermissionEvent.ResultResolved })
    }

    @Test
    fun `low star submission on FakePandaRate automatically opens FakePandaFeedback toggles reasons and submits`() {
        fakeFeedback.configure(hostContext) {
            bindToPandaRate = true
            customTransport = FeedbackTransport { PandaKitResult.Success(Unit) }
        }
        fakeRate.configure(hostContext) {
            minStarsForStoreReview = MIN_STORE_REVIEW_STARS
        }

        assertEquals(PandaKitResult.Success(true), fakeRate.showDialog(activity = hostActivity))
        fakeRate.simulateUserSubmit(2)

        assertEquals(2, fakeFeedback.lastShownRatingStars)
        assertTrue(fakeFeedback.isDialogShowing())

        fakeFeedback.simulateUserToggleReason(BuiltInFeedbackReason.SLOW_OR_LAG.reasonId)
        fakeFeedback.simulateUserToggleReason(BuiltInFeedbackReason.BUG_OR_CRASH.reasonId)
        fakeFeedback.simulateUserMessage("App lags when scanning large folders.")

        val submitResult = fakeFeedback.simulateUserSubmit()
        assertTrue(submitResult.isSuccess)
        val submission: FeedbackSubmission = (submitResult as PandaKitResult.Success).value
        assertEquals(2, submission.ratingStars)
        assertEquals(
            listOf(
                BuiltInFeedbackReason.SLOW_OR_LAG.reasonId,
                BuiltInFeedbackReason.BUG_OR_CRASH.reasonId,
            ),
            submission.selectedReasonIds,
        )
        assertEquals("App lags when scanning large folders.", submission.message)
        assertNotNull(submission.deviceMetadata)
        assertTrue(fakeFeedback.emittedEvents.any { event -> event is FeedbackEvent.Submitted })
    }

    @Test
    fun `PandaKitAnalytics getRecentEvents records host screen click and SDK events across rate to feedback flow`() {
        PandaKitAnalytics.clearRecentEvents()
        PandaKitAnalytics.isBreadcrumbHistoryEnabled = true

        PandaKitAnalytics.trackScreen(
            screenName = "panda_playground_home",
            screenClass = "MainActivity",
        )
        PandaKitAnalytics.trackClick(
            elementName = "show_rate_dialog",
            screenName = "panda_playground_home",
        )

        fakeFeedback.configure(hostContext) {
            bindToPandaRate = true
            customTransport = FeedbackTransport { PandaKitResult.Success(Unit) }
        }
        fakeRate.configure(hostContext) {
            minStarsForStoreReview = MIN_STORE_REVIEW_STARS
        }

        assertEquals(PandaKitResult.Success(true), fakeRate.showDialog(activity = hostActivity))
        fakeRate.simulateUserSubmit(2)
        fakeFeedback.simulateUserToggleReason(BuiltInFeedbackReason.SLOW_OR_LAG.reasonId)
        fakeFeedback.simulateUserMessage("App lags when scanning large folders.")
        val submitResult = fakeFeedback.simulateUserSubmit()
        assertTrue(submitResult.isSuccess)

        val recentEvents = PandaKitAnalytics.getRecentEvents()
        val eventNames = recentEvents.map { it.eventName }

        assertTrue(eventNames.contains("screen_view"))
        assertTrue(eventNames.contains("ui_click"))
        assertTrue(eventNames.contains("panda_feedback_shown"))
        assertTrue(eventNames.contains("panda_feedback_reason_toggled"))
        assertTrue(eventNames.contains("panda_feedback_submitted"))
        assertTrue(eventNames.contains("panda_feedback_dispatched"))

        val screenEvent = recentEvents.firstOrNull { it.eventName == "screen_view" }
        assertEquals("panda_playground_home", screenEvent?.params?.get("screen_name"))
        assertEquals("MainActivity", screenEvent?.params?.get("screen_class"))

        val clickEvent = recentEvents.firstOrNull { it.eventName == "ui_click" }
        assertEquals("show_rate_dialog", clickEvent?.params?.get("element_name"))
        assertEquals("panda_playground_home", clickEvent?.params?.get("screen_name"))

        val feedbackSubmittedEvent = recentEvents.firstOrNull { it.eventName == "panda_feedback_submitted" }
        assertEquals(2, feedbackSubmittedEvent?.params?.get("rating_stars"))
        assertEquals(true, feedbackSubmittedEvent?.params?.get("has_message"))
        assertTrue(recentEvents.all { it.timestampMillis > 0L })
    }

    private class HostAppReminderCoordinator(
        private val context: Context,
        private val reminderController: PandaReminderController,
    ) {
        fun configureSdk(onReminderEvent: (ReminderEvent) -> Unit) {
            reminderController.configure(
                context = context,
                config = pandaReminderConfig {
                    targetActivityClass = MainActivity::class.java
                    channelName = DEMO_CHANNEL_NAME
                    listener = { reminderEvent -> onReminderEvent(reminderEvent) }
                },
            )
        }

        fun scheduleRetentionReminder(): PandaKitResult<Unit> {
            val preferredDisplayType = if (reminderController.canUseFullScreenIntent(context)) {
                ReminderDisplayType.FULL_SCREEN
            } else {
                ReminderDisplayType.NOTIFICATION_ONLY
            }
            val schedule = ReminderSchedule.Daily(
                id = RETENTION_SCHEDULE_ID,
                title = "Daily Utility Check",
                content = "Keep your device running smoothly.",
                hour = DEFAULT_REMINDER_HOUR,
                minute = DEFAULT_REMINDER_MINUTE,
                event = RETENTION_EVENT_NAME,
                displayType = preferredDisplayType,
            )
            return reminderController.schedule(
                context = context,
                schedule = schedule,
                targetActivity = MainActivity::class.java,
            )
        }

        fun syncRemoteConfig(remoteConfigJson: String): String {
            return reminderController.applyRemoteConfig(
                context = context,
                remoteConfigJson = remoteConfigJson,
                targetActivity = MainActivity::class.java,
            ).fold(
                onSuccess = { scheduledCount -> "Synced $scheduledCount remote schedule(s)" },
                onFailure = { error -> "Sync failed: ${error.code}" },
            )
        }

        fun setVipQuietMode(isVipUser: Boolean) {
            reminderController.setEnabled(
                context = context,
                isEnabled = !isVipUser,
            )
        }

        fun resolveLaunchAttribution(incomingIntent: Intent?): String? {
            val launchPayload = reminderController.readLaunchPayload(incomingIntent) ?: return null
            if (!launchPayload.isFromReminder) return null
            return "reminder:${launchPayload.event}#${launchPayload.scheduleId}"
        }
    }

    private class HostAppRateCoordinator(
        private val context: Context,
        private val rateController: PandaRateController,
    ) {
        fun configureRateSdk(
            localeProvider: (Context) -> Locale?,
            maxDismissCount: Int = DEFAULT_TEST_MAX_DISMISS_COUNT,
            cooldownMillis: Long = TWENTY_FOUR_HOURS_MILLIS,
            onPauseAppOpenAd: () -> Unit,
            onLowStarFeedback: (Int) -> Unit,
        ) {
            rateController.configure(
                context = context,
                config = pandaRateConfig {
                    this.localeProvider = localeProvider
                    this.maxDismissCount = maxDismissCount
                    this.cooldownMillis = cooldownMillis
                    defaultContent = RateDialogContent()
                    minStarsForStoreReview = MIN_STORE_REVIEW_STARS
                    onBeforeExternalFlow = onPauseAppOpenAd
                    onLowRatingFeedback = onLowStarFeedback
                },
            )
        }

        fun openRateDialogDirectly(
            activity: Activity,
            contentOverride: RateDialogContent? = null,
        ): PandaKitResult<Boolean> = rateController.showDialog(
            activity = activity,
            contentOverride = contentOverride,
        )

        fun promptAfterSuccessfulSession(activity: Activity): PandaKitResult<Boolean> =
            rateController.showIfEligible(activity = activity)
    }

    private companion object {
        private const val DEMO_CHANNEL_NAME: String = "Panda Kit Demo"
        private const val RETENTION_SCHEDULE_ID: Int = 501
        private const val RETENTION_EVENT_NAME: String = "retention_daily_check"
        private const val DEFAULT_REMINDER_HOUR: Int = 20
        private const val DEFAULT_REMINDER_MINUTE: Int = 30
        private const val MIN_STORE_REVIEW_STARS: Int = 4
        private const val DEFAULT_TEST_MAX_DISMISS_COUNT: Int = 3
        private const val MAX_TEST_DISMISS_COUNT: Int = 2
        private const val INITIAL_TEST_EPOCH_MILLIS: Long = 1_700_000_000_000L
        private const val TWENTY_FOUR_HOURS_MILLIS: Long = 24L * 60L * 60L * 1_000L
        private const val TWENTY_FIVE_HOURS_MILLIS: Long = 25L * 60L * 60L * 1_000L
    }
}
