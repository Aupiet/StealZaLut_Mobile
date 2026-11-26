package com.stealzalut.mobile.ui.viewmodel.delegate

import com.stealzalut.mobile.data.model.BasicAdjustmentsModel
import com.stealzalut.mobile.data.model.CalibrationModel
import com.stealzalut.mobile.data.model.ColorGradingModel
import com.stealzalut.mobile.data.model.ColorMixerModel
import com.stealzalut.mobile.data.model.CropRegion
import com.stealzalut.mobile.data.model.DetailModel
import com.stealzalut.mobile.data.model.EffectsModel
import com.stealzalut.mobile.data.model.LensBlurModel
import com.stealzalut.mobile.data.model.LensCorrectionsModel
import com.stealzalut.mobile.data.model.LightroomDevelopModel
import com.stealzalut.mobile.data.model.ToneCurveModel
import com.stealzalut.mobile.data.model.TransformModel
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class EditorMuteFilterTest {

    private fun populatedLightroomModel(): LightroomDevelopModel = LightroomDevelopModel(
        basic = BasicAdjustmentsModel(
            exposure = 1.25f,
            contrast = 22f,
            highlights = -18f,
            shadows = 30f,
            whites = 10f,
            blacks = -12f,
            temp = 15f,
            tint = -8f,
            vibrance = 25f,
            saturation = 12f,
            texture = 18f,
            clarity = 20f,
            dehaze = 14f
        ),
        toneCurve = ToneCurveModel(highlights = 25f),
        colorMixer = ColorMixerModel(hueRed = 14f),
        colorGrading = ColorGradingModel(shadowHue = 210f, shadowSat = 35f),
        calibration = CalibrationModel(redHue = 10f),
        effects = EffectsModel(vignetteAmount = -28f, grainAmount = 32f),
        detail = DetailModel(sharpenAmount = 45f),
        lensBlur = LensBlurModel(enabled = true, blurAmount = 35f),
        transform = TransformModel(vertical = 12f),
        lensCorrections = LensCorrectionsModel(distortion = -10f)
    )

    @Test
    fun `muting LIGHT zeroes light adjustments while preserving color and effects`() {
        val lr = populatedLightroomModel()
        val crop = CropRegion(left = 0.1f, top = 0.1f, right = 0.9f, bottom = 0.9f, angle = 3f)

        val effective = EditorMuteFilter.apply(
            lightroomParams = lr,
            cropRegion = crop,
            customLutPath = "/tmp/film.cube",
            mutedToolIds = setOf(EditorToolPole.LIGHT)
        )

        assertEquals(0f, effective.lightroomParams.basic.exposure)
        assertEquals(0f, effective.lightroomParams.basic.contrast)
        assertEquals(0f, effective.lightroomParams.basic.highlights)
        assertEquals(0f, effective.lightroomParams.basic.shadows)
        assertEquals(0f, effective.lightroomParams.basic.whites)
        assertEquals(0f, effective.lightroomParams.basic.blacks)
        assertFalse(effective.lightroomParams.isToneCurveEnabled)

        // Color & Effects & LUT remain intact
        assertEquals(15f, effective.lightroomParams.basic.temp)
        assertEquals(20f, effective.lightroomParams.basic.clarity)
        assertTrue(effective.lightroomParams.isEffectsEnabled)
        assertEquals(crop, effective.cropRegion)
        assertEquals("/tmp/film.cube", effective.customLutPath)
    }

    @Test
    fun `muting COLOR EFFECTS DETAIL CROP PRESETS each isolate their own pole without mutating source`() {
        val lr = populatedLightroomModel()
        val crop = CropRegion(left = 0.15f, top = 0.2f, right = 0.85f, bottom = 0.8f)

        val mutedAll = EditorMuteFilter.apply(
            lightroomParams = lr,
            cropRegion = crop,
            customLutPath = "/tmp/film.cube",
            mutedToolIds = setOf(
                EditorToolPole.COLOR,
                EditorToolPole.EFFECTS,
                EditorToolPole.DETAIL,
                EditorToolPole.CROP,
                EditorToolPole.PRESETS
            )
        )

        assertEquals(1.25f, mutedAll.lightroomParams.basic.exposure)
        assertTrue(mutedAll.lightroomParams.isToneCurveEnabled)
        assertEquals(0f, mutedAll.lightroomParams.basic.temp)
        assertEquals(0f, mutedAll.lightroomParams.basic.clarity)
        assertFalse(mutedAll.lightroomParams.isColorMixerEnabled)
        assertFalse(mutedAll.lightroomParams.isColorGradingEnabled)
        assertFalse(mutedAll.lightroomParams.isCalibrationEnabled)
        assertFalse(mutedAll.lightroomParams.isEffectsEnabled)
        assertFalse(mutedAll.lightroomParams.isDetailEnabled)
        assertFalse(mutedAll.lightroomParams.isLensBlurEnabled)
        assertFalse(mutedAll.lightroomParams.isTransformEnabled)
        assertFalse(mutedAll.lightroomParams.isLensCorrectionsEnabled)
        assertEquals(CropRegion(), mutedAll.cropRegion)
        assertNull(mutedAll.customLutPath)

        // Unmuting restores exact original settings
        val restored = EditorMuteFilter.apply(
            lightroomParams = lr,
            cropRegion = crop,
            customLutPath = "/tmp/film.cube",
            mutedToolIds = emptySet()
        )
        assertEquals(lr, restored.lightroomParams)
        assertEquals(crop, restored.cropRegion)
        assertEquals("/tmp/film.cube", restored.customLutPath)
    }

    @Test
    fun `computeModifiedPoles detects active poles accurately`() {
        assertTrue(
            EditorMuteFilter.computeModifiedPoles(
                lr = LightroomDevelopModel(),
                crop = CropRegion(),
                customLutPath = null,
                selectedPreset = null
            ).isEmpty()
        )

        val modified = EditorMuteFilter.computeModifiedPoles(
            lr = populatedLightroomModel(),
            crop = CropRegion(left = 0.05f),
            customLutPath = "/tmp/cine.cube",
            selectedPreset = null
        )
        assertEquals(
            setOf(
                EditorToolPole.LIGHT,
                EditorToolPole.COLOR,
                EditorToolPole.EFFECTS,
                EditorToolPole.DETAIL,
                EditorToolPole.CROP,
                EditorToolPole.PRESETS
            ),
            modified
        )
    }
}
