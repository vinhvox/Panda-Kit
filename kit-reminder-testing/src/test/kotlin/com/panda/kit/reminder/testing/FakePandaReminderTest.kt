package com.panda.kit.reminder.testing

import android.content.ContextWrapper
import android.content.Intent
import androidx.activity.ComponentActivity
import com.panda.kit.core.PandaKitAnalytics
import com.panda.kit.core.PandaKitError
import com.panda.kit.core.PandaKitResult
import com.panda.kit.reminder.PandaReminderCallbacks
import com.panda.kit.reminder.PandaReminderFullscreenRenderer
import com.panda.kit.reminder.PandaReminderListener
import com.panda.kit.reminder.ReminderDismissSource
import com.panda.kit.reminder.ReminderDisplayType
import com.panda.kit.reminder.ReminderEvent
import com.panda.kit.reminder.ReminderLaunchPayload
import com.panda.kit.reminder.ReminderSchedule
import com.panda.kit.reminder.ReminderUiActions
import com.panda.kit.reminder.ReminderUiModel
import com.panda.kit.reminder.pandaReminderConfig
import kotlinx.coroutines.flow.StateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

public class FakePandaReminderTest {
    private lateinit var fakeReminder: FakePandaReminder
    private lateinit var stubContext: ContextWrapper

    @Before
    public fun setUp() {
        fakeReminder = FakePandaReminder()
        stubContext = ContextWrapper(null)
    }

    @Test
    public fun `schedule stores reminder and emits Scheduled event`() {
        val observedEvents = mutableListOf<ReminderEvent>()
        fakeReminder.configure(
            context = stubContext,
            config = pandaReminderConfig {
                channelId = "daily_alerts"
                listener = PandaReminderListener { reminderEvent ->
                    observedEvents.add(reminderEvent)
                }
            },
        )

        val morningSchedule = ReminderSchedule.Daily(
            id = 101,
            title = "Morning Check-in",
            content = "Start your streak today",
            hour = 8,
            minute = 30,
            event = "morning_streak",
        )

        val scheduleResult = fakeReminder.schedule(
            context = stubContext,
            schedule = morningSchedule,
        )

        assertTrue(scheduleResult.isSuccess)
        assertEquals(1, fakeReminder.scheduledReminders.size)
        assertEquals(morningSchedule, fakeReminder.scheduledReminders[101])
        assertEquals("daily_alerts", fakeReminder.configuredConfig?.channelId)
        assertEquals(1, observedEvents.size)
        assertTrue(observedEvents.firstOrNull() is ReminderEvent.Scheduled)
    }

    @Test
    public fun `scheduleBatch and cancel manage active schedules accurately`() {
        val firstSchedule = ReminderSchedule.Daily(
            id = 1,
            title = "First",
            content = "First body",
            hour = 9,
            minute = 0,
        )
        val secondSchedule = ReminderSchedule.Weekly(
            id = 2,
            title = "Second",
            content = "Second body",
            dayOfWeek = 2,
            hour = 19,
            minute = 15,
            displayType = ReminderDisplayType.NOTIFICATION_ONLY,
        )

        val batchResult = fakeReminder.scheduleBatch(
            context = stubContext,
            schedules = listOf(firstSchedule, secondSchedule),
        )

        assertEquals(PandaKitResult.Success(2), batchResult)
        assertEquals(2, fakeReminder.scheduledReminders.size)

        val cancelSingleResult = fakeReminder.cancel(context = stubContext, scheduleId = 1)
        assertTrue(cancelSingleResult.isSuccess)
        assertNull(fakeReminder.scheduledReminders[1])
        assertEquals(secondSchedule, fakeReminder.scheduledReminders[2])

        val cancelAllResult = fakeReminder.cancelAll(context = stubContext)
        assertTrue(cancelAllResult.isSuccess)
        assertTrue(fakeReminder.scheduledReminders.isEmpty())
    }

