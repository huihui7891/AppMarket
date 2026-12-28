package com.app.market

internal data class AppOobeVisibility(
    val showNavigation: Boolean,
    val showOnboarding: Boolean,
)

internal fun resolveAppOobeVisibility(
    preferencesInitialized: Boolean,
    oobeCompleted: Boolean,
    oobeRequested: Boolean,
): AppOobeVisibility = AppOobeVisibility(
    showNavigation = preferencesInitialized && (oobeCompleted || oobeRequested),
    showOnboarding = preferencesInitialized && (!oobeCompleted || oobeRequested),
)
