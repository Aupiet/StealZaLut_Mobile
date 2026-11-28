package com.stealzalut.engine.spatial

import com.stealzalut.engine.color.ColorSpace
import com.stealzalut.engine.model.BasicSettings
import com.stealzalut.engine.model.DetailSettings
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

data class CropSettings(
    val left: Float = 0.0f,
    val top: Float = 0.0f,
    val right: Float = 1.0f,
    val bottom: Float = 1.0f,
    val angle: Float = 0.0f,
    val flipHorizontal: Boolean = false
) {
    val hasCrop: Boolean
        get() = abs(left) > 1e-4f || abs(top) > 1e-4f ||
            abs(right - 1.0f) > 1e-4f || abs(bottom - 1.0f) > 1e-4f ||
            abs(angle) > 1e-4f || flipHorizontal
}

data class EffectsSettings(
    val vignetteAmount: Float = 0.0f,
    val vignetteMidpoint: Float = 50.0f,
    val vignetteRoundness: Float = 0.0f,
    val vignetteFeather: Float = 50.0f,
    val vignetteHighlights: Float = 0.0f,
    val grainAmount: Float = 0.0f,
    val grainSize: Float = 25.0f,
    val grainRoughness: Float = 50.0f
)

data class LensCorrectionsSettings(
    val distortion: Float = 0.0f,
    val removeCa: Boolean = false,
    val caRedCyan: Float = 0.0f,
    val caBlueYellow: Float = 0.0f,
    val vignetteAmount: Float = 0.0f,
    val vignetteMidpoint: Float = 50.0f
)

data class TransformSettings(
    val vertical: Float = 0.0f,
    val horizontal: Float = 0.0f,
    val rotate: Float = 0.0f,
    val aspect: Float = 0.0f,
    val scale: Float = 100.0f,
    val offsetX: Float = 0.0f,
    val offsetY: Float = 0.0f
)

data class LensBlurSettings(
    val enabled: Boolean = false,
    val blurAmount: Float = 0.0f,
    val bokehStyle: String = "circle",
    val bokehBoost: Float = 0.0f,
    val focalRange: Float = 50.0f
)

data class SpatialPipelineInput(
    val isBasicEnabled: Boolean = true,
    val isDetailEnabled: Boolean = true,
    val isLensCorrectionsEnabled: Boolean = true,
    val isTransformEnabled: Boolean = true,
    val isLensBlurEnabled: Boolean = true,
    val isEffectsEnabled: Boolean = true,
    val basic: BasicSettings = BasicSettings(),
    val detail: DetailSettings = DetailSettings(),
    val lensCorrections: LensCorrectionsSettings = LensCorrectionsSettings(),
    val transform: TransformSettings = TransformSettings(),
    val lensBlur: LensBlurSettings = LensBlurSettings(),
    val effects: EffectsSettings = EffectsSettings(),
    val crop: CropSettings = CropSettings()
)

data class SpatialImageResult(
    val rgb: FloatArray,
    val width: Int,
    val height: Int
)

/**
 * Pure Kotlin spatial and geometric effects (crop/straighten, vignette, grain,
 * lens corrections, transform, lens blur) matching `lightroom_spatial.py`.
 */
object EditorSpatialEffects {

    private fun sampleBilinear(
        rgb: FloatArray,
        w: Int,
        h: Int,
        sx: Float,
        sy: Float,
        out: FloatArray,
        outIdx: Int
    ) {
        val x = sx.coerceIn(0f, (w - 1).toFloat())
        val y = sy.coerceIn(0f, (h - 1).toFloat())
        val x0 = x.toInt().coerceIn(0, w - 1)
        val y0 = y.toInt().coerceIn(0, h - 1)
        val x1 = min(x0 + 1, w - 1)
        val y1 = min(y0 + 1, h - 1)
        val fx = x - x0
        val fy = y - y0
        val w00 = (1f - fx) * (1f - fy)
        val w10 = fx * (1f - fy)
        val w01 = (1f - fx) * fy
        val w11 = fx * fy
        val i00 = (y0 * w + x0) * 3
        val i10 = (y0 * w + x1) * 3
        val i01 = (y1 * w + x0) * 3
        val i11 = (y1 * w + x1) * 3
        for (c in 0..2) {
            out[outIdx + c] = (
                w00 * rgb[i00 + c] +
                    w10 * rgb[i10 + c] +
                    w01 * rgb[i01 + c] +
                    w11 * rgb[i11 + c]
                ).coerceIn(0f, 1f)
        }
    }

