# 11 密钥通道：RootKeyProvider + ManualImportKeyProvider（M2）

Status: resolved

## 目标

让 `.kgg` 能拿到密钥：root 自动读取优先，手动导入兜底；密钥默认只在内存中。

## 范围

### RootKeyProvider

- 三级回退，全部只读（`cat`）：
  1. `su -M -c 'cat <path>'`
  2. `su -c 'nsenter --mount=/proc/1/ns/mnt cat <path>'`
  3. `su -M -c 'cat /data_mirror/data_ce/null/0/<pkg>/…'`
- 16 秒超时，超时 `destroyForcibly`，不阻塞队列。
- 读到的字节只在内存解析，**不落盘、不复制到应用目录**。
- 失败映射：未授权 → `E2001`；路径不存在 → `E2002`；不可读 → `E2003`。

### 客户端变体

- 路径表见 PRD §4.3：标准版 `com.kugou.android`、概念版 `com.kugou.android.lite`。
- 设置项 `kugouClient`：`auto`（默认，依次试标准版/概念版）/ `standard` / `lite`。
- 切换变体时清空内存缓存与磁盘缓存。

### ManualImportKeyProvider

- 只收 **MMKV 原始文件**（`mggkey_multi_process`）；不收明文 key 文本。
- 通过 SAF 读取字节 → 仅解析 → 不修改、不移动源文件。
- 单文件上限 32 MB，超过报 `E2004`。
- 解析失败报 `E2004`；解析成功但为空同样报 `E2004`。

### 加密落盘（可选）

- 设置项 `allowKeyDiskCache` 默认关。
- 开启后用 Android Keystore 的 AES-256-GCM 加密，文件 `filesDir/kugou_keys.bin`，格式 `[ivLen][iv][ciphertext]`。
- 关闭时清空/不写。

## 验收

1. 真机（Android 16 + KernelSU）上 `su -M -c 'cat …'` 能取到 MMKV 字节。
2. 无 root 时提示 `E2001`，不崩溃、不卡死。
3. 概念版（`.lite`）路径可读。
4. 手动导入 MMKV 后 `.kgg` 可解。
5. 导入过程中源文件 mtime/size 不变。
6. 密钥值不出现在日志；关闭落盘时 `filesDir` 下无密钥文件。

## 依赖

08（日志/错误码）、09（变体）、10（`.kgg` 解密器）。

## 实现状态（2026-12-13）

三级回退、MMKV 解析、Keystore 加密落盘已合入；待真机验证 root 授权与读取。

## 实现记录（2026-12-31）

- 根因修复：`RootKeyReader` 增加 `RootFailureClassifier` 与 `RootReadOutcome`，先用 `su -M -c id` 探测区分 `E2001`，再按 shell 输出区分 `E2002`（路径不存在）与 `E2003`（SELinux/权限/超时/空内容）；不再一律报 `E2002`。
- MMKV 手动导入现统一走 `SafKeySource`，保留 32 MB 上限与 `E2004` 映射；切换/关闭“密钥加密落盘”时清空已加密文件（补齐工单验收 #6）。
- SQLite 导入通道（PRD §5.6 `audio_file_ekey_table`）已实现，详见工单 12；真机 root 与无 root 场景验证见工单 13。
