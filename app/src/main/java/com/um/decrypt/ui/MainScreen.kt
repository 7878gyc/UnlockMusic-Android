package com.um.decrypt.ui

import android.net.Uri
import android.widget.Toast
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.um.decrypt.model.DecryptBatch
import com.um.decrypt.model.DecryptTask
import com.um.decrypt.model.TaskState
import com.um.decrypt.output.SafPath
import com.um.decrypt.ui.components.GlassCard
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 历史页：只展示批次卡片，不放任何操作按钮。 */
@Composable
fun HistoryScreen(
    batches: List<DecryptBatch>,
    onBack: () -> Unit,
    onOpenBatch: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.Rounded.ArrowBack, contentDescription = "返回")
            }
            Text("历史", style = MaterialTheme.typography.headlineSmall)
        }
        Spacer(Modifier.height(8.dp))

        if (batches.isEmpty()) {
            GlassCard {
                Text("还没有转换记录", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(4.dp))
                Text(
                    "从解锁页点\"启动转换器\"开始第一次转换。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(batches, key = { it.id }) { batch ->
                    BatchCard(batch, onClick = { onOpenBatch(batch.id) })
                }
                item { Spacer(Modifier.height(24.dp)) }
            }
        }
    }
}

@Composable
private fun BatchCard(batch: DecryptBatch, onClick: () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.5f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        shadowElevation = 0.dp,
        onClick = onClick,
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Text(
                formatTime(batch.createdAt),
                style = MaterialTheme.typography.titleMedium,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                buildString {
                    append("共 ${batch.total} 首")
                    append(" · 成功 ${batch.success}")
                    append(" · 失败 ${batch.failed}")
                    append(" · 跳过 ${batch.skipped}")
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (batch.pending > 0) {
                Spacer(Modifier.height(4.dp))
                Text(
                    "进行中 ${batch.pending} 首…",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

/** 批次详情：只有文件列表。 */
@Composable
fun BatchDetailScreen(
    batch: DecryptBatch?,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var actionTarget by remember { mutableStateOf<DecryptTask?>(null) }
    val context = LocalContext.current

    Column(modifier = modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.Rounded.ArrowBack, contentDescription = "返回")
            }
            Column {
                Text("解密文件列表", style = MaterialTheme.typography.headlineSmall)
                if (batch != null) {
                    Text(
                        formatTime(batch.createdAt),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))

        if (batch == null || batch.tasks.isEmpty()) {
            GlassCard { Text("这个批次没有可显示的文件。") }
            return@Column
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(batch.tasks, key = { it.id }) { task ->
                FileRow(
                    task = task,
                    onClick = {
                        when {
                            task.state != TaskState.SUCCESS -> Unit
                            task.outputUri.isNullOrEmpty() -> Toast.makeText(
                                context,
                                "该记录来自旧版本，缺少输出信息；请重新解密后再操作",
                                Toast.LENGTH_SHORT,
                            ).show()
                            else -> actionTarget = task
                        }
                    },
                )
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }

    actionTarget?.let { task ->
        SongActionsSheet(task = task, onDismiss = { actionTarget = null })
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SongActionsSheet(task: DecryptTask, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val uri = task.outputUri?.let { runCatching { Uri.parse(it) }.getOrNull() }
    val mime = SafPath.mimeOf(task.outputName ?: task.displayName)

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(modifier = Modifier.fillMaxWidth().padding(bottom = 24.dp)) {
            Text(
                task.outputName ?: task.displayName,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
            )
            SheetAction("使用 SaltPlayer 播放", Icons.Rounded.PlayArrow) {
                uri?.let { ExternalApps.play(context, it, mime) }
                onDismiss()
            }
            SheetAction("使用 Lyrico 编辑标签", Icons.Rounded.EditNote) {
                uri?.let { ExternalApps.editTags(context, it, mime, ExternalApps.TagEditor.LYRICO) }
                onDismiss()
            }
            SheetAction("使用 MusicTag 编辑标签", Icons.Rounded.Edit) {
                uri?.let { ExternalApps.editTags(context, it, mime, ExternalApps.TagEditor.MUSIC_TAG) }
                onDismiss()
            }
            SheetAction("分享", Icons.Rounded.Share) {
                uri?.let { ExternalApps.share(context, it, mime) }
                onDismiss()
            }
        }
    }
}

@Composable
private fun SheetAction(label: String, icon: ImageVector, onClick: () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onSurface,
        onClick = onClick,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.height(22.dp),
            )
            Text(label, modifier = Modifier.padding(start = 16.dp), style = MaterialTheme.typography.bodyLarge)
        }
    }
}

@Composable
private fun FileRow(task: DecryptTask, onClick: () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.5f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        onClick = onClick,
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(task.displayName, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(4.dp))
            Text(
                stateLabel(task),
                style = MaterialTheme.typography.bodySmall,
                color = stateColor(task),
            )
            task.outputName?.let {
                Text(
                    "输出：$it",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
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

private fun formatTime(epochMillis: Long): String {
    if (epochMillis <= 0L) return "未知时间"
    return SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(epochMillis))
}
