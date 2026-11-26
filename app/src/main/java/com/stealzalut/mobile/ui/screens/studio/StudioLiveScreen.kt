package com.stealzalut.mobile.ui.screens.studio

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import com.stealzalut.engine.analysis.ColorHarmonyMode
import com.stealzalut.engine.autoedit.AutoLutProfile
import com.stealzalut.engine.color.RgbSpaces
import com.stealzalut.mobile.R
import com.stealzalut.mobile.core.AppConstants
import com.stealzalut.mobile.core.AppDimens
import com.stealzalut.mobile.data.model.ColorTransferMethod
import com.stealzalut.mobile.data.model.ColorimetryPreset
import com.stealzalut.mobile.data.model.LutSize
import com.stealzalut.mobile.domain.CatalogReferenceItem
import com.stealzalut.mobile.domain.IndexedLocalLook
import com.stealzalut.mobile.domain.RemoteReferencePhoto
import com.stealzalut.mobile.ui.components.ColorHarmonySearchBar
import com.stealzalut.mobile.ui.components.ComparisonMode
import com.stealzalut.mobile.ui.components.DoubleViewComparison
import com.stealzalut.mobile.ui.components.ExplorerSkeletonCard
import com.stealzalut.mobile.ui.components.LiveLutFilmstrip
import com.stealzalut.mobile.ui.components.LookMatrixGrid
import com.stealzalut.mobile.ui.components.PresetThumbnailImage
import com.stealzalut.mobile.ui.components.SzlEmptyState
import com.stealzalut.mobile.ui.components.SzlPillBadge
import com.stealzalut.mobile.ui.components.SzlPillStyle
import com.stealzalut.mobile.ui.components.SzlSlider
import com.stealzalut.mobile.ui.components.parseHexSafely
import com.stealzalut.mobile.ui.theme.icons
import com.stealzalut.mobile.ui.theme.szlColors
import com.stealzalut.mobile.ui.viewmodel.studio.ExplorerHarmonyFilter
import com.stealzalut.mobile.ui.viewmodel.studio.ExplorerMixFilter
import com.stealzalut.mobile.ui.viewmodel.studio.ExplorerMoodChip
import com.stealzalut.mobile.ui.viewmodel.studio.ExplorerOrientation
import com.stealzalut.mobile.ui.viewmodel.studio.ExplorerSourceMode
import com.stealzalut.mobile.ui.viewmodel.studio.FilmstripLutItem
import com.stealzalut.mobile.ui.viewmodel.studio.MatrixCompareMode
import com.stealzalut.mobile.ui.viewmodel.studio.StudioLiveTab
import com.stealzalut.mobile.ui.viewmodel.studio.StudioLiveUiState
import com.stealzalut.mobile.ui.viewmodel.studio.StudioViewportMode
import com.stealzalut.mobile.ui.viewmodel.studio.TileSliderOverrides
import com.stealzalut.mobile.ui.viewmodel.studio.UnifiedExplorerItem
import com.stealzalut.mobile.ui.viewmodel.studio.UnifiedSourceKind
import kotlin.math.roundToInt

/**
 * Unified Studio Live Workspace faithful to the 4+ Figma frames:
 * - Screen 1 (`5:11`) & Screen 5 (`15:51`): Studio Live, Auto-LUT & Progressive LOD
 * - Screen 2 (`5:105`) & Screen 6 (`15:127`): Intuitive Color & Harmony Explorer
 * - Screen 3 (`6:26`): Look Matrix 2x2 with synchronized zoom/pan
 * - Screen 4 (`6:91`): LUT A vs LUT B Comparator
 */
