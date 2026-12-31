package com.um.decrypt.core

const val ONBOARDING_MODE_ROOT = "root"
const val ONBOARDING_MODE_NON_ROOT = "nonroot"

/**
 * 首次启动引导的判定规则（纯逻辑）。
 *
 * 目标：仅全新安装且尚未完成引导时展示；升级 / 覆盖安装不展示。
 * - `onboardingDone == true`：已完成，永不展示；
 * - `onboardingDone == false`：新安装后开始过但没走完，继续展示；
 * - 从未写入过标记：升级/覆盖安装或有旧设置项 → 不展示；否则视为全新安装 → 展示。
 */
object OnboardingPolicy {

    fun shouldShow(onboardingDone: Boolean?, upgraded: Boolean, hasLegacySettings: Boolean): Boolean = when {
        onboardingDone == true -> false
        onboardingDone == false -> true
        upgraded -> false
        hasLegacySettings -> false
        else -> true
    }
}
