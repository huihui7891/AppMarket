package com.app.market.platform

import android.content.ComponentName
import android.content.Context
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import com.app.market.resources.Res
import com.app.market.resources.about_icon_bag_mint
import com.app.market.resources.about_icon_bag_red
import com.app.market.resources.about_icon_classic
import com.app.market.resources.about_icon_coolmarket
import com.app.market.resources.about_icon_new
import com.app.market.resources.about_icon_launcher_error
import com.app.market.i18n.appStringResource as stringResource
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

internal actual val supportsAboutIconCustomization = true

private const val SELECTION = "selection"
private const val CLASSIC = "classic"
private const val NEW = "new"
private const val COOLMARKET = "coolmarket"
private const val BAG_MINT = "bag_mint"
private const val BAG_RED = "bag_red"

private val aliases = mapOf(
    CLASSIC to "LauncherClassic",
    NEW to "LauncherNew",
    COOLMARKET to "LauncherCoolMarket",
    BAG_MINT to "LauncherBagMint",
    BAG_RED to "LauncherBagRed",
)

private fun Context.aboutIconPrefs() = getSharedPreferences("about_icon", Context.MODE_PRIVATE)
private fun Context.launcherAlias(selection: String) =
    ComponentName(packageName, "com.app.market.${aliases.getValue(selection)}")

private fun SharedPreferences.selection(context: Context): String {
    val saved = getString(SELECTION, CLASSIC)
    if (saved != null && saved in aliases) return saved
    return aliases.keys.firstOrNull {
        context.packageManager.getComponentEnabledSetting(context.launcherAlias(it)) ==
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED
    } ?: CLASSIC
}

private fun Context.switchLauncherIcon(selection: String) {
    val flags = PackageManager.DONT_KILL_APP
    val enabled = launcherAlias(selection)
    val disabled = aliases.keys - selection
    if (Build.VERSION.SDK_INT >= 33) {
        packageManager.setComponentEnabledSettings(
            listOf(PackageManager.ComponentEnabledSetting(enabled, PackageManager.COMPONENT_ENABLED_STATE_ENABLED, flags)) +
                disabled.map { key ->
                    PackageManager.ComponentEnabledSetting(
                        launcherAlias(key),
                        PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                        flags,
                    )
                },
        )
    } else {
        packageManager.setComponentEnabledSetting(enabled, PackageManager.COMPONENT_ENABLED_STATE_ENABLED, flags)
        disabled.forEach { key ->
            packageManager.setComponentEnabledSetting(
                launcherAlias(key),
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                flags,
            )
        }
    }
}

@Composable
private fun rememberAboutIconSelection(prefs: SharedPreferences): String {
    val context = LocalContext.current
    var selection by remember(prefs, context) { mutableStateOf(prefs.selection(context)) }
    DisposableEffect(prefs, context) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == SELECTION) selection = prefs.selection(context)
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        selection = prefs.selection(context)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    return selection
}

@Composable
internal actual fun AppLauncherIcon(contentDescription: String, modifier: Modifier) {
    val context = LocalContext.current
    val prefs = remember(context) { context.aboutIconPrefs() }
    val selection = rememberAboutIconSelection(prefs)
    AboutIconImage(selection, contentDescription, modifier)
}

@Composable
private fun AboutIconImage(selection: String, contentDescription: String?, modifier: Modifier) {
    val context = LocalContext.current
    val bitmap = remember(context, selection) {
        val alias = context.launcherAlias(selection)
        @Suppress("DEPRECATION")
        val iconId = context.packageManager.getActivityInfo(alias, PackageManager.MATCH_DISABLED_COMPONENTS).icon
        val icon = requireNotNull(context.getDrawable(iconId)).toBitmap()
        icon.asImageBitmap()
    }
    Image(bitmap = bitmap, contentDescription = contentDescription, modifier = modifier)
}

@Composable
internal actual fun AboutIconPreferences() {
    val context = LocalContext.current
    val prefs = remember(context) { context.aboutIconPrefs() }
    val selection = rememberAboutIconSelection(prefs)
    val launcherError = stringResource(Res.string.about_icon_launcher_error)
    fun selectPreset(value: String) {
        runCatching { context.switchLauncherIcon(value) }
            .onSuccess { prefs.edit().putString(SELECTION, value).apply() }
            .onFailure { Toast.makeText(context, launcherError, Toast.LENGTH_SHORT).show() }
    }
    Column(Modifier.selectableGroup()) {
        AboutIconOption(stringResource(Res.string.about_icon_classic), CLASSIC, selection) {
            selectPreset(CLASSIC)
        }
        AboutIconOption(stringResource(Res.string.about_icon_new), NEW, selection) {
            selectPreset(NEW)
        }
        AboutIconOption(stringResource(Res.string.about_icon_coolmarket), COOLMARKET, selection) {
            selectPreset(COOLMARKET)
        }
        AboutIconOption(stringResource(Res.string.about_icon_bag_mint), BAG_MINT, selection) {
            selectPreset(BAG_MINT)
        }
        AboutIconOption(stringResource(Res.string.about_icon_bag_red), BAG_RED, selection) {
            selectPreset(BAG_RED)
        }
    }
}

@Composable
private fun AboutIconOption(title: String, value: String, selection: String, onClick: () -> Unit) {
    val selected = value == selection
    val colors = MiuixTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxWidth()
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AboutIconImage(value, contentDescription = null, modifier = Modifier.size(44.dp))
        Text(title, color = if (selected) colors.primary else colors.onSurface)
    }
}
