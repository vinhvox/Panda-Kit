package com.panda.kit.reminder

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.drawable.Drawable
import android.view.View
import androidx.activity.ComponentActivity
import androidx.annotation.ColorInt
import androidx.annotation.DrawableRes
import androidx.annotation.Keep
import com.panda.kit.core.PandaKitBrandColors
import kotlinx.coroutines.flow.StateFlow

@Keep
public enum class ReminderDismissSource {
    CLOSE_BUTTON,
    BACK_PRESS,
}

@Keep
public data class ReminderUiModel(
    public val scheduleId: Int,
    public val title: String,
    public val content: String,
    public val buttonText: String,
    public val formattedDate: String,
    public val hostAppName: String,
    public val hostAppIcon: Drawable? = null,
    public val imageUrl: String = "",
    public val backgroundUrl: String = "",
    @DrawableRes public val fallbackImageResId: Int = 0,
    @DrawableRes public val defaultBackgroundResId: Int = 0,
    public val event: String = "",
    public val heroBitmap: Bitmap? = null,
    public val backgroundBitmap: Bitmap? = null,
)

@Keep
public class ReminderUiActions(
    public val onOpenClick: () -> Unit,
    public val onDismissClick: () -> Unit,
)

@Keep
public data class PandaReminderStyle(
    @ColorInt public val cardBackgroundColor: Int? = null,
    @ColorInt public val cardBorderColor: Int? = null,
    @ColorInt public val titleTextColor: Int? = null,
    @ColorInt public val contentTextColor: Int? = null,
    @ColorInt public val ctaBackgroundColor: Int? = null,
    @ColorInt public val ctaTextColor: Int? = null,
    @DrawableRes public val ctaBackgroundResId: Int = 0,
    @DrawableRes public val closeIconResId: Int = 0,
) {
    internal fun mergeWithFallback(fallback: PandaReminderStyle?): PandaReminderStyle {
        if (fallback == null) return this
        return PandaReminderStyle(
            cardBackgroundColor = cardBackgroundColor ?: fallback.cardBackgroundColor,
            cardBorderColor = cardBorderColor ?: fallback.cardBorderColor,
            titleTextColor = titleTextColor ?: fallback.titleTextColor,
            contentTextColor = contentTextColor ?: fallback.contentTextColor,
            ctaBackgroundColor = ctaBackgroundColor ?: fallback.ctaBackgroundColor,
            ctaTextColor = ctaTextColor ?: fallback.ctaTextColor,
            ctaBackgroundResId = if (ctaBackgroundResId != 0) ctaBackgroundResId else fallback.ctaBackgroundResId,
            closeIconResId = if (closeIconResId != 0) closeIconResId else fallback.closeIconResId,
        )
    }

    @Keep
    public companion object {
        private const val BRAND_BORDER_ALPHA: Int = 0x4D

        public fun brand(@ColorInt accentColor: Int): PandaReminderStyle = PandaReminderStyle(
            cardBorderColor = PandaKitBrandColors.withAlpha(accentColor, BRAND_BORDER_ALPHA),
            ctaBackgroundColor = accentColor,
            ctaTextColor = PandaKitBrandColors.contrastTextOn(accentColor),
        )
    }
}

public fun interface PandaReminderXmlBinder {
    public fun onBind(
        rootView: View,
        model: ReminderUiModel,
        actions: ReminderUiActions,
    )
}

public interface PandaReminderFullscreenRenderer {
    public fun render(
        activity: ComponentActivity,
        initialModel: ReminderUiModel,
        modelFlow: StateFlow<ReminderUiModel>,
        actions: ReminderUiActions,
    )
}

public fun interface PandaReminderIntentFactory {
    public fun createTargetIntent(
        context: Context,
        payload: ReminderLaunchPayload,
    ): Intent?
}

@Keep
public data class PandaReminderCallbacks(
    public val onFullscreenShown: ((model: ReminderUiModel) -> Unit)? = null,
    public val onCtaClicked: ((model: ReminderUiModel) -> Boolean)? = null,
    public val onDismissClicked: ((model: ReminderUiModel, source: ReminderDismissSource) -> Unit)? = null,
    public val onNotificationPosted: ((scheduleId: Int, event: String, displayType: ReminderDisplayType) -> Unit)? = null,
)
