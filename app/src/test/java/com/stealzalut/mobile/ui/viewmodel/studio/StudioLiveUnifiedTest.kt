package com.stealzalut.mobile.ui.viewmodel.studio

import com.stealzalut.engine.analysis.OklchColor
import com.stealzalut.engine.autoedit.AutoLutCalibrator
import com.stealzalut.engine.autoedit.CandidateTransferMethod
import com.stealzalut.engine.lut.CubeExporter
import com.stealzalut.engine.lut.CubeParser
import com.stealzalut.engine.lut.LutGenerator
import com.stealzalut.engine.zones.Zone
import com.stealzalut.engine.zones.ZonePalette
import com.stealzalut.engine.zones.fitZoneTransfer
import com.stealzalut.mobile.data.model.ColorTransferMethod
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.File

class StudioLiveUnifiedTest {

    private fun solidImage(w: Int, h: Int, r: Int, g: Int, b: Int): ByteArray {
        val out = ByteArray(w * h * 3)
        for (i in 0 until w * h) {
            out[i * 3] = ((r + (i % 17)) and 0xFF).toByte()
            out[i * 3 + 1] = ((g + (i % 13)) and 0xFF).toByte()
            out[i * 3 + 2] = ((b + (i % 19)) and 0xFF).toByte()
        }
        return out
    }

    @Test
    fun `four algos candidate LUTs differ across methods and export cleanly as valid 3D cube`() {
        val src = solidImage(32, 32, 40, 80, 120)
        val ref = solidImage(32, 32, 180, 100, 50)

        val candidates = AutoLutCalibrator.buildCandidateRawLuts(
            sourceRgb = src,
            srcW = 32,
            srcH = 32,
            refRgb = ref,
            refW = 32,
            refH = 32,
            lutSize = 17
        )

        assertEquals(4, candidates.size)
        val lookLut = candidates[CandidateTransferMethod.LOOK]!!
        val hmLut = candidates[CandidateTransferMethod.HM_MKL_HM]!!
        assertFalse(lookLut.contentEquals(hmLut), "LOOK and HM-MKL-HM LUTs must be distinct")

        val cubeText = CubeExporter.exportCube(lookLut, 17, "Unified_Test")
        val parsed = CubeParser.parse(cubeText.byteInputStream())
        assertEquals(17, parsed.size)
        assertEquals(17 * 17 * 17 * 3, parsed.data.size)
    }

    @Test
    fun `studio live ui state defaults to orig split settings tab and clean empty filmstrip`() {
        val state = StudioLiveUiState()
        assertFalse(state.isExportSheetVisible)
        assertEquals(StudioViewportMode.ORIG_SPLIT, state.viewportMode)
        assertEquals(StudioLiveTab.SETTINGS, state.activeTab)
        assertEquals(StudioExportResolution.UHD_4K, state.exportResolution)
        assertEquals(StudioExportFormat.JPEG, state.exportFormat)
        assertEquals(0.82f, state.slotAIntensity)
        assertTrue(state.activePaletteHexes.isEmpty())
        assertTrue(state.filmstripItems.isEmpty())

        val identity = LutGenerator.generateIdentityGrid(17)
        val withPalette = state.copy(
            filmstripItems = listOf(
                FilmstripLutItem(
                    id = "item_1",
                    label = "Tokyo",
                    methodKey = "look",
                    intensity = 0.8f,
                    rawLut = identity,
                    lutSize = 17,
                    paletteHexes = listOf("#FFB300", "#00E5FF")
                )
            ),
            activeLutId = "item_1"
        )
        assertEquals(listOf("#FFB300", "#00E5FF"), withPalette.activePaletteHexes)
    }

