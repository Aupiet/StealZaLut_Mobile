package com.stealzalut.mobile.data.cache

import android.content.ComponentCallbacks2
import android.graphics.Bitmap
import android.util.LruCache
import com.stealzalut.mobile.ui.viewmodel.studio.LodTier
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Immutable cache key identifying a rendered LUT bitmap.
 * Excludes `intensity` because the LUT bitmap is rendered at 1.0f and blended via GPU alpha at 120 FPS.
 */
data class RenderCacheKey(
    val sourceId: String,
    val lutId: String,
    val methodKey: String,
    val lutSize: Int,
    val lodTier: LodTier,
    val lumaQ: Int,
    val skinQ: Int,
    val neutralQ: Int,
    val vividQ: Int,
    val smoothQ: Int,
    val zoneSignature: Int = 0
) {
    companion object {
        fun quantize(value: Float): Int = (value.coerceIn(0f, 1f) * 100f).roundToInt()

        fun computeZoneSignature(
            zoneOverrides: Map<Int, Int>,
            zoneWeights: Map<Int, Float>
        ): Int {
            val activeWeights = zoneWeights.entries
                .mapNotNull { (k, v) ->
                    val q = (v.coerceIn(0f, 1.5f) * 100f).roundToInt()
                    if (q != 100) k to q else null
                }
                .sortedBy { it.first }
            if (zoneOverrides.isEmpty() && activeWeights.isEmpty()) return 0

            var h = 17
            zoneOverrides.entries.sortedBy { it.key }.forEach { (k, v) ->
                h = 31 * h + 1
                h = 31 * h + k
                h = 31 * h + v
            }
            activeWeights.forEach { (k, q) ->
                h = 31 * h + 2
                h = 31 * h + k
                h = 31 * h + q
            }
            return if (h == 0) 1 else h
        }

        fun create(
            sourceId: String,
            lutId: String,
            methodKey: String,
            lutSize: Int,
            lodTier: LodTier,
            preserveLuminance: Float,
            skinProtection: Float,
            neutralLock: Float,
            preserveVivid: Float,
            smoothSigma: Float,
            zoneSignature: Int = 0
        ): RenderCacheKey = RenderCacheKey(
            sourceId = sourceId,
            lutId = lutId,
            methodKey = methodKey,
            lutSize = lutSize,
            lodTier = lodTier,
            lumaQ = quantize(preserveLuminance),
            skinQ = quantize(skinProtection),
            neutralQ = quantize(neutralLock),
            vividQ = quantize(preserveVivid),
            smoothQ = quantize(smoothSigma),
            zoneSignature = zoneSignature
        )
    }
}

/**
 * Abstraction over LRU storage so [RenderBitmapCache] can run both on Android [LruCache]
 * and in pure-JVM JUnit 5 tests without Robolectric.
 */
interface LruCacheBackend<K : Any, V : Any> {
    fun get(key: K): V?
    fun put(key: K, value: V)
    fun size(): Int
    fun maxSize(): Int
    fun trimToSize(maxSize: Int)
    fun evictAll()
}

/**
 * Production Android [LruCache] wrapper.
 * Anti-crash guarantee: NEVER calls `bitmap.recycle()` in `entryRemoved` so active Compose draw frames
 * never crash with `Canvas: trying to use a recycled bitmap`.
 */
internal class AndroidLruCacheBackend<K : Any, V : Any>(
    maxSize: Int,
    private val sizer: (K, V) -> Int
) : LruCacheBackend<K, V> {
    private val delegate = object : LruCache<K, V>(max(1, maxSize)) {
        override fun sizeOf(key: K, value: V): Int = max(1, sizer(key, value))

        override fun entryRemoved(evicted: Boolean, key: K, oldValue: V, newValue: V?) {
            // Intentionally do NOT recycle bitmaps here: Compose may still hold a frame reference;
            // GC collects evicted bitmaps safely once all draw references are released.
        }
    }

    override fun get(key: K): V? = delegate.get(key)
    override fun put(key: K, value: V) {
        delegate.put(key, value)
    }
    override fun size(): Int = delegate.size()
    override fun maxSize(): Int = delegate.maxSize()
    override fun trimToSize(maxSize: Int) {
        delegate.trimToSize(max(0, maxSize))
    }
    override fun evictAll() {
        delegate.evictAll()
    }
}

/**
 * Pure-JVM size-weighted LRU backend used in unit tests and non-Android environments.
 */
