package com.panda.kit.feedback

import android.app.Activity
import android.content.ContextWrapper
import com.panda.kit.core.PandaKit
import com.panda.kit.core.PandaKitAnalytics
import com.panda.kit.core.PandaKitBrandColors
import com.panda.kit.core.PandaKitError
import com.panda.kit.core.PandaKitEventTracker
import com.panda.kit.core.PandaKitResult
import com.panda.kit.feedback.internal.FeedbackAnalyticsTracker
import com.panda.kit.feedback.internal.FeedbackWebhookDispatcher
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.Locale

public class FeedbackKitTest {

    @Before
    public fun setUp() {
        PandaKit.reset()
        PandaFeedback.unbindFromPandaRate()
    }

    @After
    public fun tearDown() {
        PandaKit.reset()
        PandaFeedback.unbindFromPandaRate()
        PandaFeedback.configure(ContextWrapper(null)) { }
    }

    @Test
    public fun `webhook JSON payload builders produce valid structured JSON for all 5 destinations`() {
        val submission = sampleSubmission()

        val telegramJson = Json.parseToJsonElement(
            FeedbackWebhookDispatcher.buildTelegramPayload(chatId = "-100123456", submission = submission),
        ).jsonObject
        assertEquals("-100123456", telegramJson["chat_id"]?.jsonPrimitive?.content)
        val telegramText = telegramJson["text"]?.jsonPrimitive?.content.orEmpty()
        assertTrue(telegramText.contains("2/5"))
        assertTrue(telegramText.contains("Slow or laggy"))
        assertTrue(telegramText.contains("App freezes on export"))
        assertTrue(telegramText.contains("plan=pro"))

        val slackJson = Json.parseToJsonElement(
            FeedbackWebhookDispatcher.buildSlackPayload(submission = submission),
        ).jsonObject
        assertTrue(slackJson["text"]?.jsonPrimitive?.content.orEmpty().contains("App freezes on export"))
        val slackBlocks = slackJson["blocks"]?.jsonArray
        assertNotNull(slackBlocks)
        assertEquals(1, slackBlocks?.size)

        val discordJson = Json.parseToJsonElement(
            FeedbackWebhookDispatcher.buildDiscordPayload(submission = submission),
        ).jsonObject
        assertTrue(discordJson["content"]?.jsonPrimitive?.content.orEmpty().contains("sub-123"))
        val discordEmbeds = discordJson["embeds"]?.jsonArray
        assertNotNull(discordEmbeds)
        assertEquals("App freezes on export", discordEmbeds?.get(0)?.jsonObject?.get("description")?.jsonPrimitive?.content)

        val firestoreJson = Json.parseToJsonElement(
            FeedbackWebhookDispatcher.buildFirestorePayload(submission = submission),
        ).jsonObject
        val fields = firestoreJson["fields"]?.jsonObject
        assertNotNull(fields)
        assertEquals("sub-123", fields?.get("submissionId")?.jsonObject?.get("stringValue")?.jsonPrimitive?.content)
        assertEquals("2", fields?.get("ratingStars")?.jsonObject?.get("integerValue")?.jsonPrimitive?.content)
        val reasonArray = fields?.get("selectedReasonIds")?.jsonObject
            ?.get("arrayValue")?.jsonObject
            ?.get("values")?.jsonArray
        assertEquals(2, reasonArray?.size)

        val restJson = Json.parseToJsonElement(
            FeedbackWebhookDispatcher.buildRestWebhookPayload(submission = submission),
        ).jsonObject
        assertEquals("sub-123", restJson["submissionId"]?.jsonPrimitive?.content)
        assertEquals("2", restJson["ratingStars"]?.jsonPrimitive?.content)
        assertEquals(2, restJson["reasons"]?.jsonArray?.size)
        assertEquals(
            "com.example.app",
            restJson["device"]?.jsonObject?.get("appPackageName")?.jsonPrimitive?.content,
        )
        assertEquals(
            "pro",
            restJson["customMetadata"]?.jsonObject?.get("plan")?.jsonPrimitive?.content,
        )
    }

