package com.stealzalut.mobile.domain

import com.stealzalut.engine.analysis.ColorHarmonyMode
import com.stealzalut.engine.analysis.LightingFingerprint
import com.stealzalut.engine.analysis.LocalColorAnalysis
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class CatalogSearchEngineTest {

    private fun item(
        id: String,
        title: String,
        lightingTag: String,
        orientation: String,
        meanLuma: Float,
        contrastStd: Float,
        warmthBias: Float,
        hasSkinFriendlyPalette: Boolean = false,
        colorTags: List<String> = emptyList(),
        complementaryTags: List<String> = emptyList(),
        labels: List<String> = emptyList()
    ) = CatalogReferenceItem(
        id = id,
        title = title,
        category = "cinema",
        refPath = "refs/$id.webp",
        thumbPath = "thumbs/$id.webp",
        orientation = orientation,
        lightingTag = lightingTag,
        meanLuma = meanLuma,
        contrastStd = contrastStd,
        chromaMean = 0.08f,
        warmthBias = warmthBias,
        isMonochrome = false,
        hasSkinFriendlyPalette = hasSkinFriendlyPalette,
        dominantHexes = listOf("#112233"),
        colorTags = colorTags,
        complementaryTags = complementaryTags,
        labels = labels
    )

    @Test
    fun `rankForSource prioritizes night references for night photo and applies skin bonus`() {
        val nightRef = item(
            id = "night_neon",
            title = "Tokyo Neon Rain",
            lightingTag = "night",
            orientation = "portrait",
            meanLuma = 0.24f,
            contrastStd = 0.44f,
            warmthBias = -0.06f,
            hasSkinFriendlyPalette = false
        )
        val dayRef = item(
            id = "bright_beach",
            title = "Midday Beach",
            lightingTag = "daylight",
            orientation = "landscape",
            meanLuma = 0.78f,
            contrastStd = 0.25f,
            warmthBias = 0.14f,
            hasSkinFriendlyPalette = false
        )
        val nightPortraitSkin = item(
            id = "night_portrait",
            title = "Midnight Portrait",
            lightingTag = "night",
            orientation = "portrait",
            meanLuma = 0.26f,
            contrastStd = 0.43f,
            warmthBias = -0.05f,
            hasSkinFriendlyPalette = true
        )

        val analysis = LocalColorAnalysis(
            topColors = emptyList(),
            lighting = LightingFingerprint(
                medianLuma = 0.24f,
                contrastRange = 0.44f,
                warmthBias = -0.06f,
                isMonochrome = false
            ),
            dominantHueDeg = 220f,
            analysisTimeMs = 4L
        )

        val noFaceRanked = CatalogSearchEngine.rankForSource(
            items = listOf(dayRef, nightPortraitSkin, nightRef),
            analysis = analysis,
            hasFace = false
        )
        assertEquals("night_neon", noFaceRanked.first().item.id)
        assertEquals("bright_beach", noFaceRanked.last().item.id)

        val faceRanked = CatalogSearchEngine.rankForSource(
            items = listOf(dayRef, nightRef, nightPortraitSkin),
            analysis = analysis,
            hasFace = true
        )
        assertEquals("night_portrait", faceRanked.first().item.id)
        assertTrue(faceRanked.first().compatibilityScore >= 95)
    }

    @Test
    fun `filter supports harmony mode color tags lighting orientation and query synonyms`() {
        val cyber = item(
            id = "cyber",
            title = "Shibuya Nights",
            lightingTag = "night",
            orientation = "portrait",
            meanLuma = 0.25f,
            contrastStd = 0.45f,
            warmthBias = -0.10f,
            colorTags = listOf("teal", "blue"),
            complementaryTags = listOf("orange", "red"),
            labels = listOf("night", "nuit", "neon", "urban", "cyberpunk", "portrait")
        )
        val sunset = item(
            id = "sunset",
            title = "Amalfi Coast",
            lightingTag = "golden",
            orientation = "landscape",
            meanLuma = 0.62f,
            contrastStd = 0.35f,
            warmthBias = 0.20f,
            colorTags = listOf("orange", "yellow"),
            complementaryTags = listOf("blue", "teal"),
            labels = listOf("golden", "sunset", "chaud", "argentique", "landscape")
        )
        val items = listOf(cyber, sunset)

        // Same palette matches item.colorTags
        val sameOrange = CatalogSearchEngine.filter(
            items = items,
            colorTag = "orange",
            harmonyMode = ColorHarmonyMode.SAME_PALETTE
        )
        assertEquals(listOf("sunset"), sameOrange.map { it.id })

        // Complementary matches item.complementaryTags (+180 deg)
        val compOrange = CatalogSearchEngine.filter(
            items = items,
            colorTag = "orange",
            harmonyMode = ColorHarmonyMode.COMPLEMENTARY
        )
        assertEquals(listOf("cyber"), compOrange.map { it.id })

        // Orientation + lighting filter
        val nightPortrait = CatalogSearchEngine.filter(
            items = items,
            lightingTag = "night",
            orientation = "portrait"
        )
        assertEquals(listOf("cyber"), nightPortrait.map { it.id })

        // Query with mood chip synonyms ("golden hour", "analog film")
        val goldenMatch = CatalogSearchEngine.filter(items = items, query = "golden hour")
        assertEquals(listOf("sunset"), goldenMatch.map { it.id })

        val analogMatch = CatalogSearchEngine.filter(items = items, query = "analog film")
        assertEquals(listOf("sunset"), analogMatch.map { it.id })
    }
}
