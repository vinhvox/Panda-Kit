package com.panda.kit.permission.testing

import android.app.Activity
import android.content.Context
import com.panda.kit.core.PandaKitAnalytics
import com.panda.kit.core.PandaKitError
import com.panda.kit.core.PandaKitResult
import com.panda.kit.permission.DisclosurePolicy
import com.panda.kit.permission.MultiPermissionResult
import com.panda.kit.permission.PandaPermissionConfig
import com.panda.kit.permission.PandaPermissionController
import com.panda.kit.permission.PandaPermissionDialogRenderer
import com.panda.kit.permission.PandaPermissionType
import com.panda.kit.permission.PermissionDialogContent
import com.panda.kit.permission.PermissionDialogStep
import com.panda.kit.permission.PermissionDismissSource
import com.panda.kit.permission.PermissionEvent
import com.panda.kit.permission.PermissionResult
import com.panda.kit.permission.PermissionStatus
import java.util.Locale
import kotlin.coroutines.cancellation.CancellationException
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine

public class FakePandaPermission : PandaPermissionController {
    private val lock: Any = Any()

    private var _configuredConfig: PandaPermissionConfig? = null
    private var _activeDialogRenderer: PandaPermissionDialogRenderer? = null
    private val statusMap: MutableMap<PandaPermissionType, PermissionStatus> = mutableMapOf()
    private val nextOutcomeMap: MutableMap<PandaPermissionType, QueuedOutcome> = mutableMapOf()
    private val mutableRecordedRequests: MutableList<PandaPermissionType> = mutableListOf()
    private val mutableEmittedEvents: MutableList<PermissionEvent> = mutableListOf()
    private var _openSettingsCallCount: Int = 0
    private var _resetCallCount: Int = 0
    private var _forcedError: PandaKitError? = null
    private var _interactiveDialogMode: Boolean = false
    private var pendingInteractiveRequest: PendingInteractiveRequest? = null

    public val configuredConfig: PandaPermissionConfig?
        get() = synchronized(lock) { _configuredConfig }

    public val activeDialogRenderer: PandaPermissionDialogRenderer?
        get() = synchronized(lock) { _activeDialogRenderer }

    public val recordedRequests: List<PandaPermissionType>
        get() = synchronized(lock) { mutableRecordedRequests.toList() }

    public val emittedEvents: List<PermissionEvent>
        get() = synchronized(lock) { mutableEmittedEvents.toList() }

    public val openSettingsCallCount: Int
        get() = synchronized(lock) { _openSettingsCallCount }

    public val resetCallCount: Int
        get() = synchronized(lock) { _resetCallCount }

    public val isDisclosureShowing: Boolean
        get() = synchronized(lock) { pendingInteractiveRequest != null }

    public var forcedError: PandaKitError?
        get() = synchronized(lock) { _forcedError }
        set(value) {
            synchronized(lock) {
                _forcedError = value
            }
        }

    public var interactiveDialogMode: Boolean
        get() = synchronized(lock) { _interactiveDialogMode }
        set(value) {
            synchronized(lock) {
                _interactiveDialogMode = value
            }
        }

    public fun setStatus(
        permission: PandaPermissionType,
        status: PermissionStatus,
    ) {
        synchronized(lock) {
            statusMap[permission] = status
        }
    }

    public fun setNextRequestOutcome(
        permission: PandaPermissionType,
        status: PermissionStatus,
        wasAutoReturnedFromSettings: Boolean = false,
    ) {
        synchronized(lock) {
            nextOutcomeMap[permission] = QueuedOutcome(
                status = status,
                wasAutoReturnedFromSettings = wasAutoReturnedFromSettings,
            )
        }
    }

