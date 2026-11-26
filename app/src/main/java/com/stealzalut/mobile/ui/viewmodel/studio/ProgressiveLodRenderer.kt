package com.stealzalut.mobile.ui.viewmodel.studio

import com.stealzalut.engine.lut.TrilinearInterpolator
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Progressive Level-of-Detail pyramid levels inspired by real-time game-engine streaming.
 */
enum class LodTier(val maxDimension: Int) {
    LOD_0_FAST(384),
    LOD_1_MEDIUM(1024),
    LOD_2_HD(2048)
}

/**
 * Packed RGB buffer ready for LUT trilinear interpolation at a given [LodTier].
 */
class LodRgbBuffer(
    val tier: LodTier,
    val rgb: ByteArray,
    val width: Int,
    val height: Int
)

/**
 * Emission produced during a progressive LOD pass.
 */
class LodRenderUpdate(
    val tier: LodTier,
    val progress: Float,
    val rgb: ByteArray?,
    val width: Int,
    val height: Int,
    val isTierComplete: Boolean,
    val isFinalHd: Boolean,
    val elapsedMs: Double
)

/**
 * Coordinates 3-tier progressive rendering (`384px -> 1024px -> 2048px HD`) with chunked
 * horizontal bands on `LOD_2_HD` and instant cooperative cancellation whenever sliders or
 * presets change mid-refinement.
 */
