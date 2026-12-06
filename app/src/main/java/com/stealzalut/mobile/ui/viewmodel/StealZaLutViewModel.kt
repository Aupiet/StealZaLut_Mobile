package com.stealzalut.mobile.ui.viewmodel

import android.app.Application
import android.content.Context
import java.io.File
import android.content.Intent
import android.graphics.Bitmap
import org.json.JSONObject
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.media.ExifInterface
import android.os.Build
import android.net.Uri
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import com.stealzalut.mobile.data.model.LightroomDeserializer
import com.stealzalut.mobile.data.model.LightroomSerializer

import androidx.lifecycle.viewModelScope
import java.util.Locale
import com.stealzalut.mobile.R
import com.stealzalut.mobile.StealZaLutApplication
import com.stealzalut.mobile.core.AppConstants
import com.stealzalut.mobile.core.UiText
import com.stealzalut.mobile.core.diagnostics.AppLog
import com.stealzalut.mobile.core.diagnostics.LogLevel
import com.stealzalut.engine.lut.CubeParser
import com.stealzalut.mobile.data.bridge.PythonBridgeRepository
import com.stealzalut.mobile.data.cache.RecentSourcePhoto
import com.stealzalut.mobile.data.cache.RecentSourcePhotosStore
import com.stealzalut.mobile.data.engine.EngineManager
import com.stealzalut.mobile.data.model.AnalysisPackExport
import com.stealzalut.mobile.data.model.AppSettings
import com.stealzalut.mobile.data.model.ColorTransferMethod
import com.stealzalut.mobile.data.model.ColorimetryPreset
import com.stealzalut.mobile.data.model.CropRegion
import com.stealzalut.mobile.data.model.EditPreset
import com.stealzalut.mobile.data.model.LutSize
import com.stealzalut.mobile.data.model.RecipePayload
import com.stealzalut.mobile.data.model.SavedGradedImage
import com.stealzalut.mobile.data.repository.PresetRepository
import com.stealzalut.mobile.data.repository.SavedImageRepository
import com.stealzalut.mobile.data.repository.ProjectRepository
import com.stealzalut.mobile.data.model.EditorProject
import com.stealzalut.mobile.data.repository.SettingsRepository
import kotlinx.collections.immutable.toPersistentMap
import com.stealzalut.mobile.ui.navigation.AppDestination
import com.stealzalut.mobile.ui.viewmodel.delegate.EditorSessionDelegate
import com.stealzalut.mobile.ui.viewmodel.delegate.GradingPipelineDelegate
import com.stealzalut.mobile.ui.viewmodel.delegate.PresetLibraryDelegate
import com.stealzalut.mobile.ui.viewmodel.delegate.StudioFlowDelegate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * StealZaLutViewModel: Single Source of Truth & UDF Façade.
 * Coordinates UI events with modular domain delegates:
 * - [StudioFlowDelegate]: 5-step funnel transitions and wizard validation.
 * - [GradingPipelineDelegate]: Chaquopy Python color transfer, live previews, and export.
 * - [EditorSessionDelegate]: Standalone photo editor session, parameters, and undo/redo.
 * - [PresetLibraryDelegate]: Presets CRUD, palette extraction, and library management.
 */
