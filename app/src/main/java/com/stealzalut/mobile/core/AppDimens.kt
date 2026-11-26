package com.stealzalut.mobile.core

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Centralized dimensions, paddings, corner radii, touch targets, and elevations.
 * Guarantees zero hardcoded dp/sp values across Compose UI screens.
 */
object AppDimens {

    // --- Spacing & Padding ---
    val SpacingNone: Dp = 0.dp
    val SpacingMicro: Dp = 2.dp
    val SpacingExtraSmall: Dp = 4.dp
    val SpacingSmall: Dp = 6.dp
    val SpacingMedium: Dp = 8.dp
    val SpacingNormal: Dp = 10.dp
    val SpacingLarge: Dp = 12.dp
    val SpacingStandard: Dp = 14.dp
    val SpacingSpacious: Dp = 16.dp
    val SpacingHuge: Dp = 24.dp
    val SpacingMassive: Dp = 32.dp

    // --- Screen Paddings ---
    val ScreenPaddingHorizontal: Dp = 16.dp
    val ScreenPaddingVertical: Dp = 8.dp
    val ListBottomPadding: Dp = 96.dp

    // --- Corner Radii ---
    val CornerRadiusTiny: Dp = 2.dp
    val CornerRadiusMire: Dp = 3.dp
    val CornerRadiusMicro: Dp = 4.dp
    val CornerRadiusSmall: Dp = 6.dp
    val CornerRadiusMedium: Dp = 8.dp
    val CornerRadiusNormal: Dp = 10.dp
    val CornerRadiusCard: Dp = 12.dp
    val CornerRadiusLarge: Dp = 16.dp
    val CornerRadiusModal: Dp = 20.dp
    val CornerRadiusDialog: Dp = 24.dp
    val CornerRadiusEditorSheet: Dp = 24.dp
    val CornerRadiusPill: Dp = 999.dp
    val CornerRadiusFull: Dp = CornerRadiusPill

    // --- Touch Targets (WCAG 2.1 AA Compliance >= 48dp) ---
    val MinTouchTarget: Dp = 48.dp
    val MinInteractiveTarget: Dp = 48.dp
    val ButtonHeightStandard: Dp = 52.dp

    // --- Border & Stroke Widths ---
    val BorderThin: Dp = 1.dp
    val BorderMedium: Dp = 1.5.dp
    val BorderThick: Dp = 2.dp
    val DividerThickness: Dp = 1.dp

    // --- Icon Sizes ---
    val IconMicro: Dp = 14.dp
    val IconSmall: Dp = 18.dp
    val IconNormal: Dp = 20.dp
    val IconMedium: Dp = 24.dp
    val IconLarge: Dp = 32.dp
    val IconExtraLarge: Dp = 48.dp
    val IconJumbo: Dp = 64.dp

