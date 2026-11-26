package com.stealzalut.mobile.core.di

import android.content.Context
import com.stealzalut.engine.kotlin.KotlinImageEngine
import com.stealzalut.mobile.data.bridge.PythonBridgeRepository
import com.stealzalut.mobile.data.cache.RecentSourcePhotosStore
import com.stealzalut.mobile.data.cache.RenderBitmapCache
import com.stealzalut.mobile.data.catalog.HybridCatalogSource
import com.stealzalut.mobile.data.engine.AndroidImageIoAdapter
import com.stealzalut.mobile.data.engine.EngineManager
import com.stealzalut.mobile.data.index.JsonLocalLutIndex
import com.stealzalut.mobile.data.network.UnsplashPhotoSource
import com.stealzalut.mobile.data.repository.PresetRepository
import com.stealzalut.mobile.data.repository.SavedImageRepository
import com.stealzalut.mobile.data.vision.MlKitFaceDetector
import com.stealzalut.mobile.domain.FaceRegionDetector
import com.stealzalut.mobile.domain.LocalLutIndex
import com.stealzalut.mobile.domain.ReferenceCatalogSource
import com.stealzalut.mobile.domain.ReferencePhotoSource

/**
 * Lightweight manual dependency container (Ports & Adapters) anchored in [com.stealzalut.mobile.StealZaLutApplication].
 */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val kotlinEngine: KotlinImageEngine by lazy {
        EngineManager.getKotlinEngine(appContext)
    }

    val presetRepository: PresetRepository by lazy {
        PresetRepository(appContext)
    }

    val savedImageRepository: SavedImageRepository by lazy {
        SavedImageRepository(appContext)
    }

    val bridgeRepository: PythonBridgeRepository by lazy {
        PythonBridgeRepository(appContext)
    }

    val imageIoAdapter: AndroidImageIoAdapter by lazy {
        AndroidImageIoAdapter(appContext)
    }

    val referencePhotoSource: ReferencePhotoSource by lazy {
        UnsplashPhotoSource(appContext)
    }

    val faceRegionDetector: FaceRegionDetector by lazy {
        MlKitFaceDetector()
    }

    val localLutIndex: LocalLutIndex by lazy {
        JsonLocalLutIndex(appContext)
    }

    val renderBitmapCache: RenderBitmapCache by lazy {
        RenderBitmapCache()
    }

    val referenceCatalogSource: ReferenceCatalogSource by lazy {
        HybridCatalogSource(appContext)
    }

    val recentSourcePhotosStore: RecentSourcePhotosStore by lazy {
        RecentSourcePhotosStore(appContext)
    }
}
