# 17 · 应用图标、Release 发布与更新日志

Status: resolved

## 背景

首次正式发布 release：使用指定图片作为应用图标，从本次起 push main 自动构建并发布带签名的 GitHub Release，附带更新日志（本次写功能介绍）。

## 实现

- **图标**：`app/src/main/res/` 下新增自适应图标（`mipmap-anydpi-v26/ic_launcher.xml`、`ic_launcher_round.xml`、`drawable/ic_launcher_background.xml`、`drawable-*/ic_launcher_foreground.png`）以及 `mipmap-*/ic_launcher.png` / `ic_launcher_round.png`；`AndroidManifest.xml` 声明 `android:icon` 与 `android:roundIcon`。前景图形按 66% 安全区缩放，兼容圆形与圆角方形 mask。
- **版本**：`versionCode = 2`、`versionName = "1.0.0"`。
- **更新日志**：新增仓库根 `CHANGELOG.md`，`1.0.0` 段落写功能介绍；Gradle 任务 `copyChangelog` 在合并 assets 时同步到 APK，`AboutScreen` 通过 `currentVersionNotes` 提取当前版本段落展示；新增 `ChangelogNotesTest`（3 个用例）。
- **CI 发布**：`.github/workflows/ci.yml` 增加 `permissions: contents: write` 与 `Publish GitHub Release` 步骤，仅在 push main 且 `assembleRelease` 成功时执行；读取 `versionName` 与 `CHANGELOG.md` 对应段落，创建或更新 `v<versionName>` Release 并上传 `app-release.apk`（`--clobber`）。

## 验收

- [x] 图标各密度资源与自适应配置落盘
- [x] `CHANGELOG.md` 1.0.0 功能介绍与 APK 内展示
- [x] CI 构建 release 并创建 Release `v1.0.0`，附更新日志与 APK（已发布：`UM-Android 1.0.0`，`app-release.apk` 约 11.9 MB）
- [ ] 真机检查图标在深浅色与不同 launcher 形状下的裁切效果

## 排错记录

CI 首次构建 release 时 `packageRelease` 报 `KeytoolException: Failed to read key ...: null` / `EOFException`。
只读诊断发现解码后的 `release.jks` 为 2739 字节，但 PKCS12 ASN.1 头 `30820abe` 声明内容长度 2750 字节（含头至少 2754 字节），即缺少至少 15 字节，说明 `KEYSTORE_BASE64` 内容被截断或未完整复制。
同时为 `copyChangelog` 生成目录补齐了 `merge*Assets` 与 `lintVital*` 任务的显式依赖，并通过 `KeyStore.getInstance(File, char[])` 校验私钥密码（PKCS12 下 storePassword 与 keyPassword 相同可自动回退）。
