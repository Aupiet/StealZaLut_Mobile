package com.stealzalut.mobile.ui.viewmodel.delegate

import com.stealzalut.mobile.data.model.BasicAdjustmentsModel
import com.stealzalut.mobile.data.model.CalibrationModel
import com.stealzalut.mobile.data.model.ColorGradingModel
import com.stealzalut.mobile.data.model.ColorMixerModel
import com.stealzalut.mobile.data.model.CropRegion
import com.stealzalut.mobile.data.model.DetailModel
import com.stealzalut.mobile.data.model.EditPreset
import com.stealzalut.mobile.data.model.EffectsModel
import com.stealzalut.mobile.data.model.LensBlurModel
import com.stealzalut.mobile.data.model.LensCorrectionsModel
import com.stealzalut.mobile.data.model.LightroomDevelopModel
import com.stealzalut.mobile.data.model.ToneCurveModel
import com.stealzalut.mobile.data.model.TransformModel
import kotlin.math.abs

/**
 * Six-pole consolidation for the V10 Editor bottom toolbar.
 */
object EditorToolPole {
    const val LIGHT = 0
    const val COLOR = 1
    const val EFFECTS = 2
    const val DETAIL = 3
    const val CROP = 4
    const val PRESETS = 5
}

/**
 * Effective render parameters after applying lossless per-pole bypass ([mutedToolIds]).
 */
data class EffectiveEditorRenderParams(
    val lightroomParams: LightroomDevelopModel,
    val cropRegion: CropRegion,
    val customLutPath: String?,
    val step3Exposure: Float,
    val step3Contrast: Float,
    val step3Highlights: Float,
    val step3Shadows: Float,
    val step3Temperature: Float,
    val step3Tint: Float,
    val step3Vibrance: Float,
    val step3Saturation: Float,
    val step3Clarity: Float,
    val step3Sharpen: Float,
    val step3Grain: Float
)

/**
 * Pure lossless mute filter and modification-dot calculator for the 6-pole V10 Editor.
 */
object EditorMuteFilter {

    fun apply(
        lightroomParams: LightroomDevelopModel,
        cropRegion: CropRegion,
        customLutPath: String?,
        mutedToolIds: Set<Int>,
        step3Exposure: Float = 0f,
        step3Contrast: Float = 0f,
        step3Highlights: Float = 0f,
        step3Shadows: Float = 0f,
        step3Temperature: Float = 0f,
        step3Tint: Float = 0f,
        step3Vibrance: Float = 0f,
        step3Saturation: Float = 0f,
        step3Clarity: Float = 0f,
        step3Sharpen: Float = 0f,
        step3Grain: Float = 0f
    ): EffectiveEditorRenderParams {
        val muteLight = EditorToolPole.LIGHT in mutedToolIds
        val muteColor = EditorToolPole.COLOR in mutedToolIds
        val muteEffects = EditorToolPole.EFFECTS in mutedToolIds
        val muteDetail = EditorToolPole.DETAIL in mutedToolIds
        val muteCrop = EditorToolPole.CROP in mutedToolIds
        val mutePresets = EditorToolPole.PRESETS in mutedToolIds

        val baseBasic = lightroomParams.basic
        val filteredBasic = baseBasic.copy(
            exposure = if (muteLight) 0f else baseBasic.exposure,
            contrast = if (muteLight) 0f else baseBasic.contrast,
            highlights = if (muteLight) 0f else baseBasic.highlights,
            shadows = if (muteLight) 0f else baseBasic.shadows,
            whites = if (muteLight) 0f else baseBasic.whites,
            blacks = if (muteLight) 0f else baseBasic.blacks,
            temp = if (muteColor) 0f else baseBasic.temp,
            tint = if (muteColor) 0f else baseBasic.tint,
            vibrance = if (muteColor) 0f else baseBasic.vibrance,
            saturation = if (muteColor) 0f else baseBasic.saturation,
            texture = if (muteEffects) 0f else baseBasic.texture,
            clarity = if (muteEffects) 0f else baseBasic.clarity,
            dehaze = if (muteEffects) 0f else baseBasic.dehaze
        )

        val filteredLr = lightroomParams.copy(
            basic = filteredBasic,
            isToneCurveEnabled = lightroomParams.isToneCurveEnabled && !muteLight,
            isColorMixerEnabled = lightroomParams.isColorMixerEnabled && !muteColor,
            isColorGradingEnabled = lightroomParams.isColorGradingEnabled && !muteColor,
            isCalibrationEnabled = lightroomParams.isCalibrationEnabled && !muteColor,
            isEffectsEnabled = lightroomParams.isEffectsEnabled && !muteEffects,
            isDetailEnabled = lightroomParams.isDetailEnabled && !muteDetail,
            isLensBlurEnabled = lightroomParams.isLensBlurEnabled && !muteDetail,
            isTransformEnabled = lightroomParams.isTransformEnabled && !muteCrop,
            isLensCorrectionsEnabled = lightroomParams.isLensCorrectionsEnabled && !muteCrop
        )

        return EffectiveEditorRenderParams(
            lightroomParams = filteredLr,
            cropRegion = if (muteCrop) CropRegion() else cropRegion,
            customLutPath = if (mutePresets) null else customLutPath,
            step3Exposure = if (muteLight) 0f else step3Exposure,
            step3Contrast = if (muteLight) 0f else step3Contrast,
            step3Highlights = if (muteLight) 0f else step3Highlights,
            step3Shadows = if (muteLight) 0f else step3Shadows,
            step3Temperature = if (muteColor) 0f else step3Temperature,
            step3Tint = if (muteColor) 0f else step3Tint,
            step3Vibrance = if (muteColor) 0f else step3Vibrance,
            step3Saturation = if (muteColor) 0f else step3Saturation,
            step3Clarity = if (muteEffects) 0f else step3Clarity,
            step3Sharpen = if (muteDetail) 0f else step3Sharpen,
            step3Grain = if (muteEffects) 0f else step3Grain
        )
    }

