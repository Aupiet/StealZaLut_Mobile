package com.stealzalut.mobile.ui.screens

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import com.stealzalut.mobile.R
import com.stealzalut.mobile.core.AppConstants
import com.stealzalut.mobile.core.AppDimens
import com.stealzalut.mobile.core.UiText
import com.stealzalut.mobile.data.cache.RecentSourcePhoto
import com.stealzalut.mobile.data.model.BasicAdjustmentsModel
import com.stealzalut.mobile.data.model.CalibrationModel
import com.stealzalut.mobile.data.model.ColorGradingModel
import com.stealzalut.mobile.data.model.ColorMixerModel
import com.stealzalut.mobile.data.model.CropRegion
import com.stealzalut.mobile.data.model.DetailModel
import com.stealzalut.mobile.data.model.EditPreset
import com.stealzalut.mobile.data.model.EditorProject
import com.stealzalut.mobile.data.model.EffectsModel
import com.stealzalut.mobile.data.model.LensBlurModel
import com.stealzalut.mobile.data.model.LensCorrectionsModel
import com.stealzalut.mobile.data.model.ToneCurveModel
import com.stealzalut.mobile.data.model.TransformModel
import com.stealzalut.mobile.ui.components.SzlHeaderPillButton
import com.stealzalut.mobile.ui.components.SzlSubTabBar
import com.stealzalut.mobile.ui.components.SzlSubTabItem
import com.stealzalut.mobile.ui.screens.editor.BasicPanelSection
import com.stealzalut.mobile.ui.screens.editor.CropAspectRatio
import com.stealzalut.mobile.ui.screens.editor.CropPhysics
import com.stealzalut.mobile.ui.screens.editor.EditorBasicPanel
import com.stealzalut.mobile.ui.screens.editor.EditorCalibrationPanel
import com.stealzalut.mobile.ui.screens.editor.EditorColorGradingPanel
import com.stealzalut.mobile.ui.screens.editor.EditorColorMixerPanel
import com.stealzalut.mobile.ui.screens.editor.EditorCropOverlay
import com.stealzalut.mobile.ui.screens.editor.EditorCropPanel
import com.stealzalut.mobile.ui.screens.editor.EditorDetailPanel
import com.stealzalut.mobile.ui.screens.editor.EditorEffectsPanel
import com.stealzalut.mobile.ui.screens.editor.EditorEmptyState
import com.stealzalut.mobile.ui.screens.editor.EditorExportBottomSheet
import com.stealzalut.mobile.ui.screens.editor.EditorLensBlurPanel
import com.stealzalut.mobile.ui.screens.editor.EditorLensCorrectionsPanel
import com.stealzalut.mobile.ui.screens.editor.EditorPhotoPickerBottomSheet
import com.stealzalut.mobile.ui.screens.editor.EditorPresetsTab
import com.stealzalut.mobile.ui.screens.editor.EditorSavePresetBottomSheet
import com.stealzalut.mobile.ui.screens.editor.EditorToneCurvePanel
import com.stealzalut.mobile.ui.screens.editor.EditorToolbar
import com.stealzalut.mobile.ui.screens.editor.EditorTransformPanel
import com.stealzalut.mobile.ui.screens.editor.EditorViewport
import com.stealzalut.mobile.ui.screens.editor.ExportFormat
import com.stealzalut.mobile.ui.theme.icons
import com.stealzalut.mobile.ui.theme.szlColors
import com.stealzalut.mobile.ui.viewmodel.StealZaLutUiState
import com.stealzalut.mobile.ui.viewmodel.StealZaLutViewModel
import com.stealzalut.mobile.ui.viewmodel.delegate.EditorMuteFilter
import com.stealzalut.mobile.ui.viewmodel.delegate.EditorToolPole

/**
 * V10 Darkroom Standalone Photo Editor (Figma Screens 27, 28, 29, 30).
 */
