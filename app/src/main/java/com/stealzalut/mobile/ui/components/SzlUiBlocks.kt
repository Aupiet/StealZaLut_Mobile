package com.stealzalut.mobile.ui.components

import android.graphics.Bitmap
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import com.stealzalut.mobile.R
import com.stealzalut.mobile.core.AppConstants
import com.stealzalut.mobile.core.AppDimens
import com.stealzalut.mobile.core.image.SampledBitmapLoader
import com.stealzalut.mobile.core.image.ThumbnailMemoryCache
import com.stealzalut.mobile.data.cache.RecentSourcePhoto
import com.stealzalut.mobile.ui.theme.LocalFontSpec
import com.stealzalut.mobile.ui.theme.icons
import com.stealzalut.mobile.ui.theme.szlColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Shared top screen header: Playfair Display title, optional subtitle, and optional trailing pill action.
 * Reused across Bibliothèque (`ProfileScreen`), Réglages (`SettingsScreen`), Studio, Maintenance & Guide.
 */
@Composable
fun SzlScreenTopBar(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    showBottomDivider: Boolean = false,
    trailingAction: (@Composable () -> Unit)? = null
) {
    val titleFont = LocalFontSpec.current.title
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = AppDimens.TopAppBarHeight),
            horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingMedium),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (!subtitle.isNullOrBlank()) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(AppDimens.SpacingMicro)
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.headlineSmall,
                        fontFamily = titleFont,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            } else {
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineSmall,
                    fontFamily = titleFont,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }
            if (trailingAction != null) {
                trailingAction()
            }
        }
        SzlScrollHairlineDivider(visible = showBottomDivider)
    }
}

/**
 * Subtle hairline divider anchored under pinned headers when the scrolled content moves underneath.
 */
@Composable
fun SzlScrollHairlineDivider(
    visible: Boolean,
    modifier: Modifier = Modifier
) {
    val dividerAlpha by animateFloatAsState(
        targetValue = if (visible) AppConstants.OPACITY_DIVIDER_PROMINENT else 0f,
        animationSpec = tween(durationMillis = AppConstants.ANIM_DURATION_FAST_MS),
        label = "scrollDividerAlpha" // GUARD_ALLOW
    )
    HorizontalDivider(
        modifier = modifier.fillMaxWidth(),
        thickness = AppDimens.DividerThickness,
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = dividerAlpha)
    )
}

/**
 * Compact pill button with guaranteed >= 48dp accessible touch target via [minimumInteractiveComponentSize],
 * avoiding oversized vertical visual bloat while staying WCAG AA compliant.
 */
@Composable
fun SzlHeaderPillButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    hapticEnabled: Boolean = true,
    containerColor: Color = MaterialTheme.colorScheme.surfaceVariant,
    contentColor: Color = MaterialTheme.colorScheme.onSurface,
    borderColor: Color? = MaterialTheme.colorScheme.outlineVariant,
    leadingIcon: ImageVector? = null
) {
    val haptic = LocalHapticFeedback.current
    val resolvedContainer = if (enabled) {
        containerColor
    } else {
        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = AppConstants.OPACITY_DISABLED_CONTAINER)
    }
    val resolvedContent = if (enabled) {
        contentColor
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = AppConstants.OPACITY_DISABLED_LABEL)
    }
    val resolvedBorder = borderColor?.let {
        if (enabled) it else MaterialTheme.colorScheme.outlineVariant.copy(alpha = AppConstants.OPACITY_BORDER_SUBTLE)
    }
    Surface(
        onClick = {
            if (hapticEnabled) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
            onClick()
        },
        enabled = enabled,
        shape = CircleShape,
        color = resolvedContainer,
        border = resolvedBorder?.let { BorderStroke(AppDimens.BorderThin, it) },
        modifier = modifier.minimumInteractiveComponentSize()
    ) {
        Row(
            modifier = Modifier.padding(
                horizontal = AppDimens.SpacingStandard,
                vertical = AppDimens.SpacingMedium
            ),
            horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingSmall),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = resolvedContent,
                    modifier = Modifier.size(AppDimens.IconMicro)
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = resolvedContent,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

/**
 * Modular independent block card used across Settings, Studio, Maintenance, Guide, and Dialogs.
 */
@Composable
fun SzlBlockCard(
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surface,
    borderColor: Color = MaterialTheme.colorScheme.outlineVariant,
    contentSpacing: Dp = AppDimens.SpacingLarge,
    contentPadding: Dp = AppDimens.SpacingStandard,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        shape = RoundedCornerShape(AppDimens.CornerRadiusLarge),
        color = containerColor,
        border = BorderStroke(AppDimens.BorderThin, borderColor),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(contentPadding),
            verticalArrangement = Arrangement.spacedBy(contentSpacing),
            content = content
        )
    }
}

