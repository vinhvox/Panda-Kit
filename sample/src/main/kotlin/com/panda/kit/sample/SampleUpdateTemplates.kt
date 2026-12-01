package com.panda.kit.sample

import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.panda.kit.update.PandaUpdateXmlBinder
import com.panda.kit.update.UpdateDialogContent
import com.panda.kit.update.UpdateUiActions
import com.panda.kit.update.UpdateUiState

private const val DEMO_TARGET_VERSION_LABEL: String = "2.5.0"

private const val UPDATE_XML_CARD_BG_COLOR: Int = 0xFF0B1D2E.toInt()
private const val UPDATE_XML_CARD_BORDER_COLOR: Int = 0x5910B981
private const val UPDATE_XML_BADGE_BG_COLOR: Int = 0x2610B981
private const val UPDATE_XML_VERSION_BG_COLOR: Int = 0x263B82F6
private const val UPDATE_XML_VERSION_BORDER_COLOR: Int = 0x663B82F6
private const val UPDATE_XML_LOGO_BG_COLOR: Int = 0xFF132A42.toInt()
private const val UPDATE_XML_CHANGELOG_BG_COLOR: Int = 0xFF102438.toInt()
private const val UPDATE_XML_SUBTLE_STROKE_COLOR: Int = 0x26FFFFFF
private const val UPDATE_XML_PRIMARY_COLOR: Int = 0xFF10B981.toInt()
private const val UPDATE_XML_PRIMARY_TEXT_COLOR: Int = 0xFF042F2E.toInt()
private const val UPDATE_XML_SECONDARY_COLOR: Int = 0xFF1B2E44.toInt()

private const val UPDATE_CARD_CORNER_DP: Float = 22f
private const val UPDATE_INNER_CORNER_DP: Float = 14f
private const val UPDATE_PILL_CORNER_DP: Float = 999f
private const val UPDATE_BORDER_WIDTH_DP: Float = 1f

private val ComposeUpdateSheetSurface = Color(0xFF0D1F33)
private val ComposeUpdateSheetElevated = Color(0xFF152C47)
private val ComposeUpdateCyanAccent = Color(0xFF38BDF8)
private val ComposeUpdateCyanSubtle = Color(0x2638BDF8)
private val ComposeUpdateCyanBorder = Color(0x6638BDF8)

internal fun createSampleCustomXmlUpdateContent(
    language: SampleAppLanguage = SampleAppLanguage.VI,
): UpdateDialogContent = UpdateDialogContent(
    logoResId = R.drawable.ic_sample_launcher,
    versionNameLabel = DEMO_TARGET_VERSION_LABEL,
    whatsNewItems = resolveLocalizedCustomXmlWhatsNew(language),
    customLayoutResId = R.layout.sample_dialog_update_custom,
    xmlBinder = sampleCustomUpdateXmlBinder,
)

internal fun createSampleCustomComposeUpdateContent(
    language: SampleAppLanguage = SampleAppLanguage.VI,
): UpdateDialogContent = UpdateDialogContent(
    logoResId = R.drawable.ic_sample_launcher,
    versionNameLabel = DEMO_TARGET_VERSION_LABEL,
    whatsNewItems = resolveLocalizedCustomComposeWhatsNew(language),
)

private fun resolveLocalizedCustomXmlWhatsNew(language: SampleAppLanguage): List<String> = when (language) {
    SampleAppLanguage.VI -> listOf(
        "Giao diện XML thương hiệu riêng gắn qua PandaUpdateXmlBinder",
        "Tự động dịch tiêu đề, nút bấm & tiêu đề Có gì mới theo ngôn ngữ App",
        "Tự động ẩn nút Để sau và giữ khoá cứng khi ở chế độ FORCE",
    )
    SampleAppLanguage.EN -> listOf(
        "Branded XML layout bound dynamically via PandaUpdateXmlBinder",
        "Auto-localizes title, CTAs & What's New header to active App language",
        "Automatically hides Later button & locks gate in FORCE mode",
    )
    SampleAppLanguage.ES -> listOf(
        "Diseño XML personalizado vinculado con PandaUpdateXmlBinder",
        "Traduce automáticamente título, botones y encabezado de novedades",
        "Oculta el botón secundario y bloquea el cierre en modo FORCE",
    )
    SampleAppLanguage.JA -> listOf(
        "PandaUpdateXmlBinderによるカスタムXMLレイアウト連携",
        "アプリの言語に合わせてタイトル・ボタン・新機能見出しを自動翻訳",
        "FORCEモード時は「あとで」を非表示にしダイアログを厳格にロック",
    )
}