@Composable
fun StudioLiveScreen(
    state: StudioLiveUiState,
    onBack: () -> Unit,
    onProceedToExport: () -> Unit,
    onViewportModeChange: (StudioViewportMode) -> Unit,
    onTabSelected: (StudioLiveTab) -> Unit,
    onRunAutoLut: (AutoLutProfile) -> Unit,
    onSwapSlotsAB: () -> Unit,
    onKeepSlotA: () -> Unit,
    onKeepSlotB: () -> Unit,
    onFilmstripTap: (FilmstripLutItem) -> Unit,
    onFilmstripLongPress: (FilmstripLutItem) -> Unit,
    onPickLocalReference: (Uri) -> Unit,
    onPresetSelected: (ColorimetryPreset) -> Unit,
    onMethodSelected: (ColorTransferMethod) -> Unit,
    onLutSizeSelected: (LutSize) -> Unit,
    onColorSpaceSelected: (String) -> Unit = {},
    onResetSliders: () -> Unit,
    onSliderChange: (
        intensity: Float,
        skinProtection: Float,
        preserveLuminance: Float,
        neutralLock: Float,
        preserveVivid: Float,
        smoothSigma: Float,
        isDragging: Boolean
    ) -> Unit,
    onSliderChangeFinished: () -> Unit = {},
    onExplorerHarmonyFilterChange: (ExplorerHarmonyFilter) -> Unit = {},
    onHarmonyModeChange: (ColorHarmonyMode) -> Unit = {},
    onSwatchSelected: (Int) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onClearSearchQuery: () -> Unit = {},
    onSubmitSearch: () -> Unit,
    onToggleMoodChip: (ExplorerMoodChip) -> Unit = {},
    onToggleOrientation: (ExplorerOrientation) -> Unit = {},
    onExplorerSourceModeChange: (ExplorerSourceMode) -> Unit = {},
    onCatalogItemClick: (CatalogReferenceItem) -> Unit = {},
    onResetCatalogFilters: () -> Unit = onClearSearchQuery,
    onRemotePhotoClick: (RemoteReferencePhoto) -> Unit,
    onLocalLookClick: (IndexedLocalLook) -> Unit,
    onMatrixModeChange: (MatrixCompareMode) -> Unit,
    onSelectMatrixTile: (String) -> Unit,
    onCompareMatrixInAb: () -> Unit,
    onKeepMatrixWinner: () -> Unit,
    onRemoveFilmstripItem: (FilmstripLutItem) -> Unit = {},
    onOpenPhotoSwitcher: () -> Unit = {},
    onPickExternalImageForPreset: (Uri) -> Unit = {},
    onExplorerMixFilterChange: (ExplorerMixFilter) -> Unit = {},
    onUnifiedItemLongPress: (UnifiedExplorerItem) -> Unit = {},
    onOpenMatrixTileConfig: (String) -> Unit = {},
    onDismissMatrixTileConfig: () -> Unit = {},
    onUpdateMatrixTileConfig: (String, String, ColorTransferMethod) -> Unit = { _, _, _ -> },
    onOpenMatrixTileSliders: (String) -> Unit = {},
    onDismissMatrixTileSliders: () -> Unit = {},
    onUpdateMatrixTileSliders: (String, TileSliderOverrides) -> Unit = { _, _ -> },
    onPromoteMatrixTileToStudio: (String) -> Unit = {},
    onZoneCorrespondenceChanged: (Int, Int) -> Unit = { _, _ -> },
    onResetZoneCorrespondences: () -> Unit = {},
    onZoneSelected: (Int) -> Unit = {},
    onToggleZoneMaskMode: () -> Unit = {},
    onSearchFocusChange: (Boolean) -> Unit = {},
    onAnalyzeZones: () -> Unit = {},
    onSelectedZoneWeightChange: (Float) -> Unit = {},
    modifier: Modifier = Modifier
) {
    var matrixZoom by remember { mutableFloatStateOf(1.0f) }
    var matrixPan by remember { mutableStateOf(Offset.Zero) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) onPickLocalReference(uri)
    }
    val launchDevicePhotoPicker = {
        photoPickerLauncher.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
        )
    }

    val externalPresetLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) onPickExternalImageForPreset(uri)
    }
    val launchExternalPresetPicker = {
        externalPresetLauncher.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
        )
    }

    val availableLutChoices = remember(state.filmstripItems, state.savedPresets) {
        val choices = linkedMapOf<String, String>()
        state.filmstripItems.filter { !it.isOriginal }.forEach { choices[it.id] = it.label }
        state.savedPresets.forEach { choices.putIfAbsent(it.id, it.name) }
        choices.entries.map { it.key to it.value }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        StudioLiveTopBar(
            state = state,
            matrixZoom = matrixZoom,
            onOpenPhotoSwitcher = onOpenPhotoSwitcher,
            onLaunchExternalPresetPicker = launchExternalPresetPicker,
            onCloseExplorerSearch = { onSearchFocusChange(false) },
            onProceedToExport = onProceedToExport,
            onViewportModeChange = onViewportModeChange,
            onResetMatrixZoom = {
                matrixZoom = AppConstants.ZOOM_SCALE_MIN
                matrixPan = Offset.Zero
            },
            onSwapSlotsAB = onSwapSlotsAB
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            when {
                state.activeTab == StudioLiveTab.EXPLORER -> {
                    ExplorerContent(
                        state = state,
                        onHarmonyFilterChange = onExplorerHarmonyFilterChange,
                        onSwatchSelected = onSwatchSelected,
                        onSearchQueryChange = onSearchQueryChange,
                        onSearchFocusChange = onSearchFocusChange,
                        onClearSearchQuery = onClearSearchQuery,
                        onSubmitSearch = onSubmitSearch,
                        onToggleMoodChip = onToggleMoodChip,
                        onToggleOrientation = onToggleOrientation,
                        onMixFilterChange = onExplorerMixFilterChange,
                        onCatalogItemClick = onCatalogItemClick,
                        onRemotePhotoClick = onRemotePhotoClick,
                        onUnifiedItemLongPress = onUnifiedItemLongPress
                    )
                }

                state.viewportMode == StudioViewportMode.MATRIX_2X2 -> {
                    LookMatrixGrid(
                        matrixMode = state.matrixMode,
                        tiles = state.matrixTiles,
                        selectedTileId = state.selectedMatrixTileId,
                        totalTimeMs = state.matrixTotalTimeMs,
                        zoomScale = matrixZoom,
                        panOffset = matrixPan,
                        onTransformChange = { zoomDelta, panDelta ->
                            val nextZoom = (matrixZoom * zoomDelta).coerceIn(
                                AppConstants.ZOOM_SCALE_MIN,
                                AppConstants.ZOOM_SCALE_MAX
                            )
                            matrixZoom = nextZoom
                            matrixPan = if (nextZoom <= AppConstants.ZOOM_SCALE_MIN) Offset.Zero else matrixPan + panDelta
                        },
                        onResetTransform = {
                            matrixZoom = AppConstants.ZOOM_SCALE_MIN
                            matrixPan = Offset.Zero
                        },
                        onMatrixModeChange = onMatrixModeChange,
                        onSelectTile = onSelectMatrixTile,
                        onCompareInAb = onCompareMatrixInAb,
                        onKeepSelected = onKeepMatrixWinner,
                        isRenderingMatrix = state.isRenderingMatrix,
                        editingSlidersTileId = state.editingMatrixSlidersTileId,
                        editingConfigTileId = state.editingMatrixConfigTileId,
                        availableLutChoices = availableLutChoices,
                        defaultIntensity = state.intensity,
                        defaultSkinProtection = state.skinProtection,
                        defaultPreserveLuminance = state.preserveLuminance,
                        defaultNeutralLock = state.neutralLock,
                        defaultPreserveVivid = state.preserveVivid,
                        defaultSmoothSigma = state.smoothSigma,
                        onOpenTileConfig = onOpenMatrixTileConfig,
                        onDismissTileConfig = onDismissMatrixTileConfig,
                        onUpdateTileConfig = onUpdateMatrixTileConfig,
                        onOpenTileSliders = onOpenMatrixTileSliders,
                        onDismissTileSliders = onDismissMatrixTileSliders,
                        onUpdateTileSliders = onUpdateMatrixTileSliders,
                        onPromoteTileToStudio = onPromoteMatrixTileToStudio
                    )
                }

                state.viewportMode == StudioViewportMode.AB_LUT -> {
                    ComparatorAbContent(
                        state = state,
                        onKeepSlotA = onKeepSlotA,
                        onKeepSlotB = onKeepSlotB,
                        onFilmstripTap = onFilmstripTap,
                        onFilmstripLongPress = onFilmstripLongPress,
                        onRemoveFilmstripItem = onRemoveFilmstripItem,
                        onIntensityChange = { newVal ->
                            onSliderChange(
                                newVal,
                                state.skinProtection,
                                state.preserveLuminance,
                                state.neutralLock,
                                state.preserveVivid,
                                state.smoothSigma,
                                true
                            )
                        },
                        onIntensityChangeFinished = onSliderChangeFinished,
                        onAddRefClick = { onTabSelected(StudioLiveTab.EXPLORER) }
                    )
                }

                state.activeTab == StudioLiveTab.LOOKS -> {
                    LooksLibraryContent(
                        state = state,
                        onFilmstripTap = onFilmstripTap,
                        onFilmstripLongPress = onFilmstripLongPress,
                        onRemoveFilmstripItem = onRemoveFilmstripItem,
                        onAddRefClick = { onTabSelected(StudioLiveTab.EXPLORER) },
                        onPickPhotoBClick = launchDevicePhotoPicker,
                        onOpenMatrix = { onViewportModeChange(StudioViewportMode.MATRIX_2X2) },
                        onOpenAb = { onViewportModeChange(StudioViewportMode.AB_LUT) },
                        onPresetSelected = onPresetSelected,
                        onExploreClick = { onTabSelected(StudioLiveTab.EXPLORER) }
                    )
                }

                state.activeTab == StudioLiveTab.ZONES -> {
                    ZonesContent(
                        state = state,
                        onAnalyzeZones = onAnalyzeZones,
                        onZoneCorrespondenceChanged = onZoneCorrespondenceChanged,
                        onResetZoneCorrespondences = onResetZoneCorrespondences,
                        onZoneSelected = onZoneSelected,
                        onToggleZoneMaskMode = onToggleZoneMaskMode,
                        onSelectedZoneWeightChange = onSelectedZoneWeightChange,
                        onOpenExplorer = { onTabSelected(StudioLiveTab.EXPLORER) }
                    )
                }

                else -> {
                    SettingsAutoContent(
                        state = state,
                        onRunAutoLut = onRunAutoLut,
                        onMethodSelected = onMethodSelected,
                        onLutSizeSelected = onLutSizeSelected,
                        onColorSpaceSelected = onColorSpaceSelected,
                        onResetSliders = onResetSliders,
                        onSliderChange = onSliderChange,
                        onSliderChangeFinished = onSliderChangeFinished
                    )
                }
            }
        }

        StudioLiveBottomTabBar(
            activeTab = state.activeTab,
            onTabSelected = onTabSelected
        )
    }
}

