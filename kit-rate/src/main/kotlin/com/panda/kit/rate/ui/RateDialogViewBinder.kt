package com.panda.kit.rate.ui

import android.app.Activity
import android.content.Context
import android.content.res.ColorStateList
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.ComponentDialog
import com.panda.kit.core.PandaKit
import com.panda.kit.core.PandaKitLog
import com.panda.kit.rate.PandaRateConfig
import com.panda.kit.rate.PandaRateDialogRenderer
import com.panda.kit.rate.PandaRateStyle
import com.panda.kit.rate.PandaRateXmlBinder
import com.panda.kit.rate.R
import com.panda.kit.rate.RateDialogContent
import com.panda.kit.rate.RateUiActions
import com.panda.kit.rate.RateUiState
import com.panda.kit.rate.internal.RateAnalyticsTracker
import kotlinx.coroutines.flow.StateFlow
import kotlin.coroutines.cancellation.CancellationException

internal class BoundDialogSession(
    val uiMode: String,
    val onStateChanged: (RateUiState) -> Unit,
    val onDismissCleanup: () -> Unit,
)

internal object RateDialogViewBinder {
    private const val ENABLED_CTA_ALPHA: Float = 1.0f
    private const val DISABLED_CTA_ALPHA: Float = 0.45f
    private const val NO_RES_ID: Int = 0
    private const val LOG_TAG: String = "PandaRateDialog"

    private val STAR_CONTAINER_IDS: IntArray = intArrayOf(
        R.id.pandakit_star_1,
        R.id.pandakit_star_2,
        R.id.pandakit_star_3,
        R.id.pandakit_star_4,
        R.id.pandakit_star_5,
    )

    private val STAR_IMAGE_IDS: IntArray = intArrayOf(
        R.id.pandakit_iv_star_1,
        R.id.pandakit_iv_star_2,
        R.id.pandakit_iv_star_3,
        R.id.pandakit_iv_star_4,
        R.id.pandakit_iv_star_5,
    )

