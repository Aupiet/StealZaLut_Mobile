package com.stealzalut.engine.autoedit

import com.stealzalut.engine.color.ColorSpace
import com.stealzalut.engine.lut.LutGenerator
import com.stealzalut.engine.lut.LutRefiner
import com.stealzalut.engine.transfer.ColorTransfer
import com.stealzalut.engine.transfer.LookTransfer
import com.stealzalut.engine.zones.Ambiance
import com.stealzalut.engine.zones.KMeans
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Normalized bounding box in `[0f, 1f]` image coordinates.
 */
data class NormalizedRect(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
)

/**
 * User-selectable Auto-LUT strength profiles.
 */
enum class AutoLutProfile {
    SUBTLE,
    BALANCED,
    CINEMA
}

/**
 * Candidate transfer methods evaluated by [AutoLutCalibrator].
 */
enum class CandidateTransferMethod(val key: String) {
    LOOK("look"),
    HM_MKL_HM("hm-mkl-hm"),
    OKLAB("oklab"),
    AMBIANCE("ambiance")
}

/**
 * Per-method artifact & tone-shift penalty breakdown.
 */
data class MethodScore(
    val method: CandidateTransferMethod,
    val clippingPenalty: Float,
    val banding3dPenalty: Float,
    val deltaL50Penalty: Float,
    val totalPenalty: Float
)

/**
 * Calibrated method and 6 [LutRefiner] parameters produced by [AutoLutCalibrator].
 */
data class AutoLutCalibrationResult(
    val bestMethod: CandidateTransferMethod,
    val profile: AutoLutProfile,
    val intensity: Float,
    val preserveLuminance: Float,
    val skinProtection: Float,
    val neutralLock: Float,
    val preserveVivid: Float,
    val smoothSigma: Float,
    val hasFaceDetected: Boolean,
    val scores: List<MethodScore>
)

/**
 * Pure-JVM Auto-LUT method selector and 6-slider calibrator operating on 256px proxies.
 */
object AutoLutCalibrator {

    private const val PROXY_MAX_DIM = 256
    private const val HIST_BINS = 256

    fun buildCandidateRawLuts(
        sourceRgb: ByteArray,
        srcW: Int,
        srcH: Int,
        refRgb: ByteArray,
        refW: Int,
        refH: Int,
        lutSize: Int = 33
    ): Map<CandidateTransferMethod, FloatArray> {
        val identity = LutGenerator.generateIdentityGrid(lutSize)
        val srcF = FloatArray(sourceRgb.size) { i -> (sourceRgb[i].toInt() and 0xFF) / 255.0f }
        val refF = FloatArray(refRgb.size) { i -> (refRgb[i].toInt() and 0xFF) / 255.0f }

        val lookModel = LookTransfer.fitLook(
            sourceRgb = sourceRgb,
            srcW = srcW,
            srcH = srcH,
            referenceRgb = refRgb,
            refW = refW,
            refH = refH
        )
        val lookLut = lookModel.apply(identity)

        val hmMklHmLut = ColorTransfer.fitAndApplyTransfer(
            src = srcF,
            ref = refF,
            target = identity,
            method = CandidateTransferMethod.HM_MKL_HM.key,
            preserveLuminance = 0f,
            softClip = false
        )

        val oklabLut = ColorTransfer.fitAndApplyTransfer(
            src = srcF,
            ref = refF,
            target = identity,
            method = CandidateTransferMethod.OKLAB.key,
            preserveLuminance = 0f,
            softClip = false
        )

        val ambianceModel = Ambiance.fitAmbiance(
            source = sourceRgb,
            srcW = srcW,
            srcH = srcH,
            reference = refRgb,
            refW = refW,
            refH = refH
        )
        val ambianceLut = ambianceModel.apply(identity)

        return mapOf(
            CandidateTransferMethod.LOOK to lookLut,
            CandidateTransferMethod.HM_MKL_HM to hmMklHmLut,
            CandidateTransferMethod.OKLAB to oklabLut,
            CandidateTransferMethod.AMBIANCE to ambianceLut
        )
    }

