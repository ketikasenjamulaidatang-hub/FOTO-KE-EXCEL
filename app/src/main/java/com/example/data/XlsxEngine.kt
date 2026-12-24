package com.example.data

import com.example.model.ColumnRule
import org.w3c.dom.Document
import org.w3c.dom.Element
import org.w3c.dom.Node
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.StringWriter
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.xml.XMLConstants
import javax.xml.parsers.DocumentBuilderFactory
import javax.xml.transform.OutputKeys
import javax.xml.transform.TransformerFactory
import javax.xml.transform.dom.DOMSource
import javax.xml.transform.stream.StreamResult
import kotlin.math.max
import kotlin.math.roundToInt

data class MergedCellRange(
    val minRow: Int, // 1-based
    val maxRow: Int, // 1-based
    val minCol: Int, // 0-based
    val maxCol: Int, // 0-based
) {
    fun contains(row1Based: Int, col0Based: Int): Boolean =
        row1Based in minRow..maxRow && col0Based in minCol..maxCol
}

data class DetectedColumnGroup(
    val idColIndex: Int, // 0-based
    val columns: LinkedHashMap<String, String>, // categoryKey -> column letter (e.g., "aksesoris" -> "B")
)

data class MergedCellBox(
    val anchorCell: String,
    val anchorRow1Based: Int,
    val anchorCol0Based: Int,
    val boxWidthPx: Int,
    val boxHeightPx: Int,
    val totalWidthPx: Double,
    val totalHeightPx: Double,
)

data class SheetInspection(
    val sheetName: String,
    val sheetEntryPath: String,
    val rowById: LinkedHashMap<String, Int>,
    val cellValues: Map<Pair<Int, Int>, String>, // (row1Based, col0Based) -> text
    val maxRow: Int,
    val maxCol: Int, // 1-based count
    val rowHeightsPt: Map<Int, Double>,
    val colWidthsChars: Map<Int, Double>, // 0-based col -> width in chars
    val defaultRowHeightPt: Double,
    val defaultColWidthChars: Double,
    val mergedRanges: List<MergedCellRange>,
    val columnGroups: List<DetectedColumnGroup>,
)

data class WorkbookPreview(
    val sheetNames: List<String>,
    val preferredSheetName: String,
    val detectedIds: List<String>,
    val columnGroupsSummary: String,
)

data class PendingCellImage(
    val anchorRow1Based: Int, // 1-based Excel row (top-left of merged range)
    val anchorCol0Based: Int, // 0-based Excel column (top-left of merged range)
    val anchorCellRef: String,
    val jpegBytes: ByteArray = ByteArray(0),
    val displayWidthPx: Int,
    val displayHeightPx: Int,
    val colOffsetPx: Int,
    val rowOffsetPx: Int,
    val imageName: String,
    val jpegFile: File? = null,
)

data class AppendedRowCell(
    val rowNumber: Int,
    val colIndex0Based: Int,
    val poleId: String,
)

object XlsxEngine {
    private const val REL_NS = "http://schemas.openxmlformats.org/officeDocument/2006/relationships"
    private const val PKG_REL_NS = "http://schemas.openxmlformats.org/package/2006/relationships"
    private const val DRAWING_REL_TYPE =
        "http://schemas.openxmlformats.org/officeDocument/2006/relationships/drawing"
    private const val IMAGE_REL_TYPE =
        "http://schemas.openxmlformats.org/officeDocument/2006/relationships/image"
    private const val DRAWING_CONTENT_TYPE =
        "application/vnd.openxmlformats-officedocument.drawing+xml"
    private const val SPREADSHEET_NS =
        "http://schemas.openxmlformats.org/spreadsheetml/2006/main"
    private const val XDR_NS =
        "http://schemas.openxmlformats.org/drawingml/2006/spreadsheetDrawing"
    private const val A_NS =
        "http://schemas.openxmlformats.org/drawingml/2006/main"

    private val CELL_REF_REGEX = Regex("^([A-Za-z]+)(\\d+)$")
    private val RANGE_REF_REGEX = Regex("^([A-Za-z]+)(\\d+):([A-Za-z]+)(\\d+)$")

    fun readZipEntries(bytes: ByteArray): LinkedHashMap<String, ByteArray> {
        val entries = LinkedHashMap<String, ByteArray>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                if (!entry.isDirectory) {
                    val normalizedName = entry.name.trimStart('/')
                    entries[normalizedName] = zis.readBytes()
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
        return entries
    }

    fun writeZipEntries(entries: Map<String, ByteArray>): ByteArray {
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            for ((name, content) in entries) {
                val entry = ZipEntry(name)
                zos.putNextEntry(entry)
                zos.write(content)
                zos.closeEntry()
            }
        }
        return baos.toByteArray()
    }

    fun findBestSheetName(sheetNames: List<String>, preferredSheet: String, profileKey: String = ""): String {
        if (sheetNames.isEmpty()) return preferredSheet
        sheetNames.firstOrNull { it == preferredSheet }?.let { return it }
        sheetNames.firstOrNull { it.equals(preferredSheet, ignoreCase = true) }?.let { return it }
        val keyHint = profileKey.ifBlank {
            preferredSheet.replace(Regex("(?i)^(foto|photo)\\s+"), "").trim()
        }
        val scored = sheetNames
            .map { name -> name to PoleLogic.scoreSheetNameForProfile(name, keyHint) }
            .filter { it.second > 0 }
            .maxByOrNull { it.second }
        return scored?.first ?: sheetNames.first()
    }

    fun inspectWorkbook(
        xlsxBytes: ByteArray,
        preferredSheet: String,
        startRow: Int,
        fallbackRules: List<ColumnRule> = ColumnRule.DEFAULT_RULES,
        profileKey: String = "",
    ): WorkbookPreview {
        val entries = readZipEntries(xlsxBytes)
        val sheetPaths = parseWorkbookSheets(entries)
        val names = sheetPaths.keys.toList()
        require(names.isNotEmpty()) { "File Excel tidak memiliki sheet." }
        val chosenSheet = findBestSheetName(names, preferredSheet, profileKey)
        val inspection = readSheetInspection(entries, chosenSheet, startRow, fallbackRules)
        return WorkbookPreview(
            sheetNames = names,
            preferredSheetName = chosenSheet,
            detectedIds = inspection.rowById.keys.toList(),
            columnGroupsSummary = formatColumnGroups(inspection.columnGroups),
        )
    }

