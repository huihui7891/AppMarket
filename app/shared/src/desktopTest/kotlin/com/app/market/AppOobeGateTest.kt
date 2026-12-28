package com.app.market

import kotlin.test.Test
import kotlin.test.assertEquals

class AppOobeGateTest {
    @Test
    fun uninitializedPreferencesKeepBothScreensHidden() {
        assertEquals(
            AppOobeVisibility(showNavigation = false, showOnboarding = false),
            resolveAppOobeVisibility(
                preferencesInitialized = false,
                oobeCompleted = false,
                oobeRequested = false,
            ),
        )
    }

    @Test
    fun firstLaunchShowsOnboardingWithoutComposingNavigation() {
        assertEquals(
            AppOobeVisibility(showNavigation = false, showOnboarding = true),
            resolveAppOobeVisibility(
                preferencesInitialized = true,
                oobeCompleted = false,
                oobeRequested = false,
            ),
        )
    }

    @Test
    fun completedOnboardingShowsNavigation() {
        assertEquals(
            AppOobeVisibility(showNavigation = true, showOnboarding = false),
            resolveAppOobeVisibility(
                preferencesInitialized = true,
                oobeCompleted = true,
                oobeRequested = false,
            ),
        )
    }

    @Test
    fun settingsReentryOverlaysOnboardingWithoutRemovingNavigation() {
        assertEquals(
            AppOobeVisibility(showNavigation = true, showOnboarding = true),
            resolveAppOobeVisibility(
                preferencesInitialized = true,
                oobeCompleted = true,
                oobeRequested = true,
            ),
        )
    }
}
