package com.stealzalut.mobile.ui.screens.editor

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import com.stealzalut.mobile.R
import com.stealzalut.mobile.core.AppConstants
import com.stealzalut.mobile.core.AppDimens
import com.stealzalut.mobile.data.cache.RecentSourcePhoto
import com.stealzalut.mobile.ui.components.SzlActionRow
import com.stealzalut.mobile.ui.components.SzlBlockCard
import com.stealzalut.mobile.ui.components.SzlBlockHeader
import com.stealzalut.mobile.ui.components.SzlBottomSheetContainer
import com.stealzalut.mobile.ui.components.SzlRecentPhotosStrip
import com.stealzalut.mobile.ui.components.SzlSlider
import com.stealzalut.mobile.ui.components.SzlTactileChip
import com.stealzalut.mobile.ui.theme.LocalFontSpec
import com.stealzalut.mobile.ui.theme.icons
import com.stealzalut.mobile.ui.theme.szlColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

enum class ExportFormat(val extension: String, val mimeType: String) {
    JPEG("jpg", "image/jpeg"),
    PNG("png", "image/png")
}

/**
 * V10 Editor HD Export Bottom Sheet built with [SzlBottomSheetContainer].
 */
@Composable
fun EditorExportBottomSheet(
    isExporting: Boolean,
    isExportingCube: Boolean,
    exportProgress: Float,
    imageWidth: Int,
    imageHeight: Int,
    onDismiss: () -> Unit,
    onConfirmExport: (format: ExportFormat, quality: Int, maxDim: Int) -> Unit,
    onExportCube: () -> Unit,
    defaultMaxDim: Int = 0,
    defaultFormat: ExportFormat = ExportFormat.JPEG,
    defaultQuality: Int = 95
) {
    var selectedFormat by remember { mutableStateOf(defaultFormat) }
    var qualityPercent by remember { mutableFloatStateOf((defaultQuality.coerceIn(50, 100)) / 100f) }
    var selectedMaxDim by remember { mutableIntStateOf(defaultMaxDim) }
    val monoFont = LocalFontSpec.current.mono

    val effectiveDimensions = remember(imageWidth, imageHeight, selectedMaxDim) {
        val origW = if (imageWidth > 0) imageWidth else 3840
        val origH = if (imageHeight > 0) imageHeight else 2160
        if (selectedMaxDim > 0 && maxOf(origW, origH) > selectedMaxDim) {
            val scale = selectedMaxDim.toDouble() / maxOf(origW, origH)
            (origW * scale).roundToInt() to (origH * scale).roundToInt()
        } else {
            origW to origH
        }
    }

    val estimatedMb = remember(selectedFormat, qualityPercent, effectiveDimensions) {
        val (w, h) = effectiveDimensions
        val rawBytes = w.toDouble() * h.toDouble() * 3.0
        val compressedBytes = if (selectedFormat == ExportFormat.JPEG) {
            rawBytes * (qualityPercent * 0.12).coerceIn(0.03, 0.35)
        } else {
            rawBytes * 0.55
        }
        String.format(Locale.US, "~ %.1f MB", compressedBytes / (1024.0 * 1024.0))
    }

    SzlBottomSheetContainer(
        title = stringResource(R.string.export_dialog_title),
        onDismiss = { if (!isExporting) onDismiss() },
        scrollable = true,
        showClosePill = !isExporting
    ) {
        SzlBlockHeader(title = stringResource(R.string.export_dialog_format))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingSmall)
        ) {
            ExportFormat.entries.forEach { format ->
                SzlTactileChip(
                    label = if (format == ExportFormat.JPEG) {
                        stringResource(R.string.export_dialog_format_jpeg)
                    } else {
                        stringResource(R.string.export_dialog_format_png)
                    },
                    selected = selectedFormat == format,
                    enabled = !isExporting,
                    onClick = { if (!isExporting) selectedFormat = format },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        SzlBlockHeader(title = stringResource(R.string.export_dialog_resolution))
        val resolutionOptions = listOf(
            0 to stringResource(R.string.settings_res_native),
            3840 to "4K", // GUARD_ALLOW
            2560 to "1440p", // GUARD_ALLOW
            1920 to "1080p" // GUARD_ALLOW
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingSmall)
        ) {
            resolutionOptions.forEach { (dim, label) ->
                SzlTactileChip(
                    label = label,
                    selected = selectedMaxDim == dim,
                    enabled = !isExporting,
                    onClick = { if (!isExporting) selectedMaxDim = dim },
                    useMonoFont = true,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        AnimatedVisibility(
            visible = selectedFormat == ExportFormat.JPEG,
            enter = fadeIn(tween(AppConstants.ANIM_DURATION_STANDARD_MS)) +
                expandVertically(tween(AppConstants.ANIM_DURATION_STANDARD_MS)),
            exit = fadeOut(tween(AppConstants.ANIM_DURATION_FAST_MS)) +
                shrinkVertically(tween(AppConstants.ANIM_DURATION_FAST_MS))
        ) {
            SzlSlider(
                title = stringResource(R.string.export_dialog_quality),
                value = qualityPercent,
                onValueChange = { qualityPercent = it },
                defaultValue = 0.95f,
                min = 0.50f,
                max = 1.0f,
                step = 0.05f
            )
        }

        SzlBlockCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = stringResource(R.string.export_dialog_resolution),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    val (w, h) = effectiveDimensions
                    Text(
                        text = "$w × $h px",
                        style = MaterialTheme.typography.titleSmall,
                        fontFamily = monoFont,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = stringResource(R.string.export_dialog_filesize_est),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = estimatedMb,
                        style = MaterialTheme.typography.titleSmall,
                        fontFamily = monoFont,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        if (isExporting) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(AppDimens.SpacingExtraSmall)
            ) {
                Text(
                    text = stringResource(R.string.export_dialog_progress),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                LinearProgressIndicator(
                    progress = { exportProgress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(AppDimens.ProgressBarHeight),
                    color = MaterialTheme.szlColors.exportProgress,
                    trackColor = MaterialTheme.szlColors.exportTrack
                )
            }
        }

        Button(
            onClick = {
                onConfirmExport(selectedFormat, (qualityPercent * 100).roundToInt(), selectedMaxDim)
            },
            enabled = !isExporting,
            shape = RoundedCornerShape(AppDimens.CornerRadiusCard),
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = AppConstants.OPACITY_DISABLED_LABEL)
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(AppDimens.ButtonHeightStandard)
        ) {
            Text(
                text = stringResource(R.string.export_dialog_confirm),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }

        SzlActionRow(
            title = stringResource(R.string.editor_export_cube),
            leadingIcon = MaterialTheme.icons.actionShare,
            enabled = !isExporting && !isExportingCube,
            showChevron = true,
            onClick = {
                if (!isExporting && !isExportingCube) {
                    onDismiss()
                    onExportCube()
                }
            }
        )
    }
}

/**
 * In-Darkroom Photo Switcher Sheet built with [SzlBottomSheetContainer] + [SzlRecentPhotosStrip].
 */
@Composable
fun EditorPhotoPickerBottomSheet(
    recentPhotos: List<RecentSourcePhoto>,
    currentSourcePath: String?,
    onSelectRecentPhoto: (RecentSourcePhoto) -> Unit,
    onPickGallery: () -> Unit,
    onPickRawDng: () -> Unit,
    onDismiss: () -> Unit,
    previewRecentBitmaps: Map<String, Bitmap> = emptyMap()
) {
    SzlBottomSheetContainer(
        title = stringResource(R.string.editor_photo_sheet_title),
        onDismiss = onDismiss,
        showClosePill = true
    ) {
        if (recentPhotos.isNotEmpty()) {
            SzlBlockHeader(title = stringResource(R.string.editor_recents_cache_7d))
            SzlRecentPhotosStrip(
                recentPhotos = recentPhotos,
                currentSourcePath = currentSourcePath,
                onSelectPhoto = { photo ->
                    onDismiss()
                    onSelectRecentPhoto(photo)
                },
                previewBitmaps = previewRecentBitmaps
            )
        }
        SzlActionRow(
            title = stringResource(R.string.editor_photo_sheet_gallery),
            leadingIcon = MaterialTheme.icons.actionAddPhoto,
            showChevron = true,
            onClick = {
                onDismiss()
                onPickGallery()
            }
        )
        SzlActionRow(
            title = stringResource(R.string.editor_photo_sheet_raw),
            leadingIcon = MaterialTheme.icons.actionImport,
            showChevron = true,
            onClick = {
                onDismiss()
                onPickRawDng()
            }
        )
    }
}

/**
 * Save Editing Preset Bottom Sheet built with [SzlBottomSheetContainer].
 */
@Composable
fun EditorSavePresetBottomSheet(
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var presetNameInput by remember { mutableStateOf("") }
    val defaultFormat = stringResource(R.string.preset_default_name_format)

    SzlBottomSheetContainer(
        title = stringResource(R.string.dialog_save_preset_title),
        onDismiss = onDismiss,
        showClosePill = true
    ) {
        Text(
            text = stringResource(R.string.dialog_preset_name_label),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        OutlinedTextField(
            value = presetNameInput,
            onValueChange = { presetNameInput = it },
            placeholder = { Text(stringResource(R.string.dialog_preset_name_placeholder)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Button(
            onClick = {
                val timestamp = SimpleDateFormat("dd/MM HH:mm", Locale.getDefault()).format(Date())
                val defaultName = String.format(defaultFormat, timestamp)
                onConfirm(presetNameInput.ifBlank { defaultName })
            },
            shape = RoundedCornerShape(AppDimens.CornerRadiusCard),
            modifier = Modifier
                .fillMaxWidth()
                .height(AppDimens.ButtonHeightStandard)
        ) {
            Text(
                text = stringResource(R.string.common_save),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
