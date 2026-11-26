package com.stealzalut.mobile.domain

import android.graphics.Bitmap
import com.stealzalut.engine.io.DecodedRgbImage
import java.net.URLEncoder

/**
 * Remote reference photo metadata with Unsplash UTM attribution helpers.
 */
data class RemoteReferencePhoto(
    val id: String,
    val title: String,
    val thumbUrl: String,
    val smallUrl: String,
    val rawUrl: String,
    val downloadLocationUrl: String,
    val photographerName: String,
    val photographerUsername: String,
    val photographerProfileUrl: String,
    val unsplashPageUrl: String,
    val colorHex: String? = null,
    val matchScorePercent: Int = 90
) {
    val attributionLabel: String
        get() = "@$photographerUsername • Unsplash"

    val photographerAttributionUri: String
        get() = appendUtm(photographerProfileUrl.ifBlank { "https://unsplash.com/@${urlEncode(photographerUsername)}" })

    val unsplashReferralUri: String
        get() = appendUtm(unsplashPageUrl.ifBlank { "https://unsplash.com" })

    companion object {
        const val UTM_QUERY = "utm_source=stealzalut&utm_medium=referral"

        fun appendUtm(baseUrl: String): String {
            if (baseUrl.contains("utm_source=")) return baseUrl
            val sep = if (baseUrl.contains("?")) "&" else "?"
            return "$baseUrl$sep$UTM_QUERY"
        }

        private fun urlEncode(value: String): String =
            URLEncoder.encode(value, Charsets.UTF_8.name())
    }
}

/**
 * Snapshot of quota, cache, and circuit-breaker state for remote reference sources.
 */
data class PhotoSourceQuotaStatus(
    val remainingRequests: Int? = null,
    val requestLimit: Int = 50,
    val lastResponseFromCache: Boolean = false,
    val isCircuitBreakerOpen: Boolean = false
)

/**
 * Port for querying remote reference photographs and streaming pixels strictly in RAM.
 */
interface ReferencePhotoSource {
    val isConfigured: Boolean

    fun isNetworkAvailable(): Boolean

    suspend fun searchPhotos(
        query: String,
        color: String?,
        orientation: String? = null,
        page: Int = 1,
        perPage: Int = 20
    ): Result<List<RemoteReferencePhoto>>

    suspend fun streamPhotoForLutExtraction(
        photo: RemoteReferencePhoto,
        maxWidth: Int = 512
    ): Result<DecodedRgbImage>

    suspend fun triggerDownloadEvent(photo: RemoteReferencePhoto)

    suspend fun loadThumbnailBitmap(url: String): Bitmap?

    fun quotaStatus(): PhotoSourceQuotaStatus = PhotoSourceQuotaStatus()
}
