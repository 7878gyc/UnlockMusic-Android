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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/**
 * 密钥状态页（PRD §5.8）。
 *
 * 如实展示：当前客户端变体、已加载密钥条数、来源。
 * 手动导入只接受 MMKV 原始文件；导入过程只读源文件。
 */
@Composable
fun KeysScreen(
    keyStatus: String,
    keyCount: Int,
    kugouClient: String,
    kuwoStatus: String,
    kuwoKeyCount: Int,
    onImport: () -> Unit,
    onRefresh: () -> Unit,
    onImportKuwo: () -> Unit,
    onRefreshKuwo: () -> Unit,
    onBack: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
    ) {
        Text("密钥状态", style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(12.dp))

        Text("酷狗客户端：${clientLabel(kugouClient)}")
        Text("已加载密钥：$keyCount 条")
        Spacer(Modifier.height(4.dp))
        Text(keyStatus, style = MaterialTheme.typography.bodySmall)

        HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))

        Text("密钥来源（M2）", style = MaterialTheme.typography.titleSmall)
        Spacer(Modifier.height(4.dp))
        Text(
            "1. root 读取：su -M → nsenter → /data_mirror 三级回退，只执行 cat，密钥只在内存中；\n" +
                "2. 手动导入：选择酷狗 MMKV 文件（mggkey_multi_process），只读复制后解析。\n" +
                "密钥默认不落盘；在设置里开启\"允许密钥加密落盘\"后才会用 Keystore 加密保存。",
            style = MaterialTheme.typography.bodySmall,
        )

        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = onImport) { Text("导入 MMKV") }
            OutlinedButton(onClick = onRefresh) { Text("尝试读取") }
        }
        HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))

        Text("酷我至臻（KWM v2）", style = MaterialTheme.typography.titleSmall)
        Spacer(Modifier.height(4.dp))
        Text("已加载密钥：$kuwoKeyCount 条")
        Text(kuwoStatus, style = MaterialTheme.typography.bodySmall)
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = onImportKuwo) { Text("导入酷我 MMKV") }
            OutlinedButton(onClick = onRefreshKuwo) { Text("尝试读取酷我") }
        }

        Spacer(Modifier.height(16.dp))
        Button(onClick = onBack, modifier = Modifier.fillMaxWidth()) { Text("返回") }
    }
}

internal fun clientLabel(value: String): String = when (value) {
    "standard" -> "标准版（com.kugou.android）"
    "lite" -> "概念版（com.kugou.android.lite）"
    else -> "自动探测"
}
