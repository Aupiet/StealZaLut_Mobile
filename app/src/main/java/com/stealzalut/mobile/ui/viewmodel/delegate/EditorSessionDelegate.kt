package com.stealzalut.mobile.ui.viewmodel.delegate

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import com.stealzalut.mobile.R
import com.stealzalut.mobile.core.AdaptiveThrottleLatest
import com.stealzalut.mobile.core.EditorClipboardHolder
import com.stealzalut.mobile.core.UiText
import com.stealzalut.mobile.core.diagnostics.launchSafely as launch
import com.stealzalut.mobile.data.bridge.PythonBridgeRepository
import com.stealzalut.mobile.data.cache.RecentSourcePhotosStore
import com.stealzalut.mobile.data.model.CropRegion
import com.stealzalut.mobile.data.model.EditorParamsSnapshot
import com.stealzalut.mobile.data.model.EditorProject
import kotlinx.coroutines.delay
import com.stealzalut.mobile.data.model.AutoSettingsResult
import com.stealzalut.mobile.data.model.CubeExportResult
import com.stealzalut.mobile.data.model.ImageExportResult
import com.stealzalut.mobile.data.model.LightroomDevelopModel
import com.stealzalut.mobile.data.model.PreviewResult
import com.stealzalut.mobile.data.repository.SavedImageRepository
import com.stealzalut.mobile.data.repository.ProjectRepository
import kotlinx.collections.immutable.persistentSetOf
import kotlinx.collections.immutable.toPersistentList
import kotlinx.collections.immutable.toPersistentSet
import com.stealzalut.mobile.ui.viewmodel.ExportType
import com.stealzalut.mobile.ui.viewmodel.PendingExport
import com.stealzalut.mobile.ui.viewmodel.StealZaLutUiState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import java.io.File
import java.util.ArrayDeque

data class StandaloneEditorDebounceRequest(
    val srcPath: String,
    val intensity: Float,
    val lumaLock: Float,
    val neutralAxisLock: Float,
    val skinToneLock: Float,
    val extremesRolloff: Float,
    val spatial3d: Float,
    val exposure: Float,
    val contrast: Float,
    val highlights: Float,
    val shadows: Float,
    val temperature: Float,
    val tint: Float,
    val vibrance: Float,
    val saturation: Float,
    val clarity: Float,
    val sharpen: Float,
    val grain: Float,
    val customLutPath: String?,
    val lightroomParams: LightroomDevelopModel = LightroomDevelopModel(),
    val cropRegion: CropRegion = CropRegion()
) {
    val requiresImageProcessing: Boolean
        get() = customLutPath != null ||
            !intensity.isApproximately(1.0f) ||
            !lumaLock.isApproximately(0.0f) ||
            !neutralAxisLock.isApproximately(0.0f) ||
            !skinToneLock.isApproximately(0.0f) ||
            !extremesRolloff.isApproximately(0.0f) ||
            !spatial3d.isApproximately(0.0f) ||
            !exposure.isApproximately(0.0f) ||
            !contrast.isApproximately(0.0f) ||
            !highlights.isApproximately(0.0f) ||
            !shadows.isApproximately(0.0f) ||
            !temperature.isApproximately(0.0f) ||
            !tint.isApproximately(0.0f) ||
            !vibrance.isApproximately(0.0f) ||
            !saturation.isApproximately(0.0f) ||
            !clarity.isApproximately(0.0f) ||
            !sharpen.isApproximately(0.0f) ||
            !grain.isApproximately(0.0f) ||
            lightroomParams != LightroomDevelopModel() ||
            cropRegion.hasCrop

    fun toSnapshot(customLutName: String? = null): EditorParamsSnapshot =
        EditorParamsSnapshot(
            intensity = intensity,
            lumaLock = lumaLock,
            neutralAxisLock = neutralAxisLock,
            skinToneLock = skinToneLock,
            extremesRolloff = extremesRolloff,
            spatial3d = spatial3d,
            exposure = exposure,
            contrast = contrast,
            highlights = highlights,
            shadows = shadows,
            temperature = temperature,
            tint = tint,
            vibrance = vibrance,
            saturation = saturation,
            clarity = clarity,
            sharpen = sharpen,
            grain = grain,
            customLutPath = customLutPath,
            customLutName = customLutName,
            lightroomParams = lightroomParams,
            cropRegion = cropRegion
        )
}

private fun Float.isApproximately(expected: Float): Boolean =
    kotlin.math.abs(this - expected) < 0.0001f

// EditorParamsSnapshot and EditorProject are imported from com.stealzalut.mobile.data.model

