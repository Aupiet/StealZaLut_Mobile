package com.stealzalut.mobile.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import com.stealzalut.mobile.R
import com.stealzalut.mobile.data.model.ColorimetryPreset
import com.stealzalut.mobile.data.model.CustomLutThemeConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.RandomAccessFile
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Pure Kotlin local LUT-to-UI theme generator with WCAG AA contrast guardrails.
 * Derives 4 coherent UI tokens (Fond, Carte, Accent, Texte) from a preset palette or `.cube` lattice.
 */
object LutThemeGenerator {

    private val pureLightTextArgb = 0xFFF8FAFCL
    private val pureDarkTextArgb = 0xFF101216L
    private val defaultSwatchFallback = listOf("#16110D", "#9E4B18", "#E29132", "#F3D299")
    private val cubeSwatchCache = ConcurrentHashMap<String, List<String>>()

    fun generateFromPreset(preset: ColorimetryPreset): CustomLutThemeConfig {
        val hexes = extractPreviewHexes(preset)
        return generateFromPaletteHexes(name = preset.name.ifBlank { "LUT" }, paletteHexes = hexes)
    }

    /**
     * Main-thread safe, zero-I/O swatch extraction for immediate first-frame composition.
     * Uses `preset.paletteHexes` or any already-cached `.cube` swatches without touching disk.
     */
    fun extractFastPreviewHexes(preset: ColorimetryPreset): List<String> {
        val cleaned = preset.paletteHexes
            .mapNotNull { normalizeHex(it) }
            .distinct()
        if (cleaned.size >= 4) return cleaned.take(4)

        val cachedCube = preset.cubeFilePath?.let { cubeSwatchCache[it] }.orEmpty()
        return finalizeSwatches(cleaned, cachedCube)
    }

    /**
     * Background-safe swatch resolution: reads 4 evenly spaced RGB samples from a `.cube` file
     * via O(1) random-access seeks (no full-file parsing) and caches the result in memory.
     */
    suspend fun resolvePreviewHexes(preset: ColorimetryPreset): List<String> {
        val cleaned = preset.paletteHexes
            .mapNotNull { normalizeHex(it) }
            .distinct()
        if (cleaned.size >= 4) return cleaned.take(4)

        val path = preset.cubeFilePath?.takeIf { it.isNotBlank() }
            ?: return finalizeSwatches(cleaned, emptyList())

        cubeSwatchCache[path]?.let { return finalizeSwatches(cleaned, it) }

        val sampled = withContext(Dispatchers.IO) {
            sampleCubeFileFast(File(path))
        }
        if (sampled.isNotEmpty()) {
            cubeSwatchCache[path] = sampled
        }
        return finalizeSwatches(cleaned, sampled)
    }

    fun extractPreviewHexes(preset: ColorimetryPreset): List<String> {
        val cleaned = preset.paletteHexes
            .mapNotNull { normalizeHex(it) }
            .distinct()
        if (cleaned.size >= 4) return cleaned.take(4)

        val path = preset.cubeFilePath?.takeIf { it.isNotBlank() }
        val cubeHexes = if (path != null) {
            cubeSwatchCache.getOrPut(path) { sampleCubeFileFast(File(path)) }
        } else {
            emptyList()
        }
        return finalizeSwatches(cleaned, cubeHexes)
    }

    private fun finalizeSwatches(cleaned: List<String>, cubeHexes: List<String>): List<String> {
        val merged = (cleaned + cubeHexes).distinct()
        if (merged.size >= 4) return merged.take(4)
        if (merged.isNotEmpty()) {
            val anchor = parseHexRgb(merged.first()) ?: floatArrayOf(0.88f, 0.57f, 0.20f)
            return listOf(
                rgbToHex(anchor[0] * 0.18f, anchor[1] * 0.18f, anchor[2] * 0.18f),
                rgbToHex(anchor[0] * 0.55f, anchor[1] * 0.55f, anchor[2] * 0.55f),
                merged.first(),
                rgbToHex(
                    0.75f + anchor[0] * 0.22f,
                    0.75f + anchor[1] * 0.22f,
                    0.75f + anchor[2] * 0.22f
                )
            )
        }
        return defaultSwatchFallback
    }

