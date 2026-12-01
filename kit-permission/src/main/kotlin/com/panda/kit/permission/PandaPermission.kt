package com.panda.kit.permission

import android.app.Activity
import android.content.Context
import androidx.annotation.Keep
import com.panda.kit.core.PandaKitResult
import com.panda.kit.permission.internal.PermissionAnalyticsTracker
import com.panda.kit.permission.internal.PermissionRequestCoordinator
import com.panda.kit.permission.internal.PermissionSettingsRouter
import com.panda.kit.permission.internal.PermissionStatusChecker
import com.panda.kit.permission.internal.PermissionStore
import com.panda.kit.permission.ui.PandaPermissionDialogController

@Keep
public object PandaPermission : PandaPermissionController {
    private val store: PermissionStore = PermissionStore()
    private val dialogController: PandaPermissionDialogController = PandaPermissionDialogController()
    private val settingsRouter: PermissionSettingsRouter = PermissionSettingsRouter()
    private val requestCoordinator: PermissionRequestCoordinator = PermissionRequestCoordinator(
        store = store,
        dialogController = dialogController,
        settingsRouter = settingsRouter,
    )

    public override fun configure(
        context: Context,
        config: PandaPermissionConfig,
    ) {
        store.init(context)
        store.updateConfig(config)
    }

    public override fun setDialogRenderer(
        renderer: PandaPermissionDialogRenderer?,
    ) {
        store.setDialogRenderer(renderer)
    }

    public override fun checkStatus(
        context: Context,
        permission: PandaPermissionType,
    ): PermissionStatus {
        store.init(context)
        return PermissionStatusChecker.checkStatus(
            context = context,
            permission = permission,
            store = store,
        )
    }

    public override fun request(
        activity: Activity,
        permission: PandaPermissionType,
        disclosurePolicy: DisclosurePolicy?,
        contentOverride: PermissionDialogContent?,
        onResult: (PermissionResult) -> Unit,
    ) {
        requestCoordinator.request(
            activity = activity,
            permission = permission,
            disclosurePolicy = disclosurePolicy,
            contentOverride = contentOverride,
            onResult = onResult,
        )
    }

    public override suspend fun requestSuspend(
        activity: Activity,
        permission: PandaPermissionType,
        disclosurePolicy: DisclosurePolicy?,
        contentOverride: PermissionDialogContent?,
    ): PermissionResult = requestCoordinator.requestSuspend(
        activity = activity,
        permission = permission,
        disclosurePolicy = disclosurePolicy,
        contentOverride = contentOverride,
    )

    public override fun requestMultiple(
        activity: Activity,
        permissions: List<PandaPermissionType>,
        disclosurePolicy: DisclosurePolicy?,
        contentOverride: PermissionDialogContent?,
        onResult: (MultiPermissionResult) -> Unit,
    ) {
        requestCoordinator.requestMultiple(
            activity = activity,
            permissions = permissions,
            disclosurePolicy = disclosurePolicy,
            contentOverride = contentOverride,
            onResult = onResult,
        )
    }

    public override fun openSettings(
        context: Context,
        permission: PandaPermissionType,
    ): PandaKitResult<Unit> {
        store.init(context)
        val config = store.readConfig()
        val result = settingsRouter.openSettings(
            context = context,
            permission = permission,
            config = config,
        )
        when (result) {
            is PandaKitResult.Success -> PermissionAnalyticsTracker.trackSettingsOpened(
                config = config,
                permission = permission,
            )
            is PandaKitResult.Failure -> {
                PermissionAnalyticsTracker.trackError(
                    config = config,
                    error = result.error,
                )
                PermissionAnalyticsTracker.emitListenerEventSafely(
                    config = config,
                    event = PermissionEvent.Error(result.error),
                )
            }
        }
        return result
    }

    public override fun resetState(context: Context) {
        requestCoordinator.cancelActiveFlows()
        dialogController.dismissActiveDialog()
        settingsRouter.cancelAutoReturn()
        store.reset(context)
    }
}
