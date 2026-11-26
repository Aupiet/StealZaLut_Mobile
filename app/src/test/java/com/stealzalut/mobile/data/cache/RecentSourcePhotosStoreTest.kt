package com.stealzalut.mobile.data.cache

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

class RecentSourcePhotosStoreTest {

    @TempDir
    lateinit var tempDir: File

    @Test
    fun `default cap is 10 and LRU promotes duplicates without growing`() {
        assertEquals(10, RecentSourcePhotosStore.DEFAULT_MAX_ITEMS)
        var now = 1000L
        val store = RecentSourcePhotosStore(
            storeDir = tempDir,
            maxItems = 3,
            clock = {
                now += 100L
                now
            }
        )

        store.recordMetadataOnly("p1", "First", "content://1", "/tmp/1.jpg")
        store.recordMetadataOnly("p2", "Second", "content://2", "/tmp/2.jpg")
        store.recordMetadataOnly("p1", "First Updated", "content://1", "/tmp/1.jpg")

        val list = store.listRecent()
        assertEquals(listOf("p1", "p2"), list.map { it.id })
        assertEquals("First Updated", list.first().displayName)
    }

    @Test
    fun `evicts oldest entries beyond maxItems and cleans up evicted thumbnails`() {
        var now = System.currentTimeMillis() - 10_000L
        val store = RecentSourcePhotosStore(
            storeDir = tempDir,
            maxItems = 2,
            clock = {
                now += 10L
                now
            }
        )
        val thumb1 = File(tempDir, "thumb_old.webp").apply { writeBytes(byteArrayOf(1, 2, 3)) }
        val thumb2 = File(tempDir, "thumb_mid.webp").apply { writeBytes(byteArrayOf(4, 5, 6)) }
        val thumb3 = File(tempDir, "thumb_new.webp").apply { writeBytes(byteArrayOf(7, 8, 9)) }

        store.recordMetadataOnly("old", "Old", "content://old", null, thumb1.absolutePath)
        store.recordMetadataOnly("mid", "Mid", "content://mid", null, thumb2.absolutePath)
        store.recordMetadataOnly("new", "New", "content://new", null, thumb3.absolutePath)

        val persisted = RecentSourcePhotosStore(storeDir = tempDir, maxItems = 2).listRecent()
        assertEquals(listOf("new", "mid"), persisted.map { it.id })
        assertFalse(thumb1.exists(), "Evicted thumbnail file should be deleted")
        assertTrue(thumb2.exists())
        assertTrue(thumb3.exists())

        store.clearAll()
        assertTrue(store.listRecent().isEmpty())
        assertFalse(thumb2.exists())
        assertFalse(thumb3.exists())
    }

    @Test
    fun `computeStablePhotoId differs across pixel content even with identical temp paths`() {
        val tempPath = "/data/user/0/com.stealzalut.mobile/cache/photo_picker.jpg"
        val id1 = RecentSourcePhotosStore.computeStablePhotoId(
            sourceUriString = "file://$tempPath",
            width = 100,
            height = 100,
            samplePixels = intArrayOf(0xFF112233.toInt(), 0xFF445566.toInt())
        )
        val id2 = RecentSourcePhotosStore.computeStablePhotoId(
            sourceUriString = "file://$tempPath",
            width = 100,
            height = 100,
            samplePixels = intArrayOf(0xFFAA2233.toInt(), 0xFFCC5566.toInt())
        )
        val id1Repeat = RecentSourcePhotosStore.computeStablePhotoId(
            sourceUriString = "file://$tempPath",
            width = 100,
            height = 100,
            samplePixels = intArrayOf(0xFF112233.toInt(), 0xFF445566.toInt())
        )

        assertEquals(id1, id1Repeat)
        assertFalse(id1 == id2, "Distinct photos must produce distinct content IDs")

        val store = RecentSourcePhotosStore(storeDir = tempDir, maxItems = 5)
        val thumbA = File(tempDir, "thumb_$id1.webp").apply { writeBytes(byteArrayOf(10, 20)) }
        val thumbB = File(tempDir, "thumb_$id2.webp").apply { writeBytes(byteArrayOf(30, 40)) }
        store.recordMetadataOnly(id1, "Photo A", tempPath, null, thumbA.absolutePath)
        store.recordMetadataOnly(id2, "Photo B", tempPath, null, thumbB.absolutePath)

        val entries = store.listRecent()
        assertEquals(2, entries.size)
        assertTrue(thumbA.exists())
        assertTrue(thumbB.exists())
    }

    @Test
    fun `removeById removes manifest entry and deletes owned thumb and source files`() {
        var now = 10_000L
        val store = RecentSourcePhotosStore(storeDir = tempDir, clock = { now += 100L; now })
        val thumb1 = File(tempDir, "thumb_r1.webp").apply { writeBytes(ByteArray(32)) }
        val src1 = File(tempDir, "src_r1.jpg").apply { writeBytes(ByteArray(128)) }
        val thumb2 = File(tempDir, "thumb_r2.webp").apply { writeBytes(ByteArray(32)) }
        val src2 = File(tempDir, "src_r2.jpg").apply { writeBytes(ByteArray(128)) }

        store.recordMetadataOnly("r1", "Photo 1", "content://r1", src1.absolutePath, thumb1.absolutePath)
        store.recordMetadataOnly("r2", "Photo 2", "content://r2", src2.absolutePath, thumb2.absolutePath)

        val remaining = store.removeById("r1")
        assertEquals(listOf("r2"), remaining.map { it.id })
        assertEquals(listOf("r2"), store.listRecent().map { it.id })
        assertFalse(thumb1.exists())
        assertFalse(src1.exists())
        assertTrue(thumb2.exists())
        assertTrue(src2.exists())
    }

