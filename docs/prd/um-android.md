# PRD：自用型音乐解密 Android 应用（UM-Android）

> 状态：**已定稿（v1.0）**。本文档是唯一产品级规格来源。实现 issue 见 `.scratch/um-android/issues/`。

## 0. 文档信息

| 项 | 值 |
| --- | --- |
| 产品名称 | UM-Android（自用） |
| 文档版本 | v1.0（基于 v0.1 评审稿重写） |
| 产品形态 | Android 原生 App，单人自用，不上架、不公开发布，源码放私有仓库 |
| 本版范围 | **仅解密主线（M1–M4）**。标签、刮削、Lyrico 兼容层已移出本文档 |
| 目标设备 | Android 16（API 36）+ KernelSU |
| 技术栈 | Kotlin + Jetpack Compose，minSdk 26，单 module |
| 上游许可 | 移植 Unlock Music 算法，MIT，保留版权声明（见 §3.1、附录 D） |

### 变更记录

| 版本 | 日期 | 变更 |
| --- | --- | --- |
| v0.1 | — | 初稿：全平台 + 标签 + 刮削 + Lyrico 混在一份 |
| v1.0 | 2026-12-12 | 三轮评审定案：瘦身 M1、拆分标签/刮削、修正密钥路径与命名空间方案、MVP 改为免密钥优先、补齐错误码与签名 |
| v1.1 | 2026-12-12 | 增加酷狗概念版（`com.kugou.android.lite`）支持与客户端变体切换；`.kge` 纳入 M1 |
| v1.2 | 2026-12-13 | 记录 M1 首轮真机实测：`.ncm` / `.kgm` 通过；`.kgma` / `.vpr` / `.kge` / `.kwm` 因缺样本标记为未验证 |
| v1.3 | 2026-12-13 | M2 实现落地：`.kgg` 解密器、root/手动密钥通道、客户端变体切换、可选加密落盘；待真机验证 |
| v1.4 | 2026-12-13 | M2 真机验收通过：`.kgg` 解密成功，输出 FLAC 的 PCM MD5 与原文件一致 |
| v1.5 | 2026-12-13 | M3 实现落地：酷我 KWM v2 复用 QMC2 密码学 + 酷我 MMKV 密钥通道；待真机验证 |
| v1.6 | 2026-12-13 | UI 重构：批次化历史、配置页与解密预览、覆盖/删除源选项、路径显示改造 |
| v1.7 | 2026-12-13 | 修复进程重启后历史丢失；新增并发解密（1–3 可配）；阴影与描边进一步收淡 |
| v1.8 | 2026-12-19 | 预测性返回预览动画；`<queries>` 修复外部 App 唤起；新增"自动删除音质后缀"开关 |
| v1.9 | 2026-12-19 | 预测性返回简化：仅系统派发真实进度时才有动画；补 LICENSE 与 README |
| v1.10 | 2026-12-19 | 适配深色模式：半透明 Surface/Scaffold 显式指定 onSurface 内容色，修复标题不可见 |
| v1.11 | 2026-12-31 | 错误码收口（21 个码全部有实际触发路径）；补齐 SAF 目录第一层导入；实现 SQLite 密钥库导入（`-wal`/`-shm` 一并复制，M4 预留）；同步实现工单状态 |
| v1.12 | 2026-12-31 | 递归扫描子目录与「在同目录输出」两项能力；均在设置页提供全局默认、在配置页提供仅本次生效的覆盖 |
| v1.13 | 2026-12-31 | 首次安装全屏引导流程：功能介绍 → 用户协议 → 模式选择（root / 非 root）→ Root 授权检测（兼容 KernelSU / Magisk / SukiSU）→ 欢迎页；仅新安装展示，升级与覆盖安装不展示 |
| v1.14 | 2027-01-01 | CI 支持通过 GitHub Actions secrets 注入 release 签名（`KEYSTORE_BASE64` / alias / 两个密码），未配置时仅构建 debug；Telegram 同时发送 release 与 debug APK |
| v1.15 | 2027-01-01 | 启用应用图标（adaptive icon + 各密度 launcher 图标）；版本升至 1.0.0（versionCode 2）；CI 在 push main 时发布带签名的 GitHub Release，以 `CHANGELOG.md` 当前版本段落为更新日志，APK 内「关于」页同步展示 |

---

## 1. 背景与问题

Unlock Music 以 Web/CLI 为主，Android 端缺少原生、可持续维护的自用工具。**其 GitHub 主仓已于 2022-11 因 QQ 音乐 DMCA 投诉下架**，活跃开发在自建 Gitea（`git.unlock-music.dev`），许可证为 MIT。本产品移植其算法，因此必须自己承担"上游随时可能消失"的风险（见 §10）。

