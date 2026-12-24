package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.PoleLogic
import com.example.model.AssetProfile
import com.example.model.FitMode
import com.example.model.JobStatus
import com.example.model.MainUiState
import com.example.model.OutputResult
import com.example.model.ProcessMode
import com.example.ui.components.HeroBannerHeader
import com.example.ui.components.MonoChip
import com.example.ui.components.SectionCard
import com.example.ui.components.StepBadge
import com.example.ui.theme.JetBrainsMonoFontFamily

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ProcessScreen(
    uiState: MainUiState,
    onPickExcel: () -> Unit,
    onCreateSampleTemplate: () -> Unit,
    onPickFolder: () -> Unit,
    onAssetProfileChange: (AssetProfile) -> Unit,
    onFitModeChange: (FitMode) -> Unit,
    onSheetNameChange: (String) -> Unit,
    onStartRowChange: (String) -> Unit,
    onModeChange: (ProcessMode) -> Unit,
    onManualIdsChange: (String) -> Unit,
    onRunProcess: () -> Unit,
    onSaveOutputAs: (String) -> Unit,
    onShareOutput: () -> Unit,
    onOpenOutput: () -> Unit,
    onViewLogs: () -> Unit,
    onCycleTheme: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val parsedManualIds by remember(uiState.manualIdsInput) {
        derivedStateOf { PoleLogic.parseManualIds(uiState.manualIdsInput) }
    }
    val isRunning = uiState.jobStatus == JobStatus.RUNNING
    val canRun = !isRunning && uiState.selectedWorkbook != null && uiState.selectedFolder != null

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                HeroBannerHeader(
                    jobStatus = uiState.jobStatus,
                    subtitle = "FTTH v5 • 1 File Output .xlsx",
                    themeAccent = uiState.settings.themeAccent,
                    onCycleTheme = onCycleTheme,
                )
            }

            // Step 1: Template Excel (.xlsx)
            item {
                SectionCard {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            StepBadge(number = "1", completed = uiState.selectedWorkbook != null)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.step_excel_title),
                                    style = MaterialTheme.typography.titleMedium,
                                )
                                Text(
                                    text = uiState.selectedWorkbook?.displayName
                                        ?: stringResource(R.string.step_excel_empty),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (uiState.selectedWorkbook != null) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            if (uiState.isScanningWorkbook) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(22.dp),
                                    strokeWidth = 2.5.dp,
                                )
                            }
                        }

                        uiState.selectedWorkbook?.let { wb ->
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                MonoChip(
                                    text = PoleLogic.formatBytes(wb.sizeBytes),
                                    containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                )
                                MonoChip(text = "${wb.sheetNames.size} sheet")
                                MonoChip(
                                    text = "${wb.detectedIds.size} ID",
                                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                )
                                if (wb.isSample) {
                                    MonoChip(
                                        text = "Contoh",
                                        containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                                    )
                                }
                            }
                            if (wb.detectedGroupSummary.isNotBlank()) {
                                Text(
                                    text = "Mapping: ${wb.detectedGroupSummary}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            FilledTonalButton(
                                onClick = onPickExcel,
                                enabled = !isRunning,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("pick_excel_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Description,
                                    contentDescription = stringResource(R.string.cd_pick_excel),
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = if (uiState.selectedWorkbook == null) {
                                        stringResource(R.string.action_pick) + " .xlsx"
                                    } else {
                                        stringResource(R.string.action_change)
                                    },
                                    maxLines = 1,
                                )
                            }
                            OutlinedButton(
                                onClick = onCreateSampleTemplate,
                                enabled = !isRunning,
                                modifier = Modifier.testTag("create_sample_excel_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AutoAwesome,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(stringResource(R.string.action_create_sample_short), maxLines = 1)
                            }
                        }
                    }
                }
            }

            // Step 2: Folder Induk Foto
            item {
                SectionCard {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            StepBadge(number = "2", completed = uiState.selectedFolder != null)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.step_folder_title),
                                    style = MaterialTheme.typography.titleMedium,
                                )
                                Text(
                                    text = uiState.selectedFolder?.displayName
                                        ?: stringResource(R.string.step_folder_empty),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (uiState.selectedFolder != null) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            if (uiState.isScanningFolder) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(22.dp),
                                    strokeWidth = 2.5.dp,
                                )
                            }
                        }

                        uiState.selectedFolder?.let { folder ->
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                MonoChip(
                                    text = "${folder.totalPhotoCount} foto terindeks",
                                    containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                )
                                MonoChip(
                                    text = "${folder.subfolderCount} subfolder",
                                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                )
                            }
                            if (folder.sampleFolderNames.isNotEmpty()) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    verticalArrangement = Arrangement.spacedBy(5.dp),
                                ) {
                                    folder.sampleFolderNames.forEach { fname ->
                                        MonoChip(text = fname)
                                    }
                                    if (folder.subfolderCount > folder.sampleFolderNames.size) {
                                        MonoChip(text = "+${folder.subfolderCount - folder.sampleFolderNames.size}")
                                    }
                                }
                            }
                        }

                        FilledTonalButton(
                            onClick = onPickFolder,
                            enabled = !isRunning,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("pick_folder_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.FolderOpen,
                                contentDescription = stringResource(R.string.cd_pick_folder),
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = if (uiState.selectedFolder == null) {
                                    "Pilih Folder Foto"
                                } else {
                                    "Ganti Folder Foto"
                                },
                            )
                        }
                    }
                }
            }

            // Step 3: Profil Aset, Sheet, Fit Mode, Auto-Compress, & Mode Input
            item {
                var sheetMenuExpanded by remember { mutableStateOf(false) }
                val availableSheets = uiState.selectedWorkbook?.sheetNames.orEmpty()

                SectionCard {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            StepBadge(number = "3", completed = uiState.sheetName.isNotBlank())
                            Text(
                                text = "Profil Aset & Konfigurasi",
                                style = MaterialTheme.typography.titleMedium,
                            )
                        }

                        // Asset profile chips (TIANG 6m..9m, ODC, ODP)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            AssetProfile.entries.forEach { profile ->
                                FilterChip(
                                    selected = uiState.assetProfile == profile,
                                    onClick = { if (!isRunning) onAssetProfileChange(profile) },
                                    label = { Text(profile.label, maxLines = 1) },
                                    modifier = Modifier.testTag("asset_${profile.name.lowercase()}"),
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            if (availableSheets.isNotEmpty()) {
                                ExposedDropdownMenuBox(
                                    expanded = sheetMenuExpanded,
                                    onExpandedChange = { if (!isRunning) sheetMenuExpanded = it },
                                    modifier = Modifier.weight(1.9f),
                                ) {
                                    OutlinedTextField(
                                        value = uiState.sheetName,
                                        onValueChange = onSheetNameChange,
                                        label = { Text(stringResource(R.string.config_sheet_label)) },
                                        singleLine = true,
                                        enabled = !isRunning,
                                        trailingIcon = {
                                            ExposedDropdownMenuDefaults.TrailingIcon(expanded = sheetMenuExpanded)
                                        },
                                        textStyle = MaterialTheme.typography.bodyMedium.copy(
                                            fontFamily = JetBrainsMonoFontFamily,
                                        ),
                                        modifier = Modifier
                                            .menuAnchor(MenuAnchorType.PrimaryEditable)
                                            .fillMaxWidth()
                                            .testTag("sheet_name_input"),
                                    )
                                    ExposedDropdownMenu(
                                        expanded = sheetMenuExpanded,
                                        onDismissRequest = { sheetMenuExpanded = false },
                                    ) {
                                        availableSheets.forEach { sheet ->
                                            DropdownMenuItem(
                                                text = {
                                                    Text(
                                                        sheet,
                                                        style = MaterialTheme.typography.bodyMedium.copy(
                                                            fontFamily = JetBrainsMonoFontFamily,
                                                        ),
                                                    )
                                                },
                                                onClick = {
                                                    onSheetNameChange(sheet)
                                                    sheetMenuExpanded = false
                                                },
                                            )
                                        }
                                    }
                                }
                            } else {
                                OutlinedTextField(
                                    value = uiState.sheetName,
                                    onValueChange = onSheetNameChange,
                                    label = { Text(stringResource(R.string.config_sheet_label)) },
                                    singleLine = true,
                                    enabled = !isRunning,
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Rounded.TableChart,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    },
                                    textStyle = MaterialTheme.typography.bodyMedium.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                    ),
                                    modifier = Modifier
                                        .weight(1.9f)
                                        .testTag("sheet_name_input"),
                                )
                            }

                            OutlinedTextField(
                                value = uiState.startRowInput,
                                onValueChange = onStartRowChange,
                                label = { Text("Baris Awal") },
                                singleLine = true,
                                enabled = !isRunning,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                textStyle = MaterialTheme.typography.bodyMedium.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("start_row_input"),
                            )
                        }

                        // Fit Mode selector (Fit vs Fill/Crop)
                        SingleChoiceSegmentedButtonRow(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("fit_mode_selector"),
                        ) {
                            FitMode.entries.forEachIndexed { idx, fMode ->
                                SegmentedButton(
                                    selected = uiState.settings.fitMode == fMode,
                                    onClick = { if (!isRunning) onFitModeChange(fMode) },
                                    shape = SegmentedButtonDefaults.itemShape(
                                        index = idx,
                                        count = FitMode.entries.size,
                                    ),
                                    modifier = Modifier.testTag("fit_mode_${fMode.name.lowercase()}"),
                                ) {
                                    Text(fMode.label, maxLines = 1)
                                }
                            }
                        }

                        // Active compression summary chips
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            MonoChip(text = "Quality: ${uiState.settings.jpegQuality}")
                            MonoChip(text = "Max: ${uiState.settings.maxPhotoKb} KB")
                            MonoChip(text = "Scale: ${uiState.settings.dpiScale}×")
                            MonoChip(
                                text = "Output: 1 .xlsx",
                                containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        }

                        // Process mode (Batch vs Manual ID)
                        SingleChoiceSegmentedButtonRow(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("process_mode_selector"),
                        ) {
                            ProcessMode.entries.forEachIndexed { idx, mode ->
                                SegmentedButton(
                                    selected = uiState.mode == mode,
                                    onClick = { if (!isRunning) onModeChange(mode) },
                                    shape = SegmentedButtonDefaults.itemShape(
                                        index = idx,
                                        count = ProcessMode.entries.size,
                                    ),
                                    modifier = Modifier.testTag("mode_${mode.name.lowercase()}_button"),
                                ) {
                                    Text(
                                        text = if (mode == ProcessMode.BATCH) {
                                            stringResource(R.string.mode_batch)
                                        } else {
                                            stringResource(R.string.mode_manual)
                                        },
                                        maxLines = 1,
                                    )
                                }
                            }
                        }

                        AnimatedVisibility(
                            visible = uiState.mode == ProcessMode.BATCH,
                            enter = fadeIn() + expandVertically(),
                            exit = fadeOut() + shrinkVertically(),
                        ) {
                            val detectedIds = uiState.selectedWorkbook?.detectedIds.orEmpty()
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Text(
                                        text = if (detectedIds.isNotEmpty()) {
                                            "Terdeteksi ${detectedIds.size} ID mulai baris ${uiState.startRowInput.ifBlank { "10" }} (semua masuk ke 1 file .xlsx):"
                                        } else {
                                            "Semua ID mulai baris ${uiState.startRowInput.ifBlank { "10" }} akan diproses ke dalam 1 file .xlsx."
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    if (detectedIds.isNotEmpty()) {
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                                            verticalArrangement = Arrangement.spacedBy(5.dp),
                                        ) {
                                            detectedIds.take(12).forEach { id ->
                                                MonoChip(text = id)
                                            }
                                            if (detectedIds.size > 12) {
                                                MonoChip(text = "+${detectedIds.size - 12} lagi")
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        AnimatedVisibility(
                            visible = uiState.mode == ProcessMode.MANUAL,
                            enter = fadeIn() + expandVertically(),
                            exit = fadeOut() + shrinkVertically(),
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = uiState.manualIdsInput,
                                    onValueChange = onManualIdsChange,
                                    label = { Text(stringResource(R.string.manual_ids_label)) },
                                    placeholder = { Text(stringResource(R.string.manual_ids_placeholder)) },
                                    minLines = 3,
                                    maxLines = 6,
                                    enabled = !isRunning,
                                    textStyle = MaterialTheme.typography.bodyMedium.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("manual_ids_input"),
                                )
                                if (parsedManualIds.isNotEmpty()) {
                                    Text(
                                        text = "${parsedManualIds.size} ID unik siap:",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                                        verticalArrangement = Arrangement.spacedBy(5.dp),
                                    ) {
                                        parsedManualIds.take(16).forEach { id ->
                                            MonoChip(
                                                text = id,
                                                containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                            )
                                        }
                                        if (parsedManualIds.size > 16) {
                                            MonoChip(text = "+${parsedManualIds.size - 16}")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Progress Bar Card
            item {
                AnimatedVisibility(
                    visible = isRunning,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically(),
                ) {
                    SectionCard(
                        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.5.dp,
                                )
                                Text(
                                    text = uiState.progressMessage.ifBlank { stringResource(R.string.action_running) },
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                Text(
                                    text = "${(uiState.progressFraction * 100).toInt()}%",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                            LinearProgressIndicator(
                                progress = { uiState.progressFraction.coerceIn(0f, 1f) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(99.dp)),
                            )
                        }
                    }
                }
            }

            // Primary Run Button
            item {
                Button(
                    onClick = onRunProcess,
                    enabled = canRun,
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .testTag("run_process_button"),
                ) {
                    if (isRunning) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.5.dp,
                            color = MaterialTheme.colorScheme.onPrimary,
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = stringResource(R.string.action_running),
                            style = MaterialTheme.typography.titleSmall,
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(22.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Jalankan (Auto-Compress • 1 Output)",
                            style = MaterialTheme.typography.titleSmall,
                        )
                    }
                }
            }

            // Single Output Ready Card
            uiState.outputResult?.let { output ->
                item {
                    OutputReadyCard(
                        output = output,
                        onSaveAs = { onSaveOutputAs(output.fileName) },
                        onShare = onShareOutput,
                        onOpen = onOpenOutput,
                        onViewLogs = onViewLogs,
                    )
                }
            }

            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun OutputReadyCard(
    output: OutputResult,
    onSaveAs: () -> Unit,
    onShare: () -> Unit,
    onOpen: () -> Unit,
    onViewLogs: () -> Unit,
) {
    SectionCard(
        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.primary),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = output.fileName,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "1 file output • ${PoleLogic.formatBytes(output.sizeBytes)} • Sheet '${output.sheetName}' • ${output.finishedAtLabel}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                MonoChip(
                    text = "Masuk: ${output.insertedPhotos}",
                    containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                    contentColor = MaterialTheme.colorScheme.primary,
                )
                MonoChip(
                    text = "Missing: ${output.missingCount}",
                    containerColor = if (output.missingCount > 0) {
                        MaterialTheme.colorScheme.tertiaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    },
                    contentColor = if (output.missingCount > 0) {
                        MaterialTheme.colorScheme.onTertiaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
                MonoChip(text = "${output.totalTargets} ID")
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = onSaveAs,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("save_output_button"),
                ) {
                    Icon(Icons.Rounded.SaveAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.action_save_as), maxLines = 1)
                }
                FilledTonalButton(
                    onClick = onShare,
                    modifier = Modifier.testTag("share_output_button"),
                ) {
                    Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.action_share), maxLines = 1)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                TextButton(
                    onClick = onOpen,
                    modifier = Modifier.testTag("open_output_button"),
                ) {
                    Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Buka di Excel")
                }
                TextButton(
                    onClick = onViewLogs,
                    modifier = Modifier.testTag("view_logs_button"),
                ) {
                    Icon(Icons.Rounded.ReceiptLong, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Lihat Detail")
                }
            }
        }
    }
}
