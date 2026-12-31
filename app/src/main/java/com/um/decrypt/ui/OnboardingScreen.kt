package com.um.decrypt.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.um.decrypt.core.ONBOARDING_MODE_NON_ROOT
import com.um.decrypt.core.ONBOARDING_MODE_ROOT
import com.um.decrypt.ui.components.FlatButton
import com.um.decrypt.ui.components.FlatOutlinedButton
import com.um.decrypt.ui.components.GlassCard

private enum class OnboardingPage { Intro, Agreement, Mode, RootCheck, Welcome }

/**
 * 首次安装的全屏引导流程：
 * 功能介绍 → 用户协议 → 模式选择 →（Root 模式）授权检测 → 欢迎页 → 主界面。
 *
 * 升级 / 覆盖安装不会进入这里（判定见 [com.um.decrypt.core.OnboardingPolicy]）。
 */
@Composable
fun OnboardingScreen(
    mode: String,
    rootCheckState: RootCheckState,
    onSelectMode: (String) -> Unit,
    onCheckRoot: () -> Unit,
    onFinish: () -> Unit,
    onExit: () -> Unit,
) {
    var page by rememberSaveable { mutableStateOf(OnboardingPage.Intro) }
    val isRoot = mode == ONBOARDING_MODE_ROOT
    val flow = if (isRoot) {
        listOf(
            OnboardingPage.Intro,
            OnboardingPage.Agreement,
            OnboardingPage.Mode,
            OnboardingPage.RootCheck,
            OnboardingPage.Welcome,
        )
    } else {
        listOf(
            OnboardingPage.Intro,
            OnboardingPage.Agreement,
            OnboardingPage.Mode,
            OnboardingPage.Welcome,
        )
    }
    val stepIndex = flow.indexOf(page).coerceAtLeast(0)

    LaunchedEffect(page) {
        if (page == OnboardingPage.RootCheck && rootCheckState !is RootCheckState.Granted) {
            onCheckRoot()
        }
    }

    fun goBack() {
        page = when (page) {
            OnboardingPage.Agreement -> OnboardingPage.Intro
            OnboardingPage.Mode -> OnboardingPage.Agreement
            OnboardingPage.RootCheck, OnboardingPage.Welcome -> OnboardingPage.Mode
            OnboardingPage.Intro -> OnboardingPage.Intro
        }
    }

    BackHandler(enabled = page != OnboardingPage.Intro) { goBack() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .systemBarsPadding()
            .padding(horizontal = 24.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (page != OnboardingPage.Intro) {
                IconButton(onClick = { goBack() }) {
                    Icon(Icons.Rounded.ArrowBack, contentDescription = "上一步")
                }
            } else {
                Spacer(Modifier.size(48.dp))
            }
            Spacer(Modifier.weight(1f))
            StepDots(total = flow.size, current = stepIndex)
        }

        Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
            when (page) {
                OnboardingPage.Intro -> IntroPage(
                    onNext = { page = OnboardingPage.Agreement },
                )

                OnboardingPage.Agreement -> AgreementPage(
                    onAgree = { page = OnboardingPage.Mode },
                    onExit = onExit,
                )

                OnboardingPage.Mode -> ModePage(
                    isRoot = isRoot,
                    onSelectRoot = { onSelectMode(ONBOARDING_MODE_ROOT) },
                    onSelectNonRoot = { onSelectMode(ONBOARDING_MODE_NON_ROOT) },
                    onNext = {
                        page = if (isRoot) OnboardingPage.RootCheck else OnboardingPage.Welcome
                    },
                )

                OnboardingPage.RootCheck -> RootCheckPage(
                    state = rootCheckState,
                    onRetry = { onCheckRoot() },
                    onNext = { page = OnboardingPage.Welcome },
                    onSkip = {
                        onSelectMode(ONBOARDING_MODE_NON_ROOT)
                        page = OnboardingPage.Welcome
                    },
                )

                OnboardingPage.Welcome -> WelcomePage(
                    isRoot = isRoot,
                    rootCheckState = rootCheckState,
                    onFinish = onFinish,
                )
            }
        }
    }
}

