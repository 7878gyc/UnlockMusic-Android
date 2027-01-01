# UM-Android

自用的 Android 音乐解密工具：把 Unlock Music 一类的解密能力搬到手机上，优先保证**本地、可调试、可回退**。

- 产品级规格：[`docs/prd/um-android.md`](docs/prd/um-android.md)
- 实现工单：[`.scratch/um-android/issues/`](.scratch/um-android/issues/)
- 许可证：[`LICENSE`](LICENSE)（MIT）
- 第三方声明：[`NOTICE`](NOTICE)

> 仅供管理个人已购 / 已下载的音乐文件；不上传任何数据，不提供资源下载或会员绕过能力。

## 功能

- **格式支持**：`.ncm`、`.kgg` / `.kgg.flac`、`.kgm` / `.kgma` / `.vpr`、`.kge`、`.kwm`（v1 与 v2 至臻）
- **密钥获取**：
  - 酷狗 `.kgg`：root 读取（`su -M` → `nsenter` → `/data_mirror` 三级回退，只执行 `cat`）或手动导入 MMKV（`mggkey_multi_process`）
  - 酷我至臻：root 读取或手动导入 `cn.kuwo.player.mmkv.defaultconfig`
  - 酷狗客户端变体：自动探测 / 标准版 / 概念版
  - 密钥默认只在内存中；可选 Keystore 加密落盘（默认关闭）；密钥永不写入日志
  - 重复读取按键比对后合并（新增/更新/保留旧条目）
  - SQLite 密钥库导入（QQ 音乐 `player_process_db` 的 `audio_file_ekey_table`，连同 `-wal`/`-shm` 复制到临时目录解析后清理，供 M4 使用）
- **转换流程**：
  - 一次「启动转换器」= 一个批次：支持多选文件或选择目录第一层（默认不递归，提示跳过子目录数）、配置输出目录与选项、看解密预览
  - **递归扫描所有子目录**：设置页为全局默认，配置页可临时覆盖且仅本次生效
  - **在同目录输出**：启用后覆盖默认输出路径，逐个写入源文件所在目录；同样支持全局默认与单次覆盖
  - 并发解密 1 / 2 / 3 可配（默认 1）
  - 输出默认平铺、重名加 ` (1)`；可选「覆盖已有文件」「删除源文件」（均需二次确认）
  - 可选自动删除音质后缀（`_SQ` / `_MQ` / `_HQ`，默认关闭）
  - 原加密文件默认保留、不修改；不转码，输出扩展名按容器魔数决定
  - 流式处理，大文件不 OOM；中断不留半成品
- **历史**：按批次卡片展示（启动时间 / 总数 / 成功 / 失败 / 跳过），点入只读文件列表
- **已解密文件操作**（原生 Intent，不捆绑第三方 SDK）：SaltPlayer 播放、Lyrico 编辑标签、MusicTag 编辑标签、分享
- **诊断**：21 个稳定错误码、日志浮层、导出 ZIP（`logs.txt` + `tasks.tsv`），默认脱敏
- **首次启动引导**：全新安装进入全屏引导（功能介绍 → 用户协议 → 模式选择 → Root 授权检测 → 欢迎页），Root 检测兼容 KernelSU / Magisk / SukiSU；升级与覆盖安装不弹出
- **界面**：Material You + 暖色渐变 + 半透明圆角卡片 + 胶囊底栏（解锁 / 设置）；支持预测性返回

## 当前进度

| 里程碑 | 状态 |
| --- | --- |
| M1 免密钥 MVP（`.ncm` / `.kgm` / `.kgma` / `.vpr` / `.kge` / 普通 `.kwm`） | ✅ `.ncm`、`.kgm` 真机实测通过；其余免密钥格式待样本验证（实验性） |
| M2 酷狗 `.kgg`（标准版 + 概念版） | ✅ 真机验收通过（PCM MD5 一致） |
| M3 酷我至臻（KWM v2） | 实现完成，待真机验证 |
| M4 QQ 旧客户端残血 | 未开始 |

标签读写、自动刮削、Lyrico 兼容层不在本仓库当前范围（见 PRD §15）。

## 支持的格式

