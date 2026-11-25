package com.stealzalut.engine

import com.stealzalut.engine.kotlin.KotlinImageEngine
import com.stealzalut.engine.model.EngineConfig
import com.stealzalut.engine.model.EngineType
import com.stealzalut.engine.raw.RawDecoder
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.nio.file.Path

class KotlinImageEngineTest {

    @Test
    fun `engine metadata and identity LUT bridge invariants`() = runBlocking {
        val engine = KotlinImageEngine(EngineConfig(type = EngineType.KOTLIN, bandHeight = 64))
        assertEquals("KotlinEngine", engine.name)
        assertEquals(EngineType.KOTLIN, engine.config.type)

        val size = 17
        val lut = engine.lut.generateIdentityGrid(size)
        assertEquals(size * size * size * 3, lut.size)
        assertEquals(0.0f, lut[0], 1e-6f)
        assertEquals(1.0f, lut[lut.size - 1], 1e-6f)

        val width = 16
        val height = 16
        val input = ByteArray(width * height * 3) { ((it * 7) % 256).toByte() }
        val output = ByteArray(input.size)
        engine.lut.applyLutTrilinear(input, width, height, lut, size, output)
        assertArrayEquals(input, output, "Identity LUT must be lossless on 8-bit RGB")

        val cubeText = engine.lut.exportCube(lut, size, "UnitTestLUT")
        assertTrue(cubeText.contains("TITLE \"UnitTestLUT\""))
        assertTrue(cubeText.contains("LUT_3D_SIZE $size"))
    }

    @Test
    fun `zone bridge extracts palette and matches zones deterministically`() = runBlocking {
        val engine = KotlinImageEngine()
        val width = 32
        val height = 32
        val img = ByteArray(width * height * 3)
        for (y in 0 until height) {
            for (x in 0 until width) {
                val idx = (y * width + x) * 3
                if (x < width / 2) {
                    img[idx] = 220.toByte()
                    img[idx + 1] = 40.toByte()
                    img[idx + 2] = 40.toByte()
                } else {
                    img[idx] = 40.toByte()
                    img[idx + 1] = 80.toByte()
                    img[idx + 2] = 220.toByte()
                }
            }
        }

        val palette = engine.zone.analyzeZones(img, width, height, zoneCount = 4)
        assertTrue(palette.zones.isNotEmpty(), "Zones palette should not be empty")
        val matching = engine.zone.matchZones(palette, palette)
        assertEquals(palette.zones.size, matching.size, "Self-matching must map every source zone")
    }

    @Test
    fun `raw decoder extension detection and error handling`(@TempDir tempDir: Path) {
        assertTrue(RawDecoder.isRawOrDngFile("photo.dng"))
        assertTrue(RawDecoder.isRawOrDngFile("IMG_001.DNG"))
        assertTrue(RawDecoder.isRawOrDngFile("/storage/emulated/0/DCIM/shot.arw"))
        assertTrue(RawDecoder.isRawOrDngFile("sample.CR2"))
        assertFalse(RawDecoder.isRawOrDngFile("photo.jpg"))
        assertFalse(RawDecoder.isRawOrDngFile("photo.png"))
        assertFalse(RawDecoder.isRawOrDngFile(""))
        assertFalse(RawDecoder.isRawOrDngFile(null))

        val missing = tempDir.resolve("missing.dng").toFile()
        assertThrows(IllegalArgumentException::class.java) {
            RawDecoder.decodeDngImage(missing)
        }

        val corrupt = tempDir.resolve("corrupt.dng").toFile().apply {
            writeBytes(byteArrayOf(0x00, 0x01, 0x02, 0x03, 0x04, 0x05))
        }
        assertThrows(IllegalArgumentException::class.java) {
            RawDecoder.decodeDngImage(corrupt)
        }
    }

    @Test
    fun `export bridge writes valid cube file`(@TempDir tempDir: Path) = runBlocking {
        val engine = KotlinImageEngine()
        val outCube = File(tempDir.toFile(), "exported.cube")
        val result = engine.export.exportCube(
            sourcePath = "unused_src",
            referencePath = "unused_ref",
            outputPath = outCube.absolutePath,
            lutSize = 17,
            preserveLuminance = 0.0f
        )
        assertTrue(result.success)
        assertTrue(outCube.exists() && outCube.length() > 1000L)
        val content = outCube.readText()
        assertTrue(content.contains("LUT_3D_SIZE 17"))
    }
}
