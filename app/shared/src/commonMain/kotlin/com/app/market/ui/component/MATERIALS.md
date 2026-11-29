# 背景与无背景材质维护指南

- `BackgroundMaterials.kt`：背景图片模式的弹窗、卡片与胶囊材质；卡片的 Android 绘制实现位于 `KyantBackground.android.kt`，桌面回退在 `KyantBackground.desktop.kt`。
- `NoBackgroundMaterials.kt`：无背景模式的原生弹窗和分段卡片材质。
- `BackgroundPopupVisuals.kt` 与 `PageGlassBackdrop.kt` 保留兼容调用入口、模式分发和采样源，不放具体视觉参数。背景判定是 `LocalAppBackgroundImage.current != null`。
- `GlassTheme.kt` 的 `GlassTokens` 管理共享背景模式数值。独立调整弹窗、卡片和胶囊的光学参数请分别修改背景材质文件。
- 胶囊默认保留投影；更新列表操作按钮指定 `showCapsuleShadow = false`，避免把弹窗投影叠在卡片上，不影响弹窗、底栏与“全部更新”。
- 背景采样必须保持图像源与前景分离；平台不支持时保持原来的 fallback。
- 修改后至少回归：有/无背景、深/浅主题、经典/OS4、按钮和下载进度、弹窗、分段卡片、Android 低版本回退及桌面。