痛点：

1. 加密格式（`.ncm`、`.kgg`、`.kwm`、`.mgg` 等）无法被普通播放器直接播放；
2. 需要密钥的格式，手动翻找私有目录成本高；
3. 不同平台密钥保护强度差异大，"全自动"不可一刀切；
4. 现有工具多为桌面端，Android 端要么缺失、要么不可调试。

本产品以自用为前提，不追求大众化、不提供在线服务、不做账号与云同步，优先保证**解密主链路稳定、可调试、可回退**。

---

## 2. 用户与场景

**唯一用户**：开发者本人。设备 Android 16 + KernelSU，主用酷狗，其次酷我。酷狗同时装有标准版与**概念版**（`com.kugou.android.lite`），日常以概念版为主。

典型场景：

1. **免密钥批量解密**：通过 SAF 一次选入多个 `.ncm` / `.kgm` / `.kwm`，串行解密后平铺输出到指定目录。
2. **Root 自动取密钥**（M2 起）：酷狗 `.kgg` 需逐曲密钥，App 通过 `su` 读取酷狗 MMKV 后自动解密。
3. **手动导入兜底**：无 root 或 root 读取失败时，从文件管理器导出酷狗/酷我的 MMKV 或 SQLite 文件，经 SAF 导入后解密。
4. **排障**：查看每任务的格式、密钥来源、耗时、错误码，导出脱敏日志。

---

## 3. 目标与非目标

### 3.1 目标

1. 跑通「SAF 导入 → 格式识别 → 解密 → 扁平输出 → 日志」的完整本地流水线。
2. **M1 交付免密钥 MVP**：`.ncm` + 酷狗旧格式（`.kgm/.kgma/.vpr`，含概念版 `.kge`）+ 酷我普通音质 `.kwm`。
3. M2/M3 为需要密钥的格式建立「Root 自动 + 手动导入」双通道（酷狗优先）。
4. 失败可诊断：稳定错误码 + 密钥来源可见 + 日志可导出。
5. 合规：保留上游 MIT 版权声明；仅处理个人已购/已下载文件。

### 3.2 非目标

1. 不做在线解密服务，不上传任何文件。
2. 不做账号体系、云同步、社交分享。
3. **不承诺覆盖所有平台所有版本**；明确不支持 QQ 新版 STag（见 §4.2）。
4. 不做标签读取/写入/刮削（已拆为独立文档，见 §15）。
5. **不做转码**：只去壳，保持原容器与原始音频流。
6. **默认不递归子目录**（可显式开启递归扫描）；输出不做目录结构保持。
7. 不提供盗版资源获取能力，不内置任何密钥/资源下载。

---

## 4. 范围与支持等级

### 4.1 支持等级定义（四档，互斥）

| 等级 | 定义 |
| --- | --- |
| **完整** | 该格式主路径完全可用：免密钥格式直接可用；需要密钥的格式自动与手动两条路径均可用。均须真实样本验收 |
| **尽力** | 免密钥路径可用；需要密钥时仅手动导入可选，不承诺自动 |
| **残血** | 仅一种受限路径可用，且必须写明适用客户端版本；超出即报错 |
| **实验** | 默认关闭，用户显式开启；失败不影响主链路。**未通过真实样本验证的格式也算实验档** |

### 4.2 平台与格式

| 格式 | 等级 | 密钥来源（事实核对后） | 里程碑 | 验证状态 |
| --- | --- | --- | --- | --- |
| 网易云 `.ncm` | 完整 | 文件头内嵌，纯本地可算 | M1 | ✅ 2026-12-12 真机实测通过 |
| 酷狗 `.kgm` | 完整 | **免密钥**，固定算法 | M1 | ✅ 2026-12-12 真机实测通过 |
| 酷狗 `.kgma` / `.vpr` | 完整 | **免密钥**，固定算法 | M1 | ⚠️ 未验证（暂无样本） |
| 酷我 `.kwm`（普通音质） | 完整 | **免密钥**，固定算法 | M1 | ⚠️ 未验证（暂无样本） |
| 酷狗 `.kge`（概念版缓存） | 完整 | **免密钥**，KGM v3 固定算法 | M1 | ⚠️ 未验证（暂无样本） |
| 酷狗 `.kgg` / `.kgg.flac` | 完整 | **逐曲密钥**，按文件头 keyId 查 MMKV；MMKV 路径随客户端变体不同，见 §4.3 | M2 | ✅ 2026-12-13 真机实测通过（PCM MD5 一致） |
| 酷我 `.kwm`（至臻全景声/至臻母带） | 完整 | MMKV `…/cn.kuwo.player/files/mmkv/cn.kuwo.player.mmkv.defaultconfig` | M3 | ⚠️ 实现完成，待真机验证 |
| QQ `.mgg` / `.mflac`（旧客户端的 QTag/V1） | 残血 | ekey 内嵌在文件尾部 | M4 | 未开始 |
| QQ `.mgg` / `.mflac`（新版 STag / musicex） | **不支持** | 不嵌 ekey，只能走 uin+authst API | 明确报错 + 提示降级客户端 | — |
| 其他格式（`.qmc*`、`.tm*`、`.x2m`、`.bkc` 等） | — | 按需 | M5+ 或永不做 |

