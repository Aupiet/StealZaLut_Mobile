package com.stealzalut.mobile.ui.screens.profile

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.stealzalut.engine.analysis.LocalColorAnalyzer
import com.stealzalut.mobile.R
import com.stealzalut.mobile.core.AppDimens
import com.stealzalut.mobile.core.image.SampledBitmapLoader
import com.stealzalut.mobile.data.model.SavedGradedImage
import com.stealzalut.mobile.ui.components.parseHexSafely
import com.stealzalut.mobile.ui.theme.LocalFontSpec
import com.stealzalut.mobile.ui.theme.szlColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Full-screen interactive gallery carousel (Figma V7 `26:226`):
 * - Social-style `HorizontalPager` with next-card peek (`beyondViewportPageCount = 1`).
 * - Hold-to-Compare original vs graded (`pointerInput` long-press).
 * - Extracted 5-color palette swatches + Share / Editor / LUT .cube action bar.
 * - Strict 1440 px max page decode to prevent OOM.
 */
@Composable
fun ProfilePhotoCarouselDialog(
    images: List<SavedGradedImage>,
    initialIndex: Int,
    onDismiss: () -> Unit,
    onShare: (SavedGradedImage) -> Unit,
    onOpenInEditor: (SavedGradedImage) -> Unit,
    onExportCube: (SavedGradedImage) -> Unit,
    onDelete: (SavedGradedImage) -> Unit
) {
    if (images.isEmpty()) {
        onDismiss()
        return
    }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        BackHandler(enabled = true, onBack = onDismiss)
        ProfilePhotoCarouselContent(
            images = images,
            initialIndex = initialIndex,
            onDismiss = onDismiss,
            onShare = onShare,
            onOpenInEditor = onOpenInEditor,
            onExportCube = onExportCube,
            onDelete = onDelete
        )
    }
}

