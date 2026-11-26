package com.stealzalut.mobile.ui.viewmodel.studio

import com.stealzalut.engine.lut.LutGenerator
import com.stealzalut.engine.lut.TrilinearInterpolator
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ProgressiveLodRendererTest {

    private fun testRgbBuffer(tier: LodTier, srcW: Int = 24, srcH: Int = 18): LodRgbBuffer {
        val (w, h) = ProgressiveLodRenderer.computeCappedDimensions(srcW, srcH, tier.maxDimension)
        val rgb = ByteArray(w * h * 3) { i -> ((i * 7 + tier.ordinal * 19) and 0xFF).toByte() }
        return LodRgbBuffer(tier, rgb, w, h)
    }

    private fun warmLut17(): FloatArray {
        val id = LutGenerator.generateIdentityGrid(17)
        for (i in 0 until id.size / 3) {
            id[i * 3] = (id[i * 3] * 0.9f + 0.08f).coerceIn(0f, 1f)
            id[i * 3 + 2] = (id[i * 3 + 2] * 0.8f).coerceIn(0f, 1f)
        }
        return id
    }

    @Test
    fun `computeCappedDimensions never upscales small sources and caps larger ones`() {
        assertEquals(640 to 480, ProgressiveLodRenderer.computeCappedDimensions(640, 480, 2048))
        assertEquals(2048 to 1024, ProgressiveLodRenderer.computeCappedDimensions(4096, 2048, 2048))
        assertEquals(192 to 384, ProgressiveLodRenderer.computeCappedDimensions(1000, 2000, 384))
    }

    @Test
    fun `dragging emits only LOD_0_FAST and stops without medium or HD passes`() = runTest {
        val renderer = ProgressiveLodRenderer(
            mediumDelayMs = 10L,
            hdDelayMs = 10L,
            hdChunkCount = 6,
            computeDispatcher = Dispatchers.Unconfined,
            delayFn = {}
        )
        val updates = mutableListOf<LodRenderUpdate>()
        val requestedTiers = mutableListOf<LodTier>()

        renderer.renderProgressive(
            isDragging = true,
            lut = warmLut17(),
            lutSize = 17,
            bufferProvider = { tier ->
                requestedTiers.add(tier)
                testRgbBuffer(tier)
            }
        ) { update ->
            updates.add(update)
        }

        assertEquals(listOf(LodTier.LOD_0_FAST), requestedTiers)
        assertEquals(1, updates.size)
        assertEquals(LodTier.LOD_0_FAST, updates.first().tier)
        assertFalse(updates.first().isFinalHd)
        assertNotNull(updates.first().rgb)
    }

    @Test
    fun `non-dragging executes full LOD_0 to LOD_1 to LOD_2 6-chunk progression matching direct TrilinearInterpolator`() = runTest {
        val renderer = ProgressiveLodRenderer(
            mediumDelayMs = 0L,
            hdDelayMs = 0L,
            hdChunkCount = 6,
            computeDispatcher = Dispatchers.Unconfined,
            delayFn = {}
        )
        val hdSrc = testRgbBuffer(LodTier.LOD_2_HD, srcW = 30, srcH = 24)
        val lut = warmLut17()
        val updates = mutableListOf<LodRenderUpdate>()

        renderer.renderProgressive(
            isDragging = false,
            lut = lut,
            lutSize = 17,
            bufferProvider = { tier ->
                if (tier == LodTier.LOD_2_HD) hdSrc else testRgbBuffer(tier, srcW = 30, srcH = 24)
            }
        ) { update ->
            updates.add(update)
        }

        // 1 (LOD_0) + 1 (LOD_1) + 6 chunks (LOD_2) = 8 emissions
        assertEquals(8, updates.size)
        assertEquals(LodTier.LOD_0_FAST, updates[0].tier)
        assertEquals(LodTier.LOD_1_MEDIUM, updates[1].tier)
        val hdUpdates = updates.drop(2)
        assertTrue(hdUpdates.all { it.tier == LodTier.LOD_2_HD })
        hdUpdates.dropLast(1).forEach {
            assertNull(it.rgb)
            assertFalse(it.isFinalHd)
        }
        val finalUpdate = hdUpdates.last()
        assertTrue(finalUpdate.isFinalHd)
        assertEquals(1.0f, finalUpdate.progress)
        assertNotNull(finalUpdate.rgb)

        // Monotonic progress
        for (i in 1 until updates.size) {
            assertTrue(updates[i].progress > updates[i - 1].progress)
        }

        // Exact pixel match against direct full-frame interpolation
        val expected = ByteArray(hdSrc.rgb.size)
        TrilinearInterpolator.applyLutTrilinear(hdSrc.rgb, hdSrc.width, hdSrc.height, lut, 17, expected, Dispatchers.Unconfined)
        assertArrayEquals(expected, finalUpdate.rgb)
    }

    @Test
    fun `cooperative cancellation stops mid-HD chunks cleanly without emitting final HD`() = runTest {
        val renderer = ProgressiveLodRenderer(
            mediumDelayMs = 0L,
            hdDelayMs = 0L,
            hdChunkCount = 6,
            computeDispatcher = Dispatchers.Unconfined,
            delayFn = {}
        )
        val updates = mutableListOf<LodRenderUpdate>()
        var cancelled = false

        val job = launch {
            try {
                renderer.renderProgressive(
                    isDragging = false,
                    lut = warmLut17(),
                    lutSize = 17,
                    bufferProvider = { tier -> testRgbBuffer(tier, srcW = 36, srcH = 30) }
                ) { update ->
                    updates.add(update)
                    if (update.tier == LodTier.LOD_2_HD) {
                        throw CancellationException("Slider moved by user")
                    }
                }
            } catch (_: CancellationException) {
                cancelled = true
            }
        }
        job.join()

        assertTrue(cancelled)
        assertTrue(updates.none { it.isFinalHd })
    }
}
