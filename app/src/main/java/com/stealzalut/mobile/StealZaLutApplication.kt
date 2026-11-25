package com.stealzalut.mobile

import android.app.Application
import com.stealzalut.mobile.core.diagnostics.AppLog
import com.stealzalut.mobile.core.diagnostics.CrashReporter
import com.stealzalut.mobile.core.diagnostics.LogLevel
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

    override fun onCreate() {
        super.onCreate()
        AppLog.initialize(this)
        CrashReporter.install(this)
        EngineManager.init(this)

        // Cache maintenance
        applicationScope.launch {
            // Clean up temporary preview cache on startup (LRU policy: > 24h or > 50MB)
            try {
                val previewDir = File(cacheDir, "stealzalut_previews")
                LruCacheManager(previewDir).cleanupOldOrExcessFiles()
            } catch (e: Exception) {
                AppLog.log(LogLevel.WARN, TAG, "Initial cache cleanup failed.", e)
            }
        }
    }

    companion object {
        private const val TAG = "StealZaLutApp"
    }
}
