package com.stealzalut.mobile.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.stealzalut.mobile.ui.theme.AppThemes
import com.stealzalut.mobile.ui.theme.LutThemeGenerator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LutThemeGeneratorTest {

    private fun Color.toArgbLong(): Long = toArgb().toLong() and 0xFFFFFFFFL

    @Test
    fun `dark palette preserves WCAG AAA text contrast and distinct surface`() {
        val config = LutThemeGenerator.generateFromPaletteHexes(
            name = "Teal Orange",
            paletteHexes = listOf("#0C141C", "#162430", "#E88B28", "#F4DEC0")
        )
        val spec = LutThemeGenerator.toThemeSpec(config)
        val textBgContrast = LutThemeGenerator.contrastRatio(
            spec.colorScheme.onBackground.toArgbLong(),
            spec.colorScheme.background.toArgbLong()
        )
        val buttonContrast = LutThemeGenerator.contrastRatio(
            spec.colorScheme.onPrimary.toArgbLong(),
            spec.colorScheme.primary.toArgbLong()
        )

        assertTrue("onBackground vs background contrast=$textBgContrast", textBgContrast >= 7.0)
        assertTrue("onPrimary vs primary contrast=$buttonContrast", buttonContrast >= 4.5)
        assertNotEquals(config.backgroundArgb, config.surfaceArgb)
        assertEquals("Teal Orange", spec.customName)
    }

    @Test
    fun `bright neon palette still generates accessible darkroom theme`() {
        val config = LutThemeGenerator.generateFromPaletteHexes(
            name = "Neon Tokyo",
            paletteHexes = listOf("#FFFFFF", "#FFFF00", "#00FFFF", "#FF00FF")
        )
        val spec = LutThemeGenerator.toThemeSpec(config)
        val textBgContrast = LutThemeGenerator.contrastRatio(
            spec.colorScheme.onBackground.toArgbLong(),
            spec.colorScheme.background.toArgbLong()
        )
        val buttonContrast = LutThemeGenerator.contrastRatio(
            spec.colorScheme.onPrimary.toArgbLong(),
            spec.colorScheme.primary.toArgbLong()
        )

        assertTrue("Expected accessible background contrast, got $textBgContrast", textBgContrast >= 7.0)
        assertTrue("Expected accessible button contrast, got $buttonContrast", buttonContrast >= 4.5)
        assertTrue(config.isDark)
    }

    @Test
    fun `monochrome and empty palettes fall back gracefully with contrast guardrails`() {
        val monoConfig = LutThemeGenerator.generateFromPaletteHexes(
            name = "Silver Halide",
            paletteHexes = listOf("#111111", "#666666", "#BBBBBB", "#EEEEEE")
        )
        val emptyConfig = LutThemeGenerator.generateFromPaletteHexes(
            name = "Empty",
            paletteHexes = emptyList()
        )

        listOf(monoConfig, emptyConfig).forEach { cfg ->
            val spec = LutThemeGenerator.toThemeSpec(cfg)
            val textBg = LutThemeGenerator.contrastRatio(
                spec.colorScheme.onBackground.toArgbLong(),
                spec.colorScheme.background.toArgbLong()
            )
            val primaryContrast = LutThemeGenerator.contrastRatio(
                spec.colorScheme.onPrimary.toArgbLong(),
                spec.colorScheme.primary.toArgbLong()
            )
            assertTrue("textBg=$textBg for ${cfg.name}", textBg >= 7.0)
            assertTrue("primaryContrast=$primaryContrast for ${cfg.name}", primaryContrast >= 4.5)
        }
    }

    @Test
    fun `AppThemes resolves custom lut theme when configured and falls back cleanly when null`() {
        val config = LutThemeGenerator.generateFromPaletteHexes(
            name = "Kodak 2383",
            paletteHexes = listOf("#1A120B", "#52321E", "#E69532", "#F7E3BA")
        )
        val customSpec = AppThemes.getThemeSpec(
            themeId = AppThemes.THEME_CUSTOM_LUT,
            customLutTheme = config
        )
        assertEquals(AppThemes.THEME_CUSTOM_LUT, customSpec.id)
        assertEquals("Kodak 2383", customSpec.customName)

        val fallbackSpec = AppThemes.getThemeSpec(
            themeId = AppThemes.THEME_CUSTOM_LUT,
            customLutTheme = null
        )
        assertEquals(AppThemes.DEFAULT_THEME_ID, fallbackSpec.id)
    }

    @Test
    fun `dark saturated LUT palettes meet WCAG AA 4_6 contrast on surface and primaryContainer`() {
        val saturatedPalettes = listOf(
            "Pure Blue" to listOf("#05051A", "#0A0A33", "#0000FF", "#2020AA"),
            "Deep Red" to listOf("#140404", "#280808", "#990000", "#550000"),
            "Dark Violet" to listOf("#0C0414", "#1A0A28", "#330066", "#551188")
        )
        saturatedPalettes.forEach { (label, hexes) ->
            val config = LutThemeGenerator.generateFromPaletteHexes(name = label, paletteHexes = hexes)
            val spec = LutThemeGenerator.toThemeSpec(config)
            val primaryOnSurface = LutThemeGenerator.contrastRatio(
                spec.colorScheme.primary.toArgbLong(),
                spec.colorScheme.surface.toArgbLong()
            )
            val onContainerContrast = LutThemeGenerator.contrastRatio(
                spec.colorScheme.onPrimaryContainer.toArgbLong(),
                spec.colorScheme.primaryContainer.toArgbLong()
            )
            assertTrue("$label primary/surface=$primaryOnSurface", primaryOnSurface >= 4.6)
            assertTrue("$label onPrimaryContainer/primaryContainer=$onContainerContrast", onContainerContrast >= 4.6)
        }
    }
}