    fun evaluateLutPenalty(
        sourceRgb: ByteArray,
        width: Int,
        height: Int,
        rawLut: FloatArray,
        lutSize: Int = 33,
        method: CandidateTransferMethod
    ): MethodScore {
        require(width > 0 && height > 0) { "Source dimensions must be positive" }
        require(sourceRgb.size >= width * height * 3) { "Source buffer smaller than width * height * 3" }
        val expectedCount = lutSize * lutSize * lutSize * 3
        require(rawLut.size == expectedCount) { "LUT size mismatch: expected $expectedCount, got ${rawLut.size}" }

        val (proxyRgb, proxyW, proxyH) = downscaleProxy(sourceRgb, width, height)
        val gradedRgb = applyLutSync(proxyRgb, proxyW, proxyH, rawLut, lutSize)

        val srcClip = computeClippingFraction(proxyRgb)
        val gradedClip = computeClippingFraction(gradedRgb)
        val clippingPenalty = max(0f, gradedClip - srcClip)

        val banding3dPenalty = computeBanding3dPenalty(rawLut, lutSize)
        val deltaL50Penalty = abs(medianOklabL(gradedRgb) - medianOklabL(proxyRgb))

        val totalPenalty = 2.0f * clippingPenalty + 3.0f * banding3dPenalty + 1.5f * deltaL50Penalty
        return MethodScore(
            method = method,
            clippingPenalty = clippingPenalty,
            banding3dPenalty = banding3dPenalty,
            deltaL50Penalty = deltaL50Penalty,
            totalPenalty = totalPenalty
        )
    }

    fun selectBestMethod(
        sourceRgb: ByteArray,
        width: Int,
        height: Int,
        candidateRawLuts: Map<CandidateTransferMethod, FloatArray>,
        lutSize: Int = 33
    ): Pair<CandidateTransferMethod, List<MethodScore>> {
        require(candidateRawLuts.isNotEmpty()) { "At least one candidate LUT is required" }

        val scores = candidateRawLuts.entries.map { (method, lut) ->
            evaluateLutPenalty(sourceRgb, width, height, lut, lutSize, method)
        }
        val best = scores.minBy { it.totalPenalty }.method
        return best to scores
    }

    fun calibrate(
        sourceRgb: ByteArray,
        width: Int,
        height: Int,
        rawLut: FloatArray,
        lutSize: Int = 33,
        method: CandidateTransferMethod = CandidateTransferMethod.LOOK,
        faceBoxes: List<NormalizedRect> = emptyList(),
        profile: AutoLutProfile = AutoLutProfile.BALANCED
    ): AutoLutCalibrationResult {
        val score = evaluateLutPenalty(sourceRgb, width, height, rawLut, lutSize, method)
        return computeCalibration(
            sourceRgb = sourceRgb,
            width = width,
            height = height,
            bestMethod = method,
            bestLut = rawLut,
            lutSize = lutSize,
            bestScore = score,
            allScores = listOf(score),
            faceBoxes = faceBoxes,
            profile = profile
        )
    }

    fun calibrateFromCandidates(
        sourceRgb: ByteArray,
        width: Int,
        height: Int,
        candidateRawLuts: Map<CandidateTransferMethod, FloatArray>,
        lutSize: Int = 33,
        faceBoxes: List<NormalizedRect> = emptyList(),
        profile: AutoLutProfile = AutoLutProfile.BALANCED
    ): AutoLutCalibrationResult {
        val (bestMethod, scores) = selectBestMethod(sourceRgb, width, height, candidateRawLuts, lutSize)
        val bestLut = requireNotNull(candidateRawLuts[bestMethod])
        val bestScore = scores.first { it.method == bestMethod }
        return computeCalibration(
            sourceRgb = sourceRgb,
            width = width,
            height = height,
            bestMethod = bestMethod,
            bestLut = bestLut,
            lutSize = lutSize,
            bestScore = bestScore,
            allScores = scores,
            faceBoxes = faceBoxes,
            profile = profile
        )
    }