    // --- Component Heights & Sizes ---
    val ImagePickerHeight: Dp = 160.dp
    val ImagePickerCollapsedHeight: Dp = 120.dp
    val ImagePickerMinHeight: Dp = 140.dp
    val ImagePickerMaxHeight: Dp = 240.dp
    val DoubleViewHeight: Dp = 240.dp
    val DoubleViewMinHeight: Dp = 160.dp
    val DoubleViewMaxHeight: Dp = 250.dp
    val SwatchSize: Dp = 28.dp
    val CurtainHandleSize: Dp = 36.dp
    val AvatarSize: Dp = 52.dp
    val ProgressIndicatorSize: Dp = 20.dp
    val PhotoDetailImageMaxHeight: Dp = 320.dp
    val TopAppBarHeight: Dp = 56.dp
    val CalibrationCardHeight: Dp = 110.dp
    val CalibrationCardLargeHeight: Dp = 140.dp
    val CalibrationRowHeightLarge: Dp = 22.dp
    val CalibrationRowHeightStandard: Dp = 18.dp
    val CalibrationRowHeightMedium: Dp = 16.dp
    val CalibrationRowHeightSmall: Dp = 14.dp
    val CalibrationRowHeightMicro: Dp = 12.dp
    val ViewportButtonSize: Dp = 36.dp
    val ProgressBarHeight: Dp = 16.dp
    val HistogramOverlayHeight: Dp = 56.dp
    val HistogramOverlayWidth: Dp = 110.dp
    val HistogramEnlargedWidth: Dp = 280.dp
    val HistogramEnlargedHeight: Dp = 150.dp
    val EditorToolItemWidth: Dp = 68.dp
    val EditorSliderTrackHeight: Dp = 4.dp
    val EditorSliderThumbSize: Dp = 20.dp
    val CinemaSwatchCompactWidth: Dp = 76.dp
    val CinemaSwatchCompactHeight: Dp = 96.dp
    val CinemaSwatchCompactColorHeight: Dp = 58.dp
    val ToneCurveZeroScrollHeight: Dp = 120.dp
    val CinemaRibbonHeight: Dp = 14.dp
    val DrawerHandleWidth: Dp = 36.dp
    val DrawerHandleHeight: Dp = 4.dp
    val ButtonHeightCompact: Dp = 40.dp
    val FeatureDemoHeight: Dp = 200.dp
    val FeatureDemoPhotoHeight: Dp = 260.dp
    val FeatureDemoReferenceHeight: Dp = 190.dp
    val FeatureDemoDividerWidth: Dp = 2.dp
    val FeatureDemoThumbSize: Dp = 32.dp
    val FeatureDemoThumbTouchTarget: Dp = 44.dp
    val FeatureCategoryBadgeSize: Dp = 44.dp
    val FeatureParamSpacing: Dp = 3.dp
    val FeatureParamHeight: Dp = 12.dp
    val ElevationMedium: Dp = 4.dp

    // --- Elevations ---
    val DialogElevation: Dp = 6.dp
    val ElevationLow: Dp = 2.dp

    // --- Zone Correspondence Graph ---
    /** Width of one zone swatch node in the correspondence canvas. */
    val ZoneNodeWidth: Dp = 96.dp
    /** Height of one zone swatch node in the correspondence canvas. */
    val ZoneNodeHeight: Dp = 32.dp
    val ZoneGraphMinHeight: Dp = 280.dp
    val ZoneMaskPreviewHeight: Dp = 160.dp
    val ZonePlaceholderHeight: Dp = 120.dp
    val StudioDrawerHeight: Dp = 290.dp
    val ZoneBorderSelected: Dp = 2.5.dp
    val ZoneCurveStrokeMin: Dp = 1.5.dp
    val ZoneCurveStrokeMax: Dp = 4.dp
    val ZoneCurveDragStroke: Dp = 2.5.dp

    // --- Editor & Panels Dimension Tokens ---
    val EditorSheetMinHeight: Dp = 260.dp
    val EditorSheetMaxHeight: Dp = 360.dp
    val ColorWheelSize: Dp = 150.dp
    val ColorWheelCanvasSize: Dp = 140.dp
    val ColorWheelTabIconSize: Dp = 36.dp
    val CropCornerRadius: Dp = 52.dp
    val CropEdgeRadius: Dp = 42.dp
    val CropButtonMinWidth: Dp = 58.dp
    val EmptyStateIconSize: Dp = 68.dp
    val EmptyStateActionIconSize: Dp = 36.dp
    val ToneCurveCaptureRadius: Dp = 32.dp
    val ToneCurveOffCanvasMargin: Dp = 36.dp
    val ComputingIndicatorSize: Dp = 140.dp
    val ComputingStrokeWidth: Dp = 6.dp
    val DoubleViewDividerHeight: Dp = 24.dp
    val DoubleViewMinResizeHeight: Dp = 140.dp
    val DoubleViewMaxResizeHeight: Dp = 360.dp
    val DoubleViewHandleWidth: Dp = 48.dp
    val DoubleViewHandleHeight: Dp = 4.dp