@Composable
fun StandaloneEditorScreen(
    viewModel: StealZaLutViewModel,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val recentPhotos by viewModel.recentPhotos.collectAsStateWithLifecycle()
    val delegate = viewModel.lightroomDelegate
    val context = LocalContext.current

    LaunchedEffect(uiState.editorSourcePath, uiState.currentDestination, uiState.editorProjects.size) {
        viewModel.refreshRecentPhotos()
    }

    val imagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        uri?.let { viewModel.setEditorSourceImage(it) }
    }

    val rawPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        uri?.let { viewModel.setEditorSourceImage(it) }
    }

    val lutPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        uri?.let { viewModel.setEditorCustomLut(it, "Custom_LUT.cube") } // GUARD_ALLOW
    }

    val presetExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json") // GUARD_ALLOW
    ) { uri: Uri? ->
        if (uri != null) viewModel.savePendingExportToUri(uri) else viewModel.cancelPendingExport()
    }

    val presetImportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        uri?.let { viewModel.importEditingPresetFromUri(it) }
    }

    if (uiState.isExportDialogOpen) {
        val srcBmp = uiState.editorSourceBitmap
        EditorExportBottomSheet(
            isExporting = uiState.isEditorExportingImage,
            isExportingCube = uiState.isEditorExportingCube,
            exportProgress = uiState.exportProgress,
            imageWidth = srcBmp?.width ?: 3840,
            imageHeight = srcBmp?.height ?: 2160,
            defaultMaxDim = uiState.settings.maxExportDim,
            defaultFormat = if (uiState.settings.exportFormat.equals("PNG", true)) ExportFormat.PNG else ExportFormat.JPEG,
            defaultQuality = uiState.settings.exportQuality,
            onDismiss = { viewModel.dismissExportDialog() },
            onConfirmExport = { format, quality, maxDim ->
                viewModel.exportEditorImage(format = format.name, quality = quality, maxDim = maxDim)
                viewModel.dismissExportDialog()
            },
            onExportCube = { viewModel.exportAndShareEditorCube(context) }
        )
    }

    if (uiState.isSaveEditingPresetDialogVisible) {
        EditorSavePresetBottomSheet(
            onDismiss = { viewModel.dismissSaveEditingPresetDialog() },
            onConfirm = { name -> viewModel.saveCurrentEditingPreset(name) }
        )
    }

    StandaloneEditorContent(
        uiState = uiState,
        recentPhotos = recentPhotos,
        onSelectImage = { imagePickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, // GUARD_ALLOW
        onSelectRawDng = { rawPickerLauncher.launch("*/*") }, // GUARD_ALLOW
        onOpenRecentPhoto = { viewModel.openRecentPhotoInEditor(it) },
        onOpenProject = { viewModel.openProject(it) },
        onRenameProject = { id, newName -> viewModel.renameProject(id, newName) },
        onDuplicateProject = { viewModel.duplicateProject(it) },
        onDeleteProject = { viewModel.deleteProject(it) },
        onUndo = { viewModel.undoEditor() },
        onRedo = { viewModel.redoEditor() },
        onAutoEdit = { viewModel.applyEditorAutoEdit() },
        onOpenExport = { viewModel.openExportDialog() },
        onReEditLutInStudio = { viewModel.reEditActiveLutInStudio() },
        onToggleHistogram = { delegate.toggleHistogramExpanded() },
        onCopySettings = { viewModel.copyEditorSettings() },
        onPasteSettings = { viewModel.pasteEditorSettings() },
        onSelectTool = { delegate.setEditorActiveTool(it) },
        onSelectCropSubTab = { delegate.setCropSubTab(it) },
        onToggleToolMuted = { delegate.toggleToolMuted(it) },
        onResetPole = {
            delegate.resetPole(it)
            viewModel.showFeedbackMessage(UiText.from(R.string.msg_section_reset))
        },
        onUpdateCropRegion = { viewModel.updateCropRegion(it) },
        onCropFinished = { viewModel.onCropFinished() },
        onUpdateBasic = { delegate.updateBasic(it) },
        onUpdateToneCurve = { delegate.updateToneCurve(it) },
        onUpdateColorMixer = { delegate.updateColorMixer(it) },
        onUpdateColorGrading = { delegate.updateColorGrading(it) },
        onUpdateDetail = { delegate.updateDetail(it) },
        onUpdateLensBlur = { delegate.updateLensBlur(it) },
        onUpdateEffects = { delegate.updateEffects(it) },
        onUpdateCalibration = { delegate.updateCalibration(it) },
        onUpdateTransform = { delegate.updateTransform(it) },
        onUpdateLensCorrections = { delegate.updateLensCorrections(it) },
        onImportLut = { lutPickerLauncher.launch("*/*") }, // GUARD_ALLOW
        onClearLut = { viewModel.clearEditorCustomLut() },
        onApplyPreset = { viewModel.applyEditingPreset(it) },
        onDeletePreset = { viewModel.deleteEditingPreset(it) },
        onDuplicatePreset = { viewModel.duplicateEditingPreset(it) },
        onImportPreset = { presetImportLauncher.launch("*/*") }, // GUARD_ALLOW
        onExportPreset = { preset ->
            viewModel.exportEditingPreset(preset) { suggestedName ->
                presetExportLauncher.launch(suggestedName)
            }
        },
        onOpenSavePreset = { viewModel.openSaveEditingPresetDialog() },
        modifier = modifier
    )
}

