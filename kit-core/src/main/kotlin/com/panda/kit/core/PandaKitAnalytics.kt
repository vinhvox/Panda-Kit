package com.panda.kit.core

import android.os.Bundle
import androidx.annotation.Keep
import java.util.Collections
import java.util.Locale
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.coroutines.cancellation.CancellationException

@Keep
public fun interface PandaKitEventTracker {
    public fun onEvent(
        eventName: String,
        params: Map<String, Any>,
    )
}

@Keep
public data class PandaTrackedEvent(
    public val eventName: String,
    public val params: Map<String, Any>,
    public val timestampMillis: Long,
)

@Keep
public object PandaKitAnalytics {
    private const val LOG_TAG: String = "PandaKitAnalytics"
    private const val TRACKING_LOG_TAG: String = "PandaTracking"
    private const val MAX_EVENT_NAME_LENGTH: Int = 40
    private const val MAX_PARAM_KEY_LENGTH: Int = 40
    private const val MAX_PARAM_STRING_VALUE_LENGTH: Int = 100
    private const val MAX_BUNDLE_PARAM_COUNT: Int = 25
    private const val MAX_RECENT_EVENTS: Int = 50
    private const val EVENT_LETTER_PREFIX: String = "e_"
    private const val PARAM_LETTER_PREFIX: String = "p_"
    private const val RESERVED_APP_PREFIX: String = "app_"
    private val RESERVED_GA4_PREFIXES: List<String> = listOf("firebase_", "google_", "ga_")

    private val trackers: CopyOnWriteArrayList<PandaKitEventTracker> = CopyOnWriteArrayList()
    private val historyLock: Any = Any()
    private val recentEventsBuffer: ArrayDeque<PandaTrackedEvent> = ArrayDeque(MAX_RECENT_EVENTS)

    @Volatile
    public var isBreadcrumbHistoryEnabled: Boolean = true

    public fun setTracker(tracker: PandaKitEventTracker?) {
        trackers.clear()
        if (tracker != null) {
            trackers.add(tracker)
        }
    }

    public fun addTracker(tracker: PandaKitEventTracker) {
        trackers.addIfAbsent(tracker)
    }

    public fun removeTracker(tracker: PandaKitEventTracker) {
        trackers.remove(tracker)
    }

    public fun clearTrackers() {
        trackers.clear()
    }

    public fun getRecentEvents(): List<PandaTrackedEvent> = synchronized(historyLock) {
        recentEventsBuffer.toList()
    }

    public fun clearRecentEvents() {
        synchronized(historyLock) {
            recentEventsBuffer.clear()
        }
    }

    public fun trackScreen(
        screenName: String,
        screenClass: String = "",
        extraParams: Map<String, Any> = emptyMap(),
    ) {
        if (screenName.isBlank()) return
        val mergedParams = LinkedHashMap<String, Any>(extraParams.size + 2)
        if (extraParams.isNotEmpty()) mergedParams.putAll(extraParams)
        mergedParams[PandaTrackingParams.SCREEN_NAME] = screenName.trim()
        if (screenClass.isNotBlank()) {
            mergedParams[PandaTrackingParams.SCREEN_CLASS] = screenClass.trim()
        }
        track(eventName = PandaTrackingEvents.SCREEN_VIEW, params = mergedParams)
    }

    public fun trackClick(
        elementName: String,
        screenName: String = "",
        extraParams: Map<String, Any> = emptyMap(),
    ) {
        if (elementName.isBlank()) return
        val mergedParams = LinkedHashMap<String, Any>(extraParams.size + 2)
        if (extraParams.isNotEmpty()) mergedParams.putAll(extraParams)
        mergedParams[PandaTrackingParams.ELEMENT_NAME] = elementName.trim()
        if (screenName.isNotBlank()) {
            mergedParams[PandaTrackingParams.SCREEN_NAME] = screenName.trim()
        }
        track(eventName = PandaTrackingEvents.UI_CLICK, params = mergedParams)
    }

    public fun trackAction(
        actionName: String,
        params: Map<String, Any> = emptyMap(),
    ) {
        track(eventName = actionName, params = params)
    }

    public fun trackError(
        source: String,
        errorCode: String,
        message: String = "",
    ) {
        val mergedParams = LinkedHashMap<String, Any>(3)
        if (source.isNotBlank()) mergedParams[PandaTrackingParams.SOURCE] = source.trim()
        if (errorCode.isNotBlank()) mergedParams[PandaTrackingParams.ERROR_CODE] = errorCode.trim()
        if (message.isNotBlank()) mergedParams[PandaTrackingParams.ERROR_MESSAGE] = message.trim()
        track(eventName = PandaTrackingEvents.SDK_ERROR, params = mergedParams)
    }

