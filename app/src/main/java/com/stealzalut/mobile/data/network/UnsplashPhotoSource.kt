package com.stealzalut.mobile.data.network

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.util.LruCache
import com.stealzalut.engine.analysis.OklchToUnsplashColorMapper
import com.stealzalut.engine.io.DecodedRgbImage
import com.stealzalut.mobile.BuildConfig
import com.stealzalut.mobile.domain.PhotoSourceQuotaStatus
import com.stealzalut.mobile.domain.ReferencePhotoSource
import com.stealzalut.mobile.domain.RemoteReferencePhoto
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * HTTP response wrapper carrying status code, body, and lowercased headers.
 */
data class HttpTextResponse(
    val statusCode: Int,
    val body: String,
    val headers: Map<String, String> = emptyMap()
)

/**
 * Injectable HTTP transport for unit testing without network calls.
 */
interface UnsplashHttpTransport {
    fun getString(url: String, headers: Map<String, String>): String

    fun getResponse(url: String, headers: Map<String, String>): HttpTextResponse =
        HttpTextResponse(200, getString(url, headers))

    fun decodeBitmapStream(url: String, headers: Map<String, String>): Bitmap?
}

private class DefaultUnsplashHttpTransport : UnsplashHttpTransport {
    override fun getString(url: String, headers: Map<String, String>): String {
        val response = getResponse(url, headers)
        if (response.statusCode !in 200..299) {
            throw IOException("HTTP ${response.statusCode} from Unsplash: ${response.body.take(200)}")
        }
        return response.body
    }

    override fun getResponse(url: String, headers: Map<String, String>): HttpTextResponse {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 8000
            readTimeout = 8000
            headers.forEach { (k, v) -> setRequestProperty(k, v) }
        }
        return try {
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            val respHeaders = mutableMapOf<String, String>()
            conn.headerFields.forEach { (k, v) ->
                if (!k.isNullOrBlank() && !v.isNullOrEmpty()) {
                    respHeaders[k.lowercase()] = v.first()
                }
            }
            HttpTextResponse(statusCode = code, body = body, headers = respHeaders)
        } finally {
            conn.disconnect()
        }
    }

    override fun decodeBitmapStream(url: String, headers: Map<String, String>): Bitmap? {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 10000
            readTimeout = 10000
            instanceFollowRedirects = true
            headers.forEach { (k, v) -> setRequestProperty(k, v) }
        }
        return try {
            val code = conn.responseCode
            if (code !in 200..299) return null
            conn.inputStream.use { stream ->
                BitmapFactory.decodeStream(stream)
            }
        } finally {
            conn.disconnect()
        }
    }
}

private data class SearchCacheKey(
    val query: String,
    val color: String,
    val orientation: String,
    val page: Int,
    val perPage: Int
)

private data class SearchCacheEntry(
    val photos: List<RemoteReferencePhoto>,
    val cachedAtMs: Long
)

/**
 * Free, zero-storage Unsplash adapter with strict API quota economy:
 * - In-memory LRU search cache (40 entries, 30 min TTL)
 * - Rate-limit header tracking (`X-Ratelimit-Remaining` / `X-Ratelimit-Limit`)
 * - 5-min circuit breaker on HTTP 403/429 or remaining <= 2
 * - Minimum 600ms spacing between non-cached network search calls
 * - Session-wide deduplication of `download_location` events
 * - Streams `urls.raw + "&w=512&fm=jpg&q=85"` strictly in RAM and recycles the [Bitmap].
 */
