package com.stealzalut.engine.transfer

import com.stealzalut.engine.color.ColorSpace
import com.stealzalut.engine.spline.SplineInterpolator
import com.stealzalut.engine.zones.KMeans
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh

/**
 * Kotlin port of upstream `stealzalut/core/look.py`.
 * Learns a tone curve, per-tone cast, linear chroma stretch, and residual 2D chroma field
 * via sliced optimal transport across 12 Oklab lightness bands.
 */
data class LookTransferModel(
    val toneX: FloatArray,
    val toneY: FloatArray,
    val bandLightness: FloatArray,
    val cast: FloatArray,       // BANDS * 2
    val field: FloatArray,      // BANDS * AB_CELLS * AB_CELLS * 2
    val bandTrust: FloatArray,  // BANDS
    val stretch: FloatArray,    // BANDS * 4
    val pivot: FloatArray,      // BANDS * 2
    val separation: Float = 1.0f,
    val protectVivid: Float = 0.0f,
    val protectHue: Float? = null,
    val reach: Float? = null
) {
    fun withSeparation(value: Float): LookTransferModel =
        copy(separation = value.coerceIn(0f, 1.5f))

    fun withProtectVivid(value: Float): LookTransferModel =
        copy(protectVivid = value.coerceIn(0f, 1f))

    fun withLocality(locality: Float): LookTransferModel {
        val t = locality.coerceIn(0f, 1f)
        if (t <= 0f) return copy(reach = null)
        val far = LookTransfer.REACH_FAR
        val near = LookTransfer.REACH_NEAR
        return copy(reach = far * (near / far).pow(t))
    }

    fun tone(lightness: Float): Float {
        val out = LookTransfer.interp1d(lightness, toneX, toneY)
        val r = reach ?: return out
        val limit = LookTransfer.TONE_REACH_RATIO * r
        return lightness + limit * tanh(((out - lightness) / limit).toDouble()).toFloat()
    }

    fun chromaShift(l: Float, a: Float, b: Float): Pair<Float, Float> {
        val bands = bandLightness.size
        val bandPos = LookTransfer.interp1dIndex(l, bandLightness)
        val b0 = bandPos.toInt().coerceIn(0, bands - 2)
        val wb = (bandPos - b0).coerceIn(0f, 1f)

        val (pa, pb) = LookTransfer.latticePositionSingle(a, b)
        val a0 = pa.toInt().coerceIn(0, LookTransfer.AB_CELLS - 2)
        val bIdx0 = pb.toInt().coerceIn(0, LookTransfer.AB_CELLS - 2)
        val wa = (pa - a0).coerceIn(0f, 1f)
        val wbb = (pb - bIdx0).coerceIn(0f, 1f)

        val cells = LookTransfer.AB_CELLS
        var resA = 0f
        var resB = 0f
        for (db0 in 0..1) {
            val fw0 = if (db0 == 0) 1f - wb else wb
            val bi = b0 + db0
            for (da1 in 0..1) {
                val fw1 = fw0 * (if (da1 == 0) 1f - wa else wa)
                val ai = a0 + da1
                for (db2 in 0..1) {
                    val fw = fw1 * (if (db2 == 0) 1f - wbb else wbb)
                    val ci = ((bi * cells + ai) * cells + (bIdx0 + db2)) * 2
                    resA += fw * field[ci]
                    resB += fw * field[ci + 1]
                }
            }
        }

        val castA = (1f - wb) * cast[b0 * 2] + wb * cast[(b0 + 1) * 2]
        val castB = (1f - wb) * cast[b0 * 2 + 1] + wb * cast[(b0 + 1) * 2 + 1]

        val pivA = (1f - wb) * pivot[b0 * 2] + wb * pivot[(b0 + 1) * 2]
        val pivB = (1f - wb) * pivot[b0 * 2 + 1] + wb * pivot[(b0 + 1) * 2 + 1]

        val m00 = (1f - wb) * stretch[b0 * 4] + wb * stretch[(b0 + 1) * 4]
        val m01 = (1f - wb) * stretch[b0 * 4 + 1] + wb * stretch[(b0 + 1) * 4 + 1]
        val m10 = (1f - wb) * stretch[b0 * 4 + 2] + wb * stretch[(b0 + 1) * 4 + 2]
        val m11 = (1f - wb) * stretch[b0 * 4 + 3] + wb * stretch[(b0 + 1) * 4 + 3]

        val linA = m00 * a + m01 * b - pivA
        val linB = m10 * a + m11 * b - pivB

        var shiftA = castA + separation * (linA + resA)
        var shiftB = castB + separation * (linB + resB)

        if (protectVivid > 0f) {
            val chroma = hypot(a, b)
            var kept = protectVivid * ColorSpace.smoothstep(LookTransfer.VIVID_CHROMA_LO, LookTransfer.VIVID_CHROMA_HI, chroma)
            if (protectHue != null) {
                val hue = Math.toDegrees(kotlin.math.atan2(b.toDouble(), a.toDouble())).toFloat()
                val away = abs(((hue - protectHue + 180f) % 360f + 360f) % 360f - 180f)
                kept *= ColorSpace.smoothstep(LookTransfer.PROTECT_HUE_LO, LookTransfer.PROTECT_HUE_HI, away)
            }
            shiftA *= (1f - kept)
            shiftB *= (1f - kept)
        }

        val r = reach
        if (r != null) {
            val size = hypot(shiftA, shiftB)
            if (size > 0f) {
                val ratio = size / r
                val scale = tanh(ratio.toDouble()).toFloat() / max(ratio, 1e-12f)
                shiftA *= scale
                shiftB *= scale
            }
        }
        return Pair(shiftA, shiftB)
    }

    fun apply(colors: FloatArray): FloatArray {
        val n = colors.size / 3
        val lab = FloatArray(colors.size)
        for (i in 0 until n) {
            val idx = i * 3
            ColorSpace.srgbToOklab(colors[idx], colors[idx + 1], colors[idx + 2], lab, idx)
            val lOut = tone(lab[idx])
            val (da, db) = chromaShift(lab[idx], lab[idx + 1], lab[idx + 2])
            lab[idx] = lOut
            lab[idx + 1] += da
            lab[idx + 2] += db
        }
        ColorSpace.gamutCompress(lab)
        val outRgb = FloatArray(colors.size)
        for (i in 0 until n) {
            val idx = i * 3
            ColorSpace.oklabToSrgb(lab[idx].coerceIn(0f, 1f), lab[idx + 1], lab[idx + 2], outRgb, idx)
        }
        return outRgb
    }
}