    /**
     * O(1) fast sampler for `.cube` files: seeks to 4 byte offsets (15%, 38%, 62%, 85%)
     * and reads the next valid `R G B` triplet line instead of parsing all 35k-274k lines.
     */
    private fun sampleCubeFileFast(file: File): List<String> {
        if (!file.isFile || file.length() <= 0L) return emptyList()
        return runCatching {
            val length = file.length()
            val fractions = doubleArrayOf(0.15, 0.38, 0.62, 0.85)
            val results = ArrayList<String>(4)
            RandomAccessFile(file, "r").use { raf ->
                for (f in fractions) {
                    val offset = (length * f).toLong().coerceIn(0L, (length - 1L).coerceAtLeast(0L))
                    raf.seek(offset)
                    if (offset > 0L) raf.readLine() // align to next full line
                    var tries = 0
                    while (tries < 24) {
                        val line = raf.readLine() ?: break
                        tries++
                        val hex = parseCubeTripletLine(line)
                        if (hex != null) {
                            results.add(hex)
                            break
                        }
                    }
                }
            }
            results.distinct()
        }.getOrDefault(emptyList())
    }

    private fun parseCubeTripletLine(rawLine: String): String? {
        val trimmed = rawLine.trim()
        if (trimmed.isEmpty() || trimmed[0] == '#' || trimmed[0].isLetter()) return null
        val parts = trimmed.split(Regex("\\s+"))
        if (parts.size < 3) return null
        val r = parts[0].toFloatOrNull() ?: return null
        val g = parts[1].toFloatOrNull() ?: return null
        val b = parts[2].toFloatOrNull() ?: return null
        return rgbToHex(r, g, b)
    }

    fun generateFromPaletteHexes(name: String, paletteHexes: List<String>): CustomLutThemeConfig {
        val parsedRgbs = paletteHexes.mapNotNull { parseHexRgb(it) }
        val accentRaw = parsedRgbs.maxByOrNull { rgb ->
            val maxC = max(rgb[0], max(rgb[1], rgb[2]))
            val minC = min(rgb[0], min(rgb[1], rgb[2]))
            val chroma = maxC - minC
            val lum = 0.2126f * rgb[0] + 0.7152f * rgb[1] + 0.0722f * rgb[2]
            chroma * 1.4f + if (lum in 0.20f..0.85f) 0.25f else 0f
        } ?: floatArrayOf(0.886f, 0.569f, 0.196f)

        val anchorRaw = parsedRgbs.minByOrNull { rgb ->
            0.2126f * rgb[0] + 0.7152f * rgb[1] + 0.0722f * rgb[2]
        } ?: accentRaw

        // Tinted darkroom background & elevated card surface
        val bgArgb = rgbToArgbLong(
            0.055f + anchorRaw[0] * 0.065f,
            0.058f + anchorRaw[1] * 0.065f,
            0.068f + anchorRaw[2] * 0.070f
        )
        val surfaceArgb = rgbToArgbLong(
            0.092f + anchorRaw[0] * 0.085f,
            0.098f + anchorRaw[1] * 0.085f,
            0.112f + anchorRaw[2] * 0.090f
        )

        // Ensure accent pops visibly against bg/surface and supports high-contrast onPrimary
        var accent = boostAccent(accentRaw)
        var accentArgb = rgbToArgbLong(accent[0], accent[1], accent[2])
        var tries = 0
        while (contrastRatio(accentArgb, surfaceArgb) < 4.6 && tries < 18) {
            accent = floatArrayOf(
                accent[0] + (1f - accent[0]) * 0.14f,
                accent[1] + (1f - accent[1]) * 0.14f,
                accent[2] + (1f - accent[2]) * 0.14f
            )
            accentArgb = rgbToArgbLong(accent[0], accent[1], accent[2])
            tries++
        }

        // High-contrast subtly tinted text token (>= 7.0:1 vs background and surface)
        var textRgb = floatArrayOf(
            (0.92f + accent[0] * 0.06f).coerceIn(0f, 1f),
            (0.92f + accent[1] * 0.05f).coerceIn(0f, 1f),
            (0.91f + accent[2] * 0.04f).coerceIn(0f, 1f)
        )
        var textArgb = rgbToArgbLong(textRgb[0], textRgb[1], textRgb[2])
        if (contrastRatio(textArgb, surfaceArgb) < 7.0) {
            textArgb = pureLightTextArgb
        }

        return CustomLutThemeConfig(
            name = name.ifBlank { "LUT" }.take(24),
            backgroundArgb = bgArgb,
            surfaceArgb = surfaceArgb,
            accentArgb = accentArgb,
            onBackgroundArgb = textArgb,
            isDark = true
        )
    }

