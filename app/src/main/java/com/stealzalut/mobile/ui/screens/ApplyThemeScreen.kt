package com.stealzalut.mobile.ui.screens

import android.app.Application
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.viewmodel.compose.viewModel
import com.stealzalut.mobile.R
import com.stealzalut.mobile.StealZaLutApplication
import com.stealzalut.mobile.core.UiText
import com.stealzalut.mobile.data.model.ColorimetryPreset
import com.stealzalut.mobile.ui.components.SavePresetDialog
import com.stealzalut.mobile.ui.navigation.AppDestination
import com.stealzalut.mobile.ui.screens.studio.RecentPhotosBottomSheet
import com.stealzalut.mobile.ui.screens.studio.ReferenceInfoBottomSheet
import com.stealzalut.mobile.ui.screens.studio.StudioExportBottomSheet
import com.stealzalut.mobile.ui.screens.studio.StudioLandingMenu
import com.stealzalut.mobile.ui.screens.studio.StudioLiveScreen
import com.stealzalut.mobile.ui.viewmodel.StealZaLutViewModel
import com.stealzalut.mobile.ui.viewmodel.studio.StudioBackAction
import com.stealzalut.mobile.ui.viewmodel.studio.StudioLiveTab
import com.stealzalut.mobile.ui.viewmodel.studio.StudioLiveViewModel
import com.stealzalut.mobile.ui.viewmodel.studio.StudioViewportMode
import com.stealzalut.mobile.ui.viewmodel.studio.resolveStudioBackAction
import java.io.File

/**
 * ApplyThemeScreen: Unified Studio V3 Orchestrator (`StudioLandingMenu -> StudioLiveScreen + StudioExportBottomSheet`).
 * Eliminates dual-UI duplication and guarantees a predictable back-navigation hierarchy.
 */