    fun readSheetInspection(
        xlsxBytes: ByteArray,
        sheetName: String,
        startRow: Int,
        fallbackRules: List<ColumnRule> = ColumnRule.DEFAULT_RULES,
    ): SheetInspection = readSheetInspection(readZipEntries(xlsxBytes), sheetName, startRow, fallbackRules)

    fun formatColumnGroups(groups: List<DetectedColumnGroup>): String =
        groups.joinToString("; ") { group ->
            val idLetter = PoleLogic.indexToColumnLetter(group.idColIndex)
            val cols = group.columns.entries.joinToString(", ") { "${it.key}:${it.value}" }
            "ID $idLetter → $cols"
        }

    /**
     * Exact Android equivalent of Python `get_merged_box_px`.
     * Computes exact Excel cell/merged-range dimensions in pixels and returns the top-left
     * anchor cell so ALL 4 photos (Aksesoris, Label, Pondasi, Full) align consistently.
     */
    fun getMergedBoxPx(
        inspection: SheetInspection,
        row1Based: Int,
        colLetter: String,
        padPx: Int = PoleLogic.DEFAULT_PAD_PX,
        dpiScale: Double = 1.0,
    ): MergedCellBox {
        val colIdx = max(0, PoleLogic.columnLetterToIndex(colLetter))
        val merged = inspection.mergedRanges.firstOrNull { it.contains(row1Based, colIdx) }
        val rStart = merged?.minRow ?: row1Based
        val rEnd = merged?.maxRow ?: row1Based
        val cStart = merged?.minCol ?: colIdx
        val cEnd = merged?.maxCol ?: colIdx

        var totalWPx = 0.0
        for (c in cStart..cEnd) {
            val wChar = inspection.colWidthsChars[c]?.takeIf { it > 0.0 }
                ?: inspection.defaultColWidthChars
            totalWPx += PoleLogic.colWidthCharsToPx(wChar)
        }

        var totalHPx = 0.0
        for (r in rStart..rEnd) {
            val hPt = inspection.rowHeightsPt[r]?.takeIf { it > 0.0 }
                ?: inspection.defaultRowHeightPt
            totalHPx += PoleLogic.rowHeightPtToPx(hPt)
        }

        val scale = dpiScale.coerceIn(0.5, 2.0)
        val boxW = max(1, ((totalWPx - padPx * 2) * scale).roundToInt())
        val boxH = max(1, ((totalHPx - padPx * 2) * scale).roundToInt())
        val anchorRef = "${PoleLogic.indexToColumnLetter(cStart)}$rStart"

        return MergedCellBox(
            anchorCell = anchorRef,
            anchorRow1Based = rStart,
            anchorCol0Based = cStart,
            boxWidthPx = boxW,
            boxHeightPx = boxH,
            totalWidthPx = totalWPx,
            totalHeightPx = totalHPx,
        )
    }

    private fun readSheetInspection(
        entries: Map<String, ByteArray>,
        sheetName: String,
        startRow: Int,
        fallbackRules: List<ColumnRule>,
    ): SheetInspection {
        val sheetPaths = parseWorkbookSheets(entries)
        val actualKey = sheetPaths.keys.firstOrNull { it == sheetName }
            ?: sheetPaths.keys.firstOrNull { it.equals(sheetName, ignoreCase = true) }
            ?: throw IllegalArgumentException("Sheet '$sheetName' tidak ditemukan.")
        val sheetPath = sheetPaths.getValue(actualKey)
        val sheetBytes = entries[sheetPath]
            ?: throw IllegalArgumentException("XML untuk sheet '$sheetName' ($sheetPath) tidak ditemukan.")

        val sharedStrings = parseSharedStrings(entries["xl/sharedStrings.xml"])
        val doc = parseXml(sheetBytes)
        val root = doc.documentElement

        // Sheet defaults
        val sheetFormat = findFirstChildElement(root, "sheetFormatPr")
        val defaultColWidth = sheetFormat?.getAttribute("defaultColWidth")?.toDoubleOrNull()?.takeIf { it > 0.0 } ?: 8.43
        val defaultRowHeight = sheetFormat?.getAttribute("defaultRowHeight")?.toDoubleOrNull()?.takeIf { it > 0.0 } ?: 15.0

        // Column widths
        val colWidths = HashMap<Int, Double>()
        val colsNodes = root.getElementsByTagNameNS("*", "col")
        for (i in 0 until colsNodes.length) {
            val col = colsNodes.item(i) as? Element ?: continue
            val minIdx = col.getAttribute("min").toIntOrNull() ?: continue
            val maxIdx = col.getAttribute("max").toIntOrNull() ?: minIdx
            val width = col.getAttribute("width").toDoubleOrNull()?.takeIf { it > 0.0 } ?: continue
            for (c in minIdx..maxIdx) {
                colWidths[c - 1] = width
            }
        }

        // Merged ranges
        val mergedRanges = ArrayList<MergedCellRange>()
        val mergeNodes = root.getElementsByTagNameNS("*", "mergeCell")
        for (i in 0 until mergeNodes.length) {
            val el = mergeNodes.item(i) as? Element ?: continue
            val ref = el.getAttribute("ref")
            val m = RANGE_REF_REGEX.matchEntire(ref) ?: continue
            val c1 = PoleLogic.columnLetterToIndex(m.groupValues[1])
            val r1 = m.groupValues[2].toIntOrNull() ?: continue
            val c2 = PoleLogic.columnLetterToIndex(m.groupValues[3])
            val r2 = m.groupValues[4].toIntOrNull() ?: continue
            if (c1 >= 0 && c2 >= 0) {
                mergedRanges.add(
                    MergedCellRange(
                        minRow = minOf(r1, r2),
                        maxRow = maxOf(r1, r2),
                        minCol = minOf(c1, c2),
                        maxCol = maxOf(c1, c2),
                    )
                )
            }
        }

        // Row heights & cell text index
        val rowHeights = HashMap<Int, Double>()
        val cellValues = HashMap<Pair<Int, Int>, String>()
        var maxRow = 0
        var maxCol = 1

        val rowNodes = root.getElementsByTagNameNS("*", "row")
        for (i in 0 until rowNodes.length) {
            val rowEl = rowNodes.item(i) as? Element ?: continue
            val rNum = rowEl.getAttribute("r").toIntOrNull() ?: continue
            if (rNum > maxRow) maxRow = rNum

            val ht = rowEl.getAttribute("ht").toDoubleOrNull()
            if (ht != null && ht > 0.0) {
                rowHeights[rNum] = ht
            }

            for (cell in childElements(rowEl)) {
                if (cell.localName != "c") continue
                val ref = cell.getAttribute("r")
                val m = CELL_REF_REGEX.matchEntire(ref) ?: continue
                val colIdx = PoleLogic.columnLetterToIndex(m.groupValues[1])
                if (colIdx < 0) continue
                if (colIdx + 1 > maxCol) maxCol = colIdx + 1
                val txt = readCellText(cell, sharedStrings).trim()
                if (txt.isNotEmpty()) {
                    cellValues[rNum to colIdx] = txt
                }
            }
        }

        // Auto-detect side-by-side column groups (mirroring Python detect_column_groups)
        val columnGroups = detectColumnGroups(
            cellValues = cellValues,
            maxRow = maxRow,
            maxCol = maxCol,
            startRow = startRow,
            fallbackRules = fallbackRules,
        )

        // Collect all unique IDs across detected ID columns (for preview counts).
        // If requested startRow yields no IDs (e.g., separate ODC/ODP/Tiang 7m/9m template
        // starts at row 5, 8, or 11), fall back to scanning from row 2 skipping detected header rows.
        val rowById = LinkedHashMap<String, Int>()
        for (group in columnGroups) {
            for (r in startRow..maxRow) {
                val value = cellValues[r to group.idColIndex]?.trim().orEmpty()
                if (value.isNotEmpty() && !PoleLogic.isIdColumnHeader(value) && !rowById.containsKey(value)) {
                    rowById[value] = r
                }
            }
        }
        if (rowById.isEmpty() && maxRow >= 2) {
            val headerRow = detectHeaderRowIndex(cellValues, maxRow, maxCol)
            val fallbackStart = (headerRow + 1).coerceAtLeast(2)
            for (group in columnGroups) {
                for (r in fallbackStart..maxRow) {
                    val value = cellValues[r to group.idColIndex]?.trim().orEmpty()
                    if (value.isNotEmpty() && !PoleLogic.isIdColumnHeader(value) && !rowById.containsKey(value)) {
                        rowById[value] = r
                    }
                }
            }
        }

        return SheetInspection(
            sheetName = actualKey,
            sheetEntryPath = sheetPath,
            rowById = rowById,
            cellValues = cellValues,
            maxRow = maxRow,
            maxCol = maxCol,
            rowHeightsPt = rowHeights,
            colWidthsChars = colWidths,
            defaultRowHeightPt = defaultRowHeight,
            defaultColWidthChars = defaultColWidth,
            mergedRanges = mergedRanges,
            columnGroups = columnGroups,
        )
    }

