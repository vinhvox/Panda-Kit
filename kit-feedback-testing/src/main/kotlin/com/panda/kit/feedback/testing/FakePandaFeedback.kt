package com.panda.kit.feedback.testing

import android.app.Activity
import android.content.Context
import android.os.Build
import com.panda.kit.core.PandaKit
import com.panda.kit.core.PandaKitAnalytics
import com.panda.kit.core.PandaKitError
import com.panda.kit.core.PandaKitLog
import com.panda.kit.core.PandaKitResult
import com.panda.kit.core.PandaLowRatingHandler
import com.panda.kit.feedback.BuiltInFeedbackReason
import com.panda.kit.feedback.FeedbackDeviceMetadata
import com.panda.kit.feedback.FeedbackDialogContent
import com.panda.kit.feedback.FeedbackDismissSource
import com.panda.kit.feedback.FeedbackEvent
import com.panda.kit.feedback.FeedbackSubmission
import com.panda.kit.feedback.PandaFeedbackConfig
import com.panda.kit.feedback.PandaFeedbackController
import com.panda.kit.feedback.PandaFeedbackDialogRenderer
import java.util.Locale
import kotlin.coroutines.cancellation.CancellationException

public class FakePandaFeedback(
    public var nowMillisProvider: () -> Long = { System.currentTimeMillis() },
) : PandaFeedbackController {
    private val lock: Any = Any()

    private val lowRatingHandler: PandaLowRatingHandler = PandaLowRatingHandler { activity, stars ->
        showFromLowRating(
            activity = activity,
            selectedStars = stars,
        )
    }

    private var _configuredConfig: PandaFeedbackConfig? = null
    private var _activeDialogRenderer: PandaFeedbackDialogRenderer? = null
    private var _shownCount: Int = 0
    private var _lastShownRatingStars: Int? = null
    private var _isDialogShowingState: Boolean = false
    private val _selectedReasonIds: MutableList<String> = mutableListOf()
    private var _currentMessage: String = ""
    private var _includeDeviceInfo: Boolean = true
    private val _recordedSubmissions: MutableList<FeedbackSubmission> = mutableListOf()
    private val _emittedEvents: MutableList<FeedbackEvent> = mutableListOf()
    private var _forcedError: PandaKitError? = null
    private var _submissionSequence: Long = 0L
    private var activeSession: ActiveDialogSession? = null

    public val configuredConfig: PandaFeedbackConfig?
        get() = synchronized(lock) { _configuredConfig }

    public val activeDialogRenderer: PandaFeedbackDialogRenderer?
        get() = synchronized(lock) { _activeDialogRenderer }

    public val shownCount: Int
        get() = synchronized(lock) { _shownCount }

    public val lastShownRatingStars: Int?
        get() = synchronized(lock) { _lastShownRatingStars }

    public val isDialogShowingState: Boolean
        get() = synchronized(lock) { _isDialogShowingState }

    public val selectedReasonIds: List<String>
        get() = synchronized(lock) { _selectedReasonIds.toList() }

    public val currentMessage: String
        get() = synchronized(lock) { _currentMessage }

    public val includeDeviceInfo: Boolean
        get() = synchronized(lock) { _includeDeviceInfo }

    public val recordedSubmissions: List<FeedbackSubmission>
        get() = synchronized(lock) { _recordedSubmissions.toList() }

    public val emittedEvents: List<FeedbackEvent>
        get() = synchronized(lock) { _emittedEvents.toList() }

    public var forcedError: PandaKitError?
        get() = synchronized(lock) { _forcedError }
        set(value) {
            synchronized(lock) {
                _forcedError = value
            }
        }

    public override fun configure(
        context: Context,
        config: PandaFeedbackConfig,
    ) {
        synchronized(lock) {
            _configuredConfig = config
            if (!_isDialogShowingState) {
                _includeDeviceInfo = config.includeDeviceInfoByDefault
            }
        }
        if (config.bindToPandaRate) {
            bindToPandaRate()
        } else {
            unbindFromPandaRate()
        }
    }

    public override fun bindToPandaRate() {
        PandaKit.setLowRatingHandler(lowRatingHandler)
    }

    public override fun unbindFromPandaRate() {
        PandaKit.clearLowRatingHandlerIfMatches(lowRatingHandler)
    }

    public override fun setDialogRenderer(
        renderer: PandaFeedbackDialogRenderer?,
    ) {
        synchronized(lock) {
            _activeDialogRenderer = renderer
        }
    }

    public override fun showDialog(
        activity: Activity,
        ratingStars: Int?,
        contentOverride: FeedbackDialogContent?,
        onSubmitted: ((submission: FeedbackSubmission) -> Unit)?,
        onCancelled: (() -> Unit)?,
    ): PandaKitResult<Boolean> {
        val activeError: PandaKitError?
        val effectiveConfig: PandaFeedbackConfig
        synchronized(lock) {
            activeError = _forcedError
            effectiveConfig = _configuredConfig ?: PandaFeedbackConfig()
            if (activeError == null) {
                if (!isActivityUsable(activity)) {
                    trackAnalytics(
                        config = effectiveConfig,
                        suffix = ANALYTICS_SUFFIX_SKIPPED,
                        params = mapOf(PARAM_REASON to SKIP_REASON_ACTIVITY_NOT_USABLE),
                    )
                    return PandaKitResult.Success(false)
                }
                if (_isDialogShowingState) {
                    trackAnalytics(
                        config = effectiveConfig,
                        suffix = ANALYTICS_SUFFIX_SKIPPED,
                        params = mapOf(PARAM_REASON to SKIP_REASON_DIALOG_ALREADY_SHOWING),
                    )
                    return PandaKitResult.Success(false)
                }
                _isDialogShowingState = true
                _shownCount += COUNT_INCREMENT_STEP
                _lastShownRatingStars = ratingStars
                _selectedReasonIds.clear()
                _currentMessage = ""
                _includeDeviceInfo = effectiveConfig.includeDeviceInfoByDefault
                activeSession = ActiveDialogSession(
                    activity = activity,
                    ratingStars = ratingStars,
                    onSubmitted = onSubmitted,
                    onCancelled = onCancelled,
                )
            }
        }

        if (activeError != null) {
            emitEvent(
                config = effectiveConfig,
                event = FeedbackEvent.Error(activeError),
            )
            return PandaKitResult.Failure(activeError)
        }

        val reasonCount = effectiveConfig.reasonOptions?.size ?: BuiltInFeedbackReason.entries.size
        invokeSafely { effectiveConfig.callbacks.onDialogShown?.invoke(ratingStars) }
        emitEvent(
            config = effectiveConfig,
            event = FeedbackEvent.Shown(
                ratingStars = ratingStars,
                reasonCount = reasonCount,
            ),
        )
        trackAnalytics(
            config = effectiveConfig,
            suffix = ANALYTICS_SUFFIX_SHOWN,
            params = buildMap {
                if (ratingStars != null) {
                    put(PARAM_RATING_STARS, ratingStars)
                }
                put(PARAM_REASON_COUNT, reasonCount)
                put(PARAM_UI_MODE, UI_MODE_DEFAULT_XML)
            },
        )
        return PandaKitResult.Success(true)
    }

    public override fun submitFeedback(
        context: Context,
        ratingStars: Int?,
        selectedReasonIds: List<String>,
        selectedReasonLabels: List<String>,
        message: String,
        includeDeviceInfo: Boolean,
    ): PandaKitResult<FeedbackSubmission> {
        val activeError: PandaKitError?
        val effectiveConfig: PandaFeedbackConfig
        val nextSequence: Long
        synchronized(lock) {
            activeError = _forcedError
            effectiveConfig = _configuredConfig ?: PandaFeedbackConfig()
            nextSequence = if (activeError == null) ++_submissionSequence else 0L
        }

        if (activeError != null) {
            emitEvent(
                config = effectiveConfig,
                event = FeedbackEvent.Error(activeError),
            )
            return PandaKitResult.Failure(activeError)
        }

        val submission = createSubmission(
            context = context,
            config = effectiveConfig,
            sequence = nextSequence,
            ratingStars = ratingStars,
            selectedReasonIds = selectedReasonIds,
            selectedReasonLabels = selectedReasonLabels,
            message = message,
            includeDeviceInfo = includeDeviceInfo,
        )

        synchronized(lock) {
            _recordedSubmissions.add(submission)
        }

        dispatchSubmissionEffects(
            config = effectiveConfig,
            submission = submission,
            sessionOnSubmitted = null,
        )
        return PandaKitResult.Success(submission)
    }

    public override fun collectDeviceMetadata(
        context: Context,
    ): FeedbackDeviceMetadata {
        val resolvedPackageName = runCatching { context.packageName }
            .getOrNull()
            ?.takeIf { it.isNotBlank() }
            ?: DEFAULT_PACKAGE_NAME
        val resolvedLocale = runCatching { PandaKit.resolveLocale(context) }.getOrNull()
            ?: Locale.getDefault()
        return FeedbackDeviceMetadata(
            appPackageName = resolvedPackageName,
            appVersionName = DEFAULT_APP_VERSION_NAME,
            appVersionCode = DEFAULT_APP_VERSION_CODE,
            deviceManufacturer = Build.MANUFACTURER?.takeIf { it.isNotBlank() } ?: DEFAULT_MANUFACTURER,
            deviceModel = Build.MODEL?.takeIf { it.isNotBlank() } ?: DEFAULT_MODEL,
            androidRelease = Build.VERSION.RELEASE?.takeIf { it.isNotBlank() } ?: DEFAULT_ANDROID_RELEASE,
            sdkInt = Build.VERSION.SDK_INT.takeIf { it > 0 } ?: DEFAULT_SDK_INT,
            totalRamMb = DEFAULT_TOTAL_RAM_MB,
            availableRamMb = DEFAULT_AVAILABLE_RAM_MB,
            freeStorageMb = DEFAULT_FREE_STORAGE_MB,
            localeTag = resolvedLocale.toLanguageTag(),
        )
    }

    public override fun isDialogShowing(): Boolean = synchronized(lock) { _isDialogShowingState }

    public fun simulateUserToggleReason(reasonId: String) {
        val effectiveConfig: PandaFeedbackConfig
        val isNowSelected: Boolean
        synchronized(lock) {
            effectiveConfig = _configuredConfig ?: PandaFeedbackConfig()
            val alreadySelected = _selectedReasonIds.contains(reasonId)
            if (alreadySelected) {
                _selectedReasonIds.remove(reasonId)
                isNowSelected = false
            } else {
                if (!effectiveConfig.allowMultipleReasons) {
                    _selectedReasonIds.clear()
                }
                _selectedReasonIds.add(reasonId)
                isNowSelected = true
            }
        }

        emitEvent(
            config = effectiveConfig,
            event = FeedbackEvent.ReasonToggled(
                reasonId = reasonId,
                isSelected = isNowSelected,
            ),
        )
        trackAnalytics(
            config = effectiveConfig,
            suffix = ANALYTICS_SUFFIX_REASON_TOGGLED,
            params = mapOf(
                PARAM_REASON_ID to reasonId,
                PARAM_IS_SELECTED to isNowSelected,
            ),
        )
    }

    public fun simulateUserMessage(message: String) {
        synchronized(lock) {
            val effectiveConfig = _configuredConfig ?: PandaFeedbackConfig()
            _currentMessage = message.take(effectiveConfig.maxMessageLength)
        }
    }

    public fun simulateUserToggleDeviceInfo(includeDeviceInfo: Boolean) {
        val effectiveConfig = synchronized(lock) {
            _includeDeviceInfo = includeDeviceInfo
            _configuredConfig ?: PandaFeedbackConfig()
        }
        trackAnalytics(
            config = effectiveConfig,
            suffix = ANALYTICS_SUFFIX_DEVICE_INFO_TOGGLED,
            params = mapOf(PARAM_INCLUDE_DEVICE_INFO to includeDeviceInfo),
        )
    }

    public fun simulateUserSubmit(): PandaKitResult<FeedbackSubmission> {
        val activeError: PandaKitError?
        val effectiveConfig: PandaFeedbackConfig
        val sessionSnapshot: ActiveDialogSession?
        val reasonIdsSnapshot: List<String>
        val messageSnapshot: String
        val includeDeviceInfoSnapshot: Boolean
        val nextSequence: Long

        synchronized(lock) {
            activeError = _forcedError
            effectiveConfig = _configuredConfig ?: PandaFeedbackConfig()
            if (activeError == null) {
                sessionSnapshot = activeSession
                activeSession = null
                _isDialogShowingState = false
                reasonIdsSnapshot = _selectedReasonIds.toList()
                messageSnapshot = _currentMessage
                includeDeviceInfoSnapshot = _includeDeviceInfo
                nextSequence = ++_submissionSequence
            } else {
                sessionSnapshot = null
                reasonIdsSnapshot = emptyList()
                messageSnapshot = ""
                includeDeviceInfoSnapshot = true
                nextSequence = 0L
            }
        }

        if (activeError != null) {
            emitEvent(
                config = effectiveConfig,
                event = FeedbackEvent.Error(activeError),
            )
            return PandaKitResult.Failure(activeError)
        }

        val submission = createSubmission(
            context = sessionSnapshot?.activity,
            config = effectiveConfig,
            sequence = nextSequence,
            ratingStars = sessionSnapshot?.ratingStars ?: lastShownRatingStars,
            selectedReasonIds = reasonIdsSnapshot,
            selectedReasonLabels = emptyList(),
            message = messageSnapshot,
            includeDeviceInfo = includeDeviceInfoSnapshot,
        )

        synchronized(lock) {
            _recordedSubmissions.add(submission)
        }

        dispatchSubmissionEffects(
            config = effectiveConfig,
            submission = submission,
            sessionOnSubmitted = sessionSnapshot?.onSubmitted,
        )
        return PandaKitResult.Success(submission)
    }

    public fun simulateUserCancel(
        source: FeedbackDismissSource = FeedbackDismissSource.CANCEL_BUTTON,
    ) {
        val effectiveConfig: PandaFeedbackConfig
        val sessionSnapshot: ActiveDialogSession?
        val ratingStarsSnapshot: Int?

        synchronized(lock) {
            effectiveConfig = _configuredConfig ?: PandaFeedbackConfig()
            sessionSnapshot = activeSession
            activeSession = null
            _isDialogShowingState = false
            ratingStarsSnapshot = sessionSnapshot?.ratingStars ?: _lastShownRatingStars
        }

        invokeSafely { sessionSnapshot?.onCancelled?.invoke() }
        invokeSafely {
            effectiveConfig.callbacks.onCancelled?.invoke(ratingStarsSnapshot, source)
        }
        emitEvent(
            config = effectiveConfig,
            event = FeedbackEvent.Cancelled(
                ratingStars = ratingStarsSnapshot,
                source = source,
            ),
        )
        trackAnalytics(
            config = effectiveConfig,
            suffix = ANALYTICS_SUFFIX_CANCELLED,
            params = buildMap {
                if (ratingStarsSnapshot != null) {
                    put(PARAM_RATING_STARS, ratingStarsSnapshot)
                }
                put(PARAM_DISMISS_SOURCE, source.name.lowercase(Locale.ROOT))
                put(PARAM_UI_MODE, UI_MODE_DEFAULT_XML)
            },
        )
    }

    public fun reset() {
        unbindFromPandaRate()
        synchronized(lock) {
            _configuredConfig = null
            _activeDialogRenderer = null
            _shownCount = 0
            _lastShownRatingStars = null
            _isDialogShowingState = false
            _selectedReasonIds.clear()
            _currentMessage = ""
            _includeDeviceInfo = true
            _recordedSubmissions.clear()
            _emittedEvents.clear()
            _forcedError = null
            _submissionSequence = 0L
            activeSession = null
        }
    }

    private fun createSubmission(
        context: Context?,
        config: PandaFeedbackConfig,
        sequence: Long,
        ratingStars: Int?,
        selectedReasonIds: List<String>,
        selectedReasonLabels: List<String>,
        message: String,
        includeDeviceInfo: Boolean,
    ): FeedbackSubmission {
        val resolvedLabels = if (selectedReasonLabels.isNotEmpty()) {
            selectedReasonLabels.toList()
        } else {
            resolveReasonLabels(
                config = config,
                reasonIds = selectedReasonIds,
            )
        }
        val metadata = if (includeDeviceInfo && context != null) {
            collectDeviceMetadata(context)
        } else if (includeDeviceInfo) {
            createFallbackDeviceMetadata()
        } else {
            null
        }
        val customMetadata = if (context != null) {
            invokeReturningSafely { config.customMetadataProvider?.invoke(context) }.orEmpty()
        } else {
            emptyMap()
        }
        return FeedbackSubmission(
            submissionId = "$SUBMISSION_ID_PREFIX$sequence",
            createdAtMillis = nowMillisProvider(),
            ratingStars = ratingStars,
            selectedReasonIds = selectedReasonIds.toList(),
            selectedReasonLabels = resolvedLabels,
            message = message.take(config.maxMessageLength),
            deviceMetadata = metadata,
            customMetadata = customMetadata,
        )
    }

    private fun dispatchSubmissionEffects(
        config: PandaFeedbackConfig,
        submission: FeedbackSubmission,
        sessionOnSubmitted: ((submission: FeedbackSubmission) -> Unit)?,
    ) {
        val destinationCount = config.destinations.size + if (config.customTransport != null) 1 else 0
        invokeSafely { sessionOnSubmitted?.invoke(submission) }
        invokeSafely { config.callbacks.onSubmitted?.invoke(submission) }
        emitEvent(
            config = config,
            event = FeedbackEvent.Submitted(submission = submission),
        )
        emitEvent(
            config = config,
            event = FeedbackEvent.Dispatched(
                submissionId = submission.submissionId,
                destinationCount = destinationCount,
                isSuccess = true,
            ),
        )
        invokeSafely { config.callbacks.onDispatchFinished?.invoke(submission.submissionId, true) }
        trackAnalytics(
            config = config,
            suffix = ANALYTICS_SUFFIX_SUBMITTED,
            params = buildMap {
                submission.ratingStars?.let { put(PARAM_RATING_STARS, it) }
                put(PARAM_REASON_COUNT, submission.selectedReasonIds.size)
                put(PARAM_HAS_MESSAGE, submission.message.isNotBlank())
                put(PARAM_INCLUDE_DEVICE_INFO, submission.deviceMetadata != null)
                put(PARAM_UI_MODE, UI_MODE_DEFAULT_XML)
            },
        )
        trackAnalytics(
            config = config,
            suffix = ANALYTICS_SUFFIX_DISPATCHED,
            params = mapOf(
                PARAM_SUBMISSION_ID to submission.submissionId,
                PARAM_DESTINATION_COUNT to destinationCount,
                PARAM_IS_SUCCESS to true,
            ),
        )
    }

    private fun resolveReasonLabels(
        config: PandaFeedbackConfig,
        reasonIds: List<String>,
    ): List<String> {
        val configuredReasonsById = config.reasonOptions
            ?.associateBy { it.id }
            .orEmpty()
        return reasonIds.map { id ->
            configuredReasonsById[id]?.label?.takeIf { it.isNotBlank() } ?: id
        }
    }

    private fun createFallbackDeviceMetadata(): FeedbackDeviceMetadata = FeedbackDeviceMetadata(
        appPackageName = DEFAULT_PACKAGE_NAME,
        appVersionName = DEFAULT_APP_VERSION_NAME,
        appVersionCode = DEFAULT_APP_VERSION_CODE,
        deviceManufacturer = Build.MANUFACTURER?.takeIf { it.isNotBlank() } ?: DEFAULT_MANUFACTURER,
        deviceModel = Build.MODEL?.takeIf { it.isNotBlank() } ?: DEFAULT_MODEL,
        androidRelease = Build.VERSION.RELEASE?.takeIf { it.isNotBlank() } ?: DEFAULT_ANDROID_RELEASE,
        sdkInt = Build.VERSION.SDK_INT.takeIf { it > 0 } ?: DEFAULT_SDK_INT,
        totalRamMb = DEFAULT_TOTAL_RAM_MB,
        availableRamMb = DEFAULT_AVAILABLE_RAM_MB,
        freeStorageMb = DEFAULT_FREE_STORAGE_MB,
        localeTag = Locale.getDefault().toLanguageTag(),
    )

    private fun emitEvent(
        config: PandaFeedbackConfig,
        event: FeedbackEvent,
    ) {
        synchronized(lock) {
            _emittedEvents.add(event)
        }
        if (event is FeedbackEvent.Error) {
            trackAnalytics(
                config = config,
                suffix = ANALYTICS_SUFFIX_ERROR,
                params = mapOf(
                    PARAM_ERROR_CODE to event.error.code.name.lowercase(Locale.ROOT),
                    PARAM_MESSAGE to event.error.message,
                ),
            )
        }
        invokeSafely { config.listener?.onEvent(event) }
    }

    private fun trackAnalytics(
        config: PandaFeedbackConfig,
        suffix: String,
        params: Map<String, Any>,
    ) {
        if (!config.isAnalyticsEnabled) return
        val prefix = config.analyticsEventPrefix.ifBlank { PandaFeedbackConfig.DEFAULT_ANALYTICS_PREFIX }
        PandaKitAnalytics.track(
            eventName = "${prefix}_$suffix",
            params = params,
        )
    }

    private fun isActivityUsable(activity: Activity): Boolean =
        !activity.isFinishing && !activity.isDestroyed

    private inline fun invokeSafely(block: () -> Unit) {
        try {
            block()
        } catch (throwable: Throwable) {
            if (throwable is CancellationException) throw throwable
            PandaKitLog.warn(
                tag = LOG_TAG,
                message = "FakePandaFeedback callback threw an exception.",
                throwable = throwable,
            )
        }
    }

    private inline fun <T> invokeReturningSafely(block: () -> T): T? =
        try {
            block()
        } catch (throwable: Throwable) {
            if (throwable is CancellationException) throw throwable
            PandaKitLog.warn(
                tag = LOG_TAG,
                message = "FakePandaFeedback provider threw an exception.",
                throwable = throwable,
            )
            null
        }

    private data class ActiveDialogSession(
        val activity: Activity,
        val ratingStars: Int?,
        val onSubmitted: ((submission: FeedbackSubmission) -> Unit)?,
        val onCancelled: (() -> Unit)?,
    )

    private companion object {
        private const val LOG_TAG: String = "FakePandaFeedback"
        private const val COUNT_INCREMENT_STEP: Int = 1
        private const val SUBMISSION_ID_PREFIX: String = "fake_feedback_"
        private const val DEFAULT_PACKAGE_NAME: String = "com.panda.kit.test"
        private const val DEFAULT_APP_VERSION_NAME: String = "1.0.0"
        private const val DEFAULT_APP_VERSION_CODE: Long = 1L
        private const val DEFAULT_MANUFACTURER: String = "PandaTest"
        private const val DEFAULT_MODEL: String = "Simulator"
        private const val DEFAULT_ANDROID_RELEASE: String = "14"
        private const val DEFAULT_SDK_INT: Int = 34
        private const val DEFAULT_TOTAL_RAM_MB: Long = 8192L
        private const val DEFAULT_AVAILABLE_RAM_MB: Long = 4096L
        private const val DEFAULT_FREE_STORAGE_MB: Long = 16384L

        private const val ANALYTICS_SUFFIX_SHOWN: String = "shown"
        private const val ANALYTICS_SUFFIX_REASON_TOGGLED: String = "reason_toggled"
        private const val ANALYTICS_SUFFIX_DEVICE_INFO_TOGGLED: String = "device_info_toggled"
        private const val ANALYTICS_SUFFIX_SUBMITTED: String = "submitted"
        private const val ANALYTICS_SUFFIX_DISPATCHED: String = "dispatched"
        private const val ANALYTICS_SUFFIX_CANCELLED: String = "cancelled"
        private const val ANALYTICS_SUFFIX_SKIPPED: String = "skipped"
        private const val ANALYTICS_SUFFIX_ERROR: String = "error"

        private const val UI_MODE_DEFAULT_XML: String = "default_xml"
        private const val SKIP_REASON_ACTIVITY_NOT_USABLE: String = "activity_not_usable"
        private const val SKIP_REASON_DIALOG_ALREADY_SHOWING: String = "dialog_already_showing"

        private const val PARAM_RATING_STARS: String = "rating_stars"
        private const val PARAM_REASON_COUNT: String = "reason_count"
        private const val PARAM_REASON_ID: String = "reason_id"
        private const val PARAM_IS_SELECTED: String = "is_selected"
        private const val PARAM_HAS_MESSAGE: String = "has_message"
        private const val PARAM_INCLUDE_DEVICE_INFO: String = "include_device_info"
        private const val PARAM_SUBMISSION_ID: String = "submission_id"
        private const val PARAM_DESTINATION_COUNT: String = "destination_count"
        private const val PARAM_IS_SUCCESS: String = "is_success"
        private const val PARAM_DISMISS_SOURCE: String = "dismiss_source"
        private const val PARAM_UI_MODE: String = "ui_mode"
        private const val PARAM_REASON: String = "reason"
        private const val PARAM_ERROR_CODE: String = "error_code"
        private const val PARAM_MESSAGE: String = "message"
    }
}