@Composable
private fun StudioLiveTopBar(
    state: StudioLiveUiState,
    matrixZoom: Float,
    onOpenPhotoSwitcher: () -> Unit,
    onLaunchExternalPresetPicker: () -> Unit,
    onCloseExplorerSearch: () -> Unit,
    onProceedToExport: () -> Unit,
    onViewportModeChange: (StudioViewportMode) -> Unit,
    onResetMatrixZoom: () -> Unit,
    onSwapSlotsAB: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding(),
        color = MaterialTheme.colorScheme.surface
    ) {
        if (state.activeTab == StudioLiveTab.EXPLORER) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = AppDimens.SpacingStandard, vertical = AppDimens.SpacingSmall),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.explorer_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                if (state.isSearchFocused) {
                    SzlPillBadge(
                        text = stringResource(R.string.explorer_close_search),
                        style = SzlPillStyle.INACTIVE,
                        enforceMinTouchTarget = false,
                        onClick = onCloseExplorerSearch
                    )
                } else {
                    SzlPillBadge(
                        text = stringResource(R.string.explorer_btn_image_to_preset),
                        style = SzlPillStyle.ACTIVE_PRIMARY,
                        enforceMinTouchTarget = false,
                        onClick = onLaunchExternalPresetPicker
                    )
                }
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = AppDimens.SpacingMedium, vertical = AppDimens.SpacingSmall),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(AppDimens.CornerRadiusPill),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(AppDimens.BorderThin, MaterialTheme.colorScheme.outline),
                    modifier = Modifier
                        .clip(RoundedCornerShape(AppDimens.CornerRadiusPill))
                        .clickable(role = Role.Button, onClick = onOpenPhotoSwitcher)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingExtraSmall),
                        modifier = Modifier.padding(
                            start = AppDimens.SpacingExtraSmall,
                            end = AppDimens.SpacingSmall,
                            top = AppDimens.SpacingMicro,
                            bottom = AppDimens.SpacingMicro
                        )
                    ) {
                        val sourceBmp = state.sourceBitmap
                        if (sourceBmp != null && !sourceBmp.isRecycled) {
                            Image(
                                bitmap = sourceBmp.asImageBitmap(),
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(AppDimens.TopBarPhotoThumbSize)
                                    .clip(CircleShape)
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(AppDimens.TopBarPhotoThumbSize)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primaryContainer)
                            )
                        }
                        Text(
                            text = stringResource(R.string.studio_live_photo_switcher_btn),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1
                        )
                        Icon(
                            imageVector = MaterialTheme.icons.statusArrowDropDown,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(AppDimens.IconSmall)
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingExtraSmall)) {
                    SzlPillBadge(
                        text = stringResource(R.string.studio_live_mode_orig),
                        style = if (state.viewportMode == StudioViewportMode.ORIG_SPLIT) SzlPillStyle.ACTIVE_PRIMARY else SzlPillStyle.INACTIVE,
                        enforceMinTouchTarget = false,
                        onClick = { onViewportModeChange(StudioViewportMode.ORIG_SPLIT) }
                    )
                    SzlPillBadge(
                        text = stringResource(R.string.studio_live_mode_ab),
                        style = if (state.viewportMode == StudioViewportMode.AB_LUT) SzlPillStyle.ACTIVE_PRIMARY else SzlPillStyle.INACTIVE,
                        enforceMinTouchTarget = false,
                        onClick = { onViewportModeChange(StudioViewportMode.AB_LUT) }
                    )
                    SzlPillBadge(
                        text = stringResource(R.string.studio_live_mode_matrix),
                        style = if (state.viewportMode == StudioViewportMode.MATRIX_2X2) SzlPillStyle.ACTIVE_PRIMARY else SzlPillStyle.INACTIVE,
                        enforceMinTouchTarget = false,
                        onClick = { onViewportModeChange(StudioViewportMode.MATRIX_2X2) }
                    )
                }

                when (state.viewportMode) {
                    StudioViewportMode.ORIG_SPLIT -> {
                        SzlPillBadge(
                            text = stringResource(R.string.studio_live_export_btn),
                            style = SzlPillStyle.ACTIVE_PRIMARY,
                            leadingIcon = MaterialTheme.icons.actionExport,
                            enforceMinTouchTarget = false,
                            onClick = onProceedToExport
                        )
                    }
                    StudioViewportMode.AB_LUT -> {
                        SzlPillBadge(
                            text = stringResource(R.string.studio_live_swap_btn),
                            style = SzlPillStyle.INACTIVE,
                            leadingIcon = MaterialTheme.icons.actionSwap,
                            enforceMinTouchTarget = false,
                            onClick = onSwapSlotsAB
                        )
                    }
                    StudioViewportMode.MATRIX_2X2 -> {
                        SzlPillBadge(
                            text = stringResource(R.string.studio_live_sync_zoom_badge, matrixZoom),
                            style = SzlPillStyle.INACTIVE,
                            enforceMinTouchTarget = false,
                            onClick = onResetMatrixZoom
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun rememberViewportToastMessage(state: StudioLiveUiState): String? = when {
    state.isExtractingRemoteLut -> stringResource(R.string.studio_live_toast_extracting_lut)
    state.isCalibratingAuto -> stringResource(R.string.studio_live_toast_auto_calibrating)
    else -> null
}

@Composable
private fun LooksLibraryContent(
    state: StudioLiveUiState,
    onFilmstripTap: (FilmstripLutItem) -> Unit,
    onFilmstripLongPress: (FilmstripLutItem) -> Unit,
    onRemoveFilmstripItem: (FilmstripLutItem) -> Unit,
    onAddRefClick: () -> Unit,
    onPickPhotoBClick: () -> Unit,
    onOpenMatrix: () -> Unit,
    onOpenAb: () -> Unit,
    onPresetSelected: (ColorimetryPreset) -> Unit,
    onExploreClick: () -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .background(MaterialTheme.szlColors.photoDarkroom)
        ) {
            DoubleViewComparison(
                sourceBitmap = state.sourceBitmap,
                previewBitmap = state.gradedBitmap,
                intensity = state.intensity,
                executionTimeMs = state.previewRenderTimeMs,
                fillAvailableHeight = true,
                comparisonMode = ComparisonMode.ORIGINAL_VS_GRADED,
                hasFaceDetected = state.hasFaceDetected,
                showHeaderBar = false,
                currentLodTier = state.currentLodTier,
                isRefiningLod = state.isRefiningLod,
                lodProgress = state.lodProgress,
                loadingToastMessage = rememberViewportToastMessage(state),
                baseOriginalBitmap = state.sourceBitmap,
                isCacheHit = state.isCacheHit,
                cacheUsedMb = state.cacheUsedMb,
                cacheMaxMb = state.cacheMaxMb,
                modifier = Modifier.fillMaxSize()
            )
        }

        LiveLutFilmstrip(
            items = state.filmstripItems,
            activeLutId = state.activeLutId,
            pinnedSlotALutId = state.pinnedSlotALutId,
            isAbMode = false,
            inlineIntensityLutId = null,
            activeIntensity = state.intensity,
            onTapItem = onFilmstripTap,
            onLongPressItem = onFilmstripLongPress,
            onRemoveItem = onRemoveFilmstripItem,
            onIntensityChange = {},
            onIntensityChangeFinished = {},
            onAddReferenceClick = onAddRefClick
        )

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
                    .padding(horizontal = AppDimens.SpacingSpacious, vertical = AppDimens.SpacingLarge),
                verticalArrangement = Arrangement.spacedBy(AppDimens.SpacingNormal)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingMedium),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SzlPillBadge(
                        text = stringResource(R.string.studio_live_pick_photo_b),
                        style = SzlPillStyle.ACTIVE_PRIMARY,
                        leadingIcon = MaterialTheme.icons.actionAddPhoto,
                        onClick = onPickPhotoBClick
                    )
                    SzlPillBadge(
                        text = stringResource(R.string.studio_live_mode_matrix),
                        style = SzlPillStyle.INACTIVE,
                        onClick = onOpenMatrix
                    )
                    SzlPillBadge(
                        text = stringResource(R.string.studio_live_mode_ab),
                        style = SzlPillStyle.INACTIVE,
                        onClick = onOpenAb
                    )
                }

                Text(
                    text = stringResource(R.string.studio_live_saved_presets_label),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (state.savedPresets.isEmpty()) {
                    SzlPillBadge(
                        text = stringResource(R.string.explorer_cta_explore_unsplash),
                        style = SzlPillStyle.PRIMARY_CONTAINER,
                        onClick = onExploreClick
                    )
                } else {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingMedium)
                    ) {
                        items(state.savedPresets, key = { it.id }) { preset ->
                            val isSelected = state.activeLutId == preset.id
                            val shape = RoundedCornerShape(AppDimens.CornerRadiusCard)
                            Surface(
                                shape = shape,
                                color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                                border = BorderStroke(
                                    width = if (isSelected) AppDimens.BorderMedium else AppDimens.BorderThin,
                                    color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                                ),
                                modifier = Modifier
                                    .size(
                                        width = AppDimens.PresetCardWidth,
                                        height = AppDimens.PresetCardImageHeight + AppDimens.SpacingHuge + AppDimens.SpacingSmall
                                    )
                                    .clip(shape)
                                    .clickable(role = Role.Button) { onPresetSelected(preset) }
                            ) {
                                Column(modifier = Modifier.fillMaxSize()) {
                                    PresetThumbnailImage(
                                        thumbnailPath = preset.thumbnailPath,
                                        referenceImagePath = preset.referenceImagePath,
                                        paletteHexes = preset.paletteHexes,
                                        contentDescription = preset.name,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(AppDimens.PresetCardImageHeight)
                                    )
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(
                                                horizontal = AppDimens.SpacingSmall,
                                                vertical = AppDimens.SpacingExtraSmall
                                            ),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingMicro)
                                    ) {
                                        if (isSelected) {
                                            Icon(
                                                imageVector = MaterialTheme.icons.statusCheck,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(AppDimens.IconMicro)
                                            )
                                        }
                                        Text(
                                            text = preset.name,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsAutoContent(
    state: StudioLiveUiState,
    onRunAutoLut: (AutoLutProfile) -> Unit,
    onMethodSelected: (ColorTransferMethod) -> Unit,
    onLutSizeSelected: (LutSize) -> Unit,
    onColorSpaceSelected: (String) -> Unit,
    onResetSliders: () -> Unit,
    onSliderChange: (Float, Float, Float, Float, Float, Float, Boolean) -> Unit,
    onSliderChangeFinished: () -> Unit
) {
    val methods = listOf(
        ColorTransferMethod.LOOK,
        ColorTransferMethod.HM_MKL_HM,
        ColorTransferMethod.OKLAB,
        ColorTransferMethod.AMBIANCE
    )
    val orderedSizes = listOf(LutSize.STANDARD, LutSize.HIGH, LutSize.FAST)

    Column(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(0.95f)
                .background(MaterialTheme.szlColors.photoDarkroom)
        ) {
            DoubleViewComparison(
                sourceBitmap = state.sourceBitmap,
                previewBitmap = state.gradedBitmap,
                intensity = state.intensity,
                executionTimeMs = state.previewRenderTimeMs,
                fillAvailableHeight = true,
                comparisonMode = ComparisonMode.ORIGINAL_VS_GRADED,
                hasFaceDetected = state.hasFaceDetected,
                showHeaderBar = false,
                currentLodTier = state.currentLodTier,
                isRefiningLod = state.isRefiningLod,
                lodProgress = state.lodProgress,
                loadingToastMessage = rememberViewportToastMessage(state),
                baseOriginalBitmap = state.sourceBitmap,
                isCacheHit = state.isCacheHit,
                cacheUsedMb = state.cacheUsedMb,
                cacheMaxMb = state.cacheMaxMb,
                modifier = Modifier.fillMaxSize()
            )
        }

        Surface(
            shape = RoundedCornerShape(
                topStart = AppDimens.CornerRadiusEditorSheet,
                topEnd = AppDimens.CornerRadiusEditorSheet
            ),
            color = MaterialTheme.colorScheme.surfaceVariant,
            border = BorderStroke(AppDimens.BorderThin, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
                .fillMaxWidth()
                .weight(1.12f)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = AppDimens.SpacingStandard, vertical = AppDimens.SpacingMedium)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(AppDimens.SpacingSmall)
            ) {
                // Row 1: `[Subtil | Auto | Fort]` segmented container + `[Reset]`
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(AppDimens.CornerRadiusPill),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(AppDimens.BorderThin, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Row(
                            modifier = Modifier.padding(AppDimens.SpacingMicro),
                            horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingMicro),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AutoSegmentPill(
                                label = stringResource(R.string.studio_live_profile_subtle),
                                selected = state.autoProfile == AutoLutProfile.SUBTLE,
                                onClick = { onRunAutoLut(AutoLutProfile.SUBTLE) }
                            )
                            AutoSegmentPill(
                                label = stringResource(R.string.studio_live_profile_balanced),
                                selected = state.autoProfile == AutoLutProfile.BALANCED,
                                onClick = { onRunAutoLut(AutoLutProfile.BALANCED) }
                            )
                            AutoSegmentPill(
                                label = stringResource(R.string.studio_live_profile_cinema),
                                selected = state.autoProfile == AutoLutProfile.CINEMA,
                                onClick = { onRunAutoLut(AutoLutProfile.CINEMA) }
                            )
                        }
                    }

                    SzlPillBadge(
                        text = stringResource(R.string.studio_live_reset_sliders),
                        style = SzlPillStyle.INACTIVE,
                        enforceMinTouchTarget = false,
                        onClick = onResetSliders
                    )
                }

                // Row 2: `[33³ | 65³ | sRGB | P3 | Rec.709 | ...]` single-line scrollable strip
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingSmall),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(orderedSizes, key = { "sz_${it.name}" }) { size ->
                        SzlPillBadge(
                            text = stringResource(R.string.studio_lut_grid_cube_short, size.size),
                            style = if (state.lutSize == size) SzlPillStyle.ACTIVE_PRIMARY else SzlPillStyle.INACTIVE,
                            enforceMinTouchTarget = false,
                            onClick = { onLutSizeSelected(size) }
                        )
                    }
                    items(RgbSpaces.CUBE_SPACES, key = { "spc_${it.key}" }) { space ->
                        val isSelected = state.exportColorSpaceKey.equals(space.key, ignoreCase = true)
                        SzlPillBadge(
                            text = space.hostName,
                            style = if (isSelected) SzlPillStyle.ACTIVE_PRIMARY else SzlPillStyle.INACTIVE,
                            enforceMinTouchTarget = false,
                            onClick = { onColorSpaceSelected(space.key) }
                        )
                    }
                    items(methods, key = { "meth_${it.key}" }) { method ->
                        val shortName = when (method) {
                            ColorTransferMethod.LOOK -> stringResource(R.string.studio_live_method_look_short)
                            else -> method.key.uppercase()
                        }
                        SzlPillBadge(
                            text = shortName,
                            style = if (state.activeMethod == method) SzlPillStyle.PRIMARY_CONTAINER else SzlPillStyle.INACTIVE,
                            enforceMinTouchTarget = false,
                            onClick = { onMethodSelected(method) }
                        )
                    }
                }

                SzlSlider(
                    title = stringResource(R.string.studio_live_slider_intensity_gpu),
                    value = state.intensity,
                    onValueChange = {
                        onSliderChange(it, state.skinProtection, state.preserveLuminance, state.neutralLock, state.preserveVivid, state.smoothSigma, true)
                    },
                    onValueChangeFinished = onSliderChangeFinished,
                    min = 0f,
                    max = 1f,
                    step = 0.01f,
                    defaultValue = 1.0f
                )
                SzlSlider(
                    title = stringResource(R.string.studio_live_slider_skin_lod),
                    value = state.skinProtection,
                    onValueChange = {
                        onSliderChange(state.intensity, it, state.preserveLuminance, state.neutralLock, state.preserveVivid, state.smoothSigma, true)
                    },
                    onValueChangeFinished = onSliderChangeFinished,
                    min = 0f,
                    max = 1f,
                    step = 0.01f,
                    defaultValue = 0.0f
                )
                SzlSlider(
                    title = stringResource(R.string.studio_live_slider_luma_lock),
                    value = state.preserveLuminance,
                    onValueChange = {
                        onSliderChange(state.intensity, state.skinProtection, it, state.neutralLock, state.preserveVivid, state.smoothSigma, true)
                    },
                    onValueChangeFinished = onSliderChangeFinished,
                    min = 0f,
                    max = 1f,
                    step = 0.01f,
                    defaultValue = 0.0f
                )
                SzlSlider(
                    title = stringResource(R.string.studio_live_slider_neutral_axis),
                    value = state.neutralLock,
                    onValueChange = {
                        onSliderChange(state.intensity, state.skinProtection, state.preserveLuminance, it, state.preserveVivid, state.smoothSigma, true)
                    },
                    onValueChangeFinished = onSliderChangeFinished,
                    min = 0f,
                    max = 1f,
                    step = 0.01f,
                    defaultValue = 0.0f
                )
                SzlSlider(
                    title = stringResource(R.string.studio_live_slider_preserve_vivid),
                    value = state.preserveVivid,
                    onValueChange = {
                        onSliderChange(state.intensity, state.skinProtection, state.preserveLuminance, state.neutralLock, it, state.smoothSigma, true)
                    },
                    onValueChangeFinished = onSliderChangeFinished,
                    min = 0f,
                    max = 1f,
                    step = 0.01f,
                    defaultValue = 0.0f
                )
                SzlSlider(
                    title = stringResource(R.string.studio_live_slider_smooth_3d),
                    value = state.smoothSigma,
                    onValueChange = {
                        onSliderChange(state.intensity, state.skinProtection, state.preserveLuminance, state.neutralLock, state.preserveVivid, it, true)
                    },
                    onValueChangeFinished = onSliderChangeFinished,
                    min = 0f,
                    max = 1f,
                    step = 0.01f,
                    defaultValue = 0.0f
                )
            }
        }
    }
}

