package com.stealzalut.mobile.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import com.stealzalut.mobile.R
import com.stealzalut.mobile.core.AppConstants
import com.stealzalut.mobile.core.AppDimens
import com.stealzalut.mobile.ui.theme.icons
import com.stealzalut.mobile.ui.theme.szlColors
import com.stealzalut.mobile.ui.viewmodel.studio.FilmstripLutItem
import kotlin.math.roundToInt

/**
 * Horizontal live 256px LUT filmstrip matching Figma `LiveLutFilmstrip` / `SzlFilmstripItem` (`3:28`).
 * - 1st tap: applies LUT
 * - 2nd tap on active LUT: expands inline intensity slider
 * - Long press: pins item to Slot A for A/B comparison
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LiveLutFilmstrip(
    items: List<FilmstripLutItem>,
    activeLutId: String,
    pinnedSlotALutId: String?,
    isAbMode: Boolean,
    inlineIntensityLutId: String?,
    activeIntensity: Float,
    onTapItem: (FilmstripLutItem) -> Unit,
    onLongPressItem: (FilmstripLutItem) -> Unit,
    onIntensityChange: (Float) -> Unit,
    onAddReferenceClick: () -> Unit,
    modifier: Modifier = Modifier,
    onRemoveItem: (FilmstripLutItem) -> Unit = {},
    onIntensityChangeFinished: (() -> Unit)? = null
) {
    val haptic = LocalHapticFeedback.current

    Column(modifier = modifier.fillMaxWidth()) {
        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface),
            contentPadding = PaddingValues(
                horizontal = AppDimens.SpacingStandard,
                vertical = AppDimens.SpacingNormal
            ),
            horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingNormal),
            verticalAlignment = Alignment.CenterVertically
        ) {
            items(items, key = { "lut_${it.id}" }) { item ->
                val isSlotA = isAbMode && item.id == pinnedSlotALutId
                val isActive = item.id == activeLutId
                val borderColor = when {
                    isSlotA -> MaterialTheme.szlColors.slotAAccent
                    isActive -> MaterialTheme.colorScheme.primary
                    else -> MaterialTheme.colorScheme.outline
                }
                val borderWidth = if (isActive || isSlotA) AppDimens.BorderThick else AppDimens.BorderThin
                val labelText = when {
                    isSlotA -> stringResource(R.string.studio_live_filmstrip_slot_a_prefix, item.label)
                    isAbMode && isActive -> stringResource(R.string.studio_live_filmstrip_slot_b_prefix, item.label)
                    isActive && !item.isOriginal -> stringResource(
                        R.string.studio_live_filmstrip_active_pct,
                        item.label,
                        (activeIntensity * AppConstants.INTENSITY_PERCENT_MULTIPLIER).roundToInt()
                    )
                    else -> item.label
                }
                val labelColor = when {
                    isSlotA -> MaterialTheme.szlColors.slotAAccent
                    isActive -> MaterialTheme.colorScheme.primary
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                }

                Column(
                    modifier = Modifier
                        .width(AppDimens.FilmstripItemWidth)
                        .height(AppDimens.FilmstripItemHeight)
                        .clip(RoundedCornerShape(AppDimens.CornerRadiusNormal))
                        .combinedClickable(
                            role = Role.Button,
                            onClick = { onTapItem(item) },
                            onLongClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onLongPressItem(item)
                            }
                        ),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(AppDimens.SpacingExtraSmall)
                ) {
                    Box(
                        modifier = Modifier
                            .size(AppDimens.FilmstripThumbSize)
                            .clip(RoundedCornerShape(AppDimens.CornerRadiusNormal))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .border(
                                width = borderWidth,
                                color = borderColor,
                                shape = RoundedCornerShape(AppDimens.CornerRadiusNormal)
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        val bmp = item.previewBitmap
                        if (bmp != null && !bmp.isRecycled) {
                            val imageBitmap = remember(bmp) { bmp.asImageBitmap() }
                            Image(
                                bitmap = imageBitmap,
                                contentDescription = item.label,
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Crop
                            )
                        } else {
                            Icon(
                                imageVector = MaterialTheme.icons.toolColorGrading,
                                contentDescription = item.label,
                                tint = labelColor,
                                modifier = Modifier.size(AppDimens.IconNormal)
                            )
                        }

                        if (!item.isOriginal && !isAbMode) {
                            Surface(
                                shape = RoundedCornerShape(AppDimens.CornerRadiusPill),
                                color = MaterialTheme.colorScheme.background.copy(alpha = 0.85f),
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(AppDimens.SpacingMicro)
                                    .clip(RoundedCornerShape(AppDimens.CornerRadiusPill))
                                    .clickable(role = Role.Button) { onRemoveItem(item) }
                            ) {
                                Icon(
                                    imageVector = MaterialTheme.icons.actionClose,
                                    contentDescription = stringResource(R.string.studio_live_remove_item_desc),
                                    tint = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier
                                        .padding(AppDimens.SpacingMicro)
                                        .size(AppDimens.IconMicro)
                                )
                            }
                        }
                    }

                    Text(
                        text = labelText,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = if (isActive || isSlotA) FontWeight.SemiBold else FontWeight.Medium,
                        color = labelColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            item(key = "add_ref_tile") {
                Column(
                    modifier = Modifier
                        .width(AppDimens.FilmstripItemWidth)
                        .height(AppDimens.FilmstripItemHeight)
                        .clip(RoundedCornerShape(AppDimens.CornerRadiusNormal))
                        .clickable(role = Role.Button, onClick = onAddReferenceClick),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(AppDimens.SpacingExtraSmall)
                ) {
                    Surface(
                        modifier = Modifier.size(AppDimens.FilmstripThumbSize),
                        shape = RoundedCornerShape(AppDimens.CornerRadiusNormal),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(AppDimens.BorderThin, MaterialTheme.colorScheme.outline)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = MaterialTheme.icons.actionAdd,
                                contentDescription = stringResource(R.string.studio_live_filmstrip_add_explorer),
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(AppDimens.IconMedium)
                            )
                        }
                    }
                    Text(
                        text = stringResource(R.string.studio_live_filmstrip_add_explorer),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
