package com.stealzalut.mobile.data.catalog

import android.content.ComponentCallbacks2
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.stealzalut.engine.io.DecodedRgbImage
import com.stealzalut.mobile.data.cache.AndroidLruCacheBackend
import com.stealzalut.mobile.data.cache.LruCacheBackend
import java.io.IOException
import java.io.InputStream
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Bounded 8 MB in-memory thumbnail cache for catalog entries.
 * Anti-crash guarantee: NEVER calls `bitmap.recycle()` in `entryRemoved()` so Compose draw frames
 * never crash with `Canvas: trying to use a recycled bitmap`.
 */
class CatalogThumbnailRamCache internal constructor(
    private val backend: LruCacheBackend<String, Bitmap>,
    private val isRecycledCheck: (Bitmap) -> Boolean = { it.isRecycled }
) {
    constructor(maxBytes: Int = DEFAULT_MAX_BYTES) : this(
        backend = AndroidLruCacheBackend(max(1024, maxBytes)) { _, bmp ->
            max(1, bmp.allocationByteCount)
        },
        isRecycledCheck = { it.isRecycled }
    )

    fun get(key: String): Bitmap? {
        val bmp = backend.get(key) ?: return null
        return if (isRecycledCheck(bmp)) null else bmp
    }

    fun put(key: String, bitmap: Bitmap) {
        if (!isRecycledCheck(bitmap)) {
            backend.put(key, bitmap)
        }
    }

    @Suppress("DEPRECATION")
    fun trimMemory(level: Int) {
        when {
            level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN -> backend.evictAll()
            level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW -> backend.trimToSize(backend.maxSize() / 2)
        }
    }

    fun evictAll() {
        backend.evictAll()
    }

    fun sizeBytes(): Int = backend.size()

    companion object {
        const val DEFAULT_MAX_BYTES: Int = 8 * 1024 * 1024
    }
}

internal object CatalogBitmapUtils {

    /**
     * Decodes a WebP/JPEG stream strictly in RAM, scales to [maxDim] if needed, packs RGB bytes,
     * and immediately recycles temporary [Bitmap] allocations in `finally`.
     */
    fun decodeStreamToRgb(
        stream: InputStream,
        maxDim: Int = 512
    ): DecodedRgbImage {
        val decoded = BitmapFactory.decodeStream(stream)
            ?: throw IOException("Failed to decode reference image stream")
        var working: Bitmap = decoded
        try {
            val maxSide = max(decoded.width, decoded.height)
            if (maxSide > maxDim && maxSide > 0) {
                val scale = maxDim.toFloat() / maxSide.toFloat()
                val tw = max(1, (decoded.width * scale).roundToInt())
                val th = max(1, (decoded.height * scale).roundToInt())
                working = Bitmap.createScaledBitmap(decoded, tw, th, true)
            }
            val safeArgb = if (working.config == Bitmap.Config.ARGB_8888) {
                working
            } else {
                working.copy(Bitmap.Config.ARGB_8888, false)
            }
            try {
                val w = safeArgb.width
                val h = safeArgb.height
                val argb = IntArray(w * h)
                safeArgb.getPixels(argb, 0, w, 0, 0, w, h)
                val rgb = ByteArray(w * h * 3)
                var dst = 0
                for (px in argb) {
                    rgb[dst++] = ((px ushr 16) and 0xFF).toByte()
                    rgb[dst++] = ((px ushr 8) and 0xFF).toByte()
                    rgb[dst++] = (px and 0xFF).toByte()
                }
                return DecodedRgbImage(pixels = rgb, width = w, height = h, wasReducedForMemory = working !== decoded)
            } finally {
                if (safeArgb !== working && !safeArgb.isRecycled) {
                    safeArgb.recycle()
                }
            }
        } finally {
            if (working !== decoded && !working.isRecycled) {
                working.recycle()
            }
            if (!decoded.isRecycled) {
                decoded.recycle()
            }
        }
    }
}
