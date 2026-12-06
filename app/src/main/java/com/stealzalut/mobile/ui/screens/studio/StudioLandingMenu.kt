package com.stealzalut.mobile.ui.screens.studio

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import com.stealzalut.mobile.R
import com.stealzalut.mobile.core.AppConstants
import com.stealzalut.mobile.core.AppDimens
import com.stealzalut.mobile.data.cache.RecentSourcePhoto
import com.stealzalut.mobile.data.model.ColorimetryPreset
import com.stealzalut.mobile.ui.components.SzlBlockCard
import com.stealzalut.mobile.ui.components.SzlBlockHeader
import com.stealzalut.mobile.ui.components.SzlHeaderPillButton
import com.stealzalut.mobile.ui.components.SzlMediaCard
import com.stealzalut.mobile.ui.components.SzlRecentPhotosStrip
import com.stealzalut.mobile.ui.components.SzlScreenTopBar
import com.stealzalut.mobile.ui.theme.icons

/**
 * Editorial Studio V6/V7 Landing Hub (Figma 24:163 + 26:329):
 * - Header: Brand + Guide pill via [SzlScreenTopBar] + [SzlHeaderPillButton].
 * - Hero Card: New project via [SzlBlockCard] with 2 equal buttons (Open Photo & RAW / DNG).
 * - Recent photos horizontal row via [SzlRecentPhotosStrip] (1 tap opens directly, discrete remove + clear).
 * - Saved presets 2-column grid via [SzlMediaCard] with LRU-cached image thumbnails.
 */
