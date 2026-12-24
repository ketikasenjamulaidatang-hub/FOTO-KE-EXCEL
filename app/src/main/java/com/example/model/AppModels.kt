package com.example.model

import android.net.Uri
import java.io.File

enum class ProcessMode(val label: String) {
    BATCH("Batch"),
    MANUAL("Manual ID"),
}

enum class FitMode(val label: String) {
    FIT("Fit (Proporsional)"),
    FILL_CROP("Fill / Crop"),
}

enum class AppDestination(val label: String) {
    PROCESS("Proses"),
    LOGS("Log & Hasil"),
    SETTINGS("Pengaturan"),
}

enum class LogLevel {
    INFO,
    SUCCESS,
    WARNING,
    ERROR,
}

data class LogEntry(
    val id: Long,
    val timestamp: String,
    val level: LogLevel,
    val message: String,
)

enum class AssetProfile(
    val key: String,
    val label: String,
    val defaultSheet: String,
    val defaultKeywords: Map<String, List<String>>,
) {
    TIANG_6M(
        key = "TIANG 6m",
        label = "TIANG 6m",
        defaultSheet = "PHOTO TIANG 6m",
        defaultKeywords = mapOf(
            "aksesoris" to listOf("aksesoris", "acc", "asesoris"),
            "label" to listOf("label", "label tiang", "label_tiang", "label-tiang"),
            "pondasi" to listOf("pondasi", "fondasi"),
            "full" to listOf("full", "keseluruhan", "full_keseluruhan", "full-keseluruhan"),
        ),
    ),
    TIANG_7M(
        key = "TIANG 7m",
        label = "TIANG 7m",
        defaultSheet = "FOTO TIANG 7m",
        defaultKeywords = mapOf(
            "aksesoris" to listOf("aksesoris", "acc", "asesoris"),
            "label" to listOf("label", "label tiang", "label_tiang", "label-tiang"),
            "pondasi" to listOf("pondasi", "fondasi"),
            "full" to listOf("full", "keseluruhan", "full_keseluruhan", "full-keseluruhan"),
        ),
    ),
    TIANG_8M(
        key = "TIANG 8m",
        label = "TIANG 8m",
        defaultSheet = "FOTO TIANG 8m",
        defaultKeywords = mapOf(
            "aksesoris" to listOf("aksesoris", "acc", "asesoris"),
            "label" to listOf("label", "label tiang", "label_tiang", "label-tiang"),
            "pondasi" to listOf("pondasi", "fondasi"),
            "full" to listOf("full", "keseluruhan", "full_keseluruhan", "full-keseluruhan"),
        ),
    ),
    TIANG_9M(
        key = "TIANG 9m",
        label = "TIANG 9m",
        defaultSheet = "FOTO TIANG 9m",
        defaultKeywords = mapOf(
            "aksesoris" to listOf("aksesoris", "acc", "asesoris"),
            "label" to listOf("label", "label tiang", "label_tiang", "label-tiang"),
            "pondasi" to listOf("pondasi", "fondasi"),
            "full" to listOf("full", "keseluruhan", "full_keseluruhan", "full-keseluruhan"),
        ),
    ),
    ODC(
        key = "ODC",
        label = "ODC",
        defaultSheet = "FOTO ODC",
        defaultKeywords = mapOf(
            "terbuka" to listOf("terbuka", "buka", "open", "door open", "pintu buka", "odc terbuka", "dalam", "inner"),
            "tertutup" to listOf("tertutup", "tutup", "close", "closed", "door close", "pintu tutup", "odc tertutup", "luar", "outer"),
            "aksesoris" to listOf("dalam", "port", "splitter", "panel", "aksesoris", "asesoris", "acc", "terbuka", "buka", "open"),
            "label" to listOf("label", "qr", "barcode", "id", "nama"),
            "pondasi" to listOf("pondasi", "fondasi", "pedestal", "bawah", "mounting"),
            "full" to listOf("full", "luar", "keseluruhan", "site", "lokasi", "tertutup", "tutup", "close", "closed"),
        ),
    ),
    ODP(
        key = "ODP",
        label = "ODP",
        defaultSheet = "FOTO ODP",
        defaultKeywords = mapOf(
            "terbuka" to listOf("terbuka", "buka", "open", "door open", "pintu buka", "odp terbuka", "dalam", "inner"),
            "tertutup" to listOf("tertutup", "tutup", "close", "closed", "door close", "pintu tutup", "odp tertutup", "luar", "outer"),
            "aksesoris" to listOf("dalam", "port", "adapter", "splitter", "aksesoris", "asesoris", "acc", "terbuka", "buka", "open"),
            "label" to listOf("label", "qr", "barcode", "id", "nama"),
            "pondasi" to listOf("tiang", "klem", "mounting", "pondasi", "fondasi"),
            "full" to listOf("full", "luar", "keseluruhan", "site", "lokasi", "tertutup", "tutup", "close", "closed"),
        ),
    );

    fun toColumnRules(): List<ColumnRule> = when (this) {
        ODC, ODP -> listOf(
            ColumnRule("B", "Terbuka", defaultKeywords["terbuka"].orEmpty(), categoryKey = "terbuka"),
            ColumnRule("C", "Tertutup", defaultKeywords["tertutup"].orEmpty(), categoryKey = "tertutup"),
            ColumnRule("D", "Label", defaultKeywords["label"].orEmpty(), categoryKey = "label"),
            ColumnRule("E", "Full", defaultKeywords["full"].orEmpty(), categoryKey = "full"),
        )
        else -> listOf(
            ColumnRule("B", "Aksesoris", defaultKeywords["aksesoris"].orEmpty(), categoryKey = "aksesoris"),
            ColumnRule("C", "Label", defaultKeywords["label"].orEmpty(), categoryKey = "label"),
            ColumnRule("D", "Pondasi", defaultKeywords["pondasi"].orEmpty(), categoryKey = "pondasi"),
            ColumnRule("E", "Full", defaultKeywords["full"].orEmpty(), categoryKey = "full"),
        )
    }
}

