package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.ExcelShareHelper
import com.example.model.AppDestination
import com.example.ui.screens.LogsScreen
import com.example.ui.screens.ProcessScreen
import com.example.ui.screens.SettingsScreen

private data class NavItem(
    val destination: AppDestination,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String,
)

private val NAV_ITEMS = listOf(
    NavItem(
        destination = AppDestination.PROCESS,
        selectedIcon = Icons.Rounded.PhotoLibrary,
        unselectedIcon = Icons.Outlined.PhotoLibrary,
        testTag = "nav_process",
    ),
    NavItem(
        destination = AppDestination.LOGS,
        selectedIcon = Icons.AutoMirrored.Rounded.ReceiptLong,
        unselectedIcon = Icons.AutoMirrored.Outlined.ReceiptLong,
        testTag = "nav_logs",
    ),
    NavItem(
        destination = AppDestination.SETTINGS,
        selectedIcon = Icons.Rounded.Tune,
        unselectedIcon = Icons.Outlined.Tune,
        testTag = "nav_settings",
    ),
)

@Composable
fun FotoTiangApp(
    viewModel: MainViewModel = viewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    // SAF zero-permission pickers (Play Policy compliant)
    val excelPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) viewModel.onExcelPicked(uri)
    }

    val folderPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree(),
    ) { uri ->
        if (uri != null) viewModel.onFolderPicked(uri)
    }

    val saveAsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(ExcelShareHelper.XLSX_MIME),
    ) { uri ->
        if (uri != null) viewModel.exportCurrentWorkbookToUri(uri)
    }

    LaunchedEffect(uiState.snackbarMessage) {
        val msg = uiState.snackbarMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.consumeSnackbar()
    }

    // Back button from secondary tabs returns to Process tab
    BackHandler(enabled = uiState.destination != AppDestination.PROCESS) {
        viewModel.selectDestination(AppDestination.PROCESS)
    }

    val missingBadgeCount = uiState.outputResult?.missingCount
        ?: uiState.rowResults.sumOf { it.missingCount }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 700.dp

        if (useNavRail) {
            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = { SnackbarHost(snackbarHostState) },
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                ) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    ) {
                        Spacer(Modifier.weight(1f))
                        NAV_ITEMS.forEach { item ->
                            val selected = uiState.destination == item.destination
                            NavigationRailItem(
                                selected = selected,
                                onClick = { viewModel.selectDestination(item.destination) },
                                icon = {
                                    NavItemIcon(
                                        item = item,
                                        selected = selected,
                                        missingCount = missingBadgeCount,
                                    )
                                },
                                label = { Text(item.destination.label) },
                                modifier = Modifier.testTag(item.testTag),
                            )
                        }
                        Spacer(Modifier.weight(1f))
                    }

                    Box(modifier = Modifier.weight(1f)) {
                        MainScreenContent(
                            uiState = uiState,
                            onPickExcel = {
                                excelPicker.launch(
                                    arrayOf(
                                        ExcelShareHelper.XLSX_MIME,
                                        "application/octet-stream",
                                    )
                                )
                            },
                            onCreateSampleTemplate = { viewModel.generateSampleTemplate() },
                            onPickFolder = { folderPicker.launch(null) },
                            onAssetProfileChange = viewModel::selectAssetProfile,
                            onFitModeChange = viewModel::setFitMode,
                            onSheetNameChange = viewModel::setSheetName,
                            onStartRowChange = viewModel::setStartRowInput,
                            onModeChange = viewModel::setMode,
                            onManualIdsChange = viewModel::setManualIdsInput,
                            onRunProcess = viewModel::startProcess,
                            onSaveOutputAs = { fileName -> saveAsLauncher.launch(fileName) },
                            onShareOutput = {
                                uiState.outputResult?.let { ExcelShareHelper.shareXlsx(context, it.file) }
                            },
                            onOpenOutput = {
                                val out = uiState.outputResult ?: return@MainScreenContent
                                val opened = ExcelShareHelper.openXlsx(context, out.file)
                                if (!opened) {
                                    // Fallback to Share sheet if no spreadsheet viewer installed
                                    ExcelShareHelper.shareXlsx(context, out.file)
                                }
                            },
                            onViewLogs = { viewModel.selectDestination(AppDestination.LOGS) },
                            onCycleTheme = {
                                val all = com.example.model.ThemeAccent.entries
                                val next = all[(all.indexOf(uiState.settings.themeAccent) + 1) % all.size]
                                viewModel.updateSettings { it.copy(themeAccent = next) }
                                viewModel.showMessage("Tema diganti ke ${next.label}")
                            },
                            onCopyFeedback = { msg -> viewModel.showMessage(msg) },
                            onClearLogs = viewModel::clearLogs,
                            onUpdateSettings = viewModel::updateSettings,
                            onUpsertRule = viewModel::upsertColumnRule,
                            onDeleteRule = viewModel::deleteColumnRule,
                            onResetDefaults = viewModel::resetSettingsToDefault,
                        )
                    }
                }
            }
        } else {
            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = { SnackbarHost(snackbarHostState) },
                bottomBar = {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars),
                    ) {
                        NAV_ITEMS.forEach { item ->
                            val selected = uiState.destination == item.destination
                            NavigationBarItem(
                                selected = selected,
                                onClick = { viewModel.selectDestination(item.destination) },
                                icon = {
                                    NavItemIcon(
                                        item = item,
                                        selected = selected,
                                        missingCount = missingBadgeCount,
                                    )
                                },
                                label = { Text(item.destination.label) },
                                modifier = Modifier.testTag(item.testTag),
                            )
                        }
                    }
                },
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                ) {
                    MainScreenContent(
                        uiState = uiState,
                        onPickExcel = {
                            excelPicker.launch(
                                arrayOf(
                                    ExcelShareHelper.XLSX_MIME,
                                    "application/octet-stream",
                                )
                            )
                        },
                        onCreateSampleTemplate = { viewModel.generateSampleTemplate() },
                        onPickFolder = { folderPicker.launch(null) },
                        onAssetProfileChange = viewModel::selectAssetProfile,
                        onFitModeChange = viewModel::setFitMode,
                        onSheetNameChange = viewModel::setSheetName,
                        onStartRowChange = viewModel::setStartRowInput,
                        onModeChange = viewModel::setMode,
                        onManualIdsChange = viewModel::setManualIdsInput,
                        onRunProcess = viewModel::startProcess,
                        onSaveOutputAs = { fileName -> saveAsLauncher.launch(fileName) },
                        onShareOutput = {
                            uiState.outputResult?.let { ExcelShareHelper.shareXlsx(context, it.file) }
                        },
                        onOpenOutput = {
                            val out = uiState.outputResult ?: return@MainScreenContent
                            val opened = ExcelShareHelper.openXlsx(context, out.file)
                            if (!opened) {
                                ExcelShareHelper.shareXlsx(context, out.file)
                            }
                        },
                        onViewLogs = { viewModel.selectDestination(AppDestination.LOGS) },
                        onCycleTheme = {
                            val all = com.example.model.ThemeAccent.entries
                            val next = all[(all.indexOf(uiState.settings.themeAccent) + 1) % all.size]
                            viewModel.updateSettings { it.copy(themeAccent = next) }
                            viewModel.showMessage("Tema diganti ke ${next.label}")
                        },
                        onCopyFeedback = { msg -> viewModel.showMessage(msg) },
                        onClearLogs = viewModel::clearLogs,
                        onUpdateSettings = viewModel::updateSettings,
                        onUpsertRule = viewModel::upsertColumnRule,
                        onDeleteRule = viewModel::deleteColumnRule,
                        onResetDefaults = viewModel::resetSettingsToDefault,
                    )
                }
            }
        }
    }
}

