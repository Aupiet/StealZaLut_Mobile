package com.stealzalut.mobile.data.engine

import android.app.ActivityManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ColorSpace
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.media.ExifInterface
import android.os.Build
import com.stealzalut.engine.io.DecodedRgbImage
import com.stealzalut.engine.io.EncodedImageResult
import com.stealzalut.engine.io.ImageIoAdapter
import com.stealzalut.mobile.core.image.ExportMemoryGuard
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Android Bitmap/EXIF/ColorSpace adapter implementing [ImageIoAdapter] for [KotlinImageEngine].
 * - Applies EXIF orientation (rotation + mirror flips)
 * - Normalizes decoded pixels to sRGB (API 26+) so Display P3 / wide-gamut photos decode accurately
 * - Enforces [ExportMemoryGuard] budgets for high-res exports
 * - Extracts RGB pixels in horizontal bands to minimize peak heap spikes
 * - Preserves safe EXIF metadata on JPEG export while resetting TAG_ORIENTATION to NORMAL
 */
class AndroidImageIoAdapter(private val context: Context) : ImageIoAdapter {

    override fun getImageDimensions(path: String): Pair<Int, Int>? {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, opts)
        if (opts.outWidth <= 0 || opts.outHeight <= 0) return null
        val orientation = readExifOrientation(path)
        return if (orientation == ExifInterface.ORIENTATION_ROTATE_90 ||
            orientation == ExifInterface.ORIENTATION_ROTATE_270 ||
            orientation == ExifInterface.ORIENTATION_TRANSPOSE ||
            orientation == ExifInterface.ORIENTATION_TRANSVERSE
        ) {
            Pair(opts.outHeight, opts.outWidth)
        } else {
            Pair(opts.outWidth, opts.outHeight)
        }
    }

    override fun decodeRgb(
        path: String,
        maxDim: Int,
        enforceMemoryGuard: Boolean
    ): DecodedRgbImage {
        val file = File(path)
        if (!file.exists()) {
            throw IOException("Image file not found: $path")
        }

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)

        var targetMaxDim = maxDim
        var wasReducedForMemory = false
        if (enforceMemoryGuard) {
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            val memDecision = if (bounds.outWidth > 0 && bounds.outHeight > 0 && am != null) {
                val info = ActivityManager.MemoryInfo()
                am.getMemoryInfo(info)
                ExportMemoryGuard.resolve(bounds.outWidth, bounds.outHeight, maxDim, info.availMem)
            } else {
                ExportMemoryGuard.fallback(maxDim)
            } ?: throw OutOfMemoryError("Insufficient memory for export")
            targetMaxDim = memDecision.maxDimension
            wasReducedForMemory = memDecision.wasReducedForMemory
        }

        val bitmap = decodeOrientedSrgbBitmap(file, path, targetMaxDim)
            ?: throw IOException("Unable to decode image: $path")

        return try {
            val w = bitmap.width
            val h = bitmap.height
            val rgb = extractPackedRgbInBands(bitmap, w, h)
            DecodedRgbImage(
                pixels = rgb,
                width = w,
                height = h,
                wasReducedForMemory = wasReducedForMemory
            )
        } finally {
            bitmap.recycle()
        }
    }

    override fun encodeRgb(
        pixels: ByteArray,
        width: Int,
        height: Int,
        outputPath: String,
        format: String,
        quality: Int,
        sourceExifPath: String?,
        colorSpaceKey: String
    ): EncodedImageResult {
        require(width > 0 && height > 0) { "Invalid output dimensions: ${width}x$height" }
        require(pixels.size >= width * height * 3) { "Pixel buffer too small" }

        val bitmap = packRgbBitmapInBands(pixels, width, height, colorSpaceKey)
        val outFile = File(outputPath)
        outFile.parentFile?.mkdirs()
        val tmpFile = File(outFile.parentFile, "${outFile.name}.tmp")

        val isPng = format.equals("PNG", ignoreCase = true)
        val compressFormat = if (isPng) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG
        val safeQuality = quality.coerceIn(50, 100)

        try {
            FileOutputStream(tmpFile).use { fos ->
                if (!bitmap.compress(compressFormat, safeQuality, fos)) {
                    throw IOException("Bitmap compression failed for $outputPath")
                }
                fos.flush()
            }
        } finally {
            bitmap.recycle()
        }

        if (!isPng && sourceExifPath != null && File(sourceExifPath).exists()) {
            copySafeExif(sourceExifPath, tmpFile)
        }

        if (outFile.exists()) outFile.delete()
        if (!tmpFile.renameTo(outFile)) {
            tmpFile.copyTo(outFile, overwrite = true)
            tmpFile.delete()
        }

        return EncodedImageResult(
            path = outFile.absolutePath,
            width = width,
            height = height,
            wasReducedForMemory = false
        )
    }

    private fun decodeOrientedSrgbBitmap(file: File, path: String, maxDim: Int): Bitmap? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            try {
                val source = ImageDecoder.createSource(file)
                return ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    decoder.setTargetColorSpace(ColorSpace.get(ColorSpace.Named.SRGB))
                    val origW = info.size.width
                    val origH = info.size.height
                    val maxActual = max(origW, origH)
                    if (maxDim > 0 && maxActual > maxDim) {
                        val scale = maxDim.toFloat() / maxActual.toFloat()
                        val targetW = (origW * scale).roundToInt().coerceAtLeast(1)
                        val targetH = (origH * scale).roundToInt().coerceAtLeast(1)
                        decoder.setTargetSize(targetW, targetH)
                    }
                }
            } catch (_: Throwable) {
                // Fall back to BitmapFactory
            }
        }

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            val exif = try { ExifInterface(path) } catch (_: Throwable) { null }
            val thumb = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                exif?.thumbnailBitmap ?: exif?.thumbnailBytes?.let {
                    BitmapFactory.decodeByteArray(it, 0, it.size)
                }
            } else {
                @Suppress("DEPRECATION")
                exif?.thumbnail?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }
            }
            return thumb?.let { applyExifMatrix(it, readExifOrientation(path)) }
        }

        var sampleSize = 1
        val maxActual = max(bounds.outWidth, bounds.outHeight)
        if (maxDim > 0) {
            while (maxActual / (sampleSize * 2) >= maxDim) {
                sampleSize *= 2
            }
        }

        val opts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                inPreferredColorSpace = ColorSpace.get(ColorSpace.Named.SRGB)
            }
        }
        val rawBitmap = BitmapFactory.decodeFile(path, opts) ?: return null
        val oriented = applyExifMatrix(rawBitmap, readExifOrientation(path))
        if (maxDim > 0 && max(oriented.width, oriented.height) > maxDim) {
            val scale = maxDim.toFloat() / max(oriented.width, oriented.height).toFloat()
            val targetW = (oriented.width * scale).roundToInt().coerceAtLeast(1)
            val targetH = (oriented.height * scale).roundToInt().coerceAtLeast(1)
            val scaled = Bitmap.createScaledBitmap(oriented, targetW, targetH, true)
            if (scaled != oriented) oriented.recycle()
            return scaled
        }
        return oriented
    }

    private fun readExifOrientation(path: String): Int {
        return try {
            ExifInterface(path).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            )
        } catch (_: Throwable) {
            ExifInterface.ORIENTATION_NORMAL
        }
    }

    private fun applyExifMatrix(bitmap: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.setScale(-1f, 1f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.setRotate(180f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.setScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.setRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.setRotate(90f)
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.setRotate(270f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.setRotate(270f)
            else -> return bitmap
        }
        val transformed = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        if (transformed != bitmap) bitmap.recycle()
        return transformed
    }

    private fun extractPackedRgbInBands(bitmap: Bitmap, width: Int, height: Int): ByteArray {
        val safeBitmap = if (bitmap.config == Bitmap.Config.ARGB_8888) {
            bitmap
        } else {
            bitmap.copy(Bitmap.Config.ARGB_8888, false)
        }
        try {
            val bandRows = minOf(BAND_HEIGHT, height)
            val argb = IntArray(width * bandRows)
            val rgb = ByteArray(width * height * 3)
            var y = 0
            while (y < height) {
                val rows = minOf(bandRows, height - y)
                safeBitmap.getPixels(argb, 0, width, 0, y, width, rows)
                val count = width * rows
                var dstIdx = y * width * 3
                for (i in 0 until count) {
                    val px = argb[i]
                    rgb[dstIdx++] = ((px ushr 16) and 0xFF).toByte()
                    rgb[dstIdx++] = ((px ushr 8) and 0xFF).toByte()
                    rgb[dstIdx++] = (px and 0xFF).toByte()
                }
                y += rows
            }
            return rgb
        } finally {
            if (safeBitmap !== bitmap) {
                safeBitmap.recycle()
            }
        }
    }

    private fun packRgbBitmapInBands(
        pixels: ByteArray,
        width: Int,
        height: Int,
        colorSpaceKey: String
    ): Bitmap {
        val bitmap = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val csNamed = when (colorSpaceKey) {
                "display-p3" -> ColorSpace.Named.DISPLAY_P3
                "adobe-rgb" -> ColorSpace.Named.ADOBE_RGB
                else -> ColorSpace.Named.SRGB
            }
            Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888, false, ColorSpace.get(csNamed))
        } else {
            Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        }
        val bandRows = minOf(BAND_HEIGHT, height)
        val argb = IntArray(width * bandRows)
        var y = 0
        while (y < height) {
            val rows = minOf(bandRows, height - y)
            val count = width * rows
            var srcIdx = y * width * 3
            for (i in 0 until count) {
                val r = pixels[srcIdx++].toInt() and 0xFF
                val g = pixels[srcIdx++].toInt() and 0xFF
                val b = pixels[srcIdx++].toInt() and 0xFF
                argb[i] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
            }
            bitmap.setPixels(argb, 0, width, 0, y, width, rows)
            y += rows
        }
        return bitmap
    }

    private fun copySafeExif(sourcePath: String, destFile: File) {
        try {
            val srcExif = ExifInterface(sourcePath)
            val dstExif = ExifInterface(destFile.absolutePath)
            for (tag in PRESERVED_EXIF_TAGS) {
                val value = srcExif.getAttribute(tag)
                if (!value.isNullOrBlank()) {
                    dstExif.setAttribute(tag, value)
                }
            }
            // Output pixels are already rotated upright; force ORIENTATION_NORMAL to avoid double rotation
            dstExif.setAttribute(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL.toString()
            )
            dstExif.saveAttributes()
        } catch (_: Throwable) {
            // Non-fatal: e.g. DNG/PNG source or oversized APP1 segment (>65500B)
        }
    }

    companion object {
        private const val BAND_HEIGHT = 256
        private val PRESERVED_EXIF_TAGS = listOf(
            ExifInterface.TAG_DATETIME,
            ExifInterface.TAG_DATETIME_ORIGINAL,
            ExifInterface.TAG_DATETIME_DIGITIZED,
            ExifInterface.TAG_MAKE,
            ExifInterface.TAG_MODEL,
            ExifInterface.TAG_EXPOSURE_TIME,
            ExifInterface.TAG_F_NUMBER,
            ExifInterface.TAG_ISO_SPEED_RATINGS,
            "PhotographicSensitivity",
            ExifInterface.TAG_FOCAL_LENGTH,
            ExifInterface.TAG_FOCAL_LENGTH_IN_35MM_FILM,
            ExifInterface.TAG_WHITE_BALANCE,
            ExifInterface.TAG_FLASH,
            ExifInterface.TAG_GPS_LATITUDE,
            ExifInterface.TAG_GPS_LATITUDE_REF,
            ExifInterface.TAG_GPS_LONGITUDE,
            ExifInterface.TAG_GPS_LONGITUDE_REF,
            ExifInterface.TAG_GPS_ALTITUDE,
            ExifInterface.TAG_ARTIST,
            ExifInterface.TAG_COPYRIGHT
        )
    }
}