    fun toThemeSpec(config: CustomLutThemeConfig): ThemeSpec {
        val bg = Color(config.backgroundArgb.toInt())
        val surface = Color(config.surfaceArgb.toInt())
        val accent = Color(config.accentArgb.toInt())
        val text = Color(config.onBackgroundArgb.toInt())

        val onPrimaryArgb = pickAccessibleTextArgb(config.accentArgb)
        val onPrimary = Color(onPrimaryArgb.toInt())

        val surfaceVariant = lerp(surface, text, 0.07f)
        val onSurfaceVariant = ensureContrastColor(
            candidate = lerp(text, surface, 0.30f),
            background = surface,
            fallbackLight = Color(pureLightTextArgb.toInt()),
            minRatio = 4.6
        )

        val primaryContainer = lerp(bg, accent, 0.24f)
        val onPrimaryContainer = ensureContrastColor(
            candidate = lerp(accent, text, 0.60f),
            background = primaryContainer,
            fallbackLight = Color(pureLightTextArgb.toInt()),
            minRatio = 4.6
        )

        val secondary = lerp(accent, text, 0.25f)
        val onSecondary = Color(pickAccessibleTextArgb(colorToArgbLong(secondary)).toInt())
        val secondaryContainer = lerp(surface, accent, 0.16f)
        val onSecondaryContainer = ensureContrastColor(
            candidate = text,
            background = secondaryContainer,
            fallbackLight = Color(pureLightTextArgb.toInt()),
            minRatio = 4.6
        )

        val outline = lerp(surface, text, 0.24f)
        val outlineVariant = lerp(surface, text, 0.14f)

        val scheme = darkColorScheme(
            primary = accent,
            onPrimary = onPrimary,
            primaryContainer = primaryContainer,
            onPrimaryContainer = onPrimaryContainer,
            secondary = secondary,
            onSecondary = onSecondary,
            secondaryContainer = secondaryContainer,
            onSecondaryContainer = onSecondaryContainer,
            tertiary = accent,
            onTertiary = onPrimary,
            tertiaryContainer = primaryContainer,
            onTertiaryContainer = onPrimaryContainer,
            background = bg,
            onBackground = text,
            surface = surface,
            onSurface = text,
            surfaceVariant = surfaceVariant,
            onSurfaceVariant = onSurfaceVariant,
            outline = outline,
            outlineVariant = outlineVariant,
            error = ColorPrimitives.ErrorRed,
            onError = ColorPrimitives.OnErrorDark,
            errorContainer = ColorPrimitives.ErrorContainerDark,
            onErrorContainer = ColorPrimitives.OnErrorContainerDark
        )

        val baseSzl = AppThemes.AmberNoir.szlColors
        val szl = baseSzl.copy(
            sliderActive = accent,
            sliderInactive = text.copy(alpha = 0.24f),
            sliderThumb = accent,
            sliderBipolarFill = accent,
            chipSelected = primaryContainer,
            onChipSelected = onPrimaryContainer,
            navIndicator = primaryContainer,
            photoDarkroom = ColorPrimitives.DarkroomBlack,
            toolActiveDot = accent
        )

        return ThemeSpec(
            id = AppThemes.THEME_CUSTOM_LUT,
            nameRes = R.string.theme_custom_lut,
            customName = config.name,
            colorScheme = scheme,
            szlColors = szl,
            isDark = true
        )
    }