    private fun detectHeaderRowIndex(
        cellValues: Map<Pair<Int, Int>, String>,
        maxRow: Int,
        maxCol: Int,
    ): Int {
        var lastHeaderRow = 0
        val upper = minOf(maxRow, 20)
        for (r in 1..upper) {
            var rowHasId = false
            var rowHasCat = false
            for (c in 0 until maxCol) {
                val value = cellValues[r to c]?.trim().orEmpty()
                if (value.isEmpty()) continue
                if (PoleLogic.isIdColumnHeader(value)) rowHasId = true
                if (PoleLogic.categoryForHeader(value) != null) rowHasCat = true
            }
            if (rowHasId || rowHasCat) lastHeaderRow = r
        }
        return lastHeaderRow
    }

    private fun detectColumnGroups(
        cellValues: Map<Pair<Int, Int>, String>,
        maxRow: Int,
        maxCol: Int,
        startRow: Int,
        fallbackRules: List<ColumnRule>,
    ): List<DetectedColumnGroup> {
        val searchRows = linkedSetOf(6, 7, 8, 9, 10)
        if (startRow > 1) {
            for (r in max(1, startRow - 4) until startRow) {
                searchRows.add(r)
            }
        }

        data class HeaderCell(val row: Int, val col: Int, val value: String)

        fun collectHeaders(rows: Collection<Int>): List<HeaderCell> {
            val list = ArrayList<HeaderCell>()
            for (r in rows.sorted()) {
                if (r > maxRow) continue
                for (c in 0 until maxCol) {
                    val value = cellValues[r to c]?.trim()?.lowercase().orEmpty()
                    if (value.isNotEmpty()) {
                        list.add(HeaderCell(r, c, value))
                    }
                }
            }
            return list
        }

        var headers = collectHeaders(searchRows)
        var idCols = headers
            .filter { PoleLogic.isIdColumnHeader(it.value) }
            .map { it.col }
            .distinct()
            .sorted()

        // If ID header wasn't found in rows 6..10, scan rows 1..max(15, startRow) so
        // separate Tiang 7m/9m/ODC/ODP templates with earlier/later headers still match!
        if (idCols.isEmpty()) {
            val expandedRows = (1..minOf(maxRow, max(15, startRow))).toList()
            headers = collectHeaders(expandedRows)
            idCols = headers
                .filter { PoleLogic.isIdColumnHeader(it.value) }
                .map { it.col }
                .distinct()
                .sorted()
        }

        if (idCols.isEmpty()) {
            val cols = LinkedHashMap<String, String>()
            for (h in headers) {
                val cat = PoleLogic.categoryForHeader(h.value) ?: continue
                if (!cols.containsKey(cat)) {
                    cols[cat] = PoleLogic.indexToColumnLetter(h.col)
                }
            }
            // Only inject fallback rules if no photo headers were recognized at all
            if (cols.isEmpty()) {
                for (rule in fallbackRules) {
                    val cat = rule.resolvedCategory
                    cols.putIfAbsent(cat, rule.columnLetter.uppercase())
                }
                val defaults = linkedMapOf(
                    "aksesoris" to "B",
                    "label" to "C",
                    "pondasi" to "D",
                    "full" to "E",
                )
                for ((cat, col) in defaults) {
                    cols.putIfAbsent(cat, col)
                }
            }
            return listOf(DetectedColumnGroup(idColIndex = 0, columns = orderedCategoryMap(cols)))
        }

        val groups = ArrayList<DetectedColumnGroup>()
        for ((index, idCol) in idCols.withIndex()) {
            val endCol = if (index + 1 < idCols.size) idCols[index + 1] else maxCol
            val bestByCategory = HashMap<String, Pair<Int, Int>>() // cat -> (row, col)
            for (h in headers) {
                if (h.col <= idCol || h.col >= endCol) continue
                val cat = PoleLogic.categoryForHeader(h.value) ?: continue
                val current = bestByCategory[cat]
                if (current == null || h.row > current.first) {
                    bestByCategory[cat] = h.row to h.col
                }
            }
            val mapped = LinkedHashMap<String, String>()
            for ((cat, pair) in bestByCategory) {
                mapped[cat] = PoleLogic.indexToColumnLetter(pair.second)
            }
            // Keep group only if it actually has photo columns, or fallback if single group
            if (mapped.isNotEmpty() || idCols.size == 1) {
                if (mapped.isEmpty()) {
                    for (rule in fallbackRules) {
                        mapped.putIfAbsent(rule.resolvedCategory, rule.columnLetter.uppercase())
                    }
                }
                groups.add(DetectedColumnGroup(idColIndex = idCol, columns = orderedCategoryMap(mapped)))
            }
        }
        return groups.ifEmpty {
            listOf(DetectedColumnGroup(idColIndex = idCols.first(), columns = orderedCategoryMap(fallbackRules.associate { it.resolvedCategory to it.columnLetter.uppercase() })))
        }
    }

