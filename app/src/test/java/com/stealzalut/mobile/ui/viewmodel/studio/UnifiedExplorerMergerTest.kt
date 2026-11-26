package com.stealzalut.mobile.ui.viewmodel.studio

import com.stealzalut.engine.analysis.ColorHarmonyMode
import com.stealzalut.mobile.domain.CatalogReferenceItem
import com.stealzalut.mobile.domain.CatalogSourceKind
import com.stealzalut.mobile.domain.RemoteReferencePhoto
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class UnifiedExplorerMergerTest {

    private fun sampleCatalogItem(
        id: String,
        title: String,
        orientation: String = "portrait",
        colorTags: List<String> = listOf("teal", "orange")
    ): CatalogReferenceItem = CatalogReferenceItem(
        id = id,
        title = title,
        category = "night",
        refPath = "catalog/$id.webp",
        thumbPath = "catalog/${id}_t.webp",
        orientation = orientation,
        lightingTag = "night",
        meanLuma = 0.28f,
        contrastStd = 0.45f,
        chromaMean = 0.14f,
        warmthBias = -0.1f,
        isMonochrome = false,
        hasSkinFriendlyPalette = true,
        dominantHexes = listOf("#093545", "#D97A2B"),
        dominantHues = listOf(195f, 28f),
        colorTags = colorTags,
        complementaryTags = listOf("orange", "teal"),
        labels = listOf(title.lowercase(), "night")
    )

    private fun sampleRemotePhoto(id: String, title: String, score: Int): RemoteReferencePhoto =
        RemoteReferencePhoto(
            id = id,
            title = title,
            thumbUrl = "https://example.com/$id/t.jpg",
            smallUrl = "https://example.com/$id/s.jpg",
            rawUrl = "https://example.com/$id/r.jpg",
            downloadLocationUrl = "",
            photographerName = "Tester",
            photographerUsername = "tester",
            photographerProfileUrl = "",
            unsplashPageUrl = "",
            matchScorePercent = score,
            colorHex = "#D97A2B"
        )

    @Test
    fun `mix feed combines catalog and unsplash sorted descending by match score`() {
        val cat = listOf(sampleCatalogItem("cat1", "Tokyo Night"))
        val remote = listOf(
            sampleRemotePhoto("u1", "Cyber Alley", score = 99),
            sampleRemotePhoto("u2", "Sunset Dunes", score = 40)
        )

        val result = UnifiedExplorerMerger.buildUnifiedExplorerFeed(
            allCatalogItems = cat,
            catalogSourceKind = CatalogSourceKind.LOCAL_ASSETS,
            remoteResults = remote,
            mixFilter = ExplorerMixFilter.MIX_ALL,
            query = "",
            colorTag = null,
            harmonyMode = ColorHarmonyMode.COMPLEMENTARY,
            orientation = null,
            analysis = null,
            hasFace = false
        )

        assertFalse(result.usedFallbackRelaxation)
        assertEquals(3, result.items.size)
        assertEquals("uns_u1", result.items.first().id)
        assertEquals("uns_u2", result.items.last().id)
        assertTrue(result.items.zipWithNext().all { (a, b) -> a.matchScorePercent >= b.matchScorePercent })
        assertTrue(result.items.any { it.sourceKind == UnifiedSourceKind.LOCAL })
        assertTrue(result.items.any { it.sourceKind == UnifiedSourceKind.UNSPLASH })
    }

    @Test
    fun `mix filter respects catalog only and unsplash only isolation`() {
        val cat = listOf(sampleCatalogItem("cat1", "Tokyo Night"))
        val remote = listOf(sampleRemotePhoto("u1", "Cyber Alley", score = 95))

        val catOnly = UnifiedExplorerMerger.buildUnifiedExplorerFeed(
            allCatalogItems = cat,
            catalogSourceKind = CatalogSourceKind.CLOUDFLARE_R2,
            remoteResults = remote,
            mixFilter = ExplorerMixFilter.CATALOG_ONLY,
            query = "",
            colorTag = null,
            harmonyMode = ColorHarmonyMode.COMPLEMENTARY,
            orientation = null,
            analysis = null,
            hasFace = false
        )
        assertEquals(1, catOnly.items.size)
        assertEquals(UnifiedSourceKind.R2, catOnly.items.single().sourceKind)

        val unsplashOnly = UnifiedExplorerMerger.buildUnifiedExplorerFeed(
            allCatalogItems = cat,
            catalogSourceKind = CatalogSourceKind.CLOUDFLARE_R2,
            remoteResults = remote,
            mixFilter = ExplorerMixFilter.UNSPLASH_ONLY,
            query = "",
            colorTag = null,
            harmonyMode = ColorHarmonyMode.COMPLEMENTARY,
            orientation = null,
            analysis = null,
            hasFace = false
        )
        assertEquals(1, unsplashOnly.items.size)
        assertEquals(UnifiedSourceKind.UNSPLASH, unsplashOnly.items.single().sourceKind)
    }

    @Test
    fun `progressive relaxation guarantees non empty feed when catalog has items`() {
        val cat = (1..15).map { idx ->
            sampleCatalogItem(id = "c_$idx", title = "Look $idx", orientation = "portrait", colorTags = listOf("teal"))
        }

        val result = UnifiedExplorerMerger.buildUnifiedExplorerFeed(
            allCatalogItems = cat,
            catalogSourceKind = CatalogSourceKind.LOCAL_ASSETS,
            remoteResults = emptyList(),
            mixFilter = ExplorerMixFilter.MIX_ALL,
            query = "nonexistent_keyword_xyz",
            colorTag = "magenta",
            harmonyMode = ColorHarmonyMode.COMPLEMENTARY,
            orientation = "landscape",
            analysis = null,
            hasFace = true
        )

        assertTrue(result.usedFallbackRelaxation)
        assertEquals(12, result.items.size)
    }
}
