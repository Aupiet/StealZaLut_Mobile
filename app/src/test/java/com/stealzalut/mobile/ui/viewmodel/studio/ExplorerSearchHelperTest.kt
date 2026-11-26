package com.stealzalut.mobile.ui.viewmodel.studio

import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ExplorerSearchHelperTest {

    @Test
    fun `toggleMoodInQuery adds cleanly without duplicating and removes cleanly`() {
        val initial = "urban night"
        assertTrue(isMoodActiveInQuery(initial, ExplorerMoodChip.NIGHT))
        assertFalse(isMoodActiveInQuery(initial, ExplorerMoodChip.CINEMA))

        val added = toggleMoodInQuery(initial, ExplorerMoodChip.CINEMA)
        assertEquals("urban night cinematic", added)

        val removed = toggleMoodInQuery(added, ExplorerMoodChip.NIGHT)
        assertEquals("urban cinematic", removed)

        val emptyAfterRemove = toggleMoodInQuery("Golden Hour", ExplorerMoodChip.GOLDEN_HOUR)
        assertEquals("", emptyAfterRemove)
    }

    @Test
    fun `debouncer coalesces rapid filter taps, allows immediate submit, and skips identical successful queries`() = runTest {
        val executed = mutableListOf<ExplorerSearchKey>()
        val debouncer = ExplorerSearchDebouncer(
            debounceMs = 50L,
            delayFn = { ms -> delay(ms) }
        )

        val key1 = ExplorerSearchKey.of("night", "orange", null)
        val key2 = ExplorerSearchKey.of("night", "teal", "portrait")

        debouncer.schedule(this, key1, immediate = false, hasExistingResults = false) { k ->
            executed.add(k)
            true
        }
        debouncer.schedule(this, key2, immediate = false, hasExistingResults = false) { k ->
            executed.add(k)
            true
        }

        // Wait past debounce window so key2 executes and key1 was cancelled
        delay(80L)
        assertEquals(listOf(key2), executed)

        // Identical key with existing results should be skipped completely
        debouncer.schedule(this, key2, immediate = true, hasExistingResults = true) { k ->
            executed.add(k)
            true
        }
        delay(10L)
        assertEquals(listOf(key2), executed)

        // New key with immediate=true fires right away
        val key3 = ExplorerSearchKey.of("cinematic", null, "landscape")
        debouncer.schedule(this, key3, immediate = true, hasExistingResults = true) { k ->
            executed.add(k)
            true
        }
        delay(10L)
        assertEquals(listOf(key2, key3), executed)
    }
}
