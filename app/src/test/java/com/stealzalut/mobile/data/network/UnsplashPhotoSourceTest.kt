package com.stealzalut.mobile.data.network

import android.content.Context
import android.graphics.Bitmap
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class UnsplashPhotoSourceTest {

    private val mockContext: Context = mockk(relaxed = true)

    private fun singlePhotoJson(id: String = "abc123", titleWord: String = "tokyo"): String = """
        {
          "total": 1,
          "results": [
            {
              "id": "$id",
              "alt_description": "$titleWord rain neon street night",
              "color": "#d96b27",
              "urls": {
                "raw": "https://images.unsplash.com/photo-$id?ixid=xyz",
                "small": "https://images.unsplash.com/photo-$id?w=400",
                "thumb": "https://images.unsplash.com/photo-$id?w=200"
              },
              "links": {
                "html": "https://unsplash.com/photos/$id",
                "download_location": "https://api.unsplash.com/photos/$id/download?ixid=xyz"
              },
              "user": {
                "username": "jezael",
                "name": "Jezael Melgoza",
                "links": { "html": "https://unsplash.com/@jezael" }
              }
            }
          ]
        }
    """.trimIndent()

    @Test
    fun `blank access key disables source gracefully`() = runTest {
        val source = UnsplashPhotoSource(
            context = mockContext,
            accessKey = "",
            networkChecker = { true }
        )
        assertFalse(source.isConfigured)
        val result = source.searchPhotos(query = "neon night", color = "orange")
        assertTrue(result.isFailure)
    }

    @Test
    fun `searchPhotos builds compliant URL with orientation, headers, UTM links, and deduplicates download_location`() = runTest {
        var capturedUrl = ""
        var capturedHeaders: Map<String, String> = emptyMap()
        val pingedUrls = mutableListOf<String>()

        val fakeTransport = object : UnsplashHttpTransport {
            override fun getString(url: String, headers: Map<String, String>): String = "{}"

            override fun getResponse(url: String, headers: Map<String, String>): HttpTextResponse {
                if (url.contains("/search/photos")) {
                    capturedUrl = url
                    capturedHeaders = headers
                    return HttpTextResponse(
                        statusCode = 200,
                        body = singlePhotoJson(),
                        headers = mapOf("X-Ratelimit-Remaining" to "46", "X-Ratelimit-Limit" to "50")
                    )
                }
                pingedUrls.add(url)
                return HttpTextResponse(200, """{"url":"https://images.unsplash.com/photo-1"}""")
            }

            override fun decodeBitmapStream(url: String, headers: Map<String, String>): Bitmap? = null
        }

        val source = UnsplashPhotoSource(
            context = mockContext,
            accessKey = "test_client_id",
            transport = fakeTransport,
            networkChecker = { true },
            minNetworkSpacingMs = 0L
        )

        assertTrue(source.isConfigured)
        val result = source.searchPhotos(
            query = "night neon",
            color = "orange",
            orientation = "portrait",
            page = 1,
            perPage = 12
        )
        assertTrue(result.isSuccess)
        assertTrue(capturedUrl.contains("https://api.unsplash.com/search/photos"))
        assertTrue(capturedUrl.contains("color=orange"))
        assertTrue(capturedUrl.contains("orientation=portrait"))
        assertEquals("Client-ID test_client_id", capturedHeaders["Authorization"])
        assertEquals(46, source.quotaStatus().remainingRequests)
        assertEquals(50, source.quotaStatus().requestLimit)
        assertFalse(source.quotaStatus().lastResponseFromCache)

        val photo = result.getOrThrow().first()
        assertEquals("@jezael • Unsplash", photo.attributionLabel)
        assertTrue(photo.photographerAttributionUri.contains("utm_source=stealzalut&utm_medium=referral"))
        assertTrue(source.buildRawExtractionUrl(photo.rawUrl, 512).endsWith("&w=512&fm=jpg&q=85"))

        // Download event deduplication in the same session
        source.triggerDownloadEvent(photo)
        source.triggerDownloadEvent(photo)
        assertEquals(listOf("https://api.unsplash.com/photos/abc123/download?ixid=xyz"), pingedUrls)
    }

    @Test
    fun `search cache returns cached results within 30min TTL and expires after TTL`() = runTest {
        var nowMs = 1_000_000L
        var networkCalls = 0
        val delays = mutableListOf<Long>()

        val fakeTransport = object : UnsplashHttpTransport {
            override fun getString(url: String, headers: Map<String, String>): String = "{}"
            override fun getResponse(url: String, headers: Map<String, String>): HttpTextResponse {
                networkCalls++
                return HttpTextResponse(200, singlePhotoJson(id = "p_$networkCalls"))
            }

            override fun decodeBitmapStream(url: String, headers: Map<String, String>): Bitmap? = null
        }

        val source = UnsplashPhotoSource(
            context = mockContext,
            accessKey = "valid_key",
            transport = fakeTransport,
            networkChecker = { true },
            clock = { nowMs },
            minNetworkSpacingMs = 600L,
            delayFn = { ms -> delays.add(ms) }
        )

        val first = source.searchPhotos("  Night Neon ", "orange", "landscape")
        assertTrue(first.isSuccess)
        assertEquals(1, networkCalls)
        assertFalse(source.quotaStatus().lastResponseFromCache)

        // Advance by 5 min (still within 30 min TTL) -> cache hit, 0 network calls, 0 spacing delay
        nowMs += 5 * 60 * 1000L
        val second = source.searchPhotos("night neon", "orange", "landscape")
        assertTrue(second.isSuccess)
        assertEquals(1, networkCalls)
        assertTrue(source.quotaStatus().lastResponseFromCache)
        assertTrue(delays.isEmpty())

        // Non-cached call right now (5 min elapsed since call #1) -> executes without delay
        val third = source.searchPhotos("forest", "green", null)
        assertTrue(third.isSuccess)
        assertEquals(2, networkCalls)
        assertTrue(delays.isEmpty())

        // Rapid non-cached call only 100ms after call #2 -> enforces 500ms spacing (600 - 100)
        nowMs += 100L
        val rapid = source.searchPhotos("desert", "yellow", null)
        assertTrue(rapid.isSuccess)
        assertEquals(3, networkCalls)
        assertEquals(listOf(500L), delays)

        // Advance past 30 min TTL from call #1 -> misses cache and refetches
        nowMs += UnsplashPhotoSource.SEARCH_CACHE_TTL_MS + 1000L
        val fourth = source.searchPhotos("night neon", "orange", "landscape")
        assertTrue(fourth.isSuccess)
        assertEquals(4, networkCalls)
        assertFalse(source.quotaStatus().lastResponseFromCache)
    }

    @Test
    fun `cache evicts oldest beyond 40 entries and does not cache empty results`() = runTest {
        var networkCalls = 0
        val fakeTransport = object : UnsplashHttpTransport {
            override fun getString(url: String, headers: Map<String, String>): String = "{}"
            override fun getResponse(url: String, headers: Map<String, String>): HttpTextResponse {
                networkCalls++
                val body = if (url.contains("empty")) """{"results":[]}""" else singlePhotoJson("id_$networkCalls")
                return HttpTextResponse(200, body)
            }

            override fun decodeBitmapStream(url: String, headers: Map<String, String>): Bitmap? = null
        }

        val source = UnsplashPhotoSource(
            context = mockContext,
            accessKey = "valid_key",
            transport = fakeTransport,
            networkChecker = { true },
            minNetworkSpacingMs = 0L
        )

        // Empty list should not be cached
        source.searchPhotos("empty", null)
        source.searchPhotos("empty", null)
        assertEquals(2, networkCalls)

        // Insert 41 distinct non-empty entries -> entry #0 gets evicted
        for (i in 0..40) {
            source.searchPhotos("q_$i", null)
        }
        val callsAfter41 = networkCalls
        // q_40 should still hit cache
        source.searchPhotos("q_40", null)
        assertEquals(callsAfter41, networkCalls)
        // q_0 was evicted so it fetches again
        source.searchPhotos("q_0", null)
        assertEquals(callsAfter41 + 1, networkCalls)
    }

    @Test
    fun `circuit breaker trips for 5 minutes on HTTP 429 or remaining less than or equal to 2`() = runTest {
        var nowMs = 5_000_000L
        var networkCalls = 0
        var nextStatus = 429
        var nextRemaining = 2

        val fakeTransport = object : UnsplashHttpTransport {
            override fun getString(url: String, headers: Map<String, String>): String = "{}"
            override fun getResponse(url: String, headers: Map<String, String>): HttpTextResponse {
                networkCalls++
                return HttpTextResponse(
                    statusCode = nextStatus,
                    body = if (nextStatus == 200) singlePhotoJson("ok_$networkCalls") else """{"errors":["Rate Limit Exceeded"]}""",
                    headers = mapOf("X-Ratelimit-Remaining" to nextRemaining.toString())
                )
            }

            override fun decodeBitmapStream(url: String, headers: Map<String, String>): Bitmap? = null
        }

        val source = UnsplashPhotoSource(
            context = mockContext,
            accessKey = "valid_key",
            transport = fakeTransport,
            networkChecker = { true },
            clock = { nowMs },
            minNetworkSpacingMs = 0L
        )

        // First call returns HTTP 429 -> opens circuit breaker
        val r1 = source.searchPhotos("sunset", "orange")
        assertTrue(r1.isFailure)
        assertEquals(1, networkCalls)
        assertTrue(source.quotaStatus().isCircuitBreakerOpen)

        // Immediate retry -> blocked locally without network call
        val r2 = source.searchPhotos("neon", "blue")
        assertTrue(r2.isFailure)
        assertEquals(1, networkCalls)

        // Advance past 5 min cooldown and restore HTTP 200 with remaining=2 (still returns 200, trips breaker for next call)
        nowMs += UnsplashPhotoSource.CIRCUIT_BREAKER_DURATION_MS + 1L
        nextStatus = 200
        nextRemaining = 2
        val r3 = source.searchPhotos("neon", "blue")
        assertTrue(r3.isSuccess)
        assertEquals(2, networkCalls)
        assertTrue(source.quotaStatus().isCircuitBreakerOpen)

        val r4 = source.searchPhotos("forest", "green")
        assertTrue(r4.isFailure)
        assertEquals(2, networkCalls)
    }

    @Test
    fun `offline state fails gracefully without calling network`() = runTest {
        var called = false
        val fakeTransport = object : UnsplashHttpTransport {
            override fun getString(url: String, headers: Map<String, String>): String {
                called = true
                return "{}"
            }

            override fun decodeBitmapStream(url: String, headers: Map<String, String>): Bitmap? = null
        }

        val source = UnsplashPhotoSource(
            context = mockContext,
            accessKey = "valid_key",
            transport = fakeTransport,
            networkChecker = { false }
        )
        val result = source.searchPhotos("sunset", "orange")
        assertTrue(result.isFailure)
        assertFalse(called)
    }
}
