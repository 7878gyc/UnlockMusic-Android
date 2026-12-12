# UM-Android

自用的 Android 音乐解密工具：把 Unlock Music 一类的解密能力搬到手机上，优先保证**本地、可调试、可回退**。

- 产品级规格：[`docs/prd/um-android.md`](docs/prd/um-android.md)
- 实现工单：[`.scratch/um-android/issues/`](.scratch/um-android/issues/)
- 第三方许可：[`NOTICE`](NOTICE)

## 当前进度

| 里程碑 | 状态 |
| --- | --- |
| M1 免密钥 MVP（`.ncm` / `.kgm` / `.kgma` / `.vpr` / `.kge` / 普通 `.kwm`） | 实现中 |
| M2 酷狗 `.kgg`（标准版 + 概念版） | 未开始 |
| M3 酷我至臻 | 未开始 |
| M4 QQ 旧客户端残血 | 未开始 |

标签读写、自动刮削、Lyrico 兼容层不在本仓库当前范围（见 PRD §15）。

## 构建

本项目**不在本机跑 Gradle**（开发机是 aarch64，而 Android 构建工具只有 x86-64）。构建与测试全部交给 GitHub Actions：

- `.github/workflows/ci.yml`：每次 push 到 `main` 跑
  1. `./gradlew testDebugUnitTest`（只跑纯逻辑单测）
  2. `./gradlew assembleDebug`
  3. 上传 `app-debug-apk` 工件

从 Actions 运行页下载 `app-debug-apk` 即可安装。debug 包用 debug 签名，能装、能跑，但不能与 release 包互相覆盖升级。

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

| 格式 | 密钥 | 说明 |
| --- | --- | --- |
| `.ncm` | 文件头内嵌 | 网易云；输出原容器，不转码 |
| `.kgm` / `.kgma` / `.vpr` | 免密钥 | 酷狗旧格式 |
| `.kge` | 免密钥 | 酷狗概念版缓存 |
| `.kwm` | 免密钥 | 酷我普通音质；至臻会报 `E3002`，M3 支持 |

不支持的扩展名在导入时会被跳过并提示数量。

## 已知限制

- 只处理 SAF 选入的文件/目录**第一层**，不递归子目录。
- 输出全部平铺到所选目录，重名自动加 ` (1)`。
- 原加密文件永不修改、不删除。
- 不做转码，输出扩展名按解密后的真实容器决定。
- 音频正确性靠人工用真实样本验证；CI 只覆盖查表、掩码、命名等纯逻辑。

## 许可

本仓库移植了若干 MIT 项目中的解密算法，出处与声明见 [`NOTICE`](NOTICE)。仅供个人已购/已下载音乐的管理使用。
