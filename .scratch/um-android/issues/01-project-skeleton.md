# 01 项目骨架与构建配置

Status: resolved

## 目标

建立可编译、可安装、可签名的最小 Android 工程，作为 M1 其余工单的基座。

## 范围

- 单 module `app/`，包名 `<pkg>.um`，包结构见 PRD §7（core/keys/decrypt/model/output/ui）。
- Gradle KTS + version catalog；`compileSdk = 36`、`targetSdk = 36`、`minSdk = 26`、JDK 17。
- Compose + Material3；Kotlin 2.x。
- release 签名从 `local.properties` 读取四项（见 PRD 附录 A）；缺配置时 release 构建给出明确报错，不静默用 debug 签名。
- `local.properties.example` 提交入库（不含真实密码）。
- `.gitignore` 已覆盖 `local.properties`、`*.jks`、`samples/`。

## 验收

1. `./gradlew assembleDebug` 成功。
2. `./gradlew assembleRelease` 在填好 `local.properties` 后成功，且 `apksigner verify` 通过。
3. 未填签名配置时 `assembleRelease` 明确失败并提示缺哪个字段。
4. 工程内无硬编码密钥/密码。

## 依赖

无（M1 起点）。

## 备注

用户自行用 `keytool` 生成 keystore 并备份到 Bitwarden；本工单不生成、不接触密码。

## 实现记录（2026-12-31）

- 已合入：Gradle KTS + version catalog、`compileSdk/targetSdk 36`、Compose、`local.properties.example`、缺 release 签名配置时明确报错、`ci.yml`。
- 本地验证：`./gradlew testDebugUnitTest assembleDebug` 通过；release 签名 + `apksigner verify` 需用户自备 keystore 后在真机/本地执行。
