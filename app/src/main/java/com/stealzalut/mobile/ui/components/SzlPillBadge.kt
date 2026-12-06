package com.stealzalut.mobile.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import com.stealzalut.mobile.core.AppDimens
import com.stealzalut.mobile.ui.theme.szlColors

enum class SzlPillStyle {
    ACTIVE_PRIMARY,
    INACTIVE,
    PRIMARY_CONTAINER,
    SLOT_A_CYAN,
    SUCCESS_OUTLINE
}

/**
 * Compact pill chip matching Figma component `SzlPillBadge` (`3:31`) with strict design-system tokens.
 */
@Composable
fun SzlPillBadge(
    text: String,
    style: SzlPillStyle,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null,
    onClick: (() -> Unit)? = null,
    enforceMinTouchTarget: Boolean = onClick != null,
    useMonoFont: Boolean = false
) {
    val containerColor = when (style) {
        SzlPillStyle.ACTIVE_PRIMARY -> MaterialTheme.colorScheme.primary
        SzlPillStyle.INACTIVE -> MaterialTheme.colorScheme.surfaceVariant
        SzlPillStyle.PRIMARY_CONTAINER -> MaterialTheme.colorScheme.primaryContainer
        SzlPillStyle.SLOT_A_CYAN -> MaterialTheme.colorScheme.background
        SzlPillStyle.SUCCESS_OUTLINE -> MaterialTheme.colorScheme.background
    }
    val contentColor = when (style) {
        SzlPillStyle.ACTIVE_PRIMARY -> MaterialTheme.colorScheme.onPrimary
        SzlPillStyle.INACTIVE -> MaterialTheme.colorScheme.onSurfaceVariant
        SzlPillStyle.PRIMARY_CONTAINER -> MaterialTheme.colorScheme.onPrimaryContainer
        SzlPillStyle.SLOT_A_CYAN -> MaterialTheme.szlColors.slotAAccent
        SzlPillStyle.SUCCESS_OUTLINE -> MaterialTheme.szlColors.success
    }
    val border = when (style) {
        SzlPillStyle.ACTIVE_PRIMARY -> null
        SzlPillStyle.INACTIVE -> BorderStroke(AppDimens.BorderThin, MaterialTheme.colorScheme.outlineVariant)
        SzlPillStyle.PRIMARY_CONTAINER -> BorderStroke(AppDimens.BorderMedium, MaterialTheme.colorScheme.primary)
        SzlPillStyle.SLOT_A_CYAN -> BorderStroke(AppDimens.BorderMedium, MaterialTheme.szlColors.slotAAccent)
        SzlPillStyle.SUCCESS_OUTLINE -> BorderStroke(AppDimens.BorderThin, MaterialTheme.szlColors.success)
    }

    val shape = RoundedCornerShape(AppDimens.CornerRadiusPill)
    val haptic = LocalHapticFeedback.current
    val baseModifier = if (enforceMinTouchTarget) {
        modifier.defaultMinSize(
            minWidth = AppDimens.MinInteractiveTarget,
            minHeight = AppDimens.MinInteractiveTarget
        )
    } else {
        modifier
    }

    Box(
        modifier = baseModifier
            .clip(shape)
            .then(
                if (onClick != null) {
                    Modifier.clickable(role = Role.Button) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onClick()
                    }
                } else {
                    Modifier
                }
            ),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = shape,
            color = containerColor,
            border = border
        ) {
            Row(
                modifier = Modifier.padding(
                    horizontal = AppDimens.SpacingLarge,
                    vertical = AppDimens.SpacingSmall
                ),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingExtraSmall)
            ) {
                if (leadingIcon != null) {
                    Icon(
                        imageVector = leadingIcon,
                        contentDescription = null,
                        tint = contentColor,
                        modifier = Modifier.size(AppDimens.IconMicro)
                    )
                }
                Text(
                    text = text,
                    style = if (useMonoFont) MaterialTheme.typography.labelSmall else MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    color = contentColor,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
