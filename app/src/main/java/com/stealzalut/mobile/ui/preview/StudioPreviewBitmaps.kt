package com.stealzalut.mobile.ui.preview

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import com.stealzalut.engine.analysis.ColorHarmonyMode
import com.stealzalut.engine.analysis.LightingFingerprint
import com.stealzalut.engine.analysis.LocalColorAnalysis
import com.stealzalut.engine.analysis.OklchColor
import com.stealzalut.engine.autoedit.AutoLutProfile
import com.stealzalut.engine.lut.LutGenerator
import com.stealzalut.mobile.data.cache.RecentSourcePhoto
import com.stealzalut.mobile.data.model.ColorTransferMethod
import com.stealzalut.mobile.data.model.ColorimetryPreset
import com.stealzalut.mobile.data.model.LutSize
import com.stealzalut.mobile.data.model.ZoneInfo
import com.stealzalut.mobile.data.model.ZoneLink
import com.stealzalut.mobile.data.model.ZonePaletteAnalysis
import com.stealzalut.mobile.data.model.ZoneTransferSummary
import com.stealzalut.mobile.domain.CatalogReferenceItem
import com.stealzalut.mobile.domain.RemoteReferencePhoto
import com.stealzalut.mobile.ui.screens.studio.ReferenceInfoTarget
import com.stealzalut.mobile.ui.viewmodel.studio.ExplorerHarmonyFilter
import com.stealzalut.mobile.ui.viewmodel.studio.ExplorerMixFilter
import com.stealzalut.mobile.ui.viewmodel.studio.ExplorerMoodChip
import com.stealzalut.mobile.ui.viewmodel.studio.FilmstripLutItem
import com.stealzalut.mobile.ui.viewmodel.studio.LodTier
import com.stealzalut.mobile.ui.viewmodel.studio.MatrixCompareMode
import com.stealzalut.mobile.ui.viewmodel.studio.MatrixTileItem
import com.stealzalut.mobile.ui.viewmodel.studio.StudioLiveTab
import com.stealzalut.mobile.ui.viewmodel.studio.StudioLiveUiState
import com.stealzalut.mobile.ui.viewmodel.studio.StudioViewportMode
import com.stealzalut.mobile.ui.viewmodel.studio.TileSliderOverrides
import com.stealzalut.mobile.ui.viewmodel.studio.UnifiedExplorerItem
import com.stealzalut.mobile.ui.viewmodel.studio.UnifiedSourceKind

/**
 * Sample bitmaps and fixture states for Jetpack Compose `@Preview` rendering of the 4 Figma screens.
 * Kept in `ui/preview/` so `ui/screens/` stays 100% free of literal colors and hardcoded text.
 */
object StudioPreviewFixtures {

