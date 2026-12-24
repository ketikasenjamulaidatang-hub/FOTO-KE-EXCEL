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
    val SUPPORTED_EXTENSIONS = setOf("jpg", "jpeg", "png", "webp", "heic", "heif", "jfif", "bmp")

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

    fun findFolderMatch(folders: List<ScannedFolder>, idTiang: String): ScannedFolder? {
        val normalizedTarget = normId(idTiang)
        if (normalizedTarget.isEmpty()) return null
        return folders.firstOrNull { normId(it.name) == normalizedTarget }
            ?: folders.firstOrNull { normId(it.name).contains(normalizedTarget) }
    }

    /**
     * FTTH v5 indexed matcher (upgraded for nested folders & fast real-world batches):
     * - `parentNorm` holds the FULL normalized relative path from the root folder
     *   (e.g. `blaw1060001aksesoris`), so nested subfolders like `BLA-W1-060001/Aksesoris/IMG_1.jpg`
     *   still match ID `BLA_W1_060001`!
     * - Checks keywords against `stemLower` AND inner subfolder names (everything inside `parentName`
     *   after the root segment).
     * - Prefers exact folder match > token keyword match > substring match > newest mtime.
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

        val candidates = ArrayList<ScannedPhoto>()
        for (photo in photoIndex) {
            if (photo.ext.lowercase() !in SUPPORTED_EXTENSIONS) continue
            if (photo.documentUri.toString() in excludeUris) continue
            val matchesId = photo.parentNorm.contains(target) || photo.stemNorm.contains(target)
            if (!matchesId) continue

            val parentLower = photo.parentName.lowercase()
            val parentSegmentsLower = parentLower.split('/')
            val matchesKeyword = normalizedKeywords.any { kw ->
                photo.stemLower.contains(kw) ||
                    parentSegmentsLower.any { seg ->
                        seg.isNotEmpty() && normId(seg) != target && seg.contains(kw)
                    }
            }
            if (matchesKeyword) {
                candidates.add(photo)
            }
        }
        if (candidates.isEmpty()) return null

        return candidates.maxWithOrNull(
            compareBy<ScannedPhoto>(
                {
                    val firstSegNorm = normId(it.parentName.substringBefore('/'))
                    val lastSegNorm = normId(it.parentName.substringAfterLast('/'))
                    when {
                        lastSegNorm == target || firstSegNorm == target -> 2
                        it.parentNorm.contains(target) -> 1
                        else -> 0
                    }
                },
                { scoreKeywordMatch(it.stemLower, it.parentName.lowercase(), normalizedKeywords) },
                { it.lastModified },
            )
        )
    }

    /** Returns photos belonging to the normalized ID (used for helpful diagnostic logs when keywords miss). */
    fun photosForId(photoIndex: List<ScannedPhoto>, idTiang: String): List<ScannedPhoto> {
        val target = normId(idTiang)
        if (target.isEmpty()) return emptyList()
        return photoIndex.filter { it.parentNorm.contains(target) || it.stemNorm.contains(target) }
    }

    private fun scoreKeywordMatch(stemLower: String, parentLower: String, keywords: List<String>): Int {
        val tokens = stemLower.split(Regex("[^a-z0-9]+")).filter { it.isNotEmpty() }
        var best = 0
        for (kw in keywords) {
            val kwNormalized = kw.replace(Regex("[_\\-]+"), " ").trim()
            if (stemLower == kw || stemLower.replace(Regex("[_\\-]+"), " ").trim() == kwNormalized) {
                best = max(best, 4)
            } else if (kwNormalized in tokens || tokens.contains(kw)) {
                best = max(best, 3)
            } else if (stemLower.contains(kw)) {
                best = max(best, 2)
            } else if (parentLower.contains(kw)) {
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

    fun fitInside(srcW: Int, srcH: Int, maxW: Int, maxH: Int): Pair<Int, Int> {
        if (srcW <= 0 || srcH <= 0) return max(1, maxW) to max(1, maxH)
        if (srcW <= maxW && srcH <= maxH) return srcW to srcH
        val scale = min(maxW.toDouble() / srcW.toDouble(), maxH.toDouble() / srcH.toDouble())
        val outW = max(1, (srcW * scale).toInt())
        val outH = max(1, (srcH * scale).toInt())
        return outW to outH
    }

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