    // --- Studio Live, Filmstrip, Explorer & Look Matrix ---
    val FilmstripThumbSize: Dp = 64.dp
    val FilmstripItemWidth: Dp = 68.dp
    val FilmstripItemHeight: Dp = 86.dp
    val SwatchCircleSize: Dp = 34.dp
    val MiniPhotoThumbSize: Dp = 44.dp
    val ExplorerCardImageHeight: Dp = 146.dp
    val CurtainHandleSmallSize: Dp = 28.dp
    val StudioLiveViewportMinHeight: Dp = 280.dp
    val BorderSelected: Dp = 2.5.dp
    val PillHeightCompact: Dp = 32.dp
    val DotIndicatorSize: Dp = 6.dp
    val MatrixTileMinHeight: Dp = 190.dp
    val PresetCardWidth: Dp = 104.dp
    val PresetCardImageHeight: Dp = 74.dp
    val LodProgressBarHeight: Dp = 3.dp
    val SwatchCircleCompactSize: Dp = 30.dp
    val SkeletonBarPrimaryHeight: Dp = 10.dp
    val SkeletonBarSecondaryHeight: Dp = 8.dp
    val SkeletonBarPrimaryWidth: Dp = 110.dp
    val SkeletonBarSecondaryWidth: Dp = 75.dp
    val CatalogRecommendedCardWidth: Dp = 132.dp
    val CatalogRecommendedImageHeight: Dp = 96.dp
    val TopBarPhotoThumbSize: Dp = 20.dp
    val RecentThumbSize: Dp = 64.dp
    val SwatchStripHeight: Dp = 22.dp
    val MatrixTileConfigMaxHeight: Dp = 260.dp
    val ZoneCircleSize: Dp = 24.dp

    // --- V7/V9 Profile, Carousel & Settings Tokens ---
    val ThemeSwatchDotSize: Dp = 22.dp
    val CarouselHorizontalPeek: Dp = 24.dp
    val CarouselDotActiveWidth: Dp = 18.dp
    val RecentDeleteBadgeSize: Dp = 22.dp
    val RecentDeleteIconSize: Dp = 12.dp
    val StorageGaugeHeight: Dp = 6.dp
    val CarouselSwatchBarHeight: Dp = 20.dp
    val PresetThumbHeightV9: Dp = 126.dp
    val PresetSwatchBarHeight: Dp = 8.dp
    val SettingsRowMinHeight: Dp = 56.dp
    val ThemeCarouselPeek: Dp = 36.dp
    val ThemeCardPreviewBarHeight: Dp = 46.dp
    val LutPickerThumbWidth: Dp = 80.dp
    val LutPickerThumbHeight: Dp = 62.dp
    val LutTokenSwatchSize: Dp = 24.dp

    // --- V10 Editor & Shared Media Card Tokens ---
    val SliderResetButtonSize: Dp = 22.dp
    val SubTabDotSize: Dp = 6.dp
    val CropDialHeight: Dp = 44.dp
    val CropDialTickShort: Dp = 8.dp
    val CropDialTickTall: Dp = 16.dp
    val RecentStripThumbSize: Dp = 60.dp
    val EditorProjectThumbHeight: Dp = 116.dp

    // --- Typography Scale Tokens ---
    val FontDisplayLarge: TextUnit = 32.sp
    val FontDisplayMedium: TextUnit = 28.sp
    val FontDisplaySmall: TextUnit = 24.sp
    val FontTitleLarge: TextUnit = 22.sp
    val FontTitleMedium: TextUnit = 18.sp
    val FontTitleSmall: TextUnit = 14.sp
    val FontBodyLarge: TextUnit = 16.sp
    val FontBodyMedium: TextUnit = 14.sp
    val FontBodySmall: TextUnit = 12.sp
    val FontLabelLarge: TextUnit = 14.sp
    val FontLabelMedium: TextUnit = 13.sp
    val FontLabelSmall: TextUnit = 12.sp
}
