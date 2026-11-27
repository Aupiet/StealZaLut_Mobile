package com.stealzalut.mobile.ui.screens.editor

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventTimeoutCancellationException
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import com.stealzalut.mobile.R
import com.stealzalut.mobile.core.AppDimens
import com.stealzalut.mobile.ui.components.SzlImageBadge
import com.stealzalut.mobile.ui.components.SzlRgbHistogram
import com.stealzalut.mobile.ui.preview.GpuPreviewDeltas
import com.stealzalut.mobile.ui.preview.rememberGpuPreviewState
import com.stealzalut.mobile.ui.theme.ColorCardReference
import com.stealzalut.mobile.ui.theme.LocalFontSpec
import com.stealzalut.mobile.ui.theme.icons
import com.stealzalut.mobile.ui.theme.szlColors
import kotlin.math.roundToInt

/**
 * V10 Darkroom Photo Viewport (Figma Screen 28).
 * - Edge-to-edge #0A0B0E canvas with 1x-4x zoom/pan & double-tap reset.
 * - Floating RGB histogram + hold-to-compare overlay.
 * - Interactive bottom-start LUT -> Studio pill (`<Name> • <Intensity>% | Studio >`).
 */
@Composable
fun EditorViewport(
    sourceBitmap: Bitmap?,
    previewBitmap: Bitmap?,
    isProcessing: Boolean,
    lutName: String?,
    modifier: Modifier = Modifier,
    lutIntensity: Float = 1.0f,
    isLutMuted: Boolean = false,
    onReEditLutInStudio: () -> Unit = {},
    gpuDeltas: GpuPreviewDeltas = GpuPreviewDeltas(),
    cropAngle: Float = 0f,
    isHistogramExpanded: Boolean = false,
    onToggleHistogram: () -> Unit = {},
    isComputingAutoEdit: Boolean = false,
    hasCopiedSettings: Boolean = false,
    onCopySettings: () -> Unit = {},
    onPasteSettings: () -> Unit = {},
    isGesturesEnabled: Boolean = true,
    showLutPill: Boolean = true
) {
    var isHoldingCompare by remember { mutableStateOf(false) }
    var scale by remember { mutableFloatStateOf(1f) }
    var offsetX by remember { mutableFloatStateOf(0f) }
    var offsetY by remember { mutableFloatStateOf(0f) }
    var isHistogramEnlarged by remember { mutableStateOf(false) }
    val monoFont = LocalFontSpec.current.mono

    val displayBitmap = if (isHoldingCompare && sourceBitmap != null) sourceBitmap else (previewBitmap ?: sourceBitmap)
    val activeDeltas = if (isHoldingCompare) GpuPreviewDeltas() else gpuDeltas
    val gpuPreviewState = rememberGpuPreviewState(activeDeltas)

    val gestureModifier = if (isGesturesEnabled) {
        Modifier
            .pointerInput(Unit) {
                detectTapGestures(
                    onDoubleTap = {
                        scale = 1f
                        offsetX = 0f
                        offsetY = 0f
                    }
                )
            }
            .pointerInput(Unit) {
                detectTransformGestures { _, pan, zoom, _ ->
                    scale = (scale * zoom).coerceIn(1f, 4f)
                    if (scale > 1f) {
                        offsetX += pan.x
                        offsetY += pan.y
                    } else {
                        offsetX = 0f
                        offsetY = 0f
                    }
                }
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    var isHoldActive = false
                    try {
                        withTimeout(400L) {
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id }
                                if (change == null || !change.pressed) {
                                    return@withTimeout
                                }
                                val distance = (change.position - down.position).getDistance()
                                if (event.changes.size > 1 || distance > 18f) {
                                    return@withTimeout
                                }
                            }
                        }
                    } catch (_: PointerEventTimeoutCancellationException) {
                        isHoldActive = true
                    }

                    if (isHoldActive) {
                        try {
                            isHoldingCompare = true
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id }
                                if (change == null || !change.pressed) {
                                    break
                                }
                            }
                        } finally {
                            isHoldingCompare = false
                        }
                    }
                }
            }
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.szlColors.photoDarkroom)
            .then(gestureModifier)
    ) {
        displayBitmap?.let { bmp ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = AppDimens.SpacingSmall, vertical = AppDimens.SpacingMicro)
                    .clip(RoundedCornerShape(AppDimens.CornerRadiusLarge)),
                contentAlignment = Alignment.Center
            ) {
                val imageBitmap = remember(bmp) { bmp.asImageBitmap() }
                Image(
                    bitmap = imageBitmap,
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    colorFilter = gpuPreviewState.colorFilter,
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(AppDimens.CornerRadiusLarge))
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                            translationX = offsetX
                            translationY = offsetY
                            if (cropAngle != 0f) {
                                rotationZ = -cropAngle
                            }
                            if (gpuPreviewState.renderEffect != null) {
                                renderEffect = gpuPreviewState.renderEffect
                            }
                        }
                )
            }
        }

        // Top-Start: Floating RGB Histogram (when toggled)
        AnimatedVisibility(
            visible = isHistogramExpanded && showLutPill,
            enter = fadeIn() + scaleIn(),
            exit = fadeOut() + scaleOut(),
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(AppDimens.SpacingSmall)
        ) {
            SzlRgbHistogram(
                bitmap = previewBitmap ?: sourceBitmap,
                isEnlarged = isHistogramEnlarged,
                onClick = { isHistogramEnlarged = !isHistogramEnlarged }
            )
        }

        // Top-End: Compact Histogram / Copy / Paste Utility Pill
        if (showLutPill) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.szlColors.overlayOnImage,
                border = BorderStroke(
                    AppDimens.BorderThin,
                    ColorCardReference.WhiteStep.copy(alpha = 0.14f)
                ),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(AppDimens.SpacingSmall)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onToggleHistogram,
                        modifier = Modifier.size(AppDimens.MinInteractiveTarget)
                    ) {
                        Icon(
                            imageVector = MaterialTheme.icons.statusHistogram,
                            contentDescription = stringResource(R.string.section_histogram),
                            tint = if (isHistogramExpanded) MaterialTheme.colorScheme.primary else MaterialTheme.szlColors.onOverlayOnImage,
                            modifier = Modifier.size(AppDimens.IconSmall)
                        )
                    }
                    IconButton(
                        onClick = onCopySettings,
                        modifier = Modifier.size(AppDimens.MinInteractiveTarget)
                    ) {
                        Icon(
                            imageVector = MaterialTheme.icons.actionDuplicate,
                            contentDescription = stringResource(R.string.action_copy_settings),
                            tint = MaterialTheme.szlColors.onOverlayOnImage,
                            modifier = Modifier.size(AppDimens.IconSmall)
                        )
                    }
                    if (hasCopiedSettings) {
                        IconButton(
                            onClick = onPasteSettings,
                            modifier = Modifier.size(AppDimens.MinInteractiveTarget)
                        ) {
                            Icon(
                                imageVector = MaterialTheme.icons.actionImport,
                                contentDescription = stringResource(R.string.action_paste_settings),
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(AppDimens.IconSmall)
                            )
                        }
                    }
                }
            }
        }

        if (isHoldingCompare) {
            SzlImageBadge(
                text = stringResource(R.string.editor_compare_original_badge),
                alignment = Alignment.TopCenter,
                isCompareMode = true
            )
        }

        // Bottom-Start: Interactive LUT -> Studio Pill
        if (showLutPill && !isHoldingCompare) {
            val pct = (lutIntensity * 100f).roundToInt().coerceIn(0, 100)
            val lutLabel = if (!lutName.isNullOrBlank()) {
                stringResource(R.string.editor_lut_pill_format, lutName, pct)
            } else {
                stringResource(R.string.editor_lut_pill_none)
            }
            val dotColor = when {
                lutName.isNullOrBlank() -> MaterialTheme.colorScheme.outlineVariant
                isLutMuted -> MaterialTheme.szlColors.warning
                else -> MaterialTheme.colorScheme.primary
            }

            Surface(
                onClick = onReEditLutInStudio,
                shape = CircleShape,
                color = MaterialTheme.szlColors.overlayOnImage,
                border = BorderStroke(
                    AppDimens.BorderThin,
                    ColorCardReference.WhiteStep.copy(alpha = 0.16f)
                ),
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(AppDimens.SpacingSmall)
                    .minimumInteractiveComponentSize()
            ) {
                Row(
                    modifier = Modifier.padding(
                        horizontal = AppDimens.SpacingLarge,
                        vertical = AppDimens.SpacingSmall
                    ),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingSmall)
                ) {
                    Box(
                        modifier = Modifier
                            .size(AppDimens.SubTabDotSize)
                            .clip(CircleShape)
                            .background(dotColor)
                    )
                    Text(
                        text = lutLabel,
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = monoFont,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.szlColors.onOverlayOnImage,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "|", // GUARD_ALLOW
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.szlColors.onOverlayOnImage.copy(alpha = 0.5f)
                    )
                    Text(
                        text = stringResource(R.string.editor_lut_studio_cta),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        softWrap = false
                    )
                    Icon(
                        imageVector = MaterialTheme.icons.actionChevronRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(AppDimens.IconMicro)
                    )
                }
            }

            // Bottom-End: Subtle hold-to-compare hint pill
            Surface(
                shape = CircleShape,
                color = MaterialTheme.szlColors.overlayOnImage,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(AppDimens.SpacingSmall)
            ) {
                Row(
                    modifier = Modifier.padding(
                        horizontal = AppDimens.SpacingMedium,
                        vertical = AppDimens.SpacingExtraSmall
                    ),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = MaterialTheme.icons.actionCompare,
                        contentDescription = null,
                        modifier = Modifier.size(AppDimens.IconMicro),
                        tint = MaterialTheme.szlColors.onOverlayOnImage
                    )
                    Spacer(modifier = Modifier.width(AppDimens.SpacingExtraSmall))
                    Text(
                        text = stringResource(R.string.editor_hold_compare),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.szlColors.onOverlayOnImage,
                        maxLines = 1
                    )
                }
            }
        }

        if (isProcessing && !isComputingAutoEdit) {
            CircularProgressIndicator(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(AppDimens.AvatarSize),
                strokeWidth = AppDimens.BorderMedium,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}
