package com.panda.kit.update.ui

import android.app.Activity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.ComponentDialog
import com.panda.kit.core.PandaKit
import com.panda.kit.core.PandaKitLog
import com.panda.kit.update.PandaUpdateConfig
import com.panda.kit.update.PandaUpdateDialogRenderer
import com.panda.kit.update.PandaUpdateStyle
import com.panda.kit.update.PandaUpdateXmlBinder
import com.panda.kit.update.R
import com.panda.kit.update.UpdateDialogContent
import com.panda.kit.update.UpdateUiActions
import com.panda.kit.update.UpdateUiState
import com.panda.kit.update.internal.UpdateAnalyticsTracker
import kotlinx.coroutines.flow.StateFlow
import kotlin.coroutines.cancellation.CancellationException

internal class BoundUpdateDialogSession(
    val uiMode: String,
    val onStateChanged: (UpdateUiState) -> Unit,
    val onDismissCleanup: () -> Unit,
)

internal object UpdateDialogViewBinder {
    private const val LOG_TAG: String = "PandaUpdateDialog"

    internal fun bindDialogContent(
        activity: Activity,
        dialog: ComponentDialog,
        config: PandaUpdateConfig,
        contentOverride: UpdateDialogContent?,
        stateFlow: StateFlow<UpdateUiState>,
        actions: UpdateUiActions,
        dialogRenderer: PandaUpdateDialogRenderer?,
    ): BoundUpdateDialogSession {
        if (dialogRenderer != null) {
            val customRendererSession = try {
                val renderedView = dialogRenderer.createContentView(
                    activity = activity,
                    stateFlow = stateFlow,
                    actions = actions,
                )
                dialog.setContentView(renderedView)
                BoundUpdateDialogSession(
                    uiMode = UpdateAnalyticsTracker.UI_MODE_COMPOSE_RENDERER,
                    onStateChanged = {},
                    onDismissCleanup = {},
                )
            } catch (throwable: Throwable) {
                if (throwable is CancellationException) throw throwable
                PandaKitLog.error(
                    tag = LOG_TAG,
                    message = "Custom PandaUpdateDialogRenderer failed; falling back to XML layout.",
                    throwable = throwable,
                )
                null
            }
            if (customRendererSession != null) {
                return customRendererSession
            }
        }

        val resolvedCustomLayoutResId = when {
            contentOverride != null && contentOverride.customLayoutResId != 0 -> contentOverride.customLayoutResId
            config.defaultContent.customLayoutResId != 0 -> config.defaultContent.customLayoutResId
            else -> config.customDialogLayoutResId
        }
        if (resolvedCustomLayoutResId != 0) {
            val resolvedXmlBinder = contentOverride?.xmlBinder
                ?: config.defaultContent.xmlBinder
                ?: config.xmlBinder
            val customXmlSession = bindCustomXmlLayout(
                dialog = dialog,
                layoutResId = resolvedCustomLayoutResId,
                xmlBinder = resolvedXmlBinder,
                initialState = stateFlow.value,
                actions = actions,
            )
            if (customXmlSession != null) {
                return customXmlSession
            }
        }

        return bindDefaultXmlLayout(
            activity = activity,
            dialog = dialog,
            config = config,
            contentOverride = contentOverride,
            initialState = stateFlow.value,
            actions = actions,
        )
    }