    internal fun bindDialogContent(
        activity: Activity,
        localizedContext: Context,
        dialog: ComponentDialog,
        config: PandaRateConfig,
        contentOverride: RateDialogContent?,
        stateFlow: StateFlow<RateUiState>,
        actions: RateUiActions,
        dialogRenderer: PandaRateDialogRenderer?,
    ): BoundDialogSession {
        if (dialogRenderer != null) {
            val customRendererSession = try {
                val renderedView = dialogRenderer.createContentView(
                    activity = activity,
                    stateFlow = stateFlow,
                    actions = actions,
                )
                dialog.setContentView(renderedView)
                BoundDialogSession(
                    uiMode = RateAnalyticsTracker.UI_MODE_COMPOSE_RENDERER,
                    onStateChanged = {},
                    onDismissCleanup = {},
                )
            } catch (throwable: Throwable) {
                if (throwable is CancellationException) throw throwable
                PandaKitLog.error(
                    tag = LOG_TAG,
                    message = "Custom PandaRateDialogRenderer failed; falling back to XML layout.",
                    throwable = throwable,
                )
                null
            }
            if (customRendererSession != null) {
                return customRendererSession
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

    private fun bindCustomXmlLayout(
        localizedContext: Context,
        dialog: ComponentDialog,
        layoutResId: Int,
        xmlBinder: PandaRateXmlBinder?,
        initialState: RateUiState,
        actions: RateUiActions,
    ): BoundDialogSession? {
        val rootView = try {
            val inflatedView = dialog.layoutInflater.inflate(layoutResId, null, false)
            dialog.setContentView(inflatedView)
            inflatedView
        } catch (throwable: Throwable) {
            if (throwable is CancellationException) throw throwable
            PandaKitLog.error(
                tag = LOG_TAG,
                message = "Failed to inflate custom Rate XML layout ($layoutResId); falling back to default XML.",
                throwable = throwable,
            )
            return null
        }

        val optionalLogoFrame = rootView.findViewById<View>(R.id.pandakit_fl_rate_logo_frame)
        val optionalLogoImage = rootView.findViewById<ImageView>(R.id.pandakit_iv_rate_logo)
        val optionalTitle = rootView.findViewById<TextView>(R.id.pandakit_tv_rate_title)
        val optionalDescription = rootView.findViewById<TextView>(R.id.pandakit_tv_rate_description)
        val optionalStarStatus = rootView.findViewById<TextView>(R.id.pandakit_tv_star_status)
        val optionalSubmitView = rootView.findViewById<View>(R.id.pandakit_btn_rate_submit)
        val optionalCancelView = rootView.findViewById<View>(R.id.pandakit_btn_rate_cancel)

        val starContainers = STAR_CONTAINER_IDS.map { viewId -> rootView.findViewById<View>(viewId) }
        val starImages = STAR_IMAGE_IDS.map { viewId -> rootView.findViewById<ImageView>(viewId) }

        optionalLogoImage?.contentDescription = initialState.logoContentDescription.ifBlank {
            localizedContext.getString(R.string.pandakit_rate_logo_cd)
        }
        optionalCancelView?.let { cancelView ->
            if (cancelView is TextView) {
                cancelView.text = initialState.cancelButtonText
            } else {
                cancelView.contentDescription = initialState.closeContentDescription.ifBlank {
                    localizedContext.getString(R.string.pandakit_rate_close_cd)
                }
            }
            cancelView.visibility = View.VISIBLE
        }

        for (index in 0 until RateDialogContent.MAX_STARS) {
            val starNumber = index + 1
            val clickTarget = starContainers.getOrNull(index) ?: starImages.getOrNull(index)
            clickTarget?.setOnClickListener {
                actions.onSelectStars(starNumber)
            }
        }
        optionalSubmitView?.setOnClickListener { actions.onSubmitClick() }
        optionalCancelView?.setOnClickListener { actions.onCancelClick() }

        fun applyCustomState(currentState: RateUiState) {
            optionalLogoImage?.let { imageView ->
                when {
                    currentState.logoResId != NO_RES_ID && currentState.logoDrawable != null -> {
                        imageView.setImageDrawable(currentState.logoDrawable)
                        optionalLogoFrame?.visibility = View.VISIBLE
                    }
                    currentState.emotionDrawableResId != NO_RES_ID -> {
                        setDrawableResSafely(
                            imageView = imageView,
                            requestedResId = currentState.emotionDrawableResId,
                            fallbackResId = R.drawable.pandakit_ic_rate_face_5,
                        )
                        optionalLogoFrame?.visibility = View.VISIBLE
                    }
                    else -> {
                        optionalLogoFrame?.visibility = View.GONE
                    }
                }
            }
            optionalTitle?.text = currentState.title
            optionalDescription?.text = currentState.description
            optionalStarStatus?.text = currentState.starStatusLabel
            optionalSubmitView?.let { submitView ->
                (submitView as? TextView)?.text = currentState.rateButtonText
                submitView.isEnabled = currentState.isSubmitEnabled
                submitView.isClickable = currentState.isSubmitEnabled
                submitView.alpha = if (currentState.isSubmitEnabled) ENABLED_CTA_ALPHA else DISABLED_CTA_ALPHA
            }
            for (index in 0 until RateDialogContent.MAX_STARS) {
                val starNumber = index + 1
                val isStarFilled = starNumber <= currentState.selectedStars
                starContainers.getOrNull(index)?.let { starContainer ->
                    starContainer.contentDescription = currentState.starContentDescriptions
                        .getOrNull(index)
                        ?.takeIf { text -> text.isNotBlank() }
                        ?: localizedContext.getString(R.string.pandakit_rate_star_cd, starNumber)
                    starContainer.isSelected = isStarFilled
                }
                starImages.getOrNull(index)?.let { starImage ->
                    starImage.setImageResource(
                        if (isStarFilled) R.drawable.pandakit_ic_star_filled else R.drawable.pandakit_ic_star_outline,
                    )
                }
            }
            invokeXmlBinderSafely(
                xmlBinder = xmlBinder,
                rootView = rootView,
                state = currentState,
                actions = actions,
            )
        }

        applyCustomState(initialState)

        return BoundDialogSession(
            uiMode = RateAnalyticsTracker.UI_MODE_CUSTOM_XML,
            onStateChanged = ::applyCustomState,
            onDismissCleanup = {
                optionalLogoImage?.animate()?.cancel()
                starImages.forEach { starImage -> starImage?.animate()?.cancel() }
            },
        )
    }

    private fun bindDefaultXmlLayout(
        activity: Activity,
        localizedContext: Context,
        dialog: ComponentDialog,
        config: PandaRateConfig,
        contentOverride: RateDialogContent?,
        initialState: RateUiState,
        actions: RateUiActions,
    ): BoundDialogSession {
        val rootView = dialog.layoutInflater.inflate(R.layout.pandakit_dialog_rate_app, null, false)
        dialog.setContentView(rootView)

        val cardContainer = rootView.findViewById<LinearLayout>(R.id.pandakit_card_rate_container)
        val logoFrame = rootView.findViewById<FrameLayout>(R.id.pandakit_fl_rate_logo_frame)
        val logoImageView = rootView.findViewById<ImageView>(R.id.pandakit_iv_rate_logo)
        val titleTextView = rootView.findViewById<TextView>(R.id.pandakit_tv_rate_title)
        val descriptionTextView = rootView.findViewById<TextView>(R.id.pandakit_tv_rate_description)
        val starStatusTextView = rootView.findViewById<TextView>(R.id.pandakit_tv_star_status)
        val bestArrowImageView = rootView.findViewById<ImageView>(R.id.pandakit_iv_best_arrow)
        val submitButton = rootView.findViewById<TextView>(R.id.pandakit_btn_rate_submit)
        val cancelButton = rootView.findViewById<View>(R.id.pandakit_btn_rate_cancel)
        val closeCircleView = rootView.findViewById<View>(R.id.pandakit_fl_rate_close_circle)
        val closeIconView = rootView.findViewById<ImageView>(R.id.pandakit_iv_rate_close)

        val starCells = STAR_CONTAINER_IDS.map { viewId -> rootView.findViewById<FrameLayout>(viewId) }
        val starImageViews = STAR_IMAGE_IDS.map { viewId -> rootView.findViewById<ImageView>(viewId) }

        val basePalette = RateDialogThemeStyler.resolvePalette(
            activity = activity,
            themeMode = config.themeMode,
        )
        val sharedBrandStyle = PandaKit.sharedConfig.brandColor?.let(PandaRateStyle::brand)
        val styleWithSharedBrand = if (sharedBrandStyle != null) {
            RateDialogThemeStyler.mergeStyles(
                baseStyle = sharedBrandStyle,
                overrideStyle = config.style,
            )
        } else {
            config.style
        }
        val styleWithDefaultContent = RateDialogThemeStyler.mergeStyles(
            baseStyle = styleWithSharedBrand,
            overrideStyle = config.defaultContent.styleOverride,
        )
        val mergedStyle = RateDialogThemeStyler.mergeStyles(
            baseStyle = styleWithDefaultContent,
            overrideStyle = contentOverride?.styleOverride,
        )
        val palette = RateDialogThemeStyler.applyStyleOverlay(
            basePalette = basePalette,
            style = mergedStyle,
        )
        val primaryButtonShape = RateDialogThemeStyler.applyDialogPalette(
            activity = activity,
            palette = palette,
            cardContainer = cardContainer,
            logoFrame = logoFrame,
            titleTextView = titleTextView,
            descriptionTextView = descriptionTextView,
            starStatusTextView = starStatusTextView,
            bestArrowImageView = bestArrowImageView,
            submitButton = submitButton,
            cancelButton = cancelButton,
            closeCircleView = closeCircleView,
            closeIconView = closeIconView,
        )

        logoImageView.contentDescription = initialState.logoContentDescription.ifBlank {
            localizedContext.getString(R.string.pandakit_rate_logo_cd)
        }
        if (cancelButton is TextView) {
            cancelButton.text = initialState.cancelButtonText
        } else {
            cancelButton.contentDescription = initialState.closeContentDescription.ifBlank {
                localizedContext.getString(R.string.pandakit_rate_close_cd)
            }
        }
        cancelButton.visibility = View.VISIBLE

        val hasCustomOutlineDrawable = mergedStyle.outlineStarDrawableResId != NO_RES_ID
        var displayedEmotionResId = NO_RES_ID

        fun applyDefaultState(currentState: RateUiState) {
            val hasCustomAppLogo = currentState.logoResId != NO_RES_ID && currentState.logoDrawable != null
            if (hasCustomAppLogo) {
                logoImageView.setImageDrawable(currentState.logoDrawable)
                logoFrame.visibility = View.VISIBLE
                displayedEmotionResId = NO_RES_ID
            } else {
                val targetEmotionResId = if (currentState.emotionDrawableResId != NO_RES_ID) {
                    currentState.emotionDrawableResId
                } else {
                    RateDialogThemeStyler.resolveEmotionDrawableResId(currentState.selectedStars)
                }
                val shouldAnimateEmotion = displayedEmotionResId != NO_RES_ID &&
                    displayedEmotionResId != targetEmotionResId
                setDrawableResSafely(
                    imageView = logoImageView,
                    requestedResId = targetEmotionResId,
                    fallbackResId = R.drawable.pandakit_ic_rate_face_5,
                )
                logoFrame.visibility = View.VISIBLE
                if (shouldAnimateEmotion) {
                    RateDialogThemeStyler.animateEmotionChange(logoImageView)
                }
                displayedEmotionResId = targetEmotionResId
            }

            titleTextView.text = currentState.title
            descriptionTextView.text = currentState.description
            submitButton.text = currentState.rateButtonText
            starStatusTextView?.text = currentState.starStatusLabel

            starCells.forEachIndexed { index, starCell ->
                val starNumber = index + 1
                starCell.contentDescription = currentState.starContentDescriptions
                    .getOrNull(index)
                    ?.takeIf { text -> text.isNotBlank() }
                    ?: localizedContext.getString(R.string.pandakit_rate_star_cd, starNumber)
                starCell.isSelected = starNumber <= currentState.selectedStars
            }
            starImageViews.forEachIndexed { index, starImageView ->
                val starNumber = index + 1
                if (starNumber <= currentState.selectedStars) {
                    setDrawableResSafely(
                        imageView = starImageView,
                        requestedResId = palette.filledStarDrawableResId,
                        fallbackResId = R.drawable.pandakit_ic_star_filled,
                    )
                    starImageView.imageTintList = null
                } else {
                    setDrawableResSafely(
                        imageView = starImageView,
                        requestedResId = palette.outlineStarDrawableResId,
                        fallbackResId = R.drawable.pandakit_ic_star_outline,
                    )
                    starImageView.imageTintList = if (hasCustomOutlineDrawable) {
                        null
                    } else {
                        ColorStateList.valueOf(palette.starOutlineColor)
                    }
                }
            }

            submitButton.isEnabled = currentState.isSubmitEnabled
            submitButton.isClickable = currentState.isSubmitEnabled
            submitButton.alpha = if (currentState.isSubmitEnabled) ENABLED_CTA_ALPHA else DISABLED_CTA_ALPHA
            RateDialogThemeStyler.applyPrimaryButtonGradient(
                primaryButtonShape = primaryButtonShape,
                palette = palette,
                isSubmitEnabled = currentState.isSubmitEnabled,
            )
        }

        applyDefaultState(initialState)

        starCells.forEachIndexed { index, starCell ->
            val starNumber = index + 1
            starCell.setOnClickListener {
                actions.onSelectStars(starNumber)
                starImageViews.getOrNull(index)?.let { tappedStarView ->
                    RateDialogThemeStyler.animateStarSelection(tappedStarView)
                }
            }
        }
        submitButton.setOnClickListener { actions.onSubmitClick() }
        cancelButton.setOnClickListener { actions.onCancelClick() }

        return BoundDialogSession(
            uiMode = RateAnalyticsTracker.UI_MODE_DEFAULT_XML,
            onStateChanged = ::applyDefaultState,
            onDismissCleanup = {
                logoImageView.animate().cancel()
                starImageViews.forEach { starImageView -> starImageView.animate().cancel() }
            },
        )
    }

    private fun setDrawableResSafely(
        imageView: ImageView,
        requestedResId: Int,
        fallbackResId: Int,
    ) {
        try {
            imageView.setImageResource(requestedResId)
        } catch (throwable: Throwable) {
            if (throwable is CancellationException) throw throwable
            imageView.setImageResource(fallbackResId)
        }
    }

    private fun invokeXmlBinderSafely(
        xmlBinder: PandaRateXmlBinder?,
        rootView: View,
        state: RateUiState,
        actions: RateUiActions,
    ) {
        if (xmlBinder == null) return
        try {
            xmlBinder.onBind(rootView = rootView, state = state, actions = actions)
        } catch (throwable: Throwable) {
            if (throwable is CancellationException) throw throwable
            PandaKitLog.warn(
                tag = LOG_TAG,
                message = "Custom PandaRateXmlBinder threw an exception.",
                throwable = throwable,
            )
        }
    }
}