class ProgressiveLodRenderer(
    private val mediumDelayMs: Long = 100L,
    private val hdDelayMs: Long = 300L,
    private val hdChunkCount: Int = 6,
    private val computeDispatcher: CoroutineDispatcher = Dispatchers.Default,
    private val delayFn: suspend (Long) -> Unit = { ms -> delay(ms) }
) {
    private val cachedBuffers = ConcurrentHashMap<LodTier, LodRgbBuffer>()

    fun clear() {
        cachedBuffers.clear()
    }

    fun putCachedBuffer(buffer: LodRgbBuffer) {
        cachedBuffers[buffer.tier] = buffer
    }

    fun getCachedBuffer(tier: LodTier): LodRgbBuffer? = cachedBuffers[tier]

    suspend fun renderProgressive(
        isDragging: Boolean,
        immediateMedium: Boolean = false,
        lut: FloatArray?,
        lutSize: Int,
        bufferProvider: suspend (LodTier) -> LodRgbBuffer?,
        onUpdate: (LodRenderUpdate) -> Unit
    ) {
        val ctx = currentCoroutineContext()
        ctx.ensureActive()

        // Tier 0: immediate fast proxy (<= 384px)
        val buf0 = getOrLoadBuffer(LodTier.LOD_0_FAST, bufferProvider) ?: return
        val start0 = System.nanoTime()
        val out0 = applyLutFull(buf0, lut, lutSize)
        val ms0 = (System.nanoTime() - start0) / 1_000_000.0
        ctx.ensureActive()

        onUpdate(
            LodRenderUpdate(
                tier = LodTier.LOD_0_FAST,
                progress = if (isDragging) 0.20f else 0.18f,
                rgb = out0,
                width = buf0.width,
                height = buf0.height,
                isTierComplete = true,
                isFinalHd = false,
                elapsedMs = ms0
            )
        )

        if (isDragging) return

        // Tier 1: medium resolution (<= 1024px)
        if (!immediateMedium && mediumDelayMs > 0L) {
            delayFn(mediumDelayMs)
        }
        ctx.ensureActive()

        val buf1 = getOrLoadBuffer(LodTier.LOD_1_MEDIUM, bufferProvider) ?: return
        val start1 = System.nanoTime()
        val out1 = applyLutFull(buf1, lut, lutSize)
        val ms1 = (System.nanoTime() - start1) / 1_000_000.0
        ctx.ensureActive()

        onUpdate(
            LodRenderUpdate(
                tier = LodTier.LOD_1_MEDIUM,
                progress = 0.38f,
                rgb = out1,
                width = buf1.width,
                height = buf1.height,
                isTierComplete = true,
                isFinalHd = false,
                elapsedMs = ms1
            )
        )

        // Tier 2: HD resolution (<= 2048px) processed in cooperative chunks
        if (hdDelayMs > 0L) {
            delayFn(hdDelayMs)
        }
        ctx.ensureActive()

        val buf2 = getOrLoadBuffer(LodTier.LOD_2_HD, bufferProvider) ?: return
        val w = buf2.width
        val h = buf2.height
        val rowStride = w * 3
        val outHd = ByteArray(buf2.rgb.size)
        val chunks = min(max(1, hdChunkCount), max(1, h))
        val rowsPerChunk = (h + chunks - 1) / chunks
        val startHd = System.nanoTime()

        var yStart = 0
        var chunkIdx = 0
        while (yStart < h) {
            ctx.ensureActive()
            val yEnd = min(h, yStart + rowsPerChunk)
            val chunkH = yEnd - yStart
            val byteOffset = yStart * rowStride
            val byteCount = chunkH * rowStride

            if (lut == null) {
                System.arraycopy(buf2.rgb, byteOffset, outHd, byteOffset, byteCount)
            } else {
                val chunkIn = ByteArray(byteCount)
                val chunkOut = ByteArray(byteCount)
                System.arraycopy(buf2.rgb, byteOffset, chunkIn, 0, byteCount)
                TrilinearInterpolator.applyLutTrilinear(
                    image = chunkIn,
                    width = w,
                    height = chunkH,
                    lut = lut,
                    lutSize = lutSize,
                    output = chunkOut,
                    dispatcher = computeDispatcher,
                    bandHeight = chunkH
                )
                ctx.ensureActive()
                System.arraycopy(chunkOut, 0, outHd, byteOffset, byteCount)
            }

            chunkIdx++
            val isLast = yEnd >= h
            val chunkFraction = chunkIdx.toFloat() / chunks.toFloat()
            val progress = if (isLast) 1.0f else (0.38f + 0.62f * chunkFraction).coerceIn(0.38f, 0.99f)
            val elapsedHd = (System.nanoTime() - startHd) / 1_000_000.0

            onUpdate(
                LodRenderUpdate(
                    tier = LodTier.LOD_2_HD,
                    progress = progress,
                    rgb = if (isLast) outHd else null,
                    width = w,
                    height = h,
                    isTierComplete = isLast,
                    isFinalHd = isLast,
                    elapsedMs = elapsedHd
                )
            )
            yStart = yEnd
        }
    }

    private suspend fun getOrLoadBuffer(
        tier: LodTier,
        provider: suspend (LodTier) -> LodRgbBuffer?
    ): LodRgbBuffer? {
        cachedBuffers[tier]?.let { return it }
        return provider(tier)?.also { loaded ->
            cachedBuffers[tier] = loaded
        }
    }

    private suspend fun applyLutFull(
        buffer: LodRgbBuffer,
        lut: FloatArray?,
        lutSize: Int
    ): ByteArray {
        if (lut == null) return buffer.rgb.copyOf()
        val out = ByteArray(buffer.rgb.size)
        TrilinearInterpolator.applyLutTrilinear(
            image = buffer.rgb,
            width = buffer.width,
            height = buffer.height,
            lut = lut,
            lutSize = lutSize,
            output = out,
            dispatcher = computeDispatcher
        )
        return out
    }

    companion object {
        /**
         * Scales `(srcW, srcH)` down so its longer edge is at most [maxDim], never upscaling beyond source size.
         */
        fun computeCappedDimensions(srcW: Int, srcH: Int, maxDim: Int): Pair<Int, Int> {
            val maxSide = max(srcW, srcH)
            if (maxSide <= 0 || maxSide <= maxDim) return srcW to srcH
            val scale = maxDim.toFloat() / maxSide.toFloat()
            return max(1, (srcW * scale).roundToInt()) to max(1, (srcH * scale).roundToInt())
        }
    }
}
