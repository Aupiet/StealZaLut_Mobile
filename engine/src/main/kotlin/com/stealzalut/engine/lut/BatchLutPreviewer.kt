package com.stealzalut.engine.lut

import com.stealzalut.engine.zones.KMeans
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Input item describing a 3D LUT to render onto the shared 256px proxy.
 */
data class LutPreviewItem(
    val id: String,
    val lut: FloatArray,
    val lutSize: Int = 33
)

/**
 * Rendered 256px RGB preview output for filmstrips and 2x2 comparison grids.
 */
data class RenderedPreview(
    val id: String,
    val rgb: ByteArray,
    val width: Int,
    val height: Int,
    val renderTimeMs: Long
)

/**
 * Pure-JVM parallel 256px LUT preview renderer executing on [Dispatchers.Default].
 */
object BatchLutPreviewer {

    const val DEFAULT_PREVIEW_MAX_DIM = 256

    suspend fun renderBatch(
        sourceRgb: ByteArray,
        width: Int,
        height: Int,
        items: List<LutPreviewItem>,
        maxDim: Int = DEFAULT_PREVIEW_MAX_DIM,
        dispatcher: CoroutineDispatcher = Dispatchers.Default
    ): List<RenderedPreview> = coroutineScope {
        require(width > 0 && height > 0) { "Source dimensions must be positive" }
        require(sourceRgb.size >= width * height * 3) { "Source buffer smaller than width * height * 3" }
        if (items.isEmpty()) return@coroutineScope emptyList()

        val maxSide = max(width, height)
        val (proxyRgb, proxyW, proxyH) = if (maxSide > maxDim) {
            val scale = maxDim.toFloat() / maxSide.toFloat()
            val targetW = max(1, (width * scale).roundToInt())
            val targetH = max(1, (height * scale).roundToInt())
            Triple(KMeans.resizeBilinear(sourceRgb, width, height, targetW, targetH), targetW, targetH)
        } else {
            Triple(sourceRgb, width, height)
        }

        items.map { item ->
            async(dispatcher) {
                ensureActive()
                val startNs = System.nanoTime()
                val out = ByteArray(proxyW * proxyH * 3)
                TrilinearInterpolator.applyLutTrilinear(
                    image = proxyRgb,
                    width = proxyW,
                    height = proxyH,
                    lut = item.lut,
                    lutSize = item.lutSize,
                    output = out,
                    dispatcher = dispatcher,
                    bandHeight = proxyH
                )
                val elapsedMs = max(1L, (System.nanoTime() - startNs) / 1_000_000L)
                RenderedPreview(
                    id = item.id,
                    rgb = out,
                    width = proxyW,
                    height = proxyH,
                    renderTimeMs = elapsedMs
                )
            }
        }.awaitAll()
    }
}
