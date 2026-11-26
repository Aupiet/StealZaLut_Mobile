package com.stealzalut.mobile.data.catalog

import com.stealzalut.mobile.domain.CatalogReferenceItem
import com.stealzalut.mobile.domain.CatalogSourceKind
import com.stealzalut.mobile.domain.ReferenceCatalog
import org.json.JSONArray
import org.json.JSONObject

/**
 * Zero-dependency parser (`org.json`) for `catalog.json` built by `temp/build_reference_catalog.py`.
 */
object CatalogJsonParser {

    fun parse(
        jsonString: String,
        sourceKind: CatalogSourceKind = CatalogSourceKind.LOCAL_ASSETS
    ): ReferenceCatalog {
        if (jsonString.isBlank()) {
            return ReferenceCatalog(sourceKind = sourceKind)
        }
        val root = JSONObject(jsonString)
        val version = root.optInt("version", 1)
        val generatedAt = root.optString("generated_at", "")
        val baseUrl = root.optString("base_url", "")
        val itemsArr = root.optJSONArray("items") ?: JSONArray()
        val parsedItems = ArrayList<CatalogReferenceItem>(itemsArr.length())

        for (i in 0 until itemsArr.length()) {
            val obj = itemsArr.optJSONObject(i) ?: continue
            val id = obj.optString("id", "").trim()
            if (id.isEmpty()) continue
            val title = obj.optString("title", id).ifBlank { id }
            val refPath = obj.optString("ref_path", "")
            val thumbPath = obj.optString("thumb_path", refPath).ifBlank { refPath }

            parsedItems.add(
                CatalogReferenceItem(
                    id = id,
                    title = title,
                    category = obj.optString("category", "general"),
                    refPath = refPath,
                    thumbPath = thumbPath,
                    orientation = obj.optString("orientation", "landscape"),
                    lightingTag = obj.optString("lighting_tag", "daylight"),
                    meanLuma = obj.optDouble("mean_luma", 0.5).toFloat().coerceIn(0f, 1f),
                    contrastStd = obj.optDouble("contrast_std", 0.35).toFloat().coerceIn(0f, 1f),
                    chromaMean = obj.optDouble("chroma_mean", 0.05).toFloat().coerceIn(0f, 0.5f),
                    warmthBias = obj.optDouble("warmth_bias", 0.0).toFloat().coerceIn(-1f, 1f),
                    isMonochrome = obj.optBoolean("is_monochrome", false),
                    hasSkinFriendlyPalette = obj.optBoolean("has_skin_friendly_palette", false),
                    dominantHexes = obj.optJSONArray("dominant_hexes").toStringList(),
                    dominantHues = obj.optJSONArray("dominant_hues").toFloatList(),
                    colorTags = obj.optJSONArray("color_tags").toStringList(),
                    complementaryTags = obj.optJSONArray("complementary_tags").toStringList(),
                    labels = obj.optJSONArray("labels").toStringList()
                )
            )
        }

        return ReferenceCatalog(
            version = version,
            generatedAt = generatedAt,
            baseUrl = baseUrl,
            items = parsedItems,
            sourceKind = sourceKind
        )
    }

    private fun JSONArray?.toStringList(): List<String> {
        if (this == null || length() == 0) return emptyList()
        val list = ArrayList<String>(length())
        for (i in 0 until length()) {
            val v = optString(i, "")
            if (v.isNotEmpty()) list.add(v)
        }
        return list
    }

    private fun JSONArray?.toFloatList(): List<Float> {
        if (this == null || length() == 0) return emptyList()
        val list = ArrayList<Float>(length())
        for (i in 0 until length()) {
            val d = optDouble(i, Double.NaN)
            if (!d.isNaN()) list.add(d.toFloat())
        }
        return list
    }
}
