package com.stealzalut.mobile.ui.components

import com.stealzalut.mobile.ui.viewmodel.studio.ExplorerMoodChip
import com.stealzalut.mobile.ui.viewmodel.studio.ExplorerOrientation
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ColorHarmonySearchBarKeyTest {

    @Test
    fun `combined explorer mood and orientation keys are unique and namespaced`() {
        val moodKeys = ExplorerMoodChip.entries.map(::explorerMoodChipKey)
        val orientationKeys = ExplorerOrientation.entries.map(::explorerOrientationKey)
        val combined = moodKeys + orientationKeys

        assertEquals(
            combined.size,
            combined.toSet().size,
            "LazyRow keys across ExplorerMoodChip and ExplorerOrientation must never collide"
        )
        assertTrue(moodKeys.all { it.startsWith("mood_") })
        assertTrue(orientationKeys.all { it.startsWith("orient_") })

        val portraitMoodKey = explorerMoodChipKey(ExplorerMoodChip.PORTRAIT)
        val portraitOrientationKey = explorerOrientationKey(ExplorerOrientation.PORTRAIT)
        assertEquals("mood_PORTRAIT", portraitMoodKey)
        assertEquals("orient_PORTRAIT", portraitOrientationKey)
        assertNotEquals(portraitMoodKey, portraitOrientationKey)
    }
}
