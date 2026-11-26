package com.stealzalut.mobile.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.TransformableState
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import com.stealzalut.mobile.R
import com.stealzalut.mobile.core.AppConstants
import com.stealzalut.mobile.core.AppDimens
import com.stealzalut.mobile.data.model.ColorTransferMethod
import com.stealzalut.mobile.ui.theme.icons
import com.stealzalut.mobile.ui.theme.szlColors
import com.stealzalut.mobile.ui.viewmodel.studio.MatrixCompareMode
import com.stealzalut.mobile.ui.viewmodel.studio.MatrixTileItem
import com.stealzalut.mobile.ui.viewmodel.studio.TileSliderOverrides
import kotlin.math.roundToInt

/**
 * Modular 2x2 Synchronized Look Matrix Grid matching Figma V4 (`21:252`):
 * - Header: `4 Algos` | `4 LUTs` | `Libre` (`CUSTOM`)
 * - Tile top pill `#X Label • Algo` + Settings button (`onConfigureTile`)
 * - Tile bottom pill (`Int XX% • Peau YY%` in cyan if overridden, else `Défaut Auto`)
 * - Tap = select tile; Long-press = open `TileSliderOverrideSheet` for independent per-tile tuning.
 */
@Composable
fun LookMatrixGrid(
    matrixMode: MatrixCompareMode,
    tiles: List<MatrixTileItem>,
    selectedTileId: String?,
    totalTimeMs: Long,
    zoomScale: Float,
    panOffset: Offset,
    onTransformChange: (zoomDelta: Float, panDelta: Offset) -> Unit,
    onResetTransform: () -> Unit,
    onMatrixModeChange: (MatrixCompareMode) -> Unit,
    onSelectTile: (String) -> Unit,
    onCompareInAb: () -> Unit,
    onKeepSelected: () -> Unit,
    modifier: Modifier = Modifier,
    isRenderingMatrix: Boolean = false,
    editingSlidersTileId: String? = null,
    editingConfigTileId: String? = null,
    availableLutChoices: List<Pair<String, String>> = emptyList(),
    defaultIntensity: Float = 0.82f,
    defaultSkinProtection: Float = 0.72f,
    defaultPreserveLuminance: Float = 0.48f,
    defaultNeutralLock: Float = 0.35f,
    defaultPreserveVivid: Float = 0.30f,
    defaultSmoothSigma: Float = 0.0f,
    onOpenTileConfig: (String) -> Unit = {},
    onDismissTileConfig: () -> Unit = {},
    onUpdateTileConfig: (tileId: String, lutId: String, method: ColorTransferMethod) -> Unit = { _, _, _ -> },
    onOpenTileSliders: (String) -> Unit = {},
    onDismissTileSliders: () -> Unit = {},
    onUpdateTileSliders: (tileId: String, overrides: TileSliderOverrides) -> Unit = { _, _ -> },
    onPromoteTileToStudio: (String) -> Unit = {}
) {
    val transformableState: TransformableState = rememberTransformableState { zoomChange, offsetChange, _ ->
        onTransformChange(zoomChange, offsetChange)
    }

    val selectedTile = tiles.firstOrNull { it.id == selectedTileId } ?: tiles.firstOrNull()
    val editingSlidersTile = tiles.firstOrNull { it.id == editingSlidersTileId }
    val editingConfigTile = tiles.firstOrNull { it.id == editingConfigTileId }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.szlColors.photoDarkroom)
    ) {
        // Matrix Source Toggle Row (`4 Algos | 4 LUTs | Custom` + total render ms)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppDimens.SpacingStandard, vertical = AppDimens.SpacingMedium),
            horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingSmall),
            verticalAlignment = Alignment.CenterVertically
        ) {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingExtraSmall),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                item(key = "mtx_4algos") {
                    SzlPillBadge(
                        text = stringResource(R.string.matrix_mode_4_algos),
                        style = if (matrixMode == MatrixCompareMode.FOUR_ALGOS) SzlPillStyle.ACTIVE_PRIMARY else SzlPillStyle.INACTIVE,
                        enforceMinTouchTarget = false,
                        onClick = { onMatrixModeChange(MatrixCompareMode.FOUR_ALGOS) }
                    )
                }
                item(key = "mtx_4luts") {
                    SzlPillBadge(
                        text = stringResource(R.string.matrix_mode_4_luts),
                        style = if (matrixMode == MatrixCompareMode.FOUR_LUTS) SzlPillStyle.ACTIVE_PRIMARY else SzlPillStyle.INACTIVE,
                        enforceMinTouchTarget = false,
                        onClick = { onMatrixModeChange(MatrixCompareMode.FOUR_LUTS) }
                    )
                }
                item(key = "mtx_custom") {
                    SzlPillBadge(
                        text = stringResource(R.string.matrix_mode_custom),
                        style = if (matrixMode == MatrixCompareMode.CUSTOM) SzlPillStyle.ACTIVE_PRIMARY else SzlPillStyle.INACTIVE,
                        leadingIcon = if (matrixMode == MatrixCompareMode.CUSTOM) MaterialTheme.icons.statusCheck else null,
                        enforceMinTouchTarget = false,
                        onClick = { onMatrixModeChange(MatrixCompareMode.CUSTOM) }
                    )
                }
            }

            Text(
                text = stringResource(R.string.matrix_total_ms, totalTimeMs),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.szlColors.success,
                maxLines = 1
            )
        }

        // 2x2 Synchronized Grid
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(
                    start = AppDimens.SpacingMedium,
                    end = AppDimens.SpacingMedium,
                    bottom = AppDimens.SpacingMedium
                )
                .transformable(state = transformableState)
                .pointerInput(Unit) {
                    detectTapGestures(onDoubleTap = { onResetTransform() })
                },
            verticalArrangement = Arrangement.spacedBy(AppDimens.SpacingMedium)
        ) {
            val row0 = tiles.take(2)
            val row1 = tiles.drop(2).take(2)

            MatrixRow(
                rowTiles = row0,
                startSlotIndex = 0,
                selectedTileId = selectedTile?.id,
                isRenderingMatrix = isRenderingMatrix,
                zoomScale = zoomScale,
                panOffset = panOffset,
                onSelectTile = onSelectTile,
                onOpenTileConfig = onOpenTileConfig,
                onOpenTileSliders = onOpenTileSliders,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            )
            MatrixRow(
                rowTiles = row1,
                startSlotIndex = 2,
                selectedTileId = selectedTile?.id,
                isRenderingMatrix = isRenderingMatrix,
                zoomScale = zoomScale,
                panOffset = panOffset,
                onSelectTile = onSelectTile,
                onOpenTileConfig = onOpenTileConfig,
                onOpenTileSliders = onOpenTileSliders,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            )
        }

        if (editingSlidersTile != null) {
            TileSliderOverrideSheet(
                tile = editingSlidersTile,
                defaultParams = TileSliderOverrides(
                    intensity = defaultIntensity,
                    skinProtection = defaultSkinProtection,
                    preserveLuminance = defaultPreserveLuminance,
                    neutralLock = defaultNeutralLock,
                    preserveVivid = defaultPreserveVivid,
                    smoothSigma = defaultSmoothSigma
                ),
                onChangeLutAlgo = { onOpenTileConfig(editingSlidersTile.id) },
                onDismiss = onDismissTileSliders,
                onUpdateSliders = { overrides ->
                    onUpdateTileSliders(editingSlidersTile.id, overrides)
                },
                onPromoteToStudio = { onPromoteTileToStudio(editingSlidersTile.id) }
            )
        } else {
            // Standard Matrix Action Panel
            Surface(
                shape = RoundedCornerShape(
                    topStart = AppDimens.CornerRadiusModal,
                    topEnd = AppDimens.CornerRadiusModal
                ),
                color = MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(AppDimens.BorderThin, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = AppDimens.SpacingStandard, vertical = AppDimens.SpacingLarge),
                    verticalArrangement = Arrangement.spacedBy(AppDimens.SpacingNormal)
                ) {
                    if (selectedTile != null) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(R.string.matrix_selected_label, selectedTile.label),
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            SzlPillBadge(
                                text = stringResource(R.string.matrix_btn_change_lut_algo),
                                style = SzlPillStyle.INACTIVE,
                                leadingIcon = MaterialTheme.icons.navSettings,
                                enforceMinTouchTarget = false,
                                onClick = { onOpenTileSliders(selectedTile.id) }
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingNormal)
                    ) {
                        OutlinedButton(
                            onClick = onCompareInAb,
                            shape = RoundedCornerShape(AppDimens.CornerRadiusCard),
                            border = BorderStroke(AppDimens.BorderThin, MaterialTheme.colorScheme.outline),
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = AppDimens.MinInteractiveTarget)
                        ) {
                            Text(
                                text = stringResource(R.string.matrix_btn_compare_ab),
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Button(
                            onClick = onKeepSelected,
                            shape = RoundedCornerShape(AppDimens.CornerRadiusCard),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = AppDimens.MinInteractiveTarget)
                        ) {
                            Text(
                                text = stringResource(R.string.matrix_btn_keep_render),
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.width(AppDimens.SpacingExtraSmall))
                            Icon(
                                imageVector = MaterialTheme.icons.statusArrowForward,
                                contentDescription = null,
                                modifier = Modifier.size(AppDimens.IconMicro)
                            )
                        }
                    }
                }
            }
        }
    }

    if (editingConfigTile != null) {
        MatrixTileConfigBottomSheet(
            tile = editingConfigTile,
            availableLutChoices = availableLutChoices,
            onDismiss = onDismissTileConfig,
            onConfirm = { lutId, method ->
                onUpdateTileConfig(editingConfigTile.id, lutId, method)
                onDismissTileConfig()
            }
        )
    }
}