/**
 * Monospace uppercase block header with optional trailing badge or action.
 */
@Composable
fun SzlBlockHeader(
    title: String,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null
) {
    val monoFont = LocalFontSpec.current.mono
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelSmall,
            fontFamily = monoFont,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (trailing != null) {
            trailing()
        }
    }
}

/**
 * Tactile selectable chip (>= 48dp touch height) reused for 17³/33³/65³ LUT sizes,
 * segmented tabs, export formats, resolutions, color spaces, guide filters, and carousel actions.
 */
@Composable
fun SzlTactileChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    useMonoFont: Boolean = false,
    leadingIcon: ImageVector? = null,
    unselectedContainerColor: Color = MaterialTheme.colorScheme.surfaceVariant,
    showBorderWhenUnselected: Boolean = true,
    horizontalPadding: Dp = AppDimens.SpacingLarge
) {
    val monoFont = LocalFontSpec.current.mono
    val haptic = LocalHapticFeedback.current
    val resolvedContainer = when {
        !enabled -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = AppConstants.OPACITY_DISABLED_CONTAINER)
        selected -> MaterialTheme.colorScheme.primary
        else -> unselectedContainerColor
    }
    val contentTint = when {
        !enabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = AppConstants.OPACITY_DISABLED_LABEL)
        selected -> MaterialTheme.colorScheme.onPrimary
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val animatedContainerColor by animateColorAsState(
        targetValue = resolvedContainer,
        animationSpec = tween(durationMillis = AppConstants.ANIM_DURATION_STANDARD_MS),
        label = "chipContainer"
    )
    val animatedContentTint by animateColorAsState(
        targetValue = contentTint,
        animationSpec = tween(durationMillis = AppConstants.ANIM_DURATION_STANDARD_MS),
        label = "chipContent"
    )
    Surface(
        onClick = {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onClick()
        },
        enabled = enabled,
        shape = RoundedCornerShape(AppDimens.CornerRadiusCard),
        color = animatedContainerColor,
        border = if (!selected && showBorderWhenUnselected) {
            BorderStroke(
                AppDimens.BorderThin,
                if (enabled) MaterialTheme.colorScheme.outlineVariant
                else MaterialTheme.colorScheme.outlineVariant.copy(alpha = AppConstants.OPACITY_BORDER_SUBTLE)
            )
        } else {
            null
        },
        modifier = modifier.defaultMinSize(minHeight = AppDimens.MinInteractiveTarget)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingExtraSmall, Alignment.CenterHorizontally),
            modifier = Modifier.padding(
                horizontal = horizontalPadding,
                vertical = AppDimens.SpacingMedium
            )
        ) {
            if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = animatedContentTint,
                    modifier = Modifier.size(AppDimens.IconMicro)
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontFamily = if (useMonoFont) monoFont else null,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = animatedContentTint,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Unified tactile action / value / choice row (>= 56dp height) matching Figma V9.
 * Reused across Settings selector rows, Maintenance row, Guide list, BottomSheet choices, and Preset actions.
 */
@Composable
fun SzlActionRow(
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    subtitle: String? = null,
    valueBadge: String? = null,
    valueBadgeHighlighted: Boolean = false,
    leadingIcon: ImageVector? = null,
    showChevron: Boolean = false,
    selected: Boolean = false,
    isDestructive: Boolean = false,
    containerColor: Color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
    borderColor: Color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
    trailingContent: (@Composable () -> Unit)? = null
) {
    val haptic = LocalHapticFeedback.current
    val resolvedContainer = if (enabled) {
        containerColor
    } else {
        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = AppConstants.OPACITY_DISABLED_CONTAINER)
    }
    val resolvedBorder = if (enabled) {
        borderColor
    } else {
        MaterialTheme.colorScheme.outlineVariant.copy(alpha = AppConstants.OPACITY_BORDER_SUBTLE)
    }
    val contentTint = when {
        !enabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = AppConstants.OPACITY_DISABLED_LABEL)
        isDestructive -> MaterialTheme.colorScheme.error
        selected -> MaterialTheme.colorScheme.onPrimaryContainer
        else -> MaterialTheme.colorScheme.onSurface
    }
    val animatedContainerColor by animateColorAsState(
        targetValue = resolvedContainer,
        animationSpec = tween(durationMillis = AppConstants.ANIM_DURATION_STANDARD_MS),
        label = "actionRowContainer"
    )
    val animatedBorderColor by animateColorAsState(
        targetValue = resolvedBorder,
        animationSpec = tween(durationMillis = AppConstants.ANIM_DURATION_STANDARD_MS),
        label = "actionRowBorder"
    )
    Surface(
        onClick = {
            haptic.performHapticFeedback(
                if (isDestructive) HapticFeedbackType.LongPress else HapticFeedbackType.TextHandleMove
            )
            onClick()
        },
        enabled = enabled,
        shape = RoundedCornerShape(AppDimens.CornerRadiusCard),
        color = animatedContainerColor,
        border = BorderStroke(AppDimens.BorderThin, animatedBorderColor),
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = AppDimens.SettingsRowMinHeight)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppDimens.SpacingStandard, vertical = AppDimens.SpacingNormal),
            horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingMedium),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = when {
                        !enabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = AppConstants.OPACITY_DISABLED_LABEL)
                        isDestructive -> MaterialTheme.colorScheme.error
                        else -> MaterialTheme.colorScheme.primary
                    },
                    modifier = Modifier.size(AppDimens.IconNormal)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                    color = contentTint,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (!valueBadge.isNullOrBlank()) {
                Surface(
                    shape = CircleShape,
                    color = if (valueBadgeHighlighted) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surface
                    }
                ) {
                    Text(
                        text = valueBadge,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = if (valueBadgeHighlighted) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(
                            horizontal = AppDimens.SpacingNormal,
                            vertical = AppDimens.SpacingExtraSmall
                        )
                    )
                }
            }
            if (trailingContent != null) {
                trailingContent()
            }
            if (selected) {
                Icon(
                    imageVector = MaterialTheme.icons.statusCheck,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(AppDimens.IconNormal)
                )
            } else if (showChevron) {
                Icon(
                    imageVector = MaterialTheme.icons.actionChevronRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(AppDimens.IconSmall)
                )
            }
        }
    }
}

