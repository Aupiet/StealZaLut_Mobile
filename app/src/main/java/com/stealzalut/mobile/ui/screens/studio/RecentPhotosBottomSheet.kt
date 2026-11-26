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
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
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
import com.stealzalut.mobile.core.AppDimens
import com.stealzalut.mobile.data.cache.RecentSourcePhoto
import com.stealzalut.mobile.ui.components.SzlPillBadge
import com.stealzalut.mobile.ui.components.SzlPillStyle
import com.stealzalut.mobile.ui.theme.icons
import com.stealzalut.mobile.ui.theme.szlColors

/**
 * In-Studio Photo A Switcher Sheet matching Figma V4 (`21:320` top) + V7 manual removal & clear:
 * Switch between up to 10 cached recent source photos in 1 tap without leaving StudioLive,
 * preserving the active LUT when `keepActiveLut` is enabled, or pick a new Gallery / RAW photo.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecentPhotosBottomSheet(
    recentPhotos: List<RecentSourcePhoto>,
    recentThumbnails: Map<String, Bitmap>,
    currentSourceId: String,
    keepActiveLut: Boolean,
    onToggleKeepActiveLut: () -> Unit,
    onSelectRecentPhoto: (RecentSourcePhoto) -> Unit,
    onPickNewGalleryPhoto: (Uri) -> Unit,
    onPickNewRawPhoto: (Uri) -> Unit,
    onDismiss: () -> Unit,
    onRemoveRecentPhoto: (String) -> Unit = {},
    onClearRecentPhotos: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            onDismiss()
            onPickNewGalleryPhoto(uri)
        }
    }
    val rawLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            onDismiss()
            onPickNewRawPhoto(uri)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        dragHandle = null,
        modifier = modifier
    ) {
        RecentPhotosSheetContent(
            recentPhotos = recentPhotos,
            recentThumbnails = recentThumbnails,
            currentSourceId = currentSourceId,
            keepActiveLut = keepActiveLut,
            onToggleKeepActiveLut = onToggleKeepActiveLut,
            onSelectRecentPhoto = { photo ->
                onDismiss()
                onSelectRecentPhoto(photo)
            },
            onOpenGallery = {
                galleryLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
            },
            onOpenRaw = { rawLauncher.launch("*/*") }, // GUARD_ALLOW
            onDismiss = onDismiss,
            onRemoveRecentPhoto = onRemoveRecentPhoto,
            onClearRecentPhotos = onClearRecentPhotos
        )
    }
}

@Composable
fun RecentPhotosSheetContent(
    recentPhotos: List<RecentSourcePhoto>,
    recentThumbnails: Map<String, Bitmap>,
    currentSourceId: String,
    keepActiveLut: Boolean,
    onToggleKeepActiveLut: () -> Unit,
    onSelectRecentPhoto: (RecentSourcePhoto) -> Unit,
    onOpenGallery: () -> Unit,
    onOpenRaw: () -> Unit,
    onDismiss: () -> Unit,
    onRemoveRecentPhoto: (String) -> Unit = {},
    onClearRecentPhotos: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(AppDimens.SpacingSpacious),
        verticalArrangement = Arrangement.spacedBy(AppDimens.SpacingLarge)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingSmall),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.recent_photos_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (recentPhotos.isNotEmpty()) {
                SzlPillBadge(
                    text = stringResource(R.string.recent_photos_btn_clear),
                    style = SzlPillStyle.INACTIVE,
                    enforceMinTouchTarget = false,
                    onClick = onClearRecentPhotos
                )
            }
            IconButton(
                onClick = onDismiss,
                modifier = Modifier.size(AppDimens.MinInteractiveTarget)
            ) {
                Icon(
                    imageVector = MaterialTheme.icons.actionClose,
                    contentDescription = stringResource(R.string.common_cancel),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Surface(
            shape = RoundedCornerShape(AppDimens.CornerRadiusNormal),
            color = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(AppDimens.CornerRadiusNormal))
                .clickable(role = Role.Switch, onClick = onToggleKeepActiveLut)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = AppDimens.SpacingLarge, vertical = AppDimens.SpacingMedium),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.recent_photos_keep_lut),
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                SzlPillBadge(
                    text = if (keepActiveLut) {
                        stringResource(R.string.recent_photos_toggle_on)
                    } else {
                        stringResource(R.string.recent_photos_toggle_off)
                    },
                    style = if (keepActiveLut) SzlPillStyle.ACTIVE_PRIMARY else SzlPillStyle.INACTIVE,
                    leadingIcon = if (keepActiveLut) MaterialTheme.icons.statusCheck else null,
                    enforceMinTouchTarget = false,
                    onClick = onToggleKeepActiveLut
                )
            }
        }

        if (recentPhotos.isNotEmpty()) {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingNormal),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(recentPhotos, key = { "recent_${it.id}" }) { photo ->
                    val isCurrent = photo.id == currentSourceId ||
                        photo.sourceUriString == currentSourceId ||
                        photo.cachedSourcePath == currentSourceId
                    val thumb = recentThumbnails[photo.id]
                    Column(
                        modifier = Modifier
                            .width(AppDimens.FilmstripItemWidth)
                            .height(AppDimens.FilmstripItemHeight)
                            .clip(RoundedCornerShape(AppDimens.CornerRadiusNormal))
                            .clickable(role = Role.Button) { onSelectRecentPhoto(photo) },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(AppDimens.SpacingExtraSmall)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(AppDimens.RecentThumbSize)
                                .clip(RoundedCornerShape(AppDimens.CornerRadiusNormal))
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .border(
                                    width = if (isCurrent) AppDimens.BorderThick else AppDimens.BorderThin,
                                    color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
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
                            text = if (isCurrent) stringResource(R.string.recent_photos_current_label) else photo.displayName,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                            color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingMedium)
        ) {
            Button(
                onClick = onOpenGallery,
                shape = RoundedCornerShape(AppDimens.CornerRadiusNormal),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = AppDimens.MinInteractiveTarget)
            ) {
                Text(
                    text = stringResource(R.string.recent_photos_btn_gallery),
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            OutlinedButton(
                onClick = onOpenRaw,
                shape = RoundedCornerShape(AppDimens.CornerRadiusNormal),
                border = BorderStroke(AppDimens.BorderThin, MaterialTheme.colorScheme.outline),
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = AppDimens.MinInteractiveTarget)
            ) {
                Text(
                    text = stringResource(R.string.recent_photos_btn_raw),
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