object LookTransfer {
    private val TONE_QUANTILES = floatArrayOf(0.01f, 0.05f, 0.15f, 0.30f, 0.50f, 0.70f, 0.85f)
    private const val WHITE_QUANTILE = 0.999f
    private const val TONE_SLOPE_LO = 0.35f
    private const val TONE_SLOPE_HI = 3.0f
    private const val TONE_MIN_GAP = 0.01f
    const val TONE_SAMPLES = 129

    const val BANDS = 12
    const val BAND_SAMPLES = 3000
    private const val BAND_MIN_WIDTH = 0.02f
    private const val MIN_BAND_SHARE = 0.004f
    const val SLICES = 48
    private const val BAND_SMOOTHING = 0.7f

    private const val COMPAND = 0.05f
    const val AB_CELLS = 49
    private const val SIGMA_FINE = 1.5f
    private const val SIGMA_COARSE = 6.0f
    private const val FIELD_PRIOR = 2.0f
    private const val FAR_PRIOR = 0.05f

    private const val STRETCH_LO = 0.5f
    private const val STRETCH_HI = 2.0f
    private const val STRETCH_PRIOR = 0.005f

    const val VIVID_CHROMA_LO = 0.04f
    const val VIVID_CHROMA_HI = 0.12f
    private const val MONOCHROME_VIVID_PROTECTION = 0.8f
    const val PROTECT_HUE_LO = 15.0f
    const val PROTECT_HUE_HI = 45.0f
    const val REACH_FAR = 0.30f
    const val REACH_NEAR = 0.02f
    const val TONE_REACH_RATIO = 2.0f

    private const val GOLDEN = 0.6180339887498949

