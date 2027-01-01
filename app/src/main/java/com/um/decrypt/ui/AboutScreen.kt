package com.um.decrypt.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.um.decrypt.BuildConfig
import com.um.decrypt.core.currentVersionNotes
import com.um.decrypt.ui.components.GlassCard

@Composable
fun AboutScreen(onBack: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val notes = remember {
        val raw = runCatching {
            context.assets.open("CHANGELOG.md").bufferedReader().use { it.readText() }
        }.getOrDefault("")
        currentVersionNotes(raw, BuildConfig.VERSION_NAME)
    }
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
            Text("关于与许可证", style = MaterialTheme.typography.headlineSmall)
        }

        Spacer(Modifier.height(12.dp))
        GlassCard {
            Text("UM-Android", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(4.dp))
            Text(
                "版本 ${BuildConfig.VERSION_NAME}（自用构建）",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(12.dp))
            Text(
                "自用的本地音乐解密工具。所有处理都在设备上完成，不上传文件、不做账号与云同步。" +
                    "仅用于管理个人已购或已下载的音乐。",
                style = MaterialTheme.typography.bodyMedium,
            )
        }

        if (notes.isNotEmpty()) {
            Spacer(Modifier.height(16.dp))
            GlassCard {
                Text("更新日志 · ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(8.dp))
                Text(
                    notes,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Spacer(Modifier.height(16.dp))
        GlassCard {
            Text("第三方许可（MIT）", style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(8.dp))
            Text(
                "本应用的部分解密算法移植自以下开源项目，特此致谢并保留其许可声明：\n\n" +
                    "· unlock-music — NCM、KWM 算法参考\n" +
                    "· OpenConverter — KGM/KGMA/VPR、KGG v5、QMC2 算法参考\n" +
                    "· MyKgmWasm — KGM 算法的原始来源\n\n" +
                    "以上项目均采用 MIT 许可证。本应用同样以 MIT 许可证发布，完整声明见仓库根目录 LICENSE 与 NOTICE 文件。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Spacer(Modifier.height(16.dp))
        GlassCard {
            Text("免责声明", style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(6.dp))
            Text(
                "本应用不提供任何资源下载或会员绕过能力，只处理你本机已拥有的文件。" +
                    "请遵守你所在地区的法律与音乐平台的服务条款。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Spacer(Modifier.height(24.dp))
    }
}