| 格式 | 密钥 | 验证状态 | 说明 |
| --- | --- | --- | --- |
| `.ncm` | 文件头内嵌 | ✅ 已实测 | 网易云；输出原容器，不转码 |
| `.kgm` | 免密钥 | ✅ 已实测 | 酷狗旧格式 |
| `.kgma` / `.vpr` | 免密钥 | ⚠️ 未验证 | 酷狗旧格式；尚未用真实样本跑过 |
| `.kge` | 免密钥 | ⚠️ 未验证 | 酷狗概念版缓存；KGM v3 家族 |
| `.kwm`（v1） | 免密钥 | ⚠️ 未验证 | 酷我旧版 |
| `.kwm`（v2 至臻） | 酷我 MMKV `sec_ekey#rid-quality` | ⚠️ 待验证 | 与酷狗 v5 同一套 QMC2 密码学 |
| `.kgg` / `.kgg.flac` | MMKV 逐曲密钥 | ✅ 已实测 | 酷狗 v5；需 root 读取或手动导入 `mggkey_multi_process` |

⚠️ 标记的格式按**实验性**对待：可以导入尝试，失败只影响该文件，不影响已验证格式。
不支持的扩展名在导入时会被跳过并提示数量。

## 权限与隐私

- 不申请存储读写权限：文件通过 SAF 选择，授权持久化。
- 申请 `FOREGROUND_SERVICE` / `FOREGROUND_SERVICE_DATA_SYNC` 用于批量解密进度通知；`POST_NOTIFICATIONS` 用于显示该通知。
- Manifest 的 `<queries>` 仅声明 SaltPlayer / Lyrico / MusicTag 三个包与 `VIEW` / `SEND` + `audio/*` 意图，用于 Android 11+ 唤起外部应用；**不使用 `QUERY_ALL_PACKAGES`**。
- 所有解密、密钥解析、日志都在本机完成；无网络权限申请，未集成任何统计或联网 SDK。
- root 读取只执行只读的 `cat`，不写入、不移动、不删除任何文件。
- 唯一可能的删除操作是用户显式开启「删除源文件」后的原加密文件删除（仅解密成功后执行）。

## 构建

本项目**不在本机跑 Gradle**（开发机是 aarch64，而 Android 构建工具只有 x86-64）。构建与测试全部交给 GitHub Actions：

- `.github/workflows/ci.yml`：每次 push 到 `main` 跑
  1. `./gradlew testDebugUnitTest`（只跑纯逻辑单测）
  2. `./gradlew assembleDebug`
  3. 配置了签名 secrets 时追加 `./gradlew assembleRelease`
  4. push 到 `main` 且 release 构建成功时，发布/更新 GitHub Release `v<versionName>`，以 `CHANGELOG.md` 当前版本段落为更新日志，并附上 `app-release.apk`
  5. 上传 `app-debug-apk` / `app-release-apk` 工件
  6. 调用 Telegram Bot API 把产出的 APK 发到指定会话

从 Actions 运行页或 [Releases](../../releases) 下载 release APK 安装；`app-debug-apk` 仅供测试，debug 包与 release 包不能互相覆盖升级。应用「关于」页会展示 `CHANGELOG.md` 中当前版本的更新日志。

**触发规则**：只有代码变更才会跑构建。`**.md`、`docs/**`、`.scratch/**`、`NOTICE`、`LICENSE`
的改动**不会触发**任何 workflow；`.github/workflows/**` 自身的改动仍会触发一次，用来校验工作流语法。
一次提交里只要有一个非文档文件，就会正常构建——这是刻意的，避免"改了代码却没构建"。

## Release 签名

release 必须用自己的 keystore，缺失时构建会明确失败（不会静默降级成 debug 签名）。签名凭据有两个来源，**环境变量优先于 `local.properties`**：

- CI：GitHub Actions secrets → 环境变量 `UM_KEYSTORE_*`（下面详述）
- 本地：`local.properties` 的 `keystore.*` 四项

### 1. 生成 keystore（已有可跳过）

```bash
mkdir -p ~/.android-signing/um-android
keytool -genkeypair -v \
  -keystore ~/.android-signing/um-android/release.jks \
  -alias um-android -keyalg RSA -keysize 4096 -validity 36500 \
  -storetype PKCS12
```

### 2. 在 GitHub Actions 填写签名 secrets

先把 keystore 转成**单行** Base64（不要带换行和引号）：