@Composable
private fun AutoSegmentPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(AppDimens.CornerRadiusPill),
        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
        modifier = Modifier
            .clip(RoundedCornerShape(AppDimens.CornerRadiusPill))
            .clickable(role = Role.Tab, onClick = onClick)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.padding(
                horizontal = AppDimens.SpacingLarge,
                vertical = AppDimens.SpacingExtraSmall
            )
        )
    }
}

@Composable
private fun ZonesContent(
    state: StudioLiveUiState,
    onAnalyzeZones: () -> Unit,
    onZoneCorrespondenceChanged: (Int, Int) -> Unit,
    onResetZoneCorrespondences: () -> Unit,
    onZoneSelected: (Int) -> Unit,
    onToggleZoneMaskMode: () -> Unit,
    onSelectedZoneWeightChange: (Float) -> Unit,
    onOpenExplorer: () -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(0.95f)
                .background(MaterialTheme.szlColors.photoDarkroom)
        ) {
            val activeMaskBmp = state.zoneMaskBitmap
            if (state.isZoneMaskVisible && activeMaskBmp != null && !activeMaskBmp.isRecycled) {
                Image(
                    bitmap = activeMaskBmp.asImageBitmap(),
                    contentDescription = stringResource(R.string.zone_inspector_mask_preview),
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                DoubleViewComparison(
                    sourceBitmap = state.sourceBitmap,
                    previewBitmap = state.gradedBitmap,
                    intensity = state.intensity,
                    executionTimeMs = state.previewRenderTimeMs,
                    fillAvailableHeight = true,
                    comparisonMode = ComparisonMode.ORIGINAL_VS_GRADED,
                    hasFaceDetected = false,
                    showHeaderBar = false,
                    currentLodTier = state.currentLodTier,
                    isRefiningLod = state.isRefiningLod,
                    lodProgress = state.lodProgress,
                    loadingToastMessage = rememberViewportToastMessage(state),
                    baseOriginalBitmap = state.sourceBitmap,
                    isCacheHit = state.isCacheHit,
                    cacheUsedMb = state.cacheUsedMb,
                    cacheMaxMb = state.cacheMaxMb,
                    modifier = Modifier.fillMaxSize()
                )
            }

            if (state.isZoneMaskVisible && state.selectedZoneIndex >= 0) {
                Surface(
                    shape = RoundedCornerShape(AppDimens.CornerRadiusPill),
                    color = MaterialTheme.colorScheme.background.copy(alpha = 0.85f),
                    border = BorderStroke(AppDimens.BorderThin, MaterialTheme.colorScheme.primary),
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(AppDimens.SpacingMedium)
                ) {
                    Text(
                        text = stringResource(R.string.studio_zones_active_mask_badge, state.selectedZoneIndex + 1),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(
                            horizontal = AppDimens.SpacingNormal,
                            vertical = AppDimens.SpacingMicro
                        )
                    )
                }
            }
        }

        Surface(
            shape = RoundedCornerShape(
                topStart = AppDimens.CornerRadiusEditorSheet,
                topEnd = AppDimens.CornerRadiusEditorSheet
            ),
            color = MaterialTheme.colorScheme.surfaceVariant,
            border = BorderStroke(AppDimens.BorderThin, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
                .fillMaxWidth()
                .weight(1.12f)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = AppDimens.SpacingStandard, vertical = AppDimens.SpacingMedium)
            ) {
                val selectedZoneId = state.zoneTransferSummary?.sourceZones
                    ?.getOrNull(state.selectedZoneIndex)?.id
                    ?: (state.selectedZoneIndex.coerceAtLeast(0) + 1)
                StudioZonesPanel(
                    source = state.zoneSourceAnalysis,
                    reference = state.zoneReferenceAnalysis,
                    zoneTransfer = state.zoneTransferSummary,
                    selectedZoneIndex = state.selectedZoneIndex,
                    hasActiveMask = state.isZoneMaskVisible,
                    zoneWeight = state.zoneWeights[selectedZoneId] ?: state.selectedZoneWeight,
                    isAnalyzingZones = state.isAnalyzingZones,
                    onAnalyzeClick = onAnalyzeZones,
                    onToggleMaskClick = onToggleZoneMaskMode,
                    onResetClick = onResetZoneCorrespondences,
                    onZoneSelected = onZoneSelected,
                    onZoneCorrespondenceChanged = onZoneCorrespondenceChanged,
                    onZoneWeightChange = onSelectedZoneWeightChange,
                    onOpenExplorer = onOpenExplorer
                )
            }
        }
    }
}