    private fun computeCalibration(
        sourceRgb: ByteArray,
        width: Int,
        height: Int,
        bestMethod: CandidateTransferMethod,
        bestLut: FloatArray,
        lutSize: Int,
        bestScore: MethodScore,
        allScores: List<MethodScore>,
        faceBoxes: List<NormalizedRect>,
        profile: AutoLutProfile
    ): AutoLutCalibrationResult {
        val (proxyRgb, proxyW, proxyH) = downscaleProxy(sourceRgb, width, height)
        val gradedRgb = applyLutSync(proxyRgb, proxyW, proxyH, bestLut, lutSize)

        val hasFaceDetected = faceBoxes.isNotEmpty()
        val faceShift = if (hasFaceDetected) {
            computeFaceRegionColorShift(proxyRgb, gradedRgb, proxyW, proxyH, faceBoxes)
        } else {
            0f
        }
        val ycbcrSkinFraction = computeYcbcrSkinFraction(proxyRgb)

        val skinProtection = when {
            hasFaceDetected -> {
                val base = when (profile) {
                    AutoLutProfile.SUBTLE -> 0.80f
                    AutoLutProfile.BALANCED -> 0.72f
                    AutoLutProfile.CINEMA -> 0.56f
                }
                (base + faceShift * 0.45f).coerceIn(0.55f, 0.92f)
            }
            ycbcrSkinFraction > 0.04f -> {
                when (profile) {
                    AutoLutProfile.SUBTLE -> 0.58f
                    AutoLutProfile.BALANCED -> 0.48f
                    AutoLutProfile.CINEMA -> 0.35f
                }
            }
            else -> {
                when (profile) {
                    AutoLutProfile.SUBTLE -> 0.25f
                    AutoLutProfile.BALANCED -> 0.18f
                    AutoLutProfile.CINEMA -> 0.12f
                }
            }
        }

        val lumaBase = when (profile) {
            AutoLutProfile.SUBTLE -> 0.58f
            AutoLutProfile.BALANCED -> 0.40f
            AutoLutProfile.CINEMA -> 0.22f
        }
        val preserveLuminance = (lumaBase + bestScore.deltaL50Penalty * 0.95f).coerceIn(0.10f, 0.90f)

        val neutralDrift = computeNeutralAxisDrift(bestLut, lutSize)
        val neutralBase = when (profile) {
            AutoLutProfile.SUBTLE -> 0.45f
            AutoLutProfile.BALANCED -> 0.30f
            AutoLutProfile.CINEMA -> 0.18f
        }
        val neutralLock = (neutralBase + neutralDrift * 1.4f).coerceIn(0.10f, 0.85f)

        val vividLoss = computeVividLoss(proxyRgb, gradedRgb)
        val vividBase = when (profile) {
            AutoLutProfile.SUBTLE -> 0.45f
            AutoLutProfile.BALANCED -> 0.32f
            AutoLutProfile.CINEMA -> 0.20f
        }
        val preserveVivid = (vividBase + vividLoss * 1.1f).coerceIn(0.10f, 0.85f)

        val smoothSigma = if (bestScore.banding3dPenalty < 0.015f) {
            0.0f
        } else {
            ((bestScore.banding3dPenalty - 0.015f) * 3.5f).coerceIn(0.08f, 0.65f)
        }

        val clipAttenuation = (bestScore.clippingPenalty * 0.40f).coerceIn(0.0f, 0.12f)
        val intensity = when (profile) {
            AutoLutProfile.SUBTLE -> (0.58f - clipAttenuation).coerceIn(0.45f, 0.65f)
            AutoLutProfile.BALANCED -> (0.82f - clipAttenuation * 0.8f).coerceIn(0.70f, 0.86f)
            AutoLutProfile.CINEMA -> (0.96f - clipAttenuation * 0.5f).coerceIn(0.88f, 1.00f)
        }

        return AutoLutCalibrationResult(
            bestMethod = bestMethod,
            profile = profile,
            intensity = roundTwoDecimals(intensity),
            preserveLuminance = roundTwoDecimals(preserveLuminance),
            skinProtection = roundTwoDecimals(skinProtection),
            neutralLock = roundTwoDecimals(neutralLock),
            preserveVivid = roundTwoDecimals(preserveVivid),
            smoothSigma = roundTwoDecimals(smoothSigma),
            hasFaceDetected = hasFaceDetected,
            scores = allScores
        )
    }

