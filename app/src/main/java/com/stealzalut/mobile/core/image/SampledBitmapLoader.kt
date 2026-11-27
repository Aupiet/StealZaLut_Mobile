package com.stealzalut.mobile.core.image

import android.content.ComponentCallbacks2
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import java.io.File

/**
 * Bounded in-memory LRU cache for small decoded thumbnails (Gallery tiles, Preset cards).
 * Eliminates redundant disk I/O and spinner flashes when switching tabs or scrolling.
 */
object ThumbnailMemoryCache {
    private const val MAX_CACHE_BYTES = 12 * 1024 * 1024 // 12 MB cap

    private val cache = object : LruCache<String, Bitmap>(MAX_CACHE_BYTES) {
        override fun sizeOf(key: String, value: Bitmap): Int =
            value.allocationByteCount.coerceAtLeast(1)
    }

    fun buildKey(path: String, maxDimension: Int): String = "$path@$maxDimension"

    fun get(key: String): Bitmap? {
        val bmp = cache.get(key)
        return if (bmp != null && !bmp.isRecycled) bmp else null
    }

    fun put(key: String, bitmap: Bitmap) {
        if (!bitmap.isRecycled) {
            cache.put(key, bitmap)
        }
    }

    fun onTrimMemory(level: Int) {
        if (level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND) {
            cache.evictAll()
        } else if (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW || level == ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN) {
            cache.trimToSize(MAX_CACHE_BYTES / 2)
        }
    }

    fun clear() {
        cache.evictAll()
    }
}

object SampledBitmapLoader {
    fun decodeFile(file: File, maxDimension: Int): Bitmap? {
        require(maxDimension > 0) { "Maximum bitmap dimension must be positive." }
        if (!file.isFile) return null

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        val options = BitmapFactory.Options().apply {
            inSampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, maxDimension)
        }
        return BitmapFactory.decodeFile(file.absolutePath, options)
    }

    fun decodeFileCached(file: File, maxDimension: Int): Bitmap? {
        val key = ThumbnailMemoryCache.buildKey(file.absolutePath, maxDimension)
        ThumbnailMemoryCache.get(key)?.let { return it }
        val decoded = decodeFile(file, maxDimension) ?: return null
        ThumbnailMemoryCache.put(key, decoded)
        return decoded
    }

    internal fun calculateInSampleSize(width: Int, height: Int, maxDimension: Int): Int {
        require(width > 0 && height > 0) { "Bitmap dimensions must be positive." }
        require(maxDimension > 0) { "Maximum bitmap dimension must be positive." }

        val sourceMaxDimension = maxOf(width, height)
        var sampleSize = 1
        while (sourceMaxDimension / sampleSize > maxDimension && sampleSize <= Int.MAX_VALUE / 2) {
            sampleSize *= 2
        }
        return sampleSize
    }
}
