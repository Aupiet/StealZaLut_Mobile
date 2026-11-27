package com.stealzalut.mobile.ui.screens.editor

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.tooling.preview.Preview
import com.stealzalut.mobile.data.cache.RecentSourcePhoto
import com.stealzalut.mobile.data.model.BasicAdjustmentsModel
import com.stealzalut.mobile.data.model.ColorMixerModel
import com.stealzalut.mobile.data.model.CropRegion
import com.stealzalut.mobile.data.model.EditorParamsSnapshot
import com.stealzalut.mobile.data.model.EditorProject
import com.stealzalut.mobile.data.model.LightroomDevelopModel
import com.stealzalut.mobile.ui.screens.StandaloneEditorContent
import com.stealzalut.mobile.ui.theme.AppThemes
import com.stealzalut.mobile.ui.theme.StealZaLut_MobileTheme
import com.stealzalut.mobile.ui.viewmodel.StealZaLutUiState
import com.stealzalut.mobile.ui.viewmodel.delegate.EditorToolPole
import kotlinx.collections.immutable.persistentListOf

private fun createSamplePreviewBitmap(
    width: Int = 360,
    height: Int = 240,
    startColor: Int = -0xE5A93C,
    endColor: Int = -0xD78246
): Bitmap {
    val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    val paint = Paint().apply {
        shader = LinearGradient(
            0f,
            0f,
            width.toFloat(),
            height.toFloat(),
            intArrayOf(startColor, -0xBE7B56, endColor),
            null,
            Shader.TileMode.CLAMP
        )
    }
    canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
    return bmp
}

@Preview(showBackground = true, widthDp = 360, heightDp = 800)
@Composable
fun EditorV10LandingPreview() {
    val thumbA = remember { createSamplePreviewBitmap(160, 160, -0xC86B32, -0xE6B89C) }
    val thumbB = remember { createSamplePreviewBitmap(160, 160, -0xD78246, -0x99582A) }
    val recents = remember {
        listOf(
            RecentSourcePhoto("r1", "Portrait.dng", "", null, null, 1L),
            RecentSourcePhoto("r2", "Dusk_RAW", "", null, null, 2L),
            RecentSourcePhoto("r3", "Neon_04", "", null, null, 3L)
        )
    }
    val projects = remember {
        persistentListOf(
            EditorProject(
                id = "p1",
                name = "Kodak Gold Dusk",
                updatedAt = System.currentTimeMillis() - 12 * 60_000L,
                sourceImagePath = ""
            ),
            EditorProject(
                id = "p2",
                name = "Tokyo Neon 35mm",
                updatedAt = System.currentTimeMillis() - 3 * 3_600_000L,
                sourceImagePath = ""
            ),
            EditorProject(
                id = "p3",
                name = "Studio Editorial",
                updatedAt = System.currentTimeMillis() - 9 * 3_600_000L,
                sourceImagePath = ""
            ),
            EditorProject(
                id = "p4",
                name = "Alpine Dawn",
                updatedAt = System.currentTimeMillis() - 2 * 86_400_000L,
                sourceImagePath = ""
            )
        )
    }
    StealZaLut_MobileTheme(themeId = AppThemes.DEFAULT_THEME_ID) {
        StandaloneEditorContent(
            uiState = StealZaLutUiState(editorProjects = projects),
            recentPhotos = recents,
            onSelectImage = {},
            onSelectRawDng = {},
            onOpenRecentPhoto = {},
            onOpenProject = {},
            onRenameProject = { _, _ -> },
            onDuplicateProject = {},
            onDeleteProject = {},
            onUndo = {},
            onRedo = {},
            onAutoEdit = {},
            onOpenExport = {},
            onReEditLutInStudio = {},
            onToggleHistogram = {},
            onCopySettings = {},
            onPasteSettings = {},
            onSelectTool = {},
            onSelectCropSubTab = {},
            onToggleToolMuted = {},
            onResetPole = {},
            onUpdateCropRegion = {},
            onCropFinished = {},
            onUpdateBasic = {},
            onUpdateToneCurve = {},
            onUpdateColorMixer = {},
            onUpdateColorGrading = {},
            onUpdateDetail = {},
            onUpdateLensBlur = {},
            onUpdateEffects = {},
            onUpdateCalibration = {},
            onUpdateTransform = {},
            onUpdateLensCorrections = {},
            onImportLut = {},
            onClearLut = {},
            onApplyPreset = {},
            onDeletePreset = {},
            previewRecentBitmaps = mapOf("r1" to thumbA, "r2" to thumbB, "r3" to thumbA),
            previewProjectBitmaps = mapOf("p1" to thumbA, "p2" to thumbB, "p3" to thumbB, "p4" to thumbA)
        )
    }
}

