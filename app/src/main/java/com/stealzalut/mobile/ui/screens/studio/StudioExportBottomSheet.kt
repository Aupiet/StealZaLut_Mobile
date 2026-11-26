package com.stealzalut.mobile.ui.screens.studio

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import com.stealzalut.engine.color.RgbSpaces
import com.stealzalut.mobile.R
import com.stealzalut.mobile.core.AppDimens
import com.stealzalut.mobile.data.model.LutSize
import com.stealzalut.mobile.ui.components.SzlPillBadge
import com.stealzalut.mobile.ui.components.SzlPillStyle
import com.stealzalut.mobile.ui.theme.icons
import com.stealzalut.mobile.ui.theme.szlColors
import com.stealzalut.mobile.ui.viewmodel.studio.StudioExportFormat
import com.stealzalut.mobile.ui.viewmodel.studio.StudioExportResolution
import com.stealzalut.mobile.ui.viewmodel.studio.StudioLiveUiState
import kotlin.math.roundToInt

/**
 * Unified Export & Continue ModalBottomSheet replacing the legacy `StudioStep4Computing` / `StudioStep5Result`
 * screens (Figma V3 `17:148`). Preserves 100% of export, Pro Editor WYSIWYG relay, .cube SAF export,
 * preset saving, and photo switching inside a single dismissible overlay over StudioLive.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StudioExportBottomSheet(
    state: StudioLiveUiState,
    onDismiss: () -> Unit,
    onResolutionSelected: (StudioExportResolution) -> Unit,
    onFormatSelected: (StudioExportFormat) -> Unit,
    onLutSizeSelected: (LutSize) -> Unit,
    onColorSpaceSelected: (String) -> Unit,
    onExportPhotoHd: () -> Unit,
    onOpenInEditor: () -> Unit,
    onShareCube: () -> Unit,
    onSavePreset: () -> Unit,
    onChangePhoto: () -> Unit,
    modifier: Modifier = Modifier
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        dragHandle = null,
        modifier = modifier
    ) {
        StudioExportSheetContent(
            state = state,
            onDismiss = onDismiss,
            onResolutionSelected = onResolutionSelected,
            onFormatSelected = onFormatSelected,
            onLutSizeSelected = onLutSizeSelected,
            onColorSpaceSelected = onColorSpaceSelected,
            onExportPhotoHd = onExportPhotoHd,
            onOpenInEditor = onOpenInEditor,
            onShareCube = onShareCube,
            onSavePreset = onSavePreset,
            onChangePhoto = onChangePhoto
        )
    }
}

@Composable
fun StudioExportSheetContent(
    state: StudioLiveUiState,
    onDismiss: () -> Unit,
    onResolutionSelected: (StudioExportResolution) -> Unit,
    onFormatSelected: (StudioExportFormat) -> Unit,
    onLutSizeSelected: (LutSize) -> Unit,
    onColorSpaceSelected: (String) -> Unit,
    onExportPhotoHd: () -> Unit,
    onOpenInEditor: () -> Unit,
    onShareCube: () -> Unit,
    onSavePreset: () -> Unit,
    onChangePhoto: () -> Unit,
    modifier: Modifier = Modifier
) {
    val activeLookLabel = state.activeFilmstripItem?.label ?: stringResource(R.string.studio_live_title)
    val summaryText = stringResource(
        R.string.studio_export_summary_format,
        activeLookLabel,
        (state.intensity * 100f).roundToInt(),
        stringResource(state.activeMethod.displayNameRes)
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(
                start = AppDimens.SpacingSpacious,
                end = AppDimens.SpacingSpacious,
                top = AppDimens.SpacingNormal,
                bottom = AppDimens.SpacingLarge
            ),
        verticalArrangement = Arrangement.spacedBy(AppDimens.SpacingNormal)
    ) {
        // Drag handle pill
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center
        ) {
            Surface(
                shape = RoundedCornerShape(AppDimens.CornerRadiusPill),
                color = MaterialTheme.colorScheme.outline,
                modifier = Modifier.size(
                    width = AppDimens.DrawerHandleWidth,
                    height = AppDimens.DrawerHandleHeight
                )
            ) {}
        }

        // Header + summary + close
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.studio_export_sheet_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = summaryText,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(
                onClick = onDismiss,
                modifier = Modifier.size(AppDimens.MinInteractiveTarget)
            ) {
                Icon(
                    imageVector = MaterialTheme.icons.actionClose,
                    contentDescription = stringResource(R.string.studio_export_close_desc),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // 1. Resolution & Image Format selector pills (split into two non-clipping rows)
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(AppDimens.SpacingSmall)
        ) {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingSmall),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(StudioExportResolution.entries, key = { it.name }) { res ->
                    val active = state.exportResolution == res
                    val label = when (res) {
                        StudioExportResolution.HD_1080P -> stringResource(R.string.studio_export_res_1080p)
                        StudioExportResolution.UHD_4K -> stringResource(R.string.studio_export_res_4k)
                        StudioExportResolution.NATIVE -> stringResource(R.string.studio_export_res_native)
                    }
                    SzlPillBadge(
                        text = label,
                        style = if (active) SzlPillStyle.ACTIVE_PRIMARY else SzlPillStyle.INACTIVE,
                        leadingIcon = if (active) MaterialTheme.icons.statusCheck else null,
                        enforceMinTouchTarget = false,
                        onClick = { onResolutionSelected(res) }
                    )
                }
            }
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingSmall),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(StudioExportFormat.entries, key = { it.name }) { fmt ->
                    val active = state.exportFormat == fmt
                    val label = when (fmt) {
                        StudioExportFormat.JPEG -> stringResource(R.string.studio_export_fmt_jpeg)
                        StudioExportFormat.PNG -> stringResource(R.string.studio_export_fmt_png)
                    }
                    SzlPillBadge(
                        text = label,
                        style = if (active) SzlPillStyle.ACTIVE_PRIMARY else SzlPillStyle.INACTIVE,
                        leadingIcon = if (active) MaterialTheme.icons.statusCheck else null,
                        enforceMinTouchTarget = false,
                        onClick = { onFormatSelected(fmt) }
                    )
                }
            }
        }

        // 2. Primary CTA: Export HD Photo
        Button(
            onClick = onExportPhotoHd,
            enabled = !state.isExportingImage,
            shape = RoundedCornerShape(AppDimens.CornerRadiusLarge),
            colors = ButtonDefaults.buttonColors(
                containerColor = if (state.isGradedImageSaved) MaterialTheme.szlColors.success else MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary
            ),
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = AppDimens.ButtonHeightStandard)
        ) {
            if (state.isExportingImage) {
                CircularProgressIndicator(
                    modifier = Modifier.size(AppDimens.IconNormal),
                    strokeWidth = AppDimens.BorderThick,
                    color = MaterialTheme.colorScheme.onPrimary
                )
            } else {
                Icon(
                    imageVector = if (state.isGradedImageSaved) MaterialTheme.icons.statusCheckCircle else MaterialTheme.icons.actionExport,
                    contentDescription = null,
                    modifier = Modifier.size(AppDimens.IconNormal)
                )
            }
            Spacer(modifier = Modifier.width(AppDimens.SpacingMedium))
            Text(
                text = if (state.isGradedImageSaved) {
                    stringResource(R.string.studio_export_btn_photo_saved)
                } else {
                    stringResource(R.string.studio_export_btn_photo_hd)
                },
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        // 3. WYSIWYG Relay to Pro Editor
        Surface(
            shape = RoundedCornerShape(AppDimens.CornerRadiusLarge),
            color = MaterialTheme.colorScheme.primaryContainer,
            border = BorderStroke(AppDimens.BorderMedium, MaterialTheme.colorScheme.primary),
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = AppDimens.MinInteractiveTarget)
                .clickable(role = Role.Button, enabled = !state.isExportingCube, onClick = onOpenInEditor)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = AppDimens.SpacingSpacious, vertical = AppDimens.SpacingLarge),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingMedium),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = MaterialTheme.icons.toolEffects,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(AppDimens.IconSmall)
                    )
                    Text(
                        text = stringResource(R.string.studio_export_btn_open_editor),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (state.isExportingCube) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(AppDimens.IconSmall),
                        strokeWidth = AppDimens.BorderThick,
                        color = MaterialTheme.colorScheme.primary
                    )
                } else {
                    Icon(
                        imageVector = MaterialTheme.icons.statusArrowForward,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(AppDimens.IconSmall)
                    )
                }
            }
        }

        // 4. Adobe 3D LUT (.cube) Card
        Text(
            text = stringResource(R.string.studio_export_section_lut_library),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Surface(
            shape = RoundedCornerShape(AppDimens.CornerRadiusCard),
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
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.studio_export_cube_title),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    SzlPillBadge(
                        text = stringResource(R.string.studio_export_cube_share),
                        style = SzlPillStyle.PRIMARY_CONTAINER,
                        leadingIcon = MaterialTheme.icons.actionShare,
                        enforceMinTouchTarget = false,
                        onClick = onShareCube
                    )
                }

                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingSmall),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(LutSize.entries, key = { it.name }) { size ->
                        val active = state.lutSize == size
                        SzlPillBadge(
                            text = stringResource(R.string.studio_lut_grid_cube_short, size.size),
                            style = if (active) SzlPillStyle.ACTIVE_PRIMARY else SzlPillStyle.INACTIVE,
                            leadingIcon = if (active) MaterialTheme.icons.statusCheck else null,
                            enforceMinTouchTarget = false,
                            onClick = { onLutSizeSelected(size) }
                        )
                    }
                }

                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingSmall),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(RgbSpaces.CUBE_SPACES, key = { it.key }) { space ->
                        val active = state.exportColorSpaceKey == space.key
                        SzlPillBadge(
                            text = space.hostName,
                            style = if (active) SzlPillStyle.ACTIVE_PRIMARY else SzlPillStyle.INACTIVE,
                            leadingIcon = if (active) MaterialTheme.icons.statusCheck else null,
                            enforceMinTouchTarget = false,
                            onClick = { onColorSpaceSelected(space.key) }
                        )
                    }
                }
            }
        }

        // 5. Secondary Actions: Save Preset & Change Photo
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingNormal)
        ) {
            OutlinedButton(
                onClick = onSavePreset,
                shape = RoundedCornerShape(AppDimens.CornerRadiusCard),
                border = BorderStroke(AppDimens.BorderThin, MaterialTheme.colorScheme.outline),
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = AppDimens.MinInteractiveTarget)
            ) {
                Icon(
                    imageVector = MaterialTheme.icons.actionSave,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(AppDimens.IconSmall)
                )
                Spacer(modifier = Modifier.width(AppDimens.SpacingSmall))
                Text(
                    text = stringResource(R.string.studio_export_btn_save_preset),
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            OutlinedButton(
                onClick = onChangePhoto,
                shape = RoundedCornerShape(AppDimens.CornerRadiusCard),
                border = BorderStroke(AppDimens.BorderThin, MaterialTheme.colorScheme.outline),
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = AppDimens.MinInteractiveTarget)
            ) {
                Icon(
                    imageVector = MaterialTheme.icons.actionAddPhoto,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(AppDimens.IconSmall)
                )
                Spacer(modifier = Modifier.width(AppDimens.SpacingSmall))
                Text(
                    text = stringResource(R.string.studio_export_btn_change_photo),
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
