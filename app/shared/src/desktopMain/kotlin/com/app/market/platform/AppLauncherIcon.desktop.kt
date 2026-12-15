package com.app.market.platform

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.app.market.resources.Res
import com.app.market.resources.ic_launcher
import org.jetbrains.compose.resources.painterResource
import top.yukonga.miuix.kmp.squircle.squircleClip

@Composable
internal actual fun AppLauncherIcon(contentDescription: String, modifier: Modifier) {
    Image(
        painter = painterResource(Res.drawable.ic_launcher),
        contentDescription = contentDescription,
        modifier = modifier.squircleClip(24.dp).background(Color.White),
    )
}

internal actual val supportsAboutIconCustomization = false

@Composable
internal actual fun AboutIconPreferences() = Unit
