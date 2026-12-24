package com.example

import android.net.Uri
import com.example.data.AppendedRowCell
import com.example.data.PendingCellImage
import com.example.data.PoleLogic
import com.example.data.XlsxEngine
import com.example.model.AssetProfile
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
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PoleLogicAndXlsxTest {
    private fun photo(name: String, parent: String, mtime: Long, uriSuffix: String): ScannedPhoto {
        val stem = name.substringBeforeLast('.')
        val ext = name.substringAfterLast('.')
        return ScannedPhoto(
            name = name,
            stem = stem,
            ext = ext,
            parentName = parent,
            parentNorm = PoleLogic.normId(parent),
            stemNorm = PoleLogic.normId(stem),
            stemLower = stem.lowercase(),
            lastModified = mtime,
            documentUri = Uri.parse("content://test/$uriSuffix"),
        )
    }

    @Test
    fun normId_and_parseManualIds_workCorrectly() {
        assertEquals("t001a", PoleLogic.normId("T-001 _A"))
        assertEquals(
            listOf("T01", "T02", "T03", "T04"),
            PoleLogic.parseManualIds("  T01, T02;\nT03   T01\tT04, "),
        )
    }

    @Test
    fun computeTargetMaxPx_matchesFtthV5Formula() {
        // wChar = 28 -> totalW = 28 * 7 + 5 = 201 -> 201 - 12 = 189
        // hPt = 120 -> totalH = 120 * 96 / 72 = 160 -> 160 - 12 = 148
        val (w, h) = PoleLogic.computeTargetMaxPx(120.0, 28.0, padPx = 6, dpiScale = 1.0)
        assertEquals(189, w)
        assertEquals(148, h)
    }

    @Test
    fun fitInside_preservesAspectAndNeverUpscales() {
        assertEquals(100 to 80, PoleLogic.fitInside(100, 80, 200, 150))
        val (w, h) = PoleLogic.fitInside(4000, 2000, 200, 150)
        assertEquals(200, w)
        assertEquals(100, h)
    }

    @Test
    fun indexedMatcher_matchesAllFourCategoriesCleanlyWithoutDuplicates() {
        val index = listOf(
            photo("aksesoris_01.jpg", "T-001", 100L, "1"),
            photo("label_tiang.jpg", "T-001", 200L, "2"),
            photo("pondasi_baru.jpg", "T-001", 300L, "3"),
            photo("full_keseluruhan.jpg", "T-001", 400L, "4"),
            photo("aksesoris_old.jpg", "T-001", 50L, "5"),
        )
        val kw = AssetProfile.TIANG_6M.defaultKeywords
        val used = HashSet<String>()

        val p1 = PoleLogic.chooseBestIndexedPhoto(index, "T001", kw.getValue("aksesoris"), used)
        assertEquals("aksesoris_01.jpg", p1?.name)
        used.add(p1!!.documentUri.toString())

        val p2 = PoleLogic.chooseBestIndexedPhoto(index, "T001", kw.getValue("label"), used)
        assertEquals("label_tiang.jpg", p2?.name)
        used.add(p2!!.documentUri.toString())

        val p3 = PoleLogic.chooseBestIndexedPhoto(index, "T001", kw.getValue("pondasi"), used)
        assertEquals("pondasi_baru.jpg", p3?.name)
        used.add(p3!!.documentUri.toString())

        val p4 = PoleLogic.chooseBestIndexedPhoto(index, "T001", kw.getValue("full"), used)
        assertEquals("full_keseluruhan.jpg", p4?.name)
    }

    @Test
    fun findFolderMatch_normalizesSeparators() {
        val f1 = ScannedFolder("TIANG-T_001", Uri.EMPTY, emptyList())
        assertNotNull(PoleLogic.findFolderMatch(listOf(f1), "T001"))
        assertNull(PoleLogic.findFolderMatch(listOf(f1), "ZZZ999"))
    }

    @Test
    fun xlsxEngine_embedsAllFourPhotosCenteredAndReplacesDuplicatesOnRerun() {
        val template = XlsxEngine.createSampleTemplate(
            sheetName = "PHOTO TIANG 6m",
            startRow = 10,
            rules = AssetProfile.TIANG_6M.toColumnRules(),
            sampleIds = listOf("T001", "T002"),
        )
        val inspection = XlsxEngine.readSheetInspection(template, "PHOTO TIANG 6m", 10)
        assertEquals(listOf("T001", "T002"), inspection.rowById.keys.toList())
        assertEquals(1, inspection.columnGroups.size)
        val cols = inspection.columnGroups.first().columns
        assertEquals("B", cols["aksesoris"])
        assertEquals("C", cols["label"])
        assertEquals("D", cols["pondasi"])
        assertEquals("E", cols["full"])

        val fakeJpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xD9.toByte())
        val images = listOf("aksesoris" to "B", "label" to "C", "pondasi" to "D", "full" to "E")
            .mapIndexed { idx, (cat, colLetter) ->
                val box = XlsxEngine.getMergedBoxPx(inspection, 10, colLetter)
                PendingCellImage(
                    anchorRow1Based = box.anchorRow1Based,
                    anchorCol0Based = box.anchorCol0Based,
                    anchorCellRef = box.anchorCell,
                    jpegBytes = fakeJpeg,
                    displayWidthPx = 150,
                    displayHeightPx = 112,
                    colOffsetPx = PoleLogic.computeCenteredOffsetPx(box.totalWidthPx, 150),
                    rowOffsetPx = PoleLogic.computeCenteredOffsetPx(box.totalHeightPx, 112),
                    imageName = "T001_${cat}_${idx + 1}.jpg",
                )
            }

        val firstOut = XlsxEngine.insertImagesIntoWorkbook(
            originalBytes = template,
            sheetName = "PHOTO TIANG 6m",
            appendedRows = listOf(AppendedRowCell(12, 0, "T999")),
            images = images,
            defaultRowHeightPt = 120.0,
        )

        val entries1 = XlsxEngine.readZipEntries(firstOut)
        val drawing1 = entries1.getValue("xl/drawings/drawing1.xml").toString(Charsets.UTF_8)
        assertEquals(4, Regex("<xdr:oneCellAnchor>").findAll(drawing1).count())
        assertTrue(drawing1.contains("T001_aksesoris_1.jpg"))
        assertTrue(drawing1.contains("T001_label_2.jpg"))
        assertTrue(drawing1.contains("T001_pondasi_3.jpg"))
        assertTrue(drawing1.contains("T001_full_4.jpg"))

        // Verify exact same centered offsets across all 4 equal-width columns (B, C, D, E)
        val colOffs = Regex("<xdr:colOff>(\\d+)</xdr:colOff>").findAll(drawing1).map { it.groupValues[1] }.toList()
        val rowOffs = Regex("<xdr:rowOff>(\\d+)</xdr:rowOff>").findAll(drawing1).map { it.groupValues[1] }.toList()
        assertEquals(4, colOffs.size)
        assertEquals(1, colOffs.toSet().size)
        assertEquals(1, rowOffs.toSet().size)

        // Re-running on same anchor replaces instead of stacking duplicates
        val secondOut = XlsxEngine.insertImagesIntoWorkbook(
            originalBytes = firstOut,
            sheetName = "PHOTO TIANG 6m",
            appendedRows = emptyList(),
            images = images,
            defaultRowHeightPt = 120.0,
        )
        val drawing2 = XlsxEngine.readZipEntries(secondOut).getValue("xl/drawings/drawing1.xml").toString(Charsets.UTF_8)
        assertEquals(4, Regex("<xdr:oneCellAnchor>").findAll(drawing2).count())
    }

    @Test
    fun indexedMatcher_matchesNestedSubfoldersAndHeicFiles() {
        val index = listOf(
            photo("IMG_001.heic", "BLA-W1-060001/01_Aksesoris_Tiang", 100L, "n1"),
            photo("IMG_002.jpg", "BLA-W1-060001/Label", 200L, "n2"),
            photo("IMG_003.webp", "BLA-W1-060001/Pondasi", 300L, "n3"),
            photo("IMG_004.png", "BLA-W1-060001/Full", 400L, "n4"),
        )
        val kw = AssetProfile.TIANG_7M.defaultKeywords
        assertEquals("IMG_001.heic", PoleLogic.chooseBestIndexedPhoto(index, "BLA_W1_060001", kw.getValue("aksesoris"))?.name)
        assertEquals("IMG_002.jpg", PoleLogic.chooseBestIndexedPhoto(index, "BLA_W1_060001", kw.getValue("label"))?.name)
        assertEquals("IMG_003.webp", PoleLogic.chooseBestIndexedPhoto(index, "BLA_W1_060001", kw.getValue("pondasi"))?.name)
        assertEquals("IMG_004.png", PoleLogic.chooseBestIndexedPhoto(index, "BLA_W1_060001", kw.getValue("full"))?.name)
        assertEquals(4, PoleLogic.photosForId(index, "BLA_W1_060001").size)
    }

    @Test
    fun xlsxEngine_insertImagesIntoWorkbookToFile_streamsTempJpegFilesCleanly() {
        val template = XlsxEngine.createSampleTemplate(
            sheetName = "FOTO TIANG 7m",
            startRow = 10,
            rules = AssetProfile.TIANG_7M.toColumnRules(),
            sampleIds = listOf("BLA_W1_060001"),
        )
        val inspection = XlsxEngine.readSheetInspection(template, "FOTO TIANG 7m", 10)
        val tmpDir = kotlin.io.path.createTempDirectory("ftth_test_").toFile()
        try {
            val tmpJpg = File(tmpDir, "sample.jpg").apply {
                writeBytes(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xD9.toByte()))
            }
            val box = XlsxEngine.getMergedBoxPx(inspection, 10, "B")
            val outFile = File(tmpDir, "result_output.xlsx")

            XlsxEngine.insertImagesIntoWorkbookToFile(
                originalBytes = template,
                sheetName = "FOTO TIANG 7m",
                appendedRows = emptyList(),
                images = listOf(
                    PendingCellImage(
                        anchorRow1Based = box.anchorRow1Based,
                        anchorCol0Based = box.anchorCol0Based,
                        anchorCellRef = box.anchorCell,
                        displayWidthPx = 120,
                        displayHeightPx = 90,
                        colOffsetPx = 10,
                        rowOffsetPx = 10,
                        imageName = "BLA_W1_060001_aksesoris.jpg",
                        jpegFile = tmpJpg,
                    )
                ),
                defaultRowHeightPt = 120.0,
                outputFile = outFile,
            )

            assertTrue(outFile.exists() && outFile.length() > 0L)
            val entries = XlsxEngine.readZipEntries(outFile.readBytes())
            val drawing = entries.getValue("xl/drawings/drawing1.xml").toString(Charsets.UTF_8)
            assertEquals(1, Regex("<xdr:oneCellAnchor>").findAll(drawing).count())
            assertTrue(entries.keys.any { it.startsWith("xl/media/foto_tiang_") && it.endsWith(".jpg") })
        } finally {
            tmpDir.deleteRecursively()
        }
    }

    @Test
    fun odcAndOdp_matchTerbukaTertutupWithoutPrefixCollision() {
        val index = listOf(
            photo("ODC_terbuka.jpg", "ODC/WI-RBG-CJ.KNM-001", 100L, "odc_open"),
            photo("ODC_tertutup.jpg", "ODC/WI-RBG-CJ.KNM-001", 200L, "odc_close"),
            photo("IMG_001.jpg", "ODP/WI-RBG-CJ.KNM-001-L1/Terbuka", 300L, "l1_open"),
            photo("IMG_002.jpg", "ODP/WI-RBG-CJ.KNM-001-L1/Tertutup", 400L, "l1_close"),
            photo("WI-RBG-CJ.KNM-001-L2_buka.jpg", "ODP", 500L, "l2_open"),
            photo("WI-RBG-CJ.KNM-001-L2_tutup.jpg", "ODP", 600L, "l2_close"),
            photo("WI-RBG-CJ.KNM-001-L3_open.jpg", "ODP", 700L, "l3_open"),
            photo("WI-RBG-CJ.KNM-001-L3_close.jpg", "ODP", 800L, "l3_close"),
            photo("WI-RBG-CJ.KNM-001-L4_terbuka.jpg", "ODP", 900L, "l4_open"),
            photo("WI-RBG-CJ.KNM-001-L4_tertutup.jpg", "ODP", 1000L, "l4_close"),
        )

        val odcKw = AssetProfile.ODC.defaultKeywords
        val odpKw = AssetProfile.ODP.defaultKeywords

        assertEquals(
            "ODC_terbuka.jpg",
            PoleLogic.chooseBestIndexedPhoto(index, "WI-RBG-CJ.KNM-001", odcKw.getValue("terbuka"))?.name,
        )
        assertEquals(
            "ODC_tertutup.jpg",
            PoleLogic.chooseBestIndexedPhoto(index, "WI-RBG-CJ.KNM-001", odcKw.getValue("tertutup"))?.name,
        )
        // Ensure ODC `WI-RBG-CJ.KNM-001` NEVER picks ODP `-L1..L4` files!
        assertEquals(2, PoleLogic.photosForId(index, "WI-RBG-CJ.KNM-001").size)
        val odpOnly = index.filter { it.parentName.startsWith("ODP") }
        assertNull(PoleLogic.chooseBestIndexedPhoto(odpOnly, "WI-RBG-CJ.KNM-001", odcKw.getValue("terbuka")))

        assertEquals("IMG_001.jpg", PoleLogic.chooseBestIndexedPhoto(index, "WI-RBG-CJ.KNM-001-L1", odpKw.getValue("terbuka"))?.name)
        assertEquals("IMG_002.jpg", PoleLogic.chooseBestIndexedPhoto(index, "WI-RBG-CJ.KNM-001-L1", odpKw.getValue("tertutup"))?.name)
        assertEquals("WI-RBG-CJ.KNM-001-L2_buka.jpg", PoleLogic.chooseBestIndexedPhoto(index, "WI-RBG-CJ.KNM-001-L2", odpKw.getValue("terbuka"))?.name)
        assertEquals("WI-RBG-CJ.KNM-001-L2_tutup.jpg", PoleLogic.chooseBestIndexedPhoto(index, "WI-RBG-CJ.KNM-001-L2", odpKw.getValue("tertutup"))?.name)
        assertEquals("WI-RBG-CJ.KNM-001-L3_open.jpg", PoleLogic.chooseBestIndexedPhoto(index, "WI-RBG-CJ.KNM-001-L3", odpKw.getValue("terbuka"))?.name)
        assertEquals("WI-RBG-CJ.KNM-001-L3_close.jpg", PoleLogic.chooseBestIndexedPhoto(index, "WI-RBG-CJ.KNM-001-L3", odpKw.getValue("tertutup"))?.name)
        assertEquals("WI-RBG-CJ.KNM-001-L4_terbuka.jpg", PoleLogic.chooseBestIndexedPhoto(index, "WI-RBG-CJ.KNM-001-L4", odpKw.getValue("terbuka"))?.name)
        assertEquals("WI-RBG-CJ.KNM-001-L4_tertutup.jpg", PoleLogic.chooseBestIndexedPhoto(index, "WI-RBG-CJ.KNM-001-L4", odpKw.getValue("tertutup"))?.name)
    }

    @Test
    fun tiang7And9_andOdcOdp_headersAndSheetsAreRecognizedCleanly() {
        assertTrue(PoleLogic.isIdColumnHeader("ID TIANG"))
        assertTrue(PoleLogic.isIdColumnHeader("ID TIANG 7M"))
        assertTrue(PoleLogic.isIdColumnHeader("ID TIANG 9M"))
        assertTrue(PoleLogic.isIdColumnHeader("ID ODC"))
        assertTrue(PoleLogic.isIdColumnHeader("ID ODP"))
        assertTrue(PoleLogic.isIdColumnHeader("KODE ODP"))

        assertEquals("terbuka", PoleLogic.categoryForHeader("FOTO ODC TERBUKA"))
        assertEquals("tertutup", PoleLogic.categoryForHeader("FOTO ODC TERTUTUP"))
        assertEquals("terbuka", PoleLogic.categoryForHeader("ODP TERBUKA"))
        assertEquals("tertutup", PoleLogic.categoryForHeader("ODP TERTUTUP"))

        assertEquals(
            "PHOTO TIANG 7m",
            XlsxEngine.findBestSheetName(listOf("COVER", "PHOTO TIANG 7m"), AssetProfile.TIANG_7M.defaultSheet, AssetProfile.TIANG_7M.key),
        )
        assertEquals(
            "TIANG 9M",
            XlsxEngine.findBestSheetName(listOf("COVER", "TIANG 9M"), AssetProfile.TIANG_9M.defaultSheet, AssetProfile.TIANG_9M.key),
        )
        assertEquals(
            "PHOTO ODC",
            XlsxEngine.findBestSheetName(listOf("COVER", "PHOTO ODC"), AssetProfile.ODC.defaultSheet, AssetProfile.ODC.key),
        )
        assertEquals(
            "ODP",
            XlsxEngine.findBestSheetName(listOf("COVER", "ODP"), AssetProfile.ODP.defaultSheet, AssetProfile.ODP.key),
        )

        // Separate ODP template with Terbuka/Tertutup headers & IDs starting at row 5
        val odpTemplate = XlsxEngine.createSampleTemplate(
            sheetName = "FOTO ODP",
            startRow = 5,
            rules = AssetProfile.ODP.toColumnRules(),
            sampleIds = listOf("WI-RBG-CJ.KNM-001-L1", "WI-RBG-CJ.KNM-001-L2"),
        )
        val insp = XlsxEngine.readSheetInspection(odpTemplate, "FOTO ODP", startRow = 10, fallbackRules = AssetProfile.ODP.toColumnRules())
        assertEquals(listOf("WI-RBG-CJ.KNM-001-L1", "WI-RBG-CJ.KNM-001-L2"), insp.rowById.keys.toList())
        assertEquals("B", insp.columnGroups.first().columns["terbuka"])
        assertEquals("C", insp.columnGroups.first().columns["tertutup"])
    }
}