    internal fun latticePositionSingle(a: Float, b: Float): Pair<Float, Float> {
        val denom = hypot(a, b) + COMPAND
        val ca = a / denom
        val cb = b / denom
        val maxIdx = (AB_CELLS - 1).toFloat()
        val pa = ((ca + 1f) * 0.5f * maxIdx).coerceIn(0f, maxIdx)
        val pb = ((cb + 1f) * 0.5f * maxIdx).coerceIn(0f, maxIdx)
        return Pair(pa, pb)
    }

    internal fun interp1d(x: Float, xp: FloatArray, fp: FloatArray): Float {
        if (xp.isEmpty()) return x
        if (x <= xp[0]) return fp[0]
        val last = xp.size - 1
        if (x >= xp[last]) return fp[last]
        var lo = 0
        var hi = last
        while (lo <= hi) {
            val mid = (lo + hi) ushr 1
            if (xp[mid] <= x) lo = mid + 1 else hi = mid - 1
        }
        val k = (lo - 1).coerceIn(0, last - 1)
        val denom = xp[k + 1] - xp[k]
        val t = if (denom > 1e-12f) (x - xp[k]) / denom else 0f
        return fp[k] + t * (fp[k + 1] - fp[k])
    }

    internal fun interp1dIndex(x: Float, xp: FloatArray): Float {
        if (xp.size <= 1) return 0f
        if (x <= xp[0]) return 0f
        val last = xp.size - 1
        if (x >= xp[last]) return last.toFloat()
        var lo = 0
        var hi = last
        while (lo <= hi) {
            val mid = (lo + hi) ushr 1
            if (xp[mid] <= x) lo = mid + 1 else hi = mid - 1
        }
        val k = (lo - 1).coerceIn(0, last - 1)
        val denom = xp[k + 1] - xp[k]
        val t = if (denom > 1e-12f) (x - xp[k]) / denom else 0f
        return k + t
    }

    fun fitToneCurve(sourceL: FloatArray, referenceL: FloatArray): Pair<FloatArray, FloatArray> {
        val sortedSrc = sourceL.copyOf().apply { sort() }
        val sortedRef = referenceL.copyOf().apply { sort() }
        val u = FloatArray(TONE_QUANTILES.size + 1) { i ->
            if (i < TONE_QUANTILES.size) TONE_QUANTILES[i] else WHITE_QUANTILE
        }

        val xs = ArrayList<Float>(u.size + 2).apply { add(0f) }
        val ys = ArrayList<Float>(u.size + 2).apply { add(0f) }

        for (q in u) {
            val xk = quantileSorted(sortedSrc, q)
            val yk = quantileSorted(sortedRef, q)
            val gap = xk - xs.last()
            if (gap <= TONE_MIN_GAP) continue
            xs.add(xk)
            ys.add(yk.coerceIn(ys.last() + TONE_SLOPE_LO * gap, ys.last() + TONE_SLOPE_HI * gap))
        }
        if (xs.last() < 1f - 1e-6f) {
            ys.add(min(1f, ys.last() + (1f - xs.last())))
            xs.add(1f)
        }

        val xGrid = FloatArray(TONE_SAMPLES) { i -> i.toFloat() / (TONE_SAMPLES - 1).toFloat() }
        val yGrid = FloatArray(TONE_SAMPLES)
        SplineInterpolator.evaluateMonotoneCubicSpline(xs.toFloatArray(), ys.toFloatArray(), xGrid, yGrid)
        for (i in yGrid.indices) yGrid[i] = yGrid[i].coerceIn(0f, 1f)
        return Pair(xGrid, yGrid)
    }

    private fun quantileSorted(sorted: FloatArray, q: Float): Float {
        if (sorted.isEmpty()) return q
        val pos = q.coerceIn(0f, 1f) * (sorted.size - 1)
        val idx = pos.toInt().coerceIn(0, max(0, sorted.size - 2))
        val frac = pos - idx
        return if (sorted.size == 1) sorted[0] else sorted[idx] * (1f - frac) + sorted[idx + 1] * frac
    }