    private fun bindCustomXmlLayout(
        dialog: ComponentDialog,
        layoutResId: Int,
        xmlBinder: PandaUpdateXmlBinder?,
        initialState: UpdateUiState,
        actions: UpdateUiActions,
    ): BoundUpdateDialogSession? {
        val rootView = try {
            val inflatedView = dialog.layoutInflater.inflate(layoutResId, null, false)
            dialog.setContentView(inflatedView)
            inflatedView
        } catch (throwable: Throwable) {
            if (throwable is CancellationException) throw throwable
            PandaKitLog.error(
                tag = LOG_TAG,
                message = "Failed to inflate custom Update XML layout ($layoutResId); falling back to default XML.",
                throwable = throwable,
            )
            return null
        }

        val optionalLogoFrame = rootView.findViewById<View>(R.id.pandakit_fl_update_logo_frame)
        val optionalLogoImage = rootView.findViewById<ImageView>(R.id.pandakit_iv_update_logo)
        val optionalBadge = rootView.findViewById<TextView>(R.id.pandakit_tv_update_badge)
        val optionalVersion = rootView.findViewById<TextView>(R.id.pandakit_tv_update_version)
        val optionalTitle = rootView.findViewById<TextView>(R.id.pandakit_tv_update_title)
        val optionalDescription = rootView.findViewById<TextView>(R.id.pandakit_tv_update_description)
        val optionalWhatsNewBox = rootView.findViewById<View>(R.id.pandakit_ll_update_whats_new_box)
        val optionalWhatsNewHeader = rootView.findViewById<TextView>(R.id.pandakit_tv_update_whats_new_header)
        val optionalWhatsNewText = rootView.findViewById<TextView>(R.id.pandakit_tv_update_whats_new)
        val optionalSubmitView = rootView.findViewById<View>(R.id.pandakit_btn_update_submit)
        val optionalCancelView = rootView.findViewById<View>(R.id.pandakit_btn_update_cancel)

        optionalSubmitView?.setOnClickListener { actions.onUpdateClick() }
        optionalCancelView?.setOnClickListener { actions.onCancelClick() }

        fun applyCustomState(currentState: UpdateUiState) {
            optionalLogoImage?.let { imageView ->
                if (currentState.logoDrawable != null) {
                    imageView.setImageDrawable(currentState.logoDrawable)
                    optionalLogoFrame?.visibility = View.VISIBLE
                } else {
                    optionalLogoFrame?.visibility = View.GONE
                }
            }
            optionalBadge?.let { badgeView ->
                badgeView.text = currentState.badgeText
                badgeView.visibility = if (currentState.badgeText.isNotBlank()) View.VISIBLE else View.GONE
            }
            optionalVersion?.let { versionView ->
                versionView.text = currentState.versionLabel
                versionView.visibility = if (currentState.versionLabel.isNotBlank()) View.VISIBLE else View.GONE
            }
            optionalTitle?.text = currentState.title
            optionalDescription?.text = currentState.description

            optionalWhatsNewHeader?.let { headerView ->
                headerView.text = currentState.whatsNewHeaderText
                headerView.visibility = if (currentState.whatsNewHeaderText.isNotBlank()) View.VISIBLE else View.GONE
            }
            val formattedBullets = UpdateDialogThemeStyler.formatWhatsNewBullets(currentState.whatsNewItems)
            optionalWhatsNewText?.text = formattedBullets
            optionalWhatsNewBox?.visibility = if (formattedBullets.isNotBlank()) View.VISIBLE else View.GONE

            (optionalSubmitView as? TextView)?.text = currentState.updateButtonText
            optionalCancelView?.let { cancelView ->
                (cancelView as? TextView)?.text = currentState.laterButtonText
                cancelView.visibility = if (currentState.isCancelable) View.VISIBLE else View.GONE
            }

            invokeXmlBinderSafely(
                xmlBinder = xmlBinder,
                rootView = rootView,
                state = currentState,
                actions = actions,
            )
        }

        applyCustomState(initialState)

        return BoundUpdateDialogSession(
            uiMode = UpdateAnalyticsTracker.UI_MODE_CUSTOM_XML,
            onStateChanged = ::applyCustomState,
            onDismissCleanup = {},
        )
    }

