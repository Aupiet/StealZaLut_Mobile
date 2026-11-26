package com.stealzalut.engine.color

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.pow

/**
 * RGB colour spaces a `.cube` LUT can be encoded for.
 * Mirrors upstream `stealzalut/core/rgb_spaces.py` using published chromaticities
 * and Bradford D50->D65 chromatic adaptation.
 */
class RgbSpace(
    val key: String,
    val label: String,
    val hostName: String,
    val toLinearSrgb: FloatArray, // 3x3 row-major
    val decode: (Float) -> Float,
    val encode: (Float) -> Float,
    val wide: Boolean
) {
    private val fromLinearSrgb: FloatArray = invert3x3(toLinearSrgb)

    fun toOklab(rgb: FloatArray): FloatArray {
        val n = rgb.size / 3
        val out = FloatArray(rgb.size)
        val m = toLinearSrgb
        for (i in 0 until n) {
            val idx = i * 3
            val lr = decode(rgb[idx])
            val lg = decode(rgb[idx + 1])
            val lb = decode(rgb[idx + 2])

            val sr = (m[0] * lr + m[1] * lg + m[2] * lb).coerceIn(0f, 1f)
            val sg = (m[3] * lr + m[4] * lg + m[5] * lb).coerceIn(0f, 1f)
            val sb = (m[6] * lr + m[7] * lg + m[8] * lb).coerceIn(0f, 1f)

            val l0 = 0.4122214708f * sr + 0.5363325363f * sg + 0.0514459929f * sb
            val m0 = 0.2119034982f * sr + 0.6806995451f * sg + 0.1073969566f * sb
            val s0 = 0.0883024619f * sr + 0.2817188376f * sg + 0.6299787005f * sb

            val lc = kotlin.math.cbrt(max(0f, l0))
            val mc = kotlin.math.cbrt(max(0f, m0))
            val sc = kotlin.math.cbrt(max(0f, s0))

            out[idx] = 0.2104542553f * lc + 0.7936177850f * mc - 0.0040720468f * sc
            out[idx + 1] = 1.9779984951f * lc - 2.4285922050f * mc + 0.4505937099f * sc
            out[idx + 2] = 0.0259040371f * lc + 0.7827717662f * mc - 0.8086757660f * sc
        }
        return out
    }

    fun fromOklab(lab: FloatArray): FloatArray {
        val n = lab.size / 3
        val out = FloatArray(lab.size)
        val inv = fromLinearSrgb
        for (i in 0 until n) {
            val idx = i * 3
            val l = lab[idx]
            val a = lab[idx + 1]
            val b = lab[idx + 2]

            val lc = l + 0.3963377774f * a + 0.2158037573f * b
            val mc = l - 0.1055613458f * a - 0.0638541728f * b
            val sc = l - 0.0894841775f * a - 1.2914855480f * b

            val l0 = lc * lc * lc
            val m0 = mc * mc * mc
            val s0 = sc * sc * sc

            val sr = +4.0767439362f * l0 - 3.3077115913f * m0 + 0.2309699294f * s0
            val sg = -1.2684380046f * l0 + 2.6097574011f * m0 - 0.3413193965f * s0
            val sb = -0.0041960863f * l0 - 0.7034186147f * m0 + 1.7076147010f * s0

            val lr = inv[0] * sr + inv[1] * sg + inv[2] * sb
            val lg = inv[3] * sr + inv[4] * sg + inv[5] * sb
            val lb = inv[6] * sr + inv[7] * sg + inv[8] * sb

            out[idx] = encode(max(0f, lr)).coerceIn(0f, 1f)
            out[idx + 1] = encode(max(0f, lg)).coerceIn(0f, 1f)
            out[idx + 2] = encode(max(0f, lb)).coerceIn(0f, 1f)
        }
        return out
    }

    /**
     * Converts a 3D LUT grid computed in [SRGB] into this target [RgbSpace]
     * (input coordinates decoded in this space -> sRGB LUT -> re-encoded in this space).
     */
    fun convertSrgbLutToThisSpace(
        srgbLut: FloatArray,
        lutSize: Int,
        evaluator: (r: Float, g: Float, b: Float) -> FloatArray
    ): FloatArray {
        if (key == RgbSpaces.SRGB.key) return srgbLut
        val count = lutSize * lutSize * lutSize
        val out = FloatArray(count * 3)
        val step = if (lutSize > 1) 1f / (lutSize - 1f) else 0f
        val m = toLinearSrgb
        val inv = fromLinearSrgb
        var idx = 0
        for (bi in 0 until lutSize) {
            val bEnc = bi * step
            val lb = decode(bEnc)
            for (gi in 0 until lutSize) {
                val gEnc = gi * step
                val lg = decode(gEnc)
                for (ri in 0 until lutSize) {
                    val rEnc = ri * step
                    val lr = decode(rEnc)

                    val srLin = (m[0] * lr + m[1] * lg + m[2] * lb).coerceIn(0f, 1f)
                    val sgLin = (m[3] * lr + m[4] * lg + m[5] * lb).coerceIn(0f, 1f)
                    val sbLin = (m[6] * lr + m[7] * lg + m[8] * lb).coerceIn(0f, 1f)

                    val srgbInR = ColorSpace.linearToSrgb(srLin).coerceIn(0f, 1f)
                    val srgbInG = ColorSpace.linearToSrgb(sgLin).coerceIn(0f, 1f)
                    val srgbInB = ColorSpace.linearToSrgb(sbLin).coerceIn(0f, 1f)

                    val gradedSrgb = evaluator(srgbInR, srgbInG, srgbInB)
                    val gsR = ColorSpace.srgbToLinear(gradedSrgb[0])
                    val gsG = ColorSpace.srgbToLinear(gradedSrgb[1])
                    val gsB = ColorSpace.srgbToLinear(gradedSrgb[2])

                    val outLr = inv[0] * gsR + inv[1] * gsG + inv[2] * gsB
                    val outLg = inv[3] * gsR + inv[4] * gsG + inv[5] * gsB
                    val outLb = inv[6] * gsR + inv[7] * gsG + inv[8] * gsB

                    out[idx] = encode(max(0f, outLr)).coerceIn(0f, 1f)
                    out[idx + 1] = encode(max(0f, outLg)).coerceIn(0f, 1f)
                    out[idx + 2] = encode(max(0f, outLb)).coerceIn(0f, 1f)
                    idx += 3
                }
            }
        }
        return out
    }

    companion object {
        private fun invert3x3(m: FloatArray): FloatArray {
            val a00 = m[0]; val a01 = m[1]; val a02 = m[2]
            val a10 = m[3]; val a11 = m[4]; val a12 = m[5]
            val a20 = m[6]; val a21 = m[7]; val a22 = m[8]
            val c00 = a11 * a22 - a12 * a21
            val c01 = a12 * a20 - a10 * a22
            val c02 = a10 * a21 - a11 * a20
            val det = a00 * c00 + a01 * c01 + a02 * c02
            val invDet = if (abs(det) > 1e-12f) 1f / det else 1f
            return floatArrayOf(
                c00 * invDet, (a02 * a21 - a01 * a22) * invDet, (a01 * a12 - a02 * a11) * invDet,
                c01 * invDet, (a00 * a22 - a02 * a20) * invDet, (a02 * a10 - a00 * a12) * invDet,
                c02 * invDet, (a01 * a20 - a00 * a21) * invDet, (a00 * a11 - a01 * a10) * invDet
            )
        }
    }
}