@Composable
fun StudioLandingMenu(
    onImageSelected: (Uri) -> Unit,
    savedPresets: List<ColorimetryPreset> = emptyList(),
    recentPhotos: List<RecentSourcePhoto> = emptyList(),
    recentThumbnails: Map<String, Bitmap> = emptyMap(),
    onRecentPhotoSelected: (RecentSourcePhoto) -> Unit = {},
    onRemoveRecentPhoto: (String) -> Unit = {},
    onClearRecentPhotos: () -> Unit = {},
    onPresetSelected: (ColorimetryPreset) -> Unit = {},
    onOpenGuide: () -> Unit = {},
    onOpenProfile: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) onImageSelected(uri)
    }

    val rawPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) onImageSelected(uri)
    }

    val scrollState = rememberScrollState()
    val isScrolled by remember { derivedStateOf { scrollState.canScrollBackward } }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // --- Pinned Header ---
        SzlScreenTopBar(
            title = stringResource(R.string.app_name),
            subtitle = stringResource(R.string.studio_landing_brand_subtitle),
            showBottomDivider = isScrolled,
            modifier = Modifier.padding(
                horizontal = AppDimens.SpacingSpacious,
                vertical = AppDimens.SpacingMedium
            ),
            trailingAction = {
                SzlHeaderPillButton(
                    label = stringResource(R.string.studio_landing_guide_btn),
                    onClick = onOpenGuide
                )
            }
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(scrollState)
                .padding(
                    start = AppDimens.SpacingSpacious,
                    end = AppDimens.SpacingSpacious,
                    top = AppDimens.SpacingMedium,
                    bottom = AppDimens.SpacingMassive
                ),
            verticalArrangement = Arrangement.spacedBy(AppDimens.SpacingLarge)
        ) {
            // --- Hero Card ---
        SzlBlockCard(
            borderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = AppConstants.OPACITY_BORDER_SUBTLE),
            contentPadding = AppDimens.SpacingSpacious,
            contentSpacing = AppDimens.SpacingStandard
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingMedium)
            ) {
                Surface(
                    shape = RoundedCornerShape(AppDimens.CornerRadiusCard),
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                    modifier = Modifier.size(AppDimens.MiniPhotoThumbSize)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = MaterialTheme.icons.toolEffects,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(AppDimens.IconMedium)
                        )
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(AppDimens.SpacingMicro)) {
                    Text(
                        text = stringResource(R.string.studio_landing_new_project),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = stringResource(R.string.studio_landing_hero_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingMedium)
            ) {
                Button(
                    onClick = {
                        photoPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = AppDimens.ButtonHeightStandard),
                    shape = RoundedCornerShape(AppDimens.CornerRadiusCard),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    )
                ) {
                    Icon(
                        imageVector = MaterialTheme.icons.actionAddPhoto,
                        contentDescription = null,
                        modifier = Modifier.size(AppDimens.IconSmall)
                    )
                    Spacer(modifier = Modifier.width(AppDimens.SpacingExtraSmall))
                    Text(
                        text = stringResource(R.string.studio_landing_btn_open_photo),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                OutlinedButton(
                    onClick = { rawPickerLauncher.launch("*/*") }, // GUARD_ALLOW
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = AppDimens.ButtonHeightStandard),
                    shape = RoundedCornerShape(AppDimens.CornerRadiusCard),
                    border = BorderStroke(
                        AppDimens.BorderThin,
                        MaterialTheme.colorScheme.outlineVariant
                    )
                ) {
                    Icon(
                        imageVector = MaterialTheme.icons.actionImport,
                        contentDescription = null,
                        modifier = Modifier.size(AppDimens.IconSmall)
                    )
                    Spacer(modifier = Modifier.width(AppDimens.SpacingExtraSmall))
                    Text(
                        text = stringResource(R.string.studio_landing_btn_raw),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        // --- Recent Photos ---
        if (recentPhotos.isNotEmpty()) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(AppDimens.SpacingMedium)
            ) {
                SzlBlockHeader(
                    title = stringResource(R.string.recent_photos_landing_header),
                    trailing = {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingMedium),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(R.string.studio_landing_recent_count, recentPhotos.size),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                softWrap = false
                            )
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .defaultMinSize(
                                        minWidth = AppDimens.MinInteractiveTarget,
                                        minHeight = AppDimens.MinInteractiveTarget
                                    )
                                    .clip(RoundedCornerShape(AppDimens.CornerRadiusSmall))
                                    .clickable(role = Role.Button) {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        onClearRecentPhotos()
                                    }
                                    .padding(horizontal = AppDimens.SpacingExtraSmall)
                            ) {
                                Text(
                                    text = stringResource(R.string.recent_photos_btn_clear),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                )

                SzlRecentPhotosStrip(
                    recentPhotos = recentPhotos,
                    onSelectPhoto = onRecentPhotoSelected,
                    onRemovePhoto = onRemoveRecentPhoto,
                    thumbSize = AppDimens.RecentThumbSize,
                    previewBitmaps = recentThumbnails
                )
            }
        }

        // --- Saved Presets 2-Column Grid ---
        if (savedPresets.isNotEmpty()) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(AppDimens.SpacingMedium)
            ) {
                SzlBlockHeader(
                    title = stringResource(R.string.studio_landing_my_presets),
                    trailing = {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .defaultMinSize(
                                    minWidth = AppDimens.MinInteractiveTarget,
                                    minHeight = AppDimens.MinInteractiveTarget
                                )
                                .clip(RoundedCornerShape(AppDimens.CornerRadiusSmall))
                                .clickable(role = Role.Button, onClick = onOpenProfile)
                                .padding(horizontal = AppDimens.SpacingExtraSmall)
                        ) {
                            Text(
                                text = stringResource(R.string.studio_landing_see_all),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                )

                val rows = savedPresets.take(4).chunked(2)
                Column(verticalArrangement = Arrangement.spacedBy(AppDimens.SpacingMedium)) {
                    rows.forEach { pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingMedium)
                        ) {
                            pair.forEach { preset ->
                                SzlMediaCard(
                                    title = preset.name,
                                    thumbnailPath = preset.thumbnailPath,
                                    referenceImagePath = preset.referenceImagePath,
                                    paletteHexes = preset.paletteHexes,
                                    topBadge = stringResource(R.string.studio_lut_grid_cube_short, preset.lutSize.size),
                                    subtitle = stringResource(preset.method.displayNameRes),
                                    swatches = preset.paletteHexes.take(4),
                                    thumbnailHeight = AppDimens.EditorProjectThumbHeight,
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onPresetSelected(preset)
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            if (pair.size == 1) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }
        }
    }
}
