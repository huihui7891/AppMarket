# AppMarket 手机端一键编译工具

这组脚本用于在 Android 手机上编译 AppMarket：选择 Alpha / RC / Release，后台执行构建，通知栏显示估算进度，结束后发送结果通知。

**它不依赖 Operit、MT 管理器或某个 Root 管理器。** 这些工具只是在 Android 上启动脚本、授予 root 的不同方式。脚本本身要求 Android root shell，以及一套由使用者自行准备的 Linux chroot rootfs。

## 1. 运行结构

```text
Android root shell
  └── tools/编译.sh                 入口、配置读取、版本选择、Worker、通知
       └── unshare + setsid
            └── tools/appmarket-build.sh
                 ├── 私有 mount namespace
                 ├── bind mount 外层工程、/dev、/proc
                 └── chroot ROOTFS
                      └── Python 3 / tools/run-build.py
                           ├── 复制干净源码到 Linux 临时工作区
                           └── tools/build-channel.py
                                ├── 更新临时副本版本号
                                ├── Gradle assembleRelease
                                ├── APK 元数据、ZIP、签名校验
                                └── 发布 APK 和更新成功计数
```

路径从脚本自身位置推导，不绑定某个用户的手机目录、Operit 数据目录或 Linux 子系统安装位置。工程可以整体移动；rootfs 和工具链由用户单独配置。

## 2. Android 侧要求

- Android 系统，具备可用的 root 权限；从 root shell 执行 `tools/编译.sh`。
- Android 侧命令：`unshare`、`setsid`、`mount`、`chroot`。
- 通知依赖系统 `cmd notification`；通知不可用时，编译本身仍可执行，日志仍会写入 `_build/`。
- 推荐在 MT 管理器、Operit 或其他 root shell 中启动。脚本不调用这些应用的专有 API。

## 3. Linux rootfs 侧要求

rootfs 由使用者自行准备，且需要支持当前 Android 设备可执行的 Linux 用户空间。建议放在外层工程目录之外，避免 bind mount 递归。脚本不会下载或安装 rootfs、JDK、Android SDK 或 Python。

必须准备：

- `/bin/bash`
- JDK 21
- Android SDK 与 Android Build Tools（需包含 `aapt2`、`apksigner`）
- Python 3.8 或更新版本
- Gradle 构建所需的其他系统库和依赖

### 工具路径配置

编辑 `tools/配置.conf`。`ROOTFS` 是 Android 侧 rootfs 的绝对路径；其余工具路径是 **rootfs 内部路径**，不是 Android 宿主机路径。

| 配置项 | 作用 | 留空时行为 |
|---|---|---|
| `ROOTFS` | Android 上 rootfs 根目录 | 必填，也可用 `APPMARKET_ROOTFS` 覆盖 |
| `JAVA_HOME` | JDK 21 路径 | 探测常见 `/usr/lib/jvm/` 布局 |
| `ANDROID_SDK_ROOT` | Android SDK 路径 | 探测常见 SDK 安装目录 |
| `BUILD_TOOLS_VERSION` | Build Tools 版本 | 选择已安装的最高版本 |
| `AAPT2_PATH` | 自定义 aapt2 wrapper | 使用所选 Build Tools 自带的 aapt2 |
| `PYTHON_BIN` | Python 3 命令/绝对路径 | `python3` |
| `WORKSPACE` | 临时源码工作区 | `/var/tmp/appmarket-build` |
| `GRADLE_USER_HOME` | Gradle 缓存目录 | `$WORKSPACE/gradle-home` |
| `TASK_TOTAL` | 首次进度估算分母 | `146`；成功后用实际 Task 数校准 |
| `PERF_STATS` | Gradle 任务性能报告 | 默认 `0`；设为 `1` 后保存到外层 `_build/performance/`，并在构建日志记录路径 |

如果自动探测不适合你的 rootfs，在配置文件里明确填写路径即可。例如：

```ini
ROOTFS=/data/local/linux/rootfs
JAVA_HOME=/usr/lib/jvm/java-21-openjdk-arm64
ANDROID_SDK_ROOT=/opt/android-sdk
BUILD_TOOLS_VERSION=35.0.0
AAPT2_PATH=
PYTHON_BIN=python3
WORKSPACE=/var/tmp/appmarket-build
GRADLE_USER_HOME=
TASK_TOTAL=146
```

也支持通过 `APPMARKET_JAVA_HOME`、`APPMARKET_ANDROID_SDK_ROOT`、`APPMARKET_BUILD_TOOLS_VERSION`、`APPMARKET_AAPT2_PATH`、`APPMARKET_PYTHON_BIN`、`APPMARKET_WORKSPACE`、`APPMARKET_GRADLE_USER_HOME` 临时覆盖配置。相关变量的路径仍然指 rootfs 内部路径。

