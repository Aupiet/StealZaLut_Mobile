package com.stealzalut.mobile.ui.screens.settings

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import com.stealzalut.mobile.R
import com.stealzalut.mobile.core.AppDimens
import com.stealzalut.mobile.data.model.ColorimetryPreset
import com.stealzalut.mobile.data.model.CustomLutThemeConfig
import com.stealzalut.mobile.ui.components.PresetThumbnailImage
import com.stealzalut.mobile.ui.components.SzlBottomSheetContainer
import com.stealzalut.mobile.ui.components.SzlHeaderPillButton
import com.stealzalut.mobile.ui.components.SzlThemePreviewCard
import com.stealzalut.mobile.ui.theme.LocalFontSpec
import com.stealzalut.mobile.ui.theme.LutThemeGenerator
import com.stealzalut.mobile.ui.theme.icons

/**
 * Interactive "Theme from LUT" generator BottomSheet (Figma V9 `26`):
 * - Lets users pick any saved preset or import a `.cube` file.
 * - Extracts 4 accessible UI color tokens (Background, Card, Accent, Text) off the main thread.
 * - Reuses [SzlThemePreviewCard] for live tinted preview and applies with 1 tap.
 */
@Composable
fun LutThemeBottomSheet(
    savedPresets: List<ColorimetryPreset>,
    onImportCubeUri: (Uri) -> Unit,
    onApplyTheme: (CustomLutThemeConfig) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val importCubeLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) onImportCubeUri(uri)
    }

    SzlBottomSheetContainer(
        title = stringResource(R.string.lut_theme_sheet_title),
        onDismiss = onDismiss,
        showClosePill = true,
        modifier = modifier
    ) {
        LutThemeSheetContent(
            savedPresets = savedPresets,
            onImportCubeClick = { importCubeLauncher.launch("*/*") }, // GUARD_ALLOW
            onApplyTheme = { config ->
                onApplyTheme(config)
                onDismiss()
            },
            onDismiss = onDismiss,
            showHeader = false
        )
    }
}

