package com.stealzalut.mobile.ui.screens

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import com.stealzalut.mobile.R
import com.stealzalut.mobile.core.AppConstants
import com.stealzalut.mobile.core.AppDimens
import com.stealzalut.mobile.core.image.SampledBitmapLoader
import com.stealzalut.mobile.data.cache.RecentSourcePhoto
import com.stealzalut.mobile.data.model.ColorimetryPreset
import com.stealzalut.mobile.data.model.SavedGradedImage
import com.stealzalut.mobile.ui.components.PresetThumbnailImage
import com.stealzalut.mobile.ui.components.SzlEmptyState
import com.stealzalut.mobile.ui.navigation.AppDestination
import com.stealzalut.mobile.ui.screens.profile.ProfilePhotoCarouselDialog
import com.stealzalut.mobile.ui.theme.LocalFontSpec
import com.stealzalut.mobile.ui.theme.icons
import com.stealzalut.mobile.ui.theme.szlColors
import com.stealzalut.mobile.ui.viewmodel.StealZaLutViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Instagram-style Creator Profile & Portfolio (Figma V7 `26:171`):
 * - Creator header with `SZL` monogram + tabular counters (`Photos`, `Presets`, `Cache`) + `+ .cube`.
 * - 3 tabs: `Galerie` (3x3 edge-to-edge 360px grid -> opens `ProfilePhotoCarouselDialog`),
 *   `Presets` (2-column grid with real reference thumbnails), `Récents` (3-column grid with remove & clear).
 */
@Composable
fun ProfileScreen(
    viewModel: StealZaLutViewModel,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsState()
    val context: Context = LocalContext.current
    val shareChooserTitle = stringResource(R.string.detail_btn_share)
    var carouselInitialIndex by remember { mutableStateOf<Int?>(null) }
    var recentsVersion by remember { mutableIntStateOf(0) }

    LaunchedEffect(Unit) {
        viewModel.loadSavedImages()
        viewModel.loadSavedPresets()
        viewModel.refreshCacheSize()
        recentsVersion++
    }

    val recentPhotos = remember(recentsVersion, uiState.recentCacheSizeMb) {
        viewModel.listRecentSourcePhotos()
    }
    val recentThumbnails = remember(recentPhotos) {
        buildMap {
            recentPhotos.forEach { photo ->
                viewModel.loadRecentThumbnail(photo)?.let { put(photo.id, it) }
            }
        }
    }

    val importCubeLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            viewModel.importCubeAsPresetFromUri(uri)
        }
    }

    carouselInitialIndex?.let { initialIdx ->
        ProfilePhotoCarouselDialog(
            images = uiState.savedImages,
            initialIndex = initialIdx,
            onDismiss = { carouselInitialIndex = null },
            onShare = { image ->
                val intent = viewModel.createShareImageIntent(image.filePath)
                context.startActivity(Intent.createChooser(intent, shareChooserTitle))
            },
            onOpenInEditor = { image ->
                carouselInitialIndex = null
                viewModel.openSavedImageInEditor(image)
            },
            onExportCube = { image ->
                viewModel.shareCubeForSavedImage(context, image)
            },
            onDelete = { image ->
                val remaining = uiState.savedImages.size - 1
                viewModel.deleteSavedImage(image.id)
                if (remaining <= 0) {
                    carouselInitialIndex = null
                }
            }
        )
    }

    ProfileScreenContent(
        savedImages = uiState.savedImages,
        savedPresets = uiState.savedPresets,
        recentPhotos = recentPhotos,
        recentThumbnails = recentThumbnails,
        totalCacheMb = uiState.cacheSizeMb + uiState.recentCacheSizeMb,
        selectedTab = uiState.profileSelectedTab.coerceIn(0, 2),
        onSelectTab = viewModel::setProfileTab,
        onImportCubeClick = { importCubeLauncher.launch("*/*") }, // GUARD_ALLOW
        onPhotoClick = { index -> carouselInitialIndex = index },
        onExportPresetCube = { preset -> viewModel.exportAndShareCubeFromPreset(context, preset) },
        onDeletePreset = { id -> viewModel.deletePreset(id) },
        onOpenRecentPhoto = { photo -> viewModel.openRecentPhotoInStudio(photo) },
        onRemoveRecentPhoto = { id ->
            viewModel.removeRecentPhoto(id)
            recentsVersion++
        },
        onClearRecentPhotos = {
            viewModel.clearRecentPhotos()
            recentsVersion++
        },
        onNavigateToStudio = { viewModel.navigateTo(AppDestination.STUDIO) },
        modifier = modifier
    )
}