    fun createGradientBitmap(
        width: Int = 256,
        height: Int = 256,
        c0: Int,
        c1: Int,
        c2: Int,
        withPortraitGlow: Boolean = true
    ): Bitmap {
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.shader = LinearGradient(
            0f,
            0f,
            width.toFloat(),
            height.toFloat(),
            intArrayOf(c0, c1, c2),
            floatArrayOf(0f, 0.5f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)

        if (withPortraitGlow) {
            val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
            glowPaint.shader = RadialGradient(
                width * 0.5f,
                height * 0.48f,
                width * 0.36f,
                Color.argb(145, 232, 192, 155),
                Color.TRANSPARENT,
                Shader.TileMode.CLAMP
            )
            canvas.drawCircle(width * 0.5f, height * 0.48f, width * 0.36f, glowPaint)
        }
        return bmp
    }

    private fun sampleFilmstrip(): List<FilmstripLutItem> {
        val idLut = LutGenerator.generateIdentityGrid(17)
        return listOf(
            FilmstripLutItem(
                id = "orig",
                label = "Orig",
                methodKey = ColorTransferMethod.LOOK.key,
                intensity = 0f,
                rawLut = idLut,
                lutSize = 17,
                previewBitmap = createGradientBitmap(128, 128, 0xFF243040.toInt(), 0xFF1A222E.toInt(), 0xFF12161E.toInt(), false),
                isOriginal = true
            ),
            FilmstripLutItem(
                id = "tokyo",
                label = "Tokyo",
                methodKey = ColorTransferMethod.LOOK.key,
                intensity = 0.82f,
                rawLut = idLut,
                lutSize = 17,
                previewBitmap = createGradientBitmap(128, 128, 0xFF093545.toInt(), 0xFF1F4E5F.toInt(), 0xFFE67E22.toInt(), false)
            ),
            FilmstripLutItem(
                id = "kodak",
                label = "Kodak",
                methodKey = ColorTransferMethod.HM_MKL_HM.key,
                intensity = 0.90f,
                rawLut = idLut,
                lutSize = 17,
                previewBitmap = createGradientBitmap(128, 128, 0xFF3A2418.toInt(), 0xFF9C6644.toInt(), 0xFFE8C07D.toInt(), false)
            ),
            FilmstripLutItem(
                id = "nordic",
                label = "Nordic",
                methodKey = ColorTransferMethod.OKLAB.key,
                intensity = 0.75f,
                rawLut = idLut,
                lutSize = 17,
                previewBitmap = createGradientBitmap(128, 128, 0xFF182838.toInt(), 0xFF415A77.toInt(), 0xFFA9BCD0.toInt(), false)
            ),
            FilmstripLutItem(
                id = "matrix",
                label = "Matrix",
                methodKey = ColorTransferMethod.AMBIANCE.key,
                intensity = 0.80f,
                rawLut = idLut,
                lutSize = 17,
                previewBitmap = createGradientBitmap(128, 128, 0xFF0A1F12.toInt(), 0xFF1E5935.toInt(), 0xFF52B788.toInt(), false)
            )
        )
    }

    fun screen1AutoLutState(): StudioLiveUiState {
        val src = createGradientBitmap(390, 340, 0xFF1A2636.toInt(), 0xFF2E435A.toInt(), 0xFF141C26.toInt())
        val graded = createGradientBitmap(390, 340, 0xFF093545.toInt(), 0xFFD97A2B.toInt(), 0xFF3D1E10.toInt())
        return StudioLiveUiState(
            viewportMode = StudioViewportMode.ORIG_SPLIT,
            activeTab = StudioLiveTab.SETTINGS,
            sourceBitmap = src,
            gradedBitmap = graded,
            previewRenderTimeMs = 9.4,
            autoProfile = AutoLutProfile.BALANCED,
            activeMethod = ColorTransferMethod.LOOK,
            intensity = 0.82f,
            skinProtection = 0.72f,
            preserveLuminance = 0.48f,
            neutralLock = 0.35f,
            hasFaceDetected = true,
            filmstripItems = sampleFilmstrip(),
            activeLutId = "tokyo"
        )
    }

    fun screen2ExplorerState(): StudioLiveUiState {
        val src = createGradientBitmap(128, 128, 0xFF1B3B5A.toInt(), 0xFF2C5E8A.toInt(), 0xFF1B3B5A.toInt(), false)
        val swatches = listOf(
            OklchColor(0.70f, 0.16f, 55f, 0.35f, "#E67E22"),
            OklchColor(0.78f, 0.14f, 88f, 0.25f, "#F2A94C"),
            OklchColor(0.58f, 0.18f, 28f, 0.15f, "#D95338"),
            OklchColor(0.62f, 0.12f, 185f, 0.15f, "#2E9A8C"),
            OklchColor(0.55f, 0.15f, 302f, 0.10f, "#8E52B8")
        )
        val photos = listOf(
            RemoteReferencePhoto(
                id = "1",
                title = "Tokyo Rain Neon",
                thumbUrl = "",
                smallUrl = "",
                rawUrl = "",
                downloadLocationUrl = "",
                photographerName = "Jezael",
                photographerUsername = "jezael",
                photographerProfileUrl = "",
                unsplashPageUrl = "",
                matchScorePercent = 96
            ),
            RemoteReferencePhoto(
                id = "2",
                title = "Blade Alleyway",
                thumbUrl = "",
                smallUrl = "",
                rawUrl = "",
                downloadLocationUrl = "",
                photographerName = "Pawel",
                photographerUsername = "pawel",
                photographerProfileUrl = "",
                unsplashPageUrl = "",
                matchScorePercent = 93
            ),
            RemoteReferencePhoto(
                id = "3",
                title = "Seoul Midnight",
                thumbUrl = "",
                smallUrl = "",
                rawUrl = "",
                downloadLocationUrl = "",
                photographerName = "Bundo",
                photographerUsername = "bundo",
                photographerProfileUrl = "",
                unsplashPageUrl = "",
                matchScorePercent = 91
            ),
            RemoteReferencePhoto(
                id = "4",
                title = "Warm Sodium St.",
                thumbUrl = "",
                smallUrl = "",
                rawUrl = "",
                downloadLocationUrl = "",
                photographerName = "Todd",
                photographerUsername = "todd",
                photographerProfileUrl = "",
                unsplashPageUrl = "",
                matchScorePercent = 88
            )
        )
        val thumbs = mapOf(
            "1" to createGradientBitmap(200, 200, 0xFF0A2E3D.toInt(), 0xFFD96B27.toInt(), 0xFF1B1B2F.toInt(), false),
            "2" to createGradientBitmap(200, 200, 0xFF1F1529.toInt(), 0xFFE07A2F.toInt(), 0xFF0D3B4C.toInt(), false),
            "3" to createGradientBitmap(200, 200, 0xFF121A2B.toInt(), 0xFFC95A2B.toInt(), 0xFFF2B880.toInt(), false),
            "4" to createGradientBitmap(200, 200, 0xFF2B1810.toInt(), 0xFFE69F45.toInt(), 0xFF172A3A.toInt(), false)
        )
        return StudioLiveUiState(
            activeTab = StudioLiveTab.EXPLORER,
            sourceBitmap = src,
            localColorAnalysis = LocalColorAnalysis(
                topColors = swatches,
                lighting = LightingFingerprint(0.24f, 0.56f, -0.35f, false),
                dominantHueDeg = 245f,
                analysisTimeMs = 12L
            ),
            harmonyMode = ColorHarmonyMode.COMPLEMENTARY,
            explorerHarmonyFilter = ExplorerHarmonyFilter.COMPLEMENTARY,
            harmonySwatches = swatches,
            unsplashColorTokens = listOf("orange", "yellow", "red", "teal", "purple"),
            selectedSwatchIndex = 0,
            selectedUnsplashColor = "orange",
            searchQuery = "tokyo neon night",
            activeMoodChips = setOf(ExplorerMoodChip.NIGHT),
            isUnsplashAvailable = true,
            quotaRemaining = 46,
            quotaLimit = 50,
            lastExplorerFromCache = true,
            remoteResults = photos,
            remoteThumbnails = thumbs
        )
    }

    fun screen3MatrixState(): StudioLiveUiState {
        val idLut = LutGenerator.generateIdentityGrid(17)
        val tiles = listOf(
            MatrixTileItem(
                id = "t1",
                label = "HM-MKL-HM",
                method = ColorTransferMethod.HM_MKL_HM,
                renderTimeMs = 8L,
                previewBitmap = createGradientBitmap(200, 260, 0xFF093545.toInt(), 0xFF1E4D5C.toInt(), 0xFFD97A2B.toInt()),
                rawLut = idLut,
                isAutoRecommended = true
            ),
            MatrixTileItem(
                id = "t2",
                label = "Look Transfer",
                method = ColorTransferMethod.LOOK,
                renderTimeMs = 9L,
                previewBitmap = createGradientBitmap(200, 260, 0xFF2B1C14.toInt(), 0xFF7A4E32.toInt(), 0xFFE8C07D.toInt()),
                rawLut = idLut
            ),
            MatrixTileItem(
                id = "t3",
                label = "OKLab Perceptuel",
                method = ColorTransferMethod.OKLAB,
                renderTimeMs = 7L,
                previewBitmap = createGradientBitmap(200, 260, 0xFF182A3A.toInt(), 0xFF3A5870.toInt(), 0xFFB87D4B.toInt()),
                rawLut = idLut
            ),
            MatrixTileItem(
                id = "t4",
                label = "Ambiance Douce",
                method = ColorTransferMethod.AMBIANCE,
                renderTimeMs = 7L,
                previewBitmap = createGradientBitmap(200, 260, 0xFF1F2438.toInt(), 0xFF4E547A.toInt(), 0xFFD49A7A.toInt()),
                rawLut = idLut
            )
        )
        return StudioLiveUiState(
            viewportMode = StudioViewportMode.MATRIX_2X2,
            activeTab = StudioLiveTab.LOOKS,
            matrixMode = MatrixCompareMode.FOUR_ALGOS,
            matrixTiles = tiles,
            selectedMatrixTileId = "t1",
            matrixTotalTimeMs = 18L
        )
    }

    fun screen4ComparatorAbState(): StudioLiveUiState {
        val slotA = createGradientBitmap(390, 560, 0xFF072C3D.toInt(), 0xFF0E6E85.toInt(), 0xFF2B194D.toInt())
        val slotB = createGradientBitmap(390, 560, 0xFF2D180E.toInt(), 0xFFB85D25.toInt(), 0xFFF2B872.toInt())
        return StudioLiveUiState(
            viewportMode = StudioViewportMode.AB_LUT,
            activeTab = StudioLiveTab.LOOKS,
            sourceBitmap = slotA,
            slotABitmap = slotA,
            gradedBitmap = slotB,
            intensity = 0.90f,
            filmstripItems = sampleFilmstrip(),
            pinnedSlotALutId = "tokyo",
            activeLutId = "kodak"
        )
    }

    fun screen5LooksLibraryState(): StudioLiveUiState {
        val src = createGradientBitmap(390, 340, 0xFF1A2636.toInt(), 0xFF2E435A.toInt(), 0xFF141C26.toInt())
        val graded = createGradientBitmap(390, 340, 0xFF2D180E.toInt(), 0xFFB85D25.toInt(), 0xFFF2B872.toInt())
        val presets = listOf(
            ColorimetryPreset(
                id = "p_blade",
                name = "Blade Amber",
                method = ColorTransferMethod.LOOK,
                paletteHexes = listOf("#093545", "#D97A2B", "#F2B872", "#1B263B")
            ),
            ColorimetryPreset(
                id = "p_kodak",
                name = "Kodak Gold",
                method = ColorTransferMethod.HM_MKL_HM,
                paletteHexes = listOf("#3A2418", "#9C6644", "#E8C07D", "#F4D58D")
            ),
            ColorimetryPreset(
                id = "p_nordic",
                name = "Nordic Ice",
                method = ColorTransferMethod.OKLAB,
                paletteHexes = listOf("#182838", "#415A77", "#A9BCD0", "#E0E1DD")
            )
        )
        return StudioLiveUiState(
            viewportMode = StudioViewportMode.ORIG_SPLIT,
            activeTab = StudioLiveTab.LOOKS,
            sourceBitmap = src,
            gradedBitmap = graded,
            previewRenderTimeMs = 8.1,
            filmstripItems = sampleFilmstrip(),
            savedPresets = presets,
            activeLutId = "p_blade"
        )
    }

    fun screen6LodRefiningState(): StudioLiveUiState {
        val src = createGradientBitmap(390, 340, 0xFF1A2636.toInt(), 0xFF2E435A.toInt(), 0xFF141C26.toInt())
        val graded = createGradientBitmap(390, 340, 0xFF093545.toInt(), 0xFFD97A2B.toInt(), 0xFF3D1E10.toInt())
        return StudioLiveUiState(
            viewportMode = StudioViewportMode.ORIG_SPLIT,
            activeTab = StudioLiveTab.SETTINGS,
            sourceBitmap = src,
            gradedBitmap = graded,
            previewRenderTimeMs = 9.4,
            currentLodTier = LodTier.LOD_2_HD,
            isRefiningLod = true,
            lodProgress = 0.68f,
            isExtractingRemoteLut = true,
            intensity = 0.85f,
            skinProtection = 0.70f,
            preserveLuminance = 0.45f,
            smoothSigma = 0.20f,
            filmstripItems = sampleFilmstrip(),
            activeLutId = "tokyo"
        )
    }

    fun screen7ExplorerLoadingState(): StudioLiveUiState {
        return screen2ExplorerState().copy(
            isLoadingExplorer = true,
            remoteResults = emptyList()
        )
    }

    fun screen8StudioV3CachedState(): StudioLiveUiState {
        val src = createGradientBitmap(390, 340, 0xFF1A2636.toInt(), 0xFF2E435A.toInt(), 0xFF141C26.toInt())
        val graded = createGradientBitmap(390, 340, 0xFF093545.toInt(), 0xFFD97A2B.toInt(), 0xFF3D1E10.toInt())
        return StudioLiveUiState(
            viewportMode = StudioViewportMode.ORIG_SPLIT,
            activeTab = StudioLiveTab.SETTINGS,
            sourceBitmap = src,
            gradedBitmap = graded,
            previewRenderTimeMs = 0.0,
            currentLodTier = LodTier.LOD_2_HD,
            isRefiningLod = false,
            lodProgress = 1.0f,
            isCacheHit = true,
            cacheUsedMb = 14,
            cacheMaxMb = 32,
            cachedLutIds = setOf("orig", "tokyo", "kodak"),
            intensity = 0.85f,
            skinProtection = 0.72f,
            preserveLuminance = 0.48f,
            neutralLock = 0.35f,
            preserveVivid = 0.30f,
            smoothSigma = 0.20f,
            filmstripItems = sampleFilmstrip(),
            activeLutId = "tokyo"
        )
    }

    fun screen9ConsolidatedV4State(): StudioLiveUiState {
        val idLut = LutGenerator.generateIdentityGrid(17)
        val src = createGradientBitmap(390, 340, 0xFF1A2636.toInt(), 0xFF2E435A.toInt(), 0xFF141C26.toInt())
        val graded = createGradientBitmap(390, 340, 0xFF093545.toInt(), 0xFFD97A2B.toInt(), 0xFF3D1E10.toInt())
        val filmstrip = listOf(
            FilmstripLutItem(
                id = "orig",
                label = "Orig",
                methodKey = ColorTransferMethod.LOOK.key,
                intensity = 0f,
                rawLut = idLut,
                lutSize = 17,
                previewBitmap = src,
                isOriginal = true
            ),
            FilmstripLutItem(
                id = "ref_live",
                label = "Tokyo Neon",
                methodKey = ColorTransferMethod.LOOK.key,
                intensity = 0.82f,
                rawLut = idLut,
                lutSize = 33,
                previewBitmap = graded,
                sourceKind = UnifiedSourceKind.UNSPLASH,
                matchScorePercent = 96
            )
        )
        return StudioLiveUiState(
            viewportMode = StudioViewportMode.ORIG_SPLIT,
            activeTab = StudioLiveTab.SETTINGS,
            activeSourceId = "recent_1",
            sourceBitmap = src,
            gradedBitmap = graded,
            previewRenderTimeMs = 6.2,
            currentLodTier = LodTier.LOD_2_HD,
            isCacheHit = true,
            cacheUsedMb = 12,
            cacheMaxMb = 32,
            autoProfile = AutoLutProfile.BALANCED,
            activeMethod = ColorTransferMethod.LOOK,
            intensity = 0.82f,
            skinProtection = 0.72f,
            preserveLuminance = 0.48f,
            neutralLock = 0.35f,
            preserveVivid = 0.30f,
            smoothSigma = 0.15f,
            hasFaceDetected = true,
            filmstripItems = filmstrip,
            activeLutId = "ref_live"
        )
    }

    fun screen10UnifiedExplorerV4State(): StudioLiveUiState {
        val base = screen2ExplorerState()
        val cat1 = CatalogReferenceItem(
            id = "cat_tokyo",
            title = "Tokyo Rain Neon",
            category = "night",
            refPath = "catalog/tokyo.webp",
            thumbPath = "catalog/tokyo_thumb.webp",
            orientation = "portrait",
            lightingTag = "night",
            meanLuma = 0.25f,
            contrastStd = 0.52f,
            chromaMean = 0.14f,
            warmthBias = -0.2f,
            isMonochrome = false,
            hasSkinFriendlyPalette = true,
            dominantHexes = listOf("#093545", "#D97A2B"),
            dominantHues = listOf(195f, 28f),
            colorTags = listOf("teal", "orange"),
            complementaryTags = listOf("orange", "teal"),
            labels = listOf("cyberpunk", "night")
        )
        val cat2 = cat1.copy(
            id = "cat_nordic",
            title = "Nordic Glacier Ice",
            lightingTag = "overcast",
            dominantHexes = listOf("#182838", "#A9BCD0")
        )
        val unified = listOf(
            UnifiedExplorerItem(
                id = "cat_tokyo",
                title = "Tokyo Rain Neon",
                sourceKind = UnifiedSourceKind.LOCAL,
                matchScorePercent = 96,
                dominantHexes = cat1.dominantHexes,
                lightingTag = cat1.lightingTag,
                catalogItem = cat1
            ),
            UnifiedExplorerItem(
                id = "unsp_1",
                title = "Blade Alleyway",
                sourceKind = UnifiedSourceKind.UNSPLASH,
                matchScorePercent = 93,
                dominantHexes = listOf("#E07A2F", "#0D3B4C"),
                remotePhoto = base.remoteResults[1]
            ),
            UnifiedExplorerItem(
                id = "cat_nordic",
                title = "Nordic Glacier Ice",
                sourceKind = UnifiedSourceKind.R2,
                matchScorePercent = 91,
                dominantHexes = cat2.dominantHexes,
                lightingTag = cat2.lightingTag,
                catalogItem = cat2
            ),
            UnifiedExplorerItem(
                id = "unsp_2",
                title = "Seoul Midnight",
                sourceKind = UnifiedSourceKind.UNSPLASH,
                matchScorePercent = 89,
                dominantHexes = listOf("#C95A2B", "#121A2B"),
                remotePhoto = base.remoteResults[2]
            )
        )
        return base.copy(
            isUnsplashConfigured = true,
            explorerMixFilter = ExplorerMixFilter.MIX_ALL,
            unifiedExplorerItems = unified,
            catalogThumbnails = mapOf(
                "cat_tokyo" to createGradientBitmap(200, 200, 0xFF0A2E3D.toInt(), 0xFFD96B27.toInt(), 0xFF1B1B2F.toInt(), false),
                "cat_nordic" to createGradientBitmap(200, 200, 0xFF182838.toInt(), 0xFF415A77.toInt(), 0xFFA9BCD0.toInt(), false)
            )
        )
    }

    fun screen11MatrixModularV4State(): StudioLiveUiState {
        val base = screen3MatrixState()
        val updatedTiles = base.matrixTiles.mapIndexed { idx, tile ->
            tile.copy(
                slotIndex = idx,
                lutId = if (idx % 2 == 0) "tokyo" else "kodak",
                label = if (idx % 2 == 0) "Tokyo" else "Kodak",
                overrideParams = if (idx == 0) {
                    TileSliderOverrides(
                        intensity = 0.85f,
                        skinProtection = 0.72f,
                        preserveLuminance = 0.50f,
                        neutralLock = 0.35f,
                        preserveVivid = 0.30f,
                        smoothSigma = 0.10f
                    )
                } else {
                    null
                }
            )
        }
        return base.copy(
            matrixMode = MatrixCompareMode.CUSTOM,
            matrixTiles = updatedTiles,
            filmstripItems = sampleFilmstrip()
        )
    }

    fun sampleRecentPhotosForPreview(): List<RecentSourcePhoto> = listOf(
        RecentSourcePhoto("r1", "Portrait Nuit", "", null, null, 4000L),
        RecentSourcePhoto("r2", "Plage Golden", "", null, null, 3000L),
        RecentSourcePhoto("r3", "Rue Tokyo", "", null, null, 2000L),
        RecentSourcePhoto("r4", "Atelier Sun", "", null, null, 1000L)
    )

    fun sampleRecentThumbsForPreview(): Map<String, Bitmap> = mapOf(
        "r1" to createGradientBitmap(128, 128, 0xFF1A2636.toInt(), 0xFF2E435A.toInt(), 0xFF141C26.toInt(), false),
        "r2" to createGradientBitmap(128, 128, 0xFF3A2418.toInt(), 0xFFE8C07D.toInt(), 0xFFF4D58D.toInt(), false),
        "r3" to createGradientBitmap(128, 128, 0xFF0A2E3D.toInt(), 0xFFD96B27.toInt(), 0xFF1B1B2F.toInt(), false),
        "r4" to createGradientBitmap(128, 128, 0xFF2C1810.toInt(), 0xFFB85C38.toInt(), 0xFFE09F3E.toInt(), false)
    )

    fun samplePresetsForLandingPreview(): List<ColorimetryPreset> = listOf(
        ColorimetryPreset(
            id = "p_tokyo",
            name = "Tokyo Neon",
            method = ColorTransferMethod.LOOK,
            lutSize = LutSize.STANDARD,
            paletteHexes = listOf("#0A2E3D", "#D96B27", "#1B1B2F", "#F2B880")
        ),
        ColorimetryPreset(
            id = "p_kodak",
            name = "Kodak 2383",
            method = ColorTransferMethod.HM_MKL_HM,
            lutSize = LutSize.STANDARD,
            paletteHexes = listOf("#2B1810", "#E69F45", "#5C3D2E", "#F4D58D")
        ),
        ColorimetryPreset(
            id = "p_nordic",
            name = "Nordic Ice",
            method = ColorTransferMethod.MKL,
            lutSize = LutSize.STANDARD,
            paletteHexes = listOf("#182838", "#415A77", "#A9BCD0", "#E0E1DD")
        ),
        ColorimetryPreset(
            id = "p_golden",
            name = "Golden Hour",
            method = ColorTransferMethod.REINHARD,
            lutSize = LutSize.STANDARD,
            paletteHexes = listOf("#3A2418", "#C87D32", "#E8C07D", "#F4D58D")
        )
    )

    fun sampleReferenceInfoTarget(): ReferenceInfoTarget = ReferenceInfoTarget(
        id = "cat_tokyo",
        title = "Tokyo Rain Neon",
        sourceKind = UnifiedSourceKind.LOCAL,
        matchScorePercent = 96,
        paletteHexes = listOf("#093545", "#0E6E85", "#D97A2B", "#F2B872", "#1B1B2F"),
        lightingTag = "night",
        meanLuma = 0.25f,
        contrastStd = 0.52f,
        hasSkinFriendlyPalette = true,
        filmstripItemId = "ref_live"
    )

    fun screen13ReglagesV5State(): StudioLiveUiState =
        screen9ConsolidatedV4State().copy(
            activeTab = StudioLiveTab.SETTINGS,
            viewportMode = StudioViewportMode.ORIG_SPLIT,
            autoProfile = AutoLutProfile.BALANCED,
            intensity = 0.82f,
            skinProtection = 0.72f,
            preserveLuminance = 0.48f,
            neutralLock = 0.35f,
            preserveVivid = 0.20f,
            smoothSigma = 0.15f
        )

    fun screen14ZonesV5State(): StudioLiveUiState {
        val base = screen9ConsolidatedV4State()
        val srcZones = listOf(
            ZoneInfo(0, "#141C26", 0.22f, 0.0f, listOf(0.18f, 0.0f, -0.02f), name = "Ombres"),
            ZoneInfo(1, "#2C435E", 0.25f, 0.25f, listOf(0.35f, -0.01f, -0.05f), name = "Bas-mids"),
            ZoneInfo(2, "#4F6D8A", 0.28f, 0.50f, listOf(0.52f, -0.02f, -0.06f), name = "Moyens"),
            ZoneInfo(3, "#A8BDD4", 0.15f, 0.75f, listOf(0.78f, -0.01f, -0.03f), name = "Hauts"),
            ZoneInfo(4, "#EDF2F7", 0.10f, 1.0f, listOf(0.95f, 0.0f, -0.01f), name = "Blancs")
        )
        val refZones = listOf(
            ZoneInfo(0, "#0A2E3D", 0.20f, 0.0f, listOf(0.22f, -0.03f, -0.04f), name = "Ombres"),
            ZoneInfo(1, "#18536B", 0.24f, 0.25f, listOf(0.38f, -0.04f, -0.06f), name = "Bas-mids"),
            ZoneInfo(2, "#D97A2B", 0.30f, 0.50f, listOf(0.64f, 0.09f, 0.12f), name = "Moyens"),
            ZoneInfo(3, "#F2B880", 0.16f, 0.75f, listOf(0.80f, 0.04f, 0.08f), name = "Hauts"),
            ZoneInfo(4, "#FDE8D0", 0.10f, 1.0f, listOf(0.93f, 0.01f, 0.03f), name = "Blancs")
        )
        val links = srcZones.indices.map { i ->
            ZoneLink(
                sourceZone = i,
                targets = mapOf(i.toString() to 0.92f),
                strength = 1.0f,
                locked = false,
                primaryTarget = i,
                similarity = 0.92f
            )
        }
        val summary = ZoneTransferSummary(
            sourceZoneIds = srcZones.map { it.id },
            referenceZoneIds = refZones.map { it.id },
            analysisId = "preview_zones",
            method = "zones",
            correspondence = links,
            sourceZones = srcZones,
            referenceZones = refZones
        )
        val maskBitmap = createGradientBitmap(
            width = 128,
            height = 128,
            c0 = 0xFF121212.toInt(),
            c1 = 0xFFFFFFFF.toInt(),
            c2 = 0xFF121212.toInt(),
            withPortraitGlow = false
        )
        return base.copy(
            activeTab = StudioLiveTab.ZONES,
            viewportMode = StudioViewportMode.ORIG_SPLIT,
            zoneSourceAnalysis = ZonePaletteAnalysis(5, emptyList(), emptyList()),
            zoneReferenceAnalysis = ZonePaletteAnalysis(5, emptyList(), emptyList()),
            zoneTransferSummary = summary,
            selectedZoneIndex = 2,
            selectedZoneWeight = 0.75f,
            zoneWeights = mapOf(2 to 0.75f),
            isZoneMaskVisible = true,
            zoneMaskBitmap = maskBitmap,
            zoneMaskPath = "preview_mask_2.png"
        )
    }

    fun screen15ExplorerV5State(): StudioLiveUiState {
        val base = screen10UnifiedExplorerV4State()
        val dedupedSwatches = listOf(
            OklchColor(0.70f, 0.16f, 55f, 0.35f, "#E67E22"),
            OklchColor(0.62f, 0.12f, 185f, 0.25f, "#2E9A8C"),
            OklchColor(0.55f, 0.16f, 255f, 0.20f, "#2B6CB0"),
            OklchColor(0.58f, 0.18f, 28f, 0.20f, "#D95338")
        )
        val extraCards = listOf(
            base.unifiedExplorerItems[0].copy(id = "v5_1", title = "Tokyo 014", matchScorePercent = 97),
            base.unifiedExplorerItems[1].copy(id = "v5_2", title = "Shinjuku", matchScorePercent = 95, remotePhoto = null),
            base.unifiedExplorerItems[2].copy(id = "v5_3", title = "Blade 08", matchScorePercent = 92),
            base.unifiedExplorerItems[3].copy(id = "v5_4", title = "Seoul Night", matchScorePercent = 89, remotePhoto = null),
            base.unifiedExplorerItems[0].copy(id = "v5_5", title = "Nordic 03", matchScorePercent = 86),
            base.unifiedExplorerItems[2].copy(id = "v5_6", title = "Amber St", matchScorePercent = 84)
        )
        return base.copy(
            activeTab = StudioLiveTab.EXPLORER,
            searchQuery = "",
            isSearchFocused = false,
            harmonySwatches = dedupedSwatches,
            unsplashColorTokens = listOf("orange", "teal", "blue", "red"),
            selectedSwatchIndex = 0,
            selectedUnsplashColor = "orange",
            unifiedExplorerItems = extraCards
        )
    }

    fun sampleGalleryImagesForV7Preview(): List<com.stealzalut.mobile.data.model.SavedGradedImage> = listOf(
        com.stealzalut.mobile.data.model.SavedGradedImage(
            id = "g1",
            filePath = "",
            themeName = "Amber Street",
            intensity = 0.78f,
            paletteHexes = listOf("#0A2E3D", "#D96B27", "#F2A94C", "#2B1810", "#14181F")
        ),
        com.stealzalut.mobile.data.model.SavedGradedImage(
            id = "g2",
            filePath = "",
            themeName = "Tokyo Neon",
            intensity = 0.82f,
            paletteHexes = listOf("#093545", "#1B4D5C", "#D97A2B", "#E8B48A", "#14181F")
        ),
        com.stealzalut.mobile.data.model.SavedGradedImage(
            id = "g3",
            filePath = "",
            themeName = "Cyber Dusk",
            intensity = 0.90f,
            paletteHexes = listOf("#1F1529", "#E07A2F", "#6B2D5C", "#F2B880", "#0E0E11")
        ),
        com.stealzalut.mobile.data.model.SavedGradedImage(id = "g4", filePath = "", themeName = "Nordic Ice", intensity = 0.72f),
        com.stealzalut.mobile.data.model.SavedGradedImage(id = "g5", filePath = "", themeName = "Emerald Film", intensity = 0.85f),
        com.stealzalut.mobile.data.model.SavedGradedImage(id = "g6", filePath = "", themeName = "Kodak Gold", intensity = 0.80f),
        com.stealzalut.mobile.data.model.SavedGradedImage(id = "g7", filePath = "", themeName = "Deep Teal", intensity = 0.75f),
        com.stealzalut.mobile.data.model.SavedGradedImage(id = "g8", filePath = "", themeName = "Terracotta", intensity = 0.68f),
        com.stealzalut.mobile.data.model.SavedGradedImage(id = "g9", filePath = "", themeName = "Midnight", intensity = 0.92f),
        com.stealzalut.mobile.data.model.SavedGradedImage(id = "g10", filePath = "", themeName = "Steel Blue", intensity = 0.70f),
        com.stealzalut.mobile.data.model.SavedGradedImage(id = "g11", filePath = "", themeName = "Sunset Burn", intensity = 0.88f),
        com.stealzalut.mobile.data.model.SavedGradedImage(id = "g12", filePath = "", themeName = "Forest Matte", intensity = 0.76f)
    )

    fun sampleGalleryBitmapsForV7Preview(): Map<String, Bitmap> = mapOf(
        "g1" to createGradientBitmap(240, 240, 0xFF0A2E3D.toInt(), 0xFFD96B27.toInt(), 0xFF1B1B2F.toInt(), false),
        "g2" to createGradientBitmap(240, 240, 0xFF093545.toInt(), 0xFF1B4D5C.toInt(), 0xFFD97A2B.toInt(), true),
        "g3" to createGradientBitmap(240, 240, 0xFF1F1529.toInt(), 0xFFE07A2F.toInt(), 0xFF2B1810.toInt(), false),
        "g4" to createGradientBitmap(240, 240, 0xFF182838.toInt(), 0xFFA9BCD0.toInt(), 0xFF243040.toInt(), false),
        "g5" to createGradientBitmap(240, 240, 0xFF142921.toInt(), 0xFF3B7A57.toInt(), 0xFF1B2A22.toInt(), false),
        "g6" to createGradientBitmap(240, 240, 0xFF2B1810.toInt(), 0xFFE69F45.toInt(), 0xFF3A2418.toInt(), false),
        "g7" to createGradientBitmap(240, 240, 0xFF093545.toInt(), 0xFF1E6E85.toInt(), 0xFF0A2E3D.toInt(), false),
        "g8" to createGradientBitmap(240, 240, 0xFF2D180E.toInt(), 0xFFB85D25.toInt(), 0xFF3D1E10.toInt(), false),
        "g9" to createGradientBitmap(240, 240, 0xFF121A2B.toInt(), 0xFF8A4FFF.toInt(), 0xFF1A1F36.toInt(), false),
        "g10" to createGradientBitmap(240, 240, 0xFF243040.toInt(), 0xFF6B8EAE.toInt(), 0xFF1A2636.toInt(), false),
        "g11" to createGradientBitmap(240, 240, 0xFF3D1E10.toInt(), 0xFFD97A2B.toInt(), 0xFF2B1810.toInt(), false),
        "g12" to createGradientBitmap(240, 240, 0xFF1B2A22.toInt(), 0xFF52B788.toInt(), 0xFF142921.toInt(), false)
    )

    fun sampleGalleryOriginalsForV7Preview(): Map<String, Bitmap> = mapOf(
        "g2" to createGradientBitmap(240, 240, 0xFF1B3B5A.toInt(), 0xFF2C5E8A.toInt(), 0xFF1B3B5A.toInt(), true)
    )

    fun sampleAppSettingsForV7Preview(): com.stealzalut.mobile.data.model.AppSettings =
        com.stealzalut.mobile.data.model.AppSettings(
            defaultLutSize = LutSize.STANDARD,
            defaultMethod = ColorTransferMethod.LOOK,
            selectedThemeId = com.stealzalut.mobile.ui.theme.AppThemes.DEFAULT_THEME_ID,
            exportColorSpace = "srgb",
            exportFormat = "JPEG",
            exportQuality = 95
        )
}
