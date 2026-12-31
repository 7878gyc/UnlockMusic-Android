package com.um.decrypt.core

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OnboardingPolicyTest {

    @Test
    fun `fresh install shows onboarding`() {
        assertTrue(
            OnboardingPolicy.shouldShow(
                onboardingDone = null,
                upgraded = false,
                hasLegacySettings = false,
            ),
        )
    }

    @Test
    fun `upgrade install does not show onboarding`() {
        assertFalse(
            OnboardingPolicy.shouldShow(
                onboardingDone = null,
                upgraded = true,
                hasLegacySettings = false,
            ),
        )
    }

    @Test
    fun `existing legacy settings do not show onboarding`() {
        assertFalse(
            OnboardingPolicy.shouldShow(
                onboardingDone = null,
                upgraded = false,
                hasLegacySettings = true,
            ),
        )
    }

    @Test
    fun `completed onboarding never shows again`() {
        assertFalse(
            OnboardingPolicy.shouldShow(
                onboardingDone = true,
                upgraded = false,
                hasLegacySettings = false,
            ),
        )
    }

    @Test
    fun `unfinished onboarding keeps showing`() {
        assertTrue(
            OnboardingPolicy.shouldShow(
                onboardingDone = false,
                upgraded = true,
                hasLegacySettings = true,
            ),
        )
    }
}
