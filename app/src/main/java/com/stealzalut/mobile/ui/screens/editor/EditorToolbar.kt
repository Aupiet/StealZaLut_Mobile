package com.stealzalut.mobile.ui.screens.editor

import androidx.annotation.StringRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import com.stealzalut.mobile.R
import com.stealzalut.mobile.core.AppConstants
import com.stealzalut.mobile.core.AppDimens
import com.stealzalut.mobile.ui.theme.SzlIconSet
import com.stealzalut.mobile.ui.theme.icons
import com.stealzalut.mobile.ui.theme.szlColors
import com.stealzalut.mobile.ui.viewmodel.delegate.EditorToolPole

data class EditorToolItem(
    val id: Int,
    val iconProvider: (SzlIconSet) -> ImageVector,
    @param:StringRes val labelRes: Int
)

/**
 * V10 6-Pole Bottom Tool Rail (Figma Screens 28, 29, 30):
 * Lumière | Couleur | Effets | Détail | Recadrer | Presets.
 * Equal-width 6 items fitting any screen width without horizontal clipping, >= 48dp touch targets,
 * amber modification dot, and dimmed state indicator when muted.
 */
@Composable
fun EditorToolbar(
    activeTool: Int,
    onSelectTool: (Int) -> Unit,
    modifier: Modifier = Modifier,
    activeModifications: Set<Int> = emptySet(),
    mutedToolIds: Set<Int> = emptySet()
) {
    val iconSet = MaterialTheme.icons
    val haptic = LocalHapticFeedback.current

    val tools = remember {
        listOf(
            EditorToolItem(EditorToolPole.LIGHT, { it.statusBrightness }, R.string.editor_pole_light),
            EditorToolItem(EditorToolPole.COLOR, { it.toolColorMixer }, R.string.editor_pole_color),
            EditorToolItem(EditorToolPole.EFFECTS, { it.toolEffects }, R.string.editor_pole_effects),
            EditorToolItem(EditorToolPole.DETAIL, { it.toolDetail }, R.string.editor_pole_detail),
            EditorToolItem(EditorToolPole.CROP, { it.toolCrop }, R.string.editor_pole_crop),
            EditorToolItem(EditorToolPole.PRESETS, { it.actionPalette }, R.string.editor_pole_presets)
        )
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(AppDimens.CornerRadiusMedium),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = AppConstants.OPACITY_CONTAINER_HIGH),
        border = BorderStroke(
            AppDimens.BorderThin,
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = AppConstants.OPACITY_BORDER_SUBTLE)
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppDimens.SpacingExtraSmall, vertical = AppDimens.SpacingExtraSmall),
            horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingMicro),
            verticalAlignment = Alignment.CenterVertically
        ) {
            tools.forEach { tool ->
                val isSelected = activeTool == tool.id
                val hasModifications = tool.id in activeModifications
                val isMuted = tool.id in mutedToolIds

                val targetBgColor = if (isSelected) {
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)
                } else {
                    Color.Transparent
                }
                val targetContentColor = if (isSelected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }

                val animatedBg by animateColorAsState(
                    targetValue = targetBgColor,
                    animationSpec = tween(durationMillis = 180),
                    label = "toolBg" // GUARD_ALLOW
                )
                val animatedContentColor by animateColorAsState(
                    targetValue = targetContentColor,
                    animationSpec = tween(durationMillis = 180),
                    label = "toolContent" // GUARD_ALLOW
                )

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = AppDimens.MinInteractiveTarget)
                        .clip(RoundedCornerShape(AppDimens.CornerRadiusMedium))
                        .background(animatedBg)
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSelectTool(tool.id)
                        }
                        .alpha(if (isMuted) 0.55f else 1f)
                        .padding(horizontal = AppDimens.SpacingMicro, vertical = AppDimens.SpacingExtraSmall),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Box(
                        modifier = Modifier.width(AppDimens.IconLarge),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = tool.iconProvider(iconSet),
                            contentDescription = stringResource(tool.labelRes),
                            tint = animatedContentColor,
                            modifier = Modifier.size(AppDimens.IconNormal)
                        )
                        if (hasModifications || isMuted) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .size(AppDimens.SubTabDotSize)
                                    .clip(CircleShape)
                                    .background(
                                        if (isMuted) MaterialTheme.szlColors.warning
                                        else MaterialTheme.szlColors.toolActiveDot
                                    )
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(AppDimens.SpacingMicro))
                    Text(
                        text = stringResource(tool.labelRes),
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                        color = animatedContentColor
                    )
                }
            }
        }
    }
}
