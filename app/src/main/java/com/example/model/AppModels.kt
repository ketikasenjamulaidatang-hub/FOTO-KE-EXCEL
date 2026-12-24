package com.example.model

import android.net.Uri
import java.io.File

enum class ProcessMode(val label: String) {
    BATCH("Batch"),
    MANUAL("Manual ID"),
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

data class ColumnRule(
    val columnLetter: String,
    val title: String,
    val keywords: List<String>,
) {
    companion object {
        val DEFAULT_RULES = listOf(
            ColumnRule("B", "Aksesoris", listOf("aksesoris", "acc")),
            ColumnRule("C", "Label Tiang", listOf("label", "label tiang", "id tiang")),
            ColumnRule("D", "Pondasi", listOf("pondasi", "fondasi")),
            ColumnRule("E", "Full Keseluruhan", listOf("full", "keseluruhan", "full keseluruhan")),
        )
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
    val defaultSheetName: String = "FOTO TIANG 7m",
    val startRow: Int = 10,
    val jpegQuality: Int = 80,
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
    val missingCount: Int get() = if (!folderFound) 1 else columns.count { !it.inserted }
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
    val sheetName: String = "FOTO TIANG 7m",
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