class UnsplashPhotoSource(
    private val context: Context,
    private val accessKey: String = BuildConfig.UNSPLASH_ACCESS_KEY,
    private val transport: UnsplashHttpTransport = DefaultUnsplashHttpTransport(),
    private val networkChecker: () -> Boolean = { checkConnectivity(context) },
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val clock: () -> Long = { System.currentTimeMillis() },
    private val minNetworkSpacingMs: Long = DEFAULT_MIN_NETWORK_SPACING_MS,
    private val delayFn: suspend (Long) -> Unit = { ms -> delay(ms) }
) : ReferencePhotoSource {

    override val isConfigured: Boolean
        get() = accessKey.isNotBlank()

    private val thumbCache = object : LruCache<String, Bitmap>(THUMB_CACHE_MAX_BYTES) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
    }

    private val cacheLock = Any()
    private val searchCache = object : LinkedHashMap<SearchCacheKey, SearchCacheEntry>(
        SEARCH_CACHE_MAX_ENTRIES + 1,
        0.75f,
        true
    ) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<SearchCacheKey, SearchCacheEntry>?): Boolean =
            size > SEARCH_CACHE_MAX_ENTRIES
    }

    private val quotaLock = Any()
    private val triggeredDownloadIds = mutableSetOf<String>()

    @Volatile
    private var circuitBreakerUntilMs: Long = 0L

    @Volatile
    private var lastNetworkCallMs: Long = 0L

    @Volatile
    private var lastRemainingQuota: Int? = null

    @Volatile
    private var lastQuotaLimit: Int = DEFAULT_RATE_LIMIT

    @Volatile
    private var lastResponseFromCache: Boolean = false

    override fun isNetworkAvailable(): Boolean = runCatching { networkChecker() }.getOrDefault(false)

    override fun quotaStatus(): PhotoSourceQuotaStatus {
        val now = clock()
        return PhotoSourceQuotaStatus(
            remainingRequests = lastRemainingQuota,
            requestLimit = lastQuotaLimit,
            lastResponseFromCache = lastResponseFromCache,
            isCircuitBreakerOpen = now < circuitBreakerUntilMs
        )
    }

    override suspend fun searchPhotos(
        query: String,
        color: String?,
        orientation: String?,
        page: Int,
        perPage: Int
    ): Result<List<RemoteReferencePhoto>> = withContext(ioDispatcher) {
        val normalizedOrientation = orientation?.trim()?.lowercase()?.takeIf { it in VALID_ORIENTATIONS }
        val normalizedColor = color?.trim()?.lowercase()?.takeIf { it in OklchToUnsplashColorMapper.ALL_UNSPLASH_COLORS }
        val cacheKey = SearchCacheKey(
            query = query.trim().lowercase(),
            color = normalizedColor.orEmpty(),
            orientation = normalizedOrientation.orEmpty(),
            page = page.coerceAtLeast(1),
            perPage = perPage.coerceIn(1, 30)
        )

        val now = clock()
        synchronized(cacheLock) {
            val cached = searchCache[cacheKey]
            if (cached != null) {
                if (now - cached.cachedAtMs < SEARCH_CACHE_TTL_MS) {
                    lastResponseFromCache = true
                    return@withContext Result.success(cached.photos)
                } else {
                    searchCache.remove(cacheKey)
                }
            }
        }

        if (!isConfigured) {
            lastResponseFromCache = false
            return@withContext Result.failure(IllegalStateException("UNSPLASH_ACCESS_KEY is missing"))
        }
        if (!isNetworkAvailable()) {
            lastResponseFromCache = false
            return@withContext Result.failure(IOException("Network unavailable"))
        }
        if (now < circuitBreakerUntilMs) {
            lastResponseFromCache = false
            return@withContext Result.failure(IOException("Unsplash circuit breaker open"))
        }

        val waitMs = synchronized(quotaLock) {
            val currentNow = clock()
            if (lastNetworkCallMs > 0L && minNetworkSpacingMs > 0L) {
                val elapsed = currentNow - lastNetworkCallMs
                (minNetworkSpacingMs - elapsed).coerceAtLeast(0L)
            } else {
                0L
            }
        }
        if (waitMs > 0L) {
            delayFn(waitMs)
        }

        val result = runCatching {
            val callTime = clock()
            synchronized(quotaLock) {
                lastNetworkCallMs = callTime
            }
            val url = buildSearchUrl(
                query = query,
                color = normalizedColor,
                orientation = normalizedOrientation,
                page = page,
                perPage = perPage
            )
            val response = transport.getResponse(url, authHeaders())
            updateRateLimitState(response.statusCode, response.headers, clock())

            if (response.statusCode !in 200..299) {
                throw IOException("HTTP ${response.statusCode} from Unsplash: ${response.body.take(200)}")
            }

            val parsed = parseSearchResponse(response.body)
            lastResponseFromCache = false
            if (parsed.isNotEmpty()) {
                synchronized(cacheLock) {
                    searchCache[cacheKey] = SearchCacheEntry(photos = parsed, cachedAtMs = clock())
                }
            }
            parsed
        }

        if (result.isFailure) {
            lastResponseFromCache = false
        }
        result
    }

    private fun updateRateLimitState(statusCode: Int, headers: Map<String, String>, nowMs: Long) {
        val lowerHeaders = headers.mapKeys { it.key.lowercase() }
        val remaining = lowerHeaders["x-ratelimit-remaining"]?.trim()?.toIntOrNull()
        val limit = lowerHeaders["x-ratelimit-limit"]?.trim()?.toIntOrNull()
        if (limit != null && limit > 0) {
            lastQuotaLimit = limit
        }
        if (remaining != null) {
            lastRemainingQuota = remaining
        }
        if (statusCode == 403 || statusCode == 429 || (remaining != null && remaining <= CIRCUIT_BREAKER_MIN_REMAINING)) {
            circuitBreakerUntilMs = nowMs + CIRCUIT_BREAKER_DURATION_MS
        }
    }

    override suspend fun streamPhotoForLutExtraction(
        photo: RemoteReferencePhoto,
        maxWidth: Int
    ): Result<DecodedRgbImage> = withContext(ioDispatcher) {
        if (!isNetworkAvailable()) {
            return@withContext Result.failure(IOException("Network unavailable"))
        }
        runCatching {
            val streamUrl = buildRawExtractionUrl(photo.rawUrl, maxWidth)
            val decoded = transport.decodeBitmapStream(streamUrl, emptyMap())
                ?: throw IOException("Failed to decode Unsplash stream")
            try {
                val scaled = if (max(decoded.width, decoded.height) > maxWidth) {
                    val scale = maxWidth.toFloat() / max(decoded.width, decoded.height).toFloat()
                    val tw = max(1, (decoded.width * scale).roundToInt())
                    val th = max(1, (decoded.height * scale).roundToInt())
                    Bitmap.createScaledBitmap(decoded, tw, th, true).also {
                        if (it !== decoded) decoded.recycle()
                    }
                } else {
                    decoded
                }
                try {
                    val rgb = extractPackedRgb(scaled)
                    triggerDownloadEvent(photo)
                    DecodedRgbImage(
                        pixels = rgb,
                        width = scaled.width,
                        height = scaled.height,
                        wasReducedForMemory = false
                    )
                } finally {
                    if (!scaled.isRecycled) {
                        scaled.recycle()
                    }
                }
            } finally {
                if (!decoded.isRecycled) {
                    decoded.recycle()
                }
            }
        }
    }

    override suspend fun triggerDownloadEvent(photo: RemoteReferencePhoto) {
        if (!isConfigured || photo.downloadLocationUrl.isBlank() || photo.id.isBlank()) return
        val shouldTrigger = synchronized(quotaLock) {
            triggeredDownloadIds.add(photo.id)
        }
        if (!shouldTrigger) return
        withContext(ioDispatcher) {
            val res = runCatching {
                transport.getResponse(photo.downloadLocationUrl, authHeaders())
            }
            if (res.isFailure || (res.getOrNull()?.statusCode !in 200..299)) {
                // Allow retry later only on transport failure
                synchronized(quotaLock) {
                    if (res.isFailure) {
                        triggeredDownloadIds.remove(photo.id)
                    }
                }
            }
        }
    }

    override suspend fun loadThumbnailBitmap(url: String): Bitmap? {
        if (url.isBlank()) return null
        thumbCache.get(url)?.takeIf { !it.isRecycled }?.let { return it }
        if (!isNetworkAvailable()) return null
        return withContext(ioDispatcher) {
            runCatching {
                transport.decodeBitmapStream(url, emptyMap())?.also { bmp ->
                    thumbCache.put(url, bmp)
                }
            }.getOrNull()
        }
    }

    internal fun buildSearchUrl(
        query: String,
        color: String?,
        orientation: String? = null,
        page: Int = 1,
        perPage: Int = 20
    ): String {
        val safeQuery = URLEncoder.encode(query.ifBlank { "cinematic" }, Charsets.UTF_8.name())
        val safePerPage = perPage.coerceIn(1, 30)
        val safePage = page.coerceAtLeast(1)
        val sb = StringBuilder(BASE_URL)
            .append("/search/photos?query=").append(safeQuery)
            .append("&page=").append(safePage)
            .append("&per_page=").append(safePerPage)
            .append("&content_filter=high")
        if (!color.isNullOrBlank() && color in OklchToUnsplashColorMapper.ALL_UNSPLASH_COLORS) {
            sb.append("&color=").append(URLEncoder.encode(color, Charsets.UTF_8.name()))
        }
        val cleanOrientation = orientation?.trim()?.lowercase()
        if (!cleanOrientation.isNullOrBlank() && cleanOrientation in VALID_ORIENTATIONS) {
            sb.append("&orientation=").append(URLEncoder.encode(cleanOrientation, Charsets.UTF_8.name()))
        }
        return sb.toString()
    }

    internal fun buildRawExtractionUrl(rawUrl: String, maxWidth: Int): String {
        val sep = if (rawUrl.contains("?")) "&" else "?"
        return "${rawUrl}${sep}w=${maxWidth.coerceIn(128, 1024)}&fm=jpg&q=85"
    }

    internal fun authHeaders(): Map<String, String> = mapOf(
        "Authorization" to "Client-ID $accessKey",
        "Accept-Version" to "v1"
    )

    internal fun parseSearchResponse(jsonText: String): List<RemoteReferencePhoto> {
        val root = JSONObject(jsonText)
        val results = root.optJSONArray("results") ?: return emptyList()
        val list = ArrayList<RemoteReferencePhoto>(results.length())
        for (i in 0 until results.length()) {
            val item = results.optJSONObject(i) ?: continue
            val urls = item.optJSONObject("urls") ?: continue
            val links = item.optJSONObject("links")
            val user = item.optJSONObject("user")
            val userLinks = user?.optJSONObject("links")

            val id = item.optString("id")
            if (id.isBlank()) continue
            val rawDescription = item.optString("alt_description")
                .ifBlank { item.optString("description") }
                .ifBlank { "Unsplash Reference" }
                .trim()
            val title = rawDescription
                .split(' ')
                .take(4)
                .joinToString(" ")
                .replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }

            val thumbUrl = urls.optString("thumb")
            val smallUrl = urls.optString("small").ifBlank { thumbUrl }
            val rawUrl = urls.optString("raw").ifBlank { smallUrl }
            val downloadLocation = links?.optString("download_location").orEmpty()
            val htmlPage = links?.optString("html").orEmpty()

            val username = user?.optString("username").orEmpty().ifBlank { "unsplash" }
            val name = user?.optString("name").orEmpty().ifBlank { username }
            val profileUrl = userLinks?.optString("html").orEmpty()
            val colorHex = item.optString("color").takeIf { it.isNotBlank() }

            val matchScore = (97 - i * 2).coerceIn(72, 99)

            list.add(
                RemoteReferencePhoto(
                    id = id,
                    title = title,
                    thumbUrl = thumbUrl,
                    smallUrl = smallUrl,
                    rawUrl = rawUrl,
                    downloadLocationUrl = downloadLocation,
                    photographerName = name,
                    photographerUsername = username,
                    photographerProfileUrl = profileUrl,
                    unsplashPageUrl = htmlPage,
                    colorHex = colorHex,
                    matchScorePercent = matchScore
                )
            )
        }
        return list
    }

    private fun extractPackedRgb(bitmap: Bitmap): ByteArray {
        val safe = if (bitmap.config == Bitmap.Config.ARGB_8888) {
            bitmap
        } else {
            bitmap.copy(Bitmap.Config.ARGB_8888, false)
        }
        try {
            val w = safe.width
            val h = safe.height
            val argb = IntArray(w * h)
            safe.getPixels(argb, 0, w, 0, 0, w, h)
            val rgb = ByteArray(w * h * 3)
            var dst = 0
            for (px in argb) {
                rgb[dst++] = ((px ushr 16) and 0xFF).toByte()
                rgb[dst++] = ((px ushr 8) and 0xFF).toByte()
                rgb[dst++] = (px and 0xFF).toByte()
            }
            return rgb
        } finally {
            if (safe !== bitmap) {
                safe.recycle()
            }
        }
    }

    companion object {
        private const val BASE_URL = "https://api.unsplash.com"
        private const val THUMB_CACHE_MAX_BYTES = 8 * 1024 * 1024
        const val SEARCH_CACHE_MAX_ENTRIES = 40
        const val SEARCH_CACHE_TTL_MS = 30 * 60 * 1000L
        const val CIRCUIT_BREAKER_DURATION_MS = 5 * 60 * 1000L
        const val CIRCUIT_BREAKER_MIN_REMAINING = 2
        const val DEFAULT_MIN_NETWORK_SPACING_MS = 600L
        const val DEFAULT_RATE_LIMIT = 50
        val VALID_ORIENTATIONS = setOf("portrait", "landscape", "squarish")

        private fun checkConnectivity(context: Context): Boolean {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return false
            val network = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(network) ?: return false
            return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        }
    }
}