object RgbSpaces {
    private val D65 = Pair(0.3127, 0.3290)
    private val D50 = Pair(0.3457, 0.3585)

    private val BRADFORD = arrayOf(
        doubleArrayOf(0.8951, 0.2664, -0.1614),
        doubleArrayOf(-0.7502, 1.7135, 0.0367),
        doubleArrayOf(0.0389, -0.0685, 1.0296)
    )

    private fun xyToXyz(xy: Pair<Double, Double>): DoubleArray {
        val (x, y) = xy
        return doubleArrayOf(x / y, 1.0, (1.0 - x - y) / y)
    }

    private fun invert3x3Double(m: Array<DoubleArray>): Array<DoubleArray> {
        val a00 = m[0][0]; val a01 = m[0][1]; val a02 = m[0][2]
        val a10 = m[1][0]; val a11 = m[1][1]; val a12 = m[1][2]
        val a20 = m[2][0]; val a21 = m[2][1]; val a22 = m[2][2]
        val c00 = a11 * a22 - a12 * a21
        val c01 = a12 * a20 - a10 * a22
        val c02 = a10 * a21 - a11 * a20
        val det = a00 * c00 + a01 * c01 + a02 * c02
        val invDet = 1.0 / det
        return arrayOf(
            doubleArrayOf(c00 * invDet, (a02 * a21 - a01 * a22) * invDet, (a01 * a12 - a02 * a11) * invDet),
            doubleArrayOf(c01 * invDet, (a00 * a22 - a02 * a20) * invDet, (a02 * a10 - a00 * a12) * invDet),
            doubleArrayOf(c02 * invDet, (a01 * a20 - a00 * a21) * invDet, (a00 * a11 - a01 * a10) * invDet)
        )
    }

    private fun matMul3(a: Array<DoubleArray>, b: Array<DoubleArray>): Array<DoubleArray> {
        return Array(3) { r ->
            DoubleArray(3) { c ->
                a[r][0] * b[0][c] + a[r][1] * b[1][c] + a[r][2] * b[2][c]
            }
        }
    }

    private fun matVec3(a: Array<DoubleArray>, v: DoubleArray): DoubleArray {
        return doubleArrayOf(
            a[0][0] * v[0] + a[0][1] * v[1] + a[0][2] * v[2],
            a[1][0] * v[0] + a[1][1] * v[1] + a[1][2] * v[2],
            a[2][0] * v[0] + a[2][1] * v[1] + a[2][2] * v[2]
        )
    }