@Composable
private fun ComparatorAbContent(
    state: StudioLiveUiState,
    onKeepSlotA: () -> Unit,
    onKeepSlotB: () -> Unit,
    onFilmstripTap: (FilmstripLutItem) -> Unit,
    onFilmstripLongPress: (FilmstripLutItem) -> Unit,
    onRemoveFilmstripItem: (FilmstripLutItem) -> Unit,
    onIntensityChange: (Float) -> Unit,
    onIntensityChangeFinished: () -> Unit,
    onAddRefClick: () -> Unit
) {
    val slotAItem = state.pinnedSlotAItem ?: state.filmstripItems.getOrNull(1)
    val slotBItem = state.activeFilmstripItem ?: state.filmstripItems.lastOrNull()

    val slotALabel = stringResource(
        R.string.studio_live_ab_slot_a_badge,
        slotAItem?.label ?: stringResource(R.string.studio_live_mode_orig),
        ((slotAItem?.intensity ?: 0.82f) * AppConstants.INTENSITY_PERCENT_MULTIPLIER).roundToInt()
    )
    val slotBLabel = stringResource(
        R.string.studio_live_ab_slot_b_badge,
        slotBItem?.label ?: stringResource(R.string.studio_live_mode_orig),
        (state.intensity * AppConstants.INTENSITY_PERCENT_MULTIPLIER).roundToInt()
    )

    Column(modifier = Modifier.fillMaxSize()) {
        DoubleViewComparison(
            sourceBitmap = state.slotABitmap ?: state.sourceBitmap,
            previewBitmap = state.gradedBitmap,
            intensity = state.intensity,
            fillAvailableHeight = true,
            comparisonMode = ComparisonMode.LUT_A_VS_LUT_B,
            slotALabel = slotALabel,
            slotBLabel = slotBLabel,
            onKeepSlotA = onKeepSlotA,
            onKeepSlotB = onKeepSlotB,
            showHeaderBar = false,
            currentLodTier = state.currentLodTier,
            isRefiningLod = state.isRefiningLod,
            lodProgress = state.lodProgress,
            loadingToastMessage = rememberViewportToastMessage(state),
            baseOriginalBitmap = state.sourceBitmap,
            slotAIntensity = state.slotAIntensity,
            isCacheHit = state.isCacheHit,
            cacheUsedMb = state.cacheUsedMb,
            cacheMaxMb = state.cacheMaxMb,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        )

        Surface(
            shape = RoundedCornerShape(
                topStart = AppDimens.CornerRadiusModal,
                topEnd = AppDimens.CornerRadiusModal
            ),
            color = MaterialTheme.colorScheme.surfaceVariant,
            border = BorderStroke(AppDimens.BorderThin, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = stringResource(R.string.studio_live_ab_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(
                        start = AppDimens.SpacingStandard,
                        end = AppDimens.SpacingStandard,
                        top = AppDimens.SpacingNormal
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                LiveLutFilmstrip(
                    items = state.filmstripItems,
                    activeLutId = state.activeLutId,
                    pinnedSlotALutId = state.pinnedSlotALutId,
                    isAbMode = true,
                    inlineIntensityLutId = null,
                    activeIntensity = state.intensity,
                    onTapItem = onFilmstripTap,
                    onLongPressItem = onFilmstripLongPress,
                    onRemoveItem = onRemoveFilmstripItem,
                    onIntensityChange = onIntensityChange,
                    onIntensityChangeFinished = onIntensityChangeFinished,
                    onAddReferenceClick = onAddRefClick
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ExplorerContent(
    state: StudioLiveUiState,
    onHarmonyFilterChange: (ExplorerHarmonyFilter) -> Unit,
    onSwatchSelected: (Int) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onSearchFocusChange: (Boolean) -> Unit,
    onClearSearchQuery: () -> Unit,
    onSubmitSearch: () -> Unit,
    onToggleMoodChip: (ExplorerMoodChip) -> Unit,
    onToggleOrientation: (ExplorerOrientation) -> Unit,
    onMixFilterChange: (ExplorerMixFilter) -> Unit,
    onCatalogItemClick: (CatalogReferenceItem) -> Unit,
    onRemotePhotoClick: (RemoteReferencePhoto) -> Unit,
    onUnifiedItemLongPress: (UnifiedExplorerItem) -> Unit
) {
    val context = LocalContext.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        ColorHarmonySearchBar(
            sourceBitmap = state.sourceBitmap,
            analysis = state.localColorAnalysis,
            harmonyFilter = state.explorerHarmonyFilter,
            swatches = state.harmonySwatches,
            unsplashColorTokens = state.unsplashColorTokens,
            selectedSwatchIndex = state.selectedSwatchIndex,
            selectedUnsplashColor = state.selectedUnsplashColor,
            searchQuery = state.searchQuery,
            isSearchFocused = state.isSearchFocused,
            activeMoodChips = state.activeMoodChips,
            selectedOrientation = state.selectedOrientation,
            explorerMixFilter = state.explorerMixFilter,
            isUnsplashConfigured = state.isUnsplashConfigured,
            onHarmonyFilterChange = onHarmonyFilterChange,
            onSwatchSelected = onSwatchSelected,
            onQueryChange = onSearchQueryChange,
            onSearchFocusChange = onSearchFocusChange,
            onClearQuery = onClearSearchQuery,
            onSubmitSearch = onSubmitSearch,
            onToggleMoodChip = onToggleMoodChip,
            onToggleOrientation = onToggleOrientation,
            onMixFilterChange = onMixFilterChange
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(horizontal = AppDimens.SpacingStandard)
        ) {
            if ((state.isLoadingCatalog || state.isLoadingExplorer) && state.unifiedExplorerItems.isEmpty()) {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingNormal),
                    verticalArrangement = Arrangement.spacedBy(AppDimens.SpacingNormal),
                    contentPadding = PaddingValues(bottom = AppDimens.SpacingMedium),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(4) {
                        ExplorerSkeletonCard()
                    }
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingNormal),
                    verticalArrangement = Arrangement.spacedBy(AppDimens.SpacingNormal),
                    contentPadding = PaddingValues(bottom = AppDimens.SpacingMedium),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(state.unifiedExplorerItems, key = { "uni_${it.id}" }) { item ->
                        val catThumb = item.catalogItem?.id?.let { state.catalogThumbnails[it] }
                        val remoteThumb = item.remotePhoto?.id?.let { state.remoteThumbnails[it] }
                        val activeThumb = catThumb ?: remoteThumb
                        val placeholderColor = parseHexSafely(
                            item.dominantHexes.firstOrNull().orEmpty(),
                            MaterialTheme.colorScheme.surfaceVariant
                        )
                        val badgeColor = if (item.sourceKind == UnifiedSourceKind.UNSPLASH) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.szlColors.success
                        }
                        Surface(
                            shape = RoundedCornerShape(AppDimens.CornerRadiusCard),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(AppDimens.BorderThin, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(AppDimens.CornerRadiusCard))
                                .combinedClickable(
                                    role = Role.Button,
                                    onClick = {
                                        if (state.isSearchFocused) {
                                            onSearchFocusChange(false)
                                        }
                                        when {
                                            item.catalogItem != null -> onCatalogItemClick(item.catalogItem)
                                            item.remotePhoto != null -> onRemotePhotoClick(item.remotePhoto)
                                        }
                                    },
                                    onLongClick = { onUnifiedItemLongPress(item) }
                                )
                        ) {
                            Column {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(AppDimens.ExplorerCardImageHeight)
                                        .background(placeholderColor)
                                ) {
                                    if (activeThumb != null && !activeThumb.isRecycled) {
                                        Image(
                                            bitmap = activeThumb.asImageBitmap(),
                                            contentDescription = item.title,
                                            modifier = Modifier.fillMaxSize(),
                                            contentScale = ContentScale.Crop
                                        )
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(AppDimens.CornerRadiusPill),
                                        color = MaterialTheme.colorScheme.background.copy(alpha = 0.85f),
                                        modifier = Modifier
                                            .align(Alignment.TopStart)
                                            .padding(AppDimens.SpacingSmall)
                                    ) {
                                        Text(
                                            text = stringResource(R.string.explorer_card_match_only, item.matchScorePercent),
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = badgeColor,
                                            maxLines = 1,
                                            modifier = Modifier.padding(
                                                horizontal = AppDimens.SpacingSmall,
                                                vertical = AppDimens.SpacingMicro
                                            )
                                        )
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(AppDimens.CornerRadiusPill),
                                        color = MaterialTheme.colorScheme.background.copy(alpha = 0.85f),
                                        modifier = Modifier
                                            .align(Alignment.BottomStart)
                                            .padding(AppDimens.SpacingSmall)
                                    ) {
                                        Text(
                                            text = item.title,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.padding(
                                                horizontal = AppDimens.SpacingSmall,
                                                vertical = AppDimens.SpacingMicro
                                            )
                                        )
                                    }
                                }

                                val remote = item.remotePhoto
                                if (remote != null) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingMicro),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = AppDimens.SpacingSmall, vertical = AppDimens.SpacingMicro)
                                    ) {
                                        Text(
                                            text = stringResource(R.string.explorer_photo_by_prefix),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1
                                        )
                                        Text(
                                            text = remote.photographerName.ifBlank { remote.photographerUsername },
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            textDecoration = TextDecoration.Underline,
                                            color = MaterialTheme.colorScheme.primary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier
                                                .weight(1f, fill = false)
                                                .clickable(role = Role.Button) {
                                                    runCatching {
                                                        context.startActivity(
                                                            Intent(Intent.ACTION_VIEW, Uri.parse(remote.photographerAttributionUri))
                                                        )
                                                    }
                                                }
                                        )
                                        Text(
                                            text = stringResource(R.string.explorer_photo_on_mid),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1
                                        )
                                        Text(
                                            text = stringResource(R.string.explorer_unsplash_brand),
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            textDecoration = TextDecoration.Underline,
                                            color = MaterialTheme.colorScheme.primary,
                                            maxLines = 1,
                                            modifier = Modifier.clickable(role = Role.Button) {
                                                runCatching {
                                                    context.startActivity(
                                                        Intent(Intent.ACTION_VIEW, Uri.parse(remote.unsplashReferralUri))
                                                    )
                                                }
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StudioLiveBottomTabBar(
    activeTab: StudioLiveTab,
    onTabSelected: (StudioLiveTab) -> Unit
) {
    val tabs = listOf(
        StudioLiveTab.LOOKS to stringResource(R.string.studio_live_tab_looks),
        StudioLiveTab.SETTINGS to stringResource(R.string.studio_live_tab_settings),
        StudioLiveTab.ZONES to stringResource(R.string.studio_live_tab_zones),
        StudioLiveTab.EXPLORER to stringResource(R.string.studio_live_tab_explorer)
    )

    Surface(
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(AppDimens.BorderThin, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = AppDimens.SpacingLarge,
                    end = AppDimens.SpacingLarge,
                    top = AppDimens.SpacingMedium,
                    bottom = AppDimens.SpacingStandard
                ),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            tabs.forEach { (tab, label) ->
                val isSelected = tab == activeTab
                Surface(
                    shape = RoundedCornerShape(AppDimens.CornerRadiusPill),
                    color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = AppDimens.MinInteractiveTarget)
                        .clip(RoundedCornerShape(AppDimens.CornerRadiusPill))
                        .clickable(role = Role.Tab) { onTabSelected(tab) }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}