/**
 * Shared ModalBottomSheet chrome with consistent header, navigation bar padding, and optional scroll.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SzlBottomSheetContainer(
    title: String?,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    scrollable: Boolean = false,
    showClosePill: Boolean = false,
    containerColor: Color = MaterialTheme.colorScheme.surface,
    headerTrailing: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = containerColor,
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = modifier
    ) {
        val scrollModifier = if (scrollable) Modifier.verticalScroll(rememberScrollState()) else Modifier
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .then(scrollModifier)
                .padding(horizontal = AppDimens.SpacingSpacious, vertical = AppDimens.SpacingSmall)
                .padding(bottom = AppDimens.SpacingMedium),
            verticalArrangement = Arrangement.spacedBy(AppDimens.SpacingMedium)
        ) {
            if (!title.isNullOrBlank() || showClosePill || headerTrailing != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingSmall),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        if (!title.isNullOrBlank()) {
                            Text(
                                text = title,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (!subtitle.isNullOrBlank()) {
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    if (headerTrailing != null) {
                        headerTrailing()
                    }
                    if (showClosePill) {
                        SzlHeaderPillButton(
                            label = stringResource(R.string.carousel_close),
                            onClick = onDismiss,
                            borderColor = null
                        )
                    }
                }
            }
            content()
        }
    }
}

/**
 * Unified Figma V9 Live Theme Preview Card (Screens 25 & 26).
 * Displays theme title + status pill on top, live tinted gradient bar in middle,
 * and either an inline Apply button (Carousel) or mini editor tab chips (LUT Theme Sheet).
 */