    private fun bindDefaultXmlLayout(
        activity: Activity,
        dialog: ComponentDialog,
        config: PandaUpdateConfig,
        contentOverride: UpdateDialogContent?,
        initialState: UpdateUiState,
        actions: UpdateUiActions,
    ): BoundUpdateDialogSession {
        val rootView = dialog.layoutInflater.inflate(R.layout.pandakit_dialog_update_app, null, false)
        dialog.setContentView(rootView)

        val cardContainer = rootView.findViewById<LinearLayout>(R.id.pandakit_card_update_container)
        val logoFrame = rootView.findViewById<FrameLayout>(R.id.pandakit_fl_update_logo_frame)
        val logoImageView = rootView.findViewById<ImageView>(R.id.pandakit_iv_update_logo)
        val badgeTextView = rootView.findViewById<TextView>(R.id.pandakit_tv_update_badge)
        val versionTextView = rootView.findViewById<TextView>(R.id.pandakit_tv_update_version)
        val titleTextView = rootView.findViewById<TextView>(R.id.pandakit_tv_update_title)
        val descriptionTextView = rootView.findViewById<TextView>(R.id.pandakit_tv_update_description)
        val whatsNewBox = rootView.findViewById<LinearLayout>(R.id.pandakit_ll_update_whats_new_box)
        val whatsNewHeaderTextView = rootView.findViewById<TextView>(R.id.pandakit_tv_update_whats_new_header)
        val whatsNewTextView = rootView.findViewById<TextView>(R.id.pandakit_tv_update_whats_new)
        val submitButton = rootView.findViewById<TextView>(R.id.pandakit_btn_update_submit)
        val cancelButton = rootView.findViewById<TextView>(R.id.pandakit_btn_update_cancel)

        val basePalette = UpdateDialogThemeStyler.resolvePalette(
            activity = activity,
            themeMode = config.themeMode,
            priorityMode = initialState.priorityMode,
        )
        val baseWithBrand = UpdateDialogThemeStyler.mergeStyles(
            baseStyle = PandaUpdateStyle(),
            overrideStyle = PandaKit.sharedConfig.brandColor?.let(PandaUpdateStyle::brand),
        )
        val styleWithConfig = UpdateDialogThemeStyler.mergeStyles(
            baseStyle = baseWithBrand,
            overrideStyle = config.style,
        )
        val styleWithDefaultContent = UpdateDialogThemeStyler.mergeStyles(
            baseStyle = styleWithConfig,
            overrideStyle = config.defaultContent.styleOverride,
        )
        val finalMergedStyle = UpdateDialogThemeStyler.mergeStyles(
            baseStyle = styleWithDefaultContent,
            overrideStyle = contentOverride?.styleOverride,
        )
        val palette = UpdateDialogThemeStyler.applyStyleOverlay(
            basePalette = basePalette,
            style = finalMergedStyle,
        )

        UpdateDialogThemeStyler.applyDialogPalette(
            activity = activity,
            palette = palette,
            cardContainer = cardContainer,
            logoFrame = logoFrame,
            badgeTextView = badgeTextView,
            versionTextView = versionTextView,
            titleTextView = titleTextView,
            descriptionTextView = descriptionTextView,
            whatsNewBox = whatsNewBox,
            whatsNewHeaderTextView = whatsNewHeaderTextView,
            whatsNewTextView = whatsNewTextView,
            submitButton = submitButton,
            cancelButton = cancelButton,
        )

        fun applyDefaultState(currentState: UpdateUiState) {
            if (currentState.logoDrawable != null) {
                logoImageView.setImageDrawable(currentState.logoDrawable)
                logoFrame.visibility = View.VISIBLE
            } else {
                logoFrame.visibility = View.GONE
            }

            badgeTextView.text = currentState.badgeText
            badgeTextView.visibility = if (currentState.badgeText.isNotBlank()) View.VISIBLE else View.GONE

            versionTextView.text = currentState.versionLabel
            versionTextView.visibility = if (currentState.versionLabel.isNotBlank()) View.VISIBLE else View.GONE

            titleTextView.text = currentState.title
            descriptionTextView.text = currentState.description

            whatsNewHeaderTextView?.let { headerView ->
                headerView.text = currentState.whatsNewHeaderText
                headerView.visibility = if (currentState.whatsNewHeaderText.isNotBlank()) View.VISIBLE else View.GONE
            }
            val formattedBullets = UpdateDialogThemeStyler.formatWhatsNewBullets(currentState.whatsNewItems)
            whatsNewTextView.text = formattedBullets
            whatsNewBox.visibility = if (formattedBullets.isNotBlank()) View.VISIBLE else View.GONE

            submitButton.text = currentState.updateButtonText
            cancelButton.text = currentState.laterButtonText
            cancelButton.visibility = if (currentState.isCancelable) View.VISIBLE else View.GONE
        }

        applyDefaultState(initialState)

        submitButton.setOnClickListener { actions.onUpdateClick() }
        cancelButton.setOnClickListener { actions.onCancelClick() }

        return BoundUpdateDialogSession(
            uiMode = UpdateAnalyticsTracker.UI_MODE_DEFAULT_XML,
            onStateChanged = ::applyDefaultState,
            onDismissCleanup = {},
        )
    }

    private fun invokeXmlBinderSafely(
        xmlBinder: PandaUpdateXmlBinder?,
        rootView: View,
        state: UpdateUiState,
        actions: UpdateUiActions,
    ) {
        if (xmlBinder == null) return
        try {
            xmlBinder.onBind(rootView = rootView, state = state, actions = actions)
        } catch (throwable: Throwable) {
            if (throwable is CancellationException) throw throwable
            PandaKitLog.warn(
                tag = LOG_TAG,
                message = "Custom PandaUpdateXmlBinder threw an exception.",
                throwable = throwable,
            )
        }
    }
}
