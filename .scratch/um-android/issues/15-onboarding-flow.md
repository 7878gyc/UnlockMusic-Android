# 15 首次启动引导流程（2026-12-31）

Status: resolved

## 背景

需要为全新安装提供全屏初始化流程：功能介绍 → 用户协议 → 模式选择（Root / 非 Root，附带说明）→ Root 授权检测（兼容 KernelSU、Magisk / 面具、SukiSU）→ 欢迎页 → 主界面。升级与覆盖安装不应弹出引导。

## 实现

### 首次启动判定

- `OnboardingPolicy.shouldShow(onboardingDone, upgraded, hasLegacySettings)`：纯逻辑判定。
  - `onboardingDone == true` 永不展示；`false` 继续展示；
  - 标记为 `null`（从未写入）时：`upgraded`（`firstInstallTime != lastUpdateTime`）或有旧设置项 → 不展示；否则视为全新安装展示。
- `SettingsStore`：新增 `onboardingDone`（可空）、`isUpgradedInstall`、`hasLegacySettings`、`markOnboardingDone()`、`preferredRootMode`、`detectedRootManager`。
- `AppViewModel` 初始化时计算 `showOnboarding`；非引导场景（升级/覆盖）静默写入完成标记。

### Root 授权检测

- `RootKeyReader.detectRoot()`：只执行只读命令（`id`、`command -v`、目录存在性检查、`magisk -v`、`ksud -V`）；先 `su -M -c`，仅当 `-M` 不被支持时回退 `su -c`，避免未授权时重复弹窗。
- `RootManagerClassifier`：SukiSU → KernelSU → Magisk 优先级识别（SukiSU 基于 KernelSU，输出常同时出现）。
- `RootFailureReason.describe()`：把原有失败分类转成面向用户的说明。
- 设置页「Root 状态」改为异步调用 `detectRoot()`，显示管理器类型（如「已授权 · KernelSU」）。

### 引导界面

- `OnboardingScreen`（全屏，`systemBarsPadding`，无底部标签栏）：
  1. 功能介绍：多格式解密、完全本地处理、两种模式；
  2. 用户协议：正文 + 「我已阅读并同意」/「暂不同意，退出应用」；
  3. 模式选择：Root / 非 Root 两张单选卡片（能力与差异说明）；
  4. Root 授权检测：自动检测、重试、失败可降级为非 Root 继续；
  5. 欢迎页：汇总模式与检测结果，「进入应用」完成引导。
- 步骤指示点、上一步按钮与系统返回（`BackHandler`）随页面回退。
- `MainActivity.AppRoot` 在 `showOnboarding` 为 true 时优先渲染引导，完成后再进入主界面。

### 测试

- `OnboardingPolicyTest`：新安装、升级、旧设置、已完成、未完成五种场景。
- `RootManagerClassifierTest`：KernelSU / Magisk / SukiSU（含混排输出）/ 未知 / 大小写。

## 验收

1. GitHub Actions CI 的 `testDebugUnitTest` 与 `assembleDebug` 通过。
2. 新安装卸载重装后进入引导；升级或覆盖安装直接进入主界面。
3. 引导中选择 Root 后进入检测页，授权成功展示管理器类型，失败可重试或降级；非 Root 模式跳过检测直接到欢迎页。

## 真机待验

- KernelSU、Magisk、SukiSU 三种环境下的 `detectRoot()` 识别结果与授权弹窗行为（特别是旧版 Magisk 对 `-M` 的兼容）。
- 引导页在深浅色模式、不同屏幕尺寸与旋转后的布局。
- 覆盖安装（保留数据）不弹出引导，卸载重装弹出引导。
