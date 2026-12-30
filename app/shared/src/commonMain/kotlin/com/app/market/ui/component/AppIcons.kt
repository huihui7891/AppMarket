package com.app.market.ui.component

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Add
import top.yukonga.miuix.kmp.icon.symbol.Back
import top.yukonga.miuix.kmp.icon.symbol.Close1
import top.yukonga.miuix.kmp.icon.symbol.Create
import top.yukonga.miuix.kmp.icon.symbol.Delete
import top.yukonga.miuix.kmp.icon.symbol.Download
import top.yukonga.miuix.kmp.icon.symbol.Favorites
import top.yukonga.miuix.kmp.icon.symbol.GridView
import top.yukonga.miuix.kmp.icon.symbol.Link
import top.yukonga.miuix.kmp.icon.symbol.More
import top.yukonga.miuix.kmp.icon.symbol.Pause
import top.yukonga.miuix.kmp.icon.symbol.Play
import top.yukonga.miuix.kmp.icon.symbol.Recent
import top.yukonga.miuix.kmp.icon.symbol.Search
import top.yukonga.miuix.kmp.icon.symbol.SelectAll
import top.yukonga.miuix.kmp.icon.symbol.Settings
import top.yukonga.miuix.kmp.icon.symbol.Update
import top.yukonga.miuix.kmp.icon.symbol.VolumeOff
import top.yukonga.miuix.kmp.icon.symbol.VolumeUp
import top.yukonga.miuix.kmp.symbol.toImageVector

/**
 * Miuix rc03 起内置图标改为 VariableSymbol，旧的 MiuixIcons.X（ImageVector）已移除。
 * 这里把用到的图标统一转成 ImageVector，供原 imageVector= 调用继续使用。
 */
object AppIcons {
    val Star by lazy { starIcon(false) }
    val StarFilled by lazy { starIcon(true) }

    private fun starIcon(filled: Boolean): ImageVector = ImageVector.Builder(
        name = if (filled) "StarFilled" else "Star",
        defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f,
    ).apply {
        val ink = SolidColor(Color.Black)
        path(
            fill = if (filled) ink else null,
            stroke = ink, strokeLineWidth = 1.8f, strokeLineJoin = StrokeJoin.Round,
        ) {
            moveTo(12f, 2f)
            lineTo(15.1f, 8.3f)
            lineTo(22f, 9.3f)
            lineTo(17f, 14.2f)
            lineTo(18.2f, 21.1f)
            lineTo(12f, 17.8f)
            lineTo(5.8f, 21.1f)
            lineTo(7f, 14.2f)
            lineTo(2f, 9.3f)
            lineTo(8.9f, 8.3f)
            close()
        }
    }.build()

    val Close: ImageVector get() = MiuixIcons.Symbol.Close1.toImageVector()
    val Favorites: ImageVector get() = MiuixIcons.Symbol.Favorites.toImageVector()
    val Recent: ImageVector get() = MiuixIcons.Symbol.Recent.toImageVector()
    val Pause: ImageVector get() = MiuixIcons.Symbol.Pause.toImageVector()
    val Play: ImageVector get() = MiuixIcons.Symbol.Play.toImageVector()
    val VolumeOff: ImageVector get() = MiuixIcons.Symbol.VolumeOff.toImageVector()
    val VolumeUp: ImageVector get() = MiuixIcons.Symbol.VolumeUp.toImageVector()
    val Back: ImageVector get() = MiuixIcons.Symbol.Back.toImageVector()
    val Download: ImageVector get() = MiuixIcons.Symbol.Download.toImageVector()
    val Search: ImageVector get() = MiuixIcons.Symbol.Search.toImageVector()
    val SelectAll: ImageVector get() = MiuixIcons.Symbol.SelectAll.toImageVector()
    val Create: ImageVector get() = MiuixIcons.Symbol.Create.toImageVector()
    val GridView: ImageVector get() = MiuixIcons.Symbol.GridView.toImageVector()
    val Update: ImageVector get() = MiuixIcons.Symbol.Update.toImageVector()
    val Settings: ImageVector get() = MiuixIcons.Symbol.Settings.toImageVector()
    val Add: ImageVector get() = MiuixIcons.Symbol.Add.toImageVector()
    val More: ImageVector get() = MiuixIcons.Symbol.More.toImageVector()
    val Link: ImageVector get() = MiuixIcons.Symbol.Link.toImageVector()
    val Delete: ImageVector get() = MiuixIcons.Symbol.Delete.toImageVector()

