package com.stealzalut.mobile.ui.screens

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import com.stealzalut.mobile.core.image.ThumbnailMemoryCache
import com.stealzalut.mobile.data.model.ColorimetryPreset
import com.stealzalut.mobile.data.model.LutSize
import com.stealzalut.mobile.data.model.SavedGradedImage
import com.stealzalut.mobile.ui.components.SzlActionRow
import com.stealzalut.mobile.ui.components.SzlBottomSheetContainer
import com.stealzalut.mobile.ui.components.SzlEmptyState
import com.stealzalut.mobile.ui.components.SzlHeaderPillButton
import com.stealzalut.mobile.ui.components.SzlMediaCard
import com.stealzalut.mobile.ui.components.SzlScreenTopBar
import com.stealzalut.mobile.ui.components.SzlScrollHairlineDivider
import com.stealzalut.mobile.ui.components.SzlTactileChip
import com.stealzalut.mobile.ui.navigation.AppDestination
import com.stealzalut.mobile.ui.screens.profile.ProfilePhotoCarouselDialog
import com.stealzalut.mobile.ui.theme.LutThemeGenerator
import com.stealzalut.mobile.ui.theme.icons
import com.stealzalut.mobile.ui.theme.szlColors
import com.stealzalut.mobile.ui.viewmodel.StealZaLutViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private const val GALLERY_TILE_MAX_DIM = 360

/**
 * Library / Profile V9 (Figma 23 & 24):
 * - Direct header (`Bibliothèque` + `+ .cube`, zero Instagram monogram/counters).
 * - 2 full-width 50/50 segmented tabs (`Galerie` | `Presets`, >= 48dp height).
 * - `Galerie`: 3x3 square grid with LRU-cached thumbnails, LUT badge, and `ProfilePhotoCarouselDialog`.
 * - `Presets`: 2-column rich cards with zero main-thread disk I/O (instant tab switch).
 */
@Composable
fun ProfileScreen(
    viewModel: StealZaLutViewModel,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context: Context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val shareChooserTitle = stringResource(R.string.detail_btn_share)
    var carouselInitialIndex by remember { mutableStateOf<Int?>(null) }

    LaunchedEffect(Unit) {
        if (uiState.savedImages.isEmpty()) viewModel.loadSavedImages()
        if (uiState.savedPresets.isEmpty()) viewModel.loadSavedPresets()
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
        selectedTab = uiState.profileSelectedTab.coerceIn(0, 1),
        onSelectTab = viewModel::setProfileTab,
        onImportCubeClick = { importCubeLauncher.launch("*/*") }, // GUARD_ALLOW
        onPhotoClick = { index -> carouselInitialIndex = index },
        onPresetTap = { preset -> viewModel.openPresetInEditor(preset) },
        onExportPresetCube = { preset -> viewModel.exportAndShareCubeFromPreset(context, preset) },
        onCreateThemeFromPreset = { preset ->
            coroutineScope.launch {
                val hexes = LutThemeGenerator.resolvePreviewHexes(preset)
                val config = LutThemeGenerator.generateFromPaletteHexes(
                    name = preset.name.ifBlank { "LUT" },
                    paletteHexes = hexes
                )
                viewModel.applyCustomLutTheme(config)
            }
        },
        onDeletePreset = { id -> viewModel.deletePreset(id) },
        onNavigateToStudio = { viewModel.navigateTo(AppDestination.STUDIO) },
        modifier = modifier
    )
}