@Composable
private fun NavItemIcon(
    item: NavItem,
    selected: Boolean,
    missingCount: Int,
) {
    val icon = if (selected) item.selectedIcon else item.unselectedIcon
    if (item.destination == AppDestination.LOGS && missingCount > 0) {
        BadgedBox(
            badge = {
                Badge(
                    containerColor = MaterialTheme.colorScheme.tertiary,
                    contentColor = MaterialTheme.colorScheme.onTertiary,
                ) {
                    Text(if (missingCount > 99) "99+" else missingCount.toString())
                }
            },
        ) {
            Icon(imageVector = icon, contentDescription = item.destination.label)
        }
    } else {
        Icon(imageVector = icon, contentDescription = item.destination.label)
    }
}

@Composable
private fun MainScreenContent(
    uiState: com.example.model.MainUiState,
    onPickExcel: () -> Unit,
    onCreateSampleTemplate: () -> Unit,
    onPickFolder: () -> Unit,
    onAssetProfileChange: (com.example.model.AssetProfile) -> Unit,
    onFitModeChange: (com.example.model.FitMode) -> Unit,
    onSheetNameChange: (String) -> Unit,
    onStartRowChange: (String) -> Unit,
    onModeChange: (com.example.model.ProcessMode) -> Unit,
    onManualIdsChange: (String) -> Unit,
    onRunProcess: () -> Unit,
    onSaveOutputAs: (String) -> Unit,
    onShareOutput: () -> Unit,
    onOpenOutput: () -> Unit,
    onViewLogs: () -> Unit,
    onCycleTheme: () -> Unit,
    onCopyFeedback: (String) -> Unit,
    onClearLogs: () -> Unit,
    onUpdateSettings: ((com.example.model.AppSettings) -> com.example.model.AppSettings) -> Unit,
    onUpsertRule: (String?, com.example.model.ColumnRule) -> Unit,
    onDeleteRule: (String) -> Unit,
    onResetDefaults: () -> Unit,
) {
    Crossfade(targetState = uiState.destination, label = "destination_crossfade") { dest ->
        when (dest) {
            AppDestination.PROCESS -> ProcessScreen(
                uiState = uiState,
                onPickExcel = onPickExcel,
                onCreateSampleTemplate = onCreateSampleTemplate,
                onPickFolder = onPickFolder,
                onAssetProfileChange = onAssetProfileChange,
                onFitModeChange = onFitModeChange,
                onSheetNameChange = onSheetNameChange,
                onStartRowChange = onStartRowChange,
                onModeChange = onModeChange,
                onManualIdsChange = onManualIdsChange,
                onRunProcess = onRunProcess,
                onSaveOutputAs = onSaveOutputAs,
                onShareOutput = onShareOutput,
                onOpenOutput = onOpenOutput,
                onViewLogs = onViewLogs,
                onCycleTheme = onCycleTheme,
            )
            AppDestination.LOGS -> LogsScreen(
                uiState = uiState,
                onCopyText = onCopyFeedback,
                onClearLogs = onClearLogs,
            )
            AppDestination.SETTINGS -> SettingsScreen(
                settings = uiState.settings,
                onUpdateSettings = onUpdateSettings,
                onUpsertRule = onUpsertRule,
                onDeleteRule = onDeleteRule,
                onResetDefaults = onResetDefaults,
            )
        }
    }
}