@Composable
fun LutThemeSheetContent(
    savedPresets: List<ColorimetryPreset>,
    onImportCubeClick: () -> Unit,
    onApplyTheme: (CustomLutThemeConfig) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    showHeader: Boolean = true
) {
    val monoFont = LocalFontSpec.current.mono
    var selectedPresetId by remember(savedPresets) {
        mutableStateOf(savedPresets.firstOrNull()?.id)
    }
    val selectedPreset = savedPresets.firstOrNull { it.id == selectedPresetId }
        ?: savedPresets.firstOrNull()

    val selectedSwatches by produceState(
        initialValue = selectedPreset?.let { LutThemeGenerator.extractFastPreviewHexes(it) }.orEmpty(),
        selectedPreset
    ) {
        if (selectedPreset != null && selectedPreset.paletteHexes.size < 4 && !selectedPreset.cubeFilePath.isNullOrBlank()) {
            value = LutThemeGenerator.resolvePreviewHexes(selectedPreset)
        }
    }

    val generatedConfig = remember(selectedPreset?.id, selectedSwatches) {
        if (selectedPreset != null) {
            LutThemeGenerator.generateFromPaletteHexes(
                name = selectedPreset.name.ifBlank { "LUT" },
                paletteHexes = selectedSwatches
            )
        } else {
            LutThemeGenerator.generateFromPaletteHexes(
                name = "Studio Amber",
                paletteHexes = emptyList()
            )
        }
    }
    val previewSpec = remember(generatedConfig) {
        LutThemeGenerator.toThemeSpec(generatedConfig)
    }
    val scheme = previewSpec.colorScheme

    val containerModifier = if (showHeader) {
        modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = AppDimens.SpacingSpacious, vertical = AppDimens.SpacingSmall)
    } else {
        modifier.fillMaxWidth()
    }

    Column(
        modifier = containerModifier,
        verticalArrangement = Arrangement.spacedBy(AppDimens.SpacingLarge)
    ) {
        if (showHeader) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.lut_theme_sheet_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                SzlHeaderPillButton(
                    label = stringResource(R.string.carousel_close),
                    onClick = onDismiss,
                    borderColor = null
                )
            }
        }

        Text(
            text = stringResource(R.string.lut_theme_pick_label),
            style = MaterialTheme.typography.labelSmall,
            fontFamily = monoFont,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingNormal),
            modifier = Modifier.fillMaxWidth()
        ) {
            items(savedPresets, key = { "lut_theme_${it.id}" }) { preset ->
                val isSelected = preset.id == selectedPreset?.id
                val swatches = remember(preset.id, preset.paletteHexes, preset.cubeFilePath) {
                    LutThemeGenerator.extractFastPreviewHexes(preset)
                }
                Column(
                    modifier = Modifier
                        .width(AppDimens.LutPickerThumbWidth)
                        .clip(RoundedCornerShape(AppDimens.CornerRadiusCard))
                        .clickable(role = Role.Button) { selectedPresetId = preset.id },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(AppDimens.SpacingSmall)
                ) {
                    Box(
                        modifier = Modifier
                            .width(AppDimens.LutPickerThumbWidth)
                            .height(AppDimens.LutPickerThumbHeight)
                            .clip(RoundedCornerShape(AppDimens.CornerRadiusCard))
                            .border(
                                width = if (isSelected) AppDimens.BorderThick else AppDimens.BorderThin,
                                color = if (isSelected) scheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                shape = RoundedCornerShape(AppDimens.CornerRadiusCard)
                            )
                    ) {
                        PresetThumbnailImage(
                            thumbnailPath = preset.thumbnailPath,
                            referenceImagePath = preset.referenceImagePath,
                            paletteHexes = swatches,
                            contentDescription = preset.name,
                            showFallbackSwatchStrip = false,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    Text(
                        text = preset.name,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        color = if (isSelected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            item(key = "lut_theme_import_cube") {
                Column(
                    modifier = Modifier
                        .width(AppDimens.LutPickerThumbWidth)
                        .clip(RoundedCornerShape(AppDimens.CornerRadiusCard))
                        .clickable(role = Role.Button, onClick = onImportCubeClick),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(AppDimens.SpacingSmall)
                ) {
                    Surface(
                        shape = RoundedCornerShape(AppDimens.CornerRadiusCard),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(AppDimens.BorderThin, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .width(AppDimens.LutPickerThumbWidth)
                            .height(AppDimens.LutPickerThumbHeight)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = MaterialTheme.icons.actionImport,
                                contentDescription = stringResource(R.string.lut_theme_import_cube),
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(AppDimens.IconMedium)
                            )
                        }
                    }
                    Text(
                        text = stringResource(R.string.lut_theme_import_cube),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        Text(
            text = stringResource(R.string.lut_theme_extracted_label),
            style = MaterialTheme.typography.labelSmall,
            fontFamily = monoFont,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingMedium)
        ) {
            ExtractedTokenBox(
                label = stringResource(R.string.lut_theme_tok_bg),
                color = scheme.background,
                modifier = Modifier.weight(1f)
            )
            ExtractedTokenBox(
                label = stringResource(R.string.lut_theme_tok_card),
                color = scheme.surface,
                modifier = Modifier.weight(1f)
            )
            ExtractedTokenBox(
                label = stringResource(R.string.lut_theme_tok_accent),
                color = scheme.primary,
                modifier = Modifier.weight(1f)
            )
            ExtractedTokenBox(
                label = stringResource(R.string.lut_theme_tok_text),
                color = scheme.onBackground,
                modifier = Modifier.weight(1f)
            )
        }

        SzlThemePreviewCard(
            title = stringResource(R.string.lut_theme_preview_title, generatedConfig.name),
            badgeLabel = stringResource(R.string.lut_theme_badge_live),
            scheme = scheme,
            isActive = true,
            showMiniEditorChips = true
        )

        Button(
            onClick = { onApplyTheme(generatedConfig) },
            shape = RoundedCornerShape(AppDimens.CornerRadiusCard),
            colors = ButtonDefaults.buttonColors(
                containerColor = scheme.primary,
                contentColor = scheme.onPrimary
            ),
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = AppDimens.ButtonHeightStandard)
        ) {
            Text(
                text = stringResource(R.string.lut_theme_btn_apply, generatedConfig.name),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ExtractedTokenBox(
    label: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(AppDimens.CornerRadiusCard),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(AppDimens.SpacingMedium),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(AppDimens.SpacingExtraSmall)
        ) {
            Box(
                modifier = Modifier
                    .size(AppDimens.LutTokenSwatchSize)
                    .clip(CircleShape)
                    .background(color)
                    .border(AppDimens.BorderThin, MaterialTheme.colorScheme.outline, CircleShape)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
