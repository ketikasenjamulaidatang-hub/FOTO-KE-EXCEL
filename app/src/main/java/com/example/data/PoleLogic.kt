package com.example.data

import com.example.model.ScannedFolder
import com.example.model.ScannedPhoto
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Pure Kotlin equivalents of the core matching, sizing, and parsing helpers
 * from the desktop InsertFotoTiang workflow.
 */
object PoleLogic {
    const val PX_TO_PT = 0.75
    const val EMU_PER_PX = 9525L // 96 DPI: 914400 EMU/inch / 96 px/inch
    val SUPPORTED_EXTENSIONS = setOf("jpg", "jpeg", "png", "webp")

    private val SPLIT_REGEX = Regex("[\\s,;]+")
    private val UNSAFE_CHARS_REGEX = Regex("[^A-Za-z0-9_-]")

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
        val normalizedTarget = idTiang.trim()
        if (normalizedTarget.isEmpty()) return null
        val exact = folders.firstOrNull { it.name.equals(normalizedTarget, ignoreCase = false) }
        if (exact != null) return exact
        val exactIgnoreCase = folders.firstOrNull { it.name.equals(normalizedTarget, ignoreCase = true) }
        if (exactIgnoreCase != null) return exactIgnoreCase
        val lower = normalizedTarget.lowercase()
        return folders.firstOrNull { it.name.lowercase().contains(lower) }
    }

    fun chooseBestPhoto(photos: List<ScannedPhoto>, keywords: List<String>): ScannedPhoto? {
        val normalizedKeywords = keywords.map { it.trim().lowercase() }.filter { it.isNotEmpty() }
        if (normalizedKeywords.isEmpty()) return null
        return photos
            .asSequence()
            .filter { it.ext.lowercase() in SUPPORTED_EXTENSIONS }
            .filter { photo ->
                val lowerStem = photo.stem.lowercase()
                normalizedKeywords.any { kw -> lowerStem.contains(kw) }
            }
            .maxByOrNull { it.lastModified }
    }

    fun computeTargetMaxPx(
        rowHeightPt: Double,
        colWidthChars: Double,
    ): Pair<Int, Int> {
        val maxH = max(40.0, (rowHeightPt - 8.0) / PX_TO_PT).roundToInt()
        val maxW = max(40.0, colWidthChars * 7.2).roundToInt()
        return maxW to maxH
    }

    /**
     * Mirrors Pillow's `Image.thumbnail((maxW, maxH))`: preserves aspect ratio
     * and never upscales smaller images.
     */
    fun fitInside(srcW: Int, srcH: Int, maxW: Int, maxH: Int): Pair<Int, Int> {
        if (srcW <= 0 || srcH <= 0) return max(1, maxW) to max(1, maxH)
        if (srcW <= maxW && srcH <= maxH) return srcW to srcH
        val scale = min(maxW.toDouble() / srcW.toDouble(), maxH.toDouble() / srcH.toDouble())
        val outW = max(1, (srcW * scale).roundToInt())
        val outH = max(1, (srcH * scale).roundToInt())
        return outW to outH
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