@Composable
fun StandaloneEditorContent(
    uiState: StealZaLutUiState,
    recentPhotos: List<RecentSourcePhoto>,
    onSelectImage: () -> Unit,
    onSelectRawDng: () -> Unit,
    onOpenRecentPhoto: (RecentSourcePhoto) -> Unit,
    onOpenProject: (EditorProject) -> Unit,
    onRenameProject: (String, String) -> Unit,
    onDuplicateProject: (String) -> Unit,
    onDeleteProject: (String) -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onAutoEdit: () -> Unit,
    onOpenExport: () -> Unit,
    onReEditLutInStudio: () -> Unit,
    onToggleHistogram: () -> Unit,
    onCopySettings: () -> Unit,
    onPasteSettings: () -> Unit,
    onSelectTool: (Int) -> Unit,
    onSelectCropSubTab: (Int) -> Unit,
    onToggleToolMuted: (Int) -> Unit,
    onResetPole: (Int) -> Unit,
    onUpdateCropRegion: (CropRegion) -> Unit,
    onCropFinished: () -> Unit,
    onUpdateBasic: ((BasicAdjustmentsModel) -> BasicAdjustmentsModel) -> Unit,
    onUpdateToneCurve: ((ToneCurveModel) -> ToneCurveModel) -> Unit,
    onUpdateColorMixer: ((ColorMixerModel) -> ColorMixerModel) -> Unit,
    onUpdateColorGrading: ((ColorGradingModel) -> ColorGradingModel) -> Unit,
    onUpdateDetail: ((DetailModel) -> DetailModel) -> Unit,
    onUpdateLensBlur: ((LensBlurModel) -> LensBlurModel) -> Unit,
    onUpdateEffects: ((EffectsModel) -> EffectsModel) -> Unit,
    onUpdateCalibration: ((CalibrationModel) -> CalibrationModel) -> Unit,
    onUpdateTransform: ((TransformModel) -> TransformModel) -> Unit,
    onUpdateLensCorrections: ((LensCorrectionsModel) -> LensCorrectionsModel) -> Unit,
    onImportLut: () -> Unit,
    onClearLut: () -> Unit,
    onApplyPreset: (EditPreset) -> Unit,
    onDeletePreset: (String) -> Unit,
    onDuplicatePreset: ((String) -> Unit)? = null,
    onImportPreset: (() -> Unit)? = null,
    onExportPreset: ((EditPreset) -> Unit)? = null,
    onOpenSavePreset: (() -> Unit)? = null,
    previewRecentBitmaps: Map<String, Bitmap> = emptyMap(),
    previewProjectBitmaps: Map<String, Bitmap> = emptyMap(),
    initialDrawerExpanded: Boolean = true,
    initialSubTabs: Map<Int, Int> = emptyMap(),
    modifier: Modifier = Modifier
) {
    val lrParams = uiState.editorLightroomParams
    val activeModifications = remember(lrParams, uiState.editorCropRegion, uiState.editorCustomLutPath, uiState.selectedEditingPreset) {
        EditorMuteFilter.computeModifiedPoles(
            lr = lrParams,
            crop = uiState.editorCropRegion,
            customLutPath = uiState.editorCustomLutPath,
            selectedPreset = uiState.selectedEditingPreset
        )
    }

    var isDrawerExpanded by remember { mutableStateOf(initialDrawerExpanded) }
    var isPhotoSheetVisible by remember { mutableStateOf(false) }
    var cropAspectRatio by remember { mutableStateOf(CropAspectRatio.ORIGINAL) }
    var initialCropRegion by remember { mutableStateOf<CropRegion?>(null) }
    val subTabByPole = remember { mutableStateMapOf<Int, Int>().apply { putAll(initialSubTabs) } }

    val activeTool = uiState.editorActiveTool.coerceIn(EditorToolPole.LIGHT, EditorToolPole.PRESETS)
    val activeSubTab = if (activeTool == EditorToolPole.CROP) {
        uiState.editorCropSubTab
    } else {
        subTabByPole[activeTool] ?: 0
    }
    val isCropOverlayVisible = activeTool == EditorToolPole.CROP && activeSubTab == 0

    BackHandler(enabled = uiState.editorSourceBitmap != null && isCropOverlayVisible) {
        initialCropRegion?.let { onUpdateCropRegion(it) }
        initialCropRegion = null
        onSelectTool(EditorToolPole.LIGHT)
    }

    BackHandler(enabled = uiState.editorSourceBitmap != null && uiState.isHistogramExpanded && !isCropOverlayVisible) {
        onToggleHistogram()
    }

    LaunchedEffect(isCropOverlayVisible) {
        if (isCropOverlayVisible) {
            initialCropRegion = uiState.editorCropRegion
        }
    }

    if (isPhotoSheetVisible) {
        EditorPhotoPickerBottomSheet(
            recentPhotos = recentPhotos,
            currentSourcePath = uiState.editorSourcePath,
            onSelectRecentPhoto = onOpenRecentPhoto,
            onPickGallery = onSelectImage,
            onPickRawDng = onSelectRawDng,
            onDismiss = { isPhotoSheetVisible = false },
            previewRecentBitmaps = previewRecentBitmaps
        )
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.szlColors.photoDarkroom)
    ) {
        if (uiState.editorSourceBitmap == null) {
            if (uiState.isEditorProcessing) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                }
            } else {
                EditorEmptyState(
                    onSelectImage = onSelectImage,
                    onSelectRawDng = onSelectRawDng,
                    recentPhotos = recentPhotos,
                    onOpenRecentPhoto = onOpenRecentPhoto,
                    projects = uiState.editorProjects,
                    onOpenProject = onOpenProject,
                    onRenameProject = onRenameProject,
                    onDuplicateProject = onDuplicateProject,
                    onDeleteProject = onDeleteProject,
                    previewRecentBitmaps = previewRecentBitmaps,
                    previewProjectBitmaps = previewProjectBitmaps,
                    modifier = Modifier.fillMaxSize()
                )
            }
        } else {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                // --- 1. V10 Darkroom Top Bar (Normal or Crop Cancel / Recadrer / Valider) ---
                EditorDarkroomTopBar(
                    isCropMode = isCropOverlayVisible,
                    sourceBitmap = uiState.editorSourceBitmap,
                    canUndo = uiState.canUndo,
                    canRedo = uiState.canRedo,
                    isComputingAuto = uiState.isComputingEdit,
                    isAutoActive = uiState.isAutoEditActive,
                    onPhotoClick = { isPhotoSheetVisible = true },
                    onUndo = onUndo,
                    onRedo = onRedo,
                    onAutoEdit = onAutoEdit,
                    onExport = onOpenExport,
                    onCancelCrop = {
                        initialCropRegion?.let { onUpdateCropRegion(it) }
                        initialCropRegion = null
                        onSelectTool(EditorToolPole.LIGHT)
                    },
                    onApplyCrop = {
                        initialCropRegion = null
                        onCropFinished()
                        onSelectTool(EditorToolPole.LIGHT)
                    }
                )

                // --- 2. Edge-to-Edge Maximized Photo Viewport ---
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                ) {
                    val memoizedGpuDeltas = remember(
                        uiState.editorLightroomParams,
                        uiState.editorCropRegion,
                        uiState.editorCustomLutPath,
                        uiState.mutedToolIds,
                        uiState.editorCommittedSnapshot,
                        uiState.step3Exposure,
                        uiState.step3Contrast,
                        uiState.step3Highlights,
                        uiState.step3Shadows,
                        uiState.step3Temperature,
                        uiState.step3Tint,
                        uiState.step3Vibrance,
                        uiState.step3Saturation,
                        uiState.step3Clarity,
                        uiState.step3Sharpen,
                        uiState.step3Grain
                    ) {
                        uiState.editorGpuDeltas
                    }
                    EditorViewport(
                        sourceBitmap = uiState.editorSourceBitmap,
                        previewBitmap = uiState.editorPreviewBitmap,
                        isProcessing = uiState.isEditorProcessing,
                        lutName = uiState.editorCustomLutName,
                        lutIntensity = uiState.step2Intensity,
                        isLutMuted = EditorToolPole.PRESETS in uiState.mutedToolIds,
                        onReEditLutInStudio = onReEditLutInStudio,
                        isHistogramExpanded = uiState.isHistogramExpanded,
                        onToggleHistogram = onToggleHistogram,
                        isComputingAutoEdit = uiState.isComputingEdit,
                        hasCopiedSettings = uiState.hasCopiedSettings,
                        onCopySettings = onCopySettings,
                        onPasteSettings = onPasteSettings,
                        gpuDeltas = memoizedGpuDeltas,
                        cropAngle = if (isCropOverlayVisible) uiState.editorCropRegion.angle else 0f,
                        cropFlipHorizontal = uiState.editorCropRegion.flipHorizontal,
                        isGesturesEnabled = !isCropOverlayVisible,
                        showLutPill = !isCropOverlayVisible,
                        modifier = Modifier.fillMaxSize()
                    )

                    if (isCropOverlayVisible) {
                        EditorCropOverlay(
                            cropRegion = uiState.editorCropRegion,
                            onCropRegionChange = onUpdateCropRegion,
                            imageWidth = uiState.editorSourceBitmap.width,
                            imageHeight = uiState.editorSourceBitmap.height,
                            selectedRatio = cropAspectRatio,
                            onCropFinished = onCropFinished,
                            showFloatingActionBar = false,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }

                // --- 3. Bottom Thumb-Zone: Drawer with SzlSubTabBar + 6-Pole Rail ---
                Column(modifier = Modifier.fillMaxWidth()) {
                    AnimatedVisibility(
                        visible = isDrawerExpanded,
                        enter = fadeIn(tween(180)) + slideInVertically(tween(180)) { it },
                        exit = fadeOut(tween(140)) + slideOutVertically(tween(140)) { it }
                    ) {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = AppDimens.EditorSheetMinHeight, max = AppDimens.EditorSheetMaxHeight),
                            shape = RoundedCornerShape(
                                topStart = AppDimens.CornerRadiusEditorSheet,
                                topEnd = AppDimens.CornerRadiusEditorSheet
                            ),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.96f),
                            border = BorderStroke(
                                AppDimens.BorderThin,
                                MaterialTheme.colorScheme.outlineVariant.copy(alpha = AppConstants.OPACITY_BORDER_SUBTLE)
                            )
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = AppDimens.SpacingNormal, vertical = AppDimens.SpacingExtraSmall)
                            ) {
                                // Collapse Pill Handle (>= 48dp accessible hit height)
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .minimumInteractiveComponentSize()
                                        .clip(RoundedCornerShape(AppDimens.CornerRadiusPill))
                                        .clickable(
                                            onClickLabel = stringResource(R.string.editor_collapse_handle_desc)
                                        ) { isDrawerExpanded = false }
                                        .padding(vertical = AppDimens.SpacingExtraSmall),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(width = AppDimens.DrawerHandleWidth, height = AppDimens.DrawerHandleHeight)
                                            .clip(RoundedCornerShape(AppDimens.CornerRadiusPill))
                                            .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f))
                                    )
                                }

                                // Unified Sub-Tab Bar + Bypass Toggle + Reset
                                val subTabs = rememberSubTabsForPole(
                                    poleId = activeTool,
                                    lrParams = lrParams,
                                    cropRegion = uiState.editorCropRegion
                                )
                                val isMuted = activeTool in uiState.mutedToolIds
                                val canReset = activeTool in activeModifications || isMuted

                                val isCropMode = activeTool == EditorToolPole.CROP
                                SzlSubTabBar(
                                    tabs = subTabs,
                                    selectedTabId = activeSubTab,
                                    onSelectTab = { newSubTab ->
                                        if (isCropMode) {
                                            onSelectCropSubTab(newSubTab)
                                        } else {
                                            subTabByPole[activeTool] = newSubTab
                                        }
                                    },
                                    titleWhenSingleTab = if (subTabs.isEmpty()) stringResource(R.string.editor_presets_section_title) else null,
                                    isMuted = if (isCropMode) null else isMuted,
                                    onToggleMuted = if (isCropMode) null else ({ onToggleToolMuted(activeTool) }),
                                    onReset = if (isCropMode) null else ({ onResetPole(activeTool) }),
                                    canReset = canReset
                                )

                                Spacer(modifier = Modifier.height(AppDimens.SpacingExtraSmall))

                                val panelScrollState = rememberScrollState()
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .weight(1f, fill = false)
                                        .verticalScroll(panelScrollState)
                                        .padding(bottom = AppDimens.SpacingSmall)
                                ) {
                                    AnimatedContent(
                                        targetState = activeTool to activeSubTab,
                                        transitionSpec = {
                                            (fadeIn(tween(160)) + slideInVertically(tween(160)) { it / 8 })
                                                .togetherWith(fadeOut(tween(120)))
                                        },
                                        label = "editorPoleTransition" // GUARD_ALLOW
                                    ) { (pole, subTab) ->
                                        when (pole) {
                                            EditorToolPole.LIGHT -> {
                                                if (subTab == 0) {
                                                    EditorBasicPanel(
                                                        basic = lrParams.basic,
                                                        onUpdateBasic = onUpdateBasic,
                                                        section = BasicPanelSection.LIGHT
                                                    )
                                                } else {
                                                    EditorToneCurvePanel(
                                                        toneCurve = lrParams.toneCurve,
                                                        onUpdateToneCurve = onUpdateToneCurve
                                                    )
                                                }
                                            }
                                            EditorToolPole.COLOR -> {
                                                when (subTab) {
                                                    0 -> EditorBasicPanel(
                                                        basic = lrParams.basic,
                                                        onUpdateBasic = onUpdateBasic,
                                                        section = BasicPanelSection.COLOR
                                                    )
                                                    1 -> EditorColorMixerPanel(
                                                        colorMixer = lrParams.colorMixer,
                                                        onUpdateColorMixer = onUpdateColorMixer
                                                    )
                                                    2 -> EditorColorGradingPanel(
                                                        colorGrading = lrParams.colorGrading,
                                                        onUpdateColorGrading = onUpdateColorGrading
                                                    )
                                                    else -> EditorCalibrationPanel(
                                                        calibration = lrParams.calibration,
                                                        onUpdateCalibration = onUpdateCalibration
                                                    )
                                                }
                                            }
                                            EditorToolPole.EFFECTS -> {
                                                if (subTab == 0) {
                                                    EditorEffectsPanel(
                                                        effects = lrParams.effects,
                                                        onUpdateEffects = onUpdateEffects
                                                    )
                                                } else {
                                                    EditorBasicPanel(
                                                        basic = lrParams.basic,
                                                        onUpdateBasic = onUpdateBasic,
                                                        section = BasicPanelSection.PRESENCE
                                                    )
                                                }
                                            }
                                            EditorToolPole.DETAIL -> {
                                                if (subTab == 0) {
                                                    EditorDetailPanel(
                                                        detail = lrParams.detail,
                                                        onUpdateDetail = onUpdateDetail
                                                    )
                                                } else {
                                                    EditorLensBlurPanel(
                                                        lensBlur = lrParams.lensBlur,
                                                        onUpdateLensBlur = onUpdateLensBlur
                                                    )
                                                }
                                            }
                                            EditorToolPole.CROP -> {
                                                when (subTab) {
                                                    0 -> EditorCropPanel(
                                                        cropRegion = uiState.editorCropRegion,
                                                        onCropRegionChange = onUpdateCropRegion,
                                                        imageWidth = uiState.editorSourceBitmap.width,
                                                        imageHeight = uiState.editorSourceBitmap.height,
                                                        selectedRatio = cropAspectRatio,
                                                        onRatioChange = { cropAspectRatio = it },
                                                        onCropFinished = onCropFinished,
                                                        onRotateMinus90 = {
                                                            val rotated = CropPhysics.rotateMinus90(uiState.editorCropRegion)
                                                            onUpdateCropRegion(rotated)
                                                            onCropFinished()
                                                        },
                                                        onRotate90 = {
                                                            val rotated = CropPhysics.rotate90(uiState.editorCropRegion)
                                                            onUpdateCropRegion(rotated)
                                                            onCropFinished()
                                                        },
                                                        onFlipHorizontal = {
                                                            val flipped = CropPhysics.flipHorizontal(uiState.editorCropRegion)
                                                            onUpdateCropRegion(flipped)
                                                            onCropFinished()
                                                        }
                                                    )
                                                    1 -> EditorTransformPanel(
                                                        transform = lrParams.transform,
                                                        onUpdateTransform = onUpdateTransform
                                                    )
                                                    else -> EditorLensCorrectionsPanel(
                                                        lensCorrections = lrParams.lensCorrections,
                                                        onUpdateLensCorrections = onUpdateLensCorrections
                                                    )
                                                }
                                            }
                                            else -> {
                                                EditorPresetsTab(
                                                    savedPresets = uiState.savedEditingPresets,
                                                    activeLutName = uiState.editorCustomLutName,
                                                    onImportLut = onImportLut,
                                                    onClearLut = onClearLut,
                                                    onApplyPreset = onApplyPreset,
                                                    onDeletePreset = onDeletePreset,
                                                    onReEditLutInStudio = onReEditLutInStudio,
                                                    onSavePreset = onOpenSavePreset,
                                                    onDuplicatePreset = onDuplicatePreset,
                                                    onImportPreset = onImportPreset,
                                                    onExportPreset = onExportPreset
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    EditorToolbar(
                        activeTool = activeTool,
                        onSelectTool = { toolId ->
                            if (activeTool == toolId && isDrawerExpanded) {
                                isDrawerExpanded = false
                            } else {
                                isDrawerExpanded = true
                                onSelectTool(toolId)
                            }
                        },
                        activeModifications = activeModifications,
                        mutedToolIds = uiState.mutedToolIds,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = AppDimens.SpacingSmall, vertical = AppDimens.SpacingMicro)
                    )
                }
            }
        }
    }
}