    /**
     * Sliced optimal transport on 2D (a, b) distributions.
     * `source` and `target` are packed (n * 2) arrays.
     */
    fun slicedTransport(source: FloatArray, target: FloatArray, slices: Int = SLICES): FloatArray {
        val n = source.size / 2
        val moved = source.copyOf()
        val proj = FloatArray(n)
        val goal = FloatArray(n)
        val order = IntArray(n)

        for (k in 0 until slices) {
            val angle = Math.PI * ((k * GOLDEN) % 1.0)
            val dx = cos(angle).toFloat()
            val dy = sin(angle).toFloat()

            for (i in 0 until n) {
                proj[i] = moved[i * 2] * dx + moved[i * 2 + 1] * dy
                goal[i] = target[i * 2] * dx + target[i * 2 + 1] * dy
                order[i] = i
            }
            goal.sort()
            // Sort indices by proj ascending (primitive merge/tim sort via boxed or insertion/quicksort)
            quickSortIndices(order, proj, 0, n - 1)

            for (rank in 0 until n) {
                val origIdx = order[rank]
                val delta = goal[rank] - proj[origIdx]
                moved[origIdx * 2] += delta * dx
                moved[origIdx * 2 + 1] += delta * dy
            }
        }
        return moved
    }

    private fun quickSortIndices(order: IntArray, keys: FloatArray, lo: Int, hi: Int) {
        if (lo >= hi) return
        var i = lo
        var j = hi
        val pivot = keys[order[(lo + hi) ushr 1]]
        while (i <= j) {
            while (keys[order[i]] < pivot) i++
            while (keys[order[j]] > pivot) j--
            if (i <= j) {
                val tmp = order[i]
                order[i] = order[j]
                order[j] = tmp
                i++
                j--
            }
        }
        if (lo < j) quickSortIndices(order, keys, lo, j)
        if (i < hi) quickSortIndices(order, keys, i, hi)
    }

    private fun resample2D(ab: FloatArray, weights: FloatArray, count: Int): FloatArray {
        val n = weights.size
        val cdf = DoubleArray(n)
        var sum = 0.0
        for (i in 0 until n) {
            sum += max(0.0, weights[i].toDouble())
            cdf[i] = sum
        }
        val out = FloatArray(count * 2)
        if (sum <= 0.0) return out
        var ptr = 0
        for (i in 0 until count) {
            val target = ((i + 0.5) / count.toDouble()) * sum
            while (ptr < n - 1 && cdf[ptr] < target) ptr++
            out[i * 2] = ab[ptr * 2]
            out[i * 2 + 1] = ab[ptr * 2 + 1]
        }
        return out
    }

    private fun fitStretch(points: FloatArray, move: FloatArray): Pair<FloatArray, FloatArray> {
        val n = points.size / 2
        var cx = 0.0
        var cy = 0.0
        for (i in 0 until n) {
            cx += points[i * 2]
            cy += points[i * 2 + 1]
        }
        cx /= max(1, n)
        cy /= max(1, n)

        val priorDiag = n * STRETCH_PRIOR.toDouble() * STRETCH_PRIOR.toDouble()
        var g00 = priorDiag
        var g01 = 0.0
        var g11 = priorDiag
        var m00 = 0.0
        var m01 = 0.0
        var m10 = 0.0
        var m11 = 0.0

        for (i in 0 until n) {
            val x0 = points[i * 2] - cx
            val x1 = points[i * 2 + 1] - cy
            val v0 = move[i * 2].toDouble()
            val v1 = move[i * 2 + 1].toDouble()
            g00 += x0 * x0
            g01 += x0 * x1
            g11 += x1 * x1
            m00 += x0 * v0
            m01 += x0 * v1
            m10 += x1 * v0
            m11 += x1 * v1
        }

        val det = g00 * g11 - g01 * g01
        val invDet = if (abs(det) > 1e-18) 1.0 / det else 0.0
        val ig00 = g11 * invDet
        val ig01 = -g01 * invDet
        val ig11 = g00 * invDet

        // stretch = (G^-1 X^T M)^T => row 0 is (col 0 of G^-1 X^T M)
        val s00 = ig00 * m00 + ig01 * m10
        val s01 = ig01 * m00 + ig11 * m10
        val s10 = ig00 * m01 + ig01 * m11
        val s11 = ig01 * m01 + ig11 * m11

        // Bound singular values of (I + S) via eigendecomposition of symmetric part / SVD
        val linear = floatArrayOf(
            (1.0 + s00).toFloat(), s01.toFloat(),
            s10.toFloat(), (1.0 + s11).toFloat()
        )
        val bounded = boundSingularValues2x2(linear, STRETCH_LO, STRETCH_HI)
        bounded[0] -= 1f
        bounded[3] -= 1f
        return Pair(bounded, floatArrayOf(cx.toFloat(), cy.toFloat()))
    }

