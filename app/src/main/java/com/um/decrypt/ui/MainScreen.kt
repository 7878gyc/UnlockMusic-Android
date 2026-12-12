package com.um.decrypt.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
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
    onOpenSettings: () -> Unit,
    onOpenKeys: () -> Unit,
) {
    val finished = tasks.count { it.state == TaskState.SUCCESS }
    val failed = tasks.count { it.state == TaskState.FAILED }
    val pending = tasks.count { it.state == TaskState.PENDING || it.state == TaskState.RUNNING }

    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Text("UM-Android", style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(4.dp))
        Text(
            text = "输出：${outputLabel ?: "未选择"}",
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
            Button(onClick = onResume, enabled = !running && pending > 0 && outputLabel != null) {
                Text(if (running) "解密中…" else "开始 / 继续")
            }
            OutlinedButton(onClick = onCancel, enabled = running) { Text("停止") }
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onRetryFailed, enabled = failed > 0) { Text("重试失败") }
            OutlinedButton(onClick = onClearFinished, enabled = finished > 0) { Text("清空完成") }
            OutlinedButton(onClick = onOpenSettings) { Text("设置") }
            OutlinedButton(onClick = onOpenKeys) { Text("密钥") }
        }

        Spacer(Modifier.height(12.dp))
        Text(
            text = "共 ${tasks.size} 项 · 待处理 $pending · 成功 $finished · 失败 $failed" +
                if (lastSkippedCount > 0) " · 已跳过 $lastSkippedCount 个不支持的文件" else "",
            style = MaterialTheme.typography.bodySmall,
        )

        HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

        if (tasks.isEmpty()) {
            Text("还没有任务。点\"导入文件\"选择 .ncm / .kgm / .kgma / .vpr / .kge / .kwm。")
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(tasks, key = { it.id }) { task ->
                    TaskRow(task)
                }
            }
        }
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
                Text(stateLabel(task), style = MaterialTheme.typography.bodySmall)
                if (task.outputName != null) {
                    Text(
                        task.outputName,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

private fun stateLabel(task: DecryptTask): String = when (task.state) {
    TaskState.PENDING -> "待处理"
    TaskState.RUNNING -> "进行中"
    TaskState.SUCCESS -> "成功"
    TaskState.CANCELLED -> "已取消"
    TaskState.FAILED -> buildString {
        append("失败")
        task.errorCode?.let { append(" $it") }
        task.errorMessage?.let { append(" · $it") }
    }
}
