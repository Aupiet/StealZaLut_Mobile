package com.stealzalut.mobile.data.catalog

import android.graphics.Bitmap
import com.stealzalut.engine.io.DecodedRgbImage
import com.stealzalut.mobile.data.cache.JvmLruCacheBackend
import com.stealzalut.mobile.domain.CatalogSourceKind
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileNotFoundException

class RemoteAndHybridCatalogSourceTest {

    @TempDir
    lateinit var tempDir: File

    private val remoteJson = """
        {
          "version": 2,
          "generated_at": "2026-11-26T01:00:00Z",
          "base_url": "https://cdn.example.r2.dev",
          "count": 1,
          "items": [
            {
              "id": "r2-001",
              "title": "R2 Alpine Sunset",
              "category": "golden",
              "ref_path": "refs/r2-001.webp",
              "thumb_path": "thumbs/r2-001.webp",
              "orientation": "landscape",
              "lighting_tag": "golden",
              "mean_luma": 0.58,
              "contrast_std": 0.34,
              "chroma_mean": 0.09,
              "warmth_bias": 0.22,
              "is_monochrome": false,
              "has_skin_friendly_palette": true,
              "dominant_hexes": ["#D97A2B"],
              "dominant_hues": [55.0],
              "color_tags": ["orange"],
              "complementary_tags": ["blue"],
              "labels": ["golden", "sunset"]
            }
          ]
        }
    """.trimIndent()

    private val localJson = """
        {
          "version": 1,
          "generated_at": "2026-11-26T00:00:00Z",
          "base_url": "",
          "count": 1,
          "items": [
            {
              "id": "local-001",
              "title": "Local Moody Alley",
              "category": "night",
              "ref_path": "refs/local-001.webp",
              "thumb_path": "thumbs/local-001.webp",
              "orientation": "portrait",
              "lighting_tag": "night",
              "mean_luma": 0.22,
              "contrast_std": 0.45,
              "chroma_mean": 0.05,
              "warmth_bias": -0.05,
              "is_monochrome": false,
              "has_skin_friendly_palette": false,
              "dominant_hexes": ["#093545"],
              "dominant_hues": [220.0],
              "color_tags": ["teal"],
              "complementary_tags": ["orange"],
              "labels": ["night"]
            }
          ]
        }
    """.trimIndent()

    @Test
    fun `remote r2 catalog honors 24h TTL and ETag 304 without re-downloading JSON`() = runTest {
        var nowMs = 1_000_000L
        var catalogRequests = 0
        var lastIfNoneMatch: String? = null
        var nextStatus = 200

        val transport = object : CatalogHttpTransport {
            override fun getResponse(url: String, headers: Map<String, String>): CatalogHttpResponse {
                catalogRequests++
                lastIfNoneMatch = headers["If-None-Match"]
                return when (nextStatus) {
                    200 -> CatalogHttpResponse(200, remoteJson, mapOf("etag" to "\"v2-etag\""))
                    304 -> CatalogHttpResponse(304, "", mapOf("etag" to "\"v2-etag\""))
                    else -> CatalogHttpResponse(500, "Server error")
                }
            }

            override fun getBytes(url: String, headers: Map<String, String>): ByteArray? = null
        }

        val ramCache = CatalogThumbnailRamCache(
            backend = JvmLruCacheBackend(8 * 1024 * 1024) { _, b -> b.allocationByteCount }
        )

        val remote = RemoteR2CatalogSource(
            baseUrl = "https://cdn.example.r2.dev/",
            cacheRootDir = File(tempDir, "r2_ttl"),
            transport = transport,
            ramCache = ramCache,
            clock = { nowMs }
        )

        // 1. Cold fetch hits network
        val first = remote.loadCatalog().getOrThrow()
        assertEquals("r2-001", first.items.single().id)
        assertEquals(1, catalogRequests)

        // 2. Within 24h TTL -> zero network calls
        nowMs += 60 * 60 * 1000L
        val second = remote.loadCatalog().getOrThrow()
        assertEquals("r2-001", second.items.single().id)
        assertEquals(1, catalogRequests)

        // 3. After 24h TTL -> sends If-None-Match and honors 304 without rewriting body
        nowMs += 24L * 60L * 60L * 1000L
        nextStatus = 304
        val third = remote.loadCatalog().getOrThrow()
        assertEquals(2, catalogRequests)
        assertEquals("\"v2-etag\"", lastIfNoneMatch)
        assertEquals("r2-001", third.items.single().id)

        // 4. Subsequent call within refreshed 24h TTL -> back to 0 network calls
        nowMs += 30_000L
        val fourth = remote.loadCatalog().getOrThrow()
        assertEquals(2, catalogRequests)
        assertEquals("r2-001", fourth.items.single().id)
    }

