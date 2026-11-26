package com.stealzalut.mobile.ui.viewmodel.studio

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import androidx.compose.runtime.Immutable
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.stealzalut.engine.analysis.ColorHarmonyMode
import com.stealzalut.engine.analysis.LocalColorAnalysis
import com.stealzalut.engine.analysis.LocalColorAnalyzer
import com.stealzalut.engine.analysis.OklchColor
import com.stealzalut.engine.autoedit.AutoLutCalibrator
import com.stealzalut.engine.autoedit.AutoLutProfile
import com.stealzalut.engine.autoedit.CandidateTransferMethod
import com.stealzalut.engine.autoedit.NormalizedRect
import com.stealzalut.engine.color.RgbSpaces
import com.stealzalut.engine.io.DecodedRgbImage
import com.stealzalut.engine.io.ImageIoAdapter
import com.stealzalut.engine.kotlin.KotlinImageEngine
import com.stealzalut.engine.lut.BatchLutPreviewer
import com.stealzalut.engine.lut.CubeExporter
import com.stealzalut.engine.lut.CubeParser
import com.stealzalut.engine.lut.LutGenerator
import com.stealzalut.engine.lut.LutPreviewItem
import com.stealzalut.engine.lut.LutRefiner
import com.stealzalut.engine.lut.TrilinearInterpolator
import com.stealzalut.engine.transfer.ColorTransfer
import com.stealzalut.engine.transfer.LookTransfer
import com.stealzalut.engine.zones.Ambiance
import com.stealzalut.engine.zones.KMeans
import com.stealzalut.engine.zones.Sinkhorn
import com.stealzalut.engine.zones.ZonePalette
import com.stealzalut.engine.zones.ZoneTransferModel
import com.stealzalut.engine.zones.fitZoneTransfer
import com.stealzalut.engine.zones.fitZoneTransferFromLut
import kotlinx.coroutines.delay
import com.stealzalut.mobile.R
import com.stealzalut.mobile.StealZaLutApplication
import com.stealzalut.mobile.core.AdaptiveThrottleLatest
import com.stealzalut.mobile.core.AppConstants
import com.stealzalut.mobile.core.image.SampledBitmapLoader
import com.stealzalut.mobile.data.bridge.PythonBridgeRepository
import com.stealzalut.mobile.data.cache.RecentSourcePhoto
import com.stealzalut.mobile.data.cache.RecentSourcePhotosStore
import com.stealzalut.mobile.data.cache.RenderBitmapCache
import com.stealzalut.mobile.data.cache.RenderCacheKey
import com.stealzalut.mobile.data.model.AppSettings
import com.stealzalut.mobile.data.model.ColorTransferMethod
import com.stealzalut.mobile.data.model.ColorimetryPreset
import com.stealzalut.mobile.data.model.LutSize
import com.stealzalut.mobile.data.model.ZoneDescriptor
import com.stealzalut.mobile.data.model.ZoneInfo
import com.stealzalut.mobile.data.model.ZoneLink
import com.stealzalut.mobile.data.model.ZonePaletteAnalysis
import com.stealzalut.mobile.data.model.ZoneTransferSummary
import com.stealzalut.mobile.data.repository.PresetRepository
import com.stealzalut.mobile.data.repository.SavedImageRepository
import com.stealzalut.mobile.domain.CatalogMatchResult
import com.stealzalut.mobile.domain.CatalogReferenceItem
import com.stealzalut.mobile.domain.CatalogSearchEngine
import com.stealzalut.mobile.domain.CatalogSourceKind
import com.stealzalut.mobile.domain.FaceRegionDetector
import com.stealzalut.mobile.domain.IndexedLocalLook
import com.stealzalut.mobile.domain.LocalLutIndex
import com.stealzalut.mobile.domain.ReferenceCatalogSource
import com.stealzalut.mobile.domain.ReferencePhotoSource
import com.stealzalut.mobile.domain.RemoteReferencePhoto
import com.stealzalut.mobile.ui.screens.studio.ReferenceInfoTarget
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.roundToInt

@Immutable
enum class StudioExportResolution(val maxDim: Int) {
    HD_1080P(1920),
    UHD_4K(3840),
    NATIVE(0)
}

@Immutable
enum class StudioExportFormat(
    val formatKey: String,
    val extension: String,
    val mimeType: String
) {
    JPEG("JPEG", "jpg", "image/jpeg"),
    PNG("PNG", "png", "image/png")
}

enum class StudioBackAction {
    CLOSE_RECENT_PHOTOS_SHEET,
    CLOSE_REFERENCE_INFO_SHEET,
    CLOSE_MATRIX_TILE_CONFIG,
    CLOSE_MATRIX_TILE_SLIDERS,
    CLOSE_EXPORT_SHEET,
    CLOSE_EXPLORER_SEARCH,
    SWITCH_TO_LOOKS_TAB,
    SWITCH_TO_ORIG_SPLIT,
    PROMPT_EXIT_STUDIO
}

/**
 * Predictable Studio Live V5 back-navigation priority tree:
 * Active overlays/sheets -> Focused Explorer search drawer -> EXPLORER -> non-ORIG_SPLIT -> Exit Studio dialog.
 */
fun resolveStudioBackAction(
    isRecentPhotosSheetVisible: Boolean = false,
    hasInspectedReferenceInfo: Boolean = false,
    hasEditingMatrixConfig: Boolean = false,
    hasEditingMatrixSliders: Boolean = false,
    isExportSheetVisible: Boolean = false,
    isExplorerSearchFocused: Boolean = false,
    activeTab: StudioLiveTab = StudioLiveTab.SETTINGS,
    viewportMode: StudioViewportMode = StudioViewportMode.ORIG_SPLIT
): StudioBackAction = when {
    isRecentPhotosSheetVisible -> StudioBackAction.CLOSE_RECENT_PHOTOS_SHEET
    hasInspectedReferenceInfo -> StudioBackAction.CLOSE_REFERENCE_INFO_SHEET
    hasEditingMatrixConfig -> StudioBackAction.CLOSE_MATRIX_TILE_CONFIG
    hasEditingMatrixSliders -> StudioBackAction.CLOSE_MATRIX_TILE_SLIDERS
    isExportSheetVisible -> StudioBackAction.CLOSE_EXPORT_SHEET
    activeTab == StudioLiveTab.EXPLORER && isExplorerSearchFocused -> StudioBackAction.CLOSE_EXPLORER_SEARCH
    activeTab == StudioLiveTab.EXPLORER -> StudioBackAction.SWITCH_TO_LOOKS_TAB
    viewportMode != StudioViewportMode.ORIG_SPLIT -> StudioBackAction.SWITCH_TO_ORIG_SPLIT
    else -> StudioBackAction.PROMPT_EXIT_STUDIO
}

@Immutable
enum class StudioViewportMode {
    ORIG_SPLIT,
    AB_LUT,
    MATRIX_2X2
}

@Immutable
enum class StudioLiveTab {
    LOOKS,
    SETTINGS,
    ZONES,
    EXPLORER
}

@Immutable
enum class MatrixCompareMode {
    FOUR_ALGOS,
    FOUR_LUTS,
    CUSTOM
}

@Immutable
data class TileSliderOverrides(
    val intensity: Float,
    val skinProtection: Float,
    val preserveLuminance: Float,
    val neutralLock: Float,
    val preserveVivid: Float,
    val smoothSigma: Float
)

@Immutable
data class FilmstripLutItem(
    val id: String,
    val label: String,
    val methodKey: String,
    val intensity: Float,
    val rawLut: FloatArray,
    val baseRawLut: FloatArray = rawLut,
    val lutSize: Int = 33,
    val previewBitmap: Bitmap? = null,
    val isOriginal: Boolean = false,
    val referenceProxy: DecodedRgbImage? = null,
    val paletteHexes: List<String> = emptyList(),
    val referenceImagePath: String? = null,
    val sourceKind: UnifiedSourceKind = UnifiedSourceKind.DEVICE,
    val matchScorePercent: Int = 88,
    val lightingTag: String? = null,
    val remotePhoto: RemoteReferencePhoto? = null,
    val catalogItem: CatalogReferenceItem? = null
)

@Immutable
data class MatrixTileItem(
    val id: String,
    val label: String,
    val method: ColorTransferMethod,
    val renderTimeMs: Long,
    val previewBitmap: Bitmap?,
    val rawLut: FloatArray,
    val isAutoRecommended: Boolean = false,
    val slotIndex: Int = 0,
    val lutId: String = "",
    val lutSize: Int = 33,
    val overrideParams: TileSliderOverrides? = null
)

/**
 * Pure helper strictly deduplicating `(OklchColor, colorToken)` pairs by token name, preserving dominant weight order.
 */
internal fun deduplicateSwatchesByToken(
    swatches: List<OklchColor>,
    tokens: List<String>
): Pair<List<OklchColor>, List<String>> {
    val deduped = swatches.zip(tokens)
        .filter { (_, token) -> token.isNotBlank() }
        .distinctBy { (_, token) -> token.lowercase() }
    return deduped.map { it.first } to deduped.map { it.second }
}

/**
 * Pure helper computing a B&W / isolation / color mask RGB buffer in RAM from K-Means [palette].
 */
internal fun buildZoneMaskRgb(
    srcRgb: ByteArray,
    srcW: Int,
    srcH: Int,
    palette: ZonePalette,
    zoneIndex: Int,
    mode: String = "bw"
): Triple<ByteArray, Int, Int> {
    val zone = palette.zones.getOrElse(zoneIndex) { palette.zones.first() }
    val w = palette.width.coerceAtLeast(1)
    val h = palette.height.coerceAtLeast(1)
    val scaledSrc = KMeans.resizeBilinear(srcRgb, srcW, srcH, w, h)
    val out = ByteArray(w * h * 3)
    val isBw = mode.equals("bw", ignoreCase = true)
    for (i in 0 until w * h) {
        val inZone = palette.labels[i] == zone.id
        val idx = i * 3
        if (isBw) {
            val v = if (inZone) 255 else 18
            out[idx] = v.toByte()
            out[idx + 1] = v.toByte()
            out[idx + 2] = v.toByte()
        } else if (inZone) {
            out[idx] = scaledSrc[idx]
            out[idx + 1] = scaledSrc[idx + 1]
            out[idx + 2] = scaledSrc[idx + 2]
        } else {
            val r = scaledSrc[idx].toInt() and 0xFF
            val g = scaledSrc[idx + 1].toInt() and 0xFF
            val b = scaledSrc[idx + 2].toInt() and 0xFF
            val lum = ((r * 77 + g * 150 + b * 29) ushr 8) / 4
            out[idx] = lum.toByte()
            out[idx + 1] = lum.toByte()
            out[idx + 2] = lum.toByte()
        }
    }
    return Triple(out, w, h)
}

/**
 * Pure helper applying a 3D LUT trilinearly to an RGB byte buffer so saved presets and `.cube`
 * files without a reference image photo can still drive OKLab Zone analysis & transfer.
 */
internal fun applyLutToRgbProxy(
    srcRgb: ByteArray,
    lut: FloatArray,
    lutSize: Int
): ByteArray {
    val out = ByteArray(srcRgb.size)
    val n2 = lutSize * lutSize
    val maxIdx = (lutSize - 1).toFloat()
    var i = 0
    while (i + 2 < srcRgb.size) {
        val r = (srcRgb[i].toInt() and 0xFF) / 255f
        val g = (srcRgb[i + 1].toInt() and 0xFF) / 255f
        val b = (srcRgb[i + 2].toInt() and 0xFF) / 255f
        val fx = (r.coerceIn(0f, 1f) * maxIdx)
        val fy = (g.coerceIn(0f, 1f) * maxIdx)
        val fz = (b.coerceIn(0f, 1f) * maxIdx)
        val x0 = fx.toInt().coerceIn(0, lutSize - 2)
        val y0 = fy.toInt().coerceIn(0, lutSize - 2)
        val z0 = fz.toInt().coerceIn(0, lutSize - 2)
        val dx = fx - x0
        val dy = fy - y0
        val dz = fz - z0
        val base = (z0 * n2 + y0 * lutSize + x0) * 3
        val b1 = base + 3
        val bN = (z0 * n2 + (y0 + 1) * lutSize + x0) * 3
        val bN1 = bN + 3
        val bN2 = ((z0 + 1) * n2 + y0 * lutSize + x0) * 3
        val bN21 = bN2 + 3
        val bN2N = ((z0 + 1) * n2 + (y0 + 1) * lutSize + x0) * 3
        val bN2N1 = bN2N + 3
        val oDx = 1f - dx
        val oDy = 1f - dy
        val oDz = 1f - dz
        for (c in 0 until 3) {
            val c00 = oDx * lut[base + c] + dx * lut[b1 + c]
            val c01 = oDx * lut[bN + c] + dx * lut[bN1 + c]
            val c10 = oDx * lut[bN2 + c] + dx * lut[bN21 + c]
            val c11 = oDx * lut[bN2N + c] + dx * lut[bN2N1 + c]
            val c0 = oDy * c00 + dy * c01
            val c1 = oDy * c10 + dy * c11
            val v = (oDz * c0 + dz * c1).coerceIn(0f, 1f)
            out[i + c] = (v * 255f).roundToInt().coerceIn(0, 255).toByte()
        }
        i += 3
    }
    return out
}

/**
 * Pure helper removing [removeId] from [items] (never removes `"orig"` / original item),
 * updating active & Slot A fallbacks deterministically.
 */
internal fun removeFilmstripItemFromList(
    items: List<FilmstripLutItem>,
    activeLutId: String,
    pinnedSlotALutId: String?,
    removeId: String
): Triple<List<FilmstripLutItem>, String, String?> {
    val targetIdx = items.indexOfFirst { it.id == removeId }
    if (targetIdx < 0 || items[targetIdx].isOriginal || removeId == "orig") {
        return Triple(items, activeLutId, pinnedSlotALutId)
    }
    val nextItems = items.filterNot { it.id == removeId }
    val nextActiveId = if (activeLutId == removeId) {
        val fallbackIdx = targetIdx.coerceAtMost(nextItems.lastIndex).coerceAtLeast(0)
        nextItems.getOrNull(fallbackIdx)?.id ?: "orig"
    } else {
        activeLutId
    }
    val nextSlotAId = if (pinnedSlotALutId == removeId) {
        nextItems.firstOrNull { !it.isOriginal }?.id
    } else {
        pinnedSlotALutId
    }
    return Triple(nextItems, nextActiveId, nextSlotAId)
}

/**
 * Pure helper promoting a Matrix 2x2 tile's LUT, algorithm, and per-tile slider overrides to Studio state.
 */
internal fun promoteTileToStudioState(
    tile: MatrixTileItem,
    current: StudioLiveUiState
): StudioLiveUiState {
    val overrides = tile.overrideParams
    val targetLutId = tile.lutId.ifBlank { current.activeLutId }
    val nextIntensity = overrides?.intensity ?: current.intensity
    val updatedItems = current.filmstripItems.map { item ->
        if (item.id == targetLutId && !item.isOriginal) {
            item.copy(
                rawLut = tile.rawLut,
                baseRawLut = tile.rawLut,
                methodKey = tile.method.key,
                intensity = nextIntensity
            )
        } else {
            item
        }
    }
    return current.copy(
        activeLutId = targetLutId,
        activeMethod = tile.method,
        intensity = nextIntensity,
        skinProtection = overrides?.skinProtection ?: current.skinProtection,
        preserveLuminance = overrides?.preserveLuminance ?: current.preserveLuminance,
        neutralLock = overrides?.neutralLock ?: current.neutralLock,
        preserveVivid = overrides?.preserveVivid ?: current.preserveVivid,
        smoothSigma = overrides?.smoothSigma ?: current.smoothSigma,
        filmstripItems = updatedItems,
        zoneOverrides = emptyMap(),
        zoneWeights = emptyMap(),
        selectedZoneWeight = 1.0f,
        isZoneMaskVisible = false,
        zoneMaskBitmap = null,
        viewportMode = StudioViewportMode.ORIG_SPLIT,
        activeTab = StudioLiveTab.SETTINGS,
        editingMatrixConfigTileId = null,
        editingMatrixSlidersTileId = null,
        isGradedImageSaved = false,
        exportedCubePath = null
    )
}

