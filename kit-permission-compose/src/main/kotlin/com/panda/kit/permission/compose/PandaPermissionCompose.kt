package com.panda.kit.permission.compose

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.panda.kit.permission.DisclosurePolicy
import com.panda.kit.permission.PandaPermission
import com.panda.kit.permission.PandaPermissionController
import com.panda.kit.permission.PandaPermissionDialogRenderer
import com.panda.kit.permission.PandaPermissionType
import com.panda.kit.permission.PermissionDialogContent
import com.panda.kit.permission.PermissionResult
import com.panda.kit.permission.PermissionStatus
import com.panda.kit.permission.PermissionUiActions
import com.panda.kit.permission.PermissionUiState
import kotlinx.coroutines.flow.StateFlow

public object PandaPermissionCompose {
    public fun setDialogContent(
        controller: PandaPermissionController = PandaPermission,
        content: @Composable (state: PermissionUiState, actions: PermissionUiActions) -> Unit,
    ) {
        controller.setDialogRenderer(
            renderer = object : PandaPermissionDialogRenderer {
                override fun createContentView(
                    activity: Activity,
                    stateFlow: StateFlow<PermissionUiState>,
                    actions: PermissionUiActions,
                ): View = ComposeView(activity).apply {
                    setViewCompositionStrategy(
                        ViewCompositionStrategy.DisposeOnDetachedFromWindow,
                    )
                    setContent {
                        val uiState by stateFlow.collectAsStateWithLifecycle()
                        content(uiState, actions)
                    }
                }
            },
        )
    }

    public fun useDefaultComposeDialog(
        controller: PandaPermissionController = PandaPermission,
    ) {
        setDialogContent(controller = controller) { state, actions ->
            PandaPermissionDialogCard(
                state = state,
                actions = actions,
            )
        }
    }

    public fun clearDialogContent(
        controller: PandaPermissionController = PandaPermission,
    ) {
        controller.setDialogRenderer(renderer = null)
    }
}

@Stable
public class PandaPermissionState internal constructor(
    private val context: Context,
    private val permission: PandaPermissionType,
    private val controller: PandaPermissionController,
    disclosurePolicy: DisclosurePolicy?,
    contentOverride: PermissionDialogContent?,
    onResult: ((PermissionResult) -> Unit)?,
) {
    internal var currentDisclosurePolicy: DisclosurePolicy? = disclosurePolicy
    internal var currentContentOverride: PermissionDialogContent? = contentOverride
    internal var currentOnResult: ((PermissionResult) -> Unit)? = onResult

    public var status: PermissionStatus by mutableStateOf(
        controller.checkStatus(context = context, permission = permission),
    )
        private set

    public val isGranted: Boolean
        get() = status.isGrantedOrPartial

    public val isPartialGrant: Boolean
        get() = status == PermissionStatus.PARTIAL_GRANTED

    public val isPermanentlyDenied: Boolean
        get() = status == PermissionStatus.PERMANENTLY_DENIED

    public fun launchRequest() {
        val activity = context.findActivity() ?: return
        controller.request(
            activity = activity,
            permission = permission,
            disclosurePolicy = currentDisclosurePolicy,
            contentOverride = currentContentOverride,
        ) { result ->
            status = result.status
            currentOnResult?.invoke(result)
        }
    }

    internal fun refresh() {
        status = controller.checkStatus(context = context, permission = permission)
    }
}

@Composable
public fun rememberPandaPermissionState(
    permission: PandaPermissionType,
    disclosurePolicy: DisclosurePolicy? = null,
    contentOverride: PermissionDialogContent? = null,
    controller: PandaPermissionController = PandaPermission,
    onResult: ((PermissionResult) -> Unit)? = null,
): PandaPermissionState {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val state = remember(context, permission, controller) {
        PandaPermissionState(
            context = context,
            permission = permission,
            controller = controller,
            disclosurePolicy = disclosurePolicy,
            contentOverride = contentOverride,
            onResult = onResult,
        )
    }
    state.currentDisclosurePolicy = disclosurePolicy
    state.currentContentOverride = contentOverride
    state.currentOnResult = onResult

    DisposableEffect(lifecycleOwner, permission, controller) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                state.refresh()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    return state
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
