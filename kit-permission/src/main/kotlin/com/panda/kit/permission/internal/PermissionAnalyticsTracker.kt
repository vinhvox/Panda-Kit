package com.panda.kit.permission.internal

import com.panda.kit.core.PandaKitAnalytics
import com.panda.kit.core.PandaKitError
import com.panda.kit.core.PandaKitLog
import com.panda.kit.permission.PandaPermissionConfig
import com.panda.kit.permission.PermissionDialogStep
import com.panda.kit.permission.PermissionDismissSource
import com.panda.kit.permission.PermissionEvent
import com.panda.kit.permission.PermissionResult
import com.panda.kit.permission.PandaPermissionType
import java.util.Locale
import kotlin.coroutines.cancellation.CancellationException

internal object PermissionAnalyticsTracker {
    private const val LOG_TAG: String = "PermissionAnalytics"
    private const val PARAM_PERMISSION_ID: String = "permission_id"
    private const val PARAM_STEP: String = "step"
    private const val PARAM_SOURCE: String = "source"
    private const val PARAM_ELAPSED_MS: String = "elapsed_ms"
    private const val PARAM_STATUS: String = "status"
    private const val PARAM_AUTO_RETURNED: String = "auto_returned"
    private const val PARAM_UI_MODE: String = "ui_mode"
    private const val PARAM_LAUNCH_TYPE: String = "launch_type"
    private const val PARAM_TOTAL_COUNT: String = "total_count"
    private const val PARAM_GRANTED_COUNT: String = "granted_count"
    private const val PARAM_ALL_GRANTED: String = "all_granted"
    private const val PARAM_ERROR_CODE: String = "error_code"
    private const val PARAM_MESSAGE: String = "message"

    internal const val UI_MODE_DEFAULT_XML: String = "default_xml"
    internal const val UI_MODE_CUSTOM_XML: String = "custom_xml"
    internal const val UI_MODE_COMPOSE_RENDERER: String = "compose_renderer"

    internal const val LAUNCH_TYPE_RUNTIME_DIALOG: String = "runtime_dialog"
    internal const val LAUNCH_TYPE_SYSTEM_SETTINGS: String = "system_settings"

    internal fun trackDisclosureShown(
        config: PandaPermissionConfig,
        permission: PandaPermissionType,
        step: PermissionDialogStep,
        uiMode: String = UI_MODE_DEFAULT_XML,
    ) {
        trackEvent(
            config = config,
            suffix = "disclosure_shown",
            params = mapOf(
                PARAM_PERMISSION_ID to permission.id,
                PARAM_STEP to step.name.lowercase(Locale.ROOT),
                PARAM_UI_MODE to uiMode,
            ),
        )
        invokeCallbackSafely("onDisclosureShown") {
            config.callbacks.onDisclosureShown?.invoke(permission, step)
        }
        emitListenerEventSafely(
            config = config,
            event = PermissionEvent.DisclosureShown(permission = permission, step = step),
        )
    }

    internal fun trackDisclosureAccepted(
        config: PandaPermissionConfig,
        permission: PandaPermissionType,
        step: PermissionDialogStep,
        uiMode: String = UI_MODE_DEFAULT_XML,
    ) {
        trackEvent(
            config = config,
            suffix = "disclosure_accepted",
            params = mapOf(
                PARAM_PERMISSION_ID to permission.id,
                PARAM_STEP to step.name.lowercase(Locale.ROOT),
                PARAM_UI_MODE to uiMode,
            ),
        )
        invokeCallbackSafely("onDisclosureConfirmed") {
            config.callbacks.onDisclosureConfirmed?.invoke(permission, step)
        }
        emitListenerEventSafely(
            config = config,
            event = PermissionEvent.DisclosureAccepted(permission = permission, step = step),
        )
    }

    internal fun trackDisclosureCancelled(
        config: PandaPermissionConfig,
        permission: PandaPermissionType,
        step: PermissionDialogStep,
        source: PermissionDismissSource,
        uiMode: String = UI_MODE_DEFAULT_XML,
    ) {
        trackEvent(
            config = config,
            suffix = "disclosure_cancelled",
            params = mapOf(
                PARAM_PERMISSION_ID to permission.id,
                PARAM_STEP to step.name.lowercase(Locale.ROOT),
                PARAM_SOURCE to source.name.lowercase(Locale.ROOT),
                PARAM_UI_MODE to uiMode,
            ),
        )
        invokeCallbackSafely("onDisclosureCancelled") {
            config.callbacks.onDisclosureCancelled?.invoke(permission, step, source)
        }
        emitListenerEventSafely(
            config = config,
            event = PermissionEvent.DisclosureCancelled(
                permission = permission,
                step = step,
                source = source,
            ),
        )
    }

