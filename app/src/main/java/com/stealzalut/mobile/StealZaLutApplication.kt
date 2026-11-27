package com.stealzalut.mobile

import android.app.Application
import android.content.ComponentCallbacks2
import com.stealzalut.mobile.core.di.AppContainer
import com.stealzalut.mobile.core.diagnostics.AppLog
import com.stealzalut.mobile.core.diagnostics.CrashReporter
import com.stealzalut.mobile.core.diagnostics.LogLevel
import com.stealzalut.mobile.core.image.ThumbnailMemoryCache
import com.stealzalut.mobile.data.cache.LruCacheManager
import com.stealzalut.mobile.data.engine.EngineManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.File

/**
 * Application class for StealZaLUT.
 * Operates on the 100% pure Kotlin native engine (:engine).
 */
class StealZaLutApplication : Application() {

    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        AppLog.initialize(this)
        CrashReporter.install(this)
        EngineManager.init(this)
        container = AppContainer(this)

        // Cache maintenance
        applicationScope.launch {
            // Clean up temporary preview cache on startup (LRU policy: > 24h or > 50MB)
            try {
                val previewDir = File(cacheDir, "stealzalut_previews")
                LruCacheManager(previewDir).cleanupOldOrExcessFiles()
                container.recentSourcePhotosStore.listRecent()
            } catch (e: Exception) {
                AppLog.log(LogLevel.WARN, TAG, "Initial cache cleanup failed.", e)
            }
        }
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        ThumbnailMemoryCache.onTrimMemory(level)
        if (::container.isInitialized) {
            container.renderBitmapCache.onTrimMemory(level)
            container.referenceCatalogSource.trimMemory(level)
            container.recentSourcePhotosStore.trimMemory(level)
        }
    }

    override fun onLowMemory() {
        super.onLowMemory()
        ThumbnailMemoryCache.clear()
        if (::container.isInitialized) {
            container.renderBitmapCache.onLowMemory()
            container.referenceCatalogSource.clearMemoryCache()
            container.recentSourcePhotosStore.clearMemoryCache()
        }
    }

    companion object {
        private const val TAG = "StealZaLutApp"
    }
}