class StealZaLutViewModel(
    application: Application,
    private val savedStateHandle: SavedStateHandle = SavedStateHandle()
) : AndroidViewModel(application) {

    companion object {
        private const val KEY_SESSION_EDITOR_URI = "szl_session_editor_uri"
        private const val KEY_SESSION_EDITOR_PATH = "szl_session_editor_path"
        private const val KEY_SESSION_LIGHTROOM_JSON = "szl_session_lightroom_json"
        private const val KEY_SESSION_DESTINATION = "szl_session_destination"
    }

    private val bridgeRepository = PythonBridgeRepository(application.applicationContext)
    private val imageEngine = run {
        EngineManager.init(application.applicationContext)
        EngineManager.getEngine(application.applicationContext, bridgeRepository)
    }
    private val presetRepository = PresetRepository(application.applicationContext)
    private val savedImageRepository = SavedImageRepository(application.applicationContext)
    private val settingsRepository = SettingsRepository(application.applicationContext)
    val projectRepository = ProjectRepository(application.applicationContext)

    private val _uiState = MutableStateFlow(StealZaLutUiState())
    val uiState: StateFlow<StealZaLutUiState> = _uiState.asStateFlow()

    private val _recentPhotos = MutableStateFlow<List<RecentSourcePhoto>>(emptyList())
    val recentPhotos: StateFlow<List<RecentSourcePhoto>> = _recentPhotos.asStateFlow()

    // --- Domain Delegates ---
    private val studioFlowDelegate = StudioFlowDelegate(_uiState)

    private val gradingPipelineDelegate = GradingPipelineDelegate(
        context = application.applicationContext,
        bridgeRepository = bridgeRepository,
        savedImageRepository = savedImageRepository,
        stateFlow = _uiState,
        scope = viewModelScope,
        decodeSampledBitmap = ::decodeSampledBitmap,
        imageEngine = imageEngine
    )

    private val recentSourcePhotosStore: RecentSourcePhotosStore by lazy {
        (getApplication<Application>() as? StealZaLutApplication)?.container?.recentSourcePhotosStore
            ?: RecentSourcePhotosStore(getApplication<Application>().applicationContext)
    }

    private val editorSessionDelegate = EditorSessionDelegate(
        context = application.applicationContext,
        bridgeRepository = bridgeRepository,
        savedImageRepository = savedImageRepository,
        projectRepository = projectRepository,
        stateFlow = _uiState,
        scope = viewModelScope,
        decodeSampledBitmap = ::decodeSampledBitmap,
        recentSourcePhotosStore = recentSourcePhotosStore
    )

    private val presetLibraryDelegate = PresetLibraryDelegate(
        application = application,
        bridgeRepository = bridgeRepository,
        presetRepository = presetRepository,
        savedImageRepository = savedImageRepository,
        stateFlow = _uiState,
        scope = viewModelScope,
        decodeSampledBitmap = ::decodeSampledBitmap,
        onTriggerEditorPreviewCallback = {
            editorSessionDelegate.scheduleEditorPreviewUpdate()
        }
    )

    init {
        val initialSettings = settingsRepository.getSettings()
        val detectedTag = AppCompatDelegate.getApplicationLocales().toLanguageTags().ifBlank {
            Locale.getDefault().language
        }
        _uiState.update {
            it.copy(
                settings = initialSettings,
                method = initialSettings.defaultMethod,
                lutSize = initialSettings.defaultLutSize,
                currentLanguageTag = detectedTag
            )
        }
        loadSavedPresets()
        loadSavedImages()
        loadEditingPresets()
        refreshCacheSize()
        refreshRecentPhotos()

        // FE-015: Restore session from SavedStateHandle
        val savedDestName = savedStateHandle.get<String>(KEY_SESSION_DESTINATION)
        if (savedDestName != null) {
            runCatching { AppDestination.valueOf(savedDestName) }.getOrNull()?.let { dest ->
                _uiState.update { it.copy(currentDestination = dest) }
            }
        }

        val savedUriStr = savedStateHandle.get<String>(KEY_SESSION_EDITOR_URI)
        val savedPath = savedStateHandle.get<String>(KEY_SESSION_EDITOR_PATH)
        val savedLrJson = savedStateHandle.get<String>(KEY_SESSION_LIGHTROOM_JSON)
        if (savedPath != null && File(savedPath).exists()) {
            val uri = savedUriStr?.let { Uri.parse(it) } ?: Uri.fromFile(File(savedPath))
            editorSessionDelegate.setEditorSourceImage(uri)
            if (savedLrJson != null) {
                runCatching { LightroomDeserializer.fromJson(savedLrJson) }.getOrNull()?.let { restoredModel ->
                    _uiState.update { it.copy(editorLightroomParams = restoredModel) }
                    editorSessionDelegate.scheduleEditorPreviewUpdate()
                }
            }
        }

        // Observe and persist active session
        viewModelScope.launch {
            _uiState.collect { state ->
                state.editorSourceUri?.let { savedStateHandle[KEY_SESSION_EDITOR_URI] = it.toString() }
                state.editorSourcePath?.let { savedStateHandle[KEY_SESSION_EDITOR_PATH] = it }
                savedStateHandle[KEY_SESSION_LIGHTROOM_JSON] = LightroomSerializer.toJson(state.editorLightroomParams)
                savedStateHandle[KEY_SESSION_DESTINATION] = state.currentDestination.name
            }
        }
    }

    // ========================================================================
    // NAVIGATION & WIZARD FLOW (StudioFlowDelegate)
    // ========================================================================

    fun navigateTo(destination: AppDestination) {
        studioFlowDelegate.navigateTo(destination)
        when (destination) {
            AppDestination.EDITOR -> {
                loadEditingPresets()
                refreshRecentPhotos()
            }
            AppDestination.PROFILE -> {
                loadSavedPresets()
                loadSavedImages()
            }
            AppDestination.SETTINGS -> refreshCacheSize()
            else -> {}
        }
    }

    fun navigateBackFromGuide() = studioFlowDelegate.navigateBackFromGuide()

    fun setWizardStep(step: Int) {
        studioFlowDelegate.setWizardStep(step)
        if (step == AppConstants.STEP_3_PARAMS) {
            gradingPipelineDelegate.triggerDebouncedPreview()
        }
    }

    fun setStyleBSourceMode(mode: Int) = studioFlowDelegate.setStyleBSourceMode(mode)
    fun openSaveThemeDialog() = studioFlowDelegate.openSaveThemeDialog()
    fun dismissSaveThemeDialog() = studioFlowDelegate.dismissSaveThemeDialog()
    fun resetWizard() {
        studioFlowDelegate.resetWizard()
        gradingPipelineDelegate.clearCaches()
    }
    fun setSplitPosition(position: Float) = studioFlowDelegate.setSplitPosition(position)
    fun toggleSplitWipeMode() = studioFlowDelegate.toggleSplitWipeMode()

    // ========================================================================
    // STUDIO GRADING & PIPELINE (GradingPipelineDelegate)
    // ========================================================================

    fun setSourceImage(uri: Uri) = gradingPipelineDelegate.setSourceImage(uri)
    fun selectThemeToApply(preset: ColorimetryPreset) = gradingPipelineDelegate.selectThemeToApply(preset)
    fun setCustomReferenceForApply(uri: Uri) = gradingPipelineDelegate.setCustomReferenceForApply(uri)
    fun setMethod(method: ColorTransferMethod) = gradingPipelineDelegate.setMethod(method)
    fun setIntensity(intensity: Float) = gradingPipelineDelegate.setIntensity(intensity)
    fun setPreserveLuminance(value: Float) = gradingPipelineDelegate.setPreserveLuminance(value)
    fun setSkinProtection(value: Float) = gradingPipelineDelegate.setSkinProtection(value)
    fun setSmoothSigma(value: Float) = gradingPipelineDelegate.setSmoothSigma(value)
    fun setNeutralLock(value: Float) = gradingPipelineDelegate.setNeutralLock(value)
    fun setPreserveVivid(value: Float) = gradingPipelineDelegate.setPreserveVivid(value)
    fun setLutSize(size: LutSize) = gradingPipelineDelegate.setLutSize(size)
    fun runGradingFunnel() = gradingPipelineDelegate.runGradingFunnel()
    fun applyEditorAutoEdit() = editorSessionDelegate.applyAutoEdit()
    fun copyEditorSettings() = editorSessionDelegate.copySettings()
    fun pasteEditorSettings() = editorSessionDelegate.pasteSettings()

    fun saveGradedImageToGallery() = gradingPipelineDelegate.saveGradedImageToGallery { loadSavedImages() }
    fun exportCube(onReadyToSave: (String) -> Unit) = gradingPipelineDelegate.exportCube(onReadyToSave)
    fun cancelPendingExport() = gradingPipelineDelegate.cancelPendingExport()
    fun savePendingExportToUri(destinationUri: Uri) = gradingPipelineDelegate.savePendingExportToUri(destinationUri)
    fun saveExportedCubeToUri(destinationUri: Uri) = gradingPipelineDelegate.saveExportedCubeToUri(destinationUri)
    fun createShareCubeIntent(cubeFilePath: String? = null): Intent? = gradingPipelineDelegate.createShareCubeIntent(cubeFilePath)
    fun getShareIntent(filePath: String): Intent? = gradingPipelineDelegate.getShareIntent(filePath)
    fun openInEditorFromStudio() = gradingPipelineDelegate.openInEditorFromStudio()
    fun onZoneCorrespondenceChanged(srcIdx: Int, refIdx: Int) = gradingPipelineDelegate.onZoneCorrespondenceChanged(srcIdx, refIdx)
    fun onResetZoneCorrespondences() = gradingPipelineDelegate.onResetZoneCorrespondences()
    fun onZoneSelected(zoneIndex: Int) = gradingPipelineDelegate.onZoneSelected(zoneIndex)
    fun onToggleZoneMaskMode() = gradingPipelineDelegate.onToggleZoneMaskMode()
    fun onSetZoneMaskActive(active: Boolean) = gradingPipelineDelegate.onSetZoneMaskActive(active)

    fun saveStudioSession() {
        viewModelScope.launch {
            val state = _uiState.value
            val session = com.stealzalut.mobile.data.model.StudioSession(
                sourcePath = state.sourcePath,
                referencePath = state.effectiveReferencePath,
                snapshot = com.stealzalut.mobile.data.model.StudioSessionSnapshot(
                    method = state.method.name,
                    intensity = state.intensity,
                    preserveLuminance = state.preserveLuminance,
                    skinProtection = state.skinProtection,
                    smoothSigma = state.smoothSigma,
                    neutralLock = state.neutralLock,
                    lutSize = state.lutSize.size,
                    userOverrides = state.zoneUserOverrides
                )
            )
            projectRepository.saveStudioSession(session)
            _uiState.update { it.copy(userMessage = UiText.Resource(R.string.studio_session_saved)) }
        }
    }

    fun restoreStudioSession() {
        viewModelScope.launch {
            val session = projectRepository.loadStudioSession() ?: return@launch
            val methodEnum = try {
                com.stealzalut.mobile.data.model.ColorTransferMethod.valueOf(session.snapshot.method)
            } catch (_: Exception) {
                com.stealzalut.mobile.data.model.ColorTransferMethod.HM_MKL_HM
            }
            val lutSizeEnum = com.stealzalut.mobile.data.model.LutSize.fromSize(session.snapshot.lutSize)
            _uiState.update {
                it.copy(
                    method = methodEnum,
                    intensity = session.snapshot.intensity,
                    preserveLuminance = session.snapshot.preserveLuminance,
                    skinProtection = session.snapshot.skinProtection,
                    smoothSigma = session.snapshot.smoothSigma,
                    neutralLock = session.snapshot.neutralLock,
                    lutSize = lutSizeEnum,
                    zoneUserOverrides = session.snapshot.userOverrides.toPersistentMap()
                )
            }
            gradingPipelineDelegate.schedulePreviewRefresh()
            _uiState.update { it.copy(userMessage = UiText.Resource(R.string.studio_session_restored)) }
        }
    }

    fun shareCube(context: Context, cubePath: String? = null) {
        val intent = createShareCubeIntent(cubePath)
        if (intent == null) {
            _uiState.update { it.copy(errorMessage = UiText.Resource(R.string.err_lut_path_not_found)) }
            return
        }
        val chooser = Intent.createChooser(intent, context.getString(R.string.share_cube_title)).apply {
            clipData = intent.clipData
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            context.startActivity(chooser)
        } catch (_: android.content.ActivityNotFoundException) {
            _uiState.update { it.copy(errorMessage = UiText.Resource(R.string.err_no_sharing_app)) }
        } catch (e: Exception) {
            _uiState.update { it.copy(errorMessage = UiText.Resource(R.string.err_share_failed, listOf(e.localizedMessage ?: ""))) }
        }
    }

    fun exportAndShareCube(context: Context) {
        val currentPath = uiState.value.exportedCubePath
        if (currentPath != null && File(currentPath).exists() && File(currentPath).length() > 0) {
            shareCube(context, currentPath)
        } else {
            exportCube { path ->
                shareCube(context, path)
            }
        }
    }

    fun exportAndShareEditorCube(context: Context) {
        val currentPath = uiState.value.exportedCubePath
        if (currentPath != null && File(currentPath).exists() && File(currentPath).length() > 0) {
            shareCube(context, currentPath)
        } else {
            exportEditorCube { path ->
                shareCube(context, path)
            }
        }
    }

    fun exportAndShareCubeFromPreset(context: Context, preset: ColorimetryPreset) {
        exportCubeFromPreset(preset) { path ->
            shareCube(context, path)
        }
    }

    fun exportAndShareCubeFromPaletteImage(context: Context) {
        exportCubeFromPaletteImage { path ->
            shareCube(context, path)
        }
    }

    // ========================================================================
    // STANDALONE PHOTO EDITOR (EditorSessionDelegate)
    // ========================================================================

    fun setEditorSourceImage(uri: Uri) = editorSessionDelegate.setEditorSourceImage(uri)

    fun reportIncomingImageError() {
        _uiState.update { it.copy(errorMessage = UiText.Resource(R.string.err_incoming_image_unavailable)) }
    }
    fun setEditorCustomLut(uri: Uri, name: String) = editorSessionDelegate.setEditorCustomLut(uri, name)
    fun clearEditorCustomLut() = editorSessionDelegate.clearEditorCustomLut()
    fun setEditorTab(tab: Int) = editorSessionDelegate.setEditorTab(tab)

    fun analyzeCurrentZones() = viewModelScope.launch {
        val sourcePath = uiState.value.sourcePath
        val refPath = uiState.value.effectiveReferencePath

        if (sourcePath == null || refPath == null) {
            _uiState.update {
                it.copy(
                    zoneAnalysis = null,
                    referenceZoneAnalysis = null,
                    zoneMatching = null,
                    zoneTransfer = null,
                    isAnalyzingZones = false
                )
            }
            return@launch
        }

        _uiState.update { it.copy(isAnalyzingZones = true, errorMessage = null) }
        try {
            val sourceAnalysis = bridgeRepository.analyzeZonePalette(sourcePath).getOrThrow()
            val referenceAnalysis = bridgeRepository.analyzeZonePalette(refPath).getOrThrow()
            val matching = bridgeRepository.matchZonePalette(sourcePath, refPath).getOrThrow()
            val transfer = bridgeRepository.fitZoneTransfer(sourcePath, refPath).getOrThrow()
            _uiState.update {
                it.copy(
                    zoneAnalysis = sourceAnalysis,
                    referenceZoneAnalysis = referenceAnalysis,
                    zoneMatching = matching,
                    zoneTransfer = transfer
                )
            }
        } catch (error: Exception) {
            _uiState.update {
                it.copy(
                    errorMessage = UiText.DynamicString(
                        "Zone analysis failed: ${error.localizedMessage ?: error.message ?: "unknown error"}"
                    )
                )
            }
        } finally {
            _uiState.update { it.copy(isAnalyzingZones = false) }
        }
    }

    fun exportCurrentZoneRecipe() = viewModelScope.launch {
        val sourcePath = uiState.value.sourcePath ?: return@launch
        val refPath = uiState.value.effectiveReferencePath ?: return@launch

        val current = uiState.value
        val zoneCount = current.zoneAnalysis?.zoneCount ?: current.zoneTransfer?.correspondence?.size?.coerceAtLeast(2) ?: 4
        val recipeMap = linkedMapOf<String, Any>(
            "format" to "stealzalut.recipe",
            "version" to 2,
            "analysis_id" to (current.zoneTransfer?.analysisId ?: "mobile-${System.currentTimeMillis()}"),
            "name" to "mobile-zone-${System.currentTimeMillis()}",
            "description" to "Generated from ${File(sourcePath).nameWithoutExtension} to ${File(refPath).nameWithoutExtension}",
            "mode" to "zones",
            "zone_count" to zoneCount,
            "global" to linkedMapOf<String, Any>(
                "intensity" to current.intensity.toDouble(),
                "preserve_luminance" to current.preserveLuminance.toDouble(),
                "skin_protection" to current.skinProtection.toDouble(),
                "smooth_sigma" to current.smoothSigma.toDouble(),
                "zone_separation" to 1.0
            ),
            "links" to (current.zoneTransfer?.correspondence?.map { link ->
                linkedMapOf<String, Any>(
                    "source_zone" to link.sourceZone,
                    "targets" to link.targets.mapKeys { it.key },
                    "strength" to link.strength.toDouble(),
                    "keep" to link.locked
                )
            } ?: emptyList<Any>())
        )

        val recipeJson = JSONObject(recipeMap).toString()
        val result = bridgeRepository.parseRecipeBridge(recipeJson)
        result.onSuccess { payload ->
            val sharedLutsDir = File(getApplication<Application>().cacheDir, "shared_luts").apply { mkdirs() }
            val outputFile = File(sharedLutsDir, "zone_recipe_${System.currentTimeMillis()}.szl")
            outputFile.writeText(payload.json)
            _uiState.update {
                it.copy(
                    lastRecipePayload = payload,
                    userMessage = UiText.DynamicString("Recipe exported: ${outputFile.name}")
                )
            }
        }.onFailure { error ->
            _uiState.update {
                it.copy(
                    errorMessage = UiText.DynamicString("Recipe export failed: ${error.message ?: "unknown error"}")
                )
            }
        }
    }

    fun exportCurrentAiPack() = viewModelScope.launch {
        val sourcePath = uiState.value.sourcePath ?: return@launch
        val refPath = uiState.value.effectiveReferencePath ?: return@launch
        val zoneCount = uiState.value.zoneAnalysis?.zoneCount ?: uiState.value.zoneTransfer?.correspondence?.size?.coerceAtLeast(2) ?: 4
        val outputDir = File(getApplication<Application>().cacheDir, "zone_ai_pack_${System.currentTimeMillis()}")

        val result = bridgeRepository.writeAiPack(
            sourcePath = sourcePath,
            referencePath = refPath,
            outputDir = outputDir.absolutePath,
            packName = "zone_ai_pack",
            zoneCount = zoneCount
        )

        result.onSuccess { pack ->
            _uiState.update {
                it.copy(
                    lastAiPackExport = pack,
                    userMessage = UiText.DynamicString("AI pack exported: ${pack.packName}")
                )
            }
        }.onFailure { error ->
            _uiState.update {
                it.copy(
                    errorMessage = UiText.DynamicString("AI pack export failed: ${error.message ?: "unknown error"}")
                )
            }
        }
    }

    fun setStep2Intensity(v: Float) = editorSessionDelegate.setStep2Intensity(v)
    fun setStep2LumaLock(v: Float) = editorSessionDelegate.setStep2LumaLock(v)
    fun setStep2NeutralAxisLock(v: Float) = editorSessionDelegate.setStep2NeutralAxisLock(v)
    fun setStep2SkinToneLock(v: Float) = editorSessionDelegate.setStep2SkinToneLock(v)
    fun setStep2ExtremesRolloff(v: Float) = editorSessionDelegate.setStep2ExtremesRolloff(v)
    fun setStep2Spatial3d(v: Float) = editorSessionDelegate.setStep2Spatial3d(v)

    fun setStep3Exposure(v: Float) = editorSessionDelegate.setStep3Exposure(v)
    fun setStep3Contrast(v: Float) = editorSessionDelegate.setStep3Contrast(v)
    fun setStep3Highlights(v: Float) = editorSessionDelegate.setStep3Highlights(v)
    fun setStep3Shadows(v: Float) = editorSessionDelegate.setStep3Shadows(v)
    fun setStep3Temperature(v: Float) = editorSessionDelegate.setStep3Temperature(v)
    fun setStep3Tint(v: Float) = editorSessionDelegate.setStep3Tint(v)
    fun setStep3Vibrance(v: Float) = editorSessionDelegate.setStep3Vibrance(v)
    fun setStep3Saturation(v: Float) = editorSessionDelegate.setStep3Saturation(v)
    fun setStep3Clarity(v: Float) = editorSessionDelegate.setStep3Clarity(v)
    fun setStep3Sharpen(v: Float) = editorSessionDelegate.setStep3Sharpen(v)
    fun setStep3Grain(v: Float) = editorSessionDelegate.setStep3Grain(v)

    fun resetStep2Params() = editorSessionDelegate.resetStep2Params()
    fun resetStep3Params() = editorSessionDelegate.resetStep3Params()
    fun resetEditingParameters() = editorSessionDelegate.resetEditingParameters()
    fun resetAllEditorParams() = editorSessionDelegate.resetAllEditorParams()
    fun closeEditorPhoto() = editorSessionDelegate.closeEditorPhoto()
    fun exportEditorCube(onSuccess: (String) -> Unit) = editorSessionDelegate.exportEditorCube(onSuccess)
    fun exportEditorImage(
        format: String? = null,
        quality: Int? = null,
        maxDim: Int? = null
    ) = editorSessionDelegate.exportEditorImage(format, quality, maxDim) { loadSavedImages() }

    // Phase 4: Undo / Redo for Editor
    fun undoEditor() = editorSessionDelegate.undo()
    fun redoEditor() = editorSessionDelegate.redo()
    fun canUndoEditor(): Boolean = _uiState.value.canUndo
    fun canRedoEditor(): Boolean = _uiState.value.canRedo
    fun pushUndoSnapshot() = editorSessionDelegate.pushUndoSnapshot()
    fun updateCropRegion(region: CropRegion) = editorSessionDelegate.updateCropRegion(region)
    fun onCropFinished() = editorSessionDelegate.onCropFinished()

    // Projects (F7)
    fun loadProjects() = editorSessionDelegate.loadProjects()
    fun openProject(project: EditorProject) = editorSessionDelegate.openProject(project)
    fun deleteProject(id: String) = editorSessionDelegate.deleteProject(id)
    fun renameProject(id: String, newName: String) = editorSessionDelegate.renameProject(id, newName)
    fun duplicateProject(id: String) = editorSessionDelegate.duplicateProject(id)
    fun openExportDialog() { _uiState.update { it.copy(isExportDialogOpen = true) } }
    fun dismissExportDialog() { _uiState.update { it.copy(isExportDialogOpen = false) } }
    val lightroomDelegate get() = editorSessionDelegate.lightroomDelegate

    // ========================================================================
    // PRESETS & LIBRARY (PresetLibraryDelegate)
    // ========================================================================

    fun saveCurrentStyleAsPreset(name: String, notes: String?) = presetLibraryDelegate.saveCurrentStyleAsPreset(name, notes)
    fun deletePreset(id: String) = presetLibraryDelegate.deletePreset(id)
    fun loadSavedPresets() = presetLibraryDelegate.loadSavedPresets()
    fun setPalettePhoto(uri: Uri) = presetLibraryDelegate.setPalettePhoto(uri)
    fun saveExtractedPreset(name: String, notes: String?) = presetLibraryDelegate.saveExtractedPreset(name, notes)

    fun setProfileTab(tabIndex: Int) = presetLibraryDelegate.setProfileTab(tabIndex)
    fun loadSavedImages() = presetLibraryDelegate.loadSavedImages()
    fun deleteSavedImage(id: String) = presetLibraryDelegate.deleteSavedImage(id)
    fun openImageDetail(image: SavedGradedImage) = presetLibraryDelegate.openImageDetail(image)
    fun dismissImageDetail() = presetLibraryDelegate.dismissImageDetail()
    fun createShareImageIntent(filePath: String): Intent = presetLibraryDelegate.createShareImageIntent(filePath)
    fun exportCubeFromPreset(preset: ColorimetryPreset, onReadyToSave: (String) -> Unit) =
        presetLibraryDelegate.exportCubeFromPreset(preset, onReadyToSave)
    fun exportCubeFromPaletteImage(onReadyToSave: (String) -> Unit) =
        presetLibraryDelegate.exportCubeFromPaletteImage(onReadyToSave)

    fun loadEditingPresets() = presetLibraryDelegate.loadEditingPresets()
    fun openSaveEditingPresetDialog() = presetLibraryDelegate.openSaveEditingPresetDialog()
    fun dismissSaveEditingPresetDialog() = presetLibraryDelegate.dismissSaveEditingPresetDialog()
    fun openEditorPresetsSheet() = presetLibraryDelegate.openEditorPresetsSheet()
    fun dismissEditorPresetsSheet() = presetLibraryDelegate.dismissEditorPresetsSheet()
    fun saveCurrentEditingPreset(name: String) = presetLibraryDelegate.saveCurrentEditingPreset(name)
    fun applyEditingPreset(preset: EditPreset) = presetLibraryDelegate.applyEditingPreset(preset)
    fun deleteEditingPreset(presetId: String) = presetLibraryDelegate.deleteEditingPreset(presetId)
    fun duplicatePreset(id: String, newName: String? = null) = presetLibraryDelegate.duplicatePreset(id, newName)
    fun renamePreset(id: String, newName: String) = presetLibraryDelegate.renamePreset(id, newName)
    fun duplicateEditingPreset(id: String, newName: String? = null) = presetLibraryDelegate.duplicateEditingPreset(id, newName)
    fun renameEditingPreset(id: String, newName: String) = presetLibraryDelegate.renameEditingPreset(id, newName)
    fun exportEditingPreset(id: String, exportPath: String, onSuccess: (String) -> Unit) = presetLibraryDelegate.exportEditingPreset(id, exportPath, onSuccess)
    fun exportEditingPreset(preset: EditPreset, onReadyToSave: (String) -> Unit) = presetLibraryDelegate.exportEditingPreset(preset, onReadyToSave)
    fun importEditingPreset(importPath: String) = presetLibraryDelegate.importEditingPreset(importPath)
    fun importEditingPresetFromUri(uri: Uri) = presetLibraryDelegate.importEditingPresetFromUri(uri)

    // ========================================================================
    // SETTINGS & CACHE
    // ========================================================================

    fun updateSettings(newSettings: AppSettings) {
        settingsRepository.saveSettings(newSettings)
        _uiState.update {
            it.copy(
                settings = newSettings,
                lutSize = newSettings.defaultLutSize,
                method = newSettings.defaultMethod
            )
        }
    }



    fun setLanguage(languageTag: String) {
        AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(languageTag))
        _uiState.update { it.copy(currentLanguageTag = languageTag) }
    }

    fun refreshRecentPhotos() {
        viewModelScope.launch(Dispatchers.IO) {
            _recentPhotos.value = recentSourcePhotosStore.listRecent()
        }
    }

    fun listRecentSourcePhotos(): List<RecentSourcePhoto> = recentSourcePhotosStore.listRecent()

    fun loadRecentThumbnail(photo: RecentSourcePhoto): Bitmap? = recentSourcePhotosStore.loadThumbnail(photo)

    fun openRecentPhotoInStudio(photo: RecentSourcePhoto) {
        viewModelScope.launch {
            val uri = withContext(Dispatchers.IO) {
                recentSourcePhotosStore.touchExisting(photo.id)
                _recentPhotos.value = recentSourcePhotosStore.listRecent()
                photo.cachedSourcePath
                    ?.let(::File)
                    ?.takeIf { it.isFile }
                    ?.let(Uri::fromFile)
                    ?: photo.sourceUriString.takeIf(String::isNotBlank)?.let(Uri::parse)
            } ?: return@launch
            setSourceImage(uri)
            navigateTo(AppDestination.STUDIO)
        }
    }

    fun openRecentPhotoInEditor(photo: RecentSourcePhoto) {
        viewModelScope.launch {
            val uri = withContext(Dispatchers.IO) {
                recentSourcePhotosStore.touchExisting(photo.id)
                _recentPhotos.value = recentSourcePhotosStore.listRecent()
                photo.cachedSourcePath
                    ?.let(::File)
                    ?.takeIf { it.isFile }
                    ?.let(Uri::fromFile)
                    ?: photo.sourceUriString.takeIf(String::isNotBlank)?.let(Uri::parse)
            } ?: return@launch
            setEditorSourceImage(uri)
            navigateTo(AppDestination.EDITOR)
        }
    }

    fun reEditActiveLutInStudio() {
        val state = _uiState.value
        val srcBitmap = state.editorSourceBitmap ?: return
        val srcPath = state.editorSourcePath
        val srcUri = state.editorSourceUri ?: srcPath?.let(::File)?.let(Uri::fromFile)
        _uiState.update {
            it.copy(
                sourceUri = srcUri,
                sourcePath = srcPath,
                sourceBitmap = srcBitmap,
                intensity = state.step2Intensity,
                isReEditingLutFromEditor = true,
                pendingStudioCubePath = state.editorCustomLutPath,
                pendingStudioCubeName = state.editorCustomLutName,
                currentDestination = AppDestination.STUDIO
            )
        }
    }

    fun consumePendingStudioCube() {
        _uiState.update { it.copy(pendingStudioCubePath = null, pendingStudioCubeName = null) }
    }

    fun returnFromStudioToEditorWithLut(cubePath: String, lutName: String, intensity: Float) {
        editorSessionDelegate.applyReEditedLut(cubePath, lutName, intensity)
        _uiState.update { it.copy(isReEditingLutFromEditor = false, pendingStudioCubePath = null, pendingStudioCubeName = null) }
        studioFlowDelegate.resetWizard()
        navigateTo(AppDestination.EDITOR)
    }

    fun cancelReEditLutInStudio() {
        _uiState.update { it.copy(isReEditingLutFromEditor = false, pendingStudioCubePath = null, pendingStudioCubeName = null) }
        studioFlowDelegate.resetWizard()
        navigateTo(AppDestination.EDITOR)
    }

    fun removeRecentPhoto(id: String) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                recentSourcePhotosStore.removeById(id)
                _recentPhotos.value = recentSourcePhotosStore.listRecent()
            }
            refreshCacheSize()
        }
    }

    fun clearRecentPhotos() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                recentSourcePhotosStore.clearAll()
                _recentPhotos.value = emptyList()
            }
            refreshCacheSize()
            _uiState.update { it.copy(userMessage = UiText.Resource(R.string.msg_recents_cleared)) }
        }
    }

    fun openSavedImageInEditor(image: SavedGradedImage) {
        val f = File(image.filePath)
        if (!f.isFile) return
        setEditorSourceImage(Uri.fromFile(f))
        navigateTo(AppDestination.EDITOR)
    }

    fun openPresetInEditor(preset: ColorimetryPreset) {
        val directCube = preset.cubeFilePath?.let(::File)?.takeIf { it.isFile && it.length() > 0L }
        if (directCube != null) {
            setEditorCustomLut(Uri.fromFile(directCube), preset.name)
            navigateTo(AppDestination.EDITOR)
            return
        }
        val refFile = preset.referenceImagePath?.let(::File)?.takeIf { it.isFile }
        if (refFile != null) {
            exportCubeFromPreset(preset) { generatedCubePath ->
                setEditorCustomLut(Uri.fromFile(File(generatedCubePath)), preset.name)
                navigateTo(AppDestination.EDITOR)
            }
            return
        }
        navigateTo(AppDestination.STUDIO)
    }

    fun applyCustomLutTheme(config: com.stealzalut.mobile.data.model.CustomLutThemeConfig) {
        val current = uiState.value.settings
        updateSettings(
            current.copy(
                selectedThemeId = com.stealzalut.mobile.ui.theme.AppThemes.THEME_CUSTOM_LUT,
                customLutTheme = config
            )
        )
        _uiState.update { it.copy(userMessage = UiText.Resource(R.string.msg_lut_theme_applied)) }
    }

    fun shareCubeForSavedImage(context: Context, image: SavedGradedImage) {
        val matchingPreset = uiState.value.savedPresets.firstOrNull {
            !image.themeName.isNullOrBlank() && it.name.equals(image.themeName, ignoreCase = true)
        }
        val directCube = matchingPreset?.cubeFilePath?.let(::File)?.takeIf { it.isFile && it.length() > 0L }
        if (directCube != null) {
            shareCube(context, directCube.absolutePath)
            return
        }
        if (matchingPreset != null) {
            exportAndShareCubeFromPreset(context, matchingPreset)
            return
        }
        val refPath = image.referenceImagePath?.let(::File)?.takeIf { it.isFile }?.absolutePath
        if (refPath != null) {
            val transientPreset = ColorimetryPreset(
                name = image.themeName ?: "LUT",
                method = ColorTransferMethod.fromKey(image.method ?: "hm-mkl-hm"),
                intensity = image.intensity,
                referenceImagePath = refPath,
                paletteHexes = image.paletteHexes
            )
            exportAndShareCubeFromPreset(context, transientPreset)
            return
        }
        _uiState.update { it.copy(errorMessage = UiText.Resource(R.string.err_preset_no_ref)) }
    }

    fun importCubeAsPresetFromUri(uri: Uri) {
        viewModelScope.launch {
            val imported = withContext(Dispatchers.IO) {
                runCatching {
                    val app = getApplication<Application>()
                    val rawText = app.contentResolver.openInputStream(uri)?.use {
                        it.bufferedReader(Charsets.UTF_8).readText()
                    } ?: return@runCatching null
                    val parsed = CubeParser.parse(rawText.byteInputStream(Charsets.UTF_8))
                    if (parsed.size < 2 || parsed.data.isEmpty()) return@runCatching null
                    val lutDir = File(app.filesDir, "imported_luts").apply { mkdirs() }
                    val id = java.util.UUID.randomUUID().toString()
                    val destFile = File(lutDir, "lut_$id.cube")
                    destFile.writeText(rawText, Charsets.UTF_8)
                    val titleLine = rawText.lineSequence()
                        .map { it.trim() }
                        .firstOrNull { it.startsWith("TITLE", ignoreCase = true) }
                        ?.removePrefix("TITLE")
                        ?.removePrefix("title")
                        ?.trim()
                        ?.trim('"')
                        ?.takeIf { it.isNotBlank() }
                    val title = titleLine
                        ?: uri.lastPathSegment?.substringAfterLast('/')?.substringBeforeLast('.')?.takeIf { it.isNotBlank() }
                        ?: "LUT .cube"
                    val mappedSize = LutSize.fromSize(parsed.size)
                    ColorimetryPreset(
                        id = id,
                        name = title.take(28),
                        method = ColorTransferMethod.HM_MKL_HM,
                        lutSize = mappedSize,
                        cubeFilePath = destFile.absolutePath
                    )
                }.getOrNull()
            }
            if (imported != null) {
                presetRepository.savePreset(imported)
                loadSavedPresets()
                _uiState.update { it.copy(userMessage = UiText.Resource(R.string.msg_cube_imported)) }
            } else {
                _uiState.update { it.copy(errorMessage = UiText.Resource(R.string.err_cube_import_failed)) }
            }
        }
    }

    fun clearCache() {
        viewModelScope.launch {
            bridgeRepository.lruCacheManager.clearAll()
            refreshCacheSize()
            _uiState.update { it.copy(userMessage = UiText.Resource(R.string.msg_cache_cleared)) }
        }
    }

    suspend fun clearPreviewCache(): Boolean = withContext(Dispatchers.IO) {
        try {
            val cleared = bridgeRepository.lruCacheManager.clearAll()
            refreshCacheSize()
            if (!cleared) {
                AppLog.log(LogLevel.WARN, "Maintenance", "Some preview cache files could not be deleted.")
            }
            cleared
        } catch (error: Exception) {
            AppLog.log(LogLevel.ERROR, "Maintenance", "Could not clear the preview cache.", error)
            false
        }
    }

    fun refreshCacheSize() {
        viewModelScope.launch {
            val sizeMb = withContext(Dispatchers.IO) {
                bridgeRepository.lruCacheManager.getCacheSizeMb()
            }
            val recentMb = withContext(Dispatchers.IO) {
                recentSourcePhotosStore.totalSizeBytes().toDouble() / (1024.0 * 1024.0)
            }
            _uiState.update { it.copy(cacheSizeMb = sizeMb, recentCacheSizeMb = recentMb) }
        }
    }

    fun showFeedbackMessage(message: UiText) {
        _uiState.update { it.copy(userMessage = message) }
    }

    fun dismissMessage() {
        _uiState.update { it.copy(userMessage = null, errorMessage = null) }
    }



    private fun rotateBitmapIfRequired(bitmap: Bitmap, path: String): Bitmap {
        val orientation = try {
            val exif = ExifInterface(path)
            exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
        } catch (e: Throwable) {
            ExifInterface.ORIENTATION_NORMAL
        }

        val degrees = when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }

        if (degrees == 0f) return bitmap

        val matrix = Matrix().apply { postRotate(degrees) }
        val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        if (rotated != bitmap) {
            bitmap.recycle()
        }
        return rotated
    }

    private fun decodeSampledBitmap(path: String, maxDim: Int = 1080): Bitmap? {
        return try {
            val file = File(path)
            if (!file.exists()) return null

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                try {
                    val source = ImageDecoder.createSource(file)
                    val bitmap = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                        val origW = info.size.width
                        val origH = info.size.height
                        val maxActual = maxOf(origW, origH)
                        if (maxActual > maxDim && maxDim > 0) {
                            val sampleRatio = maxActual.toFloat() / maxDim.toFloat()
                            val targetW = (origW / sampleRatio).toInt().coerceAtLeast(1)
                            val targetH = (origH / sampleRatio).toInt().coerceAtLeast(1)
                            decoder.setTargetSize(targetW, targetH)
                        }
                    }
                    return bitmap
                } catch (t: Throwable) {
                    // Fallback to BitmapFactory if ImageDecoder is not able to handle this file
                }
            }

            val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(path, options)

            if (options.outWidth <= 0 || options.outHeight <= 0) {
                val exif = try { ExifInterface(path) } catch (e: Throwable) { null }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    val thumbBitmap = exif?.thumbnailBitmap
                    if (thumbBitmap != null) {
                        return rotateBitmapIfRequired(thumbBitmap, path)
                    }
                    val thumbData = exif?.thumbnailBytes
                    if (thumbData != null) {
                        val decoded = BitmapFactory.decodeByteArray(thumbData, 0, thumbData.size)
                        return if (decoded != null) rotateBitmapIfRequired(decoded, path) else null
                    }
                } else {
                    @Suppress("DEPRECATION")
                    val thumbData = exif?.thumbnail
                    if (thumbData != null) {
                        val decoded = BitmapFactory.decodeByteArray(thumbData, 0, thumbData.size)
                        return if (decoded != null) rotateBitmapIfRequired(decoded, path) else null
                    }
                }
                return null
            }

            var sampleSize = 1
            val maxActual = maxOf(options.outWidth, options.outHeight)
            while (maxActual / (sampleSize * 2) >= maxDim) {
                sampleSize *= 2
            }
            val decodeOptions = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val decoded = BitmapFactory.decodeFile(path, decodeOptions) ?: return null
            rotateBitmapIfRequired(decoded, path)
        } catch (t: Throwable) {
            android.util.Log.e("StealZaLutViewModel", "decodeSampledBitmap error: ${t.localizedMessage}", t)
            null
        }
    }
}