> **M2 验证结论（2026-12-13）**：
> 1. `.kgg` 头部 keyId 与 MMKV 的 audioHash **是同一套字符串**（已验证）；
> 2. 概念版 MMKV 可被 `MmkvParser` 正确解析（已验证）；
> 3. KernelSU 在 Android 16 上放行 `su -M -c cat`（已验证）。
>
> 踩过的坑（已修复并加回归测试）：`.kgg` 与 `.kgm` 魔数相同导致路由冲突；嗅探缓冲 64 字节不足以读取 KGG 的 idLength。
>
> **M2 原始未验证假设（历史记录）**：
> 1. `.kgg` 头部的 keyId 与 MMKV 里的 audioHash 是同一套字符串；
> 2. 酷狗 Android 的 MMKV 文件能被 `MmkvParser` 正确解析（结构来自公开实现）；
> 3. KernelSU 在 Android 16 上放行 `su -M -c cat`。
>
> **验证状态的含义**：`✅` 表示用真实加密文件解密、播放器可正常播放且时长一致；
> `⚠️` 表示实现已合入但**从未跑过真实样本**，按实验档对待——可以导入尝试，
> 失败只影响该文件，不会影响已验证格式。补齐样本后应把状态改回实测结论。
>
> **已纠正 v0.1 的事实错误**：`KGMusicV3.db` 是 **Windows 端**的 SQLCipher 库，不是 Android 端路径；`kgg.key` 是第三方工具导出的中间格式，不是官方存储。酷我密钥**不在 SQLite**（那是波点音乐的做法）。

### 4.3 酷狗客户端变体

酷狗标准版与概念版可同时安装，密钥文件同名但目录不同：

| 客户端 | 包名 | MMKV 路径 |
| --- | --- | --- |
| 标准版 | `com.kugou.android` | `/data/data/com.kugou.android/files/mmkv/mggkey_multi_process` |
| 概念版（KugouYoung） | `com.kugou.android.lite` | `/data/data/com.kugou.android.lite/files/mmkv/mggkey_multi_process` |

两版的 MMKV 结构同构：`audio_hash → ekey` 键值对。概念版的 ekey 由客户端从 `tracker.kugou.com/v6/get_ekey` 取得后写入。

另有概念版缓存格式 `.kge`：**无需任何密钥**，走 KGM v3 固定算法，与变体选择无关。

---

## 5. 功能需求

### 5.1 输入（M1）

- **仅 SAF**：`ACTION_OPEN_DOCUMENT`（多选文件）与 `ACTION_OPEN_DOCUMENT_TREE`（选目录）。
- 选目录时默认**只取第一层**音频文件，跳过的子目录数量必须在 UI 明确提示（"已跳过 N 个子目录"）。
- 可开启**递归扫描所有子目录**（BFS 遍历，带 visited 环路防护与目录/文件数上限）：
  - 设置页控制全局默认（默认关闭）；配置页提供「仅本次生效」的覆盖开关，切换后立即重扫上次所选目录，启动后恢复全局默认。
  - 仍然**全部平铺输出**，不保持目录结构。
- 不申请 `MANAGE_EXTERNAL_STORAGE`，不做 MediaStore 扫描（MediaStore 索引不到 `.ncm` 等非标准扩展名）。
- 不实现系统分享入口（M2+ 视需要）。
- SAF 权限需 `takePersistableUriPermission`，重启后仍可读。

### 5.2 格式识别（M1）

1. 先按扩展名归类；2. 再读文件头做魔数/结构校验；3. 未知格式给 `E1002`。
4. `.kge` 与 `.kgm/.kgma/.vpr` 同属 KGM v3 族，共用同一解密器。
5. 酷我 `.kwm` 的"普通 vs 至臻"**不在识别阶段判定**，交由解密器试解后区分（见 5.4）。

### 5.3 任务队列（M1）

- 默认串行（并发 1），设置页可选 1 / 2 / 3；输出命名与写入在并发下串行化，避免同名竞争。
- 支持：批量添加、单任务失败不阻塞后续、手动重跑失败项、清空已完成。
- **持久化**任务清单（DataStore/JSON）；进程被杀后重启显示未完成任务，需用户点"继续"，**不自动恢复**。
- 前台 `ForegroundService` + 通知，降低被杀概率。
- 不做 WorkManager 自动续跑、不做暂停/继续（M2+）。

