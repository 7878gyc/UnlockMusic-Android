package com.um.decrypt.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.um.decrypt.BuildConfig

@Composable
fun SettingsScreen(
    redactLogs: Boolean,
    allowKeyDiskCache: Boolean,
    onRedactLogsChange: (Boolean) -> Unit,
    onAllowKeyDiskCacheChange: (Boolean) -> Unit,
    kugouClient: String,
    onKugouClientChange: (String) -> Unit,
    onExportLogs: () -> Unit,
    onBack: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Text("设置", style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(16.dp))

        SettingSwitch(
            title = "日志导出脱敏",
            subtitle = "路径替换为 <dir>/<hash8>/<文件名>",
            checked = redactLogs,
            onCheckedChange = onRedactLogsChange,
        )
        HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
        SettingSwitch(
            title = "允许密钥加密落盘",
            subtitle = "默认关闭；开启后用 Android Keystore 加密（M2 生效）",
            checked = allowKeyDiskCache,
            onCheckedChange = onAllowKeyDiskCacheChange,
        )

        HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
        Text("酷狗客户端", style = MaterialTheme.typography.titleSmall)
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("auto" to "自动", "standard" to "标准版", "lite" to "概念版").forEach { (value, label) ->
                if (kugouClient == value) {
                    Button(onClick = { onKugouClientChange(value) }) { Text(label) }
                } else {
                    OutlinedButton(onClick = { onKugouClientChange(value) }) { Text(label) }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            "自动探测依次尝试标准版与概念版；两版都装时读标准版。切换会清空已缓存的密钥。",
            style = MaterialTheme.typography.bodySmall,
        )

        Spacer(Modifier.height(24.dp))
        Button(onClick = onExportLogs) { Text("导出日志") }
        HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
        Text("关于", style = MaterialTheme.typography.titleSmall)
        Spacer(Modifier.height(4.dp))
        Text(
            "UM-Android ${BuildConfig.VERSION_NAME}（自用构建）",
            style = MaterialTheme.typography.bodySmall,
        )
        Text(
            "解密算法移植自 unlock-music、OpenConverter、MyKgmWasm（均为 MIT 许可），" +
                "完整声明见仓库 NOTICE。本应用仅处理个人已购/已下载文件，不上传任何数据。",
            style = MaterialTheme.typography.bodySmall,
        )

        Spacer(Modifier.height(16.dp))
        Button(onClick = onBack) { Text("返回") }
    }
}

@Composable
private fun SettingSwitch(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.padding(end = 12.dp)) {
            Text(title)
            Text(subtitle, style = MaterialTheme.typography.bodySmall)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
