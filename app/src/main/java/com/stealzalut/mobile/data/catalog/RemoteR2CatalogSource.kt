package com.stealzalut.mobile.data.catalog

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.stealzalut.engine.io.DecodedRgbImage
import com.stealzalut.mobile.domain.CatalogReferenceItem
import com.stealzalut.mobile.domain.CatalogSourceKind
import com.stealzalut.mobile.domain.ReferenceCatalog
import com.stealzalut.mobile.domain.ReferenceCatalogSource
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL

data class CatalogHttpResponse(
    val statusCode: Int,
    val body: String,
    val headers: Map<String, String> = emptyMap()
)

interface CatalogHttpTransport {
    fun getResponse(url: String, headers: Map<String, String> = emptyMap()): CatalogHttpResponse
    fun getBytes(url: String, headers: Map<String, String> = emptyMap()): ByteArray?
}

private class DefaultCatalogHttpTransport : CatalogHttpTransport {
    override fun getResponse(url: String, headers: Map<String, String>): CatalogHttpResponse {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 8000
            readTimeout = 10000
            instanceFollowRedirects = true
            headers.forEach { (k, v) -> setRequestProperty(k, v) }
        }
        return try {
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            val respHeaders = mutableMapOf<String, String>()
            conn.headerFields.forEach { (k, v) ->
                if (!k.isNullOrBlank() && !v.isNullOrEmpty()) {
                    respHeaders[k.lowercase()] = v.first()
                }
            }
            CatalogHttpResponse(statusCode = code, body = body, headers = respHeaders)
        } finally {
            conn.disconnect()
        }
    }

    override fun getBytes(url: String, headers: Map<String, String>): ByteArray? {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 8000
            readTimeout = 12000
            instanceFollowRedirects = true
            headers.forEach { (k, v) -> setRequestProperty(k, v) }
        }
        return try {
            if (conn.responseCode !in 200..299) return null
            conn.inputStream.use { it.readBytes() }
        } finally {
            conn.disconnect()
        }
    }
}

/**
 * Scalable Cloudflare R2 / public CDN catalog adapter with:
 * - 24h local disk TTL on `catalog.json` + HTTP `ETag` / `If-None-Match` (HTTP 304 = 0 bandwidth)
 * - Bounded 15 MB disk LRU cache + 8 MB RAM LRU cache (no `recycle()`) for WebP thumbnails
 * - In-RAM 512px WebP reference streaming for LUT extraction only (never written to gallery)
 */
