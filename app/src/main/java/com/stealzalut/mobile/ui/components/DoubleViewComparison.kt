package com.stealzalut.mobile.ui.components

import android.graphics.Bitmap
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import com.stealzalut.mobile.R
import com.stealzalut.mobile.core.AppConstants
import com.stealzalut.mobile.core.AppDimens
import com.stealzalut.mobile.ui.theme.icons
import com.stealzalut.mobile.ui.theme.szlColors
import com.stealzalut.mobile.ui.viewmodel.studio.LodTier
import kotlin.math.roundToInt

enum class ComparisonMode {
    ORIGINAL_VS_GRADED,
    LUT_A_VS_LUT_B
}

/**
 * Dedicated Interactive Curtain Comparison component (Studio Split Wipe).
 * Supports both [ComparisonMode.ORIGINAL_VS_GRADED] and [ComparisonMode.LUT_A_VS_LUT_B] (Slot A Cyan vs Slot B Amber),
 * as well as V2 Progressive LOD refinement indicators and non-blocking loading toast pills.
 */
@Composable
fun DoubleViewComparison(
    sourceBitmap: Bitmap?,
    previewBitmap: Bitmap?,
    intensity: Float = 1.0f,
    executionTimeMs: Double? = null,
    height: androidx.compose.ui.unit.Dp = AppDimens.DoubleViewHeight,
    fillAvailableHeight: Boolean = false,
    modifier: Modifier = Modifier,
    comparisonMode: ComparisonMode = ComparisonMode.ORIGINAL_VS_GRADED,
    slotALabel: String? = null,
    slotBLabel: String? = null,
    hasFaceDetected: Boolean = false,
    onKeepSlotA: (() -> Unit)? = null,
    onKeepSlotB: (() -> Unit)? = null,
    showHeaderBar: Boolean = true,
    currentLodTier: LodTier = LodTier.LOD_2_HD,
    isRefiningLod: Boolean = false,
    lodProgress: Float = 1.0f,
    loadingToastMessage: String? = null,
    baseOriginalBitmap: Bitmap? = null,
    slotAIntensity: Float = 1.0f,
    isCacheHit: Boolean = false,
    cacheUsedMb: Int = 0,
    cacheMaxMb: Int = 32,
    showDeveloperTelemetry: Boolean = false
) {
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    var splitFraction by remember { mutableFloatStateOf(AppConstants.SPLIT_WIPE_DEFAULT_FRACTION) }
    var comparisonHeight by remember(height) { mutableStateOf(height) }

    // Synchronized Zoom & Pan state
    var zoomScale by remember { mutableFloatStateOf(AppConstants.ZOOM_SCALE_MIN) }
    var panOffset by remember { mutableStateOf(Offset.Zero) }

    Column(modifier = modifier.fillMaxWidth()) {
        if (showHeaderBar) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (zoomScale > AppConstants.ZOOM_THRESHOLD_RESET) {
                        Surface(
                            shape = RoundedCornerShape(AppDimens.CornerRadiusSmall),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier
                                .padding(end = AppDimens.SpacingSmall)
                                .pointerInput(Unit) {
                                    detectTapGestures {
                                        zoomScale = AppConstants.ZOOM_SCALE_MIN
                                        panOffset = Offset.Zero
                                    }
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = AppDimens.SpacingSmall, vertical = AppDimens.SpacingMicro),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = MaterialTheme.icons.actionZoomIn,
                                    contentDescription = null,
                                    modifier = Modifier.size(AppDimens.IconMicro),
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                Spacer(modifier = Modifier.width(AppDimens.SpacingMicro))
                                Text(
                                    text = stringResource(R.string.comparison_zoom_reset, (zoomScale * AppConstants.INTENSITY_PERCENT_MULTIPLIER).toInt()),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    if (showDeveloperTelemetry && executionTimeMs != null) {
                        Surface(
                            shape = RoundedCornerShape(AppDimens.CornerRadiusSmall),
                            color = MaterialTheme.colorScheme.tertiaryContainer
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = AppDimens.SpacingSmall, vertical = AppDimens.SpacingMicro),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = MaterialTheme.icons.statusSpeed,
                                    contentDescription = null,
                                    modifier = Modifier.size(AppDimens.IconMicro),
                                    tint = MaterialTheme.colorScheme.onTertiaryContainer
                                )
                                Spacer(modifier = Modifier.width(AppDimens.SpacingMicro))
                                Text(
                                    text = stringResource(R.string.comparison_time_format, executionTimeMs.toInt()),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(AppDimens.SpacingNormal))
        }

        // Interactive Split-Wipe Curtain
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (fillAvailableHeight) Modifier.weight(1f)
                    else Modifier.height(comparisonHeight)
                )
                .clip(RoundedCornerShape(AppDimens.CornerRadiusCard))
                .clipToBounds()
                .background(MaterialTheme.szlColors.photoDarkroom)
                .border(
                    AppDimens.BorderThin,
                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = AppConstants.OPACITY_BORDER_MEDIUM),
                    RoundedCornerShape(AppDimens.CornerRadiusCard)
                )
                .pointerInput(Unit) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        zoomScale = (zoomScale * zoom).coerceIn(AppConstants.ZOOM_SCALE_MIN, AppConstants.ZOOM_SCALE_MAX)
                        panOffset = if (zoomScale <= AppConstants.ZOOM_SCALE_MIN) Offset.Zero else panOffset + pan
                    }
                }
                .pointerInput(Unit) {
                    detectTapGestures { offset ->
                        if (size.width > 0) {
                            val newFraction = (offset.x / size.width.toFloat()).coerceIn(0.01f, 0.99f)
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            splitFraction = newFraction
                        }
                    }
                }
                .pointerInput(Unit) {
                    detectHorizontalDragGestures { change, dragAmount ->
                        change.consume()
                        if (size.width > 0) {
                            val delta = dragAmount / size.width.toFloat()
                            val newFraction = (splitFraction + delta).coerceIn(0.01f, 0.99f)
                            if ((splitFraction < 0.5f && newFraction >= 0.5f) || (splitFraction > 0.5f && newFraction <= 0.5f)) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            splitFraction = newFraction
                        }
                    }
                }
        ) {
            val containerWidthPx = constraints.maxWidth.toFloat()
            val splitX = containerWidthPx * splitFraction
            val handleDesc = stringResource(R.string.comparison_handle_desc)

            val activeBaseBitmap = baseOriginalBitmap ?: sourceBitmap
            if (activeBaseBitmap != null) {
                // Layer 1 (Right side): Base + GPU alpha-blended Graded / Slot B
                GpuBlendedImage(
                    sourceBitmap = activeBaseBitmap,
                    transferredBitmap = previewBitmap,
                    intensity = intensity,
                    zoomScale = zoomScale,
                    panOffset = panOffset,
                    contentDescription = stringResource(R.string.comparison_lut_label)
                )

                // Layer 2 (Left side clipped to [0, splitX]): Original or Slot A (GPU alpha-blended)
                val leftOverlayBitmap = if (comparisonMode == ComparisonMode.LUT_A_VS_LUT_B && sourceBitmap != null && sourceBitmap !== activeBaseBitmap) {
                    sourceBitmap
                } else {
                    null
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .drawWithContent {
                            clipRect(left = 0f, top = 0f, right = splitX, bottom = size.height) {
                                this@drawWithContent.drawContent()
                            }
                        }
                ) {
                    val baseImageBitmap = remember(activeBaseBitmap) { activeBaseBitmap.asImageBitmap() }
                    Image(
                        bitmap = baseImageBitmap,
                        contentDescription = stringResource(R.string.comparison_original_label),
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                scaleX = zoomScale
                                scaleY = zoomScale
                                translationX = panOffset.x
                                translationY = panOffset.y
                            },
                        contentScale = ContentScale.Fit
                    )
                    if (leftOverlayBitmap != null && !leftOverlayBitmap.isRecycled) {
                        val leftImageBitmap = remember(leftOverlayBitmap) { leftOverlayBitmap.asImageBitmap() }
                        Image(
                            bitmap = leftImageBitmap,
                            contentDescription = stringResource(R.string.comparison_original_label),
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    alpha = slotAIntensity.coerceIn(0f, 1f)
                                    scaleX = zoomScale
                                    scaleY = zoomScale
                                    translationX = panOffset.x
                                    translationY = panOffset.y
                                },
                            contentScale = ContentScale.Fit
                        )
                    }
                }

                // Vertical Amber Curtain Line
                Box(
                    modifier = Modifier
                        .offset { IntOffset(splitX.roundToInt(), 0) }
                        .width(AppDimens.BorderThick)
                        .fillMaxHeight()
                        .background(MaterialTheme.colorScheme.primary)
                )

                // Center Circular Handle
                Box(
                    modifier = Modifier
                        .offset {
                            IntOffset(
                                (splitX - AppDimens.CurtainHandleSmallSize.toPx() / 2).roundToInt(),
                                (constraints.maxHeight / 2 - AppDimens.CurtainHandleSmallSize.toPx() / 2).roundToInt()
                            )
                        }
                        .size(AppDimens.MinTouchTarget)
                        .semantics {
                            contentDescription = handleDesc
                            stateDescription = "${(splitFraction * AppConstants.INTENSITY_PERCENT_MULTIPLIER).toInt()}%"
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary,
                        border = BorderStroke(AppDimens.BorderThick, MaterialTheme.colorScheme.background),
                        shadowElevation = AppDimens.SpacingSmall,
                        modifier = Modifier.size(AppDimens.CurtainHandleSmallSize)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = MaterialTheme.icons.actionCompare,
                                contentDescription = handleDesc,
                                modifier = Modifier.size(AppDimens.IconMicro),
                                tint = MaterialTheme.colorScheme.onPrimary
                            )
                        }
                    }
                }

                if (comparisonMode == ComparisonMode.ORIGINAL_VS_GRADED) {
                    if (isRefiningLod) {
                        val pct = (lodProgress * AppConstants.INTENSITY_PERCENT_MULTIPLIER).roundToInt().coerceIn(0, 100)
                        SzlPillBadge(
                            text = stringResource(R.string.studio_live_lod_refining_pct, pct),
                            style = SzlPillStyle.SLOT_A_CYAN,
                            leadingIcon = MaterialTheme.icons.actionRefresh,
                            enforceMinTouchTarget = false,
                            useMonoFont = true,
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(AppDimens.SpacingStandard)
                        )
                        LodLadderBadge(
                            currentTier = currentLodTier,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(AppDimens.SpacingStandard)
                        )
                    } else if (showDeveloperTelemetry && !showHeaderBar && isCacheHit) {
                        SzlPillBadge(
                            text = stringResource(R.string.studio_live_cache_hd_badge, cacheUsedMb, cacheMaxMb),
                            style = SzlPillStyle.SUCCESS_OUTLINE,
                            leadingIcon = MaterialTheme.icons.statusSpeed,
                            enforceMinTouchTarget = false,
                            useMonoFont = true,
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(AppDimens.SpacingStandard)
                        )
                        SzlPillBadge(
                            text = stringResource(R.string.studio_live_gpu_fps_badge),
                            style = SzlPillStyle.PRIMARY_CONTAINER,
                            enforceMinTouchTarget = false,
                            useMonoFont = true,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(AppDimens.SpacingStandard)
                        )
                    } else {
                        SzlPillBadge(
                            text = stringResource(R.string.studio_live_badge_before),
                            style = SzlPillStyle.INACTIVE,
                            enforceMinTouchTarget = false,
                            useMonoFont = true,
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(AppDimens.SpacingStandard)
                        )

                        val afterText = if (showDeveloperTelemetry && !showHeaderBar && executionTimeMs != null) {
                            if (currentLodTier == LodTier.LOD_2_HD) {
                                stringResource(R.string.studio_live_badge_hd_ms, executionTimeMs)
                            } else {
                                stringResource(R.string.studio_live_badge_after_ms, executionTimeMs)
                            }
                        } else {
                            stringResource(R.string.studio_live_badge_after)
                        }
                        SzlPillBadge(
                            text = afterText,
                            style = SzlPillStyle.PRIMARY_CONTAINER,
                            enforceMinTouchTarget = false,
                            useMonoFont = true,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(AppDimens.SpacingStandard)
                        )
                    }

                    if (hasFaceDetected) {
                        SzlPillBadge(
                            text = stringResource(R.string.studio_live_face_detected_badge),
                            style = SzlPillStyle.SUCCESS_OUTLINE,
                            leadingIcon = MaterialTheme.icons.statusFace,
                            enforceMinTouchTarget = false,
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(AppDimens.SpacingStandard)
                        )
                    }
                } else {
                    // LUT A (Cyan) vs LUT B (Amber) badges + Keep A / Keep B pills
                    SzlPillBadge(
                        text = slotALabel ?: stringResource(R.string.studio_live_badge_before),
                        style = SzlPillStyle.SLOT_A_CYAN,
                        enforceMinTouchTarget = false,
                        useMonoFont = true,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(AppDimens.SpacingLarge)
                    )
                    SzlPillBadge(
                        text = slotBLabel ?: stringResource(R.string.studio_live_badge_after),
                        style = SzlPillStyle.PRIMARY_CONTAINER,
                        enforceMinTouchTarget = false,
                        useMonoFont = true,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(AppDimens.SpacingLarge)
                    )

                    if (onKeepSlotA != null && onKeepSlotB != null) {
                        Row(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .padding(horizontal = AppDimens.SpacingStandard, vertical = AppDimens.SpacingLarge),
                            horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingMedium)
                        ) {
                            OutlinedButton(
                                onClick = onKeepSlotA,
                                shape = RoundedCornerShape(AppDimens.CornerRadiusPill),
                                border = BorderStroke(AppDimens.BorderMedium, MaterialTheme.szlColors.slotAAccent),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = MaterialTheme.colorScheme.background,
                                    contentColor = MaterialTheme.szlColors.slotAAccent
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = AppDimens.MinInteractiveTarget)
                            ) {
                                Icon(
                                    imageVector = MaterialTheme.icons.statusCheck,
                                    contentDescription = null,
                                    modifier = Modifier.size(AppDimens.IconMicro)
                                )
                                Spacer(modifier = Modifier.width(AppDimens.SpacingExtraSmall))
                                Text(
                                    text = stringResource(R.string.studio_live_ab_keep_a),
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Button(
                                onClick = onKeepSlotB,
                                shape = RoundedCornerShape(AppDimens.CornerRadiusPill),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = AppDimens.MinInteractiveTarget)
                            ) {
                                Icon(
                                    imageVector = MaterialTheme.icons.statusCheck,
                                    contentDescription = null,
                                    modifier = Modifier.size(AppDimens.IconMicro)
                                )
                                Spacer(modifier = Modifier.width(AppDimens.SpacingExtraSmall))
                                Text(
                                    text = stringResource(R.string.studio_live_ab_keep_b),
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                if (isRefiningLod) {
                    val animProgress by animateFloatAsState(
                        targetValue = lodProgress.coerceIn(0f, 1f),
                        animationSpec = tween(durationMillis = 120),
                        label = "lod_bar_progress" // GUARD_ALLOW
                    )
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .fillMaxWidth()
                            .height(AppDimens.LodProgressBarHeight)
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(animProgress)
                                .background(MaterialTheme.colorScheme.primary)
                        )
                    }
                }

                if (!loadingToastMessage.isNullOrBlank()) {
                    val bottomPad = if (comparisonMode == ComparisonMode.LUT_A_VS_LUT_B && onKeepSlotA != null) {
                        AppDimens.MinTouchTarget + AppDimens.SpacingHuge
                    } else {
                        AppDimens.SpacingLarge
                    }
                    Surface(
                        shape = RoundedCornerShape(AppDimens.CornerRadiusPill),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(AppDimens.BorderThin, MaterialTheme.colorScheme.primary),
                        shadowElevation = AppDimens.ElevationLow,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(horizontal = AppDimens.SpacingStandard, vertical = bottomPad)
                    ) {
                        Row(
                            modifier = Modifier.padding(
                                horizontal = AppDimens.SpacingLarge,
                                vertical = AppDimens.SpacingSmall
                            ),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingMedium)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(AppDimens.IconMicro),
                                strokeWidth = AppDimens.BorderThick,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = loadingToastMessage,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            } else {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = stringResource(R.string.comparison_no_images),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (!fillAvailableHeight) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(AppDimens.DoubleViewDividerHeight)
                        .pointerInput(Unit) {
                            detectVerticalDragGestures { change, dragAmount ->
                                change.consume()
                                val delta = with(density) { dragAmount.toDp() }
                                comparisonHeight = (comparisonHeight + delta).coerceIn(
                                    AppDimens.DoubleViewMinResizeHeight,
                                    AppDimens.DoubleViewMaxResizeHeight
                                )
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .width(AppDimens.DoubleViewHandleWidth)
                            .height(AppDimens.DoubleViewHandleHeight)
                            .clip(RoundedCornerShape(AppDimens.CornerRadiusPill))
                            .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f))
                    )
                }
            }
        }
    }
}