    object Basic {
        // rc03 起内置图标改为 VariableSymbol，symbol 转出的 ImageVector 在 10x16 的框里图形占比小。
        // 这两个基础箭头沿用 rc02 的原始矢量数据，保证 viewBox(10x16) 与图形比例和原来一致。
        val ArrowRight: ImageVector get() = _arrowRight ?: ImageVector.Builder("ArrowRight", 10.dp, 16.dp, 10f, 16f).apply {
            path(fill = SolidColor(Color.Black), fillAlpha = 1f, pathFillType = PathFillType.EvenOdd) {
                moveTo(1.65f, 1.469f)
                curveTo(1.929f, 1.19f, 2.381f, 1.19f, 2.66f, 1.469f)
                lineTo(8.721f, 7.53f)
                curveTo(9.0f, 7.809f, 9.0f, 8.261f, 8.721f, 8.54f)
                lineTo(2.66f, 14.601f)
                curveTo(2.381f, 14.88f, 1.929f, 14.88f, 1.65f, 14.601f)
                curveTo(1.371f, 14.322f, 1.371f, 13.87f, 1.65f, 13.591f)
                lineTo(7.205f, 8.035f)
                lineTo(1.65f, 2.479f)
                curveTo(1.371f, 2.2f, 1.371f, 1.748f, 1.65f, 1.469f)
                close()
            }
        }.build().also { _arrowRight = it }

        val ArrowUpDown: ImageVector get() = _arrowUpDown ?: ImageVector.Builder("ArrowUpDown", 10.dp, 16.dp, 10f, 16f).apply {
            path(fill = SolidColor(Color.Black), fillAlpha = 1f, pathFillType = PathFillType.EvenOdd) {
                moveTo(2.397f, 4.7384f)
                lineTo(4.5688f, 2.5665f)
                lineTo(5.0075f, 2.1278f)
                lineTo(5.4266f, 2.5469f)
                lineTo(7.5985f, 4.7187f)
                lineTo(8.531f, 5.6512f)
                curveTo(8.8282f, 5.9485f, 9.3102f, 5.9485f, 9.6075f, 5.6512f)
                curveTo(9.9047f, 5.354f, 9.9047f, 4.872f, 9.6075f, 4.5747f)
                lineTo(8.675f, 3.6423f)
                lineTo(6.5031f, 1.4704f)
                lineTo(5.5706f, 0.5379f)
                curveTo(5.3595f, 0.3267f, 5.0551f, 0.2656f, 4.7899f, 0.3544f)
                curveTo(4.6561f, 0.3855f, 4.5291f, 0.4532f, 4.4248f, 0.5575f)
                lineTo(3.4924f, 1.49f)
                lineTo(1.3205f, 3.6619f)
                lineTo(0.388f, 4.5943f)
                curveTo(0.0907f, 4.8916f, 0.0907f, 5.3736f, 0.388f, 5.6708f)
                curveTo(0.6853f, 5.9681f, 1.1672f, 5.9681f, 1.4645f, 5.6708f)
                lineTo(2.397f, 4.7384f)
                close()
                moveTo(2.397f, 11.257f)
                lineTo(4.5688f, 13.4289f)
                lineTo(5.0075f, 13.8675f)
                lineTo(5.4266f, 13.4485f)
                lineTo(7.5985f, 11.2766f)
                lineTo(8.531f, 10.3441f)
                curveTo(8.8282f, 10.0468f, 9.3102f, 10.0468f, 9.6075f, 10.3441f)
                curveTo(9.9047f, 10.6414f, 9.9047f, 11.1233f, 9.6075f, 11.4206f)
                lineTo(8.675f, 12.3531f)
                lineTo(6.5031f, 14.525f)
                lineTo(5.5706f, 15.4574f)
                curveTo(5.3594f, 15.6686f, 5.0551f, 15.7298f, 4.7899f, 15.6409f)
                curveTo(4.6561f, 15.6098f, 4.5291f, 15.5421f, 4.4248f, 15.4378f)
                lineTo(3.4924f, 14.5053f)
                lineTo(1.3205f, 12.3335f)
                lineTo(0.388f, 11.401f)
                curveTo(0.0907f, 11.1037f, 0.0907f, 10.6217f, 0.388f, 10.3245f)
                curveTo(0.6853f, 10.0272f, 1.1672f, 10.0272f, 1.4645f, 10.3245f)
                lineTo(2.397f, 11.257f)
                close()
            }
        }.build().also { _arrowUpDown = it }

        private var _arrowRight: ImageVector? = null
        private var _arrowUpDown: ImageVector? = null
    }
}