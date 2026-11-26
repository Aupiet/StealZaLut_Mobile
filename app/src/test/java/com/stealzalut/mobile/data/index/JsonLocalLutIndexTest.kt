package com.stealzalut.mobile.data.index

import android.content.Context
import com.stealzalut.engine.analysis.OklchColor
import com.stealzalut.mobile.data.model.ColorTransferMethod
import com.stealzalut.mobile.data.model.ColorimetryPreset
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

class JsonLocalLutIndexTest {

    @TempDir
    lateinit var tempDir: File

    @Test
    fun `indexPresets persists and ranks looks by perceptual OKLCH proximity`() = runTest {
        val context = mockk<Context>(relaxed = true)
        every { context.filesDir } returns tempDir

        val index = JsonLocalLutIndex(context)
        val warmOklch = OklchColor(0.68f, 0.16f, 55f, 0.7f, "#E67E22")
        val coolOklch = OklchColor(0.42f, 0.14f, 240f, 0.7f, "#1B3B5A")

        // Verify pure-JVM scoring directly as well as JSON persistence with empty/parsed hexes
        val warmScore = index.computePaletteMatchScore(
            target = listOf(warmOklch),
            candidate = listOf(OklchColor(0.67f, 0.15f, 56f, 0.8f, "#E57D20"))
        )
        val coolScore = index.computePaletteMatchScore(
            target = listOf(warmOklch),
            candidate = listOf(coolOklch)
        )
        assertTrue(warmScore > coolScore, "Expected warm ($warmScore) > cool ($coolScore)")

        val presets = listOf(
            ColorimetryPreset(
                id = "p1",
                name = "Blade Amber",
                method = ColorTransferMethod.LOOK,
                paletteHexes = listOf("#E67E22", "#3D1E10"),
                thumbnailPath = "/tmp/p1_thumb.webp"
            ),
            ColorimetryPreset(
                id = "p2",
                name = "Nordic Ice",
                method = ColorTransferMethod.OKLAB,
                paletteHexes = listOf("#1B3B5A", "#A9BCD0")
            )
        )
        index.indexPresets(presets)

        val stored = index.getAllIndexed()
        assertEquals(2, stored.size)
        assertEquals("/tmp/p1_thumb.webp", stored.first { it.id == "p1" }.thumbnailPath)
        assertEquals(listOf("#E67E22", "#3D1E10"), stored.first { it.id == "p1" }.paletteHexes)

        val queryFiltered = index.searchByColors(targetColors = emptyList(), query = "Blade")
        assertEquals(1, queryFiltered.size)
        assertEquals("p1", queryFiltered.first().id)
    }
}