    private fun orderedCategoryMap(raw: Map<String, String>): LinkedHashMap<String, String> {
        val ordered = LinkedHashMap<String, String>()
        val preferredOrder = listOf("aksesoris", "terbuka", "tertutup", "label", "pondasi", "full")
        for (cat in preferredOrder) {
            raw[cat]?.let { ordered[cat] = it }
        }
        for ((cat, col) in raw) {
            ordered.putIfAbsent(cat, col)
        }
        return ordered
    }

    /**
     * Inserts resized JPEG images and optional appended manual ID rows into ONE single
     * `.xlsx` workbook while:
     * - Removing any prior image anchored at the same cell (no duplicates on re-run).
     * - Using consistent centered `oneCellAnchor` coordinates for ALL 4 photos.
     * - Preserving all other sheets, styles, borders, formulas, and merged cells.
     */
    /**
     * Streams the modified `.xlsx` workbook + all resized JPEG files directly to [outputFile]
     * without holding thousands of images in memory (safe for 1,500+ IDs / 6,000+ photos!).
     */
    fun insertImagesIntoWorkbookToFile(
        originalBytes: ByteArray,
        sheetName: String,
        appendedRows: List<AppendedRowCell>,
        images: List<PendingCellImage>,
        defaultRowHeightPt: Double,
        outputFile: File,
    ) {
        val entries = readZipEntries(originalBytes)
        val mediaFileEntries = LinkedHashMap<String, File>()
        prepareModifiedEntries(entries, sheetName, appendedRows, images, defaultRowHeightPt, mediaFileEntries)

        outputFile.parentFile?.mkdirs()
        ZipOutputStream(FileOutputStream(outputFile)).use { zos ->
            val buf = ByteArray(16 * 1024)
            for ((name, content) in entries) {
                zos.putNextEntry(ZipEntry(name))
                zos.write(content)
                zos.closeEntry()
            }
            for ((zipPath, file) in mediaFileEntries) {
                if (!file.exists()) continue
                zos.putNextEntry(ZipEntry(zipPath))
                FileInputStream(file).use { fis ->
                    var read = fis.read(buf)
                    while (read >= 0) {
                        zos.write(buf, 0, read)
                        read = fis.read(buf)
                    }
                }
                zos.closeEntry()
            }
        }
    }

    fun insertImagesIntoWorkbook(
        originalBytes: ByteArray,
        sheetName: String,
        appendedRows: List<AppendedRowCell>,
        images: List<PendingCellImage>,
        defaultRowHeightPt: Double,
    ): ByteArray {
        val entries = readZipEntries(originalBytes)
        val mediaFileEntries = LinkedHashMap<String, File>()
        prepareModifiedEntries(entries, sheetName, appendedRows, images, defaultRowHeightPt, mediaFileEntries)
        for ((zipPath, file) in mediaFileEntries) {
            if (file.exists()) {
                entries[zipPath] = file.readBytes()
            }
        }
        return writeZipEntries(entries)
    }

