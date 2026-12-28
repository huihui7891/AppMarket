package com.app.market.ui.component

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.glass.GlassIconButton
import top.yukonga.miuix.kmp.glass.GlassDialogButton
import top.yukonga.miuix.kmp.glass.GlassDialogButtonRole
import top.yukonga.miuix.kmp.glass.GlassTabRowDefaults
import top.yukonga.miuix.kmp.glass.glassPanel
import top.yukonga.miuix.kmp.material.GlassShape
import top.yukonga.miuix.kmp.material.GlassMaterial
import top.yukonga.miuix.kmp.material.GlassColorLayer
import top.yukonga.miuix.kmp.material.GlassColorBlendMode
import top.yukonga.miuix.kmp.material.GlassStyles
import top.yukonga.miuix.kmp.theme.LocalContentColor
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal expect fun rememberOobeShader(): (DrawScope.(Float, Float) -> Unit)?

internal val OobeButtonColor = Color(0xFF30305D)

@Composable
internal fun OobeGlassArrow(modifier: Modifier, onClick: () -> Unit, content: @Composable () -> Unit) {
    GlassIconButton(
        modifier = modifier,
        onClick = onClick,
        size = 70.dp,
        fill = OobeButtonColor,
        material = GlassMaterial(
            blurRadius = 14.dp,
            first = GlassColorLayer(color = OobeButtonColor.copy(alpha = 0.92f), mode = GlassColorBlendMode.SrcOver),
        ),
        stroke = GlassTabRowDefaults.stroke(),
        shadow = null,
        backdrop = LocalPageGlassBackdrop.current,
        style = GlassStyles.BionicMediumRegular,
        content = content,
    )
}

@Composable
internal fun OobeGlassAction(
    text: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
    backdrop: Backdrop? = LocalPageGlassBackdrop.current,
) {
    GlassDialogButton(
        modifier = modifier.widthIn(max = 360.dp).fillMaxWidth().glassPanel(
            backdrop = backdrop,
            shape = GlassShape(28.dp),
            style = GlassStyles.BionicMediumRegular,
            stroke = GlassTabRowDefaults.stroke(),
        ),
        enabled = enabled,
        onClick = onClick,
        role = GlassDialogButtonRole.Normal,
        cornerRadius = 28.dp,
        minHeight = 56.dp,
    ) {
        Text(text = text, style = MiuixTheme.textStyles.button, color = LocalContentColor.current)
    }
}
