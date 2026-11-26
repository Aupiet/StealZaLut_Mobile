package com.stealzalut.mobile.data.index

import android.content.Context
import android.graphics.Color
import com.stealzalut.engine.analysis.OklchColor
import com.stealzalut.engine.color.ColorSpace
import com.stealzalut.mobile.core.storage.AtomicJsonFile
import com.stealzalut.mobile.data.model.ColorimetryPreset
import com.stealzalut.mobile.domain.IndexedLocalLook
import com.stealzalut.mobile.domain.LocalLutIndex
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Offline OKLCH index over local [ColorimetryPreset] items and exported `.cube` files.
 */
class JsonLocalLutIndex(
    private val context: Context,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) : LocalLutIndex {

    private val mutex = Mutex()
    private val indexFile: File
        get() = File(context.filesDir, "local_lut_index.json")

    override suspend fun indexPresets(presets: List<ColorimetryPreset>) = withContext(ioDispatcher) {
        mutex.withLock {
            val entries = presets.map { preset ->
                val oklchList = preset.paletteHexes.mapNotNull { hex -> parseHexToOklch(hex) }
                IndexedLocalLook(
                    id = preset.id,
                    name = preset.name,
                    paletteOklch = oklchList,
                    dominantHex = preset.paletteHexes.firstOrNull() ?: "#FFB300",
                    referenceImagePath = preset.referenceImagePath,
                    cubeFilePath = preset.cubeFilePath,
                    methodKey = preset.method.key,
                    matchScorePercent = 100,
                    thumbnailPath = preset.thumbnailPath,
                    paletteHexes = preset.paletteHexes
                )
            }
            writeIndex(entries)
        }
    }

    override suspend fun getAllIndexed(): List<IndexedLocalLook> = withContext(ioDispatcher) {
        mutex.withLock {
            readIndex()
        }
    }

    override suspend fun searchByColors(
        targetColors: List<OklchColor>,
        query: String
    ): List<IndexedLocalLook> = withContext(ioDispatcher) {
        val entries = mutex.withLock { readIndex() }
        val trimmedQuery = query.trim().lowercase()
        val filtered = if (trimmedQuery.isBlank()) {
            entries
        } else {
            val byName = entries.filter { it.name.lowercase().contains(trimmedQuery) }
            byName.ifEmpty { entries }
        }

        if (targetColors.isEmpty()) return@withContext filtered

        filtered.map { look ->
            val score = computePaletteMatchScore(targetColors, look.paletteOklch)
            look.copy(matchScorePercent = score)
        }.sortedByDescending { it.matchScorePercent }
    }

    internal fun computePaletteMatchScore(
        target: List<OklchColor>,
        candidate: List<OklchColor>
    ): Int {
        if (target.isEmpty() || candidate.isEmpty()) return 60
        var weightedSim = 0.0
        var totalWeight = 0.0
        for (t in target) {
            val w = t.weight.coerceAtLeast(0.05f).toDouble()
            var minDist = Double.POSITIVE_INFINITY
            val tLab = oklchToLab(t)
            for (c in candidate) {
                val cLab = oklchToLab(c)
                val dl = tLab[0] - cLab[0]
                val da = tLab[1] - cLab[1]
                val db = tLab[2] - cLab[2]
                val dist = sqrt((dl * dl + da * da + db * db).toDouble())
                if (dist < minDist) minDist = dist
            }
            val sim = exp(-minDist * 4.2)
            weightedSim += w * sim
            totalWeight += w
        }
        val avgSim = if (totalWeight > 0.0) weightedSim / totalWeight else 0.5
        return (45.0 + avgSim * 54.0).roundToInt().coerceIn(40, 99)
    }

    private fun oklchToLab(color: OklchColor): FloatArray {
        val rad = Math.toRadians(color.h.toDouble())
        return floatArrayOf(
            color.l,
            (color.c * cos(rad)).toFloat(),
            (color.c * sin(rad)).toFloat()
        )
    }

    internal fun parseHexToOklch(hex: String): OklchColor? {
        return try {
            val clean = if (hex.startsWith("#")) hex else "#$hex"
            val argb = Color.parseColor(clean)
            val r = Color.red(argb) / 255.0f
            val g = Color.green(argb) / 255.0f
            val b = Color.blue(argb) / 255.0f
            val lab = FloatArray(3)
            val lch = FloatArray(3)
            ColorSpace.srgbToOklab(r, g, b, lab, 0)
            ColorSpace.oklabToOklch(lab[0], lab[1], lab[2], lch, 0)
            OklchColor(
                l = lch[0],
                c = lch[1],
                h = lch[2],
                weight = 0.2f,
                hex = clean
            )
        } catch (_: Throwable) {
            null
        }
    }

    private fun readIndex(): List<IndexedLocalLook> {
        if (!indexFile.exists()) return emptyList()
        return try {
            val arr = JSONArray(AtomicJsonFile.readText(indexFile))
            val out = ArrayList<IndexedLocalLook>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val paletteArr = obj.optJSONArray("paletteOklch")
                val palette = mutableListOf<OklchColor>()
                if (paletteArr != null) {
                    for (j in 0 until paletteArr.length()) {
                        val p = paletteArr.optJSONObject(j) ?: continue
                        palette.add(
                            OklchColor(
                                l = p.optDouble("l", 0.5).toFloat(),
                                c = p.optDouble("c", 0.05).toFloat(),
                                h = p.optDouble("h", 0.0).toFloat(),
                                weight = p.optDouble("w", 0.2).toFloat(),
                                hex = p.optString("hex", "#FFB300")
                            )
                        )
                    }
                }
                val hexArr = obj.optJSONArray("paletteHexes")
                val hexes = mutableListOf<String>()
                if (hexArr != null) {
                    for (j in 0 until hexArr.length()) {
                        val h = hexArr.optString(j)
                        if (h.isNotBlank()) hexes.add(h)
                    }
                }
                out.add(
                    IndexedLocalLook(
                        id = obj.optString("id"),
                        name = obj.optString("name", "Preset"),
                        paletteOklch = palette,
                        dominantHex = obj.optString("dominantHex", "#FFB300"),
                        referenceImagePath = obj.optString("referenceImagePath").takeIf { it.isNotBlank() },
                        cubeFilePath = obj.optString("cubeFilePath").takeIf { it.isNotBlank() },
                        methodKey = obj.optString("methodKey", "hm-mkl-hm"),
                        thumbnailPath = obj.optString("thumbnailPath").takeIf { it.isNotBlank() },
                        paletteHexes = hexes
                    )
                )
            }
            out
        } catch (err: Exception) {
            AtomicJsonFile.quarantineCorrupt(indexFile, err)
            emptyList()
        }
    }

    private fun writeIndex(entries: List<IndexedLocalLook>) {
        val arr = JSONArray()
        for (entry in entries) {
            val paletteArr = JSONArray()
            for (swatch in entry.paletteOklch) {
                paletteArr.put(
                    JSONObject().apply {
                        put("l", swatch.l.toDouble())
                        put("c", swatch.c.toDouble())
                        put("h", swatch.h.toDouble())
                        put("w", swatch.weight.toDouble())
                        put("hex", swatch.hex)
                    }
                )
            }
            arr.put(
                JSONObject().apply {
                    put("id", entry.id)
                    put("name", entry.name)
                    put("dominantHex", entry.dominantHex)
                    put("referenceImagePath", entry.referenceImagePath ?: "")
                    put("cubeFilePath", entry.cubeFilePath ?: "")
                    put("methodKey", entry.methodKey)
                    put("thumbnailPath", entry.thumbnailPath ?: "")
                    put("paletteHexes", JSONArray(entry.paletteHexes))
                    put("paletteOklch", paletteArr)
                }
            )
        }
        AtomicJsonFile.writeText(indexFile, arr.toString(2))
    }
}
