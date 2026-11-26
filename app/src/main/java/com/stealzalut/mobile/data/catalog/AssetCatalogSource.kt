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
import java.io.IOException
import java.io.InputStream

/**
 * Local APK-bundled catalog adapter reading `assets/catalog/catalog.json` along with
 * WebP assets under `thumbs/` and `refs/`.
 * Gracefully returns an empty catalog when `assets/catalog/catalog.json` is absent (zero crash).
 */
class AssetCatalogSource(
    context: Context? = null,
    private val assetPrefix: String = DEFAULT_ASSET_PREFIX,
    private val openAsset: (String) -> InputStream = { path ->
        requireNotNull(context) { "Context or custom openAsset required" }.assets.open(path)
    },
    private val ramCache: CatalogThumbnailRamCache = CatalogThumbnailRamCache(),
    private val bitmapDecoder: (InputStream) -> Bitmap? = { BitmapFactory.decodeStream(it) },
    private val rgbDecoder: (InputStream, Int) -> DecodedRgbImage = { stream, maxDim ->
        CatalogBitmapUtils.decodeStreamToRgb(stream, maxDim)
    },
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) : ReferenceCatalogSource {

    override val sourceKind: CatalogSourceKind = CatalogSourceKind.LOCAL_ASSETS

    @Volatile
    private var cachedCatalog: ReferenceCatalog? = null

    override suspend fun loadCatalog(forceRefresh: Boolean): Result<ReferenceCatalog> = withContext(ioDispatcher) {
        if (!forceRefresh) {
            cachedCatalog?.let { return@withContext Result.success(it) }
        }
        val catalogPath = joinAssetPath(assetPrefix, CATALOG_FILENAME)
        runCatching {
            val json = openAsset(catalogPath).bufferedReader(Charsets.UTF_8).use { it.readText() }
            CatalogJsonParser.parse(json, CatalogSourceKind.LOCAL_ASSETS).also {
                cachedCatalog = it
            }
        }.recoverCatching { err ->
            if (err is IOException) {
                ReferenceCatalog(sourceKind = CatalogSourceKind.LOCAL_ASSETS).also {
                    cachedCatalog = it
                }
            } else {
                throw err
            }
        }
    }

    override suspend fun loadThumbnail(item: CatalogReferenceItem): Bitmap? = withContext(ioDispatcher) {
        val cacheKey = "asset:${item.id}"
        ramCache.get(cacheKey)?.let { return@withContext it }

        val thumbAssetPath = joinAssetPath(assetPrefix, item.thumbPath)
        val decoded = runCatching {
            openAsset(thumbAssetPath).use { stream -> bitmapDecoder(stream) }
        }.getOrNull() ?: return@withContext null

        ramCache.put(cacheKey, decoded)
        decoded
    }

    override suspend fun streamReferenceForLut(item: CatalogReferenceItem): Result<DecodedRgbImage> =
        withContext(ioDispatcher) {
            val refAssetPath = joinAssetPath(assetPrefix, item.refPath)
            runCatching {
                openAsset(refAssetPath).use { stream ->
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

    private fun joinAssetPath(prefix: String, relative: String): String {
        val cleanPrefix = prefix.trim('/')
        val cleanRel = relative.trimStart('/')
        return if (cleanPrefix.isEmpty()) cleanRel else "$cleanPrefix/$cleanRel"
    }

    companion object {
        const val DEFAULT_ASSET_PREFIX = "catalog"
        const val CATALOG_FILENAME = "catalog.json"
        const val MAX_REF_DIM = 512
    }
}
