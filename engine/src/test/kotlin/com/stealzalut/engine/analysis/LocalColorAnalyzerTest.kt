package com.stealzalut.engine.analysis

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import kotlin.math.abs

class LocalColorAnalyzerTest {

    private fun buildImage(w: Int, h: Int, pixelFn: (x: Int, y: Int) -> Triple<Int, Int, Int>): ByteArray {
        val out = ByteArray(w * h * 3)
        var idx = 0
        for (y in 0 until h) {
            for (x in 0 until w) {
                val (r, g, b) = pixelFn(x, y)
                out[idx++] = r.coerceIn(0, 255).toByte()
                out[idx++] = g.coerceIn(0, 255).toByte()
                out[idx++] = b.coerceIn(0, 255).toByte()
            }
        }
        return out
    }

    @Test
    fun `analyze extracts top 5 oklch colors sorted by weight with valid hex`() {
        val img = buildImage(64, 64) { x, y ->
            when {
                y < 32 && x < 32 -> Triple(220, 90, 20)   // Orange
                y < 32 -> Triple(20, 120, 210)            // Blue
                x < 24 -> Triple(30, 170, 90)             // Green
                x < 48 -> Triple(240, 210, 40)            // Yellow
                else -> Triple(150, 40, 180)              // Purple
            }
        }

        val analysis = LocalColorAnalyzer.analyze(img, 64, 64, colorCount = 5)
        assertEquals(5, analysis.topColors.size)
        for (i in 0 until analysis.topColors.size - 1) {
            assertTrue(analysis.topColors[i].weight >= analysis.topColors[i + 1].weight)
        }
        analysis.topColors.forEach { swatch ->
            assertTrue(swatch.hex.matches(Regex("^#[0-9a-fA-F]{6}$")), "Invalid hex: ${swatch.hex}")
            assertTrue(swatch.l in 0f..1f)
            assertTrue(swatch.h in 0f..360f)
        }
        assertFalse(analysis.lighting.isMonochrome)
    }

    @Test
    fun `lighting fingerprint detects dark high-contrast cool image and monochrome image`() {
        val darkCool = buildImage(40, 40) { _, y ->
            if (y < 30) Triple(12, 24, 48) else Triple(210, 225, 245)
        }
        val darkAnalysis = LocalColorAnalyzer.analyze(darkCool, 40, 40)
        assertTrue(darkAnalysis.lighting.medianLuma < 0.40f)
        assertTrue(darkAnalysis.lighting.contrastRange > 0.40f)
        assertTrue(darkAnalysis.lighting.warmthBias < 0f)
        assertFalse(darkAnalysis.lighting.isMonochrome)

        val mono = buildImage(40, 40) { x, _ ->
            val v = (x * 6).coerceIn(0, 255)
            Triple(v, v, v)
        }
        val monoAnalysis = LocalColorAnalyzer.analyze(mono, 40, 40)
        assertTrue(monoAnalysis.lighting.isMonochrome)
        val suggestion = LocalColorAnalyzer.harmonies(monoAnalysis, ColorHarmonyMode.SAME_PALETTE)
        assertTrue(suggestion.unsplashColors.all { it == "black_and_white" })
        assertTrue(suggestion.lightingKeywords.contains("monochrome"))
    }

    @Test
    fun `harmonies compute +180 complementary and +-150 split complementary angles`() {
        val blueCyan = buildImage(32, 32) { _, _ -> Triple(20, 95, 210) }
        val analysis = LocalColorAnalyzer.analyze(blueCyan, 32, 32, colorCount = 3)
        val same = LocalColorAnalyzer.harmonies(analysis, ColorHarmonyMode.SAME_PALETTE)
        val comp = LocalColorAnalyzer.harmonies(analysis, ColorHarmonyMode.COMPLEMENTARY)
        val split = LocalColorAnalyzer.harmonies(analysis, ColorHarmonyMode.SPLIT_COMPLEMENTARY)

        val origHue = same.colors.first().h
        val compHue = comp.colors.first().h
        val diffComp = abs(((compHue - origHue - 180f + 540f) % 360f) - 180f)
        assertTrue(diffComp < 1.5f, "Expected ~180 deg shift, got orig=$origHue comp=$compHue")

        val splitHue0 = split.colors.first().h
        val diffSplit0 = abs(((splitHue0 - origHue - 150f + 540f) % 360f) - 180f)
        assertTrue(diffSplit0 < 1.5f, "Expected ~150 deg shift, got orig=$origHue split=$splitHue0")
    }

    @Test
    fun `mapper covers all 11 official unsplash color tokens`() {
        val sampleSwatches = listOf(
            OklchColor(0.50f, 0.01f, 0f, 0.1f, "#808080"),   // black_and_white
            OklchColor(0.10f, 0.01f, 0f, 0.1f, "#111111"),   // black
            OklchColor(0.95f, 0.01f, 0f, 0.1f, "#f4f4f4"),   // white
            OklchColor(0.85f, 0.16f, 100f, 0.1f, "#e5d020"), // yellow
            OklchColor(0.70f, 0.16f, 55f, 0.1f, "#e67e22"),  // orange
            OklchColor(0.55f, 0.20f, 25f, 0.1f, "#d93025"),  // red
            OklchColor(0.50f, 0.18f, 300f, 0.1f, "#8e44ad"), // purple
            OklchColor(0.62f, 0.20f, 330f, 0.1f, "#d81b60"), // magenta
            OklchColor(0.65f, 0.16f, 145f, 0.1f, "#22c55e"), // green
            OklchColor(0.65f, 0.12f, 190f, 0.1f, "#00acc1"), // teal
            OklchColor(0.50f, 0.18f, 255f, 0.1f, "#1e88e5")  // blue
        )

        val mapped = sampleSwatches.map { OklchToUnsplashColorMapper.mapToUnsplashColor(it) }.toSet()
        assertEquals(OklchToUnsplashColorMapper.ALL_UNSPLASH_COLORS.toSet(), mapped)
    }

    @Test
    fun `harmonies deduplicate color tokens strictly by string name`() {
        val multiBlueOrange = buildImage(64, 64) { x, y ->
            when {
                x < 20 -> Triple(18, 88, 200)   // blue 1
                x < 40 -> Triple(35, 110, 235)  // blue 2
                y < 32 -> Triple(225, 105, 25)  // orange 1
                else -> Triple(240, 130, 45)    // orange 2
            }
        }
        val analysis = LocalColorAnalyzer.analyze(multiBlueOrange, 64, 64, colorCount = 5)
        for (mode in ColorHarmonyMode.entries) {
            val suggestion = LocalColorAnalyzer.harmonies(analysis, mode)
            assertEquals(suggestion.colors.size, suggestion.unsplashColors.size)
            assertEquals(
                suggestion.unsplashColors.distinct(),
                suggestion.unsplashColors,
                "Expected strictly deduplicated color tokens for mode=$mode"
            )
        }
    }
}
