package com.panda.kit.feedback.ui

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.graphics.Typeface
import android.text.Editable
import android.text.InputFilter
import android.text.TextWatcher
import android.util.TypedValue
import android.view.LayoutInflater
import android.view.View
import android.widget.CompoundButton
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.ComponentDialog
import com.panda.kit.core.PandaKitLog
import com.panda.kit.feedback.FeedbackDialogContent
import com.panda.kit.feedback.FeedbackReasonChipUiModel
import com.panda.kit.feedback.FeedbackUiActions
import com.panda.kit.feedback.FeedbackUiState
import com.panda.kit.feedback.PandaFeedbackConfig
import com.panda.kit.feedback.PandaFeedbackDialogRenderer
import com.panda.kit.feedback.PandaFeedbackXmlBinder
import com.panda.kit.feedback.R
import com.panda.kit.feedback.internal.FeedbackAnalyticsTracker
import kotlinx.coroutines.flow.StateFlow
import kotlin.coroutines.cancellation.CancellationException

internal class BoundFeedbackDialogSession(
    val uiMode: String,
    val onStateChanged: (FeedbackUiState) -> Unit,
    val onDismissCleanup: () -> Unit,
)

internal object FeedbackDialogViewBinder {
    private const val NO_RES_ID: Int = 0
    private const val LOG_TAG: String = "PandaFeedbackDialog"
    private const val CHIP_TEXT_SIZE_SP: Float = 13f
    private const val CHIPS_PER_ROW_FALLBACK: Int = 2