### 5.4 解密器（M1–M4）

统一接口，插件式注册，新增格式不改核心 UI：

```kotlin
interface Decryptor {
    fun canHandle(probe: FileProbe): Boolean
    suspend fun decrypt(input: Input, key: KeyMaterial?, sink: OutputSink): DecryptResult
}
```

| 解密器 | 关键点 |
| --- | --- |
| NcmDecryptor | 头部 `key_len` + XOR 0x64 + AES-128-ECB（硬编码 CORE_KEY）解出 RC4 key；元数据用 META_KEY 解 JSON。**坑：网易云 3.x 的 `cover_frame_len` 可能大于 `cover_len`，按旧解析会错位、整首噪声**。输出为完整 mp3/flac/m4a/wav/ogg，无需重封装。 |
| KugouLegacyDecryptor | `.kgm/.kgma/.vpr` 与概念版 `.kge` 共用 KGM v3 免密钥固定算法。 |
| KuwoDecryptor | 先试免密钥路径；失败则判定为"至臻"，M3 前报 `E3002` 并提示需密钥。 |
| KugouKggDecryptor | M2。逐曲密钥，按 `audio_hash` 匹配 MMKV 条目；密钥路径随客户端变体切换，见 §5.6。 |
| QQMusicDecryptor | M4。仅旧客户端 QTag/V1（尾部内嵌 ekey）；STag 直接报 `E3003`。 |

**MVP 明确不含** QQ 旧版支持：版本判定是脏活，且不解决新客户端问题（见 §4.2）。

### 5.5 输出（M1）

- 输出目录由用户通过 SAF 选定，**全部平铺**（不保留目录结构）。
- 可开启**在同目录输出**：启用后覆盖默认输出路径，每个任务写入其源文件所在目录。
  - 设置页控制全局默认（默认关闭）；配置页提供「仅本次生效」的覆盖开关，启动后恢复全局默认并随任务持久化。
  - 通过 `DocumentsContract.getDocumentId` 与 ExternalStorageProvider 的 `volume:relative/path` 切分解析父目录；解析失败时回退默认输出目录并记 WARN，若同时未设置默认输出目录则报 `E4001`。
  - 目标目录需 SAF 写权限；选择输入目录时会静默尝试持久化读写权限，写入失败按 `E4001` 等输出错误码反馈。
- **默认保留原加密文件**，不删除、不移动、不改名。
- 配置页提供两个显式选项（默认均关闭，开启需二次确认）：
  - **覆盖已有文件**：同名输出直接替换，不再加 ` (1)`；
  - **删除源文件**：仅在解密并写入成功后删除原加密文件，失败保留；不可恢复。
- **不转码**，输出扩展名取内层真实容器（`.mp3` / `.flac` / `.ogg` / `.m4a` / `.wav`）。
- 可选**自动删除音质后缀**（`_SQ` / `_MQ` / `_HQ`，忽略大小写，仅匹配末尾），默认关闭，在设置中开启。
- 重名策略：`名称 (1).ext` 递增，且需与目标目录中**已存在文件**查重。
- 写入用 `DocumentsContract` + `openFileDescriptor`，**不用 `DocumentFile`**（每文件一次 IPC，批量下慢 6–7 倍）。
- 输出先写 `.part` 临时名，成功后改名；中断不留半成品。

### 5.6 密钥管理（M2 起）

```kotlin
interface KeyProvider {
    suspend fun acquire(platform: Platform, probe: FileProbe): KeyResult
}
```

**RootKeyProvider**（M2）：

- 三级回退，依次尝试：
  1. `su -M -c '<cmd>'`（KernelSU 的 mount-master，内部 `switch_mnt_ns(1)`）；
  2. `su -c 'nsenter --mount=/proc/1/ns/mnt <cmd>'`；
  3. 直接读 `/data_mirror/data_ce/null/0/<pkg>/…`。
- **读字节经 base64 打到 stdout，在内存解析；绝不复制到私有目录**（否则违反"明文不落盘"）。
- 每次任务前用 `su -M -c id` 探测可用性，失败给 `E2001`；不缓存"已 root"状态。
- KernelSU 授权按 **UID** 持久化（`/data/adb/ksu/.allowlist`），不会静默失效，但重装/多用户会变。

**酷狗客户端变体解析**（M2）：

