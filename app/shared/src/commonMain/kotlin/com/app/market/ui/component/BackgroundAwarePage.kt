package com.app.market.ui.component

import androidx.compose.foundation.background
import androidx.compose.ui.draw.paint
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.Modifier
import com.app.market.ui.theme.LocalOpaqueSurface
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.app.market.ui.theme.LocalAppBackgroundImage
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 背景由应用根层统一绘制，页面不再按各自尺寸重复裁切。 */
@Composable
fun Modifier.backgroundAwarePage(): Modifier = this

@Composable
fun backgroundAwareContainerColor(): Color =
    if (LocalAppBackgroundImage.current != null) Color.Transparent else MiuixTheme.colorScheme.surface