@Composable
private fun EditorDarkroomTopBar(
    isCropMode: Boolean,
    sourceBitmap: Bitmap?,
    canUndo: Boolean,
    canRedo: Boolean,
    isComputingAuto: Boolean,
    isAutoActive: Boolean,
    onPhotoClick: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onAutoEdit: () -> Unit,
    onExport: () -> Unit,
    onCancelCrop: () -> Unit,
    onApplyCrop: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.szlColors.photoDarkroom)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(AppDimens.TopAppBarHeight)
                .padding(horizontal = AppDimens.SpacingMedium),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (isCropMode) {
                SzlHeaderPillButton(
                    label = stringResource(R.string.crop_cancel),
                    onClick = onCancelCrop
                )
                Text(
                    text = stringResource(R.string.editor_crop_header_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
                SzlHeaderPillButton(
                    label = stringResource(R.string.editor_crop_validate),
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    borderColor = null,
                    onClick = onApplyCrop
                )
            } else {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingExtraSmall)
                ) {
                    // Photo Switcher Pill (thumbnail + label)
                    Surface(
                        onClick = onPhotoClick,
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(AppDimens.BorderThin, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingSmall),
                            modifier = Modifier.padding(
                                start = AppDimens.SpacingExtraSmall,
                                end = AppDimens.SpacingNormal,
                                top = AppDimens.SpacingExtraSmall,
                                bottom = AppDimens.SpacingExtraSmall
                            )
                        ) {
                            if (sourceBitmap != null && !sourceBitmap.isRecycled) {
                                val thumbImageBitmap = remember(sourceBitmap) { sourceBitmap.asImageBitmap() }
                                Image(
                                    bitmap = thumbImageBitmap,
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(AppDimens.TopBarPhotoThumbSize)
                                        .clip(CircleShape)
                                )
                            } else {
                                Icon(
                                    imageVector = MaterialTheme.icons.actionAddPhoto,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(AppDimens.IconMicro)
                                )
                            }
                            Text(
                                text = stringResource(R.string.editor_top_photo),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }

                    IconButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onUndo()
                        },
                        enabled = canUndo,
                        modifier = Modifier.size(AppDimens.MinInteractiveTarget)
                    ) {
                        Icon(
                            imageVector = MaterialTheme.icons.actionUndo,
                            contentDescription = stringResource(R.string.common_undo),
                            tint = if (canUndo) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurface.copy(alpha = AppConstants.OPACITY_DISABLED_LABEL)
                            },
                            modifier = Modifier.size(AppDimens.IconNormal)
                        )
                    }
                    IconButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onRedo()
                        },
                        enabled = canRedo,
                        modifier = Modifier.size(AppDimens.MinInteractiveTarget)
                    ) {
                        Icon(
                            imageVector = MaterialTheme.icons.actionRedo,
                            contentDescription = stringResource(R.string.common_redo),
                            tint = if (canRedo) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurface.copy(alpha = AppConstants.OPACITY_DISABLED_LABEL)
                            },
                            modifier = Modifier.size(AppDimens.IconNormal)
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingSmall)
                ) {
                    SzlHeaderPillButton(
                        label = stringResource(R.string.editor_top_auto),
                        leadingIcon = if (isComputingAuto) null else MaterialTheme.icons.actionAutoEdit,
                        enabled = !isComputingAuto,
                        containerColor = if (isAutoActive) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = if (isAutoActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                        borderColor = if (isAutoActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                        onClick = onAutoEdit
                    )
                    SzlHeaderPillButton(
                        label = stringResource(R.string.editor_top_export),
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        borderColor = null,
                        onClick = onExport
                    )
                }
            }
        }
        HorizontalDivider(
            thickness = AppDimens.DividerThickness,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.2f)
        )
    }
}

