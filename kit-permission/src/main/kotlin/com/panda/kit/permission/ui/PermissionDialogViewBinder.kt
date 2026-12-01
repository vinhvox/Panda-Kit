package com.panda.kit.permission.ui

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.ComponentDialog
import com.panda.kit.core.PandaKitLog
import com.panda.kit.permission.PandaPermissionConfig
import com.panda.kit.permission.PandaPermissionDialogRenderer
import com.panda.kit.permission.PandaPermissionXmlBinder
import com.panda.kit.permission.PermissionDialogContent
import com.panda.kit.permission.PermissionUiActions
import com.panda.kit.permission.PermissionUiState
import com.panda.kit.permission.R
import com.panda.kit.permission.internal.PermissionAnalyticsTracker
import kotlinx.coroutines.flow.StateFlow
import kotlin.coroutines.cancellation.CancellationException

internal object PermissionDialogViewBinder {
    private const val NO_RES_ID: Int = 0
    private const val LOG_TAG: String = "PermissionDialogBinder"

    internal fun bindDialogContent(
        activity: Activity,
        localizedContext: Context,
        dialog: ComponentDialog,
        config: PandaPermissionConfig,
        contentOverride: PermissionDialogContent?,
        stateFlow: StateFlow<PermissionUiState>,
        actions: PermissionUiActions,
        dialogRenderer: PandaPermissionDialogRenderer?,
    ): String {
        if (dialogRenderer != null) {
            val renderedOk = try {
                val renderedView = dialogRenderer.createContentView(
                    activity = activity,
                    stateFlow = stateFlow,
                    actions = actions,
                )
                dialog.setContentView(renderedView)
                true
            } catch (throwable: Throwable) {
                if (throwable is CancellationException) throw throwable
                PandaKitLog.error(
                    tag = LOG_TAG,
                    message = "Custom PandaPermissionDialogRenderer failed; falling back to XML layout.",
                    throwable = throwable,
                )
                false
            }
            if (renderedOk) return PermissionAnalyticsTracker.UI_MODE_COMPOSE_RENDERER
        }

        val customLayoutResId = contentOverride?.customLayoutResId ?: NO_RES_ID
        if (customLayoutResId != NO_RES_ID) {
            val boundCustomXml = bindCustomXmlLayout(
                localizedContext = localizedContext,
                dialog = dialog,
                layoutResId = customLayoutResId,
                xmlBinder = contentOverride?.xmlBinder,
                state = stateFlow.value,
                actions = actions,
            )
            if (boundCustomXml) return PermissionAnalyticsTracker.UI_MODE_CUSTOM_XML
        }

        bindDefaultXmlLayout(
            localizedContext = localizedContext,
            dialog = dialog,
            config = config,
            contentOverride = contentOverride,
            state = stateFlow.value,
            actions = actions,
        )
        return PermissionAnalyticsTracker.UI_MODE_DEFAULT_XML
    }

    @SuppressLint("InflateParams")
    private fun bindCustomXmlLayout(
        localizedContext: Context,
        dialog: ComponentDialog,
        layoutResId: Int,
        xmlBinder: PandaPermissionXmlBinder?,
        state: PermissionUiState,
        actions: PermissionUiActions,
    ): Boolean = try {
        val rootView = LayoutInflater.from(localizedContext).inflate(layoutResId, null, false)
        dialog.setContentView(rootView)
        xmlBinder?.onBind(rootView = rootView, state = state, actions = actions)
        true
    } catch (throwable: Throwable) {
        if (throwable is CancellationException) throw throwable
        PandaKitLog.error(
            tag = LOG_TAG,
            message = "Custom XML layout failed to inflate or bind; falling back to default layout.",
            throwable = throwable,
        )
        false
    }