    fun hasLightModifications(lr: LightroomDevelopModel): Boolean {
        val b = lr.basic
        val basicLightChanged = abs(b.exposure) > 0.001f ||
            abs(b.contrast) > 0.001f ||
            abs(b.highlights) > 0.001f ||
            abs(b.shadows) > 0.001f ||
            abs(b.whites) > 0.001f ||
            abs(b.blacks) > 0.001f
        return basicLightChanged || lr.toneCurve != ToneCurveModel()
    }

    fun hasColorModifications(lr: LightroomDevelopModel): Boolean {
        val b = lr.basic
        val basicColorChanged = abs(b.temp) > 0.001f ||
            abs(b.tint) > 0.001f ||
            abs(b.vibrance) > 0.001f ||
            abs(b.saturation) > 0.001f
        return basicColorChanged ||
            lr.colorMixer != ColorMixerModel() ||
            lr.colorGrading != ColorGradingModel() ||
            lr.calibration != CalibrationModel()
    }

    fun hasEffectsModifications(lr: LightroomDevelopModel): Boolean {
        val b = lr.basic
        val presenceChanged = abs(b.texture) > 0.001f ||
            abs(b.clarity) > 0.001f ||
            abs(b.dehaze) > 0.001f
        return presenceChanged || lr.effects != EffectsModel()
    }

    fun hasDetailModifications(lr: LightroomDevelopModel): Boolean =
        lr.detail != DetailModel() || lr.lensBlur != LensBlurModel()

    fun hasCropModifications(lr: LightroomDevelopModel, crop: CropRegion): Boolean =
        crop.hasCrop ||
            lr.transform != TransformModel() ||
            lr.lensCorrections != LensCorrectionsModel()

    fun hasPresetsModifications(customLutPath: String?, selectedPreset: EditPreset?): Boolean =
        !customLutPath.isNullOrBlank() || selectedPreset != null

    fun computeModifiedPoles(
        lr: LightroomDevelopModel,
        crop: CropRegion,
        customLutPath: String?,
        selectedPreset: EditPreset?
    ): Set<Int> = buildSet {
        if (hasLightModifications(lr)) add(EditorToolPole.LIGHT)
        if (hasColorModifications(lr)) add(EditorToolPole.COLOR)
        if (hasEffectsModifications(lr)) add(EditorToolPole.EFFECTS)
        if (hasDetailModifications(lr)) add(EditorToolPole.DETAIL)
        if (hasCropModifications(lr, crop)) add(EditorToolPole.CROP)
        if (hasPresetsModifications(customLutPath, selectedPreset)) add(EditorToolPole.PRESETS)
    }

    fun resetBasicLight(basic: BasicAdjustmentsModel): BasicAdjustmentsModel =
        basic.copy(exposure = 0f, contrast = 0f, highlights = 0f, shadows = 0f, whites = 0f, blacks = 0f)

    fun resetBasicColor(basic: BasicAdjustmentsModel): BasicAdjustmentsModel =
        basic.copy(temp = 0f, tint = 0f, vibrance = 0f, saturation = 0f)

    fun resetBasicEffects(basic: BasicAdjustmentsModel): BasicAdjustmentsModel =
        basic.copy(texture = 0f, clarity = 0f, dehaze = 0f)
}
