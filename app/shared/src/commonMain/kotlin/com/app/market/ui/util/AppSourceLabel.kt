package com.app.market.ui.util

import androidx.compose.runtime.Composable
import com.app.market.domain.model.market.AppSource
import com.app.market.resources.Res
import com.app.market.resources.source_honor
import com.app.market.resources.source_huawei
import com.app.market.resources.source_oppo
import com.app.market.resources.source_samsung
import com.app.market.resources.source_taptap
import com.app.market.resources.source_vivo
import com.app.market.resources.source_wandoujia
import com.app.market.resources.source_xiaomi
import com.app.market.resources.source_coolapk
import com.app.market.resources.source_kuaibao
import com.app.market.resources.source_appchina
import com.app.market.resources.source_tencent
import com.app.market.resources.source_lenovo
import com.app.market.resources.source_meizu
import com.app.market.resources.source_box4399
import com.app.market.resources.source_box7723
import com.app.market.i18n.appStringResource as stringResource

@Composable
fun appSourceLabel(source: AppSource): String = when (source) {
    AppSource.XIAOMI -> stringResource(Res.string.source_xiaomi)
    AppSource.VIVO -> stringResource(Res.string.source_vivo)
    AppSource.WANDOUJIA -> stringResource(Res.string.source_wandoujia)
    AppSource.OPPO -> stringResource(Res.string.source_oppo)
    AppSource.SAMSUNG -> stringResource(Res.string.source_samsung)
    AppSource.HONOR -> stringResource(Res.string.source_honor)
    AppSource.HUAWEI -> stringResource(Res.string.source_huawei)
    AppSource.TAPTAP -> stringResource(Res.string.source_taptap)
    AppSource.GOOGLE -> "Google Play"
    AppSource.COOLAPK -> stringResource(Res.string.source_coolapk)
    AppSource.KUAIBAO -> stringResource(Res.string.source_kuaibao)
    AppSource.APPCHINA -> stringResource(Res.string.source_appchina)
    AppSource.TENCENT -> stringResource(Res.string.source_tencent)
    AppSource.BOX7723 -> stringResource(Res.string.source_box7723)
    AppSource.IZZYONDROID -> "IzzyOnDroid"
    AppSource.FDROID -> "F-Droid"
    AppSource.LENOVO -> stringResource(Res.string.source_lenovo)
    AppSource.MEIZU -> stringResource(Res.string.source_meizu)
    AppSource.BOX4399 -> stringResource(Res.string.source_box4399)
    AppSource.APKPURE -> "APKPure"
    AppSource.APTOIDE -> "Aptoide"
    AppSource.GITHUB -> "GitHub"
    AppSource.LSPOSED -> "LSPosed"
    AppSource.GITLAB -> "GitLab"
}
