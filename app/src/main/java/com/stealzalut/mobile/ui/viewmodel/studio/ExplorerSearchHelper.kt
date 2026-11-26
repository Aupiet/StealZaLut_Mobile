package com.stealzalut.mobile.ui.viewmodel.studio

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

enum class ExplorerSourceMode {
    CATALOG,
    UNSPLASH
}

/**
 * 3 clear Explorer harmony / color-filter modes matching Figma V2 (`15:127`).
 */
enum class ExplorerHarmonyFilter {
    PHOTO_A,
    COMPLEMENTARY,
    ALL
}

/**
 * Quick mood/lighting keyword chips that merge cleanly into the Unsplash search query.
 */
enum class ExplorerMoodChip(val keyword: String) {
    NIGHT("night"),
    CINEMA("cinematic"),
    GOLDEN_HOUR("golden hour"),
    PORTRAIT("portrait"),
    FILM("analog film"),
    URBAN("urban street"),
    NATURE("nature landscape")
}

/**
 * Native Unsplash `&orientation=` filter options.
 */
enum class ExplorerOrientation(val apiValue: String) {
    PORTRAIT("portrait"),
    LANDSCAPE("landscape"),
    SQUARISH("squarish")
}

/**
 * Normalized search tuple for deduplicating identical Explorer queries.
 */
data class ExplorerSearchKey(
    val query: String,
    val color: String?,
    val orientation: String?
) {
    companion object {
        fun of(query: String, color: String?, orientation: String?): ExplorerSearchKey =
            ExplorerSearchKey(
                query = query.trim().lowercase(),
                color = color?.trim()?.lowercase()?.takeIf { it.isNotEmpty() },
                orientation = orientation?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }
            )
    }
}

/**
 * Checks whether [chip]'s keyword is already present in [query] (case-insensitive).
 */
fun isMoodActiveInQuery(query: String, chip: ExplorerMoodChip): Boolean {
    val pattern = Regex("(?i)(?:^|\\s)" + Regex.escape(chip.keyword) + "(?:$|\\s)")
    return pattern.containsMatchIn(query.trim())
}

/**
 * Toggles [chip]'s keyword inside [query] without duplicating tokens or leaving messy spaces.
 */
fun toggleMoodInQuery(query: String, chip: ExplorerMoodChip): String {
    val trimmed = query.trim()
    val kw = chip.keyword
    return if (isMoodActiveInQuery(trimmed, chip)) {
        val removePattern = Regex("(?i)(?:^|\\s)" + Regex.escape(kw) + "(?=\\s|$)")
        removePattern.replace(trimmed, " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    } else {
        if (trimmed.isEmpty()) kw else "$trimmed $kw"
    }
}

/**
 * Debounces interactive Explorer changes (`350ms`) while allowing immediate explicit submissions
 * and skipping redundant queries identical to the last successful search.
 */
class ExplorerSearchDebouncer(
    private val debounceMs: Long = 350L,
    private val delayFn: suspend (Long) -> Unit = { ms -> delay(ms) }
) {
    private var pendingJob: Job? = null
    private var lastSuccessfulKey: ExplorerSearchKey? = null

    fun schedule(
        scope: CoroutineScope,
        key: ExplorerSearchKey,
        immediate: Boolean,
        hasExistingResults: Boolean,
        onExecute: suspend (ExplorerSearchKey) -> Boolean
    ) {
        pendingJob?.cancel()
        if (key == lastSuccessfulKey && hasExistingResults) {
            return
        }
        pendingJob = scope.launch {
            if (!immediate && debounceMs > 0L) {
                delayFn(debounceMs)
            }
            val succeeded = onExecute(key)
            if (succeeded) {
                lastSuccessfulKey = key
            }
        }
    }

    fun reset() {
        pendingJob?.cancel()
        pendingJob = null
        lastSuccessfulKey = null
    }
}
