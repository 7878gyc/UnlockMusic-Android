package com.um.decrypt.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.um.decrypt.ui.components.ChoiceChip
import com.um.decrypt.ui.components.GlassCard

@Composable
fun SettingsScreen(
    outputLabel: String?,
    rootStatus: String,
    concurrency: Int,
    kugouClient: String,
    kugouKeyCount: Int,
    kuwoKeyCount: Int,
    sqliteKeyCount: Int,
    allowKeyDiskCache: Boolean,
    redactLogs: Boolean,
    autoStripQualitySuffix: Boolean,
    recursiveScan: Boolean,
    outputInSourceDir: Boolean,
    onPickOutputDir: () -> Unit,
    onRecursiveScanChange: (Boolean) -> Unit,
    onOutputInSourceDirChange: (Boolean) -> Unit,
    onRefreshRoot: () -> Unit,
    onConcurrencyChange: (Int) -> Unit,
    onKugouClientChange: (String) -> Unit,
    onOpenKugouKeys: () -> Unit,
    onOpenKuwoKeys: () -> Unit,
    onOpenSqliteKeys: () -> Unit,
    onAllowKeyDiskCacheChange: (Boolean) -> Unit,
    onRedactLogsChange: (Boolean) -> Unit,
    onAutoStripQualitySuffixChange: (Boolean) -> Unit,
    onExportLogs: () -> Unit,
    onOpenAbout: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var pendingRedactOff by remember { mutableStateOf(false) }
    var pendingKeyDiskOn by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
    ) {
        Text("设置", style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(16.dp))

        GlassCard {
            SettingRow(
                icon = Icons.Rounded.Folder,
                title = "默认输出目录",
                value = outputLabel ?: "未选择",
                onClick = onPickOutputDir,
            )
            RowDivider()
            SettingSwitchRow(
                icon = Icons.Rounded.FolderOpen,
                title = "递归扫描子目录",
                subtitle = "全局默认；开启后选择目录时扫描所有子目录",
                checked = recursiveScan,
                onCheckedChange = onRecursiveScanChange,
            )
            RowDivider()
            SettingSwitchRow(
                icon = Icons.Rounded.FolderOpen,
                title = "在同目录输出",
                subtitle = "全局默认；开启后覆盖默认输出路径，输出到源文件所在目录（需写权限）",
                checked = outputInSourceDir,
                onCheckedChange = onOutputInSourceDirChange,
            )
            RowDivider()
            SettingRow(
                icon = Icons.Rounded.Shield,
                title = "Root 状态",
                value = rootStatus,
                onClick = onRefreshRoot,
            )
            RowDivider()

            Column(modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
                Text("并发解密数", style = MaterialTheme.typography.bodyLarge)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(1, 2, 3).forEach { n ->
                        ChoiceChip(
                            label = "$n",
                            selected = concurrency == n,
                            onClick = { onConcurrencyChange(n) },
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    "同时解密的任务数。1 最稳，3 最快；设备发热或解密大文件时建议 1–2。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            RowDivider()

            Column(modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Rounded.MusicNote,
                        contentDescription = null,
                        modifier = Modifier.size(22.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        "酷狗客户端",
                        modifier = Modifier.padding(start = 14.dp).weight(1f),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("auto" to "自动", "standard" to "标准版", "lite" to "概念版").forEach { (value, label) ->
                        ChoiceChip(
                            label = label,
                            selected = kugouClient == value,
                            onClick = { onKugouClientChange(value) },
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    "自动探测依次尝试标准版与概念版；切换会清空已缓存密钥。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            RowDivider()

            SettingRow(
                icon = Icons.Rounded.Key,
                title = "酷狗密钥管理",
                value = "$kugouKeyCount 条",
                onClick = onOpenKugouKeys,
            )
            RowDivider()
            SettingRow(
                icon = Icons.Rounded.Key,
                title = "酷我密钥管理",
                value = "$kuwoKeyCount 条",
                onClick = onOpenKuwoKeys,
            )
            RowDivider()
            SettingRow(
                icon = Icons.Rounded.UploadFile,
                title = "SQLite 密钥库（M4 预留）",
                value = "$sqliteKeyCount 条",
                onClick = onOpenSqliteKeys,
            )
            RowDivider()

            SettingSwitchRow(
                icon = Icons.Rounded.Lock,
                title = "密钥加密落盘",
                subtitle = "默认关闭；开启后用 Android Keystore 加密保存",
                checked = allowKeyDiskCache,
                onCheckedChange = { checked ->
                    if (checked) pendingKeyDiskOn = true else onAllowKeyDiskCacheChange(false)
                },
            )
            RowDivider()
            SettingSwitchRow(
                icon = Icons.Rounded.VisibilityOff,
                title = "日志脱敏",
                subtitle = "默认开启；路径替换为 <dir>/<hash8>/文件名",
                checked = redactLogs,
                onCheckedChange = { checked ->
                    if (!checked) pendingRedactOff = true else onRedactLogsChange(true)
                },
            )
            RowDivider()
            SettingSwitchRow(
                icon = Icons.Rounded.MusicNote,
                title = "自动删除音质后缀",
                subtitle = "默认关闭；去掉文件名末尾的 _SQ / _MQ / _HQ",
                checked = autoStripQualitySuffix,
                onCheckedChange = onAutoStripQualitySuffixChange,
            )
            RowDivider()

            SettingRow(
                icon = Icons.Rounded.UploadFile,
                title = "导出日志",
                value = "ZIP（logs.txt + tasks.tsv）",
                onClick = onExportLogs,
            )
            RowDivider()
            SettingRow(
                icon = Icons.Rounded.Info,
                title = "关于与许可证",
                value = "",
                onClick = onOpenAbout,
            )
        }

        Spacer(Modifier.height(80.dp))
    }

    if (pendingKeyDiskOn) {
        AlertDialog(
            onDismissRequest = { pendingKeyDiskOn = false },
            title = { Text("开启密钥加密落盘？") },
            text = {
                Text(
                    "开启后，从酷狗/酷我读到的密钥会用 Android Keystore 生成的 AES-256-GCM 密钥加密，" +
                        "保存在应用私有目录，便于重启后免 root 使用。\n\n" +
                        "注意：密钥仍只留在本机、不会上传；但设备获得 root 后，理论上仍可被提取。" +
                        "如果你只在本次会话临时使用，建议保持关闭。",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    pendingKeyDiskOn = false
                    onAllowKeyDiskCacheChange(true)
                }) { Text("确认开启") }
            },
            dismissButton = {
                TextButton(onClick = { pendingKeyDiskOn = false }) { Text("取消") }
            },
        )
    }

    if (pendingRedactOff) {
        AlertDialog(
            onDismissRequest = { pendingRedactOff = false },
            title = { Text("关闭日志脱敏？") },
            text = {
                Text(
                    "关闭后导出的日志会包含：\n" +
                        "· 完整的文件 URI 与文件名\n" +
                        "· 输出目录路径\n" +
                        "· 任务时间、耗时、错误码\n\n" +
                        "这些信息足以还原你的音乐库结构。仅在排障时临时关闭，" +
                        "导出后请自行保管，不要分享到公开位置。\n\n" +
                        "密钥本身在任何情况下都不会写入日志。",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    pendingRedactOff = false
                    onRedactLogsChange(false)
                }) { Text("仍要关闭") }
            },
            dismissButton = {
                TextButton(onClick = { pendingRedactOff = false }) { Text("保持开启") }
            },
        )
    }
}

@Composable
private fun RowDivider() {
    HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f))
}

@Composable
private fun SettingRow(
    icon: ImageVector,
    title: String,
    value: String,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = androidx.compose.ui.graphics.Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onSurface,
        onClick = onClick,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                icon,
                contentDescription = null,
                modifier = Modifier.size(22.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                title,
                modifier = Modifier.padding(start = 14.dp).weight(1f),
                style = MaterialTheme.typography.bodyLarge,
            )
            if (value.isNotEmpty()) {
                Text(
                    value,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = 8.dp, end = 4.dp),
                )
            }
            Text("›", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun SettingSwitchRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            icon,
            contentDescription = null,
            modifier = Modifier.size(22.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Column(modifier = Modifier.padding(start = 14.dp).weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