    private fun prepareModifiedEntries(
        entries: LinkedHashMap<String, ByteArray>,
        sheetName: String,
        appendedRows: List<AppendedRowCell>,
        images: List<PendingCellImage>,
        defaultRowHeightPt: Double,
        outMediaFiles: MutableMap<String, File>,
    ) {
        val sheetPaths = parseWorkbookSheets(entries)
        val actualKey = sheetPaths.keys.firstOrNull { it == sheetName }
            ?: sheetPaths.keys.firstOrNull { it.equals(sheetName, ignoreCase = true) }
            ?: throw IllegalArgumentException("Sheet '$sheetName' tidak ditemukan.")
        val sheetPath = sheetPaths.getValue(actualKey)
        val sheetBytes = entries[sheetPath]
            ?: throw IllegalArgumentException("Data XML sheet '$sheetName' tidak ditemukan.")

        val sheetDoc = parseXml(sheetBytes)
        val root = sheetDoc.documentElement

        // 1. Append any missing manual IDs to the target ID column
        if (appendedRows.isNotEmpty()) {
            val sheetData = findFirstChildElement(root, "sheetData")
                ?: sheetDoc.createElementNS(SPREADSHEET_NS, "sheetData").also {
                    root.appendChild(it)
                }
            val existingRows = HashMap<Int, Element>()
            var maxExistingRow = 0
            for (child in childElements(sheetData)) {
                if (child.localName == "row") {
                    val rNum = child.getAttribute("r").toIntOrNull() ?: continue
                    existingRows[rNum] = child
                    if (rNum > maxExistingRow) maxExistingRow = rNum
                }
            }

            var newMaxRow = maxExistingRow
            for (item in appendedRows.sortedBy { it.rowNumber }) {
                if (item.rowNumber > newMaxRow) newMaxRow = item.rowNumber
                val rowEl = existingRows[item.rowNumber] ?: sheetDoc.createElementNS(SPREADSHEET_NS, "row").apply {
                    setAttribute("r", item.rowNumber.toString())
                    setAttribute("ht", defaultRowHeightPt.toString())
                    setAttribute("customHeight", "1")
                    sheetData.appendChild(this)
                    existingRows[item.rowNumber] = this
                }
                if (rowEl.getAttribute("ht").isBlank()) {
                    rowEl.setAttribute("ht", defaultRowHeightPt.toString())
                    rowEl.setAttribute("customHeight", "1")
                }
                val colLetter = PoleLogic.indexToColumnLetter(item.colIndex0Based)
                setInlineStringCellSorted(sheetDoc, rowEl, "$colLetter${item.rowNumber}", item.colIndex0Based, item.poleId)
            }
            updateDimensionMaxRow(root, newMaxRow)
        }

        // 2. Embed images with deduplication at target anchors
        if (images.isNotEmpty()) {
            val sheetRelsPath = partRelsPathFor(sheetPath)
            val sheetRelsDoc = entries[sheetRelsPath]?.let { parseXml(it) } ?: createEmptyRelsDoc()
            val sheetRelsRoot = sheetRelsDoc.documentElement

            val existingDrawingEl = findFirstChildElement(root, "drawing")
            val existingDrawingRelId = existingDrawingEl?.getAttributeNS(REL_NS, "id")
                ?.ifBlank { existingDrawingEl.getAttribute("r:id") }
                ?.ifBlank { null }

            val drawingPath: String
            val drawingDoc: Document
            val drawingRelsPath: String
            val drawingRelsDoc: Document

            if (existingDrawingRelId != null) {
                val target = findRelTargetById(sheetRelsRoot, existingDrawingRelId)
                    ?: throw IllegalStateException("Relasi drawing $existingDrawingRelId tidak ditemukan.")
                drawingPath = resolveRelativeZipPath(sheetPath, target)
                drawingDoc = entries[drawingPath]?.let { parseXml(it) } ?: createEmptyDrawingDoc()
                drawingRelsPath = partRelsPathFor(drawingPath)
                drawingRelsDoc = entries[drawingRelsPath]?.let { parseXml(it) } ?: createEmptyRelsDoc()
            } else {
                val drawingNumber = nextAvailableNumber(entries.keys, Regex("^xl/drawings/drawing(\\d+)\\.xml$"))
                drawingPath = "xl/drawings/drawing$drawingNumber.xml"
                drawingDoc = createEmptyDrawingDoc()
                drawingRelsPath = "xl/drawings/_rels/drawing$drawingNumber.xml.rels"
                drawingRelsDoc = createEmptyRelsDoc()

                val newSheetRelId = nextAvailableRelId(sheetRelsRoot)
                val relEl = sheetRelsDoc.createElementNS(PKG_REL_NS, "Relationship")
                relEl.setAttribute("Id", newSheetRelId)
                relEl.setAttribute("Type", DRAWING_REL_TYPE)
                relEl.setAttribute("Target", "../drawings/drawing$drawingNumber.xml")
                sheetRelsRoot.appendChild(relEl)

                val drawingEl = sheetDoc.createElementNS(SPREADSHEET_NS, "drawing")
                drawingEl.setAttributeNS(REL_NS, "r:id", newSheetRelId)
                insertDrawingElementInOrder(root, drawingEl)

                entries[sheetRelsPath] = serializeXml(sheetRelsDoc)
                ensureDrawingContentType(entries, "/$drawingPath")
            }

            ensureJpegContentType(entries)

            val wsDrRoot = drawingDoc.documentElement
            val drawingRelsRoot = drawingRelsDoc.documentElement

            // Remove any existing anchor sitting at the same (col0, row0) as a newly inserted image
            val replacingCells = images.map { it.anchorCol0Based to (it.anchorRow1Based - 1) }.toSet()
            removeAnchorsAtCells(wsDrRoot, replacingCells)

            var nextShapeId = maxExistingShapeId(wsDrRoot) + 1
            var nextMediaNum = nextAvailableNumber(entries.keys, Regex("^xl/media/foto_tiang_(\\d+)\\.(?:jpg|jpeg)$"))

            val orderedImages = images.sortedWith(compareBy({ it.anchorRow1Based }, { it.anchorCol0Based }))

            for (img in orderedImages) {
                val mediaFileName = "foto_tiang_$nextMediaNum.jpg"
                nextMediaNum++
                val mediaZipPath = "xl/media/$mediaFileName"
                if (img.jpegFile != null) {
                    outMediaFiles[mediaZipPath] = img.jpegFile
                } else {
                    entries[mediaZipPath] = img.jpegBytes
                }

                val imgRelId = nextAvailableRelId(drawingRelsRoot)
                val relEl = drawingRelsDoc.createElementNS(PKG_REL_NS, "Relationship")
                relEl.setAttribute("Id", imgRelId)
                relEl.setAttribute("Type", IMAGE_REL_TYPE)
                relEl.setAttribute("Target", "../media/$mediaFileName")
                drawingRelsRoot.appendChild(relEl)

                val anchor = buildOneCellAnchor(
                    doc = drawingDoc,
                    shapeId = nextShapeId++,
                    name = img.imageName,
                    embedRelId = imgRelId,
                    rowZeroBased = max(0, img.anchorRow1Based - 1),
                    colZeroBased = max(0, img.anchorCol0Based),
                    widthPx = max(1, img.displayWidthPx),
                    heightPx = max(1, img.displayHeightPx),
                    colOffsetPx = max(0, img.colOffsetPx),
                    rowOffsetPx = max(0, img.rowOffsetPx),
                )
                wsDrRoot.appendChild(anchor)
            }

            entries[drawingPath] = serializeXml(drawingDoc)
            entries[drawingRelsPath] = serializeXml(drawingRelsDoc)
        }

        entries[sheetPath] = serializeXml(sheetDoc)
    }