@Composable
private fun GpuBlendedImage(
    sourceBitmap: Bitmap?,
    transferredBitmap: Bitmap?,
    intensity: Float,
    zoomScale: Float,
    panOffset: Offset,
    contentDescription: String,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier.fillMaxSize()) {
        if (sourceBitmap != null && !sourceBitmap.isRecycled) {
            val sourceImageBitmap = remember(sourceBitmap) { sourceBitmap.asImageBitmap() }
            Image(
                bitmap = sourceImageBitmap,
                contentDescription = contentDescription,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = zoomScale
                        scaleY = zoomScale
                        translationX = panOffset.x
                        translationY = panOffset.y
                    },
                contentScale = ContentScale.Fit
            )
        }
        if (transferredBitmap != null && !transferredBitmap.isRecycled && transferredBitmap !== sourceBitmap) {
            val transferredImageBitmap = remember(transferredBitmap) { transferredBitmap.asImageBitmap() }
            Image(
                bitmap = transferredImageBitmap,
                contentDescription = contentDescription,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        alpha = intensity.coerceIn(0f, 1f)
                        scaleX = zoomScale
                        scaleY = zoomScale
                        translationX = panOffset.x
                        translationY = panOffset.y
                    },
                contentScale = ContentScale.Fit
            )
        }
    }
}

