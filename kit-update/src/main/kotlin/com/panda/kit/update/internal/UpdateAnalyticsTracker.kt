package com.panda.kit.update.internal

import com.panda.kit.core.PandaKitAnalytics
import com.panda.kit.core.PandaKitError
import com.panda.kit.core.PandaKitLog
import com.panda.kit.update.PandaUpdateConfig
import com.panda.kit.update.UpdateDeliveryMode
import com.panda.kit.update.UpdateDismissSource
import com.panda.kit.update.UpdateEvent
import com.panda.kit.update.UpdatePolicy
import com.panda.kit.update.UpdatePriorityMode
import com.panda.kit.update.UpdateSkipReason
import com.panda.kit.update.UpdateStoreFlowType
import java.util.Locale
import kotlin.coroutines.cancellation.CancellationException

internal object UpdateAnalyticsTracker {
    internal const val UI_MODE_DEFAULT_XML: String = "default_xml"
    internal const val UI_MODE_CUSTOM_XML: String = "custom_xml"
    internal const val UI_MODE_COMPOSE_RENDERER: String = "compose_renderer"

    private const val SUFFIX_REMOTE_CONFIG_APPLIED: String = "remote_config_applied"
    private const val SUFFIX_DIALOG_SHOWN: String = "dialog_shown"
    private const val SUFFIX_CTA_CLICK: String = "cta_click"
    private const val SUFFIX_CANCEL_CLICK: String = "cancel_click"
    private const val SUFFIX_SKIPPED: String = "skipped"
    private const val SUFFIX_STORE_RESULT: String = "store_result"
    private const val SUFFIX_FLEXIBLE_DOWNLOADED: String = "flexible_downloaded"
    private const val SUFFIX_FLEXIBLE_COMPLETE: String = "flexible_complete"
    private const val SUFFIX_VERSION_SKIPPED: String = "version_skipped"
    private const val SUFFIX_IN_APP_FALLBACK: String = "in_app_fallback"
    private const val SUFFIX_ERROR: String = "error"

    private const val PARAM_IS_ENABLED: String = "is_enabled"
    private const val PARAM_MIN_VERSION_CODE: String = "min_version_code"
    private const val PARAM_LATEST_VERSION_CODE: String = "latest_version_code"
    private const val PARAM_INSTALLED_VERSION_CODE: String = "installed_version_code"
    private const val PARAM_MODE: String = "mode"
    private const val PARAM_APP_LAUNCH_INTERVAL: String = "app_launch_interval"
    private const val PARAM_PRIORITY_MODE: String = "priority_mode"
    private const val PARAM_DELIVERY_MODE: String = "delivery_mode"
    private const val PARAM_ROUTED_TO_STORE: String = "routed_to_store"
    private const val PARAM_UI_MODE: String = "ui_mode"
    private const val PARAM_DISMISS_SOURCE: String = "dismiss_source"
    private const val PARAM_DISMISS_COUNT: String = "dismiss_count"
    private const val PARAM_REASON: String = "reason"
    private const val PARAM_FLOW_TYPE: String = "flow_type"
    private const val PARAM_IS_SUCCESS: String = "is_success"
    private const val PARAM_ERROR_CODE: String = "error_code"
    private const val PARAM_MESSAGE: String = "message"

    private const val LOG_TAG: String = "PandaUpdateAnalytics"

    internal fun trackRemoteConfigApplied(
        config: PandaUpdateConfig,
        policy: UpdatePolicy,
    ) {
        if (!config.isAnalyticsEnabled) return
        val effectiveLaunchInterval = (policy.appLaunchIntervalOverride ?: config.appLaunchInterval)
            .coerceAtLeast(UpdatePolicy.DEFAULT_APP_LAUNCH_INTERVAL)
        PandaKitAnalytics.track(
            eventName = resolveEventName(config, SUFFIX_REMOTE_CONFIG_APPLIED),
            params = mapOf(
                PARAM_IS_ENABLED to policy.isEnabled,
                PARAM_MIN_VERSION_CODE to policy.minSupportedVersionCode,
                PARAM_LATEST_VERSION_CODE to policy.latestVersionCode,
                PARAM_MODE to policy.mode.name.lowercase(Locale.ROOT),
                PARAM_APP_LAUNCH_INTERVAL to effectiveLaunchInterval,
            ),
        )
    }