    /**
     * Generates a clean, ready-to-use Excel template workbook with styled header row
     * and sample pole IDs matching the user's FTTH asset sheet structure.
     */
    fun createSampleTemplate(
        sheetName: String = "PHOTO TIANG 6m",
        startRow: Int = 10,
        rules: List<ColumnRule> = ColumnRule.DEFAULT_RULES,
        sampleIds: List<String> = listOf("T001", "T002", "T003", "T004", "T005"),
    ): ByteArray {
        val headerRow = max(1, startRow - 1)
        val totalCols = max(5, 1 + rules.size)
        val lastColLetter = PoleLogic.indexToColumnLetter(totalCols - 1)
        val lastRow = startRow + sampleIds.size - 1

        val colsXml = buildString {
            append("""<col min="1" max="1" width="18" customWidth="1"/>""")
            rules.forEach { rule ->
                val idx = PoleLogic.columnLetterToIndex(rule.columnLetter)
                if (idx >= 0) {
                    val colNum = idx + 1
                    append("""<col min="$colNum" max="$colNum" width="28" customWidth="1"/>""")
                }
            }
        }

        val rowsXml = buildString {
            if (headerRow >= 2) {
                append("""<row r="1" ht="28" customHeight="1">""")
                append("""<c r="A1" t="inlineStr" s="2"><is><t>${escapeXml("LAPORAN DOKUMENTASI - $sheetName")}</t></is></c>""")
                append("""</row>""")
            }
            append("""<row r="$headerRow" ht="26" customHeight="1">""")
            append("""<c r="A$headerRow" t="inlineStr" s="1"><is><t>ID TIANG</t></is></c>""")
            rules.forEach { rule ->
                val col = rule.columnLetter.uppercase()
                append("""<c r="$col$headerRow" t="inlineStr" s="1"><is><t>${escapeXml(rule.title.uppercase())}</t></is></c>""")
            }
            append("""</row>""")

            sampleIds.forEachIndexed { index, id ->
                val r = startRow + index
                append("""<row r="$r" ht="120" customHeight="1">""")
                append("""<c r="A$r" t="inlineStr" s="3"><is><t>${escapeXml(id)}</t></is></c>""")
                rules.forEach { rule ->
                    val col = rule.columnLetter.uppercase()
                    append("""<c r="$col$r" s="4"/>""")
                }
                append("""</row>""")
            }
        }

        val entries = LinkedHashMap<String, ByteArray>()
        entries["[Content_Types].xml"] = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Default Extension="jpg" ContentType="image/jpeg"/>
  <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
  <Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
  <Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>
</Types>""".toByteArray(Charsets.UTF_8)

        entries["_rels/.rels"] = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
</Relationships>""".toByteArray(Charsets.UTF_8)

        entries["xl/workbook.xml"] = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
  <sheets>
    <sheet name="${escapeXml(sheetName)}" sheetId="1" r:id="rId1"/>
  </sheets>
</workbook>""".toByteArray(Charsets.UTF_8)

        entries["xl/_rels/workbook.xml.rels"] = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>
  <Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>
</Relationships>""".toByteArray(Charsets.UTF_8)

        entries["xl/styles.xml"] = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
  <fonts count="3">
    <font><sz val="11"/><name val="Calibri"/></font>
    <font><b/><sz val="11"/><color rgb="FFFFFFFF"/><name val="Calibri"/></font>
    <font><b/><sz val="14"/><color rgb="FF155E95"/><name val="Calibri"/></font>
  </fonts>
  <fills count="3">
    <fill><patternFill patternType="none"/></fill>
    <fill><patternFill patternType="gray125"/></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FF155E95"/><bgColor indexed="64"/></patternFill></fill>
  </fills>
  <borders count="2">
    <border><left/><right/><top/><bottom/><diagonal/></border>
    <border>
      <left style="thin"><color rgb="FFB0BEC5"/></left>
      <right style="thin"><color rgb="FFB0BEC5"/></right>
      <top style="thin"><color rgb="FFB0BEC5"/></top>
      <bottom style="thin"><color rgb="FFB0BEC5"/></bottom>
      <diagonal/>
    </border>
  </borders>
  <cellStyleXfs count="1">
    <xf numFmtId="0" fontId="0" fillId="0" borderId="0"/>
  </cellStyleXfs>
  <cellXfs count="5">
    <xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/>
    <xf numFmtId="0" fontId="1" fillId="2" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1">
      <alignment horizontal="center" vertical="center" wrapText="1"/>
    </xf>
    <xf numFmtId="0" fontId="2" fillId="0" borderId="0" xfId="0" applyFont="1" applyAlignment="1">
      <alignment horizontal="left" vertical="center"/>
    </xf>
    <xf numFmtId="0" fontId="0" fillId="0" borderId="1" xfId="0" applyBorder="1" applyAlignment="1">
      <alignment horizontal="center" vertical="center" wrapText="1"/>
    </xf>
    <xf numFmtId="0" fontId="0" fillId="0" borderId="1" xfId="0" applyBorder="1" applyAlignment="1">
      <alignment horizontal="center" vertical="center"/>
    </xf>
  </cellXfs>
</styleSheet>""".toByteArray(Charsets.UTF_8)

        entries["xl/worksheets/sheet1.xml"] = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
  <dimension ref="A1:${lastColLetter}${lastRow}"/>
  <sheetFormatPr defaultColWidth="12" defaultRowHeight="15"/>
  <cols>$colsXml</cols>
  <sheetData>$rowsXml</sheetData>
  <pageMargins left="0.5" right="0.5" top="0.6" bottom="0.6" header="0.3" footer="0.3"/>
</worksheet>""".toByteArray(Charsets.UTF_8)

        return writeZipEntries(entries)
    }

    // --- Internal OOXML helpers ---

    private fun parseWorkbookSheets(entries: Map<String, ByteArray>): LinkedHashMap<String, String> {
        val wbBytes = entries["xl/workbook.xml"]
            ?: throw IllegalArgumentException("File bukan workbook .xlsx yang valid (xl/workbook.xml tidak ada).")
        val relsBytes = entries["xl/_rels/workbook.xml.rels"]
            ?: throw IllegalArgumentException("File .xlsx tidak memiliki relasi workbook.")

        val relsDoc = parseXml(relsBytes)
        val targetsById = HashMap<String, String>()
        val relNodes = relsDoc.getElementsByTagNameNS("*", "Relationship")
        for (i in 0 until relNodes.length) {
            val el = relNodes.item(i) as? Element ?: continue
            val id = el.getAttribute("Id")
            val target = el.getAttribute("Target")
            if (id.isNotBlank() && target.isNotBlank()) {
                targetsById[id] = target
            }
        }

        val wbDoc = parseXml(wbBytes)
        val result = LinkedHashMap<String, String>()
        val sheetNodes = wbDoc.getElementsByTagNameNS("*", "sheet")
        for (i in 0 until sheetNodes.length) {
            val el = sheetNodes.item(i) as? Element ?: continue
            val name = el.getAttribute("name")
            val relId = el.getAttributeNS(REL_NS, "id").ifBlank { el.getAttribute("r:id") }
            val target = targetsById[relId] ?: continue
            val resolved = resolveRelativeZipPath("xl/workbook.xml", target)
            if (name.isNotBlank()) {
                result[name] = resolved
            }
        }
        return result
    }

    private fun parseSharedStrings(bytes: ByteArray?): List<String> {
        if (bytes == null) return emptyList()
        val doc = parseXml(bytes)
        val result = ArrayList<String>()
        val siNodes = doc.getElementsByTagNameNS("*", "si")
        for (i in 0 until siNodes.length) {
            val si = siNodes.item(i) as? Element ?: continue
            val sb = StringBuilder()
            val tNodes = si.getElementsByTagNameNS("*", "t")
            for (j in 0 until tNodes.length) {
                sb.append(tNodes.item(j).textContent ?: "")
            }
            result.add(sb.toString())
        }
        return result
    }