private fun resolveLocalizedCustomComposeWhatsNew(language: SampleAppLanguage): List<String> = when (language) {
    SampleAppLanguage.VI -> listOf(
        "Render 100% bằng Jetpack Compose qua PandaUpdateCompose.setDialogContent",
        "Đồng bộ trực tiếp với localeProvider & Design System của App",
    )
    SampleAppLanguage.EN -> listOf(
        "Rendered 100% in Jetpack Compose via PandaUpdateCompose.setDialogContent",
        "Syncs reactively with Host App localeProvider & Design System",
    )
    SampleAppLanguage.ES -> listOf(
        "Renderizado 100% en Jetpack Compose con PandaUpdateCompose.setDialogContent",
        "Sincronizado con localeProvider y el sistema de diseño de la app",
    )
    SampleAppLanguage.JA -> listOf(
        "PandaUpdateCompose.setDialogContentによる100% Compose描画",
        "localeProviderおよびアプリのデザインシステムとシームレスに連動",
    )
}

internal val sampleCustomUpdateXmlBinder: PandaUpdateXmlBinder = PandaUpdateXmlBinder { rootView, state, actions ->
    val context = rootView.context
    rootView.findViewById<LinearLayout>(R.id.sample_custom_update_card)?.background =
        createUpdateRoundedShape(
            context = context,
            fillColor = UPDATE_XML_CARD_BG_COLOR,
            strokeColor = UPDATE_XML_CARD_BORDER_COLOR,
            cornerDp = UPDATE_CARD_CORNER_DP,
        )
    rootView.findViewById<TextView>(R.id.sample_custom_update_badge)?.apply {
        val hasBadge = state.badgeText.isNotBlank()
        visibility = if (hasBadge) View.VISIBLE else View.GONE
        text = state.badgeText
        background = createUpdateRoundedShape(
            context = context,
            fillColor = UPDATE_XML_BADGE_BG_COLOR,
            strokeColor = UPDATE_XML_CARD_BORDER_COLOR,
            cornerDp = UPDATE_PILL_CORNER_DP,
        )
    }
    rootView.findViewById<TextView>(R.id.sample_custom_update_version)?.apply {
        val hasVersion = state.versionLabel.isNotBlank()
        visibility = if (hasVersion) View.VISIBLE else View.GONE
        text = state.versionLabel
        background = createUpdateRoundedShape(
            context = context,
            fillColor = UPDATE_XML_VERSION_BG_COLOR,
            strokeColor = UPDATE_XML_VERSION_BORDER_COLOR,
            cornerDp = UPDATE_PILL_CORNER_DP,
        )
    }
    rootView.findViewById<FrameLayout>(R.id.sample_custom_update_logo_box)?.background =
        createUpdateRoundedShape(
            context = context,
            fillColor = UPDATE_XML_LOGO_BG_COLOR,
            strokeColor = UPDATE_XML_SUBTLE_STROKE_COLOR,
            cornerDp = UPDATE_INNER_CORNER_DP,
        )
    val logoImageView = rootView.findViewById<ImageView>(R.id.sample_custom_update_logo)
    if (state.logoResId != 0) {
        logoImageView?.setImageResource(state.logoResId)
    } else if (state.logoDrawable != null) {
        logoImageView?.setImageDrawable(state.logoDrawable)
    }

    rootView.findViewById<TextView>(R.id.sample_custom_update_title)?.text = state.title
    rootView.findViewById<TextView>(R.id.sample_custom_update_subtitle)?.text = state.description

    val changelogBox = rootView.findViewById<LinearLayout>(R.id.sample_custom_update_changelog_box)
    val changelogHeader = rootView.findViewById<TextView>(R.id.sample_custom_update_whats_new_header)
    val changelogText = rootView.findViewById<TextView>(R.id.sample_custom_update_changelog)
    if (state.whatsNewItems.isEmpty()) {
        changelogBox?.visibility = View.GONE
    } else {
        changelogBox?.visibility = View.VISIBLE
        changelogBox?.background = createUpdateRoundedShape(
            context = context,
            fillColor = UPDATE_XML_CHANGELOG_BG_COLOR,
            strokeColor = UPDATE_XML_SUBTLE_STROKE_COLOR,
            cornerDp = UPDATE_INNER_CORNER_DP,
        )
        changelogHeader?.apply {
            val hasHeader = state.whatsNewHeaderText.isNotBlank()
            visibility = if (hasHeader) View.VISIBLE else View.GONE
            text = state.whatsNewHeaderText
        }
        changelogText?.text = state.whatsNewItems.joinToString(separator = "\n") { itemText -> "• $itemText" }
    }

    val cancelVisibility = if (state.isCancelable) View.VISIBLE else View.GONE
    rootView.findViewById<View>(R.id.sample_custom_update_btn_spacer)?.visibility = cancelVisibility
    rootView.findViewById<TextView>(R.id.sample_custom_update_btn_cancel)?.apply {
        visibility = cancelVisibility
        text = state.laterButtonText
        background = createUpdateRoundedShape(
            context = context,
            fillColor = UPDATE_XML_SECONDARY_COLOR,
            strokeColor = UPDATE_XML_SUBTLE_STROKE_COLOR,
            cornerDp = UPDATE_INNER_CORNER_DP,
        )
        setOnClickListener { if (state.isCancelable) actions.onCancelClick() }
    }
    rootView.findViewById<TextView>(R.id.sample_custom_update_btn_primary)?.apply {
        text = state.updateButtonText
        setTextColor(UPDATE_XML_PRIMARY_TEXT_COLOR)
        background = createUpdateRoundedShape(
            context = context,
            fillColor = UPDATE_XML_PRIMARY_COLOR,
            strokeColor = UPDATE_XML_CARD_BORDER_COLOR,
            cornerDp = UPDATE_INNER_CORNER_DP,
        )
        setOnClickListener { actions.onUpdateClick() }
    }
}

