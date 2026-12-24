package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FolderOff
import androidx.compose.material.icons.rounded.Numbers
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.PoleLogic
import com.example.model.LogEntry
import com.example.model.LogLevel
import com.example.model.MainUiState
import com.example.model.RowProcessResult
import com.example.ui.components.EmptyPlaceholder
import com.example.ui.components.MetricCard
import com.example.ui.components.MonoChip
import com.example.ui.components.SectionCard
import com.example.ui.theme.AmberTertiary
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LogConsoleBg
import com.example.ui.theme.LogConsoleError
import com.example.ui.theme.LogConsoleMuted
import com.example.ui.theme.LogConsoleOk
import com.example.ui.theme.LogConsoleText
import com.example.ui.theme.LogConsoleWarn

private enum class LogFilter(val label: String) {
    ALL("Semua ID"),
    INSERTED("Lengkap"),
    MISSING("Ada Missing"),
    CONSOLE("Konsol Log"),
}

@Composable
fun LogsScreen(
    uiState: MainUiState,
    onCopyText: (String) -> Unit,
    onClearLogs: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var activeFilter by remember { mutableStateOf(LogFilter.ALL) }

    val insertedTotal = uiState.outputResult?.insertedPhotos ?: uiState.rowResults.sumOf { it.insertedCount }
    val missingTotal = uiState.outputResult?.missingCount ?: uiState.rowResults.sumOf { it.missingCount }
    val totalIds = uiState.outputResult?.totalTargets ?: uiState.rowResults.size
    val outputSize = uiState.outputResult?.let { PoleLogic.formatBytes(it.sizeBytes) } ?: "—"

    val filteredRows = remember(uiState.rowResults, activeFilter) {
        when (activeFilter) {
            LogFilter.ALL -> uiState.rowResults
            LogFilter.INSERTED -> uiState.rowResults.filter { it.folderFound && it.missingCount == 0 }
            LogFilter.MISSING -> uiState.rowResults.filter { !it.folderFound || it.missingCount > 0 }
            LogFilter.CONSOLE -> emptyList()
        }
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column {
                        Text(
                            text = "Log & Hasil Proses",
                            style = MaterialTheme.typography.headlineMedium,
                        )
                        Text(
                            text = "Ringkasan foto masuk, missing, dan riwayat konsol",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Row {
                        IconButton(
                            onClick = {
                                val text = uiState.logs.joinToString("\n") { "[${it.timestamp}] ${it.message}" }
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cm.setPrimaryClip(ClipData.newPlainText("Log Foto Tiang", text))
                                onCopyText("Log disalin ke clipboard.")
                            },
                            modifier = Modifier.testTag("copy_logs_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ContentCopy,
                                contentDescription = stringResource(R.string.action_copy_log),
                            )
                        }
                        IconButton(
                            onClick = onClearLogs,
                            modifier = Modifier.testTag("clear_logs_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = stringResource(R.string.action_clear_log),
                            )
                        }
                    }
                }
            }

            // 2x2 Summary KPI cards
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        MetricCard(
                            label = "Foto Masuk",
                            value = insertedTotal.toString(),
                            accentColor = MaterialTheme.colorScheme.primary,
                            icon = Icons.Rounded.AddPhotoAlternate,
                            modifier = Modifier.weight(1f),
                        )
                        MetricCard(
                            label = "Missing",
                            value = missingTotal.toString(),
                            accentColor = AmberTertiary,
                            icon = Icons.Rounded.WarningAmber,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        MetricCard(
                            label = "Total ID",
                            value = totalIds.toString(),
                            accentColor = MaterialTheme.colorScheme.secondary,
                            icon = Icons.Rounded.Numbers,
                            modifier = Modifier.weight(1f),
                        )
                        MetricCard(
                            label = "Ukuran Output",
                            value = outputSize,
                            accentColor = MaterialTheme.colorScheme.primary,
                            icon = Icons.Rounded.Storage,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

            // Filter Chips
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    LogFilter.entries.forEach { filter ->
                        FilterChip(
                            selected = activeFilter == filter,
                            onClick = { activeFilter = filter },
                            label = { Text(filter.label, maxLines = 1) },
                            modifier = Modifier.testTag("filter_${filter.name.lowercase()}_chip"),
                        )
                    }
                }
            }

            if (activeFilter == LogFilter.CONSOLE) {
                item {
                    ConsoleLogPanel(logs = uiState.logs)
                }
            } else if (filteredRows.isEmpty()) {
                item {
                    EmptyPlaceholder(
                        icon = Icons.AutoMirrored.Rounded.ReceiptLong,
                        title = if (uiState.rowResults.isEmpty()) {
                            "Belum ada hasil proses"
                        } else {
                            "Tidak ada ID di filter ini"
                        },
                        message = if (uiState.rowResults.isEmpty()) {
                            val indexedCount = uiState.selectedFolder?.totalPhotoCount
                            if (indexedCount != null) {
                                "$indexedCount foto terindeks. Jalankan proses di tab Proses untuk melihat status per ID tiang."
                            } else {
                                "Jalankan proses di tab Proses untuk melihat status foto per ID tiang."
                            }
                        } else {
                            "Ubah filter ke 'Semua ID' atau 'Konsol Log' untuk melihat detail lainnya."
                        },
                    )
                }
            } else {
                items(filteredRows, key = { "${it.poleId}_${it.rowNumber}" }) { row ->
                    RowResultCard(result = row)
                }
            }

            if (activeFilter != LogFilter.CONSOLE && uiState.logs.isNotEmpty()) {
                item {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Konsol Terbaru",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(6.dp))
                    ConsoleLogPanel(logs = uiState.logs.takeLast(12))
                }
            }

            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RowResultCard(result: RowProcessResult) {
    val isMissingAll = !result.folderFound
    val hasIssues = isMissingAll || result.missingCount > 0

    SectionCard(
        border = BorderStroke(
            1.dp,
            if (hasIssues) AmberTertiary.copy(alpha = 0.45f) else MaterialTheme.colorScheme.outlineVariant,
        ),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = when {
                        isMissingAll -> Icons.Rounded.FolderOff
                        hasIssues -> Icons.Rounded.WarningAmber
                        else -> Icons.Rounded.CheckCircle
                    },
                    contentDescription = null,
                    tint = when {
                        isMissingAll -> MaterialTheme.colorScheme.error
                        hasIssues -> AmberTertiary
                        else -> MaterialTheme.colorScheme.primary
                    },
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    text = result.poleId,
                    style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                MonoChip(text = "Baris ${result.rowNumber}")
                if (result.appendedRow) {
                    MonoChip(
                        text = "+Baru",
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                }
            }

            if (isMissingAll) {
                Text(
                    text = "Folder untuk ID ini tidak ditemukan di folder induk.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            } else {
                Text(
                    text = "Folder: ${result.folderName} • ${result.insertedCount}/${result.columns.size} foto masuk",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    result.columns.forEach { col ->
                        val isError = !col.inserted && col.reason != null && col.reason != "foto tidak ditemukan"
                        val bg = when {
                            col.inserted -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                            isError -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.8f)
                            else -> MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.7f)
                        }
                        val fg = when {
                            col.inserted -> MaterialTheme.colorScheme.onPrimaryContainer
                            isError -> MaterialTheme.colorScheme.onErrorContainer
                            else -> MaterialTheme.colorScheme.onTertiaryContainer
                        }
                        val detail = when {
                            col.inserted -> {
                                val cellLabel = col.anchorCell ?: col.columnLetter
                                val kbLabel = if (col.sizeBytes > 0) " • ${PoleLogic.formatBytes(col.sizeBytes.toLong())}" else ""
                                "$cellLabel: OK (${col.widthPx}×${col.heightPx}$kbLabel)"
                            }
                            isError -> "${col.columnLetter}: ERR"
                            else -> "${col.columnLetter}: MISS"
                        }
                        MonoChip(text = detail, containerColor = bg, contentColor = fg)
                    }
                }
                val failureDetails = result.columns
                    .filter { !it.inserted && !it.reason.isNullOrBlank() && it.reason != "foto tidak ditemukan" }
                    .map { col ->
                        val filePart = col.sourceFileName?.let { " ($it)" }.orEmpty()
                        "${col.columnLetter}$filePart: ${col.reason}"
                    }
                    .distinct()
                if (failureDetails.isNotEmpty()) {
                    Text(
                        text = failureDetails.take(3).joinToString("\n"),
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        }
    }
}

@Composable
private fun ConsoleLogPanel(logs: List<LogEntry>) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp)),
        color = LogConsoleBg,
        shape = RoundedCornerShape(16.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (logs.isEmpty()) {
                Text(
                    text = "// Log proses kosong",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                    color = LogConsoleMuted,
                )
            } else {
                logs.forEach { entry ->
                    val color = when (entry.level) {
                        LogLevel.INFO -> LogConsoleText
                        LogLevel.SUCCESS -> LogConsoleOk
                        LogLevel.WARNING -> LogConsoleWarn
                        LogLevel.ERROR -> LogConsoleError
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Text(
                            text = entry.timestamp,
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = LogConsoleMuted,
                        )
                        Text(
                            text = entry.message,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = if (entry.level == LogLevel.SUCCESS) FontWeight.Bold else FontWeight.Normal,
                            ),
                            color = color,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }
}
