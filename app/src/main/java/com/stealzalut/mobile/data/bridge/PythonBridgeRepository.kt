package com.stealzalut.mobile.data.bridge

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.stealzalut.engine.color.ColorSpace
import com.stealzalut.engine.color.RgbSpaces
import com.stealzalut.engine.kotlin.EditorColorInput
import com.stealzalut.engine.kotlin.KotlinImageEngine
import com.stealzalut.engine.model.BasicSettings
import com.stealzalut.engine.model.CalibrationSettings
import com.stealzalut.engine.model.ColorGradingSettings
import com.stealzalut.engine.model.ColorMixerSettings
import com.stealzalut.engine.model.DetailSettings
import com.stealzalut.engine.model.Point2D
import com.stealzalut.engine.model.Step2Params
import com.stealzalut.engine.model.Step3Params
import com.stealzalut.engine.model.ToneCurveSettings
import com.stealzalut.engine.preset.Recipe
import com.stealzalut.engine.spatial.CropSettings
import com.stealzalut.engine.spatial.EffectsSettings
import com.stealzalut.engine.spatial.LensBlurSettings
import com.stealzalut.engine.spatial.LensCorrectionsSettings
import com.stealzalut.engine.spatial.SpatialPipelineInput
import com.stealzalut.engine.spatial.TransformSettings
import com.stealzalut.mobile.core.AppConstants
import com.stealzalut.mobile.core.diagnostics.suspendRunCatching
import com.stealzalut.mobile.data.cache.LruCacheManager
import com.stealzalut.mobile.data.engine.EngineManager
import com.stealzalut.mobile.data.model.AnalysisPackExport
import com.stealzalut.mobile.data.model.AutoSettingsResult
import com.stealzalut.mobile.data.model.ColorTransferMethod
import com.stealzalut.mobile.data.model.CropRegion
import com.stealzalut.mobile.data.model.CubeExportResult
import com.stealzalut.mobile.data.model.EditPreset
import com.stealzalut.mobile.data.model.ImageExportResult
import com.stealzalut.mobile.data.model.LightroomDeserializer
import com.stealzalut.mobile.data.model.LightroomDevelopModel
import com.stealzalut.mobile.data.model.LightroomSerializer
import com.stealzalut.mobile.data.model.LutDomainError
import com.stealzalut.mobile.data.model.LutSize
import com.stealzalut.mobile.data.model.PreviewResult
import com.stealzalut.mobile.data.model.RecipePayload
import com.stealzalut.mobile.data.model.Step2Model
import com.stealzalut.mobile.data.model.Step3Model
import com.stealzalut.mobile.data.model.ZoneDescriptor
import com.stealzalut.mobile.data.model.ZoneInfo
import com.stealzalut.mobile.data.model.ZoneLink
import com.stealzalut.mobile.data.model.ZoneMaskResult
import com.stealzalut.mobile.data.model.ZoneMatching
import com.stealzalut.mobile.data.model.ZonePaletteAnalysis
import com.stealzalut.mobile.data.model.ZoneTransferSummary
import com.stealzalut.mobile.ui.theme.ColorCardReference
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.UUID
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Pure Kotlin Engine repository providing offline color grading, LUT export,
 * zone analysis, preset management, and MediaStore saving.
 * Backed by [EngineManager] ([KotlinImageEngine]).
 */
