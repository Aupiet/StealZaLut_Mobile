package com.stealzalut.mobile.data.catalog

import android.content.Context
import android.graphics.Bitmap
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.stealzalut.engine.io.DecodedRgbImage
import com.stealzalut.mobile.BuildConfig
import com.stealzalut.mobile.domain.CatalogReferenceItem
import com.stealzalut.mobile.domain.CatalogSourceKind
import com.stealzalut.mobile.domain.ReferenceCatalog
import com.stealzalut.mobile.domain.ReferenceCatalogSource
import java.util.concurrent.ConcurrentHashMap

/**
 * Adaptive catalog adapter:
 * - When `CATALOG_BASE_URL` is blank: 100% local [AssetCatalogSource] (0 network calls).
 * - When `CATALOG_BASE_URL` is configured: prioritizes [RemoteR2CatalogSource] (CDN/cache) and
 *   transparently falls back to [AssetCatalogSource] when offline or on remote failure.
 */
class HybridCatalogSource(
    private val assetSource: AssetCatalogSource,
    private val remoteSource: RemoteR2CatalogSource? = null,
    private val networkChecker: () -> Boolean = { true }
) : ReferenceCatalogSource {

    constructor(
        context: Context,
        baseUrl: String = BuildConfig.CATALOG_BASE_URL
    ) : this(
        assetSource = AssetCatalogSource(context),
        remoteSource = baseUrl.trim().takeIf { it.isNotEmpty() }?.let { configuredUrl ->
            RemoteR2CatalogSource(context = context, baseUrl = configuredUrl)
        },
        networkChecker = { checkConnectivity(context) }
    )

    override val sourceKind: CatalogSourceKind
        get() = if (remoteSource == null) CatalogSourceKind.LOCAL_ASSETS else CatalogSourceKind.HYBRID

    private val remoteItemIds: MutableSet<String> = ConcurrentHashMap.newKeySet()

    override suspend fun loadCatalog(forceRefresh: Boolean): Result<ReferenceCatalog> {
        val remote = remoteSource
        if (remote == null) {
            remoteItemIds.clear()
            return assetSource.loadCatalog(forceRefresh)
        }

        // Try remote source (which honors its 24h disk cache even when offline) when online or forced
        val remoteResult = if (networkChecker() || forceRefresh) {
            remote.loadCatalog(forceRefresh)
        } else {
            // Even offline, RemoteR2CatalogSource returns valid cached catalog.json if present
            remote.loadCatalog(forceRefresh = false)
        }

        val remoteCatalog = remoteResult.getOrNull()
        if (remoteCatalog != null && remoteCatalog.items.isNotEmpty()) {
            remoteItemIds.clear()
            remoteCatalog.items.forEach { remoteItemIds.add(it.id) }
            return Result.success(remoteCatalog.copy(sourceKind = CatalogSourceKind.CLOUDFLARE_R2))
        }

        // Fallback seamlessly to local APK starter assets
        remoteItemIds.clear()
        return assetSource.loadCatalog(forceRefresh)
    }

    override suspend fun loadThumbnail(item: CatalogReferenceItem): Bitmap? {
        val remote = remoteSource
        if (remote != null && item.id in remoteItemIds) {
            remote.loadThumbnail(item)?.let { return it }
        }
        return assetSource.loadThumbnail(item)
    }

    override suspend fun streamReferenceForLut(item: CatalogReferenceItem): Result<DecodedRgbImage> {
        val remote = remoteSource
        if (remote != null && item.id in remoteItemIds) {
            val remoteStream = remote.streamReferenceForLut(item)
            if (remoteStream.isSuccess) return remoteStream
        }
        val localResult = assetSource.streamReferenceForLut(item)
        if (localResult.isSuccess || remote == null) return localResult
        return remote.streamReferenceForLut(item)
    }

    override fun trimMemory(level: Int) {
        assetSource.trimMemory(level)
        remoteSource?.trimMemory(level)
    }

    override fun clearMemoryCache() {
        assetSource.clearMemoryCache()
        remoteSource?.clearMemoryCache()
    }

    companion object {
        private fun checkConnectivity(context: Context): Boolean {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
            val network = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(network) ?: return false
            return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        }
    }
}