## 4. Release 签名

签名材料不放进仓库。以下四项必须配置完整：

| 配置项 | 含义 |
|---|---|
| `KEYSTORE_PATH` | Android 宿主机上的密钥库绝对路径，必须位于外层工程目录内 |
| `KEYSTORE_PASS` | 密钥库密码 |
| `KEY_ALIAS` | 密钥别名 |
| `KEY_PASSWORD` | 私钥密码 |

密钥路径必须位于仓库父目录（外层工程目录）下，因为脚本把这一层 bind mount 到 rootfs 的 `/mnt/appmarket`。密码通过环境变量传给 Linux 构建过程，不写入临时源码副本或 Gradle `local.properties`。

支持环境变量覆盖：`APPMARKET_KEYSTORE_PATH`、`APPMARKET_KEYSTORE_PASS`、`APPMARKET_KEY_ALIAS`、`APPMARKET_KEY_PASSWORD`。旧变量名 `KEYSTORE_PATH`、`KEYSTORE_PASS`、`KEY_ALIAS`、`KEY_PASSWORD` 仍兼容。

**上传 GitHub 前必须清空配置文件中的签名项**，并确认密钥文件未被 Git 跟踪。若口令或密钥曾经进入公开提交历史，应视为已泄露并轮换。

## 5. 使用方法

1. 将整个工程放在任意 Android 可访问目录中，保持 `tools/` 位于仓库内。
2. 在 `tools/配置.conf` 填写 `ROOTFS`、必要的工具路径和签名信息。
3. 从 root shell 执行：

   ```sh
   sh /实际路径/AppMarket-main/tools/编译.sh
   ```

4. 选择 `1`（Alpha）、`2`（RC）或 `3`（Release）。脚本启动后台 Worker 后返回。
5. 查看通知栏进度；详细日志位于外层工程 `_build/`。

## 6. 构建隔离与产物

- `appmarket-build.sh` 在 mount namespace 中挂载工程、`/dev`、`/proc`，再进入 chroot。
- `run-build.py` 将源码复制到 rootfs 内的临时目录；版本号只修改临时副本，不改用户工作树。
- `build-channel.py` 执行 `:app:android:assembleRelease`，检查 `output-metadata.json` 的版本名/版本号，检查 APK ZIP 完整性，并调用 `apksigner verify` 校验签名。
- 只有全部验证通过才归档 APK、更新 Alpha/RC `last_success` 计数并输出 `APK:` 路径。
- 发布时先在 `outputs/` 同文件系统创建临时目录，再替换同名归档；替换失败时尽量回滚旧产物。

| 内容 | 位置 |
|---|---|
| APK 归档 | 外层工程 `outputs/<版本号>/` |
| 构建日志 | 外层工程 `_build/<channel>-<时间戳>.log` |
| 构建历史 | 外层工程 `_build/build-history.tsv` |
| Worker 状态 | 外层工程 `_build/runtime/current-task` |
| Worker 心跳 | 外层工程 `_build/runtime/heartbeat` |
| Alpha 计数 | 外层工程 `_build/alpha-state/state.json` |
| RC 计数 | 外层工程 `_build/alpha-state/rc-state.json` |

进度百分比根据日志中的 Gradle Task 行和阶段标记估算，不是 Gradle 的真实完成百分比。终态以 Worker 最终状态、构建退出码和 APK 校验结果为准。

## 7. 并发、超时与恢复

- Android 侧 Worker 使用原子目录锁，避免重复启动；异常退出后，下次运行会检查锁内 PID，并尝试识别已经退出的 Worker。
- Linux 侧 `build-channel.py` 另有构建锁，防止不同入口同时修改同一个临时构建副本/计数。带有效 PID 的陈旧锁可识别；无 PID 或无法读取 PID 的锁按“可能仍在运行”处理，避免误删活动锁，需要确认没有构建进程后再手动清理。
- 构建被超时或中断时，Worker 会尝试向独立构建进程组发送 TERM，等待后再发送 KILL。
- 若设备被强制重启或进程被 SIGKILL，通知和历史记录可能来不及写入；下次启动会清理可识别的陈旧 Worker 锁。不要在确认没有构建进程前手动删除锁目录。

## 8. 上传仓库前检查

- `配置.conf` 中四项签名值必须清空。
- 不提交 `*.jks`、`*.keystore`、`*.p12`、`*.pfx`、rootfs、Gradle 缓存、APK 产物或个人环境配置。
- `tools/env.conf` 只作说明，不包含个人路径和密钥。
