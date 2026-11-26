package com.stealzalut.engine.analysis

import com.stealzalut.engine.color.ColorSpace
import com.stealzalut.engine.zones.KMeans
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Perceptual OKLCH color swatch extracted from an image.
 */
data class OklchColor(
    val l: Float,
    val c: Float,
    val h: Float,
    val weight: Float,
    val hex: String
)

/**
 * Compact lighting and tonal fingerprint of an image in OKLab space.
 */
data class LightingFingerprint(
    val medianLuma: Float,
    val contrastRange: Float,
    val warmthBias: Float,
    val isMonochrome: Boolean
)

/**
 * Supported color harmony modes for reference photo exploration.
 */
enum class ColorHarmonyMode {
    SAME_PALETTE,
    COMPLEMENTARY,
    SPLIT_COMPLEMENTARY
}

/**
 * Harmony-transformed swatches paired with Unsplash color tokens and lighting search keywords.
 */
data class HarmonySuggestion(
    val mode: ColorHarmonyMode,
    val colors: List<OklchColor>,
    val unsplashColors: List<String>,
    val lightingKeywords: List<String>
)

/**
 * Full local color and lighting analysis computed on a <=256px proxy.
 */
data class LocalColorAnalysis(
    val topColors: List<OklchColor>,
    val lighting: LightingFingerprint,
    val dominantHueDeg: Float,
    val analysisTimeMs: Long
)

/**
 * Maps perceptual OKLCH colors and [LightingFingerprint] to the exact 11 Unsplash API `color`
 * query values and compatible English lighting keywords.
 */
object OklchToUnsplashColorMapper {

    val ALL_UNSPLASH_COLORS: List<String> = listOf(
        "black_and_white",
        "black",
        "white",
        "yellow",
        "orange",
        "red",
        "purple",
        "magenta",
        "green",
        "teal",
        "blue"
    )

    fun mapToUnsplashColor(color: OklchColor, isMonochromeImage: Boolean = false): String {
        if (isMonochromeImage) return "black_and_white"
        if (color.c < 0.035f) {
            return when {
                color.l < 0.25f -> "black"
                color.l > 0.80f -> "white"
                else -> "black_and_white"
            }
        }
        val h = ((color.h % 360f) + 360f) % 360f
        return when {
            h >= 345f || h < 42f -> "red"
            h < 80f -> "orange"
            h < 122f -> "yellow"
            h < 168f -> "green"
            h < 218f -> "teal"
            h < 282f -> "blue"
            h < 318f -> "purple"
            else -> "magenta"
        }
    }

    fun lightingKeywords(fingerprint: LightingFingerprint): List<String> {
        if (fingerprint.isMonochrome) {
            return if (fingerprint.contrastRange >= 0.42f) {
                listOf("monochrome", "noir", "dramatic")
            } else {
                listOf("monochrome", "minimal", "soft light")
            }
        }

        val keywords = mutableListOf<String>()
        when {
            fingerprint.medianLuma < 0.36f -> keywords.add("night")
            fingerprint.medianLuma > 0.68f -> keywords.add("bright")
            fingerprint.warmthBias > 0.18f -> keywords.add("golden hour")
            else -> keywords.add("cinematic")
        }

        when {
            fingerprint.contrastRange >= 0.48f -> {
                keywords.add(if (fingerprint.medianLuma < 0.40f) "neon" else "dramatic")
            }
            fingerprint.contrastRange <= 0.28f -> keywords.add("soft light")
            else -> keywords.add("moody")
        }

        if (fingerprint.warmthBias < -0.15f && "neon" !in keywords) {
            keywords.add("cinematic")
        } else if (fingerprint.warmthBias > 0.22f && "golden hour" !in keywords) {
            keywords.add("warm light")
        } else if (keywords.size < 3) {
            keywords.add("editorial")
        }

        return keywords.distinct().take(3)
    }
}

/**
 * Pure-JVM local color and lighting analyzer reusing [KMeans] at <=256px resolution.
 */
object LocalColorAnalyzer {

    private const val HIST_BINS = 256
    private const val DEFAULT_COLOR_COUNT = 5