    @Test
    fun `resolveStudioBackAction follows strict V4 priority hierarchy`() {
        assertEquals(
            StudioBackAction.CLOSE_RECENT_PHOTOS_SHEET,
            resolveStudioBackAction(
                isRecentPhotosSheetVisible = true,
                hasInspectedReferenceInfo = true,
                isExportSheetVisible = true,
                activeTab = StudioLiveTab.EXPLORER,
                viewportMode = StudioViewportMode.MATRIX_2X2
            )
        )
        assertEquals(
            StudioBackAction.CLOSE_REFERENCE_INFO_SHEET,
            resolveStudioBackAction(
                hasInspectedReferenceInfo = true,
                isExportSheetVisible = true,
                activeTab = StudioLiveTab.EXPLORER
            )
        )
        assertEquals(
            StudioBackAction.CLOSE_MATRIX_TILE_CONFIG,
            resolveStudioBackAction(
                hasEditingMatrixConfig = true,
                hasEditingMatrixSliders = true,
                viewportMode = StudioViewportMode.MATRIX_2X2
            )
        )
        assertEquals(
            StudioBackAction.CLOSE_MATRIX_TILE_SLIDERS,
            resolveStudioBackAction(
                hasEditingMatrixSliders = true,
                viewportMode = StudioViewportMode.MATRIX_2X2
            )
        )
        assertEquals(
            StudioBackAction.CLOSE_EXPORT_SHEET,
            resolveStudioBackAction(
                isExportSheetVisible = true,
                activeTab = StudioLiveTab.EXPLORER,
                viewportMode = StudioViewportMode.MATRIX_2X2
            )
        )
        assertEquals(
            StudioBackAction.SWITCH_TO_LOOKS_TAB,
            resolveStudioBackAction(
                activeTab = StudioLiveTab.EXPLORER,
                viewportMode = StudioViewportMode.AB_LUT
            )
        )
        assertEquals(
            StudioBackAction.SWITCH_TO_ORIG_SPLIT,
            resolveStudioBackAction(
                activeTab = StudioLiveTab.LOOKS,
                viewportMode = StudioViewportMode.AB_LUT
            )
        )
        assertEquals(
            StudioBackAction.SWITCH_TO_ORIG_SPLIT,
            resolveStudioBackAction(
                activeTab = StudioLiveTab.ZONES,
                viewportMode = StudioViewportMode.MATRIX_2X2
            )
        )
        assertEquals(
            StudioBackAction.PROMPT_EXIT_STUDIO,
            resolveStudioBackAction(
                activeTab = StudioLiveTab.SETTINGS,
                viewportMode = StudioViewportMode.ORIG_SPLIT
            )
        )
    }

    @Test
    fun `removeFilmstripItemFromList protects orig and updates active and slot A fallbacks`() {
        val idLut = LutGenerator.generateIdentityGrid(17)
        val orig = FilmstripLutItem("orig", "Orig", "look", 0f, idLut, isOriginal = true)
        val lookA = FilmstripLutItem("a", "Look A", "look", 0.8f, idLut)
        val lookB = FilmstripLutItem("b", "Look B", "oklab", 0.9f, idLut)
        val items = listOf(orig, lookA, lookB)

        val unchanged = removeFilmstripItemFromList(items, activeLutId = "a", pinnedSlotALutId = "b", removeId = "orig")
        assertEquals(3, unchanged.first.size)

        val removedActiveAndPinned = removeFilmstripItemFromList(items, activeLutId = "b", pinnedSlotALutId = "b", removeId = "b")
        assertEquals(listOf("orig", "a"), removedActiveAndPinned.first.map { it.id })
        assertEquals("a", removedActiveAndPinned.second)
        assertEquals("a", removedActiveAndPinned.third)

        val removedLast = removeFilmstripItemFromList(listOf(orig, lookA), activeLutId = "a", pinnedSlotALutId = "a", removeId = "a")
        assertEquals(listOf("orig"), removedLast.first.map { it.id })
        assertEquals("orig", removedLast.second)
        assertNull(removedLast.third)
    }

    @Test
    fun `promoteTileToStudioState transfers overrides LUT and algorithm into studio settings`() {
        val idLut = LutGenerator.generateIdentityGrid(17)
        val tileLut = FloatArray(idLut.size) { 0.42f }
        val base = StudioLiveUiState(
            viewportMode = StudioViewportMode.MATRIX_2X2,
            activeTab = StudioLiveTab.LOOKS,
            filmstripItems = listOf(
                FilmstripLutItem("orig", "Orig", "look", 0f, idLut, isOriginal = true),
                FilmstripLutItem("tokyo", "Tokyo", "look", 0.8f, idLut)
            ),
            activeLutId = "orig",
            editingMatrixConfigTileId = "t1",
            editingMatrixSlidersTileId = "t1"
        )
        val tile = MatrixTileItem(
            id = "t1",
            label = "Tokyo",
            method = ColorTransferMethod.HM_MKL_HM,
            renderTimeMs = 4L,
            previewBitmap = null,
            rawLut = tileLut,
            slotIndex = 0,
            lutId = "tokyo",
            overrideParams = TileSliderOverrides(
                intensity = 0.91f,
                skinProtection = 0.65f,
                preserveLuminance = 0.55f,
                neutralLock = 0.25f,
                preserveVivid = 0.40f,
                smoothSigma = 0.12f
            )
        )

        val promoted = promoteTileToStudioState(tile, base)
        assertEquals("tokyo", promoted.activeLutId)
        assertEquals(ColorTransferMethod.HM_MKL_HM, promoted.activeMethod)
        assertEquals(0.91f, promoted.intensity)
        assertEquals(0.65f, promoted.skinProtection)
        assertEquals(0.55f, promoted.preserveLuminance)
        assertEquals(0.25f, promoted.neutralLock)
        assertEquals(0.40f, promoted.preserveVivid)
        assertEquals(0.12f, promoted.smoothSigma)
        assertEquals(StudioViewportMode.ORIG_SPLIT, promoted.viewportMode)
        assertEquals(StudioLiveTab.SETTINGS, promoted.activeTab)
        assertNull(promoted.editingMatrixConfigTileId)
        assertNull(promoted.editingMatrixSlidersTileId)
    }

