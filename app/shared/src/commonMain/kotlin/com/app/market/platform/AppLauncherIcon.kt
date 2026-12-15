package com.app.market.platform

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

@Composable
internal expect fun AppLauncherIcon(contentDescription: String, modifier: Modifier = Modifier)

internal expect val supportsAboutIconCustomization: Boolean

@Composable
internal expect fun AboutIconPreferences()