@Composable
private fun MatrixRow(
    rowTiles: List<MatrixTileItem>,
    startSlotIndex: Int,
    selectedTileId: String?,
    isRenderingMatrix: Boolean,
    zoomScale: Float,
    panOffset: Offset,
    onSelectTile: (String) -> Unit,
    onOpenTileConfig: (String) -> Unit,
    onOpenTileSliders: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingMedium)
    ) {
        rowTiles.forEachIndexed { offset, tile ->
            val slotNumber = (if (tile.slotIndex > 0) tile.slotIndex else startSlotIndex + offset) + 1
            MatrixTileCard(
                tile = tile,
                slotNumber = slotNumber,
                isSelected = tile.id == selectedTileId,
                isRendering = isRenderingMatrix,
                zoomScale = zoomScale,
                panOffset = panOffset,
                onClick = { onSelectTile(tile.id) },
                onLongClick = { onOpenTileSliders(tile.id) },
                onConfigureClick = { onOpenTileConfig(tile.id) },
                modifier = Modifier
                    .weight(1f)
                    .fillMaxSize()
            )
        }
        if (rowTiles.size < 2) {
            Box(modifier = Modifier.weight(1f))
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MatrixTileCard(
    tile: MatrixTileItem,
    slotNumber: Int,
    isSelected: Boolean,
    isRendering: Boolean,
    zoomScale: Float,
    panOffset: Offset,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onConfigureClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val shape = RoundedCornerShape(AppDimens.CornerRadiusCard)
    val borderColor = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
    val borderWidth = if (isSelected) AppDimens.BorderSelected else AppDimens.BorderThin
    val shortMethod = when (tile.method) {
        ColorTransferMethod.LOOK -> stringResource(R.string.studio_live_method_look_short)
        else -> tile.method.key.uppercase()
    }

    Box(
        modifier = modifier
            .clip(shape)
            .clipToBounds()
            .background(MaterialTheme.colorScheme.surface)
            .border(borderWidth, borderColor, shape)
            .combinedClickable(
                role = Role.Button,
                onClick = onClick,
                onLongClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onLongClick()
                }
            )
    ) {
        val bmp = tile.previewBitmap
        if (bmp != null && !bmp.isRecycled) {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = tile.label,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = zoomScale.coerceIn(AppConstants.ZOOM_SCALE_MIN, AppConstants.ZOOM_SCALE_MAX)
                        scaleY = zoomScale.coerceIn(AppConstants.ZOOM_SCALE_MIN, AppConstants.ZOOM_SCALE_MAX)
                        translationX = panOffset.x
                        translationY = panOffset.y
                    },
                contentScale = ContentScale.Crop
            )
        }

        if (isRendering) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background.copy(alpha = 0.35f)),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(AppDimens.IconNormal),
                    strokeWidth = AppDimens.BorderThick,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }

        // Top-left interactive slot header `#X LUT • Algo` + settings icon
        Surface(
            shape = RoundedCornerShape(AppDimens.CornerRadiusPill),
            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.background.copy(alpha = 0.9f),
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(AppDimens.SpacingSmall)
                .clip(RoundedCornerShape(AppDimens.CornerRadiusPill))
                .clickable(role = Role.Button, onClick = onConfigureClick)
        ) {
            Row(
                modifier = Modifier.padding(
                    horizontal = AppDimens.SpacingMedium,
                    vertical = AppDimens.SpacingMicro
                ),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingExtraSmall)
            ) {
                Text(
                    text = stringResource(R.string.matrix_tile_slot_title, slotNumber, tile.label, shortMethod),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Icon(
                    imageVector = MaterialTheme.icons.navSettings,
                    contentDescription = stringResource(R.string.matrix_tile_settings_desc),
                    tint = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(AppDimens.IconMicro)
                )
            }
        }

        // Bottom-left parameter summary pill (`Int XX% • Peau YY%` in cyan if customized, else `Défaut Auto`)
        Surface(
            shape = RoundedCornerShape(AppDimens.CornerRadiusPill),
            color = MaterialTheme.colorScheme.background.copy(alpha = 0.9f),
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(AppDimens.SpacingSmall)
        ) {
            val overrides = tile.overrideParams
            val statusText = if (overrides != null) {
                stringResource(
                    R.string.matrix_tile_override_summary,
                    (overrides.intensity * AppConstants.INTENSITY_PERCENT_MULTIPLIER).roundToInt(),
                    (overrides.skinProtection * AppConstants.INTENSITY_PERCENT_MULTIPLIER).roundToInt()
                )
            } else {
                stringResource(R.string.matrix_tile_default_auto)
            }
            Text(
                text = statusText,
                style = MaterialTheme.typography.labelSmall,
                color = if (overrides != null) MaterialTheme.szlColors.slotAAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(
                    horizontal = AppDimens.SpacingMedium,
                    vertical = AppDimens.SpacingMicro
                )
            )
        }
    }
}