    private fun boundSingularValues2x2(m: FloatArray, lo: Float, hi: Float): FloatArray {
        // Compute 2x2 polar/SVD via Jacobi on M^T M
        val a = m[0].toDouble(); val b = m[1].toDouble()
        val c = m[2].toDouble(); val d = m[3].toDouble()
        val ata00 = a * a + c * c
        val ata01 = a * b + c * d
        val ata11 = b * b + d * d
        val (_, vecs) = ColorTransfer.jacobiEigh(doubleArrayOf(ata00, ata01, ata01, ata11), 2)
        // Compute M V = U Sigma
        val v00 = vecs[0][0]; val v01 = vecs[0][1]
        val v10 = vecs[1][0]; val v11 = vecs[1][1]
        val u00 = a * v00 + b * v10; val u10 = c * v00 + d * v10
        val u01 = a * v01 + b * v11; val u11 = c * v01 + d * v11
        val s0 = hypot(u00, u10)
        val s1 = hypot(u01, u11)
        val c0 = s0.coerceIn(lo.toDouble(), hi.toDouble())
        val c1 = s1.coerceIn(lo.toDouble(), hi.toDouble())
        val invS0 = if (s0 > 1e-12) c0 / s0 else 1.0
        val invS1 = if (s1 > 1e-12) c1 / s1 else 1.0
        val bu00 = u00 * invS0; val bu10 = u10 * invS0
        val bu01 = u01 * invS1; val bu11 = u11 * invS1
        return floatArrayOf(
            (bu00 * v00 + bu01 * v01).toFloat(),
            (bu00 * v10 + bu01 * v11).toFloat(),
            (bu10 * v00 + bu11 * v01).toFloat(),
            (bu10 * v10 + bu11 * v11).toFloat()
        )
    }

    private fun gaussianKernel1D(sigma: Float): FloatArray {
        val radius = max(1, ceil(3f * sigma).toInt())
        val k = FloatArray(2 * radius + 1)
        var sum = 0f
        val inv2s2 = -0.5f / (sigma * sigma)
        for (i in k.indices) {
            val d = (i - radius).toFloat()
            val v = exp(d * d * inv2s2)
            k[i] = v
            sum += v
        }
        for (i in k.indices) k[i] /= sum
        return k
    }

    private fun blurLattice2D(data: FloatArray, channels: Int, sigma: Float): FloatArray {
        val kernel = gaussianKernel1D(sigma)
        val r = kernel.size / 2
        val tmp = FloatArray(data.size)
        val out = FloatArray(data.size)
        val cells = AB_CELLS

        // Axis A
        for (ai in 0 until cells) {
            for (bi in 0 until cells) {
                val outOff = (ai * cells + bi) * channels
                for (c in 0 until channels) {
                    var acc = 0f
                    for (ki in kernel.indices) {
                        val sa = (ai + ki - r).coerceIn(0, cells - 1)
                        acc += kernel[ki] * data[(sa * cells + bi) * channels + c]
                    }
                    tmp[outOff + c] = acc
                }
            }
        }
        // Axis B
        for (ai in 0 until cells) {
            for (bi in 0 until cells) {
                val outOff = (ai * cells + bi) * channels
                for (c in 0 until channels) {
                    var acc = 0f
                    for (ki in kernel.indices) {
                        val sb = (bi + ki - r).coerceIn(0, cells - 1)
                        acc += kernel[ki] * tmp[(ai * cells + sb) * channels + c]
                    }
                    out[outOff + c] = acc
                }
            }
        }
        return out
    }

