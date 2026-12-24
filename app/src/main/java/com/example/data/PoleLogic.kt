package com.example.data

import com.example.model.ScannedFolder
import com.example.model.ScannedPhoto
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Pure Kotlin equivalents of the FTTH v5 matching, normalization, merged-box sizing,
 * and ID parsing helpers.
 */
object PoleLogic {
    const val PX_TO_PT = 0.75
    const val EMU_PER_PX = 9525L // 96 DPI: 914400 EMU/inch / 96 px/inch
    const val DEFAULT_PAD_PX = 6
    val SUPPORTED_EXTENSIONS = setOf("jpg", "jpeg", "png", "webp")

    private val SPLIT_REGEX = Regex("[\\s,;]+")
    private val UNSAFE_CHARS_REGEX = Regex("[^A-Za-z0-9_-]")
    private val NON_ALNUM_REGEX = Regex("[^A-Za-z0-9]")

    /** Matches Python `norm_id(text)`: removes non-alphanumerics and lowercases. */
    fun normId(text: String?): String =
        (text ?: "").replace(NON_ALNUM_REGEX, "").lowercase()

    fun parseManualIds(raw: String): List<String> {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return emptyList()
        val result = LinkedHashSet<String>()
        for (part in trimmed.split(SPLIT_REGEX)) {
            val value = part.trim()
            if (value.isNotEmpty()) {
                result.add(value)
            }
        }
        return result.toList()
    }

    /**
     * Legacy folder match helper kept for compatibility/tests.
     */
    fun findFolderMatch(folders: List<ScannedFolder>, idTiang: String): ScannedFolder? {
        val normalizedTarget = normId(idTiang)
        if (normalizedTarget.isEmpty()) return null
        return folders.firstOrNull { normId(it.name) == normalizedTarget }
            ?: folders.firstOrNull { normId(it.name).contains(normalizedTarget) }
    }

    /**
     * FTTH v5 indexed matcher: checks EVERY indexed image across the entire root tree.
     * A photo matches an asset ID if `normId(id)` appears in EITHER `parentNorm` OR `stemNorm`,
     * and its filename contains one of the category keywords.
     *
     * Prefers photos whose parent folder matches more strictly, and whose keyword matches as
     * a distinct token (preventing ambiguous collisions across categories 1-4), then newest mtime.
     */
    fun chooseBestIndexedPhoto(
        photoIndex: List<ScannedPhoto>,
        idTiang: String,
        keywords: List<String>,
        excludeUris: Set<String> = emptySet(),
    ): ScannedPhoto? {
        val target = normId(idTiang)
        if (target.isEmpty()) return null
        val normalizedKeywords = keywords.map { it.trim().lowercase() }.filter { it.isNotEmpty() }
        if (normalizedKeywords.isEmpty()) return null

        val candidates = photoIndex.filter { photo ->
            if (photo.ext.lowercase() !in SUPPORTED_EXTENSIONS) return@filter false
            if (photo.documentUri.toString() in excludeUris) return@filter false
            val matchesId = photo.parentNorm.contains(target) || photo.stemNorm.contains(target)
            if (!matchesId) return@filter false
            normalizedKeywords.any { kw -> photo.stemLower.contains(kw) }
        }
        if (candidates.isEmpty()) return null

        return candidates.maxWithOrNull(
            compareBy<ScannedPhoto>(
                { if (it.parentNorm == target) 2 else if (it.parentNorm.contains(target)) 1 else 0 },
                { scoreKeywordMatch(it.stemLower, normalizedKeywords) },
                { it.lastModified },
            )
        )
    }

    private fun scoreKeywordMatch(stemLower: String, keywords: List<String>): Int {
        val tokens = stemLower.split(Regex("[^a-z0-9]+")).filter { it.isNotEmpty() }
        var best = 0
        for (kw in keywords) {
            val kwNormalized = kw.replace(Regex("[_\\-]+"), " ").trim()
            if (stemLower == kw || stemLower.replace(Regex("[_\\-]+"), " ").trim() == kwNormalized) {
                best = max(best, 3)
            } else if (kwNormalized in tokens || tokens.contains(kw)) {
                best = max(best, 2)
            } else if (stemLower.contains(kw)) {
                best = max(best, 1)
            }
        }
        return best
    }

    fun chooseBestPhoto(photos: List<ScannedPhoto>, keywords: List<String>): ScannedPhoto? {
        val normalizedKeywords = keywords.map { it.trim().lowercase() }.filter { it.isNotEmpty() }
        if (normalizedKeywords.isEmpty()) return null
        return photos
            .asSequence()
            .filter { it.ext.lowercase() in SUPPORTED_EXTENSIONS }
            .filter { photo -> normalizedKeywords.any { kw -> photo.stemLower.contains(kw) } }
            .maxByOrNull { it.lastModified }
    }

