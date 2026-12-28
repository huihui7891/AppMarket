#!/system/bin/sh
# Android 侧启动器：在私有挂载命名空间内把工程挂入 rootfs，再进入 chroot 编译。
# 不依赖 Operit、MT 管理器或某个 Root 管理器；只要求 Android root + mount/unshare/chroot。
set -eu

TOOLS=$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)
REPO=$(CDPATH= cd -- "$TOOLS/.." && pwd)
OUTER=$(CDPATH= cd -- "$REPO/.." && pwd)
ROOTFS="${APPMARKET_ROOTFS:-}"
KEYSTORE_PATH="${KEYSTORE_PATH:-}"
KEYSTORE_PASS="${KEYSTORE_PASS:-}"
KEY_ALIAS="${KEY_ALIAS:-}"
KEY_PASSWORD="${KEY_PASSWORD:-}"

if [ -z "$ROOTFS" ] || [ ! -x "$ROOTFS/bin/bash" ]; then
    echo "缺少有效 APPMARKET_ROOTFS：请在 tools/配置.conf 配置 ROOTFS。" >&2
    exit 1
fi
case "$ROOTFS" in /*) ;; *) echo 'APPMARKET_ROOTFS 必须是 Android 宿主机上的绝对路径。' >&2; exit 1 ;; esac
case "$ROOTFS" in "$OUTER"|"$OUTER"/*) echo 'ROOTFS 不应放在外层工程目录内部。' >&2; exit 1 ;; esac

channel="${1:-alpha}"
shift 2>/dev/null || true
case "$channel" in
    1|alpha|Alpha) channel='alpha' ;;
    2|rc|RC|Rc) channel='rc' ;;
    3|release|Release) channel='release' ;;
    *) echo "用法: $0 [alpha|rc|release]" >&2; exit 2 ;;
esac

# 工具链路径由配置提供；留空时在 rootfs 中探测常见 Linux 布局。
JAVA_HOST=''
if [ -n "${APPMARKET_JAVA_HOME:-}" ]; then
    case "$APPMARKET_JAVA_HOME" in /*) JAVA_HOST="$ROOTFS$APPMARKET_JAVA_HOME" ;; *) echo 'JAVA_HOME 必须是 rootfs 内的绝对路径。' >&2; exit 1 ;; esac
else
    for candidate in \
        "$ROOTFS/usr/lib/jvm/java-21-openjdk-arm64" \
        "$ROOTFS/usr/lib/jvm/java-21-openjdk" \
        "$ROOTFS/usr/lib/jvm/java-21-openjdk-aarch64" \
        "$ROOTFS/usr/lib/jvm/default-java" \
        "$ROOTFS/opt/java/openjdk"; do
        if [ -x "$candidate/bin/java" ]; then JAVA_HOST="$candidate"; break; fi
    done
    if [ -z "$JAVA_HOST" ]; then
        for candidate in "$ROOTFS"/usr/lib/jvm/*; do
            case "$(basename "$candidate")" in *21*) ;; *) continue ;; esac
            if [ -x "$candidate/bin/java" ]; then JAVA_HOST="$candidate"; break; fi
        done
    fi
fi
if [ -z "$JAVA_HOST" ] || [ ! -x "$JAVA_HOST/bin/java" ]; then
    echo 'rootfs 中未找到可执行的 JDK。请在配置.conf 设置 JAVA_HOME（rootfs 内路径）。' >&2
    exit 1
fi
JAVA_HOME="${JAVA_HOST#"$ROOTFS"}"

SDK_HOST=''
if [ -n "${APPMARKET_ANDROID_SDK_ROOT:-}" ]; then
    case "$APPMARKET_ANDROID_SDK_ROOT" in /*) SDK_HOST="$ROOTFS$APPMARKET_ANDROID_SDK_ROOT" ;; *) echo 'ANDROID_SDK_ROOT 必须是 rootfs 内的绝对路径。' >&2; exit 1 ;; esac
else
    for candidate in "$ROOTFS/opt/android-sdk" "$ROOTFS/usr/lib/android-sdk" "$ROOTFS/root/Android/Sdk"; do
        if [ -d "$candidate/build-tools" ]; then SDK_HOST="$candidate"; break; fi
    done
fi
if [ -z "$SDK_HOST" ] || [ ! -d "$SDK_HOST/build-tools" ]; then
    echo 'rootfs 中未找到 Android SDK/build-tools。请配置 ANDROID_SDK_ROOT。' >&2
    exit 1
fi
ANDROID_SDK_ROOT="${SDK_HOST#"$ROOTFS"}"

# 命令行工具优先使用 latest；旧 SDK 布局则选取一个已安装版本。
CMDLINE_TOOLS_BIN=''
if [ -x "$SDK_HOST/cmdline-tools/latest/bin/sdkmanager" ]; then
    CMDLINE_TOOLS_BIN="$ANDROID_SDK_ROOT/cmdline-tools/latest/bin"
else
    for candidate in "$SDK_HOST"/cmdline-tools/*; do
        if [ -x "$candidate/bin/sdkmanager" ]; then
            CMDLINE_TOOLS_BIN="$ANDROID_SDK_ROOT/cmdline-tools/$(basename "$candidate")/bin"
        fi
    done
fi

# 显式版本优先；否则选取已安装的最高 Build Tools 版本。
BUILD_TOOLS_VERSION="${APPMARKET_BUILD_TOOLS_VERSION:-}"
if [ -z "$BUILD_TOOLS_VERSION" ]; then
    versions=''
    for candidate in "$SDK_HOST"/build-tools/*; do
        [ -d "$candidate" ] || continue
        versions="${versions}$(basename "$candidate")\n"
    done
    if [ -n "$versions" ]; then
        BUILD_TOOLS_VERSION=$(printf '%b' "$versions" | sort -V 2>/dev/null | tail -n 1)
        [ -n "$BUILD_TOOLS_VERSION" ] || BUILD_TOOLS_VERSION=$(printf '%b' "$versions" | sort 2>/dev/null | tail -n 1)
    fi
fi
BUILD_TOOLS_HOST="$SDK_HOST/build-tools/$BUILD_TOOLS_VERSION"
if [ -z "$BUILD_TOOLS_VERSION" ] || [ ! -d "$BUILD_TOOLS_HOST" ]; then
    echo '未找到可用 Android Build Tools；请配置 BUILD_TOOLS_VERSION。' >&2
    exit 1
fi

# aapt2 默认使用所选 Build Tools 自带版本；特殊 wrapper 由使用者在配置文件中指定。
AAPT2_PATH="${APPMARKET_AAPT2_PATH:-}"
if [ -z "$AAPT2_PATH" ] && [ -x "$BUILD_TOOLS_HOST/aapt2" ]; then
    AAPT2_PATH="$ANDROID_SDK_ROOT/build-tools/$BUILD_TOOLS_VERSION/aapt2"
fi
if [ -n "$AAPT2_PATH" ]; then
    case "$AAPT2_PATH" in /*) [ -x "$ROOTFS$AAPT2_PATH" ] || { echo "aapt2 不可执行：$AAPT2_PATH" >&2; exit 1; } ;; *) echo 'AAPT2_PATH 必须是 rootfs 内的绝对路径。' >&2; exit 1 ;; esac
else
    echo '未找到可执行 aapt2，请检查 Build Tools，或在配置.conf 中填写 AAPT2_PATH。' >&2
    exit 1
fi
[ -x "$BUILD_TOOLS_HOST/apksigner" ] || { echo '所选 Build Tools 缺少 apksigner。' >&2; exit 1; }

PYTHON_BIN="${APPMARKET_PYTHON_BIN:-python3}"
WORKSPACE="${APPMARKET_WORKSPACE:-/var/tmp/appmarket-build}"
GRADLE_USER_HOME="${APPMARKET_GRADLE_USER_HOME:-$WORKSPACE/gradle-home}"
case "$WORKSPACE" in /*) ;; *) echo 'WORKSPACE 必须是 rootfs 内的绝对路径。' >&2; exit 1 ;; esac
case "$GRADLE_USER_HOME" in /*) ;; *) echo 'GRADLE_USER_HOME 必须是 rootfs 内的绝对路径。' >&2; exit 1 ;; esac

# 隔离挂载变更；外层编译入口也会 unshare，这里重复设为 private 只影响当前命名空间。
mount -o rprivate none /
mkdir -p "$ROOTFS/mnt/appmarket" "$ROOTFS/dev" "$ROOTFS/proc" \
    "$ROOTFS$WORKSPACE" "$ROOTFS$GRADLE_USER_HOME"
mount --bind "$OUTER" "$ROOTFS/mnt/appmarket"
mount --bind /dev "$ROOTFS/dev"
mount -t proc proc "$ROOTFS/proc"

REPO_NAME=$(basename -- "$REPO")
MOUNT_REPO="/mnt/appmarket/$REPO_NAME"
ENV_BIN='/usr/bin/env'
[ -x "$ROOTFS$ENV_BIN" ] || ENV_BIN='/bin/env'

# 轻量预检，提前给出 JDK 版本/Python 缺失提示。
JAVA_CHECK=$(chroot "$ROOTFS" "$ENV_BIN" -i "JAVA_HOME=$JAVA_HOME" "$JAVA_HOME/bin/java" -version 2>&1) || {
    echo "无法在 rootfs 中启动 Java：$JAVA_HOME" >&2
    printf '%s\n' "$JAVA_CHECK" >&2
    exit 1
}
printf '%s\n' "$JAVA_CHECK" | grep -q 'version "21' || {
    echo '当前构建要求 JDK 21，请调整 JAVA_HOME。' >&2
    printf '%s\n' "$JAVA_CHECK" >&2
    exit 1
}
chroot "$ROOTFS" "$ENV_BIN" -i "PATH=/usr/local/bin:/usr/bin:/bin" /bin/bash -c 'command -v "$1" >/dev/null 2>&1' appmarket-python-check "$PYTHON_BIN" || {
    echo "rootfs 中找不到 Python：$PYTHON_BIN" >&2
    exit 1
}

PATH_IN_ROOTFS="$JAVA_HOME/bin"
[ -n "$CMDLINE_TOOLS_BIN" ] && PATH_IN_ROOTFS="$PATH_IN_ROOTFS:$CMDLINE_TOOLS_BIN"
PATH_IN_ROOTFS="$PATH_IN_ROOTFS:$ANDROID_SDK_ROOT/platform-tools:$ANDROID_SDK_ROOT/build-tools/$BUILD_TOOLS_VERSION:/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin"
if [ -n "$AAPT2_PATH" ]; then PATH_IN_ROOTFS="$(dirname "$AAPT2_PATH"):$PATH_IN_ROOTFS"; fi

exec chroot "$ROOTFS" "$ENV_BIN" -i \
    "PATH=$PATH_IN_ROOTFS" \
    HOME=/root LANG=C.UTF-8 \
    "JAVA_HOME=$JAVA_HOME" \
    ANDROID_HOME="$ANDROID_SDK_ROOT" \
    ANDROID_SDK_ROOT="$ANDROID_SDK_ROOT" \
    "APPMARKET_PYTHON_BIN=$PYTHON_BIN" \
    "APPMARKET_WORKSPACE=$WORKSPACE" \
    "APPMARKET_GRADLE_USER_HOME=$GRADLE_USER_HOME" \
    "APPMARKET_AAPT2_PATH=$AAPT2_PATH" \
    "APPMARKET_PERF_STATS=${APPMARKET_PERF_STATS:-0}" \
    "APPMARKET_PERF_DIR=/mnt/appmarket/_build/performance" \
    "APPMARKET_REPO_DIR=$MOUNT_REPO" \
    "KEYSTORE_PATH=$KEYSTORE_PATH" \
    "KEYSTORE_PASS=$KEYSTORE_PASS" \
    "KEY_ALIAS=$KEY_ALIAS" \
    "KEY_PASSWORD=$KEY_PASSWORD" \
    /bin/bash -c 'cd "$APPMARKET_REPO_DIR" && exec "$APPMARKET_PYTHON_BIN" ./tools/run-build.py "$@"' \
    appmarket-build "$channel" "$@"