- 设置项「酷狗客户端」三选一：**自动探测（默认）/ 标准版 / 概念版**。
- 自动模式：依次探测 §4.3 的两条路径，取实际存在者；两者都存在时读标准版，并在密钥状态页提示"检测到两个客户端，可在设置切换"。
- 手动锁定后只读所选包名；路径不存在报 `E2002`，提示文案需带上当前锁定值与另一条路径。
- 变体只影响 `.kgg/.kgg.flac`；`.kge` 与旧格式不受影响。

**ManualImportKeyProvider**（M2）：

- **只接受两类输入**：MMKV 原始文件、SQLite 数据库（`audio_file_ekey_table` 所在库，即 QQ 音乐 Android 端 `player_process_db`，供 M4 使用）。**不支持明文 key 文本**（可靠性无法保证）。
- 导入后先复制到 `cacheDir/keys/<uuid>/` 再解析；SQLite 必须连同 `-wal` / `-shm` 一起复制，否则读到旧数据。伴随文件缺失或不可复制报 `E2006`；WAL 模式下若 SAF provider 无法解析同目录伴随文件，同样报 `E2006`。
- MMKV 需真实文件路径（mmap + flock），不能直接打开 `content://`；拷贝正在写入的库可能不一致，需提示用户先退出源 App。
- 解析完成后立即删除临时副本；单文件上限 32 MB，超限或空表报 `E2004`。
- root 读取失败按原因区分：`su -M -c id` 探测失败 → `E2001`；路径不存在 → `E2002`；SELinux/权限/超时/空内容 → `E2003`。

**FallbackChain**：Root → Manual → 失败提示（附错误码与下一步指引）。

**缓存与可见性**：

- 默认**仅内存**，进程退出即失效。
- 设置提供"允许加密落盘"开关，**默认关**；开启后用 Android Keystore 加密。
- 密钥在界面上**默认打码**，可点"显示"/"复制"。
- 密钥**永不写入日志**。

### 5.7 日志与错误码（M1）

- 每任务记录：格式、密钥来源（root/manual/none）、耗时、错误码、输入文件名与输出路径。
- 日志分级（ERROR/WARN/INFO/DEBUG）；可导出 ZIP。
- 导出时提供**脱敏开关（默认开）**：路径替换为 `<dir>/<hash8>/<文件名>`。
- 错误码体系见附录 B，M1 即稳定，不在后期补。

### 5.8 UI

Material You + 暖色渐变 + 圆角半透明卡片，胶囊式底栏两个标签：**解锁 / 设置**。

#### 5.8.1 首次启动引导（仅新安装）

全新安装且尚未完成引导时，启动后进入全屏引导流程，不显示底部标签栏：

1. **功能介绍**：多格式解密、完全本地处理、两种使用模式（root / 非 root）。
2. **用户协议**：展示协议正文；点击「我已阅读并同意」进入下一步，选择不同意则退出应用。
3. **模式选择**：Root 模式 / 非 Root 模式，附带能力与差异说明。
4. **Root 授权检测**（仅 Root 模式）：请求并检测 root 授权，识别 KernelSU / Magisk（面具）/ SukiSU；失败可重试，或以非 Root 模式继续。
5. **欢迎页**：汇总所选模式与检测结果，点击「进入应用」进入主界面并记录完成。

判定规则（`OnboardingPolicy`）：结合引导完成标记、`firstInstallTime != lastUpdateTime`（升级 / 覆盖）与旧设置项是否存在；升级与覆盖安装静默写入完成标记并直接进入主界面。引导中选择的模式与检测到的管理器名称持久化到设置。

1. **解锁页**：标题、「新建转换」主卡片（启动转换器 → 配置页）、快捷入口（历史 / 通用设置）。
2. **配置页**：选择文件、输出目录、递归扫描/同目录输出（仅本次生效）、覆盖/删除源选项、解密预览，底部「开始转换」。
3. **历史页**：按批次展示卡片（启动时间 / 共 X 首 / 成功 / 失败 / 跳过），**不放置任何操作按钮**；
   点卡片进入该批次的文件列表。
4. **批次详情**：只读文件列表（路径 + 状态 + 输出名）。
5. **路径显示**：把 `content://` 还原为 `/storage/emulated/0/…`，允许换行，不截断曲名。
6. **预测性返回**：用 `PredictiveBackHandler` 跟踪手势进度；下层渲染返回目标页作为预览，当前页随进度右移、缩小、淡出；取消则回弹。
   仅当系统派发真实手势进度（>0）时才播放跟手预览动画；系统不派发事件或 `progress` 恒为 0 时，不做任何动画，直接切换页面。
