package com.stealzalut.mobile.ui.screens.editor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import com.stealzalut.mobile.R
import com.stealzalut.mobile.core.AppDimens
import com.stealzalut.mobile.data.model.EditPreset
import com.stealzalut.mobile.ui.components.SzlActionRow
import com.stealzalut.mobile.ui.components.SzlBlockCard
import com.stealzalut.mobile.ui.components.SzlBlockHeader
import com.stealzalut.mobile.ui.components.SzlHeaderPillButton
import com.stealzalut.mobile.ui.theme.icons
import java.io.File

/**
 * V10 Editor Presets & LUT Pole Content (no nested LazyColumn — lives inside scrollable drawer).
 */
@Composable
fun EditorPresetsTab(
    savedPresets: List<EditPreset>,
    activeLutName: String?,
    onImportLut: () -> Unit,
    onClearLut: () -> Unit,
    onApplyPreset: (EditPreset) -> Unit,
    onDeletePreset: (String) -> Unit,
    onReEditLutInStudio: () -> Unit = {},
    onSavePreset: (() -> Unit)? = null,
    onDuplicatePreset: ((String) -> Unit)? = null,
    onImportPreset: (() -> Unit)? = null,
    onExportPreset: ((EditPreset) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = AppDimens.SpacingSmall),
        verticalArrangement = Arrangement.spacedBy(AppDimens.SpacingMedium)
    ) {
        // 1. Active Base LUT Card + Studio Handoff
        SzlBlockCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.editor_section_base_lut),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = activeLutName ?: stringResource(R.string.editor_no_lut_mode),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingExtraSmall)
                ) {
                    if (activeLutName != null) {
                        IconButton(
                            onClick = onClearLut,
                            modifier = Modifier.size(AppDimens.MinInteractiveTarget)
                        ) {
                            Icon(
                                imageVector = MaterialTheme.icons.actionClose,
                                contentDescription = stringResource(R.string.editor_btn_remove_lut),
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                    SzlHeaderPillButton(
                        label = stringResource(R.string.editor_import_cube),
                        leadingIcon = MaterialTheme.icons.actionImport,
                        onClick = onImportLut
                    )
                }
            }

            SzlActionRow(
                title = stringResource(R.string.editor_edit_lut_in_studio),
                leadingIcon = MaterialTheme.icons.navStudio,
                showChevron = true,
                onClick = onReEditLutInStudio
            )
        }

        // 2. Presets Header & Save / Import actions
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            SzlBlockHeader(
                title = stringResource(R.string.editor_my_presets_title),
                modifier = Modifier.weight(1f)
            )
            Row(horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingExtraSmall)) {
                if (onSavePreset != null) {
                    SzlHeaderPillButton(
                        label = stringResource(R.string.editor_preset_save_btn),
                        leadingIcon = MaterialTheme.icons.actionSave,
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        borderColor = null,
                        onClick = onSavePreset
                    )
                }
                if (onImportPreset != null) {
                    SzlHeaderPillButton(
                        label = stringResource(R.string.editor_btn_import_preset),
                        leadingIcon = MaterialTheme.icons.actionImport,
                        onClick = onImportPreset
                    )
                }
            }
        }

        if (savedPresets.isEmpty()) {
            Text(
                text = stringResource(R.string.editor_no_presets),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = AppDimens.SpacingMedium)
            )
        } else {
            savedPresets.forEach { preset ->
                SzlBlockCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = preset.name,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (preset.lutReference != null) {
                                Text(
                                    text = File(preset.lutReference).name,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            SzlHeaderPillButton(
                                label = stringResource(R.string.editor_btn_apply),
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary,
                                borderColor = null,
                                onClick = { onApplyPreset(preset) }
                            )
                            if (onExportPreset != null) {
                                IconButton(
                                    onClick = { onExportPreset(preset) },
                                    modifier = Modifier.size(AppDimens.MinInteractiveTarget)
                                ) {
                                    Icon(
                                        imageVector = MaterialTheme.icons.actionShare,
                                        contentDescription = stringResource(R.string.editor_btn_export_preset),
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                            if (onDuplicatePreset != null) {
                                IconButton(
                                    onClick = { onDuplicatePreset(preset.id) },
                                    modifier = Modifier.size(AppDimens.MinInteractiveTarget)
                                ) {
                                    Icon(
                                        imageVector = MaterialTheme.icons.actionDuplicate,
                                        contentDescription = stringResource(R.string.dialog_duplicate_title),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            IconButton(
                                onClick = { onDeletePreset(preset.id) },
                                modifier = Modifier.size(AppDimens.MinInteractiveTarget)
                            ) {
                                Icon(
                                    imageVector = MaterialTheme.icons.actionDelete,
                                    contentDescription = stringResource(R.string.editor_btn_delete),
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(AppDimens.SpacingMedium))
    }
}