    @Test
    fun `pruneExpiredLocked removes entries older than 7 days and deletes disk files`() {
        val sevenDaysMs = 7L * 24L * 3600L * 1000L
        var now = 1_000_000_000L
        val store = RecentSourcePhotosStore(
            storeDir = tempDir,
            maxAgeMs = sevenDaysMs,
            clock = { now }
        )

        val oldThumb = File(tempDir, "thumb_old.webp").apply { writeBytes(ByteArray(24)) }
        val oldSrc = File(tempDir, "src_old.jpg").apply { writeBytes(ByteArray(96)) }
        store.recordMetadataOnly("old", "Old", "content://old", oldSrc.absolutePath, oldThumb.absolutePath)

        now += sevenDaysMs - 1_000L
        val freshThumb = File(tempDir, "thumb_fresh.webp").apply { writeBytes(ByteArray(24)) }
        val freshSrc = File(tempDir, "src_fresh.jpg").apply { writeBytes(ByteArray(96)) }
        store.recordMetadataOnly("fresh", "Fresh", "content://fresh", freshSrc.absolutePath, freshThumb.absolutePath)

        // Advance clock by 2 seconds: "old" is now 7d + 1s old (> maxAgeMs), "fresh" is 2s old
        now += 2_000L
        val valid = store.listRecent()
        assertEquals(listOf("fresh"), valid.map { it.id })
        assertFalse(oldThumb.exists(), "Expired thumbnail must be removed from disk")
        assertFalse(oldSrc.exists(), "Expired owned source file must be removed from disk")
        assertTrue(freshThumb.exists())
        assertTrue(freshSrc.exists())
    }

    @Test
    fun `touchExisting promotes entry and refreshes timestamp without rewriting files`() {
        var now = 20_000L
        val store = RecentSourcePhotosStore(storeDir = tempDir, clock = { now })
        val thumb1 = File(tempDir, "thumb_t1.webp").apply { writeBytes(byteArrayOf(1, 2, 3, 4)) }
        val src1 = File(tempDir, "src_t1.jpg").apply { writeBytes(byteArrayOf(5, 6, 7, 8)) }
        val thumb2 = File(tempDir, "thumb_t2.webp").apply { writeBytes(byteArrayOf(9, 10)) }
        val src2 = File(tempDir, "src_t2.jpg").apply { writeBytes(byteArrayOf(11, 12)) }

        store.recordMetadataOnly("t1", "One", "content://t1", src1.absolutePath, thumb1.absolutePath)
        now = 30_000L
        store.recordMetadataOnly("t2", "Two", "content://t2", src2.absolutePath, thumb2.absolutePath)

        val sentinelTs = 1_234_567_000L
        src1.setLastModified(sentinelTs)
        thumb1.setLastModified(sentinelTs)

        now = 99_000L
        val touched = store.touchExisting("t1")
        assertEquals(listOf("t1", "t2"), touched?.map { it.id })
        assertEquals(99_000L, touched?.first()?.addedAtMs)
        assertEquals(sentinelTs, src1.lastModified(), "touchExisting must NOT rewrite cached source file")
        assertEquals(sentinelTs, thumb1.lastModified(), "touchExisting must NOT rewrite cached thumb file")
        assertFalse(
            tempDir.listFiles().orEmpty().any { it.name.contains("t1") && it.name != "thumb_t1.webp" && it.name != "src_t1.jpg" },
            "touchExisting must not create duplicate files"
        )
    }

    @Test
    fun `enforces maxDiskBytes cap via LRU eviction and reports accurate totalSizeBytes`() {
        var now = 1_000L
        val store = RecentSourcePhotosStore(
            storeDir = tempDir,
            maxItems = 10,
            maxDiskBytes = 1_000L,
            clock = { now += 100L; now }
        )
        val s1 = File(tempDir, "src_d1.jpg").apply { writeBytes(ByteArray(400)) }
        val s2 = File(tempDir, "src_d2.jpg").apply { writeBytes(ByteArray(400)) }
        val s3 = File(tempDir, "src_d3.jpg").apply { writeBytes(ByteArray(400)) }

        store.recordMetadataOnly("d1", "One", "content://d1", s1.absolutePath)
        store.recordMetadataOnly("d2", "Two", "content://d2", s2.absolutePath)
        val afterThird = store.recordMetadataOnly("d3", "Three", "content://d3", s3.absolutePath)

        // Keeping d3 (400B) + d2 (400B) = 800B <= 1000B, evicts oldest d1 (would make 1200B > 1000B)
        assertEquals(listOf("d3", "d2"), afterThird.map { it.id })
        assertFalse(s1.exists(), "Oldest entry exceeding disk budget should be evicted from disk")
        assertTrue(s2.exists())
        assertTrue(s3.exists())

        val totalBytes = store.totalSizeBytes()
        val manifestBytes = File(tempDir, RecentSourcePhotosStore.MANIFEST_NAME).length()
        assertEquals(800L + manifestBytes, totalBytes)
    }
}
