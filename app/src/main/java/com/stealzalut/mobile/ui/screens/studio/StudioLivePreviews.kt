package com.stealzalut.mobile.ui.screens.studio

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.stealzalut.mobile.core.AppDimens
import com.stealzalut.mobile.ui.preview.StudioPreviewFixtures
import com.stealzalut.mobile.ui.theme.AppThemes
import com.stealzalut.mobile.ui.theme.StealZaLut_MobileTheme
import com.stealzalut.mobile.ui.viewmodel.studio.StudioLiveUiState

@Composable
private fun PreviewStudioHost(state: StudioLiveUiState) {
    StealZaLut_MobileTheme(themeId = AppThemes.DEFAULT_THEME_ID) {
        StudioLiveScreen(
            state = state,
            onBack = {},
            onProceedToExport = {},
            onViewportModeChange = {},
            onTabSelected = {},
            onRunAutoLut = {},
            onSwapSlotsAB = {},
            onKeepSlotA = {},
            onKeepSlotB = {},
            onFilmstripTap = {},
            onFilmstripLongPress = {},
            onPickLocalReference = {},
            onPresetSelected = {},
            onMethodSelected = {},
            onLutSizeSelected = {},
            onResetSliders = {},
            onSliderChange = { _, _, _, _, _, _, _ -> },
            onSliderChangeFinished = {},
            onExplorerHarmonyFilterChange = {},
            onHarmonyModeChange = {},
            onSwatchSelected = {},
            onSearchQueryChange = {},
            onClearSearchQuery = {},
            onSubmitSearch = {},
            onToggleMoodChip = {},
            onToggleOrientation = {},
            onRemotePhotoClick = {},
            onLocalLookClick = {},
            onMatrixModeChange = {},
            onSelectMatrixTile = {},
            onCompareMatrixInAb = {},
            onKeepMatrixWinner = {}
        )
    }
}

@Preview(showBackground = true, widthDp = 390, heightDp = 844)
@Composable
fun StudioLiveAutoLutPreview() {
    PreviewStudioHost(StudioPreviewFixtures.screen1AutoLutState())
}

@Preview(showBackground = true, widthDp = 390, heightDp = 844)
@Composable
fun ColorExplorerPreview() {
    PreviewStudioHost(StudioPreviewFixtures.screen2ExplorerState())
}

@Preview(showBackground = true, widthDp = 390, heightDp = 844)
@Composable
fun LookMatrix2x2Preview() {
    PreviewStudioHost(StudioPreviewFixtures.screen3MatrixState())
}

@Preview(showBackground = true, widthDp = 390, heightDp = 844)
@Composable
fun ComparatorAbLutPreview() {
    PreviewStudioHost(StudioPreviewFixtures.screen4ComparatorAbState())
}

@Preview(showBackground = true, widthDp = 390, heightDp = 844)
@Composable
fun StudioLooksLibraryPreview() {
    PreviewStudioHost(StudioPreviewFixtures.screen5LooksLibraryState())
}

@Preview(showBackground = true, widthDp = 390, heightDp = 844)
@Composable
fun StudioLodRefiningPreview() {
    PreviewStudioHost(StudioPreviewFixtures.screen6LodRefiningState())
}

@Preview(showBackground = true, widthDp = 390, heightDp = 844)
@Composable
fun ExplorerSkeletonLoadingPreview() {
    PreviewStudioHost(StudioPreviewFixtures.screen7ExplorerLoadingState())
}

@Preview(showBackground = true, widthDp = 390, heightDp = 844)
@Composable
fun StudioLiveV3Preview() {
    PreviewStudioHost(StudioPreviewFixtures.screen8StudioV3CachedState())
}