data class ColumnRule(
    val columnLetter: String,
    val title: String,
    val keywords: List<String>,
    val categoryKey: String = "",
) {
    val resolvedCategory: String
        get() = categoryKey.ifBlank {
            when (columnLetter.uppercase()) {
                "B" -> "aksesoris"
                "C" -> "label"
                "D" -> "pondasi"
                "E" -> "full"
                else -> title.lowercase().trim()
            }
        }

    companion object {
        val DEFAULT_RULES = AssetProfile.TIANG_6M.toColumnRules()
    }
}

enum class ThemeMode(val label: String) {
    SYSTEM("Sistem"),
    LIGHT("Terang"),
    DARK("Gelap"),
}

enum class ThemeAccent(val label: String) {
    OCEAN("Biru Samudra"),
    EMERALD("Hijau Zamrud"),
    SUNSET("Oranye Senja"),
    VIOLET("Ungu Modern"),
    CRIMSON("Merah Bata"),
}

data class AppSettings(
    val assetProfile: AssetProfile = AssetProfile.TIANG_6M,
    val defaultSheetName: String = AssetProfile.TIANG_6M.defaultSheet,
    val startRow: Int = 10,
    val fitMode: FitMode = FitMode.FIT,
    val jpegQuality: Int = 72,
    val maxPhotoKb: Int = 90,
    val dpiScale: Double = 1.0,
    val fallbackRowHeightPt: Double = 120.0,
    val fallbackColWidthChars: Double = 28.0,
    val autoRotateExif: Boolean = true,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val themeAccent: ThemeAccent = ThemeAccent.OCEAN,
    val columnRules: List<ColumnRule> = ColumnRule.DEFAULT_RULES,
)

data class SelectedWorkbook(
    val uri: Uri?,
    val displayName: String,
    val sizeBytes: Long,
    val sheetNames: List<String>,
    val detectedIds: List<String>,
    val detectedGroupSummary: String = "",
    val isSample: Boolean = false,
) {
    val stem: String
        get() = displayName.substringBeforeLast(".").ifBlank { "workbook" }
}

data class FolderScanSummary(
    val uri: Uri,
    val displayName: String,
    val subfolderCount: Int,
    val totalPhotoCount: Int,
    val sampleFolderNames: List<String>,
)

data class ScannedPhoto(
    val name: String,
    val stem: String,
    val ext: String,
    val parentName: String,
    val parentNorm: String,
    val stemNorm: String,
    val stemLower: String,
    val lastModified: Long,
    val documentUri: Uri,
)

data class ScannedFolder(
    val name: String,
    val uri: Uri,
    val photos: List<ScannedPhoto>,
)

data class ColumnMatchResult(
    val columnLetter: String,
    val ruleTitle: String,
    val inserted: Boolean,
    val sourceFileName: String? = null,
    val widthPx: Int = 0,
    val heightPx: Int = 0,
    val sizeBytes: Int = 0,
    val anchorCell: String? = null,
    val reason: String? = null,
)

data class RowProcessResult(
    val poleId: String,
    val rowNumber: Int,
    val folderFound: Boolean,
    val folderName: String? = null,
    val appendedRow: Boolean = false,
    val columns: List<ColumnMatchResult> = emptyList(),
) {
    val insertedCount: Int get() = columns.count { it.inserted }
    val missingCount: Int get() = columns.count { !it.inserted }.let { if (!folderFound && it == 0) 1 else it }
}

data class OutputResult(
    val file: File,
    val fileName: String,
    val sizeBytes: Long,
    val totalTargets: Int,
    val insertedPhotos: Int,
    val missingCount: Int,
    val sheetName: String,
    val finishedAtLabel: String,
)

enum class JobStatus {
    IDLE,
    RUNNING,
    DONE,
    ERROR,
}

data class MainUiState(
    val destination: AppDestination = AppDestination.PROCESS,
    val settings: AppSettings = AppSettings(),
    val selectedWorkbook: SelectedWorkbook? = null,
    val selectedFolder: FolderScanSummary? = null,
    val assetProfile: AssetProfile = AssetProfile.TIANG_6M,
    val sheetName: String = AssetProfile.TIANG_6M.defaultSheet,
    val startRowInput: String = "10",
    val mode: ProcessMode = ProcessMode.BATCH,
    val manualIdsInput: String = "",
    val jobStatus: JobStatus = JobStatus.IDLE,
    val isScanningWorkbook: Boolean = false,
    val isScanningFolder: Boolean = false,
    val progressFraction: Float = 0f,
    val progressMessage: String = "",
    val outputResult: OutputResult? = null,
    val rowResults: List<RowProcessResult> = emptyList(),
    val logs: List<LogEntry> = emptyList(),
    val snackbarMessage: String? = null,
)