    public fun simulateUserConfirm() {
        val snapshot = synchronized(lock) {
            val pending = pendingInteractiveRequest ?: return@synchronized null
            pendingInteractiveRequest = null

            val queuedOutcome = nextOutcomeMap.remove(pending.permission)
            val resolvedStatus = queuedOutcome?.status ?: PermissionStatus.GRANTED
            val wasAutoReturned = queuedOutcome?.wasAutoReturnedFromSettings ?: false
            statusMap[pending.permission] = resolvedStatus

            if (pending.permission.isSpecialSettingsAccess) {
                _openSettingsCallCount += 1
            }

            ConfirmSnapshot(
                pending = pending,
                result = PermissionResult(
                    permission = pending.permission,
                    status = resolvedStatus,
                    wasAutoReturnedFromSettings = wasAutoReturned,
                ),
                config = _configuredConfig,
            )
        } ?: return

        val pending = snapshot.pending
        val config = snapshot.config
        val result = snapshot.result

        emitEvent(PermissionEvent.DisclosureAccepted(pending.permission, pending.step))
        invokeSafely { config?.callbacks?.onDisclosureConfirmed?.invoke(pending.permission, pending.step) }

        if (pending.permission.isSpecialSettingsAccess) {
            invokeSafely { config?.onBeforeExternalFlow?.invoke() }
            trackAnalyticsCustom(
                config = config,
                suffix = ANALYTICS_SUFFIX_PROMPT_LAUNCHED,
                params = mapOf(
                    PARAM_PERMISSION_ID to pending.permission.id,
                    PARAM_LAUNCH_TYPE to LAUNCH_TYPE_SYSTEM_SETTINGS,
                ),
            )
            emitEvent(PermissionEvent.SettingsOpened(pending.permission))
            invokeSafely { config?.callbacks?.onSettingsOpened?.invoke(pending.permission) }
            if (result.wasAutoReturnedFromSettings) {
                emitEvent(
                    PermissionEvent.AutoReturnedFromSettings(
                        permission = pending.permission,
                        elapsedMillis = 0L,
                    ),
                )
            }
        } else {
            trackAnalyticsCustom(
                config = config,
                suffix = ANALYTICS_SUFFIX_PROMPT_LAUNCHED,
                params = mapOf(
                    PARAM_PERMISSION_ID to pending.permission.id,
                    PARAM_LAUNCH_TYPE to LAUNCH_TYPE_RUNTIME_DIALOG,
                ),
            )
        }

        emitEvent(PermissionEvent.ResultResolved(result))
        invokeSafely { config?.callbacks?.onPermissionResult?.invoke(result) }
        pending.onResult(result)
    }

    public fun simulateUserCancel(
        source: PermissionDismissSource = PermissionDismissSource.CANCEL_BUTTON,
    ) {
        val snapshot = synchronized(lock) {
            val pending = pendingInteractiveRequest ?: return@synchronized null
            pendingInteractiveRequest = null

            val currentStatus = statusMap[pending.permission] ?: PermissionStatus.DENIED
            CancelSnapshot(
                pending = pending,
                result = PermissionResult(
                    permission = pending.permission,
                    status = currentStatus,
                    wasAutoReturnedFromSettings = false,
                ),
                config = _configuredConfig,
            )
        } ?: return

        val pending = snapshot.pending
        val config = snapshot.config
        val result = snapshot.result

        emitEvent(PermissionEvent.DisclosureCancelled(pending.permission, pending.step, source))
        invokeSafely { config?.callbacks?.onDisclosureCancelled?.invoke(pending.permission, pending.step, source) }
        emitEvent(PermissionEvent.ResultResolved(result))
        invokeSafely { config?.callbacks?.onPermissionResult?.invoke(result) }
        pending.onResult(result)
    }

    public fun reset() {
        synchronized(lock) {
            _configuredConfig = null
            _activeDialogRenderer = null
            statusMap.clear()
            nextOutcomeMap.clear()
            mutableRecordedRequests.clear()
            mutableEmittedEvents.clear()
            _openSettingsCallCount = 0
            _resetCallCount = 0
            _forcedError = null
            _interactiveDialogMode = false
            pendingInteractiveRequest = null
        }
    }

    public override fun configure(
        context: Context,
        config: PandaPermissionConfig,
    ) {
        synchronized(lock) {
            _configuredConfig = config
        }
    }

    public override fun setDialogRenderer(
        renderer: PandaPermissionDialogRenderer?,
    ) {
        synchronized(lock) {
            _activeDialogRenderer = renderer
        }
    }

    public override fun checkStatus(
        context: Context,
        permission: PandaPermissionType,
    ): PermissionStatus = synchronized(lock) {
        statusMap[permission] ?: PermissionStatus.DENIED
    }

    public override fun request(
        activity: Activity,
        permission: PandaPermissionType,
        disclosurePolicy: DisclosurePolicy?,
        contentOverride: PermissionDialogContent?,
        onResult: (PermissionResult) -> Unit,
    ) {
        requestInternal(
            permission = permission,
            disclosurePolicy = disclosurePolicy,
            token = Any(),
            onResult = onResult,
        )
    }

    public override suspend fun requestSuspend(
        activity: Activity,
        permission: PandaPermissionType,
        disclosurePolicy: DisclosurePolicy?,
        contentOverride: PermissionDialogContent?,
    ): PermissionResult = suspendCancellableCoroutine { continuation ->
        val requestToken = Any()
        continuation.invokeOnCancellation {
            synchronized(lock) {
                if (pendingInteractiveRequest?.token === requestToken) {
                    pendingInteractiveRequest = null
                }
            }
        }
        requestInternal(
            permission = permission,
            disclosurePolicy = disclosurePolicy,
            token = requestToken,
            onResult = { result ->
                if (continuation.isActive) {
                    continuation.resume(result)
                }
            },
        )
    }