    @SuppressLint("InflateParams")
    private fun bindDefaultXmlLayout(
        localizedContext: Context,
        dialog: ComponentDialog,
        config: PandaPermissionConfig,
        contentOverride: PermissionDialogContent?,
        state: PermissionUiState,
        actions: PermissionUiActions,
    ) {
        val rootView = LayoutInflater.from(localizedContext)
            .inflate(R.layout.pandakit_dialog_permission, null, false)
        dialog.setContentView(rootView)

        val effectiveStyle = PermissionDialogThemeStyler.resolveEffectiveStyle(
            config = config,
            contentOverride = contentOverride,
        )
        val palette = PermissionDialogThemeStyler.resolvePalette(
            context = localizedContext,
            themeMode = config.themeMode,
            style = effectiveStyle,
        )
        PermissionDialogThemeStyler.applyToDefaultViews(
            context = localizedContext,
            rootView = rootView,
            palette = palette,
        )

        val iconView = rootView.findViewById<ImageView>(R.id.pandakit_perm_iv_icon)
        iconView?.setImageResource(state.iconResId)
        iconView?.contentDescription = state.iconContentDescription

        val badgeView = rootView.findViewById<TextView>(R.id.pandakit_perm_tv_badge)
        if (badgeView != null) {
            badgeView.text = state.badgeText
            badgeView.visibility = if (state.badgeText.isBlank()) View.GONE else View.VISIBLE
        }

        val titleView = rootView.findViewById<TextView>(R.id.pandakit_perm_tv_title)
        titleView?.text = state.title

        val descView = rootView.findViewById<TextView>(R.id.pandakit_perm_tv_description)
        if (descView != null) {
            descView.text = state.description
            descView.visibility = if (state.description.isBlank()) View.GONE else View.VISIBLE
        }

        bindStepsBox(
            localizedContext = localizedContext,
            rootView = rootView,
            state = state,
            palette = palette,
        )

        val confirmBtn = rootView.findViewById<TextView>(R.id.pandakit_perm_btn_confirm)
        confirmBtn?.text = state.confirmButtonText
        confirmBtn?.setOnClickListener { actions.onConfirmClick() }

        val cancelBtn = rootView.findViewById<TextView>(R.id.pandakit_perm_btn_cancel)
        if (cancelBtn != null) {
            if (state.cancelButtonText.isBlank() && !state.isCancelable) {
                cancelBtn.visibility = View.GONE
            } else {
                cancelBtn.visibility = View.VISIBLE
                cancelBtn.text = state.cancelButtonText
                cancelBtn.setOnClickListener { actions.onCancelClick() }
            }
        }
    }

    private fun bindStepsBox(
        localizedContext: Context,
        rootView: View,
        state: PermissionUiState,
        palette: PermissionDialogPalette,
    ) {
        val stepsBox = rootView.findViewById<LinearLayout>(R.id.pandakit_perm_ll_steps_box) ?: return
        val stepsHeader = rootView.findViewById<TextView>(R.id.pandakit_perm_tv_steps_header)
        val stepsContainer = rootView.findViewById<LinearLayout>(R.id.pandakit_perm_ll_steps_items) ?: return

        if (state.stepItems.isEmpty()) {
            stepsBox.visibility = View.GONE
            return
        }

        stepsBox.visibility = View.VISIBLE
        if (stepsHeader != null) {
            stepsHeader.text = state.stepsHeaderText
            stepsHeader.visibility = if (state.stepsHeaderText.isBlank()) View.GONE else View.VISIBLE
        }

        stepsContainer.removeAllViews()
        val itemSpacingPx = localizedContext.resources.getDimensionPixelSize(R.dimen.pandakit_perm_step_item_spacing)
        state.stepItems.forEachIndexed { index, stepText ->
            val itemView = TextView(localizedContext).apply {
                text = "${index + 1}. $stepText"
                textSize = 13f
                setTextColor(palette.stepsTextColor)
                setLineSpacing(2f, 1.0f)
                if (index > 0) {
                    setPadding(0, itemSpacingPx, 0, 0)
                }
            }
            stepsContainer.addView(itemView)
        }
    }
}