    private fun readCellText(cell: Element, sharedStrings: List<String>): String {
        val type = cell.getAttribute("t")
        return when (type) {
            "s" -> {
                val idx = findFirstChildElement(cell, "v")?.textContent?.trim()?.toIntOrNull()
                if (idx != null && idx in sharedStrings.indices) sharedStrings[idx] else ""
            }
            "inlineStr" -> {
                val isEl = findFirstChildElement(cell, "is")
                if (isEl != null) {
                    val tNodes = isEl.getElementsByTagNameNS("*", "t")
                    buildString {
                        for (j in 0 until tNodes.length) {
                            append(tNodes.item(j).textContent ?: "")
                        }
                    }
                } else {
                    ""
                }
            }
            else -> findFirstChildElement(cell, "v")?.textContent ?: ""
        }
    }

    private fun setInlineStringCellSorted(
        doc: Document,
        rowEl: Element,
        cellRef: String,
        targetColIdx: Int,
        value: String,
    ) {
        val existingCells = childElements(rowEl).filter { it.localName == "c" }
        val existing = existingCells.firstOrNull { it.getAttribute("r").equals(cellRef, ignoreCase = true) }
        val cell = existing ?: doc.createElementNS(SPREADSHEET_NS, "c").apply {
            setAttribute("r", cellRef)
            val insertBefore = existingCells.firstOrNull { c ->
                val ref = c.getAttribute("r")
                val m = CELL_REF_REGEX.matchEntire(ref)
                val cIdx = m?.let { PoleLogic.columnLetterToIndex(it.groupValues[1]) } ?: Int.MAX_VALUE
                cIdx > targetColIdx
            }
            if (insertBefore != null) rowEl.insertBefore(this, insertBefore) else rowEl.appendChild(this)
        }
        while (cell.firstChild != null) cell.removeChild(cell.firstChild)
        cell.setAttribute("t", "inlineStr")
        val isEl = doc.createElementNS(SPREADSHEET_NS, "is")
        val tEl = doc.createElementNS(SPREADSHEET_NS, "t")
        tEl.textContent = value
        isEl.appendChild(tEl)
        cell.appendChild(isEl)
    }

    private fun removeAnchorsAtCells(wsDrRoot: Element, targetCells: Set<Pair<Int, Int>>) {
        val toRemove = ArrayList<Element>()
        for (el in childElements(wsDrRoot)) {
            if (el.localName != "oneCellAnchor" && el.localName != "twoCellAnchor") continue
            val fromEl = findFirstChildElement(el, "from") ?: continue
            val col = findFirstChildElement(fromEl, "col")?.textContent?.trim()?.toIntOrNull() ?: continue
            val row = findFirstChildElement(fromEl, "row")?.textContent?.trim()?.toIntOrNull() ?: continue
            if ((col to row) in targetCells) {
                toRemove.add(el)
            }
        }
        toRemove.forEach { wsDrRoot.removeChild(it) }
    }

    private fun updateDimensionMaxRow(worksheetRoot: Element, newMaxRow: Int) {
        val dimEl = findFirstChildElement(worksheetRoot, "dimension") ?: return
        val ref = dimEl.getAttribute("ref")
        val match = RANGE_REF_REGEX.matchEntire(ref)
        if (match != null) {
            val startCol = match.groupValues[1]
            val startRow = match.groupValues[2]
            val endCol = match.groupValues[3]
            val endRow = match.groupValues[4].toIntOrNull() ?: newMaxRow
            if (newMaxRow > endRow) {
                dimEl.setAttribute("ref", "$startCol$startRow:$endCol$newMaxRow")
            }
        }
    }

    private fun insertDrawingElementInOrder(root: Element, drawingEl: Element) {
        val beforeNames = setOf("legacyDrawing", "legacyDrawingHF", "picture", "oleObjects", "controls", "webPublishItems", "tableParts", "extLst")
        val anchorNode = childElements(root).firstOrNull { it.localName in beforeNames }
        if (anchorNode != null) {
            root.insertBefore(drawingEl, anchorNode)
        } else {
            root.appendChild(drawingEl)
        }
    }

    private fun buildOneCellAnchor(
        doc: Document,
        shapeId: Int,
        name: String,
        embedRelId: String,
        rowZeroBased: Int,
        colZeroBased: Int,
        widthPx: Int,
        heightPx: Int,
        colOffsetPx: Int,
        rowOffsetPx: Int,
    ): Element {
        val anchor = doc.createElementNS(XDR_NS, "xdr:oneCellAnchor")

        val from = doc.createElementNS(XDR_NS, "xdr:from")
        from.appendChild(textEl(doc, XDR_NS, "xdr:col", colZeroBased.toString()))
        from.appendChild(textEl(doc, XDR_NS, "xdr:colOff", PoleLogic.pxToEmu(colOffsetPx).toString()))
        from.appendChild(textEl(doc, XDR_NS, "xdr:row", rowZeroBased.toString()))
        from.appendChild(textEl(doc, XDR_NS, "xdr:rowOff", PoleLogic.pxToEmu(rowOffsetPx).toString()))
        anchor.appendChild(from)

        val ext = doc.createElementNS(XDR_NS, "xdr:ext")
        ext.setAttribute("cx", PoleLogic.pxToEmu(widthPx).toString())
        ext.setAttribute("cy", PoleLogic.pxToEmu(heightPx).toString())
        anchor.appendChild(ext)

        val pic = doc.createElementNS(XDR_NS, "xdr:pic")
        val nvPicPr = doc.createElementNS(XDR_NS, "xdr:nvPicPr")
        val cNvPr = doc.createElementNS(XDR_NS, "xdr:cNvPr")
        cNvPr.setAttribute("id", shapeId.toString())
        cNvPr.setAttribute("name", name)
        nvPicPr.appendChild(cNvPr)
        val cNvPicPr = doc.createElementNS(XDR_NS, "xdr:cNvPicPr")
        val picLocks = doc.createElementNS(A_NS, "a:picLocks")
        picLocks.setAttribute("noChangeAspect", "1")
        cNvPicPr.appendChild(picLocks)
        nvPicPr.appendChild(cNvPicPr)
        pic.appendChild(nvPicPr)

        val blipFill = doc.createElementNS(XDR_NS, "xdr:blipFill")
        val blip = doc.createElementNS(A_NS, "a:blip")
        blip.setAttributeNS(REL_NS, "r:embed", embedRelId)
        blipFill.appendChild(blip)
        val stretch = doc.createElementNS(A_NS, "a:stretch")
        stretch.appendChild(doc.createElementNS(A_NS, "a:fillRect"))
        blipFill.appendChild(stretch)
        pic.appendChild(blipFill)

        val spPr = doc.createElementNS(XDR_NS, "xdr:spPr")
        val xfrm = doc.createElementNS(A_NS, "a:xfrm")
        val off = doc.createElementNS(A_NS, "a:off")
        off.setAttribute("x", "0")
        off.setAttribute("y", "0")
        val aExt = doc.createElementNS(A_NS, "a:ext")
        aExt.setAttribute("cx", PoleLogic.pxToEmu(widthPx).toString())
        aExt.setAttribute("cy", PoleLogic.pxToEmu(heightPx).toString())
        xfrm.appendChild(off)
        xfrm.appendChild(aExt)
        spPr.appendChild(xfrm)
        val prstGeom = doc.createElementNS(A_NS, "a:prstGeom")
        prstGeom.setAttribute("prst", "rect")
        prstGeom.appendChild(doc.createElementNS(A_NS, "a:avLst"))
        spPr.appendChild(prstGeom)
        pic.appendChild(spPr)

        anchor.appendChild(pic)
        anchor.appendChild(doc.createElementNS(XDR_NS, "xdr:clientData"))
        return anchor
    }

