package com.app.market.domain.model.update

/** 应用自身的最新发布信息，tag 形如 v2.3.4-mt1。 */
data class SelfUpdate(
    val tag: String,
    val apkUrl: String,
    val notes: String,
)