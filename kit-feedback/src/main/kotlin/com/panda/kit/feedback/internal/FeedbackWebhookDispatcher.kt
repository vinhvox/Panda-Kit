package com.panda.kit.feedback.internal

import android.os.Looper
import com.panda.kit.core.PandaKitError
import com.panda.kit.core.PandaKitLog
import com.panda.kit.core.PandaKitResult
import com.panda.kit.feedback.FeedbackDestination
import com.panda.kit.feedback.FeedbackEvent
import com.panda.kit.feedback.FeedbackSubmission
import com.panda.kit.feedback.PandaFeedbackConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import kotlin.coroutines.cancellation.CancellationException

internal object FeedbackWebhookDispatcher {
    private const val LOG_TAG: String = "PandaFeedbackDispatch"
    private const val CONNECT_TIMEOUT_MS: Int = 10_000
    private const val READ_TIMEOUT_MS: Int = 10_000
    private const val HTTP_OK_MIN: Int = 200
    private const val HTTP_OK_MAX: Int = 299
    private const val DISCORD_EMBED_COLOR_BLUE: Int = 0x3B82F6

    private val dispatchScope: CoroutineScope by lazy {
        CoroutineScope(SupervisorJob() + Dispatchers.IO)
    }

    internal fun dispatchAsync(
        config: PandaFeedbackConfig,
        submission: FeedbackSubmission,
    ) {
        dispatchScope.launch {
            dispatch(config = config, submission = submission)
        }
    }

    internal suspend fun dispatch(
        config: PandaFeedbackConfig,
        submission: FeedbackSubmission,
    ): PandaKitResult<Unit> {
        val destinations = config.destinations
        val customTransport = config.customTransport
        val totalDestinations = destinations.size + if (customTransport != null) 1 else 0
        if (totalDestinations == 0) {
            notifyDispatchFinished(
                config = config,
                submissionId = submission.submissionId,
                destinationCount = 0,
                isSuccess = true,
            )
            return PandaKitResult.Success(Unit)
        }

        var firstError: PandaKitError? = null

        for (destination in destinations) {
            val result = sendToDestination(destination = destination, submission = submission)
            if (result is PandaKitResult.Failure && firstError == null) {
                firstError = result.error
            }
        }

        if (customTransport != null) {
            val transportResult = try {
                customTransport.send(submission)
            } catch (throwable: Throwable) {
                if (throwable is CancellationException) throw throwable
                PandaKitResult.Failure(
                    PandaKitError(
                        code = PandaKitError.Code.UNKNOWN,
                        message = throwable.message ?: "Custom FeedbackTransport threw an exception.",
                        cause = throwable,
                    ),
                )
            }
            if (transportResult is PandaKitResult.Failure && firstError == null) {
                firstError = transportResult.error
            }
        }

        val isSuccess = firstError == null
        notifyDispatchFinished(
            config = config,
            submissionId = submission.submissionId,
            destinationCount = totalDestinations,
            isSuccess = isSuccess,
        )

        return if (firstError == null) {
            PandaKitResult.Success(Unit)
        } else {
            PandaKitResult.Failure(firstError)
        }
    }

    internal fun buildTelegramPayload(
        chatId: String,
        submission: FeedbackSubmission,
    ): String {
        val text = formatPlainTextSummary(submission)
        val payload = buildJsonObject {
            put("chat_id", chatId)
            put("text", text)
        }
        return payload.toString()
    }

    internal fun buildSlackPayload(
        submission: FeedbackSubmission,
    ): String {
        val summary = formatPlainTextSummary(submission)
        val payload = buildJsonObject {
            put("text", summary)
            put(
                "blocks",
                buildJsonArray {
                    add(
                        buildJsonObject {
                            put("type", "section")
                            put(
                                "text",
                                buildJsonObject {
                                    put("type", "mrkdwn")
                                    put("text", summary)
                                },
                            )
                        },
                    )
                },
            )
        }
        return payload.toString()
    }

    internal fun buildDiscordPayload(
        submission: FeedbackSubmission,
    ): String {
        val ratingLabel = submission.ratingStars?.let { "$it/5 ★" } ?: "N/A"
        val reasonsLabel = resolveReasonsDisplay(submission)
        val messageText = submission.message.ifBlank { "(No additional comment)" }

        val embed = buildJsonObject {
            put("title", "New App Feedback")
            put("description", messageText)
            put("color", DISCORD_EMBED_COLOR_BLUE)
            put(
                "fields",
                buildJsonArray {
                    add(discordField(name = "Rating", value = ratingLabel, inline = true))
                    add(discordField(name = "Reasons", value = reasonsLabel, inline = true))
                    submission.deviceMetadata?.let { device ->
                        add(discordField(name = "Device", value = device.summaryLine, inline = false))
                    }
                    if (submission.customMetadata.isNotEmpty()) {
                        val metadataText = submission.customMetadata.entries.joinToString("\n") { (k, v) -> "$k: $v" }
                        add(discordField(name = "Metadata", value = metadataText, inline = false))
                    }
                },
            )
        }

        val payload = buildJsonObject {
            put("content", "Feedback #${submission.submissionId}")
            put(
                "embeds",
                buildJsonArray {
                    add(embed)
                },
            )
        }
        return payload.toString()
    }