    @Test
    public fun `applyRemoteConfig records valid JSON and rejects malformed JSON`() {
        val validJson = """
            {
              "enabled": true,
              "max_display_per_day": 3,
              "contents": [
                {"id": 10, "title": "Hydrate"},
                {"id": 20, "title": "Stretch"}
              ]
            }
        """.trimIndent()

        val validResult = fakeReminder.applyRemoteConfig(
            context = stubContext,
            remoteConfigJson = validJson,
        )

        assertEquals(PandaKitResult.Success(2), validResult)
        assertEquals(listOf(validJson), fakeReminder.appliedRemoteConfigs)

        val invalidResult = fakeReminder.applyRemoteConfig(
            context = stubContext,
            remoteConfigJson = "   not-json   ",
        )

        assertTrue(invalidResult.isFailure)
        assertEquals(PandaKitError.Code.INVALID_JSON, invalidResult.errorOrNull()?.code)
        assertEquals(1, fakeReminder.appliedRemoteConfigs.size)

        val v1ArrayResult = fakeReminder.applyRemoteConfig(
            context = stubContext,
            remoteConfigJson = """[{"id": 1, "type": "day"}]""",
        )

        assertTrue(v1ArrayResult.isFailure)
        assertEquals(PandaKitError.Code.INVALID_JSON, v1ArrayResult.errorOrNull()?.code)
        assertEquals(1, fakeReminder.appliedRemoteConfigs.size)
    }

    @Test
    public fun `forcedError injects failures across mutating operations`() {
        val injectedError = PandaKitError(
            code = PandaKitError.Code.SCHEDULE_ERROR,
            message = "AlarmManager quota exceeded",
        )
        fakeReminder.forcedError = injectedError

        val sampleSchedule = ReminderSchedule.Monthly(
            id = 77,
            title = "Monthly Summary",
            content = "Review your monthly stats",
            dayOfMonth = 1,
            hour = 10,
            minute = 0,
        )

        val scheduleResult = fakeReminder.schedule(stubContext, sampleSchedule)
        val batchResult = fakeReminder.scheduleBatch(stubContext, listOf(sampleSchedule))
        val cancelResult = fakeReminder.cancel(stubContext, 77)
        val cancelAllResult = fakeReminder.cancelAll(stubContext)
        val remoteResult = fakeReminder.applyRemoteConfig(stubContext, "{}")
        val restoreResult = fakeReminder.restoreSchedules(stubContext)

        assertEquals(injectedError, scheduleResult.errorOrNull())
        assertEquals(injectedError, batchResult.errorOrNull())
        assertEquals(injectedError, cancelResult.errorOrNull())
        assertEquals(injectedError, cancelAllResult.errorOrNull())
        assertEquals(injectedError, remoteResult.errorOrNull())
        assertEquals(injectedError, restoreResult.errorOrNull())
        assertTrue(fakeReminder.scheduledReminders.isEmpty())
    }

    @Test
    public fun `setEnabled pauses active schedules and restores them when re-enabled`() {
        val intervalSchedule = ReminderSchedule.IntervalDays(
            id = 55,
            title = "Backup Check",
            content = "Keep your files safe",
            intervalDays = 3,
            hour = 20,
            minute = 0,
        )
        fakeReminder.schedule(stubContext, intervalSchedule)
        assertEquals(1, fakeReminder.scheduledReminders.size)

        fakeReminder.setEnabled(context = stubContext, isEnabled = false)
        assertFalse(fakeReminder.isEnabled)
        assertTrue(fakeReminder.scheduledReminders.isEmpty())
        assertEquals(PandaKitResult.Success(0), fakeReminder.restoreSchedules(stubContext))

        fakeReminder.setEnabled(context = stubContext, isEnabled = true)
        assertTrue(fakeReminder.isEnabled)
        assertEquals(1, fakeReminder.scheduledReminders.size)
        assertEquals(intervalSchedule, fakeReminder.scheduledReminders[55])
    }