    private fun rgbToXyz(primaries: Array<Pair<Double, Double>>, white: Pair<Double, Double>): Array<DoubleArray> {
        val cols = Array(3) { r ->
            DoubleArray(3) { c ->
                xyToXyz(primaries[c])[r]
            }
        }
        val invCols = invert3x3Double(cols)
        val scale = matVec3(invCols, xyToXyz(white))
        return Array(3) { r ->
            DoubleArray(3) { c -> cols[r][c] * scale[c] }
        }
    }

    private fun adaptation(srcWhite: Pair<Double, Double>, dstWhite: Pair<Double, Double>): Array<DoubleArray> {
        val src = matVec3(BRADFORD, xyToXyz(srcWhite))
        val dst = matVec3(BRADFORD, xyToXyz(dstWhite))
        val diag = arrayOf(
            doubleArrayOf(dst[0] / src[0], 0.0, 0.0),
            doubleArrayOf(0.0, dst[1] / src[1], 0.0),
            doubleArrayOf(0.0, 0.0, dst[2] / src[2])
        )
        return matMul3(invert3x3Double(BRADFORD), matMul3(diag, BRADFORD))
    }

    private val SRGB_PRIMARIES = arrayOf(Pair(0.64, 0.33), Pair(0.30, 0.60), Pair(0.15, 0.06))
    private val XYZ_TO_SRGB = invert3x3Double(rgbToXyz(SRGB_PRIMARIES, D65))

    private fun toLinearSrgbMatrix(
        primaries: Array<Pair<Double, Double>>,
        white: Pair<Double, Double>
    ): FloatArray {
        var mat = rgbToXyz(primaries, white)
        if (white != D65) {
            mat = matMul3(adaptation(white, D65), mat)
        }
        val res = matMul3(XYZ_TO_SRGB, mat)
        return floatArrayOf(
            res[0][0].toFloat(), res[0][1].toFloat(), res[0][2].toFloat(),
            res[1][0].toFloat(), res[1][1].toFloat(), res[1][2].toFloat(),
            res[2][0].toFloat(), res[2][1].toFloat(), res[2][2].toFloat()
        )
    }

    private val IDENTITY = floatArrayOf(1f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 1f)
    private val P3_MAT = toLinearSrgbMatrix(arrayOf(Pair(0.680, 0.320), Pair(0.265, 0.690), Pair(0.150, 0.060)), D65)
    private val ADOBE_MAT = toLinearSrgbMatrix(arrayOf(Pair(0.64, 0.33), Pair(0.21, 0.71), Pair(0.15, 0.06)), D65)
    private val PROPHOTO_MAT = toLinearSrgbMatrix(arrayOf(Pair(0.7347, 0.2653), Pair(0.1596, 0.8404), Pair(0.0366, 0.0001)), D50)

    private fun gammaDecode(exp: Float): (Float) -> Float = { c -> max(0f, c).pow(exp) }
    private fun gammaEncode(exp: Float): (Float) -> Float = { c -> max(0f, c).pow(1f / exp) }

    val SRGB = RgbSpace(
        key = "srgb",
        label = "sRGB",
        hostName = "sRGB",
        toLinearSrgb = IDENTITY,
        decode = { ColorSpace.srgbToLinear(it) },
        encode = { ColorSpace.linearToSrgb(it) },
        wide = false
    )

    val DISPLAY_P3 = RgbSpace(
        key = "display-p3",
        label = "Display P3",
        hostName = "Display P3",
        toLinearSrgb = P3_MAT,
        decode = { ColorSpace.srgbToLinear(it) },
        encode = { ColorSpace.linearToSrgb(it) },
        wide = true
    )

    val ADOBE_RGB = RgbSpace(
        key = "adobe-rgb",
        label = "Adobe RGB (1998)",
        hostName = "Adobe RGB",
        toLinearSrgb = ADOBE_MAT,
        decode = gammaDecode(563f / 256f),
        encode = gammaEncode(563f / 256f),
        wide = true
    )

    val PROPHOTO_RGB = RgbSpace(
        key = "prophoto",
        label = "ProPhoto RGB",
        hostName = "ProPhoto RGB",
        toLinearSrgb = PROPHOTO_MAT,
        decode = { c ->
            val v = max(0f, c)
            if (v < 16f / 512f) v / 16f else v.pow(1.8f)
        },
        encode = { c ->
            val v = max(0f, c)
            if (v < 1f / 512f) 16f * v else v.pow(1f / 1.8f)
        },
        wide = true
    )

    val REC709 = RgbSpace(
        key = "rec709-g24",
        label = "Rec.709, gamma 2.4",
        hostName = "Rec.709 Gamma 2.4",
        toLinearSrgb = IDENTITY,
        decode = gammaDecode(2.4f),
        encode = gammaEncode(2.4f),
        wide = false
    )

    val CUBE_SPACES: List<RgbSpace> = listOf(SRGB, DISPLAY_P3, ADOBE_RGB, REC709)

    fun spaceByKey(key: String): RgbSpace {
        return CUBE_SPACES.firstOrNull { it.key == key }
            ?: if (key == PROPHOTO_RGB.key) PROPHOTO_RGB else SRGB
    }
}
