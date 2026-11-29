# AppMarket

基于 **Kotlin Multiplatform** 的现代化跨平台应用商店，支持 **Android** 与 **Desktop (JVM)**。采用 **miuix** 设计语言，拥有流畅优雅的视觉交互，聚合多家主流应用源。

[![Kotlin](https://img.shields.io/badge/Kotlin-2.4.21-blue.svg?logo=kotlin)](https://kotlinlang.org)
[![Compose Multiplatform](https://img.shields.io/badge/Compose%20Multiplatform-1.12.2-blue?logo=jetpackcompose)](https://github.com/JetBrains/compose-multiplatform)
[![miuix](https://img.shields.io/badge/UI-miuix-FF6900.svg)](https://github.com/compose-miuix-ui/miuix)
[![Platform](https://img.shields.io/badge/Platform-Android%20%7C%20Desktop-green.svg)](https://github.com/YuKongA/AppMarket)
[![Android Min SDK](<https://img.shields.io/badge/Android-8.0%2B%20(API%2026%2B)-brightgreen.svg?logo=android>)](https://android.com)
[![JDK](https://img.shields.io/badge/JDK-21-orange.svg?logo=openjdk)](https://openjdk.org)

---

> [!IMPORTANT]
>
> ### 免责与分发来源声明
>
> 1. **零中转服务器**：本应用是一个**纯客户端工具**，本项目**不设立、不运营、不持有任何用于存储、托管或分发第三方应用安装包的服务器**。
> 2. **数据源直连**：应用内展示的所有应用信息、元数据、图标截图、评论以及 APK 安装包 / 增量差分补丁，**全部直接源自对应应用源**。
> 3. **原包与安全**：客户端不对提供的任何应用进行二次打包、注入或篡改；增量更新（差分补丁）均在用户本地与已安装的原版 APK 完成合成。
> 4. **版权与合规**：所有应用、图标、商标等的版权均归各自原厂商/开发者所有。用户需自行判断应用的合法性，并遵守应用源的服务条款与版权规范。

---

## 目录

- [AppMarket](#appmarket)
  - [目录](#目录)
  - [特性概览](#特性概览)
  - [支持的应用源](#支持的应用源)
  - [安装方式与安装器](#安装方式与安装器)
  - [编译与开发](#编译与开发)
    - [手机端编译参考](#手机端编译参考)
    - [环境要求](#环境要求)
    - [常用命令](#常用命令)
      - [Desktop 端](#desktop-端)
      - [Android 端](#android-端)
  - [运行要求](#运行要求)
  - [开源引用](#开源引用)
  - [免责声明](#免责声明)

---

## 特性概览

- **多源聚合与自由定制**：支持独立为「搜索来源」、「更新来源」以及「今日来源」指定不同的商店源，各取所长。搜索来源与更新来源均支持**多选并发**与**来源优先级**设置：同一包名被多个来源命中时，展示优先级更高来源的结果。
- **多线程分片下载**：大体积安装包按字节范围切分为多段并发下载，支持断点续传、分片独立重试与并行连接数调节（参考 AB Download Manager）。
- **纯客户端增量更新**：内置多套差分算法还原引擎，可用时下载补丁包并于本地合成为完整 APK，节省 70%~90% 流量。
- **全场景安装器支持**：支持系统标准 PackageInstaller、Shizuku / Dhizuku 免 Root 静默安装、Root 极速静默安装以及第三方安装器交接。
- **纯净体验与结果净化**：
  - **去除推广应用**：自动隐藏搜索结果中的广告推广。
  - **过滤快应用**：一键隐藏免安装快应用结果。
  - **过滤预约应用**：过滤尚未上线的预注册应用。
  - **优化应用名称**：智能裁剪应用名称后携带的营销副标题与推广宣传语。
- **历史版本回退**：支持查看并下载历史版本 APK。Google Play 与豌豆荚可在应用详情的更多菜单中打开同款版本选择弹窗；豌豆荚从版本列表选择，支持分页、下载和另存。
- **设备指纹与机型模拟**：内置预设及自定义 `MarketProfile`（机型、Android 版本、SDK、分辨率、区域等），解决特定厂商或生态专属应用不可见问题。
- **系统生态深度优化**：支持小米 HyperOS 超级岛优化、焦点通知优化等。
- **内置代理（mihomo 内核）**：随包内置 arm64 的 `libmihomo.so` 内核，支持 Clash YAML 订阅与 AnyTLS / VLESS / Trojan 分享链接，由内核提供多协议代理能力。代理仅服务本应用自身网络请求，通过本地 mixed-port 转发，不接管整机系统代理。
- **跨平台一致体验**：基于 Compose Multiplatform 打造，同时支持 Android 移动端与桌面端（Windows / macOS / Linux）。

---

## 支持的应用源

下表按当前搜索来源及代码中的来源能力整理。✅ 表示提供对应功能，不代表每个应用均有数据；— 表示未提供独立入口或不支持。

| 应用源 | 标识 | 搜索 / 详情 | 独立更新检查 | 榜单 / 发现 | 今日 | 评论 |
| :--- | :--- | :---: | :---: | :---: | :---: | :---: |
| 小米应用商店 | `xiaomi` | ✅ | ✅ | ✅ | ✅ 金米奖 | ✅ |
| vivo 应用商店 | `vivo` | ✅ | ✅ | — | ✅ 极光奖 | — |
| 豌豆荚 | `wandoujia` | ✅ | — | — | — | — |
| OPPO 软件商店 | `oppo` | ✅ | ✅ | ✅ | ✅ 至美奖 | ✅ |
| 三星应用商店 | `samsung` | ✅ | ✅ | — | — | — |
| 荣耀应用市场 | `honor` | ✅ | ✅ | — | — | — |
| 华为应用市场 | `huawei` | ✅ | ✅ | ✅ | — | — |
| TapTap | `taptap` | ✅ | ✅ | ✅ 游戏榜 | ✅ 推荐流 | — |
| Google Play | `google` | ✅ | ✅ | ✅ | — | — |
| 酷安 | `coolapk` | ✅ | ✅ | — | — | — |
| 好游快爆 | `kuaibao` | ✅ | — | — | ✅ 推荐流 | ✅ |
| 应用汇 | `appchina` | ✅ | ✅ | — | — | ✅ |
| 应用宝 | `tencent` | ✅ | ✅ | — | — | ✅ |
| 7723 游戏盒 | `7723` | ✅ | — | — | — | — |
| F-Droid | `fdroid` | ✅ | ✅ | — | — | — |
| APKPure | `apkpure` | ✅ | — | — | — | — |
| Aptoide | `aptoide` | ✅ | ✅ | — | — | — |
| GitHub | `github` | ✅ Release | ✅ 已关联仓库 | ✅ 榜单 / 发现 | — | — |
| LSPosed 模块仓库 | `lsposed` | ✅ 模块 | ✅ | — | — | — |

- **历史版本**：Google Play、豌豆荚提供版本选择入口；GitHub 和 LSPosed 详情展示仓库发布记录。实际可下载版本取决于来源。
- **更新检查**：豌豆荚、好游快爆、7723 和 APKPure 不提供独立更新来源；部分来源的更新下载路径使用小米来源。
- **GitHub**：搜索与下载依赖仓库 Release 和 APK 附件；榜单 / 发现列表由 Komi 数据提供。GitLab 不作为普通搜索或更新来源展示，保留用于应用自更新等用途。
- **增量更新、地区与筛选**：取决于来源协议、设备和应用，不是每个应用都支持。

---

## 安装方式与安装器

1. **标准安装 (Standard)**：
   - 调用系统原生 `PackageInstaller` 确认界面。
   - 兼容性最佳，无需任何特殊权限，开箱即用。
2. **Shizuku 静默安装 (Shizuku)**：
   - 借助 [Shizuku](https://shizuku.rikka.app/) 服务在免 Root 情况下获取系统级安装权限。
   - 无需手动点击系统安装弹窗，后台静默无感完成更新与安装。
3. **Dhizuku 静默安装 (Dhizuku)**：
   - 借助 [Dhizuku](https://github.com/iamr0s/Dhizuku) 借用设备所有者（DeviceOwner）权限，同样无需 Root。
   - 适合已用 Dhizuku 激活设备所有者、但不想额外常驻 Shizuku 服务的设备。
4. **Root 静默安装 (Root)**：
   - 适用于已获取 Root 权限（KernelSU / Magisk / APatch）的设备。
   - 直接通过底层特权指令高速完成静默安装。
5. **第三方包安装器 (Third-party)**：
   - 支持自定义交接给系统内其他第三方安装器或分发应用处理。

---

## 编译与开发

### 手机端编译参考

在 Android 设备上通过 Root shell + Linux chroot 编译 Alpha / RC / Release 的完整流程（环境准备、配置、签名、产物位置与故障排查）见：[compile.md](compile.md)。

下面是桌面端与公共模块的本地 Gradle 构建命令。

### 环境要求

- **JDK 21** 或更高版本
- **Android SDK**（编译 Android 客户端需要，`compileSdk = 37`, `minSdk = 26`）
- **Gradle**（推荐使用项目自带的 Gradle Wrapper）

### 常用命令

#### Desktop 端

```bash
# 快速编译检查桌面端与公共共享模块
./gradlew :app:shared:compileKotlinDesktop

# 本地直接运行桌面端客户端
./gradlew :app:desktop:run

# 打包当前操作系统格式的桌面安装包（dmg / deb / msi）
./gradlew :app:desktop:packageDistributionForCurrentOS
```

#### Android 端

```bash
# 编译 Android 共享模块
./gradlew :app:shared:compileAndroidMain

# 构建 Android Debug APK
./gradlew :app:android:assembleDebug

# 构建 Android Release APK
./gradlew :app:android:assembleRelease
```

---

## 运行要求

| 平台        | 最低要求                                   | 推荐配置                                     |
| :---------- | :----------------------------------------- | :------------------------------------------- |
| **Android** | Android 8.0 (API 26) 以上                  | Android 10+，已授权 Shizuku 或具备 Root 权限 |
| **Windows** | Windows 10 x64 / ARM64                     | 安装 JRE/JDK 21+                             |
| **macOS**   | macOS 12 Monterey 以上                     | Apple Silicon (M系列) 或 Intel x86_64        |
| **Linux**   | 主流现代发行版（Ubuntu 20.04+、Fedora 等） | 带有 X11 或 Wayland 环境                     |

---

## 开源引用与致谢

- [Compose Multiplatform](https://github.com/JetBrains/compose-multiplatform) - JetBrains 推出的声明式跨平台 UI 框架
- [miuix](https://github.com/compose-miuix-ui/miuix) - 遵循 MIUI / HyperOS 设计风格的 Compose Multiplatform UI 库
- [AndroidLiquidGlass](https://github.com/Kyant0/AndroidLiquidGlass) - Compose 液态玻璃效果实现
- [Ktor](https://github.com/ktorio/ktor) - 现代化异步多平台 HTTP 客户端
- [Koin](https://github.com/InsertKoinIO/koin) - 轻量级依赖注入框架
- [Coil](https://github.com/coil-kt/coil) - Kotlin Multiplatform 异步图片加载库
- [Shizuku](https://github.com/RikkaApps/Shizuku) - Android 系统级 API 免 Root 调用框架
- [Dhizuku](https://github.com/iamr0s/Dhizuku) - 借用设备所有者权限实现免 Root 静默安装（GPL-3.0）
- [mihomo](https://github.com/MetaCubeX/mihomo) - 内置 Clash 内核（GPL-3.0），用于 Clash YAML 订阅解析与多协议代理；随包附带许可证与源码获取方式
- [HiddenApiBypass](https://github.com/LSPosed/AndroidHiddenApiBypass) - Android 非公开 API 限制绕过方案
- [HDiffPatch](https://github.com/sisong/HDiffPatch) - 高性能差分与补丁还原库
- [AB Download Manager](https://github.com/amir1376/ab-download-manager) - 多线程分片下载设计参考（字节范围分片、并发连接与断点续传）
- [HyperNotification](https://github.com/xzakota/HyperNotification) - 小米澎湃焦点通知与超级岛适配支持

---

## 免责声明

1. **用途限制**：本项目仅供技术研究学习及交流使用，严禁用于任何商业用途或非法牟利行为。
2. **商标与版权**：文中提及的 Xiaomi、vivo、OPPO、Honor、Huawei、Samsung、TapTap、豌豆荚等商标及产品名称，其商标权与著作权均归其合法所有者所有。