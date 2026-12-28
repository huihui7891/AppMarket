# AppMarket 手机端编译说明

本文档介绍 AppMarket 的手机端编译方式、环境准备、配置方法和产物位置。请根据自己的使用场景选择对应方案。

## 1. 编译入口

项目使用 `tools/编译.sh` 作为统一的手机端编译入口，通过 `tools/配置.conf` 配置 rootfs 和签名信息。

该入口不依赖 Operit、MT 管理器或特定 Root 管理器。它只要求 Android Root shell 和使用者自行准备的 Linux chroot rootfs。Operit、MT 管理器等只是启动脚本的可选方式。

## 2. 编译流程

```text
Android Root shell
  └── tools/编译.sh
       ├── 读取 tools/配置.conf
       ├── 检查 Root、rootfs 和宿主命令
       ├── 选择 Alpha / RC / Release
       └── 后台 Worker、进度通知和任务状态
            └── tools/appmarket-build.sh
                 ├── 创建独立 mount namespace
                 ├── 挂载工程目录、/dev、/proc
                 └── chroot 进入 Linux rootfs
                      └── tools/run-build.py
                           ├── 创建临时源码副本
                           └── tools/build-channel.py
                                ├── 计算目标版本号
                                ├── 执行 Gradle assembleRelease
                                ├── 检查 APK 元数据和 ZIP 完整性
                                ├── 验证 APK 签名
                                └── 发布 APK、更新成功计数
```

构建会在 Linux rootfs 内的临时工作区执行。版本号修改发生在临时源码副本中，不会直接改动用户工作树中的 `ProjectConfig.kt`。

## 3. 环境要求

### Android 运行端

- Android 设备，具有可用的 Root 权限。
- 可从 Root shell 执行脚本。
- 需要以下命令：`unshare`、`setsid`、`mount`、`chroot`。
- rootfs 所在位置必须能从 Android 宿主侧访问。
- 系统通知依赖 `cmd notification`。若设备不支持或通知权限受限，编译仍可执行，可查看日志确认结果。

可以使用 MT 管理器、Operit 或其他 Root shell 启动脚本；这些应用不是脚本依赖。

### Linux chroot rootfs

rootfs 由使用者自行准备，脚本不会自动下载或安装 Linux 发行版及编译依赖。rootfs 内至少需要：

- `/bin/bash`
- JDK 21
- Android SDK 和 Android Build Tools，包含 `aapt2`、`apksigner`
- Python 3.8 或更新版本
- Gradle 构建所需的系统库和依赖

请确保 rootfs 与设备 CPU 架构兼容，并且其中的程序可以在当前 Android 内核环境下运行。

**注意：`ROOTFS` 是 Android 宿主机看到的路径；`JAVA_HOME`、`ANDROID_SDK_ROOT`、`AAPT2_PATH` 等工具路径是 chroot 内部的 Linux 路径。两类路径不要混淆。**

## 4. 配置通用编译环境

编辑：

```text
tools/配置.conf
```

最少需要填写 `ROOTFS`，并确保 rootfs 内已经安装好所需工具链。其他工具路径支持自动探测；如果自动探测不到，再手动填写。

示例：

```ini
# Android 宿主机上的 rootfs 绝对路径
ROOTFS=/data/local/linux/rootfs

# 以下均为 rootfs 内部路径；留空时尝试自动探测
JAVA_HOME=/usr/lib/jvm/java-21-openjdk-arm64
ANDROID_SDK_ROOT=/opt/android-sdk
BUILD_TOOLS_VERSION=
AAPT2_PATH=
PYTHON_BIN=python3

# rootfs 内的临时源码目录和 Gradle 缓存目录
WORKSPACE=/var/tmp/appmarket-build
GRADLE_USER_HOME=

# 只影响通知栏进度估算，不影响 Gradle 实际构建
TASK_TOTAL=146

# 可选 Gradle 任务性能报告；设为 1 后保存至外层 _build/performance/
PERF_STATS=0

# Release 签名配置，四项必须完整
KEYSTORE_PATH=
KEYSTORE_PASS=
KEY_ALIAS=
KEY_PASSWORD=
```

### 配置项说明

| 配置项 | 含义 | 说明 |
|---|---|---|
| `ROOTFS` | Android 宿主机上的 rootfs 路径 | 必填；也可用 `APPMARKET_ROOTFS` 覆盖 |
| `JAVA_HOME` | rootfs 内的 JDK 路径 | 要求 JDK 21；留空时探测常见目录 |
| `ANDROID_SDK_ROOT` | rootfs 内的 Android SDK 路径 | 留空时探测常见 SDK 目录 |
| `BUILD_TOOLS_VERSION` | Android Build Tools 版本 | 留空时选择已安装的最高版本 |
| `AAPT2_PATH` | 自定义 aapt2 或 wrapper 路径 | 留空时使用所选 Build Tools 自带的 aapt2 |
| `PYTHON_BIN` | Python 3 命令或绝对路径 | 默认 `python3` |
| `WORKSPACE` | rootfs 内的临时源码工作区 | 默认 `/var/tmp/appmarket-build` |
| `GRADLE_USER_HOME` | rootfs 内的 Gradle 缓存目录 | 留空时使用 `$WORKSPACE/gradle-home` |
| `TASK_TOTAL` | 首次进度估算分母 | 默认 `146`；成功构建后会用实际 Task 数校准 |
| `PERF_STATS` | Gradle 任务性能报告 | 默认 `0`；设为 `1` 后将报告保存在外层 `_build/performance/`，并在构建日志记录路径 |
| `KEYSTORE_PATH` | Android 宿主机上的签名密钥库路径 | 必须是绝对路径，且位于外层工程目录内 |
| `KEYSTORE_PASS` | 密钥库密码 | 不要提交到公开仓库 |
| `KEY_ALIAS` | 密钥别名 | 不要提交到公开仓库 |
| `KEY_PASSWORD` | 私钥密码 | 不要提交到公开仓库 |

