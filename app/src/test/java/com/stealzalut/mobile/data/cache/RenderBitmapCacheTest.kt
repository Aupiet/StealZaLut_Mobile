package com.stealzalut.mobile.data.cache

import android.content.ComponentCallbacks2
import android.graphics.Bitmap
import com.stealzalut.mobile.ui.viewmodel.studio.LodTier
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class RenderBitmapCacheTest {

    private fun fakeBitmap(sizeKb: Int = 1024, recycled: Boolean = false): Bitmap {
        val bmp = mockk<Bitmap>(relaxed = true)
        every { bmp.allocationByteCount } returns sizeKb * 1024
        every { bmp.isRecycled } returns recycled
        return bmp
    }

    private fun createJvmCache(maxBudgetKb: Int = 3072, maxRawLutEntries: Int = 12): RenderBitmapCache {
        return RenderBitmapCache(
            bitmapBackend = JvmLruCacheBackend(maxBudgetKb) { _, bmp -> (bmp.allocationByteCount / 1024).coerceAtLeast(1) },
            rawLutBackend = JvmLruCacheBackend(maxRawLutEntries) { _, _ -> 1 },
            isRecycledCheck = { it.isRecycled }
        )
    }

    private fun keyFor(
        lutId: String,
        luma: Float = 0.48f,
        skin: Float = 0.72f,
        lodTier: LodTier = LodTier.LOD_2_HD
    ): RenderCacheKey = RenderCacheKey.create(
        sourceId = "src_1",
        lutId = lutId,
        methodKey = "look",
        lutSize = 33,
        lodTier = lodTier,
        preserveLuminance = luma,
        skinProtection = skin,
        neutralLock = 0.35f,
        preserveVivid = 0.30f,
        smoothSigma = 0.0f
    )

    @Test
    fun `RenderCacheKey quantizes floats to 0_01 precision cleanly`() {
        val k1 = keyFor("tokyo", luma = 0.481f, skin = 0.724f)
        val k2 = keyFor("tokyo", luma = 0.484f, skin = 0.719f)
        val kDiff = keyFor("tokyo", luma = 0.49f, skin = 0.72f)

        assertEquals(k1, k2)
        assertNotEquals(k1, kDiff)
        assertEquals(48, k1.lumaQ)
        assertEquals(72, k1.skinQ)
    }

    @Test
    fun `cache hit, LRU eviction and zero bitmap recycle on eviction`() {
        val cache = createJvmCache(maxBudgetKb = 2500)
        val b1 = fakeBitmap(sizeKb = 1000)
        val b2 = fakeBitmap(sizeKb = 1000)
        val b3 = fakeBitmap(sizeKb = 1000)

        cache.putBitmap(keyFor("lut1"), b1)
        cache.putBitmap(keyFor("lut2"), b2)
        // Touch lut1 so lut2 becomes LRU
        assertNotNull(cache.getBitmap(keyFor("lut1")))

        // Inserting b3 (1000KB) exceeds 2500KB -> evicts lut2 cleanly without calling recycle()
        cache.putBitmap(keyFor("lut3"), b3)

        assertNotNull(cache.getBitmap(keyFor("lut1")))
        assertNull(cache.getBitmap(keyFor("lut2")))
        assertNotNull(cache.getBitmap(keyFor("lut3")))

        verify(exactly = 0) { b1.recycle() }
        verify(exactly = 0) { b2.recycle() }
        verify(exactly = 0) { b3.recycle() }
    }

    @Suppress("DEPRECATION")
    @Test
    fun `onTrimMemory trims half on RUNNING_LOW and evicts all on UI_HIDDEN or onLowMemory`() {
        val cache = createJvmCache(maxBudgetKb = 4096)
        val b1 = fakeBitmap(sizeKb = 1500)
        val b2 = fakeBitmap(sizeKb = 1500)
        cache.putBitmap(keyFor("a"), b1)
        cache.putBitmap(keyFor("b"), b2)
        cache.putRawLut("raw_1", FloatArray(10))

        // RUNNING_LOW trims bitmap cache to <= maxSize / 2 (2048 KB)
        cache.onTrimMemory(ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW)
        assertNull(cache.getBitmap(keyFor("a")))
        assertNotNull(cache.getBitmap(keyFor("b")))
        assertEquals(1, cache.rawLutCount())

        // UI_HIDDEN clears everything without calling recycle()
        cache.onTrimMemory(ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN)
        assertNull(cache.getBitmap(keyFor("b")))
        assertEquals(0, cache.sizeKb())
        assertEquals(0, cache.rawLutCount())

        cache.putBitmap(keyFor("c"), b1)
        cache.onLowMemory()
        assertNull(cache.getBitmap(keyFor("c")))
        verify(exactly = 0) { b1.recycle() }
        verify(exactly = 0) { b2.recycle() }
    }

    @Test
    fun `RenderCacheKey invalidates when zoneWeights or zoneOverrides change`() {
        val cache = createJvmCache(maxBudgetKb = 4096)
        val sigDefault = RenderCacheKey.computeZoneSignature(emptyMap(), mapOf(1 to 1.0f))
        assertEquals(0, sigDefault)

        val keyBase = keyFor("tokyo")
        val bmpBase = fakeBitmap(sizeKb = 512)
        cache.putBitmap(keyBase, bmpBase)

        val sigZero = RenderCacheKey.computeZoneSignature(emptyMap(), mapOf(1 to 0.0f))
        val sigBoost = RenderCacheKey.computeZoneSignature(emptyMap(), mapOf(1 to 1.5f))
        val sigOverride = RenderCacheKey.computeZoneSignature(mapOf(1 to 3), emptyMap())

        val keyZero = keyBase.copy(zoneSignature = sigZero)
        val keyBoost = keyBase.copy(zoneSignature = sigBoost)
        val keyOverride = keyBase.copy(zoneSignature = sigOverride)

        assertNotEquals(keyBase, keyZero)
        assertNotEquals(keyZero, keyBoost)
        assertNotEquals(keyBase, keyOverride)
        assertNotNull(cache.getBitmap(keyBase))
        assertNull(cache.getBitmap(keyZero))
        assertNull(cache.getBitmap(keyBoost))
        assertNull(cache.getBitmap(keyOverride))
    }

    @Test
    fun `rawLutCache evicts oldest beyond 12 entries`() {
        val cache = createJvmCache(maxRawLutEntries = 12)
        for (i in 0..12) {
            cache.putRawLut("k_$i", floatArrayOf(i.toFloat()))
        }
        assertNull(cache.getRawLut("k_0"))
        assertEquals(12f, cache.getRawLut("k_12")?.first())
        assertEquals(12, cache.rawLutCount())
    }
}
