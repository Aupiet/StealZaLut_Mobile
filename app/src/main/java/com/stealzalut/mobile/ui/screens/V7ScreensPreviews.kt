package com.stealzalut.mobile.ui.screens

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import com.stealzalut.mobile.BuildConfig
import com.stealzalut.mobile.ui.preview.StudioPreviewFixtures
import com.stealzalut.mobile.ui.screens.profile.ProfilePhotoCarouselContent
import com.stealzalut.mobile.ui.screens.settings.LutThemeSheetContent
import com.stealzalut.mobile.ui.theme.AppThemes
import com.stealzalut.mobile.ui.theme.StealZaLut_MobileTheme

@Preview(showBackground = true, widthDp = 360, heightDp = 800)
@Composable
fun ProfileV7Preview() {
    StealZaLut_MobileTheme(themeId = AppThemes.DEFAULT_THEME_ID) {
        ProfileScreenContent(
            savedImages = StudioPreviewFixtures.sampleGalleryImagesForV7Preview(),
            savedPresets = StudioPreviewFixtures.samplePresetsForLandingPreview(),
            selectedTab = 0,
            onSelectTab = {},
            onImportCubeClick = {},
            onPhotoClick = {},
            onPresetTap = {},
            onExportPresetCube = {},
            onCreateThemeFromPreset = {},
            onDeletePreset = {},
            onNavigateToStudio = {},
            previewImageBitmaps = StudioPreviewFixtures.sampleGalleryBitmapsForV7Preview()
        )
    }
}

@Preview(showBackground = true, widthDp = 360, heightDp = 800)
@Composable
fun ProfilePresetsV9Preview() {
    StealZaLut_MobileTheme(themeId = AppThemes.DEFAULT_THEME_ID) {
        ProfileScreenContent(
            savedImages = StudioPreviewFixtures.sampleGalleryImagesForV7Preview(),
            savedPresets = StudioPreviewFixtures.samplePresetsForLandingPreview(),
            selectedTab = 1,
            onSelectTab = {},
            onImportCubeClick = {},
            onPhotoClick = {},
            onPresetTap = {},
            onExportPresetCube = {},
            onCreateThemeFromPreset = {},
            onDeletePreset = {},
            onNavigateToStudio = {},
            previewImageBitmaps = StudioPreviewFixtures.sampleGalleryBitmapsForV7Preview()
        )
    }
}

@Preview(showBackground = true, widthDp = 360, heightDp = 800)
@Composable
fun ProfilePhotoCarouselPreview() {
    StealZaLut_MobileTheme(themeId = AppThemes.DEFAULT_THEME_ID) {
        ProfilePhotoCarouselContent(
            images = StudioPreviewFixtures.sampleGalleryImagesForV7Preview(),
            initialIndex = 0,
            onDismiss = {},
            onShare = {},
            onOpenInEditor = {},
            onExportCube = {},
            onDelete = {},
            previewBitmaps = StudioPreviewFixtures.sampleGalleryBitmapsForV7Preview()
        )
    }
}

@Preview(showBackground = true, widthDp = 360, heightDp = 800)
@Composable
fun SettingsV7Preview() {
    StealZaLut_MobileTheme(themeId = AppThemes.DEFAULT_THEME_ID) {
        SettingsScreenContent(
            settings = StudioPreviewFixtures.sampleAppSettingsForV7Preview(),
            storageUsedMb = 6.4f,
            currentLanguageTag = "fr",
            versionName = BuildConfig.VERSION_NAME,
            onSelectTheme = {},
            onSelectLutSize = {},
            onOpenLutThemeSheet = {},
            onOpenExportSheet = {},
            onOpenAlgorithmSheet = {},
            onOpenLanguageSheet = {},
            onClearRecentPhotos = {},
            onClearCache = {},
            onNavigateToGuide = {},
            onOpenMaintenance = {}
        )
    }
}

@Preview(showBackground = true, widthDp = 360, heightDp = 640)
@Composable
fun LutThemeSheetV9Preview() {
    StealZaLut_MobileTheme(themeId = AppThemes.DEFAULT_THEME_ID) {
        Surface(
            color = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface
        ) {
            LutThemeSheetContent(
                savedPresets = StudioPreviewFixtures.samplePresetsForLandingPreview(),
                onImportCubeClick = {},
                onApplyTheme = {},
                onDismiss = {}
            )
        }
    }
}
