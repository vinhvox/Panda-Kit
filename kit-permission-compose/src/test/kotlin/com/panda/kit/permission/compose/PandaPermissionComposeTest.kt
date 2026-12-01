package com.panda.kit.permission.compose

import android.app.Activity
import android.content.Context
import com.panda.kit.core.PandaKitResult
import com.panda.kit.permission.DisclosurePolicy
import com.panda.kit.permission.MultiPermissionResult
import com.panda.kit.permission.PandaPermissionConfig
import com.panda.kit.permission.PandaPermissionController
import com.panda.kit.permission.PandaPermissionDialogRenderer
import com.panda.kit.permission.PandaPermissionType
import com.panda.kit.permission.PermissionDialogContent
import com.panda.kit.permission.PermissionResult
import com.panda.kit.permission.PermissionStatus
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class PandaPermissionComposeTest {
    @Test
    fun `useDefaultComposeDialog sets renderer and clearDialogContent clears it to null`() {
        val fakeController = FakePermissionController()

        PandaPermissionCompose.useDefaultComposeDialog(controller = fakeController)
        assertNotNull(fakeController.assignedRenderer)

        PandaPermissionCompose.clearDialogContent(controller = fakeController)
        assertNull(fakeController.assignedRenderer)
    }

    private class FakePermissionController : PandaPermissionController {
        var assignedRenderer: PandaPermissionDialogRenderer? = null

        override fun configure(
            context: Context,
            config: PandaPermissionConfig,
        ) = Unit

        override fun setDialogRenderer(
            renderer: PandaPermissionDialogRenderer?,
        ) {
            assignedRenderer = renderer
        }

        override fun checkStatus(
            context: Context,
            permission: PandaPermissionType,
        ): PermissionStatus = PermissionStatus.DENIED

        override fun request(
            activity: Activity,
            permission: PandaPermissionType,
            disclosurePolicy: DisclosurePolicy?,
            contentOverride: PermissionDialogContent?,
            onResult: (PermissionResult) -> Unit,
        ) = Unit

        override suspend fun requestSuspend(
            activity: Activity,
            permission: PandaPermissionType,
            disclosurePolicy: DisclosurePolicy?,
            contentOverride: PermissionDialogContent?,
        ): PermissionResult = PermissionResult(
            permission = permission,
            status = PermissionStatus.DENIED,
        )

        override fun requestMultiple(
            activity: Activity,
            permissions: List<PandaPermissionType>,
            disclosurePolicy: DisclosurePolicy?,
            contentOverride: PermissionDialogContent?,
            onResult: (MultiPermissionResult) -> Unit,
        ) = Unit

        override fun openSettings(
            context: Context,
            permission: PandaPermissionType,
        ): PandaKitResult<Unit> = PandaKitResult.Success(Unit)

        override fun resetState(context: Context) = Unit
    }
}