@OptIn(FlowPreview::class)
class EditorSessionDelegate(
    private val context: Context,
    private val bridgeRepository: PythonBridgeRepository,
    private val savedImageRepository: SavedImageRepository,
    private val projectRepository: ProjectRepository,
    private val stateFlow: MutableStateFlow<StealZaLutUiState>,
    private val scope: CoroutineScope,
    private val decodeSampledBitmap: (path: String, maxDim: Int) -> Bitmap?,
    private val recentSourcePhotosStore: RecentSourcePhotosStore? = null
) {
    private val editorDebounceFlow = MutableSharedFlow<StandaloneEditorDebounceRequest>(replay = 1)
    private var activeStandaloneJob: Job? = null
    private var activeEditorSourceJob: Job? = null
    private var currentEditorSourceFile: File? = null

    // Undo / Redo Stacks (Phase 4 UX Pro)
    private val undoStack = ArrayDeque<EditorParamsSnapshot>()
    private val redoStack = ArrayDeque<EditorParamsSnapshot>()
    private var gestureStartSnapshot: EditorParamsSnapshot? = null
    private var gestureDebounceJob: Job? = null

    val lightroomDelegate: EditorLightroomDelegate = EditorLightroomDelegate(
        stateFlow = stateFlow,
        onScheduleUpdate = { scheduleEditorPreviewUpdate() },
        onBeginGesture = { beginEditGesture() },
        onEndGesture = { endEditGesture() },
        onCommitUndo = { commitCurrentStateToUndo() }
    )

    private fun updateUndoRedoState() {
        stateFlow.update {
            it.copy(
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty()
            )
        }
    }

    private var autoSaveJob: Job? = null

    private val throttler = AdaptiveThrottleLatest<StandaloneEditorDebounceRequest>(
        scope = scope,
        minIntervalMs = 80L,
        maxIntervalMs = 500L,
        initialIntervalMs = 150L,
        intervalMultiplier = 2.5
    ) { req, reqId ->
        computeStandaloneEditorPreview(req, reqId)
    }

    init {
        loadProjects()
        scope.launch {
            editorDebounceFlow
                .distinctUntilChanged()
                .collect { req ->
                    throttler.submit(req)
                }
        }
    }

    fun loadProjects() {
        scope.launch {
            val list = projectRepository.getAllProjects()
            stateFlow.update { it.copy(editorProjects = list.toPersistentList()) }
        }
    }

    fun openProject(project: EditorProject) {
        scope.launch {
            activeEditorSourceJob?.cancel()
            activeStandaloneJob?.cancel()
            autoSaveJob?.cancel()
            undoStack.clear()
            redoStack.clear()
            gestureStartSnapshot = null
            gestureDebounceJob?.cancel()
            gestureDebounceJob = null
            updateUndoRedoState()

            val sourceFile = File(project.sourceImagePath)
            if (!sourceFile.exists()) {
                stateFlow.update { it.copy(errorMessage = UiText.Resource(R.string.err_image_load_failed, listOf("Fichier source introuvable"))) }
                return@launch
            }

            currentEditorSourceFile = sourceFile
            val thumbnail = withContext(Dispatchers.IO) {
                decodeSampledBitmap(sourceFile.absolutePath, 1080)
            }

            stateFlow.update {
                it.copy(
                    currentProjectId = project.id,
                    editorSourceUri = Uri.fromFile(sourceFile),
                    editorSourcePath = sourceFile.absolutePath,
                    editorSourceBitmap = thumbnail,
                    editorPreviewBitmap = thumbnail,
                    editorPreviewPath = sourceFile.absolutePath,
                    isEditorProcessing = false
                )
            }

            applySnapshot(project.snapshot)
            stateFlow.update { it.copy(editorCommittedSnapshot = project.snapshot) }
        }
    }

    fun deleteProject(id: String) {
        scope.launch {
            projectRepository.deleteProject(id)
            if (stateFlow.value.currentProjectId == id) {
                closeEditorPhoto()
            }
            loadProjects()
        }
    }

    fun renameProject(id: String, newName: String) {
        scope.launch {
            projectRepository.renameProject(id, newName)
            loadProjects()
        }
    }

    fun duplicateProject(id: String) {
        scope.launch {
            projectRepository.duplicateProject(id)
            loadProjects()
        }
    }

    fun triggerAutoSave() {
        autoSaveJob?.cancel()
        autoSaveJob = scope.launch {
            delay(2000L) // Debounce >= 2 seconds
            performSaveCurrentProject()
        }
    }

    private data class ProjectSavePayload(
        val srcPath: String,
        val currentProjectId: String?,
        val snapshot: EditorParamsSnapshot,
        val previewPath: String?
    )

    private fun captureProjectSavePayload(): ProjectSavePayload? {
        val current = stateFlow.value
        val srcPath = current.editorSourcePath ?: return null
        return ProjectSavePayload(
            srcPath = srcPath,
            currentProjectId = current.currentProjectId,
            snapshot = currentSnapshot(),
            previewPath = current.editorPreviewPath
        )
    }

    fun saveCurrentProjectNow() {
        val payload = captureProjectSavePayload() ?: return
        autoSaveJob?.cancel()
        scope.launch {
            performSaveCurrentProject(payload)
        }
    }

    private suspend fun performSaveCurrentProject(captured: ProjectSavePayload? = null) {
        val payload = captured ?: captureProjectSavePayload() ?: return
        val srcFile = File(payload.srcPath)
        if (!srcFile.exists()) return

        val curProjId = payload.currentProjectId
        val previewFile = payload.previewPath?.let { File(it) }?.takeIf { it.exists() }

        if (curProjId == null) {
            val newProj = projectRepository.createProject(
                sourceFile = srcFile,
                snapshot = payload.snapshot,
                previewFile = previewFile
            )
            if (stateFlow.value.editorSourcePath == payload.srcPath) {
                stateFlow.update { it.copy(currentProjectId = newProj.id) }
            }
        } else {
            val existing = projectRepository.getProject(curProjId)
            if (existing != null) {
                val updated = existing.copy(
                    updatedAt = System.currentTimeMillis(),
                    snapshot = payload.snapshot,
                    previewImagePath = previewFile?.absolutePath ?: existing.previewImagePath
                )
                projectRepository.saveProject(updated)
            }
        }
        loadProjects()
    }

    private fun currentSnapshot(): EditorParamsSnapshot {
        val s = stateFlow.value
        return EditorParamsSnapshot(
            intensity = s.step2Intensity,
            lumaLock = s.step2LumaLock,
            neutralAxisLock = s.step2NeutralAxisLock,
            skinToneLock = s.step2SkinToneLock,
            extremesRolloff = s.step2ExtremesRolloff,
            spatial3d = s.step2Spatial3d,
            exposure = s.step3Exposure,
            contrast = s.step3Contrast,
            highlights = s.step3Highlights,
            shadows = s.step3Shadows,
            temperature = s.step3Temperature,
            tint = s.step3Tint,
            vibrance = s.step3Vibrance,
            saturation = s.step3Saturation,
            clarity = s.step3Clarity,
            sharpen = s.step3Sharpen,
            grain = s.step3Grain,
            customLutPath = s.editorCustomLutPath,
            customLutName = s.editorCustomLutName,
            lightroomParams = s.editorLightroomParams,
            cropRegion = s.editorCropRegion
        )
    }

    fun beginEditGesture() {
        if (gestureStartSnapshot == null) {
            gestureStartSnapshot = currentSnapshot()
        }
        gestureDebounceJob?.cancel()
        gestureDebounceJob = scope.launch {
            delay(500L)
            endEditGesture()
        }
    }

    fun endEditGesture() {
        gestureDebounceJob?.cancel()
        gestureDebounceJob = null
        throttler.flush()
        val start = gestureStartSnapshot ?: return
        gestureStartSnapshot = null
        val current = currentSnapshot()
        if (start != current) {
            if (undoStack.peek() != start) {
                undoStack.push(start)
                if (undoStack.size > 50) {
                    undoStack.removeLast()
                }
                redoStack.clear()
                updateUndoRedoState()
            }
        }
    }

    fun commitCurrentStateToUndo() {
        endEditGesture()
        val current = currentSnapshot()
        if (undoStack.peek() != current) {
            undoStack.push(current)
            if (undoStack.size > 50) {
                undoStack.removeLast()
            }
            redoStack.clear()
            updateUndoRedoState()
        }
    }

    fun pushUndoSnapshot() {
        commitCurrentStateToUndo()
    }

    fun canUndo(): Boolean = undoStack.isNotEmpty()
    fun canRedo(): Boolean = redoStack.isNotEmpty()

    fun undo() {
        endEditGesture()
        if (undoStack.isEmpty()) return
        val current = currentSnapshot()
        redoStack.push(current)
        val previous = undoStack.pop()
        applySnapshot(previous)
        updateUndoRedoState()
    }

    fun redo() {
        endEditGesture()
        if (redoStack.isEmpty()) return
        val current = currentSnapshot()
        undoStack.push(current)
        if (undoStack.size > 50) {
            undoStack.removeLast()
        }
        val next = redoStack.pop()
        applySnapshot(next)
        updateUndoRedoState()
    }

    fun updateCropRegion(region: CropRegion) {
        beginEditGesture()
        stateFlow.update { it.copy(editorCropRegion = region) }
        scheduleEditorPreviewUpdate()
    }

    fun onCropFinished() {
        endEditGesture()
    }

    private fun applySnapshot(snapshot: EditorParamsSnapshot) {
        stateFlow.update {
            it.copy(
                step2Intensity = snapshot.intensity,
                step2LumaLock = snapshot.lumaLock,
                step2NeutralAxisLock = snapshot.neutralAxisLock,
                step2SkinToneLock = snapshot.skinToneLock,
                step2ExtremesRolloff = snapshot.extremesRolloff,
                step2Spatial3d = snapshot.spatial3d,
                step3Exposure = snapshot.exposure,
                step3Contrast = snapshot.contrast,
                step3Highlights = snapshot.highlights,
                step3Shadows = snapshot.shadows,
                step3Temperature = snapshot.temperature,
                step3Tint = snapshot.tint,
                step3Vibrance = snapshot.vibrance,
                step3Saturation = snapshot.saturation,
                step3Clarity = snapshot.clarity,
                step3Sharpen = snapshot.sharpen,
                step3Grain = snapshot.grain,
                editorCustomLutPath = snapshot.customLutPath,
                editorCustomLutName = snapshot.customLutName,
                editorLightroomParams = snapshot.lightroomParams,
                editorCropRegion = snapshot.cropRegion
            )
        }
        scheduleEditorPreviewUpdate()
    }

    fun setEditorSourceImage(uri: Uri) {
        activeEditorSourceJob?.cancel()
        activeStandaloneJob?.cancel()
        undoStack.clear()
        redoStack.clear()
        gestureStartSnapshot = null
        gestureDebounceJob?.cancel()
        gestureDebounceJob = null
        updateUndoRedoState()
        activeEditorSourceJob = scope.launch {
            stateFlow.update { it.copy(isEditorProcessing = true, errorMessage = null) }
            val ext = bridgeRepository.resolveExtensionFromUri(uri)
            val filename = "editor_source_${java.util.UUID.randomUUID().toString().take(8)}.$ext"
            val cacheResult = bridgeRepository.cacheImageFromUri(uri, filename)
            cacheResult.fold(
                onSuccess = { file ->
                    bridgeRepository.lruCacheManager.protectFile(file.absolutePath)
                    val oldFile = currentEditorSourceFile
                    currentEditorSourceFile = file
                    if (oldFile != null && oldFile.absolutePath != file.absolutePath) {
                        bridgeRepository.lruCacheManager.unprotectFile(oldFile.absolutePath)
                        oldFile.delete()
                    }

                    val thumbnail = withContext(Dispatchers.IO) {
                        decodeSampledBitmap(file.absolutePath, 1080)
                    }
                    if (thumbnail != null && recentSourcePhotosStore != null) {
                        withContext(Dispatchers.IO) {
                            val stableId = RecentSourcePhotosStore.computeStablePhotoId(uri.toString(), thumbnail)
                            val displayName = uri.lastPathSegment
                                ?.substringAfterLast('/')
                                ?.substringBeforeLast('.')
                                ?.takeIf { it.isNotBlank() }
                                ?: file.nameWithoutExtension
                            recentSourcePhotosStore.recordBitmap(
                                id = stableId,
                                displayName = displayName,
                                sourceUriString = uri.toString(),
                                cachedSourcePath = file.absolutePath,
                                bitmap = thumbnail
                            )
                        }
                    }
                    undoStack.clear()
                    redoStack.clear()
                    gestureStartSnapshot = null
                    gestureDebounceJob?.cancel()
                    gestureDebounceJob = null
                    updateUndoRedoState()
                    stateFlow.update {
                        it.copy(
                            editorSourceUri = uri,
                            editorSourcePath = file.absolutePath,
                            editorSourceBitmap = thumbnail,
                            editorPreviewBitmap = thumbnail,
                            editorPreviewPath = file.absolutePath,
                            isEditorProcessing = thumbnail == null,
                            editorCommittedSnapshot = currentSnapshot()
                        )
                    }
                    scheduleEditorPreviewUpdate()
                },
                onFailure = { error ->
                    stateFlow.update {
                        it.copy(
                            isEditorProcessing = false,
                            errorMessage = UiText.Resource(R.string.err_image_load_failed, listOf(error.localizedMessage ?: ""))
                        )
                    }
                }
            )
        }
    }

    fun setEditorCustomLut(uri: Uri, name: String) {
        scope.launch {
            val cacheResult = bridgeRepository.cacheImageFromUri(uri, "custom_lut_${System.currentTimeMillis()}.cube")
            cacheResult.fold(
                onSuccess = { file ->
                    pushUndoSnapshot()
                    stateFlow.update {
                        it.copy(
                            editorCustomLutPath = file.absolutePath,
                            editorCustomLutName = name
                        )
                    }
                    scheduleEditorPreviewUpdate()
                },
                onFailure = { error ->
                    stateFlow.update {
                        it.copy(errorMessage = UiText.Resource(R.string.err_lut_import_failed, listOf(error.localizedMessage ?: "")))
                    }
                }
            )
        }
    }

    fun clearEditorCustomLut() {
        pushUndoSnapshot()
        stateFlow.update {
            it.copy(
                editorCustomLutPath = null,
                editorCustomLutName = null
            )
        }
        scheduleEditorPreviewUpdate()
    }

    fun setEditorTab(tab: Int) {
        stateFlow.update { it.copy(editorSelectedTab = tab) }
    }

    // --- Stage 2 Setters (Filter Refinement) ---
    fun setStep2Intensity(v: Float) {
        beginEditGesture()
        stateFlow.update { it.copy(step2Intensity = v.coerceIn(0.0f, 1.0f)) }
        scheduleEditorPreviewUpdate()
    }

    fun setStep2LumaLock(v: Float) {
        beginEditGesture()
        stateFlow.update { it.copy(step2LumaLock = v.coerceIn(0.0f, 1.0f)) }
        scheduleEditorPreviewUpdate()
    }

    fun setStep2NeutralAxisLock(v: Float) {
        beginEditGesture()
        stateFlow.update { it.copy(step2NeutralAxisLock = v.coerceIn(0.0f, 1.0f)) }
        scheduleEditorPreviewUpdate()
    }

    fun setStep2SkinToneLock(v: Float) {
        beginEditGesture()
        stateFlow.update { it.copy(step2SkinToneLock = v.coerceIn(0.0f, 1.0f)) }
        scheduleEditorPreviewUpdate()
    }

    fun setStep2ExtremesRolloff(v: Float) {
        beginEditGesture()
        stateFlow.update { it.copy(step2ExtremesRolloff = v.coerceIn(0.0f, 1.0f)) }
        scheduleEditorPreviewUpdate()
    }

    fun setStep2Spatial3d(v: Float) {
        beginEditGesture()
        stateFlow.update { it.copy(step2Spatial3d = v.coerceIn(0.0f, 1.0f)) }
        scheduleEditorPreviewUpdate()
    }

    // --- Stage 3 Setters (Post-Grading) ---
    fun setStep3Exposure(v: Float) {
        beginEditGesture()
        stateFlow.update { it.copy(step3Exposure = v.coerceIn(-2.0f, 2.0f)) }
        scheduleEditorPreviewUpdate()
    }

    fun setStep3Contrast(v: Float) {
        beginEditGesture()
        stateFlow.update { it.copy(step3Contrast = v.coerceIn(-1.0f, 1.0f)) }
        scheduleEditorPreviewUpdate()
    }

    fun setStep3Highlights(v: Float) {
        beginEditGesture()
        stateFlow.update { it.copy(step3Highlights = v.coerceIn(-1.0f, 1.0f)) }
        scheduleEditorPreviewUpdate()
    }

    fun setStep3Shadows(v: Float) {
        beginEditGesture()
        stateFlow.update { it.copy(step3Shadows = v.coerceIn(-1.0f, 1.0f)) }
        scheduleEditorPreviewUpdate()
    }

    fun setStep3Temperature(v: Float) {
        beginEditGesture()
        stateFlow.update { it.copy(step3Temperature = v.coerceIn(-1.0f, 1.0f)) }
        scheduleEditorPreviewUpdate()
    }

    fun setStep3Tint(v: Float) {
        beginEditGesture()
        stateFlow.update { it.copy(step3Tint = v.coerceIn(-1.0f, 1.0f)) }
        scheduleEditorPreviewUpdate()
    }

    fun setStep3Vibrance(v: Float) {
        beginEditGesture()
        stateFlow.update { it.copy(step3Vibrance = v.coerceIn(-1.0f, 1.0f)) }
        scheduleEditorPreviewUpdate()
    }

    fun setStep3Saturation(v: Float) {
        beginEditGesture()
        stateFlow.update { it.copy(step3Saturation = v.coerceIn(-1.0f, 1.0f)) }
        scheduleEditorPreviewUpdate()
    }

    fun setStep3Clarity(v: Float) {
        beginEditGesture()
        stateFlow.update { it.copy(step3Clarity = v.coerceIn(0.0f, 1.0f)) }
        scheduleEditorPreviewUpdate()
    }

    fun setStep3Sharpen(v: Float) {
        beginEditGesture()
        stateFlow.update { it.copy(step3Sharpen = v.coerceIn(0.0f, 1.0f)) }
        scheduleEditorPreviewUpdate()
    }

    fun setStep3Grain(v: Float) {
        beginEditGesture()
        stateFlow.update { it.copy(step3Grain = v.coerceIn(0.0f, 1.0f)) }
        scheduleEditorPreviewUpdate()
    }

    // --- Reset Actions ---
    fun resetStep2Params() {
        pushUndoSnapshot()
        stateFlow.update {
            it.copy(
                step2Intensity = 1.0f,
                step2LumaLock = 0.0f,
                step2NeutralAxisLock = 0.0f,
                step2SkinToneLock = 0.0f,
                step2ExtremesRolloff = 0.0f,
                step2Spatial3d = 0.0f
            )
        }
        scheduleEditorPreviewUpdate()
    }

    fun resetStep3Params() {
        pushUndoSnapshot()
        stateFlow.update {
            it.copy(
                step3Exposure = 0.0f,
                step3Contrast = 0.0f,
                step3Highlights = 0.0f,
                step3Shadows = 0.0f,
                step3Temperature = 0.0f,
                step3Tint = 0.0f,
                step3Vibrance = 0.0f,
                step3Saturation = 0.0f,
                step3Clarity = 0.0f,
                step3Sharpen = 0.0f,
                step3Grain = 0.0f
            )
        }
        scheduleEditorPreviewUpdate()
    }

    fun applyAutoEdit() {
        val current = stateFlow.value
        // Use editorSourcePath as the single ground truth image to prevent cascading re-analysis
        val imagePath = current.editorSourcePath ?: current.editorPreviewPath ?: return

        scope.launch {
            stateFlow.update { it.copy(isComputingEdit = true, errorMessage = null) }
            val autoSettings = bridgeRepository.computeAutoSettings(imagePath)
            when (autoSettings) {
                is AutoSettingsResult.Success -> {
                    val currentLr = stateFlow.value.editorLightroomParams
                    val updatedBasic = currentLr.basic.copy(
                        exposure = autoSettings.exposure.coerceIn(-5.0f, 5.0f),
                        contrast = autoSettings.contrast.coerceIn(-100.0f, 100.0f),
                        highlights = autoSettings.highlights.coerceIn(-100.0f, 100.0f),
                        shadows = autoSettings.shadows.coerceIn(-100.0f, 100.0f),
                        whites = autoSettings.whites.coerceIn(-100.0f, 100.0f),
                        blacks = autoSettings.blacks.coerceIn(-100.0f, 100.0f),
                        vibrance = autoSettings.vibrance.coerceIn(-100.0f, 100.0f),
                        saturation = autoSettings.saturation.coerceIn(-100.0f, 100.0f)
                    )
                    val updatedLr = currentLr.copy(basic = updatedBasic, isBasicEnabled = true)

                    // Idempotence: if already active with identical settings, do not push duplicate undo snapshot
                    if (stateFlow.value.isAutoEditActive && stateFlow.value.editorLightroomParams == updatedLr) {
                        stateFlow.update { it.copy(isComputingEdit = false) }
                        return@launch
                    }

                    pushUndoSnapshot()
                    stateFlow.update {
                        it.copy(
                            isComputingEdit = false,
                            isAutoEditActive = true,
                            // editorLightroomParams.basic is the SINGLE source of truth (do not duplicate into legacy step3* fields)
                            editorLightroomParams = updatedLr,
                            userMessage = UiText.Resource(
                                R.string.msg_auto_edit_applied,
                                listOf(updatedBasic.exposure, updatedBasic.contrast, updatedBasic.shadows)
                            )
                        )
                    }
                    scheduleEditorPreviewUpdate()
                }
                is AutoSettingsResult.Error -> {
                    stateFlow.update {
                        it.copy(
                            isComputingEdit = false,
                            errorMessage = autoSettings.error.uiText
                        )
                    }
                }
            }
        }
    }

    fun copySettings() {
        val current = stateFlow.value.editorLightroomParams
        EditorClipboardHolder.copy(current)
        stateFlow.update {
            it.copy(
                hasCopiedSettings = true,
                userMessage = UiText.Resource(R.string.msg_settings_copied)
            )
        }
    }

    fun pasteSettings() {
        val pasted = EditorClipboardHolder.paste() ?: return
        pushUndoSnapshot()
        stateFlow.update {
            it.copy(
                editorLightroomParams = pasted,
                userMessage = UiText.Resource(R.string.msg_settings_pasted)
            )
        }
        scheduleEditorPreviewUpdate()
    }

    fun resetEditingParameters() {
        pushUndoSnapshot()
        stateFlow.update {
            it.copy(
                isAutoEditActive = false,
                step2Intensity = 1.0f,
                step2LumaLock = 0.0f,
                step2NeutralAxisLock = 0.0f,
                step2SkinToneLock = 0.0f,
                step2ExtremesRolloff = 0.0f,
                step2Spatial3d = 0.0f,
                step3Exposure = 0.0f,
                step3Contrast = 0.0f,
                step3Highlights = 0.0f,
                step3Shadows = 0.0f,
                step3Temperature = 0.0f,
                step3Tint = 0.0f,
                step3Vibrance = 0.0f,
                step3Saturation = 0.0f,
                step3Clarity = 0.0f,
                step3Sharpen = 0.0f,
                step3Grain = 0.0f
            )
        }
        scheduleEditorPreviewUpdate()
    }

    private fun effectiveRenderParams(state: StealZaLutUiState): EffectiveEditorRenderParams =
        EditorMuteFilter.apply(
            lightroomParams = state.editorLightroomParams,
            cropRegion = state.editorCropRegion,
            customLutPath = state.editorCustomLutPath,
            mutedToolIds = state.mutedToolIds,
            step3Exposure = state.step3Exposure,
            step3Contrast = state.step3Contrast,
            step3Highlights = state.step3Highlights,
            step3Shadows = state.step3Shadows,
            step3Temperature = state.step3Temperature,
            step3Tint = state.step3Tint,
            step3Vibrance = state.step3Vibrance,
            step3Saturation = state.step3Saturation,
            step3Clarity = state.step3Clarity,
            step3Sharpen = state.step3Sharpen,
            step3Grain = state.step3Grain
        )

    fun applyReEditedLut(cubePath: String, lutName: String, intensity: Float) {
        commitCurrentStateToUndo()
        stateFlow.update { state ->
            state.copy(
                editorCustomLutPath = cubePath,
                editorCustomLutName = lutName,
                step2Intensity = intensity.coerceIn(0.0f, 1.0f),
                mutedToolIds = (state.mutedToolIds - EditorToolPole.PRESETS).toPersistentSet()
            )
        }
        scheduleEditorPreviewUpdate()
    }

    fun resetAllEditorParams() {
        commitCurrentStateToUndo()
        stateFlow.update {
            it.copy(
                editorCustomLutPath = null,
                editorCustomLutName = null,
                selectedEditingPreset = null,
                mutedToolIds = persistentSetOf(),
                editorCropSubTab = 0,
                step2Intensity = 1.0f,
                step2LumaLock = 0.0f,
                step2NeutralAxisLock = 0.0f,
                step2SkinToneLock = 0.0f,
                step2ExtremesRolloff = 0.0f,
                step2Spatial3d = 0.0f,
                step3Exposure = 0.0f,
                step3Contrast = 0.0f,
                step3Highlights = 0.0f,
                step3Shadows = 0.0f,
                step3Temperature = 0.0f,
                step3Tint = 0.0f,
                step3Vibrance = 0.0f,
                step3Saturation = 0.0f,
                step3Clarity = 0.0f,
                step3Sharpen = 0.0f,
                step3Grain = 0.0f,
                editorLightroomParams = LightroomDevelopModel(),
                editorCropRegion = CropRegion()
            )
        }
        scheduleEditorPreviewUpdate()
    }

    fun scheduleEditorPreviewUpdate() {
        val state = stateFlow.value
        val src = state.editorSourcePath ?: return
        val eff = effectiveRenderParams(state)
        val effectiveCrop = if (state.editorActiveTool == EditorToolPole.CROP && state.editorCropSubTab == 0) {
            CropRegion()
        } else {
            eff.cropRegion
        }
        val req = StandaloneEditorDebounceRequest(
            srcPath = src,
            intensity = state.step2Intensity,
            lumaLock = state.step2LumaLock,
            neutralAxisLock = state.step2NeutralAxisLock,
            skinToneLock = state.step2SkinToneLock,
            extremesRolloff = state.step2ExtremesRolloff,
            spatial3d = state.step2Spatial3d,
            exposure = eff.step3Exposure,
            contrast = eff.step3Contrast,
            highlights = eff.step3Highlights,
            shadows = eff.step3Shadows,
            temperature = eff.step3Temperature,
            tint = eff.step3Tint,
            vibrance = eff.step3Vibrance,
            saturation = eff.step3Saturation,
            clarity = eff.step3Clarity,
            sharpen = eff.step3Sharpen,
            grain = eff.step3Grain,
            customLutPath = eff.customLutPath,
            lightroomParams = eff.lightroomParams,
            cropRegion = effectiveCrop
        )
        editorDebounceFlow.tryEmit(req)
    }

    private suspend fun computeStandaloneEditorPreview(req: StandaloneEditorDebounceRequest, reqId: Long): Long? {
        if (!req.requiresImageProcessing && stateFlow.value.editorSourceBitmap != null) {
            stateFlow.update {
                it.copy(
                    editorPreviewBitmap = it.editorSourceBitmap,
                    editorPreviewPath = req.srcPath,
                    editorExecutionTimeMs = null,
                    isEditorProcessing = false,
                    editorCommittedSnapshot = req.toSnapshot(it.editorCustomLutName)
                )
            }
            return null
        }

        stateFlow.update { it.copy(isEditorProcessing = true) }
        val res = bridgeRepository.generateEditorPreview(
            srcPath = req.srcPath,
            lutSize = stateFlow.value.lutSize,
            intensity = req.intensity,
            lumaLock = req.lumaLock,
            neutralAxisLock = req.neutralAxisLock,
            skinToneLock = req.skinToneLock,
            extremesRolloff = req.extremesRolloff,
            spatial3d = req.spatial3d,
            exposure = req.exposure,
            contrast = req.contrast,
            highlights = req.highlights,
            shadows = req.shadows,
            temperature = req.temperature,
            tint = req.tint,
            vibrance = req.vibrance,
            saturation = req.saturation,
            clarity = req.clarity,
            sharpen = req.sharpen,
            grain = req.grain,
            customLutPath = req.customLutPath,
            lightroomParams = req.lightroomParams,
            cropRegion = req.cropRegion
        )

        // Drop stale results if a newer request already completed
        if (reqId < throttler.latestCompletedRequestId) {
            return null
        }

        when (res) {
            is PreviewResult.Success -> {
                val bitmap = withContext(Dispatchers.IO) {
                    decodeSampledBitmap(res.previewPath, 1080)
                }
                stateFlow.update {
                    it.copy(
                        editorSourceBitmap = it.editorSourceBitmap ?: bitmap,
                        editorPreviewBitmap = bitmap,
                        editorPreviewPath = res.previewPath,
                        editorExecutionTimeMs = res.executionTimeMs,
                        isEditorProcessing = false,
                        // Delta GPU = P_n - P_k: setting committed snapshot to P_k ensures seamless GPU transition
                        editorCommittedSnapshot = req.toSnapshot(it.editorCustomLutName)
                    )
                }
                triggerAutoSave()
                return (res.executionTimeMs).toLong()
            }
            is PreviewResult.Error -> {
                stateFlow.update {
                    it.copy(
                        isEditorProcessing = false,
                        errorMessage = if (res.customMessage != null) UiText.DynamicString(res.customMessage) else res.error.uiText
                    )
                }
                return null
            }
        }
    }

    fun exportEditorCube(onSuccess: (String) -> Unit) {
        val state = stateFlow.value
        if (state.isEditorExportingCube) return
        val src = state.editorSourcePath ?: return
        val eff = effectiveRenderParams(state)
        scope.launch {
            stateFlow.update { it.copy(isEditorExportingCube = true, errorMessage = null) }
            val res = bridgeRepository.exportEditorCube(
                srcPath = src,
                lutSize = state.lutSize,
                intensity = state.step2Intensity,
                lumaLock = state.step2LumaLock,
                neutralAxisLock = state.step2NeutralAxisLock,
                skinToneLock = state.step2SkinToneLock,
                extremesRolloff = state.step2ExtremesRolloff,
                spatial3d = state.step2Spatial3d,
                exposure = eff.step3Exposure,
                contrast = eff.step3Contrast,
                highlights = eff.step3Highlights,
                shadows = eff.step3Shadows,
                temperature = eff.step3Temperature,
                tint = eff.step3Tint,
                vibrance = eff.step3Vibrance,
                saturation = eff.step3Saturation,
                customLutPath = eff.customLutPath,
                lightroomParams = eff.lightroomParams,
                colorSpaceKey = state.settings.exportColorSpace
            )

            when (res) {
                is CubeExportResult.Success -> {
                    val target = File(res.cubePath)
                    if (!target.exists() || !target.isFile || target.length() <= 0L) {
                        stateFlow.update {
                            it.copy(
                                isEditorExportingCube = false,
                                errorMessage = UiText.Resource(R.string.err_export_io, listOf("Fichier .cube généré vide ou introuvable"))
                            )
                        }
                    } else {
                        val fileName = target.name
                        stateFlow.update {
                            it.copy(
                                isEditorExportingCube = false,
                                exportedCubePath = target.canonicalPath,
                                pendingExport = PendingExport(
                                    sourcePath = target.canonicalPath,
                                    suggestedFileName = fileName,
                                    exportType = ExportType.CUBE_LUT
                                )
                            )
                        }
                        onSuccess(target.canonicalPath)
                    }
                }
                is CubeExportResult.Error -> {
                    stateFlow.update {
                        it.copy(
                            isEditorExportingCube = false,
                            errorMessage = res.error.uiText
                        )
                    }
                }
            }
        }
    }

    fun exportEditorImage(
        format: String? = null,
        quality: Int? = null,
        maxDim: Int? = null,
        onSavedImageRecorded: () -> Unit
    ) {
        val state = stateFlow.value
        if (state.isEditorExportingImage) return
        val src = state.editorSourcePath ?: return
        val eff = effectiveRenderParams(state)
        val effFormat = format ?: state.settings.exportFormat
        val effQuality = quality ?: state.settings.exportQuality
        val effMaxDim = maxDim ?: state.settings.maxExportDim
        scope.launch {
            stateFlow.update { it.copy(isEditorExportingImage = true, errorMessage = null) }
            val res = bridgeRepository.exportEditorImage(
                srcPath = src,
                maxExportDim = effMaxDim,
                format = effFormat,
                quality = effQuality,
                lutSize = state.lutSize,
                intensity = state.step2Intensity,
                lumaLock = state.step2LumaLock,
                neutralAxisLock = state.step2NeutralAxisLock,
                skinToneLock = state.step2SkinToneLock,
                extremesRolloff = state.step2ExtremesRolloff,
                spatial3d = state.step2Spatial3d,
                exposure = eff.step3Exposure,
                contrast = eff.step3Contrast,
                highlights = eff.step3Highlights,
                shadows = eff.step3Shadows,
                temperature = eff.step3Temperature,
                tint = eff.step3Tint,
                vibrance = eff.step3Vibrance,
                saturation = eff.step3Saturation,
                clarity = eff.step3Clarity,
                sharpen = eff.step3Sharpen,
                grain = eff.step3Grain,
                customLutPath = eff.customLutPath,
                lightroomParams = eff.lightroomParams,
                cropRegion = eff.cropRegion
            )

            when (res) {
                is ImageExportResult.Success -> {
                    val displayName = "StealZaLUT_Editor_${System.currentTimeMillis()}.${if (effFormat.equals("PNG", true)) "png" else "jpg"}"
                    val mediaStoreResult = bridgeRepository.saveImageToMediaStore(
                        imagePath = res.imagePath,
                        displayName = displayName,
                        mimeType = if (effFormat.equals("PNG", true)) "image/png" else "image/jpeg"
                    )

                    mediaStoreResult.fold(
                        onSuccess = {
                            savedImageRepository.recordGradedImage(
                                sourceFilePath = res.imagePath,
                                width = res.width,
                                height = res.height,
                                themeName = stateFlow.value.editorCustomLutName ?: "Édition Personnalisée",
                                method = "3-stage-pipeline",
                                intensity = stateFlow.value.step2Intensity,
                                referenceImagePath = eff.customLutPath,
                                paletteHexes = emptyList()
                            )
                            onSavedImageRecorded()
                            stateFlow.update {
                                it.copy(
                                    isEditorExportingImage = false,
                                    userMessage = if (res.wasReducedForMemory) {
                                        UiText.Resource(
                                            R.string.msg_export_reduced,
                                            listOf(maxOf(res.width, res.height))
                                        )
                                    } else {
                                        UiText.Resource(R.string.msg_photo_saved)
                                    }
                                )
                            }
                        },
                        onFailure = { error ->
                            stateFlow.update {
                                it.copy(
                                    isEditorExportingImage = false,
                                    errorMessage = UiText.Resource(R.string.err_mediastore, listOf(error.localizedMessage ?: ""))
                                )
                            }
                        }
                    )
                }
                is ImageExportResult.Error -> {
                    stateFlow.update {
                        it.copy(
                            isEditorExportingImage = false,
                            errorMessage = res.error.uiText
                        )
                    }
                }
            }
        }
    }

    fun closeEditorPhoto() {
        val payload = captureProjectSavePayload()
        autoSaveJob?.cancel()
        undoStack.clear()
        redoStack.clear()
        gestureStartSnapshot = null
        gestureDebounceJob?.cancel()
        gestureDebounceJob = null
        updateUndoRedoState()
        stateFlow.update {
            it.copy(
                currentProjectId = null,
                editorSourceUri = null,
                editorSourcePath = null,
                editorSourceBitmap = null,
                editorPreviewBitmap = null,
                editorPreviewPath = null,
                editorCustomLutPath = null,
                editorCustomLutName = null,
                selectedEditingPreset = null,
                mutedToolIds = persistentSetOf(),
                editorActiveTool = EditorToolPole.LIGHT,
                editorCropSubTab = 0,
                editorLightroomParams = LightroomDevelopModel(),
                editorCropRegion = CropRegion()
            )
        }
        if (payload != null) {
            scope.launch {
                performSaveCurrentProject(payload)
            }
        } else {
            loadProjects()
        }
    }
}
