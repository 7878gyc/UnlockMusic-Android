package com.um.decrypt.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.um.decrypt.core.TaskLog
import com.um.decrypt.model.DecryptTask
import com.um.decrypt.model.TaskState

@Composable
fun MainScreen(
    tasks: List<DecryptTask>,
    running: Boolean,
    outputLabel: String?,
    lastSkippedCount: Int,
    onPickFiles: () -> Unit,
    onPickDirectory: () -> Unit,
    onResume: () -> Unit,
    onCancel: () -> Unit,
    onRetryFailed: () -> Unit,
    onClearFinished: () -> Unit,
    onClearFailed: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenKeys: () -> Unit,
) {
    var showLogs by remember { mutableStateOf(false) }

    val total = tasks.size
    val finished = tasks.count { it.state == TaskState.SUCCESS }
    val failed = tasks.count { it.state == TaskState.FAILED }
    val handled = tasks.count { it.isFinished || it.state == TaskState.FAILED }
    val pending = tasks.count { it.state == TaskState.PENDING || it.state == TaskState.RUNNING }

    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Text("UM-Android", style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(2.dp))
        Text(
            text = "输出目录：${outputLabel ?: "未选择"}",
            style = MaterialTheme.typography.bodySmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )

        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = onPickFiles) { Text("导入文件") }
            OutlinedButton(onClick = onPickDirectory) { Text("输出目录") }
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = onResume,
                enabled = !running && pending > 0 && outputLabel != null,
            ) {
                Text(if (running) "解密中…" else "开始 / 继续")
            }
            OutlinedButton(onClick = onCancel, enabled = running) { Text("停止") }
            OutlinedButton(onClick = { showLogs = true }) { Text("日志") }
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onRetryFailed, enabled = failed > 0) { Text("重试失败") }
            OutlinedButton(onClick = onClearFailed, enabled = failed > 0) { Text("清空失败") }
            OutlinedButton(onClick = onClearFinished, enabled = finished > 0) { Text("清空完成") }
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onOpenSettings) { Text("设置") }
            OutlinedButton(onClick = onOpenKeys) { Text("密钥") }
        }

        Spacer(Modifier.height(12.dp))
        if (running || total > 0) {
            val fraction = if (total == 0) 0f else handled.toFloat() / total
            LinearProgressIndicator(
                progress = { fraction },
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(6.dp))
        }
        Text(
            text = "共 $total 项 · 待处理 $pending · 成功 $finished · 失败 $failed" +
                if (lastSkippedCount > 0) " · 已跳过 $lastSkippedCount 个不支持的文件" else "",
            style = MaterialTheme.typography.bodySmall,
        )

        HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

        if (tasks.isEmpty()) {
            Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                Text("还没有任务。")
                Spacer(Modifier.height(4.dp))
                Text(
                    "点\"导入文件\"选择 .ncm / .kgg / .kgm / .kgma / .vpr / .kge / .kwm。\n" +
                        "第一次使用请先到\"设置\"里选输出目录。",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(tasks, key = { it.id }) { task ->
                    TaskRow(task)
                }
            }
        }
    }

    if (showLogs) {
        LogDialog(onDismiss = { showLogs = false })
    }
}

@Composable
private fun TaskRow(task: DecryptTask) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(10.dp)) {
            Text(task.displayName, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stateLabel(task),
                    style = MaterialTheme.typography.bodySmall,
                    color = stateColor(task),
                )
                task.outputName?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun stateColor(task: DecryptTask) = when (task.state) {
    TaskState.FAILED -> MaterialTheme.colorScheme.error
    TaskState.SUCCESS -> MaterialTheme.colorScheme.primary
    else -> MaterialTheme.colorScheme.onSurfaceVariant
}

private fun stateLabel(task: DecryptTask): String = when (task.state) {
    TaskState.PENDING -> "待处理"
    TaskState.RUNNING -> "进行中"
    TaskState.SUCCESS -> "成功 · ${task.bytesWritten / 1024} KB · ${task.durationMs} ms"
    TaskState.CANCELLED -> "已取消"
    TaskState.FAILED -> buildString {
        append("失败")
        task.errorCode?.let { append(" $it") }
        task.errorMessage?.let { append(" · $it") }
    }
}

@Composable
private fun LogDialog(onDismiss: () -> Unit) {
    val entries = remember { TaskLog.snapshot() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("日志（最近 ${entries.size} 条）") },
        text = {
            if (entries.isEmpty()) {
                Text("暂无日志")
            } else {
                // 对话框内不能用 LazyColumn（高度约束为无限会崩），改用可滚动的 Column
                Column(
                    modifier = Modifier
                        .heightIn(max = 320.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    entries.asReversed().forEach { entry ->
                        Text(
                            text = "${entry.level} ${entry.code} ${TaskLog.redactPath(entry.message)}",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("关闭") }
        },
    )
}