@Composable
fun SzlThemePreviewCard(
    title: String,
    badgeLabel: String,
    scheme: ColorScheme,
    isActive: Boolean,
    modifier: Modifier = Modifier,
    applyButtonLabel: String? = null,
    onApplyClick: (() -> Unit)? = null,
    showMiniEditorChips: Boolean = false
) {
    Surface(
        shape = RoundedCornerShape(AppDimens.CornerRadiusLarge),
        color = scheme.background,
        border = BorderStroke(
            width = if (isActive || applyButtonLabel != null) AppDimens.BorderMedium else AppDimens.BorderThin,
            color = if (isActive || onApplyClick != null) scheme.primary else scheme.outline
        ),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(AppDimens.SpacingLarge),
            verticalArrangement = Arrangement.spacedBy(AppDimens.SpacingNormal)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = scheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Surface(
                    shape = CircleShape,
                    color = scheme.primaryContainer
                ) {
                    Text(
                        text = badgeLabel,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = scheme.onPrimaryContainer,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(
                            horizontal = AppDimens.SpacingMedium,
                            vertical = AppDimens.SpacingMicro
                        )
                    )
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(AppDimens.ThemeCardPreviewBarHeight)
                    .clip(RoundedCornerShape(AppDimens.CornerRadiusNormal))
                    .background(
                        Brush.horizontalGradient(
                            listOf(scheme.surface, scheme.primaryContainer, scheme.primary)
                        )
                    )
            )

            if (showMiniEditorChips) {
                Row(horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingMedium)) {
                    MiniThemeChip(
                        label = stringResource(R.string.studio_live_tab_looks),
                        container = scheme.primary,
                        content = scheme.onPrimary
                    )
                    MiniThemeChip(
                        label = stringResource(R.string.studio_live_tab_settings),
                        container = scheme.surface,
                        content = scheme.onSurfaceVariant
                    )
                    MiniThemeChip(
                        label = stringResource(R.string.studio_live_tab_zones),
                        container = scheme.surface,
                        content = scheme.onSurfaceVariant
                    )
                }
            }

            if (applyButtonLabel != null && onApplyClick != null) {
                val haptic = LocalHapticFeedback.current
                Button(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onApplyClick()
                    },
                    enabled = !isActive,
                    shape = RoundedCornerShape(AppDimens.CornerRadiusCard),
                    border = if (isActive) BorderStroke(AppDimens.BorderThin, scheme.outlineVariant) else null,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = scheme.primary,
                        contentColor = scheme.onPrimary,
                        disabledContainerColor = scheme.surfaceVariant,
                        disabledContentColor = scheme.onSurfaceVariant
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = AppDimens.MinInteractiveTarget)
                ) {
                    if (isActive) {
                        Icon(
                            imageVector = MaterialTheme.icons.statusCheck,
                            contentDescription = null,
                            modifier = Modifier.size(AppDimens.IconMicro)
                        )
                        Spacer(modifier = Modifier.width(AppDimens.SpacingExtraSmall))
                    }
                    Text(
                        text = applyButtonLabel,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun MiniThemeChip(
    label: String,
    container: Color,
    content: Color
) {
    Surface(
        shape = CircleShape,
        color = container
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = content,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.padding(
                horizontal = AppDimens.SpacingLarge,
                vertical = AppDimens.SpacingExtraSmall
            )
        )
    }
}

/**
 * Unified 2-column media card reused across Library -> Presets and Editor -> In-progress Projects.
 * Decodes thumbnails asynchronously via [ThumbnailMemoryCache] (via [PresetThumbnailImage]).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SzlMediaCard(
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    thumbnailPath: String? = null,
    referenceImagePath: String? = null,
    paletteHexes: List<String> = emptyList(),
    previewBitmapOverride: Bitmap? = null,
    subtitle: String? = null,
    swatches: List<String>? = null,
    topBadge: String? = null,
    onMenuClick: (() -> Unit)? = null,
    menuContentDescription: String? = null,
    onLongClick: (() -> Unit)? = null,
    thumbnailHeight: Dp = AppDimens.PresetThumbHeightV9,
    selected: Boolean = false
) {
    val monoFont = LocalFontSpec.current.mono
    val shape = RoundedCornerShape(AppDimens.CornerRadiusLarge)

    Surface(
        shape = shape,
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = if (selected) AppDimens.BorderMedium else AppDimens.BorderThin,
            color = if (selected) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = AppConstants.OPACITY_BORDER_SUBTLE)
            }
        ),
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .combinedClickable(
                role = Role.Button,
                onClick = onClick,
                onLongClick = onLongClick
            )
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(thumbnailHeight)
                    .background(MaterialTheme.szlColors.photoDarkroom),
                contentAlignment = Alignment.Center
            ) {
                val hasVisualSource = !thumbnailPath.isNullOrBlank() ||
                    !referenceImagePath.isNullOrBlank() ||
                    paletteHexes.isNotEmpty() ||
                    previewBitmapOverride != null
                if (hasVisualSource) {
                    PresetThumbnailImage(
                        thumbnailPath = thumbnailPath,
                        referenceImagePath = referenceImagePath,
                        paletteHexes = paletteHexes,
                        previewBitmapOverride = previewBitmapOverride,
                        contentDescription = title,
                        showFallbackSwatchStrip = false,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        imageVector = MaterialTheme.icons.actionCamera,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(AppDimens.IconMedium)
                    )
                }

                if (!topBadge.isNullOrBlank()) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.szlColors.overlayOnImage,
                        modifier = Modifier
                            .align(if (onMenuClick != null) Alignment.TopStart else Alignment.TopEnd)
                            .padding(AppDimens.SpacingMedium)
                    ) {
                        Text(
                            text = topBadge,
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = monoFont,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.szlColors.onOverlayOnImage,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(
                                horizontal = AppDimens.SpacingMedium,
                                vertical = AppDimens.SpacingExtraSmall
                            )
                        )
                    }
                }

                if (onMenuClick != null) {
                    IconButton(
                        onClick = onMenuClick,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .size(AppDimens.MinInteractiveTarget)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(AppDimens.ViewportButtonSize)
                                .clip(CircleShape)
                                .background(MaterialTheme.szlColors.overlayOnImage),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = MaterialTheme.icons.actionMenu,
                                contentDescription = menuContentDescription,
                                tint = MaterialTheme.szlColors.onOverlayOnImage,
                                modifier = Modifier.size(AppDimens.IconSmall)
                            )
                        }
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = AppDimens.SpacingLarge, vertical = AppDimens.SpacingNormal),
                verticalArrangement = Arrangement.spacedBy(AppDimens.SpacingSmall)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingMicro)
                ) {
                    if (selected) {
                        Icon(
                            imageVector = MaterialTheme.icons.statusCheck,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(AppDimens.IconMicro)
                        )
                    }
                    Text(
                        text = title,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (swatches != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingExtraSmall)
                    ) {
                        for (slot in 0 until 4) {
                            val hex = swatches.getOrNull(slot)
                            val color = if (hex != null) {
                                parseHexSafely(hex, MaterialTheme.colorScheme.surfaceVariant)
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant
                            }
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(AppDimens.PresetSwatchBarHeight)
                                    .clip(RoundedCornerShape(AppDimens.CornerRadiusMicro))
                                    .background(color)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Immutable
data class SzlSubTabItem(
    val id: Int,
    val label: String,
    val hasModifications: Boolean = false
)

/**
 * Unified pill sub-tab bar with optional lossless bypass toggle (Actif / Masqué) and section Reset.
 */
@Composable
fun SzlSubTabBar(
    tabs: List<SzlSubTabItem>,
    selectedTabId: Int,
    onSelectTab: (Int) -> Unit,
    modifier: Modifier = Modifier,
    titleWhenSingleTab: String? = null,
    isMuted: Boolean? = null,
    onToggleMuted: (() -> Unit)? = null,
    onReset: (() -> Unit)? = null,
    canReset: Boolean = true
) {
    val haptic = LocalHapticFeedback.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = AppDimens.SpacingExtraSmall),
        horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingSmall),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (tabs.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingExtraSmall),
                verticalAlignment = Alignment.CenterVertically
            ) {
                tabs.forEach { tab ->
                    val isSelected = tab.id == selectedTabId
                    Surface(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSelectTab(tab.id)
                        },
                        shape = CircleShape,
                        color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                        border = BorderStroke(
                            AppDimens.BorderThin,
                            if (isSelected) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.outlineVariant.copy(alpha = AppConstants.OPACITY_BORDER_SUBTLE)
                        ),
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Row(
                            modifier = Modifier.padding(
                                horizontal = AppDimens.SpacingNormal,
                                vertical = AppDimens.SpacingSmall
                            ),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingExtraSmall)
                        ) {
                            Text(
                                text = tab.label,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                softWrap = false
                            )
                            if (tab.hasModifications) {
                                Box(
                                    modifier = Modifier
                                        .size(AppDimens.SubTabDotSize)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.szlColors.toolActiveDot)
                                )
                            }
                        }
                    }
                }
            }
        } else {
            Text(
                text = titleWhenSingleTab.orEmpty(),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
        }

        if (isMuted != null && onToggleMuted != null) {
            val statusBg = if (isMuted) MaterialTheme.szlColors.warningContainer else MaterialTheme.szlColors.successContainer
            val statusTint = if (isMuted) MaterialTheme.szlColors.warning else MaterialTheme.szlColors.success
            Surface(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onToggleMuted()
                },
                shape = CircleShape,
                color = statusBg,
                border = BorderStroke(AppDimens.BorderThin, statusTint.copy(alpha = AppConstants.OPACITY_BORDER_MEDIUM)),
                modifier = Modifier.minimumInteractiveComponentSize()
            ) {
                Row(
                    modifier = Modifier.padding(
                        horizontal = AppDimens.SpacingMedium,
                        vertical = AppDimens.SpacingSmall
                    ),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingExtraSmall)
                ) {
                    Icon(
                        imageVector = if (isMuted) MaterialTheme.icons.actionVisibilityOff else MaterialTheme.icons.actionVisibilityOn,
                        contentDescription = null,
                        tint = statusTint,
                        modifier = Modifier.size(AppDimens.IconMicro)
                    )
                    Text(
                        text = stringResource(
                            if (isMuted) R.string.editor_tool_status_muted else R.string.editor_tool_status_active
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = statusTint,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }

        if (onReset != null) {
            Surface(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onReset()
                },
                enabled = canReset,
                shape = CircleShape,
                color = if (canReset) {
                    MaterialTheme.colorScheme.surface
                } else {
                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = AppConstants.OPACITY_DISABLED_CONTAINER)
                },
                border = BorderStroke(
                    AppDimens.BorderThin,
                    MaterialTheme.colorScheme.outlineVariant.copy(
                        alpha = if (canReset) AppConstants.OPACITY_BORDER_MEDIUM else AppConstants.OPACITY_BORDER_SUBTLE
                    )
                ),
                modifier = Modifier.minimumInteractiveComponentSize()
            ) {
                Row(
                    modifier = Modifier.padding(
                        horizontal = AppDimens.SpacingMedium,
                        vertical = AppDimens.SpacingSmall
                    ),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingExtraSmall)
                ) {
                    Icon(
                        imageVector = MaterialTheme.icons.actionReset,
                        contentDescription = null,
                        tint = if (canReset) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = AppConstants.OPACITY_DISABLED_LABEL)
                        },
                        modifier = Modifier.size(AppDimens.IconMicro)
                    )
                    Text(
                        text = stringResource(R.string.editor_btn_reset),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = if (canReset) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = AppConstants.OPACITY_DISABLED_LABEL)
                        },
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
    }
}