```bash
# Linux
base64 -w0 ~/.android-signing/um-android/release.jks > keystore.b64
# macOS
base64 -i ~/.android-signing/um-android/release.jks | tr -d '\n' > keystore.b64
```

```powershell
# Windows PowerShell
[Convert]::ToBase64String([IO.File]::ReadAllBytes("$HOME\.android-signing\um-android\release.jks")) |
  Set-Content -NoNewline keystore.b64
```

打开仓库 **Settings → Secrets and variables → Actions → New repository secret**，新增四个 secret：

| Secret 名 | 填写内容 |
| --- | --- |
| `KEYSTORE_BASE64` | `keystore.b64` 的全部内容（单行 Base64，勿带引号/空格） |
| `KEYSTORE_ALIAS` | keystore 的 alias（与生成命令一致，例如 `um-android`；可用 `keytool -list -keystore release.jks` 查看） |
| `KEYSTORE_STORE_PASSWORD` | 生成 keystore 时输入的 storePassword |
| `KEYSTORE_KEY_PASSWORD` | keyPassword（PKCS12 通常与 storePassword 相同） |

CI 的 `Assemble release APK` 步骤会把它们映射为 `UM_KEYSTORE_BASE64` / `UM_KEYSTORE_ALIAS` / `UM_KEYSTORE_STORE_PASSWORD` / `UM_KEYSTORE_KEY_PASSWORD` 传给 Gradle：

- **四个都配置**：push 到 `main` 时额外执行 `./gradlew assembleRelease`，产出 `app-release.apk` 并上传 `app-release-apk` 工件；
- **只配了部分**（例如漏了 alias）：`assembleRelease` 会失败并在日志里列出缺失项；
- **`KEYSTORE_BASE64` 未配置**：跳过 release 构建，仅产出 debug APK，不影响现有 CI。

`UM_KEYSTORE_BASE64` 会在构建时解码到 `app/build/keystore/release.jks`（`build/` 已 gitignore，不进仓库）；也支持 `UM_KEYSTORE_PATH` 直接指向已有文件。

> 注意：deploy key/secrets 一旦泄露请立即更换 keystore，因为持有签名密钥的人可以伪造覆盖升级包。生成 `keystore.b64` 后建议删除该临时文件。

### 3. 本地签名（可选）

把 `local.properties.example` 复制为 `local.properties` 并填好四项（`keystore.path` / `keystore.alias` / `keystore.storePassword` / `keystore.keyPassword`）。

**备份三样到密码管理器**：`.jks` 文件本体、storePassword、keyPassword——少任何一样都无法覆盖升级。

## 构建产物推送到 Telegram

CI 在 APK 构建之后会调用 Telegram Bot API，把产出的 APK 发到指定会话（配置了签名时同时发送 release 与 debug；未配置时只发 debug）。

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
- Bot API 单文件上限 50 MB，当前 debug APK 约 17 MB；
- 每个 APK 单独发送，caption 首行标明 `release` 或 `debug`。debug 与 release 签名不同，不能互相覆盖安装。

## 已知限制

- 只处理 SAF 选入的文件/目录**第一层**，不递归子目录。
- 输出全部平铺到所选目录，不保留原目录结构。
- 不做转码，输出扩展名按解密后的真实容器决定。
- 音频正确性靠人工用真实样本验证；CI 只覆盖查表、掩码、命名、编解码等纯逻辑。
- 预测性返回依赖系统派发手势进度：系统不派发或进度恒为 0 的设备（部分国产 ROM）上，返回为无动画直接切换；仅有系统派发真实进度的设备才有跟手预览。
- 外部标签编辑器（Lyrico / MusicTag）需已安装且声明能接收 `audio/*` 的 `VIEW`/`SEND` 意图；否则会提示未安装或打开其主界面。
- QQ 新版 STag 格式（不嵌 ekey）明确不支持，会报 `E3003`。

## 许可

本项目以 **MIT** 许可证发布，全文见 [`LICENSE`](LICENSE)。

解密算法移植自以下 MIT 项目，出处与声明见 [`NOTICE`](NOTICE)：

- [unlock-music](https://git.unlock-music.dev/um/) — NCM、KWM 算法参考
- [OpenConverter](https://github.com/nowa277/OpenConverter) — KGM/KGMA/VPR、KGG v5、QMC2 算法参考
- MyKgmWasm（作者 huangbao）— KGM 算法原始来源