@Composable
fun TileSliderOverrideSheet(
    tile: MatrixTileItem,
    defaultParams: TileSliderOverrides,
    onChangeLutAlgo: () -> Unit,
    onDismiss: () -> Unit,
    onUpdateSliders: (TileSliderOverrides) -> Unit,
    onPromoteToStudio: () -> Unit,
    modifier: Modifier = Modifier
) {
    val active = tile.overrideParams ?: defaultParams
    val slotNum = tile.slotIndex + 1

    Surface(
        shape = RoundedCornerShape(
            topStart = AppDimens.CornerRadiusModal,
            topEnd = AppDimens.CornerRadiusModal
        ),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(AppDimens.BorderMedium, MaterialTheme.colorScheme.primary),
        modifier = modifier
            .fillMaxWidth()
            .heightIn(max = AppDimens.MatrixTileConfigMaxHeight)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppDimens.SpacingSpacious, vertical = AppDimens.SpacingNormal)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(AppDimens.SpacingExtraSmall)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.matrix_tile_sliders_header, slotNum),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                SzlPillBadge(
                    text = stringResource(R.string.matrix_btn_change_lut_algo),
                    style = SzlPillStyle.INACTIVE,
                    enforceMinTouchTarget = false,
                    onClick = onChangeLutAlgo
                )
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(AppDimens.ViewportButtonSize)
                ) {
                    Icon(
                        imageVector = MaterialTheme.icons.actionClose,
                        contentDescription = stringResource(R.string.common_cancel),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(AppDimens.IconSmall)
                    )
                }
            }

            SzlSlider(
                title = stringResource(R.string.studio_live_slider_intensity),
                value = active.intensity,
                onValueChange = { onUpdateSliders(active.copy(intensity = it)) },
                min = 0f,
                max = 1f,
                step = 0.01f,
                defaultValue = defaultParams.intensity
            )
            SzlSlider(
                title = stringResource(R.string.studio_live_slider_skin_mlkit),
                value = active.skinProtection,
                onValueChange = { onUpdateSliders(active.copy(skinProtection = it)) },
                min = 0f,
                max = 1f,
                step = 0.01f,
                defaultValue = defaultParams.skinProtection
            )
            SzlSlider(
                title = stringResource(R.string.studio_live_slider_luma_lock),
                value = active.preserveLuminance,
                onValueChange = { onUpdateSliders(active.copy(preserveLuminance = it)) },
                min = 0f,
                max = 1f,
                step = 0.01f,
                defaultValue = defaultParams.preserveLuminance
            )
            SzlSlider(
                title = stringResource(R.string.studio_live_slider_neutral_axis),
                value = active.neutralLock,
                onValueChange = { onUpdateSliders(active.copy(neutralLock = it)) },
                min = 0f,
                max = 1f,
                step = 0.01f,
                defaultValue = defaultParams.neutralLock
            )
            SzlSlider(
                title = stringResource(R.string.studio_live_slider_preserve_vivid),
                value = active.preserveVivid,
                onValueChange = { onUpdateSliders(active.copy(preserveVivid = it)) },
                min = 0f,
                max = 1f,
                step = 0.01f,
                defaultValue = defaultParams.preserveVivid
            )
            SzlSlider(
                title = stringResource(R.string.studio_live_slider_smooth_3d),
                value = active.smoothSigma,
                onValueChange = { onUpdateSliders(active.copy(smoothSigma = it)) },
                min = 0f,
                max = 1f,
                step = 0.01f,
                defaultValue = defaultParams.smoothSigma
            )

            Button(
                onClick = onPromoteToStudio,
                shape = RoundedCornerShape(AppDimens.CornerRadiusCard),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = AppDimens.ButtonHeightCompact)
            ) {
                Text(
                    text = stringResource(R.string.matrix_btn_apply_tile_studio, slotNum),
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.width(AppDimens.SpacingExtraSmall))
                Icon(
                    imageVector = MaterialTheme.icons.statusArrowForward,
                    contentDescription = null,
                    modifier = Modifier.size(AppDimens.IconMicro)
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MatrixTileConfigBottomSheet(
    tile: MatrixTileItem,
    availableLutChoices: List<Pair<String, String>>,
    onDismiss: () -> Unit,
    onConfirm: (lutId: String, method: ColorTransferMethod) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var chosenLutId by remember(tile.id) { mutableStateOf(tile.lutId.ifBlank { availableLutChoices.firstOrNull()?.first.orEmpty() }) }
    var chosenMethod by remember(tile.id) { mutableStateOf(tile.method) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        dragHandle = null
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(AppDimens.SpacingSpacious),
            verticalArrangement = Arrangement.spacedBy(AppDimens.SpacingLarge)
        ) {
            Text(
                text = stringResource(R.string.matrix_tile_config_title, tile.slotIndex + 1),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )

            if (availableLutChoices.isNotEmpty()) {
                Text(
                    text = stringResource(R.string.matrix_tile_config_lut),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingSmall)) {
                    items(availableLutChoices, key = { "lut_cfg_${it.first}" }) { (id, label) ->
                        val active = id == chosenLutId
                        SzlPillBadge(
                            text = label,
                            style = if (active) SzlPillStyle.ACTIVE_PRIMARY else SzlPillStyle.INACTIVE,
                            leadingIcon = if (active) MaterialTheme.icons.statusCheck else null,
                            enforceMinTouchTarget = false,
                            onClick = { chosenLutId = id }
                        )
                    }
                }
            }

            Text(
                text = stringResource(R.string.matrix_tile_config_algo),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingSmall)) {
                items(ColorTransferMethod.entries, key = { "algo_cfg_${it.key}" }) { method ->
                    val active = method == chosenMethod
                    SzlPillBadge(
                        text = stringResource(method.displayNameRes),
                        style = if (active) SzlPillStyle.ACTIVE_PRIMARY else SzlPillStyle.INACTIVE,
                        leadingIcon = if (active) MaterialTheme.icons.statusCheck else null,
                        enforceMinTouchTarget = false,
                        onClick = { chosenMethod = method }
                    )
                }
            }

            Button(
                onClick = { onConfirm(chosenLutId, chosenMethod) },
                shape = RoundedCornerShape(AppDimens.CornerRadiusLarge),
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = AppDimens.ButtonHeightStandard)
            ) {
                Text(
                    text = stringResource(R.string.ref_info_btn_apply),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}
