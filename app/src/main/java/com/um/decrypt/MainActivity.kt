package com.um.decrypt

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.um.decrypt.ui.AboutScreen
import com.um.decrypt.ui.AppViewModel
import com.um.decrypt.ui.HistoryScreen
import com.um.decrypt.ui.KeyKind
import com.um.decrypt.ui.KeysScreen
import com.um.decrypt.ui.SettingsScreen
import com.um.decrypt.ui.UnlockScreen
import com.um.decrypt.ui.components.BottomTab
import com.um.decrypt.ui.components.CapsuleBottomBar
import com.um.decrypt.ui.components.UmBackground
import com.um.decrypt.ui.theme.UmTheme

private enum class Screen { Unlock, History, Settings, KeysKugou, KeysKuwo, About }

class MainActivity : ComponentActivity() {

    private val viewModel: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            UmTheme {
                AppRoot(viewModel)
            }
        }
    }

    @Composable
    private fun AppRoot(vm: AppViewModel) {
        var screen by remember { mutableStateOf(Screen.Unlock) }
        val tasks by vm.tasks.collectAsState()
        val running by vm.running.collectAsState()

        val pickFiles = rememberLauncherForActivityResult(
            ActivityResultContracts.OpenMultipleDocuments(),
        ) { uris ->
            if (uris.isNotEmpty()) {
                vm.importDocuments(uris)
                screen = Screen.History
            }
        }

        val pickDirectory = rememberLauncherForActivityResult(
            ActivityResultContracts.OpenDocumentTree(),
        ) { uri ->
            if (uri != null) {
                runCatching {
                    contentResolver.takePersistableUriPermission(
                        uri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                    )
                }
                vm.setOutputTree(uri)
            }
        }

        val importKugouKeys = rememberLauncherForActivityResult(
            ActivityResultContracts.OpenDocument(),
        ) { uri -> if (uri != null) vm.importKeys(uri) }

        val importKuwoKeys = rememberLauncherForActivityResult(
            ActivityResultContracts.OpenDocument(),
        ) { uri -> if (uri != null) vm.importKuwoKeys(uri) }

        val exportLogs = rememberLauncherForActivityResult(
            ActivityResultContracts.CreateDocument("application/zip"),
        ) { uri -> if (uri != null) vm.exportLogs(uri) }

        LaunchedEffect(screen) {
            if (screen == Screen.Settings) vm.refreshRootStatus()
        }

        val historySubtitle = if (tasks.isEmpty()) {
            "未找到任务历史"
        } else {
            val ok = tasks.count { it.state == com.um.decrypt.model.TaskState.SUCCESS }
            "共 ${tasks.size} 项 · 成功 $ok"
        }

        UmBackground {
            Scaffold(
                containerColor = Color.Transparent,
                bottomBar = {
                    if (screen == Screen.Unlock || screen == Screen.Settings) {
                        CapsuleBottomBar(
                            items = listOf(
                                BottomTab(
                                    label = "解锁",
                                    icon = Icons.Rounded.LockOpen,
                                    selected = screen == Screen.Unlock,
                                    onClick = { screen = Screen.Unlock },
                                ),
                                BottomTab(
                                    label = "设置",
                                    icon = Icons.Rounded.Settings,
                                    selected = screen == Screen.Settings,
                                    onClick = { screen = Screen.Settings },
                                ),
                            ),
                        )
                    }
                },
            ) { padding ->
                Box(modifier = Modifier.fillMaxSize().padding(padding)) {
                    when (screen) {
                        Screen.Unlock -> UnlockScreen(
                            outputLabel = vm.outputTreeUri,
                            historySubtitle = historySubtitle,
                            onStartConversion = { pickFiles.launch(arrayOf("*/*")) },
                            onOpenHistory = { screen = Screen.History },
                            onOpenSettings = { screen = Screen.Settings },
                        )

                        Screen.History -> HistoryScreen(
                            tasks = tasks,
                            running = running,
                            outputLabel = vm.outputTreeUri,
                            lastSkippedCount = vm.lastSkippedCount,
                            onBack = { screen = Screen.Unlock },
                            onImport = { pickFiles.launch(arrayOf("*/*")) },
                            onResume = vm::resume,
                            onCancel = vm::cancel,
                            onRetryFailed = vm::retryFailed,
                            onClearFinished = vm::clearFinished,
                            onClearFailed = vm::clearFailed,
                        )

                        Screen.Settings -> SettingsScreen(
                            outputLabel = vm.outputTreeUri,
                            rootStatus = vm.rootStatus,
                            kugouClient = vm.kugouClient,
                            kugouKeyCount = vm.keyCount,
                            kuwoKeyCount = vm.kuwoKeyCount,
                            allowKeyDiskCache = vm.allowKeyDiskCache,
                            redactLogs = vm.redactLogs,
                            onPickOutputDir = { pickDirectory.launch(null) },
                            onRefreshRoot = vm::refreshRootStatus,
                            onKugouClientChange = vm::updateKugouClient,
                            onOpenKugouKeys = { screen = Screen.KeysKugou },
                            onOpenKuwoKeys = { screen = Screen.KeysKuwo },
                            onAllowKeyDiskCacheChange = vm::updateAllowKeyDiskCache,
                            onRedactLogsChange = vm::updateRedactLogs,
                            onExportLogs = { exportLogs.launch("um-android-logs.zip") },
                            onOpenAbout = { screen = Screen.About },
                        )

                        Screen.KeysKugou -> KeysScreen(
                            kind = KeyKind.KUGOU,
                            status = vm.keyStatus,
                            count = vm.keyCount,
                            kugouClientLabel = clientLabel(vm.kugouClient),
                            onImport = { importKugouKeys.launch(arrayOf("*/*")) },
                            onRefresh = vm::refreshKeys,
                            onBack = { screen = Screen.Settings },
                        )

                        Screen.KeysKuwo -> KeysScreen(
                            kind = KeyKind.KUWO,
                            status = vm.kuwoKeyStatus,
                            count = vm.kuwoKeyCount,
                            kugouClientLabel = null,
                            onImport = { importKuwoKeys.launch(arrayOf("*/*")) },
                            onRefresh = vm::refreshKuwoKeys,
                            onBack = { screen = Screen.Settings },
                        )

                        Screen.About -> AboutScreen(onBack = { screen = Screen.Settings })
                    }
                }
            }
        }
    }
}

private fun clientLabel(value: String): String = when (value) {
    "standard" -> "标准版"
    "lite" -> "概念版"
    else -> "自动探测"
}