    fun analyze(
        imageRgb: ByteArray,
        width: Int,
        height: Int,
        colorCount: Int = DEFAULT_COLOR_COUNT
    ): LocalColorAnalysis {
        require(width > 0 && height > 0) { "Image dimensions must be positive" }
        require(imageRgb.size >= width * height * 3) { "Image buffer smaller than width * height * 3" }

        val startNs = System.nanoTime()
        val (lab, smallW, smallH) = KMeans.analysisOklab(imageRgb, width, height)
        val n = smallW * smallH
        val k = colorCount.coerceIn(1, min(16, n))

        val labels = if (k == 1) IntArray(n) else KMeans.kmeansOklab(lab, k)

        val sumL = DoubleArray(k)
        val sumA = DoubleArray(k)
        val sumB = DoubleArray(k)
        val counts = IntArray(k)

        val lHist = IntArray(HIST_BINS)
        var warmthSum = 0.0
        var chromaSum = 0.0
        var coloredCount = 0

        for (i in 0 until n) {
            val l = lab[i * 3]
            val a = lab[i * 3 + 1]
            val b = lab[i * 3 + 2]

            val cl = labels[i].coerceIn(0, k - 1)
            counts[cl]++
            sumL[cl] += l
            sumA[cl] += a
            sumB[cl] += b

            val bin = (l.coerceIn(0f, 1f) * (HIST_BINS - 1)).toInt()
            lHist[bin]++

            warmthSum += (0.4f * a + b) / 0.15f
            val ch = sqrt(a * a + b * b)
            chromaSum += ch
            if (ch >= 0.05f) coloredCount++
        }

        val oklchOut = FloatArray(3)
        val topColors = (0 until k)
            .filter { counts[it] > 0 }
            .map { cl ->
                val cnt = counts[cl].toFloat()
                val meanL = (sumL[cl] / cnt).toFloat().coerceIn(0f, 1f)
                val meanA = (sumA[cl] / cnt).toFloat()
                val meanB = (sumB[cl] / cnt).toFloat()
                ColorSpace.oklabToOklch(meanL, meanA, meanB, oklchOut, 0)
                val hex = KMeans.toHex(floatArrayOf(meanL, meanA, meanB))
                OklchColor(
                    l = oklchOut[0],
                    c = oklchOut[1],
                    h = oklchOut[2],
                    weight = cnt / n.toFloat(),
                    hex = hex
                )
            }
            .sortedByDescending { it.weight }

        val p10 = histogramPercentile(lHist, n, 0.10f)
        val p50 = histogramPercentile(lHist, n, 0.50f)
        val p90 = histogramPercentile(lHist, n, 0.90f)
        val contrastRange = max(0f, p90 - p10)
        val warmthBias = (warmthSum / max(1, n)).toFloat().coerceIn(-1f, 1f)
        val coloredFraction = coloredCount.toFloat() / max(1, n).toFloat()
        val meanChroma = (chromaSum / max(1, n)).toFloat()
        val isMonochrome = coloredFraction < 0.05f || meanChroma < 0.025f

        val lighting = LightingFingerprint(
            medianLuma = p50,
            contrastRange = contrastRange,
            warmthBias = warmthBias,
            isMonochrome = isMonochrome
        )

        val dominantHueDeg = topColors
            .filter { it.c >= 0.03f }
            .maxByOrNull { it.weight * (0.5f + it.c * 4f) }
            ?.h
            ?: topColors.firstOrNull()?.h
            ?: 0f

        val elapsedMs = max(1L, (System.nanoTime() - startNs) / 1_000_000L)
        return LocalColorAnalysis(
            topColors = topColors,
            lighting = lighting,
            dominantHueDeg = dominantHueDeg,
            analysisTimeMs = elapsedMs
        )
    }

    fun harmonies(
        analysis: LocalColorAnalysis,
        mode: ColorHarmonyMode
    ): HarmonySuggestion {
        val transformed = when (mode) {
            ColorHarmonyMode.SAME_PALETTE -> analysis.topColors
            ColorHarmonyMode.COMPLEMENTARY -> analysis.topColors.map { shiftHue(it, 180f) }
            ColorHarmonyMode.SPLIT_COMPLEMENTARY -> analysis.topColors.mapIndexed { index, color ->
                val delta = if (index % 2 == 0) 150f else 210f
                shiftHue(color, delta)
            }
        }

        val dedupedPairs = transformed
            .map { color ->
                color to OklchToUnsplashColorMapper.mapToUnsplashColor(color, analysis.lighting.isMonochrome)
            }
            .distinctBy { it.second }
        val keywords = OklchToUnsplashColorMapper.lightingKeywords(analysis.lighting)

        return HarmonySuggestion(
            mode = mode,
            colors = dedupedPairs.map { it.first },
            unsplashColors = dedupedPairs.map { it.second },
            lightingKeywords = keywords
        )
    }

    private fun shiftHue(color: OklchColor, deltaDeg: Float): OklchColor {
        if (color.c < 0.025f) return color
        val newHue = ((color.h + deltaDeg) % 360f + 360f) % 360f
        val lab = FloatArray(3)
        ColorSpace.oklchToOklab(color.l, color.c, newHue, lab, 0)
        ColorSpace.gamutCompress(lab)
        val oklch = FloatArray(3)
        ColorSpace.oklabToOklch(lab[0], lab[1], lab[2], oklch, 0)
        val hex = KMeans.toHex(lab)
        return OklchColor(
            l = oklch[0],
            c = oklch[1],
            h = newHue,
            weight = color.weight,
            hex = hex
        )
    }

    private fun histogramPercentile(hist: IntArray, total: Int, percentile: Float): Float {
        if (total <= 0) return 0f
        val target = (total * percentile.coerceIn(0f, 1f)).toInt().coerceAtLeast(1)
        var acc = 0
        for (i in hist.indices) {
            acc += hist[i]
            if (acc >= target) {
                return i.toFloat() / (hist.size - 1).toFloat()
            }
        }
        return 1f
    }
}