    @Test
    fun `V5 bottom tab order is Looks, Settings, Zones, Explorer and search focus handles back priority`() {
        assertEquals(
            listOf(
                StudioLiveTab.LOOKS,
                StudioLiveTab.SETTINGS,
                StudioLiveTab.ZONES,
                StudioLiveTab.EXPLORER
            ),
            StudioLiveTab.entries
        )
        assertFalse(StudioLiveUiState().isSearchFocused)

        assertEquals(
            StudioBackAction.CLOSE_EXPLORER_SEARCH,
            resolveStudioBackAction(
                isExplorerSearchFocused = true,
                activeTab = StudioLiveTab.EXPLORER,
                viewportMode = StudioViewportMode.AB_LUT
            )
        )
        assertEquals(
            StudioBackAction.SWITCH_TO_LOOKS_TAB,
            resolveStudioBackAction(
                isExplorerSearchFocused = false,
                activeTab = StudioLiveTab.EXPLORER
            )
        )
    }

    @Test
    fun `deduplicateSwatchesByToken removes duplicate token strings preserving dominant order`() {
        val swatches = listOf(
            OklchColor(0.55f, 0.16f, 250f, 0.35f, "#1E5AA8"),
            OklchColor(0.62f, 0.14f, 260f, 0.25f, "#3B7AD9"),
            OklchColor(0.70f, 0.18f, 52f, 0.20f, "#E67E22"),
            OklchColor(0.75f, 0.15f, 60f, 0.12f, "#F29D4B"),
            OklchColor(0.60f, 0.12f, 185f, 0.08f, "#2E9A8C")
        )
        val tokens = listOf("blue", "blue", "orange", "orange", "teal")

        val (dedupedColors, dedupedTokens) = deduplicateSwatchesByToken(swatches, tokens)
        assertEquals(listOf("blue", "orange", "teal"), dedupedTokens)
        assertEquals(3, dedupedColors.size)
        assertEquals("#1E5AA8", dedupedColors[0].hex)
        assertEquals("#E67E22", dedupedColors[1].hex)
        assertEquals("#2E9A8C", dedupedColors[2].hex)
    }

    @Test
    fun `studio explorer and zones strings across EN FR ES contain zero emojis`() {
        val resRoot = listOf(File("src/main/res"), File("app/src/main/res"))
            .firstOrNull { it.isDirectory }
            ?: error("Could not locate Android res directory")
        val emojiRegex = Regex("[\\u2600-\\u27BF]|\\uD83C[\\uDF00-\\uDFFF]|\\uD83D[\\uDC00-\\uDEFF]|\\uD83E[\\uDD00-\\uDDFF]")
        val files = listOf("values/strings.xml", "values-fr/strings.xml", "values-es/strings.xml")
            .map { File(resRoot, it) }

        files.forEach { file ->
            assertTrue(file.isFile, "Missing ${file.path}")
            val studioLines = file.readLines(Charsets.UTF_8).filter { line ->
                line.contains("studio_") || line.contains("explorer_") ||
                    line.contains("ref_info_") || line.contains("matrix_") || line.contains("recent_photos_")
            }
            val violations = studioLines.filter { emojiRegex.containsMatchIn(it) }
            assertTrue(violations.isEmpty(), "Emoji found in ${file.name}: $violations")
        }
    }

