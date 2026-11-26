package com.stealzalut.engine.io

/**
 * Packed sRGB uint8 pixel buffer (row-major RGB, size = width * height * 3)
 * with EXIF orientation already applied.
 */
data class DecodedRgbImage(
    val pixels: ByteArray,
    val width: Int,
    val height: Int,
    val wasReducedForMemory: Boolean = false
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is DecodedRgbImage) return false
        return width == other.width &&
            height == other.height &&
            wasReducedForMemory == other.wasReducedForMemory &&
            pixels.contentEquals(other.pixels)
    }

    override fun hashCode(): Int {
        var result = pixels.contentHashCode()
        result = 31 * result + width
        result = 31 * result + height
        result = 31 * result + wasReducedForMemory.hashCode()
        return result
    }
}

/**
 * Metadata describing an encoded output image file written by [ImageIoAdapter].
 */
data class EncodedImageResult(
    val path: String,
    val width: Int,
    val height: Int,
    val wasReducedForMemory: Boolean = false
)

/**
 * Platform-agnostic image I/O contract allowing the pure JVM `:engine` module
 * to decode/encode images with Android Bitmap, EXIF orientation, color space conversion,
 * and memory-guard constraints without Android framework dependencies.
 */
interface ImageIoAdapter {
    fun decodeRgb(
        path: String,
        maxDim: Int,
        enforceMemoryGuard: Boolean = false
    ): DecodedRgbImage

    fun encodeRgb(
        pixels: ByteArray,
        width: Int,
        height: Int,
        outputPath: String,
        format: String = "JPEG",
        quality: Int = 95,
        sourceExifPath: String? = null,
        colorSpaceKey: String = "srgb"
    ): EncodedImageResult

    fun getImageDimensions(path: String): Pair<Int, Int>?
}