/**
 * Shared horizontal strip of cached recent photos (7d LRU) backed by [ThumbnailMemoryCache].
 * Reused across Editor landing, Studio landing, Darkroom Photo Picker, and RecentPhotosBottomSheet.
 */
@Composable
fun SzlRecentPhotosStrip(
    recentPhotos: List<RecentSourcePhoto>,
    onSelectPhoto: (RecentSourcePhoto) -> Unit,
    modifier: Modifier = Modifier,
    currentSourcePath: String? = null,
    currentSourceId: String? = null,
    currentLabel: String? = null,
    onRemovePhoto: ((String) -> Unit)? = null,
    thumbSize: Dp = AppDimens.RecentStripThumbSize,
    previewBitmaps: Map<String, Bitmap> = emptyMap()
) {
    LazyRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingMedium)
    ) {
        items(recentPhotos, key = { "recent_strip_${it.id}" }) { photo ->
            val thumbPath = photo.thumbnailPath ?: photo.cachedSourcePath
            val overrideBmp = previewBitmaps[photo.id]
            val cachedInitial = remember(thumbPath, overrideBmp) {
                overrideBmp ?: thumbPath?.let { path ->
                    ThumbnailMemoryCache.get(ThumbnailMemoryCache.buildKey(path, 200))
                }
            }
            val thumb by produceState<Bitmap?>(initialValue = cachedInitial, thumbPath, overrideBmp) {
                if (cachedInitial != null) {
                    value = cachedInitial
                    return@produceState
                }
                if (thumbPath.isNullOrBlank()) return@produceState
                value = withContext(Dispatchers.IO) {
                    SampledBitmapLoader.decodeFileCached(File(thumbPath), maxDimension = 200)
                }
            }
            val isCurrent = (currentSourceId != null && (
                photo.id == currentSourceId ||
                    photo.sourceUriString == currentSourceId ||
                    photo.cachedSourcePath == currentSourceId
                )) || (currentSourcePath != null && (
                photo.cachedSourcePath == currentSourcePath ||
                    photo.sourceUriString == currentSourcePath
                ))

            Column(
                modifier = Modifier
                    .width(thumbSize)
                    .clip(RoundedCornerShape(AppDimens.CornerRadiusNormal))
                    .clickable(role = Role.Button) { onSelectPhoto(photo) },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(AppDimens.SpacingExtraSmall)
            ) {
                Box(
                    modifier = Modifier
                        .size(thumbSize)
                        .clip(RoundedCornerShape(AppDimens.CornerRadiusNormal))
                        .background(MaterialTheme.szlColors.photoDarkroom)
                        .border(
                            width = if (isCurrent) AppDimens.BorderThick else AppDimens.BorderThin,
                            color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                            shape = RoundedCornerShape(AppDimens.CornerRadiusNormal)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    val active = thumb
                    if (active != null && !active.isRecycled) {
                        val imageBitmap = remember(active) { active.asImageBitmap() }
                        Image(
                            bitmap = imageBitmap,
                            contentDescription = photo.displayName,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Icon(
                            imageVector = MaterialTheme.icons.actionAddPhoto,
                            contentDescription = photo.displayName,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(AppDimens.IconNormal)
                        )
                    }

                    if (onRemovePhoto != null) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .size(AppDimens.MinInteractiveTarget)
                                .clickable(role = Role.Button) { onRemovePhoto(photo.id) }
                                .padding(AppDimens.SpacingMicro),
                            contentAlignment = Alignment.TopEnd
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(AppDimens.RecentDeleteBadgeSize)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.szlColors.overlayOnImage),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = MaterialTheme.icons.actionClose,
                                    contentDescription = stringResource(R.string.recent_photos_remove_cd),
                                    tint = MaterialTheme.szlColors.onOverlayOnImage,
                                    modifier = Modifier.size(AppDimens.RecentDeleteIconSize)
                                )
                            }
                        }
                    }
                }
                Text(
                    text = if (isCurrent && !currentLabel.isNullOrBlank()) currentLabel else photo.displayName,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                    color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
