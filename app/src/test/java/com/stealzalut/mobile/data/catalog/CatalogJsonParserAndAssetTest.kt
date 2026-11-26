package com.stealzalut.mobile.data.catalog

import android.content.ComponentCallbacks2
import android.graphics.Bitmap
import com.stealzalut.engine.io.DecodedRgbImage
import com.stealzalut.mobile.data.cache.JvmLruCacheBackend
import com.stealzalut.mobile.domain.CatalogSourceKind
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.ByteArrayInputStream
import java.io.FileNotFoundException

class CatalogJsonParserAndAssetTest {

    private val sampleJson = """
        {
          "version": 1,
          "generated_at": "2026-11-26T00:00:00Z",
          "base_url": "",
          "count": 1,
          "items": [
            {
              "id": "tokyo-001",
              "title": "Shinjuku Rain",
              "category": "tokyo",
              "ref_path": "refs/tokyo-001.webp",
              "thumb_path": "thumbs/tokyo-001.webp",
              "orientation": "portrait",
              "lighting_tag": "night",
              "mean_luma": 0.254,
              "contrast_std": 0.458,
              "chroma_mean": 0.062,
              "warmth_bias": -0.036,
              "is_monochrome": false,
              "has_skin_friendly_palette": true,
              "dominant_hexes": ["#010414", "#0F172E"],
              "dominant_hues": [265.0, 269.0],
              "color_tags": ["blue", "purple"],
              "complementary_tags": ["yellow", "orange"],
              "labels": ["night", "neon", "portrait"]
            }
          ]
        }
    """.trimIndent()

    @Test
    fun `parses catalog json schema completely`() {
        val catalog = CatalogJsonParser.parse(sampleJson, CatalogSourceKind.LOCAL_ASSETS)
        assertEquals(1, catalog.version)
        assertEquals(1, catalog.items.size)
        val item = catalog.items.first()
        assertEquals("tokyo-001", item.id)
        assertEquals("Shinjuku Rain", item.title)
        assertEquals("night", item.lightingTag)
        assertEquals("portrait", item.orientation)
        assertTrue(item.hasSkinFriendlyPalette)
        assertEquals(listOf("blue", "purple"), item.colorTags)
        assertEquals(listOf("yellow", "orange"), item.complementaryTags)
        assertEquals(listOf("#010414", "#0F172E"), item.dominantHexes)
    }

    @Test
    fun `asset catalog source returns empty catalog when catalog json is absent`() = runTest {
        val source = AssetCatalogSource(
            openAsset = { throw FileNotFoundException("Missing $it") }
        )
        val res = source.loadCatalog()
        assertTrue(res.isSuccess)
        assertTrue(res.getOrThrow().items.isEmpty())
    }

    @Test
    fun `asset catalog source caches thumbnails without recycle and streams 512px reference in RAM`() = runTest {
        var thumbOpenCount = 0
        val bmp = mockk<Bitmap>(relaxed = true)
        every { bmp.isRecycled } returns false
        every { bmp.allocationByteCount } returns 4096

        val backend = JvmLruCacheBackend<String, Bitmap>(capacity = 8192) { _, v -> v.allocationByteCount }
        val ramCache = CatalogThumbnailRamCache(backend = backend, isRecycledCheck = { it.isRecycled })
        val expectedRgb = DecodedRgbImage(pixels = ByteArray(12), width = 2, height = 2, wasReducedForMemory = true)

        val source = AssetCatalogSource(
            openAsset = { path ->
                when (path) {
                    "catalog/catalog.json" -> ByteArrayInputStream(sampleJson.toByteArray(Charsets.UTF_8))
                    "catalog/thumbs/tokyo-001.webp" -> {
                        thumbOpenCount++
                        ByteArrayInputStream(byteArrayOf(1, 2, 3))
                    }
                    "catalog/refs/tokyo-001.webp" -> ByteArrayInputStream(byteArrayOf(4, 5, 6))
                    else -> throw FileNotFoundException(path)
                }
            },
            ramCache = ramCache,
            bitmapDecoder = { bmp },
            rgbDecoder = { _, maxDim ->
                assertEquals(512, maxDim)
                expectedRgb
            }
        )

        val catalog = source.loadCatalog().getOrThrow()
        val item = catalog.items.single()

        assertNotNull(source.loadThumbnail(item))
        assertNotNull(source.loadThumbnail(item))
        assertEquals(1, thumbOpenCount, "Second thumbnail load must hit RAM LruCache")

        val streamed = source.streamReferenceForLut(item).getOrThrow()
        assertEquals(2, streamed.width)
        assertEquals(2, streamed.height)

        source.trimMemory(ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN)
        assertEquals(0, ramCache.sizeBytes())
        verify(exactly = 0) { bmp.recycle() }
        assertNull(ramCache.get("asset:${item.id}"))
    }
}