7. **外部动作**：批次详情点已成功文件弹出底部面板——SaltPlayer 播放、Lyrico 编辑标签、MusicTag 编辑标签、分享。全部走原生 Intent；`<queries>` 声明包可见性，编辑类授予读写权限。
3. **设置页**（自上而下）：默认输出目录、递归扫描子目录、在同目录输出、Root 状态、酷狗客户端、
   酷狗密钥管理、酷我密钥管理、SQLite 密钥库、密钥加密落盘、日志脱敏、自动删除音质后缀、导出日志、关于与许可证。
4. **密钥管理页**：按平台分页，显示已加载条数/来源/读取规则，支持尝试读取与导入 MMKV。
5. **关于页**：版本、MIT 许可声明、免责声明。

二次确认弹窗：
- 关闭日志脱敏时，列出将暴露的信息（完整路径/文件名/输出目录）并说明密钥永不入日志；
- 开启密钥加密落盘时，说明加密方式、仅本机保存、root 设备仍可能被提取。

### 5.9 设置项（M1）

默认输出目录、递归扫描子目录（默认关）、在同目录输出（默认关）、并发解密数（1/2/3，默认 1）、日志脱敏、自动删除音质后缀（默认关）、密钥加密落盘（默认关）、酷狗客户端（自动/标准版/概念版）。
递归扫描与同目录输出在配置页可临时覆盖，仅本次转换生效，启动后恢复全局默认。

---

## 6. 非功能需求

| 维度 | 要求 |
| --- | --- |
| 隐私 | 全部本地处理，不上传；日志导出默认脱敏；密钥不落盘、不入日志 |
| 稳定性 | 单任务失败不影响队列；解密器异常被捕获并映射错误码；中断不留半成品 |
| 性能 | 流式处理，禁止整文件读入内存；大文件不 OOM；SAF 批量写走 DocumentsContract |
| 可维护性 | 解密器/密钥源插件式注册；新增格式不改核心 UI |
| 可调试性 | 错误码 + 密钥来源 + 可导出日志 |
| 合规 | 保留上游 MIT 声明；仅处理个人文件；不传播密钥 |

---

## 7. 架构

单 module，按包分层；目录名统一英文：

```
app/src/main/java/<pkg>/um/
├─ core/        # 队列调度、日志、设置(DataStore)、SAF 封装
├─ keys/        # KeyProvider 抽象、RootKeyProvider、ManualImportKeyProvider、FallbackChain
├─ decrypt/     # Decryptor 接口与各格式实现（插件式注册）
├─ model/       # FileProbe、KeyMaterial、Task、DecryptResult
├─ output/      # 扁平输出、重名策略、DocumentsContract 写入
└─ ui/          # Compose 三屏 + 日志浮层
```

构建：Gradle KTS + version catalog；`compileSdk = 36`、`targetSdk = 36`、`minSdk = 26`、JDK 17。

---

## 8. 关键流程

### 8.1 免密钥解密（M1）

1. 用户 SAF 选文件或目录 → 2. 取第一层或递归取全部子目录文件 → 3. 魔数识别 → 4. 送入串行队列 → 5. 对应 Decryptor 试解 → 6. 流式写 `.part` → 7. 按默认输出目录或源文件所在目录改名落盘 → 8. 记录日志。

### 8.2 Root 自动解密（M2）

1. 识别为 `.kgg` → 2. `su -M -c id` 探测 → 3. 读 MMKV 字节（base64）→ 4. 内存解析逐曲密钥 → 5. 匹配当前文件 → 6. 解密 → 7. 失败则转 8.3 并保留任务。

### 8.3 手动导入（M2）

1. 提示所需文件（MMKV/SQLite）→ 2. SAF 导入 → 3. 复制到 cache（含 `-wal/-shm`）→ 4. 解析校验 → 5. 解密 → 6. 删除临时副本。

---

## 9. 里程碑与验收

| 里程碑 | 内容 | 验收标准（可执行） |
| --- | --- | --- |
| **M1**（MVP） | 骨架/构建/签名 + SAF 导入 + `.ncm` + 酷狗旧（`.kgm/.kgma/.vpr/.kge`）+ 酷我普通 + 扁平输出 + 串行队列 + 日志/错误码 + 三屏 UI | ① 混合选入 ≥10 个文件（四类格式均有），全部输出且命名正确、重名递增；② 原文件 mtime/size 不变；③ 输出可被第三方播放器播放（手测）；④ 单个失败显示 E 码且不影响其余；⑤ 杀进程重启显示未完成任务、可继续；⑥ CI 逻辑单测通过；⑦ `.kge` 样本可解 |
| **M2** | 酷狗 `.kgg`（标准版 + 概念版）：RootKeyProvider + ManualImportKeyProvider + 逐曲密钥匹配 + 变体切换 | ① **前置**：真机 `su -M -c 'ls -lZ …'` 与 `cat` 两步均通过（两个包名各验一次）；② Root 下自动解密成功；③ 无 root 时手导 MMKV 可解；④ 密钥不出现在日志与磁盘；⑤ 概念版 `.lite` 路径下可解；⑥ 切换变体行为符合预期，锁定错误包名时报 `E2002` |
| **M3** | 酷我至臻 `.kwm`：MMKV 密钥 + 至臻判定分支 | ① 普通 `.kwm` 仍走免密钥路径不回归；② 至臻样本可解；③ 缺密钥时报 `E2005` 并给导入指引 |
| **M4** | QQ 旧客户端残血支持 | ① 旧 QTag/V1 样本可解；② STag 样本报 `E3003` 并提示降级客户端；③ 实验开关默认关 |