    private fun sampleBilinearChannel(
        rgb: FloatArray,
        w: Int,
        h: Int,
        sx: Float,
        sy: Float,
        channel: Int
    ): Float {
        val x = sx.coerceIn(0f, (w - 1).toFloat())
        val y = sy.coerceIn(0f, (h - 1).toFloat())
        val x0 = x.toInt().coerceIn(0, w - 1)
        val y0 = y.toInt().coerceIn(0, h - 1)
        val x1 = min(x0 + 1, w - 1)
        val y1 = min(y0 + 1, h - 1)
        val fx = x - x0
        val fy = y - y0
        val i00 = (y0 * w + x0) * 3 + channel
        val i10 = (y0 * w + x1) * 3 + channel
        val i01 = (y1 * w + x0) * 3 + channel
        val i11 = (y1 * w + x1) * 3 + channel
        return (
            (1f - fx) * (1f - fy) * rgb[i00] +
                fx * (1f - fy) * rgb[i10] +
                (1f - fx) * fy * rgb[i01] +
                fx * fy * rgb[i11]
            ).coerceIn(0f, 1f)
    }

    fun applyCropSpatial(rgb: FloatArray, width: Int, height: Int, s: CropSettings): SpatialImageResult {
        if (!s.hasCrop || min(width, height) < 4) {
            return SpatialImageResult(rgb, width, height)
        }
        var current = rgb
        if (s.flipHorizontal) {
            val flipped = FloatArray(current.size)
            for (y in 0 until height) {
                val rowOff = y * width * 3
                for (x in 0 until width) {
                    val srcOff = rowOff + (width - 1 - x) * 3
                    val dstOff = rowOff + x * 3
                    flipped[dstOff] = current[srcOff]
                    flipped[dstOff + 1] = current[srcOff + 1]
                    flipped[dstOff + 2] = current[srcOff + 2]
                }
            }
            current = flipped
        }
        if (abs(s.angle) > 1e-4f) {
            val rotated = FloatArray(rgb.size)
            val cx = width / 2f
            val cy = height / 2f
            val theta = Math.toRadians((-s.angle).toDouble())
            val cosT = cos(-theta).toFloat()
            val sinT = sin(-theta).toFloat()
            for (y in 0 until height) {
                val dy = y - cy
                for (x in 0 until width) {
                    val dx = x - cx
                    val sx = cx + dx * cosT - dy * sinT
                    val sy = cy + dx * sinT + dy * cosT
                    sampleBilinear(current, width, height, sx, sy, rotated, (y * width + x) * 3)
                }
            }
            current = rotated
        }

        val cl = min(s.left, s.right).coerceIn(0f, 1f)
        val cr = max(s.left, s.right).coerceIn(0f, 1f)
        val ct = min(s.top, s.bottom).coerceIn(0f, 1f)
        val cb = max(s.top, s.bottom).coerceIn(0f, 1f)

        val x0 = (cl * width).roundToInt().coerceIn(0, width - 2)
        val x1 = (cr * width).roundToInt().coerceIn(x0 + 2, width)
        val y0 = (ct * height).roundToInt().coerceIn(0, height - 2)
        val y1 = (cb * height).roundToInt().coerceIn(y0 + 2, height)

        val outW = x1 - x0
        val outH = y1 - y0
        val cropped = FloatArray(outW * outH * 3)
        for (y in 0 until outH) {
            val srcOff = ((y0 + y) * width + x0) * 3
            val dstOff = y * outW * 3
            System.arraycopy(current, srcOff, cropped, dstOff, outW * 3)
        }
        return SpatialImageResult(cropped, outW, outH)
    }

