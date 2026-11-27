package com.stealzalut.mobile.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import com.stealzalut.mobile.core.AppDimens
import com.stealzalut.mobile.core.image.SampledBitmapLoader
import com.stealzalut.mobile.core.image.ThumbnailMemoryCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

private const val PRESET_THUMB_MAX_DIM = 256

/**
 * Displays the visual thumbnail of a preset (`thumbnailPath` or `referenceImagePath`) with
 * zero-flicker LRU memory caching and off-main-thread sampled decoding.
 * Falls back to a deterministic multi-stop gradient when no image file exists on disk.
 */
@Composable
fun PresetThumbnailImage(
    thumbnailPath: String?,
    referenceImagePath: String?,
    paletteHexes: List<String>,
    contentDescription: String,
    modifier: Modifier = Modifier,
    previewBitmapOverride: Bitmap? = null,
    showFallbackSwatchStrip: Boolean = false
) {
    val cachedInitial = remember(thumbnailPath, referenceImagePath, previewBitmapOverride) {
        if (previewBitmapOverride != null) {
            previewBitmapOverride
        } else {
            listOfNotNull(thumbnailPath, referenceImagePath).firstNotNullOfOrNull { path ->
                ThumbnailMemoryCache.get(ThumbnailMemoryCache.buildKey(path, PRESET_THUMB_MAX_DIM))
            }
        }
    }

    val bitmap by produceState<Bitmap?>(
        initialValue = cachedInitial,
        thumbnailPath,
        referenceImagePath,
        previewBitmapOverride
    ) {
        if (cachedInitial != null) {
            value = cachedInitial
            return@produceState
        }
        val candidates = listOfNotNull(thumbnailPath, referenceImagePath)
        if (candidates.isEmpty()) return@produceState
        value = withContext(Dispatchers.IO) {
            candidates.firstNotNullOfOrNull { path ->
                SampledBitmapLoader.decodeFileCached(File(path), maxDimension = PRESET_THUMB_MAX_DIM)
            }
        }
    }

    val activeBitmap = bitmap
    if (activeBitmap != null && !activeBitmap.isRecycled) {
        val imageBitmap = remember(activeBitmap) { activeBitmap.asImageBitmap() }
        Image(
            bitmap = imageBitmap,
            contentDescription = contentDescription,
            modifier = modifier,
            contentScale = ContentScale.Crop
        )
    } else {
        val fallbackPrimary = MaterialTheme.colorScheme.primaryContainer
        val fallbackSurface = MaterialTheme.colorScheme.surfaceVariant
        val fallbackSecondary = MaterialTheme.colorScheme.secondaryContainer
        val paletteColors = remember(paletteHexes, fallbackSurface) {
            paletteHexes.map { hex -> parseHexSafely(hex, fallbackSurface) }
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
            if (showFallbackSwatchStrip && paletteColors.isNotEmpty()) {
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