@Immutable
data class StudioLiveUiState(
    val viewportMode: StudioViewportMode = StudioViewportMode.ORIG_SPLIT,
    val activeTab: StudioLiveTab = StudioLiveTab.SETTINGS,
    val activeSourceId: String = "",
    val sourceBitmap: Bitmap? = null,
    val gradedBitmap: Bitmap? = null,
    val slotABitmap: Bitmap? = null,
    val previewRenderTimeMs: Double? = null,

    // Recent Photo A Cache & Switcher
    val recentSourcePhotos: List<RecentSourcePhoto> = emptyList(),
    val recentSourceThumbnails: Map<String, Bitmap> = emptyMap(),
    val isRecentPhotosSheetVisible: Boolean = false,
    val keepActiveLutOnPhotoSwitch: Boolean = true,

    // Progressive LOD & Render Cache telemetry
    val currentLodTier: LodTier = LodTier.LOD_0_FAST,
    val isRefiningLod: Boolean = false,
    val lodProgress: Float = 0f,
    val isCacheHit: Boolean = false,
    val cacheUsedMb: Int = 0,
    val cacheMaxMb: Int = 32,
    val cachedLutIds: Set<String> = emptySet(),

    // Auto-LUT & 6 sliders
    val autoProfile: AutoLutProfile = AutoLutProfile.BALANCED,
    val activeMethod: ColorTransferMethod = ColorTransferMethod.LOOK,
    val lutSize: LutSize = LutSize.STANDARD,
    val intensity: Float = 0.82f,
    val skinProtection: Float = 0.72f,
    val preserveLuminance: Float = 0.48f,
    val neutralLock: Float = 0.35f,
    val preserveVivid: Float = 0.30f,
    val smoothSigma: Float = 0.0f,
    val hasFaceDetected: Boolean = false,
    val detectedFaceBoxes: List<NormalizedRect> = emptyList(),
    val isCalibratingAuto: Boolean = false,

    // Filmstrip, Presets, Long-Press Info & A/B Slots
    val filmstripItems: List<FilmstripLutItem> = emptyList(),
    val savedPresets: List<ColorimetryPreset> = emptyList(),
    val activeLutId: String = "orig",
    val pinnedSlotALutId: String? = null,
    val inlineIntensityLutId: String? = null,
    val inspectedReferenceInfo: ReferenceInfoTarget? = null,

    // Unified Color Explorer (Local/R2 + Unsplash mixed feed)
    val explorerSourceMode: ExplorerSourceMode = ExplorerSourceMode.CATALOG,
    val explorerMixFilter: ExplorerMixFilter = ExplorerMixFilter.MIX_ALL,
    val isUnsplashConfigured: Boolean = false,
    val catalogSourceKind: CatalogSourceKind = CatalogSourceKind.LOCAL_ASSETS,
    val catalogTotalCount: Int = 0,
    val isLoadingCatalog: Boolean = false,
    val catalogRecommended: List<CatalogMatchResult> = emptyList(),
    val catalogFilteredItems: List<CatalogMatchResult> = emptyList(),
    val unifiedExplorerItems: List<UnifiedExplorerItem> = emptyList(),
    val usedExplorerFallback: Boolean = false,
    val catalogThumbnails: Map<String, Bitmap> = emptyMap(),
    val localColorAnalysis: LocalColorAnalysis? = null,
    val harmonyMode: ColorHarmonyMode = ColorHarmonyMode.COMPLEMENTARY,
    val explorerHarmonyFilter: ExplorerHarmonyFilter = ExplorerHarmonyFilter.COMPLEMENTARY,
    val harmonySwatches: List<OklchColor> = emptyList(),
    val unsplashColorTokens: List<String> = emptyList(),
    val selectedSwatchIndex: Int = 0,
    val selectedUnsplashColor: String? = null,
    val searchQuery: String = "",
    val isSearchFocused: Boolean = false,
    val activeMoodChips: Set<ExplorerMoodChip> = emptySet(),
    val selectedOrientation: ExplorerOrientation? = null,
    val isUnsplashAvailable: Boolean = false,
    val quotaRemaining: Int? = null,
    val quotaLimit: Int = 50,
    val lastExplorerFromCache: Boolean = false,
    val isCircuitBreakerOpen: Boolean = false,
    val isLoadingExplorer: Boolean = false,
    val isExtractingRemoteLut: Boolean = false,
    val remoteResults: List<RemoteReferencePhoto> = emptyList(),
    val remoteThumbnails: Map<String, Bitmap> = emptyMap(),
    val localFallbackResults: List<IndexedLocalLook> = emptyList(),
    val activeAttribution: RemoteReferencePhoto? = null,

    // Modular Look Matrix 2x2
    val matrixMode: MatrixCompareMode = MatrixCompareMode.FOUR_ALGOS,
    val matrixTiles: List<MatrixTileItem> = emptyList(),
    val selectedMatrixTileId: String? = null,
    val editingMatrixConfigTileId: String? = null,
    val editingMatrixSlidersTileId: String? = null,
    val matrixTotalTimeMs: Long = 0L,
    val isRenderingMatrix: Boolean = false,

    // Zones Correspondence & Isolation Mask Tab
    val zoneSourceAnalysis: ZonePaletteAnalysis? = null,
    val zoneReferenceAnalysis: ZonePaletteAnalysis? = null,
    val zoneTransferSummary: ZoneTransferSummary? = null,
    val zoneOverrides: Map<Int, Int> = emptyMap(),
    val zoneWeights: Map<Int, Float> = emptyMap(),
    val selectedZoneIndex: Int = -1,
    val selectedZoneWeight: Float = 1.0f,
    val zoneMaskPath: String? = null,
    val zoneMaskBitmap: Bitmap? = null,
    val isZoneMaskVisible: Boolean = false,
    val zoneMaskMode: String = "bw",
    val isAnalyzingZones: Boolean = false,
    val isGeneratingZoneMask: Boolean = false,

    // Unified Export Bottom Sheet
    val isExportSheetVisible: Boolean = false,
    val exportResolution: StudioExportResolution = StudioExportResolution.UHD_4K,
    val exportFormat: StudioExportFormat = StudioExportFormat.JPEG,
    val exportColorSpaceKey: String = RgbSpaces.SRGB.key,
    val isExportingImage: Boolean = false,
    val isExportingCube: Boolean = false,
    val isGradedImageSaved: Boolean = false,
    val exportedCubePath: String? = null,
    val exportedImagePath: String? = null,
    val statusMessageRes: Int? = null
) {
    val activeFilmstripItem: FilmstripLutItem?
        get() = filmstripItems.firstOrNull { it.id == activeLutId }

    val pinnedSlotAItem: FilmstripLutItem?
        get() = filmstripItems.firstOrNull { it.id == pinnedSlotALutId }

    val slotAIntensity: Float
        get() = pinnedSlotAItem?.intensity ?: 0.82f

    val activePaletteHexes: List<String>
        get() = activeFilmstripItem?.paletteHexes?.takeIf { it.isNotEmpty() }
            ?: localColorAnalysis?.topColors?.map { it.hex }
            ?: emptyList()
}

/**
 * Isolated ViewModel for the Unified Studio V4 experience.
 * Keeps [com.stealzalut.mobile.ui.viewmodel.StealZaLutViewModel] untouched.
 */