    @Test
    public fun `setFullscreenRenderer and PandaReminderCallbacks record interactions and clear on reset`() {
        val customRenderer = object : PandaReminderFullscreenRenderer {
            override fun render(
                activity: ComponentActivity,
                initialModel: ReminderUiModel,
                modelFlow: StateFlow<ReminderUiModel>,
                actions: ReminderUiActions,
            ) = Unit
        }
        val callbackTrace = mutableListOf<String>()

        fakeReminder.setFullscreenRenderer(customRenderer)
        assertSame(customRenderer, fakeReminder.fullscreenRenderer)

        fakeReminder.configure(
            context = stubContext,
            config = pandaReminderConfig {
                callbacks = PandaReminderCallbacks(
                    onFullscreenShown = { model ->
                        callbackTrace.add("shown:${model.scheduleId}:${model.event}")
                    },
                    onCtaClicked = { model ->
                        callbackTrace.add("cta:${model.scheduleId}:${model.event}")
                        true
                    },
                    onDismissClicked = { model, source ->
                        callbackTrace.add("dismiss:${model.scheduleId}:${source.name}")
                    },
                    onNotificationPosted = { scheduleId, event, displayType ->
                        callbackTrace.add("posted:$scheduleId:$event:${displayType.name}")
                    },
                )
            },
        )

        val sampleModel = ReminderUiModel(
            scheduleId = 205,
            title = "Clean Cache",
            content = "Reclaim 1.2 GB storage now.",
            buttonText = "Clean Now",
            formattedDate = "Monday, Nov 25",
            hostAppName = "Panda Cleaner",
            event = "lockscreen_clean_cache",
        )

        fakeReminder.simulateNotificationPosted(
            scheduleId = 205,
            event = "lockscreen_clean_cache",
            displayType = ReminderDisplayType.FULL_SCREEN,
        )
        fakeReminder.simulateFullscreenShown(sampleModel)
        val isCtaConsumed = fakeReminder.simulateCtaClick(sampleModel)
        fakeReminder.simulateDismissClick(sampleModel, source = ReminderDismissSource.BACK_PRESS)

        assertTrue(isCtaConsumed)
        assertEquals(
            listOf(
                "posted:205:lockscreen_clean_cache:FULL_SCREEN",
                "shown:205:lockscreen_clean_cache",
                "cta:205:lockscreen_clean_cache",
                "dismiss:205:BACK_PRESS",
            ),
            callbackTrace,
        )
        assertEquals(4, fakeReminder.emittedEvents.size)

        fakeReminder.setFullscreenRenderer(null)
        assertNull(fakeReminder.fullscreenRenderer)

        fakeReminder.setFullscreenRenderer(customRenderer)
        fakeReminder.reset()
        assertNull(fakeReminder.fullscreenRenderer)
        assertNull(fakeReminder.configuredConfig)
    }

    @Test
    public fun `permission flags launch payloads and reset behave deterministically`() {
        fakeReminder.areNotificationsPermitted = false
        fakeReminder.areExactAlarmsPermitted = false
        fakeReminder.isFullScreenIntentPermitted = false
        fakeReminder.defaultLaunchPayload = ReminderLaunchPayload(
            isFromReminder = true,
            event = "promo_open",
            scheduleId = 301,
        )

        assertFalse(fakeReminder.canPostNotifications(stubContext))
        assertFalse(fakeReminder.canScheduleExactAlarms(stubContext))
        assertFalse(fakeReminder.canUseFullScreenIntent(stubContext))
        assertEquals(
            ReminderLaunchPayload(isFromReminder = true, event = "promo_open", scheduleId = 301),
            fakeReminder.readLaunchPayload(Intent()),
        )

        fakeReminder.reset()

        assertTrue(fakeReminder.isEnabled)
        assertTrue(fakeReminder.canPostNotifications(stubContext))
        assertTrue(fakeReminder.canScheduleExactAlarms(stubContext))
        assertTrue(fakeReminder.canUseFullScreenIntent(stubContext))
        assertNull(fakeReminder.configuredConfig)
        assertNull(fakeReminder.fullscreenRenderer)
        assertNull(fakeReminder.forcedError)
        assertNull(fakeReminder.readLaunchPayload(null))
    }

