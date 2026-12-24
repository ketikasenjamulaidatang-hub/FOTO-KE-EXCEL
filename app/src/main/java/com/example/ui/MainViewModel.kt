package com.example.ui

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AppendedRowCell
import com.example.data.DocumentScanner
import com.example.data.ExcelShareHelper
import com.example.data.ImageDecodeResult
import com.example.data.ImageProcessor
import com.example.data.PendingCellImage
import com.example.data.PoleLogic
import com.example.data.SettingsRepository
import com.example.data.XlsxEngine
import com.example.model.AppDestination
import com.example.model.AppSettings
import com.example.model.AssetProfile
import com.example.model.ColumnMatchResult
import com.example.model.ColumnRule
import com.example.model.FitMode
import com.example.model.FolderScanSummary
import com.example.model.JobStatus
import com.example.model.LogEntry
import com.example.model.LogLevel
import com.example.model.MainUiState
import com.example.model.OutputResult
import com.example.model.ProcessMode
import com.example.model.RowProcessResult
import com.example.model.ScannedPhoto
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
import kotlin.math.max

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val settingsRepository = SettingsRepository(application)
    private val timeFormat = SimpleDateFormat("HH:mm:ss", Locale.getDefault())

    private val _uiState = MutableStateFlow(MainUiState())
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    private var workbookBytes: ByteArray? = null
    private var cachedPhotoIndex: List<ScannedPhoto> = emptyList()
    private var logSequence = 0L

    init {
        viewModelScope.launch {
            val saved = settingsRepository.settingsFlow.first()
            _uiState.update { state ->
                state.copy(
                    settings = saved,
                    assetProfile = saved.assetProfile,
                    sheetName = saved.defaultSheetName,
                    startRowInput = saved.startRow.toString(),
                )
            }
            settingsRepository.settingsFlow.collect { latest ->
                _uiState.update { it.copy(settings = latest) }
            }
        }
        appendLog(
            LogLevel.INFO,
            "Siap (FTTH v5 Android). Pilih template .xlsx dan folder induk foto — output 1 file .xlsx tanpa log CSV/Excel.",
        )
    }

    fun selectDestination(destination: AppDestination) {
        _uiState.update { it.copy(destination = destination) }
    }

    fun selectAssetProfile(profile: AssetProfile) {
        val currentSheets = _uiState.value.selectedWorkbook?.sheetNames.orEmpty()
        val nextSheet = if (currentSheets.isEmpty()) {
            profile.defaultSheet
        } else {
            XlsxEngine.findBestSheetName(currentSheets, profile.defaultSheet, profile.key)
        }

        val updatedRules = profile.toColumnRules()
        _uiState.update { state ->
            state.copy(
                assetProfile = profile,
                sheetName = nextSheet,
            )
        }
        updateSettings { s ->
            s.copy(
                assetProfile = profile,
                defaultSheetName = profile.defaultSheet,
                columnRules = updatedRules,
            )
        }
        val bytes = workbookBytes
        val startRow = _uiState.value.startRowInput.toIntOrNull() ?: _uiState.value.settings.startRow
        if (bytes != null && currentSheets.contains(nextSheet)) {
            refreshDetectedIds(bytes, nextSheet, startRow, updatedRules)
        }
        appendLog(LogLevel.INFO, "Profil aset diubah ke ${profile.label} (sheet default: ${profile.defaultSheet}).")
    }

    fun setFitMode(mode: FitMode) {
        updateSettings { it.copy(fitMode = mode) }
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
            refreshDetectedIds(bytes, name, startRow, _uiState.value.settings.columnRules)
        }
    }

    fun setStartRowInput(value: String) {
        val digitsOnly = value.filter { it.isDigit() }
        _uiState.update { it.copy(startRowInput = digitsOnly) }
        val parsed = digitsOnly.toIntOrNull()
        val bytes = workbookBytes
        val sheet = _uiState.value.sheetName.trim()
        if (parsed != null && parsed >= 1 && bytes != null && sheet.isNotEmpty()) {
            refreshDetectedIds(bytes, sheet, parsed, _uiState.value.settings.columnRules)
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
                    // Temporary read permission only
                }

                val result = withContext(Dispatchers.IO) {
                    val name = DocumentScanner.queryDisplayName(app.contentResolver, uri)
                    val bytes = app.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                        ?: throw IllegalStateException("Tidak dapat membaca file Excel.")
                    val startRow = _uiState.value.startRowInput.toIntOrNull()
                        ?: _uiState.value.settings.startRow
                    val preferredSheet = _uiState.value.assetProfile.defaultSheet
                    val profileKey = _uiState.value.assetProfile.key
                    val rules = _uiState.value.settings.columnRules
                    val preview = XlsxEngine.inspectWorkbook(bytes, preferredSheet, startRow, rules, profileKey)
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
                            detectedGroupSummary = preview.columnGroupsSummary,
                            isSample = false,
                        ),
                        outputResult = null,
                    )
                }
                appendLog(
                    LogLevel.INFO,
                    "Template dimuat: $name • Sheet: ${preview.sheetNames.joinToString(", ")}",
                )
                appendLog(
                    LogLevel.INFO,
                    "Mapping (${preview.preferredSheetName}): ${preview.columnGroupsSummary} • ${preview.detectedIds.size} ID",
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
        val sheet = state.sheetName.trim().ifBlank { state.assetProfile.defaultSheet }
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
                        "template_${PoleLogic.sanitizeFileToken(state.assetProfile.label.lowercase())}.xlsx",
                        generated,
                    )
                    val insp = XlsxEngine.inspectWorkbook(generated, sheet, startRow, rules)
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
                            detectedGroupSummary = preview.columnGroupsSummary,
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
                appendLog(LogLevel.SUCCESS, "File output disimpan ke penyimpanan perangkat.")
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

                val scan = withContext(Dispatchers.IO) {
                    DocumentScanner.scanAndIndexTree(app.contentResolver, treeUri)
                }

                cachedPhotoIndex = scan.allPhotos
                _uiState.update {
                    it.copy(
                        isScanningFolder = false,
                        selectedFolder = FolderScanSummary(
                            uri = treeUri,
                            displayName = scan.folderName,
                            subfolderCount = scan.folders.size,
                            totalPhotoCount = scan.allPhotos.size,
                            sampleFolderNames = scan.folders.take(8).map { f -> f.name },
                        ),
                    )
                }
                appendLog(
                    LogLevel.INFO,
                    "Total foto terindeks: ${scan.allPhotos.size} file (${scan.folders.size} subfolder) dari '${scan.folderName}'.",
                )
                if (scan.allPhotos.isNotEmpty()) {
                    val samplePaths = scan.allPhotos.take(3).joinToString(" | ") {
                        if (it.parentName.isNotEmpty()) "${it.parentName}/${it.name}" else it.name
                    }
                    appendLog(LogLevel.INFO, "Contoh path terindeks: $samplePaths")
                } else {
                    appendLog(LogLevel.WARNING, "Tidak ada file gambar didukung ditemukan di dalam '${scan.folderName}'.")
                }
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

    /**
     * Runs the complete FTTH v5 insertion pipeline and produces EXACTLY ONE `.xlsx` output file
     * (`<stem>_output.xlsx`) with NO split parts and NO extra CSV/Excel log files!
     */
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
                    progressFraction = 0.03f,
                    progressMessage = "Membaca struktur & merged cells '$sheet'…",
                    rowResults = emptyList(),
                    outputResult = null,
                )
            }
            appendLog(
                LogLevel.INFO,
                "=== Mulai ${state.assetProfile.label} (${state.mode.label}) • ${state.settings.fitMode.label} • Q${state.settings.jpegQuality} • Max ${state.settings.maxPhotoKb}KB ===",
            )

            try {
                val settings = state.settings
                val tmpDir = File(app.cacheDir, "_ftth_tmp_${System.currentTimeMillis()}")
                val outcome = try {
                    withContext(Dispatchers.IO) {
                        tmpDir.mkdirs()
                        val inspection = XlsxEngine.readSheetInspection(bytes, sheet, startRow, rules)
                        appendLogThreadSafe(
                            LogLevel.INFO,
                            "Mapping (${inspection.sheetName}): ${XlsxEngine.formatColumnGroups(inspection.columnGroups)}",
                        )

                        // Build normalized lookup across ALL detected column groups (supports side-by-side groups)
                        data class TargetItem(
                            val rowNum: Int,
                            val poleId: String,
                            val idColIndex: Int,
                            val colMap: Map<String, String>, // categoryKey -> columnLetter
                            val isAppended: Boolean,
                        )

                        val rowByNorm = LinkedHashMap<String, MutableList<TargetItem>>()
                        fun collectTargetsFromRow(minRow: Int) {
                            rowByNorm.clear()
                            for (group in inspection.columnGroups) {
                                for (r in minRow..inspection.maxRow) {
                                    val valText = inspection.cellValues[r to group.idColIndex]?.trim().orEmpty()
                                    if (valText.isNotEmpty() && !PoleLogic.isIdColumnHeader(valText)) {
                                        val key = PoleLogic.normId(valText)
                                        if (key.isEmpty()) continue
                                        rowByNorm.getOrPut(key) { ArrayList() }.add(
                                            TargetItem(
                                                rowNum = r,
                                                poleId = valText,
                                                idColIndex = group.idColIndex,
                                                colMap = group.columns,
                                                isAppended = false,
                                            )
                                        )
                                    }
                                }
                            }
                        }
                        collectTargetsFromRow(startRow)
                        // If a separate Tiang 7m/9m/ODC/ODP workbook starts its IDs on a different row
                        // than `startRow`, fall back to scanning from row 2 (skipping header labels).
                        if (rowByNorm.isEmpty() && inspection.maxRow >= 2 && state.mode == ProcessMode.BATCH) {
                            val fallbackMin = inspection.rowById.values.minOrNull() ?: 2
                            collectTargetsFromRow(fallbackMin)
                            if (rowByNorm.isNotEmpty()) {
                                appendLogThreadSafe(
                                    LogLevel.INFO,
                                    "Baris awal otomatis disesuaikan ke baris $fallbackMin (${rowByNorm.size} ID ditemukan).",
                                )
                            }
                        }

                        val appendedRows = ArrayList<AppendedRowCell>()
                        val targets: List<TargetItem> = if (state.mode == ProcessMode.MANUAL) {
                            val firstGroup = inspection.columnGroups.first()
                            var nextRow = max(startRow, inspection.maxRow + 1)
                            manualIds.map { mid ->
                                val key = PoleLogic.normId(mid)
                                val existing = rowByNorm[key]?.firstOrNull()
                                if (existing != null) {
                                    existing
                                } else {
                                    val r = nextRow++
                                    appendedRows.add(AppendedRowCell(r, firstGroup.idColIndex, mid))
                                    TargetItem(
                                        rowNum = r,
                                        poleId = mid,
                                        idColIndex = firstGroup.idColIndex,
                                        colMap = firstGroup.columns,
                                        isAppended = true,
                                    )
                                }
                            }
                        } else {
                            rowByNorm.values.flatten()
                        }

                        if (targets.isEmpty()) {
                            throw IllegalStateException("Tidak ada ID ditemukan mulai baris $startRow di sheet '$sheet'.")
                        }

                        // Pre-index photos by normalized folder segment for O(1) lookup on 1,500+ ID batches
                        val indexBySegNorm = HashMap<String, MutableList<ScannedPhoto>>()
                        for (p in cachedPhotoIndex) {
                            val seen = HashSet<String>()
                            for (seg in p.parentName.split('/')) {
                                val sn = PoleLogic.normId(seg)
                                if (sn.isNotEmpty() && seen.add(sn)) {
                                    indexBySegNorm.getOrPut(sn) { ArrayList() }.add(p)
                                }
                            }
                        }

                        // Build keyword lookup map merging custom ColumnRules with active AssetProfile defaults
                        // so newly added keywords like ODC/ODP "terbuka"/"tertutup" are never masked by older saved rules.
                        val keywordByCategory = HashMap<String, List<String>>()
                        for ((cat, kws) in state.assetProfile.defaultKeywords) {
                            keywordByCategory[cat] = kws
                        }
                        for (rule in rules) {
                            val cat = rule.resolvedCategory
                            val defaults = state.assetProfile.defaultKeywords[cat].orEmpty()
                            keywordByCategory[cat] = (rule.keywords + defaults).distinct()
                        }
                        val titleByCategory = mapOf(
                            "aksesoris" to "Aksesoris",
                            "terbuka" to "Terbuka",
                            "tertutup" to "Tertutup",
                            "label" to "Label",
                            "pondasi" to "Pondasi",
                            "full" to "Full",
                        )

                        val maxBytes = max(15_000, settings.maxPhotoKb * 1024)
                        val pendingImages = ArrayList<PendingCellImage>()
                        val rowResults = ArrayList<RowProcessResult>()
                        var insertedCount = 0
                        var missingCount = 0
                        var decodeErrorCount = 0
                        var loggedMissLines = 0
                        var loggedErrLines = 0
                        var diagnosticIdSamples = 0
                        var firstDecodeError: String? = null
                        var lastProgressEmitMs = 0L

                        targets.forEachIndexed { idx, target ->
                            val nowMs = System.currentTimeMillis()
                            if (idx == 0 || idx == targets.lastIndex || nowMs - lastProgressEmitMs >= 100L) {
                                lastProgressEmitMs = nowMs
                                val frac = (idx.toFloat() / targets.size.toFloat()) * 0.84f + 0.06f
                                _uiState.update {
                                    it.copy(
                                        progressFraction = frac,
                                        progressMessage = "Memproses ${target.poleId} (${idx + 1}/${targets.size})",
                                    )
                                }
                            }

                            val targetNorm = PoleLogic.normId(target.poleId)
                            val exactBucket = indexBySegNorm[targetNorm]
                            val hasExactBucket = !exactBucket.isNullOrEmpty()
                            val usedUrisForRow = HashSet<String>()
                            val colMatches = ArrayList<ColumnMatchResult>()
                            var matchedAnyFolder: String? = if (hasExactBucket) {
                                exactBucket!!.first().parentName.substringBefore('/')
                            } else {
                                null
                            }

                            // Deterministic order: 1. aksesoris, 2. label, 3. pondasi, 4. full (+ any extra custom cols)
                            for ((catKey, colLetter) in target.colMap) {
                                val keywords = keywordByCategory[catKey]
                                    ?: rules.firstOrNull { it.columnLetter.equals(colLetter, ignoreCase = true) }?.keywords
                                    ?: listOf(catKey)
                                val ruleTitle = titleByCategory[catKey]
                                    ?: rules.firstOrNull { it.columnLetter.equals(colLetter, ignoreCase = true) }?.title
                                    ?: catKey.replaceFirstChar { it.uppercase() }

                                var candidate = if (hasExactBucket) {
                                    PoleLogic.chooseBestIndexedPhoto(
                                        photoIndex = exactBucket!!,
                                        idTiang = target.poleId,
                                        keywords = keywords,
                                        excludeUris = usedUrisForRow,
                                    )
                                } else {
                                    null
                                }
                                if (candidate == null && (!hasExactBucket || exactBucket!!.size < cachedPhotoIndex.size)) {
                                    // Fallback substring scan only when exact folder bucket misses
                                    if (!hasExactBucket || diagnosticIdSamples < 10 || usedUrisForRow.isEmpty()) {
                                        candidate = PoleLogic.chooseBestIndexedPhoto(
                                            photoIndex = cachedPhotoIndex,
                                            idTiang = target.poleId,
                                            keywords = keywords,
                                            excludeUris = usedUrisForRow,
                                        )
                                    }
                                }

                                if (candidate == null) {
                                    missingCount++
                                    val reasonText = if (hasExactBucket) {
                                        "keyword tidak cocok"
                                    } else {
                                        "foto tidak ditemukan"
                                    }
                                    colMatches.add(
                                        ColumnMatchResult(
                                            columnLetter = colLetter,
                                            ruleTitle = ruleTitle,
                                            inserted = false,
                                            reason = reasonText,
                                        )
                                    )
                                    if (loggedMissLines < 25) {
                                        loggedMissLines++
                                        appendLogThreadSafe(
                                            LogLevel.WARNING,
                                            "[MISS] ${target.poleId} ($catKey/$colLetter): $reasonText",
                                        )
                                    }
                                    continue
                                }

                                usedUrisForRow.add(candidate.documentUri.toString())
                                if (matchedAnyFolder == null) matchedAnyFolder = candidate.parentName

                                val box = XlsxEngine.getMergedBoxPx(
                                    inspection = inspection,
                                    row1Based = target.rowNum,
                                    colLetter = colLetter,
                                    padPx = PoleLogic.DEFAULT_PAD_PX,
                                    dpiScale = settings.dpiScale,
                                )

                                val safeName = PoleLogic.sanitizeFileToken("${target.poleId}_${catKey}_${target.rowNum}")
                                val tmpJpegFile = File(tmpDir, "${safeName}_${pendingImages.size}.jpg")

                                when (
                                    val decodeResult = ImageProcessor.processToJpeg(
                                        contentResolver = app.contentResolver,
                                        uri = candidate.documentUri,
                                        boxWidthPx = box.boxWidthPx,
                                        boxHeightPx = box.boxHeightPx,
                                        fitMode = settings.fitMode,
                                        jpegQuality = settings.jpegQuality,
                                        maxBytes = maxBytes,
                                        autoRotateExif = settings.autoRotateExif,
                                        outputFile = tmpJpegFile,
                                    )
                                ) {
                                    is ImageDecodeResult.Failure -> {
                                        missingCount++
                                        decodeErrorCount++
                                        if (firstDecodeError == null) {
                                            firstDecodeError = "${candidate.name}: ${decodeResult.reason}"
                                        }
                                        colMatches.add(
                                            ColumnMatchResult(
                                                columnLetter = colLetter,
                                                ruleTitle = ruleTitle,
                                                inserted = false,
                                                sourceFileName = candidate.name,
                                                reason = decodeResult.reason,
                                            )
                                        )
                                        if (loggedErrLines < 25) {
                                            loggedErrLines++
                                            appendLogThreadSafe(
                                                LogLevel.ERROR,
                                                "[ERR] ${target.poleId} ($catKey/$colLetter): ${candidate.name} -> ${decodeResult.reason}",
                                            )
                                        }
                                    }
                                    is ImageDecodeResult.Success -> {
                                        val jpeg = decodeResult.jpeg
                                        // Exact centered offset inside merged/single cell box so ALL 4 photos align identically
                                        val colOff = PoleLogic.computeCenteredOffsetPx(
                                            boxTotalPx = box.totalWidthPx,
                                            displaySizePx = jpeg.displayWidthPx,
                                            padPx = PoleLogic.DEFAULT_PAD_PX,
                                        )
                                        val rowOff = PoleLogic.computeCenteredOffsetPx(
                                            boxTotalPx = box.totalHeightPx,
                                            displaySizePx = jpeg.displayHeightPx,
                                            padPx = PoleLogic.DEFAULT_PAD_PX,
                                        )

                                        pendingImages.add(
                                            PendingCellImage(
                                                anchorRow1Based = box.anchorRow1Based,
                                                anchorCol0Based = box.anchorCol0Based,
                                                anchorCellRef = box.anchorCell,
                                                displayWidthPx = jpeg.displayWidthPx,
                                                displayHeightPx = jpeg.displayHeightPx,
                                                colOffsetPx = colOff,
                                                rowOffsetPx = rowOff,
                                                imageName = "$safeName.jpg",
                                                jpegFile = jpeg.file,
                                            )
                                        )
                                        insertedCount++
                                        colMatches.add(
                                            ColumnMatchResult(
                                                columnLetter = colLetter,
                                                ruleTitle = ruleTitle,
                                                inserted = true,
                                                sourceFileName = candidate.name,
                                                widthPx = jpeg.displayWidthPx,
                                                heightPx = jpeg.displayHeightPx,
                                                sizeBytes = jpeg.bytesSize,
                                                anchorCell = box.anchorCell,
                                            )
                                        )
                                    }
                                }
                            }

                            if (hasExactBucket && usedUrisForRow.isEmpty() && diagnosticIdSamples < 5) {
                                diagnosticIdSamples++
                                val sampleFiles = exactBucket!!.take(4).joinToString(", ") {
                                    "${it.parentName}/${it.name}"
                                }
                                appendLogThreadSafe(
                                    LogLevel.INFO,
                                    "[INFO] File ditemukan untuk ${target.poleId} tapi keyword belum cocok: $sampleFiles",
                                )
                            } else if (!hasExactBucket && matchedAnyFolder == null && diagnosticIdSamples < 5) {
                                diagnosticIdSamples++
                                val related = PoleLogic.photosForId(cachedPhotoIndex, target.poleId)
                                if (related.isNotEmpty()) {
                                    matchedAnyFolder = related.first().parentName.substringBefore('/')
                                    val sampleFiles = related.take(4).joinToString(", ") {
                                        "${it.parentName}/${it.name}"
                                    }
                                    appendLogThreadSafe(
                                        LogLevel.INFO,
                                        "[INFO] File terkait ${target.poleId}: $sampleFiles",
                                    )
                                }
                            }

                            rowResults.add(
                                RowProcessResult(
                                    poleId = target.poleId,
                                    rowNumber = target.rowNum,
                                    folderFound = matchedAnyFolder != null,
                                    folderName = matchedAnyFolder,
                                    appendedRow = target.isAppended,
                                    columns = colMatches,
                                )
                            )
                        }

                        if (decodeErrorCount > 25) {
                            appendLogThreadSafe(
                                LogLevel.ERROR,
                                "... dan ${decodeErrorCount - 25} error decode lainnya (contoh awal: $firstDecodeError)",
                            )
                        }
                        if (missingCount - decodeErrorCount > 25) {
                            appendLogThreadSafe(
                                LogLevel.WARNING,
                                "... dan ${missingCount - decodeErrorCount - 25} foto missing lainnya.",
                            )
                        }

                        _uiState.update {
                            it.copy(
                                progressFraction = 0.93f,
                                progressMessage = "Menyimpan 1 file output Excel…",
                            )
                        }

                        // Single output file ONLY — no part splits, no CSV/Excel log files!
                        val outName = "${wbInfo.stem}_output.xlsx"
                        val outDir = File(app.cacheDir, "excel_outputs").apply { mkdirs() }
                        val outFile = File(outDir, outName)
                        XlsxEngine.insertImagesIntoWorkbookToFile(
                            originalBytes = bytes,
                            sheetName = inspection.sheetName,
                            appendedRows = appendedRows,
                            images = pendingImages,
                            defaultRowHeightPt = settings.fallbackRowHeightPt,
                            outputFile = outFile,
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
                        ) to Pair(rowResults, decodeErrorCount to firstDecodeError)
                    }
                } finally {
                    tmpDir.deleteRecursively()
                }

                val (outputResult, extra) = outcome
                val (rowResults, errorStats) = extra
                val (decodeErrorCount, firstDecodeError) = errorStats
                _uiState.update {
                    it.copy(
                        jobStatus = JobStatus.DONE,
                        progressFraction = 1f,
                        progressMessage = "Selesai • 1 file output (${outputResult.insertedPhotos} foto masuk)",
                        outputResult = outputResult,
                        rowResults = rowResults,
                        snackbarMessage = if (decodeErrorCount > 0) {
                            "Selesai: ${outputResult.insertedPhotos} masuk, $decodeErrorCount gagal decode. Cek Log & Hasil."
                        } else {
                            "Selesai! 1 file '${outputResult.fileName}' siap (${outputResult.insertedPhotos} foto masuk)."
                        },
                    )
                }
                val errNote = if (decodeErrorCount > 0) {
                    " | Error decode: $decodeErrorCount (contoh: $firstDecodeError)"
                } else {
                    ""
                }
                appendLog(
                    if (outputResult.insertedPhotos == 0 && decodeErrorCount > 0) LogLevel.ERROR else LogLevel.SUCCESS,
                    "SELESAI -> ${outputResult.fileName} | Foto masuk: ${outputResult.insertedPhotos} | Missing: ${outputResult.missingCount}$errNote",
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
        _uiState.update { it.copy(settings = next, assetProfile = next.assetProfile) }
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
                    assetProfile = defaults.assetProfile,
                    sheetName = defaults.defaultSheetName,
                    startRowInput = defaults.startRow.toString(),
                    snackbarMessage = "Pengaturan dikembalikan ke default.",
                )
            }
        }
    }

    private fun refreshDetectedIds(
        bytes: ByteArray,
        sheetName: String,
        startRow: Int,
        rules: List<ColumnRule>,
    ) {
        viewModelScope.launch {
            try {
                val insp = withContext(Dispatchers.IO) {
                    XlsxEngine.readSheetInspection(bytes, sheetName, startRow, rules)
                }
                val summary = XlsxEngine.formatColumnGroups(insp.columnGroups)
                _uiState.update { state ->
                    state.copy(
                        selectedWorkbook = state.selectedWorkbook?.copy(
                            detectedIds = insp.rowById.keys.toList(),
                            detectedGroupSummary = summary,
                        )
                    )
                }
            } catch (_: Exception) {
                // Keep UI calm while user edits sheet name or start row
            }
        }
    }

    private fun appendLogThreadSafe(level: LogLevel, message: String) {
        appendLog(level, message)
    }

    private fun appendLog(level: LogLevel, message: String) {
        val entry = synchronized(this) {
            LogEntry(
                id = ++logSequence,
                timestamp = timeFormat.format(Date()),
                level = level,
                message = message,
            )
        }
        _uiState.update { state ->
            state.copy(logs = (state.logs + entry).takeLast(500))
        }
    }
}
