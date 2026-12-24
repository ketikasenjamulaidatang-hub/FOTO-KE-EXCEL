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

            val parentSegmentsLower = photo.parentName.lowercase().split('/')
            val exactSegMatch = parentSegmentsLower.any { normId(it) == target }
            val matchesId = exactSegMatch ||
                matchesIdBoundary(photo.parentName, target) ||
                matchesIdBoundary(photo.stem, target)
            if (!matchesId) continue

            val matchesKeyword = normalizedKeywords.any { kw ->
                keywordMatchesText(photo.stemLower, kw) ||
                    parentSegmentsLower.any { seg ->
                        seg.isNotEmpty() && normId(seg) != target && keywordMatchesText(seg, kw)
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
                    val segs = it.parentName.split('/')
                    when {
                        segs.any { seg -> normId(seg) == target } -> 3
                        matchesIdBoundary(it.parentName, target) -> 2
                        matchesIdBoundary(it.stem, target) -> 1
                        else -> 0
                    }
                },
                { scoreKeywordMatch(it.stemLower, it.parentName.lowercase(), normalizedKeywords) },
                { it.lastModified },
            )
        )
    }

    /** Returns photos belonging to the normalized ID (boundary-safe so ODC `001` skips ODP `001-L1..L4`). */
    fun photosForId(photoIndex: List<ScannedPhoto>, idTiang: String): List<ScannedPhoto> {
        val target = normId(idTiang)
        if (target.isEmpty()) return emptyList()
        return photoIndex.filter { photo ->
            photo.parentName.split('/').any { normId(it) == target } ||
                matchesIdBoundary(photo.parentName, target) ||
                matchesIdBoundary(photo.stem, target)
        }
    }

    /**
     * Boundary-safe O(n) normalized ID match:
     * - Matches `WI-RBG-CJ.KNM-001` against `WI-RBG-CJ.KNM-001`, `WI-RBG-CJ.KNM-001_terbuka.jpg`,
     *   or `WI-RBG-CJ.KNM-001/ODC TERBUKA.jpg`.
     * - Rejects child ODP suffixes like `WI-RBG-CJ.KNM-001-L1`..`L4` when searching for ODC `001`.
     * - Rejects extra glued digits/letters like `BLA-W1-0700012`.
     */
    fun matchesIdBoundary(rawText: String, targetNorm: String): Boolean {
        if (rawText.isEmpty() || targetNorm.isEmpty()) return false
        val len = rawText.length
        val tLen = targetNorm.length
        var start = 0
        while (start < len) {
            val ch = rawText[start]
            if (!ch.isLetterOrDigit() || ch.lowercaseChar() != targetNorm[0]) {
                start++
                continue
            }
            // Must begin at a token boundary
            if (start > 0 && rawText[start - 1].isLetterOrDigit()) {
                start++
                continue
            }
            var j = start
            var k = 0
            while (j < len && k < tLen) {
                val c = rawText[j]
                if (c.isLetterOrDigit()) {
                    if (c.lowercaseChar() != targetNorm[k]) break
                    k++
                    j++
                } else if (k > 0) {
                    j++
                } else {
                    break
                }
            }
            if (k == tLen) {
                if (j >= len) return true
                val next = rawText[j]
                if (next.isLetterOrDigit()) {
                    // Glued alphanumeric suffix (e.g., 001L1 or 0700012) -> reject
                    start++
                    continue
                }
                // Separator found: peek at next token to guard against child ODP `-L1`..`-L99`
                var p = j
                while (p < len && !rawText[p].isLetterOrDigit()) p++
                if (p >= len) return true
                var tokenEnd = p
                while (tokenEnd < len && rawText[tokenEnd].isLetterOrDigit()) tokenEnd++
                val nextToken = rawText.substring(p, tokenEnd).lowercase()
                if (CHILD_SUFFIX_REGEX.matches(nextToken)) {
                    start++
                    continue
                }
                return true
            }
            start++
        }
        return false
    }

    private val CHILD_SUFFIX_REGEX = Regex("^l\\d+$")

    private fun keywordMatchesText(textLower: String, kw: String): Boolean {
        if (kw.isEmpty()) return false
        if (textLower.contains(kw)) return true
        // Match normalized phrase variations (`door open` vs `door_open` vs `door-open`)
        if (kw.contains(' ') || kw.contains('_') || kw.contains('-')) {
            val kwCompact = kw.replace(Regex("[\\s_\\-]+"), "")
            val textCompact = textLower.replace(Regex("[\\s_\\-]+"), "")
            if (kwCompact.length >= 4 && textCompact.contains(kwCompact)) return true
        }
        return false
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
            } else if (keywordMatchesText(stemLower, kw)) {
                best = max(best, 2)
            } else if (keywordMatchesText(parentLower, kw)) {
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
        val tokens = value.split(Regex("[^a-z0-9]+")).filter { it.isNotEmpty() }
        return when {
            listOf("terbuka", "pintu buka", "door open", "buka", "open").any { it in value } -> "terbuka"
            listOf("tertutup", "pintu tutup", "door close", "tutup", "closed", "close").any { it in value } -> "tertutup"
            listOf("aksesoris", "asesoris", "accessories", "port", "splitter", "panel", "dalam").any { it in value } ||
                "acc" in tokens -> "aksesoris"
            listOf("pondasi", "fondasi", "foundation", "pedestal", "klem", "mounting").any { it in value } -> "pondasi"
            listOf("full", "keseluruhan", "overall", "luar", "lokasi").any { it in value } -> "full"
            listOf("label", "qr", "barcode").any { it in value } -> "label"
            else -> null
        }
    }

    /** Recognizes ID column headers across Tiang 6m/7m/8m/9m, ODC, and ODP Excel templates. */
    fun isIdColumnHeader(rawValue: String): Boolean {
        val n = normId(rawValue)
        if (n.isEmpty()) return false
        return n in ID_HEADER_KEYS ||
            n.startsWith("idtiang") ||
            n.startsWith("idodc") ||
            n.startsWith("idodp") ||
            n.startsWith("kodeodc") ||
            n.startsWith("kodeodp") ||
            n.startsWith("kodetiang")
    }

    private val ID_HEADER_KEYS = setOf(
        "idtiang", "kodetiang", "notiang", "nomortiang",
        "idpole", "poleid", "kodepole",
        "idodc", "kodeodc", "odcid", "namaodc", "noodc",
        "idodp", "kodeodp", "odpid", "namaodp", "noodp",
        "siteid", "idaset", "idasset", "kodeaset", "kodeasset",
        "id",
    )

    /** Scores how well an Excel sheet name matches an asset profile key (e.g., `TIANG 7m`, `ODC`, `ODP`). */
    fun scoreSheetNameForProfile(sheetName: String, profileKey: String): Int {
        val sNorm = normId(sheetName)
        val pNorm = normId(profileKey)
        if (sNorm.isEmpty() || pNorm.isEmpty()) return 0
        if (sNorm == "foto$pNorm" || sNorm == "photo$pNorm") return 100
        if (sNorm == pNorm) return 90
        if (sNorm.contains(pNorm)) return 75
        // Match numeric height for poles (e.g. `TIANG 7m` vs `PHOTO 7M`)
        val digits = Regex("(\\d+)m").find(pNorm)?.groupValues?.get(1)
        if (digits != null) {
            if (Regex("(?:^|[^0-9])${digits}m(?:$|[^a-z0-9])").containsMatchIn(sheetName.lowercase())) return 65
        }
        return 0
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
