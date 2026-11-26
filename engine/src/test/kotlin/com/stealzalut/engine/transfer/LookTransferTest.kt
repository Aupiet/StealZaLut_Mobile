package com.stealzalut.engine.transfer

import com.stealzalut.engine.lut.LutGenerator
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class LookTransferTest {

    @Test
    fun `fitToneCurve is monotone and bounded in unit interval`() {
        val srcL = FloatArray(1000) { it / 999f }
        val refL = FloatArray(1000) { i ->
            val x = i / 999f
            (x * x * (3f - 2f * x) * 0.85f + 0.05f).coerceIn(0f, 1f)
        }
        val (tx, ty) = LookTransfer.fitToneCurve(srcL, refL)
        assertEquals(LookTransfer.TONE_SAMPLES, tx.size)
        assertEquals(LookTransfer.TONE_SAMPLES, ty.size)
        for (i in 0 until ty.size - 1) {
            assertTrue(ty[i] in 0f..1f)
            assertTrue(ty[i + 1] >= ty[i] - 1e-5f, "Tone curve must be monotone non-decreasing")
        }
    }

    @Test
    fun `slicedTransport matches target distribution mean`() {
        val n = 200
        val src = FloatArray(n * 2) { i -> if (i % 2 == 0) 0.0f else 0.0f }
        val target = FloatArray(n * 2) { i ->
            val v = ((i / 2) / n.toFloat() - 0.5f) * 0.05f
            if (i % 2 == 0) 0.04f + v else -0.03f + v
        }
        val moved = LookTransfer.slicedTransport(src, target, slices = 24)
        var meanA = 0f
        var meanB = 0f
        for (i in 0 until n) {
            meanA += moved[i * 2]
            meanB += moved[i * 2 + 1]
        }
        meanA /= n
        meanB /= n
        assertEquals(0.04f, meanA, 0.01f)
        assertEquals(-0.03f, meanB, 0.01f)
    }

    @Test
    fun `fitLook produces valid LUT colors with zero NaNs and respects locality`() {
        val w = 32
        val h = 32
        val src = ByteArray(w * h * 3)
        val ref = ByteArray(w * h * 3)
        for (y in 0 until h) {
            for (x in 0 until w) {
                val idx = (y * w + x) * 3
                val t = (x + y).toFloat() / (w + h)
                src[idx] = (40 + t * 180).toInt().toByte()
                src[idx + 1] = (60 + t * 160).toInt().toByte()
                src[idx + 2] = (120 + t * 110).toInt().toByte()

                ref[idx] = (80 + t * 165).toInt().toByte()
                ref[idx + 1] = (50 + t * 140).toInt().toByte()
                ref[idx + 2] = (30 + t * 90).toInt().toByte()
            }
        }
        val model = LookTransfer.fitLook(src, w, h, ref, w, h)
        val grid = LutGenerator.generateIdentityGrid(17)
        val out = model.apply(grid)
        assertEquals(grid.size, out.size)
        assertTrue(out.all { !it.isNaN() && it in 0f..1f })

        val local = model.withLocality(1.0f).apply(grid)
        assertTrue(local.all { !it.isNaN() && it in 0f..1f })
    }
}
