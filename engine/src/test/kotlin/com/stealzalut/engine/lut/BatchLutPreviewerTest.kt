package com.stealzalut.engine.lut

import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class BatchLutPreviewerTest {

    @Test
    fun `renderBatch renders multiple luts in parallel at max 256px preserving order`() = runTest {
        val w = 320
        val h = 240
        val src = ByteArray(w * h * 3) { idx ->
            when (idx % 3) {
                0 -> 100.toByte()
                1 -> 120.toByte()
                else -> 140.toByte()
            }
        }

        val identity = LutGenerator.generateIdentityGrid(17)
        val warmLut = identity.copyOf().apply {
            for (i in indices step 3) {
                this[i] = (this[i] * 1.15f).coerceIn(0f, 1f)
                this[i + 2] = (this[i + 2] * 0.75f).coerceIn(0f, 1f)
            }
        }

        val items = listOf(
            LutPreviewItem("orig", identity, lutSize = 17),
            LutPreviewItem("warm", warmLut, lutSize = 17)
        )

        val results = BatchLutPreviewer.renderBatch(src, w, h, items, maxDim = 256)
        assertEquals(2, results.size)
        assertEquals("orig", results[0].id)
        assertEquals("warm", results[1].id)
        assertEquals(256, results[0].width)
        assertEquals(192, results[0].height)

        // Identity LUT preserves neutral RGB closely
        val origR = results[0].rgb[0].toInt() and 0xFF
        val origB = results[0].rgb[2].toInt() and 0xFF
        assertTrue(origR in 98..102)
        assertTrue(origB in 138..142)

        // Warm LUT boosts R and reduces B
        val warmR = results[1].rgb[0].toInt() and 0xFF
        val warmB = results[1].rgb[2].toInt() and 0xFF
        assertTrue(warmR > origR)
        assertTrue(warmB < origB)
    }
}
