package com.stealzalut.mobile.data.cache

import android.content.ComponentCallbacks2
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import android.util.LruCache
import androidx.compose.runtime.Immutable
import com.stealzalut.mobile.core.image.SampledBitmapLoader
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import kotlin.math.max
import kotlin.math.roundToInt

@Immutable
data class RecentSourcePhoto(
    val id: String,
    val displayName: String,
    val sourceUriString: String,
    val cachedSourcePath: String?,
    val thumbnailPath: String?,
    val addedAtMs: Long
)

/**
 * Bounded LRU store (max [maxItems] = 10 entries, TTL = 7 days, disk cap = 25 MB,
 * RAM thumbnail cache = 2 MB <= 200 px) of recently opened Source ("Photo A") images
 * under `filesDir/recent_sources/`.
 */
class RecentSourcePhotosStore internal constructor(
    private val storeDir: File,
    private val maxItems: Int = DEFAULT_MAX_ITEMS,
    private val maxAgeMs: Long = DEFAULT_MAX_AGE_MS,
    private val maxDiskBytes: Long = DEFAULT_MAX_DISK_BYTES,
    private val ramCacheMaxBytes: Int = DEFAULT_RAM_CACHE_MAX_BYTES,
    private val clock: () -> Long = { System.currentTimeMillis() }
) {
    constructor(context: Context) : this(
        storeDir = File(context.applicationContext.filesDir, STORE_DIR_NAME),
        maxItems = DEFAULT_MAX_ITEMS
    )

    private val lock = Any()
    private val manifestFile: File get() = File(storeDir, MANIFEST_NAME)
    private val tempManifestFile: File get() = File(storeDir, "$MANIFEST_NAME.tmp")

    private val thumbnailRamCache = object : LruCache<String, Bitmap>(ramCacheMaxBytes.coerceAtLeast(1)) {
        override fun sizeOf(key: String, value: Bitmap): Int =
            runCatching { value.allocationByteCount.coerceAtLeast(1) }.getOrDefault(1)

        override fun entryRemoved(evicted: Boolean, key: String, oldValue: Bitmap, newValue: Bitmap?) {
            // Never call oldValue.recycle(): Compose UI may still hold a frame reference.
        }
    }

    fun listRecent(): List<RecentSourcePhoto> = synchronized(lock) {
        val raw = readManifestLocked()
        val (valid, pruned) = pruneExpiredLocked(raw)
        if (pruned) {
            writeManifestAtomicLocked(valid)
        }
        valid
    }

    fun totalSizeBytes(): Long = synchronized(lock) {
        val raw = readManifestLocked()
        val (valid, pruned) = pruneExpiredLocked(raw)
        if (pruned) {
            writeManifestAtomicLocked(valid)
        }
        var total = 0L
        val countedPaths = HashSet<String>()
        if (storeDir.isDirectory) {
            storeDir.listFiles()?.forEach { file ->
                if (file.isFile && file.name != "$MANIFEST_NAME.tmp") {
                    total += file.length()
                    countedPaths.add(file.absolutePath)
                }
            }
        }
        valid.forEach { entry ->
            listOfNotNull(entry.thumbnailPath, entry.cachedSourcePath).forEach { path ->
                val f = File(path)
                if (f.isFile && countedPaths.add(f.absolutePath)) {
                    total += f.length()
                }
            }
        }
        total
    }

    fun recordMetadataOnly(
        id: String,
        displayName: String,
        sourceUriString: String,
        cachedSourcePath: String?,
        thumbnailPath: String? = null
    ): List<RecentSourcePhoto> = synchronized(lock) {
        storeDir.mkdirs()
        val entry = RecentSourcePhoto(
            id = id,
            displayName = displayName.ifBlank { DEFAULT_PHOTO_NAME }.take(18),
            sourceUriString = sourceUriString,
            cachedSourcePath = cachedSourcePath,
            thumbnailPath = thumbnailPath,
            addedAtMs = clock()
        )
        upsertLocked(entry)
    }

    fun recordBitmap(
        id: String,
        displayName: String,
        sourceUriString: String,
        cachedSourcePath: String?,
        bitmap: Bitmap
    ): List<RecentSourcePhoto> = synchronized(lock) {
        if (bitmap.isRecycled) return@synchronized listRecentLocked()
        storeDir.mkdirs()
        val safeId = sanitizeId(id)
        val thumbFile = File(storeDir, "thumb_$safeId.webp")
        val srcFile = File(storeDir, "src_$safeId.jpg")
        var ramThumbCandidate: Bitmap? = null
        val wroteThumb = runCatching {
            val maxSide = max(bitmap.width, bitmap.height)
            val scaled = if (maxSide > THUMB_MAX_DIM && maxSide > 0) {
                val factor = THUMB_MAX_DIM.toFloat() / maxSide.toFloat()
                Bitmap.createScaledBitmap(
                    bitmap,
                    max(1, (bitmap.width * factor).roundToInt()),
                    max(1, (bitmap.height * factor).roundToInt()),
                    true
                )
            } else {
                bitmap
            }
            var keepScaledInRam = false
            try {
                FileOutputStream(thumbFile).use { out ->
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        scaled.compress(Bitmap.CompressFormat.WEBP_LOSSY, THUMB_QUALITY, out)
                    } else {
                        @Suppress("DEPRECATION")
                        scaled.compress(Bitmap.CompressFormat.WEBP, THUMB_QUALITY, out)
                    }
                }
                if (scaled !== bitmap && !scaled.isRecycled) {
                    ramThumbCandidate = scaled
                    keepScaledInRam = true
                }
            } finally {
                if (!keepScaledInRam && scaled !== bitmap && !scaled.isRecycled) {
                    scaled.recycle()
                }
            }
            true
        }.getOrDefault(false)

        ramThumbCandidate?.let { bmp ->
            putThumbnailInRamCache(id, bmp)
        }

        val persistedSourcePath = runCatching {
            val maxSide = max(bitmap.width, bitmap.height)
            val scaledSrc = if (maxSide > SOURCE_CACHE_MAX_DIM && maxSide > 0) {
                val factor = SOURCE_CACHE_MAX_DIM.toFloat() / maxSide.toFloat()
                Bitmap.createScaledBitmap(
                    bitmap,
                    max(1, (bitmap.width * factor).roundToInt()),
                    max(1, (bitmap.height * factor).roundToInt()),
                    true
                )
            } else {
                bitmap
            }
            try {
                FileOutputStream(srcFile).use { out ->
                    scaledSrc.compress(Bitmap.CompressFormat.JPEG, SOURCE_CACHE_QUALITY, out)
                }
            } finally {
                if (scaledSrc !== bitmap && !scaledSrc.isRecycled) {
                    scaledSrc.recycle()
                }
            }
            srcFile.absolutePath
        }.getOrNull() ?: cachedSourcePath

        val entry = RecentSourcePhoto(
            id = id,
            displayName = displayName.ifBlank { DEFAULT_PHOTO_NAME }.take(18),
            sourceUriString = sourceUriString,
            cachedSourcePath = persistedSourcePath,
            thumbnailPath = if (wroteThumb) thumbFile.absolutePath else null,
            addedAtMs = clock()
        )
        upsertLocked(entry)
    }

    /**
     * Promotes an existing recent entry to position 0 and refreshes its [addedAtMs] timestamp
     * WITHOUT rewriting or duplicating image files on disk. Returns null if the entry does not
     * exist, expired, or its underlying files are missing.
     */
    fun touchExisting(id: String): List<RecentSourcePhoto>? = synchronized(lock) {
        val raw = readManifestLocked()
        val (valid, pruned) = pruneExpiredLocked(raw)
        val existing = valid.firstOrNull { it.id == id }
        if (existing == null) {
            if (pruned) writeManifestAtomicLocked(valid)
            return@synchronized null
        }

        val hasValidSource = (!existing.cachedSourcePath.isNullOrBlank() && File(existing.cachedSourcePath).isFile) ||
            existing.sourceUriString.isNotBlank()
        val thumbValid = existing.thumbnailPath.isNullOrBlank() || File(existing.thumbnailPath).isFile
        if (!hasValidSource || !thumbValid) {
            if (pruned) writeManifestAtomicLocked(valid)
            return@synchronized null
        }

        val refreshed = existing.copy(addedAtMs = clock())
        val updated = listOf(refreshed) + valid.filterNot { it.id == id }
        writeManifestAtomicLocked(updated)
        updated
    }

    /**
     * Deletes a single recent entry from manifest, disk, and RAM cache.
     */
    fun removeById(id: String): List<RecentSourcePhoto> = synchronized(lock) {
        val raw = readManifestLocked()
        val (valid, _) = pruneExpiredLocked(raw)
        val removed = valid.filter { it.id == id }
        val kept = valid.filterNot { it.id == id }
        deleteEntryFilesLocked(removed, kept)
        removeFromRamCache(id)
        writeManifestAtomicLocked(kept)
        kept
    }

    fun loadThumbnail(photo: RecentSourcePhoto): Bitmap? {
        val cached = getThumbnailFromRamCache(photo.id)
        if (cached != null && !cached.isRecycled) {
            return cached
        }
        val path = photo.thumbnailPath ?: return null
        val f = File(path)
        if (!f.isFile) return null
        val decoded = runCatching {
            SampledBitmapLoader.decodeFile(f, maxDimension = THUMB_MAX_DIM)
                ?: BitmapFactory.decodeFile(f.absolutePath)
        }.getOrNull()
        if (decoded != null && !decoded.isRecycled) {
            putThumbnailInRamCache(photo.id, decoded)
        }
        return decoded
    }

    fun trimMemory(level: Int) {
        if (level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN) {
            clearMemoryCache()
        }
    }

    fun clearMemoryCache() {
        runCatching { thumbnailRamCache.evictAll() }
    }

    fun clearAll() = synchronized(lock) {
        clearMemoryCache()
        readManifestLocked().forEach { entry ->
            entry.thumbnailPath?.let { runCatching { File(it).delete() } }
            deleteManagedFileIfOwned(entry.cachedSourcePath)
        }
        if (storeDir.isDirectory) {
            storeDir.listFiles()?.forEach { f ->
                if (f.isFile && (f.name.startsWith("src_") || f.name.startsWith("thumb_"))) {
                    runCatching { f.delete() }
                }
            }
        }
        runCatching { manifestFile.delete() }
        runCatching { tempManifestFile.delete() }
    }

    private fun listRecentLocked(): List<RecentSourcePhoto> {
        val raw = readManifestLocked()
        val (valid, pruned) = pruneExpiredLocked(raw)
        if (pruned) {
            writeManifestAtomicLocked(valid)
        }
        return valid
    }

    private fun pruneExpiredLocked(entries: List<RecentSourcePhoto>): Pair<List<RecentSourcePhoto>, Boolean> {
        if (entries.isEmpty()) return emptyList<RecentSourcePhoto>() to false
        val now = clock()
        val kept = mutableListOf<RecentSourcePhoto>()
        val expired = mutableListOf<RecentSourcePhoto>()
        entries.forEach { entry ->
            val age = now - entry.addedAtMs
            if (entry.addedAtMs > 0L && age > maxAgeMs) {
                expired.add(entry)
            } else {
                kept.add(entry)
            }
        }
        if (expired.isEmpty()) return kept to false
        deleteEntryFilesLocked(expired, kept)
        expired.forEach { removeFromRamCache(it.id) }
        return kept to true
    }

    private fun upsertLocked(entry: RecentSourcePhoto): List<RecentSourcePhoto> {
        val (validCurrent, _) = pruneExpiredLocked(readManifestLocked())
        val combined = listOf(entry) + validCurrent.filterNot { it.id == entry.id }

        val cap = maxItems.coerceAtLeast(1)
        val kept = combined.take(cap).toMutableList()
        val evicted = combined.drop(cap).toMutableList()

        while (kept.size > 1 && computeEntriesDiskBytesLocked(kept) > maxDiskBytes) {
            evicted.add(kept.removeAt(kept.lastIndex))
        }

        deleteEntryFilesLocked(evicted, kept)
        evicted.forEach { removeFromRamCache(it.id) }

        writeManifestAtomicLocked(kept)
        return kept
    }

    private fun computeEntriesDiskBytesLocked(entries: List<RecentSourcePhoto>): Long {
        val seen = HashSet<String>()
        var bytes = 0L
        entries.forEach { entry ->
            listOfNotNull(entry.thumbnailPath, entry.cachedSourcePath).forEach { path ->
                val f = File(path)
                if (f.isFile && seen.add(f.absolutePath)) {
                    bytes += f.length()
                }
            }
        }
        return bytes
    }

    private fun deleteEntryFilesLocked(
        toDelete: List<RecentSourcePhoto>,
        stillKept: List<RecentSourcePhoto>
    ) {
        if (toDelete.isEmpty()) return
        val keptThumbs = stillKept.mapNotNullTo(HashSet()) { it.thumbnailPath }
        val keptSources = stillKept.mapNotNullTo(HashSet()) { it.cachedSourcePath }
        toDelete.forEach { old ->
            val oldThumb = old.thumbnailPath
            if (!oldThumb.isNullOrBlank() && !keptThumbs.contains(oldThumb)) {
                runCatching { File(oldThumb).delete() }
            }
            val oldSrc = old.cachedSourcePath
            if (!oldSrc.isNullOrBlank() && !keptSources.contains(oldSrc)) {
                deleteManagedFileIfOwned(oldSrc)
            }
        }
    }

    private fun deleteManagedFileIfOwned(path: String?) {
        if (path.isNullOrBlank()) return
        val f = File(path)
        if (f.parentFile?.absolutePath == storeDir.absolutePath && f.isFile) {
            runCatching { f.delete() }
        }
    }

    private fun getThumbnailFromRamCache(id: String): Bitmap? =
        runCatching { thumbnailRamCache.get(id) }.getOrNull()

    private fun putThumbnailInRamCache(id: String, bitmap: Bitmap) {
        if (!bitmap.isRecycled) {
            runCatching { thumbnailRamCache.put(id, bitmap) }
        }
    }

    private fun removeFromRamCache(id: String) {
        runCatching { thumbnailRamCache.remove(id) }
    }

    private fun readManifestLocked(): List<RecentSourcePhoto> {
        if (!manifestFile.isFile) return emptyList()
        return runCatching {
            val arr = JSONArray(manifestFile.readText(Charsets.UTF_8))
            buildList(arr.length()) {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("id", "").trim()
                    if (id.isEmpty()) continue
                    add(
                        RecentSourcePhoto(
                            id = id,
                            displayName = obj.optString("display_name", DEFAULT_PHOTO_NAME),
                            sourceUriString = obj.optString("source_uri", ""),
                            cachedSourcePath = obj.optString("cached_source_path", "").takeIf { it.isNotBlank() },
                            thumbnailPath = obj.optString("thumbnail_path", "").takeIf { it.isNotBlank() },
                            addedAtMs = obj.optLong("added_at_ms", 0L)
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun writeManifestAtomicLocked(items: List<RecentSourcePhoto>) {
        storeDir.mkdirs()
        val arr = JSONArray()
        items.forEach { item ->
            arr.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("display_name", item.displayName)
                    put("source_uri", item.sourceUriString)
                    put("cached_source_path", item.cachedSourcePath ?: "")
                    put("thumbnail_path", item.thumbnailPath ?: "")
                    put("added_at_ms", item.addedAtMs)
                }
            )
        }
        tempManifestFile.writeText(arr.toString(), Charsets.UTF_8)
        if (manifestFile.exists()) {
            manifestFile.delete()
        }
        if (!tempManifestFile.renameTo(manifestFile)) {
            manifestFile.writeText(arr.toString(), Charsets.UTF_8)
            tempManifestFile.delete()
        }
    }

    private fun sanitizeId(raw: String): String =
        raw.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(36).ifBlank { "src" }

    companion object {
        const val STORE_DIR_NAME = "recent_sources"
        const val MANIFEST_NAME = "manifest.json"
        const val DEFAULT_MAX_ITEMS = 10
        const val DEFAULT_MAX_AGE_MS = 7L * 24L * 3600L * 1000L
        const val DEFAULT_MAX_DISK_BYTES = 25L * 1024L * 1024L
        const val DEFAULT_MAX_DISK_MB = 25
        const val DEFAULT_RAM_CACHE_MAX_BYTES = 2 * 1024 * 1024
        const val THUMB_MAX_DIM = 200
        const val THUMB_QUALITY = 82
        const val SOURCE_CACHE_MAX_DIM = 2048
        const val SOURCE_CACHE_QUALITY = 92
        private const val DEFAULT_PHOTO_NAME = "Photo"

        /**
         * Produces a stable, collision-free 16-char content ID from URI + image dimensions + 64 sampled pixels.
         */
        fun computeStablePhotoId(
            sourceUriString: String,
            width: Int,
            height: Int,
            samplePixels: IntArray
        ): String {
            val digest = MessageDigest.getInstance("SHA-256")
            digest.update(sourceUriString.toByteArray(Charsets.UTF_8))
            digest.update("|${width}x${height}|".toByteArray(Charsets.UTF_8))
            samplePixels.forEach { px ->
                digest.update(((px ushr 24) and 0xFF).toByte())
                digest.update(((px ushr 16) and 0xFF).toByte())
                digest.update(((px ushr 8) and 0xFF).toByte())
                digest.update((px and 0xFF).toByte())
            }
            return digest.digest().take(8).joinToString("") { "%02x".format(it) }
        }

        fun computeStablePhotoId(sourceUriString: String, bitmap: Bitmap): String {
            val w = bitmap.width.coerceAtLeast(1)
            val h = bitmap.height.coerceAtLeast(1)
            val samples = IntArray(64)
            var idx = 0
            for (gy in 0 until 8) {
                val py = ((gy + 0.5f) / 8f * (h - 1)).toInt().coerceIn(0, h - 1)
                for (gx in 0 until 8) {
                    val px = ((gx + 0.5f) / 8f * (w - 1)).toInt().coerceIn(0, w - 1)
                    samples[idx++] = bitmap.getPixel(px, py)
                }
            }
            return computeStablePhotoId(sourceUriString, w, h, samples)
        }
    }
}
