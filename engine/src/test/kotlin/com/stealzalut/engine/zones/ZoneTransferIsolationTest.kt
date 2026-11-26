package com.stealzalut.engine.zones

import com.stealzalut.engine.lut.LutGenerator
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import kotlin.math.abs

class ZoneTransferIsolationTest {

    private fun twoZoneImage(
        w: Int,
        h: Int,
        topRgb: Triple<Int, Int, Int>,
        bottomRgb: Triple<Int, Int, Int>
    ): ByteArray {
        val out = ByteArray(w * h * 3)
        for (y in 0 until h) {
            val (r, g, b) = if (y < h / 2) topRgb else bottomRgb
            for (x in 0 until w) {
                val idx = (y * w + x) * 3
                val jitter = (x + y) % 5 - 2
                out[idx] = (r + jitter).coerceIn(0, 255).toByte()
                out[idx + 1] = (g + jitter).coerceIn(0, 255).toByte()
                out[idx + 2] = (b + jitter).coerceIn(0, 255).toByte()
            }
        }
        return out
    }

    private fun l1Norm(v: FloatArray): Float = abs(v[0]) + abs(v[1]) + abs(v[2])

    private fun l1Diff(a: FloatArray, b: FloatArray): Float =
        abs(a[0] - b[0]) + abs(a[1] - b[1]) + abs(a[2] - b[2])

    @Test
    fun `setting one zone weight to 0 returns that zone toward source without affecting distant zone`() {
        val src = twoZoneImage(24, 24, Triple(25, 60, 150), Triple(40, 200, 90))
        val ref = twoZoneImage(24, 24, Triple(220, 130, 35), Triple(190, 45, 165))

        val modelBase = fitZoneTransfer(
            source = src,
            srcW = 24,
            srcH = 24,
            reference = ref,
            refW = 24,
            refH = 24,
            zoneCount = 2
        )
        val zoneA = modelBase.source.zones[0]
        val zoneB = modelBase.source.zones[1]

        val modelZeroA = modelBase.withZoneWeights(mapOf(zoneA.id to 0f))
        val modelBoostA = modelBase.withZoneWeights(mapOf(zoneA.id to 1.5f))

        val baseDispA = modelBase.displacement(zoneA.mean)
        val zeroDispA = modelZeroA.displacement(zoneA.mean)
        val boostDispA = modelBoostA.displacement(zoneA.mean)

        assertTrue(
            l1Norm(baseDispA) > 0.05f,
            "Baseline displacement on zone A must be non-trivial: ${l1Norm(baseDispA)}"
        )
        assertTrue(
            l1Norm(zeroDispA) < 0.02f,
            "Zero weight on zone A must return zone A toward source: ${l1Norm(zeroDispA)}"
        )
        assertTrue(
            l1Norm(boostDispA) > l1Norm(baseDispA),
            "150% weight must selectively boost zone A displacement"
        )

        val baseDispB = modelBase.displacement(zoneB.mean)
        val zeroDispB = modelZeroA.displacement(zoneB.mean)
        val boostDispB = modelBoostA.displacement(zoneB.mean)
        assertTrue(
            l1Diff(zeroDispB, baseDispB) < 0.01f,
            "Setting zone A to 0% must not alter distant zone B (diff=${l1Diff(zeroDispB, baseDispB)})"
        )
        assertTrue(
            l1Diff(boostDispB, baseDispB) < 0.01f,
            "Boosting zone A to 150% must not alter distant zone B (diff=${l1Diff(boostDispB, baseDispB)})"
        )
    }

    @Test
    fun `bakeIdentityLutFast is non-destructive across 1 to 0 to 1 round-trip and matches apply`() {
        val src = twoZoneImage(20, 20, Triple(30, 75, 145), Triple(60, 190, 95))
        val ref = twoZoneImage(20, 20, Triple(215, 120, 45), Triple(180, 50, 155))

        val model = fitZoneTransfer(src, 20, 20, ref, 20, 20, zoneCount = 2)
        val zoneA = model.source.zones[0]

        val lutFull = model.bakeIdentityLutFast(17, emptyMap())
        val lutZero = model.bakeIdentityLutFast(17, mapOf(zoneA.id to 0f))
        val lutRestored = model.bakeIdentityLutFast(17, mapOf(zoneA.id to 1f))

        assertFalse(lutZero.contentEquals(lutFull), "Modulated 0% LUT must differ from 100% LUT")

        var roundTripMaxDiff = 0f
        for (i in lutFull.indices) {
            roundTripMaxDiff = maxOf(roundTripMaxDiff, abs(lutFull[i] - lutRestored[i]))
        }
        assertTrue(roundTripMaxDiff < 1e-6f, "Round-trip 1 -> 0 -> 1 must be exact, got $roundTripMaxDiff")

        val slowZero = model.withZoneWeights(mapOf(zoneA.id to 0f)).apply(LutGenerator.generateIdentityGrid(17))
        var parityMaxDiff = 0f
        for (i in lutZero.indices) {
            parityMaxDiff = maxOf(parityMaxDiff, abs(lutZero[i] - slowZero[i]))
        }
        assertTrue(parityMaxDiff < 1e-4f, "bakeIdentityLutFast must match apply(), got maxDiff=$parityMaxDiff")
    }
}
