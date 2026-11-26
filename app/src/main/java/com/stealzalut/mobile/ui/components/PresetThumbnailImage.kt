package com.stealzalut.mobile.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import com.stealzalut.mobile.core.AppDimens
import com.stealzalut.mobile.core.image.SampledBitmapLoader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Displays the visual thumbnail of a preset (`thumbnailPath` or `referenceImagePath`) decoded safely
 * off the main thread. When no image file exists on disk (e.g. legacy preset or preview fixture),
 * renders a deterministic multi-stop gradient and palette strip so every preset always displays an image.
 */
@Composable
fun PresetThumbnailImage(
    thumbnailPath: String?,
    referenceImagePath: String?,
    paletteHexes: List<String>,
    contentDescription: String,
    modifier: Modifier = Modifier,
    previewBitmapOverride: Bitmap? = null
) {
    val bitmap by produceState<Bitmap?>(
        initialValue = previewBitmapOverride,
        thumbnailPath,
        referenceImagePath,
        previewBitmapOverride
    ) {
        if (previewBitmapOverride != null) {
            value = previewBitmapOverride
            return@produceState
        }
        value = withContext(Dispatchers.IO) {
            val candidates = listOfNotNull(thumbnailPath, referenceImagePath)
            candidates.firstNotNullOfOrNull { path ->
                val file = File(path)
                if (file.isFile) SampledBitmapLoader.decodeFile(file, maxDimension = 256) else null
            }
        }
    }

    val activeBitmap = bitmap
    if (activeBitmap != null && !activeBitmap.isRecycled) {
        Image(
            bitmap = activeBitmap.asImageBitmap(),
            contentDescription = contentDescription,
            modifier = modifier,
            contentScale = ContentScale.Crop
        )
    } else {
        val fallbackPrimary = MaterialTheme.colorScheme.primaryContainer
        val fallbackSurface = MaterialTheme.colorScheme.surfaceVariant
        val fallbackSecondary = MaterialTheme.colorScheme.secondaryContainer
        val paletteColors = paletteHexes.map { hex ->
            parseHexSafely(hex, fallbackSurface)
        }
        val gradientColors = when {
            paletteColors.size >= 2 -> paletteColors
            paletteColors.size == 1 -> listOf(paletteColors.first(), fallbackPrimary, fallbackSurface)
            else -> listOf(fallbackSurface, fallbackPrimary, fallbackSecondary)
        }

        Column(
            modifier = modifier.background(Brush.linearGradient(colors = gradientColors))
        ) {
            Box(modifier = Modifier.weight(1f).fillMaxWidth())
            if (paletteColors.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(AppDimens.SpacingSmall)
                ) {
                    paletteColors.take(5).forEach { swatchColor ->
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .background(swatchColor)
                        )
                    }
                }
            }
        }
    }
}
