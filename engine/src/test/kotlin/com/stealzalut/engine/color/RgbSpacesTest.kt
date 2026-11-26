package com.stealzalut.engine.color

import com.stealzalut.engine.lut.LutGenerator
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class RgbSpacesTest {

    @Test
    fun `all cube spaces round-trip neutral gray to Oklab and back`() {
        val gray = floatArrayOf(0.5f, 0.5f, 0.5f)
        for (space in RgbSpaces.CUBE_SPACES) {
            val lab = space.toOklab(gray)
            assertEquals(0f, lab[1], 1e-3f, "${space.key} neutral gray a must stay near 0")
            assertEquals(0f, lab[2], 1e-3f, "${space.key} neutral gray b must stay near 0")
            val roundTrip = space.fromOklab(lab)
            assertEquals(0.5f, roundTrip[0], 1e-3f)
            assertEquals(0.5f, roundTrip[1], 1e-3f)
            assertEquals(0.5f, roundTrip[2], 1e-3f)
        }
    }

    @Test
    fun `spaceByKey resolves known spaces and falls back to sRGB`() {
        assertEquals("display-p3", RgbSpaces.spaceByKey("display-p3").key)
        assertEquals("adobe-rgb", RgbSpaces.spaceByKey("adobe-rgb").key)
        assertEquals("rec709-g24", RgbSpaces.spaceByKey("rec709-g24").key)
        assertEquals("srgb", RgbSpaces.spaceByKey("unknown").key)
    }

    @Test
    fun `identity LUT conversion to Display P3 stays bounded and preserves white and black`() {
        val size = 9
        val identity = LutGenerator.generateIdentityGrid(size)
        val converted = RgbSpaces.DISPLAY_P3.convertSrgbLutToThisSpace(identity, size) { r, g, b ->
            floatArrayOf(r, g, b)
        }
        assertEquals(identity.size, converted.size)
        assertTrue(converted.all { !it.isNaN() && it in 0f..1f })
        // First node (0,0,0) -> (0,0,0)
        assertEquals(0f, converted[0], 1e-3f)
        // Last node (1,1,1) -> (1,1,1)
        assertEquals(1f, converted[converted.size - 1], 1e-3f)
    }
}