**M1 实测记录（2026-12-12）**：`.ncm`、`.kgm` 通过；输出重名自动追加 ` (1)`；
原加密文件的修改时间与大小均未改变。`.kgma` / `.vpr` / `.kge` / `.kwm` 因无样本未验证。

**M5+（不在本文档）**：标签基础、自动刮削、Lyrico 兼容层。

---

## 10. 风险与应对

| 风险 | 影响 | 应对 |
| --- | --- | --- |
| 上游仓库已被 DMCA 下架 | 无法获取更新算法 | 本地留档；算法独立维护；不依赖上游在线资源 |
| 平台版本更新导致密钥路径/格式变化 | 自动取密钥失效 | 路径三级回退；失败回退手动导入；错误码可诊断 |
| 酷狗标准版与概念版路径各自演进 | 变体适配失效 | 变体表集中维护；自动探测 + 手动锁定；失败报 `E2002` 并提示当前锁定值与备选路径 |
| keyId 与 MMKV audioHash 不是同一套字符串 | `.kgg` 全部报 `E2005` | 已作为 M2 首要验证项；若不符则需按 audio_hash 重新对表 |
| **Android 16 + KernelSU 的 SELinux/命名空间** | 读不到 `/data/data` | 社区已有失败实证（KSU issue #2368）；M2 前必须真机两步验证，不通则降级为"仅手动导入" |
| QQ 新版 STag 不嵌 ekey | 新客户端文件无法解 | 明确不支持并报错；不投入逆向 API |
| 酷狗逐曲密钥匹配错误 | 解出噪声 | 解密后校验容器魔数，不符即 `E2005`，不静默输出 |
| SAF 批量写性能 | 大批量卡顿 | 只用 `DocumentsContract`，不用 `DocumentFile` |
| 导入的 MMKV/SQLite 不一致 | 解析到旧数据/损坏 | 连同 `-wal/-shm` 复制；提示先退出源 App；校验失败给 `E2006` |
| 范围膨胀 | M1 延期 | 严格遵守 §3.2 非目标；标签/刮削已移出本文档 |
| 版权与合规 | 法律风险 | 自用、不传播、不提供资源下载；保留 MIT 声明 |

---

## 11. 附录 A：签名与凭据

签名文件放**仓库外**：`~/.android-signing/um-android/`。

```bash
mkdir -p ~/.android-signing/um-android
keytool -genkeypair -v \
  -keystore ~/.android-signing/um-android/release.jks \
  -alias um-android -keyalg RSA -keysize 4096 -validity 36500 \
  -storetype PKCS12
```

仓库内 `local.properties`（已 gitignore）提供四个字段：

```properties
keystore.path=/home/<user>/.android-signing/um-android/release.jks
keystore.alias=um-android
keystore.storePassword=***
keystore.keyPassword=***
```

**备份到 Bitwarden 的三样**：`release.jks` 文件本体、storePassword、keyPassword。缺任一项都无法覆盖升级。

### CI 签名（GitHub Actions secrets）

CI 不读取 `local.properties`，改由环境变量注入；Gradle 中映射关系为
`KEYSTORE_*`（secret） → `UM_KEYSTORE_*`（env）：

| Secret 名 | 内容 |
| --- | --- |
| `KEYSTORE_BASE64` | `release.jks` 的单行 Base64（`base64 -w0 release.jks`；macOS 用 `base64 -i … \| tr -d '\n'`） |
| `KEYSTORE_ALIAS` | keystore alias（如 `um-android`） |
| `KEYSTORE_STORE_PASSWORD` | storePassword |
| `KEYSTORE_KEY_PASSWORD` | keyPassword |

- 四个 secret 齐全时，push 到 `main` 额外执行 `assembleRelease`，上传 `app-release-apk` 并随 Telegram 推送；
- `KEYSTORE_BASE64` 未配置时跳过 release 构建，仅产出 debug APK；
- 只配置了部分时 `assembleRelease` 明确失败并列出缺失项，不降级到 debug 签名；
- Base64 在构建时解码到 `app/build/keystore/release.jks`（已被 gitignore），不进仓库。

