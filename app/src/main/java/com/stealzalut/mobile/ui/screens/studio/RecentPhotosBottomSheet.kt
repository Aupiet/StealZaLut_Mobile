package com.stealzalut.mobile.ui.screens.studio

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import com.stealzalut.mobile.R
import com.stealzalut.mobile.core.AppDimens
import com.stealzalut.mobile.data.cache.RecentSourcePhoto
import com.stealzalut.mobile.ui.components.SzlActionRow
import com.stealzalut.mobile.ui.components.SzlBottomSheetContainer
import com.stealzalut.mobile.ui.components.SzlHeaderPillButton
import com.stealzalut.mobile.ui.components.SzlRecentPhotosStrip

/**
 * In-Studio Photo A Switcher Sheet matching Figma V4 (`21:320` top) + V7 manual removal & clear:
 * Switch between up to 10 cached recent source photos in 1 tap without leaving StudioLive,
 * preserving the active LUT when `keepActiveLut` is enabled, or pick a new Gallery / RAW photo.
 */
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

    SzlBottomSheetContainer(
        title = stringResource(R.string.recent_photos_title),
        onDismiss = onDismiss,
        showClosePill = true,
        headerTrailing = if (recentPhotos.isNotEmpty()) {
            {
                SzlHeaderPillButton(
                    label = stringResource(R.string.recent_photos_btn_clear),
                    onClick = onClearRecentPhotos
                )
            }
        } else {
            null
        },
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
            onClearRecentPhotos = onClearRecentPhotos,
            showHeader = false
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
    modifier: Modifier = Modifier,
    showHeader: Boolean = true
) {
    val contentModifier = if (showHeader) {
        modifier
            .fillMaxWidth()
            .padding(AppDimens.SpacingSpacious)
    } else {
        modifier.fillMaxWidth()
    }

    Column(
        modifier = contentModifier,
        verticalArrangement = Arrangement.spacedBy(AppDimens.SpacingLarge)
    ) {
        if (showHeader) {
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
                    SzlHeaderPillButton(
                        label = stringResource(R.string.recent_photos_btn_clear),
                        onClick = onClearRecentPhotos
                    )
                }
                SzlHeaderPillButton(
                    label = stringResource(R.string.carousel_close),
                    onClick = onDismiss,
                    borderColor = null
                )
            }
        }

        SzlActionRow(
            title = stringResource(R.string.recent_photos_keep_lut),
            valueBadge = stringResource(
                if (keepActiveLut) R.string.recent_photos_toggle_on else R.string.recent_photos_toggle_off
            ),
            valueBadgeHighlighted = keepActiveLut,
            selected = keepActiveLut,
            onClick = onToggleKeepActiveLut
        )

        if (recentPhotos.isNotEmpty()) {
            SzlRecentPhotosStrip(
                recentPhotos = recentPhotos,
                onSelectPhoto = onSelectRecentPhoto,
                currentSourceId = currentSourceId,
                currentLabel = stringResource(R.string.recent_photos_current_label),
                onRemovePhoto = onRemoveRecentPhoto,
                thumbSize = AppDimens.RecentThumbSize,
                previewBitmaps = recentThumbnails
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingMedium)
        ) {
            Button(
                onClick = onOpenGallery,
                shape = RoundedCornerShape(AppDimens.CornerRadiusCard),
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
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
            OutlinedButton(
                onClick = onOpenRaw,
                shape = RoundedCornerShape(AppDimens.CornerRadiusCard),
                border = BorderStroke(AppDimens.BorderThin, MaterialTheme.colorScheme.outlineVariant),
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
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
