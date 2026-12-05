package com.stealzalut.mobile.ui.screens.studio

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.material3.minimumInteractiveComponentSize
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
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
import com.stealzalut.mobile.ui.components.SzlHeaderPillButton
import com.stealzalut.mobile.ui.components.SzlMediaCard
import com.stealzalut.mobile.ui.components.SzlPillBadge
import com.stealzalut.mobile.ui.components.SzlPillStyle
import com.stealzalut.mobile.ui.components.SzlSlider
import com.stealzalut.mobile.ui.components.SzlSubTabBar
import com.stealzalut.mobile.ui.components.SzlSubTabItem
import com.stealzalut.mobile.ui.components.SzlTactileChip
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
    showDeveloperTelemetry: Boolean = false,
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
                        onPromoteTileToStudio = onPromoteMatrixTileToStudio,
                        showDeveloperTelemetry = showDeveloperTelemetry
                    )
                }

                state.viewportMode == StudioViewportMode.AB_LUT -> {
                    ComparatorAbContent(
                        state = state,
                        showDeveloperTelemetry = showDeveloperTelemetry,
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
                        showDeveloperTelemetry = showDeveloperTelemetry,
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
                        showDeveloperTelemetry = showDeveloperTelemetry,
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
                        showDeveloperTelemetry = showDeveloperTelemetry,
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
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface
    ) {
        if (state.activeTab == StudioLiveTab.EXPLORER) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = AppDimens.SpacingStandard, vertical = AppDimens.SpacingExtraSmall),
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
                    SzlHeaderPillButton(
                        label = stringResource(R.string.explorer_close_search),
                        onClick = onCloseExplorerSearch
                    )
                } else {
                    SzlHeaderPillButton(
                        label = stringResource(R.string.explorer_btn_image_to_preset),
                        onClick = onLaunchExternalPresetPicker,
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        borderColor = null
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
                        .minimumInteractiveComponentSize()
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
                            val sourceImageBitmap = remember(sourceBmp) { sourceBmp.asImageBitmap() }
                            Image(
                                bitmap = sourceImageBitmap,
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
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                        Icon(
                            imageVector = MaterialTheme.icons.statusArrowDropDown,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(AppDimens.IconSmall)
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingExtraSmall, Alignment.CenterHorizontally)
                ) {
                    SzlPillBadge(
                        text = stringResource(R.string.studio_live_mode_orig),
                        style = if (state.viewportMode == StudioViewportMode.ORIG_SPLIT) SzlPillStyle.ACTIVE_PRIMARY else SzlPillStyle.INACTIVE,
                        onClick = { onViewportModeChange(StudioViewportMode.ORIG_SPLIT) }
                    )
                    SzlPillBadge(
                        text = stringResource(R.string.studio_live_mode_ab),
                        style = if (state.viewportMode == StudioViewportMode.AB_LUT) SzlPillStyle.ACTIVE_PRIMARY else SzlPillStyle.INACTIVE,
                        onClick = { onViewportModeChange(StudioViewportMode.AB_LUT) }
                    )
                    SzlPillBadge(
                        text = stringResource(R.string.studio_live_mode_matrix),
                        style = if (state.viewportMode == StudioViewportMode.MATRIX_2X2) SzlPillStyle.ACTIVE_PRIMARY else SzlPillStyle.INACTIVE,
                        onClick = { onViewportModeChange(StudioViewportMode.MATRIX_2X2) }
                    )
                }

                when (state.viewportMode) {
                    StudioViewportMode.ORIG_SPLIT -> {
                        SzlPillBadge(
                            text = stringResource(R.string.studio_live_export_btn),
                            style = SzlPillStyle.ACTIVE_PRIMARY,
                            leadingIcon = MaterialTheme.icons.actionExport,
                            onClick = onProceedToExport
                        )
                    }
                    StudioViewportMode.AB_LUT -> {
                        SzlPillBadge(
                            text = stringResource(R.string.studio_live_swap_btn),
                            style = SzlPillStyle.INACTIVE,
                            leadingIcon = MaterialTheme.icons.actionSwap,
                            onClick = onSwapSlotsAB
                        )
                    }
                    StudioViewportMode.MATRIX_2X2 -> {
                        SzlPillBadge(
                            text = stringResource(R.string.studio_live_sync_zoom_badge, matrixZoom),
                            style = SzlPillStyle.INACTIVE,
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
    showDeveloperTelemetry: Boolean,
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
                showDeveloperTelemetry = showDeveloperTelemetry,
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
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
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
                            SzlMediaCard(
                                title = preset.name,
                                thumbnailPath = preset.thumbnailPath,
                                referenceImagePath = preset.referenceImagePath,
                                paletteHexes = preset.paletteHexes,
                                selected = isSelected,
                                thumbnailHeight = AppDimens.PresetCardImageHeight,
                                onClick = { onPresetSelected(preset) },
                                modifier = Modifier.width(AppDimens.PresetCardWidth)
                            )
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
    showDeveloperTelemetry: Boolean,
    onRunAutoLut: (AutoLutProfile) -> Unit,
    onMethodSelected: (ColorTransferMethod) -> Unit,
    onLutSizeSelected: (LutSize) -> Unit,
    onColorSpaceSelected: (String) -> Unit,
    onResetSliders: () -> Unit,
    onSliderChange: (Float, Float, Float, Float, Float, Float, Boolean) -> Unit,
    onSliderChangeFinished: () -> Unit
) {
    val methods = remember {
        listOf(
            ColorTransferMethod.LOOK,
            ColorTransferMethod.HM_MKL_HM,
            ColorTransferMethod.OKLAB,
            ColorTransferMethod.AMBIANCE
        )
    }
    val orderedSizes = remember { listOf(LutSize.STANDARD, LutSize.HIGH, LutSize.FAST) }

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
                showDeveloperTelemetry = showDeveloperTelemetry,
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
                // Row 1: `[Subtil | Auto | Fort]` + `[Reset]` via shared SzlSubTabBar
                val hasSliderChanges = state.intensity != AppConstants.INTENSITY_DEFAULT ||
                    state.skinProtection != AppConstants.SKIN_PROTECTION_DEFAULT ||
                    state.preserveLuminance != AppConstants.PRESERVE_LUMINANCE_DEFAULT ||
                    state.neutralLock != AppConstants.NEUTRAL_LOCK_DEFAULT ||
                    state.preserveVivid != AppConstants.PRESERVE_VIVID_DEFAULT ||
                    state.smoothSigma != AppConstants.SMOOTH_SIGMA_DEFAULT
                SzlSubTabBar(
                    tabs = listOf(
                        SzlSubTabItem(
                            id = AutoLutProfile.SUBTLE.ordinal,
                            label = stringResource(R.string.studio_live_profile_subtle)
                        ),
                        SzlSubTabItem(
                            id = AutoLutProfile.BALANCED.ordinal,
                            label = stringResource(R.string.studio_live_profile_balanced)
                        ),
                        SzlSubTabItem(
                            id = AutoLutProfile.CINEMA.ordinal,
                            label = stringResource(R.string.studio_live_profile_cinema)
                        )
                    ),
                    selectedTabId = AutoLutProfile.entries.indexOf(state.autoProfile),
                    onSelectTab = { idx ->
                        AutoLutProfile.entries.getOrNull(idx)?.let(onRunAutoLut)
                    },
                    onReset = onResetSliders,
                    canReset = hasSliderChanges
                )

                // Row 2: `[33³ | 65³ | sRGB | P3 | Rec.709 | ...]` single-line scrollable strip
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingSmall),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(orderedSizes, key = { "sz_${it.name}" }) { size ->
                        val displayDim = if (size == LutSize.HIGH) 65 else size.size
                        SzlTactileChip(
                            label = stringResource(R.string.studio_lut_grid_cube_short, displayDim),
                            selected = state.lutSize == size,
                            useMonoFont = true,
                            unselectedContainerColor = MaterialTheme.colorScheme.surface,
                            onClick = { onLutSizeSelected(size) }
                        )
                    }
                    item(key = "sep_lut_space") {
                        Box(
                            modifier = Modifier
                                .width(AppDimens.DividerThickness)
                                .height(AppDimens.IconNormal)
                                .background(MaterialTheme.colorScheme.outlineVariant)
                        )
                    }
                    items(RgbSpaces.CUBE_SPACES, key = { "spc_${it.key}" }) { space ->
                        val isSelected = state.exportColorSpaceKey.equals(space.key, ignoreCase = true)
                        SzlTactileChip(
                            label = space.hostName,
                            selected = isSelected,
                            unselectedContainerColor = MaterialTheme.colorScheme.surface,
                            onClick = { onColorSpaceSelected(space.key) }
                        )
                    }
                    item(key = "sep_space_algo") {
                        Box(
                            modifier = Modifier
                                .width(AppDimens.DividerThickness)
                                .height(AppDimens.IconNormal)
                                .background(MaterialTheme.colorScheme.outlineVariant)
                        )
                    }
                    items(methods, key = { "meth_${it.key}" }) { method ->
                        val shortName = when (method) {
                            ColorTransferMethod.LOOK -> stringResource(R.string.studio_live_method_look_short)
                            else -> method.key.uppercase()
                        }
                        SzlTactileChip(
                            label = shortName,
                            selected = state.activeMethod == method,
                            unselectedContainerColor = MaterialTheme.colorScheme.surface,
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
private fun ZonesContent(
    state: StudioLiveUiState,
    showDeveloperTelemetry: Boolean,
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
                val maskImageBitmap = remember(activeMaskBmp) { activeMaskBmp.asImageBitmap() }
                Image(
                    bitmap = maskImageBitmap,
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
                    showDeveloperTelemetry = showDeveloperTelemetry,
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
    showDeveloperTelemetry: Boolean,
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
            showDeveloperTelemetry = showDeveloperTelemetry,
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
            .imePadding()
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
                    items(4, key = { "explorer_skeleton_$it" }) {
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
                                        val thumbImageBitmap = remember(activeThumb) { activeThumb.asImageBitmap() }
                                        Image(
                                            bitmap = thumbImageBitmap,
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
                                            softWrap = false,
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
                                        Box(
                                            contentAlignment = Alignment.CenterStart,
                                            modifier = Modifier
                                                .weight(1f, fill = false)
                                                .defaultMinSize(
                                                    minWidth = AppDimens.MinInteractiveTarget,
                                                    minHeight = AppDimens.MinInteractiveTarget
                                                )
                                                .clip(RoundedCornerShape(AppDimens.CornerRadiusSmall))
                                                .clickable(role = Role.Button) {
                                                    runCatching {
                                                        context.startActivity(
                                                            Intent(Intent.ACTION_VIEW, Uri.parse(remote.photographerAttributionUri))
                                                        )
                                                    }
                                                }
                                        ) {
                                            Text(
                                                text = remote.photographerName.ifBlank { remote.photographerUsername },
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                textDecoration = TextDecoration.Underline,
                                                color = MaterialTheme.colorScheme.primary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Text(
                                            text = stringResource(R.string.explorer_photo_on_mid),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1
                                        )
                                        Box(
                                            contentAlignment = Alignment.CenterStart,
                                            modifier = Modifier
                                                .defaultMinSize(
                                                    minWidth = AppDimens.MinInteractiveTarget,
                                                    minHeight = AppDimens.MinInteractiveTarget
                                                )
                                                .clip(RoundedCornerShape(AppDimens.CornerRadiusSmall))
                                                .clickable(role = Role.Button) {
                                                    runCatching {
                                                        context.startActivity(
                                                            Intent(Intent.ACTION_VIEW, Uri.parse(remote.unsplashReferralUri))
                                                        )
                                                    }
                                                }
                                        ) {
                                            Text(
                                                text = stringResource(R.string.explorer_unsplash_brand),
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                textDecoration = TextDecoration.Underline,
                                                color = MaterialTheme.colorScheme.primary,
                                                maxLines = 1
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
}

@Composable
private fun StudioLiveBottomTabBar(
    activeTab: StudioLiveTab,
    onTabSelected: (StudioLiveTab) -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val tabs = remember {
        listOf(
            StudioLiveTab.LOOKS to R.string.studio_live_tab_looks,
            StudioLiveTab.SETTINGS to R.string.studio_live_tab_settings,
            StudioLiveTab.ZONES to R.string.studio_live_tab_zones,
            StudioLiveTab.EXPLORER to R.string.studio_live_tab_explorer
        )
    }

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
            tabs.forEach { (tab, labelRes) ->
                val label = stringResource(labelRes)
                val isSelected = tab == activeTab
                val tabBgColor by animateColorAsState(
                    targetValue = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                    animationSpec = tween(durationMillis = AppConstants.ANIM_DURATION_FAST_MS),
                    label = "studioTabBg"
                )
                val tabTextColor by animateColorAsState(
                    targetValue = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                    animationSpec = tween(durationMillis = AppConstants.ANIM_DURATION_FAST_MS),
                    label = "studioTabText"
                )
                Surface(
                    shape = RoundedCornerShape(AppDimens.CornerRadiusPill),
                    color = tabBgColor,
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = AppDimens.MinInteractiveTarget)
                        .clip(RoundedCornerShape(AppDimens.CornerRadiusPill))
                        .clickable(role = Role.Tab) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onTabSelected(tab)
                        }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            color = tabTextColor,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}