class RemoteR2CatalogSource(
    context: Context? = null,
    private val baseUrl: String,
    private val cacheRootDir: File = File(
        requireNotNull(context) { "Context or explicit cacheRootDir required" }.cacheDir,
        "catalog_cache"
    ),
    private val transport: CatalogHttpTransport = DefaultCatalogHttpTransport(),
    private val ramCache: CatalogThumbnailRamCache = CatalogThumbnailRamCache(),
    private val catalogTtlMs: Long = DEFAULT_CATALOG_TTL_MS,
    private val maxDiskThumbBytes: Long = DEFAULT_MAX_DISK_THUMB_BYTES,
    private val clock: () -> Long = { System.currentTimeMillis() },
    private val bytesToBitmapDecoder: (ByteArray) -> Bitmap? = { bytes ->
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
    },
    private val rgbDecoder: (InputStream, Int) -> DecodedRgbImage = { stream, maxDim ->
        CatalogBitmapUtils.decodeStreamToRgb(stream, maxDim)
    },
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) : ReferenceCatalogSource {

    override val sourceKind: CatalogSourceKind = CatalogSourceKind.CLOUDFLARE_R2

    private val diskLock = Any()
    private val normalizedBaseUrl: String = baseUrl.trim().trimEnd('/')
    private val catalogFile: File get() = File(cacheRootDir, "catalog.json")
    private val metaFile: File get() = File(cacheRootDir, "catalog.meta.json")
    private val thumbsDir: File get() = File(cacheRootDir, "thumbs")

    override suspend fun loadCatalog(forceRefresh: Boolean): Result<ReferenceCatalog> = withContext(ioDispatcher) {
        if (normalizedBaseUrl.isEmpty()) {
            return@withContext Result.failure(IllegalStateException("CATALOG_BASE_URL is empty"))
        }

        val (existingJson, meta) = synchronized(diskLock) {
            val json = if (catalogFile.isFile) runCatching { catalogFile.readText(Charsets.UTF_8) }.getOrNull() else null
            val metaPair = readMetaLocked()
            json to metaPair
        }

        val now = clock()
        if (!forceRefresh && existingJson != null && meta != null && (now - meta.fetchedAtMs) < catalogTtlMs) {
            return@withContext runCatching {
                CatalogJsonParser.parse(existingJson, CatalogSourceKind.CLOUDFLARE_R2)
            }
        }

        val requestHeaders = buildMap {
            if (!meta?.etag.isNullOrBlank()) {
                put("If-None-Match", meta!!.etag!!)
            }
        }

        val networkResult = runCatching {
            val response = transport.getResponse("$normalizedBaseUrl/catalog.json", requestHeaders)
            when {
                response.statusCode == 304 && existingJson != null -> {
                    val refreshedEtag = response.headers["etag"] ?: meta?.etag
                    synchronized(diskLock) {
                        writeMetaLocked(CatalogCacheMeta(etag = refreshedEtag, fetchedAtMs = clock()))
                    }
                    CatalogJsonParser.parse(existingJson, CatalogSourceKind.CLOUDFLARE_R2)
                }

                response.statusCode in 200..299 -> {
                    val parsed = CatalogJsonParser.parse(response.body, CatalogSourceKind.CLOUDFLARE_R2)
                    val newEtag = response.headers["etag"]
                    synchronized(diskLock) {
                        cacheRootDir.mkdirs()
                        catalogFile.writeText(response.body, Charsets.UTF_8)
                        writeMetaLocked(CatalogCacheMeta(etag = newEtag, fetchedAtMs = clock()))
                    }
                    parsed
                }

                else -> throw IOException("HTTP ${response.statusCode} fetching remote catalog")
            }
        }

        if (networkResult.isSuccess) return@withContext networkResult

        if (existingJson != null) {
            return@withContext runCatching {
                CatalogJsonParser.parse(existingJson, CatalogSourceKind.CLOUDFLARE_R2)
            }
        }
        networkResult
    }

    override suspend fun loadThumbnail(item: CatalogReferenceItem): Bitmap? = withContext(ioDispatcher) {
        if (normalizedBaseUrl.isEmpty()) return@withContext null

        val ramKey = "r2:${item.id}"
        ramCache.get(ramKey)?.let { return@withContext it }

        val thumbFile = synchronized(diskLock) {
            File(thumbsDir, sanitizeFilename(item.thumbPath))
        }
        val diskBytes = synchronized(diskLock) {
            if (thumbFile.isFile) {
                thumbFile.setLastModified(clock())
                runCatching { thumbFile.readBytes() }.getOrNull()
            } else {
                null
            }
        }
        if (diskBytes != null) {
            val bmp = runCatching { bytesToBitmapDecoder(diskBytes) }.getOrNull()
            if (bmp != null) {
                ramCache.put(ramKey, bmp)
                return@withContext bmp
            }
        }

        val url = buildUrl(item.thumbPath)
        val fetched = runCatching { transport.getBytes(url) }.getOrNull() ?: return@withContext null
        val decoded = runCatching { bytesToBitmapDecoder(fetched) }.getOrNull() ?: return@withContext null

        synchronized(diskLock) {
            runCatching {
                thumbsDir.mkdirs()
                thumbFile.writeBytes(fetched)
                thumbFile.setLastModified(clock())
                trimThumbDiskCacheLocked()
            }
        }
        ramCache.put(ramKey, decoded)
        decoded
    }

    override suspend fun streamReferenceForLut(item: CatalogReferenceItem): Result<DecodedRgbImage> =
        withContext(ioDispatcher) {
            if (normalizedBaseUrl.isEmpty()) {
                return@withContext Result.failure(IllegalStateException("CATALOG_BASE_URL is empty"))
            }
            val url = buildUrl(item.refPath)
            runCatching {
                val bytes = transport.getBytes(url)
                    ?: throw IOException("Empty or failed response streaming $url")
                ByteArrayInputStream(bytes).use { stream ->
                    rgbDecoder(stream, MAX_REF_DIM)
                }
            }
        }

    override fun trimMemory(level: Int) {
        ramCache.trimMemory(level)
    }

    override fun clearMemoryCache() {
        ramCache.evictAll()
    }

    private fun buildUrl(relativePath: String): String =
        "$normalizedBaseUrl/${relativePath.trimStart('/')}"

    private fun sanitizeFilename(path: String): String =
        path.trimStart('/').replace('/', '_').replace('\\', '_')

    private fun readMetaLocked(): CatalogCacheMeta? {
        if (!metaFile.isFile) return null
        return runCatching {
            val obj = JSONObject(metaFile.readText(Charsets.UTF_8))
            CatalogCacheMeta(
                etag = obj.optString("etag", "").takeIf { it.isNotBlank() },
                fetchedAtMs = obj.optLong("fetched_at_ms", 0L)
            )
        }.getOrNull()
    }

    private fun writeMetaLocked(meta: CatalogCacheMeta) {
        cacheRootDir.mkdirs()
        val obj = JSONObject().apply {
            if (!meta.etag.isNullOrBlank()) put("etag", meta.etag)
            put("fetched_at_ms", meta.fetchedAtMs)
        }
        metaFile.writeText(obj.toString(), Charsets.UTF_8)
    }

    private fun trimThumbDiskCacheLocked() {
        val files = thumbsDir.listFiles()?.filter { it.isFile } ?: return
        var total = files.sumOf { it.length() }
        if (total <= maxDiskThumbBytes) return
        val ordered = files.sortedBy { it.lastModified() }
        for (file in ordered) {
            if (total <= maxDiskThumbBytes) break
            val len = file.length()
            if (file.delete()) {
                total -= len
            }
        }
    }

    private data class CatalogCacheMeta(
        val etag: String?,
        val fetchedAtMs: Long
    )

    companion object {
        const val DEFAULT_CATALOG_TTL_MS: Long = 24L * 60L * 60L * 1000L
        const val DEFAULT_MAX_DISK_THUMB_BYTES: Long = 15L * 1024L * 1024L
        const val MAX_REF_DIM: Int = 512
    }
}
