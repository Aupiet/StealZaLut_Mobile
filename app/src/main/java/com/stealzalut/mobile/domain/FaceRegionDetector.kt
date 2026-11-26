package com.stealzalut.mobile.domain

import android.graphics.Bitmap
import com.stealzalut.engine.autoedit.NormalizedRect

/**
 * Port for on-device face detection returning normalized `[0f, 1f]` bounding boxes.
 */
interface FaceRegionDetector {
    suspend fun detectFaces(bitmap: Bitmap): List<NormalizedRect>
}