@Composable
internal fun CustomComposeUpdateSheet(
    state: UpdateUiState,
    actions: UpdateUiActions,
    modifier: Modifier = Modifier,
) {
    val sheetShape = RoundedCornerShape(24.dp)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(sheetShape)
            .background(ComposeUpdateSheetSurface)
            .border(width = 1.dp, color = ComposeUpdateCyanBorder, shape = sheetShape)
            .padding(22.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (state.badgeText.isNotBlank()) {
                    PillBadge(
                        label = state.badgeText,
                        textColor = ComposeUpdateCyanAccent,
                        backgroundColor = ComposeUpdateCyanSubtle,
                        borderColor = ComposeUpdateCyanBorder,
                    )
                }
            }
            if (state.versionLabel.isNotBlank()) {
                PillBadge(
                    label = state.versionLabel,
                    textColor = EmeraldGreen,
                    backgroundColor = EmeraldSubtle,
                    borderColor = EmeraldBorder,
                )
            }
        }
        BasicText(
            text = state.title,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            style = TextStyle(color = TextPrimary, fontSize = 19.sp, fontWeight = FontWeight.Bold),
        )
        BasicText(
            text = state.description,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
            style = TextStyle(color = TextSecondary, fontSize = 13.sp, lineHeight = 18.sp),
        )
        if (state.whatsNewItems.isNotEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(ButtonCornerShape)
                    .background(ComposeUpdateSheetElevated)
                    .border(width = 0.5.dp, color = SubtleBorderColor, shape = ButtonCornerShape)
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (state.whatsNewHeaderText.isNotBlank()) {
                    BasicText(
                        text = state.whatsNewHeaderText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = TextStyle(
                            color = ComposeUpdateCyanAccent,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                        ),
                    )
                }
                state.whatsNewItems.forEach { bulletItem ->
                    BasicText(
                        text = "• $bulletItem",
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        style = TextStyle(color = TextPrimary, fontSize = 12.sp, lineHeight = 17.sp),
                    )
                }
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clip(ButtonCornerShape)
                .background(ElectricBlue)
                .clickable(role = Role.Button, onClick = actions.onUpdateClick)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            contentAlignment = Alignment.Center,
        ) {
            BasicText(
                text = state.updateButtonText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = TextStyle(color = TextOnPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center),
            )
        }
        if (state.isCancelable) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clip(ButtonCornerShape)
                    .background(ComposeUpdateSheetElevated)
                    .border(width = 0.5.dp, color = SubtleBorderColor, shape = ButtonCornerShape)
                    .clickable(role = Role.Button, onClick = actions.onCancelClick)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                BasicText(
                    text = state.laterButtonText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = TextStyle(color = TextSecondary, fontSize = 13.sp, fontWeight = FontWeight.Medium),
                )
            }
        }
    }
}

private fun createUpdateRoundedShape(
    context: Context,
    fillColor: Int,
    strokeColor: Int,
    cornerDp: Float,
): GradientDrawable = GradientDrawable().apply {
    shape = GradientDrawable.RECTANGLE
    cornerRadius = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, cornerDp, context.resources.displayMetrics)
    setColor(fillColor)
    val strokePx = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, UPDATE_BORDER_WIDTH_DP, context.resources.displayMetrics)
    setStroke(strokePx.toInt().coerceAtLeast(1), strokeColor)
}