    @Test
    public fun `PandaFeedbackConfig DSL builds destinations brandColor and languageTag`() {
        val context = ContextWrapper(null)
        val accentColor = 0xFF0EA5E9.toInt()

        val config = pandaFeedbackConfig {
            telegram(botToken = "bot-token", chatId = "chat-id")
            slack(webhookUrl = "https://hooks.slack.com/services/T/B/X")
            discord(webhookUrl = "https://discord.com/api/webhooks/1/2")
            firestore(projectId = "my-proj", collectionName = "feedback_v2", apiKey = "api-key")
            webhook(endpointUrl = "https://api.example.com/feedback", headers = mapOf("X-Api-Key" to "secret"))
            brandColor(accentColor)
            languageTag { "vi-VN" }
        }

        assertEquals(5, config.destinations.size)
        assertEquals(FeedbackDestination.Telegram("bot-token", "chat-id"), config.destinations[0])
        assertEquals(FeedbackDestination.Slack("https://hooks.slack.com/services/T/B/X"), config.destinations[1])
        assertEquals(FeedbackDestination.Discord("https://discord.com/api/webhooks/1/2"), config.destinations[2])
        assertEquals(
            FeedbackDestination.Firestore("my-proj", "feedback_v2", "api-key"),
            config.destinations[3],
        )
        assertEquals(
            FeedbackDestination.RestWebhook("https://api.example.com/feedback", mapOf("X-Api-Key" to "secret")),
            config.destinations[4],
        )
        assertEquals(PandaFeedbackStyle.brand(accentColor), config.style)
        assertEquals(Locale.forLanguageTag("vi-VN"), config.localeProvider?.invoke(context))
    }

    @Test
    public fun `PandaFeedbackStyle brand computes expected alpha and contrast colors`() {
        val accent = 0xFF1D4ED8.toInt()
        val style = PandaFeedbackStyle.brand(accent)

        assertEquals(PandaKitBrandColors.withAlpha(accent, 0x4D), style.dialogBorderColor)
        assertEquals(PandaKitBrandColors.withAlpha(accent, 0x24), style.badgeBackgroundColor)
        assertEquals(accent, style.badgeTextColor)
        assertEquals(PandaKitBrandColors.withAlpha(accent, 0x22), style.chipSelectedBackgroundColor)
        assertEquals(accent, style.chipSelectedBorderColor)
        assertEquals(accent, style.chipSelectedTextColor)
        assertEquals(accent, style.primaryButtonColor)
        assertEquals(PandaKitBrandColors.contrastTextOn(accent), style.primaryButtonTextColor)
    }

    @Test
    public fun `PandaKit invokeLowRatingHandlerSafely bridges to PandaFeedback when bound`() {
        val activity = Activity()
        val context = ContextWrapper(null)

        PandaFeedback.configure(context) {
            bindToPandaRate = true
        }
        assertTrue(PandaKit.invokeLowRatingHandlerSafely(activity = activity, selectedStars = 2))

        PandaFeedback.unbindFromPandaRate()
        assertFalse(PandaKit.invokeLowRatingHandlerSafely(activity = activity, selectedStars = 2))

        PandaFeedback.bindToPandaRate()
        assertTrue(PandaKit.invokeLowRatingHandlerSafely(activity = activity, selectedStars = 1))
    }

