package com.stealzalut.mobile.data.vision

import android.graphics.Bitmap
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetector
import com.google.mlkit.vision.face.FaceDetectorOptions
import com.stealzalut.engine.autoedit.NormalizedRect
import com.stealzalut.mobile.domain.FaceRegionDetector
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/**
 * Free on-device ML Kit face detector (`play-services-mlkit-face-detection:17.1.0`).
 * Falls back silently to an empty list when GMS or the unbundled model is unavailable,
 * allowing [com.stealzalut.engine.lut.LutRefiner] YCbCr skin protection to take over.
 */
class MlKitFaceDetector : FaceRegionDetector {

    private val detector: FaceDetector? by lazy {
        runCatching {
            val options = FaceDetectorOptions.Builder()
                .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
                .build()
            FaceDetection.getClient(options)
        }.getOrNull()
    }

    override suspend fun detectFaces(bitmap: Bitmap): List<NormalizedRect> {
        val activeDetector = detector ?: return emptyList()
        if (bitmap.isRecycled || bitmap.width <= 0 || bitmap.height <= 0) return emptyList()

        return try {
            val inputImage = InputImage.fromBitmap(bitmap, 0)
            val w = bitmap.width.toFloat()
            val h = bitmap.height.toFloat()
            suspendCancellableCoroutine { cont ->
                activeDetector.process(inputImage)
                    .addOnSuccessListener { faces ->
                        val boxes = faces.map { face ->
                            val rect = face.boundingBox
                            NormalizedRect(
                                left = (rect.left / w).coerceIn(0f, 1f),
                                top = (rect.top / h).coerceIn(0f, 1f),
                                right = (rect.right / w).coerceIn(0f, 1f),
                                bottom = (rect.bottom / h).coerceIn(0f, 1f)
                            )
                        }
                        if (cont.isActive) cont.resume(boxes)
                    }
                    .addOnFailureListener {
                        if (cont.isActive) cont.resume(emptyList())
                    }
                    .addOnCanceledListener {
                        if (cont.isActive) cont.resume(emptyList())
                    }
            }
        } catch (_: Throwable) {
            emptyList()
        }
    }
}