    private fun blurBands(data: FloatArray, stride: Int, sigma: Float): FloatArray {
        val kernel = gaussianKernel1D(sigma)
        val r = kernel.size / 2
        val out = FloatArray(data.size)
        for (m in 0 until BANDS) {
            for (c in 0 until stride) {
                var acc = 0f
                for (ki in kernel.indices) {
                    val sm = (m + ki - r).coerceIn(0, BANDS - 1)
                    acc += kernel[ki] * data[sm * stride + c]
                }
                out[m * stride + c] = acc
            }
        }
        return out
    }

    fun fitLook(
        sourceRgb: ByteArray,
        srcW: Int,
        srcH: Int,
        referenceRgb: ByteArray,
        refW: Int,
        refH: Int
    ): LookTransferModel {
        val (labS, _, _) = KMeans.analysisOklab(sourceRgb, srcW, srcH)
        val (labR, _, _) = KMeans.analysisOklab(referenceRgb, refW, refH)
        val nS = labS.size / 3
        val nR = labR.size / 3

        val srcL = FloatArray(nS) { labS[it * 3] }
        val refL = FloatArray(nR) { labR[it * 3] }
        val srcAb = FloatArray(nS * 2) { i -> labS[(i / 2) * 3 + 1 + (i % 2)] }
        val refAb = FloatArray(nR * 2) { i -> labR[(i / 2) * 3 + 1 + (i % 2)] }

        val (toneX, toneY) = fitToneCurve(srcL, refL)

        val sortedSrcL = srcL.copyOf().apply { sort() }
        val bandL = FloatArray(BANDS)
        for (m in 0 until BANDS) {
            val q = (m + 0.5f) / BANDS.toFloat()
            val c = quantileSorted(sortedSrcL, q) + 1e-6f * m
            bandL[m] = if (m == 0) c else max(bandL[m - 1], c)
        }
        val targetL = FloatArray(BANDS) { m -> interp1d(bandL[m], toneX, toneY) }

        val widthS = FloatArray(BANDS)
        val widthR = FloatArray(BANDS)
        for (m in 0 until BANDS) {
            val gS = when (m) {
                0 -> bandL[1] - bandL[0]
                BANDS - 1 -> bandL[BANDS - 1] - bandL[BANDS - 2]
                else -> 0.5f * (bandL[m + 1] - bandL[m - 1])
            }
            val gR = when (m) {
                0 -> targetL[1] - targetL[0]
                BANDS - 1 -> targetL[BANDS - 1] - targetL[BANDS - 2]
                else -> 0.5f * (targetL[m + 1] - targetL[m - 1])
            }
            widthS[m] = max(gS, BAND_MIN_WIDTH)
            widthR[m] = max(gR, BAND_MIN_WIDTH)
        }

        val latticeStride = AB_CELLS * AB_CELLS * 2
        val field = FloatArray(BANDS * latticeStride)
        val casts = FloatArray(BANDS * 2)
        val stretches = FloatArray(BANDS * 4)
        val pivots = FloatArray(BANDS * 2)
        val trust = FloatArray(BANDS)

        val wS = FloatArray(nS)
        val wR = FloatArray(nR)

        for (m in 0 until BANDS) {
            val invWs2 = -0.5f / (widthS[m] * widthS[m])
            val invWr2 = -0.5f / (widthR[m] * widthR[m])
            for (i in 0 until nS) {
                val d = srcL[i] - bandL[m]
                wS[i] = exp(d * d * invWs2)
            }
            var sumWr = 0.0
            for (i in 0 until nR) {
                val d = refL[i] - targetL[m]
                val w = exp(d * d * invWr2)
                wR[i] = w
                sumWr += w
            }
            val share = (sumWr / max(1, nR).toDouble()).toFloat()
            val tVal = min(1f, share / MIN_BAND_SHARE)
            trust[m] = tVal * tVal
            if (share <= 0f) continue

            val points = resample2D(srcAb, wS, BAND_SAMPLES)
            val goal = resample2D(refAb, wR, BAND_SAMPLES)
            val transported = slicedTransport(points, goal, SLICES)
            val move = FloatArray(BAND_SAMPLES * 2) { i -> trust[m] * (transported[i] - points[i]) }

            var meanA = 0.0
            var meanB = 0.0
            for (i in 0 until BAND_SAMPLES) {
                meanA += move[i * 2]
                meanB += move[i * 2 + 1]
            }
            val castA = (meanA / BAND_SAMPLES).toFloat()
            val castB = (meanB / BAND_SAMPLES).toFloat()
            casts[m * 2] = castA
            casts[m * 2 + 1] = castB

            val moveCentered = FloatArray(BAND_SAMPLES * 2)
            for (i in 0 until BAND_SAMPLES) {
                moveCentered[i * 2] = move[i * 2] - castA
                moveCentered[i * 2 + 1] = move[i * 2 + 1] - castB
            }
            val (mat, centre) = fitStretch(points, moveCentered)
            System.arraycopy(mat, 0, stretches, m * 4, 4)
            val pivA = centre[0] * mat[0] + centre[1] * mat[1]
            val pivB = centre[0] * mat[2] + centre[1] * mat[3]
            pivots[m * 2] = pivA
            pivots[m * 2 + 1] = pivB

            val rest = FloatArray(BAND_SAMPLES * 2)
            for (i in 0 until BAND_SAMPLES) {
                val pa = points[i * 2]
                val pb = points[i * 2 + 1]
                val linA = pa * mat[0] + pb * mat[1] - pivA
                val linB = pa * mat[2] + pb * mat[3] - pivB
                rest[i * 2] = moveCentered[i * 2] - linA
                rest[i * 2 + 1] = moveCentered[i * 2 + 1] - linB
            }

            // Splat onto lattice
            val total = FloatArray(latticeStride)
            val count = FloatArray(AB_CELLS * AB_CELLS)
            val maxCoord = (AB_CELLS - 1).toFloat() - 1e-6f
            for (i in 0 until BAND_SAMPLES) {
                val (pa, pb) = latticePositionSingle(points[i * 2], points[i * 2 + 1])
                val ca = min(pa, maxCoord)
                val cb = min(pb, maxCoord)
                val i0 = ca.toInt().coerceIn(0, AB_CELLS - 2)
                val j0 = cb.toInt().coerceIn(0, AB_CELLS - 2)
                val fa = ca - i0
                val fb = cb - j0
                val ra = rest[i * 2]
                val rb = rest[i * 2 + 1]
                for (da in 0..1) {
                    val wa = if (da == 0) 1f - fa else fa
                    for (db in 0..1) {
                        val w = wa * (if (db == 0) 1f - fb else fb)
                        val cell = (i0 + da) * AB_CELLS + (j0 + db)
                        count[cell] += w
                        total[cell * 2] += w * ra
                        total[cell * 2 + 1] += w * rb
                    }
                }
            }

            val farTotal = blurLattice2D(total, 2, SIGMA_COARSE)
            val farCount = blurLattice2D(count, 1, SIGMA_COARSE)
            val locTotal = blurLattice2D(total, 2, SIGMA_FINE)
            val locCount = blurLattice2D(count, 1, SIGMA_FINE)

            val mOff = m * latticeStride
            for (c in 0 until AB_CELLS * AB_CELLS) {
                val fc = farCount[c] + FAR_PRIOR
                val farA = farTotal[c * 2] / fc
                val farB = farTotal[c * 2 + 1] / fc
                val denom = locCount[c] + FIELD_PRIOR
                field[mOff + c * 2] = (locTotal[c * 2] + FIELD_PRIOR * farA) / denom
                field[mOff + c * 2 + 1] = (locTotal[c * 2 + 1] + FIELD_PRIOR * farB) / denom
            }
        }

        val stats = KMeans.colorStats(referenceRgb, refW, refH)
        val monochrome = stats.isMonochrome
        return LookTransferModel(
            toneX = toneX,
            toneY = toneY,
            bandLightness = bandL,
            cast = blurBands(casts, 2, BAND_SMOOTHING),
            field = blurBands(field, latticeStride, BAND_SMOOTHING),
            bandTrust = trust,
            stretch = blurBands(stretches, 4, BAND_SMOOTHING),
            pivot = blurBands(pivots, 2, BAND_SMOOTHING),
            protectVivid = if (monochrome) MONOCHROME_VIVID_PROTECTION else 0f,
            protectHue = if (monochrome) stats.hue else null
        )
    }
}
