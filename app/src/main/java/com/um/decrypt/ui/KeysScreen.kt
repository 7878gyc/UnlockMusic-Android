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
import com.um.decrypt.ui.components.FlatOutlinedButton
import com.um.decrypt.ui.components.GlassCard

enum class KeyKind(val title: String) {
    KUGOU("酷狗密钥"),
    KUWO("酷我密钥"),
}

/**
 * 单平台密钥管理页。
 *
 * 只读：root 读取只执行 `cat`；手动导入只读源文件后解析。
 */
@Composable
fun KeysScreen(
    kind: KeyKind,
    status: String,
    count: Int,
    kugouClientLabel: String?,
    onImport: () -> Unit,
    onRefresh: () -> Unit,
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
            Text(kind.title, style = MaterialTheme.typography.headlineSmall)
        }

        Spacer(Modifier.height(12.dp))
        GlassCard {
            Text("已加载密钥：$count 条", style = MaterialTheme.typography.titleMedium)
            if (kugouClientLabel != null) {
                Spacer(Modifier.height(4.dp))
                Text(
                    "客户端：$kugouClientLabel",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                status,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                FlatButton(
                    onClick = onRefresh,
                    shape = RoundedCornerShape(50),
                    modifier = Modifier.weight(1f),
                ) { Text("尝试读取", modifier = Modifier.padding(vertical = 1.dp)) }
                FlatOutlinedButton(
                    onClick = onImport,
                    shape = RoundedCornerShape(50),
                    modifier = Modifier.weight(1f),
                ) { Text("导入 MMKV", modifier = Modifier.padding(vertical = 1.dp)) }
            }
        }

        Spacer(Modifier.height(16.dp))
        GlassCard {
            Text("读取规则", style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(6.dp))
            Text(
                when (kind) {
                    KeyKind.KUGOU ->
                        "1. root 读取：su -M → nsenter → /data_mirror 三级回退，只执行 cat；\n" +
                            "2. 手动导入：选择酷狗 MMKV（mggkey_multi_process）；\n" +
                            "3. 重复读取会与已有表比对后覆盖，新下载的歌会自动补进来。"
                    KeyKind.KUWO ->
                        "1. root 读取：cn.kuwo.player 的 MMKV（cn.kuwo.player.mmkv.defaultconfig）；\n" +
                            "2. 手动导入：选择该 MMKV 文件；\n" +
                            "3. 按 sec_ekey#<rid>-<quality> 匹配，缺 key 时会自动重新读取一次。"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Spacer(Modifier.height(16.dp))
        GlassCard {
            Text("隐私", style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(6.dp))
            Text(
                "密钥默认只在内存中，进程退出即失效；开启\"密钥加密落盘\"后才会用 Keystore 加密保存。" +
                    "密钥值不会出现在日志里。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Spacer(Modifier.height(24.dp))
    }
}