    fun applyLensCorrectionsSpatial(rgb: FloatArray, w: Int, h: Int, s: LensCorrectionsSettings): FloatArray {
        val hasDistortion = abs(s.distortion) > 1e-4f
        val hasCa = s.removeCa || abs(s.caRedCyan) > 1e-4f || abs(s.caBlueYellow) > 1e-4f
        val hasVignette = abs(s.vignetteAmount) > 1e-4f
        if (!hasDistortion && !hasCa && !hasVignette) return rgb

        var out = rgb.copyOf()
        val cx = w / 2f
        val cy = h / 2f

        if (hasDistortion && cx > 0f && cy > 0f) {
            val remapped = FloatArray(out.size)
            val k = (s.distortion / 100f) * 0.35f
            for (y in 0 until h) {
                val ny = (y - cy) / cy
                for (x in 0 until w) {
                    val nx = (x - cx) / cx
                    val radial = 1f + k * (nx * nx + ny * ny)
                    sampleBilinear(out, w, h, cx + nx * radial * cx, cy + ny * radial * cy, remapped, (y * w + x) * 3)
                }
            }
            out = remapped
        }

        if (hasCa) {
            val shiftR = if (s.removeCa) 0.8f else (s.caRedCyan / 100f) * 2f
            val shiftB = if (s.removeCa) -0.8f else (s.caBlueYellow / 100f) * 2f
            val maxDim = max(w, h).toFloat()
            val scaleR = 1f + shiftR / maxDim
            val scaleB = 1f + shiftB / maxDim
            val caOut = out.copyOf()
            for (y in 0 until h) {
                val yr = cy + (y - cy) * scaleR
                val yb = cy + (y - cy) * scaleB
                for (x in 0 until w) {
                    val xr = cx + (x - cx) * scaleR
                    val xb = cx + (x - cx) * scaleB
                    val idx = (y * w + x) * 3
                    caOut[idx] = sampleBilinearChannel(out, w, h, xr, yr, 0)
                    caOut[idx + 2] = sampleBilinearChannel(out, w, h, xb, yb, 2)
                }
            }
            out = caOut
        }

        if (hasVignette && cx > 0f && cy > 0f) {
            val mid = (s.vignetteMidpoint / 100f).coerceIn(0.1f, 0.9f)
            val sqrt2 = sqrt(2f)
            for (y in 0 until h) {
                val ny = (y - cy) / cy
                for (x in 0 until w) {
                    val nx = (x - cx) / cx
                    val normR = hypot(nx, ny) / sqrt2
                    val factor = 1f + (s.vignetteAmount / 100f) * ColorSpace.smoothstep(mid * 0.5f, 1f, normR)
                    val idx = (y * w + x) * 3
                    out[idx] = (out[idx] * factor).coerceIn(0f, 1f)
                    out[idx + 1] = (out[idx + 1] * factor).coerceIn(0f, 1f)
                    out[idx + 2] = (out[idx + 2] * factor).coerceIn(0f, 1f)
                }
            }
        }
        return out
    }

    fun applyTransformSpatial(rgb: FloatArray, w: Int, h: Int, s: TransformSettings): FloatArray {
        if (abs(s.vertical) < 1e-4f && abs(s.horizontal) < 1e-4f && abs(s.rotate) < 1e-4f &&
            abs(s.aspect) < 1e-4f && abs(s.scale - 100f) < 1e-4f &&
            abs(s.offsetX) < 1e-4f && abs(s.offsetY) < 1e-4f
        ) {
            return rgb
        }

        val cx = w / 2f
        val cy = h / 2f
        val scaleFactor = (s.scale / 100f).coerceIn(0.5f, 2f)
        val theta = Math.toRadians((-s.rotate).toDouble())
        val cosT = cos(-theta).toFloat()
        val sinT = sin(-theta).toFloat()
        val vert = (s.vertical / 100f) * 0.25f
        val horiz = (s.horizontal / 100f) * 0.25f
        val aspect = (s.aspect / 100f) * 0.25f
        val offX = (s.offsetX / 100f) * cx
        val offY = (s.offsetY / 100f) * cy
        val invAspect = 1f / max(1f + aspect, 0.1f)
        val invCx = 1f / max(cx, 1f)
        val invCy = 1f / max(cy, 1f)

        val out = FloatArray(rgb.size)
        for (y in 0 until h) {
            val y1 = y - cy - offY
            for (x in 0 until w) {
                val x1 = x - cx - offX
                val x2 = (x1 * cosT - y1 * sinT) / scaleFactor
                val y2 = (x1 * sinT + y1 * cosT) / scaleFactor
                val denomX = max(1f + vert * (y2 * invCy), 0.2f)
                val denomY = max(1f + horiz * (x2 * invCx), 0.2f)
                val sx = cx + (x2 * invAspect) / denomX
                val sy = cy + y2 / denomY
                sampleBilinear(rgb, w, h, sx, sy, out, (y * w + x) * 3)
            }
        }
        return out
    }

