package com.stealzalut.mobile.ui.screens.studio

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import com.stealzalut.mobile.R
import com.stealzalut.mobile.core.AppConstants
import com.stealzalut.mobile.core.AppDimens
import com.stealzalut.mobile.data.cache.RecentSourcePhoto
import com.stealzalut.mobile.data.model.ColorimetryPreset
import com.stealzalut.mobile.ui.components.PresetThumbnailImage
import com.stealzalut.mobile.ui.theme.icons
import com.stealzalut.mobile.ui.theme.szlColors

/**
 * Editorial Studio V6/V7 Landing Hub (Figma 24:163 + 26:329):
 * - Header: Brand + Guide pill.
 * - Hero Card: New project with 2 equal buttons (Open Photo & RAW / DNG).
 * - Recent photos horizontal row (1 tap opens directly in Studio, discrete remove + clear).
 * - Saved presets 2-column grid with real image thumbnails.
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

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = AppDimens.SpacingSpacious, vertical = AppDimens.SpacingMedium),
        verticalArrangement = Arrangement.spacedBy(AppDimens.SpacingLarge)
    ) {
        // --- Header ---
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(AppDimens.SpacingMicro)) {
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = stringResource(R.string.studio_landing_brand_subtitle),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Surface(
                onClick = onOpenGuide,
                shape = RoundedCornerShape(AppDimens.CornerRadiusPill),
                color = MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(
                    AppDimens.BorderThin,
                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = AppConstants.OPACITY_BORDER_SUBTLE)
                )
            ) {
                Text(
                    text = stringResource(R.string.studio_landing_guide_btn),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.padding(
                        horizontal = AppDimens.SpacingLarge,
                        vertical = AppDimens.SpacingSmall
                    )
                )
            }
        }

        // --- Hero Card ---
        Surface(
            shape = RoundedCornerShape(AppDimens.CornerRadiusLarge),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(
                AppDimens.BorderThin,
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = AppConstants.OPACITY_BORDER_SUBTLE)
            ),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(AppDimens.SpacingSpacious),
                verticalArrangement = Arrangement.spacedBy(AppDimens.SpacingStandard)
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
        }

        // --- Recent Photos ---
        if (recentPhotos.isNotEmpty()) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(AppDimens.SpacingMedium)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.recent_photos_landing_header),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingMedium),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.studio_landing_recent_count, recentPhotos.size),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = stringResource(R.string.recent_photos_btn_clear),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .clip(RoundedCornerShape(AppDimens.CornerRadiusSmall))
                                .clickable(role = Role.Button, onClick = onClearRecentPhotos)
                                .padding(horizontal = AppDimens.SpacingExtraSmall, vertical = AppDimens.SpacingMicro)
                        )
                    }
                }

                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingNormal),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(recentPhotos, key = { "landing_recent_${it.id}" }) { photo ->
                        val thumb = recentThumbnails[photo.id]
                        Column(
                            modifier = Modifier
                                .width(AppDimens.RecentThumbSize)
                                .clip(RoundedCornerShape(AppDimens.CornerRadiusNormal))
                                .clickable(role = Role.Button) { onRecentPhotoSelected(photo) },
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(AppDimens.SpacingExtraSmall)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(AppDimens.RecentThumbSize)
                                    .clip(RoundedCornerShape(AppDimens.CornerRadiusNormal))
                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                                    .border(
                                        width = AppDimens.BorderThin,
                                        color = MaterialTheme.colorScheme.outlineVariant,
                                        shape = RoundedCornerShape(AppDimens.CornerRadiusNormal)
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                if (thumb != null && !thumb.isRecycled) {
                                    Image(
                                        bitmap = thumb.asImageBitmap(),
                                        contentDescription = photo.displayName,
                                        modifier = Modifier.fillMaxSize(),
                                        contentScale = ContentScale.Crop
                                    )
                                } else {
                                    Icon(
                                        imageVector = MaterialTheme.icons.actionAddPhoto,
                                        contentDescription = photo.displayName,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(AppDimens.IconNormal)
                                    )
                                }

                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(AppDimens.SpacingMicro)
                                        .size(AppDimens.RecentDeleteBadgeSize)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.szlColors.overlayOnImage)
                                        .clickable(role = Role.Button) { onRemoveRecentPhoto(photo.id) },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = MaterialTheme.icons.actionClose,
                                        contentDescription = stringResource(R.string.recent_photos_remove_cd),
                                        tint = MaterialTheme.szlColors.onOverlayOnImage,
                                        modifier = Modifier.size(AppDimens.RecentDeleteIconSize)
                                    )
                                }
                            }
                            Text(
                                text = photo.displayName,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        // --- Saved Presets 2-Column Grid ---
        if (savedPresets.isNotEmpty()) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(AppDimens.SpacingMedium)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.studio_landing_my_presets),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = stringResource(R.string.studio_landing_see_all),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(AppDimens.CornerRadiusSmall))
                            .clickable(role = Role.Button, onClick = onOpenProfile)
                            .padding(horizontal = AppDimens.SpacingExtraSmall, vertical = AppDimens.SpacingMicro)
                    )
                }

                val rows = savedPresets.take(4).chunked(2)
                Column(verticalArrangement = Arrangement.spacedBy(AppDimens.SpacingMedium)) {
                    rows.forEach { pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingMedium)
                        ) {
                            pair.forEach { preset ->
                                LandingPresetCard(
                                    preset = preset,
                                    onClick = { onPresetSelected(preset) },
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

@Composable
private fun LandingPresetCard(
    preset: ColorimetryPreset,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(AppDimens.CornerRadiusCard),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            AppDimens.BorderThin,
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = AppConstants.OPACITY_BORDER_SUBTLE)
        ),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(AppDimens.SpacingSmall),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingSmall)
        ) {
            PresetThumbnailImage(
                thumbnailPath = preset.thumbnailPath,
                referenceImagePath = preset.referenceImagePath,
                paletteHexes = preset.paletteHexes,
                contentDescription = preset.name,
                modifier = Modifier
                    .size(AppDimens.MiniPhotoThumbSize)
                    .clip(RoundedCornerShape(AppDimens.CornerRadiusSmall))
            )

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(AppDimens.SpacingMicro)
            ) {
                Text(
                    text = preset.name,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = stringResource(
                        R.string.studio_landing_preset_meta,
                        preset.lutSize.size,
                        stringResource(preset.method.displayNameRes)
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
