# 14 递归扫描子目录与同目录输出（2026-12-31）

Status: resolved

## 背景

目录导入目前只取第一层，且所有任务统一写到默认输出目录。用户需要两项能力，并且都要支持「设置页全局默认 + 单次启动前仅本次生效」两层控制。

## 范围与实现

### 全局设置与单次覆盖

- `SettingsStore`：新增 `recursiveScan`、`outputInSourceDir`（均默认 `false`）。
- `AppViewModel`：新增 `sessionRecursiveScan` / `sessionOutputInSourceDir` 会话覆盖状态；
  - 进入「新建转换」页时 `resetSessionOverrides()` 从全局默认初始化；
  - 设置页修改全局默认时同步更新会话值；
  - 配置页修改只改会话值，不写 SharedPreferences；`startBatch()` 固化到 `DecryptTask.outputInSourceDir` 后重置会话覆盖为全局默认。
- `DecryptTask` 新增 `outputInSourceDir`，`TaskCodec` 追加第 15 字段并兼容旧 14 字段/9 字段行。

### 递归扫描

- `SafDirectoryScanner`（纯逻辑，可 JVM 单测）：BFS 遍历子目录，visited 去环，默认上限 500 个目录 / 5000 个文件，超限标记 `truncated`。
- `AppViewModel.stageDirectory`：用 scanner 替换原有第一层查询；记录 `lastInputTreeUri`，切换单次递归开关时立即替换目录扫描结果并保留手动单选文件；跳过计数按「总跳过 − 上次目录跳过 + 本次目录跳过」重算，避免切换开关时重复累加。
- 选择输入目录时静默尝试持久化 `FLAG_GRANT_WRITE_URI_PERMISSION`，供同目录输出使用。

### 同目录输出

- `SafParentResolver`（纯逻辑）：解析 ExternalStorageProvider 的 `volume:relative/path` 父目录 ID 与卷名。
- `OutputDirectoryResolver`：通过公开的 `DocumentsContract.getDocumentId` 与 `SafParentResolver` 切分父目录 ID；其他 provider 或解析失败时回退默认输出目录（`getParentDocumentId` 非公开 API，不能使用）。
- `SafOutput`：方法参数由「输出树 URI」泛化为「目标目录 URI」，同时兼容树 URI 与目录文档 URI，查重与创建均作用于目标目录。
- `DecryptEngine`：按 `task.outputInSourceDir` 逐任务解析父目录；解析失败且无默认输出目录时报 `E4001`，有默认目录时回退并记 WARN；写出异常继续走 `ErrorCode.fromOutputFailure`。
- `startBatch()` 允许仅启用同目录输出而不设置默认输出目录。

### UI

- `SettingsScreen`：新增「递归扫描子目录」「在同目录输出」两个全局开关（标注全局默认）。
- `PrepareScreen`：新增同名两个「仅本次生效」开关，与全局值不同时显示「已覆盖全局」；输出目录卡片在同目录输出开启时提示覆盖默认路径；启动按钮在启用同目录输出时不要求已选默认输出目录。

## 验收

1. GitHub Actions CI（`.github/workflows/ci.yml`）的 `testDebugUnitTest` 与 `assembleDebug` 均通过；本地不跑 Gradle。
2. 新增 `SafDirectoryScannerTest`（递归/非递归/环路/上限）、`SafParentResolverTest`、`TaskCodecTest` 兼容用例。
3. PRD v1.12 与 README 同步。

## 真机待验

- 递归扫描多层目录时的数量与跳过提示、大目录截断表现。
- 通过目录导入与单选文件导入两条路径下，同目录输出的写权限与 `E4001` 提示是否符合预期。
- 单次覆盖开关在启动后是否恢复全局默认。
