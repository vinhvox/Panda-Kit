package com.panda.kit.update

import android.app.Activity
import android.content.Context
import com.panda.kit.core.PandaKitError
import com.panda.kit.core.PandaKitResult
import com.panda.kit.core.map
import com.panda.kit.update.internal.UpdateActivityLifecycleBinder
import kotlin.coroutines.cancellation.CancellationException

public interface PandaUpdateController {
    public fun configure(
        context: Context,
        config: PandaUpdateConfig,
    )

    public fun configure(
        context: Context,
        block: PandaUpdateConfig.Builder.() -> Unit,
    ): Unit = configure(context = context, config = pandaUpdateConfig(block))

    public fun setDialogRenderer(
        renderer: PandaUpdateDialogRenderer?,
    )

    public fun applyRemoteConfig(
        context: Context,
        remoteConfigJson: String,
    ): PandaKitResult<UpdatePolicy>

    public fun syncRemoteConfig(
        context: Context,
        key: String = PandaUpdateConfig.DEFAULT_REMOTE_CONFIG_KEY,
        fetchString: (String) -> String?,
    ): PandaKitResult<UpdatePolicy?> {
        val rawJson = try {
            fetchString(key)
        } catch (throwable: Throwable) {
            if (throwable is CancellationException) throw throwable
            return PandaKitResult.Failure(
                PandaKitError(
                    code = PandaKitError.Code.UNKNOWN,
                    message = throwable.message ?: throwable::class.java.simpleName,
                    cause = throwable,
                ),
            )
        }
        if (rawJson.isNullOrBlank()) {
            return PandaKitResult.Success(null)
        }
        return applyRemoteConfig(context = context, remoteConfigJson = rawJson).map { policy -> policy }
    }

    public fun bindTo(activity: Activity): Unit =
        UpdateActivityLifecycleBinder.bind(controller = this, activity = activity)

    public fun setPolicy(
        context: Context,
        policy: UpdatePolicy,
    )

    public fun evaluateEligibility(
        context: Context,
        installedVersionCodeOverride: Long? = null,
    ): UpdateEvaluation

    public fun checkAndShow(
        activity: Activity,
        contentOverride: UpdateDialogContent? = null,
        onUpdateClicked: ((priorityMode: UpdatePriorityMode) -> Unit)? = null,
        onCancelled: (() -> Unit)? = null,
    ): PandaKitResult<Boolean>

    public fun showDialog(
        activity: Activity,
        priorityMode: UpdatePriorityMode = UpdatePriorityMode.FLEXIBLE,
        contentOverride: UpdateDialogContent? = null,
        onUpdateClicked: ((priorityMode: UpdatePriorityMode) -> Unit)? = null,
        onCancelled: (() -> Unit)? = null,
    ): PandaKitResult<Boolean>

    public fun resumePendingUpdateIfNeeded(
        activity: Activity,
    ): PandaKitResult<Boolean>

    public fun completeFlexibleUpdate(
        context: Context,
    ): PandaKitResult<Unit>

    public fun openPlayStoreListing(
        context: Context,
    ): PandaKitResult<Unit>

    public fun skipCurrentLatestVersion(
        context: Context,
    )

    public fun setEnabled(
        context: Context,
        isEnabled: Boolean,
    )

    public fun readStatus(
        context: Context,
    ): UpdateStatusSnapshot

    public fun resetState(
        context: Context,
    )
}