    @Test
    public fun `FakePandaReminder emits analytics parity events and respects analytics config`() {
        val trackedEvents = mutableListOf<Pair<String, Map<String, Any>>>()
        PandaKitAnalytics.clearTrackers()
        PandaKitAnalytics.setTracker { eventName, params ->
            trackedEvents.add(eventName to params)
        }
        try {
            fakeReminder.configure(
                context = stubContext,
                config = pandaReminderConfig {
                    isAnalyticsEnabled = true
                    analyticsEventPrefix = "fake_rem"
                },
            )

            val schedule = ReminderSchedule.Daily(
                id = 404,
                title = "Evening Stretch",
                content = "Stretch for 5 minutes",
                hour = 21,
                minute = 0,
                event = "evening_stretch",
            )
            fakeReminder.schedule(stubContext, schedule)
            fakeReminder.applyRemoteConfig(
                context = stubContext,
                remoteConfigJson = """
                    {
                      "enabled": true,
                      "max_display_per_day": 4,
                      "repeat_interval_minutes": 45,
                      "contents": [{"id": 1, "title": "A"}, {"id": 2, "title": "B"}]
                    }
                """.trimIndent(),
            )
            fakeReminder.cancel(stubContext, 404)
            fakeReminder.cancelAll(stubContext)

            fakeReminder.defaultLaunchPayload = ReminderLaunchPayload(
                isFromReminder = true,
                event = "evening_stretch",
                scheduleId = 404,
            )
            fakeReminder.consumeLaunchPayload(Intent())

            val uiModel = ReminderUiModel(
                scheduleId = 404,
                title = "Evening Stretch",
                content = "Stretch for 5 minutes",
                buttonText = "Open",
                formattedDate = "Monday",
                hostAppName = "Panda",
                event = "evening_stretch",
            )
            fakeReminder.simulateNotificationPosted(404, "evening_stretch", ReminderDisplayType.NOTIFICATION_ONLY)
            fakeReminder.simulateFullscreenShown(uiModel)
            fakeReminder.simulateCtaClick(uiModel)
            fakeReminder.simulateDismissClick(uiModel, ReminderDismissSource.CLOSE_BUTTON)

            fakeReminder.forcedError = PandaKitError(
                code = PandaKitError.Code.SCHEDULE_ERROR,
                message = "Injected failure",
            )
            fakeReminder.schedule(stubContext, schedule)

            assertEquals(
                listOf(
                    "fake_rem_scheduled",
                    "fake_rem_remote_config_applied",
                    "fake_rem_cancelled",
                    "fake_rem_cancelled",
                    "fake_rem_notification_open",
                    "fake_rem_displayed",
                    "fake_rem_fullscreen_shown",
                    "fake_rem_cta_click",
                    "fake_rem_dismiss_click",
                    "fake_rem_error",
                ),
                trackedEvents.map { it.first },
            )
            assertEquals(404, trackedEvents[2].second["schedule_id"])
            assertEquals("all", trackedEvents[3].second["scope"])
            assertEquals(true, trackedEvents[1].second["is_enabled"])
            assertEquals(4, trackedEvents[1].second["max_per_day"])
            assertEquals(45, trackedEvents[1].second["interval_min"])
            assertEquals(2, trackedEvents[1].second["content_count"])
            assertEquals("default_xml", trackedEvents[8].second["ui_mode"])
            assertEquals("SCHEDULE_ERROR", trackedEvents[9].second["error_code"])

            val countBeforeDisable = trackedEvents.size
            fakeReminder.forcedError = null
            fakeReminder.configure(
                context = stubContext,
                config = pandaReminderConfig {
                    isAnalyticsEnabled = false
                    analyticsEventPrefix = "fake_rem"
                },
            )
            fakeReminder.schedule(stubContext, schedule)
            assertEquals(countBeforeDisable, trackedEvents.size)
        } finally {
            PandaKitAnalytics.clearTrackers()
        }
    }
}
