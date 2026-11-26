package com.stealzalut.mobile.domain

import android.graphics.Bitmap
import androidx.compose.runtime.Immutable
import com.stealzalut.engine.io.DecodedRgbImage

@Immutable
enum class CatalogSourceKind {
    LOCAL_ASSETS,
    CLOUDFLARE_R2,
    HYBRID
}

@Immutable
data class CatalogReferenceItem(
    val id: String,
    val title: String,
    val category: String,
    val refPath: String,
    val thumbPath: String,
    val orientation: String,
    val lightingTag: String,
    val meanLuma: Float,
    val contrastStd: Float,
    val chromaMean: Float,
    val warmthBias: Float,
    val isMonochrome: Boolean,
    val hasSkinFriendlyPalette: Boolean,
    val dominantHexes: List<String> = emptyList(),
    val dominantHues: List<Float> = emptyList(),
    val colorTags: List<String> = emptyList(),
    val complementaryTags: List<String> = emptyList(),
    val labels: List<String> = emptyList()
)

@Immutable
data class ReferenceCatalog(
    val version: Int = 1,
    val generatedAt: String = "",
    val baseUrl: String = "",
    val items: List<CatalogReferenceItem> = emptyList(),
    val sourceKind: CatalogSourceKind = CatalogSourceKind.LOCAL_ASSETS
) {
    val count: Int get() = items.size
}

@Immutable
data class CatalogMatchResult(
    val item: CatalogReferenceItem,
    val compatibilityScore: Int
)

/**
 * Modular Port for loading a pre-analyzed visual reference catalog (Local assets, Cloudflare R2, or Hybrid).
 * UI and ViewModels depend strictly on this interface without knowing the backing storage or transport.
 */
interface ReferenceCatalogSource {
    val sourceKind: CatalogSourceKind

    suspend fun loadCatalog(forceRefresh: Boolean = false): Result<ReferenceCatalog>

    suspend fun loadThumbnail(item: CatalogReferenceItem): Bitmap?

    suspend fun streamReferenceForLut(item: CatalogReferenceItem): Result<DecodedRgbImage>

    fun trimMemory(level: Int) {}

    fun clearMemoryCache() {}
}