@Preview(showBackground = true, widthDp = 390, heightDp = 844)
@Composable
fun StudioExportSheetPreview() {
    val state = StudioPreviewFixtures.screen8StudioV3CachedState().copy(isExportSheetVisible = true)
    StealZaLut_MobileTheme(themeId = AppThemes.DEFAULT_THEME_ID) {
        Box(modifier = Modifier.fillMaxSize()) {
            StudioLiveScreen(
                state = state,
                onBack = {},
                onProceedToExport = {},
                onViewportModeChange = {},
                onTabSelected = {},
                onRunAutoLut = {},
                onSwapSlotsAB = {},
                onKeepSlotA = {},
                onKeepSlotB = {},
                onFilmstripTap = {},
                onFilmstripLongPress = {},
                onPickLocalReference = {},
                onPresetSelected = {},
                onMethodSelected = {},
                onLutSizeSelected = {},
                onResetSliders = {},
                onSliderChange = { _, _, _, _, _, _, _ -> },
                onSliderChangeFinished = {},
                onExplorerHarmonyFilterChange = {},
                onHarmonyModeChange = {},
                onSwatchSelected = {},
                onSearchQueryChange = {},
                onClearSearchQuery = {},
                onSubmitSearch = {},
                onToggleMoodChip = {},
                onToggleOrientation = {},
                onRemotePhotoClick = {},
                onLocalLookClick = {},
                onMatrixModeChange = {},
                onSelectMatrixTile = {},
                onCompareMatrixInAb = {},
                onKeepMatrixWinner = {}
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.55f))
            )
            Surface(
                shape = RoundedCornerShape(
                    topStart = AppDimens.CornerRadiusModal,
                    topEnd = AppDimens.CornerRadiusModal
                ),
                color = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
            ) {
                StudioExportSheetContent(
                    state = state,
                    onDismiss = {},
                    onResolutionSelected = {},
                    onFormatSelected = {},
                    onLutSizeSelected = {},
                    onColorSpaceSelected = {},
                    onExportPhotoHd = {},
                    onOpenInEditor = {},
                    onShareCube = {},
                    onSavePreset = {},
                    onChangePhoto = {}
                )
            }
        }
    }
}

@Preview(showBackground = true, widthDp = 390, heightDp = 844)
@Composable
fun StudioV4ConsolidatedPreview() {
    PreviewStudioHost(StudioPreviewFixtures.screen9ConsolidatedV4State())
}

@Preview(showBackground = true, widthDp = 390, heightDp = 844)
@Composable
fun StudioV4UnifiedExplorerPreview() {
    PreviewStudioHost(StudioPreviewFixtures.screen10UnifiedExplorerV4State())
}

@Preview(showBackground = true, widthDp = 390, heightDp = 844)
@Composable
fun StudioV4MatrixModularPreview() {
    PreviewStudioHost(StudioPreviewFixtures.screen11MatrixModularV4State())
}

@Preview(showBackground = true, widthDp = 390, heightDp = 1120)
@Composable
fun StudioV4SheetsPreview() {
    StealZaLut_MobileTheme(themeId = AppThemes.DEFAULT_THEME_ID) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(AppDimens.SpacingNormal),
            verticalArrangement = Arrangement.spacedBy(AppDimens.SpacingLarge)
        ) {
            Surface(
                shape = RoundedCornerShape(AppDimens.CornerRadiusModal),
                color = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.fillMaxWidth()
            ) {
                RecentPhotosSheetContent(
                    recentPhotos = StudioPreviewFixtures.sampleRecentPhotosForPreview(),
                    recentThumbnails = StudioPreviewFixtures.sampleRecentThumbsForPreview(),
                    currentSourceId = "r1",
                    keepActiveLut = true,
                    onToggleKeepActiveLut = {},
                    onSelectRecentPhoto = {},
                    onOpenGallery = {},
                    onOpenRaw = {},
                    onDismiss = {}
                )
            }
            Surface(
                shape = RoundedCornerShape(AppDimens.CornerRadiusModal),
                color = MaterialTheme.colorScheme.surfaceVariant,
                contentColor = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.fillMaxWidth()
            ) {
                ReferenceInfoSheetContent(
                    target = StudioPreviewFixtures.sampleReferenceInfoTarget(),
                    onSaveAsPreset = {},
                    onPinToSlotA = {},
                    onEditSliders = {},
                    onSecondaryFourthAction = {}
                )
            }
        }
    }
}

@Preview(showBackground = true, widthDp = 360, heightDp = 800)
@Composable
fun StudioReglagesPreview() {
    PreviewStudioHost(StudioPreviewFixtures.screen13ReglagesV5State())
}

@Preview(showBackground = true, widthDp = 360, heightDp = 800)
@Composable
fun StudioZonesPreview() {
    PreviewStudioHost(StudioPreviewFixtures.screen14ZonesV5State())
}

@Preview(showBackground = true, widthDp = 360, heightDp = 800)
@Composable
fun StudioExplorerPreview() {
    PreviewStudioHost(StudioPreviewFixtures.screen15ExplorerV5State())
}

@Preview(showBackground = true, widthDp = 360, heightDp = 800)
@Composable
fun StudioLandingPreview() {
    StealZaLut_MobileTheme(themeId = AppThemes.DEFAULT_THEME_ID) {
        StudioLandingMenu(
            onImageSelected = {},
            savedPresets = StudioPreviewFixtures.samplePresetsForLandingPreview(),
            recentPhotos = StudioPreviewFixtures.sampleRecentPhotosForPreview(),
            recentThumbnails = StudioPreviewFixtures.sampleRecentThumbsForPreview()
        )
    }
}
