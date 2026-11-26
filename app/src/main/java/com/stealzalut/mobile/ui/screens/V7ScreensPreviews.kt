package com.stealzalut.mobile.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import com.stealzalut.mobile.BuildConfig
import com.stealzalut.mobile.ui.preview.StudioPreviewFixtures
import com.stealzalut.mobile.ui.screens.guide.FeatureGuideRegistry
import com.stealzalut.mobile.ui.screens.profile.ProfilePhotoCarouselContent
import com.stealzalut.mobile.ui.theme.AppThemes
import com.stealzalut.mobile.ui.theme.StealZaLut_MobileTheme

@Preview(showBackground = true, widthDp = 360, heightDp = 800)
@Composable
fun ProfileV7Preview() {
    StealZaLut_MobileTheme(themeId = AppThemes.DEFAULT_THEME_ID) {
        ProfileScreenContent(
            savedImages = StudioPreviewFixtures.sampleGalleryImagesForV7Preview(),
            savedPresets = StudioPreviewFixtures.samplePresetsForLandingPreview(),
            recentPhotos = StudioPreviewFixtures.sampleRecentPhotosForPreview(),
            recentThumbnails = StudioPreviewFixtures.sampleRecentThumbsForPreview(),
            totalCacheMb = 4.2,
            selectedTab = 0,
            onSelectTab = {},
            onImportCubeClick = {},
            onPhotoClick = {},
            onExportPresetCube = {},
            onDeletePreset = {},
            onOpenRecentPhoto = {},
            onRemoveRecentPhoto = {},
            onClearRecentPhotos = {},
            onNavigateToStudio = {},
            photoCountOverride = 18,
            presetCountOverride = 12,
            previewImageBitmaps = StudioPreviewFixtures.sampleGalleryBitmapsForV7Preview()
        )
    }
}

@Preview(showBackground = true, widthDp = 360, heightDp = 800)
@Composable
fun ProfileCarouselPreview() {
    StealZaLut_MobileTheme(themeId = AppThemes.DEFAULT_THEME_ID) {
        ProfilePhotoCarouselContent(
            images = StudioPreviewFixtures.sampleGalleryImagesForV7Preview().take(5),
            initialIndex = 1,
            onDismiss = {},
            onShare = {},
            onOpenInEditor = {},
            onExportCube = {},
            onDelete = {},
            previewBitmaps = StudioPreviewFixtures.sampleGalleryBitmapsForV7Preview(),
            previewOriginalBitmaps = StudioPreviewFixtures.sampleGalleryOriginalsForV7Preview()
        )
    }
}

@Preview(showBackground = true, widthDp = 360, heightDp = 800)
@Composable
fun SettingsV7Preview() {
    StealZaLut_MobileTheme(themeId = AppThemes.DEFAULT_THEME_ID) {
        SettingsHubContent(
            settings = StudioPreviewFixtures.sampleAppSettingsForV7Preview(),
            recentCacheSizeMb = 6.4,
            currentLanguageTag = "fr",
            guideCount = FeatureGuideRegistry.items.size,
            versionName = BuildConfig.VERSION_NAME,
            onSelectTheme = {},
            onNavigateToSubPage = {},
            onNavigateToGuide = {},
            onClearRecentPhotos = {},
            onClearCache = {}
        )
    }
}
