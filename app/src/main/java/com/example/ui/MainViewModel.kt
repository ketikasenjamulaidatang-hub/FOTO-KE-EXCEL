package com.example.ui

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AppendedRowCell
import com.example.data.DocumentScanner
import com.example.data.ExcelShareHelper
import com.example.data.ImageProcessor
import com.example.data.PendingCellImage
import com.example.data.PoleLogic
import com.example.data.SettingsRepository
import com.example.data.XlsxEngine
import com.example.model.AppDestination
import com.example.model.AppSettings
import com.example.model.ColumnMatchResult
import com.example.model.ColumnRule
import com.example.model.FolderScanSummary
import com.example.model.JobStatus
import com.example.model.LogEntry
import com.example.model.LogLevel
import com.example.model.MainUiState
import com.example.model.OutputResult
import com.example.model.ProcessMode
import com.example.model.RowProcessResult
import com.example.model.ScannedFolder
import com.example.model.SelectedWorkbook
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val settingsRepository = SettingsRepository(application)
    private val timeFormat = SimpleDateFormat("HH:mm:ss", Locale.getDefault())

    private val _uiState = MutableStateFlow(MainUiState())
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    private var workbookBytes: ByteArray? = null
    private var cachedFolders: List<ScannedFolder> = emptyList()
    private var logSequence = 0L

    init {
        viewModelScope.launch {
            val saved = settingsRepository.settingsFlow.first()
            _uiState.update { state ->
                state.copy(
                    settings = saved,
                    sheetName = saved.defaultSheetName,
                    startRowInput = saved.startRow.toString(),
                )
            }
            settingsRepository.settingsFlow.collect { latest ->
                _uiState.update { it.copy(settings = latest) }
            }
        }
        appendLog(LogLevel.INFO, "Siap. Pilih template Excel (.xlsx) dan folder induk foto untuk memulai.")
    }

    fun selectDestination(destination: AppDestination) {
        _uiState.update { it.copy(destination = destination) }
    }

    fun setMode(mode: ProcessMode) {
        _uiState.update { it.copy(mode = mode) }
    }

    fun setManualIdsInput(raw: String) {
        _uiState.update { it.copy(manualIdsInput = raw) }
    }

    fun setSheetName(name: String) {
        _uiState.update { it.copy(sheetName = name) }
        val bytes = workbookBytes ?: return
        val startRow = _uiState.value.startRowInput.toIntOrNull() ?: _uiState.value.settings.startRow
        if (_uiState.value.selectedWorkbook?.sheetNames?.contains(name) == true) {
            refreshDetectedIds(bytes, name, startRow)
        }
    }

    fun setStartRowInput(value: String) {
        val digitsOnly = value.filter { it.isDigit() }
        _uiState.update { it.copy(startRowInput = digitsOnly) }
        val parsed = digitsOnly.toIntOrNull()
        val bytes = workbookBytes
        val sheet = _uiState.value.sheetName.trim()
        if (parsed != null && parsed >= 1 && bytes != null && sheet.isNotEmpty()) {
            refreshDetectedIds(bytes, sheet, parsed)
        }
    }

    fun consumeSnackbar() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }

    fun showMessage(message: String) {
        _uiState.update { it.copy(snackbarMessage = message) }
    }

    fun clearLogs() {
        _uiState.update { it.copy(logs = emptyList(), rowResults = emptyList()) }
    }

    fun getLogsPlainText(): String {
        return _uiState.value.logs.joinToString("\n") { "[${it.timestamp}] ${it.message}" }
    }

    fun onExcelPicked(uri: Uri) {
        val app = getApplication<Application>()
        viewModelScope.launch {
            _uiState.update { it.copy(isScanningWorkbook = true) }
            try {
                try {
                    app.contentResolver.takePersistableUriPermission(
                        uri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION,
                    )
                } catch (_: SecurityException) {
                    // Some providers grant temporary read only
                }

                val result = withContext(Dispatchers.IO) {
                    val name = DocumentScanner.queryDisplayName(app.contentResolver, uri)
                    val bytes = app.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                        ?: throw IllegalStateException("Tidak dapat membaca file Excel.")
                    val startRow = _uiState.value.startRowInput.toIntOrNull()
                        ?: _uiState.value.settings.startRow
                    val preferredSheet = _uiState.value.sheetName.trim()
                        .ifBlank { _uiState.value.settings.defaultSheetName }
                    val preview = XlsxEngine.inspectWorkbook(bytes, preferredSheet, startRow)
                    Triple(name, bytes, preview)
                }

                val (name, bytes, preview) = result
                workbookBytes = bytes
                _uiState.update {
                    it.copy(
                        isScanningWorkbook = false,
                        sheetName = preview.preferredSheetName,
                        selectedWorkbook = SelectedWorkbook(
                            uri = uri,
                            displayName = name,
                            sizeBytes = bytes.size.toLong(),
                            sheetNames = preview.sheetNames,
                            detectedIds = preview.detectedIds,
                            isSample = false,
                        ),
                        outputResult = null,
                    )
                }
                appendLog(
                    LogLevel.INFO,
                    "Template dimuat: $name • Sheet '${preview.preferredSheetName}' (${preview.detectedIds.size} ID terdeteksi).",
                )
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isScanningWorkbook = false,
                        snackbarMessage = "Gagal membaca Excel: ${e.message}",
                    )
                }
                appendLog(LogLevel.ERROR, "Gagal membaca file Excel: ${e.message}")
            }
        }
    }

    fun generateSampleTemplate() {
        val state = _uiState.value
        val sheet = state.sheetName.trim().ifBlank { state.settings.defaultSheetName }
        val startRow = state.startRowInput.toIntOrNull()?.coerceAtLeast(2) ?: 10
        val rules = state.settings.columnRules
        val app = getApplication<Application>()

        viewModelScope.launch {
            _uiState.update { it.copy(isScanningWorkbook = true) }
            try {
                val (bytes, sampleFile, preview) = withContext(Dispatchers.IO) {
                    val sampleIds = listOf("T001", "T002", "T003", "T004", "T005")
                    val generated = XlsxEngine.createSampleTemplate(
                        sheetName = sheet,
                        startRow = startRow,
                        rules = rules,
                        sampleIds = sampleIds,
                    )
                    val file = ExcelShareHelper.saveToCache(
                        app,
                        "excel_templates",
                        "template_foto_tiang.xlsx",
                        generated,
                    )
                    val insp = XlsxEngine.inspectWorkbook(generated, sheet, startRow)
                    Triple(generated, file, insp)
                }

                workbookBytes = bytes
                _uiState.update {
                    it.copy(
                        isScanningWorkbook = false,
                        sheetName = preview.preferredSheetName,
                        startRowInput = startRow.toString(),
                        selectedWorkbook = SelectedWorkbook(
                            uri = ExcelShareHelper.uriForFile(app, sampleFile),
                            displayName = sampleFile.name,
                            sizeBytes = bytes.size.toLong(),
                            sheetNames = preview.sheetNames,
                            detectedIds = preview.detectedIds,
                            isSample = true,
                        ),
                        snackbarMessage = "Template contoh '${sampleFile.name}' siap dipakai.",
                    )
                }
                appendLog(
                    LogLevel.SUCCESS,
                    "Template contoh dibuat: ${sampleFile.name} (sheet '${preview.preferredSheetName}', ${preview.detectedIds.size} ID).",
                )
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isScanningWorkbook = false,
                        snackbarMessage = "Gagal membuat template contoh: ${e.message}",
                    )
                }
            }
        }
    }

    fun exportCurrentWorkbookToUri(destinationUri: Uri) {
        val output = _uiState.value.outputResult
        val app = getApplication<Application>()
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    if (output != null && output.file.exists()) {
                        ExcelShareHelper.copyFileToUri(app, output.file, destinationUri)
                    } else {
                        val bytes = workbookBytes
                            ?: throw IllegalStateException("Tidak ada file Excel untuk disimpan.")
                        app.contentResolver.openOutputStream(destinationUri)?.use { it.write(bytes) }
                            ?: throw IllegalStateException("Tidak dapat membuka tujuan penyimpanan.")
                    }
                }
                _uiState.update { it.copy(snackbarMessage = "File berhasil disimpan.") }
                appendLog(LogLevel.SUCCESS, "File berhasil diekspor ke penyimpanan perangkat.")
            } catch (e: Exception) {
                _uiState.update { it.copy(snackbarMessage = "Gagal menyimpan: ${e.message}") }
                appendLog(LogLevel.ERROR, "Gagal menyimpan file: ${e.message}")
            }
        }
    }

    fun onFolderPicked(treeUri: Uri) {
        val app = getApplication<Application>()
        viewModelScope.launch {
            _uiState.update { it.copy(isScanningFolder = true) }
            try {
                try {
                    app.contentResolver.takePersistableUriPermission(
                        treeUri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION,
                    )
                } catch (_: SecurityException) {
                    // Best-effort persistence
                }

                val (folderName, folders) = withContext(Dispatchers.IO) {
                    val name = DocumentScanner.queryTreeDisplayName(app.contentResolver, treeUri)
                    val scanned = DocumentScanner.scanPoleFolders(app.contentResolver, treeUri)
                    name to scanned
                }

                cachedFolders = folders
                val totalPhotos = folders.sumOf { it.photos.size }
                _uiState.update {
                    it.copy(
                        isScanningFolder = false,
                        selectedFolder = FolderScanSummary(
                            uri = treeUri,
                            displayName = folderName,
                            subfolderCount = folders.size,
                            totalPhotoCount = totalPhotos,
                            sampleFolderNames = folders.take(8).map { f -> f.name },
                        ),
                    )
                }
                appendLog(
                    LogLevel.INFO,
                    "Folder induk dipindai: '$folderName' • ${folders.size} subfolder ID • $totalPhotos file foto.",
                )
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isScanningFolder = false,
                        snackbarMessage = "Gagal memindai folder: ${e.message}",
                    )
                }
                appendLog(LogLevel.ERROR, "Gagal memindai folder foto: ${e.message}")
            }
        }
    }

    fun startProcess() {
        val state = _uiState.value
        if (state.jobStatus == JobStatus.RUNNING) return

        val bytes = workbookBytes
        val wbInfo = state.selectedWorkbook
        if (bytes == null || wbInfo == null) {
            _uiState.update { it.copy(snackbarMessage = "Pilih file template Excel (.xlsx) terlebih dahulu.") }
            return
        }
        if (state.selectedFolder == null) {
            _uiState.update { it.copy(snackbarMessage = "Pilih folder induk foto terlebih dahulu.") }
            return
        }
        val sheet = state.sheetName.trim()
        if (sheet.isEmpty()) {
            _uiState.update { it.copy(snackbarMessage = "Nama sheet tidak boleh kosong.") }
            return
        }
        val startRow = state.startRowInput.toIntOrNull()
        if (startRow == null || startRow < 1) {
            _uiState.update { it.copy(snackbarMessage = "Baris awal harus berupa angka ≥ 1.") }
            return
        }
        val rules = state.settings.columnRules
        if (rules.isEmpty()) {
            _uiState.update { it.copy(snackbarMessage = "Minimal harus ada 1 aturan pemetaan kolom.") }
            return
        }

        val manualIds = if (state.mode == ProcessMode.MANUAL) {
            val parsed = PoleLogic.parseManualIds(state.manualIdsInput)
            if (parsed.isEmpty()) {
                _uiState.update { it.copy(snackbarMessage = "Masukkan minimal 1 ID manual.") }
                return
            }
            parsed
        } else {
            emptyList()
        }

        val app = getApplication<Application>()
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    jobStatus = JobStatus.RUNNING,
                    progressFraction = 0.02f,
                    progressMessage = "Membaca struktur sheet '$sheet'…",
                    rowResults = emptyList(),
                    outputResult = null,
                )
            }
            appendLog(LogLevel.INFO, "=== Mulai proses (${state.mode.label}) • Sheet: $sheet ===")

            try {
                val settings = state.settings
                val outcome = withContext(Dispatchers.IO) {
                    val inspection = XlsxEngine.readSheetInspection(bytes, sheet, startRow)

                    // Build target list mirroring Python script logic
                    val appendedRows = ArrayList<AppendedRowCell>()
                    val targets: List<Triple<Int, String, Boolean>> = if (state.mode == ProcessMode.MANUAL) {
                        var nextRow = maxOf(inspection.maxRow + 1, startRow)
                        manualIds.map { mid ->
                            val existingRow = inspection.rowById[mid]
                                ?: inspection.rowById.entries.firstOrNull { it.key.equals(mid, ignoreCase = true) }?.value
                            if (existingRow != null) {
                                Triple(existingRow, mid, false)
                            } else {
                                val r = nextRow++
                                appendedRows.add(AppendedRowCell(r, mid))
                                Triple(r, mid, true)
                            }
                        }
                    } else {
                        inspection.rowById.entries.map { (id, r) -> Triple(r, id, false) }
                    }

                    if (targets.isEmpty()) {
                        throw IllegalStateException("Tidak ada ID tiang ditemukan mulai baris $startRow di sheet '$sheet'.")
                    }

                    val pendingImages = ArrayList<PendingCellImage>()
                    val rowResults = ArrayList<RowProcessResult>()
                    var insertedCount = 0
                    var missingCount = 0

                    targets.forEachIndexed { idx, (rowNum, poleId, isAppended) ->
                        val frac = (idx.toFloat() / targets.size.toFloat()) * 0.85f + 0.05f
                        withContext(Dispatchers.Main) {
                            _uiState.update {
                                it.copy(
                                    progressFraction = frac,
                                    progressMessage = "Memproses $poleId (${idx + 1}/${targets.size})",
                                )
                            }
                        }

                        val folderMatch = PoleLogic.findFolderMatch(cachedFolders, poleId)
                        if (folderMatch == null) {
                            missingCount++
                            rowResults.add(
                                RowProcessResult(
                                    poleId = poleId,
                                    rowNumber = rowNum,
                                    folderFound = false,
                                    appendedRow = isAppended,
                                )
                            )
                            appendLogFromBackground(LogLevel.WARNING, "[MISS] $poleId: folder tidak ditemukan")
                            return@forEachIndexed
                        }

                        val rowHeightPt = inspection.rowHeightsPt[rowNum] ?: settings.fallbackRowHeightPt
                        val colMatches = ArrayList<ColumnMatchResult>()

                        for (rule in rules) {
                            val colIdx = PoleLogic.columnLetterToIndex(rule.columnLetter)
                            if (colIdx < 0) continue

                            val candidate = PoleLogic.chooseBestPhoto(folderMatch.photos, rule.keywords)
                            if (candidate == null) {
                                missingCount++
                                colMatches.add(
                                    ColumnMatchResult(
                                        columnLetter = rule.columnLetter,
                                        ruleTitle = rule.title,
                                        inserted = false,
                                        reason = "foto tidak cocok",
                                    )
                                )
                                appendLogFromBackground(
                                    LogLevel.WARNING,
                                    "[MISS] $poleId (${rule.columnLetter}): foto tidak cocok",
                                )
                                continue
                            }

                            val colWidthChars = inspection.colWidthsChars[colIdx] ?: settings.fallbackColWidthChars
                            val (maxW, maxH) = PoleLogic.computeTargetMaxPx(rowHeightPt, colWidthChars)

                            val jpeg = ImageProcessor.processToJpeg(
                                contentResolver = app.contentResolver,
                                uri = candidate.documentUri,
                                maxWidthPx = maxW,
                                maxHeightPx = maxH,
                                jpegQuality = settings.jpegQuality,
                                autoRotateExif = settings.autoRotateExif,
                            )

                            if (jpeg == null) {
                                missingCount++
                                colMatches.add(
                                    ColumnMatchResult(
                                        columnLetter = rule.columnLetter,
                                        ruleTitle = rule.title,
                                        inserted = false,
                                        sourceFileName = candidate.name,
                                        reason = "gagal decode gambar",
                                    )
                                )
                                appendLogFromBackground(
                                    LogLevel.ERROR,
                                    "[ERR] $poleId (${rule.columnLetter}): gagal membuka ${candidate.name}",
                                )
                                continue
                            }

                            val safeName = PoleLogic.sanitizeFileToken("${poleId}_${rule.columnLetter}")
                            pendingImages.add(
                                PendingCellImage(
                                    rowNumber = rowNum,
                                    columnIndex = colIdx,
                                    jpegBytes = jpeg.bytes,
                                    widthPx = jpeg.widthPx,
                                    heightPx = jpeg.heightPx,
                                    imageName = "$safeName.jpg",
                                )
                            )
                            insertedCount++
                            colMatches.add(
                                ColumnMatchResult(
                                    columnLetter = rule.columnLetter,
                                    ruleTitle = rule.title,
                                    inserted = true,
                                    sourceFileName = candidate.name,
                                    widthPx = jpeg.widthPx,
                                    heightPx = jpeg.heightPx,
                                )
                            )
                        }

                        rowResults.add(
                            RowProcessResult(
                                poleId = poleId,
                                rowNumber = rowNum,
                                folderFound = true,
                                folderName = folderMatch.name,
                                appendedRow = isAppended,
                                columns = colMatches,
                            )
                        )
                    }

                    withContext(Dispatchers.Main) {
                        _uiState.update {
                            it.copy(
                                progressFraction = 0.93f,
                                progressMessage = "Menyimpan file output Excel…",
                            )
                        }
                    }

                    val outputBytes = XlsxEngine.insertImagesIntoWorkbook(
                        originalBytes = bytes,
                        sheetName = inspection.sheetName,
                        appendedRows = appendedRows,
                        images = pendingImages,
                        defaultRowHeightPt = settings.fallbackRowHeightPt,
                    )

                    val outName = "${wbInfo.stem}_output.xlsx"
                    val outFile = ExcelShareHelper.saveToCache(
                        app,
                        "excel_outputs",
                        outName,
                        outputBytes,
                    )

                    OutputResult(
                        file = outFile,
                        fileName = outFile.name,
                        sizeBytes = outFile.length(),
                        totalTargets = targets.size,
                        insertedPhotos = insertedCount,
                        missingCount = missingCount,
                        sheetName = inspection.sheetName,
                        finishedAtLabel = timeFormat.format(Date()),
                    ) to rowResults
                }

                val (outputResult, rowResults) = outcome
                _uiState.update {
                    it.copy(
                        jobStatus = JobStatus.DONE,
                        progressFraction = 1f,
                        progressMessage = "Selesai • ${outputResult.insertedPhotos} foto masuk",
                        outputResult = outputResult,
                        rowResults = rowResults,
                        snackbarMessage = "Selesai! ${outputResult.insertedPhotos} foto masuk, ${outputResult.missingCount} missing.",
                    )
                }
                appendLog(
                    LogLevel.SUCCESS,
                    "SELESAI -> ${outputResult.fileName} | Foto masuk: ${outputResult.insertedPhotos} | Missing: ${outputResult.missingCount}",
                )
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        jobStatus = JobStatus.ERROR,
                        progressFraction = 0f,
                        progressMessage = "Gagal: ${e.message}",
                        snackbarMessage = "Proses gagal: ${e.message}",
                    )
                }
                appendLog(LogLevel.ERROR, "GAGAL: ${e.message}")
            }
        }
    }

    // --- Settings mutators ---

    fun updateSettings(transform: (AppSettings) -> AppSettings) {
        val next = transform(_uiState.value.settings)
        _uiState.update { it.copy(settings = next) }
        viewModelScope.launch {
            settingsRepository.saveSettings(next)
        }
    }

    fun upsertColumnRule(originalCol: String?, newRule: ColumnRule) {
        val cleaned = newRule.copy(
            columnLetter = newRule.columnLetter.trim().uppercase(),
            title = newRule.title.trim().ifBlank { "Kolom ${newRule.columnLetter.trim().uppercase()}" },
            keywords = newRule.keywords.map { it.trim() }.filter { it.isNotEmpty() }.distinct(),
        )
        if (!PoleLogic.isValidColumnLetter(cleaned.columnLetter) || cleaned.keywords.isEmpty()) return

        updateSettings { s ->
            val mutable = s.columnRules.toMutableList()
            val idx = if (originalCol != null) {
                mutable.indexOfFirst { it.columnLetter.equals(originalCol, ignoreCase = true) }
            } else {
                mutable.indexOfFirst { it.columnLetter.equals(cleaned.columnLetter, ignoreCase = true) }
            }
            if (idx >= 0) {
                mutable[idx] = cleaned
            } else {
                mutable.add(cleaned)
            }
            mutable.sortBy { PoleLogic.columnLetterToIndex(it.columnLetter) }
            s.copy(columnRules = mutable)
        }
    }

    fun deleteColumnRule(columnLetter: String) {
        updateSettings { s ->
            if (s.columnRules.size <= 1) return@updateSettings s
            s.copy(columnRules = s.columnRules.filterNot { it.columnLetter.equals(columnLetter, ignoreCase = true) })
        }
    }

    fun resetSettingsToDefault() {
        viewModelScope.launch {
            settingsRepository.resetDefaults()
            val defaults = AppSettings()
            _uiState.update {
                it.copy(
                    settings = defaults,
                    sheetName = defaults.defaultSheetName,
                    startRowInput = defaults.startRow.toString(),
                    snackbarMessage = "Pengaturan dikembalikan ke default.",
                )
            }
        }
    }

    private fun refreshDetectedIds(bytes: ByteArray, sheetName: String, startRow: Int) {
        viewModelScope.launch {
            try {
                val ids = withContext(Dispatchers.IO) {
                    XlsxEngine.readSheetInspection(bytes, sheetName, startRow).rowById.keys.toList()
                }
                _uiState.update { state ->
                    state.copy(selectedWorkbook = state.selectedWorkbook?.copy(detectedIds = ids))
                }
            } catch (_: Exception) {
                // Keep UI calm while user is mid-edit on sheet name or start row
            }
        }
    }

    private suspend fun appendLogFromBackground(level: LogLevel, message: String) {
        withContext(Dispatchers.Main) {
            appendLog(level, message)
        }
    }

    private fun appendLog(level: LogLevel, message: String) {
        val entry = LogEntry(
            id = ++logSequence,
            timestamp = timeFormat.format(Date()),
            level = level,
            message = message,
        )
        _uiState.update { state ->
            state.copy(logs = (state.logs + entry).takeLast(500))
        }
    }
}
