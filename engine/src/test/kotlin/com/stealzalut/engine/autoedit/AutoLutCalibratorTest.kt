package com.stealzalut.engine.autoedit

import com.stealzalut.engine.lut.LutGenerator
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class AutoLutCalibratorTest {

    private fun makeGradientSource(w: Int = 64, h: Int = 64): ByteArray {
        val rgb = ByteArray(w * h * 3)
        var idx = 0
        for (y in 0 until h) {
            for (x in 0 until w) {
                rgb[idx++] = (40 + (x * 160) / w).toByte()
                rgb[idx++] = (50 + (y * 140) / h).toByte()
                rgb[idx++] = (60 + ((x + y) * 80) / (w + h)).toByte()
            }
        }
        return rgb
    }

    @Test
    fun `selectBestMethod prefers smooth well-behaved LUT over clipped or banded LUT`() {
        val src = makeGradientSource()
        val lutSize = 17
        val cleanLut = LutGenerator.generateIdentityGrid(lutSize)

        val clippedLut = cleanLut.copyOf().apply {
            for (i in indices step 3) {
                this[i] = if (this[i] > 0.45f) 1.0f else 0.0f
                this[i + 1] = if (this[i + 1] > 0.45f) 1.0f else 0.0f
                this[i + 2] = if (this[i + 2] > 0.45f) 1.0f else 0.0f
            }
        }

        val bandedLut = cleanLut.copyOf().apply {
            for (i in indices step 3) {
                val q = ((this[i] * 3f).toInt() / 3f).coerceIn(0f, 1f)
                this[i] = q
                this[i + 1] = ((this[i + 1] * 3f).toInt() / 3f).coerceIn(0f, 1f)
                this[i + 2] = ((this[i + 2] * 3f).toInt() / 3f).coerceIn(0f, 1f)
            }
        }

        val candidates = mapOf(
            CandidateTransferMethod.LOOK to cleanLut,
            CandidateTransferMethod.HM_MKL_HM to clippedLut,
            CandidateTransferMethod.OKLAB to bandedLut,
            CandidateTransferMethod.AMBIANCE to clippedLut
        )

        val (best, scores) = AutoLutCalibrator.selectBestMethod(src, 64, 64, candidates, lutSize)
        assertEquals(CandidateTransferMethod.LOOK, best)
        assertEquals(4, scores.size)
        val lookScore = scores.first { it.method == CandidateTransferMethod.LOOK }
        val clipScore = scores.first { it.method == CandidateTransferMethod.HM_MKL_HM }
        assertTrue(lookScore.totalPenalty < clipScore.totalPenalty)
    }

    @Test
    fun `calibrate boosts skin protection when face boxes are provided and orders profiles`() {
        val src = makeGradientSource()
        val lutSize = 17
        val shiftedLut = LutGenerator.generateIdentityGrid(lutSize).apply {
            for (i in indices step 3) {
                this[i] = (this[i] * 0.9f + 0.08f).coerceIn(0f, 1f)
                this[i + 1] = (this[i + 1] * 0.85f).coerceIn(0f, 1f)
                this[i + 2] = (this[i + 2] * 1.1f).coerceIn(0f, 1f)
            }
        }

        val noFace = AutoLutCalibrator.calibrate(
            sourceRgb = src,
            width = 64,
            height = 64,
            rawLut = shiftedLut,
            lutSize = lutSize,
            faceBoxes = emptyList(),
            profile = AutoLutProfile.BALANCED
        )
        assertFalse(noFace.hasFaceDetected)

        val withFaceSubtle = AutoLutCalibrator.calibrate(
            sourceRgb = src,
            width = 64,
            height = 64,
            rawLut = shiftedLut,
            lutSize = lutSize,
            faceBoxes = listOf(NormalizedRect(0.25f, 0.2f, 0.75f, 0.8f)),
            profile = AutoLutProfile.SUBTLE
        )
        val withFaceBalanced = AutoLutCalibrator.calibrate(
            sourceRgb = src,
            width = 64,
            height = 64,
            rawLut = shiftedLut,
            lutSize = lutSize,
            faceBoxes = listOf(NormalizedRect(0.25f, 0.2f, 0.75f, 0.8f)),
            profile = AutoLutProfile.BALANCED
        )
        val withFaceCinema = AutoLutCalibrator.calibrate(
            sourceRgb = src,
            width = 64,
            height = 64,
            rawLut = shiftedLut,
            lutSize = lutSize,
            faceBoxes = listOf(NormalizedRect(0.25f, 0.2f, 0.75f, 0.8f)),
            profile = AutoLutProfile.CINEMA
        )

        assertTrue(withFaceBalanced.hasFaceDetected)
        assertTrue(withFaceBalanced.skinProtection > noFace.skinProtection)
        assertTrue(withFaceSubtle.intensity < withFaceBalanced.intensity)
        assertTrue(withFaceBalanced.intensity < withFaceCinema.intensity)

        listOf(withFaceSubtle, withFaceBalanced, withFaceCinema).forEach { res ->
            assertTrue(res.intensity in 0f..1f)
            assertTrue(res.preserveLuminance in 0f..1f)
            assertTrue(res.skinProtection in 0f..1f)
            assertTrue(res.neutralLock in 0f..1f)
            assertTrue(res.preserveVivid in 0f..1f)
            assertTrue(res.smoothSigma in 0f..1f)
        }
    }
}