class PythonBridgeRepository(
    private val context: Context,
    private val computeDispatcher: CoroutineDispatcher = Dispatchers.Default,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) {

    val lruCacheManager: LruCacheManager = LruCacheManager(
        File(context.cacheDir, LruCacheManager.PREVIEWS_DIR_NAME)
    )

    val inputsDir: File = File(context.cacheDir, "stealzalut_inputs").apply { mkdirs() }

    private fun engine(): KotlinImageEngine = EngineManager.getKotlinEngine(context)

    fun resolveExtensionFromUri(uri: Uri): String {
        return try {
            val mime = context.contentResolver.getType(uri)
            val extFromMime = android.webkit.MimeTypeMap.getSingleton().getExtensionFromMimeType(mime)
            if (!extFromMime.isNullOrBlank()) return extFromMime.lowercase()

            var name: String? = null
            if (uri.scheme == android.content.ContentResolver.SCHEME_CONTENT) {
                val cursor = context.contentResolver.query(
                    uri,
                    arrayOf(android.provider.OpenableColumns.DISPLAY_NAME),
                    null,
                    null,
                    null
                )
                cursor?.use {
                    if (it.moveToFirst()) {
                        val idx = it.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                        if (idx != -1) name = it.getString(idx)
                    }
                }
            }
            val resolvedName = name ?: uri.path
            val dot = resolvedName?.lastIndexOf('.') ?: -1
            if (resolvedName != null && dot != -1 && dot < resolvedName.length - 1) {
                resolvedName.substring(dot + 1).lowercase()
            } else {
                "jpg"
            }
        } catch (_: Exception) {
            "jpg"
        }
    }

    suspend fun cacheImageFromUri(uri: Uri, cacheFilename: String): Result<File> =
        withContext(ioDispatcher) {
            suspendRunCatching {
                val targetFile = File(inputsDir, cacheFilename)
                val bytesCopied = context.contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(targetFile).use { output ->
                        input.copyTo(output)
                    }
                } ?: throw IllegalArgumentException("Unable to open stream for URI: $uri")

                if (!targetFile.exists() || targetFile.length() <= 0L || bytesCopied <= 0L) {
                    targetFile.delete()
                    throw IllegalStateException("Cached file is empty or incomplete: $cacheFilename")
                }

                if (!cacheFilename.endsWith(".cube", ignoreCase = true)) {
                    val ext = targetFile.extension.lowercase()
                    val isRawOrDng = ext in listOf("dng", "raw", "cr2", "nef", "arw", "orf", "rw2")
                    val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    try {
                        BitmapFactory.decodeFile(targetFile.absolutePath, opts)
                        if (opts.outWidth <= 0 || opts.outHeight <= 0) {
                            if (isRawOrDng) {
                                if (targetFile.length() < 1024L) {
                                    targetFile.delete()
                                    throw IllegalArgumentException("Corrupt RAW/DNG file: $cacheFilename")
                                }
                            } else {
                                targetFile.delete()
                                throw IllegalArgumentException("Unrecognized or corrupt image: $cacheFilename")
                            }
                        }
                    } catch (t: Throwable) {
                        if (!isRawOrDng) {
                            targetFile.delete()
                            throw IllegalStateException("Failed to verify image format: ${t.localizedMessage}", t)
                        }
                    }
                }
                targetFile
            }
        }

    suspend fun generatePreview(
        srcPath: String,
        refPath: String,
        method: ColorTransferMethod,
        intensity: Float = 1.0f,
        preserveLuminance: Float = AppConstants.PRESERVE_LUMINANCE_DEFAULT,
        skinProtection: Float = AppConstants.SKIN_PROTECTION_DEFAULT,
        smoothSigma: Float = AppConstants.SMOOTH_SIGMA_DEFAULT,
        neutralLock: Float = AppConstants.NEUTRAL_LOCK_DEFAULT,
        zoneOverrides: Map<String, Int>? = null,
        preserveVivid: Float = AppConstants.PRESERVE_VIVID_DEFAULT
    ): PreviewResult = withContext(computeDispatcher) {
        suspendRunCatching {
            val previewOutputFile = lruCacheManager.createPreviewFile("preview_")
            val res = engine().export.generateStudioPreview(
                sourcePath = srcPath,
                referencePath = refPath,
                outputPath = previewOutputFile.absolutePath,
                methodKey = method.key,
                intensity = intensity,
                preserveLuminance = preserveLuminance,
                skinProtection = skinProtection,
                smoothSigma = smoothSigma,
                neutralLock = neutralLock,
                preserveVivid = preserveVivid,
                maxDimension = AppConstants.PREVIEW_MAX_DIMENSION,
                lutSize = LutSize.STANDARD.size,
                zoneOverrides = zoneOverrides
            )
            if (res.success && res.outputPath != null) {
                PreviewResult.Success(
                    previewPath = res.outputPath!!,
                    executionTimeMs = res.executionTimeMs.toDouble()
                )
            } else {
                PreviewResult.Error(
                    error = LutDomainError.fromPythonResponse(null, res.errorMessage),
                    customMessage = res.errorMessage
                )
            }
        }.getOrElse { error ->
            PreviewResult.Error(
                error = LutDomainError.fromPythonResponse(null, error.localizedMessage ?: error.toString()),
                customMessage = error.localizedMessage
            )
        }
    }

    suspend fun exportCube(
        srcPath: String,
        refPath: String,
        lutSize: LutSize,
        method: ColorTransferMethod,
        intensity: Float,
        preserveLuminance: Float = AppConstants.PRESERVE_LUMINANCE_DEFAULT,
        skinProtection: Float = AppConstants.SKIN_PROTECTION_DEFAULT,
        smoothSigma: Float = AppConstants.SMOOTH_SIGMA_DEFAULT,
        neutralLock: Float = AppConstants.NEUTRAL_LOCK_DEFAULT,
        exposure: Float = 0.0f,
        contrast: Float = 0.0f,
        highlights: Float = 0.0f,
        shadows: Float = 0.0f,
        whites: Float = 0.0f,
        blacks: Float = 0.0f,
        vibrance: Float = 0.0f,
        saturation: Float = 0.0f,
        zoneOverrides: Map<String, Int>? = null,
        preserveVivid: Float = AppConstants.PRESERVE_VIVID_DEFAULT,
        colorSpaceKey: String = RgbSpaces.SRGB.key
    ): CubeExportResult = withContext(computeDispatcher) {
        suspendRunCatching {
            val outputDir = File(context.cacheDir, "shared_luts").apply { mkdirs() }
            outputDir.listFiles()?.forEach {
                if (System.currentTimeMillis() - it.lastModified() > 3600_000L) it.delete()
            }
            val timestamp = System.currentTimeMillis()
            val uniqueTag = UUID.randomUUID().toString().take(8)
            val cubeFile = File(outputDir, "StealZaLUT_${timestamp}_${uniqueTag}_${lutSize.size}.cube")

            val res = engine().export.exportStudioCube(
                sourcePath = srcPath,
                referencePath = refPath,
                outputPath = cubeFile.absolutePath,
                methodKey = method.key,
                lutSize = lutSize.size,
                intensity = intensity,
                preserveLuminance = preserveLuminance,
                skinProtection = skinProtection,
                smoothSigma = smoothSigma,
                neutralLock = neutralLock,
                preserveVivid = preserveVivid,
                step3 = Step3Params(
                    exposure = exposure,
                    contrast = contrast,
                    highlights = highlights,
                    shadows = shadows,
                    whites = whites,
                    blacks = blacks,
                    vibrance = vibrance,
                    saturation = saturation
                ),
                zoneOverrides = zoneOverrides,
                colorSpaceKey = colorSpaceKey
            )

            if (res.success && cubeFile.isFile && cubeFile.length() > 0L) {
                CubeExportResult.Success(
                    cubePath = cubeFile.canonicalPath,
                    lutSize = lutSize.size,
                    executionTimeMs = res.executionTimeMs.toDouble()
                )
            } else {
                CubeExportResult.Error(
                    error = LutDomainError.ExportIoError(res.errorMessage ?: "Empty .cube export"),
                    customMessage = res.errorMessage
                )
            }
        }.getOrElse { error ->
            CubeExportResult.Error(
                error = LutDomainError.fromPythonResponse(null, error.localizedMessage ?: error.toString()),
                customMessage = error.localizedMessage
            )
        }
    }

    suspend fun exportGradedImage(
        srcPath: String,
        refPath: String,
        method: ColorTransferMethod,
        intensity: Float,
        maxExportDim: Int = 2048,
        format: String = "JPEG",
        quality: Int = 95,
        preserveLuminance: Float = AppConstants.PRESERVE_LUMINANCE_DEFAULT,
        skinProtection: Float = AppConstants.SKIN_PROTECTION_DEFAULT,
        smoothSigma: Float = AppConstants.SMOOTH_SIGMA_DEFAULT,
        neutralLock: Float = AppConstants.NEUTRAL_LOCK_DEFAULT,
        lutSize: LutSize = LutSize.STANDARD,
        exposure: Float = 0.0f,
        contrast: Float = 0.0f,
        highlights: Float = 0.0f,
        shadows: Float = 0.0f,
        whites: Float = 0.0f,
        blacks: Float = 0.0f,
        vibrance: Float = 0.0f,
        saturation: Float = 0.0f,
        zoneOverrides: Map<String, Int>? = null,
        preserveVivid: Float = AppConstants.PRESERVE_VIVID_DEFAULT
    ): ImageExportResult = withContext(computeDispatcher) {
        suspendRunCatching {
            val ext = if (format.equals("PNG", ignoreCase = true)) "png" else "jpg"
            val outputDir = File(context.cacheDir, "exports_temp").apply { mkdirs() }
            val imageFile = File(outputDir, "StealZaLUT_Graded_${System.currentTimeMillis()}.$ext")

            val res = engine().export.exportStudioGradedImage(
                sourcePath = srcPath,
                referencePath = refPath,
                outputPath = imageFile.absolutePath,
                methodKey = method.key,
                intensity = intensity,
                maxExportDim = maxExportDim,
                format = format,
                quality = quality,
                preserveLuminance = preserveLuminance,
                skinProtection = skinProtection,
                smoothSigma = smoothSigma,
                neutralLock = neutralLock,
                preserveVivid = preserveVivid,
                lutSize = lutSize.size,
                step3 = Step3Params(
                    exposure = exposure,
                    contrast = contrast,
                    highlights = highlights,
                    shadows = shadows,
                    whites = whites,
                    blacks = blacks,
                    vibrance = vibrance,
                    saturation = saturation
                ),
                zoneOverrides = zoneOverrides
            )

            if (res.success) {
                ImageExportResult.Success(
                    imagePath = res.outputPath ?: imageFile.absolutePath,
                    width = res.width,
                    height = res.height,
                    executionTimeMs = res.executionTimeMs.toDouble(),
                    wasReducedForMemory = res.wasReducedForMemory
                )
            } else {
                ImageExportResult.Error(
                    error = LutDomainError.fromPythonResponse(null, res.errorMessage),
                    customMessage = res.errorMessage
                )
            }
        }.getOrElse { error ->
            ImageExportResult.Error(
                error = LutDomainError.fromPythonResponse(null, error.localizedMessage ?: error.toString()),
                customMessage = error.localizedMessage
            )
        }
    }

    suspend fun computeAutoSettings(imagePath: String): AutoSettingsResult = withContext(computeDispatcher) {
        suspendRunCatching {
            val (basic, timeMs) = engine().export.computeAutoSettings(imagePath)
            AutoSettingsResult.Success(
                exposure = basic.exposure,
                contrast = basic.contrast,
                highlights = basic.highlights,
                shadows = basic.shadows,
                whites = basic.whites,
                blacks = basic.blacks,
                vibrance = basic.vibrance,
                saturation = basic.saturation,
                executionTimeMs = timeMs.toDouble()
            )
        }.getOrElse { error ->
            AutoSettingsResult.Error(
                error = LutDomainError.fromPythonResponse(null, error.localizedMessage ?: error.toString()),
                customMessage = error.localizedMessage
            )
        }
    }

    suspend fun extractPalette(imagePath: String, numColors: Int = 6): List<String> =
        withContext(computeDispatcher) {
            suspendRunCatching {
                engine().export.extractPalette(imagePath, numColors)
            }.getOrDefault(emptyList())
        }

    suspend fun analyzeZonePalette(
        imagePath: String,
        zoneCount: Int = 8
    ): Result<ZonePaletteAnalysis> = withContext(computeDispatcher) {
        suspendRunCatching {
            val pal = engine().export.analyzeZonesFromPath(imagePath, zoneCount)
            val zones = pal.zones.map { z ->
                ZoneDescriptor(
                    id = z.id,
                    area = z.area,
                    lRank = z.lRank,
                    mean = z.mean.toList(),
                    hex = z.hex,
                    centroidXY = listOf(z.centroidXy.first, z.centroidXy.second),
                    bbox = z.bbox.toList()
                )
            }
            ZonePaletteAnalysis(
                zoneCount = zones.size,
                zones = zones,
                labelsShape = listOf(pal.height, pal.width)
            )
        }
    }

    suspend fun matchZonePalette(
        sourcePath: String,
        referencePath: String,
        zoneCount: Int = 8
    ): Result<ZoneMatching> = withContext(computeDispatcher) {
        suspendRunCatching {
            val match = engine().export.matchZonesFromPaths(sourcePath, referencePath, zoneCount)
            val mapped = match.entries.associate { (srcId, targets) ->
                srcId.toString() to targets.entries.associate { (refId, w) -> refId.toString() to w }
            }
            ZoneMatching(matching = mapped)
        }
    }

    suspend fun fitZoneTransfer(
        sourcePath: String,
        referencePath: String,
        zoneCount: Int = 8,
        userOverrides: Map<String, Int> = emptyMap()
    ): Result<ZoneTransferSummary> = withContext(computeDispatcher) {
        suspendRunCatching {
            val model = engine().export.fitZoneTransferFromPaths(
                sourcePath = sourcePath,
                referencePath = referencePath,
                zoneCount = zoneCount,
                userOverrides = userOverrides.ifEmpty { null }
            )
            val sourceZones = model.source.zones.map { z ->
                ZoneInfo(
                    id = z.id,
                    hex = z.hex,
                    area = z.area,
                    lRank = z.lRank,
                    meanOklab = z.mean.toList(),
                    name = describeZoneName(z.mean),
                    pixelPercentage = z.area * 100f,
                    dominantHue = describeHue(z.mean),
                    describeZone = "${describeZoneName(z.mean)} (${(z.area * 100f).roundToInt()}%)"
                )
            }
            val referenceZones = model.reference.zones.map { z ->
                ZoneInfo(
                    id = z.id,
                    hex = z.hex,
                    area = z.area,
                    lRank = z.lRank,
                    meanOklab = z.mean.toList(),
                    name = describeZoneName(z.mean),
                    pixelPercentage = z.area * 100f,
                    dominantHue = describeHue(z.mean),
                    describeZone = "${describeZoneName(z.mean)} (${(z.area * 100f).roundToInt()}%)"
                )
            }
            val refZoneMap = model.reference.zones.associateBy { it.id }
            val srcZoneMap = model.source.zones.associateBy { it.id }

            val links = model.table.links.map { link ->
                val primaryTarget = link.targets.maxByOrNull { it.value }?.key ?: -1
                val srcZ = srcZoneMap[link.sourceZone]
                val refZ = refZoneMap[primaryTarget]
                val dist = if (srcZ != null && refZ != null) {
                    val dl = srcZ.mean[0] - refZ.mean[0]
                    val da = srcZ.mean[1] - refZ.mean[1]
                    val db = srcZ.mean[2] - refZ.mean[2]
                    sqrt(dl * dl + da * da + db * db)
                } else 0f
                val similarity = (1f - dist).coerceIn(0f, 1f)
                val isOverridden = userOverrides.containsKey(link.sourceZone.toString()) || link.origin == "user"
                ZoneLink(
                    sourceZone = link.sourceZone,
                    targets = link.targets.mapKeys { it.key.toString() },
                    strength = link.strength,
                    locked = link.locked,
                    origin = link.origin,
                    isOverridden = isOverridden,
                    primaryTarget = primaryTarget,
                    similarity = similarity,
                    describeChange = if (refZ != null) "${describeZoneName(srcZ?.mean)} -> ${describeZoneName(refZ.mean)}" else ""
                )
            }

            ZoneTransferSummary(
                sourceZoneIds = model.source.ids,
                referenceZoneIds = model.reference.ids,
                analysisId = model.analysisId,
                method = "zones",
                correspondence = links,
                sourceZones = sourceZones,
                referenceZones = referenceZones,
                userOverrides = userOverrides
            )
        }
    }

    suspend fun getZoneMask(
        imagePath: String,
        zoneIndex: Int,
        zoneCount: Int = 8,
        outputMaskPath: String = "",
        mode: String = "bw"
    ): Result<ZoneMaskResult> = withContext(computeDispatcher) {
        suspendRunCatching {
            val targetPath = outputMaskPath.ifBlank {
                lruCacheManager.createPreviewFile("zone_mask_${zoneIndex}_").absolutePath.replace(".jpg", ".png")
            }
            val res = engine().export.generateZoneMaskImage(imagePath, zoneIndex, zoneCount, targetPath, mode)
            ZoneMaskResult(
                maskPath = res.maskPath,
                zoneId = res.zoneId,
                zoneIndex = res.zoneIndex,
                mode = res.mode,
                area = res.area,
                hex = res.hex
            )
        }
    }

    suspend fun parseRecipeBridge(recipeText: String): Result<RecipePayload> = withContext(computeDispatcher) {
        suspendRunCatching {
            val recipe = Recipe.parse(recipeText)
            val map = recipe.toMap().filterValues { it != null }.mapValues { it.value!! }
            RecipePayload(
                analysisId = recipe.analysisId,
                mode = recipe.mode,
                zoneCount = recipe.zoneCount,
                recipe = map,
                json = Recipe.dump(recipe)
            )
        }
    }

    suspend fun writeAiPack(
        sourcePath: String,
        referencePath: String,
        outputDir: String,
        packName: String = "demo",
        zoneCount: Int = 8
    ): Result<AnalysisPackExport> = withContext(computeDispatcher) {
        suspendRunCatching {
            val pack = engine().export.writeAiPackFiles(sourcePath, referencePath, outputDir, packName, zoneCount)
            AnalysisPackExport(
                packDir = pack.packDir,
                packName = pack.packName,
                analysisId = pack.analysisId,
                files = pack.files,
                prompt = pack.prompt
            )
        }
    }

    suspend fun generateColorCard(
        refPath: String,
        outputCardPath: String,
        method: ColorTransferMethod = ColorTransferMethod.HM_MKL_HM,
        intensity: Float = 1.0f
    ): Result<String> = withContext(computeDispatcher) {
        suspendRunCatching {
            val patches = ColorCardReference.ColorCheckerPatches + ColorCardReference.NeutralRamp
            val cols = 6
            val rows = 3
            val cellSize = 64
            val w = cols * cellSize
            val h = rows * cellSize
            val cardBytes = ByteArray(w * h * 3)
            for (py in 0 until h) {
                val rIdx = py / cellSize
                for (px in 0 until w) {
                    val cIdx = px / cellSize
                    val pIdx = (rIdx * cols + cIdx).coerceAtMost(patches.size - 1)
                    val color = patches[pIdx]
                    val idx = (py * w + px) * 3
                    cardBytes[idx] = (color.red * 255f).roundToInt().coerceIn(0, 255).toByte()
                    cardBytes[idx + 1] = (color.green * 255f).roundToInt().coerceIn(0, 255).toByte()
                    cardBytes[idx + 2] = (color.blue * 255f).roundToInt().coerceIn(0, 255).toByte()
                }
            }
            val srcCardFile = File(context.cacheDir, "stealzalut_previews/colorcard_src.png").apply {
                parentFile?.mkdirs()
            }
            val io = com.stealzalut.mobile.data.engine.AndroidImageIoAdapter(context)
            io.encodeRgb(cardBytes, w, h, srcCardFile.absolutePath, format = "PNG", quality = 100)
            val res = engine().export.generateStudioPreview(
                sourcePath = srcCardFile.absolutePath,
                referencePath = refPath,
                outputPath = outputCardPath,
                methodKey = method.key,
                intensity = intensity,
                preserveLuminance = 0f,
                skinProtection = 0f,
                smoothSigma = 0f,
                neutralLock = 0f,
                preserveVivid = 0f,
                maxDimension = w,
                lutSize = 17
            )
            if (!res.success) throw IllegalStateException(res.errorMessage ?: "Color card generation failed")
            res.outputPath ?: outputCardPath
        }
    }

    suspend fun saveImageToMediaStore(
        imagePath: String,
        displayName: String = "StealZaLUT_${System.currentTimeMillis()}.jpg",
        mimeType: String = "image/jpeg"
    ): Result<Uri> = withContext(ioDispatcher) {
        suspendRunCatching {
            val sourceFile = File(imagePath)
            if (!sourceFile.exists()) {
                throw IllegalStateException("Source file not found: $imagePath")
            }

            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, displayName)
                put(MediaStore.Images.Media.MIME_TYPE, mimeType)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/StealZaLUT")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
            }

            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: throw IllegalStateException("Unable to insert into MediaStore")

            resolver.openOutputStream(uri)?.use { output ->
                FileInputStream(sourceFile).use { input ->
                    input.copyTo(output)
                }
            } ?: throw IllegalStateException("Unable to open MediaStore URI: $uri")

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
            }
            uri
        }
    }

    suspend fun generateEditorPreview(
        srcPath: String,
        lutSize: LutSize = LutSize.STANDARD,
        intensity: Float = 1.0f,
        lumaLock: Float = 0.0f,
        neutralAxisLock: Float = 0.0f,
        skinToneLock: Float = 0.0f,
        extremesRolloff: Float = 0.0f,
        spatial3d: Float = 0.0f,
        exposure: Float = 0.0f,
        contrast: Float = 0.0f,
        highlights: Float = 0.0f,
        shadows: Float = 0.0f,
        temperature: Float = 0.0f,
        tint: Float = 0.0f,
        vibrance: Float = 0.0f,
        saturation: Float = 0.0f,
        clarity: Float = 0.0f,
        sharpen: Float = 0.0f,
        grain: Float = 0.0f,
        customLutPath: String? = null,
        lightroomParams: LightroomDevelopModel? = null,
        cropRegion: CropRegion? = null
    ): PreviewResult = withContext(computeDispatcher) {
        suspendRunCatching {
            val previewOutputFile = lruCacheManager.createPreviewFile("editor_preview_")
            val res = engine().export.generateEditorPreview(
                sourcePath = srcPath,
                outputPath = previewOutputFile.absolutePath,
                maxDimension = AppConstants.PREVIEW_MAX_DIMENSION,
                lutSize = lutSize.size,
                step2 = Step2Params(
                    globalIntensity = intensity,
                    lumaLock = lumaLock,
                    neutralAxisLock = neutralAxisLock,
                    skinToneLock = skinToneLock,
                    extremesRolloff = extremesRolloff,
                    spatial3d = spatial3d
                ),
                step3 = Step3Params(
                    exposure = exposure,
                    contrast = contrast,
                    highlights = highlights,
                    shadows = shadows,
                    temperature = temperature,
                    tint = tint,
                    vibrance = vibrance,
                    saturation = saturation,
                    clarity = clarity
                ),
                legacySharpen = sharpen,
                legacyGrain = grain,
                customLutPath = customLutPath,
                lrColor = lightroomParams?.toEditorColorInput(),
                spatialInput = buildSpatialInput(lightroomParams, cropRegion)
            )
            if (res.success && res.outputPath != null) {
                PreviewResult.Success(
                    previewPath = res.outputPath!!,
                    executionTimeMs = res.executionTimeMs.toDouble()
                )
            } else {
                PreviewResult.Error(
                    error = LutDomainError.fromPythonResponse(null, res.errorMessage),
                    customMessage = res.errorMessage
                )
            }
        }.getOrElse { error ->
            PreviewResult.Error(
                error = LutDomainError.fromPythonResponse(null, error.localizedMessage ?: error.toString()),
                customMessage = error.localizedMessage
            )
        }
    }

    suspend fun exportEditorCube(
        srcPath: String,
        lutSize: LutSize,
        intensity: Float = 1.0f,
        lumaLock: Float = 0.0f,
        neutralAxisLock: Float = 0.0f,
        skinToneLock: Float = 0.0f,
        extremesRolloff: Float = 0.0f,
        spatial3d: Float = 0.0f,
        exposure: Float = 0.0f,
        contrast: Float = 0.0f,
        highlights: Float = 0.0f,
        shadows: Float = 0.0f,
        temperature: Float = 0.0f,
        tint: Float = 0.0f,
        vibrance: Float = 0.0f,
        saturation: Float = 0.0f,
        customLutPath: String? = null,
        lightroomParams: LightroomDevelopModel? = null,
        colorSpaceKey: String = RgbSpaces.SRGB.key
    ): CubeExportResult = withContext(computeDispatcher) {
        suspendRunCatching {
            val outputDir = File(context.cacheDir, "shared_luts").apply { mkdirs() }
            outputDir.listFiles()?.forEach {
                if (System.currentTimeMillis() - it.lastModified() > 3600_000L) it.delete()
            }
            val timestamp = System.currentTimeMillis()
            val uniqueTag = UUID.randomUUID().toString().take(8)
            val cubeFile = File(outputDir, "StealZaLUT_Editor_${timestamp}_${uniqueTag}_${lutSize.size}.cube")

            val res = engine().export.exportEditorCube(
                outputPath = cubeFile.absolutePath,
                lutSize = lutSize.size,
                step2 = Step2Params(
                    globalIntensity = intensity,
                    lumaLock = lumaLock,
                    neutralAxisLock = neutralAxisLock,
                    skinToneLock = skinToneLock,
                    extremesRolloff = extremesRolloff,
                    spatial3d = spatial3d
                ),
                step3 = Step3Params(
                    exposure = exposure,
                    contrast = contrast,
                    highlights = highlights,
                    shadows = shadows,
                    temperature = temperature,
                    tint = tint,
                    vibrance = vibrance,
                    saturation = saturation
                ),
                customLutPath = customLutPath,
                lrColor = lightroomParams?.toEditorColorInput(),
                colorSpaceKey = colorSpaceKey
            )

            if (res.success && cubeFile.isFile && cubeFile.length() > 0L) {
                CubeExportResult.Success(
                    cubePath = cubeFile.canonicalPath,
                    lutSize = lutSize.size,
                    executionTimeMs = res.executionTimeMs.toDouble()
                )
            } else {
                CubeExportResult.Error(
                    error = LutDomainError.ExportIoError(res.errorMessage ?: "Empty editor .cube export"),
                    customMessage = res.errorMessage
                )
            }
        }.getOrElse { error ->
            CubeExportResult.Error(
                error = LutDomainError.fromPythonResponse(null, error.localizedMessage ?: error.toString()),
                customMessage = error.localizedMessage
            )
        }
    }

    suspend fun exportEditorImage(
        srcPath: String,
        maxExportDim: Int = 2048,
        format: String = "JPEG",
        quality: Int = 95,
        lutSize: LutSize = LutSize.STANDARD,
        intensity: Float = 1.0f,
        lumaLock: Float = 0.0f,
        neutralAxisLock: Float = 0.0f,
        skinToneLock: Float = 0.0f,
        extremesRolloff: Float = 0.0f,
        spatial3d: Float = 0.0f,
        exposure: Float = 0.0f,
        contrast: Float = 0.0f,
        highlights: Float = 0.0f,
        shadows: Float = 0.0f,
        temperature: Float = 0.0f,
        tint: Float = 0.0f,
        vibrance: Float = 0.0f,
        saturation: Float = 0.0f,
        clarity: Float = 0.0f,
        sharpen: Float = 0.0f,
        grain: Float = 0.0f,
        customLutPath: String? = null,
        lightroomParams: LightroomDevelopModel? = null,
        cropRegion: CropRegion? = null
    ): ImageExportResult = withContext(computeDispatcher) {
        suspendRunCatching {
            val outputDir = File(context.cacheDir, "exports_temp").apply { mkdirs() }
            val ext = if (format.equals("PNG", true)) "png" else "jpg"
            val imageFile = File(outputDir, "StealZaLUT_Editor_Graded_${System.currentTimeMillis()}.$ext")

            val res = engine().export.exportEditorImage(
                sourcePath = srcPath,
                outputPath = imageFile.absolutePath,
                maxExportDim = maxExportDim,
                format = format,
                quality = quality,
                lutSize = lutSize.size,
                step2 = Step2Params(
                    globalIntensity = intensity,
                    lumaLock = lumaLock,
                    neutralAxisLock = neutralAxisLock,
                    skinToneLock = skinToneLock,
                    extremesRolloff = extremesRolloff,
                    spatial3d = spatial3d
                ),
                step3 = Step3Params(
                    exposure = exposure,
                    contrast = contrast,
                    highlights = highlights,
                    shadows = shadows,
                    temperature = temperature,
                    tint = tint,
                    vibrance = vibrance,
                    saturation = saturation,
                    clarity = clarity
                ),
                legacySharpen = sharpen,
                legacyGrain = grain,
                customLutPath = customLutPath,
                lrColor = lightroomParams?.toEditorColorInput(),
                spatialInput = buildSpatialInput(lightroomParams, cropRegion)
            )
            if (res.success) {
                ImageExportResult.Success(
                    imagePath = res.outputPath ?: imageFile.absolutePath,
                    width = res.width,
                    height = res.height,
                    executionTimeMs = res.executionTimeMs.toDouble(),
                    wasReducedForMemory = res.wasReducedForMemory
                )
            } else {
                ImageExportResult.Error(
                    error = LutDomainError.fromPythonResponse(null, res.errorMessage),
                    customMessage = res.errorMessage
                )
            }
        }.getOrElse { error ->
            ImageExportResult.Error(
                error = LutDomainError.fromPythonResponse(null, error.localizedMessage ?: error.toString()),
                customMessage = error.localizedMessage
            )
        }
    }

    // ========================================================================
    // LOCAL JSON PRESET MANAGER (Schema v2, Atomic Persistence)
    // ========================================================================

    private fun presetsDir(): File = File(context.filesDir, "szl_presets").apply { mkdirs() }

    private fun serializeEditPreset(preset: EditPreset): String {
        val root = JSONObject().apply {
            put("schema_version", 2)
            put("id", preset.id)
            put("name", preset.name)
            put("created_at", preset.createdAt)
            put("thumbnail_base64", preset.thumbnailBase64 ?: JSONObject.NULL)
            put("lut_reference", preset.lutReference ?: JSONObject.NULL)
            put("step2_params", JSONObject().apply {
                put("global_intensity", preset.step2Params.globalIntensity.toDouble())
                put("luma_lock", preset.step2Params.lumaLock.toDouble())
                put("neutral_axis_lock", preset.step2Params.neutralAxisLock.toDouble())
                put("skin_tone_lock", preset.step2Params.skinToneLock.toDouble())
                put("extremes_rolloff", preset.step2Params.extremesRolloff.toDouble())
                put("spatial_3d", preset.step2Params.spatial3d.toDouble())
            })
            put("step3_params", JSONObject().apply {
                put("exposure", preset.step3Params.exposure.toDouble())
                put("contrast", preset.step3Params.contrast.toDouble())
                put("highlights", preset.step3Params.highlights.toDouble())
                put("shadows", preset.step3Params.shadows.toDouble())
                put("temperature", preset.step3Params.temperature.toDouble())
                put("tint", preset.step3Params.tint.toDouble())
                put("vibrance", preset.step3Params.vibrance.toDouble())
                put("saturation", preset.step3Params.saturation.toDouble())
                put("clarity", preset.step3Params.clarity.toDouble())
                put("sharpen", preset.step3Params.sharpen.toDouble())
                put("grain", preset.step3Params.grain.toDouble())
            })
            put("lightroom_params", JSONObject(LightroomSerializer.toJson(preset.lightroomParams)))
        }
        return root.toString(2)
    }

    private fun parseEditPresetFile(file: File): EditPreset? {
        return try {
            val root = JSONObject(file.readText())
            val id = root.optString("id").ifBlank { file.nameWithoutExtension }
            val name = root.optString("name", "Untitled")
            val createdAt = root.optLong("created_at", file.lastModified())
            val thumb = root.optString("thumbnail_base64").takeIf { it.isNotBlank() && it != "null" }
            val lutRef = root.optString("lut_reference").takeIf { it.isNotBlank() && it != "null" }

            val s2Obj = root.optJSONObject("step2_params")
            val s2 = if (s2Obj != null) {
                Step2Model(
                    globalIntensity = s2Obj.optDouble("global_intensity", 1.0).toFloat(),
                    lumaLock = s2Obj.optDouble("luma_lock", 0.0).toFloat(),
                    neutralAxisLock = s2Obj.optDouble("neutral_axis_lock", 0.0).toFloat(),
                    skinToneLock = s2Obj.optDouble("skin_tone_lock", 0.0).toFloat(),
                    extremesRolloff = s2Obj.optDouble("extremes_rolloff", 0.0).toFloat(),
                    spatial3d = s2Obj.optDouble("spatial_3d", 0.0).toFloat()
                )
            } else Step2Model()

            val s3Obj = root.optJSONObject("step3_params")
            val s3 = if (s3Obj != null) {
                Step3Model(
                    exposure = s3Obj.optDouble("exposure", 0.0).toFloat(),
                    contrast = s3Obj.optDouble("contrast", 0.0).toFloat(),
                    highlights = s3Obj.optDouble("highlights", 0.0).toFloat(),
                    shadows = s3Obj.optDouble("shadows", 0.0).toFloat(),
                    temperature = s3Obj.optDouble("temperature", 0.0).toFloat(),
                    tint = s3Obj.optDouble("tint", 0.0).toFloat(),
                    vibrance = s3Obj.optDouble("vibrance", 0.0).toFloat(),
                    saturation = s3Obj.optDouble("saturation", 0.0).toFloat(),
                    clarity = s3Obj.optDouble("clarity", 0.0).toFloat(),
                    sharpen = s3Obj.optDouble("sharpen", 0.0).toFloat(),
                    grain = s3Obj.optDouble("grain", 0.0).toFloat()
                )
            } else Step3Model()

            val lrObj = root.optJSONObject("lightroom_params")
            val lrParams = if (lrObj != null) {
                LightroomDeserializer.fromJson(lrObj.toString())
            } else LightroomDevelopModel()

            EditPreset(
                id = id,
                name = name,
                createdAt = createdAt,
                thumbnailBase64 = thumb,
                lutReference = lutRef,
                step2Params = s2,
                step3Params = s3,
                lightroomParams = lrParams,
                filePath = file.absolutePath
            )
        } catch (_: Exception) {
            null
        }
    }

    private fun resolvePresetFile(presetIdOrPath: String): File? {
        val direct = File(presetIdOrPath)
        if (direct.isFile) return direct
        val dir = presetsDir()
        val byName = File(dir, "$presetIdOrPath.szlpreset")
        if (byName.isFile) return byName
        val byJson = File(dir, "$presetIdOrPath.json")
        if (byJson.isFile) return byJson
        return dir.listFiles()?.firstOrNull { file ->
            file.isFile && (parseEditPresetFile(file)?.id == presetIdOrPath)
        }
    }

    private fun writeFileAtomically(target: File, content: String) {
        target.parentFile?.mkdirs()
        val tmp = File(target.parentFile, "${target.name}.tmp")
        tmp.writeText(content)
        if (!tmp.renameTo(target)) {
            tmp.copyTo(target, overwrite = true)
            tmp.delete()
        }
    }

    suspend fun saveEditingPresetBridge(preset: EditPreset): Result<String> = withContext(ioDispatcher) {
        suspendRunCatching {
            val target = File(presetsDir(), "${preset.id}.szlpreset")
            writeFileAtomically(target, serializeEditPreset(preset))
            target.absolutePath
        }
    }

    suspend fun listEditingPresetsBridge(): List<EditPreset> = withContext(ioDispatcher) {
        suspendRunCatching {
            val dir = presetsDir()
            dir.listFiles { f -> f.isFile && (f.extension == "szlpreset" || f.extension == "json") }
                ?.mapNotNull { parseEditPresetFile(it) }
                ?.sortedByDescending { it.createdAt }
                ?: emptyList()
        }.getOrDefault(emptyList())
    }

    suspend fun deleteEditingPresetBridge(presetIdOrPath: String): Boolean = withContext(ioDispatcher) {
        suspendRunCatching {
            resolvePresetFile(presetIdOrPath)?.delete() ?: false
        }.getOrDefault(false)
    }

    suspend fun duplicateEditingPresetBridge(presetIdOrPath: String, newName: String? = null): Boolean =
        withContext(ioDispatcher) {
            suspendRunCatching {
                val srcFile = resolvePresetFile(presetIdOrPath) ?: return@suspendRunCatching false
                val orig = parseEditPresetFile(srcFile) ?: return@suspendRunCatching false
                val copyId = UUID.randomUUID().toString()
                val copyPreset = orig.copy(
                    id = copyId,
                    name = newName?.takeIf { it.isNotBlank() } ?: "${orig.name} (Copy)",
                    createdAt = System.currentTimeMillis()
                )
                val target = File(presetsDir(), "$copyId.szlpreset")
                writeFileAtomically(target, serializeEditPreset(copyPreset))
                true
            }.getOrDefault(false)
        }

    suspend fun renameEditingPresetBridge(presetIdOrPath: String, newName: String): Boolean =
        withContext(ioDispatcher) {
            suspendRunCatching {
                val file = resolvePresetFile(presetIdOrPath) ?: return@suspendRunCatching false
                val orig = parseEditPresetFile(file) ?: return@suspendRunCatching false
                val updated = orig.copy(name = newName.trim().ifBlank { orig.name })
                writeFileAtomically(file, serializeEditPreset(updated))
                true
            }.getOrDefault(false)
        }

    suspend fun exportEditingPresetBridge(presetIdOrPath: String, exportPath: String): String? =
        withContext(ioDispatcher) {
            suspendRunCatching {
                val file = resolvePresetFile(presetIdOrPath) ?: return@suspendRunCatching null
                val target = File(exportPath)
                writeFileAtomically(target, file.readText())
                target.absolutePath
            }.getOrNull()
        }

    suspend fun importEditingPresetBridge(importPath: String): Boolean = withContext(ioDispatcher) {
        suspendRunCatching {
            val src = File(importPath)
            if (!src.isFile) return@suspendRunCatching false
            val parsed = parseEditPresetFile(src) ?: return@suspendRunCatching false
            val newId = UUID.randomUUID().toString()
            val imported = parsed.copy(id = newId, createdAt = System.currentTimeMillis())
            val target = File(presetsDir(), "$newId.szlpreset")
            writeFileAtomically(target, serializeEditPreset(imported))
            true
        }.getOrDefault(false)
    }

    suspend fun clearCaches(): Boolean = withContext(computeDispatcher) {
        suspendRunCatching {
            engine().export.clearCaches()
            true
        }.getOrDefault(false)
    }

    fun createShareIntent(filePath: String, mimeType: String = "*/*"): Intent {
        val file = File(filePath)
        val contentUri: Uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        return Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, contentUri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    private fun LightroomDevelopModel.toEditorColorInput(): EditorColorInput =
        EditorColorInput(
            isBasicEnabled = isBasicEnabled,
            isToneCurveEnabled = isToneCurveEnabled,
            isColorMixerEnabled = isColorMixerEnabled,
            isColorGradingEnabled = isColorGradingEnabled,
            isCalibrationEnabled = isCalibrationEnabled,
            basic = BasicSettings(
                exposure = basic.exposure,
                contrast = basic.contrast,
                highlights = basic.highlights,
                shadows = basic.shadows,
                whites = basic.whites,
                blacks = basic.blacks,
                temp = basic.temp,
                tint = basic.tint,
                vibrance = basic.vibrance,
                saturation = basic.saturation,
                texture = basic.texture,
                clarity = basic.clarity,
                dehaze = basic.dehaze
            ),
            toneCurve = ToneCurveSettings(
                mode = toneCurve.mode,
                shadowSplit = toneCurve.shadowSplit,
                midtoneSplit = toneCurve.midtoneSplit,
                highlightSplit = toneCurve.highlightSplit,
                shadows = toneCurve.shadows,
                darks = toneCurve.darks,
                lights = toneCurve.lights,
                highlights = toneCurve.highlights,
                rgbPoints = toneCurve.rgbPoints.map { Point2D(it.first, it.second) },
                redPoints = toneCurve.redPoints.map { Point2D(it.first, it.second) },
                greenPoints = toneCurve.greenPoints.map { Point2D(it.first, it.second) },
                bluePoints = toneCurve.bluePoints.map { Point2D(it.first, it.second) }
            ),
            colorMixer = ColorMixerSettings(
                mode = colorMixer.mode,
                hueRed = colorMixer.hueRed, satRed = colorMixer.satRed, lumRed = colorMixer.lumRed,
                hueOrange = colorMixer.hueOrange, satOrange = colorMixer.satOrange, lumOrange = colorMixer.lumOrange,
                hueYellow = colorMixer.hueYellow, satYellow = colorMixer.satYellow, lumYellow = colorMixer.lumYellow,
                hueGreen = colorMixer.hueGreen, satGreen = colorMixer.satGreen, lumGreen = colorMixer.lumGreen,
                hueAqua = colorMixer.hueAqua, satAqua = colorMixer.satAqua, lumAqua = colorMixer.lumAqua,
                hueBlue = colorMixer.hueBlue, satBlue = colorMixer.satBlue, lumBlue = colorMixer.lumBlue,
                huePurple = colorMixer.huePurple, satPurple = colorMixer.satPurple, lumPurple = colorMixer.lumPurple,
                hueMagenta = colorMixer.hueMagenta, satMagenta = colorMixer.satMagenta, lumMagenta = colorMixer.lumMagenta,
                pointActive = colorMixer.pointActive,
                pointTargetR = colorMixer.pointTargetR,
                pointTargetG = colorMixer.pointTargetG,
                pointTargetB = colorMixer.pointTargetB,
                pointRange = colorMixer.pointRange,
                pointHueShift = colorMixer.pointHueShift,
                pointSatShift = colorMixer.pointSatShift,
                pointLumShift = colorMixer.pointLumShift
            ),
            colorGrading = ColorGradingSettings(
                shadowHue = colorGrading.shadowHue, shadowSat = colorGrading.shadowSat, shadowLum = colorGrading.shadowLum,
                midtoneHue = colorGrading.midtoneHue, midtoneSat = colorGrading.midtoneSat, midtoneLum = colorGrading.midtoneLum,
                highlightHue = colorGrading.highlightHue, highlightSat = colorGrading.highlightSat, highlightLum = colorGrading.highlightLum,
                globalHue = colorGrading.globalHue, globalSat = colorGrading.globalSat, globalLum = colorGrading.globalLum,
                balance = colorGrading.balance, blending = colorGrading.blending
            ),
            calibration = CalibrationSettings(
                shadowTint = calibration.shadowTint,
                redHue = calibration.redHue, redSat = calibration.redSat,
                greenHue = calibration.greenHue, greenSat = calibration.greenSat,
                blueHue = calibration.blueHue, blueSat = calibration.blueSat
            )
        )

    private fun buildSpatialInput(
        lr: LightroomDevelopModel?,
        crop: CropRegion?
    ): SpatialPipelineInput? {
        if (lr == null && (crop == null || !crop.hasCrop)) return null
        val m = lr ?: LightroomDevelopModel()
        val c = crop ?: CropRegion()
        return SpatialPipelineInput(
            isBasicEnabled = m.isBasicEnabled,
            isDetailEnabled = m.isDetailEnabled,
            isLensCorrectionsEnabled = m.isLensCorrectionsEnabled,
            isTransformEnabled = m.isTransformEnabled,
            isLensBlurEnabled = m.isLensBlurEnabled,
            isEffectsEnabled = m.isEffectsEnabled,
            basic = BasicSettings(
                texture = m.basic.texture,
                clarity = m.basic.clarity,
                dehaze = m.basic.dehaze
            ),
            detail = DetailSettings(
                sharpenAmount = m.detail.sharpenAmount,
                sharpenRadius = m.detail.sharpenRadius,
                sharpenDetail = m.detail.sharpenDetail,
                sharpenMasking = m.detail.sharpenMasking,
                nrLuminance = m.detail.nrLuminance,
                nrLumDetail = m.detail.nrLumDetail,
                nrColor = m.detail.nrColor
            ),
            lensCorrections = LensCorrectionsSettings(
                distortion = m.lensCorrections.distortion,
                removeCa = m.lensCorrections.removeCa,
                caRedCyan = m.lensCorrections.caRedCyan,
                caBlueYellow = m.lensCorrections.caBlueYellow,
                vignetteAmount = m.lensCorrections.vignetteAmount,
                vignetteMidpoint = m.lensCorrections.vignetteMidpoint
            ),
            transform = TransformSettings(
                vertical = m.transform.vertical,
                horizontal = m.transform.horizontal,
                rotate = m.transform.rotate,
                aspect = m.transform.aspect,
                scale = m.transform.scale,
                offsetX = m.transform.offsetX,
                offsetY = m.transform.offsetY
            ),
            lensBlur = LensBlurSettings(
                enabled = m.lensBlur.enabled,
                blurAmount = m.lensBlur.blurAmount,
                bokehStyle = m.lensBlur.bokehStyle,
                bokehBoost = m.lensBlur.bokehBoost,
                focalRange = m.lensBlur.focalRange
            ),
            effects = EffectsSettings(
                vignetteAmount = m.effects.vignetteAmount,
                vignetteMidpoint = m.effects.vignetteMidpoint,
                vignetteRoundness = m.effects.vignetteRoundness,
                vignetteFeather = m.effects.vignetteFeather,
                vignetteHighlights = m.effects.vignetteHighlights,
                grainAmount = m.effects.grainAmount,
                grainSize = m.effects.grainSize,
                grainRoughness = m.effects.grainRoughness
            ),
            crop = CropSettings(
                left = c.left,
                top = c.top,
                right = c.right,
                bottom = c.bottom,
                angle = c.angle,
                flipHorizontal = c.flipHorizontal
            )
        )
    }

    private fun describeZoneName(meanLab: FloatArray?): String {
        if (meanLab == null || meanLab.size < 3) return "Zone"
        val l = meanLab[0]
        val c = sqrt(meanLab[1] * meanLab[1] + meanLab[2] * meanLab[2])
        val tone = when {
            l < 0.35f -> "Shadows"
            l < 0.70f -> "Midtones"
            else -> "Highlights"
        }
        return if (c < 0.03f) "$tone Neutral" else "$tone ${describeHue(meanLab)}"
    }

    private fun describeHue(meanLab: FloatArray): String {
        val c = sqrt(meanLab[1] * meanLab[1] + meanLab[2] * meanLab[2])
        if (c < 0.025f) return "Neutral"
        var deg = Math.toDegrees(kotlin.math.atan2(meanLab[2].toDouble(), meanLab[1].toDouble())).toFloat()
        if (deg < 0f) deg += 360f
        return when {
            deg < 25f || deg >= 340f -> "Magenta-Red"
            deg < 55f -> "Red-Orange"
            deg < 90f -> "Amber-Gold"
            deg < 135f -> "Yellow-Green"
            deg < 175f -> "Green"
            deg < 220f -> "Cyan-Teal"
            deg < 275f -> "Blue"
            else -> "Violet"
        }
    }
}
