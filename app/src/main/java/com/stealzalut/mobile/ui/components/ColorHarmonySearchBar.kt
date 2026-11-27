package com.stealzalut.mobile.ui.components

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import com.stealzalut.engine.analysis.LocalColorAnalysis
import com.stealzalut.engine.analysis.OklchColor
import com.stealzalut.mobile.R
import com.stealzalut.mobile.core.AppDimens
import com.stealzalut.mobile.ui.theme.icons
import com.stealzalut.mobile.ui.viewmodel.studio.ExplorerHarmonyFilter
import com.stealzalut.mobile.ui.viewmodel.studio.ExplorerMixFilter
import com.stealzalut.mobile.ui.viewmodel.studio.ExplorerMoodChip
import com.stealzalut.mobile.ui.viewmodel.studio.ExplorerOrientation

/**
 * Compact Explorer V5 Search & Progressive Disclosure Header (`23:310` & `23:384`):
 * - Resting: Search bar + deduplicated unique color swatches + `[Opposé | Source]` toggle, maximizing photo grid.
 * - Focused (`isSearchFocused == true`): Search bar with `[OK]` + expandable drawer with Catalog / Mood / Format filters.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ColorHarmonySearchBar(
    @Suppress("UNUSED_PARAMETER") sourceBitmap: Bitmap?,
    @Suppress("UNUSED_PARAMETER") analysis: LocalColorAnalysis?,
    harmonyFilter: ExplorerHarmonyFilter,
    swatches: List<OklchColor>,
    unsplashColorTokens: List<String>,
    selectedSwatchIndex: Int,
    selectedUnsplashColor: String?,
    searchQuery: String,
    isSearchFocused: Boolean,
    activeMoodChips: Set<ExplorerMoodChip>,
    selectedOrientation: ExplorerOrientation?,
    explorerMixFilter: ExplorerMixFilter,
    isUnsplashConfigured: Boolean,
    onHarmonyFilterChange: (ExplorerHarmonyFilter) -> Unit,
    onSwatchSelected: (Int) -> Unit,
    onQueryChange: (String) -> Unit,
    onSearchFocusChange: (Boolean) -> Unit,
    onClearQuery: () -> Unit,
    onSubmitSearch: () -> Unit,
    onToggleMoodChip: (ExplorerMoodChip) -> Unit,
    onToggleOrientation: (ExplorerOrientation) -> Unit,
    onMixFilterChange: (ExplorerMixFilter) -> Unit,
    modifier: Modifier = Modifier
) {
    val focusManager = LocalFocusManager.current
    val dedupedSwatches = remember(swatches, unsplashColorTokens) {
        swatches.mapIndexed { originalIndex, oklch ->
            val token = unsplashColorTokens.getOrNull(originalIndex).orEmpty()
            Triple(originalIndex, oklch, token)
        }
            .filter { it.third.isNotBlank() }
            .distinctBy { it.third.lowercase() }
    }
    val isOppositeActive = harmonyFilter != ExplorerHarmonyFilter.PHOTO_A

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = AppDimens.SpacingStandard, vertical = AppDimens.SpacingSmall),
        verticalArrangement = Arrangement.spacedBy(AppDimens.SpacingSmall)
    ) {
        // 1. Search Bar (`Rechercher…  Filtres` at rest, `query  OK` when focused)
        Surface(
            shape = RoundedCornerShape(AppDimens.CornerRadiusPill),
            color = MaterialTheme.colorScheme.surfaceVariant,
            border = BorderStroke(
                width = if (isSearchFocused) AppDimens.BorderMedium else AppDimens.BorderThin,
                color = if (isSearchFocused) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
            ),
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = AppDimens.ButtonHeightCompact)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        start = AppDimens.SpacingLarge,
                        end = AppDimens.SpacingSmall,
                        top = AppDimens.SpacingExtraSmall,
                        bottom = AppDimens.SpacingExtraSmall
                    ),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingSmall)
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    if (searchQuery.isEmpty()) {
                        Text(
                            text = stringResource(R.string.explorer_search_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    BasicTextField(
                        value = searchQuery,
                        onValueChange = onQueryChange,
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodySmall.copy(
                            color = MaterialTheme.colorScheme.onSurface,
                            fontWeight = FontWeight.Medium
                        ),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(
                            onSearch = {
                                focusManager.clearFocus()
                                onSubmitSearch()
                            }
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .onFocusChanged { focusState ->
                                if (focusState.isFocused && !isSearchFocused) {
                                    onSearchFocusChange(true)
                                }
                            }
                    )
                }

                if (searchQuery.isNotEmpty() && isSearchFocused) {
                    IconButton(
                        onClick = onClearQuery,
                        modifier = Modifier.size(AppDimens.MinInteractiveTarget)
                    ) {
                        Icon(
                            imageVector = MaterialTheme.icons.actionClose,
                            contentDescription = stringResource(R.string.explorer_clear_search_desc),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(AppDimens.IconMicro)
                        )
                    }
                }

                if (isSearchFocused) {
                    SzlPillBadge(
                        text = stringResource(R.string.explorer_search_ok_btn),
                        style = SzlPillStyle.ACTIVE_PRIMARY,
                        onClick = {
                            focusManager.clearFocus()
                            onSubmitSearch()
                        }
                    )
                } else {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .defaultMinSize(
                                minWidth = AppDimens.MinInteractiveTarget,
                                minHeight = AppDimens.MinInteractiveTarget
                            )
                            .clip(RoundedCornerShape(AppDimens.CornerRadiusPill))
                            .clickable(role = Role.Button) { onSearchFocusChange(true) }
                            .padding(horizontal = AppDimens.SpacingMedium)
                    ) {
                        Text(
                            text = stringResource(R.string.explorer_search_filters_pill),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }

        // 2. Resting Swatch Strip (`Tout` + deduplicated unique colors + `Opposé` / `Source` toggle)
        AnimatedVisibility(visible = !isSearchFocused) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingSmall)
            ) {
                val isAllSelected = selectedUnsplashColor.isNullOrBlank()
                LazyRow(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingMedium),
                    contentPadding = PaddingValues(end = AppDimens.SpacingExtraSmall)
                ) {
                    item(key = "swatch_all") {
                        SwatchCircleItem(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            label = stringResource(R.string.explorer_swatch_all),
                            selected = isAllSelected,
                            onClick = { onSwatchSelected(-1) }
                        )
                    }
                    itemsIndexed(
                        items = dedupedSwatches,
                        key = { _, entry -> "swatch_${entry.third.lowercase()}" }
                    ) { _, (origIdx, oklch, token) ->
                        val isSelected = !isAllSelected &&
                            (origIdx == selectedSwatchIndex || token.equals(selectedUnsplashColor, ignoreCase = true))
                        SwatchCircleItem(
                            color = parseHexSafely(oklch.hex, MaterialTheme.colorScheme.primary),
                            label = token,
                            selected = isSelected,
                            onClick = { onSwatchSelected(origIdx) }
                        )
                    }
                }

                SzlPillBadge(
                    text = if (isOppositeActive) {
                        stringResource(R.string.explorer_harmony_opposite_short)
                    } else {
                        stringResource(R.string.explorer_harmony_source_short)
                    },
                    style = if (isOppositeActive) SzlPillStyle.ACTIVE_PRIMARY else SzlPillStyle.INACTIVE,
                    onClick = {
                        val next = if (isOppositeActive) {
                            ExplorerHarmonyFilter.PHOTO_A
                        } else {
                            ExplorerHarmonyFilter.COMPLEMENTARY
                        }
                        onHarmonyFilterChange(next)
                    }
                )
            }
        }

        // 3. Focused Filter Drawer (`CATALOGUE` | `AMBIANCE` | `FORMAT`, Figma `23:384`)
        AnimatedVisibility(visible = isSearchFocused) {
            Surface(
                shape = RoundedCornerShape(AppDimens.CornerRadiusCard),
                color = MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(AppDimens.BorderThin, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(AppDimens.SpacingNormal),
                    verticalArrangement = Arrangement.spacedBy(AppDimens.SpacingSmall)
                ) {
                    Text(
                        text = stringResource(R.string.explorer_section_catalog),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingSmall),
                        verticalArrangement = Arrangement.spacedBy(AppDimens.SpacingSmall)
                    ) {
                        SzlPillBadge(
                            text = stringResource(R.string.explorer_mix_all),
                            style = if (explorerMixFilter == ExplorerMixFilter.MIX_ALL) SzlPillStyle.ACTIVE_PRIMARY else SzlPillStyle.INACTIVE,
                            onClick = { onMixFilterChange(ExplorerMixFilter.MIX_ALL) }
                        )
                        SzlPillBadge(
                            text = stringResource(R.string.explorer_mix_catalog),
                            style = if (explorerMixFilter == ExplorerMixFilter.CATALOG_ONLY) SzlPillStyle.ACTIVE_PRIMARY else SzlPillStyle.INACTIVE,
                            onClick = { onMixFilterChange(ExplorerMixFilter.CATALOG_ONLY) }
                        )
                        if (isUnsplashConfigured) {
                            SzlPillBadge(
                                text = stringResource(R.string.explorer_mix_unsplash),
                                style = if (explorerMixFilter == ExplorerMixFilter.UNSPLASH_ONLY) SzlPillStyle.ACTIVE_PRIMARY else SzlPillStyle.INACTIVE,
                                onClick = { onMixFilterChange(ExplorerMixFilter.UNSPLASH_ONLY) }
                            )
                        }
                    }

                    Text(
                        text = stringResource(R.string.explorer_section_mood),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingSmall),
                        verticalArrangement = Arrangement.spacedBy(AppDimens.SpacingSmall)
                    ) {
                        ExplorerMoodChip.entries.forEach { chip ->
                            val isActive = chip in activeMoodChips
                            SzlPillBadge(
                                text = moodChipLabel(chip),
                                style = if (isActive) SzlPillStyle.ACTIVE_PRIMARY else SzlPillStyle.INACTIVE,
                                onClick = { onToggleMoodChip(chip) }
                            )
                        }
                    }

                    Text(
                        text = stringResource(R.string.explorer_section_format),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingSmall),
                        verticalArrangement = Arrangement.spacedBy(AppDimens.SpacingSmall)
                    ) {
                        ExplorerOrientation.entries.forEach { orientation ->
                            val isActive = selectedOrientation == orientation
                            SzlPillBadge(
                                text = orientationLabel(orientation),
                                style = if (isActive) SzlPillStyle.ACTIVE_PRIMARY else SzlPillStyle.INACTIVE,
                                onClick = { onToggleOrientation(orientation) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SwatchCircleItem(
    color: Color,
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .defaultMinSize(
                minWidth = AppDimens.MinInteractiveTarget,
                minHeight = AppDimens.MinInteractiveTarget
            )
            .clip(RoundedCornerShape(AppDimens.CornerRadiusSmall))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = AppDimens.SpacingMicro, vertical = AppDimens.SpacingMicro),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(AppDimens.SpacingMicro)
    ) {
        Box(
            modifier = Modifier
                .size(AppDimens.SwatchCircleCompactSize)
                .clip(CircleShape)
                .background(color)
                .border(
                    width = if (selected) AppDimens.BorderSelected else AppDimens.BorderThin,
                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                    shape = CircleShape
                )
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

internal fun explorerMoodChipKey(chip: ExplorerMoodChip): String = "mood_${chip.name}"

internal fun explorerOrientationKey(orientation: ExplorerOrientation): String = "orient_${orientation.name}"

@Composable
private fun moodChipLabel(chip: ExplorerMoodChip): String = when (chip) {
    ExplorerMoodChip.NIGHT -> stringResource(R.string.explorer_chip_night)
    ExplorerMoodChip.CINEMA -> stringResource(R.string.explorer_chip_cinema)
    ExplorerMoodChip.GOLDEN_HOUR -> stringResource(R.string.explorer_chip_golden)
    ExplorerMoodChip.PORTRAIT -> stringResource(R.string.explorer_chip_portrait)
    ExplorerMoodChip.FILM -> stringResource(R.string.explorer_chip_film)
    ExplorerMoodChip.URBAN -> stringResource(R.string.explorer_chip_urban)
    ExplorerMoodChip.NATURE -> stringResource(R.string.explorer_chip_nature)
}

@Composable
private fun orientationLabel(orientation: ExplorerOrientation): String = when (orientation) {
    ExplorerOrientation.PORTRAIT -> stringResource(R.string.explorer_orient_portrait)
    ExplorerOrientation.LANDSCAPE -> stringResource(R.string.explorer_orient_landscape)
    ExplorerOrientation.SQUARISH -> stringResource(R.string.explorer_orient_squarish)
}

internal fun parseHexSafely(hex: String, fallback: Color): Color {
    return try {
        val clean = if (hex.startsWith("#")) hex else "#$hex"
        Color(android.graphics.Color.parseColor(clean))
    } catch (_: Throwable) {
        fallback
    }
}