    internal fun trackPromptLaunched(
        config: PandaPermissionConfig,
        permission: PandaPermissionType,
        launchType: String,
    ) {
        trackEvent(
            config = config,
            suffix = "prompt_launched",
            params = mapOf(
                PARAM_PERMISSION_ID to permission.id,
                PARAM_LAUNCH_TYPE to launchType,
            ),
        )
    }

    internal fun trackBatchResolved(
        config: PandaPermissionConfig,
        totalCount: Int,
        grantedCount: Int,
        allGranted: Boolean,
    ) {
        trackEvent(
            config = config,
            suffix = "batch_resolved",
            params = mapOf(
                PARAM_TOTAL_COUNT to totalCount,
                PARAM_GRANTED_COUNT to grantedCount,
                PARAM_ALL_GRANTED to allGranted,
            ),
        )
    }

    internal fun trackError(
        config: PandaPermissionConfig,
        error: PandaKitError,
    ) {
        trackEvent(
            config = config,
            suffix = "error",
            params = mapOf(
                PARAM_ERROR_CODE to error.code.name.lowercase(Locale.ROOT),
                PARAM_MESSAGE to error.message,
            ),
        )
    }

    internal fun trackSettingsOpened(
        config: PandaPermissionConfig,
        permission: PandaPermissionType,
    ) {
        trackEvent(
            config = config,
            suffix = "settings_opened",
            params = mapOf(PARAM_PERMISSION_ID to permission.id),
        )
        invokeCallbackSafely("onSettingsOpened") {
            config.callbacks.onSettingsOpened?.invoke(permission)
        }
        emitListenerEventSafely(
            config = config,
            event = PermissionEvent.SettingsOpened(permission = permission),
        )
    }

    internal fun trackAutoReturned(
        config: PandaPermissionConfig,
        permission: PandaPermissionType,
        elapsedMillis: Long,
    ) {
        val safeElapsed = elapsedMillis.coerceAtLeast(0L)
        trackEvent(
            config = config,
            suffix = "auto_returned",
            params = mapOf(
                PARAM_PERMISSION_ID to permission.id,
                PARAM_ELAPSED_MS to safeElapsed,
            ),
        )
        emitListenerEventSafely(
            config = config,
            event = PermissionEvent.AutoReturnedFromSettings(
                permission = permission,
                elapsedMillis = safeElapsed,
            ),
        )
    }

    internal fun trackResultResolved(
        config: PandaPermissionConfig,
        result: PermissionResult,
    ) {
        trackEvent(
            config = config,
            suffix = "result_resolved",
            params = mapOf(
                PARAM_PERMISSION_ID to result.permission.id,
                PARAM_STATUS to result.status.name.lowercase(),
                PARAM_AUTO_RETURNED to result.wasAutoReturnedFromSettings,
            ),
        )
        invokeCallbackSafely("onPermissionResult") {
            config.callbacks.onPermissionResult?.invoke(result)
        }
        emitListenerEventSafely(
            config = config,
            event = PermissionEvent.ResultResolved(result = result),
        )
    }

    internal fun emitListenerEventSafely(
        config: PandaPermissionConfig,
        event: PermissionEvent,
    ) {
        val listener = config.listener ?: return
        try {
            listener.onEvent(event)
        } catch (throwable: Throwable) {
            if (throwable is CancellationException) throw throwable
            PandaKitLog.warn(
                tag = LOG_TAG,
                message = "Permission listener threw an exception.",
                throwable = throwable,
            )
        }
    }

    private fun trackEvent(
        config: PandaPermissionConfig,
        suffix: String,
        params: Map<String, Any>,
    ) {
        if (!config.isAnalyticsEnabled) return
        val prefix = config.analyticsEventPrefix.ifBlank {
            PandaPermissionConfig.DEFAULT_ANALYTICS_PREFIX
        }
        PandaKitAnalytics.track(
            eventName = "${prefix}_$suffix",
            params = params,
        )
    }

    private inline fun invokeCallbackSafely(
        callbackName: String,
        block: () -> Unit,
    ) {
        try {
            block()
        } catch (throwable: Throwable) {
            if (throwable is CancellationException) throw throwable
            PandaKitLog.warn(
                tag = LOG_TAG,
                message = "Callback $callbackName threw an exception.",
                throwable = throwable,
            )
        }
    }
}