    private fun downscaleProxy(rgb: ByteArray, w: Int, h: Int): Triple<ByteArray, Int, Int> {
        val maxDim = max(w, h)
        if (maxDim <= PROXY_MAX_DIM) return Triple(rgb, w, h)
        val scale = PROXY_MAX_DIM.toFloat() / maxDim.toFloat()
        val tw = max(1, (w * scale).roundToInt())
        val th = max(1, (h * scale).roundToInt())
        return Triple(KMeans.resizeBilinear(rgb, w, h, tw, th), tw, th)
    }

    private fun applyLutSync(
        image: ByteArray,
        width: Int,
        height: Int,
        lut: FloatArray,
        lutSize: Int
    ): ByteArray {
        val out = ByteArray(width * height * 3)
        val scale = (lutSize - 1).toFloat()
        val n2 = lutSize * lutSize
        val maxCoord = lutSize - 2
        val pixelCount = width * height

        for (i in 0 until pixelCount) {
            val px = i * 3
            val rScaled = ((image[px].toInt() and 0xFF) / 255.0f) * scale
            val gScaled = ((image[px + 1].toInt() and 0xFF) / 255.0f) * scale
            val bScaled = ((image[px + 2].toInt() and 0xFF) / 255.0f) * scale

            val x0 = rScaled.toInt().coerceIn(0, maxCoord)
            val y0 = gScaled.toInt().coerceIn(0, maxCoord)
            val z0 = bScaled.toInt().coerceIn(0, maxCoord)
            val dx = rScaled - x0
            val dy = gScaled - y0
            val dz = bScaled - z0

            val base = (z0 * n2 + y0 * lutSize + x0) * 3
            val basePlus1 = base + 3
            val basePlusN = (z0 * n2 + (y0 + 1) * lutSize + x0) * 3
            val basePlusN1 = basePlusN + 3
            val basePlusN2 = ((z0 + 1) * n2 + y0 * lutSize + x0) * 3
            val basePlusN21 = basePlusN2 + 3
            val basePlusN2N = ((z0 + 1) * n2 + (y0 + 1) * lutSize + x0) * 3
            val basePlusN2N1 = basePlusN2N + 3

            val oDx = 1.0f - dx
            val oDy = 1.0f - dy
            val oDz = 1.0f - dz

            for (c in 0 until 3) {
                val c00 = oDx * lut[base + c] + dx * lut[basePlus1 + c]
                val c01 = oDx * lut[basePlusN + c] + dx * lut[basePlusN1 + c]
                val c10 = oDx * lut[basePlusN2 + c] + dx * lut[basePlusN21 + c]
                val c11 = oDx * lut[basePlusN2N + c] + dx * lut[basePlusN2N1 + c]
                val c0 = oDy * c00 + dy * c01
                val c1 = oDy * c10 + dy * c11
                val v = (oDz * c0 + dz * c1).coerceIn(0f, 1f)
                out[px + c] = (v * 255.0f + 0.5f).toInt().coerceIn(0, 255).toByte()
            }
        }
        return out
    }

    private fun computeClippingFraction(rgb: ByteArray): Float {
        val n = rgb.size / 3
        if (n == 0) return 0f
        var clipped = 0
        for (i in 0 until n) {
            val px = i * 3
            val r = rgb[px].toInt() and 0xFF
            val g = rgb[px + 1].toInt() and 0xFF
            val b = rgb[px + 2].toInt() and 0xFF
            if (r <= 2 || g <= 2 || b <= 2 || r >= 253 || g >= 253 || b >= 253) {
                clipped++
            }
        }
        return clipped.toFloat() / n.toFloat()
    }

