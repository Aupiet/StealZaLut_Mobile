package com.stealzalut.mobile.data.engine

import android.content.Context
import com.stealzalut.engine.ImageEngine
import com.stealzalut.engine.kotlin.KotlinImageEngine
import com.stealzalut.engine.model.EngineConfig
import com.stealzalut.engine.model.EngineType
import com.stealzalut.mobile.data.bridge.PythonBridgeRepository

/**
 * Central engine provider for StealZaLUT Mobile.
 * Operates on the 100% pure Kotlin native engine ([KotlinImageEngine]) backed by
 * [AndroidImageIoAdapter] for Bitmap/EXIF/ColorSpace/ExportMemoryGuard I/O.
 */
object EngineManager {
    private const val PREF_KEY_ENGINE = "KEY_STEALZALUT_ENGINE"

    @Volatile
    private var activeType: EngineType = EngineType.KOTLIN

    @Volatile
    private var cachedKotlinEngine: KotlinImageEngine? = null

    fun init(context: Context) {
        val appContext = context.applicationContext
        val prefs = appContext.getSharedPreferences("stealzalut_engine_prefs", Context.MODE_PRIVATE)
        if (prefs.getString(PREF_KEY_ENGINE, null) != "kotlin") {
            prefs.edit().putString(PREF_KEY_ENGINE, "kotlin").apply()
        }
        activeType = EngineType.KOTLIN
        if (cachedKotlinEngine == null) {
            synchronized(this) {
                if (cachedKotlinEngine == null) {
                    cachedKotlinEngine = KotlinImageEngine(
                        config = EngineConfig(type = EngineType.KOTLIN),
                        imageIo = AndroidImageIoAdapter(appContext)
                    )
                }
            }
        }
    }

    fun getEngineType(): EngineType = activeType

    fun setEngineType(context: Context?, type: EngineType) {
        // Pure Kotlin engine is the sole runtime after Chaquopy removal
        activeType = EngineType.KOTLIN
        if (context != null) {
            val prefs = context.applicationContext.getSharedPreferences(
                "stealzalut_engine_prefs",
                Context.MODE_PRIVATE
            )
            prefs.edit().putString(PREF_KEY_ENGINE, "kotlin").apply()
        }
    }

    fun getKotlinEngine(context: Context): KotlinImageEngine {
        val existing = cachedKotlinEngine
        if (existing != null) return existing
        init(context)
        return cachedKotlinEngine!!
    }

    @Suppress("UNUSED_PARAMETER")
    fun getEngine(context: Context, bridgeRepo: PythonBridgeRepository? = null): ImageEngine {
        return getKotlinEngine(context)
    }
}
