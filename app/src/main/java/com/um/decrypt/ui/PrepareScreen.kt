package com.um.decrypt.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.unit.dp
import com.um.decrypt.model.EncryptedFormat
import com.um.decrypt.ui.components.FlatButton
import com.um.decrypt.ui.components.FlatOutlinedButton
import com.um.decrypt.ui.components.GlassCard

/**
 * 新建转换配置页：选文件、选输出目录、勾选项、看预览，然后开始。
 */
@Composable
fun PrepareScreen(
    files: List<StagedFile>,
    skipped: Int,
    skippedDirs: Int,
    importNotice: String?,
    outputPath: String?,
    overwriteExisting: Boolean,
    deleteSourceFile: Boolean,
    recursiveScan: Boolean,
    outputInSourceDir: Boolean,
    globalRecursiveScan: Boolean,
    globalOutputInSourceDir: Boolean,
    onRecursiveScanChange: (Boolean) -> Unit,
    onOutputInSourceDirChange: (Boolean) -> Unit,
    onBack: () -> Unit,
    onPickFiles: () -> Unit,
    onPickDirectory: () -> Unit,
    onPickOutput: () -> Unit,
    onRemoveFile: (String) -> Unit,
    onClearFiles: () -> Unit,
    onOverwriteChange: (Boolean) -> Unit,
    onDeleteSourceChange: (Boolean) -> Unit,
    onStart: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var pendingOverwrite by remember { mutableStateOf(false) }
    var pendingDeleteSource by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.Rounded.ArrowBack, contentDescription = "返回")
            }
            Text("新建转换", style = MaterialTheme.typography.headlineSmall)
        }

        Spacer(Modifier.height(8.dp))
        GlassCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("解密文件", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                Text("${files.size} 首", style = MaterialTheme.typography.bodySmall)
            }
            Spacer(Modifier.height(4.dp))
            if (files.isEmpty()) {
                Text(
                    "还没有选择文件。支持 .ncm / .kgg / .kgm / .kgma / .vpr / .kge / .kwm。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Text(
                    "已跳过 $skipped 个不支持的文件、$skippedDirs 个子目录" +
                        if (recursiveScan) "（已递归扫描所有子目录）" else "（未递归）",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (importNotice != null) {
                Spacer(Modifier.height(6.dp))
                Text(
                    importNotice,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FlatButton(onClick = onPickFiles, shape = RoundedCornerShape(50)) { Text("选择文件") }
                FlatOutlinedButton(onClick = onPickDirectory, shape = RoundedCornerShape(50)) { Text("选择目录") }
                if (files.isNotEmpty()) {
                    FlatOutlinedButton(onClick = onClearFiles, shape = RoundedCornerShape(50)) { Text("清空") }
                }
            }

            if (files.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f))
                files.forEach { file ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(file.displayName, style = MaterialTheme.typography.bodyMedium)
                        }
                        IconButton(onClick = { onRemoveFile(file.uri) }) {
                            Icon(
                                Icons.Rounded.Close,
                                contentDescription = "移除",
                                modifier = Modifier.height(18.dp),
                            )
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        GlassCard {
            Text("输出目录", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(6.dp))
            if (outputInSourceDir) {
                Text(
                    "同目录输出：写入每个源文件所在目录（覆盖默认输出路径）",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "默认输出目录：${outputPath ?: "未选择"}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Text(
                    outputPath ?: "未选择",
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (outputPath == null) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                )
            }
            Spacer(Modifier.height(10.dp))
            FlatOutlinedButton(onClick = onPickOutput, shape = RoundedCornerShape(50)) { Text("选择默认目录") }
        }

        Spacer(Modifier.height(12.dp))
        GlassCard {
            Text("选项", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(8.dp))

            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("递归扫描所有子目录", style = MaterialTheme.typography.bodyLarge)
                    Text(
                        "仅本次生效，不改变全局设置" +
                            if (recursiveScan != globalRecursiveScan) " · 已覆盖全局" else "",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(checked = recursiveScan, onCheckedChange = onRecursiveScanChange)
            }
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("在同目录输出", style = MaterialTheme.typography.bodyLarge)
                    Text(
                        "仅本次生效，覆盖默认输出路径（需目标目录写权限）" +
                            if (outputInSourceDir != globalOutputInSourceDir) " · 已覆盖全局" else "",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(checked = outputInSourceDir, onCheckedChange = onOutputInSourceDirChange)
            }
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("覆盖已有文件", style = MaterialTheme.typography.bodyLarge)
                    Text(
                        "关闭时同名文件自动加 (1)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = overwriteExisting,
                    onCheckedChange = { checked ->
                        if (checked) pendingOverwrite = true else onOverwriteChange(false)
                    },
                )
            }
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("删除源文件", style = MaterialTheme.typography.bodyLarge)
                    Text(
                        "解密成功后删除原加密文件，不可恢复",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                Switch(
                    checked = deleteSourceFile,
                    onCheckedChange = { checked ->
                        if (checked) pendingDeleteSource = true else onDeleteSourceChange(false)
                    },
                )
            }
        }

        Spacer(Modifier.height(12.dp))
        GlassCard {
            Text("解密预览", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(6.dp))
            if (files.isEmpty()) {
                Text(
                    "选择文件后会在这里列出将要解密的歌曲。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                files.forEachIndexed { index, file ->
                    val format = EncryptedFormat.fromFileName(file.displayName)?.extension ?: "?"
                    Text(
                        "${index + 1}. ${file.displayName}  [$format]",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 2.dp),
                    )
                }
            }
        }

        Spacer(Modifier.height(16.dp))
        FlatButton(
            onClick = onStart,
            enabled = files.isNotEmpty() && (outputInSourceDir || outputPath != null),
            modifier = Modifier.fillMaxWidth().height(54.dp),
            shape = RoundedCornerShape(50),
        ) {
            Text("开始转换（${files.size} 首）", style = MaterialTheme.typography.titleMedium)
        }
        Spacer(Modifier.height(80.dp))
    }

    if (pendingOverwrite) {
        AlertDialog(
            onDismissRequest = { pendingOverwrite = false },
            title = { Text("开启覆盖已有文件？") },
            text = {
                Text(
                    "开启后，输出目录中与解密结果同名的文件会被直接替换，不会保留旧版本，也不会提示。" +
                        "原加密文件不受影响。",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    pendingOverwrite = false
                    onOverwriteChange(true)
                }) { Text("确认开启") }
            },
            dismissButton = { TextButton(onClick = { pendingOverwrite = false }) { Text("取消") } },
        )
    }

    if (pendingDeleteSource) {
        AlertDialog(
            onDismissRequest = { pendingDeleteSource = false },
            title = { Text("开启删除源文件？") },
            text = {
                Text(
                    "开启后，每个文件解密并写入成功后，原始的加密文件会被**永久删除**，" +
                        "不进回收站、无法恢复。\n\n" +
                        "只有解密成功才会删除；失败的文件会保留。\n\n" +
                        "如果你不确定，请保持关闭——存储空间通常不值得用原文件去换。",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    pendingDeleteSource = false
                    onDeleteSourceChange(true)
                }) { Text("我明白，开启") }
            },
            dismissButton = { TextButton(onClick = { pendingDeleteSource = false }) { Text("保持关闭") } },
        )
    }
}