    private fun computeBanding3dPenalty(lut: FloatArray, size: Int): Float {
        if (size < 3) return 0f
        val n2 = size * size
        var secondDiffSum = 0.0
        var count = 0
        var inversions = 0

        for (b in 0 until size) {
            for (g in 0 until size) {
                for (r in 1 until size - 1) {
                    val prev = (b * n2 + g * size + (r - 1)) * 3
                    val curr = (b * n2 + g * size + r) * 3
                    val next = (b * n2 + g * size + (r + 1)) * 3
                    for (c in 0 until 3) {
                        val d2 = abs(lut[prev + c] - 2f * lut[curr + c] + lut[next + c])
                        secondDiffSum += d2
                        count++
                    }
                    if (lut[next] + 1e-4f < lut[prev]) inversions++
                }
            }
        }

        for (b in 0 until size) {
            for (r in 0 until size) {
                for (g in 1 until size - 1) {
                    val prev = (b * n2 + (g - 1) * size + r) * 3
                    val curr = (b * n2 + g * size + r) * 3
                    val next = (b * n2 + (g + 1) * size + r) * 3
                    for (c in 0 until 3) {
                        val d2 = abs(lut[prev + c] - 2f * lut[curr + c] + lut[next + c])
                        secondDiffSum += d2
                        count++
                    }
                    if (lut[next + 1] + 1e-4f < lut[prev + 1]) inversions++
                }
            }
        }

        for (g in 0 until size) {
            for (r in 0 until size) {
                for (b in 1 until size - 1) {
                    val prev = ((b - 1) * n2 + g * size + r) * 3
                    val curr = (b * n2 + g * size + r) * 3
                    val next = ((b + 1) * n2 + g * size + r) * 3
                    for (c in 0 until 3) {
                        val d2 = abs(lut[prev + c] - 2f * lut[curr + c] + lut[next + c])
                        secondDiffSum += d2
                        count++
                    }
                    if (lut[next + 2] + 1e-4f < lut[prev + 2]) inversions++
                }
            }
        }

        val meanSecondDiff = (secondDiffSum / max(1, count)).toFloat() * (size - 1).toFloat()
        val inversionRatio = inversions.toFloat() / max(1, count / 3).toFloat()
        return meanSecondDiff + inversionRatio * 0.5f
    }

    private fun medianOklabL(rgb: ByteArray): Float {
        val n = rgb.size / 3
        if (n == 0) return 0.5f
        val hist = IntArray(HIST_BINS)
        val outLab = FloatArray(3)
        for (i in 0 until n) {
            val px = i * 3
            val r = (rgb[px].toInt() and 0xFF) / 255.0f
            val g = (rgb[px + 1].toInt() and 0xFF) / 255.0f
            val b = (rgb[px + 2].toInt() and 0xFF) / 255.0f
            ColorSpace.srgbToOklab(r, g, b, outLab, 0)
            val bin = (outLab[0].coerceIn(0f, 1f) * (HIST_BINS - 1)).toInt()
            hist[bin]++
        }
        val target = (n * 0.5f).toInt().coerceAtLeast(1)
        var acc = 0
        for (i in hist.indices) {
            acc += hist[i]
            if (acc >= target) return i.toFloat() / (HIST_BINS - 1).toFloat()
        }
        return 0.5f
    }

    private fun computeFaceRegionColorShift(
        srcRgb: ByteArray,
        gradedRgb: ByteArray,
        w: Int,
        h: Int,
        faceBoxes: List<NormalizedRect>
    ): Float {
        val srcLab = FloatArray(3)
        val grdLab = FloatArray(3)
        var diffSum = 0.0
        var count = 0

        for (box in faceBoxes) {
            val x0 = (box.left.coerceIn(0f, 1f) * w).toInt().coerceIn(0, w - 1)
            val x1 = (box.right.coerceIn(0f, 1f) * w).toInt().coerceIn(x0 + 1, w)
            val y0 = (box.top.coerceIn(0f, 1f) * h).toInt().coerceIn(0, h - 1)
            val y1 = (box.bottom.coerceIn(0f, 1f) * h).toInt().coerceIn(y0 + 1, h)
            for (y in y0 until y1) {
                for (x in x0 until x1) {
                    val px = (y * w + x) * 3
                    ColorSpace.srgbToOklab(
                        (srcRgb[px].toInt() and 0xFF) / 255.0f,
                        (srcRgb[px + 1].toInt() and 0xFF) / 255.0f,
                        (srcRgb[px + 2].toInt() and 0xFF) / 255.0f,
                        srcLab,
                        0
                    )
                    ColorSpace.srgbToOklab(
                        (gradedRgb[px].toInt() and 0xFF) / 255.0f,
                        (gradedRgb[px + 1].toInt() and 0xFF) / 255.0f,
                        (gradedRgb[px + 2].toInt() and 0xFF) / 255.0f,
                        grdLab,
                        0
                    )
                    val da = grdLab[1] - srcLab[1]
                    val db = grdLab[2] - srcLab[2]
                    diffSum += sqrt(da * da + db * db)
                    count++
                }
            }
        }
        return if (count == 0) 0f else (diffSum / count).toFloat().coerceIn(0f, 0.5f)
    }

