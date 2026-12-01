package com.panda.kit.permission

import android.app.Activity
import android.content.Context
import com.panda.kit.core.PandaKitResult

public interface PandaPermissionController {
    public fun configure(
        context: Context,
        config: PandaPermissionConfig,
    )

    public fun configure(
        context: Context,
        block: PandaPermissionConfig.Builder.() -> Unit,
    ) {
        configure(context = context, config = pandaPermissionConfig(block))
    }

    public fun setDialogRenderer(
        renderer: PandaPermissionDialogRenderer?,
    )

    public fun checkStatus(
        context: Context,
        permission: PandaPermissionType,
    ): PermissionStatus

    public fun isGranted(
        context: Context,
        permission: PandaPermissionType,
    ): Boolean = checkStatus(context = context, permission = permission).isGrantedOrPartial

    public fun request(
        activity: Activity,
        permission: PandaPermissionType,
        disclosurePolicy: DisclosurePolicy? = null,
        contentOverride: PermissionDialogContent? = null,
        onResult: (PermissionResult) -> Unit,
    )

    public suspend fun requestSuspend(
        activity: Activity,
        permission: PandaPermissionType,
        disclosurePolicy: DisclosurePolicy? = null,
        contentOverride: PermissionDialogContent? = null,
    ): PermissionResult

    public fun requestMultiple(
        activity: Activity,
        permissions: List<PandaPermissionType>,
        disclosurePolicy: DisclosurePolicy? = null,
        contentOverride: PermissionDialogContent? = null,
        onResult: (MultiPermissionResult) -> Unit,
    )

    public fun openSettings(
        context: Context,
        permission: PandaPermissionType,
    ): PandaKitResult<Unit>

    public fun resetState(
        context: Context,
    )
}
