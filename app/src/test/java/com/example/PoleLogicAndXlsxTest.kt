package com.example

import android.net.Uri
import com.example.data.AppendedRowCell
import com.example.data.PendingCellImage
import com.example.data.PoleLogic
import com.example.data.XlsxEngine
import com.example.model.ColumnRule
import com.example.model.ScannedFolder
import com.example.model.ScannedPhoto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PoleLogicAndXlsxTest {
    @Test
    fun parseManualIds_splitsDeduplicatesAndTrims() {
        val parsed = PoleLogic.parseManualIds("  T01, T02;\nT03   T01\tT04, ")
        assertEquals(listOf("T01", "T02", "T03", "T04"), parsed)
    }

    @Test
    fun computeTargetMaxPx_matchesPythonFormula() {
        // row_h_pt = 120 -> (120 - 8) / 0.75 = 149.33 -> 149
        // col_w_chars = 28 -> 28 * 7.2 = 201.6 -> 202
        val (w, h) = PoleLogic.computeTargetMaxPx(120.0, 28.0)
        assertEquals(202, w)
        assertEquals(149, h)

        val (minW, minH) = PoleLogic.computeTargetMaxPx(5.0, 2.0)
        assertEquals(40, minW)
        assertEquals(40, minH)
    }

    @Test
    fun fitInside_preservesAspectAndDoesNotUpscale() {
        assertEquals(100 to 80, PoleLogic.fitInside(100, 80, 200, 150))
        val (w, h) = PoleLogic.fitInside(4000, 2000, 200, 150)
        assertEquals(200, w)
        assertEquals(100, h)
    }

    @Test
    fun columnLetterConversion_roundTrips() {
        assertEquals(0, PoleLogic.columnLetterToIndex("A"))
        assertEquals(1, PoleLogic.columnLetterToIndex("B"))
        assertEquals(4, PoleLogic.columnLetterToIndex("E"))
        assertEquals("A", PoleLogic.indexToColumnLetter(0))
        assertEquals("E", PoleLogic.indexToColumnLetter(4))
        assertEquals("AA", PoleLogic.indexToColumnLetter(26))
    }

    @Test
    fun findFolderAndBestPhoto_prefersExactThenSubstringAndNewestMtime() {
        val f1 = ScannedFolder("TIANG_T001_SITE_A", Uri.EMPTY, emptyList())
        val f2 = ScannedFolder(
            "T001",
            Uri.EMPTY,
            listOf(
                ScannedPhoto("acc_old.jpg", "acc_old", "jpg", 100L, Uri.EMPTY),
                ScannedPhoto("aksesoris_new.jpg", "aksesoris_new", "jpg", 500L, Uri.EMPTY),
                ScannedPhoto("notes.txt", "notes", "txt", 999L, Uri.EMPTY),
            ),
        )
        assertEquals("T001", PoleLogic.findFolderMatch(listOf(f1, f2), "T001")?.name)
        assertEquals("TIANG_T001_SITE_A", PoleLogic.findFolderMatch(listOf(f1), "t001")?.name)
        assertNull(PoleLogic.findFolderMatch(listOf(f1, f2), "ZZZ999"))

        val best = PoleLogic.chooseBestPhoto(f2.photos, ColumnRule.DEFAULT_RULES.first().keywords)
        assertNotNull(best)
        assertEquals("aksesoris_new.jpg", best?.name)
    }

    @Test
    fun xlsxEngine_createsTemplateInspectsAppendsAndEmbedsImages() {
        val template = XlsxEngine.createSampleTemplate(
            sheetName = "FOTO TIANG 7m",
            startRow = 10,
            sampleIds = listOf("T001", "T002"),
        )
        val preview = XlsxEngine.inspectWorkbook(template, "FOTO TIANG 7m", 10)
        assertEquals(listOf("FOTO TIANG 7m"), preview.sheetNames)
        assertEquals("FOTO TIANG 7m", preview.preferredSheetName)
        assertEquals(listOf("T001", "T002"), preview.detectedIds)

        val fakeJpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xD9.toByte())
        val updated = XlsxEngine.insertImagesIntoWorkbook(
            originalBytes = template,
            sheetName = "FOTO TIANG 7m",
            appendedRows = listOf(AppendedRowCell(12, "T999")),
            images = listOf(
                PendingCellImage(
                    rowNumber = 10,
                    columnIndex = 1,
                    jpegBytes = fakeJpeg,
                    widthPx = 180,
                    heightPx = 135,
                    imageName = "T001_B.jpg",
                ),
                PendingCellImage(
                    rowNumber = 12,
                    columnIndex = 2,
                    jpegBytes = fakeJpeg,
                    widthPx = 180,
                    heightPx = 135,
                    imageName = "T999_C.jpg",
                ),
            ),
            defaultRowHeightPt = 120.0,
        )

        val entries = XlsxEngine.readZipEntries(updated)
        assertTrue(entries.containsKey("xl/drawings/drawing1.xml"))
        assertTrue(entries.containsKey("xl/drawings/_rels/drawing1.xml.rels"))
        assertTrue(entries.containsKey("xl/worksheets/_rels/sheet1.xml.rels"))
        assertTrue(entries.containsKey("xl/media/foto_tiang_1.jpg"))
        assertTrue(entries.containsKey("xl/media/foto_tiang_2.jpg"))

        val drawingXml = entries.getValue("xl/drawings/drawing1.xml").toString(Charsets.UTF_8)
        assertTrue(drawingXml.contains("oneCellAnchor"))
        assertTrue(drawingXml.contains("T001_B.jpg"))
        assertTrue(drawingXml.contains("T999_C.jpg"))

        val sheetXml = entries.getValue("xl/worksheets/sheet1.xml").toString(Charsets.UTF_8)
        assertTrue(sheetXml.contains("<drawing"))

        val contentTypes = entries.getValue("[Content_Types].xml").toString(Charsets.UTF_8)
        assertTrue(contentTypes.contains("drawing+xml"))
        assertTrue(contentTypes.contains("image/jpeg"))

        val reInspected = XlsxEngine.inspectWorkbook(updated, "FOTO TIANG 7m", 10)
        assertEquals(listOf("T001", "T002", "T999"), reInspected.detectedIds)
    }
}