    public override fun requestMultiple(
        activity: Activity,
        permissions: List<PandaPermissionType>,
        disclosurePolicy: DisclosurePolicy?,
        contentOverride: PermissionDialogContent?,
        onResult: (MultiPermissionResult) -> Unit,
    ) {
        if (permissions.isEmpty()) {
            onResult(MultiPermissionResult(results = emptyMap()))
            return
        }

        val accumulatedResults = LinkedHashMap<PandaPermissionType, PermissionResult>(permissions.size)
        fun processAt(index: Int) {
            if (index >= permissions.size) {
                val multiResult = MultiPermissionResult(results = accumulatedResults)
                trackAnalyticsCustom(
                    config = configuredConfig,
                    suffix = ANALYTICS_SUFFIX_BATCH_RESOLVED,
                    params = mapOf(
                        PARAM_TOTAL_COUNT to accumulatedResults.size,
                        PARAM_GRANTED_COUNT to accumulatedResults.values.count { it.isGranted },
                        PARAM_ALL_GRANTED to multiResult.areAllGranted,
                    ),
                )
                onResult(multiResult)
                return
            }
            val currentPermission = permissions[index]
            request(
                activity = activity,
                permission = currentPermission,
                disclosurePolicy = disclosurePolicy,
                contentOverride = contentOverride,
                onResult = { singleResult ->
                    accumulatedResults[currentPermission] = singleResult
                    processAt(index + 1)
                },
            )
        }
        processAt(0)
    }

    public override fun openSettings(
        context: Context,
        permission: PandaPermissionType,
    ): PandaKitResult<Unit> {
        val snapshot = synchronized(lock) {
            val activeError = _forcedError
            if (activeError != null) {
                return@synchronized SettingsSnapshot(
                    error = activeError,
                    config = _configuredConfig,
                )
            }
            _openSettingsCallCount += 1
            SettingsSnapshot(
                error = null,
                config = _configuredConfig,
            )
        }

        if (snapshot.error != null) {
            emitEvent(PermissionEvent.Error(snapshot.error))
            return PandaKitResult.Failure(snapshot.error)
        }

        val config = snapshot.config
        invokeSafely { config?.onBeforeExternalFlow?.invoke() }
        emitEvent(PermissionEvent.SettingsOpened(permission))
        invokeSafely { config?.callbacks?.onSettingsOpened?.invoke(permission) }
        return PandaKitResult.Success(Unit)
    }

    public override fun resetState(
        context: Context,
    ) {
        synchronized(lock) {
            _resetCallCount += 1
            statusMap.clear()
            nextOutcomeMap.clear()
            pendingInteractiveRequest = null
        }
    }