    public fun track(
        eventName: String,
        params: Map<String, Any> = emptyMap(),
    ) {
        if (eventName.isBlank()) return
        val shouldEmitDebugLog = PandaKitLog.isEnabled
        val shouldRecordHistory = isBreadcrumbHistoryEnabled
        if (trackers.isEmpty() && !shouldEmitDebugLog && !shouldRecordHistory) return

        val safeEventName = sanitizeEventName(eventName)
        if (safeEventName.isEmpty()) return

        val immutableParams: Map<String, Any> = if (params.isEmpty()) {
            emptyMap()
        } else {
            val sanitized = LinkedHashMap<String, Any>(params.size.coerceAtMost(MAX_BUNDLE_PARAM_COUNT))
            for ((rawKey, value) in params) {
                if (sanitized.size >= MAX_BUNDLE_PARAM_COUNT) break
                val safeKey = sanitizeParamKey(rawKey)
                if (safeKey.isNotEmpty()) {
                    sanitized[safeKey] = value
                }
            }
            Collections.unmodifiableMap(sanitized)
        }

        if (shouldRecordHistory) {
            val entry = PandaTrackedEvent(
                eventName = safeEventName,
                params = immutableParams,
                timestampMillis = System.currentTimeMillis(),
            )
            synchronized(historyLock) {
                if (recentEventsBuffer.size >= MAX_RECENT_EVENTS) {
                    recentEventsBuffer.removeFirst()
                }
                recentEventsBuffer.addLast(entry)
            }
        }

        if (shouldEmitDebugLog) {
            PandaKitLog.debug(
                tag = TRACKING_LOG_TAG,
                message = "$safeEventName $immutableParams",
            )
        }

        for (tracker in trackers) {
            try {
                tracker.onEvent(eventName = safeEventName, params = immutableParams)
            } catch (throwable: Throwable) {
                if (throwable is CancellationException) throw throwable
                PandaKitLog.warn(
                    tag = LOG_TAG,
                    message = "Analytics tracker threw while handling event=$safeEventName.",
                    throwable = throwable,
                )
            }
        }
    }

    internal fun sanitizeEventName(rawName: String): String {
        val normalized = normalizeIdentifier(rawName)
        if (normalized.isEmpty()) return ""
        val startsWithLetter = normalized[0] in 'a'..'z'
        val letterPrefixed = if (startsWithLetter) normalized else "$EVENT_LETTER_PREFIX$normalized"
        val isReserved = RESERVED_GA4_PREFIXES.any { prefix -> letterPrefixed.startsWith(prefix) }
        val nonReserved = if (isReserved) "$RESERVED_APP_PREFIX$letterPrefixed" else letterPrefixed
        return if (nonReserved.length > MAX_EVENT_NAME_LENGTH) {
            nonReserved.substring(0, MAX_EVENT_NAME_LENGTH)
        } else {
            nonReserved
        }
    }

    internal fun sanitizeParamKey(rawKey: String): String {
        val normalized = normalizeIdentifier(rawKey)
        if (normalized.isEmpty()) return ""
        val startsWithLetter = normalized[0] in 'a'..'z'
        val letterPrefixed = if (startsWithLetter) normalized else "$PARAM_LETTER_PREFIX$normalized"
        return if (letterPrefixed.length > MAX_PARAM_KEY_LENGTH) {
            letterPrefixed.substring(0, MAX_PARAM_KEY_LENGTH)
        } else {
            letterPrefixed
        }
    }

    private fun normalizeIdentifier(raw: String): String {
        val lower = raw.trim().lowercase(Locale.ROOT)
        if (lower.isEmpty()) return ""
        val builder = StringBuilder(lower.length)
        var lastWasUnderscore = false
        for (ch in lower) {
            val isAllowed = ch in 'a'..'z' || ch in '0'..'9'
            if (isAllowed) {
                builder.append(ch)
                lastWasUnderscore = false
            } else if (!lastWasUnderscore && builder.isNotEmpty()) {
                builder.append('_')
                lastWasUnderscore = true
            }
        }
        if (builder.isNotEmpty() && builder[builder.length - 1] == '_') {
            builder.deleteCharAt(builder.length - 1)
        }
        return builder.toString()
    }
}

public fun Map<String, Any>.toAndroidBundle(): Bundle {
    val cappedSize = size.coerceAtMost(25)
    val bundle = Bundle(cappedSize)
    var count = 0
    for ((rawKey, rawValue) in entries) {
        if (count >= 25) break
        val key = PandaKitAnalytics.sanitizeParamKey(rawKey)
        if (key.isEmpty()) continue
        when (rawValue) {
            is String -> bundle.putString(key, truncateParamValue(rawValue))
            is Boolean -> bundle.putString(key, if (rawValue) "true" else "false")
            is Int -> bundle.putLong(key, rawValue.toLong())
            is Long -> bundle.putLong(key, rawValue)
            is Double -> bundle.putDouble(key, rawValue)
            is Float -> bundle.putDouble(key, rawValue.toDouble())
            else -> bundle.putString(key, truncateParamValue(rawValue.toString()))
        }
        count += 1
    }
    return bundle
}

private fun truncateParamValue(rawValue: String): String =
    if (rawValue.length <= 100) rawValue else rawValue.substring(0, 100)