@Preview(showBackground = true, widthDp = 360, heightDp = 800)
@Composable
fun EditorV10DarkroomLightPreview() {
    val photo = remember { createSamplePreviewBitmap(360, 270) }
    val lr = remember {
        LightroomDevelopModel(
            basic = BasicAdjustmentsModel(
                exposure = 0.65f,
                contrast = 18f,
                highlights = -24f,
                shadows = 22f
            )
        )
    }
    StealZaLut_MobileTheme(themeId = AppThemes.DEFAULT_THEME_ID) {
        StandaloneEditorContent(
            uiState = StealZaLutUiState(
                editorSourceBitmap = photo,
                editorPreviewBitmap = photo,
                editorCustomLutName = "Portra 400",
                step2Intensity = 0.85f,
                canUndo = true,
                editorActiveTool = EditorToolPole.LIGHT,
                editorLightroomParams = lr,
                editorCommittedSnapshot = EditorParamsSnapshot(lightroomParams = lr)
            ),
            recentPhotos = emptyList(),
            onSelectImage = {},
            onSelectRawDng = {},
            onOpenRecentPhoto = {},
            onOpenProject = {},
            onRenameProject = { _, _ -> },
            onDuplicateProject = {},
            onDeleteProject = {},
            onUndo = {},
            onRedo = {},
            onAutoEdit = {},
            onOpenExport = {},
            onReEditLutInStudio = {},
            onToggleHistogram = {},
            onCopySettings = {},
            onPasteSettings = {},
            onSelectTool = {},
            onSelectCropSubTab = {},
            onToggleToolMuted = {},
            onResetPole = {},
            onUpdateCropRegion = {},
            onCropFinished = {},
            onUpdateBasic = {},
            onUpdateToneCurve = {},
            onUpdateColorMixer = {},
            onUpdateColorGrading = {},
            onUpdateDetail = {},
            onUpdateLensBlur = {},
            onUpdateEffects = {},
            onUpdateCalibration = {},
            onUpdateTransform = {},
            onUpdateLensCorrections = {},
            onImportLut = {},
            onClearLut = {},
            onApplyPreset = {},
            onDeletePreset = {}
        )
    }
}

@Preview(showBackground = true, widthDp = 360, heightDp = 800)
@Composable
fun EditorV10ColorHslPreview() {
    val photo = remember { createSamplePreviewBitmap(360, 270) }
    val lr = remember {
        LightroomDevelopModel(
            colorMixer = ColorMixerModel(
                hueAqua = -18f,
                satAqua = 28f,
                lumAqua = 12f
            )
        )
    }
    StealZaLut_MobileTheme(themeId = AppThemes.DEFAULT_THEME_ID) {
        StandaloneEditorContent(
            uiState = StealZaLutUiState(
                editorSourceBitmap = photo,
                editorPreviewBitmap = photo,
                editorCustomLutName = "Portra 400",
                step2Intensity = 0.85f,
                canUndo = true,
                editorActiveTool = EditorToolPole.COLOR,
                editorLightroomParams = lr,
                editorCommittedSnapshot = EditorParamsSnapshot(lightroomParams = lr)
            ),
            recentPhotos = emptyList(),
            onSelectImage = {},
            onSelectRawDng = {},
            onOpenRecentPhoto = {},
            onOpenProject = {},
            onRenameProject = { _, _ -> },
            onDuplicateProject = {},
            onDeleteProject = {},
            onUndo = {},
            onRedo = {},
            onAutoEdit = {},
            onOpenExport = {},
            onReEditLutInStudio = {},
            onToggleHistogram = {},
            onCopySettings = {},
            onPasteSettings = {},
            onSelectTool = {},
            onSelectCropSubTab = {},
            onToggleToolMuted = {},
            onResetPole = {},
            onUpdateCropRegion = {},
            onCropFinished = {},
            onUpdateBasic = {},
            onUpdateToneCurve = {},
            onUpdateColorMixer = {},
            onUpdateColorGrading = {},
            onUpdateDetail = {},
            onUpdateLensBlur = {},
            onUpdateEffects = {},
            onUpdateCalibration = {},
            onUpdateTransform = {},
            onUpdateLensCorrections = {},
            onImportLut = {},
            onClearLut = {},
            onApplyPreset = {},
            onDeletePreset = {},
            initialSubTabs = mapOf(EditorToolPole.COLOR to 1)
        )
    }
}

@Preview(showBackground = true, widthDp = 360, heightDp = 800)
@Composable
fun EditorV10CropPreview() {
    val photo = remember { createSamplePreviewBitmap(360, 270) }
    StealZaLut_MobileTheme(themeId = AppThemes.DEFAULT_THEME_ID) {
        StandaloneEditorContent(
            uiState = StealZaLutUiState(
                editorSourceBitmap = photo,
                editorPreviewBitmap = photo,
                editorActiveTool = EditorToolPole.CROP,
                editorCropSubTab = 0,
                editorCropRegion = CropRegion(
                    left = 0.08f,
                    top = 0.1f,
                    right = 0.92f,
                    bottom = 0.9f,
                    angle = 2.5f
                )
            ),
            recentPhotos = emptyList(),
            onSelectImage = {},
            onSelectRawDng = {},
            onOpenRecentPhoto = {},
            onOpenProject = {},
            onRenameProject = { _, _ -> },
            onDuplicateProject = {},
            onDeleteProject = {},
            onUndo = {},
            onRedo = {},
            onAutoEdit = {},
            onOpenExport = {},
            onReEditLutInStudio = {},
            onToggleHistogram = {},
            onCopySettings = {},
            onPasteSettings = {},
            onSelectTool = {},
            onSelectCropSubTab = {},
            onToggleToolMuted = {},
            onResetPole = {},
            onUpdateCropRegion = {},
            onCropFinished = {},
            onUpdateBasic = {},
            onUpdateToneCurve = {},
            onUpdateColorMixer = {},
            onUpdateColorGrading = {},
            onUpdateDetail = {},
            onUpdateLensBlur = {},
            onUpdateEffects = {},
            onUpdateCalibration = {},
            onUpdateTransform = {},
            onUpdateLensCorrections = {},
            onImportLut = {},
            onClearLut = {},
            onApplyPreset = {},
            onDeletePreset = {}
        )
    }
}