如果工具链使用非标准目录，可以在配置文件中显式填写路径。工具路径必须是 rootfs 内部路径，例如 `/opt/android-sdk`，不能填写 Android 宿主机上的 `/data/...` 路径。

也支持通过 `APPMARKET_*` 环境变量临时覆盖对应配置。签名项优先级为 `APPMARKET_*` 环境变量、旧式环境变量、配置文件。具体变量名见 `tools/编译.sh` 和 `tools/AGENTS.md`。

## 5. Release 签名材料

Release 构建需要完整的签名配置：

- `KEYSTORE_PATH`
- `KEYSTORE_PASS`
- `KEY_ALIAS`
- `KEY_PASSWORD`

密钥库文件必须放在外层工程目录内，以便脚本通过 bind mount 将其提供给 chroot。不要把密钥库放进 Git 仓库，也不要把真实密码写进公开提交。

上传或提交代码前，请确认：

1. `tools/配置.conf` 中的四项签名配置已经清空。
2. `.jks`、`.keystore`、`.p12`、`.pfx` 等密钥文件没有被 Git 跟踪。
3. 没有把签名密码写入日志、脚本或公开文档。

如果密码或密钥曾经进入公开提交历史，应按泄露处理并更换签名材料。

## 6. 启动编译

在 Root shell 中执行：

```sh
sh /实际路径/AppMarket-main/tools/编译.sh
```

脚本会显示当前版本和下一个 Alpha / RC 序号，然后选择：

```text
1) Alpha
2) RC
3) Release
```

输入对应数字即可。前台脚本会启动后台 Worker 并返回，后续可以通过通知栏查看进度。

也可以使用 MT 管理器或 Operit 的 Root 执行能力启动上述命令，但不要把某个应用的私有目录写入通用配置。

## 7. 编译结果和运行状态

以下目录均位于外层工程目录：

| 内容 | 位置 |
|---|---|
| APK 归档 | `outputs/<版本号>/` |
| 编译日志 | `_build/<channel>-<时间戳>.log` |
| 构建历史 | `_build/build-history.tsv` |
| Worker 状态 | `_build/runtime/current-task` |
| Worker 心跳 | `_build/runtime/heartbeat` |
| Alpha 成功计数 | `_build/alpha-state/state.json` |
| RC 成功计数 | `_build/alpha-state/rc-state.json` |

通知栏百分比是根据 Gradle Task 行和构建阶段标记估算的，不是 Gradle 提供的真实完成百分比。最终是否成功，应以构建退出码、APK 元数据、ZIP 完整性和签名验证结果为准。

只有构建及产物验证全部通过后，脚本才会发布 APK 并更新 Alpha / RC 成功计数。失败构建不会推进成功计数。

## 8. 并发、超时和异常恢复

- Android 侧 Worker 使用锁，避免同一套通用入口重复启动构建。
- Linux 侧构建脚本也有构建锁，避免不同入口同时修改临时构建副本或计数文件。
- 超时或收到中断信号时，脚本会尝试终止独立构建进程组。
- Worker 状态和心跳用于判断任务是否仍在更新。
- 如果设备被强制重启、进程被系统直接杀死或收到 `SIGKILL`，脚本可能来不及写入最终状态。
- 遇到残留锁时，先检查是否仍有构建进程运行。确认没有活动构建后，才手动清理对应锁目录；不要看到锁目录就直接删除。

## 9. 常见问题

### 提示找不到 Linux rootfs

检查 `tools/配置.conf` 中的 `ROOTFS` 是否填写为 Android 宿主机上的绝对路径，并确认该目录下存在可执行的 `bin/bash`。也可以通过 `APPMARKET_ROOTFS` 临时指定。

### 提示缺少 `unshare`、`setsid`、`mount` 或 `chroot`

这是 Android Root 运行端的依赖。检查当前 Root 环境是否提供这些命令，以及执行脚本的 shell 是否能找到它们。

### 提示找不到 JDK 21

确认 rootfs 内安装的是 JDK 21，并将 `JAVA_HOME` 设置为 rootfs 内的 JDK 根目录，例如 `/usr/lib/jvm/java-21-openjdk-arm64`。不要填写 Android 宿主机路径。

### 提示找不到 Android SDK 或 Build Tools

确认 `ANDROID_SDK_ROOT` 指向 rootfs 内包含 `build-tools/` 的 SDK 根目录，并确认对应版本目录内有 `aapt2` 和 `apksigner`。必要时显式填写 `BUILD_TOOLS_VERSION`。

### 提示签名配置不完整

检查密钥库文件是否存在、是否位于外层工程目录内，并确认四项签名配置都已填写。Release 签名配置不要提交到公开仓库。

### 通知栏没有进度

通知依赖 Android 系统的 `cmd notification` 和系统通知权限。通知不可用时，先查看 `_build/` 下的日志、`runtime/current-task` 和 `runtime/heartbeat` 判断构建状态。

### 构建失败

先查看最新的 `_build/*.log`。如果 Gradle 已成功但产物验证失败，重点检查 `output-metadata.json`、APK 文件、`apksigner` 和签名配置.

---

如需调整通用编译环境，请优先修改 `tools/配置.conf`，不要为了适配某一台设备而在通用脚本中写死个人路径。