    @Test
    public fun `submitFeedback and customTransport dispatch submission cleanly`() = runBlocking {
        val context = ContextWrapper(null)
        val transportedSubmission = CompletableDeferred<FeedbackSubmission>()
        val submittedFromCallback = mutableListOf<FeedbackSubmission>()

        val config = pandaFeedbackConfig {
            bindToPandaRate = false
            customTransport = FeedbackTransport { submission ->
                transportedSubmission.complete(submission)
                PandaKitResult.Success(Unit)
            }
            customMetadataProvider = { mapOf("screen" to "export") }
            callbacks = PandaFeedbackCallbacks(
                onSubmitted = { submission -> submittedFromCallback.add(submission) },
            )
        }
        PandaFeedback.configure(context, config)

        val submitResult = PandaFeedback.submitFeedback(
            context = context,
            ratingStars = 3,
            selectedReasonIds = listOf("slow_or_lag"),
            selectedReasonLabels = listOf("Slow or laggy"),
            message = "  Needs faster export  ",
            includeDeviceInfo = false,
        )

        assertTrue(submitResult.isSuccess)
        val submission = requireNotNull(submitResult.getOrNull())
        assertEquals(3, submission.ratingStars)
        assertEquals(listOf("slow_or_lag"), submission.selectedReasonIds)
        assertEquals("Needs faster export", submission.message)
        assertNull(submission.deviceMetadata)
        assertEquals(mapOf("screen" to "export"), submission.customMetadata)
        assertEquals(1, submittedFromCallback.size)

        val delivered = withTimeout(2_000L) { transportedSubmission.await() }
        assertEquals(submission.submissionId, delivered.submissionId)
    }

    @Test
    public fun `FeedbackAnalyticsTracker emits normalized lifecycle, toggle, skipped, and error events`() {
        val trackedEvents = mutableListOf<Pair<String, Map<String, Any>>>()
        PandaKitAnalytics.setTracker(
            PandaKitEventTracker { eventName, params ->
                trackedEvents += eventName to params
            },
        )
        val config = pandaFeedbackConfig {
            analyticsEventPrefix = "app_fb"
        }

        FeedbackAnalyticsTracker.trackShown(
            config = config,
            ratingStars = 2,
            reasonCount = 5,
            uiMode = FeedbackAnalyticsTracker.UI_MODE_COMPOSE_RENDERER,
        )
        FeedbackAnalyticsTracker.trackDeviceInfoToggled(config = config, includeDeviceInfo = false)
        FeedbackAnalyticsTracker.trackCancelled(
            config = config,
            ratingStars = 2,
            source = FeedbackDismissSource.BACK_PRESS,
            uiMode = FeedbackAnalyticsTracker.UI_MODE_CUSTOM_XML,
        )
        FeedbackAnalyticsTracker.trackSkipped(config = config, reason = "dialog_already_showing")
        FeedbackAnalyticsTracker.trackError(
            config = config,
            error = PandaKitError(code = PandaKitError.Code.INVALID_ARGUMENT, message = "Main thread required"),
        )

        assertEquals(
            listOf(
                "app_fb_shown",
                "app_fb_device_info_toggled",
                "app_fb_cancelled",
                "app_fb_skipped",
                "app_fb_error",
            ),
            trackedEvents.map { it.first },
        )
        assertEquals("compose_renderer", trackedEvents[0].second["ui_mode"])
        assertEquals(false, trackedEvents[1].second["include_device_info"])
        assertEquals("back_press", trackedEvents[2].second["dismiss_source"])
        assertEquals("custom_xml", trackedEvents[2].second["ui_mode"])
        assertEquals("dialog_already_showing", trackedEvents[3].second["reason"])
        assertEquals("invalid_argument", trackedEvents[4].second["error_code"])
        assertEquals("Main thread required", trackedEvents[4].second["message"])
    }

    private fun sampleSubmission(): FeedbackSubmission = FeedbackSubmission(
        submissionId = "sub-123",
        createdAtMillis = 1_700_000_000_000L,
        ratingStars = 2,
        selectedReasonIds = listOf("slow_or_lag", "bug_or_crash"),
        selectedReasonLabels = listOf("Slow or laggy", "Bug or crash"),
        message = "App freezes on export",
        deviceMetadata = FeedbackDeviceMetadata(
            appPackageName = "com.example.app",
            appVersionName = "2.4.1",
            appVersionCode = 241L,
            deviceManufacturer = "Google",
            deviceModel = "Pixel 8",
            androidRelease = "15",
            sdkInt = 35,
            totalRamMb = 8192L,
            availableRamMb = 3200L,
            freeStorageMb = 24500L,
            localeTag = "en-US",
        ),
        customMetadata = mapOf("plan" to "pro"),
    )
}
