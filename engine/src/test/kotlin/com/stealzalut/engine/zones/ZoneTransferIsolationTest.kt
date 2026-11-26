package com.stealzalut.engine.zones

import com.stealzalut.engine.color.ColorSpace
import com.stealzalut.engine.lut.LutGenerator
import org.junit.jupiter.api.Assertions.assertEquals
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

    private fun syntheticWarmTealLut(lutSize: Int): FloatArray {
        val out = LutGenerator.generateIdentityGrid(lutSize)
        val n = out.size / 3
        for (i in 0 until n) {
            val idx = i * 3
            val r = out[idx]
            val g = out[idx + 1]
            val b = out[idx + 2]
            // Smooth, non-trivial cinematic look independent of KMeans/Sinkhorn
            out[idx] = (r * 0.92f + 0.08f * (1f - b)).coerceIn(0f, 1f)
            out[idx + 1] = (g * 0.95f + 0.03f * r).coerceIn(0f, 1f)
            out[idx + 2] = (b * 0.88f + 0.06f * g).coerceIn(0f, 1f)
        }
        return out
    }

    private fun zoneMeanToRgb(zone: Zone): FloatArray {
        val comp = ColorSpace.gamutCompress(zone.mean.copyOf())
        val rgb = FloatArray(3)
        ColorSpace.oklabToRgb(comp[0].coerceIn(0f, 1f), comp[1], comp[2], rgb, 0)
        return rgb
    }

    private fun maxAbsDiff(a: FloatArray, b: FloatArray): Float {
        var m = 0f
        for (i in a.indices) m = maxOf(m, abs(a[i] - b[i]))
        return m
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

    @Test
    fun `bakeModulatedLutFast returns exact baseLut at 100 percent and 0 override`() {
        val src = twoZoneImage(20, 20, Triple(25, 65, 165), Triple(210, 140, 45))
        val ref = twoZoneImage(20, 20, Triple(220, 110, 50), Triple(40, 185, 195))
        val model = fitZoneTransfer(src, 20, 20, ref, 20, 20, zoneCount = 2)
        val baseLut = syntheticWarmTealLut(17)

        val modulatedDefault = model.bakeModulatedLutFast(baseLut, 17, emptyMap(), emptyMap())
        val explicitOnes = model.source.zones.associate { it.id to 1.0f }
        val modulatedOnes = model.bakeModulatedLutFast(baseLut, 17, explicitOnes, emptyMap())

        val diffDefault = maxAbsDiff(modulatedDefault, baseLut)
        val diffOnes = maxAbsDiff(modulatedOnes, baseLut)
        assertTrue(diffDefault < 1e-4f, "Expected exact L0 at default weights, maxDiff=$diffDefault")
        assertTrue(diffOnes < 1e-4f, "Expected exact L0 at explicit 1.0f weights, maxDiff=$diffOnes")
    }

    @Test
    fun `bakeModulatedLutFast shows smooth continuity from 100 to 101 percent without jumping unrelated zone`() {
        val src = twoZoneImage(20, 20, Triple(25, 65, 165), Triple(210, 140, 45))
        val ref = twoZoneImage(20, 20, Triple(220, 110, 50), Triple(40, 185, 195))
        val model = fitZoneTransfer(src, 20, 20, ref, 20, 20, zoneCount = 2)
        val zoneA = model.source.zones[0]
        val zoneB = model.source.zones[1]
        val baseLut = syntheticWarmTealLut(17)

        val lut101 = model.bakeModulatedLutFast(baseLut, 17, mapOf(zoneA.id to 1.01f), emptyMap())
        val globalDiff101 = maxAbsDiff(lut101, baseLut)
        assertTrue(
            globalDiff101 < 0.02f,
            "100% -> 101% change must be tiny and proportional to 0.01 (no jump), got $globalDiff101"
        )

        val rgbA = zoneMeanToRgb(zoneA)
        val rgbB = zoneMeanToRgb(zoneB)
        val baseB = sampleLutTrilinearRgb(rgbB[0], rgbB[1], rgbB[2], baseLut, 17)
        val mod101B = sampleLutTrilinearRgb(rgbB[0], rgbB[1], rgbB[2], lut101, 17)
        assertTrue(
            l1Diff(baseB, mod101B) < 0.002f,
            "Distant zone B must remain unchanged on 101% tweak in zone A, diff=${l1Diff(baseB, mod101B)}"
        )

        val lutZeroA = model.bakeModulatedLutFast(baseLut, 17, mapOf(zoneA.id to 0.0f), emptyMap())
        val baseA = sampleLutTrilinearRgb(rgbA[0], rgbA[1], rgbA[2], baseLut, 17)
        val zeroA = sampleLutTrilinearRgb(rgbA[0], rgbA[1], rgbA[2], lutZeroA, 17)
        val zeroB = sampleLutTrilinearRgb(rgbB[0], rgbB[1], rgbB[2], lutZeroA, 17)
        assertTrue(
            l1Diff(zeroA, rgbA) < l1Diff(baseA, rgbA),
            "Setting zone A to 0% must move zone A back toward ungraded source"
        )
        assertTrue(
            l1Diff(zeroB, baseB) < 0.01f,
            "Setting zone A to 0% must preserve distant zone B on L0, diff=${l1Diff(zeroB, baseB)}"
        )
    }

    @Test
    fun `bakeModulatedLutFast applies override locally without displacing distant zone`() {
        val src = twoZoneImage(20, 20, Triple(25, 65, 165), Triple(210, 140, 45))
        val ref = twoZoneImage(20, 20, Triple(20, 50, 220), Triple(230, 60, 140))
        val model = fitZoneTransfer(src, 20, 20, ref, 20, 20, zoneCount = 2)
        val zoneA = model.source.zones[0]
        val zoneB = model.source.zones[1]
        val baseLut = syntheticWarmTealLut(17)

        // Pick the reference zone most chroma-distant from zoneA's default correspondence
        val targetRef = model.reference.zones.maxByOrNull { l1Diff(it.mean, zoneA.mean) }!!
        val overridden = model.bakeModulatedLutFast(
            baseLutRgb = baseLut,
            lutSize = 17,
            weights = emptyMap(),
            overrides = mapOf(zoneA.id to targetRef.id)
        )

        val rgbA = zoneMeanToRgb(zoneA)
        val rgbB = zoneMeanToRgb(zoneB)
        val baseA = sampleLutTrilinearRgb(rgbA[0], rgbA[1], rgbA[2], baseLut, 17)
        val ovA = sampleLutTrilinearRgb(rgbA[0], rgbA[1], rgbA[2], overridden, 17)
        val baseB = sampleLutTrilinearRgb(rgbB[0], rgbB[1], rgbB[2], baseLut, 17)
        val ovB = sampleLutTrilinearRgb(rgbB[0], rgbB[1], rgbB[2], overridden, 17)

        assertTrue(
            l1Diff(ovA, baseA) > 0.05f,
            "Overridden zone A must shift strongly toward target, diff=${l1Diff(ovA, baseA)}"
        )
        assertTrue(
            l1Diff(ovB, baseB) < 0.01f,
            "Distant zone B must stay locally unaffected by zone A override, diff=${l1Diff(ovB, baseB)}"
        )
    }

    @Test
    fun `fitZoneTransferFromLut supports cube presets without a reference image`() {
        val src = twoZoneImage(20, 20, Triple(30, 75, 170), Triple(205, 150, 50))
        val cubeLut = syntheticWarmTealLut(17)

        val model = fitZoneTransferFromLut(src, 20, 20, cubeLut, lutSize = 17, zoneCount = 2)
        assertEquals(model.source.zones.size, model.reference.zones.size)

        val z0 = model.source.zones[0]
        val z1 = model.source.zones[1]
        assertFalse(model.reference.zone(z0.id).hex.equals(z0.hex, ignoreCase = true))

        val neutralOut = model.bakeModulatedLutFast(cubeLut, 17, emptyMap(), emptyMap())
        assertTrue(maxAbsDiff(neutralOut, cubeLut) < 1e-4f)

        val zeroZ0 = model.bakeModulatedLutFast(cubeLut, 17, mapOf(z0.id to 0.0f), emptyMap())
        val rgb0 = zoneMeanToRgb(z0)
        val rgb1 = zoneMeanToRgb(z1)
        val graded0 = sampleLutTrilinearRgb(rgb0[0], rgb0[1], rgb0[2], cubeLut, 17)
        val zeroed0 = sampleLutTrilinearRgb(rgb0[0], rgb0[1], rgb0[2], zeroZ0, 17)
        val graded1 = sampleLutTrilinearRgb(rgb1[0], rgb1[1], rgb1[2], cubeLut, 17)
        val zeroed1 = sampleLutTrilinearRgb(rgb1[0], rgb1[1], rgb1[2], zeroZ0, 17)

        assertTrue(l1Diff(zeroed0, rgb0) < l1Diff(graded0, rgb0))
        assertTrue(l1Diff(zeroed1, graded1) < 0.01f)

        val swapped = model.bakeModulatedLutFast(cubeLut, 17, emptyMap(), mapOf(z0.id to z1.id))
        val swapped0 = sampleLutTrilinearRgb(rgb0[0], rgb0[1], rgb0[2], swapped, 17)
        val swapped1 = sampleLutTrilinearRgb(rgb1[0], rgb1[1], rgb1[2], swapped, 17)
        assertTrue(l1Diff(swapped0, graded0) > 0.05f)
        assertTrue(l1Diff(swapped1, graded1) < 0.01f)
    }
}
