package com.app.market.ui.component

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp

@Composable
actual fun KyantBackgroundProvider(content: @Composable () -> Unit) = content()

@Composable
actual fun Modifier.kyantBackgroundSource(): Modifier = this

@Composable
actual fun Modifier.kyantBackgroundMaterial(topRadius: Dp, bottomRadius: Dp, tint: Color, segmented: Boolean, fallback: Modifier): Modifier = then(fallback)