    fun applyLensBlurSpatial(rgb: FloatArray, w: Int, h: Int, s: LensBlurSettings): FloatArray {
        if (!s.enabled || s.blurAmount < 1e-4f || min(w, h) < 8) return rgb
        val sigma = max(0.5f, (s.blurAmount / 100f) * 6.0f)
        val blurred = SpatialFilters.gaussianBlur2D(rgb, w, h, sigma, 3)
        val centerY = (s.focalRange / 100f) * h
        val invH = 1f / max(h, 1).toFloat()
        val out = FloatArray(rgb.size)
        val boost = (s.bokehBoost / 100f) * 0.35f
        for (y in 0 until h) {
            val depth = ColorSpace.smoothstep(0.05f, 0.45f, abs(y - centerY) * invH)
            for (x in 0 until w) {
                val idx = (y * w + x) * 3
                for (c in 0..2) {
                    val bVal = if (boost > 1e-4f && blurred[idx + c] > 0.7f) {
                        (blurred[idx + c] + boost * (blurred[idx + c] - 0.7f)).coerceIn(0f, 1f)
                    } else blurred[idx + c]
                    out[idx + c] = ((1f - depth) * rgb[idx + c] + depth * bVal).coerceIn(0f, 1f)
                }
            }
        }
        return out
    }

