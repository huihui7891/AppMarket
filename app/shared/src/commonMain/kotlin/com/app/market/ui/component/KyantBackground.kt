package com.app.market.ui.component

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp

/** Android 使用 Kyant 官方 Backdrop 采样源；其他平台返回原有材质。 */
@Composable
expect fun KyantBackgroundProvider(content: @Composable () -> Unit)

@Composable
expect fun Modifier.kyantBackgroundSource(): Modifier

@Composable
expect fun Modifier.kyantBackgroundMaterial(
    topRadius: Dp,
    bottomRadius: Dp,
    tint: Color,
    segmented: Boolean,
    fallback: Modifier,
): Modifier