    fun pickAccessibleTextArgb(backgroundArgb: Long): Long {
        val darkRatio = contrastRatio(pureDarkTextArgb, backgroundArgb)
        val lightRatio = contrastRatio(pureLightTextArgb, backgroundArgb)
        return if (darkRatio >= lightRatio) pureDarkTextArgb else pureLightTextArgb
    }

    fun contrastRatio(fgArgb: Long, bgArgb: Long): Double {
        val l1 = relativeLuminance(fgArgb)
        val l2 = relativeLuminance(bgArgb)
        return (max(l1, l2) + 0.05) / (min(l1, l2) + 0.05)
    }

    private fun ensureContrastColor(
        candidate: Color,
        background: Color,
        fallbackLight: Color,
        minRatio: Double
    ): Color {
        val candArgb = colorToArgbLong(candidate)
        val bgArgb = colorToArgbLong(background)
        return if (contrastRatio(candArgb, bgArgb) >= minRatio) candidate else fallbackLight
    }

    private fun boostAccent(rgb: FloatArray): FloatArray {
        val maxC = max(rgb[0], max(rgb[1], rgb[2]))
        val minC = min(rgb[0], min(rgb[1], rgb[2]))
        val lum = 0.2126f * rgb[0] + 0.7152f * rgb[1] + 0.0722f * rgb[2]
        val scale = if (lum < 0.35f && maxC > 0.05f) (0.58f / maxC).coerceIn(1f, 3.2f) else 1f
        val r = (rgb[0] * scale).coerceIn(0f, 1f)
        val g = (rgb[1] * scale).coerceIn(0f, 1f)
        val b = (rgb[2] * scale).coerceIn(0f, 1f)
        if (abs(maxC - minC) < 0.06f) {
            return floatArrayOf(0.90f, 0.72f, 0.32f)
        }
        return floatArrayOf(r, g, b)
    }

    private fun relativeLuminance(argb: Long): Double {
        fun lin(c: Double): Double =
            if (c <= 0.04045) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
        val r = lin(((argb ushr 16) and 0xFF) / 255.0)
        val g = lin(((argb ushr 8) and 0xFF) / 255.0)
        val b = lin((argb and 0xFF) / 255.0)
        return 0.2126 * r + 0.7152 * g + 0.0722 * b
    }

    fun parseHexRgb(hex: String): FloatArray? {
        val clean = hex.trim().removePrefix("#")
        val rgbHex = when (clean.length) {
            6 -> clean
            8 -> clean.substring(2)
            else -> return null
        }
        val value = rgbHex.toIntOrNull(16) ?: return null
        val r = ((value ushr 16) and 0xFF) / 255f
        val g = ((value ushr 8) and 0xFF) / 255f
        val b = (value and 0xFF) / 255f
        return floatArrayOf(r, g, b)
    }

    private fun normalizeHex(hex: String): String? {
        val rgb = parseHexRgb(hex) ?: return null
        return rgbToHex(rgb[0], rgb[1], rgb[2])
    }

    private fun rgbToHex(r: Float, g: Float, b: Float): String {
        val ri = (r.coerceIn(0f, 1f) * 255f).roundToInt()
        val gi = (g.coerceIn(0f, 1f) * 255f).roundToInt()
        val bi = (b.coerceIn(0f, 1f) * 255f).roundToInt()
        return "#%02X%02X%02X".format(ri, gi, bi)
    }

    private fun rgbToArgbLong(r: Float, g: Float, b: Float): Long {
        val ri = (r.coerceIn(0f, 1f) * 255f).roundToInt().toLong()
        val gi = (g.coerceIn(0f, 1f) * 255f).roundToInt().toLong()
        val bi = (b.coerceIn(0f, 1f) * 255f).roundToInt().toLong()
        return 0xFF000000L or (ri shl 16) or (gi shl 8) or bi
    }

    private fun colorToArgbLong(color: Color): Long =
        rgbToArgbLong(color.red, color.green, color.blue)
}
