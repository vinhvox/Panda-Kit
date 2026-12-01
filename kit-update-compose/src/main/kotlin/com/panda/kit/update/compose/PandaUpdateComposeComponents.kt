package com.panda.kit.update.compose

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.panda.kit.update.R as UpdateR
import com.panda.kit.update.UpdatePriorityMode
import com.panda.kit.update.UpdateUiActions
import com.panda.kit.update.UpdateUiState

internal object PandaUpdateComposeComponents {

    @Composable
    internal fun DefaultHeaderSection(
        state: UpdateUiState,
        colors: UpdateComposeColors,
    ) {
        val context = LocalContext.current
        val density = LocalDensity.current
        val logoContentDescription = stringResource(id = UpdateR.string.pandakit_update_logo_cd)
        val targetIconPx = with(density) { PandaUpdateComposeTokens.LOGO_ICON_SIZE.roundToPx() }
        val logoBitmap = remember(state.logoDrawable, state.logoResId, targetIconPx) {
            PandaUpdateComposeTokens.renderLogoBitmapSafely(
                context = context,
                logoDrawable = state.logoDrawable,
                logoResId = state.logoResId,
                targetSizePx = targetIconPx,
            )
        }

        val isForcePriority = state.priorityMode == UpdatePriorityMode.FORCE
        val logoShape = RoundedCornerShape(PandaUpdateComposeTokens.LOGO_FRAME_RADIUS)

        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .size(PandaUpdateComposeTokens.LOGO_FRAME_SIZE)
                    .clip(logoShape)
                    .background(colors.logoFrame)
                    .border(
                        width = PandaUpdateComposeTokens.HAIRLINE_BORDER_WIDTH,
                        color = colors.border,
                        shape = logoShape,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                if (logoBitmap != null) {
                    Image(
                        bitmap = logoBitmap,
                        contentDescription = logoContentDescription,
                        modifier = Modifier.size(PandaUpdateComposeTokens.LOGO_ICON_SIZE),
                        contentScale = ContentScale.Fit,
                    )
                } else {
                    UpwardRocketArrowIcon(
                        isForcePriority = isForcePriority,
                        colors = colors,
                        contentDescription = logoContentDescription,
                    )
                }
            }

            if (state.badgeText.isNotBlank()) {
                Spacer(modifier = Modifier.height(14.dp))
                PriorityBadgePill(
                    badgeText = state.badgeText,
                    isForcePriority = isForcePriority,
                    colors = colors,
                )
            }

            if (state.versionLabel.isNotBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                VersionLabelPill(
                    versionLabel = state.versionLabel,
                    colors = colors,
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            BasicText(
                text = state.title,
                modifier = Modifier.fillMaxWidth(),
                style = TextStyle(
                    color = colors.textPrimary,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    lineHeight = 26.sp,
                ),
                maxLines = TITLE_MAX_LINES,
                overflow = TextOverflow.Ellipsis,
            )

            if (state.description.isNotBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                BasicText(
                    text = state.description,
                    modifier = Modifier.fillMaxWidth(),
                    style = TextStyle(
                        color = colors.textSecondary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Normal,
                        textAlign = TextAlign.Center,
                        lineHeight = 20.sp,
                    ),
                    maxLines = DESCRIPTION_MAX_LINES,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }

    @Composable
    private fun UpwardRocketArrowIcon(
        isForcePriority: Boolean,
        colors: UpdateComposeColors,
        contentDescription: String,
    ) {
        val rocketPath = remember { Path() }
        val accentColor = if (isForcePriority) colors.forceIconAccent else colors.flexibleIconAccent
        val haloColor = if (isForcePriority) colors.forceIconHalo else colors.flexibleIconHalo

        Canvas(
            modifier = Modifier
                .size(PandaUpdateComposeTokens.CANVAS_ICON_SIZE)
                .semantics { this.contentDescription = contentDescription },
        ) {
            val haloRadius = size.minDimension * ICON_HALO_RADIUS_RATIO
            drawCircle(
                color = haloColor,
                radius = haloRadius,
                center = center,
            )

            PandaUpdateComposeTokens.buildUpwardRocketArrowPath(
                targetPath = rocketPath,
                widthPx = size.width,
                heightPx = size.height,
            )
            val strokePx = PandaUpdateComposeTokens.ROCKET_STROKE_DP.dp.toPx()
            drawPath(
                path = rocketPath,
                color = accentColor,
                style = Fill,
            )
            drawPath(
                path = rocketPath,
                color = accentColor,
                style = Stroke(
                    width = strokePx,
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round,
                ),
            )

            val thrusterStartY = size.height * THRUSTER_START_Y_RATIO
            val thrusterEndY = size.height * THRUSTER_END_Y_RATIO
            drawLine(
                color = accentColor,
                start = Offset(x = center.x, y = thrusterStartY),
                end = Offset(x = center.x, y = thrusterEndY),
                strokeWidth = strokePx,
                cap = StrokeCap.Round,
            )
        }
    }

    @Composable
    private fun PriorityBadgePill(
        badgeText: String,
        isForcePriority: Boolean,
        colors: UpdateComposeColors,
    ) {
        val pillShape = RoundedCornerShape(percent = PandaUpdateComposeTokens.PILL_CORNER_PERCENT)
        val badgeBg = if (isForcePriority) colors.forceBadgeBg else colors.flexibleBadgeBg
        val badgeBorder = if (isForcePriority) colors.forceBadgeBorder else colors.flexibleBadgeBorder
        val badgeTextColor = if (isForcePriority) colors.forceBadgeText else colors.flexibleBadgeText
        val badgeDotColor = if (isForcePriority) colors.forceBadgeDot else colors.flexibleBadgeDot

        Box(
            modifier = Modifier
                .clip(pillShape)
                .background(badgeBg)
                .border(
                    width = PandaUpdateComposeTokens.HAIRLINE_BORDER_WIDTH,
                    color = badgeBorder,
                    shape = pillShape,
                )
                .padding(horizontal = 12.dp, vertical = 5.dp),
            contentAlignment = Alignment.Center,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(PandaUpdateComposeTokens.BADGE_DOT_SIZE)
                        .clip(CircleShape)
                        .background(badgeDotColor),
                )
                Spacer(modifier = Modifier.width(6.dp))
                BasicText(
                    text = badgeText,
                    modifier = Modifier.weight(1f, fill = false),
                    style = TextStyle(
                        color = badgeTextColor,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.6.sp,
                        textAlign = TextAlign.Center,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }

    @Composable
    private fun VersionLabelPill(
        versionLabel: String,
        colors: UpdateComposeColors,
    ) {
        val pillShape = RoundedCornerShape(percent = PandaUpdateComposeTokens.PILL_CORNER_PERCENT)
        Box(
            modifier = Modifier
                .clip(pillShape)
                .background(colors.versionPillBg)
                .border(
                    width = PandaUpdateComposeTokens.HAIRLINE_BORDER_WIDTH,
                    color = colors.border,
                    shape = pillShape,
                )
                .padding(horizontal = 10.dp, vertical = 4.dp),
            contentAlignment = Alignment.Center,
        ) {
            BasicText(
                text = versionLabel,
                style = TextStyle(
                    color = colors.versionPillText,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.Center,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }

    @Composable
    internal fun DefaultWhatsNewSection(
        state: UpdateUiState,
        colors: UpdateComposeColors,
    ) {
        val visibleItems = remember(state.whatsNewItems) {
            state.whatsNewItems.filter { itemText -> itemText.isNotBlank() }
        }
        if (visibleItems.isEmpty()) return

        val boxShape = RoundedCornerShape(PandaUpdateComposeTokens.WHATS_NEW_CORNER_RADIUS)
        val whatsNewHeader = state.whatsNewHeaderText.ifBlank {
            stringResource(id = UpdateR.string.pandakit_update_whats_new_header)
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(boxShape)
                .background(colors.whatsNewBoxBg)
                .border(
                    width = PandaUpdateComposeTokens.HAIRLINE_BORDER_WIDTH,
                    color = colors.border,
                    shape = boxShape,
                )
                .padding(horizontal = 14.dp, vertical = 12.dp),
        ) {
            BasicText(
                text = whatsNewHeader,
                modifier = Modifier.fillMaxWidth(),
                style = TextStyle(
                    color = colors.whatsNewHeaderText,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.3.sp,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            Spacer(modifier = Modifier.height(8.dp))

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                for (itemText in visibleItems) {
                    WhatsNewBulletRow(
                        itemText = itemText,
                        bulletColor = colors.whatsNewBullet,
                        textColor = colors.whatsNewItemText,
                    )
                }
            }
        }
    }

    @Composable
    private fun WhatsNewBulletRow(
        itemText: String,
        bulletColor: Color,
        textColor: Color,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
        ) {
            Box(
                modifier = Modifier
                    .padding(top = 7.dp)
                    .size(PandaUpdateComposeTokens.BULLET_DOT_SIZE)
                    .clip(CircleShape)
                    .background(bulletColor),
            )
            Spacer(modifier = Modifier.width(10.dp))
            BasicText(
                text = itemText,
                modifier = Modifier.weight(1f),
                style = TextStyle(
                    color = textColor,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Normal,
                    lineHeight = 19.sp,
                ),
                maxLines = WHATS_NEW_ITEM_MAX_LINES,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }

    @Composable
    internal fun DefaultButtonsSection(
        state: UpdateUiState,
        actions: UpdateUiActions,
        colors: UpdateComposeColors,
    ) {
        val buttonShape = RoundedCornerShape(PandaUpdateComposeTokens.BUTTON_CORNER_RADIUS)
        val shouldShowLaterButton = state.isCancelable &&
            state.priorityMode != UpdatePriorityMode.FORCE
        val resolvedUpdateButtonText = state.updateButtonText.ifBlank {
            stringResource(id = UpdateR.string.pandakit_update_default_submit)
        }

        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = PandaUpdateComposeTokens.MIN_TOUCH_TARGET_SIZE)
                    .clip(buttonShape)
                    .background(colors.primaryButtonBg)
                    .clickable(
                        role = Role.Button,
                        onClick = actions.onUpdateClick,
                    )
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                BasicText(
                    text = resolvedUpdateButtonText,
                    style = TextStyle(
                        color = colors.primaryButtonText,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (shouldShowLaterButton) {
                val resolvedLaterButtonText = state.laterButtonText.ifBlank {
                    stringResource(id = UpdateR.string.pandakit_update_default_cancel)
                }
                Spacer(modifier = Modifier.height(10.dp))

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = PandaUpdateComposeTokens.MIN_TOUCH_TARGET_SIZE)
                        .clip(buttonShape)
                        .background(colors.secondaryButtonBg)
                        .border(
                            width = PandaUpdateComposeTokens.HAIRLINE_BORDER_WIDTH,
                            color = colors.border,
                            shape = buttonShape,
                        )
                        .clickable(
                            role = Role.Button,
                            onClick = actions.onCancelClick,
                        )
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    BasicText(
                        text = resolvedLaterButtonText,
                        style = TextStyle(
                            color = colors.secondaryButtonText,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            textAlign = TextAlign.Center,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }

    private const val TITLE_MAX_LINES: Int = 2
    private const val DESCRIPTION_MAX_LINES: Int = 5
    private const val WHATS_NEW_ITEM_MAX_LINES: Int = 4
    private const val ICON_HALO_RADIUS_RATIO: Float = 0.48f
    private const val THRUSTER_START_Y_RATIO: Float = 0.77f
    private const val THRUSTER_END_Y_RATIO: Float = 0.90f
}