    internal fun buildFirestorePayload(
        submission: FeedbackSubmission,
    ): String {
        val fields = buildJsonObject {
            put("submissionId", firestoreString(submission.submissionId))
            put("createdAtMillis", firestoreInteger(submission.createdAtMillis))
            submission.ratingStars?.let { stars ->
                put("ratingStars", firestoreInteger(stars.toLong()))
            }
            put("selectedReasonIds", firestoreStringArray(submission.selectedReasonIds))
            put("selectedReasonLabels", firestoreStringArray(submission.selectedReasonLabels))
            put("message", firestoreString(submission.message))
            submission.deviceMetadata?.let { device ->
                put("deviceSummary", firestoreString(device.summaryLine))
                put("appPackageName", firestoreString(device.appPackageName))
                put("appVersionName", firestoreString(device.appVersionName))
                put("appVersionCode", firestoreInteger(device.appVersionCode))
                put("sdkInt", firestoreInteger(device.sdkInt.toLong()))
                put("localeTag", firestoreString(device.localeTag))
            }
            if (submission.customMetadata.isNotEmpty()) {
                put(
                    "customMetadata",
                    buildJsonObject {
                        put(
                            "mapValue",
                            buildJsonObject {
                                put(
                                    "fields",
                                    buildJsonObject {
                                        for ((key, value) in submission.customMetadata) {
                                            put(key, firestoreString(value))
                                        }
                                    },
                                )
                            },
                        )
                    },
                )
            }
        }

        val payload = buildJsonObject {
            put("fields", fields)
        }
        return payload.toString()
    }

    internal fun buildRestWebhookPayload(
        submission: FeedbackSubmission,
    ): String {
        val payload = buildJsonObject {
            put("submissionId", submission.submissionId)
            put("createdAtMillis", submission.createdAtMillis)
            put(
                "ratingStars",
                submission.ratingStars?.let(::JsonPrimitive) ?: JsonNull,
            )
            put(
                "reasons",
                buildJsonArray {
                    for (index in submission.selectedReasonIds.indices) {
                        val id = submission.selectedReasonIds[index]
                        val label = submission.selectedReasonLabels.getOrNull(index).orEmpty()
                        add(
                            buildJsonObject {
                                put("id", id)
                                put("label", label)
                            },
                        )
                    }
                },
            )
            put("message", submission.message)
            put(
                "device",
                submission.deviceMetadata?.let { device ->
                    buildJsonObject {
                        put("appPackageName", device.appPackageName)
                        put("appVersionName", device.appVersionName)
                        put("appVersionCode", device.appVersionCode)
                        put("deviceManufacturer", device.deviceManufacturer)
                        put("deviceModel", device.deviceModel)
                        put("androidRelease", device.androidRelease)
                        put("sdkInt", device.sdkInt)
                        put("totalRamMb", device.totalRamMb)
                        put("availableRamMb", device.availableRamMb)
                        put("freeStorageMb", device.freeStorageMb)
                        put("localeTag", device.localeTag)
                    }
                } ?: JsonNull,
            )
            put(
                "customMetadata",
                buildJsonObject {
                    for ((key, value) in submission.customMetadata) {
                        put(key, value)
                    }
                },
            )
        }
        return payload.toString()
    }

    private fun sendToDestination(
        destination: FeedbackDestination,
        submission: FeedbackSubmission,
    ): PandaKitResult<Unit> = when (destination) {
        is FeedbackDestination.Telegram -> postJson(
            endpointUrl = "https://api.telegram.org/bot${destination.botToken}/sendMessage",
            jsonBody = buildTelegramPayload(chatId = destination.chatId, submission = submission),
            headers = emptyMap(),
            destinationLabel = "Telegram",
        )
        is FeedbackDestination.Slack -> postJson(
            endpointUrl = destination.webhookUrl,
            jsonBody = buildSlackPayload(submission = submission),
            headers = emptyMap(),
            destinationLabel = "Slack",
        )
        is FeedbackDestination.Discord -> postJson(
            endpointUrl = destination.webhookUrl,
            jsonBody = buildDiscordPayload(submission = submission),
            headers = emptyMap(),
            destinationLabel = "Discord",
        )
        is FeedbackDestination.Firestore -> {
            val baseUrl =
                "https://firestore.googleapis.com/v1/projects/${destination.projectId}/databases/(default)/documents/${destination.collectionName}"
            val endpointUrl = if (destination.apiKey.isNotBlank()) {
                val encodedKey = URLEncoder.encode(destination.apiKey, StandardCharsets.UTF_8.name())
                "$baseUrl?key=$encodedKey"
            } else {
                baseUrl
            }
            postJson(
                endpointUrl = endpointUrl,
                jsonBody = buildFirestorePayload(submission = submission),
                headers = emptyMap(),
                destinationLabel = "Firestore",
            )
        }
        is FeedbackDestination.RestWebhook -> postJson(
            endpointUrl = destination.endpointUrl,
            jsonBody = buildRestWebhookPayload(submission = submission),
            headers = destination.headers,
            destinationLabel = "RestWebhook",
        )
    }

