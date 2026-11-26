package com.stealzalut.mobile.domain

import com.stealzalut.engine.analysis.ColorHarmonyMode
import com.stealzalut.engine.analysis.LocalColorAnalysis
import java.text.Normalizer
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Pure-Kotlin catalog ranking & search engine (100% JVM-testable, < 2 ms over 1,000+ items).
 */
object CatalogSearchEngine {

    private const val WEIGHT_LUMA = 45f
    private const val WEIGHT_CONTRAST = 30f
    private const val WEIGHT_WARMTH = 25f
    private const val NORM_LUMA = 0.65f
    private const val NORM_CONTRAST = 0.55f
    private const val NORM_WARMTH = 0.50f
    private const val FACE_SKIN_BONUS = 10f

    private val DIACRITICS_REGEX = Regex("\\p{InCombiningDiacriticalMarks}+")
    private val WHITESPACE_REGEX = Regex("\\s+")

    private val QUERY_SYNONYMS: Map<String, List<String>> = mapOf(
        "golden" to listOf("golden", "sunset", "chaud", "dore", "warm"),
        "hour" to listOf("golden", "sunset", "warm"),
        "analog" to listOf("argentique", "film", "retro", "vintage"),
        "film" to listOf("film", "argentique", "cinema", "cinematic", "retro"),
        "urban" to listOf("urban", "street", "city", "architecture", "ville"),
        "nature" to listOf("nature", "forest", "tree", "arbres", "landscape", "mer", "montagne"),
        "night" to listOf("night", "nuit", "nocturne", "sombre", "dark", "neon"),
        "cinema" to listOf("cinema", "cinematic", "film", "moody"),
        "cinematic" to listOf("cinema", "cinematic", "film", "moody"),
        "soft" to listOf("overcast", "soft", "doux", "pastel", "brume"),
        "bright" to listOf("daylight", "bright", "jour", "soleil", "lumineux"),
        "editorial" to listOf("indoor", "studio", "minimal", "portrait")
    )

    fun scoreItem(
        item: CatalogReferenceItem,
        analysis: LocalColorAnalysis,
        hasFace: Boolean
    ): Int {
        val lighting = analysis.lighting
        val lumaDiff = (abs(item.meanLuma - lighting.medianLuma) / NORM_LUMA).coerceIn(0f, 1f)
        val contrastDiff = (abs(item.contrastStd - lighting.contrastRange) / NORM_CONTRAST).coerceIn(0f, 1f)
        val warmthDiff = (abs(item.warmthBias - lighting.warmthBias) / NORM_WARMTH).coerceIn(0f, 1f)

        var score = (1f - lumaDiff) * WEIGHT_LUMA +
            (1f - contrastDiff) * WEIGHT_CONTRAST +
            (1f - warmthDiff) * WEIGHT_WARMTH

        if (hasFace && item.hasSkinFriendlyPalette) {
            score += FACE_SKIN_BONUS
        }
        return score.roundToInt().coerceIn(0, 100)
    }

    fun rankForSource(
        items: List<CatalogReferenceItem>,
        analysis: LocalColorAnalysis?,
        hasFace: Boolean
    ): List<CatalogMatchResult> {
        if (items.isEmpty()) return emptyList()
        if (analysis == null) {
            return items.map { CatalogMatchResult(item = it, compatibilityScore = 80) }
        }
        return items.asSequence()
            .map { item -> CatalogMatchResult(item = item, compatibilityScore = scoreItem(item, analysis, hasFace)) }
            .sortedWith(
                compareByDescending<CatalogMatchResult> { it.compatibilityScore }
                    .thenByDescending { hasFace && it.item.hasSkinFriendlyPalette }
                    .thenBy { it.item.id }
            )
            .toList()
    }

    fun filter(
        items: List<CatalogReferenceItem>,
        query: String = "",
        colorTag: String? = null,
        harmonyMode: ColorHarmonyMode = ColorHarmonyMode.SAME_PALETTE,
        lightingTag: String? = null,
        orientation: String? = null
    ): List<CatalogReferenceItem> {
        val normOrient = orientation?.trim()?.lowercase(Locale.ROOT)?.takeIf { it.isNotEmpty() }
        val normLighting = lightingTag?.trim()?.lowercase(Locale.ROOT)?.takeIf { it.isNotEmpty() }
        val normColor = colorTag?.trim()?.lowercase(Locale.ROOT)?.takeIf { it.isNotEmpty() }
        val tokens = normalizeText(query)
            .split(WHITESPACE_REGEX)
            .filter { it.isNotEmpty() }

        return items.filter { item ->
            if (normOrient != null && !item.orientation.equals(normOrient, ignoreCase = true)) {
                return@filter false
            }
            if (normLighting != null && !item.lightingTag.equals(normLighting, ignoreCase = true)) {
                return@filter false
            }
            if (normColor != null) {
                val targetTags = when (harmonyMode) {
                    ColorHarmonyMode.SAME_PALETTE -> item.colorTags
                    ColorHarmonyMode.COMPLEMENTARY, ColorHarmonyMode.SPLIT_COMPLEMENTARY -> item.complementaryTags
                }
                val colorMatched = targetTags.any { it.equals(normColor, ignoreCase = true) }
                if (!colorMatched) return@filter false
            }
            if (tokens.isNotEmpty()) {
                val haystack = buildSearchHaystack(item)
                val allTokensMatch = tokens.all { token ->
                    haystack.contains(token) ||
                        (QUERY_SYNONYMS[token]?.any { syn -> haystack.contains(syn) } == true)
                }
                if (!allTokensMatch) return@filter false
            }
            true
        }
    }

    private fun buildSearchHaystack(item: CatalogReferenceItem): String {
        val raw = buildString {
            append(item.title).append(' ')
            append(item.category).append(' ')
            append(item.lightingTag).append(' ')
            append(item.orientation).append(' ')
            for (tag in item.colorTags) append(tag).append(' ')
            for (tag in item.complementaryTags) append(tag).append(' ')
            for (label in item.labels) append(label).append(' ')
        }
        return normalizeText(raw)
    }

    private fun normalizeText(input: String): String {
        if (input.isBlank()) return ""
        val decomposed = Normalizer.normalize(input, Normalizer.Form.NFD)
        return DIACRITICS_REGEX.replace(decomposed, "").lowercase(Locale.ROOT).trim()
    }
}
