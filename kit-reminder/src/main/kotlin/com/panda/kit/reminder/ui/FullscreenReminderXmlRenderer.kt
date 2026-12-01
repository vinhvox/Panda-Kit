package com.panda.kit.reminder.ui

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.text.format.DateFormat
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.annotation.DrawableRes
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.lifecycleScope
import com.panda.kit.core.PandaKit
import com.panda.kit.core.PandaKitLog
import com.panda.kit.reminder.PandaReminderConfig
import com.panda.kit.reminder.PandaReminderStyle
import com.panda.kit.reminder.R
import com.panda.kit.reminder.ReminderUiActions
import com.panda.kit.reminder.ReminderUiModel
import com.panda.kit.reminder.internal.FullscreenPayload
import com.panda.kit.reminder.internal.PersistedReminderConfig
import com.panda.kit.reminder.internal.ReminderInternalContract
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

internal enum class FullscreenUiMode(val analyticsValue: String) {
    CUSTOM_RENDERER("custom_renderer"),
    CUSTOM_XML("custom_xml"),
    DEFAULT_XML("default_xml"),
}

internal class FullscreenReminderXmlRenderer(
    internal val rootView: View,
) {
    private val contentContainer: View? = rootView.findViewById(R.id.pandakit_content_container)
    private val cardContainer: View? = rootView.findViewById(R.id.pandakit_card_container)
    private val backgroundImageView: ImageView? = rootView.findViewById(R.id.pandakit_iv_background)
    private val dateTextView: TextView? = rootView.findViewById(R.id.pandakit_tv_date)
    private val appIconImageView: ImageView? = rootView.findViewById(R.id.pandakit_iv_app_icon)
    private val appNameTextView: TextView? = rootView.findViewById(R.id.pandakit_tv_app_name)
    private val titleTextView: TextView? = rootView.findViewById(R.id.pandakit_tv_title)
    private val contentTextView: TextView? = rootView.findViewById(R.id.pandakit_tv_content)
    private val heroImageView: ImageView? = rootView.findViewById(R.id.pandakit_iv_hero)
    private val ctaButtonView: View? = rootView.findViewById(R.id.pandakit_btn_cta)
    private val closeButtonView: View? = rootView.findViewById(R.id.pandakit_btn_close)

    internal fun applyEdgeToEdgeInsets() {
        val targetContainer = contentContainer ?: return
        val initialPaddingLeft = targetContainer.paddingLeft
        val initialPaddingTop = targetContainer.paddingTop
        val initialPaddingRight = targetContainer.paddingRight
        val initialPaddingBottom = targetContainer.paddingBottom

        ViewCompat.setOnApplyWindowInsetsListener(targetContainer) { targetView, windowInsets ->
            val systemInsets = windowInsets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout(),
            )
            targetView.setPadding(
                initialPaddingLeft + systemInsets.left,
                initialPaddingTop + systemInsets.top,
                initialPaddingRight + systemInsets.right,
                initialPaddingBottom + systemInsets.bottom,
            )
            windowInsets
        }
    }

    internal fun attachActionListeners(actions: ReminderUiActions) {
        heroImageView?.clipToOutline = true
        ctaButtonView?.setOnClickListener { actions.onOpenClick() }
        closeButtonView?.setOnClickListener { actions.onDismissClick() }
    }

    internal fun applyStyle(style: PandaReminderStyle) {
        val density = rootView.resources.displayMetrics.density

        if (style.cardBackgroundColor != null || style.cardBorderColor != null) {
            cardContainer?.let { targetCard ->
                val strokeWidthPx = (CARD_BORDER_WIDTH_DP * density).roundToInt().coerceAtLeast(1)
                targetCard.background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = CARD_CORNER_RADIUS_DP * density
                    setColor(style.cardBackgroundColor ?: DEFAULT_CARD_BG_COLOR)
                    setStroke(strokeWidthPx, style.cardBorderColor ?: DEFAULT_CARD_BORDER_COLOR)
                }
            }
        }

        style.titleTextColor?.let { color -> titleTextView?.setTextColor(color) }
        style.contentTextColor?.let { color -> contentTextView?.setTextColor(color) }

        ctaButtonView?.let { targetCtaView ->
            if (style.ctaBackgroundResId != 0) {
                try {
                    targetCtaView.setBackgroundResource(style.ctaBackgroundResId)
                } catch (throwable: Throwable) {
                    if (throwable is kotlin.coroutines.cancellation.CancellationException) throw throwable
                    PandaKitLog.warn(LOG_TAG, "Invalid ctaBackgroundResId in PandaReminderStyle", throwable)
                }
            } else if (style.ctaBackgroundColor != null) {
                val pillDrawable = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = CTA_PILL_CORNER_RADIUS_DP * density
                    setColor(style.ctaBackgroundColor)
                }
                targetCtaView.background = RippleDrawable(
                    ColorStateList.valueOf(DEFAULT_RIPPLE_COLOR),
                    pillDrawable,
                    null,
                )
            }
            if (style.ctaTextColor != null && targetCtaView is TextView) {
                targetCtaView.setTextColor(style.ctaTextColor)
            }
        }

        if (style.closeIconResId != 0) {
            resolveCloseIconImageView(closeButtonView)?.let { closeIconImageView ->
                setSafeImageResource(closeIconImageView, style.closeIconResId, R.drawable.pandakit_ic_close)
            }
        }
    }

    internal fun bindModel(model: ReminderUiModel) {
        dateTextView?.text = model.formattedDate

        appIconImageView?.let { targetAppIconView ->
            if (model.hostAppIcon != null) {
                targetAppIconView.setImageDrawable(model.hostAppIcon)
                targetAppIconView.visibility = View.VISIBLE
            } else {
                targetAppIconView.visibility = View.GONE
            }
        }

        appNameTextView?.text = model.hostAppName

        titleTextView?.let { targetTitleView ->
            targetTitleView.text = model.title
            targetTitleView.visibility = if (model.title.isBlank()) View.GONE else View.VISIBLE
        }

        contentTextView?.let { targetContentView ->
            targetContentView.text = model.content
            targetContentView.visibility = if (model.content.isBlank()) View.GONE else View.VISIBLE
        }

        (ctaButtonView as? TextView)?.text = model.buttonText

        backgroundImageView?.let { targetBackgroundView ->
            val loadedBackground = model.backgroundBitmap
            if (loadedBackground != null && !loadedBackground.isRecycled) {
                targetBackgroundView.setImageBitmap(loadedBackground)
            } else {
                val resolvedBg = if (model.defaultBackgroundResId != 0) {
                    model.defaultBackgroundResId
                } else {
                    R.drawable.pandakit_bg_full_screen
                }
                setSafeImageResource(targetBackgroundView, resolvedBg, R.drawable.pandakit_bg_full_screen)
            }
        }

        heroImageView?.let { targetHeroView ->
            val loadedHero = model.heroBitmap
            if (loadedHero != null && !loadedHero.isRecycled) {
                targetHeroView.setImageBitmap(loadedHero)
            } else {
                val resolvedHero = if (model.fallbackImageResId != 0) {
                    model.fallbackImageResId
                } else {
                    R.drawable.pandakit_img_reminder_placeholder
                }
                setSafeImageResource(targetHeroView, resolvedHero, R.drawable.pandakit_img_reminder_placeholder)
            }
        }
    }

    private fun resolveCloseIconImageView(closeTarget: View?): ImageView? {
        if (closeTarget is ImageView) return closeTarget
        if (closeTarget is ViewGroup) {
            for (childIndex in 0 until closeTarget.childCount) {
                val childView = closeTarget.getChildAt(childIndex)
                if (childView is ImageView) return childView
            }
        }
        return null
    }

    private fun setSafeImageResource(
        imageView: ImageView,
        @DrawableRes primaryResId: Int,
        @DrawableRes fallbackResId: Int,
    ) {
        try {
            imageView.setImageResource(primaryResId)
        } catch (throwable: Throwable) {
            if (throwable is kotlin.coroutines.cancellation.CancellationException) throw throwable
            imageView.setImageResource(fallbackResId)
        }
    }

    internal companion object {
        private const val LOG_TAG: String = "FullscreenXmlRenderer"
        private const val CARD_CORNER_RADIUS_DP: Float = 20f
        private const val CARD_BORDER_WIDTH_DP: Float = 0.5f
        private const val CTA_PILL_CORNER_RADIUS_DP: Float = 999f
        private const val DEFAULT_CARD_BG_COLOR: Int = 0xFF262626.toInt()
        private const val DEFAULT_CARD_BORDER_COLOR: Int = 0x33FFFFFF
        private const val DEFAULT_RIPPLE_COLOR: Int = 0x33FFFFFF
        private const val DATE_SKELETON_PATTERN: String = "EEEEdMMM"
        private const val DEFAULT_DATE_PATTERN: String = "EEEE, MMM d"

        internal fun buildInitialUiModel(
            context: Context,
            payload: FullscreenPayload,
        ): ReminderUiModel = ReminderUiModel(
            scheduleId = payload.scheduleId,
            title = payload.title,
            content = payload.content,
            buttonText = payload.buttonText.ifBlank { context.getString(R.string.pandakit_reminder_default_cta) },
            formattedDate = formatLockscreenDate(),
            hostAppName = loadHostAppLabel(context),
            hostAppIcon = loadHostAppIcon(context),
            imageUrl = payload.imageUrl,
            backgroundUrl = payload.backgroundUrl,
            fallbackImageResId = if (payload.fallbackImageResId != 0) {
                payload.fallbackImageResId
            } else {
                R.drawable.pandakit_img_reminder_placeholder
            },
            defaultBackgroundResId = if (payload.defaultBackgroundResId != 0) {
                payload.defaultBackgroundResId
            } else {
                R.drawable.pandakit_bg_full_screen
            },
            event = payload.event,
        )

        private fun loadHostAppIcon(context: Context): Drawable? = try {
            context.applicationInfo.loadIcon(context.packageManager)
        } catch (throwable: Throwable) {
            if (throwable is kotlin.coroutines.cancellation.CancellationException) throw throwable
            PandaKitLog.warn(LOG_TAG, "Failed to load host application icon", throwable)
            null
        }

        private fun loadHostAppLabel(context: Context): String = try {
            context.applicationInfo.loadLabel(context.packageManager)?.toString().orEmpty()
        } catch (throwable: Throwable) {
            if (throwable is kotlin.coroutines.cancellation.CancellationException) throw throwable
            PandaKitLog.warn(LOG_TAG, "Failed to load host application label", throwable)
            ""
        }

        private fun formatLockscreenDate(): String = try {
            val pattern = DateFormat.getBestDateTimePattern(Locale.getDefault(), DATE_SKELETON_PATTERN)
                .ifBlank { DEFAULT_DATE_PATTERN }
            DateFormat.format(pattern, Date()).toString()
        } catch (throwable: Throwable) {
            if (throwable is kotlin.coroutines.cancellation.CancellationException) throw throwable
            ""
        }

        internal fun mountXmlLayout(
            activity: ComponentActivity,
            modelFlow: StateFlow<ReminderUiModel>,
            actions: ReminderUiActions,
            persistedConfig: PersistedReminderConfig,
            runtimeConfig: PandaReminderConfig,
        ): FullscreenUiMode {
            val contentParent = activity.findViewById<ViewGroup>(android.R.id.content)
            val customLayoutResId = if (runtimeConfig.customFullscreenLayoutResId != 0) {
                runtimeConfig.customFullscreenLayoutResId
            } else {
                persistedConfig.customFullscreenLayoutResId
            }

            if (customLayoutResId != 0) {
                val inflatedCustomRoot = try {
                    val view = activity.layoutInflater.inflate(customLayoutResId, contentParent, false)
                    activity.setContentView(view)
                    view
                } catch (throwable: Throwable) {
                    if (throwable is kotlin.coroutines.cancellation.CancellationException) throw throwable
                    PandaKitLog.error(LOG_TAG, "Failed to inflate customFullscreenLayoutResId; falling back.", throwable)
                    null
                }
                if (inflatedCustomRoot != null) {
                    val xmlRenderer = FullscreenReminderXmlRenderer(inflatedCustomRoot)
                    xmlRenderer.applyEdgeToEdgeInsets()
                    xmlRenderer.attachActionListeners(actions)
                    activity.lifecycleScope.launch {
                        modelFlow.collect { latestModel ->
                            xmlRenderer.bindModel(latestModel)
                            invokeXmlBinderSafely(inflatedCustomRoot, latestModel, actions)
                        }
                    }
                    return FullscreenUiMode.CUSTOM_XML
                }
            }

            val defaultRootView = activity.layoutInflater.inflate(
                R.layout.pandakit_activity_fullscreen_reminder,
                contentParent,
                false,
            )
            activity.setContentView(defaultRootView)
            val defaultRenderer = FullscreenReminderXmlRenderer(defaultRootView)
            defaultRenderer.applyEdgeToEdgeInsets()
            defaultRenderer.attachActionListeners(actions)
            val brandFallbackStyle = PandaKit.sharedConfig.brandColor?.let(PandaReminderStyle::brand)
            val baseStyle = if (runtimeConfig.style != PandaReminderStyle()) {
                runtimeConfig.style
            } else {
                persistedConfig.style
            }
            val effectiveStyle = baseStyle.mergeWithFallback(brandFallbackStyle)
            defaultRenderer.applyStyle(effectiveStyle)
            activity.lifecycleScope.launch {
                modelFlow.collect { latestModel -> defaultRenderer.bindModel(latestModel) }
            }
            return FullscreenUiMode.DEFAULT_XML
        }

        private fun invokeXmlBinderSafely(
            rootView: View,
            model: ReminderUiModel,
            actions: ReminderUiActions,
        ) {
            val binder = ReminderInternalContract.activeRuntimeConfig.get().xmlBinder ?: return
            try {
                binder.onBind(rootView = rootView, model = model, actions = actions)
            } catch (throwable: Throwable) {
                if (throwable is kotlin.coroutines.cancellation.CancellationException) throw throwable
                PandaKitLog.warn(LOG_TAG, "Host PandaReminderXmlBinder threw during onBind", throwable)
            }
        }
    }
}
