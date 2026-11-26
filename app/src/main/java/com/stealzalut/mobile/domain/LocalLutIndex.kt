package com.stealzalut.mobile.domain

import com.stealzalut.engine.analysis.OklchColor
import com.stealzalut.mobile.data.model.ColorimetryPreset

/**
 * Indexed local look / preset entry searchable offline by perceptual OKLCH palette.
 */
data class IndexedLocalLook(
    val id: String,
    val name: String,
    val paletteOklch: List<OklchColor>,
    val dominantHex: String,
    val referenceImagePath: String?,
    val cubeFilePath: String?,
    val methodKey: String,
    val matchScorePercent: Int = 100,
    val thumbnailPath: String? = null,
    val paletteHexes: List<String> = emptyList()
)

/**
 * Port for offline indexing and OKLCH matching of local presets and `.cube` files.
 */
interface LocalLutIndex {
    suspend fun indexPresets(presets: List<ColorimetryPreset>)

    suspend fun searchByColors(
        targetColors: List<OklchColor>,
        query: String = ""
    ): List<IndexedLocalLook>

    suspend fun getAllIndexed(): List<IndexedLocalLook>
}
