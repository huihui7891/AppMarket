package com.app.market.platform

import android.content.Context
import android.graphics.BitmapFactory
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.core.tween

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import top.yukonga.miuix.kmp.preference.ArrowPreference
import com.app.market.ui.component.AppSwitchPreference as SwitchPreference
import java.io.File
import com.app.market.i18n.appStringOrNull
import com.app.market.i18n.appStringResource as stringResource
import com.app.market.resources.Res
import com.app.market.resources.startup_image_invalid
import com.app.market.resources.startup_image_pick
import com.app.market.resources.startup_image_read_failed
import com.app.market.resources.startup_image_selected
import com.app.market.resources.startup_image_summary
import com.app.market.resources.startup_image_title
import com.app.market.resources.startup_image_too_large
import com.app.market.resources.startup_image_unselected

private const val PREFS = "startup_image"
private const val IMAGE = "startup_image.bin"

@Composable
actual fun StartupImageSettings() {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences(PREFS, Context.MODE_PRIVATE) }
    var enabled by remember { mutableStateOf(prefs.getBoolean("enabled", false)) }
    var hasImage by remember { mutableStateOf(File(context.filesDir, IMAGE).isFile) }
    var editing by remember { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            val temp = File(context.filesDir, "$IMAGE.tmp")
            val result = runCatching {
                context.contentResolver.openInputStream(uri).use { input ->
                    requireNotNull(input) { appStringOrNull("startup_image_read_failed") ?: "无法读取图片" }
                    temp.outputStream().use { output ->
                        val buffer = ByteArray(8192)
                        var total = 0L
                        while (true) {
                            val count = input.read(buffer)
                            if (count < 0) break
                            total += count
                            require(total <= 20L * 1024 * 1024) { appStringOrNull("startup_image_too_large") ?: "图片不能超过 20 MB" }
                            output.write(buffer, 0, count)
                        }
                    }
                }
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(temp.path, bounds)
                require(bounds.outWidth > 0 && bounds.outHeight > 0) { appStringOrNull("startup_image_invalid") ?: "图片格式无效" }
            }
            result.onSuccess { editing = true }.onFailure {
                temp.delete()
                Toast.makeText(context, it.message ?: appStringOrNull("startup_image_read_failed") ?: "读取图片失败", Toast.LENGTH_LONG).show()
            }
        }
    }
    if (editing) {
        StartupImageEditor(
            source = File(context.filesDir, "$IMAGE.tmp"),
            destination = File(context.filesDir, IMAGE),
            onDismiss = { editing = false; File(context.filesDir, "$IMAGE.tmp").delete() },
            onSaved = { hasImage = true; editing = false; File(context.filesDir, "$IMAGE.tmp").delete(); prefs.edit().putLong("image_revision", System.currentTimeMillis()).apply() },
        )
    }
    Column {
        SwitchPreference(
            title = stringResource(Res.string.startup_image_title),
            summary = stringResource(Res.string.startup_image_summary),
            checked = enabled,
            onCheckedChange = { enabled = it; prefs.edit().putBoolean("enabled", it).apply() },
        )
        // 与 Monet 子项同款展开/收起动画（expandVertically + fadeIn），不再瞬间出现
        AnimatedVisibility(
            visible = enabled,
            enter = expandVertically(tween(200)) + fadeIn(tween(200)),
            exit = shrinkVertically(tween(150)) + fadeOut(tween(150)),
        ) {
            ArrowPreference(
                title = stringResource(Res.string.startup_image_pick),
                summary = if (hasImage) stringResource(Res.string.startup_image_selected)
                else stringResource(Res.string.startup_image_unselected),
                onClick = { picker.launch("image/*") },
            )
        }
    }
}