@Composable
fun ProfileScreenContent(
    savedImages: List<SavedGradedImage>,
    savedPresets: List<ColorimetryPreset>,
    recentPhotos: List<RecentSourcePhoto>,
    recentThumbnails: Map<String, Bitmap>,
    totalCacheMb: Double,
    selectedTab: Int,
    onSelectTab: (Int) -> Unit,
    onImportCubeClick: () -> Unit,
    onPhotoClick: (Int) -> Unit,
    onExportPresetCube: (ColorimetryPreset) -> Unit,
    onDeletePreset: (String) -> Unit,
    onOpenRecentPhoto: (RecentSourcePhoto) -> Unit,
    onRemoveRecentPhoto: (String) -> Unit,
    onClearRecentPhotos: () -> Unit,
    onNavigateToStudio: () -> Unit,
    photoCountOverride: Int? = null,
    presetCountOverride: Int? = null,
    previewImageBitmaps: Map<String, Bitmap> = emptyMap(),
    modifier: Modifier = Modifier
) {
    val titleFont = LocalFontSpec.current.title
    val monoFont = LocalFontSpec.current.mono

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
    ) {
        // --- Top Bar: Title + "+ .cube" pill ---
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppDimens.SpacingSpacious, vertical = AppDimens.SpacingMedium),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.nav_profile),
                style = MaterialTheme.typography.headlineSmall,
                fontFamily = titleFont,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Surface(
                onClick = onImportCubeClick,
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primary
            ) {
                Text(
                    text = stringResource(R.string.profile_import_cube_btn),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimary,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.padding(horizontal = AppDimens.SpacingLarge, vertical = AppDimens.SpacingSmall)
                )
            }
        }

        // --- Creator Instagram Header: Monogram Avatar + 3 Counters ---
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppDimens.SpacingSpacious, vertical = AppDimens.SpacingSmall),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingMedium)
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer,
                border = BorderStroke(AppDimens.BorderThick, MaterialTheme.colorScheme.primary),
                modifier = Modifier.size(AppDimens.ProfileAvatarSize)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = stringResource(R.string.profile_monogram),
                        style = MaterialTheme.typography.titleMedium,
                        fontFamily = titleFont,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            Row(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                ProfileStatColumn(
                    value = (photoCountOverride ?: savedImages.size).toString(),
                    label = stringResource(R.string.profile_stat_photos),
                    monoFont = monoFont,
                    modifier = Modifier.weight(1f)
                )
                ProfileStatColumn(
                    value = (presetCountOverride ?: savedPresets.size).toString(),
                    label = stringResource(R.string.profile_stat_presets),
                    monoFont = monoFont,
                    modifier = Modifier.weight(1f)
                )
                ProfileStatColumn(
                    value = stringResource(R.string.profile_cache_mb_fmt, totalCacheMb),
                    label = stringResource(R.string.profile_stat_cache),
                    monoFont = monoFont,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // --- 3 Pill Tabs (Galerie / Presets / Récents) ---
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppDimens.SpacingStandard, vertical = AppDimens.SpacingSmall),
            horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingSmall)
        ) {
            ProfileTabPill(
                label = stringResource(R.string.profile_tab_gallery_v7),
                selected = selectedTab == 0,
                onClick = { onSelectTab(0) },
                modifier = Modifier.weight(1f)
            )
            ProfileTabPill(
                label = stringResource(R.string.profile_tab_presets_v7),
                selected = selectedTab == 1,
                onClick = { onSelectTab(1) },
                modifier = Modifier.weight(1f)
            )
            ProfileTabPill(
                label = stringResource(R.string.profile_tab_recents_v7),
                selected = selectedTab == 2,
                onClick = { onSelectTab(2) },
                modifier = Modifier.weight(1f)
            )
        }

        // --- Tab Content ---
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .background(
                    if (selectedTab == 0) MaterialTheme.szlColors.photoDarkroom
                    else MaterialTheme.colorScheme.background
                )
        ) {
            when (selectedTab) {
                0 -> {
                    if (savedImages.isEmpty()) {
                        SzlEmptyState(
                            icon = MaterialTheme.icons.navProfile,
                            title = stringResource(R.string.profile_no_photos_title),
                            description = stringResource(R.string.profile_no_photos_desc),
                            actionLabel = stringResource(R.string.nav_studio),
                            onAction = onNavigateToStudio
                        )
                    } else {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(3),
                            horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingMicro),
                            verticalArrangement = Arrangement.spacedBy(AppDimens.SpacingMicro),
                            contentPadding = PaddingValues(bottom = AppDimens.ListBottomPadding),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            itemsIndexed(savedImages, key = { _, image -> "gal_${image.id}" }) { index, image ->
                                GallerySquareTile(
                                    image = image,
                                    previewBitmap = previewImageBitmaps[image.id],
                                    onClick = { onPhotoClick(index) }
                                )
                            }
                        }
                    }
                }

                1 -> {
                    if (savedPresets.isEmpty()) {
                        SzlEmptyState(
                            icon = MaterialTheme.icons.toolColorMixer,
                            title = stringResource(R.string.profile_no_themes_title),
                            description = stringResource(R.string.profile_no_themes_desc),
                            actionLabel = stringResource(R.string.nav_studio),
                            onAction = onNavigateToStudio
                        )
                    } else {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(2),
                            horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingMedium),
                            verticalArrangement = Arrangement.spacedBy(AppDimens.SpacingMedium),
                            contentPadding = PaddingValues(
                                start = AppDimens.SpacingSpacious,
                                end = AppDimens.SpacingSpacious,
                                top = AppDimens.SpacingSmall,
                                bottom = AppDimens.ListBottomPadding
                            ),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(savedPresets, key = { "preset_${it.id}" }) { preset ->
                                ProfilePresetGridCard(
                                    preset = preset,
                                    onExportCube = { onExportPresetCube(preset) },
                                    onDelete = { onDeletePreset(preset.id) }
                                )
                            }
                        }
                    }
                }

                else -> {
                    if (recentPhotos.isEmpty()) {
                        SzlEmptyState(
                            icon = MaterialTheme.icons.actionAddPhoto,
                            title = stringResource(R.string.profile_no_recents_title),
                            description = stringResource(R.string.profile_no_recents_desc),
                            actionLabel = stringResource(R.string.nav_studio),
                            onAction = onNavigateToStudio
                        )
                    } else {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = AppDimens.SpacingSpacious, vertical = AppDimens.SpacingSmall),
                            verticalArrangement = Arrangement.spacedBy(AppDimens.SpacingMedium)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = stringResource(R.string.studio_landing_recent_count, recentPhotos.size),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontFamily = monoFont,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = stringResource(R.string.recent_photos_btn_clear),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(AppDimens.CornerRadiusSmall))
                                        .clickable(role = Role.Button, onClick = onClearRecentPhotos)
                                        .padding(horizontal = AppDimens.SpacingSmall, vertical = AppDimens.SpacingMicro)
                                )
                            }

                            LazyVerticalGrid(
                                columns = GridCells.Fixed(3),
                                horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingMedium),
                                verticalArrangement = Arrangement.spacedBy(AppDimens.SpacingMedium),
                                contentPadding = PaddingValues(bottom = AppDimens.ListBottomPadding),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                items(recentPhotos, key = { "prof_recent_${it.id}" }) { photo ->
                                    RecentPhotoGridTile(
                                        photo = photo,
                                        thumbnail = recentThumbnails[photo.id],
                                        onClick = { onOpenRecentPhoto(photo) },
                                        onRemove = { onRemoveRecentPhoto(photo.id) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ProfileStatColumn(
    value: String,
    label: String,
    monoFont: androidx.compose.ui.text.font.FontFamily,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(AppDimens.SpacingMicro)
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall,
            fontFamily = monoFont,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun ProfileTabPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
        border = if (selected) null else BorderStroke(AppDimens.BorderThin, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.defaultMinSize(minHeight = AppDimens.PillHeightCompact)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppDimens.SpacingSmall, vertical = AppDimens.SpacingSmall),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun GallerySquareTile(
    image: SavedGradedImage,
    previewBitmap: Bitmap?,
    onClick: () -> Unit
) {
    val thumb by produceState<Bitmap?>(initialValue = previewBitmap, image.filePath, previewBitmap) {
        if (previewBitmap != null) {
            value = previewBitmap
            return@produceState
        }
        value = withContext(Dispatchers.IO) {
            SampledBitmapLoader.decodeFile(File(image.filePath), maxDimension = 360)
        }
    }

    Box(
        modifier = Modifier
            .aspectRatio(1f)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable(role = Role.Image, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        val activeBmp = thumb
        if (activeBmp != null && !activeBmp.isRecycled) {
            Image(
                bitmap = activeBmp.asImageBitmap(),
                contentDescription = image.themeName ?: stringResource(R.string.profile_default_look_name),
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            CircularProgressIndicator(
                modifier = Modifier.size(AppDimens.ProgressIndicatorSize),
                strokeWidth = AppDimens.BorderThick,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@Composable
private fun ProfilePresetGridCard(
    preset: ColorimetryPreset,
    onExportCube: () -> Unit,
    onDelete: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(AppDimens.CornerRadiusCard),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            AppDimens.BorderThin,
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = AppConstants.OPACITY_BORDER_SUBTLE)
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            PresetThumbnailImage(
                thumbnailPath = preset.thumbnailPath,
                referenceImagePath = preset.referenceImagePath,
                paletteHexes = preset.paletteHexes,
                contentDescription = preset.name,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(AppDimens.CatalogRecommendedImageHeight)
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(AppDimens.SpacingSmall),
                verticalArrangement = Arrangement.spacedBy(AppDimens.SpacingMicro)
            ) {
                Text(
                    text = preset.name,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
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
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onExportCube,
                        modifier = Modifier.size(AppDimens.ViewportButtonSize)
                    ) {
                        Icon(
                            imageVector = MaterialTheme.icons.actionExport,
                            contentDescription = stringResource(R.string.profile_btn_export_cube),
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(AppDimens.IconSmall)
                        )
                    }
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.size(AppDimens.ViewportButtonSize)
                    ) {
                        Icon(
                            imageVector = MaterialTheme.icons.actionDelete,
                            contentDescription = stringResource(R.string.profile_btn_delete),
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(AppDimens.IconSmall)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RecentPhotoGridTile(
    photo: RecentSourcePhoto,
    thumbnail: Bitmap?,
    onClick: () -> Unit,
    onRemove: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(AppDimens.CornerRadiusNormal))
            .clickable(role = Role.Button, onClick = onClick),
        verticalArrangement = Arrangement.spacedBy(AppDimens.SpacingExtraSmall)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(AppDimens.CornerRadiusNormal))
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .border(
                    AppDimens.BorderThin,
                    MaterialTheme.colorScheme.outlineVariant,
                    RoundedCornerShape(AppDimens.CornerRadiusNormal)
                ),
            contentAlignment = Alignment.Center
        ) {
            if (thumbnail != null && !thumbnail.isRecycled) {
                Image(
                    bitmap = thumbnail.asImageBitmap(),
                    contentDescription = photo.displayName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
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
                    .padding(AppDimens.SpacingExtraSmall)
                    .size(AppDimens.RecentDeleteBadgeSize)
                    .clip(CircleShape)
                    .background(MaterialTheme.szlColors.overlayOnImage)
                    .clickable(role = Role.Button, onClick = onRemove),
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
