package com.stealzalut.mobile.data.model

import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

/**
 * Serialization and Deserialization helpers for LightroomDevelopModel (JSON and Adobe XMP).
 */
object LightroomSerializer {

    private fun sanitizeFloat(v: Float): Double = if (v.isFinite()) v.toDouble() else 0.0

    fun toJson(model: LightroomDevelopModel, cropRegion: CropRegion? = null): String {
        val root = JSONObject()

        // Section bypass flags
        root.put("is_basic_enabled", model.isBasicEnabled)
        root.put("is_tone_curve_enabled", model.isToneCurveEnabled)
        root.put("is_color_mixer_enabled", model.isColorMixerEnabled)
        root.put("is_color_grading_enabled", model.isColorGradingEnabled)
        root.put("is_detail_enabled", model.isDetailEnabled)
        root.put("is_lens_corrections_enabled", model.isLensCorrectionsEnabled)
        root.put("is_transform_enabled", model.isTransformEnabled)
        root.put("is_lens_blur_enabled", model.isLensBlurEnabled)
        root.put("is_effects_enabled", model.isEffectsEnabled)
        root.put("is_calibration_enabled", model.isCalibrationEnabled)

        // 1. Basic
        val basic = JSONObject().apply {
            put("temp", sanitizeFloat(model.basic.temp))
            put("tint", sanitizeFloat(model.basic.tint))
            put("exposure", sanitizeFloat(model.basic.exposure))
            put("contrast", sanitizeFloat(model.basic.contrast))
            put("highlights", sanitizeFloat(model.basic.highlights))
            put("shadows", sanitizeFloat(model.basic.shadows))
            put("whites", sanitizeFloat(model.basic.whites))
            put("blacks", sanitizeFloat(model.basic.blacks))
            put("texture", sanitizeFloat(model.basic.texture))
            put("clarity", sanitizeFloat(model.basic.clarity))
            put("dehaze", sanitizeFloat(model.basic.dehaze))
            put("vibrance", sanitizeFloat(model.basic.vibrance))
            put("saturation", sanitizeFloat(model.basic.saturation))
        }
        root.put("basic", basic)

        // 2. Tone Curve
        val tc = JSONObject().apply {
            put("mode", model.toneCurve.mode)
            put("highlights", sanitizeFloat(model.toneCurve.highlights))
            put("lights", sanitizeFloat(model.toneCurve.lights))
            put("darks", sanitizeFloat(model.toneCurve.darks))
            put("shadows", sanitizeFloat(model.toneCurve.shadows))
            put("shadow_split", sanitizeFloat(model.toneCurve.shadowSplit))
            put("midtone_split", sanitizeFloat(model.toneCurve.midtoneSplit))
            put("highlight_split", sanitizeFloat(model.toneCurve.highlightSplit))

            fun pointsToJson(points: List<Pair<Float, Float>>): JSONArray {
                val arr = JSONArray()
                points.forEach { (x, y) ->
                    val ptArr = JSONArray().apply {
                        put(sanitizeFloat(x))
                        put(sanitizeFloat(y))
                    }
                    arr.put(ptArr)
                }
                return arr
            }
            put("rgb_points", pointsToJson(model.toneCurve.rgbPoints))
            put("red_points", pointsToJson(model.toneCurve.redPoints))
            put("green_points", pointsToJson(model.toneCurve.greenPoints))
            put("blue_points", pointsToJson(model.toneCurve.bluePoints))
        }
        root.put("tone_curve", tc)

        // 3. Color Mixer
        val cm = JSONObject().apply {
            put("mode", model.colorMixer.mode)
            put("hue_red", sanitizeFloat(model.colorMixer.hueRed))
            put("hue_orange", sanitizeFloat(model.colorMixer.hueOrange))
            put("hue_yellow", sanitizeFloat(model.colorMixer.hueYellow))
            put("hue_green", sanitizeFloat(model.colorMixer.hueGreen))
            put("hue_aqua", sanitizeFloat(model.colorMixer.hueAqua))
            put("hue_blue", sanitizeFloat(model.colorMixer.hueBlue))
            put("hue_purple", sanitizeFloat(model.colorMixer.huePurple))
            put("hue_magenta", sanitizeFloat(model.colorMixer.hueMagenta))

            put("sat_red", sanitizeFloat(model.colorMixer.satRed))
            put("sat_orange", sanitizeFloat(model.colorMixer.satOrange))
            put("sat_yellow", sanitizeFloat(model.colorMixer.satYellow))
            put("sat_green", sanitizeFloat(model.colorMixer.satGreen))
            put("sat_aqua", sanitizeFloat(model.colorMixer.satAqua))
            put("sat_blue", sanitizeFloat(model.colorMixer.satBlue))
            put("sat_purple", sanitizeFloat(model.colorMixer.satPurple))
            put("sat_magenta", sanitizeFloat(model.colorMixer.satMagenta))

            put("lum_red", sanitizeFloat(model.colorMixer.lumRed))
            put("lum_orange", sanitizeFloat(model.colorMixer.lumOrange))
            put("lum_yellow", sanitizeFloat(model.colorMixer.lumYellow))
            put("lum_green", sanitizeFloat(model.colorMixer.lumGreen))
            put("lum_aqua", sanitizeFloat(model.colorMixer.lumAqua))
            put("lum_blue", sanitizeFloat(model.colorMixer.lumBlue))
            put("lum_purple", sanitizeFloat(model.colorMixer.lumPurple))
            put("lum_magenta", sanitizeFloat(model.colorMixer.lumMagenta))

            put("point_active", model.colorMixer.pointActive)
            put("point_target_r", sanitizeFloat(model.colorMixer.pointTargetR))
            put("point_target_g", sanitizeFloat(model.colorMixer.pointTargetG))
            put("point_target_b", sanitizeFloat(model.colorMixer.pointTargetB))
            put("point_hue_shift", sanitizeFloat(model.colorMixer.pointHueShift))
            put("point_sat_shift", sanitizeFloat(model.colorMixer.pointSatShift))
            put("point_lum_shift", sanitizeFloat(model.colorMixer.pointLumShift))
            put("point_range", sanitizeFloat(model.colorMixer.pointRange))
        }
        root.put("color_mixer", cm)

        // 4. Color Grading
        val cg = JSONObject().apply {
            put("shadow_hue", sanitizeFloat(model.colorGrading.shadowHue))
            put("shadow_sat", sanitizeFloat(model.colorGrading.shadowSat))
            put("shadow_lum", sanitizeFloat(model.colorGrading.shadowLum))
            put("midtone_hue", sanitizeFloat(model.colorGrading.midtoneHue))
            put("midtone_sat", sanitizeFloat(model.colorGrading.midtoneSat))
            put("midtone_lum", sanitizeFloat(model.colorGrading.midtoneLum))
            put("highlight_hue", sanitizeFloat(model.colorGrading.highlightHue))
            put("highlight_sat", sanitizeFloat(model.colorGrading.highlightSat))
            put("highlight_lum", sanitizeFloat(model.colorGrading.highlightLum))
            put("global_hue", sanitizeFloat(model.colorGrading.globalHue))
            put("global_sat", sanitizeFloat(model.colorGrading.globalSat))
            put("global_lum", sanitizeFloat(model.colorGrading.globalLum))
            put("blending", sanitizeFloat(model.colorGrading.blending))
            put("balance", sanitizeFloat(model.colorGrading.balance))
        }
        root.put("color_grading", cg)

        // 5. Detail
        val detail = JSONObject().apply {
            put("sharpen_amount", sanitizeFloat(model.detail.sharpenAmount))
            put("sharpen_radius", sanitizeFloat(model.detail.sharpenRadius))
            put("sharpen_detail", sanitizeFloat(model.detail.sharpenDetail))
            put("sharpen_masking", sanitizeFloat(model.detail.sharpenMasking))
            put("nr_luminance", sanitizeFloat(model.detail.nrLuminance))
            put("nr_lum_detail", sanitizeFloat(model.detail.nrLumDetail))
            put("nr_color", sanitizeFloat(model.detail.nrColor))
        }
        root.put("detail", detail)

        // 6. Lens Corrections
        val lc = JSONObject().apply {
            put("distortion", sanitizeFloat(model.lensCorrections.distortion))
            put("remove_ca", model.lensCorrections.removeCa)
            put("ca_red_cyan", sanitizeFloat(model.lensCorrections.caRedCyan))
            put("ca_blue_yellow", sanitizeFloat(model.lensCorrections.caBlueYellow))
            put("vignette_amount", sanitizeFloat(model.lensCorrections.vignetteAmount))
            put("vignette_midpoint", sanitizeFloat(model.lensCorrections.vignetteMidpoint))
        }
        root.put("lens_corrections", lc)

        // 7. Transform
        val tf = JSONObject().apply {
            put("vertical", sanitizeFloat(model.transform.vertical))
            put("horizontal", sanitizeFloat(model.transform.horizontal))
            put("rotate", sanitizeFloat(model.transform.rotate))
            put("aspect", sanitizeFloat(model.transform.aspect))
            put("scale", sanitizeFloat(model.transform.scale))
            put("offset_x", sanitizeFloat(model.transform.offsetX))
            put("offset_y", sanitizeFloat(model.transform.offsetY))
        }
        root.put("transform", tf)

        // 8. Lens Blur
        val lb = JSONObject().apply {
            put("enabled", model.lensBlur.enabled)
            put("blur_amount", sanitizeFloat(model.lensBlur.blurAmount))
            put("bokeh_style", model.lensBlur.bokehStyle)
            put("bokeh_boost", sanitizeFloat(model.lensBlur.bokehBoost))
            put("focal_range", sanitizeFloat(model.lensBlur.focalRange))
        }
        root.put("lens_blur", lb)

        // 9. Effects
        val fx = JSONObject().apply {
            put("vignette_amount", sanitizeFloat(model.effects.vignetteAmount))
            put("vignette_midpoint", sanitizeFloat(model.effects.vignetteMidpoint))
            put("vignette_roundness", sanitizeFloat(model.effects.vignetteRoundness))
            put("vignette_feather", sanitizeFloat(model.effects.vignetteFeather))
            put("vignette_highlights", sanitizeFloat(model.effects.vignetteHighlights))
            put("grain_amount", sanitizeFloat(model.effects.grainAmount))
            put("grain_size", sanitizeFloat(model.effects.grainSize))
            put("grain_roughness", sanitizeFloat(model.effects.grainRoughness))
        }
        root.put("effects", fx)

        // 10. Calibration
        val calib = JSONObject().apply {
            put("shadow_tint", sanitizeFloat(model.calibration.shadowTint))
            put("red_hue", sanitizeFloat(model.calibration.redHue))
            put("red_sat", sanitizeFloat(model.calibration.redSat))
            put("green_hue", sanitizeFloat(model.calibration.greenHue))
            put("green_sat", sanitizeFloat(model.calibration.greenSat))
            put("blue_hue", sanitizeFloat(model.calibration.blueHue))
            put("blue_sat", sanitizeFloat(model.calibration.blueSat))
        }
        root.put("calibration", calib)

        if (cropRegion != null && cropRegion.hasCrop) {
            val cropObj = JSONObject().apply {
                put("left", sanitizeFloat(cropRegion.left))
                put("top", sanitizeFloat(cropRegion.top))
                put("right", sanitizeFloat(cropRegion.right))
                put("bottom", sanitizeFloat(cropRegion.bottom))
                put("angle", sanitizeFloat(cropRegion.angle))
                put("flip_horizontal", cropRegion.flipHorizontal)
            }
            root.put("crop", cropObj)
        }

        return root.toString()
    }