    private fun ensureJpegContentType(entries: MutableMap<String, ByteArray>) {
        val bytes = entries["[Content_Types].xml"] ?: return
        val doc = parseXml(bytes)
        val root = doc.documentElement
        val existing = childElements(root).any {
            it.localName == "Default" && it.getAttribute("Extension").equals("jpg", ignoreCase = true)
        }
        if (!existing) {
            val defEl = doc.createElementNS(root.namespaceURI, "Default")
            defEl.setAttribute("Extension", "jpg")
            defEl.setAttribute("ContentType", "image/jpeg")
            val firstChild = root.firstChild
            if (firstChild != null) root.insertBefore(defEl, firstChild) else root.appendChild(defEl)
            entries["[Content_Types].xml"] = serializeXml(doc)
        }
    }

    private fun ensureDrawingContentType(entries: MutableMap<String, ByteArray>, partName: String) {
        val bytes = entries["[Content_Types].xml"] ?: return
        val doc = parseXml(bytes)
        val root = doc.documentElement
        val existing = childElements(root).any {
            it.localName == "Override" && it.getAttribute("PartName") == partName
        }
        if (!existing) {
            val ov = doc.createElementNS(root.namespaceURI, "Override")
            ov.setAttribute("PartName", partName)
            ov.setAttribute("ContentType", DRAWING_CONTENT_TYPE)
            root.appendChild(ov)
            entries["[Content_Types].xml"] = serializeXml(doc)
        }
    }

    private fun createEmptyDrawingDoc(): Document {
        val xml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<xdr:wsDr xmlns:xdr="$XDR_NS" xmlns:a="$A_NS" xmlns:r="$REL_NS"/>"""
        return parseXml(xml.toByteArray(Charsets.UTF_8))
    }

    private fun createEmptyRelsDoc(): Document {
        val xml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="$PKG_REL_NS"/>"""
        return parseXml(xml.toByteArray(Charsets.UTF_8))
    }

    private fun maxExistingShapeId(wsDrRoot: Element): Int {
        var maxId = 1
        val nodes = wsDrRoot.getElementsByTagNameNS("*", "cNvPr")
        for (i in 0 until nodes.length) {
            val id = (nodes.item(i) as? Element)?.getAttribute("id")?.toIntOrNull() ?: continue
            if (id > maxId) maxId = id
        }
        return maxId
    }

    private fun nextAvailableRelId(relsRoot: Element): String {
        val used = HashSet<Int>()
        for (el in childElements(relsRoot)) {
            if (el.localName == "Relationship") {
                val id = el.getAttribute("Id")
                val num = Regex("^rId(\\d+)$").matchEntire(id)?.groupValues?.get(1)?.toIntOrNull()
                if (num != null) used.add(num)
            }
        }
        var n = 1
        while (n in used) n++
        return "rId$n"
    }

    private fun nextAvailableNumber(existingKeys: Set<String>, pattern: Regex): Int {
        var maxNum = 0
        for (k in existingKeys) {
            val n = pattern.matchEntire(k)?.groupValues?.get(1)?.toIntOrNull() ?: continue
            if (n > maxNum) maxNum = n
        }
        return maxNum + 1
    }

    private fun findRelTargetById(relsRoot: Element, relId: String): String? =
        childElements(relsRoot)
            .firstOrNull { it.localName == "Relationship" && it.getAttribute("Id") == relId }
            ?.getAttribute("Target")
            ?.ifBlank { null }

    private fun partRelsPathFor(partPath: String): String {
        val slash = partPath.lastIndexOf('/')
        return if (slash < 0) "_rels/$partPath.rels"
        else partPath.substring(0, slash) + "/_rels/" + partPath.substring(slash + 1) + ".rels"
    }

    private fun resolveRelativeZipPath(basePartPath: String, target: String): String {
        if (target.startsWith("/")) return target.trimStart('/')
        val baseSegments = basePartPath.split('/').dropLast(1).toMutableList()
        for (seg in target.split('/')) {
            when (seg) {
                "", "." -> Unit
                ".." -> if (baseSegments.isNotEmpty()) baseSegments.removeAt(baseSegments.lastIndex)
                else -> baseSegments.add(seg)
            }
        }
        return baseSegments.joinToString("/")
    }

    private fun textEl(doc: Document, ns: String, tagName: String, text: String): Element {
        val el = doc.createElementNS(ns, tagName)
        el.textContent = text
        return el
    }

    private fun childElements(parent: Element): List<Element> {
        val list = ArrayList<Element>()
        var node: Node? = parent.firstChild
        while (node != null) {
            if (node is Element) list.add(node)
            node = node.nextSibling
        }
        return list
    }

    private fun findFirstChildElement(parent: Element, localName: String): Element? {
        var node: Node? = parent.firstChild
        while (node != null) {
            if (node is Element && node.localName == localName) return node
            node = node.nextSibling
        }
        return null
    }

    private fun parseXml(bytes: ByteArray): Document {
        val factory = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = true
            try {
                setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true)
                setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
            } catch (_: Exception) {
                // Ignore unsupported parser flags on older Android runtimes
            }
        }
        return factory.newDocumentBuilder().parse(ByteArrayInputStream(bytes))
    }

    private fun serializeXml(doc: Document): ByteArray {
        val transformer = TransformerFactory.newInstance().newTransformer().apply {
            setOutputProperty(OutputKeys.ENCODING, "UTF-8")
            setOutputProperty(OutputKeys.STANDALONE, "yes")
            setOutputProperty(OutputKeys.INDENT, "no")
        }
        val writer = StringWriter()
        transformer.transform(DOMSource(doc), StreamResult(writer))
        return writer.toString().toByteArray(Charsets.UTF_8)
    }

    private fun escapeXml(input: String): String =
        input
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&apos;")
}