@Composable
private fun LodLadderBadge(
    currentTier: LodTier,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(AppDimens.CornerRadiusPill),
        color = MaterialTheme.colorScheme.background,
        border = BorderStroke(AppDimens.BorderThin, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(
                horizontal = AppDimens.SpacingMedium,
                vertical = AppDimens.SpacingExtraSmall
            ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingExtraSmall)
        ) {
            LodLadderStep(
                label = stringResource(R.string.studio_live_lod_tier_384),
                isCompleted = currentTier != LodTier.LOD_0_FAST,
                isActive = currentTier == LodTier.LOD_0_FAST
            )
            LodLadderStep(
                label = stringResource(R.string.studio_live_lod_tier_1k),
                isCompleted = currentTier == LodTier.LOD_2_HD,
                isActive = currentTier == LodTier.LOD_1_MEDIUM
            )
            LodLadderStep(
                label = if (currentTier == LodTier.LOD_2_HD) {
                    stringResource(R.string.studio_live_lod_tier_2k_active)
                } else {
                    stringResource(R.string.studio_live_lod_tier_2k)
                },
                isCompleted = false,
                isActive = currentTier == LodTier.LOD_2_HD
            )
        }
    }
}

@Composable
private fun LodLadderStep(
    label: String,
    isCompleted: Boolean,
    isActive: Boolean
) {
    val contentColor = when {
        isCompleted -> MaterialTheme.szlColors.success
        isActive -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingMicro)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
            color = contentColor,
            maxLines = 1
        )
        if (isCompleted) {
            Icon(
                imageVector = MaterialTheme.icons.statusCheck,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(AppDimens.IconMicro)
            )
        }
    }
}
