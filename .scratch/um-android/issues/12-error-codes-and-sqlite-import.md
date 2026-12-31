# 12 错误码收口与 SQLite 密钥库导入（2026-12-31）

Status: resolved

## 背景

项目现状审查发现：PRD 附录 B 定义的 21 个错误码中有若干只声明未真正抛出；PRD §5.6 要求的 SQLite 手动导入（含 `-wal` / `-shm` 复制）未实现；工单 01–11 的实现状态未同步。样本缺失期间先完成这三项不依赖真实音频样本的工作。

## 范围与实现

### 错误码

- `RootKeyReader`：新增 `RootFailureClassifier` / `RootReadOutcome` / `RootFailureReason`，把 `su` 自身失败、路径不存在、`cat` 权限拒绝、超时、空输出分类；`probeDetailed()` 提供 `su -M -c id` 探测结果。
- `KugouKeyRepository` / `KuwoKeyRepository`：按探测与分类结果分别抛出 `E2001`（root 未授权）、`E2002`（密钥路径不存在，提示含锁定值与备选路径）、`E2003`（密钥不可读/超时）；解析失败仍为 `E2004`。
- `ErrorCode.fromOutputFailure`：输出阶段统一映射 `E4001`（不可写）、`E4002`（命名冲突）、`E4003`（空间不足）、`E5001`（OOM）、`E5002`（中断）；`DecryptEngine` 接管输出异常，源文件删除失败日志改用枚举常量。
- `E1003` / `E3001` 拆分：`E1003` 表示文件头为空或长度非法，`E3001` 表示加密头 magic 校验失败；涉及 NCM、KGM、KGG、KWM。
- `E1004` / `E1005`：补齐 SAF 目录第一层导入（`AppViewModel.stageDirectory`），无可用文件时报 `E1004` 并在配置页提示；持久化读权限失败记 `E1005` 日志。
- 21 个错误码均已有明确触发路径或映射入口；新增 `ErrorCodeTest`、`RootFailureClassifierTest`。

### SQLite 导入

- `KeyImportSource` / `SafKeySource`：统一 SAF 只读来源，支持读取同目录 `-wal` / `-shm` 伴随文件（externalstorage provider）。
- `SqliteKeyImporter`：按 PRD §5.6 先复制到 `cacheDir/keys/<uuid>/` 再解析，解析结束立即删除临时副本；非 SQLite 文件、WAL 模式无法读取伴随文件、伴随文件复制失败均报 `E2006`；超过 32 MB 或空表报 `E2004`。
- `AndroidSqliteDbReader`：只读打开数据库，校验 `audio_file_ekey_table(file_path, ekey)` 表与列结构；结构不符报 `E2006`。
- `SqliteKeyStore`：默认仅内存、可选 Keystore 加密落盘、重复导入按 `KeyMapMerge` 合并；提供 `ekeyFor(filePathOrName)` 供 M4 QQ 解密器使用。
- UI：设置页新增「SQLite 密钥库（M4 预留）」入口与 `SqliteKeysScreen`；关闭密钥落盘开关时同步清理三处 Keystore 加密文件。
- 新增 `SqliteKeyImporterTest` 覆盖伴随文件复制与清理、非 SQLite、WAL 无伴随文件、伴随文件读取失败、空表、超大文件、路径/文件名匹配。

## 验收

1. `./gradlew testDebugUnitTest assembleDebug` 通过（含新增单测）。
2. 21 个错误码不再存在“只声明未使用”的空白项。
3. SQLite 导入过程不修改源文件，临时副本在成功与失败路径均被清理。
4. 密钥值不出现在日志中。

## 真机待验

- 无 root 时 `E2001` 提示、root 权限拒绝时 `E2003` 提示（见工单 13）。
- 导入真实 `player_process_db` 及其 `-wal`/`-shm` 的解析结果（M4 阶段）。
