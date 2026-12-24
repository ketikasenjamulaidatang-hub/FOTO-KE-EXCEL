package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.PoleLogic
import com.example.model.AppSettings
import com.example.model.ColumnRule
import com.example.model.ThemeAccent
import com.example.model.ThemeMode
import com.example.ui.components.MonoChip
import com.example.ui.components.SectionCard
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.swatchColor
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    settings: AppSettings,
    onUpdateSettings: ((AppSettings) -> AppSettings) -> Unit,
    onUpsertRule: (originalCol: String?, newRule: ColumnRule) -> Unit,
    onDeleteRule: (String) -> Unit,
    onResetDefaults: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var editingRule by remember { mutableStateOf<ColumnRule?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }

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
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Pengaturan",
                            style = MaterialTheme.typography.headlineMedium,
                        )
                        Text(
                            text = "Tema, warna aksen, pemetaan kolom & gambar",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    FilledTonalButton(
                        onClick = { showAddDialog = true },
                        modifier = Modifier.testTag("add_column_rule_button"),
                    ) {
                        Icon(
                            Icons.Rounded.Add,
                            contentDescription = stringResource(R.string.cd_add_column),
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("Kolom")
                    }
                }
            }

            // Theme & Appearance Card
            item {
                SectionCard {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Palette,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp),
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Tema & Tampilan",
                                    style = MaterialTheme.typography.titleMedium,
                                )
                                Text(
                                    text = "Aksen aktif: ${settings.themeAccent.label}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }

                        SingleChoiceSegmentedButtonRow(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("theme_mode_selector"),
                        ) {
                            ThemeMode.entries.forEachIndexed { idx, mode ->
                                SegmentedButton(
                                    selected = settings.themeMode == mode,
                                    onClick = { onUpdateSettings { it.copy(themeMode = mode) } },
                                    shape = SegmentedButtonDefaults.itemShape(
                                        index = idx,
                                        count = ThemeMode.entries.size,
                                    ),
                                    modifier = Modifier.testTag("theme_mode_${mode.name.lowercase()}"),
                                ) {
                                    Text(mode.label, maxLines = 1)
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            ThemeAccent.entries.forEach { accent ->
                                val selected = settings.themeAccent == accent
                                val swatch = accent.swatchColor()
                                Box(
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .size(44.dp)
                                        .clip(CircleShape)
                                        .background(swatch)
                                        .then(
                                            if (selected) {
                                                Modifier.border(
                                                    width = 3.dp,
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    shape = CircleShape,
                                                )
                                            } else {
                                                Modifier.border(
                                                    width = 1.dp,
                                                    color = MaterialTheme.colorScheme.outlineVariant,
                                                    shape = CircleShape,
                                                )
                                            }
                                        )
                                        .clickable {
                                            onUpdateSettings { it.copy(themeAccent = accent) }
                                        }
                                        .semantics { contentDescription = "Tema ${accent.label}" }
                                        .testTag("theme_accent_${accent.name.lowercase()}"),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (selected) {
                                        Icon(
                                            imageVector = Icons.Rounded.Check,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(22.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Column Keyword Rules (KOLOM_MAP)
            items(settings.columnRules, key = { it.columnLetter }) { rule ->
                SectionCard {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(MaterialTheme.colorScheme.primaryContainer),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = rule.columnLetter,
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.Bold,
                                    ),
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = rule.title,
                                    style = MaterialTheme.typography.titleSmall,
                                )
                                Text(
                                    text = "${rule.keywords.size} kata kunci pencocokan nama file",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            IconButton(
                                onClick = { editingRule = rule },
                                modifier = Modifier.testTag("edit_rule_${rule.columnLetter.lowercase()}"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Edit,
                                    contentDescription = stringResource(R.string.cd_edit_column),
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                            if (settings.columnRules.size > 1) {
                                IconButton(
                                    onClick = { onDeleteRule(rule.columnLetter) },
                                    modifier = Modifier.testTag("delete_rule_${rule.columnLetter.lowercase()}"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteOutline,
                                        contentDescription = stringResource(R.string.cd_delete_column),
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            }
                        }

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            rule.keywords.forEach { kw ->
                                MonoChip(text = kw)
                            }
                        }
                    }
                }
            }

            // Image & Layout Preferences
            item {
                SectionCard {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Text(
                            text = "Kompresi Gambar & Ukuran Sel",
                            style = MaterialTheme.typography.titleMedium,
                        )

                        Column {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = "Kualitas JPEG Awal",
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                                Text(
                                    text = "${settings.jpegQuality}%",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.Bold,
                                    ),
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                            Slider(
                                value = settings.jpegQuality.toFloat(),
                                onValueChange = { value ->
                                    onUpdateSettings { it.copy(jpegQuality = value.roundToInt()) }
                                },
                                valueRange = 45f..95f,
                                steps = 9,
                                modifier = Modifier.testTag("jpeg_quality_slider"),
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            OutlinedTextField(
                                value = settings.maxPhotoKb.toString(),
                                onValueChange = { raw ->
                                    val v = raw.filter { it.isDigit() }.toIntOrNull()
                                    if (v != null && v in 15..1024) {
                                        onUpdateSettings { it.copy(maxPhotoKb = v) }
                                    }
                                },
                                label = { Text("Max KB / Foto") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("max_kb_input"),
                            )
                            OutlinedTextField(
                                value = String.format(java.util.Locale.US, "%.1f", settings.dpiScale),
                                onValueChange = { raw ->
                                    val v = raw.replace(',', '.').toDoubleOrNull()
                                    if (v != null && v in 0.5..2.0) {
                                        onUpdateSettings { it.copy(dpiScale = v) }
                                    }
                                },
                                label = { Text("Scale (0.5–2.0)") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("dpi_scale_input"),
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            OutlinedTextField(
                                value = settings.fallbackRowHeightPt.toInt().toString(),
                                onValueChange = { raw ->
                                    val v = raw.filter { it.isDigit() }.toDoubleOrNull()
                                    if (v != null && v in 30.0..400.0) {
                                        onUpdateSettings { it.copy(fallbackRowHeightPt = v) }
                                    }
                                },
                                label = { Text("Tinggi Baris (pt)") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.weight(1f),
                            )
                            OutlinedTextField(
                                value = settings.fallbackColWidthChars.toInt().toString(),
                                onValueChange = { raw ->
                                    val v = raw.filter { it.isDigit() }.toDoubleOrNull()
                                    if (v != null && v in 8.0..80.0) {
                                        onUpdateSettings { it.copy(fallbackColWidthChars = v) }
                                    }
                                },
                                label = { Text("Lebar Kolom (ch)") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.weight(1f),
                            )
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Koreksi Rotasi EXIF",
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                                Text(
                                    text = "Otomatis luruskan foto kamera HP sebelum disisipkan",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Switch(
                                checked = settings.autoRotateExif,
                                onCheckedChange = { checked ->
                                    onUpdateSettings { it.copy(autoRotateExif = checked) }
                                },
                                modifier = Modifier.testTag("exif_rotate_switch"),
                            )
                        }
                    }
                }
            }

            // Reset button
            item {
                OutlinedButton(
                    onClick = onResetDefaults,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("reset_defaults_button"),
                ) {
                    Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.action_reset_defaults))
                }
            }

            // Parity note card
            item {
                SectionCard(
                    containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.4f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.2f)),
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Info,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(20.dp),
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "Mesin OOXML Asli (Android)",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                            )
                            Text(
                                text = "Mencari folder ID secara persis atau sebagian, memilih foto terbaru berdasarkan waktu ubah (.jpg/.jpeg/.png/.webp), menyesuaikan ukuran ke sel (PX_TO_PT = 0.75), lalu menyimpan ke <nama>_output.xlsx langsung di perangkat tanpa internet.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "Dibuat oleh ewith revenge • Untuk pemakaian pribadi",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                ),
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(16.dp)) }
        }
    }

    if (showAddDialog) {
        ColumnRuleDialog(
            initial = null,
            onDismiss = { showAddDialog = false },
            onSave = { rule ->
                onUpsertRule(null, rule)
                showAddDialog = false
            },
        )
    }

    editingRule?.let { current ->
        ColumnRuleDialog(
            initial = current,
            onDismiss = { editingRule = null },
            onSave = { updated ->
                onUpsertRule(current.columnLetter, updated)
                editingRule = null
            },
        )
    }
}

@Composable
private fun ColumnRuleDialog(
    initial: ColumnRule?,
    onDismiss: () -> Unit,
    onSave: (ColumnRule) -> Unit,
) {
    var colInput by remember(initial) { mutableStateOf(initial?.columnLetter ?: "") }
    var titleInput by remember(initial) { mutableStateOf(initial?.title ?: "") }
    var keywordsInput by remember(initial) {
        mutableStateOf(initial?.keywords?.joinToString(", ") ?: "")
    }

    val colValid = PoleLogic.isValidColumnLetter(colInput)
    val parsedKeywords = keywordsInput.split(",", ";", "\n")
        .map { it.trim() }
        .filter { it.isNotEmpty() }
    val canSave = colValid && parsedKeywords.isNotEmpty()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(if (initial == null) "Tambah Pemetaan Kolom" else "Ubah Kolom ${initial.columnLetter}")
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = colInput,
                    onValueChange = { colInput = it.uppercase().filter { ch -> ch in 'A'..'Z' }.take(3) },
                    label = { Text("Huruf Kolom (mis. B, C, F)") },
                    singleLine = true,
                    isError = colInput.isNotEmpty() && !colValid,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = titleInput,
                    onValueChange = { titleInput = it },
                    label = { Text("Nama Kategori") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = keywordsInput,
                    onValueChange = { keywordsInput = it },
                    label = { Text("Kata Kunci (pisah koma)") },
                    minLines = 2,
                    maxLines = 4,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        ColumnRule(
                            columnLetter = colInput.trim().uppercase(),
                            title = titleInput.trim().ifBlank { "Kolom ${colInput.trim().uppercase()}" },
                            keywords = parsedKeywords,
                        )
                    )
                },
                enabled = canSave,
            ) {
                Text("Simpan")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Batal")
            }
        },
    )
}