    private fun requestInternal(
        permission: PandaPermissionType,
        disclosurePolicy: DisclosurePolicy?,
        token: Any,
        onResult: (PermissionResult) -> Unit,
    ) {
        val decision = synchronized(lock) {
            mutableRecordedRequests.add(permission)
            val config = _configuredConfig
            val currentStatus = statusMap[permission] ?: PermissionStatus.DENIED
            val activeError = _forcedError
            if (activeError != null) {
                return@synchronized RequestDecision.Error(
                    error = activeError,
                    fallbackResult = PermissionResult(
                        permission = permission,
                        status = currentStatus,
                    ),
                    config = config,
                )
            }

            val effectivePolicy = disclosurePolicy
                ?: config?.defaultDisclosurePolicy
                ?: DisclosurePolicy.AUTO
            val shouldShowInteractive = _interactiveDialogMode &&
                effectivePolicy != DisclosurePolicy.NEVER &&
                (currentStatus != PermissionStatus.GRANTED || effectivePolicy == DisclosurePolicy.ALWAYS)

            if (shouldShowInteractive) {
                val step = if (
                    permission.isSpecialSettingsAccess ||
                    currentStatus == PermissionStatus.PERMANENTLY_DENIED
                ) {
                    PermissionDialogStep.SETTINGS_RATIONALE
                } else {
                    PermissionDialogStep.PROMINENT_DISCLOSURE
                }
                pendingInteractiveRequest = PendingInteractiveRequest(
                    token = token,
                    permission = permission,
                    step = step,
                    onResult = onResult,
                )
                return@synchronized RequestDecision.Interactive(
                    permission = permission,
                    step = step,
                    config = config,
                )
            }

            val queuedOutcome = nextOutcomeMap.remove(permission)
            val resolvedStatus = when {
                queuedOutcome != null -> queuedOutcome.status
                currentStatus == PermissionStatus.GRANTED -> PermissionStatus.GRANTED
                currentStatus == PermissionStatus.PARTIAL_GRANTED -> PermissionStatus.PARTIAL_GRANTED
                currentStatus == PermissionStatus.PERMANENTLY_DENIED -> PermissionStatus.PERMANENTLY_DENIED
                else -> PermissionStatus.GRANTED
            }
            val wasAutoReturned = queuedOutcome?.wasAutoReturnedFromSettings ?: false
            statusMap[permission] = resolvedStatus

            RequestDecision.Immediate(
                result = PermissionResult(
                    permission = permission,
                    status = resolvedStatus,
                    wasAutoReturnedFromSettings = wasAutoReturned,
                ),
                wasAlreadyGranted = currentStatus == PermissionStatus.GRANTED,
                config = config,
            )
        }

        when (decision) {
            is RequestDecision.Error -> {
                emitEvent(PermissionEvent.Error(decision.error))
                invokeSafely { decision.config?.callbacks?.onPermissionResult?.invoke(decision.fallbackResult) }
                onResult(decision.fallbackResult)
            }
            is RequestDecision.Interactive -> {
                emitEvent(PermissionEvent.DisclosureShown(decision.permission, decision.step))
                invokeSafely {
                    decision.config?.callbacks?.onDisclosureShown?.invoke(decision.permission, decision.step)
                }
            }
            is RequestDecision.Immediate -> {
                if (!decision.wasAlreadyGranted || decision.result.wasAutoReturnedFromSettings) {
                    val launchType = if (
                        decision.result.permission.isSpecialSettingsAccess ||
                        decision.result.wasAutoReturnedFromSettings
                    ) {
                        LAUNCH_TYPE_SYSTEM_SETTINGS
                    } else {
                        LAUNCH_TYPE_RUNTIME_DIALOG
                    }
                    trackAnalyticsCustom(
                        config = decision.config,
                        suffix = ANALYTICS_SUFFIX_PROMPT_LAUNCHED,
                        params = mapOf(
                            PARAM_PERMISSION_ID to decision.result.permission.id,
                            PARAM_LAUNCH_TYPE to launchType,
                        ),
                    )
                }
                if (decision.result.wasAutoReturnedFromSettings) {
                    emitEvent(
                        PermissionEvent.AutoReturnedFromSettings(
                            permission = decision.result.permission,
                            elapsedMillis = 0L,
                        ),
                    )
                }
                emitEvent(PermissionEvent.ResultResolved(decision.result))
                invokeSafely { decision.config?.callbacks?.onPermissionResult?.invoke(decision.result) }
                onResult(decision.result)
            }
        }
    }

    private fun emitEvent(event: PermissionEvent) {
        val config = synchronized(lock) {
            mutableEmittedEvents.add(event)
            _configuredConfig
        }
        invokeSafely { config?.listener?.onEvent(event) }

        val isAnalyticsEnabled = config?.isAnalyticsEnabled ?: true
        if (isAnalyticsEnabled) {
            val prefix = config?.analyticsEventPrefix
                ?.takeIf { it.isNotBlank() }
                ?: PandaPermissionConfig.DEFAULT_ANALYTICS_PREFIX
            trackAnalytics(prefix = prefix, event = event)
        }
    }

    private fun trackAnalyticsCustom(
        config: PandaPermissionConfig?,
        suffix: String,
        params: Map<String, Any>,
    ) {
        val isAnalyticsEnabled = config?.isAnalyticsEnabled ?: true
        if (!isAnalyticsEnabled) return
        val prefix = config?.analyticsEventPrefix
            ?.takeIf { it.isNotBlank() }
            ?: PandaPermissionConfig.DEFAULT_ANALYTICS_PREFIX
        PandaKitAnalytics.track(
            eventName = "${prefix}_$suffix",
            params = params,
        )
    }