    @Test
    fun `file_paths xml declares both shared_luts and stealzalut_exports cache paths`() {
        val xmlRoots = listOf(File("src/main/res/xml/file_paths.xml"), File("app/src/main/res/xml/file_paths.xml"))
        val xmlFile = xmlRoots.firstOrNull { it.isFile } ?: error("Missing file_paths.xml")
        val content = xmlFile.readText(Charsets.UTF_8)
        assertTrue(content.contains("shared_luts/"), "Expected shared_luts/ cache-path in file_paths.xml")
        assertTrue(content.contains("stealzalut_exports/"), "Expected stealzalut_exports/ cache-path in file_paths.xml")
    }

    @Test
    fun `applyLutToRgbProxy buildZoneMaskRgb and fitZoneTransfer zoneWeights modulate output deterministically`() {
        val w = 12
        val h = 12
        val srcRgb = solidImage(w, h, 35, 70, 120)
        val refRgb = solidImage(w, h, 210, 110, 45)
        val warmLut = LutGenerator.generateIdentityGrid(9).also { grid ->
            for (i in grid.indices step 3) {
                grid[i] = (grid[i] + 0.25f).coerceAtMost(1f)
                grid[i + 2] = (grid[i + 2] - 0.15f).coerceAtLeast(0f)
            }
        }
        val proxyTarget = applyLutToRgbProxy(srcRgb, warmLut, 9)
        assertEquals(srcRgb.size, proxyTarget.size)
        assertFalse(proxyTarget.contentEquals(srcRgb), "LUT proxy should transform pixels")

        val palette = ZonePalette(
            zones = listOf(
                Zone(1, floatArrayOf(0.2f, 0f, 0f), FloatArray(9), 0.5f, 0.2f, 0.2f to 0.2f, floatArrayOf(0f, 0f, 1f, 0.5f), "#101010"),
                Zone(2, floatArrayOf(0.6f, 0f, 0f), FloatArray(9), 0.5f, 0.8f, 0.7f to 0.7f, floatArrayOf(0f, 0.5f, 1f, 1f), "#808080")
            ),
            labels = IntArray(w * h) { if (it < (w * h) / 2) 2 else 1 },
            width = w,
            height = h
        )
        val (bwMask, mw, mh) = buildZoneMaskRgb(srcRgb, w, h, palette, zoneIndex = 1, mode = "bw")
        assertEquals(w, mw)
        assertEquals(h, mh)
        assertEquals(255, bwMask[0].toInt() and 0xFF)
        assertEquals(18, bwMask[((w * h) / 2) * 3].toInt() and 0xFF)

        val zeroWeights = (1..3).associateWith { 0f }
        val fullWeights = (1..3).associateWith { 1f }
        val modelZero = fitZoneTransfer(
            source = srcRgb,
            srcW = w,
            srcH = h,
            reference = refRgb,
            refW = w,
            refH = h,
            zoneCount = 3,
            zoneWeights = zeroWeights
        )
        val modelFull = fitZoneTransfer(
            source = srcRgb,
            srcW = w,
            srcH = h,
            reference = refRgb,
            refW = w,
            refH = h,
            zoneCount = 3,
            zoneWeights = fullWeights
        )
        val probeLab = modelZero.source.zones.first().mean
        val dispZero = modelZero.displacement(probeLab)
        val dispFull = modelFull.displacement(probeLab)
        val zeroMag = kotlin.math.abs(dispZero[0]) + kotlin.math.abs(dispZero[1]) + kotlin.math.abs(dispZero[2])
        val fullMag = kotlin.math.abs(dispFull[0]) + kotlin.math.abs(dispFull[1]) + kotlin.math.abs(dispFull[2])
        assertTrue(zeroMag < 0.02f, "Zero zone weights should return zone centroid toward source, got $zeroMag")
        assertTrue(fullMag > 0.05f, "Full weight should produce significant OKLab displacement, got $fullMag")

        val lut1 = modelFull.bakeIdentityLutFast(17, emptyMap())
        val lut0 = modelFull.bakeIdentityLutFast(17, mapOf(modelFull.source.zones.first().id to 0f))
        val lut1Back = modelFull.bakeIdentityLutFast(17, mapOf(modelFull.source.zones.first().id to 1f))
        assertFalse(lut0.contentEquals(lut1))
        assertEquals(lut1.size, lut1Back.size)
        for (i in lut1.indices) {
            assertTrue(kotlin.math.abs(lut1[i] - lut1Back[i]) < 1e-6f)
        }
    }
}