@Composable
fun ApplyThemeScreen(
    viewModel: StealZaLutViewModel,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current

    var showExitStudioConfirmDialog by remember { mutableStateOf(false) }
    var pendingLandingPreset by remember { mutableStateOf<ColorimetryPreset?>(null) }

    val hasImage = uiState.sourceBitmap != null

    if (hasImage) {
        val app = context.applicationContext as Application
        val liveViewModel: StudioLiveViewModel = viewModel(
            factory = StudioLiveViewModel.factory(app)
        )
        val liveState by liveViewModel.uiState.collectAsStateWithLifecycle()

        LaunchedEffect(uiState.sourceBitmap, uiState.sourcePath, uiState.customReferenceBitmap, uiState.savedPresets) {
            liveViewModel.attachSourceAndReference(
                sourceBitmap = uiState.sourceBitmap,
                sourcePath = uiState.sourcePath,
                sourceUri = uiState.sourceUri,
                referenceBitmap = uiState.customReferenceBitmap,
                presets = uiState.savedPresets
            )
        }

        LaunchedEffect(liveState.sourceBitmap, liveState.filmstripItems, pendingLandingPreset) {
            val presetToApply = pendingLandingPreset ?: return@LaunchedEffect
            if (liveState.sourceBitmap != null && liveState.filmstripItems.isNotEmpty()) {
                liveViewModel.selectSavedPreset(presetToApply)
                pendingLandingPreset = null
            }
        }

        LaunchedEffect(liveState.sourceBitmap, uiState.pendingStudioCubePath) {
            val pendingCube = uiState.pendingStudioCubePath
            if (liveState.sourceBitmap != null && uiState.isReEditingLutFromEditor) {
                if (!pendingCube.isNullOrBlank()) {
                    liveViewModel.loadExternalCubeForReEdit(
                        cubePath = pendingCube,
                        label = uiState.pendingStudioCubeName ?: context.getString(R.string.studio_live_title),
                        initialIntensity = uiState.step2Intensity
                    )
                }
                viewModel.consumePendingStudioCube()
            }
        }

        val handleBackNavigation = {
            when (
                resolveStudioBackAction(
                    isRecentPhotosSheetVisible = liveState.isRecentPhotosSheetVisible,
                    hasInspectedReferenceInfo = liveState.inspectedReferenceInfo != null,
                    hasEditingMatrixConfig = liveState.editingMatrixConfigTileId != null,
                    hasEditingMatrixSliders = liveState.editingMatrixSlidersTileId != null,
                    isExportSheetVisible = liveState.isExportSheetVisible,
                    isExplorerSearchFocused = liveState.isSearchFocused,
                    activeTab = liveState.activeTab,
                    viewportMode = liveState.viewportMode
                )
            ) {
                StudioBackAction.CLOSE_RECENT_PHOTOS_SHEET -> liveViewModel.closeRecentPhotosSheet()
                StudioBackAction.CLOSE_REFERENCE_INFO_SHEET -> liveViewModel.closeReferenceInfo()
                StudioBackAction.CLOSE_MATRIX_TILE_CONFIG -> liveViewModel.closeMatrixTileConfig()
                StudioBackAction.CLOSE_MATRIX_TILE_SLIDERS -> liveViewModel.closeMatrixTileSliders()
                StudioBackAction.CLOSE_EXPORT_SHEET -> liveViewModel.closeExportSheet()
                StudioBackAction.CLOSE_EXPLORER_SEARCH -> liveViewModel.setExplorerSearchFocused(false)
                StudioBackAction.SWITCH_TO_LOOKS_TAB -> liveViewModel.setActiveTab(StudioLiveTab.LOOKS)
                StudioBackAction.SWITCH_TO_ORIG_SPLIT -> liveViewModel.setViewportMode(StudioViewportMode.ORIG_SPLIT)
                StudioBackAction.PROMPT_EXIT_STUDIO -> showExitStudioConfirmDialog = true
            }
        }

        BackHandler(enabled = true) {
            handleBackNavigation()
        }

        if (showExitStudioConfirmDialog) {
            AlertDialog(
                onDismissRequest = { showExitStudioConfirmDialog = false },
                title = {
                    Text(
                        text = stringResource(R.string.studio_exit_dialog_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                },
                text = {
                    Text(
                        text = stringResource(R.string.studio_exit_dialog_msg),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            showExitStudioConfirmDialog = false
                            liveViewModel.resetSession()
                            if (uiState.isReEditingLutFromEditor) {
                                viewModel.cancelReEditLutInStudio()
                            } else {
                                viewModel.resetWizard()
                            }
                        }
                    ) {
                        Text(stringResource(R.string.studio_exit_dialog_confirm))
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showExitStudioConfirmDialog = false }) {
                        Text(stringResource(R.string.common_cancel))
                    }
                }
            )
        }

        if (uiState.isSavingThemeDialogVisible) {
            SavePresetDialog(
                method = liveState.activeMethod,
                intensity = liveState.intensity,
                lutSize = liveState.lutSize,
                paletteHexes = liveState.activePaletteHexes,
                onDismiss = { viewModel.dismissSaveThemeDialog() },
                onSave = { name, notes ->
                    viewModel.dismissSaveThemeDialog()
                    liveViewModel.saveActiveLookAsPreset(
                        name = name,
                        notes = notes,
                        colorSpaceKey = liveState.exportColorSpaceKey
                    ) {
                        viewModel.loadSavedPresets()
                    }
                }
            )
        }

        StudioLiveScreen(
            state = liveState,
            onBack = handleBackNavigation,
            onProceedToExport = { liveViewModel.openExportSheet(uiState.settings) },
            onViewportModeChange = liveViewModel::setViewportMode,
            onTabSelected = liveViewModel::setActiveTab,
            onRunAutoLut = liveViewModel::runAutoLut,
            onSwapSlotsAB = liveViewModel::swapSlotsAB,
            onKeepSlotA = liveViewModel::keepSlotA,
            onKeepSlotB = liveViewModel::keepSlotB,
            onFilmstripTap = liveViewModel::onFilmstripTap,
            onFilmstripLongPress = liveViewModel::onFilmstripLongPress,
            onRemoveFilmstripItem = { item -> liveViewModel.removeFilmstripItem(item.id) },
            onPickLocalReference = liveViewModel::addLocalReferenceFromUri,
            onOpenPhotoSwitcher = liveViewModel::openRecentPhotosSheet,
            onPickExternalImageForPreset = { uri ->
                liveViewModel.extractExternalImageForPreset(uri) {
                    viewModel.openSaveThemeDialog()
                }
            },
            onPresetSelected = liveViewModel::selectSavedPreset,
            onMethodSelected = liveViewModel::setMethod,
            onLutSizeSelected = liveViewModel::setLutSize,
            onColorSpaceSelected = liveViewModel::setExportColorSpaceKey,
            onResetSliders = {
                liveViewModel.resetSliders()
                viewModel.showFeedbackMessage(UiText.from(R.string.msg_sliders_reset))
            },
            onSliderChange = { intensity, skin, luma, neutral, vivid, smooth, isDragging ->
                liveViewModel.updateSlider(
                    intensity = intensity,
                    skinProtection = skin,
                    preserveLuminance = luma,
                    neutralLock = neutral,
                    preserveVivid = vivid,
                    smoothSigma = smooth,
                    isDragging = isDragging
                )
            },
            onSliderChangeFinished = liveViewModel::onSliderDragFinished,
            onExplorerHarmonyFilterChange = liveViewModel::setExplorerHarmonyFilter,
            onHarmonyModeChange = liveViewModel::setHarmonyMode,
            onSwatchSelected = liveViewModel::selectSwatch,
            onSearchQueryChange = liveViewModel::updateSearchQuery,
            onSearchFocusChange = liveViewModel::setExplorerSearchFocused,
            onClearSearchQuery = liveViewModel::clearSearchQuery,
            onSubmitSearch = { liveViewModel.searchReferences(immediate = true) },
            onToggleMoodChip = liveViewModel::toggleMoodChip,
            onToggleOrientation = liveViewModel::toggleOrientation,
            onExplorerMixFilterChange = liveViewModel::setExplorerMixFilter,
            onExplorerSourceModeChange = liveViewModel::setExplorerSourceMode,
            onCatalogItemClick = liveViewModel::extractLutFromCatalogItem,
            onUnifiedItemLongPress = liveViewModel::openReferenceInfoFromExplorer,
            onResetCatalogFilters = liveViewModel::resetExplorerFilters,
            onRemotePhotoClick = liveViewModel::extractLutFromRemotePhoto,
            onLocalLookClick = liveViewModel::applyLocalLook,
            onMatrixModeChange = liveViewModel::setMatrixMode,
            onSelectMatrixTile = liveViewModel::selectMatrixTile,
            onCompareMatrixInAb = liveViewModel::compareSelectedMatrixInAB,
            onKeepMatrixWinner = liveViewModel::keepSelectedMatrixTile,
            onOpenMatrixTileConfig = liveViewModel::openMatrixTileConfig,
            onDismissMatrixTileConfig = liveViewModel::closeMatrixTileConfig,
            onUpdateMatrixTileConfig = liveViewModel::updateMatrixTileConfig,
            onOpenMatrixTileSliders = liveViewModel::openMatrixTileSliders,
            onDismissMatrixTileSliders = liveViewModel::closeMatrixTileSliders,
            onUpdateMatrixTileSliders = liveViewModel::updateMatrixTileSliders,
            onPromoteMatrixTileToStudio = liveViewModel::promoteMatrixTileToStudio,
            onAnalyzeZones = liveViewModel::analyzeZonesForActiveLook,
            onZoneCorrespondenceChanged = liveViewModel::onZoneCorrespondenceChanged,
            onResetZoneCorrespondences = liveViewModel::resetZoneCorrespondences,
            onZoneSelected = liveViewModel::selectZoneForMask,
            onToggleZoneMaskMode = liveViewModel::toggleZoneMaskMode,
            onSelectedZoneWeightChange = liveViewModel::setSelectedZoneWeight,
            showDeveloperTelemetry = uiState.settings.developerMode,
            modifier = modifier
        )

        if (liveState.isRecentPhotosSheetVisible) {
            RecentPhotosBottomSheet(
                recentPhotos = liveState.recentSourcePhotos,
                recentThumbnails = liveState.recentSourceThumbnails,
                currentSourceId = liveState.activeSourceId,
                keepActiveLut = liveState.keepActiveLutOnPhotoSwitch,
                onToggleKeepActiveLut = liveViewModel::toggleKeepActiveLutOnPhotoSwitch,
                onSelectRecentPhoto = liveViewModel::selectRecentPhoto,
                onRemoveRecentPhoto = liveViewModel::removeRecentPhoto,
                onClearRecentPhotos = {
                    liveViewModel.clearRecentPhotos()
                    viewModel.clearRecentPhotos()
                },
                onPickNewGalleryPhoto = liveViewModel::switchToNewPhotoUri,
                onPickNewRawPhoto = liveViewModel::switchToNewPhotoUri,
                onDismiss = liveViewModel::closeRecentPhotosSheet
            )
        }

        liveState.inspectedReferenceInfo?.let { target ->
            ReferenceInfoBottomSheet(
                target = target,
                onDismiss = liveViewModel::closeReferenceInfo,
                onSaveAsPreset = { info ->
                    liveViewModel.saveReferenceInfoAsPreset(info) {
                        viewModel.openSaveThemeDialog()
                    }
                },
                onPinToSlotA = liveViewModel::pinReferenceToSlotA,
                onEditSliders = liveViewModel::editSlidersForReference,
                onRemoveFromFilmstrip = liveViewModel::removeFilmstripItem,
                onApplyLook = { info -> liveViewModel.applyReferenceInfoLook(info) }
            )
        }

        if (liveState.isExportSheetVisible) {
            StudioExportBottomSheet(
                state = liveState,
                onDismiss = liveViewModel::closeExportSheet,
                onResolutionSelected = liveViewModel::setExportResolution,
                onFormatSelected = liveViewModel::setExportFormat,
                onLutSizeSelected = liveViewModel::setLutSize,
                onColorSpaceSelected = liveViewModel::setExportColorSpaceKey,
                onExportPhotoHd = {
                    liveViewModel.saveGradedImageFromActiveLut(uiState.settings) {
                        viewModel.loadSavedImages()
                    }
                },
                onOpenInEditor = {
                    val srcUri = uiState.sourceUri ?: return@StudioExportBottomSheet
                    val activeLabel = liveState.activeFilmstripItem?.label
                        ?: context.getString(R.string.studio_live_title)
                    liveViewModel.exportCubeFromActiveLut(liveState.exportColorSpaceKey) { cubePath ->
                        liveViewModel.closeExportSheet()
                        if (uiState.isReEditingLutFromEditor) {
                            liveViewModel.resetSession()
                            viewModel.returnFromStudioToEditorWithLut(
                                cubePath = cubePath,
                                lutName = activeLabel,
                                intensity = liveState.intensity
                            )
                        } else {
                            viewModel.setEditorSourceImage(srcUri)
                            viewModel.setEditorCustomLut(Uri.fromFile(File(cubePath)), activeLabel)
                            liveViewModel.resetSession()
                            viewModel.resetWizard()
                            viewModel.navigateTo(AppDestination.EDITOR)
                        }
                    }
                },
                onShareCube = {
                    liveViewModel.exportCubeFromActiveLut(liveState.exportColorSpaceKey) { cubePath ->
                        viewModel.shareCube(context, cubePath)
                    }
                },
                onSavePreset = { viewModel.openSaveThemeDialog() },
                onChangePhoto = {
                    liveViewModel.closeExportSheet()
                    liveViewModel.resetSession()
                    viewModel.resetWizard()
                }
            )
        }
    } else {
        val recentStore = remember(context) {
            (context.applicationContext as StealZaLutApplication).container.recentSourcePhotosStore
        }
        var recentRefreshTick by remember { androidx.compose.runtime.mutableIntStateOf(0) }
        val recentList = remember(uiState.savedPresets, recentRefreshTick) { recentStore.listRecent() }
        val recentThumbs = remember(recentList) {
            buildMap {
                recentList.forEach { photo ->
                    recentStore.loadThumbnail(photo)?.let { put(photo.id, it) }
                }
            }
        }
        val fallbackPickerLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.PickVisualMedia()
        ) { uri ->
            if (uri != null) {
                viewModel.setSourceImage(uri)
            } else {
                pendingLandingPreset = null
            }
        }
        StudioLandingMenu(
            onImageSelected = { uri -> viewModel.setSourceImage(uri) },
            savedPresets = uiState.savedPresets,
            recentPhotos = recentList,
            recentThumbnails = recentThumbs,
            onRecentPhotoSelected = { photo ->
                recentStore.touchExisting(photo.id)
                val uri = photo.cachedSourcePath
                    ?.let(::File)
                    ?.takeIf { it.isFile }
                    ?.let(Uri::fromFile)
                    ?: photo.sourceUriString.takeIf(String::isNotBlank)?.let(Uri::parse)
                if (uri != null) viewModel.setSourceImage(uri)
            },
            onRemoveRecentPhoto = { id ->
                recentStore.removeById(id)
                recentRefreshTick++
            },
            onClearRecentPhotos = {
                viewModel.clearRecentPhotos()
                recentRefreshTick++
            },
            onPresetSelected = { preset ->
                val latestPhoto = recentList.firstOrNull()
                if (latestPhoto != null) {
                    recentStore.touchExisting(latestPhoto.id)
                }
                val latestUri = latestPhoto?.cachedSourcePath
                    ?.let(::File)
                    ?.takeIf { it.isFile }
                    ?.let(Uri::fromFile)
                    ?: latestPhoto?.sourceUriString?.takeIf(String::isNotBlank)?.let(Uri::parse)
                pendingLandingPreset = preset
                if (latestUri != null) {
                    viewModel.setSourceImage(latestUri)
                } else {
                    fallbackPickerLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                }
            },
            onOpenGuide = { viewModel.navigateTo(AppDestination.GUIDE) },
            onOpenProfile = { viewModel.navigateTo(AppDestination.PROFILE) },
            modifier = modifier
        )
    }
}