    private fun postJson(
        endpointUrl: String,
        jsonBody: String,
        headers: Map<String, String>,
        destinationLabel: String,
    ): PandaKitResult<Unit> {
        var connection: HttpURLConnection? = null
        return try {
            val url = URL(endpointUrl)
            connection = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                setRequestProperty("Accept", "application/json")
                for ((key, value) in headers) {
                    setRequestProperty(key, value)
                }
            }
            OutputStreamWriter(connection.outputStream, StandardCharsets.UTF_8).use { writer ->
                writer.write(jsonBody)
                writer.flush()
            }
            val responseCode = connection.responseCode
            if (responseCode in HTTP_OK_MIN..HTTP_OK_MAX) {
                PandaKitResult.Success(Unit)
            } else {
                val errorMessage = "Feedback dispatch to $destinationLabel failed with HTTP $responseCode."
                PandaKitLog.warn(tag = LOG_TAG, message = errorMessage)
                PandaKitResult.Failure(
                    PandaKitError(
                        code = PandaKitError.Code.UNKNOWN,
                        message = errorMessage,
                    ),
                )
            }
        } catch (throwable: Throwable) {
            if (throwable is CancellationException) throw throwable
            PandaKitLog.warn(
                tag = LOG_TAG,
                message = "Feedback dispatch to $destinationLabel threw an exception.",
                throwable = throwable,
            )
            PandaKitResult.Failure(
                PandaKitError(
                    code = PandaKitError.Code.UNKNOWN,
                    message = throwable.message ?: "Failed to dispatch feedback to $destinationLabel.",
                    cause = throwable,
                ),
            )
        } finally {
            connection?.disconnect()
        }
    }

    private suspend fun notifyDispatchFinished(
        config: PandaFeedbackConfig,
        submissionId: String,
        destinationCount: Int,
        isSuccess: Boolean,
    ) {
        val emitBlock = {
            FeedbackAnalyticsTracker.trackDispatched(
                config = config,
                submissionId = submissionId,
                destinationCount = destinationCount,
                isSuccess = isSuccess,
            )
            FeedbackAnalyticsTracker.emitListenerEventSafely(
                config = config,
                event = FeedbackEvent.Dispatched(
                    submissionId = submissionId,
                    destinationCount = destinationCount,
                    isSuccess = isSuccess,
                ),
            )
            FeedbackAnalyticsTracker.invokeCallbackSafely(callbackName = "onDispatchFinished") {
                config.callbacks.onDispatchFinished?.invoke(submissionId, isSuccess)
            }
        }

        val hasMainLooper = try {
            Looper.getMainLooper() != null
        } catch (_: Throwable) {
            false
        }
        if (hasMainLooper) {
            try {
                withContext(Dispatchers.Main.immediate) {
                    emitBlock()
                }
            } catch (throwable: Throwable) {
                if (throwable is CancellationException) throw throwable
                emitBlock()
            }
        } else {
            emitBlock()
        }
    }

    private fun formatPlainTextSummary(submission: FeedbackSubmission): String {
        val sb = StringBuilder()
        sb.append("New App Feedback")
        submission.ratingStars?.let { stars ->
            sb.append(" (★ ").append(stars).append("/5)")
        }
        val reasons = resolveReasonsDisplay(submission)
        if (reasons.isNotBlank()) {
            sb.append("\nReasons: ").append(reasons)
        }
        if (submission.message.isNotBlank()) {
            sb.append("\nMessage: ").append(submission.message)
        }
        submission.deviceMetadata?.let { device ->
            sb.append("\nDevice: ").append(device.summaryLine)
        }
        if (submission.customMetadata.isNotEmpty()) {
            sb.append("\nMetadata: ")
            sb.append(submission.customMetadata.entries.joinToString(", ") { (k, v) -> "$k=$v" })
        }
        return sb.toString()
    }

    private fun resolveReasonsDisplay(submission: FeedbackSubmission): String {
        val labels = submission.selectedReasonLabels.filter { it.isNotBlank() }
        return if (labels.isNotEmpty()) {
            labels.joinToString(", ")
        } else {
            submission.selectedReasonIds.joinToString(", ")
        }
    }

    private fun discordField(
        name: String,
        value: String,
        inline: Boolean,
    ): JsonObject = buildJsonObject {
        put("name", name)
        put("value", value)
        put("inline", inline)
    }

    private fun firestoreString(value: String): JsonObject = buildJsonObject {
        put("stringValue", value)
    }

    private fun firestoreInteger(value: Long): JsonObject = buildJsonObject {
        put("integerValue", value.toString())
    }

    private fun firestoreStringArray(values: List<String>): JsonObject = buildJsonObject {
        put(
            "arrayValue",
            buildJsonObject {
                put(
                    "values",
                    buildJsonArray {
                        for (item in values) {
                            add(firestoreString(item))
                        }
                    },
                )
            },
        )
    }
}
