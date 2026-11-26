package com.stealzalut.mobile.core

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt

/**
 * Monotone Cubic Hermite Spline Interpolator (Fritsch-Carlson 1980).
 * Pure Kotlin Fritsch-Carlson spline matching the GPU 1D LUT and desktop engine curve math.
 * Prevents non-monotonic overshoot, ringing, and color inversions.
 */
object MonotoneCubicSpline {

    private const val EPSILON = 1e-6f

    private class PreparedSpline(
        val xNodes: FloatArray,
        val yNodes: FloatArray,
        val tangents: FloatArray
    ) {
        val n: Int get() = xNodes.size

        fun eval(xEval: Float): Float {
            if (xEval.isNaN()) return 0f
            if (n == 0) return xEval.coerceIn(0f, 1f)
            if (n == 1) return yNodes[0].coerceIn(0f, 1f)

            val x = xEval.coerceIn(xNodes[0], xNodes[n - 1])
            var lo = 0
            var hi = n - 2
            while (lo < hi) {
                val mid = (lo + hi + 1) ushr 1
                if (xNodes[mid] <= x) lo = mid else hi = mid - 1
            }

            val x0 = xNodes[lo]
            val x1 = xNodes[lo + 1]
            val y0 = yNodes[lo]
            val y1 = yNodes[lo + 1]
            val m0 = tangents[lo]
            val m1 = tangents[lo + 1]
            val h = max(x1 - x0, EPSILON)

            val t = ((x - x0) / h).coerceIn(0f, 1f)
            val t2 = t * t
            val t3 = t2 * t

            val h00 = 2f * t3 - 3f * t2 + 1f
            val h10 = t3 - 2f * t2 + t
            val h01 = -2f * t3 + 3f * t2
            val h11 = t3 - t2

            val result = h00 * y0 + h10 * h * m0 + h01 * y1 + h11 * h * m1
            return result.coerceIn(0f, 1f)
        }
    }

    private fun prepare(points: List<Pair<Float, Float>>): PreparedSpline? {
        val valid = points
            .filter { (x, y) -> x.isFinite() && y.isFinite() }
            .sortedBy { it.first }
        if (valid.isEmpty()) return null

        // Deduplicate near-identical X coordinates, keeping the latest point's Y value
        val dedup = ArrayList<Pair<Float, Float>>(valid.size)
        for (pt in valid) {
            if (dedup.isNotEmpty() && abs(pt.first - dedup.last().first) <= EPSILON) {
                dedup[dedup.lastIndex] = pt
            } else {
                dedup.add(pt)
            }
        }

        val n = dedup.size
        val xNodes = FloatArray(n) { dedup[it].first }
        val yNodes = FloatArray(n) { dedup[it].second }
        if (n == 1) return PreparedSpline(xNodes, yNodes, FloatArray(1))

        val dx = FloatArray(n - 1) { max(xNodes[it + 1] - xNodes[it], EPSILON) }
        val dy = FloatArray(n - 1) { yNodes[it + 1] - yNodes[it] }
        val slopes = FloatArray(n - 1) { dy[it] / dx[it] }

        val m = FloatArray(n)
        m[0] = slopes[0]
        m[n - 1] = slopes[n - 2]
        for (i in 1 until n - 1) {
            m[i] = if (slopes[i - 1] * slopes[i] <= 0f) 0f else (slopes[i - 1] + slopes[i]) * 0.5f
        }

        for (i in 0 until n - 1) {
            if (abs(slopes[i]) < EPSILON) {
                m[i] = 0f
                m[i + 1] = 0f
            } else {
                val alpha = m[i] / slopes[i]
                val beta = m[i + 1] / slopes[i]
                val dist = alpha * alpha + beta * beta
                if (dist > 9f) {
                    val tau = 3f / sqrt(dist)
                    m[i] = tau * alpha * slopes[i]
                    m[i + 1] = tau * beta * slopes[i]
                }
            }
        }
        return PreparedSpline(xNodes, yNodes, m)
    }

    /**
     * Evaluates control points at [xEval] using Fritsch-Carlson cubic Hermite interpolation.
     */
    fun evaluate(points: List<Pair<Float, Float>>, xEval: Float): Float {
        if (xEval.isNaN()) return 0f
        val prepared = prepare(points) ?: return xEval.coerceIn(0f, 1f)
        return prepared.eval(xEval)
    }

    /**
     * Evaluates the spline across [steps] evenly spaced points from 0f to 1f for rendering.
     */
    fun evaluateCurve(points: List<Pair<Float, Float>>, steps: Int = 100): List<Pair<Float, Float>> {
        if (points.isEmpty() || steps <= 0) return emptyList()
        val prepared = prepare(points) ?: return emptyList()
        if (prepared.n == 2 &&
            prepared.xNodes[0] == 0f && prepared.yNodes[0] == 0f &&
            prepared.xNodes[1] == 1f && prepared.yNodes[1] == 1f
        ) {
            return listOf(0f to 0f, 1f to 1f)
        }

        val result = ArrayList<Pair<Float, Float>>(steps + 1)
        for (i in 0..steps) {
            val x = i.toFloat() / steps.toFloat()
            result.add(x to prepared.eval(x))
        }
        return result
    }
}