class StudioLiveViewModel(
    application: Application,
    private val referenceCatalogSource: ReferenceCatalogSource,
    private val referencePhotoSource: ReferencePhotoSource,
    private val recentSourcePhotosStore: RecentSourcePhotosStore,
    private val faceRegionDetector: FaceRegionDetector,
    private val localLutIndex: LocalLutIndex,
    private val kotlinEngine: KotlinImageEngine,
    private val presetRepository: PresetRepository,
    private val savedImageRepository: SavedImageRepository,
    private val bridgeRepository: PythonBridgeRepository,
    private val imageIoAdapter: ImageIoAdapter,
    private val renderBitmapCache: RenderBitmapCache
) : AndroidViewModel(application) {

    private val _uiState = MutableStateFlow(
        StudioLiveUiState(
            isUnsplashConfigured = referencePhotoSource.isConfigured,
            isUnsplashAvailable = referencePhotoSource.isConfigured && referencePhotoSource.isNetworkAvailable(),
            catalogSourceKind = referenceCatalogSource.sourceKind,
            recentSourcePhotos = recentSourcePhotosStore.listRecent(),
            cacheMaxMb = renderBitmapCache.maxMb()
        )
    )
    val uiState: StateFlow<StudioLiveUiState> = _uiState.asStateFlow()

    private var sourceProxyRgb: ByteArray? = null
    private var sourceProxyW: Int = 0
    private var sourceProxyH: Int = 0
    private var activeSourcePath: String? = null
    private var activeSourceUri: Uri? = null
    private var activeSourceId: String = ""
    private var skipNextRecentRecord: Boolean = false
    private var activeReferenceProxy: DecodedRgbImage? = null
    private var cachedSourceZonePalette: ZonePalette? = null
    private val cachedZoneModels = HashMap<String, ZoneTransferModel>()
    private var zoneWeightJob: Job? = null
    private var methodSwitchJob: Job? = null
    private val remoteInfoAnalysisCache = HashMap<String, LocalColorAnalysis>()
    private var renderJob: Job? = null
    private var slotARenderJob: Job? = null
    private var catalogLoadJob: Job? = null
    private var allCatalogItems: List<CatalogReferenceItem> = emptyList()
    private var needsLodRefinementAfterDrag: Boolean = false
    private val lodRenderer = ProgressiveLodRenderer()
    private val searchDebouncer = ExplorerSearchDebouncer(debounceMs = 350L)
    private val sliderThrottler = AdaptiveThrottleLatest<Unit>(
        scope = viewModelScope,
        minIntervalMs = 60L,
        maxIntervalMs = 240L,
        initialIntervalMs = 90L
    ) { _, _ ->
        val start = System.currentTimeMillis()
        renderActivePreview(isDragging = true)
        (System.currentTimeMillis() - start).coerceAtLeast(1L)
    }

    fun attachSourceAndReference(
        sourceBitmap: Bitmap?,
        sourcePath: String?,
        sourceUri: Uri?,
        referenceBitmap: Bitmap?,
        presets: List<ColorimetryPreset>
    ) {
        activeSourcePath = sourcePath
        activeSourceUri = sourceUri
        if (sourceBitmap == null) return

        if (_uiState.value.sourceBitmap === sourceBitmap && _uiState.value.filmstripItems.isNotEmpty()) {
            _uiState.update { it.copy(savedPresets = presets) }
            return
        }

        val displayName = sourceUri?.let { resolveUriDisplayName(getApplication(), it) }
            ?: sourcePath?.let { File(it).nameWithoutExtension.take(16) }
            ?: "Photo A"
        loadSourceBitmapInternal(
            sourceBitmap = sourceBitmap,
            sourcePath = sourcePath,
            sourceUri = sourceUri,
            displayName = displayName,
            referenceBitmap = referenceBitmap,
            presets = presets,
            preserveExistingLooks = false
        )
    }

    private fun loadSourceBitmapInternal(
        sourceBitmap: Bitmap,
        sourcePath: String?,
        sourceUri: Uri?,
        displayName: String,
        referenceBitmap: Bitmap? = null,
        presets: List<ColorimetryPreset> = _uiState.value.savedPresets,
        preserveExistingLooks: Boolean = _uiState.value.keepActiveLutOnPhotoSwitch,
        forcedSourceId: String? = null
    ) {
        activeSourcePath = sourcePath
        activeSourceUri = sourceUri
        val shouldSkipRecord = skipNextRecentRecord
        skipNextRecentRecord = false
        activeSourceId = forcedSourceId ?: RecentSourcePhotosStore.computeStablePhotoId(
            sourceUri?.toString().orEmpty(),
            sourceBitmap
        )
        cachedSourceZonePalette = null
        cachedZoneModels.clear()
        zoneWeightJob?.cancel()
        lodRenderer.clear()
        searchDebouncer.reset()
        needsLodRefinementAfterDrag = false

        viewModelScope.launch {
            val (proxyRgb, pw, ph) = withContext(Dispatchers.Default) {
                bitmapToProxyRgb(sourceBitmap, MAX_PROXY_DIM)
            }
            sourceProxyRgb = proxyRgb
            sourceProxyW = pw
            sourceProxyH = ph

            localLutIndex.indexPresets(presets)

            val analysis = withContext(Dispatchers.Default) {
                LocalColorAnalyzer.analyze(proxyRgb, pw, ph, colorCount = 5)
            }
            val suggestion = LocalColorAnalyzer.harmonies(analysis, _uiState.value.harmonyMode)
            val (dedupedSwatches, dedupedTokens) = deduplicateSwatchesByToken(
                suggestion.colors,
                suggestion.unsplashColors
            )
            val initialQuery = suggestion.lightingKeywords.joinToString(" ")
            val initialColor = dedupedTokens.firstOrNull()
            val quota = referencePhotoSource.quotaStatus()

            val recentList = withContext(Dispatchers.IO) {
                val ownedByStore = sourcePath != null &&
                    File(sourcePath).parentFile?.name == RecentSourcePhotosStore.STORE_DIR_NAME
                val touched = if (shouldSkipRecord || ownedByStore) {
                    recentSourcePhotosStore.touchExisting(activeSourceId)
                        ?: recentSourcePhotosStore.listRecent()
                            .firstOrNull { it.cachedSourcePath == sourcePath }
                            ?.let { matched ->
                                activeSourceId = matched.id
                                recentSourcePhotosStore.touchExisting(matched.id)
                            }
                } else {
                    recentSourcePhotosStore.touchExisting(activeSourceId)
                }
                touched ?: recentSourcePhotosStore.recordBitmap(
                    id = activeSourceId,
                    displayName = displayName,
                    sourceUriString = sourceUri?.toString().orEmpty(),
                    cachedSourcePath = sourcePath,
                    bitmap = sourceBitmap
                )
            }
            recentList.firstOrNull { it.id == activeSourceId }?.cachedSourcePath?.takeIf { File(it).isFile }?.let {
                activeSourcePath = it
            }
            val recentThumbs = withContext(Dispatchers.IO) {
                buildMap {
                    recentList.forEach { recent ->
                        recentSourcePhotosStore.loadThumbnail(recent)?.let { put(recent.id, it) }
                    }
                }
            }

            val existingItems = _uiState.value.filmstripItems
            val initialItems = if (preserveExistingLooks && existingItems.size > 1) {
                existingItems.map { item ->
                    if (item.isOriginal) {
                        val renderedOrig = BatchLutPreviewer.renderBatch(
                            sourceRgb = proxyRgb,
                            width = pw,
                            height = ph,
                            items = listOf(LutPreviewItem(item.id, item.rawLut, item.lutSize))
                        ).firstOrNull()?.let { rgbToBitmap(it.rgb, it.width, it.height) }
                        item.copy(previewBitmap = renderedOrig)
                    } else {
                        val refP = item.referenceProxy
                        val nextLut = if (refP != null) {
                            computeRawLutForMethod(
                                proxyRgb, pw, ph,
                                refP.pixels, refP.width, refP.height,
                                item.methodKey,
                                item.lutSize
                            )
                        } else {
                            item.baseRawLut
                        }
                        val thumb = BatchLutPreviewer.renderBatch(
                            sourceRgb = proxyRgb,
                            width = pw,
                            height = ph,
                            items = listOf(LutPreviewItem(item.id, nextLut, item.lutSize))
                        ).firstOrNull()?.let { rgbToBitmap(it.rgb, it.width, it.height) }
                        item.copy(rawLut = nextLut, baseRawLut = nextLut, previewBitmap = thumb)
                    }
                }
            } else {
                buildInitialFilmstrip(proxyRgb, pw, ph, referenceBitmap)
            }

            val defaultActive = if (preserveExistingLooks && existingItems.size > 1) {
                initialItems.firstOrNull { it.id == _uiState.value.activeLutId } ?: initialItems.firstOrNull()
            } else {
                initialItems.getOrNull(1) ?: initialItems.firstOrNull()
            }
            activeReferenceProxy = defaultActive?.referenceProxy

            _uiState.update {
                it.copy(
                    activeSourceId = activeSourceId,
                    sourceBitmap = sourceBitmap,
                    savedPresets = presets,
                    recentSourcePhotos = recentList,
                    recentSourceThumbnails = recentThumbs,
                    localColorAnalysis = analysis,
                    harmonySwatches = dedupedSwatches,
                    unsplashColorTokens = dedupedTokens,
                    explorerHarmonyFilter = when (_uiState.value.harmonyMode) {
                        ColorHarmonyMode.SAME_PALETTE -> ExplorerHarmonyFilter.PHOTO_A
                        else -> ExplorerHarmonyFilter.COMPLEMENTARY
                    },
                    selectedSwatchIndex = 0,
                    selectedUnsplashColor = initialColor,
                    searchQuery = initialQuery,
                    activeMoodChips = computeActiveMoodChips(initialQuery),
                    isUnsplashAvailable = referencePhotoSource.isConfigured &&
                        referencePhotoSource.isNetworkAvailable() &&
                        !quota.isCircuitBreakerOpen,
                    quotaRemaining = quota.remainingRequests,
                    quotaLimit = quota.requestLimit,
                    lastExplorerFromCache = quota.lastResponseFromCache,
                    isCircuitBreakerOpen = quota.isCircuitBreakerOpen,
                    filmstripItems = initialItems,
                    activeLutId = defaultActive?.id ?: "orig",
                    pinnedSlotALutId = initialItems.firstOrNull { f -> !f.isOriginal }?.id,
                    zoneSourceAnalysis = null,
                    zoneReferenceAnalysis = null,
                    zoneTransferSummary = null,
                    zoneOverrides = emptyMap(),
                    zoneWeights = emptyMap(),
                    selectedZoneIndex = -1,
                    selectedZoneWeight = 1.0f,
                    zoneMaskPath = null,
                    zoneMaskBitmap = null,
                    isZoneMaskVisible = false,
                    cacheUsedMb = renderBitmapCache.usedMb(),
                    cacheMaxMb = renderBitmapCache.maxMb(),
                    isExportSheetVisible = false,
                    isRecentPhotosSheetVisible = false,
                    isGradedImageSaved = false,
                    exportedCubePath = null,
                    exportedImagePath = null
                )
            }

            renderActivePreview()
            runAutoLut(_uiState.value.autoProfile)
            ensureCatalogLoaded()
            if (_uiState.value.activeTab == StudioLiveTab.ZONES) {
                analyzeZonesForActiveLook()
            }
        }
    }

    fun openRecentPhotosSheet() {
        viewModelScope.launch {
            val recents = withContext(Dispatchers.IO) { recentSourcePhotosStore.listRecent() }
            val thumbs = withContext(Dispatchers.IO) {
                buildMap {
                    recents.forEach { photo ->
                        recentSourcePhotosStore.loadThumbnail(photo)?.let { put(photo.id, it) }
                    }
                }
            }
            _uiState.update {
                it.copy(
                    recentSourcePhotos = recents,
                    recentSourceThumbnails = thumbs,
                    isRecentPhotosSheetVisible = true
                )
            }
        }
    }

    fun closeRecentPhotosSheet() {
        _uiState.update { it.copy(isRecentPhotosSheetVisible = false) }
    }

    fun toggleKeepActiveLutOnPhotoSwitch() {
        _uiState.update { it.copy(keepActiveLutOnPhotoSwitch = !it.keepActiveLutOnPhotoSwitch) }
    }

    fun selectRecentPhoto(photo: RecentSourcePhoto) {
        viewModelScope.launch {
            val touched = withContext(Dispatchers.IO) {
                recentSourcePhotosStore.touchExisting(photo.id)
            }
            if (touched != null) {
                skipNextRecentRecord = true
                _uiState.update { it.copy(recentSourcePhotos = touched) }
            }
            val loaded = withContext(Dispatchers.IO) {
                runCatching {
                    val app = getApplication<Application>()
                    val cachedFile = photo.cachedSourcePath?.let(::File)?.takeIf { it.isFile }
                    val bmp = when {
                        cachedFile != null -> SampledBitmapLoader.decodeFile(cachedFile, 2048)
                        photo.sourceUriString.isNotBlank() -> {
                            decodeSampledBitmapFromUri(app, Uri.parse(photo.sourceUriString), 2048)
                        }
                        else -> null
                    }
                    bmp?.let {
                        Triple(
                            it,
                            cachedFile?.absolutePath,
                            photo.sourceUriString.takeIf(String::isNotBlank)?.let(Uri::parse)
                        )
                    }
                }.getOrNull()
            }
            if (loaded != null) {
                closeRecentPhotosSheet()
                loadSourceBitmapInternal(
                    sourceBitmap = loaded.first,
                    sourcePath = loaded.second,
                    sourceUri = loaded.third,
                    displayName = photo.displayName,
                    preserveExistingLooks = _uiState.value.keepActiveLutOnPhotoSwitch,
                    forcedSourceId = photo.id
                )
            } else {
                skipNextRecentRecord = false
                _uiState.update { it.copy(statusMessageRes = R.string.err_unexpected_operation) }
            }
        }
    }

    fun switchToRecentPhoto(photo: RecentSourcePhoto) {
        selectRecentPhoto(photo)
    }

    fun removeRecentPhoto(id: String) {
        viewModelScope.launch {
            val updated = withContext(Dispatchers.IO) {
                recentSourcePhotosStore.removeById(id)
            }
            val thumbs = withContext(Dispatchers.IO) {
                buildMap {
                    updated.forEach { entry ->
                        recentSourcePhotosStore.loadThumbnail(entry)?.let { put(entry.id, it) }
                    }
                }
            }
            _uiState.update {
                it.copy(
                    recentSourcePhotos = updated,
                    recentSourceThumbnails = thumbs
                )
            }
        }
    }

    fun clearRecentPhotos() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                recentSourcePhotosStore.clearAll()
            }
            _uiState.update {
                it.copy(
                    recentSourcePhotos = emptyList(),
                    recentSourceThumbnails = emptyMap(),
                    statusMessageRes = R.string.msg_recents_cleared
                )
            }
        }
    }

    fun switchToNewPhotoUri(uri: Uri) {
        viewModelScope.launch {
            val loaded = withContext(Dispatchers.IO) {
                runCatching {
                    val app = getApplication<Application>()
                    val bmp = decodeSampledBitmapFromUri(app, uri, 2048) ?: return@runCatching null
                    bmp to resolveUriDisplayName(app, uri)
                }.getOrNull()
            }
            if (loaded != null) {
                closeRecentPhotosSheet()
                loadSourceBitmapInternal(
                    sourceBitmap = loaded.first,
                    sourcePath = null,
                    sourceUri = uri,
                    displayName = loaded.second,
                    preserveExistingLooks = _uiState.value.keepActiveLutOnPhotoSwitch
                )
            } else {
                _uiState.update { it.copy(statusMessageRes = R.string.err_unexpected_operation) }
            }
        }
    }

    private fun decodeSampledBitmapFromUri(app: Application, uri: Uri, maxDim: Int): Bitmap? = runCatching {
        val rawBytes = app.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return@runCatching null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null
        val opts = BitmapFactory.Options().apply {
            inSampleSize = SampledBitmapLoader.calculateInSampleSize(bounds.outWidth, bounds.outHeight, maxDim)
        }
        BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, opts)
    }.getOrNull()

    fun setViewportMode(mode: StudioViewportMode) {
        _uiState.update { it.copy(viewportMode = mode) }
        if (mode == StudioViewportMode.MATRIX_2X2) {
            renderMatrix()
        } else if (mode == StudioViewportMode.AB_LUT) {
            ensureSlotABitmap()
        }
    }

    fun setActiveTab(tab: StudioLiveTab) {
        _uiState.update {
            val nextMode = when (tab) {
                StudioLiveTab.SETTINGS, StudioLiveTab.ZONES ->
                    if (it.viewportMode == StudioViewportMode.MATRIX_2X2) StudioViewportMode.ORIG_SPLIT else it.viewportMode
                else -> it.viewportMode
            }
            it.copy(
                activeTab = tab,
                viewportMode = nextMode,
                isSearchFocused = false
            )
        }
        when (tab) {
            StudioLiveTab.EXPLORER -> {
                if (allCatalogItems.isEmpty()) {
                    ensureCatalogLoaded()
                } else {
                    refreshExplorerFeed()
                }
                if (_uiState.value.isUnsplashConfigured &&
                    _uiState.value.explorerMixFilter != ExplorerMixFilter.CATALOG_ONLY &&
                    _uiState.value.remoteResults.isEmpty()
                ) {
                    searchReferences(immediate = true)
                }
            }
            StudioLiveTab.ZONES -> {
                analyzeZonesForActiveLook()
            }
            else -> Unit
        }
    }

    fun onFilmstripTap(item: FilmstripLutItem) {
        val current = _uiState.value
        zoneWeightJob?.cancel()
        activeReferenceProxy = item.referenceProxy
        _uiState.update { state ->
            val restoredFilmstrip = state.filmstripItems.map { fs ->
                if (!fs.isOriginal && fs.rawLut !== fs.baseRawLut) {
                    fs.copy(rawLut = fs.baseRawLut)
                } else fs
            }
            state.copy(
                activeLutId = item.id,
                inlineIntensityLutId = null,
                intensity = if (item.isOriginal) 0f else item.intensity,
                activeMethod = ColorTransferMethod.fromKey(item.methodKey),
                filmstripItems = restoredFilmstrip,
                zoneOverrides = emptyMap(),
                zoneWeights = emptyMap(),
                selectedZoneWeight = 1.0f,
                isZoneMaskVisible = false,
                zoneMaskBitmap = null,
                isGradedImageSaved = false,
                exportedCubePath = null
            )
        }
        renderActivePreview()
        if (current.activeTab == StudioLiveTab.ZONES && !item.isOriginal) {
            analyzeZonesForActiveLook()
        }
    }

    fun onFilmstripLongPress(item: FilmstripLutItem) {
        if (item.isOriginal) return
        val fallbackHexes = item.paletteHexes.ifEmpty {
            _uiState.value.localColorAnalysis?.topColors?.map { it.hex }.orEmpty()
        }
        val target = ReferenceInfoTarget(
            id = item.id,
            title = item.label,
            sourceKind = item.sourceKind,
            matchScorePercent = item.matchScorePercent,
            paletteHexes = fallbackHexes,
            lightingTag = item.lightingTag,
            meanLuma = item.catalogItem?.meanLuma,
            contrastStd = item.catalogItem?.contrastStd,
            hasSkinFriendlyPalette = item.catalogItem?.hasSkinFriendlyPalette,
            filmstripItemId = item.id,
            catalogItem = item.catalogItem,
            remotePhoto = item.remotePhoto
        )
        _uiState.update { it.copy(inspectedReferenceInfo = target) }
        enrichRemoteReferenceInfoIfCached(target)
    }

    fun openReferenceInfoFromExplorer(unified: UnifiedExplorerItem) {
        val target = ReferenceInfoTarget(
            id = unified.id,
            title = unified.title,
            sourceKind = unified.sourceKind,
            matchScorePercent = unified.matchScorePercent,
            paletteHexes = unified.dominantHexes,
            lightingTag = unified.lightingTag,
            meanLuma = unified.meanLuma,
            contrastStd = unified.contrastStd,
            hasSkinFriendlyPalette = unified.hasSkinFriendlyPalette,
            filmstripItemId = _uiState.value.filmstripItems.firstOrNull { fs ->
                (unified.catalogItem != null && fs.id == "catalog_${unified.catalogItem.id}") ||
                    (unified.remotePhoto != null && fs.id == "unsplash_${unified.remotePhoto.id}")
            }?.id,
            catalogItem = unified.catalogItem,
            remotePhoto = unified.remotePhoto
        )
        _uiState.update { it.copy(inspectedReferenceInfo = target) }
        enrichRemoteReferenceInfoIfCached(target)
    }

    private fun enrichRemoteReferenceInfoIfCached(target: ReferenceInfoTarget) {
        val photo = target.remotePhoto ?: return
        val cachedAnalysis = remoteInfoAnalysisCache[photo.id]
        if (cachedAnalysis != null) {
            applyRemoteAnalysisToInspected(target.id, cachedAnalysis)
            return
        }
        val thumb = _uiState.value.remoteThumbnails[photo.id] ?: return
        if (thumb.isRecycled) return
        viewModelScope.launch {
            val analysis = withContext(Dispatchers.Default) {
                val (rgb, w, h) = bitmapToProxyRgb(thumb, 128)
                LocalColorAnalyzer.analyze(rgb, w, h, colorCount = 5)
            }
            remoteInfoAnalysisCache[photo.id] = analysis
            applyRemoteAnalysisToInspected(target.id, analysis)
        }
    }

    private fun applyRemoteAnalysisToInspected(targetId: String, analysis: LocalColorAnalysis) {
        val hexes = analysis.topColors.map { it.hex }.take(5)
        if (hexes.isEmpty()) return
        val lightTag = when {
            analysis.lighting.medianLuma < 0.36f -> "night"
            analysis.lighting.medianLuma > 0.68f -> "daylight"
            analysis.lighting.warmthBias > 0.16f -> "golden"
            else -> "overcast"
        }
        _uiState.update { state ->
            val current = state.inspectedReferenceInfo ?: return@update state
            if (current.id != targetId) return@update state
            state.copy(
                inspectedReferenceInfo = current.copy(
                    paletteHexes = hexes,
                    lightingTag = lightTag,
                    meanLuma = analysis.lighting.medianLuma,
                    contrastStd = analysis.lighting.contrastRange,
                    hasSkinFriendlyPalette = !analysis.lighting.isMonochrome
                )
            )
        }
    }

    fun closeReferenceInfo() {
        _uiState.update { it.copy(inspectedReferenceInfo = null) }
    }

    fun removeFilmstripItem(itemId: String) {
        val current = _uiState.value
        val (nextItems, nextActive, nextSlotA) = removeFilmstripItemFromList(
            items = current.filmstripItems,
            activeLutId = current.activeLutId,
            pinnedSlotALutId = current.pinnedSlotALutId,
            removeId = itemId
        )
        if (nextItems === current.filmstripItems) return
        val nextActiveItem = nextItems.firstOrNull { it.id == nextActive }
        if (nextActiveItem?.referenceProxy != null) {
            activeReferenceProxy = nextActiveItem.referenceProxy
        }
        _uiState.update {
            it.copy(
                filmstripItems = nextItems,
                activeLutId = nextActive,
                pinnedSlotALutId = nextSlotA,
                intensity = if (nextActiveItem == null || nextActiveItem.isOriginal) 0f else nextActiveItem.intensity,
                activeMethod = ColorTransferMethod.fromKey(nextActiveItem?.methodKey ?: it.activeMethod.key),
                inspectedReferenceInfo = if (it.inspectedReferenceInfo?.filmstripItemId == itemId) null else it.inspectedReferenceInfo,
                isGradedImageSaved = false,
                exportedCubePath = null
            )
        }
        renderActivePreview()
        if (_uiState.value.viewportMode == StudioViewportMode.AB_LUT) {
            ensureSlotABitmap()
        }
    }

    fun pinReferenceToSlotA(target: ReferenceInfoTarget) {
        val fsId = target.filmstripItemId
        closeReferenceInfo()
        if (fsId != null) {
            _uiState.update {
                it.copy(pinnedSlotALutId = fsId, viewportMode = StudioViewportMode.AB_LUT)
            }
            ensureSlotABitmap()
            return
        }
        applyReferenceInfoLook(target) {
            val newId = _uiState.value.activeLutId
            _uiState.update {
                it.copy(pinnedSlotALutId = newId, viewportMode = StudioViewportMode.AB_LUT)
            }
            ensureSlotABitmap()
        }
    }

    fun editSlidersForReference(target: ReferenceInfoTarget) {
        val fsItem = target.filmstripItemId?.let { id ->
            _uiState.value.filmstripItems.firstOrNull { it.id == id }
        }
        closeReferenceInfo()
        if (fsItem != null) {
            onFilmstripTap(fsItem)
            _uiState.update {
                it.copy(activeTab = StudioLiveTab.SETTINGS, viewportMode = StudioViewportMode.ORIG_SPLIT)
            }
        } else {
            applyReferenceInfoLook(target) {
                _uiState.update {
                    it.copy(activeTab = StudioLiveTab.SETTINGS, viewportMode = StudioViewportMode.ORIG_SPLIT)
                }
            }
        }
    }

    fun saveReferenceInfoAsPreset(target: ReferenceInfoTarget, onReadyToOpenDialog: () -> Unit) {
        val fsItem = target.filmstripItemId?.let { id ->
            _uiState.value.filmstripItems.firstOrNull { it.id == id }
        }
        closeReferenceInfo()
        if (fsItem != null) {
            onFilmstripTap(fsItem)
            onReadyToOpenDialog()
        } else {
            applyReferenceInfoLook(target) {
                onReadyToOpenDialog()
            }
        }
    }

    fun applyReferenceInfoLook(target: ReferenceInfoTarget, onApplied: (() -> Unit)? = null) {
        closeReferenceInfo()
        target.catalogItem?.let { item ->
            extractLutFromCatalogItem(item, onApplied)
            return
        }
        target.remotePhoto?.let { photo ->
            extractLutFromRemotePhoto(photo, onApplied)
            return
        }
        target.filmstripItemId?.let { fsId ->
            _uiState.value.filmstripItems.firstOrNull { it.id == fsId }?.let { item ->
                onFilmstripTap(item)
                _uiState.update { it.copy(activeTab = StudioLiveTab.SETTINGS) }
                onApplied?.invoke()
            }
        }
    }

    private fun resolveZoneIdForIndex(state: StudioLiveUiState, zoneIndex: Int): Int =
        state.zoneTransferSummary?.sourceZones?.getOrNull(zoneIndex)?.id ?: (zoneIndex.coerceAtLeast(0) + 1)

    private fun zoneModelCacheKey(activeItem: FilmstripLutItem): String =
        "$activeSourceId|${activeItem.id}|${activeItem.baseRawLut.contentHashCode()}"

    private suspend fun getOrFitZoneModel(
        srcRgb: ByteArray,
        sw: Int,
        sh: Int,
        activeItem: FilmstripLutItem?,
        @Suppress("UNUSED_PARAMETER") state: StudioLiveUiState,
        @Suppress("UNUSED_PARAMETER") overrides: Map<Int, Int>
    ): ZoneTransferModel? {
        if (activeItem == null || activeItem.isOriginal) return null
        val cacheKey = zoneModelCacheKey(activeItem)
        cachedZoneModels[cacheKey]?.let { return it }
        val existingSourcePalette = cachedSourceZonePalette
        val refProxy = activeItem.referenceProxy ?: activeReferenceProxy
        val fitted = withContext(Dispatchers.Default) {
            val model = if (refProxy != null) {
                val resizedRef = KMeans.resizeBilinear(refProxy.pixels, refProxy.width, refProxy.height, sw, sh)
                fitZoneTransfer(
                    source = srcRgb,
                    srcW = sw,
                    srcH = sh,
                    reference = resizedRef,
                    refW = sw,
                    refH = sh,
                    zoneCount = ZONE_COUNT,
                    cachedSourcePalette = existingSourcePalette
                )
            } else {
                fitZoneTransferFromLut(
                    source = srcRgb,
                    srcW = sw,
                    srcH = sh,
                    baseLutRgb = activeItem.baseRawLut,
                    lutSize = activeItem.lutSize,
                    zoneCount = ZONE_COUNT,
                    cachedSourcePalette = existingSourcePalette
                )
            }
            // Pre-warm OKLab L_0 delta + softmax weights on baseRawLut once so slider drags run < 2 ms.
            model.prewarmModulationCache(activeItem.baseRawLut, activeItem.lutSize)
            model
        }
        cachedZoneModels[cacheKey] = fitted
        cachedSourceZonePalette = fitted.source
        return fitted
    }

    fun analyzeZonesForActiveLook() {
        val srcRgb = sourceProxyRgb ?: return
        val sw = sourceProxyW
        val sh = sourceProxyH
        val stateSnapshot = _uiState.value
        val activeItem = stateSnapshot.activeFilmstripItem

        viewModelScope.launch {
            _uiState.update { it.copy(isAnalyzingZones = true) }
            val fittedModel = getOrFitZoneModel(
                srcRgb = srcRgb,
                sw = sw,
                sh = sh,
                activeItem = activeItem,
                state = stateSnapshot,
                overrides = stateSnapshot.zoneOverrides
            )
            val result = withContext(Dispatchers.Default) {
                val srcPalette = fittedModel?.source
                    ?: cachedSourceZonePalette
                    ?: KMeans.analyzeZones(srcRgb, sw, sh, ZONE_COUNT).also { cachedSourceZonePalette = it }
                val srcAnalysis = ZonePaletteAnalysis(
                    zoneCount = srcPalette.zones.size,
                    zones = srcPalette.zones.map { z ->
                        ZoneDescriptor(
                            id = z.id,
                            area = z.area,
                            lRank = z.lRank,
                            mean = z.mean.toList(),
                            hex = z.hex,
                            centroidXY = listOf(z.centroidXy.first, z.centroidXy.second),
                            bbox = z.bbox.toList()
                        )
                    },
                    labelsShape = listOf(srcPalette.height, srcPalette.width)
                )

                if (fittedModel == null) {
                    return@withContext Triple(srcAnalysis, null, null)
                }

                val refPalette = fittedModel.reference
                val refAnalysis = ZonePaletteAnalysis(
                    zoneCount = refPalette.zones.size,
                    zones = refPalette.zones.map { z ->
                        ZoneDescriptor(
                            id = z.id,
                            area = z.area,
                            lRank = z.lRank,
                            mean = z.mean.toList(),
                            hex = z.hex,
                            centroidXY = listOf(z.centroidXy.first, z.centroidXy.second),
                            bbox = z.bbox.toList()
                        )
                    },
                    labelsShape = listOf(refPalette.height, refPalette.width)
                )

                val overrides = stateSnapshot.zoneOverrides
                val links = srcPalette.zones.map { srcZone ->
                    val link = fittedModel.table.link(srcZone.id)
                    val overrideRefId = overrides[srcZone.id]
                    val targetMap = link.targets.mapKeys { it.key.toString() }
                    val primary = overrideRefId
                        ?: link.targets.maxByOrNull { it.value }?.key
                        ?: -1
                    ZoneLink(
                        sourceZone = srcZone.id,
                        targets = targetMap,
                        strength = stateSnapshot.zoneWeights[srcZone.id] ?: 1.0f,
                        locked = false,
                        origin = if (overrideRefId != null) "user" else "auto",
                        isOverridden = overrideRefId != null,
                        primaryTarget = primary
                    )
                }

                val summary = ZoneTransferSummary(
                    sourceZoneIds = srcPalette.zones.map { it.id },
                    referenceZoneIds = refPalette.zones.map { it.id },
                    analysisId = fittedModel.analysisId,
                    method = "zones",
                    correspondence = links,
                    sourceZones = srcPalette.zones.mapIndexed { i, z ->
                        ZoneInfo(
                            id = z.id,
                            hex = z.hex,
                            area = z.area,
                            lRank = z.lRank,
                            meanOklab = z.mean.toList(),
                            name = ZONE_NAMES.getOrElse(i) { "Z${i + 1}" },
                            pixelPercentage = z.area * 100f
                        )
                    },
                    referenceZones = refPalette.zones.mapIndexed { i, z ->
                        ZoneInfo(
                            id = z.id,
                            hex = z.hex,
                            area = z.area,
                            lRank = z.lRank,
                            meanOklab = z.mean.toList(),
                            name = ZONE_NAMES.getOrElse(i) { "Z${i + 1}" },
                            pixelPercentage = z.area * 100f
                        )
                    },
                    userOverrides = overrides.mapKeys { it.key.toString() }
                )
                Triple(srcAnalysis, refAnalysis, summary)
            }

            _uiState.update { state ->
                val selIdx = state.selectedZoneIndex
                val selWeight = if (selIdx >= 0) {
                    val selId = result.third?.sourceZones?.getOrNull(selIdx)?.id ?: (selIdx + 1)
                    state.zoneWeights[selId] ?: state.selectedZoneWeight
                } else {
                    state.selectedZoneWeight
                }
                state.copy(
                    isAnalyzingZones = false,
                    zoneSourceAnalysis = result.first,
                    zoneReferenceAnalysis = result.second,
                    zoneTransferSummary = result.third,
                    selectedZoneWeight = selWeight
                )
            }
            if (_uiState.value.isZoneMaskVisible && _uiState.value.selectedZoneIndex >= 0) {
                rebuildInRamZoneMask(_uiState.value.selectedZoneIndex, _uiState.value.zoneMaskMode)
            }
        }
    }

    fun onZoneCorrespondenceChanged(srcZoneId: Int, refZoneId: Int) {
        val nextOverrides = _uiState.value.zoneOverrides.toMutableMap().apply {
            this[srcZoneId] = refZoneId
        }
        _uiState.update { it.copy(zoneOverrides = nextOverrides) }
        applyZoneOverridesAndRefresh(nextOverrides, _uiState.value.zoneWeights)
    }

    fun resetZoneCorrespondences() {
        zoneWeightJob?.cancel()
        val current = _uiState.value
        val activeItem = current.activeFilmstripItem
        _uiState.update { state ->
            val restoredFilmstrip = if (activeItem != null && !activeItem.isOriginal) {
                state.filmstripItems.map { item ->
                    if (item.id == activeItem.id) item.copy(rawLut = item.baseRawLut) else item
                }
            } else {
                state.filmstripItems
            }
            state.copy(
                filmstripItems = restoredFilmstrip,
                zoneOverrides = emptyMap(),
                zoneWeights = emptyMap(),
                selectedZoneWeight = 1.0f,
                isZoneMaskVisible = false,
                zoneMaskBitmap = null,
                isGradedImageSaved = false,
                exportedCubePath = null
            )
        }
        renderActivePreview()
        analyzeZonesForActiveLook()
    }

    private fun applyZoneOverridesAndRefresh(
        overrides: Map<Int, Int>,
        weights: Map<Int, Float> = _uiState.value.zoneWeights
    ) {
        val srcRgb = sourceProxyRgb ?: return
        val sw = sourceProxyW
        val sh = sourceProxyH
        val stateSnapshot = _uiState.value
        val activeItem = stateSnapshot.activeFilmstripItem
        if (activeItem == null || activeItem.isOriginal) return

        viewModelScope.launch {
            val model = getOrFitZoneModel(srcRgb, sw, sh, activeItem, stateSnapshot, overrides) ?: return@launch
            val zonedLut = withContext(Dispatchers.Default) {
                model.bakeModulatedLutFast(
                    baseLutRgb = activeItem.baseRawLut,
                    lutSize = activeItem.lutSize,
                    weights = weights,
                    overrides = overrides
                )
            }
            _uiState.update { state ->
                val updated = state.filmstripItems.map { item ->
                    if (item.id == activeItem.id) {
                        item.copy(rawLut = zonedLut)
                    } else item
                }
                state.copy(
                    filmstripItems = updated,
                    isGradedImageSaved = false,
                    exportedCubePath = null
                )
            }
            renderActivePreview()
            analyzeZonesForActiveLook()
        }
    }

    fun selectZoneForMask(zoneIndex: Int) {
        val current = _uiState.value
        val zoneId = resolveZoneIdForIndex(current, zoneIndex)
        val nextWeight = current.zoneWeights[zoneId] ?: 1.0f
        _uiState.update {
            it.copy(
                selectedZoneIndex = zoneIndex,
                selectedZoneWeight = nextWeight
            )
        }
        if (current.isZoneMaskVisible) {
            rebuildInRamZoneMask(zoneIndex, current.zoneMaskMode)
        }
    }

    fun toggleZoneMaskMode() {
        val current = _uiState.value
        val nextVisible = !current.isZoneMaskVisible
        val targetIdx = if (current.selectedZoneIndex >= 0) current.selectedZoneIndex else 2
        if (nextVisible) {
            val zoneId = resolveZoneIdForIndex(current, targetIdx)
            _uiState.update {
                it.copy(
                    isZoneMaskVisible = true,
                    selectedZoneIndex = targetIdx,
                    selectedZoneWeight = it.zoneWeights[zoneId] ?: 1.0f
                )
            }
            rebuildInRamZoneMask(targetIdx, current.zoneMaskMode)
        } else {
            _uiState.update { it.copy(isZoneMaskVisible = false, zoneMaskBitmap = null) }
        }
    }

    fun setSelectedZoneWeight(weight: Float) {
        val clamped = weight.coerceIn(0f, 1.5f)
        val current = _uiState.value
        val targetZoneIdx = current.selectedZoneIndex.coerceAtLeast(0)
        val targetZoneId = resolveZoneIdForIndex(current, targetZoneIdx)
        val nextWeights = current.zoneWeights + (targetZoneId to clamped)
        _uiState.update {
            it.copy(
                selectedZoneWeight = clamped,
                zoneWeights = nextWeights
            )
        }
        val activeItem = current.activeFilmstripItem
        if (activeItem == null || activeItem.isOriginal) return
        val srcRgb = sourceProxyRgb ?: return
        val sw = sourceProxyW
        val sh = sourceProxyH
        val overridesSnapshot = current.zoneOverrides

        zoneWeightJob?.cancel()
        zoneWeightJob = viewModelScope.launch {
            val model = getOrFitZoneModel(srcRgb, sw, sh, activeItem, current, overridesSnapshot) ?: return@launch
            val zonedLut = withContext(Dispatchers.Default) {
                model.bakeModulatedLutFast(
                    baseLutRgb = activeItem.baseRawLut,
                    lutSize = activeItem.lutSize,
                    weights = nextWeights,
                    overrides = overridesSnapshot
                )
            }
            _uiState.update { state ->
                val updated = state.filmstripItems.map { item ->
                    if (item.id == activeItem.id) {
                        item.copy(rawLut = zonedLut)
                    } else item
                }
                state.copy(
                    filmstripItems = updated,
                    isGradedImageSaved = false,
                    exportedCubePath = null
                )
            }
            renderActivePreview(isDragging = true)
            delay(120L)
            renderActivePreview(isDragging = false)
        }
    }

    fun setExplorerSearchFocused(focused: Boolean) {
        _uiState.update { it.copy(isSearchFocused = focused) }
    }

    private fun rebuildInRamZoneMask(zoneIndex: Int, mode: String) {
        val srcRgb = sourceProxyRgb ?: return
        val sw = sourceProxyW
        val sh = sourceProxyH
        viewModelScope.launch {
            _uiState.update { it.copy(isGeneratingZoneMask = true) }
            val maskBmp = withContext(Dispatchers.Default) {
                val palette = cachedSourceZonePalette
                    ?: KMeans.analyzeZones(srcRgb, sw, sh, ZONE_COUNT).also { cachedSourceZonePalette = it }
                val (maskRgb, mw, mh) = buildZoneMaskRgb(srcRgb, sw, sh, palette, zoneIndex, mode)
                rgbToBitmap(maskRgb, mw, mh)
            }
            _uiState.update { it.copy(isGeneratingZoneMask = false, zoneMaskBitmap = maskBmp) }
        }
    }

    fun swapSlotsAB() {
        val current = _uiState.value
        val aId = current.pinnedSlotALutId ?: return
        val bId = current.activeLutId
        if (aId == bId) return
        _uiState.update {
            it.copy(
                pinnedSlotALutId = bId,
                activeLutId = aId
            )
        }
        ensureSlotABitmap()
        renderActivePreview()
    }

    fun keepSlotA() {
        val aId = _uiState.value.pinnedSlotALutId ?: return
        val item = _uiState.value.filmstripItems.firstOrNull { it.id == aId } ?: return
        if (item.referenceProxy != null) {
            activeReferenceProxy = item.referenceProxy
        }
        _uiState.update {
            it.copy(
                activeLutId = aId,
                intensity = item.intensity,
                activeMethod = ColorTransferMethod.fromKey(item.methodKey),
                viewportMode = StudioViewportMode.ORIG_SPLIT,
                isGradedImageSaved = false,
                exportedCubePath = null
            )
        }
        renderActivePreview()
    }

    fun keepSlotB() {
        _uiState.update { it.copy(viewportMode = StudioViewportMode.ORIG_SPLIT) }
        renderActivePreview()
    }

    fun addLocalReferenceFromUri(uri: Uri) {
        val srcRgb = sourceProxyRgb ?: return
        val sw = sourceProxyW
        val sh = sourceProxyH

        viewModelScope.launch {
            val loadedRef = withContext(Dispatchers.IO) {
                runCatching {
                    val app = getApplication<Application>()
                    val displayName = resolveUriDisplayName(app, uri)
                    app.contentResolver.openInputStream(uri)?.use { input ->
                        val rawBytes = input.readBytes()
                        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                        BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, bounds)
                        val maxSide = max(bounds.outWidth, bounds.outHeight)
                        var sample = 1
                        while (maxSide / (sample * 2) >= MAX_PROXY_DIM) sample *= 2
                        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
                        val bmp = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, opts) ?: return@use null
                        val (refRgb, rw, rh) = bitmapToProxyRgb(bmp, MAX_PROXY_DIM)
                        val cachedRefFile = File(app.cacheDir, "studio_refs/ref_${System.currentTimeMillis()}.jpg").apply {
                            parentFile?.mkdirs()
                        }
                        FileOutputStream(cachedRefFile).use { out ->
                            bmp.compress(Bitmap.CompressFormat.JPEG, 88, out)
                        }
                        bmp.recycle()
                        Triple(DecodedRgbImage(refRgb, rw, rh, false), cachedRefFile.absolutePath, displayName)
                    }
                }.getOrNull()
            } ?: return@launch

            val decoded = loadedRef.first
            val cachedRefPath = loadedRef.second
            val label = loadedRef.third

            activeReferenceProxy = decoded
            val method = _uiState.value.activeMethod
            val rawLut = withContext(Dispatchers.Default) {
                computeRawLutForMethod(srcRgb, sw, sh, decoded.pixels, decoded.width, decoded.height, method.key)
            }
            val paletteHexes = withContext(Dispatchers.Default) {
                LocalColorAnalyzer.analyze(decoded.pixels, decoded.width, decoded.height, colorCount = 5)
                    .topColors.map { it.hex }
            }
            val thumbBmp = withContext(Dispatchers.Default) {
                BatchLutPreviewer.renderBatch(
                    sourceRgb = srcRgb,
                    width = sw,
                    height = sh,
                    items = listOf(LutPreviewItem("local_ref", rawLut, 33))
                ).firstOrNull()?.let { rgbToBitmap(it.rgb, it.width, it.height) }
            }
            val newId = "photo_b_${System.currentTimeMillis()}"
            val newItem = FilmstripLutItem(
                id = newId,
                label = label,
                methodKey = method.key,
                intensity = _uiState.value.intensity.coerceAtLeast(0.80f),
                rawLut = rawLut,
                lutSize = 33,
                previewBitmap = thumbBmp,
                referenceProxy = decoded,
                paletteHexes = paletteHexes,
                referenceImagePath = cachedRefPath
            )
            _uiState.update { state ->
                val head = state.filmstripItems.firstOrNull()
                val rest = state.filmstripItems.drop(1)
                val nextTab = if (state.activeTab == StudioLiveTab.EXPLORER) StudioLiveTab.SETTINGS else state.activeTab
                state.copy(
                    filmstripItems = listOfNotNull(head, newItem) + rest,
                    activeLutId = newId,
                    activeTab = nextTab,
                    viewportMode = StudioViewportMode.ORIG_SPLIT,
                    isGradedImageSaved = false,
                    exportedCubePath = null
                )
            }
            renderActivePreview()
        }
    }

    fun loadExternalCubeForReEdit(
        cubePath: String,
        label: String,
        initialIntensity: Float
    ) {
        val srcRgb = sourceProxyRgb ?: return
        val sw = sourceProxyW
        val sh = sourceProxyH
        val targetIntensity = initialIntensity.coerceIn(0f, 1f)

        val presetMatch = _uiState.value.savedPresets.firstOrNull { preset ->
            preset.cubeFilePath == cubePath || preset.name.equals(label, ignoreCase = true)
        }
        if (presetMatch != null) {
            selectSavedPreset(presetMatch.copy(intensity = targetIntensity))
            return
        }

        viewModelScope.launch {
            val parsedCube = withContext(Dispatchers.IO) {
                val f = File(cubePath)
                if (f.isFile) runCatching { FileInputStream(f).use { CubeParser.parse(it) } }.getOrNull() else null
            } ?: return@launch

            val thumb = withContext(Dispatchers.Default) {
                BatchLutPreviewer.renderBatch(
                    sourceRgb = srcRgb,
                    width = sw,
                    height = sh,
                    items = listOf(LutPreviewItem("reedit_lut", parsedCube.data, parsedCube.size))
                ).firstOrNull()?.let { rgbToBitmap(it.rgb, it.width, it.height) }
            }
            val item = FilmstripLutItem(
                id = "reedit_${System.currentTimeMillis()}",
                label = label.ifBlank { "LUT" }.take(10),
                methodKey = ColorTransferMethod.LOOK.key,
                intensity = targetIntensity,
                rawLut = parsedCube.data,
                lutSize = parsedCube.size,
                previewBitmap = thumb
            )
            _uiState.update { state ->
                val head = state.filmstripItems.firstOrNull()
                val rest = state.filmstripItems.drop(1)
                state.copy(
                    filmstripItems = listOfNotNull(head, item) + rest,
                    activeLutId = item.id,
                    activeMethod = ColorTransferMethod.LOOK,
                    intensity = targetIntensity,
                    viewportMode = StudioViewportMode.ORIG_SPLIT,
                    activeTab = StudioLiveTab.SETTINGS,
                    isGradedImageSaved = false,
                    exportedCubePath = null
                )
            }
            renderActivePreview()
        }
    }

    fun selectSavedPreset(preset: ColorimetryPreset) {
        val srcRgb = sourceProxyRgb ?: return
        val sw = sourceProxyW
        val sh = sourceProxyH

        val existing = _uiState.value.filmstripItems.firstOrNull { it.id == preset.id }
        if (existing != null && !existing.isOriginal) {
            onFilmstripTap(existing)
            return
        }

        viewModelScope.launch {
            val loaded = withContext(Dispatchers.Default) {
                loadPresetLut(srcRgb, sw, sh, preset)
            }
            val thumb = withContext(Dispatchers.Default) {
                BatchLutPreviewer.renderBatch(
                    sourceRgb = srcRgb,
                    width = sw,
                    height = sh,
                    items = listOf(LutPreviewItem(preset.id, loaded.first, 33))
                ).firstOrNull()?.let { rgbToBitmap(it.rgb, it.width, it.height) }
            }
            val item = FilmstripLutItem(
                id = preset.id,
                label = preset.name.take(10),
                methodKey = preset.method.key,
                intensity = preset.intensity,
                rawLut = loaded.first,
                lutSize = 33,
                previewBitmap = thumb,
                referenceProxy = loaded.second,
                paletteHexes = preset.paletteHexes,
                referenceImagePath = preset.referenceImagePath
            )
            activeReferenceProxy = loaded.second
            _uiState.update { state ->
                val head = state.filmstripItems.firstOrNull()
                val rest = state.filmstripItems.drop(1).filterNot { it.id == item.id }
                state.copy(
                    filmstripItems = listOfNotNull(head, item) + rest,
                    activeLutId = item.id,
                    activeMethod = preset.method,
                    intensity = preset.intensity,
                    viewportMode = StudioViewportMode.ORIG_SPLIT,
                    isGradedImageSaved = false,
                    exportedCubePath = null
                )
            }
            renderActivePreview()
        }
    }

    fun applyLocalLook(look: IndexedLocalLook) {
        val presetMatch = _uiState.value.savedPresets.firstOrNull { it.id == look.id }
        if (presetMatch != null) {
            selectSavedPreset(presetMatch)
            _uiState.update { it.copy(activeTab = StudioLiveTab.LOOKS) }
            return
        }

        val srcRgb = sourceProxyRgb ?: return
        val sw = sourceProxyW
        val sh = sourceProxyH

        viewModelScope.launch {
            val parsedCube = withContext(Dispatchers.IO) {
                look.cubeFilePath?.let { path ->
                    val f = File(path)
                    if (f.isFile) runCatching { FileInputStream(f).use { CubeParser.parse(it) } }.getOrNull() else null
                }
            }
            val refProxy = withContext(Dispatchers.IO) {
                look.referenceImagePath?.let { path ->
                    val f = File(path)
                    if (f.isFile) {
                        runCatching {
                            val bmp = BitmapFactory.decodeFile(path) ?: return@runCatching null
                            val (rgb, w, h) = bitmapToProxyRgb(bmp, MAX_PROXY_DIM)
                            bmp.recycle()
                            DecodedRgbImage(rgb, w, h, false)
                        }.getOrNull()
                    } else null
                }
            }
            val rawLut = parsedCube?.data ?: withContext(Dispatchers.Default) {
                if (refProxy != null) {
                    computeRawLutForMethod(srcRgb, sw, sh, refProxy.pixels, refProxy.width, refProxy.height, look.methodKey)
                } else {
                    LutGenerator.generateIdentityGrid(33)
                }
            }
            val lutSize = parsedCube?.size ?: 33
            val thumb = withContext(Dispatchers.Default) {
                BatchLutPreviewer.renderBatch(
                    sourceRgb = srcRgb,
                    width = sw,
                    height = sh,
                    items = listOf(LutPreviewItem(look.id, rawLut, lutSize))
                ).firstOrNull()?.let { rgbToBitmap(it.rgb, it.width, it.height) }
            }
            activeReferenceProxy = refProxy
            val item = FilmstripLutItem(
                id = "local_${look.id}",
                label = look.name.take(12),
                methodKey = look.methodKey,
                intensity = _uiState.value.intensity.coerceAtLeast(0.80f),
                rawLut = rawLut,
                lutSize = lutSize,
                previewBitmap = thumb,
                referenceProxy = refProxy,
                referenceImagePath = look.referenceImagePath
            )
            _uiState.update { state ->
                val head = state.filmstripItems.firstOrNull()
                val rest = state.filmstripItems.drop(1).filterNot { it.id == item.id }
                state.copy(
                    filmstripItems = listOfNotNull(head, item) + rest,
                    activeLutId = item.id,
                    activeMethod = ColorTransferMethod.fromKey(look.methodKey),
                    activeTab = StudioLiveTab.LOOKS,
                    viewportMode = StudioViewportMode.ORIG_SPLIT,
                    isGradedImageSaved = false,
                    exportedCubePath = null
                )
            }
            renderActivePreview()
        }
    }

    fun runAutoLut(profile: AutoLutProfile = _uiState.value.autoProfile) {
        val srcBmp = _uiState.value.sourceBitmap ?: return
        val rgb = sourceProxyRgb ?: return
        val w = sourceProxyW
        val h = sourceProxyH
        val activeItem = _uiState.value.activeFilmstripItem
        val refProxy = activeItem?.referenceProxy ?: activeReferenceProxy

        viewModelScope.launch {
            _uiState.update { it.copy(isCalibratingAuto = true, autoProfile = profile) }
            val faces = faceRegionDetector.detectFaces(srcBmp)

            val calibration = withContext(Dispatchers.Default) {
                if (refProxy != null) {
                    val candidates = AutoLutCalibrator.buildCandidateRawLuts(
                        sourceRgb = rgb,
                        srcW = w,
                        srcH = h,
                        refRgb = refProxy.pixels,
                        refW = refProxy.width,
                        refH = refProxy.height,
                        lutSize = 33
                    )
                    val res = AutoLutCalibrator.calibrateFromCandidates(
                        sourceRgb = rgb,
                        width = w,
                        height = h,
                        candidateRawLuts = candidates,
                        lutSize = 33,
                        faceBoxes = faces,
                        profile = profile
                    )
                    res to candidates[res.bestMethod]
                } else {
                    val rawLut = activeItem?.rawLut ?: LutGenerator.generateIdentityGrid(33)
                    val lutSize = activeItem?.lutSize ?: 33
                    val candidateMethod = CandidateTransferMethod.entries.firstOrNull {
                        it.key == activeItem?.methodKey
                    } ?: CandidateTransferMethod.LOOK
                    val res = AutoLutCalibrator.calibrate(
                        sourceRgb = rgb,
                        width = w,
                        height = h,
                        rawLut = rawLut,
                        lutSize = lutSize,
                        method = candidateMethod,
                        faceBoxes = faces,
                        profile = profile
                    )
                    res to null
                }
            }

            val cal = calibration.first
            val winningLut = calibration.second

            _uiState.update { state ->
                val updatedItems = if (winningLut != null && activeItem != null && !activeItem.isOriginal) {
                    state.filmstripItems.map { item ->
                        if (item.id == activeItem.id) {
                            item.copy(
                                rawLut = winningLut,
                                baseRawLut = winningLut,
                                methodKey = cal.bestMethod.key,
                                intensity = cal.intensity
                            )
                        } else item
                    }
                } else state.filmstripItems

                state.copy(
                    isCalibratingAuto = false,
                    autoProfile = profile,
                    activeMethod = ColorTransferMethod.fromKey(cal.bestMethod.key),
                    intensity = cal.intensity,
                    skinProtection = cal.skinProtection,
                    preserveLuminance = cal.preserveLuminance,
                    neutralLock = cal.neutralLock,
                    preserveVivid = cal.preserveVivid,
                    smoothSigma = cal.smoothSigma,
                    hasFaceDetected = cal.hasFaceDetected,
                    detectedFaceBoxes = faces,
                    filmstripItems = updatedItems,
                    zoneOverrides = emptyMap(),
                    zoneWeights = emptyMap(),
                    selectedZoneWeight = 1.0f,
                    isZoneMaskVisible = false,
                    zoneMaskBitmap = null,
                    isGradedImageSaved = false,
                    exportedCubePath = null
                )
            }
            refreshCatalogResults()
            renderActivePreview()
        }
    }

    fun setMethod(method: ColorTransferMethod) {
        val srcRgb = sourceProxyRgb
        val sw = sourceProxyW
        val sh = sourceProxyH
        val activeItem = _uiState.value.activeFilmstripItem

        // Immediate UI selection feedback on tap
        _uiState.update { it.copy(activeMethod = method) }

        if (srcRgb == null || activeItem == null || activeItem.isOriginal) {
            return
        }

        methodSwitchJob?.cancel()
        methodSwitchJob = viewModelScope.launch {
            val computedPair = withContext(Dispatchers.Default) {
                val refProxy = resolveOrSynthesizeReferenceProxy(activeItem, srcRgb, sw, sh)
                    ?: return@withContext null
                val recomputed = computeRawLutForMethod(
                    srcRgb = srcRgb,
                    sw = sw,
                    sh = sh,
                    refRgb = refProxy.pixels,
                    rw = refProxy.width,
                    rh = refProxy.height,
                    methodKey = method.key,
                    lutSize = activeItem.lutSize
                )
                refProxy to recomputed
            } ?: return@launch

            val (resolvedRefProxy, recomputed) = computedPair
            activeReferenceProxy = resolvedRefProxy
            _uiState.update { state ->
                val updatedItems = state.filmstripItems.map { item ->
                    if (item.id == activeItem.id) {
                        item.copy(
                            rawLut = recomputed,
                            baseRawLut = recomputed,
                            methodKey = method.key,
                            referenceProxy = item.referenceProxy ?: resolvedRefProxy
                        )
                    } else item
                }
                state.copy(
                    activeMethod = method,
                    filmstripItems = updatedItems,
                    isGradedImageSaved = false,
                    exportedCubePath = null
                )
            }
            val latestState = _uiState.value
            if (latestState.zoneOverrides.isNotEmpty() ||
                latestState.zoneWeights.any { kotlin.math.abs(it.value - 1.0f) > 1e-4f }
            ) {
                applyZoneOverridesAndRefresh(latestState.zoneOverrides, latestState.zoneWeights)
            } else {
                renderActivePreview()
            }
        }
    }

    private suspend fun resolveOrSynthesizeReferenceProxy(
        activeItem: FilmstripLutItem,
        srcRgb: ByteArray,
        sw: Int,
        sh: Int
    ): DecodedRgbImage? {
        activeItem.referenceProxy?.let { return it }
        activeReferenceProxy?.let { return it }
        val refPath = activeItem.referenceImagePath
        if (!refPath.isNullOrBlank() && File(refPath).isFile) {
            val decoded = runCatching {
                val bmp = BitmapFactory.decodeFile(refPath) ?: return@runCatching null
                val (rgb, rw, rh) = bitmapToProxyRgb(bmp, MAX_PROXY_DIM)
                bmp.recycle()
                DecodedRgbImage(rgb, rw, rh, false)
            }.getOrNull()
            if (decoded != null) return decoded
        }
        val baseLut = activeItem.baseRawLut
        if (baseLut.isNotEmpty() && !activeItem.isOriginal) {
            val graded = BatchLutPreviewer.renderBatch(
                sourceRgb = srcRgb,
                width = sw,
                height = sh,
                items = listOf(LutPreviewItem(activeItem.id, baseLut, activeItem.lutSize))
            ).firstOrNull()
            if (graded != null) {
                return DecodedRgbImage(graded.rgb, graded.width, graded.height, false)
            }
        }
        return null
    }

    fun setLutSize(lutSize: LutSize) {
        _uiState.update { it.copy(lutSize = lutSize, exportedCubePath = null) }
    }

    fun resetSliders() {
        updateSlider(
            intensity = 1.0f,
            skinProtection = 0.0f,
            preserveLuminance = 0.0f,
            neutralLock = 0.0f,
            preserveVivid = 0.0f,
            smoothSigma = 0.0f,
            isDragging = false
        )
    }

    fun updateSlider(
        intensity: Float = _uiState.value.intensity,
        skinProtection: Float = _uiState.value.skinProtection,
        preserveLuminance: Float = _uiState.value.preserveLuminance,
        neutralLock: Float = _uiState.value.neutralLock,
        preserveVivid: Float = _uiState.value.preserveVivid,
        smoothSigma: Float = _uiState.value.smoothSigma,
        isDragging: Boolean = false
    ) {
        val prev = _uiState.value
        val refinementChanged = skinProtection != prev.skinProtection ||
            preserveLuminance != prev.preserveLuminance ||
            neutralLock != prev.neutralLock ||
            preserveVivid != prev.preserveVivid ||
            smoothSigma != prev.smoothSigma

        _uiState.update { state ->
            val updatedItems = state.filmstripItems.map { item ->
                if (item.id == state.activeLutId && !item.isOriginal) {
                    item.copy(intensity = intensity)
                } else {
                    item
                }
            }
            state.copy(
                intensity = intensity,
                skinProtection = skinProtection,
                preserveLuminance = preserveLuminance,
                neutralLock = neutralLock,
                preserveVivid = preserveVivid,
                smoothSigma = smoothSigma,
                filmstripItems = updatedItems,
                isGradedImageSaved = false,
                exportedCubePath = null
            )
        }

        // Pure GPU Alpha path for intensity: 0 ms CPU recomputation, 120 FPS in Compose
        if (!refinementChanged) {
            return
        }

        if (isDragging) {
            needsLodRefinementAfterDrag = true
            sliderThrottler.submit(Unit)
        } else {
            needsLodRefinementAfterDrag = false
            renderActivePreview(isDragging = false, immediateMedium = true)
        }
    }

    fun onSliderDragFinished() {
        if (!needsLodRefinementAfterDrag) return
        needsLodRefinementAfterDrag = false
        sliderThrottler.flush()
        renderActivePreview(isDragging = false, immediateMedium = true)
        if (_uiState.value.viewportMode == StudioViewportMode.AB_LUT) {
            ensureSlotABitmap(immediateMedium = true)
        }
    }

    fun setExplorerMixFilter(mixFilter: ExplorerMixFilter) {
        val effectiveFilter = if (mixFilter == ExplorerMixFilter.UNSPLASH_ONLY && !referencePhotoSource.isConfigured) {
            ExplorerMixFilter.CATALOG_ONLY
        } else {
            mixFilter
        }
        val mappedMode = if (effectiveFilter == ExplorerMixFilter.UNSPLASH_ONLY) {
            ExplorerSourceMode.UNSPLASH
        } else {
            ExplorerSourceMode.CATALOG
        }
        _uiState.update {
            it.copy(
                explorerMixFilter = effectiveFilter,
                explorerSourceMode = mappedMode
            )
        }
        refreshExplorerFeed()
        if (effectiveFilter != ExplorerMixFilter.CATALOG_ONLY &&
            referencePhotoSource.isConfigured &&
            _uiState.value.remoteResults.isEmpty()
        ) {
            searchReferences(immediate = true)
        }
    }

    fun setExplorerSourceMode(mode: ExplorerSourceMode) {
        val targetMix = when (mode) {
            ExplorerSourceMode.CATALOG -> ExplorerMixFilter.CATALOG_ONLY
            ExplorerSourceMode.UNSPLASH -> ExplorerMixFilter.UNSPLASH_ONLY
        }
        setExplorerMixFilter(targetMix)
    }

    fun resetExplorerFilters() {
        _uiState.update {
            it.copy(
                searchQuery = "",
                activeMoodChips = emptySet(),
                selectedOrientation = null,
                explorerHarmonyFilter = ExplorerHarmonyFilter.ALL,
                explorerMixFilter = ExplorerMixFilter.MIX_ALL,
                selectedSwatchIndex = -1,
                selectedUnsplashColor = null
            )
        }
        refreshExplorerFeed()
        if (referencePhotoSource.isConfigured) {
            searchReferences(immediate = true)
        }
    }

    fun setExplorerHarmonyFilter(filter: ExplorerHarmonyFilter) {
        val analysis = _uiState.value.localColorAnalysis
        if (filter == ExplorerHarmonyFilter.ALL) {
            _uiState.update {
                it.copy(
                    explorerHarmonyFilter = ExplorerHarmonyFilter.ALL,
                    selectedSwatchIndex = -1,
                    selectedUnsplashColor = null
                )
            }
            refreshExplorerFeed()
            searchReferences(immediate = false)
            return
        }

        val mode = if (filter == ExplorerHarmonyFilter.PHOTO_A) {
            ColorHarmonyMode.SAME_PALETTE
        } else {
            ColorHarmonyMode.COMPLEMENTARY
        }
        if (analysis == null) {
            _uiState.update { it.copy(explorerHarmonyFilter = filter, harmonyMode = mode) }
            refreshExplorerFeed()
            searchReferences(immediate = false)
            return
        }

        val suggestion = LocalColorAnalyzer.harmonies(analysis, mode)
        val (dedupedSwatches, dedupedTokens) = deduplicateSwatchesByToken(
            suggestion.colors,
            suggestion.unsplashColors
        )
        val idx = 0.coerceIn(0, max(0, dedupedSwatches.size - 1))
        _uiState.update {
            it.copy(
                explorerHarmonyFilter = filter,
                harmonyMode = mode,
                harmonySwatches = dedupedSwatches,
                unsplashColorTokens = dedupedTokens,
                selectedSwatchIndex = idx,
                selectedUnsplashColor = dedupedTokens.getOrNull(idx)
            )
        }
        refreshExplorerFeed()
        searchReferences(immediate = false)
    }

    fun setHarmonyMode(mode: ColorHarmonyMode) {
        val filter = when (mode) {
            ColorHarmonyMode.SAME_PALETTE -> ExplorerHarmonyFilter.PHOTO_A
            else -> ExplorerHarmonyFilter.COMPLEMENTARY
        }
        setExplorerHarmonyFilter(filter)
    }

    fun selectSwatch(index: Int) {
        val current = _uiState.value
        val tokens = current.unsplashColorTokens
        if (index < 0 || index == current.selectedSwatchIndex || index !in tokens.indices) {
            _uiState.update {
                it.copy(
                    selectedSwatchIndex = -1,
                    selectedUnsplashColor = null,
                    explorerHarmonyFilter = ExplorerHarmonyFilter.ALL
                )
            }
            refreshExplorerFeed()
            searchReferences(immediate = false)
            return
        }

        val restoredFilter = if (current.explorerHarmonyFilter == ExplorerHarmonyFilter.ALL) {
            when (current.harmonyMode) {
                ColorHarmonyMode.SAME_PALETTE -> ExplorerHarmonyFilter.PHOTO_A
                else -> ExplorerHarmonyFilter.COMPLEMENTARY
            }
        } else {
            current.explorerHarmonyFilter
        }
        _uiState.update {
            it.copy(
                selectedSwatchIndex = index,
                selectedUnsplashColor = tokens[index],
                explorerHarmonyFilter = restoredFilter
            )
        }
        refreshExplorerFeed()
        searchReferences(immediate = false)
    }

    fun updateSearchQuery(query: String) {
        _uiState.update {
            it.copy(
                searchQuery = query,
                activeMoodChips = computeActiveMoodChips(query)
            )
        }
        refreshExplorerFeed()
    }

    fun clearSearchQuery() {
        _uiState.update {
            it.copy(
                searchQuery = "",
                activeMoodChips = emptySet()
            )
        }
        refreshExplorerFeed()
        searchReferences(immediate = true)
    }

    fun toggleMoodChip(chip: ExplorerMoodChip) {
        val updatedQuery = toggleMoodInQuery(_uiState.value.searchQuery, chip)
        _uiState.update {
            it.copy(
                searchQuery = updatedQuery,
                activeMoodChips = computeActiveMoodChips(updatedQuery)
            )
        }
        refreshExplorerFeed()
        searchReferences(immediate = false)
    }

    fun toggleOrientation(orientation: ExplorerOrientation) {
        val next = if (_uiState.value.selectedOrientation == orientation) null else orientation
        _uiState.update { it.copy(selectedOrientation = next) }
        refreshExplorerFeed()
        searchReferences(immediate = false)
    }

    private fun computeActiveMoodChips(query: String): Set<ExplorerMoodChip> =
        ExplorerMoodChip.entries.filter { isMoodActiveInQuery(query, it) }.toSet()

    private fun ensureCatalogLoaded(forceRefresh: Boolean = false) {
        catalogLoadJob?.cancel()
        catalogLoadJob = viewModelScope.launch {
            _uiState.update { it.copy(isLoadingCatalog = allCatalogItems.isEmpty()) }
            val result = referenceCatalogSource.loadCatalog(forceRefresh = forceRefresh)
            result.onSuccess { catalog ->
                allCatalogItems = catalog.items
                _uiState.update {
                    it.copy(
                        isLoadingCatalog = false,
                        catalogSourceKind = catalog.sourceKind,
                        catalogTotalCount = catalog.count
                    )
                }
                refreshCatalogResults()
            }.onFailure {
                _uiState.update { it.copy(isLoadingCatalog = false) }
            }
        }
    }

    private fun refreshCatalogResults() {
        refreshExplorerFeed()
    }

    private fun refreshExplorerFeed() {
        val stateSnapshot = _uiState.value
        val items = allCatalogItems
        val recommended = if (items.isEmpty()) {
            emptyList()
        } else {
            CatalogSearchEngine.rankForSource(
                items = items,
                analysis = stateSnapshot.localColorAnalysis,
                hasFace = stateSnapshot.hasFaceDetected
            ).take(8)
        }

        val strictFiltered = if (items.isEmpty()) {
            emptyList()
        } else {
            CatalogSearchEngine.rankForSource(
                items = CatalogSearchEngine.filter(
                    items = items,
                    query = stateSnapshot.searchQuery,
                    colorTag = stateSnapshot.selectedUnsplashColor,
                    harmonyMode = stateSnapshot.harmonyMode,
                    orientation = stateSnapshot.selectedOrientation?.apiValue
                ),
                analysis = stateSnapshot.localColorAnalysis,
                hasFace = stateSnapshot.hasFaceDetected
            )
        }

        val mergedResult = UnifiedExplorerMerger.buildUnifiedExplorerFeed(
            allCatalogItems = items,
            catalogSourceKind = stateSnapshot.catalogSourceKind,
            remoteResults = stateSnapshot.remoteResults,
            mixFilter = stateSnapshot.explorerMixFilter,
            query = stateSnapshot.searchQuery,
            colorTag = stateSnapshot.selectedUnsplashColor,
            harmonyMode = stateSnapshot.harmonyMode,
            orientation = stateSnapshot.selectedOrientation?.apiValue,
            analysis = stateSnapshot.localColorAnalysis,
            hasFace = stateSnapshot.hasFaceDetected
        )

        _uiState.update {
            it.copy(
                catalogRecommended = recommended,
                catalogFilteredItems = strictFiltered,
                unifiedExplorerItems = mergedResult.items,
                usedExplorerFallback = mergedResult.usedFallbackRelaxation
            )
        }

        val toPrefetch = (
            recommended.map { it.item } +
                mergedResult.items.take(18).mapNotNull { it.catalogItem }
            )
            .distinctBy { it.id }
            .filter { it.id !in stateSnapshot.catalogThumbnails }
        toPrefetch.forEach { catalogItem ->
            viewModelScope.launch {
                val bmp = referenceCatalogSource.loadThumbnail(catalogItem)
                if (bmp != null) {
                    _uiState.update { current ->
                        current.copy(catalogThumbnails = current.catalogThumbnails + (catalogItem.id to bmp))
                    }
                }
            }
        }
    }

    fun searchReferences(immediate: Boolean = true) {
        if (immediate && _uiState.value.isSearchFocused) {
            _uiState.update { it.copy(isSearchFocused = false) }
        }
        val stateSnapshot = _uiState.value
        refreshExplorerFeed()
        if (stateSnapshot.explorerMixFilter == ExplorerMixFilter.CATALOG_ONLY || !referencePhotoSource.isConfigured) {
            return
        }

        val key = ExplorerSearchKey.of(
            query = stateSnapshot.searchQuery,
            color = stateSnapshot.selectedUnsplashColor,
            orientation = stateSnapshot.selectedOrientation?.apiValue
        )
        val hasResults = stateSnapshot.remoteResults.isNotEmpty() || stateSnapshot.unifiedExplorerItems.isNotEmpty()

        searchDebouncer.schedule(
            scope = viewModelScope,
            key = key,
            immediate = immediate,
            hasExistingResults = hasResults
        ) { execKey ->
            val currentState = _uiState.value
            val quotaPre = referencePhotoSource.quotaStatus()
            val online = referencePhotoSource.isConfigured &&
                referencePhotoSource.isNetworkAvailable() &&
                !quotaPre.isCircuitBreakerOpen

            _uiState.update {
                it.copy(
                    isLoadingExplorer = stateSnapshot.unifiedExplorerItems.isEmpty(),
                    isUnsplashAvailable = online,
                    quotaRemaining = quotaPre.remainingRequests,
                    quotaLimit = quotaPre.requestLimit,
                    isCircuitBreakerOpen = quotaPre.isCircuitBreakerOpen
                )
            }

            if (online) {
                val res = referencePhotoSource.searchPhotos(
                    query = execKey.query,
                    color = execKey.color,
                    orientation = execKey.orientation,
                    page = 1,
                    perPage = 16
                )
                val quotaAfter = referencePhotoSource.quotaStatus()
                res.fold(
                    onSuccess = { photos ->
                        _uiState.update {
                            it.copy(
                                isLoadingExplorer = false,
                                remoteResults = photos,
                                isUnsplashAvailable = !quotaAfter.isCircuitBreakerOpen,
                                quotaRemaining = quotaAfter.remainingRequests,
                                quotaLimit = quotaAfter.requestLimit,
                                lastExplorerFromCache = quotaAfter.lastResponseFromCache,
                                isCircuitBreakerOpen = quotaAfter.isCircuitBreakerOpen
                            )
                        }
                        refreshExplorerFeed()
                        photos.take(10).forEach { photo ->
                            viewModelScope.launch {
                                val bmp = referencePhotoSource.loadThumbnailBitmap(photo.smallUrl)
                                if (bmp != null) {
                                    _uiState.update { s ->
                                        s.copy(remoteThumbnails = s.remoteThumbnails + (photo.id to bmp))
                                    }
                                }
                            }
                        }
                        true
                    },
                    onFailure = {
                        val fallback = localLutIndex.searchByColors(currentState.harmonySwatches, execKey.query)
                        _uiState.update {
                            it.copy(
                                isLoadingExplorer = false,
                                remoteResults = emptyList(),
                                localFallbackResults = fallback,
                                isUnsplashAvailable = false,
                                quotaRemaining = quotaAfter.remainingRequests,
                                quotaLimit = quotaAfter.requestLimit,
                                lastExplorerFromCache = false,
                                isCircuitBreakerOpen = quotaAfter.isCircuitBreakerOpen
                            )
                        }
                        refreshExplorerFeed()
                        false
                    }
                )
            } else {
                val fallback = localLutIndex.searchByColors(currentState.harmonySwatches, execKey.query)
                _uiState.update {
                    it.copy(
                        isLoadingExplorer = false,
                        remoteResults = emptyList(),
                        localFallbackResults = fallback,
                        isUnsplashAvailable = false,
                        lastExplorerFromCache = false,
                        isCircuitBreakerOpen = quotaPre.isCircuitBreakerOpen
                    )
                }
                refreshExplorerFeed()
                true
            }
        }
    }

    fun extractExternalImageForPreset(uri: Uri, onReadyToSave: () -> Unit) {
        val srcRgb = sourceProxyRgb ?: return
        val sw = sourceProxyW
        val sh = sourceProxyH

        viewModelScope.launch {
            _uiState.update { it.copy(isExtractingRemoteLut = true) }
            val loadedRef = withContext(Dispatchers.IO) {
                runCatching {
                    val app = getApplication<Application>()
                    val displayName = resolveUriDisplayName(app, uri)
                    app.contentResolver.openInputStream(uri)?.use { input ->
                        val rawBytes = input.readBytes()
                        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                        BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, bounds)
                        val maxSide = max(bounds.outWidth, bounds.outHeight)
                        var sample = 1
                        while (maxSide / (sample * 2) >= MAX_PROXY_DIM) sample *= 2
                        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
                        val bmp = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, opts) ?: return@use null
                        val (refRgb, rw, rh) = bitmapToProxyRgb(bmp, MAX_PROXY_DIM)
                        val cachedRefFile = File(app.cacheDir, "studio_refs/ext_preset_${System.currentTimeMillis()}.jpg").apply {
                            parentFile?.mkdirs()
                        }
                        FileOutputStream(cachedRefFile).use { out ->
                            bmp.compress(Bitmap.CompressFormat.JPEG, 88, out)
                        }
                        bmp.recycle()
                        Triple(DecodedRgbImage(refRgb, rw, rh, false), cachedRefFile.absolutePath, displayName)
                    }
                }.getOrNull()
            }

            if (loadedRef == null) {
                _uiState.update {
                    it.copy(isExtractingRemoteLut = false, statusMessageRes = R.string.err_unexpected_operation)
                }
                return@launch
            }

            val decoded = loadedRef.first
            val cachedRefPath = loadedRef.second
            val label = loadedRef.third
            val method = _uiState.value.activeMethod
            val rawLut = withContext(Dispatchers.Default) {
                computeRawLutForMethod(srcRgb, sw, sh, decoded.pixels, decoded.width, decoded.height, method.key)
            }
            val paletteHexes = withContext(Dispatchers.Default) {
                LocalColorAnalyzer.analyze(decoded.pixels, decoded.width, decoded.height, colorCount = 5)
                    .topColors.map { it.hex }
            }
            val thumbBmp = withContext(Dispatchers.Default) {
                BatchLutPreviewer.renderBatch(
                    sourceRgb = srcRgb,
                    width = sw,
                    height = sh,
                    items = listOf(LutPreviewItem("ext_preset", rawLut, 33))
                ).firstOrNull()?.let { rgbToBitmap(it.rgb, it.width, it.height) }
            }

            activeReferenceProxy = decoded
            val newId = "ext_preset_${System.currentTimeMillis()}"
            val newItem = FilmstripLutItem(
                id = newId,
                label = label,
                methodKey = method.key,
                intensity = _uiState.value.intensity.coerceAtLeast(0.80f),
                rawLut = rawLut,
                lutSize = 33,
                previewBitmap = thumbBmp,
                referenceProxy = decoded,
                paletteHexes = paletteHexes,
                referenceImagePath = cachedRefPath,
                sourceKind = UnifiedSourceKind.DEVICE
            )
            _uiState.update { state ->
                val head = state.filmstripItems.firstOrNull()
                val rest = state.filmstripItems.drop(1)
                state.copy(
                    isExtractingRemoteLut = false,
                    filmstripItems = listOfNotNull(head, newItem) + rest,
                    activeLutId = newId,
                    viewportMode = StudioViewportMode.ORIG_SPLIT,
                    isGradedImageSaved = false,
                    exportedCubePath = null
                )
            }
            renderActivePreview()
            onReadyToSave()
        }
    }

    fun extractLutFromCatalogItem(item: CatalogReferenceItem, onApplied: (() -> Unit)? = null) {
        val itemId = "catalog_${item.id}"
        val existing = _uiState.value.filmstripItems.firstOrNull { it.id == itemId }
        if (existing != null) {
            activeReferenceProxy = existing.referenceProxy
            _uiState.update { state ->
                state.copy(
                    activeLutId = existing.id,
                    activeMethod = ColorTransferMethod.fromKey(existing.methodKey),
                    activeAttribution = null,
                    activeTab = StudioLiveTab.SETTINGS,
                    viewportMode = StudioViewportMode.ORIG_SPLIT,
                    isGradedImageSaved = false,
                    exportedCubePath = null
                )
            }
            renderActivePreview()
            onApplied?.invoke()
            return
        }

        val srcRgb = sourceProxyRgb ?: return
        val sw = sourceProxyW
        val sh = sourceProxyH

        viewModelScope.launch {
            _uiState.update { it.copy(isExtractingRemoteLut = true) }
            val decodedRes = referenceCatalogSource.streamReferenceForLut(item)
            decodedRes.onSuccess { refImage ->
                val methodKey = ColorTransferMethod.LOOK.key
                val rawLut = withContext(Dispatchers.Default) {
                    computeRawLutForMethod(
                        srcRgb = srcRgb,
                        sw = sw,
                        sh = sh,
                        refRgb = refImage.pixels,
                        rw = refImage.width,
                        rh = refImage.height,
                        methodKey = methodKey,
                        lutSize = 33
                    )
                }

                val thumbRendered = withContext(Dispatchers.Default) {
                    BatchLutPreviewer.renderBatch(
                        sourceRgb = srcRgb,
                        width = sw,
                        height = sh,
                        items = listOf(LutPreviewItem(itemId, rawLut, 33))
                    ).firstOrNull()?.let { rgbToBitmap(it.rgb, it.width, it.height) }
                }

                activeReferenceProxy = refImage
                val sourceUnifiedKind = if (_uiState.value.catalogSourceKind == CatalogSourceKind.CLOUDFLARE_R2) {
                    UnifiedSourceKind.R2
                } else {
                    UnifiedSourceKind.LOCAL
                }
                val matchPct = _uiState.value.unifiedExplorerItems
                    .firstOrNull { it.catalogItem?.id == item.id }
                    ?.matchScorePercent ?: 90
                val newItem = FilmstripLutItem(
                    id = itemId,
                    label = item.title.take(12),
                    methodKey = methodKey,
                    intensity = _uiState.value.intensity.coerceAtLeast(0.75f),
                    rawLut = rawLut,
                    lutSize = 33,
                    previewBitmap = thumbRendered,
                    referenceProxy = refImage,
                    paletteHexes = item.dominantHexes,
                    sourceKind = sourceUnifiedKind,
                    matchScorePercent = matchPct,
                    lightingTag = item.lightingTag,
                    catalogItem = item
                )

                _uiState.update { state ->
                    val filtered = state.filmstripItems.filterNot { it.id == newItem.id }
                    state.copy(
                        isExtractingRemoteLut = false,
                        filmstripItems = listOf(filtered.first(), newItem) + filtered.drop(1),
                        activeLutId = newItem.id,
                        activeMethod = ColorTransferMethod.LOOK,
                        activeAttribution = null,
                        activeTab = StudioLiveTab.SETTINGS,
                        viewportMode = StudioViewportMode.ORIG_SPLIT,
                        isGradedImageSaved = false,
                        exportedCubePath = null
                    )
                }
                renderActivePreview()
                onApplied?.invoke()
            }.onFailure {
                _uiState.update {
                    it.copy(
                        isExtractingRemoteLut = false,
                        statusMessageRes = R.string.err_unexpected_operation
                    )
                }
            }
        }
    }

    fun extractLutFromRemotePhoto(photo: RemoteReferencePhoto, onApplied: (() -> Unit)? = null) {
        val itemId = "unsplash_${photo.id}"
        val existing = _uiState.value.filmstripItems.firstOrNull { it.id == itemId }
        if (existing != null) {
            activeReferenceProxy = existing.referenceProxy
            _uiState.update { state ->
                state.copy(
                    activeLutId = existing.id,
                    activeMethod = ColorTransferMethod.fromKey(existing.methodKey),
                    activeAttribution = photo,
                    activeTab = StudioLiveTab.SETTINGS,
                    viewportMode = StudioViewportMode.ORIG_SPLIT,
                    isGradedImageSaved = false,
                    exportedCubePath = null
                )
            }
            renderActivePreview()
            onApplied?.invoke()
            return
        }

        val srcRgb = sourceProxyRgb ?: return
        val sw = sourceProxyW
        val sh = sourceProxyH

        viewModelScope.launch {
            _uiState.update { it.copy(isExtractingRemoteLut = true) }
            val decodedRes = referencePhotoSource.streamPhotoForLutExtraction(photo, maxWidth = 512)
            decodedRes.onSuccess { refImage ->
                val rawLut = withContext(Dispatchers.Default) {
                    val identity = LutGenerator.generateIdentityGrid(33)
                    LookTransfer.fitLook(
                        sourceRgb = srcRgb,
                        srcW = sw,
                        srcH = sh,
                        referenceRgb = refImage.pixels,
                        refW = refImage.width,
                        refH = refImage.height
                    ).apply(identity)
                }

                val thumbRendered = withContext(Dispatchers.Default) {
                    BatchLutPreviewer.renderBatch(
                        sourceRgb = srcRgb,
                        width = sw,
                        height = sh,
                        items = listOf(LutPreviewItem(photo.id, rawLut, 33))
                    ).firstOrNull()?.let { rgbToBitmap(it.rgb, it.width, it.height) }
                }

                activeReferenceProxy = refImage
                val remoteAnalysis = withContext(Dispatchers.Default) {
                    LocalColorAnalyzer.analyze(refImage.pixels, refImage.width, refImage.height, colorCount = 5)
                }
                remoteInfoAnalysisCache[photo.id] = remoteAnalysis
                val newItem = FilmstripLutItem(
                    id = itemId,
                    label = photo.title.take(12),
                    methodKey = ColorTransferMethod.LOOK.key,
                    intensity = _uiState.value.intensity.coerceAtLeast(0.75f),
                    rawLut = rawLut,
                    lutSize = 33,
                    previewBitmap = thumbRendered,
                    referenceProxy = refImage,
                    paletteHexes = remoteAnalysis.topColors.map { it.hex }.ifEmpty {
                        photo.colorHex?.let { listOf(it) } ?: emptyList()
                    },
                    sourceKind = UnifiedSourceKind.UNSPLASH,
                    matchScorePercent = photo.matchScorePercent,
                    remotePhoto = photo
                )

                _uiState.update { state ->
                    val filtered = state.filmstripItems.filterNot { it.id == newItem.id }
                    state.copy(
                        isExtractingRemoteLut = false,
                        filmstripItems = listOf(filtered.first(), newItem) + filtered.drop(1),
                        activeLutId = newItem.id,
                        activeMethod = ColorTransferMethod.LOOK,
                        activeAttribution = photo,
                        activeTab = StudioLiveTab.SETTINGS,
                        viewportMode = StudioViewportMode.ORIG_SPLIT,
                        isGradedImageSaved = false,
                        exportedCubePath = null
                    )
                }
                renderActivePreview()
                onApplied?.invoke()
            }.onFailure {
                _uiState.update { it.copy(isExtractingRemoteLut = false) }
            }
        }
    }

    fun setMatrixMode(mode: MatrixCompareMode) {
        _uiState.update { it.copy(matrixMode = mode) }
        if (mode != MatrixCompareMode.CUSTOM || _uiState.value.matrixTiles.isEmpty()) {
            renderMatrix()
        }
    }

    fun renderMatrix() {
        val srcRgb = sourceProxyRgb ?: return
        val w = sourceProxyW
        val h = sourceProxyH
        val state = _uiState.value
        val activeLutId = state.activeLutId
        val activeLabel = state.activeFilmstripItem?.label ?: "Look"
        val refProxy = state.activeFilmstripItem?.referenceProxy ?: activeReferenceProxy

        viewModelScope.launch {
            _uiState.update { it.copy(isRenderingMatrix = true) }
            val start = System.currentTimeMillis()
            val itemsToRender: List<Pair<MatrixTileItem, LutPreviewItem>> = withContext(Dispatchers.Default) {
                if (state.matrixMode == MatrixCompareMode.FOUR_ALGOS ||
                    (state.matrixMode == MatrixCompareMode.CUSTOM && state.matrixTiles.isEmpty())
                ) {
                    val candidateLuts = if (refProxy != null) {
                        AutoLutCalibrator.buildCandidateRawLuts(
                            sourceRgb = srcRgb,
                            srcW = w,
                            srcH = h,
                            refRgb = refProxy.pixels,
                            refW = refProxy.width,
                            refH = refProxy.height,
                            lutSize = 33
                        )
                    } else {
                        val activeRaw = state.activeFilmstripItem?.rawLut ?: LutGenerator.generateIdentityGrid(33)
                        mapOf(
                            CandidateTransferMethod.HM_MKL_HM to activeRaw,
                            CandidateTransferMethod.LOOK to activeRaw,
                            CandidateTransferMethod.OKLAB to activeRaw,
                            CandidateTransferMethod.AMBIANCE to activeRaw
                        )
                    }

                    val bestMethod = AutoLutCalibrator.selectBestMethod(
                        sourceRgb = srcRgb,
                        width = w,
                        height = h,
                        candidateRawLuts = candidateLuts,
                        lutSize = 33
                    ).first

                    val algos = listOf(
                        Triple(CandidateTransferMethod.HM_MKL_HM, ColorTransferMethod.HM_MKL_HM, "HM-MKL"),
                        Triple(CandidateTransferMethod.LOOK, ColorTransferMethod.LOOK, "Look"),
                        Triple(CandidateTransferMethod.OKLAB, ColorTransferMethod.OKLAB, "OKLab"),
                        Triple(CandidateTransferMethod.AMBIANCE, ColorTransferMethod.AMBIANCE, "Ambiance")
                    )

                    algos.mapIndexed { idx, (candidate, method, _) ->
                        val rawLut = candidateLuts[candidate] ?: LutGenerator.generateIdentityGrid(33)
                        val refined = LutRefiner.refineAndBlendLut(
                            rawLut = rawLut,
                            lutSize = 33,
                            intensity = state.intensity,
                            skinProtection = state.skinProtection,
                            smoothSigma = state.smoothSigma,
                            neutralLock = state.neutralLock,
                            preserveVivid = state.preserveVivid
                        )
                        val isWinner = candidate == bestMethod
                        val tile = MatrixTileItem(
                            id = "tile_slot_$idx",
                            label = activeLabel,
                            method = method,
                            renderTimeMs = 8L,
                            previewBitmap = null,
                            rawLut = rawLut,
                            isAutoRecommended = isWinner,
                            slotIndex = idx,
                            lutId = activeLutId,
                            lutSize = 33,
                            overrideParams = null
                        )
                        tile to LutPreviewItem(tile.id, refined, 33)
                    }
                } else {
                    val candidates = buildList {
                        addAll(state.filmstripItems.filter { !it.isOriginal })
                        if (size < 4) {
                            state.savedPresets.forEach { preset ->
                                if (none { it.id == preset.id } && size < 4) {
                                    val (lut, rp) = loadPresetLut(srcRgb, w, h, preset)
                                    add(
                                        FilmstripLutItem(
                                            id = preset.id,
                                            label = preset.name.take(10),
                                            methodKey = preset.method.key,
                                            intensity = preset.intensity,
                                            rawLut = lut,
                                            referenceProxy = rp,
                                            paletteHexes = preset.paletteHexes,
                                            referenceImagePath = preset.referenceImagePath
                                        )
                                    )
                                }
                            }
                        }
                    }.take(4)

                    candidates.mapIndexed { idx, item ->
                        val refined = LutRefiner.refineAndBlendLut(
                            rawLut = item.rawLut,
                            lutSize = item.lutSize,
                            intensity = item.intensity,
                            skinProtection = state.skinProtection,
                            smoothSigma = state.smoothSigma,
                            neutralLock = state.neutralLock,
                            preserveVivid = state.preserveVivid
                        )
                        val tile = MatrixTileItem(
                            id = "tile_slot_$idx",
                            label = item.label,
                            method = ColorTransferMethod.fromKey(item.methodKey),
                            renderTimeMs = 8L,
                            previewBitmap = item.previewBitmap,
                            rawLut = item.rawLut,
                            isAutoRecommended = item.id == state.activeLutId,
                            slotIndex = idx,
                            lutId = item.id,
                            lutSize = item.lutSize,
                            overrideParams = null
                        )
                        tile to LutPreviewItem(tile.id, refined, item.lutSize)
                    }
                }
            }

            val rendered = BatchLutPreviewer.renderBatch(
                sourceRgb = srcRgb,
                width = w,
                height = h,
                items = itemsToRender.map { it.second }
            )
            val tiles = itemsToRender.mapIndexed { idx, (tile, _) ->
                val out = rendered.getOrNull(idx)
                tile.copy(
                    renderTimeMs = out?.renderTimeMs ?: tile.renderTimeMs,
                    previewBitmap = out?.let { rgbToBitmap(it.rgb, it.width, it.height) } ?: tile.previewBitmap
                )
            }
            val totalMs = max(1L, System.currentTimeMillis() - start)
            _uiState.update {
                it.copy(
                    isRenderingMatrix = false,
                    matrixTiles = tiles,
                    selectedMatrixTileId = tiles.firstOrNull { t -> t.isAutoRecommended }?.id ?: tiles.firstOrNull()?.id,
                    matrixTotalTimeMs = totalMs
                )
            }
        }
    }

    fun selectMatrixTile(tileId: String) {
        _uiState.update { it.copy(selectedMatrixTileId = tileId) }
    }

    fun openMatrixTileConfig(tileId: String) {
        _uiState.update { it.copy(selectedMatrixTileId = tileId, editingMatrixConfigTileId = tileId) }
    }

    fun closeMatrixTileConfig() {
        _uiState.update { it.copy(editingMatrixConfigTileId = null) }
    }

    fun openMatrixTileSliders(tileId: String) {
        _uiState.update { it.copy(selectedMatrixTileId = tileId, editingMatrixSlidersTileId = tileId) }
    }

    fun closeMatrixTileSliders() {
        _uiState.update { it.copy(editingMatrixSlidersTileId = null) }
    }

    fun updateMatrixTileConfig(tileId: String, lutId: String, method: ColorTransferMethod) {
        val srcRgb = sourceProxyRgb ?: return
        val sw = sourceProxyW
        val sh = sourceProxyH
        val state = _uiState.value
        val tile = state.matrixTiles.firstOrNull { it.id == tileId } ?: return
        val fsChoice = state.filmstripItems.firstOrNull { it.id == lutId }
        val presetChoice = state.savedPresets.firstOrNull { it.id == lutId }
        val newLabel = fsChoice?.label ?: presetChoice?.name?.take(10) ?: tile.label

        viewModelScope.launch {
            val start = System.currentTimeMillis()
            val updatedPair = withContext(Dispatchers.Default) {
                val refProxy = fsChoice?.let { resolveOrSynthesizeReferenceProxy(it, srcRgb, sw, sh) }
                    ?: activeReferenceProxy
                val rawLut = when {
                    refProxy != null -> computeRawLutForMethod(
                        srcRgb, sw, sh,
                        refProxy.pixels, refProxy.width, refProxy.height,
                        method.key
                    )
                    presetChoice != null -> loadPresetLut(srcRgb, sw, sh, presetChoice.copy(method = method)).first
                    fsChoice != null -> fsChoice.rawLut
                    else -> tile.rawLut
                }
                val ov = tile.overrideParams
                val refined = LutRefiner.refineAndBlendLut(
                    rawLut = rawLut,
                    lutSize = 33,
                    intensity = ov?.intensity ?: state.intensity,
                    skinProtection = ov?.skinProtection ?: state.skinProtection,
                    smoothSigma = ov?.smoothSigma ?: state.smoothSigma,
                    neutralLock = ov?.neutralLock ?: state.neutralLock,
                    preserveVivid = ov?.preserveVivid ?: state.preserveVivid
                )
                val out = BatchLutPreviewer.renderBatch(
                    sourceRgb = srcRgb,
                    width = sw,
                    height = sh,
                    items = listOf(LutPreviewItem(tileId, refined, 33))
                ).firstOrNull()
                rawLut to out
            }
            val elapsed = max(1L, System.currentTimeMillis() - start)
            val newBmp = updatedPair.second?.let { rgbToBitmap(it.rgb, it.width, it.height) }

            _uiState.update { current ->
                current.copy(
                    matrixMode = MatrixCompareMode.CUSTOM,
                    editingMatrixConfigTileId = null,
                    matrixTiles = current.matrixTiles.map { t ->
                        if (t.id == tileId) {
                            t.copy(
                                label = newLabel,
                                lutId = lutId.ifBlank { t.lutId },
                                method = method,
                                rawLut = updatedPair.first,
                                previewBitmap = newBmp ?: t.previewBitmap,
                                renderTimeMs = updatedPair.second?.renderTimeMs ?: elapsed
                            )
                        } else t
                    },
                    matrixTotalTimeMs = elapsed
                )
            }
        }
    }

    fun updateMatrixTileSliders(tileId: String, overrides: TileSliderOverrides) {
        val srcRgb = sourceProxyRgb ?: return
        val sw = sourceProxyW
        val sh = sourceProxyH
        val tile = _uiState.value.matrixTiles.firstOrNull { it.id == tileId } ?: return

        _uiState.update { current ->
            current.copy(
                matrixMode = MatrixCompareMode.CUSTOM,
                matrixTiles = current.matrixTiles.map { t ->
                    if (t.id == tileId) t.copy(overrideParams = overrides) else t
                }
            )
        }

        viewModelScope.launch {
            val out = withContext(Dispatchers.Default) {
                val refined = LutRefiner.refineAndBlendLut(
                    rawLut = tile.rawLut,
                    lutSize = tile.lutSize,
                    intensity = overrides.intensity,
                    skinProtection = overrides.skinProtection,
                    smoothSigma = overrides.smoothSigma,
                    neutralLock = overrides.neutralLock,
                    preserveVivid = overrides.preserveVivid
                )
                BatchLutPreviewer.renderBatch(
                    sourceRgb = srcRgb,
                    width = sw,
                    height = sh,
                    items = listOf(LutPreviewItem(tileId, refined, tile.lutSize))
                ).firstOrNull()
            }
            val bmp = out?.let { rgbToBitmap(it.rgb, it.width, it.height) } ?: return@launch
            _uiState.update { current ->
                current.copy(
                    matrixTiles = current.matrixTiles.map { t ->
                        if (t.id == tileId) t.copy(previewBitmap = bmp, renderTimeMs = out.renderTimeMs) else t
                    }
                )
            }
        }
    }

    fun promoteMatrixTileToStudio(tileId: String) {
        val state = _uiState.value
        val tile = state.matrixTiles.firstOrNull { it.id == tileId } ?: return
        val nextState = promoteTileToStudioState(tile, state)
        _uiState.value = nextState
        renderActivePreview()
    }

    fun compareSelectedMatrixInAB() {
        applyMatrixTileSelection(targetMode = StudioViewportMode.AB_LUT)
    }

    fun keepSelectedMatrixTile() {
        applyMatrixTileSelection(targetMode = StudioViewportMode.ORIG_SPLIT)
    }

    private fun applyMatrixTileSelection(targetMode: StudioViewportMode) {
        val state = _uiState.value
        val tile = state.matrixTiles.firstOrNull { it.id == state.selectedMatrixTileId } ?: return
        val promoted = promoteTileToStudioState(tile, state).copy(viewportMode = targetMode)
        _uiState.value = promoted
        if (targetMode == StudioViewportMode.AB_LUT) {
            ensureSlotABitmap()
        }
        renderActivePreview()
    }

    fun openExportSheet(settings: AppSettings) {
        val currentResolution = _uiState.value.exportResolution
        val mappedResolution = when (settings.maxExportDim) {
            0 -> StudioExportResolution.NATIVE
            in 1..2000 -> StudioExportResolution.HD_1080P
            else -> StudioExportResolution.UHD_4K
        }
        val mappedFormat = if (settings.exportFormat.equals("PNG", ignoreCase = true)) {
            StudioExportFormat.PNG
        } else {
            StudioExportFormat.JPEG
        }
        _uiState.update {
            it.copy(
                isExportSheetVisible = true,
                exportResolution = if (it.isExportSheetVisible) currentResolution else mappedResolution,
                exportFormat = if (it.isExportSheetVisible) it.exportFormat else mappedFormat,
                exportColorSpaceKey = settings.exportColorSpace.ifBlank { it.exportColorSpaceKey }
            )
        }
    }

    fun closeExportSheet() {
        _uiState.update { it.copy(isExportSheetVisible = false) }
    }

    fun setExportResolution(resolution: StudioExportResolution) {
        _uiState.update { it.copy(exportResolution = resolution, isGradedImageSaved = false) }
    }

    fun setExportFormat(format: StudioExportFormat) {
        _uiState.update { it.copy(exportFormat = format, isGradedImageSaved = false) }
    }

    fun setExportColorSpaceKey(colorSpaceKey: String) {
        _uiState.update { it.copy(exportColorSpaceKey = colorSpaceKey, exportedCubePath = null) }
    }

    fun exportCubeFromActiveLut(
        colorSpaceKey: String = _uiState.value.exportColorSpaceKey,
        onReady: (String) -> Unit
    ) {
        val state = _uiState.value
        if (state.isExportingCube) return
        val activeItem = state.activeFilmstripItem ?: return

        viewModelScope.launch {
            _uiState.update { it.copy(isExportingCube = true) }
            val path = withContext(Dispatchers.IO) {
                runCatching {
                    val refined = buildRefinedActiveLut(activeItem, state, bakeIntensity = true)
                    val targetSize = state.lutSize.size
                    val sizedLut = if (targetSize == activeItem.lutSize) {
                        refined
                    } else {
                        resampleLutGrid(refined, activeItem.lutSize, targetSize)
                    }
                    val targetSpace = RgbSpaces.spaceByKey(colorSpaceKey)
                    val finalLut = if (targetSpace.key == RgbSpaces.SRGB.key) {
                        sizedLut
                    } else {
                        targetSpace.convertSrgbLutToThisSpace(sizedLut, targetSize) { r, g, b ->
                            sampleLutTrilinear(r, g, b, sizedLut, targetSize)
                        }
                    }
                    val title = "StealZaLUT_${activeItem.label}_${targetSpace.key}"
                    val cubeContent = CubeExporter.exportCube(finalLut, targetSize, title)
                    val dir = File(getApplication<Application>().cacheDir, "shared_luts").apply { mkdirs() }
                    val outFile = File(dir, "StealZaLUT_${System.currentTimeMillis()}.cube")
                    outFile.writeText(cubeContent)
                    outFile.absolutePath
                }.getOrNull()
            }
            _uiState.update { it.copy(isExportingCube = false, exportedCubePath = path) }
            if (path != null) onReady(path)
        }
    }

    fun saveActiveLookAsPreset(
        name: String,
        notes: String?,
        colorSpaceKey: String = _uiState.value.exportColorSpaceKey,
        onSaved: () -> Unit
    ) {
        val state = _uiState.value
        val activeItem = state.activeFilmstripItem ?: return

        viewModelScope.launch {
            val savedResult = withContext(Dispatchers.IO) {
                runCatching {
                    val app = getApplication<Application>()
                    val refined = buildRefinedActiveLut(activeItem, state, bakeIntensity = true)
                    val targetSpace = RgbSpaces.spaceByKey(colorSpaceKey)
                    val finalLut = if (targetSpace.key == RgbSpaces.SRGB.key) {
                        refined
                    } else {
                        targetSpace.convertSrgbLutToThisSpace(refined, activeItem.lutSize) { r, g, b ->
                            sampleLutTrilinear(r, g, b, refined, activeItem.lutSize)
                        }
                    }
                    val lutDir = File(app.filesDir, "preset_luts").apply { mkdirs() }
                    val presetId = java.util.UUID.randomUUID().toString()
                    val cubeFile = File(lutDir, "preset_${presetId}.cube")
                    cubeFile.writeText(CubeExporter.exportCube(finalLut, activeItem.lutSize, name))

                    val catalogThumb = activeItem.catalogItem?.id?.let { state.catalogThumbnails[it] }
                    val remoteThumb = activeItem.remotePhoto?.id?.let { state.remoteThumbnails[it] }
                    val refProxyBmp = if (catalogThumb == null && remoteThumb == null) {
                        activeItem.referenceProxy?.let { rgbToBitmap(it.pixels, it.width, it.height) }
                    } else null
                    val thumbSourceBmp = catalogThumb
                        ?: remoteThumb
                        ?: refProxyBmp
                        ?: activeItem.previewBitmap
                        ?: state.gradedBitmap
                    val thumbPath = if (thumbSourceBmp != null && !thumbSourceBmp.isRecycled) {
                        saveGradedBitmapThumbnail(app, thumbSourceBmp, presetId)
                    } else null
                    if (refProxyBmp != null && !refProxyBmp.isRecycled) {
                        refProxyBmp.recycle()
                    }

                    val preset = ColorimetryPreset(
                        id = presetId,
                        name = name.trim(),
                        method = state.activeMethod,
                        intensity = state.intensity,
                        lutSize = state.lutSize,
                        referenceImagePath = activeItem.referenceImagePath,
                        paletteHexes = state.activePaletteHexes,
                        thumbnailPath = thumbPath,
                        cubeFilePath = cubeFile.absolutePath,
                        notes = notes?.takeIf { it.isNotBlank() }
                    )
                    presetRepository.savePreset(preset).getOrThrow()
                    val updatedPresets = presetRepository.getAllPresets()
                    localLutIndex.indexPresets(updatedPresets)
                    cubeFile.absolutePath to updatedPresets
                }.getOrNull()
            }
            if (savedResult != null) {
                _uiState.update {
                    it.copy(
                        savedPresets = savedResult.second,
                        exportedCubePath = savedResult.first,
                        statusMessageRes = R.string.msg_preset_saved
                    )
                }
                onSaved()
            }
        }
    }

    private fun resolveUriDisplayName(app: Application, uri: Uri): String {
        val rawName = runCatching {
            app.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        }.getOrNull()
        val clean = rawName?.substringBeforeLast('.')?.trim().orEmpty()
        return if (clean.isNotBlank()) clean.take(12) else "Photo B"
    }

    private fun saveGradedBitmapThumbnail(app: Application, bitmap: Bitmap, presetId: String): String? {
        return runCatching {
            val maxDim = AppConstants.PRESET_THUMBNAIL_MAX_DIMENSION
            val maxSide = max(bitmap.width, bitmap.height)
            val scaled = if (maxSide > maxDim) {
                val factor = maxDim.toFloat() / maxSide.toFloat()
                Bitmap.createScaledBitmap(
                    bitmap,
                    max(1, (bitmap.width * factor).roundToInt()),
                    max(1, (bitmap.height * factor).roundToInt()),
                    true
                )
            } else {
                bitmap
            }
            val thumbDir = File(app.filesDir, "preset_thumbs").apply { mkdirs() }
            val thumbFile = File(thumbDir, "preset_${presetId}.webp")
            FileOutputStream(thumbFile).use { out ->
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    scaled.compress(Bitmap.CompressFormat.WEBP_LOSSY, AppConstants.PRESET_THUMBNAIL_QUALITY, out)
                } else {
                    @Suppress("DEPRECATION")
                    scaled.compress(Bitmap.CompressFormat.WEBP, AppConstants.PRESET_THUMBNAIL_QUALITY, out)
                }
            }
            if (scaled !== bitmap) scaled.recycle()
            thumbFile.absolutePath
        }.getOrNull()
    }

    fun saveGradedImageFromActiveLut(
        settings: AppSettings,
        onSaved: () -> Unit
    ) {
        val state = _uiState.value
        if (state.isExportingImage) return
        val srcPath = activeSourcePath ?: return
        val activeItem = state.activeFilmstripItem ?: return

        val effectiveMaxDim = state.exportResolution.maxDim
        val effectiveFormat = state.exportFormat.formatKey
        val effectiveExt = state.exportFormat.extension
        val effectiveMime = state.exportFormat.mimeType
        val effectiveColorSpace = state.exportColorSpaceKey.ifBlank { settings.exportColorSpace }

        viewModelScope.launch {
            _uiState.update { it.copy(isExportingImage = true) }
            val savedOk = withContext(Dispatchers.IO) {
                runCatching {
                    val decoded = imageIoAdapter.decodeRgb(
                        path = srcPath,
                        maxDim = effectiveMaxDim,
                        enforceMemoryGuard = true
                    )
                    val refined = buildRefinedActiveLut(activeItem, state, bakeIntensity = true)
                    val graded = ByteArray(decoded.pixels.size)
                    TrilinearInterpolator.applyLutTrilinear(
                        image = decoded.pixels,
                        width = decoded.width,
                        height = decoded.height,
                        lut = refined,
                        lutSize = activeItem.lutSize,
                        output = graded
                    )
                    val tempOut = File(
                        getApplication<Application>().cacheDir,
                        "stealzalut_exports/hd_${System.currentTimeMillis()}.$effectiveExt"
                    )
                    val encoded = imageIoAdapter.encodeRgb(
                        pixels = graded,
                        width = decoded.width,
                        height = decoded.height,
                        outputPath = tempOut.absolutePath,
                        format = effectiveFormat,
                        quality = settings.exportQuality,
                        sourceExifPath = srcPath,
                        colorSpaceKey = effectiveColorSpace
                    )
                    val displayName = "StealZaLUT_${System.currentTimeMillis()}.$effectiveExt"
                    bridgeRepository.saveImageToMediaStore(encoded.path, displayName, effectiveMime).getOrThrow()
                    savedImageRepository.recordGradedImage(
                        sourceFilePath = encoded.path,
                        width = encoded.width,
                        height = encoded.height,
                        themeName = activeItem.label,
                        method = state.activeMethod.name,
                        intensity = state.intensity,
                        referenceImagePath = activeItem.referenceImagePath,
                        paletteHexes = state.activePaletteHexes,
                        originalFilePath = srcPath
                    )
                    encoded.path
                }.getOrNull()
            }
            _uiState.update {
                it.copy(
                    isExportingImage = false,
                    isGradedImageSaved = savedOk != null,
                    exportedImagePath = savedOk,
                    statusMessageRes = if (savedOk != null) R.string.msg_photo_hd_saved else R.string.err_unexpected_operation
                )
            }
            if (savedOk != null) onSaved()
        }
    }

    fun consumeStatusMessage() {
        _uiState.update { it.copy(statusMessageRes = null) }
    }

    fun resetSession() {
        renderJob?.cancel()
        slotARenderJob?.cancel()
        catalogLoadJob?.cancel()
        searchDebouncer.reset()
        lodRenderer.clear()
        cachedSourceZonePalette = null
        cachedZoneModels.clear()
        sourceProxyRgb = null
        activeReferenceProxy = null
        activeSourcePath = null
        activeSourceUri = null
        activeSourceId = ""
        allCatalogItems = emptyList()
        needsLodRefinementAfterDrag = false
        val quota = referencePhotoSource.quotaStatus()
        _uiState.value = StudioLiveUiState(
            isUnsplashConfigured = referencePhotoSource.isConfigured,
            isUnsplashAvailable = referencePhotoSource.isConfigured &&
                referencePhotoSource.isNetworkAvailable() &&
                !quota.isCircuitBreakerOpen,
            catalogSourceKind = referenceCatalogSource.sourceKind,
            quotaRemaining = quota.remainingRequests,
            quotaLimit = quota.requestLimit,
            lastExplorerFromCache = quota.lastResponseFromCache,
            isCircuitBreakerOpen = quota.isCircuitBreakerOpen,
            cacheUsedMb = renderBitmapCache.usedMb(),
            cacheMaxMb = renderBitmapCache.maxMb()
        )
    }

    private fun buildRefinedActiveLut(
        item: FilmstripLutItem,
        state: StudioLiveUiState,
        bakeIntensity: Boolean = false
    ): FloatArray {
        if (item.isOriginal) return LutGenerator.generateIdentityGrid(item.lutSize)
        return LutRefiner.refineAndBlendLut(
            rawLut = item.rawLut,
            lutSize = item.lutSize,
            intensity = if (bakeIntensity) state.intensity else 1.0f,
            skinProtection = state.skinProtection,
            smoothSigma = state.smoothSigma,
            neutralLock = state.neutralLock,
            preserveVivid = state.preserveVivid
        )
    }

    private suspend fun provideLodBuffer(tier: LodTier): LodRgbBuffer? {
        lodRenderer.getCachedBuffer(tier)?.let { return it }
        val srcBmp = _uiState.value.sourceBitmap ?: return null
        val path = activeSourcePath
        val loaded = withContext(Dispatchers.IO) {
            if (tier != LodTier.LOD_0_FAST && path != null) {
                val file = File(path)
                if (file.isFile) {
                    val decoded = SampledBitmapLoader.decodeFile(file, tier.maxDimension)
                    if (decoded != null) {
                        val (rgb, w, h) = bitmapToProxyRgb(decoded, tier.maxDimension)
                        if (decoded !== srcBmp && !decoded.isRecycled) {
                            decoded.recycle()
                        }
                        return@withContext LodRgbBuffer(tier, rgb, w, h)
                    }
                }
            }
            val (rgb, w, h) = bitmapToProxyRgb(srcBmp, tier.maxDimension)
            LodRgbBuffer(tier, rgb, w, h)
        }
        lodRenderer.putCachedBuffer(loaded)
        return loaded
    }

    private fun buildRenderCacheKey(
        lutId: String,
        methodKey: String,
        lutSize: Int,
        lodTier: LodTier,
        state: StudioLiveUiState,
        includeZones: Boolean = true
    ): RenderCacheKey = RenderCacheKey.create(
        sourceId = activeSourceId,
        lutId = lutId,
        methodKey = methodKey,
        lutSize = lutSize,
        lodTier = lodTier,
        preserveLuminance = state.preserveLuminance,
        skinProtection = state.skinProtection,
        neutralLock = state.neutralLock,
        preserveVivid = state.preserveVivid,
        smoothSigma = state.smoothSigma,
        zoneSignature = if (includeZones) {
            RenderCacheKey.computeZoneSignature(state.zoneOverrides, state.zoneWeights)
        } else {
            0
        }
    )

    private fun renderActivePreview(
        isDragging: Boolean = false,
        immediateMedium: Boolean = false
    ) {
        if (_uiState.value.sourceBitmap == null) return
        val state = _uiState.value
        val activeItem = state.activeFilmstripItem
        val lutId = activeItem?.id ?: "orig"
        val lutSize = activeItem?.lutSize ?: 33
        val methodKey = activeItem?.methodKey ?: state.activeMethod.key

        renderJob?.cancel()

        // Fast-path cache hit on LOD_2_HD -> 0 ms instant switch
        val hdKey = buildRenderCacheKey(lutId, methodKey, lutSize, LodTier.LOD_2_HD, state)
        val cachedHd = renderBitmapCache.getBitmap(hdKey)
        if (cachedHd != null) {
            _uiState.update { current ->
                current.copy(
                    gradedBitmap = cachedHd,
                    previewRenderTimeMs = 0.0,
                    currentLodTier = LodTier.LOD_2_HD,
                    lodProgress = 1.0f,
                    isRefiningLod = false,
                    isCacheHit = true,
                    cacheUsedMb = renderBitmapCache.usedMb(),
                    cacheMaxMb = renderBitmapCache.maxMb(),
                    cachedLutIds = current.cachedLutIds + lutId
                )
            }
            return
        }

        // Intermediate cache hit on LOD_0_FAST during drag -> skip LOD 0 recompute
        if (isDragging) {
            val fastKey = buildRenderCacheKey(lutId, methodKey, lutSize, LodTier.LOD_0_FAST, state)
            renderBitmapCache.getBitmap(fastKey)?.let { cachedFast ->
                _uiState.update { current ->
                    current.copy(
                        gradedBitmap = cachedFast,
                        previewRenderTimeMs = 0.0,
                        currentLodTier = LodTier.LOD_0_FAST,
                        lodProgress = 0.25f,
                        isRefiningLod = true,
                        isCacheHit = true,
                        cacheUsedMb = renderBitmapCache.usedMb(),
                        cacheMaxMb = renderBitmapCache.maxMb()
                    )
                }
                return
            }
        }

        renderJob = viewModelScope.launch {
            val refinedLut = withContext(Dispatchers.Default) {
                if (activeItem == null || activeItem.isOriginal) {
                    null
                } else {
                    buildRefinedActiveLut(activeItem, state, bakeIntensity = false)
                }
            }
            _uiState.update {
                it.copy(
                    isRefiningLod = true,
                    isCacheHit = false,
                    currentLodTier = LodTier.LOD_0_FAST,
                    lodProgress = if (isDragging) 0.20f else 0.08f
                )
            }

            lodRenderer.renderProgressive(
                isDragging = isDragging,
                immediateMedium = immediateMedium,
                lut = refinedLut,
                lutSize = lutSize,
                bufferProvider = ::provideLodBuffer
            ) { update ->
                val renderedBmp = if (update.rgb != null) {
                    rgbToBitmap(update.rgb, update.width, update.height)
                } else {
                    null
                }
                if (renderedBmp != null && (update.tier != LodTier.LOD_2_HD || update.isFinalHd)) {
                    val tierKey = buildRenderCacheKey(lutId, methodKey, lutSize, update.tier, state)
                    renderBitmapCache.putBitmap(tierKey, renderedBmp)
                }
                _uiState.update { current ->
                    current.copy(
                        gradedBitmap = renderedBmp ?: current.gradedBitmap,
                        previewRenderTimeMs = if (update.rgb != null) update.elapsedMs else current.previewRenderTimeMs,
                        currentLodTier = update.tier,
                        lodProgress = update.progress,
                        isRefiningLod = if (isDragging) true else !update.isFinalHd,
                        isCacheHit = false,
                        cacheUsedMb = renderBitmapCache.usedMb(),
                        cacheMaxMb = renderBitmapCache.maxMb(),
                        cachedLutIds = if (update.isFinalHd) current.cachedLutIds + lutId else current.cachedLutIds
                    )
                }
            }
        }
    }

    private fun ensureSlotABitmap(
        isDragging: Boolean = false,
        immediateMedium: Boolean = false
    ) {
        if (_uiState.value.sourceBitmap == null) return
        val slotA = _uiState.value.pinnedSlotAItem ?: return
        val stateSnapshot = _uiState.value

        slotARenderJob?.cancel()
        val hdKey = buildRenderCacheKey(slotA.id, slotA.methodKey, slotA.lutSize, LodTier.LOD_2_HD, stateSnapshot, includeZones = false)
        renderBitmapCache.getBitmap(hdKey)?.let { cachedSlotA ->
            _uiState.update {
                it.copy(
                    slotABitmap = cachedSlotA,
                    cacheUsedMb = renderBitmapCache.usedMb(),
                    cacheMaxMb = renderBitmapCache.maxMb()
                )
            }
            return
        }

        slotARenderJob = viewModelScope.launch {
            val refined = withContext(Dispatchers.Default) {
                LutRefiner.refineAndBlendLut(
                    rawLut = slotA.rawLut,
                    lutSize = slotA.lutSize,
                    intensity = 1.0f,
                    skinProtection = stateSnapshot.skinProtection,
                    smoothSigma = stateSnapshot.smoothSigma,
                    neutralLock = stateSnapshot.neutralLock,
                    preserveVivid = stateSnapshot.preserveVivid
                )
            }
            lodRenderer.renderProgressive(
                isDragging = isDragging,
                immediateMedium = immediateMedium,
                lut = refined,
                lutSize = slotA.lutSize,
                bufferProvider = ::provideLodBuffer
            ) { update ->
                if (update.rgb != null) {
                    val bmp = rgbToBitmap(update.rgb, update.width, update.height)
                    if (update.tier != LodTier.LOD_2_HD || update.isFinalHd) {
                        val tierKey = buildRenderCacheKey(slotA.id, slotA.methodKey, slotA.lutSize, update.tier, stateSnapshot, includeZones = false)
                        renderBitmapCache.putBitmap(tierKey, bmp)
                    }
                    _uiState.update {
                        it.copy(
                            slotABitmap = bmp,
                            cacheUsedMb = renderBitmapCache.usedMb(),
                            cacheMaxMb = renderBitmapCache.maxMb()
                        )
                    }
                }
            }
        }
    }

    private suspend fun buildInitialFilmstrip(
        srcRgb: ByteArray,
        sw: Int,
        sh: Int,
        referenceBitmap: Bitmap?
    ): List<FilmstripLutItem> = withContext(Dispatchers.Default) {
        val identity = LutGenerator.generateIdentityGrid(33)
        val items = mutableListOf<FilmstripLutItem>()
        items.add(
            FilmstripLutItem(
                id = "orig",
                label = "Orig",
                methodKey = ColorTransferMethod.LOOK.key,
                intensity = 0f,
                rawLut = identity,
                isOriginal = true,
                sourceKind = UnifiedSourceKind.DEVICE
            )
        )

        if (referenceBitmap != null) {
            val (refRgb, rw, rh) = bitmapToProxyRgb(referenceBitmap, MAX_PROXY_DIM)
            val refProxy = DecodedRgbImage(refRgb, rw, rh, false)
            val lookLut = LookTransfer.fitLook(srcRgb, sw, sh, refRgb, rw, rh).apply(identity)
            val paletteHexes = LocalColorAnalyzer.analyze(refRgb, rw, rh, colorCount = 5).topColors.map { it.hex }
            items.add(
                FilmstripLutItem(
                    id = "ref_live",
                    label = "Ref Look",
                    methodKey = ColorTransferMethod.LOOK.key,
                    intensity = 0.82f,
                    rawLut = lookLut,
                    referenceProxy = refProxy,
                    paletteHexes = paletteHexes,
                    sourceKind = UnifiedSourceKind.DEVICE
                )
            )
        }

        val rendered = BatchLutPreviewer.renderBatch(
            sourceRgb = srcRgb,
            width = sw,
            height = sh,
            items = items.map { LutPreviewItem(it.id, it.rawLut, it.lutSize) }
        )
        items.mapIndexed { idx, item ->
            val out = rendered.getOrNull(idx)
            item.copy(previewBitmap = out?.let { rgbToBitmap(it.rgb, it.width, it.height) })
        }
    }

    private fun loadPresetLut(
        srcRgb: ByteArray,
        sw: Int,
        sh: Int,
        preset: ColorimetryPreset
    ): Pair<FloatArray, DecodedRgbImage?> {
        val identity = LutGenerator.generateIdentityGrid(33)
        val refPath = preset.referenceImagePath
        val refProxy = if (refPath != null && File(refPath).exists()) {
            runCatching {
                val refBmp = BitmapFactory.decodeFile(refPath) ?: return@runCatching null
                val (refRgb, rw, rh) = bitmapToProxyRgb(refBmp, MAX_PROXY_DIM)
                refBmp.recycle()
                DecodedRgbImage(refRgb, rw, rh, false)
            }.getOrNull()
        } else null

        val cubePath = preset.cubeFilePath
        if (cubePath != null && File(cubePath).isFile) {
            val parsed = runCatching { FileInputStream(cubePath).use { CubeParser.parse(it) } }.getOrNull()
            if (parsed != null && parsed.size == 33) {
                return parsed.data to refProxy
            }
        }
        return if (refProxy != null) {
            val lut = computeRawLutForMethod(
                srcRgb, sw, sh,
                refProxy.pixels, refProxy.width, refProxy.height,
                preset.method.key
            )
            lut to refProxy
        } else {
            identity to null
        }
    }

    private fun quickByteHash(bytes: ByteArray): Int {
        var h = bytes.size
        val step = (bytes.size / 64).coerceAtLeast(1)
        var i = 0
        while (i < bytes.size) {
            h = 31 * h + bytes[i].toInt()
            i += step
        }
        return h
    }

    private fun computeRawLutForMethod(
        srcRgb: ByteArray,
        sw: Int,
        sh: Int,
        refRgb: ByteArray,
        rw: Int,
        rh: Int,
        methodKey: String,
        lutSize: Int = 33
    ): FloatArray {
        val rawKey = "${quickByteHash(srcRgb)}_${quickByteHash(refRgb)}_${methodKey.lowercase()}_$lutSize"
        renderBitmapCache.getRawLut(rawKey)?.let { return it }

        val identity = LutGenerator.generateIdentityGrid(lutSize)
        val computed = when (methodKey.lowercase()) {
            "look" -> LookTransfer.fitLook(srcRgb, sw, sh, refRgb, rw, rh).apply(identity)
            "ambiance" -> Ambiance.fitAmbiance(srcRgb, sw, sh, refRgb, rw, rh).apply(identity)
            else -> {
                val srcF = FloatArray(srcRgb.size) { i -> (srcRgb[i].toInt() and 0xFF) / 255.0f }
                val refF = FloatArray(refRgb.size) { i -> (refRgb[i].toInt() and 0xFF) / 255.0f }
                ColorTransfer.fitAndApplyTransfer(
                    src = srcF,
                    ref = refF,
                    target = identity,
                    method = methodKey,
                    preserveLuminance = 0f,
                    softClip = false
                )
            }
        }
        renderBitmapCache.putRawLut(rawKey, computed)
        return computed
    }

    internal fun resampleLutGrid(srcLut: FloatArray, srcSize: Int, dstSize: Int): FloatArray {
        if (srcSize == dstSize) return srcLut
        val out = FloatArray(dstSize * dstSize * dstSize * 3)
        val denom = (dstSize - 1).coerceAtLeast(1).toFloat()
        var idx = 0
        for (bIdx in 0 until dstSize) {
            val b = bIdx / denom
            for (gIdx in 0 until dstSize) {
                val g = gIdx / denom
                for (rIdx in 0 until dstSize) {
                    val r = rIdx / denom
                    val rgb = sampleLutTrilinear(r, g, b, srcLut, srcSize)
                    out[idx++] = rgb[0]
                    out[idx++] = rgb[1]
                    out[idx++] = rgb[2]
                }
            }
        }
        return out
    }

    private fun sampleLutTrilinear(r: Float, g: Float, b: Float, lut: FloatArray, lutSize: Int): FloatArray {
        val scale = (lutSize - 1).toFloat()
        val n2 = lutSize * lutSize
        val maxCoord = lutSize - 2
        val rs = r.coerceIn(0f, 1f) * scale
        val gs = g.coerceIn(0f, 1f) * scale
        val bs = b.coerceIn(0f, 1f) * scale
        val x0 = rs.toInt().coerceIn(0, maxCoord)
        val y0 = gs.toInt().coerceIn(0, maxCoord)
        val z0 = bs.toInt().coerceIn(0, maxCoord)
        val dx = rs - x0
        val dy = gs - y0
        val dz = bs - z0
        val base = (z0 * n2 + y0 * lutSize + x0) * 3
        val b1 = base + 3
        val bN = (z0 * n2 + (y0 + 1) * lutSize + x0) * 3
        val bN1 = bN + 3
        val bN2 = ((z0 + 1) * n2 + y0 * lutSize + x0) * 3
        val bN21 = bN2 + 3
        val bN2N = ((z0 + 1) * n2 + (y0 + 1) * lutSize + x0) * 3
        val bN2N1 = bN2N + 3
        val oDx = 1f - dx
        val oDy = 1f - dy
        val oDz = 1f - dz
        val out = FloatArray(3)
        for (c in 0 until 3) {
            val c00 = oDx * lut[base + c] + dx * lut[b1 + c]
            val c01 = oDx * lut[bN + c] + dx * lut[bN1 + c]
            val c10 = oDx * lut[bN2 + c] + dx * lut[bN21 + c]
            val c11 = oDx * lut[bN2N + c] + dx * lut[bN2N1 + c]
            val c0 = oDy * c00 + dy * c01
            val c1 = oDy * c10 + dy * c11
            out[c] = (oDz * c0 + dz * c1).coerceIn(0f, 1f)
        }
        return out
    }

    private fun bitmapToProxyRgb(bitmap: Bitmap, maxDim: Int): Triple<ByteArray, Int, Int> {
        val maxSide = max(bitmap.width, bitmap.height)
        val scaled = if (maxSide > maxDim) {
            val scale = maxDim.toFloat() / maxSide.toFloat()
            val tw = max(1, (bitmap.width * scale).roundToInt())
            val th = max(1, (bitmap.height * scale).roundToInt())
            Bitmap.createScaledBitmap(bitmap, tw, th, true)
        } else {
            bitmap
        }
        val w = scaled.width
        val h = scaled.height
        val argb = IntArray(w * h)
        scaled.getPixels(argb, 0, w, 0, 0, w, h)
        if (scaled !== bitmap) scaled.recycle()

        val rgb = ByteArray(w * h * 3)
        var dst = 0
        for (px in argb) {
            rgb[dst++] = ((px ushr 16) and 0xFF).toByte()
            rgb[dst++] = ((px ushr 8) and 0xFF).toByte()
            rgb[dst++] = (px and 0xFF).toByte()
        }
        return Triple(rgb, w, h)
    }

    private fun rgbToBitmap(rgb: ByteArray, w: Int, h: Int): Bitmap {
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val argb = IntArray(w * h)
        var src = 0
        for (i in argb.indices) {
            val r = rgb[src++].toInt() and 0xFF
            val g = rgb[src++].toInt() and 0xFF
            val b = rgb[src++].toInt() and 0xFF
            argb[i] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
        }
        bmp.setPixels(argb, 0, w, 0, 0, w, h)
        return bmp
    }

    companion object {
        private const val MAX_PROXY_DIM = 256
        private const val ZONE_COUNT = 7
        private val ZONE_NAMES = listOf("Shadows-", "Shadows", "Low Mids", "Midtones", "High Mids", "Highlights", "Whites")

        fun factory(application: Application): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    val container = (application as StealZaLutApplication).container
                    return StudioLiveViewModel(
                        application = application,
                        referenceCatalogSource = container.referenceCatalogSource,
                        referencePhotoSource = container.referencePhotoSource,
                        recentSourcePhotosStore = container.recentSourcePhotosStore,
                        faceRegionDetector = container.faceRegionDetector,
                        localLutIndex = container.localLutIndex,
                        kotlinEngine = container.kotlinEngine,
                        presetRepository = container.presetRepository,
                        savedImageRepository = container.savedImageRepository,
                        bridgeRepository = container.bridgeRepository,
                        imageIoAdapter = container.imageIoAdapter,
                        renderBitmapCache = container.renderBitmapCache
                    ) as T
                }
            }
    }
}
