# 10 KugouKggDecryptor（酷狗 .kgg/.kgg.flac，M2）

Status: resolved

## 目标

解密酷狗 v5 逐曲密钥格式，密钥来自工单 09 解析出的 MMKV 条目。

## 范围

- 解析 `.kgg` / `.kgg.flac` 文件头：KGM magic、音频偏移、`audio_hash`。
- 按 `audio_hash` 在变体 MMKV（标准版/概念版）中查 ekey；查不到报 `E2005`。
- ekey → 原始密钥的多层推导（TEA + Base64 等）；按密钥长度选择 MapCipher / RC4Cipher。
- 流式解密，输出 mp3/flac（双扩展名 `xxx.kgg.flac` 需正确取内层扩展名）。
- 解密后校验容器魔数（`ID3`/`fLaC`/`OggS`），不符报 `E3002`，**绝不静默输出噪声**。
- 密钥只在内存中流转，不写日志、不落盘。

## 验收

1. 标准版、概念版各一份真实 `.kgg` 样本解密成功且可播放（手测，root 自动路径）。
2. `audio_hash` 不在表中时报 `E2005`，且提示"该歌曲未在本机客户端下载过"。
3. 密钥错误时输出被丢弃并报 `E3002`。
4. 双扩展名 `.kgg.flac` 输出为 `.flac`。
5. 单元测试覆盖：头部解析、hash 查表、密钥长度分支。

## 依赖

08、09。

## 实现状态（2026-12-13）

实现已合入，CI 绿；**待真机验证**：keyId 与 MMKV audioHash 是否一致。

## 实现记录（2026-12-31）

- 已合入：`KggHeader`、`EkeyUnwrapper`、`Qmc2Cipher`、`KugouKggDecryptor`，并已在 PRD v1.4 记录真机 PCM MD5 一致验收。
- magic 校验失败改报 `E3001`；cryptoVersion 非 5 报 `E3003`；键缺失报 `E2005`；容器魔数不符报 `E3002`。
