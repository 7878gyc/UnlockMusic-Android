package com.um.decrypt.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/**
 * 密钥状态页。M1 还没有任何密钥源，先如实显示"未启用"，
 * 避免做出一个看起来有功能、其实什么都没读的假页面。
 */
@Composable
fun KeysScreen(onBack: () -> Unit) {
    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Text("密钥状态", style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(12.dp))
        Text("M1 只处理免密钥格式，尚未启用任何密钥源。")
        Spacer(Modifier.height(8.dp))
        Text(
            "M2 将在这里显示：酷狗标准版 / 概念版的 MMKV 路径、最后读取时间、" +
                "当前锁定的客户端变体，以及 root 授权状态。",
            style = MaterialTheme.typography.bodySmall,
        )
        Spacer(Modifier.height(24.dp))
        Button(onClick = onBack) { Text("返回") }
    }
}