    /**
     * Exact Excel pixel conversion from Python `get_merged_box_px`:
     * - Column width chars -> px: `max(1.0, wChar * 7.0 + 5.0)`
     * - Row height pt -> px: `hPt * (96.0 / 72.0)`
     */
    fun colWidthCharsToPx(widthChars: Double): Double =
        max(1.0, widthChars * 7.0 + 5.0)

    fun rowHeightPtToPx(heightPt: Double): Double =
        max(1.0, heightPt * (96.0 / 72.0))

    fun computeTargetMaxPx(
        rowHeightPt: Double,
        colWidthChars: Double,
        padPx: Int = DEFAULT_PAD_PX,
        dpiScale: Double = 1.0,
    ): Pair<Int, Int> {
        val totalW = colWidthCharsToPx(colWidthChars)
        val totalH = rowHeightPtToPx(rowHeightPt)
        val boxW = max(1, ((totalW - padPx * 2) * dpiScale).roundToInt())
        val boxH = max(1, ((totalH - padPx * 2) * dpiScale).roundToInt())
        return boxW to boxH
    }

    /**
     * Fits (srcW, srcH) proportionally inside (maxW, maxH) without upscaling
     * (mirrors `ratio = min(1.0, box_w / im.width, box_h / im.height)`).
     */
    fun fitInside(srcW: Int, srcH: Int, maxW: Int, maxH: Int): Pair<Int, Int> {
        if (srcW <= 0 || srcH <= 0) return max(1, maxW) to max(1, maxH)
        if (srcW <= maxW && srcH <= maxH) return srcW to srcH
        val scale = min(maxW.toDouble() / srcW.toDouble(), maxH.toDouble() / srcH.toDouble())
        val outW = max(1, (srcW * scale).toInt())
        val outH = max(1, (srcH * scale).toInt())
        return outW to outH
    }

    /**
     * Exact header category mapping from Python `detect_column_groups`.
     */
    fun categoryForHeader(rawValue: String): String? {
        val value = rawValue.trim().lowercase()
        if (value.isEmpty()) return null
        return when {
            listOf("aksesoris", "asesoris", "port", "splitter", "panel", "dalam").any { it in value } -> "aksesoris"
            listOf("pondasi", "fondasi", "pedestal", "klem", "mounting").any { it in value } -> "pondasi"
            listOf("full", "keseluruhan", "luar", "lokasi").any { it in value } -> "full"
            listOf("label", "qr").any { it in value } -> "label"
            else -> null
        }
    }

    /**
     * Computes exact centered pixel offset inside a merged/single cell box so all 4
     * photos (Aksesoris, Label, Pondasi, Full) align identically inside Excel cells.
     */
    fun computeCenteredOffsetPx(
        boxTotalPx: Double,
        displaySizePx: Int,
        padPx: Int = DEFAULT_PAD_PX,
    ): Int {
        val centered = ((boxTotalPx - displaySizePx) / 2.0).roundToInt()
        return max(padPx.coerceAtMost(max(0, (boxTotalPx - displaySizePx).roundToInt())), centered)
    }

    fun sanitizeFileToken(raw: String): String =
        raw.replace(UNSAFE_CHARS_REGEX, "_")

    fun pxToEmu(px: Int): Long = px.toLong() * EMU_PER_PX

    fun columnLetterToIndex(columnLetter: String): Int {
        var result = 0
        for (ch in columnLetter.trim().uppercase()) {
            if (ch !in 'A'..'Z') return -1
            result = result * 26 + (ch - 'A' + 1)
        }
        return result - 1
    }

    fun indexToColumnLetter(index: Int): String {
        var n = index + 1
        val sb = StringBuilder()
        while (n > 0) {
            val rem = (n - 1) % 26
            sb.append(('A' + rem))
            n = (n - 1) / 26
        }
        return sb.reverse().toString()
    }

    fun formatBytes(bytes: Long): String {
        if (bytes < 1024L) return "$bytes B"
        val kb = bytes / 1024.0
        if (kb < 1024.0) return String.format("%.1f KB", kb)
        val mb = kb / 1024.0
        return String.format("%.2f MB", mb)
    }

    fun isValidColumnLetter(raw: String): Boolean {
        val t = raw.trim().uppercase()
        return t.isNotEmpty() && t.length <= 3 && t.all { it in 'A'..'Z' }
    }
}