internal class JvmLruCacheBackend<K : Any, V : Any>(
    private val capacity: Int,
    private val sizer: (K, V) -> Int
) : LruCacheBackend<K, V> {
    private val map = LinkedHashMap<K, V>(16, 0.75f, true)
    private var currentSize: Int = 0

    @Synchronized
    override fun get(key: K): V? = map[key]

    @Synchronized
    override fun put(key: K, value: V) {
        val addedSize = max(1, sizer(key, value))
        val prev = map.put(key, value)
        if (prev != null) {
            currentSize -= max(1, sizer(key, prev))
        }
        currentSize += addedSize
        trimToSizeLocked(capacity)
    }

    @Synchronized
    override fun size(): Int = currentSize

    @Synchronized
    override fun maxSize(): Int = capacity

    @Synchronized
    override fun trimToSize(maxSize: Int) {
        trimToSizeLocked(max(0, maxSize))
    }

    @Synchronized
    override fun evictAll() {
        map.clear()
        currentSize = 0
    }

    private fun trimToSizeLocked(targetSize: Int) {
        val it = map.entries.iterator()
        while (currentSize > targetSize && it.hasNext()) {
            val eldest = it.next()
            currentSize -= max(1, sizer(eldest.key, eldest.value))
            it.remove()
        }
        if (currentSize < 0) currentSize = 0
    }
}

/**
 * In-memory LRU cache for rendered LOD bitmaps and computed raw 3D LUT grids,
 * wired to [android.app.Application.onTrimMemory] and [android.app.Application.onLowMemory] for OOM safety.
 */
class RenderBitmapCache internal constructor(
    private val bitmapBackend: LruCacheBackend<RenderCacheKey, Bitmap>,
    private val rawLutBackend: LruCacheBackend<String, FloatArray>,
    private val isRecycledCheck: (Bitmap) -> Boolean = { it.isRecycled }
) {
    constructor(
        maxBitmapBudgetKb: Int = computeDefaultBudgetKb(),
        maxRawLutEntries: Int = MAX_RAW_LUT_ENTRIES
    ) : this(
        bitmapBackend = AndroidLruCacheBackend(maxBitmapBudgetKb) { _, bmp ->
            max(1, bmp.allocationByteCount / 1024)
        },
        rawLutBackend = AndroidLruCacheBackend(maxRawLutEntries) { _, _ -> 1 },
        isRecycledCheck = { it.isRecycled }
    )

    fun getBitmap(key: RenderCacheKey): Bitmap? {
        val cached = bitmapBackend.get(key) ?: return null
        if (isRecycledCheck(cached)) return null
        return cached
    }

    fun putBitmap(key: RenderCacheKey, bitmap: Bitmap) {
        if (isRecycledCheck(bitmap)) return
        bitmapBackend.put(key, bitmap)
    }

    fun getRawLut(key: String): FloatArray? = rawLutBackend.get(key)

    fun putRawLut(key: String, lut: FloatArray) {
        rawLutBackend.put(key, lut)
    }

    fun sizeKb(): Int = bitmapBackend.size()

    fun maxSizeKb(): Int = bitmapBackend.maxSize()

    fun usedMb(): Int = ((sizeKb() + 512) / 1024).coerceAtLeast(0)

    fun maxMb(): Int = max(1, maxSizeKb() / 1024)

    fun rawLutCount(): Int = rawLutBackend.size()

    @Suppress("DEPRECATION")
    fun onTrimMemory(level: Int) {
        when {
            level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN -> {
                evictAll()
            }
            level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW -> {
                bitmapBackend.trimToSize(bitmapBackend.maxSize() / 2)
            }
        }
    }

    fun onLowMemory() {
        evictAll()
    }

    fun evictAll() {
        bitmapBackend.evictAll()
        rawLutBackend.evictAll()
    }

    companion object {
        const val MAX_BUDGET_KB = 32 * 1024
        const val MIN_BUDGET_KB = 4 * 1024
        const val MAX_RAW_LUT_ENTRIES = 12

        fun computeDefaultBudgetKb(maxJvmHeapBytes: Long = Runtime.getRuntime().maxMemory()): Int {
            val eighthKb = (maxJvmHeapBytes / 1024L / 8L).toInt()
            return min(eighthKb, MAX_BUDGET_KB).coerceAtLeast(MIN_BUDGET_KB)
        }
    }
}