    internal fun trackDialogShown(
        config: PandaUpdateConfig,
        priorityMode: UpdatePriorityMode,
        latestVersionCode: Long,
        installedVersionCode: Long,
        uiMode: String,
    ) {
        if (!config.isAnalyticsEnabled) return
        PandaKitAnalytics.track(
            eventName = resolveEventName(config, SUFFIX_DIALOG_SHOWN),
            params = mapOf(
                PARAM_PRIORITY_MODE to priorityMode.name.lowercase(Locale.ROOT),
                PARAM_LATEST_VERSION_CODE to latestVersionCode,
                PARAM_INSTALLED_VERSION_CODE to installedVersionCode,
                PARAM_UI_MODE to uiMode,
            ),
        )
    }

    internal fun trackCtaClick(
        config: PandaUpdateConfig,
        priorityMode: UpdatePriorityMode,
        deliveryMode: UpdateDeliveryMode,
        isRoutedToStore: Boolean,
        uiMode: String,
    ) {
        if (!config.isAnalyticsEnabled) return
        PandaKitAnalytics.track(
            eventName = resolveEventName(config, SUFFIX_CTA_CLICK),
            params = mapOf(
                PARAM_PRIORITY_MODE to priorityMode.name.lowercase(Locale.ROOT),
                PARAM_DELIVERY_MODE to deliveryMode.name.lowercase(Locale.ROOT),
                PARAM_ROUTED_TO_STORE to isRoutedToStore,
                PARAM_UI_MODE to uiMode,
            ),
        )
    }

    internal fun trackCancelClick(
        config: PandaUpdateConfig,
        dismissSource: UpdateDismissSource,
        dismissCount: Int,
        latestVersionCode: Long,
        uiMode: String,
    ) {
        if (!config.isAnalyticsEnabled) return
        PandaKitAnalytics.track(
            eventName = resolveEventName(config, SUFFIX_CANCEL_CLICK),
            params = mapOf(
                PARAM_DISMISS_SOURCE to dismissSource.name.lowercase(Locale.ROOT),
                PARAM_DISMISS_COUNT to dismissCount,
                PARAM_LATEST_VERSION_CODE to latestVersionCode,
                PARAM_UI_MODE to uiMode,
            ),
        )
    }

    internal fun trackSkipped(
        config: PandaUpdateConfig,
        reason: UpdateSkipReason,
    ) {
        if (!config.isAnalyticsEnabled) return
        PandaKitAnalytics.track(
            eventName = resolveEventName(config, SUFFIX_SKIPPED),
            params = mapOf(
                PARAM_REASON to reason.name.lowercase(Locale.ROOT),
            ),
        )
    }

    internal fun trackStoreResult(
        config: PandaUpdateConfig,
        flowType: UpdateStoreFlowType,
        isSuccess: Boolean,
    ) {
        if (!config.isAnalyticsEnabled) return
        PandaKitAnalytics.track(
            eventName = resolveEventName(config, SUFFIX_STORE_RESULT),
            params = mapOf(
                PARAM_FLOW_TYPE to flowType.name.lowercase(Locale.ROOT),
                PARAM_IS_SUCCESS to isSuccess,
            ),
        )
    }

    internal fun trackFlexibleDownloaded(
        config: PandaUpdateConfig,
        latestVersionCode: Long,
    ) {
        if (!config.isAnalyticsEnabled) return
        PandaKitAnalytics.track(
            eventName = resolveEventName(config, SUFFIX_FLEXIBLE_DOWNLOADED),
            params = mapOf(
                PARAM_LATEST_VERSION_CODE to latestVersionCode,
            ),
        )
    }