    /**
     * Exports [model] and optional [cropRegion] into Adobe Lightroom Camera Raw `.xmp` sidecar format.
     */
    fun toXmp(model: LightroomDevelopModel, cropRegion: CropRegion? = null): String {
        fun fmt(v: Float): String = String.format(Locale.US, "%.4f", sanitizeFloat(v))
        fun fmtInt(v: Float): String = kotlin.math.round(sanitizeFloat(v)).toInt().toString()
        fun pointsSeq(tag: String, pts: List<Pair<Float, Float>>): String {
            val sb = StringBuilder()
            sb.append("      <crs:").append(tag).append(">\n        <rdf:Seq>\n")
            for ((x, y) in pts) {
                val xi = (sanitizeFloat(x).coerceIn(0.0, 1.0) * 255.0).toInt()
                val yi = (sanitizeFloat(y).coerceIn(0.0, 1.0) * 255.0).toInt()
                sb.append("          <rdf:li>").append(xi).append(", ").append(yi).append("</rdf:li>\n")
            }
            sb.append("        </rdf:Seq>\n      </crs:").append(tag).append(">")
            return sb.toString()
        }

        val hasCrop = cropRegion != null && cropRegion.hasCrop
        return buildString {
            appendLine("""<x:xmpmeta xmlns:x="adobe:ns:meta/">""")
            appendLine("""  <rdf:RDF xmlns:rdf="http://www.w3.org/1999/02/22-rdf-syntax-ns#">""")
            appendLine("""    <rdf:Description rdf:about=""" + "\"\"")
            appendLine("""      xmlns:crs="http://ns.adobe.com/camera-raw-settings/1.0/""" + "\"")
            appendLine("""      crs:Temperature="${fmtInt(model.basic.temp)}"""")
            appendLine("""      crs:Tint="${fmtInt(model.basic.tint)}"""")
            appendLine("""      crs:Exposure2012="${fmt(model.basic.exposure)}"""")
            appendLine("""      crs:Contrast2012="${fmtInt(model.basic.contrast)}"""")
            appendLine("""      crs:Highlights2012="${fmtInt(model.basic.highlights)}"""")
            appendLine("""      crs:Shadows2012="${fmtInt(model.basic.shadows)}"""")
            appendLine("""      crs:Whites2012="${fmtInt(model.basic.whites)}"""")
            appendLine("""      crs:Blacks2012="${fmtInt(model.basic.blacks)}"""")
            appendLine("""      crs:Texture="${fmtInt(model.basic.texture)}"""")
            appendLine("""      crs:Clarity2012="${fmtInt(model.basic.clarity)}"""")
            appendLine("""      crs:Dehaze="${fmtInt(model.basic.dehaze)}"""")
            appendLine("""      crs:Vibrance="${fmtInt(model.basic.vibrance)}"""")
            appendLine("""      crs:Saturation="${fmtInt(model.basic.saturation)}"""")
            appendLine("""      crs:ParametricShadows="${fmtInt(model.toneCurve.shadows)}"""")
            appendLine("""      crs:ParametricDarks="${fmtInt(model.toneCurve.darks)}"""")
            appendLine("""      crs:ParametricLights="${fmtInt(model.toneCurve.lights)}"""")
            appendLine("""      crs:ParametricHighlights="${fmtInt(model.toneCurve.highlights)}"""")
            appendLine("""      crs:HueAdjustmentRed="${fmtInt(model.colorMixer.hueRed)}"""")
            appendLine("""      crs:HueAdjustmentOrange="${fmtInt(model.colorMixer.hueOrange)}"""")
            appendLine("""      crs:HueAdjustmentYellow="${fmtInt(model.colorMixer.hueYellow)}"""")
            appendLine("""      crs:HueAdjustmentGreen="${fmtInt(model.colorMixer.hueGreen)}"""")
            appendLine("""      crs:HueAdjustmentAqua="${fmtInt(model.colorMixer.hueAqua)}"""")
            appendLine("""      crs:HueAdjustmentBlue="${fmtInt(model.colorMixer.hueBlue)}"""")
            appendLine("""      crs:HueAdjustmentPurple="${fmtInt(model.colorMixer.huePurple)}"""")
            appendLine("""      crs:HueAdjustmentMagenta="${fmtInt(model.colorMixer.hueMagenta)}"""")
            appendLine("""      crs:SaturationAdjustmentRed="${fmtInt(model.colorMixer.satRed)}"""")
            appendLine("""      crs:SaturationAdjustmentOrange="${fmtInt(model.colorMixer.satOrange)}"""")
            appendLine("""      crs:SaturationAdjustmentYellow="${fmtInt(model.colorMixer.satYellow)}"""")
            appendLine("""      crs:SaturationAdjustmentGreen="${fmtInt(model.colorMixer.satGreen)}"""")
            appendLine("""      crs:SaturationAdjustmentAqua="${fmtInt(model.colorMixer.satAqua)}"""")
            appendLine("""      crs:SaturationAdjustmentBlue="${fmtInt(model.colorMixer.satBlue)}"""")
            appendLine("""      crs:SaturationAdjustmentPurple="${fmtInt(model.colorMixer.satPurple)}"""")
            appendLine("""      crs:SaturationAdjustmentMagenta="${fmtInt(model.colorMixer.satMagenta)}"""")
            appendLine("""      crs:LuminanceAdjustmentRed="${fmtInt(model.colorMixer.lumRed)}"""")
            appendLine("""      crs:LuminanceAdjustmentOrange="${fmtInt(model.colorMixer.lumOrange)}"""")
            appendLine("""      crs:LuminanceAdjustmentYellow="${fmtInt(model.colorMixer.lumYellow)}"""")
            appendLine("""      crs:LuminanceAdjustmentGreen="${fmtInt(model.colorMixer.lumGreen)}"""")
            appendLine("""      crs:LuminanceAdjustmentAqua="${fmtInt(model.colorMixer.lumAqua)}"""")
            appendLine("""      crs:LuminanceAdjustmentBlue="${fmtInt(model.colorMixer.lumBlue)}"""")
            appendLine("""      crs:LuminanceAdjustmentPurple="${fmtInt(model.colorMixer.lumPurple)}"""")
            appendLine("""      crs:LuminanceAdjustmentMagenta="${fmtInt(model.colorMixer.lumMagenta)}"""")
            appendLine("""      crs:SplitToningShadowHue="${fmtInt(model.colorGrading.shadowHue)}"""")
            appendLine("""      crs:SplitToningShadowSaturation="${fmtInt(model.colorGrading.shadowSat)}"""")
            appendLine("""      crs:ColorGradeShadowLum="${fmtInt(model.colorGrading.shadowLum)}"""")
            appendLine("""      crs:ColorGradeMidtoneHue="${fmtInt(model.colorGrading.midtoneHue)}"""")
            appendLine("""      crs:ColorGradeMidtoneSat="${fmtInt(model.colorGrading.midtoneSat)}"""")
            appendLine("""      crs:ColorGradeMidtoneLum="${fmtInt(model.colorGrading.midtoneLum)}"""")
            appendLine("""      crs:SplitToningHighlightHue="${fmtInt(model.colorGrading.highlightHue)}"""")
            appendLine("""      crs:SplitToningHighlightSaturation="${fmtInt(model.colorGrading.highlightSat)}"""")
            appendLine("""      crs:ColorGradeHighlightLum="${fmtInt(model.colorGrading.highlightLum)}"""")
            appendLine("""      crs:ColorGradeGlobalHue="${fmtInt(model.colorGrading.globalHue)}"""")
            appendLine("""      crs:ColorGradeGlobalSat="${fmtInt(model.colorGrading.globalSat)}"""")
            appendLine("""      crs:ColorGradeGlobalLum="${fmtInt(model.colorGrading.globalLum)}"""")
            appendLine("""      crs:ColorGradeBlending="${fmtInt(model.colorGrading.blending)}"""")
            appendLine("""      crs:SplitToningBalance="${fmtInt(model.colorGrading.balance)}"""")
            appendLine("""      crs:Sharpness="${fmtInt(model.detail.sharpenAmount)}"""")
            appendLine("""      crs:SharpenRadius="${fmt(model.detail.sharpenRadius)}"""")
            appendLine("""      crs:SharpenDetail="${fmtInt(model.detail.sharpenDetail)}"""")
            appendLine("""      crs:SharpenEdgeMasking="${fmtInt(model.detail.sharpenMasking)}"""")
            appendLine("""      crs:LuminanceSmoothing="${fmtInt(model.detail.nrLuminance)}"""")
            appendLine("""      crs:LuminanceNoiseReductionDetail="${fmtInt(model.detail.nrLumDetail)}"""")
            appendLine("""      crs:ColorNoiseReduction="${fmtInt(model.detail.nrColor)}"""")
            appendLine("""      crs:PostCropVignetteAmount="${fmtInt(model.effects.vignetteAmount)}"""")
            appendLine("""      crs:PostCropVignetteMidpoint="${fmtInt(model.effects.vignetteMidpoint)}"""")
            appendLine("""      crs:PostCropVignetteRoundness="${fmtInt(model.effects.vignetteRoundness)}"""")
            appendLine("""      crs:PostCropVignetteFeather="${fmtInt(model.effects.vignetteFeather)}"""")
            appendLine("""      crs:GrainAmount="${fmtInt(model.effects.grainAmount)}"""")
            appendLine("""      crs:GrainSize="${fmtInt(model.effects.grainSize)}"""")
            appendLine("""      crs:GrainFrequency="${fmtInt(model.effects.grainRoughness)}"""")
            appendLine("""      crs:ShadowTint="${fmtInt(model.calibration.shadowTint)}"""")
            appendLine("""      crs:RedHue="${fmtInt(model.calibration.redHue)}"""")
            appendLine("""      crs:RedSaturation="${fmtInt(model.calibration.redSat)}"""")
            appendLine("""      crs:GreenHue="${fmtInt(model.calibration.greenHue)}"""")
            appendLine("""      crs:GreenSaturation="${fmtInt(model.calibration.greenSat)}"""")
            appendLine("""      crs:BlueHue="${fmtInt(model.calibration.blueHue)}"""")
            appendLine("""      crs:BlueSaturation="${fmtInt(model.calibration.blueSat)}"""")
            if (hasCrop) {
                appendLine("""      crs:HasCrop="True"""")
                appendLine("""      crs:CropLeft="${fmt(cropRegion.left)}"""")
                appendLine("""      crs:CropTop="${fmt(cropRegion.top)}"""")
                appendLine("""      crs:CropRight="${fmt(cropRegion.right)}"""")
                appendLine("""      crs:CropBottom="${fmt(cropRegion.bottom)}"""")
                appendLine("""      crs:CropAngle="${fmt(cropRegion.angle)}"""")
                appendLine("""      crs:FlipHorizontal="${cropRegion.flipHorizontal}"""")
            }
            appendLine("""      crs:HasSettings="True">""")
            appendLine(pointsSeq("ToneCurvePV2012", model.toneCurve.rgbPoints))
            appendLine(pointsSeq("ToneCurvePV2012Red", model.toneCurve.redPoints))
            appendLine(pointsSeq("ToneCurvePV2012Green", model.toneCurve.greenPoints))
            appendLine(pointsSeq("ToneCurvePV2012Blue", model.toneCurve.bluePoints))
            appendLine("    </rdf:Description>")
            appendLine("  </rdf:RDF>")
            append("</x:xmpmeta>")
        }
    }

    fun fromJson(jsonStr: String): LightroomDevelopModel = LightroomDeserializer.fromJson(jsonStr)
    fun fromXmp(xmp: String): LightroomDevelopModel = LightroomDeserializer.fromXmp(xmp)
}
