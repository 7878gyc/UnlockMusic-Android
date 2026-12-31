# 16 CI 签名环境变量（2027-01-01）

Status: resolved

## 背景

此前 release 签名只能通过 `local.properties` 提供，GitHub Actions 无法产出签名 release APK。需要支持在 Actions 中安全注入签名凭据，并保持「缺配置明确失败、不静默降级 debug 签名」的约定。

## 实现

### Gradle（`app/build.gradle.kts`）

- 签名来源改为：环境变量优先，`local.properties` 兜底。
  - `UM_KEYSTORE_BASE64`：keystore 文件 Base64，配置阶段解码到 `app/build/keystore/release.jks`（支持带空白/换行）；
  - `UM_KEYSTORE_PATH`：直接指向 keystore 文件；
  - `UM_KEYSTORE_ALIAS` / `UM_KEYSTORE_STORE_PASSWORD` / `UM_KEYSTORE_KEY_PASSWORD`。
- 四项齐全才创建 `signingConfigs.release`；`assembleRelease` / `bundleRelease` 缺项时抛出明确错误并列出缺失字段与配置入口（`KEYSTORE_*` secrets 或 `local.properties`）。
- Base64 非法时不阻断 debug/测试构建，只在执行 release 构建时报出解码错误。

### GitHub Actions（`.github/workflows/ci.yml`）

- 新增 `Assemble release APK` 步骤：把 secrets 映射为 `UM_KEYSTORE_*`；`KEYSTORE_BASE64` 为空时输出提示并跳过。
- 新增 `Upload release APK` 工件（`app-release-apk`，`if-no-files-found: ignore`）。
- Telegram 步骤改为发送所有存在的 APK（release 与 debug），caption 首行标明类型与短 SHA。

### 文档

- README「Release 签名」改为 secrets 填写指南（keystore 生成、Base64 转换命令、四个 secret 表格、行为说明）；
- `local.properties.example` 注明 CI secrets 名称；PRD 附录 A 与变更记录 v1.14 同步。

## 验收

1. GitHub Actions CI 通过（未配置 secrets 时 release 步骤自动跳过，debug 与单测照常）。
2. 配置四个 secrets 后，`main` 构建产出 `app-release.apk` 并通过验证（`apksigner verify` 由 AGP 签名任务保证）。
3. secrets 不完整时 `assembleRelease` 失败并提示缺失字段。

## 真机待验

- 配置真实 secrets 后首次 CI 构建的 release APK 安装、升级覆盖（与本地 release 同签名）验证。
