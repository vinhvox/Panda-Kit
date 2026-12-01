package com.panda.kit.sample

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
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

internal enum class ActionButtonStyle { PRIMARY, SECONDARY, DESTRUCTIVE }

internal enum class LockscreenUiMode { DEFAULT_XML, CUSTOM_COMPOSE }

internal data class FormattedLogDetails(
    val badgeLabel: String,
    val tone: EventLogTone,
    val detailMessage: String,
)

internal val SlateBackground = Color(0xFF0F172A)
internal val SlateSurface = Color(0xFF1E293B)
internal val SlateElevatedSurface = Color(0xFF26354D)
internal val SubtleBorderColor = Color(0x1FFFFFFF)
internal val ElectricBlue = Color(0xFF3B82F6)
internal val ElectricBlueSubtle = Color(0x263B82F6)
internal val ElectricBlueBorder = Color(0x663B82F6)
internal val EmeraldGreen = Color(0xFF10B981)
internal val EmeraldSubtle = Color(0x2410B981)
internal val EmeraldBorder = Color(0x5910B981)
internal val VioletTelemetry = Color(0xFFA78BFA)
internal val VioletTelemetrySubtle = Color(0x268B5CF6)
internal val AmberWarning = Color(0xFFF59E0B)
internal val AmberSubtle = Color(0x24F59E0B)
internal val AmberBorder = Color(0x59F59E0B)
internal val RoseDanger = Color(0xFFEF4444)
internal val RoseSubtle = Color(0x24EF4444)
internal val RoseBorder = Color(0x59EF4444)
internal val TextPrimary = Color(0xFFF8FAFC)
internal val TextOnPrimary = Color(0xFFFFFFFF)
internal val TextOnPrimarySubtitle = Color(0xFFDBEAFE)
internal val TextSecondary = Color(0xFF94A3B8)
internal val TextMuted = Color(0xFF64748B)

internal val CardCornerShape = RoundedCornerShape(16.dp)
internal val ButtonCornerShape = RoundedCornerShape(12.dp)
internal val BadgeCornerShape = RoundedCornerShape(8.dp)

@Composable
internal fun PlaygroundActionButton(
    title: String,
    subtitle: String,
    buttonStyle: ActionButtonStyle,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val (containerColor, borderColor, titleColor) = when (buttonStyle) {
        ActionButtonStyle.PRIMARY -> Triple(ElectricBlue, ElectricBlueBorder, TextOnPrimary)
        ActionButtonStyle.SECONDARY -> Triple(SlateElevatedSurface, SubtleBorderColor, TextPrimary)
        ActionButtonStyle.DESTRUCTIVE -> Triple(RoseSubtle, RoseBorder, RoseDanger)
    }
    val subtitleColor = if (buttonStyle == ActionButtonStyle.PRIMARY) TextOnPrimarySubtitle else TextSecondary

    Column(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 54.dp)
            .clip(ButtonCornerShape)
            .background(containerColor)
            .border(width = 0.5.dp, color = borderColor, shape = ButtonCornerShape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            BasicText(
                text = title,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = TextStyle(color = titleColor, fontSize = 14.sp, fontWeight = FontWeight.SemiBold),
            )
        }
        BasicText(text = subtitle, style = TextStyle(color = subtitleColor, fontSize = 12.sp, lineHeight = 16.sp))
    }
}

@Composable
internal fun SlateCard(
    modifier: Modifier = Modifier,
    backgroundColor: Color = SlateSurface,
    borderColor: Color = SubtleBorderColor,
    content: @Composable () -> Unit,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(CardCornerShape)
            .background(backgroundColor)
            .border(width = 0.5.dp, color = borderColor, shape = CardCornerShape)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        content()
    }
}

@Composable
internal fun SectionTitleWithAction(
    title: String,
    actionLabel: String,
    onActionClick: () -> Unit,
    modifier: Modifier = Modifier,
    titleColor: Color = TextPrimary,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        BasicText(
            text = title,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = TextStyle(color = titleColor, fontSize = 16.sp, fontWeight = FontWeight.SemiBold),
        )
        Box(
            modifier = Modifier
                .heightIn(min = 48.dp)
                .clip(ButtonCornerShape)
                .background(SlateElevatedSurface)
                .border(width = 0.5.dp, color = SubtleBorderColor, shape = ButtonCornerShape)
                .clickable(role = Role.Button, onClick = onActionClick)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            contentAlignment = Alignment.Center,
        ) {
            BasicText(
                text = actionLabel,
                style = TextStyle(color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium),
            )
        }
    }
}

@Composable
internal fun PillBadge(
    label: String,
    textColor: Color,
    backgroundColor: Color,
    borderColor: Color = Color.Transparent,
) {
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(backgroundColor)
            .border(width = 0.5.dp, color = borderColor, shape = CircleShape)
            .padding(horizontal = 10.dp, vertical = 4.dp),
    ) {
        BasicText(
            text = label,
            style = TextStyle(
                color = textColor,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
            ),
        )
    }
}