---

## 12. 附录 B：错误码

| 码 | 含义 |
| --- | --- |
| E1001 | 无法读取输入文件（SAF 权限丢失/文件消失） |
| E1002 | 不支持的格式（魔数与扩展名均不匹配） |
| E1003 | 文件头损坏或为空 |
| E1004 | 所选目录内无可处理文件 |
| E1005 | SAF 持久化权限获取失败 |
| E2001 | 未获得 root 授权 |
| E2002 | 密钥路径不存在 |
| E2003 | 密钥文件不可读（SELinux/权限） |
| E2004 | 密钥解析失败（MMKV/SQLite 结构不符） |
| E2005 | 密钥与文件不匹配（逐曲密钥缺失或错误） |
| E2006 | 导入库不完整（缺 `-wal/-shm` 或已损坏） |
| E3001 | 加密头校验失败 |
| E3002 | 解密后魔数不符（密钥错误或容器异常） |
| E3003 | 不支持的子版本（如 QQ STag、未来新增变体） |
| E3004 | 解密过程中 IO 错误 |
| E4001 | 输出目录不可写 |
| E4002 | 重名冲突未能解决 |
| E4003 | 磁盘空间不足 |
| E5001 | 内存不足（超大文件） |
| E5002 | 任务被系统中断 |
| E5003 | 未知异常 |

---

## 13. 附录 C：已决决策（评审记录）

| # | 决策 | 结论 |
| --- | --- | --- |
| 1 | PRD 位置 | `docs/prd/um-android.md`，唯一源 |
| 2 | M1 范围 | 瘦身：导入→识别→解密→输出→日志；并发/暂停/重试/分享入口延后 |
| 3 | 兼容面 | Android 16 + KernelSU；minSdk 26、target 36 |
| 4 | 输出 | SAF 选目录、平铺、保留原文件、不转码、重名 `(1)`、默认不递归（可开启） |
| 5 | 标签与刮削 | 移出本文档；解密不改动、原样保留内嵌标签 |
| 6 | 密钥缓存 | 默认仅内存；可选落盘（Keystore 加密，默认关）；显示打码 |
| 7 | 里程碑顺序 | 免密钥 MVP 优先 → 酷狗 → 酷我 → QQ |
| 8 | Root 读取 | `su -M` → `nsenter` → `/data_mirror` 三级；读字节不落盘；不缓存 root 状态 |
| 9 | 手动导入 | 只收 MMKV/SQLite 原始文件；不收明文 key 文本 |
| 10 | 队列 | 持久化清单 + 前台服务；手动继续，不自动续跑 |
| 11 | 签名 | 自建 release keystore，仓库外存放，备份三样 |
| 12 | 测试 | 只测纯逻辑（CI）；音频正确性手测；样本不入库 |
| 13 | 许可姿态 | 移植上游算法并保留 MIT 声明 |
| 14 | 错误码 | M1 即稳定，21 个，见附录 B |
| 15 | 日志 | 记录文件名与路径；导出默认脱敏 |
| 16 | UI | 3 屏 + 日志浮层，无任务详情页 |
| 17 | 酷狗概念版 | 支持 `com.kugou.android.lite`；自动探测 + 手动锁定 |
| 18 | `.kge` | 纳入 M1（免密钥，KGM v3） |

---

## 14. 附录 D：参考

- Unlock Music 活跃开发：<https://git.unlock-music.dev/um/>（MIT，GitHub 主仓已 DMCA 下架）
- DMCA 通知：<https://github.com/github/dmca/blob/master/2022/11/2022-11-04-qqmusic.md>
- NCM 格式：<https://github.com/Johnserf-Seed/ncm2mp3>
- KernelSU 文档与 issue：#2368（`/data/user/0` 权限失败实证）
- QQ MGG 解密流程：<https://github.com/ownlight6/qmc-decoder>
- 酷狗概念版密钥路径与 `.kge`：<https://github.com/Aaron-gx/KGG-Decryptor>
- Lyrico（后续标签文档参考）：<https://github.com/Replica0110/Lyrico>（Apache-2.0）

---

## 15. 后续文档（占位，未创建）

| 文档 | 内容 | 触发时机 |
| --- | --- | --- |
| `docs/prd/um-android-tags.md` | 标签读写、文件名解析、封面/歌词 | M4 完成后 |
| `docs/prd/um-android-scraping.md` | MetadataProvider 插件、MusicBrainz、Lyrico 兼容层 | 标签文档稳定后 |

> Lyrico 兼容层的边界已在评审中钉死：**只做标签刮削，永不参与解密**（其插件 API 只暴露 `searchSongs/getLyrics/searchCovers`，无文件系统能力）。