    internal fun bindDialogContent(
        activity: Activity,
        localizedContext: Context,
        dialog: ComponentDialog,
        config: PandaFeedbackConfig,
        contentOverride: FeedbackDialogContent?,
        stateFlow: StateFlow<FeedbackUiState>,
        actions: FeedbackUiActions,
        dialogRenderer: PandaFeedbackDialogRenderer?,
    ): BoundFeedbackDialogSession {
        if (dialogRenderer != null) {
            val rendererSession = try {
                val renderedView = dialogRenderer.createContentView(
                    activity = activity,
                    stateFlow = stateFlow,
                    actions = actions,
                )
                dialog.setContentView(renderedView)
                BoundFeedbackDialogSession(
                    uiMode = FeedbackAnalyticsTracker.UI_MODE_COMPOSE_RENDERER,
                    onStateChanged = {},
                    onDismissCleanup = {},
                )
            } catch (throwable: Throwable) {
                if (throwable is CancellationException) throw throwable
                PandaKitLog.error(
                    tag = LOG_TAG,
                    message = "Custom PandaFeedbackDialogRenderer failed; falling back to XML layout.",
                    throwable = throwable,
                )
                null
            }
            if (rendererSession != null) {
                return rendererSession
            }
        }

        val resolvedCustomLayoutResId = when {
            contentOverride != null && contentOverride.customLayoutResId != NO_RES_ID ->
                contentOverride.customLayoutResId
            config.defaultContent.customLayoutResId != NO_RES_ID -> config.defaultContent.customLayoutResId
            else -> config.customDialogLayoutResId
        }
        if (resolvedCustomLayoutResId != NO_RES_ID) {
            val resolvedXmlBinder = contentOverride?.xmlBinder
                ?: config.defaultContent.xmlBinder
                ?: config.xmlBinder
            val customXmlSession = bindCustomXmlLayout(
                localizedContext = localizedContext,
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
            localizedContext = localizedContext,
            dialog = dialog,
            config = config,
            contentOverride = contentOverride,
            initialState = stateFlow.value,
            actions = actions,
        )
    }

    @SuppressLint("InflateParams")
    private fun bindCustomXmlLayout(
        localizedContext: Context,
        dialog: ComponentDialog,
        layoutResId: Int,
        xmlBinder: PandaFeedbackXmlBinder?,
        initialState: FeedbackUiState,
        actions: FeedbackUiActions,
    ): BoundFeedbackDialogSession? {
        return try {
            val customRoot = LayoutInflater.from(localizedContext).inflate(layoutResId, null)
            dialog.setContentView(customRoot)
            xmlBinder?.onBind(rootView = customRoot, state = initialState, actions = actions)
            BoundFeedbackDialogSession(
                uiMode = FeedbackAnalyticsTracker.UI_MODE_CUSTOM_XML,
                onStateChanged = { updatedState ->
                    xmlBinder?.onBind(rootView = customRoot, state = updatedState, actions = actions)
                },
                onDismissCleanup = {},
            )
        } catch (throwable: Throwable) {
            if (throwable is CancellationException) throw throwable
            PandaKitLog.error(
                tag = LOG_TAG,
                message = "Failed to inflate or bind custom feedback XML layout; falling back to default XML.",
                throwable = throwable,
            )
            null
        }
    }

    @SuppressLint("InflateParams")
    private fun bindDefaultXmlLayout(
        activity: Activity,
        localizedContext: Context,
        dialog: ComponentDialog,
        config: PandaFeedbackConfig,
        contentOverride: FeedbackDialogContent?,
        initialState: FeedbackUiState,
        actions: FeedbackUiActions,
    ): BoundFeedbackDialogSession {
        val rootView = LayoutInflater.from(localizedContext)
            .inflate(R.layout.pandakit_dialog_feedback, null)
        dialog.setContentView(rootView)

        val cardContainer = rootView.findViewById<LinearLayout>(R.id.pandakit_feedback_card_container)
        val dragHandleView = rootView.findViewById<View>(R.id.pandakit_feedback_drag_handle)
        val iconFrame = rootView.findViewById<FrameLayout>(R.id.pandakit_feedback_icon_frame)
        val iconImageView = rootView.findViewById<ImageView>(R.id.pandakit_iv_feedback_icon)
        val badgeTextView = rootView.findViewById<TextView>(R.id.pandakit_tv_feedback_badge)
        val titleTextView = rootView.findViewById<TextView>(R.id.pandakit_tv_feedback_title)
        val descriptionTextView = rootView.findViewById<TextView>(R.id.pandakit_tv_feedback_description)
        val reasonSectionLabelView = rootView.findViewById<TextView>(R.id.pandakit_tv_feedback_reason_label)
        val chipContainer = rootView.findViewById<LinearLayout>(R.id.pandakit_feedback_chip_container)
        val messageEditText = rootView.findViewById<EditText>(R.id.pandakit_et_feedback_message)
        val charCountTextView = rootView.findViewById<TextView>(R.id.pandakit_tv_feedback_char_count)
        val deviceInfoRow = rootView.findViewById<LinearLayout>(R.id.pandakit_row_feedback_device_info)
        val deviceInfoLabelView = rootView.findViewById<TextView>(R.id.pandakit_tv_feedback_device_info_label)
        val deviceInfoSwitch = rootView.findViewById<CompoundButton>(R.id.pandakit_switch_feedback_device_info)
        val deviceSummaryTextView = rootView.findViewById<TextView>(R.id.pandakit_tv_feedback_device_summary)
        val cancelButton = rootView.findViewById<TextView>(R.id.pandakit_btn_feedback_cancel)
        val submitButton = rootView.findViewById<TextView>(R.id.pandakit_btn_feedback_submit)

        val effectiveStyle = FeedbackDialogThemeStyler.resolveEffectiveStyle(
            configStyle = config.style,
            overrideStyle = contentOverride?.styleOverride,
        )
        val basePalette = FeedbackDialogThemeStyler.resolvePalette(
            activity = activity,
            themeMode = config.themeMode,
        )
        val palette = FeedbackDialogThemeStyler.applyStyleOverlay(
            basePalette = basePalette,
            style = effectiveStyle,
        )

        val primaryButtonShape = FeedbackDialogThemeStyler.applySheetPalette(
            activity = activity,
            palette = palette,
            cardContainer = cardContainer,
            dragHandleView = dragHandleView,
            iconFrame = iconFrame,
            iconImageView = iconImageView,
            badgeTextView = badgeTextView,
            titleTextView = titleTextView,
            descriptionTextView = descriptionTextView,
            reasonSectionLabelView = reasonSectionLabelView,
            messageEditText = messageEditText,
            charCountTextView = charCountTextView,
            deviceInfoLabelView = deviceInfoLabelView,
            deviceSummaryTextView = deviceSummaryTextView,
            cancelButton = cancelButton,
            submitButton = submitButton,
        )

        var isSyncingMessageFromState = false
        var isSyncingToggleFromState = false
        val chipViewMap = LinkedHashMap<String, TextView>()

        iconImageView.setImageResource(initialState.iconResId)
        iconImageView.contentDescription = initialState.iconContentDescription
        badgeTextView.text = initialState.badgeText
        badgeTextView.visibility = if (initialState.badgeText.isNotBlank()) View.VISIBLE else View.GONE
        titleTextView.text = initialState.title
        descriptionTextView.text = initialState.description
        reasonSectionLabelView.text = initialState.reasonSectionLabel
        reasonSectionLabelView.visibility = if (initialState.reasons.isNotEmpty()) View.VISIBLE else View.GONE
        chipContainer.visibility = if (initialState.reasons.isNotEmpty()) View.VISIBLE else View.GONE

        messageEditText.hint = initialState.messageHint
        messageEditText.filters = arrayOf(InputFilter.LengthFilter(initialState.maxMessageLength))

        deviceInfoRow.visibility = if (initialState.showDeviceInfoToggle) View.VISIBLE else View.GONE
        deviceInfoLabelView.text = initialState.deviceInfoLabel
        deviceSummaryTextView.text = initialState.deviceSummaryLine

        cancelButton.text = initialState.cancelButtonText
        submitButton.text = initialState.submitButtonText

        populateChipRows(
            context = localizedContext,
            chipContainer = chipContainer,
            reasons = initialState.reasons,
            palette = palette,
            chipViewMap = chipViewMap,
            onChipClick = { reasonId -> actions.onToggleReason(reasonId) },
        )

        val textWatcher = object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) {
                if (isSyncingMessageFromState) return
                actions.onMessageChanged(s?.toString().orEmpty())
            }
        }
        messageEditText.addTextChangedListener(textWatcher)

