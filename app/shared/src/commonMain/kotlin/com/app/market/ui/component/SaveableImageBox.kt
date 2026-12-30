package com.app.market.ui.component

import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import com.app.market.i18n.appGetString
import com.app.market.i18n.appStringResource as stringResource
import com.app.market.platform.ImageSaveResult
import com.app.market.platform.ShareResult
import com.app.market.platform.UiPlatform
import com.app.market.resources.Res
import com.app.market.resources.image_save_failed
import com.app.market.resources.image_save_unsupported
import com.app.market.resources.image_saved
import com.app.market.resources.save_image
import com.app.market.resources.share
import com.app.market.resources.share_failed
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

@Composable
internal fun SaveableImageBox(
    url: String,
    fileName: String,
    onClick: () -> Unit = {},
    content: @Composable () -> Unit,
) {
    val platform = koinInject<UiPlatform>()
    val scope = rememberCoroutineScope()
    var showMenu by remember(url) { mutableStateOf(false) }
    var bounds by remember { mutableStateOf(Rect.Zero) }
    Box(
        Modifier.combinedClickable(
            interactionSource = null,
            indication = null,
            onClick = onClick,
            onLongClick = { showMenu = true },
        ).onGloballyPositioned { bounds = it.boundsInWindow() },
    ) {
        content()
        AppGlassDropdownMenu(
            expanded = showMenu,
            onDismissRequest = { showMenu = false },
            anchorBounds = bounds,
            items = listOf(
                stringResource(Res.string.save_image) to {
                    scope.launch {
                        val message = when (platform.saveImageToPictures(url, fileName)) {
                            ImageSaveResult.Saved -> Res.string.image_saved
                            ImageSaveResult.Failed -> Res.string.image_save_failed
                            ImageSaveResult.Unsupported -> Res.string.image_save_unsupported
                        }
                        platform.showToast(appGetString(message))
                    }
                    Unit
                },
                stringResource(Res.string.share) to {
                    scope.launch {
                        if (platform.shareImage(url) != ShareResult.Shared) {
                            platform.showToast(appGetString(Res.string.share_failed))
                        }
                    }
                    Unit
                },
            ),
        )
    }
}