@Composable
fun ProfileScreenContent(
    savedImages: List<SavedGradedImage>,
    savedPresets: List<ColorimetryPreset>,
    selectedTab: Int,
    onSelectTab: (Int) -> Unit,
    onImportCubeClick: () -> Unit,
    onPhotoClick: (Int) -> Unit,
    onPresetTap: (ColorimetryPreset) -> Unit,
    onExportPresetCube: (ColorimetryPreset) -> Unit,
    onCreateThemeFromPreset: (ColorimetryPreset) -> Unit,
    onDeletePreset: (String) -> Unit,
    onNavigateToStudio: () -> Unit,
    previewImageBitmaps: Map<String, Bitmap> = emptyMap(),
    modifier: Modifier = Modifier
) {
    val clampedTab = selectedTab.coerceIn(0, 1)
    var actionSheetPreset by remember { mutableStateOf<ColorimetryPreset?>(null) }
    val galleryGridState = rememberLazyGridState()
    val presetsGridState = rememberLazyGridState()
    val isScrolled by remember(clampedTab) {
        derivedStateOf {
            if (clampedTab == 0) galleryGridState.canScrollBackward
            else presetsGridState.canScrollBackward
        }
    }

    actionSheetPreset?.let { preset ->
        SzlBottomSheetContainer(
            title = preset.name,
            onDismiss = { actionSheetPreset = null }
        ) {
            SzlActionRow(
                title = stringResource(R.string.preset_action_open_editor),
                leadingIcon = MaterialTheme.icons.navEditor,
                onClick = {
                    actionSheetPreset = null
                    onPresetTap(preset)
                }
            )
            SzlActionRow(
                title = stringResource(R.string.preset_action_share_cube),
                leadingIcon = MaterialTheme.icons.actionExport,
                onClick = {
                    actionSheetPreset = null
                    onExportPresetCube(preset)
                }
            )
            SzlActionRow(
                title = stringResource(R.string.preset_action_create_theme),
                leadingIcon = MaterialTheme.icons.actionPalette,
                onClick = {
                    actionSheetPreset = null
                    onCreateThemeFromPreset(preset)
                }
            )
            SzlActionRow(
                title = stringResource(R.string.profile_btn_delete),
                leadingIcon = MaterialTheme.icons.actionDelete,
                isDestructive = true,
                onClick = {
                    actionSheetPreset = null
                    onDeletePreset(preset.id)
                }
            )
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // --- Direct Top Header: Bibliothèque + "+ .cube" pill ---
        SzlScreenTopBar(
            title = stringResource(R.string.library_title),
            modifier = Modifier.padding(
                horizontal = AppDimens.SpacingSpacious,
                vertical = AppDimens.SpacingMedium
            ),
            trailingAction = {
                SzlHeaderPillButton(
                    label = stringResource(R.string.profile_import_cube_btn),
                    onClick = onImportCubeClick,
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    borderColor = null
                )
            }
        )

        // --- Segmented 50/50 Tabs (Galerie | Presets, >= 48dp) ---
        Surface(
            shape = RoundedCornerShape(AppDimens.CornerRadiusLarge),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(AppDimens.BorderThin, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppDimens.SpacingSpacious, vertical = AppDimens.SpacingSmall)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(AppDimens.SpacingExtraSmall),
                horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingExtraSmall)
            ) {
                SzlTactileChip(
                    label = stringResource(R.string.profile_tab_gallery_v7),
                    selected = clampedTab == 0,
                    onClick = { onSelectTab(0) },
                    unselectedContainerColor = MaterialTheme.colorScheme.surface,
                    showBorderWhenUnselected = false,
                    modifier = Modifier.weight(1f)
                )
                SzlTactileChip(
                    label = stringResource(R.string.profile_tab_presets_v7),
                    selected = clampedTab == 1,
                    onClick = { onSelectTab(1) },
                    unselectedContainerColor = MaterialTheme.colorScheme.surface,
                    showBorderWhenUnselected = false,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // --- Tab Content ---
        SzlScrollHairlineDivider(visible = isScrolled)
        val tabBgColor by animateColorAsState(
            targetValue = if (clampedTab == 0) MaterialTheme.szlColors.photoDarkroom else MaterialTheme.colorScheme.background,
            animationSpec = tween(durationMillis = AppConstants.ANIM_DURATION_STANDARD_MS),
            label = "profileTabBg"
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .background(tabBgColor)
        ) {
            AnimatedContent(
                targetState = clampedTab,
                transitionSpec = {
                    fadeIn(tween(AppConstants.ANIM_DURATION_STANDARD_MS))
                        .togetherWith(fadeOut(tween(AppConstants.ANIM_DURATION_FAST_MS)))
                },
                label = "profileTabTransition"
            ) { tab ->
                if (tab == 0) {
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
                            state = galleryGridState,
                            columns = GridCells.Fixed(3),
                            horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingMicro),
                            verticalArrangement = Arrangement.spacedBy(AppDimens.SpacingMicro),
                            contentPadding = PaddingValues(bottom = AppDimens.SpacingMassive),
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
                } else {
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
                            state = presetsGridState,
                            columns = GridCells.Fixed(2),
                            horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingLarge),
                            verticalArrangement = Arrangement.spacedBy(AppDimens.SpacingLarge),
                            contentPadding = PaddingValues(
                                start = AppDimens.SpacingSpacious,
                                end = AppDimens.SpacingSpacious,
                                top = AppDimens.SpacingSmall,
                                bottom = AppDimens.SpacingMassive
                            ),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(savedPresets, key = { "preset_${it.id}" }) { preset ->
                                LibraryPresetCard(
                                    preset = preset,
                                    onClick = { onPresetTap(preset) },
                                    onLongClick = { actionSheetPreset = preset }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GallerySquareTile(
    image: SavedGradedImage,
    previewBitmap: Bitmap?,
    onClick: () -> Unit
) {
    val cachedInitial = remember(image.filePath, previewBitmap) {
        previewBitmap ?: ThumbnailMemoryCache.get(
            ThumbnailMemoryCache.buildKey(image.filePath, GALLERY_TILE_MAX_DIM)
        )
    }
    val thumb by produceState<Bitmap?>(initialValue = cachedInitial, image.filePath, previewBitmap) {
        if (cachedInitial != null) {
            value = cachedInitial
            return@produceState
        }
        value = withContext(Dispatchers.IO) {
            SampledBitmapLoader.decodeFileCached(File(image.filePath), maxDimension = GALLERY_TILE_MAX_DIM)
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
            val imageBitmap = remember(activeBmp) { activeBmp.asImageBitmap() }
            Image(
                bitmap = imageBitmap,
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

        val badgeText = image.themeName?.takeIf { it.isNotBlank() }
        if (badgeText != null) {
            Surface(
                shape = RoundedCornerShape(AppDimens.CornerRadiusSmall),
                color = MaterialTheme.szlColors.overlayOnImage,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(AppDimens.SpacingSmall)
            ) {
                Text(
                    text = badgeText,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.szlColors.onOverlayOnImage,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(
                        horizontal = AppDimens.SpacingSmall,
                        vertical = AppDimens.SpacingMicro
                    )
                )
            }
        }
    }
}

@Composable
private fun LibraryPresetCard(
    preset: ColorimetryPreset,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val initialSwatches = remember(preset.id, preset.paletteHexes, preset.cubeFilePath) {
        LutThemeGenerator.extractFastPreviewHexes(preset)
    }
    val swatches by produceState(
        initialValue = initialSwatches,
        preset.id,
        preset.paletteHexes,
        preset.cubeFilePath
    ) {
        if (preset.paletteHexes.size < 4 && !preset.cubeFilePath.isNullOrBlank()) {
            value = LutThemeGenerator.resolvePreviewHexes(preset)
        }
    }

    val hasCubeOnly = !preset.cubeFilePath.isNullOrBlank() &&
        preset.referenceImagePath.isNullOrBlank() &&
        preset.thumbnailPath.isNullOrBlank()
    val displayGridSize = if (preset.lutSize == LutSize.HIGH) 65 else preset.lutSize.size
    val tagLabel = if (hasCubeOnly) {
        stringResource(R.string.preset_tag_cube)
    } else {
        stringResource(R.string.preset_tag_lut_size, displayGridSize)
    }

    SzlMediaCard(
        title = preset.name,
        thumbnailPath = preset.thumbnailPath,
        referenceImagePath = preset.referenceImagePath,
        paletteHexes = swatches,
        swatches = swatches,
        topBadge = tagLabel,
        onClick = onClick,
        onLongClick = onLongClick
    )
}