    fun applyEffectsSpatial(rgb: FloatArray, w: Int, h: Int, s: EffectsSettings): FloatArray {
        if (abs(s.vignetteAmount) < 1e-4f && s.grainAmount < 1e-4f) return rgb
        val out = rgb.copyOf()

        if (abs(s.vignetteAmount) > 1e-4f) {
            val cx = max(1f, w / 2f)
            val cy = max(1f, h / 2f)
            val roundness = (s.vignetteRoundness / 100f).coerceIn(-1f, 1f)
            val mid = (s.vignetteMidpoint / 100f).coerceIn(0.05f, 0.95f)
            val feather = (s.vignetteFeather / 100f).coerceIn(0.05f, 0.95f)
            val edge0 = mid * (1f - 0.5f * feather)
            val edge1 = mid + 0.5f * feather
            val amount = s.vignetteAmount / 100f
            val hlProtect = s.vignetteHighlights / 100f

            for (y in 0 until h) {
                val dy = (y - cy) / cy
                for (x in 0 until w) {
                    val dx = (x - cx) / cx
                    val rEllip = hypot(dx, dy) / sqrt(2f)
                    val rSquare = max(abs(dx), abs(dy))
                    val normR = if (roundness >= 0f) {
                        rEllip + roundness * (min(rEllip, hypot(dx, dy)) - rEllip)
                    } else {
                        rEllip + (-roundness) * (rSquare - rEllip)
                    }
                    val vigFalloff = ColorSpace.smoothstep(edge0, edge1, normR)
                    val idx = (y * w + x) * 3
                    val lum = 0.2126f * out[idx] + 0.7152f * out[idx + 1] + 0.0722f * out[idx + 2]
                    val hl = hlProtect * ColorSpace.smoothstep(0.6f, 1.0f, lum)
                    val mask = vigFalloff * (1f - hl)
                    if (amount < 0f) {
                        val mult = 1f + amount * mask
                        out[idx] = (out[idx] * mult).coerceIn(0f, 1f)
                        out[idx + 1] = (out[idx + 1] * mult).coerceIn(0f, 1f)
                        out[idx + 2] = (out[idx + 2] * mult).coerceIn(0f, 1f)
                    } else {
                        out[idx] = (out[idx] + amount * (1f - out[idx]) * mask).coerceIn(0f, 1f)
                        out[idx + 1] = (out[idx + 1] + amount * (1f - out[idx + 1]) * mask).coerceIn(0f, 1f)
                        out[idx + 2] = (out[idx + 2] + amount * (1f - out[idx + 2]) * mask).coerceIn(0f, 1f)
                    }
                }
            }
        }

        if (s.grainAmount > 1e-4f) {
            val scale = max(1, (1f + (s.grainSize / 100f) * 4f).toInt())
            val sw = max(4, w / scale)
            val sh = max(4, h / scale)
            val smallNoise = FloatArray(sw * sh * 3)
            val rng = java.util.Random(42L)
            val sigma = 0.10f * (s.grainAmount / 100f)
            for (i in smallNoise.indices) {
                smallNoise[i] = (rng.nextGaussian() * sigma).toFloat()
            }
            for (y in 0 until h) {
                val sy = (y.toFloat() / max(1, h - 1) * (sh - 1)).coerceIn(0f, (sh - 1).toFloat())
                val y0 = sy.toInt().coerceIn(0, sh - 1)
                val y1 = min(y0 + 1, sh - 1)
                val fy = sy - y0
                for (x in 0 until w) {
                    val sx = (x.toFloat() / max(1, w - 1) * (sw - 1)).coerceIn(0f, (sw - 1).toFloat())
                    val x0 = sx.toInt().coerceIn(0, sw - 1)
                    val x1 = min(x0 + 1, sw - 1)
                    val fx = sx - x0
                    val idx = (y * w + x) * 3
                    val lum = 0.299f * out[idx] + 0.587f * out[idx + 1] + 0.114f * out[idx + 2]
                    val weight = (4f * lum * (1f - lum)).coerceIn(0f, 1f)
                    val i00 = (y0 * sw + x0) * 3
                    val i10 = (y0 * sw + x1) * 3
                    val i01 = (y1 * sw + x0) * 3
                    val i11 = (y1 * sw + x1) * 3
                    for (c in 0..2) {
                        val nVal = (1f - fx) * (1f - fy) * smallNoise[i00 + c] +
                            fx * (1f - fy) * smallNoise[i10 + c] +
                            (1f - fx) * fy * smallNoise[i01 + c] +
                            fx * fy * smallNoise[i11 + c]
                        out[idx + c] = (out[idx + c] + nVal * weight).coerceIn(0f, 1f)
                    }
                }
            }
        }
        return out
    }

    fun applyFullLightroomSpatialPipeline(
        rgb: FloatArray,
        width: Int,
        height: Int,
        input: SpatialPipelineInput
    ): SpatialImageResult {
        var cur = FloatArray(rgb.size) { rgb[it].coerceIn(0f, 1f) }
        var curW = width
        var curH = height

        if (input.isLensCorrectionsEnabled) {
            cur = applyLensCorrectionsSpatial(cur, curW, curH, input.lensCorrections)
        }
        if (input.isTransformEnabled) {
            cur = applyTransformSpatial(cur, curW, curH, input.transform)
        }
        if (input.isBasicEnabled &&
            (abs(input.basic.texture) > 1e-4f || abs(input.basic.clarity) > 1e-4f || abs(input.basic.dehaze) > 1e-4f)
        ) {
            cur = SpatialFilters.applyPresenceSpatial(cur, curW, curH, input.basic)
        }
        if (input.isDetailEnabled &&
            (input.detail.sharpenAmount > 1e-4f || input.detail.nrLuminance > 1e-4f || input.detail.nrColor > 1e-4f)
        ) {
            cur = SpatialFilters.applyDetailSpatial(cur, curW, curH, input.detail)
        }
        if (input.isLensBlurEnabled) {
            cur = applyLensBlurSpatial(cur, curW, curH, input.lensBlur)
        }
        if (input.crop.hasCrop) {
            val cropped = applyCropSpatial(cur, curW, curH, input.crop)
            cur = cropped.rgb
            curW = cropped.width
            curH = cropped.height
        }
        if (input.isEffectsEnabled) {
            cur = applyEffectsSpatial(cur, curW, curH, input.effects)
        }
        return SpatialImageResult(cur, curW, curH)
    }
}