    @Test
    fun `remote r2 enforces disk thumb LRU cap and streams 512px ref strictly in RAM`() = runTest {
        var nowMs = 5_000_000L
        val fakeBmp = mockk<Bitmap>(relaxed = true)
        every { fakeBmp.isRecycled } returns false
        every { fakeBmp.allocationByteCount } returns 2048

        val transport = object : CatalogHttpTransport {
            override fun getResponse(url: String, headers: Map<String, String>) =
                CatalogHttpResponse(200, remoteJson)

            override fun getBytes(url: String, headers: Map<String, String>): ByteArray {
                return when {
                    url.endsWith("thumbs/a.webp") -> ByteArray(60) { 1 }
                    url.endsWith("thumbs/b.webp") -> ByteArray(60) { 2 }
                    url.endsWith("refs/r2-001.webp") -> ByteArray(120) { 3 }
                    else -> ByteArray(0)
                }
            }
        }

        val ramCache = CatalogThumbnailRamCache(
            backend = JvmLruCacheBackend(8 * 1024 * 1024) { _, b -> b.allocationByteCount },
            isRecycledCheck = { it.isRecycled }
        )
        val cacheDir = File(tempDir, "r2_thumbs")
        val remote = RemoteR2CatalogSource(
            baseUrl = "https://cdn.example.r2.dev",
            cacheRootDir = cacheDir,
            transport = transport,
            ramCache = ramCache,
            maxDiskThumbBytes = 80L,
            clock = { nowMs },
            bytesToBitmapDecoder = { fakeBmp },
            rgbDecoder = { _, _ -> DecodedRgbImage(ByteArray(12), 2, 2, false) }
        )

        val baseItem = CatalogJsonParser.parse(remoteJson, CatalogSourceKind.CLOUDFLARE_R2).items.single()
        val itemA = baseItem.copy(id = "a", thumbPath = "thumbs/a.webp")
        val itemB = baseItem.copy(id = "b", thumbPath = "thumbs/b.webp")

        assertNotNull(remote.loadThumbnail(itemA))
        nowMs += 1000L
        assertNotNull(remote.loadThumbnail(itemB))

        // Disk cache max is 80 bytes; two 60-byte thumbs evict oldest ('thumbs_a.webp')
        val thumbFiles = File(cacheDir, "thumbs").listFiles()?.map { it.name }.orEmpty()
        assertEquals(listOf("thumbs_b.webp"), thumbFiles)

        // Streaming reference does NOT write anything to disk thumbs or catalog dir
        val refRgb = remote.streamReferenceForLut(baseItem).getOrThrow()
        assertEquals(2, refRgb.width)
        val thumbFilesAfterRef = File(cacheDir, "thumbs").listFiles()?.map { it.name }.orEmpty()
        assertEquals(listOf("thumbs_b.webp"), thumbFilesAfterRef)
    }

    @Test
    fun `hybrid catalog uses local assets with 0 network calls when unconfigured and falls back when remote fails`() = runTest {
        val assetSource = AssetCatalogSource(
            openAsset = { path ->
                if (path == "catalog/catalog.json") ByteArrayInputStream(localJson.toByteArray(Charsets.UTF_8))
                else throw FileNotFoundException(path)
            }
        )

        // 1. Unconfigured baseUrl -> pure local assets
        val localHybrid = HybridCatalogSource(assetSource = assetSource, remoteSource = null)
        assertEquals(CatalogSourceKind.LOCAL_ASSETS, localHybrid.sourceKind)
        val localLoaded = localHybrid.loadCatalog().getOrThrow()
        assertEquals("local-001", localLoaded.items.single().id)

        // 2. Configured remote failing with HTTP 503 -> falls back seamlessly to local assets
        val failingRemote = RemoteR2CatalogSource(
            baseUrl = "https://cdn.example.r2.dev",
            cacheRootDir = File(tempDir, "failing_r2"),
            transport = object : CatalogHttpTransport {
                override fun getResponse(url: String, headers: Map<String, String>) =
                    CatalogHttpResponse(503, "Unavailable")

                override fun getBytes(url: String, headers: Map<String, String>): ByteArray? = null
            }
        )
        val fallbackHybrid = HybridCatalogSource(
            assetSource = assetSource,
            remoteSource = failingRemote,
            networkChecker = { false }
        )
        assertEquals(CatalogSourceKind.HYBRID, fallbackHybrid.sourceKind)
        val fallbackLoaded = fallbackHybrid.loadCatalog().getOrThrow()
        assertEquals("local-001", fallbackLoaded.items.single().id)
        assertEquals(CatalogSourceKind.LOCAL_ASSETS, fallbackLoaded.sourceKind)
    }
}