    private fun computeYcbcrSkinFraction(rgb: ByteArray): Float {
        val n = rgb.size / 3
        if (n == 0) return 0f
        var skinWeighted = 0.0
        for (i in 0 until n) {
            val px = i * 3
            val r = (rgb[px].toInt() and 0xFF) / 255.0f
            val g = (rgb[px + 1].toInt() and 0xFF) / 255.0f
            val b = (rgb[px + 2].toInt() and 0xFF) / 255.0f

            val y = 0.299f * r + 0.587f * g + 0.114f * b
            val cb = -0.168736f * r - 0.331264f * g + 0.5f * b + 0.5f
            val cr = 0.5f * r - 0.418688f * g - 0.081312f * b + 0.5f

            val dCb = (cb - LutRefiner.SKIN_CB_CENTER) / LutRefiner.SKIN_CB_SIGMA
            val dCr = (cr - LutRefiner.SKIN_CR_CENTER) / LutRefiner.SKIN_CR_SIGMA
            val chromaMask = exp(-0.5f * (dCb * dCb + dCr * dCr))
            val rg = ((r - g) / 0.05f).coerceIn(0f, 1f)
            val gb = ((g - b) / 0.05f).coerceIn(0f, 1f)
            val yWin = ((y - 0.08f) / 0.08f).coerceIn(0f, 1f) * ((0.98f - y) / 0.08f).coerceIn(0f, 1f)
            skinWeighted += chromaMask * rg * gb * yWin
        }
        return (skinWeighted / n).toFloat()
    }

    private fun computeNeutralAxisDrift(lut: FloatArray, size: Int): Float {
        val n2 = size * size
        val lab = FloatArray(3)
        var driftSum = 0.0
        for (k in 0 until size) {
            val idx = (k * n2 + k * size + k) * 3
            ColorSpace.srgbToOklab(lut[idx], lut[idx + 1], lut[idx + 2], lab, 0)
            driftSum += sqrt(lab[1] * lab[1] + lab[2] * lab[2])
        }
        return (driftSum / max(1, size)).toFloat().coerceIn(0f, 0.4f)
    }

    private fun computeVividLoss(srcRgb: ByteArray, gradedRgb: ByteArray): Float {
        val n = srcRgb.size / 3
        val srcLab = FloatArray(3)
        val grdLab = FloatArray(3)
        var lossSum = 0.0
        var vividCount = 0
        for (i in 0 until n) {
            val px = i * 3
            ColorSpace.srgbToOklab(
                (srcRgb[px].toInt() and 0xFF) / 255.0f,
                (srcRgb[px + 1].toInt() and 0xFF) / 255.0f,
                (srcRgb[px + 2].toInt() and 0xFF) / 255.0f,
                srcLab,
                0
            )
            val srcC = sqrt(srcLab[1] * srcLab[1] + srcLab[2] * srcLab[2])
            if (srcC > LutRefiner.VIVID_CHROMA_HI) {
                ColorSpace.srgbToOklab(
                    (gradedRgb[px].toInt() and 0xFF) / 255.0f,
                    (gradedRgb[px + 1].toInt() and 0xFF) / 255.0f,
                    (gradedRgb[px + 2].toInt() and 0xFF) / 255.0f,
                    grdLab,
                    0
                )
                val grdC = sqrt(grdLab[1] * grdLab[1] + grdLab[2] * grdLab[2])
                lossSum += max(0f, srcC - grdC)
                vividCount++
            }
        }
        return if (vividCount == 0) 0f else min(0.35f, (lossSum / vividCount).toFloat())
    }

    private fun roundTwoDecimals(value: Float): Float =
        (value * 100.0f).roundToInt() / 100.0f
}
