# 项目分层与 UI 组件迁移基线

## 当前 Gradle 模块图

```text
:domain
  ↑
:data

:domain ──────────────┐
:data ────────────────┼──> :app:android
:app:shared ─────────┘

:domain ──────────────┐
:data ────────────────┼──> :app:desktop
:app:shared ─────────┘

:app:shared (androidMain) ──> :kyant-backdrop
```

- `domain`：领域模型和仓库契约；当前不依赖其他项目模块。
- `data`：仓库实现、网络/存储和平台安装能力；依赖 `domain`，不依赖 UI。
- `app/shared`：Compose Multiplatform 展示层、ViewModel、导航、UI platform 契约与 Miuix 组件；依赖 `domain`，commonMain 不直接引用 `data`。
- `app/android`、`app/desktop`：平台启动与组合根；分别装配 shared、data 和 domain。
- `kyant-backdrop`：Android 背景材质 adapter，由 `app/shared` 的 androidMain 使用。

这个依赖方向的核心是 `data -> domain <- app/shared`。不要让 domain/data 反向依赖 UI，也不要让 shared 屏幕直接构造 data adapter。现有 Android/Desktop 组合根都显式依赖 data/domain；后续若调整依赖，应检查启动装配和 Koin 图，而不只是改 Gradle 声明。

## UI 现状与遗漏来源

当前 `app/shared` 有 118 个 Kotlin 文件，其中 24 个 screen、43 个顶层 component 文件。Miuix 版本集中在 `gradle/libs.versions.toml` 的 `miuix` 版本项；shared 同时依赖 `miuix-ui`、`miuix-glass`、`miuix-blur`、`miuix-material`、preference/nav/squircle 等 artifact。

顶栏的渲染入口已收敛到 `ui/component/MarketScaffold.kt` 的 `MarketGlassTopAppBar`，内部唯一调用 Miuix OS4 `GlassTopAppBar`。主 tab、普通子页、独立搜索/About 页和可折叠子页均走此入口；无壁纸模式由 Miuix progressive blur 处理，有壁纸模式继续由同一入口按平台背景选择 wallpaper backdrop，并与正文采样层组合。详情页与今日文章仍保留 `CollapsibleContentTopAppBar` 的自定义 expanded-content 测量/位移，以支持任意页面头部；导航、折叠标题、玻璃按钮和顶栏材质本身已经改由同一 Miuix 组件提供。

复合 UI surface 目前已有集中实现：`AppButton.kt`、`BackgroundAwareCard.kt`、`GlassAwareDialog.kt`、`BackgroundMaterials.kt`、`AppSwitchPreference.kt`、`AppArrowPreference.kt`、`AppRadioButtonPreference.kt`、`AppSpinnerPreference.kt`、`AppTextField.kt`、`AppPullToRefresh.kt`、`TabCapsuleMaterial.kt`、`FloatingBottomBar.kt`。输入框调用已统一经 `AppTextField`；安装器页的单选设置行统一经 `AppRadioButtonPreference`；仓库详情页的 OS4 分段标签统一经 `AppSegmentedCapsuleTabs`；分类、今日和更新页的下拉刷新均经 `AppPullToRefresh`，保留各自刷新状态、回调和提示文案。设置行里的 `ArrowPreference` 已统一经 `AppArrowPreference` 调用 Miuix OS4 实现；更新历史清空操作也改用共享玻璃图标按钮。顶栏检查拒绝 screen 直接调用 classic `TopAppBar` / `SmallTopAppBar`，并确认 `GlassTopAppBar` 只有一个 app-level owner；卡片（含已登记的进度卡例外）、弹层/菜单、其他偏好、加载指示器和 navigation rail/bar 等仍需继续按同一 design-system seam 审计迁移。`check-ui-architecture.py` 会列出 screen 直接引入的复合 Miuix 控件，作为分批迁移账本，不代表迁移已完成。

## 目标分层与调用约定

```text
screens / navigation
        ↓ 只表达页面内容与事件
App UI design system（app/shared 内部 seam）
        ↓ 集中主题、材质、滚动、点击状态和 platform fallback
Miuix OS4 / Compose primitives / platform material adapter
```

- screen 层不自行实现第二套顶栏、玻璃按钮材质、按压遮罩或背景采样；这些行为集中到 app-level design system。
- 有对应 OS4 Glass 控件时使用 Miuix 当前 catalog 版本；没有对应 Glass 控件时保留合适的 Miuix 基础控件，不为统一而套无行为的转发 wrapper。
- `Text`、布局、手势等 Compose/Miuix 基础原语可以在 screen 直接使用；复合 surface（top bar、按钮壳、卡片、dialog、菜单、tab/navigation、preference）必须经统一 app-level seam。
- wallpaper 模式的 Kyant 材质是 platform adapter，不能被无背景模式的 Miuix progressive blur 参数替代；两者应由同一上层 surface 策略选择，避免采样包含自身。
- `MarketGlassTopAppBar` 已把主 tab、普通子页、独立搜索/About 和可折叠子页的顶栏材质、模糊路径与按钮上下文收敛为同一 seam；详情/文章自定义布局只负责 expanded-content 几何。输入、安装器单选行、详情页分段标签和三个页面的下拉刷新已有共享 seam，但尚有 scrollable tabs 和 navigation 等直接 screen/navigation 依赖。每类迁移后更新静态检查，完成前不宣称全 UI 已统一。

## 验收守卫

运行：

```sh
python3 tools/check-ui-architecture.py
```

检查 Gradle 项目依赖方向、shared commonMain 对 data 的隔离、Miuix artifact 是否共用 version catalog 的 `miuix` 版本，以及 screen 是否绕过唯一的 OS4 顶栏、输入框、下拉刷新、安装器单选行和详情分段标签 owner。它还记录详情/今日文章使用自定义 expanded-content 布局的 screen；该布局不是另一套顶栏材质实现。