@Composable
private fun StepDots(total: Int, current: Int) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        repeat(total) { index ->
            Box(
                modifier = Modifier
                    .size(width = if (index == current) 20.dp else 8.dp, height = 8.dp)
                    .clip(CircleShape)
                    .background(
                        if (index == current) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.18f)
                        },
                    ),
            )
        }
    }
}

@Composable
private fun IntroPage(onNext: () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Spacer(Modifier.height(28.dp))
            Icon(
                Icons.Rounded.LockOpen,
                contentDescription = null,
                modifier = Modifier.size(56.dp),
                tint = MaterialTheme.colorScheme.primary,
            )
            Spacer(Modifier.height(16.dp))
            Text(
                "欢迎使用 UM-Android",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "把加密音乐文件还原为可播放的原始音频，解密全程在本机完成。",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(22.dp))
            GlassCard {
                FeatureItem(
                    icon = Icons.Rounded.MusicNote,
                    title = "多格式解密",
                    description = "支持 .ncm、.kgg、.kgm、.kgma、.vpr、.kge、.kwm，保留原始音频流，不转码。",
                )
                Spacer(Modifier.height(16.dp))
                FeatureItem(
                    icon = Icons.Rounded.Shield,
                    title = "完全本地处理",
                    description = "不申请网络权限，文件、密钥与日志都只留在本机。",
                )
                Spacer(Modifier.height(16.dp))
                FeatureItem(
                    icon = Icons.Rounded.Key,
                    title = "两种使用模式",
                    description = "免 root 即可解密免密钥格式；已 root 设备可自动读取酷狗 / 酷我密钥。",
                )
            }
            Spacer(Modifier.height(16.dp))
        }
        FlatButton(
            onClick = onNext,
            modifier = Modifier.fillMaxWidth().height(52.dp),
            shape = RoundedCornerShape(50),
        ) {
            Text("开始使用", style = MaterialTheme.typography.titleMedium)
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun FeatureItem(icon: ImageVector, title: String, description: String) {
    Row(verticalAlignment = Alignment.Top) {
        Icon(
            icon,
            contentDescription = null,
            modifier = Modifier.size(24.dp),
            tint = MaterialTheme.colorScheme.primary,
        )
        Column(Modifier.padding(start = 14.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(2.dp))
            Text(
                description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun AgreementPage(onAgree: () -> Unit, onExit: () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        Spacer(Modifier.height(12.dp))
        Text(
            "用户协议",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            "使用本应用前，请阅读并同意以下条款。",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(14.dp))
        GlassCard(modifier = Modifier.weight(1f)) {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                Text(
                    AGREEMENT_TEXT,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.86f),
                    lineHeight = 20.sp,
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        FlatButton(
            onClick = onAgree,
            modifier = Modifier.fillMaxWidth().height(52.dp),
            shape = RoundedCornerShape(50),
        ) {
            Text("我已阅读并同意", style = MaterialTheme.typography.titleMedium)
        }
        Spacer(Modifier.height(4.dp))
        TextButton(onClick = onExit, modifier = Modifier.fillMaxWidth()) {
            Text("暂不同意，退出应用", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun ModePage(
    isRoot: Boolean,
    onSelectRoot: () -> Unit,
    onSelectNonRoot: () -> Unit,
    onNext: () -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        Spacer(Modifier.height(12.dp))
        Text(
            "选择使用模式",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            "之后可以在设置中调整；两种模式都不会限制你手动导入密钥。",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(16.dp))
        Column(
            modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ModeCard(
                selected = isRoot,
                title = "Root 模式",
                badge = "功能完整",
                description = "适合已 root 的设备，兼容 KernelSU、Magisk（面具）与 SukiSU。",
                points = listOf(
                    "自动读取酷狗 .kgg 与酷我至臻 .kwm 的逐曲密钥",
                    "只执行只读命令（id / command -v / cat），不写入、不修改系统",
                    "下一步会请求并检测 root 授权",
                ),
                onClick = onSelectRoot,
            )
            ModeCard(
                selected = !isRoot,
                title = "非 Root 模式",
                badge = null,
                description = "无需 root，不执行任何 root 命令。",
                points = listOf(
                    "支持 .ncm、.kgm、.kgma、.vpr、.kge、酷我 .kwm v1 等免密钥格式",
                    "仍可手动导入酷狗 / 酷我的 MMKV 或 SQLite 密钥文件",
                    "最稳妥，适合不想授权 root 的设备",
                ),
                onClick = onSelectNonRoot,
            )
        }
        Spacer(Modifier.height(14.dp))
        FlatButton(
            onClick = onNext,
            modifier = Modifier.fillMaxWidth().height(52.dp),
            shape = RoundedCornerShape(50),
        ) {
            Text(
                if (isRoot) "下一步：检测 root 授权" else "下一步",
                style = MaterialTheme.typography.titleMedium,
            )
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun ModeCard(
    selected: Boolean,
    title: String,
    badge: String?,
    description: String,
    points: List<String>,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = if (selected) 0.62f else 0.42f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(
            width = if (selected) 1.5.dp else 0.5.dp,
            color = if (selected) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
            },
        ),
        shadowElevation = 0.dp,
        onClick = onClick,
    ) {
        Column(Modifier.fillMaxWidth().padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                RadioButton(selected = selected, onClick = onClick)
                Text(
                    title,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(start = 6.dp).weight(1f),
                )
                if (badge != null) {
                    Text(
                        badge,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f))
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
            Text(
                description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            points.forEach { point ->
                Text(
                    "· $point",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 2.dp),
                )
            }
        }
    }
}

@Composable
private fun RootCheckPage(
    state: RootCheckState,
    onRetry: () -> Unit,
    onNext: () -> Unit,
    onSkip: () -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        Spacer(Modifier.height(12.dp))
        Text(
            "Root 授权检测",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            "正在请求 root 权限并识别 root 管理器（KernelSU / Magisk / SukiSU）。若弹出授权窗口，请选择「允许」。",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(18.dp))
        GlassCard {
            when (state) {
                RootCheckState.Idle, RootCheckState.Checking -> Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(modifier = Modifier.size(28.dp), strokeWidth = 3.dp)
                    Column(Modifier.padding(start = 16.dp)) {
                        Text("正在检测 root 授权…", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(2.dp))
                        Text(
                            "请在 root 授权弹窗中点击「允许」",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                is RootCheckState.Granted -> Row(verticalAlignment = Alignment.Top) {
                    Icon(
                        Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        modifier = Modifier.size(28.dp),
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Column(Modifier.padding(start = 14.dp)) {
                        Text("已获得 root 授权", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(4.dp))
                        Text("检测到管理器：${state.managerLabel}", style = MaterialTheme.typography.bodyMedium)
                        Spacer(Modifier.height(2.dp))
                        Text(
                            "探测方式：${state.detail}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                is RootCheckState.Denied -> Row(verticalAlignment = Alignment.Top) {
                    Icon(
                        Icons.Rounded.ErrorOutline,
                        contentDescription = null,
                        modifier = Modifier.size(28.dp),
                        tint = MaterialTheme.colorScheme.error,
                    )
                    Column(Modifier.padding(start = 14.dp)) {
                        Text("未获得 root 授权", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(4.dp))
                        Text(state.message, style = MaterialTheme.typography.bodyMedium)
                        Spacer(Modifier.height(2.dp))
                        Text(
                            "可以授权后重试，或以非 Root 模式继续使用（之后仍可在设置中重试）。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
        Spacer(Modifier.weight(1f))
        when (state) {
            is RootCheckState.Granted -> FlatButton(
                onClick = onNext,
                modifier = Modifier.fillMaxWidth().height(52.dp),
                shape = RoundedCornerShape(50),
            ) {
                Text("下一步", style = MaterialTheme.typography.titleMedium)
            }

            is RootCheckState.Denied -> {
                FlatButton(
                    onClick = onRetry,
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                    shape = RoundedCornerShape(50),
                ) {
                    Text("重新检测", style = MaterialTheme.typography.titleMedium)
                }
                Spacer(Modifier.height(8.dp))
                FlatOutlinedButton(
                    onClick = onSkip,
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                    shape = RoundedCornerShape(50),
                ) {
                    Text("以非 Root 模式继续")
                }
            }

            else -> FlatButton(
                onClick = {},
                enabled = false,
                modifier = Modifier.fillMaxWidth().height(52.dp),
                shape = RoundedCornerShape(50),
            ) {
                Text("检测中…", style = MaterialTheme.typography.titleMedium)
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun WelcomePage(
    isRoot: Boolean,
    rootCheckState: RootCheckState,
    onFinish: () -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Spacer(Modifier.height(24.dp))
            Icon(
                Icons.Rounded.CheckCircle,
                contentDescription = null,
                modifier = Modifier.size(56.dp),
                tint = MaterialTheme.colorScheme.primary,
            )
            Spacer(Modifier.height(16.dp))
            Text(
                "欢迎使用",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "初始化已完成，可以开始解密音乐了。",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(20.dp))
            GlassCard {
                Text("当前配置", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(10.dp))
                SummaryRow("使用模式", if (isRoot) "Root 模式" else "非 Root 模式")
                Spacer(Modifier.height(6.dp))
                when {
                    !isRoot -> SummaryRow("Root 状态", "未启用（仅免密钥格式）")
                    rootCheckState is RootCheckState.Granted -> {
                        SummaryRow("Root 状态", "已授权")
                        Spacer(Modifier.height(6.dp))
                        SummaryRow("Root 管理器", rootCheckState.managerLabel)
                    }

                    else -> SummaryRow("Root 状态", "未授权（可稍后在设置中重试）")
                }
            }
            Spacer(Modifier.height(12.dp))
            GlassCard {
                Text("接下来", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                listOf(
                    "在「设置」选择默认输出目录，可按需开启递归扫描、同目录输出与密钥加密落盘",
                    "在「设置 → 酷狗 / 酷我密钥管理」查看密钥读取状态",
                    "回到「解锁」页点击「启动转换器」开始第一个批次",
                ).forEach { line ->
                    Text(
                        "· $line",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 3.dp),
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
        }
        FlatButton(
            onClick = onFinish,
            modifier = Modifier.fillMaxWidth().height(52.dp),
            shape = RoundedCornerShape(50),
        ) {
            Text("进入应用", style = MaterialTheme.typography.titleMedium)
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun SummaryRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        Text(value, style = MaterialTheme.typography.bodyMedium)
    }
}

private const val AGREEMENT_TEXT = """欢迎使用 UM-Android。使用本应用前，请阅读并同意以下条款：

1. 使用范围
本应用仅用于管理你个人已购买或已合法下载的音乐文件，帮助你解除文件加密以便在本地播放。请勿将本应用用于传播、分发或获取未获授权的音乐内容。

2. 不提供资源获取
本应用不内置任何音乐资源、下载渠道或会员绕过能力，也不提供在线解密服务。

3. 本地处理与隐私
所有文件读取、解密与密钥解析都在本机完成。应用不申请网络权限，不会上传你的文件、路径、密钥或日志。

4. Root 功能说明
当你在已 root 的设备上选择 Root 模式时，应用只会执行只读命令（如 id、command -v、cat）来读取酷狗 / 酷我应用私有目录中的密钥文件，不会修改系统文件，也不会写入其他应用目录。Root 环境由你自行负责。

5. 删除源文件
只有在配置页显式开启「删除源文件」并二次确认后，才会在解密成功后删除原加密文件；删除后不可恢复，请谨慎操作。

6. 免责声明
本应用按「现状」提供，不对解密结果、设备兼容性或数据丢失作任何明示或默示担保。使用本应用产生的风险由你自行承担。

7. 开源许可
本项目以 MIT 许可证开源，第三方组件声明见「设置 → 关于与许可证」页面。

点击「我已阅读并同意」即表示你已理解并接受上述条款。"""