@Composable
fun ProfilePhotoCarouselContent(
    images: List<SavedGradedImage>,
    initialIndex: Int,
    onDismiss: () -> Unit,
    onShare: (SavedGradedImage) -> Unit,
    onOpenInEditor: (SavedGradedImage) -> Unit,
    onExportCube: (SavedGradedImage) -> Unit,
    onDelete: (SavedGradedImage) -> Unit,
    previewBitmaps: Map<String, Bitmap> = emptyMap(),
    previewOriginalBitmaps: Map<String, Bitmap> = emptyMap(),
    modifier: Modifier = Modifier
) {
    if (images.isEmpty()) return
    val clampedInitial = initialIndex.coerceIn(0, images.lastIndex)
    val pagerState = rememberPagerState(
        initialPage = clampedInitial,
        pageCount = { images.size }
    )
    val currentImage = images[pagerState.currentPage.coerceIn(0, images.lastIndex)]
    val monoFont = LocalFontSpec.current.mono

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
    ) {
        // --- Top Bar ---
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface)
                .padding(horizontal = AppDimens.SpacingStandard, vertical = AppDimens.SpacingNormal),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.carousel_close),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .clip(RoundedCornerShape(AppDimens.CornerRadiusSmall))
                    .clickable(role = Role.Button, onClick = onDismiss)
                    .padding(horizontal = AppDimens.SpacingSmall, vertical = AppDimens.SpacingExtraSmall)
            )
            Text(
                text = stringResource(R.string.carousel_counter, pagerState.currentPage + 1, images.size),
                style = MaterialTheme.typography.labelLarge,
                fontFamily = monoFont,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = stringResource(R.string.carousel_delete),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier
                    .clip(RoundedCornerShape(AppDimens.CornerRadiusSmall))
                    .clickable(role = Role.Button) { onDelete(currentImage) }
                    .padding(horizontal = AppDimens.SpacingSmall, vertical = AppDimens.SpacingExtraSmall)
            )
        }

        // --- Darkroom HorizontalPager with Peek & Hold-to-Compare ---
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .background(MaterialTheme.szlColors.photoDarkroom)
                .padding(vertical = AppDimens.SpacingMedium)
        ) {
            HorizontalPager(
                state = pagerState,
                beyondViewportPageCount = 1,
                contentPadding = PaddingValues(horizontal = AppDimens.CarouselHorizontalPeek),
                pageSpacing = AppDimens.SpacingNormal,
                modifier = Modifier.fillMaxSize()
            ) { page ->
                val pageImage = images[page]
                val overrideBmp = previewBitmaps[pageImage.id]
                val overrideOrigBmp = previewOriginalBitmaps[pageImage.id]

                val gradedBmp by produceState<Bitmap?>(initialValue = overrideBmp, pageImage.id, pageImage.filePath, overrideBmp) {
                    if (overrideBmp != null) {
                        value = overrideBmp
                        return@produceState
                    }
                    value = withContext(Dispatchers.IO) {
                        SampledBitmapLoader.decodeFile(File(pageImage.filePath), maxDimension = 1440)
                    }
                }
                val originalBmp by produceState<Bitmap?>(initialValue = overrideOrigBmp, pageImage.id, pageImage.originalFilePath, overrideOrigBmp) {
                    if (overrideOrigBmp != null) {
                        value = overrideOrigBmp
                        return@produceState
                    }
                    val origPath = pageImage.originalFilePath
                    if (origPath.isNullOrBlank()) {
                        value = null
                        return@produceState
                    }
                    value = withContext(Dispatchers.IO) {
                        SampledBitmapLoader.decodeFile(File(origPath), maxDimension = 1440)
                    }
                }

                var isHoldingOriginal by remember(pageImage.id) { mutableStateOf(false) }
                val activeBmp = if (isHoldingOriginal && originalBmp != null && !originalBmp!!.isRecycled) {
                    originalBmp
                } else {
                    gradedBmp
                }

                Surface(
                    shape = RoundedCornerShape(AppDimens.CornerRadiusLarge),
                    color = MaterialTheme.szlColors.photoDarkroom,
                    border = BorderStroke(AppDimens.BorderThin, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(pageImage.id) {
                            detectTapGestures(
                                onPress = {
                                    isHoldingOriginal = true
                                    try {
                                        tryAwaitRelease()
                                    } finally {
                                        isHoldingOriginal = false
                                    }
                                }
                            )
                        }
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        if (activeBmp != null && !activeBmp.isRecycled) {
                            Image(
                                bitmap = activeBmp.asImageBitmap(),
                                contentDescription = pageImage.themeName ?: stringResource(R.string.profile_default_look_name),
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator(
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(AppDimens.ProgressIndicatorSize)
                                )
                            }
                        }

                        // Top-left Hold-to-Compare hint pill
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.background.copy(alpha = 0.88f),
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(AppDimens.SpacingNormal)
                        ) {
                            Text(
                                text = if (isHoldingOriginal) {
                                    stringResource(R.string.carousel_showing_original)
                                } else {
                                    stringResource(R.string.carousel_hold_original)
                                },
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = monoFont,
                                color = MaterialTheme.colorScheme.onBackground,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = AppDimens.SpacingNormal, vertical = AppDimens.SpacingExtraSmall)
                            )
                        }

                        // Bottom-left Look + Intensity badge
                        val lookLabel = pageImage.themeName?.takeIf { it.isNotBlank() }
                            ?: stringResource(R.string.profile_default_look_name)
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer,
                            border = BorderStroke(AppDimens.BorderThin, MaterialTheme.colorScheme.primary),
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(AppDimens.SpacingNormal)
                        ) {
                            Text(
                                text = stringResource(
                                    R.string.carousel_look_badge,
                                    lookLabel,
                                    (pageImage.intensity * 100f).roundToInt().coerceIn(0, 100)
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = monoFont,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = AppDimens.SpacingNormal, vertical = AppDimens.SpacingExtraSmall)
                            )
                        }
                    }
                }
            }
        }

        // --- Bottom Palette & Actions Sheet ---
        val currentPreviewBmp = previewBitmaps[currentImage.id]
        val extractedPalette by produceState(
            initialValue = currentImage.paletteHexes,
            currentImage.id,
            currentImage.paletteHexes,
            currentPreviewBmp
        ) {
            if (currentImage.paletteHexes.size >= 5) {
                value = currentImage.paletteHexes.take(5)
                return@produceState
            }
            val computed = withContext(Dispatchers.Default) {
                val bmp = currentPreviewBmp
                    ?: SampledBitmapLoader.decodeFile(File(currentImage.filePath), maxDimension = 96)
                if (bmp == null || bmp.isRecycled) {
                    currentImage.paletteHexes
                } else {
                    runCatching {
                        val rgb = bitmapToTightRgb(bmp, 96)
                        LocalColorAnalyzer.analyze(rgb.first, rgb.second, rgb.third, colorCount = 5)
                            .topColors
                            .map { it.hex }
                    }.getOrDefault(currentImage.paletteHexes)
                }
            }
            value = (currentImage.paletteHexes + computed).distinct().take(5)
        }

        Surface(
            shape = RoundedCornerShape(
                topStart = AppDimens.CornerRadiusModal,
                topEnd = AppDimens.CornerRadiusModal
            ),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(AppDimens.BorderThin, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = AppDimens.SpacingSpacious, vertical = AppDimens.SpacingLarge),
                verticalArrangement = Arrangement.spacedBy(AppDimens.SpacingStandard)
            ) {
                // Page indicator dots (windowed up to 7 dots)
                val maxDots = 7
                val totalPages = images.size
                val startIdx = if (totalPages <= maxDots) 0 else (pagerState.currentPage - maxDots / 2).coerceIn(0, totalPages - maxDots)
                val endIdx = (startIdx + maxDots).coerceAtMost(totalPages)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingSmall, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    for (dotIndex in startIdx until endIdx) {
                        val active = dotIndex == pagerState.currentPage
                        Box(
                            modifier = Modifier
                                .height(AppDimens.DotIndicatorSize)
                                .width(if (active) AppDimens.CarouselDotActiveWidth else AppDimens.DotIndicatorSize)
                                .clip(CircleShape)
                                .background(if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline)
                        )
                    }
                }

                // 5-Color Swatch Strip
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingMedium)
                ) {
                    for (slot in 0 until 5) {
                        val hex = extractedPalette.getOrNull(slot)
                        val swatchColor = if (hex != null) {
                            parseHexSafely(hex, MaterialTheme.colorScheme.surfaceVariant)
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(AppDimens.CarouselSwatchBarHeight)
                                .clip(RoundedCornerShape(AppDimens.CornerRadiusSmall))
                                .background(swatchColor)
                        )
                    }
                }

                // 3 Primary Actions
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingMedium)
                ) {
                    CarouselActionPill(
                        label = stringResource(R.string.carousel_btn_share),
                        isPrimary = true,
                        onClick = { onShare(currentImage) },
                        modifier = Modifier.weight(1f)
                    )
                    CarouselActionPill(
                        label = stringResource(R.string.carousel_btn_editor),
                        isPrimary = false,
                        onClick = { onOpenInEditor(currentImage) },
                        modifier = Modifier.weight(1f)
                    )
                    CarouselActionPill(
                        label = stringResource(R.string.carousel_btn_lut),
                        isPrimary = false,
                        onClick = { onExportCube(currentImage) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun CarouselActionPill(
    label: String,
    isPrimary: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = if (isPrimary) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
        border = if (isPrimary) null else BorderStroke(AppDimens.BorderThin, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.defaultMinSize(minHeight = AppDimens.ButtonHeightCompact)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppDimens.SpacingSmall, vertical = AppDimens.SpacingSmall),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (isPrimary) FontWeight.Bold else FontWeight.SemiBold,
                color = if (isPrimary) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

private fun bitmapToTightRgb(source: Bitmap, maxDim: Int): Triple<ByteArray, Int, Int> {
    val maxSide = max(source.width, source.height).coerceAtLeast(1)
    val scale = if (maxSide > maxDim) maxDim.toFloat() / maxSide.toFloat() else 1f
    val w = (source.width * scale).roundToInt().coerceAtLeast(1)
    val h = (source.height * scale).roundToInt().coerceAtLeast(1)
    val bmp = if (w == source.width && h == source.height) source else Bitmap.createScaledBitmap(source, w, h, true)
    val argb = IntArray(w * h)
    bmp.getPixels(argb, 0, w, 0, 0, w, h)
    if (bmp !== source && !bmp.isRecycled) bmp.recycle()
    val out = ByteArray(w * h * 3)
    for (i in argb.indices) {
        val c = argb[i]
        out[i * 3] = ((c ushr 16) and 0xFF).toByte()
        out[i * 3 + 1] = ((c ushr 8) and 0xFF).toByte()
        out[i * 3 + 2] = (c and 0xFF).toByte()
    }
    return Triple(out, w, h)
}
