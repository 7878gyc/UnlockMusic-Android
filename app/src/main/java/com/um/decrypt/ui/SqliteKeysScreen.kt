package com.um.decrypt.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.um.decrypt.ui.components.FlatButton
import com.um.decrypt.ui.components.GlassCard

/** SQLite 密钥库管理页（audio_file_ekey_table，供 M4 QQ 旧客户端使用）。 */
@Composable
fun SqliteKeysScreen(
    status: String,
    count: Int,
    onImport: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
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
            Text("SQLite 密钥库", style = MaterialTheme.typography.headlineSmall)
        }

        Spacer(Modifier.height(12.dp))
        GlassCard {
            Text("已加载密钥：$count 条", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(8.dp))
            Text(
                status,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(16.dp))
            FlatButton(
                onClick = onImport,
                shape = RoundedCornerShape(50),
            ) { Text("导入 SQLite 数据库") }
        }

        Spacer(Modifier.height(16.dp))
        GlassCard {
            Text("读取规则", style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(6.dp))
            Text(
                "1. 来源：QQ 音乐 Android 端 player_process_db（含 audio_file_ekey_table）；\n" +
                    "2. 导入时连同同目录的 -wal / -shm 一起复制到临时目录后解析，完成后立即删除副本；\n" +
                    "3. 若伴随文件缺失或数据库损坏，报 E2006；解析结果为空报 E2004；\n" +
                    "4. 当前作为 M4 密钥通道预留，不影响已验证格式的解密。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Spacer(Modifier.height(24.dp))
    }
}