    internal fun trackFlexibleComplete(
        config: PandaUpdateConfig,
        isSuccess: Boolean,
    ) {
        if (!config.isAnalyticsEnabled) return
        PandaKitAnalytics.track(
            eventName = resolveEventName(config, SUFFIX_FLEXIBLE_COMPLETE),
            params = mapOf(
                PARAM_IS_SUCCESS to isSuccess,
            ),
        )
    }

    internal fun trackVersionSkipped(
        config: PandaUpdateConfig,
        latestVersionCode: Long,
    ) {
        if (!config.isAnalyticsEnabled) return
        PandaKitAnalytics.track(
            eventName = resolveEventName(config, SUFFIX_VERSION_SKIPPED),
            params = mapOf(
                PARAM_LATEST_VERSION_CODE to latestVersionCode,
            ),
        )
    }

    internal fun trackInAppFallback(
        config: PandaUpdateConfig,
        priorityMode: UpdatePriorityMode,
    ) {
        if (!config.isAnalyticsEnabled) return
        PandaKitAnalytics.track(
            eventName = resolveEventName(config, SUFFIX_IN_APP_FALLBACK),
            params = mapOf(
                PARAM_PRIORITY_MODE to priorityMode.name.lowercase(Locale.ROOT),
            ),
        )
    }

    internal fun trackError(
        config: PandaUpdateConfig,
        error: PandaKitError,
    ) {
        if (!config.isAnalyticsEnabled) return
        PandaKitAnalytics.track(
            eventName = resolveEventName(config, SUFFIX_ERROR),
            params = mapOf(
                PARAM_ERROR_CODE to error.code.name.lowercase(Locale.ROOT),
                PARAM_MESSAGE to error.message,
            ),
        )
    }

    internal fun notifyStoreFlowFinished(
        config: PandaUpdateConfig,
        flowType: UpdateStoreFlowType,
        isSuccess: Boolean,
    ) {
        invokeCallbackSafely(callbackName = "onStoreFlowFinished") {
            config.callbacks.onStoreFlowFinished?.invoke(flowType, isSuccess)
        }
        trackStoreResult(
            config = config,
            flowType = flowType,
            isSuccess = isSuccess,
        )
        emitListenerEventSafely(
            config = config,
            event = UpdateEvent.StoreFlowFinished(
                flowType = flowType,
                isSuccess = isSuccess,
            ),
        )
    }

    internal fun invokeCallbackSafely(
        callbackName: String,
        block: () -> Unit,
    ) {
        try {
            block()
        } catch (throwable: Throwable) {
            if (throwable is CancellationException) throw throwable
            PandaKitLog.warn(
                tag = LOG_TAG,
                message = "Host $callbackName callback threw an exception.",
                throwable = throwable,
            )
        }
    }

    internal fun invokeBooleanCallbackSafely(
        callbackName: String,
        block: () -> Boolean,
    ): Boolean = try {
        block()
    } catch (throwable: Throwable) {
        if (throwable is CancellationException) throw throwable
        PandaKitLog.warn(
            tag = LOG_TAG,
            message = "Host $callbackName callback threw an exception; defaulting to false.",
            throwable = throwable,
        )
        false
    }

    internal fun emitListenerEventSafely(
        config: PandaUpdateConfig,
        event: UpdateEvent,
    ) {
        val listener = config.listener ?: return
        try {
            listener.onEvent(event)
        } catch (throwable: Throwable) {
            if (throwable is CancellationException) throw throwable
            PandaKitLog.warn(
                tag = LOG_TAG,
                message = "PandaUpdateListener threw an exception for event $event.",
                throwable = throwable,
            )
        }
    }

    private fun resolveEventName(
        config: PandaUpdateConfig,
        suffix: String,
    ): String {
        val sanitizedPrefix = config.analyticsEventPrefix.trim().ifBlank {
            PandaUpdateConfig.DEFAULT_ANALYTICS_PREFIX
        }
        return "${sanitizedPrefix}_$suffix"
    }
}