    private fun trackAnalytics(
        prefix: String,
        event: PermissionEvent,
    ) {
        val (suffix, params) = when (event) {
            is PermissionEvent.DisclosureShown -> "disclosure_shown" to mapOf(
                PARAM_PERMISSION_ID to event.permission.id,
                PARAM_STEP to event.step.name.lowercase(Locale.ROOT),
                PARAM_UI_MODE to UI_MODE_DEFAULT_XML,
            )
            is PermissionEvent.DisclosureAccepted -> "disclosure_accepted" to mapOf(
                PARAM_PERMISSION_ID to event.permission.id,
                PARAM_STEP to event.step.name.lowercase(Locale.ROOT),
                PARAM_UI_MODE to UI_MODE_DEFAULT_XML,
            )
            is PermissionEvent.DisclosureCancelled -> "disclosure_cancelled" to mapOf(
                PARAM_PERMISSION_ID to event.permission.id,
                PARAM_STEP to event.step.name.lowercase(Locale.ROOT),
                PARAM_SOURCE to event.source.name.lowercase(Locale.ROOT),
                PARAM_UI_MODE to UI_MODE_DEFAULT_XML,
            )
            is PermissionEvent.SettingsOpened -> "settings_opened" to mapOf(
                PARAM_PERMISSION_ID to event.permission.id,
            )
            is PermissionEvent.AutoReturnedFromSettings -> "auto_returned" to mapOf(
                PARAM_PERMISSION_ID to event.permission.id,
                PARAM_ELAPSED_MS to event.elapsedMillis,
            )
            is PermissionEvent.ResultResolved -> "result_resolved" to mapOf(
                PARAM_PERMISSION_ID to event.result.permission.id,
                PARAM_STATUS to event.result.status.name.lowercase(Locale.ROOT),
                PARAM_AUTO_RETURNED to event.result.wasAutoReturnedFromSettings,
            )
            is PermissionEvent.Error -> "error" to mapOf(
                PARAM_ERROR_CODE to event.error.code.name.lowercase(Locale.ROOT),
                PARAM_MESSAGE to event.error.message,
            )
        }
        PandaKitAnalytics.track(
            eventName = "${prefix}_$suffix",
            params = params,
        )
    }

    private inline fun invokeSafely(block: () -> Unit) {
        try {
            block()
        } catch (throwable: Throwable) {
            if (throwable is CancellationException) throw throwable
        }
    }

    private data class QueuedOutcome(
        val status: PermissionStatus,
        val wasAutoReturnedFromSettings: Boolean,
    )

    private data class PendingInteractiveRequest(
        val token: Any,
        val permission: PandaPermissionType,
        val step: PermissionDialogStep,
        val onResult: (PermissionResult) -> Unit,
    )

    private data class ConfirmSnapshot(
        val pending: PendingInteractiveRequest,
        val result: PermissionResult,
        val config: PandaPermissionConfig?,
    )

    private data class CancelSnapshot(
        val pending: PendingInteractiveRequest,
        val result: PermissionResult,
        val config: PandaPermissionConfig?,
    )

    private data class SettingsSnapshot(
        val error: PandaKitError?,
        val config: PandaPermissionConfig?,
    )

    private sealed interface RequestDecision {
        data class Error(
            val error: PandaKitError,
            val fallbackResult: PermissionResult,
            val config: PandaPermissionConfig?,
        ) : RequestDecision

        data class Interactive(
            val permission: PandaPermissionType,
            val step: PermissionDialogStep,
            val config: PandaPermissionConfig?,
        ) : RequestDecision

        data class Immediate(
            val result: PermissionResult,
            val wasAlreadyGranted: Boolean,
            val config: PandaPermissionConfig?,
        ) : RequestDecision
    }

    private companion object {
        private const val ANALYTICS_SUFFIX_PROMPT_LAUNCHED: String = "prompt_launched"
        private const val ANALYTICS_SUFFIX_BATCH_RESOLVED: String = "batch_resolved"

        private const val LAUNCH_TYPE_RUNTIME_DIALOG: String = "runtime_dialog"
        private const val LAUNCH_TYPE_SYSTEM_SETTINGS: String = "system_settings"
        private const val UI_MODE_DEFAULT_XML: String = "default_xml"

        private const val PARAM_PERMISSION_ID: String = "permission_id"
        private const val PARAM_STEP: String = "step"
        private const val PARAM_SOURCE: String = "source"
        private const val PARAM_UI_MODE: String = "ui_mode"
        private const val PARAM_ELAPSED_MS: String = "elapsed_ms"
        private const val PARAM_STATUS: String = "status"
        private const val PARAM_AUTO_RETURNED: String = "auto_returned"
        private const val PARAM_LAUNCH_TYPE: String = "launch_type"
        private const val PARAM_TOTAL_COUNT: String = "total_count"
        private const val PARAM_GRANTED_COUNT: String = "granted_count"
        private const val PARAM_ALL_GRANTED: String = "all_granted"
        private const val PARAM_ERROR_CODE: String = "error_code"
        private const val PARAM_MESSAGE: String = "message"
    }
}
