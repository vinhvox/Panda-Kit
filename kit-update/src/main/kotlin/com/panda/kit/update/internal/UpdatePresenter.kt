package com.panda.kit.update.internal

import android.app.Activity
import android.content.Context
import com.panda.kit.core.PandaKitResult
import com.panda.kit.core.map
import com.panda.kit.update.PandaUpdateConfig
import com.panda.kit.update.UpdateDeliveryMode
import com.panda.kit.update.UpdateDialogContent
import com.panda.kit.update.UpdateEvent
import com.panda.kit.update.UpdatePolicy
import com.panda.kit.update.UpdatePriorityMode
import com.panda.kit.update.UpdateRequirement
import com.panda.kit.update.UpdateStoreFlowType
import com.panda.kit.update.ui.PandaUpdateDialogController
import java.lang.ref.WeakReference

/** Routes an eligible update to the configured delivery mode. */
internal class UpdatePresenter(
    private val store: UpdateStore,
    private val playStoreUpdateLauncher: PlayStoreUpdateLauncher,
    private val dialogController: PandaUpdateDialogController,
    private val onFlexibleUpdateDownloaded: (Context, PandaUpdateConfig, Long) -> Unit,
) {
    internal fun present(
        activity: Activity,
        config: PandaUpdateConfig,
        policy: UpdatePolicy,
        requirement: UpdateRequirement.Required,
        installedVersionCode: Long,
        contentOverride: UpdateDialogContent?,
        onUpdateClicked: ((priorityMode: UpdatePriorityMode) -> Unit)?,
        onCancelled: (() -> Unit)?,
    ): PandaKitResult<Boolean> {
        val effectiveDeliveryMode = policy.deliveryMode ?: config.deliveryMode

        return when (effectiveDeliveryMode) {
            UpdateDeliveryMode.PLAY_STORE_DIRECT -> {
                store.recordShown(
                    nowMillis = System.currentTimeMillis(),
                    context = activity,
                )
                val openResult = playStoreUpdateLauncher.openStoreDestination(
                    context = activity,
                    config = config,
                    policy = policy,
                )
                openResult.errorOrNull()?.let { storeError ->
                    UpdateAnalyticsTracker.trackError(
                        config = config,
                        error = storeError,
                    )
                    UpdateAnalyticsTracker.emitListenerEventSafely(
                        config = config,
                        event = UpdateEvent.Error(error = storeError),
                    )
                }
                UpdateAnalyticsTracker.notifyStoreFlowFinished(
                    config = config,
                    flowType = UpdateStoreFlowType.PLAY_STORE_LISTING,
                    isSuccess = openResult.isSuccess,
                )
                openResult.map { true }
            }

            UpdateDeliveryMode.PLAY_IN_APP_THEN_CUSTOM_DIALOG -> {
                val applicationContext = activity.applicationContext ?: activity
                val activityRef = WeakReference(activity)
                playStoreUpdateLauncher.launchPlayInAppUpdate(
                    activity = activity,
                    priorityMode = requirement.priorityMode,
                    config = config,
                    policy = policy,
                    onFallbackRequired = {
                        UpdateAnalyticsTracker.trackInAppFallback(
                            config = config,
                            priorityMode = requirement.priorityMode,
                        )
                        val activeActivity = activityRef.get()
                        if (activeActivity != null && !activeActivity.isFinishing && !activeActivity.isDestroyed) {
                            dialogController.show(
                                activity = activeActivity,
                                config = config,
                                policy = policy,
                                priorityMode = requirement.priorityMode,
                                installedVersionCode = installedVersionCode,
                                targetVersionCode = requirement.targetVersionCode,
                                contentOverride = contentOverride,
                                onUpdateClicked = onUpdateClicked,
                                onCancelled = onCancelled,
                            )
                        }
                    },
                    onFlexibleDownloaded = {
                        onFlexibleUpdateDownloaded(
                            applicationContext,
                            config,
                            requirement.targetVersionCode,
                        )
                    },
                    onStoreFlowFinished = { flowType, isSuccess ->
                        if (isSuccess) {
                            store.recordShown(
                                nowMillis = System.currentTimeMillis(),
                                context = applicationContext,
                            )
                        }
                        UpdateAnalyticsTracker.notifyStoreFlowFinished(
                            config = config,
                            flowType = flowType,
                            isSuccess = isSuccess,
                        )
                    },
                )
                PandaKitResult.Success(true)
            }

            UpdateDeliveryMode.CUSTOM_DIALOG_THEN_STORE,
            UpdateDeliveryMode.CALLBACK_ONLY,
            -> {
                dialogController.show(
                    activity = activity,
                    config = config,
                    policy = policy,
                    priorityMode = requirement.priorityMode,
                    installedVersionCode = installedVersionCode,
                    targetVersionCode = requirement.targetVersionCode,
                    contentOverride = contentOverride,
                    onUpdateClicked = onUpdateClicked,
                    onCancelled = onCancelled,
                )
            }
        }
    }
}
