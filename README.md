# UM-Android

自用的 Android 音乐解密工具：把 Unlock Music 一类的解密能力搬到手机上，优先保证**本地、可调试、可回退**。

- 产品级规格：[`docs/prd/um-android.md`](docs/prd/um-android.md)
- 实现工单：[`.scratch/um-android/issues/`](.scratch/um-android/issues/)
- 第三方许可：[`NOTICE`](NOTICE)

## 当前进度

| 里程碑 | 状态 |
| --- | --- |
| M1 免密钥 MVP（`.ncm` / `.kgm` / `.kgma` / `.vpr` / `.kge` / 普通 `.kwm`） | 实现中 |
| M2 酷狗 `.kgg`（标准版 + 概念版） | ✅ 真机验收通过（PCM MD5 一致） |
| M3 酷我至臻（KWM v2） | 实现完成，待真机验证 |
| M4 QQ 旧客户端残血 | 未开始 |

标签读写、自动刮削、Lyrico 兼容层不在本仓库当前范围（见 PRD §15）。

## 构建

本项目**不在本机跑 Gradle**（开发机是 aarch64，而 Android 构建工具只有 x86-64）。构建与测试全部交给 GitHub Actions：

- `.github/workflows/ci.yml`：每次 push 到 `main` 跑
  1. `./gradlew testDebugUnitTest`（只跑纯逻辑单测）
  2. `./gradlew assembleDebug`
  3. 上传 `app-debug-apk` 工件

从 Actions 运行页下载 `app-debug-apk` 即可安装。debug 包用 debug 签名，能装、能跑，但不能与 release 包互相覆盖升级。

**触发规则**：只有代码变更才会跑构建。`**.md`、`docs/**`、`.scratch/**`、`NOTICE`、`LICENSE`
的改动**不会触发**任何 workflow；`.github/workflows/**` 自身的改动仍会触发一次，用来校验工作流语法。
一次提交里只要有一个非文档文件，就会正常构建——这是刻意的，避免"改了代码却没构建"。

## Release 签名

release 必须用自己的 keystore，缺失时构建会明确失败（不会静默降级成 debug 签名）。

```bash
mkdir -p ~/.android-signing/um-android
keytool -genkeypair -v \
  -keystore ~/.android-signing/um-android/release.jks \
  -alias um-android -keyalg RSA -keysize 4096 -validity 36500 \
  -storetype PKCS12
```

把 `local.properties.example` 复制为 `local.properties` 并填好四项。**备份三样到密码管理器**：`.jks` 文件本体、storePassword、keyPassword——少任何一样都无法覆盖升级。

## 支持的格式（M1）

| 格式 | 密钥 | 验证状态 | 说明 |
| --- | --- | --- | --- |
| `.ncm` | 文件头内嵌 | ✅ 已实测 | 网易云；输出原容器，不转码 |
| `.kgm` | 免密钥 | ✅ 已实测 | 酷狗旧格式 |
| `.kgma` / `.vpr` | 免密钥 | ⚠️ 未验证 | 酷狗旧格式；尚未用真实样本跑过 |
| `.kge` | 免密钥 | ⚠️ 未验证 | 酷狗概念版缓存；KGM v3 家族，魔数待确认 |
| `.kwm`（v1） | 免密钥 | ⚠️ 未验证 | 酷我旧版 |
| `.kwm`（v2 至臻） | 酷我 MMKV `sec_ekey#rid-quality` | ⚠️ 待验证 | 与酷狗 v5 同一套 QMC2 密码学 |
| `.kgg` / `.kgg.flac` | MMKV 逐曲密钥 | ✅ 已实测 | 酷狗 v5；需 root 读取或手动导入 `mggkey_multi_process` |

⚠️ 标记的格式按**实验性**对待：可以导入尝试，失败只影响该文件，不影响已验证格式。

不支持的扩展名在导入时会被跳过并提示数量。

## 已知限制

- 只处理 SAF 选入的文件/目录**第一层**，不递归子目录。
- 输出全部平铺到所选目录，重名自动加 ` (1)`。
- 原加密文件默认保留；配置页可选「覆盖已有文件」与「删除源文件」（均需二次确认，删除仅在解密成功后执行）。
- 不做转码，输出扩展名按解密后的真实容器决定。
- 音频正确性靠人工用真实样本验证；CI 只覆盖查表、掩码、命名等纯逻辑。

## 构建产物推送到 Telegram

CI 在 `assembleDebug` 之后会调用 Telegram Bot API，把 APK 发到指定会话。

在仓库 **Settings → Secrets and variables → Actions** 添加两个 secret：

| Secret 名 | 内容 |
| --- | --- |
| `TELEGRAM_BOT_TOKEN` | [@BotFather](https://t.me/BotFather) 创建的机器人 token（`/newbot` 获取） |
| `TELEGRAM_CHAT_ID` | 接收文件的会话 id |

取 `chat_id` 的步骤：

1. 在 Telegram 里给这个机器人发一条任意消息；
2. 浏览器打开 `https://api.telegram.org/bot<你的TOKEN>/getUpdates`；
3. 在返回的 `result[0].message.chat.id` 里就是 `chat_id`（个人会话是正数，群组是负数）。

行为约定：

- 两个 secret 都没配时，该步骤自动跳过，不影响构建；
- 发送失败只会在日志里报错，**不会把构建标红**（`continue-on-error`）；
- Bot API 单文件上限 50 MB，当前 debug APK 约 16 MB；
- 只上传 debug 包；release 包仍走本地签名流程。

## 许可

本仓库移植了若干 MIT 项目中的解密算法，出处与声明见 [`NOTICE`](NOTICE)。仅供个人已购/已下载音乐的管理使用。