@Composable
private fun rememberSubTabsForPole(
    poleId: Int,
    lrParams: com.stealzalut.mobile.data.model.LightroomDevelopModel,
    cropRegion: CropRegion
): List<SzlSubTabItem> = when (poleId) {
    EditorToolPole.LIGHT -> listOf(
        SzlSubTabItem(
            id = 0,
            label = stringResource(R.string.editor_subtab_base),
            hasModifications = EditorMuteFilter.hasLightModifications(lrParams.copy(toneCurve = ToneCurveModel()))
        ),
        SzlSubTabItem(
            id = 1,
            label = stringResource(R.string.editor_subtab_curve),
            hasModifications = lrParams.toneCurve != ToneCurveModel()
        )
    )
    EditorToolPole.COLOR -> listOf(
        SzlSubTabItem(
            id = 0,
            label = stringResource(R.string.editor_subtab_base),
            hasModifications = lrParams.basic.temp != 0f || lrParams.basic.tint != 0f ||
                lrParams.basic.vibrance != 0f || lrParams.basic.saturation != 0f
        ),
        SzlSubTabItem(
            id = 1,
            label = stringResource(R.string.editor_subtab_hsl),
            hasModifications = lrParams.colorMixer != ColorMixerModel()
        ),
        SzlSubTabItem(
            id = 2,
            label = stringResource(R.string.editor_subtab_3way),
            hasModifications = lrParams.colorGrading != ColorGradingModel()
        ),
        SzlSubTabItem(
            id = 3,
            label = stringResource(R.string.editor_subtab_calib),
            hasModifications = lrParams.calibration != CalibrationModel()
        )
    )
    EditorToolPole.EFFECTS -> listOf(
        SzlSubTabItem(
            id = 0,
            label = stringResource(R.string.editor_effects_subtab_vignette_grain),
            hasModifications = lrParams.effects != EffectsModel()
        ),
        SzlSubTabItem(
            id = 1,
            label = stringResource(R.string.editor_subtab_presence),
            hasModifications = lrParams.basic.texture != 0f || lrParams.basic.clarity != 0f || lrParams.basic.dehaze != 0f
        )
    )
    EditorToolPole.DETAIL -> listOf(
        SzlSubTabItem(
            id = 0,
            label = stringResource(R.string.editor_subtab_sharpness),
            hasModifications = lrParams.detail != DetailModel()
        ),
        SzlSubTabItem(
            id = 1,
            label = stringResource(R.string.editor_subtab_blur),
            hasModifications = lrParams.lensBlur != LensBlurModel()
        )
    )
    EditorToolPole.CROP -> listOf(
        SzlSubTabItem(
            id = 0,
            label = stringResource(R.string.editor_subtab_crop),
            hasModifications = cropRegion.hasCrop
        ),
        SzlSubTabItem(
            id = 1,
            label = stringResource(R.string.editor_subtab_geometry),
            hasModifications = lrParams.transform != TransformModel()
        ),
        SzlSubTabItem(
            id = 2,
            label = stringResource(R.string.editor_subtab_optics),
            hasModifications = lrParams.lensCorrections != LensCorrectionsModel()
        )
    )
    else -> emptyList()
}