        deviceInfoSwitch.setOnCheckedChangeListener { _, isChecked ->
            if (isSyncingToggleFromState) return@setOnCheckedChangeListener
            actions.onToggleDeviceInfo(isChecked)
        }

        cancelButton.setOnClickListener { actions.onCancelClick() }
        submitButton.setOnClickListener { actions.onSubmitClick() }

        fun renderState(state: FeedbackUiState) {
            for (chip in state.reasons) {
                val chipView = chipViewMap[chip.id] ?: continue
                FeedbackDialogThemeStyler.applyChipStyle(
                    chipView = chipView,
                    palette = palette,
                    isSelected = chip.isSelected,
                )
            }

            if (messageEditText.text?.toString().orEmpty() != state.message) {
                isSyncingMessageFromState = true
                messageEditText.setText(state.message)
                messageEditText.setSelection(state.message.length)
                isSyncingMessageFromState = false
            }

            charCountTextView.text = state.charCountLabel

            if (deviceInfoSwitch.isChecked != state.includeDeviceInfo) {
                isSyncingToggleFromState = true
                deviceInfoSwitch.isChecked = state.includeDeviceInfo
                isSyncingToggleFromState = false
            }
            deviceSummaryTextView.visibility =
                if (state.showDeviceInfoToggle && state.includeDeviceInfo) View.VISIBLE else View.GONE

            FeedbackDialogThemeStyler.updatePrimaryButtonEnabled(
                primaryShape = primaryButtonShape,
                submitButton = submitButton,
                palette = palette,
                isEnabled = state.isSubmitEnabled,
            )
        }

        renderState(initialState)

        return BoundFeedbackDialogSession(
            uiMode = FeedbackAnalyticsTracker.UI_MODE_DEFAULT_XML,
            onStateChanged = ::renderState,
            onDismissCleanup = {
                messageEditText.removeTextChangedListener(textWatcher)
                deviceInfoSwitch.setOnCheckedChangeListener(null)
            },
        )
    }

    private fun populateChipRows(
        context: Context,
        chipContainer: LinearLayout,
        reasons: List<FeedbackReasonChipUiModel>,
        palette: FeedbackDialogPalette,
        chipViewMap: MutableMap<String, TextView>,
        onChipClick: (reasonId: String) -> Unit,
    ) {
        chipContainer.removeAllViews()
        chipViewMap.clear()
        if (reasons.isEmpty()) return

        val resources = context.resources
        val horizontalPadPx = resources.getDimensionPixelSize(R.dimen.pandakit_feedback_chip_padding_horizontal)
        val verticalPadPx = resources.getDimensionPixelSize(R.dimen.pandakit_feedback_chip_padding_vertical)
        val chipSpacingPx = resources.getDimensionPixelSize(R.dimen.pandakit_feedback_chip_spacing)

        var currentRow: LinearLayout? = null
        var countInRow = 0

        for ((index, chip) in reasons.withIndex()) {
            if (currentRow == null || countInRow >= CHIPS_PER_ROW_FALLBACK) {
                currentRow = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                    ).apply {
                        if (index > 0) {
                            topMargin = chipSpacingPx
                        }
                    }
                }
                chipContainer.addView(currentRow)
                countInRow = 0
            }

            val chipView = TextView(context).apply {
                text = chip.label
                setTextSize(TypedValue.COMPLEX_UNIT_SP, CHIP_TEXT_SIZE_SP)
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                setPadding(horizontalPadPx, verticalPadPx, horizontalPadPx, verticalPadPx)
                isClickable = true
                isFocusable = true
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                ).apply {
                    if (countInRow > 0) {
                        marginStart = chipSpacingPx
                    }
                }
                setOnClickListener { onChipClick(chip.id) }
            }
            FeedbackDialogThemeStyler.applyChipStyle(
                chipView = chipView,
                palette = palette,
                isSelected = chip.isSelected,
            )
            currentRow.addView(chipView)
            chipViewMap[chip.id] = chipView
            countInRow += 1
        }
    }
}
