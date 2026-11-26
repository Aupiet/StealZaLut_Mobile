package com.stealzalut.mobile.ui.viewmodel.studio

import androidx.compose.runtime.Immutable
import com.stealzalut.engine.analysis.ColorHarmonyMode
import com.stealzalut.engine.analysis.LocalColorAnalysis
import com.stealzalut.mobile.domain.CatalogMatchResult
import com.stealzalut.mobile.domain.CatalogReferenceItem
import com.stealzalut.mobile.domain.CatalogSearchEngine
import com.stealzalut.mobile.domain.CatalogSourceKind
import com.stealzalut.mobile.domain.RemoteReferencePhoto

@Immutable
enum class UnifiedSourceKind {
    LOCAL,
    R2,
    UNSPLASH,
    PRESET,
    DEVICE
}

@Immutable
enum class ExplorerMixFilter {
    MIX_ALL,
    CATALOG_ONLY,
    UNSPLASH_ONLY
}

@Immutable
data class UnifiedExplorerItem(
    val id: String,
    val title: String,
    val sourceKind: UnifiedSourceKind,
    val matchScorePercent: Int,
    val dominantHexes: List<String> = emptyList(),
    val lightingTag: String? = null,
    val meanLuma: Float? = null,
    val contrastStd: Float? = null,
    val hasSkinFriendlyPalette: Boolean? = null,
    val catalogItem: CatalogReferenceItem? = null,
    val remotePhoto: RemoteReferencePhoto? = null
)

data class UnifiedExplorerResult(
    val items: List<UnifiedExplorerItem>,
    val usedFallbackRelaxation: Boolean
)

/**
 * Merges Local/R2 Catalog items and Unsplash results into one Match%-sorted Explorer feed.
 * Guarantees the "Never 0 photos" invariant whenever at least one catalog item is available locally.
 */
object UnifiedExplorerMerger {

    fun buildUnifiedExplorerFeed(
        allCatalogItems: List<CatalogReferenceItem>,
        catalogSourceKind: CatalogSourceKind,
        remoteResults: List<RemoteReferencePhoto>,
        mixFilter: ExplorerMixFilter,
        query: String,
        colorTag: String?,
        harmonyMode: ColorHarmonyMode,
        orientation: String?,
        analysis: LocalColorAnalysis?,
        hasFace: Boolean
    ): UnifiedExplorerResult {
        val includeCatalog = mixFilter != ExplorerMixFilter.UNSPLASH_ONLY
        val includeUnsplash = mixFilter != ExplorerMixFilter.CATALOG_ONLY

        val catalogBadgeKind = if (catalogSourceKind == CatalogSourceKind.CLOUDFLARE_R2) {
            UnifiedSourceKind.R2
        } else {
            UnifiedSourceKind.LOCAL
        }

        val rankedCatalog = if (includeCatalog && allCatalogItems.isNotEmpty()) {
            val strict = CatalogSearchEngine.filter(
                items = allCatalogItems,
                query = query,
                colorTag = colorTag,
                harmonyMode = harmonyMode,
                orientation = orientation
            )
            CatalogSearchEngine.rankForSource(strict, analysis, hasFace)
        } else {
            emptyList()
        }

        val mappedCatalog = rankedCatalog.map { it.toUnifiedItem(catalogBadgeKind) }
        val mappedRemote = if (includeUnsplash) {
            remoteResults.map { it.toUnifiedItem() }
        } else {
            emptyList()
        }

        val merged = (mappedCatalog + mappedRemote)
            .sortedWith(
                compareByDescending<UnifiedExplorerItem> { it.matchScorePercent }
                    .thenBy { it.sourceKind.ordinal }
                    .thenBy { it.id }
            )

        if (merged.isNotEmpty() || allCatalogItems.isEmpty()) {
            return UnifiedExplorerResult(items = merged, usedFallbackRelaxation = false)
        }

        // Progressive filter relaxation ("Never 0 photos"):
        // 1. Relax orientation
        val relaxedOrientation = CatalogSearchEngine.filter(
            items = allCatalogItems,
            query = query,
            colorTag = colorTag,
            harmonyMode = harmonyMode,
            orientation = null
        )
        if (relaxedOrientation.isNotEmpty()) {
            val ranked = CatalogSearchEngine.rankForSource(relaxedOrientation, analysis, hasFace)
                .map { it.toUnifiedItem(catalogBadgeKind) }
            return UnifiedExplorerResult(items = ranked, usedFallbackRelaxation = true)
        }

        // 2. Relax colorTag + orientation, keeping text query
        val relaxedColor = CatalogSearchEngine.filter(
            items = allCatalogItems,
            query = query,
            colorTag = null,
            harmonyMode = harmonyMode,
            orientation = null
        )
        if (relaxedColor.isNotEmpty()) {
            val ranked = CatalogSearchEngine.rankForSource(relaxedColor, analysis, hasFace)
                .map { it.toUnifiedItem(catalogBadgeKind) }
            return UnifiedExplorerResult(items = ranked, usedFallbackRelaxation = true)
        }

        // 3. Fallback to Top 12 ranked local/R2 catalog matches for current source photo
        val top12 = CatalogSearchEngine.rankForSource(allCatalogItems, analysis, hasFace)
            .take(12)
            .map { it.toUnifiedItem(catalogBadgeKind) }
        return UnifiedExplorerResult(items = top12, usedFallbackRelaxation = true)
    }

    private fun CatalogMatchResult.toUnifiedItem(kind: UnifiedSourceKind): UnifiedExplorerItem =
        UnifiedExplorerItem(
            id = "cat_${item.id}",
            title = item.title,
            sourceKind = kind,
            matchScorePercent = compatibilityScore,
            dominantHexes = item.dominantHexes,
            lightingTag = item.lightingTag,
            meanLuma = item.meanLuma,
            contrastStd = item.contrastStd,
            hasSkinFriendlyPalette = item.hasSkinFriendlyPalette,
            catalogItem = item
        )

    private fun RemoteReferencePhoto.toUnifiedItem(): UnifiedExplorerItem =
        UnifiedExplorerItem(
            id = "uns_${id}",
            title = title,
            sourceKind = UnifiedSourceKind.UNSPLASH,
            matchScorePercent = matchScorePercent,
            dominantHexes = colorHex?.let { listOf(it) } ?: emptyList(),
            remotePhoto = this
        )
}
