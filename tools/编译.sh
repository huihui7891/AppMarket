#!/system/bin/sh
# AppMarket 通用手机端一键编译入口。
# 运行端要求 Android + root；Linux 编译工具链由使用者提供的 rootfs 提供。
# Operit/MT 管理器只是可选启动方式，不是脚本运行依赖。
set -eu

TOOLS=$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)
REPO=$(CDPATH= cd -- "$TOOLS/.." && pwd)
OUTER=$(CDPATH= cd -- "$REPO/.." && pwd)
SELF="$TOOLS/编译.sh"
BUILDER="$TOOLS/appmarket-build.sh"
CFG="$REPO/buildSrc/src/main/kotlin/ProjectConfig.kt"
OUT="$OUTER/outputs"
BUILD_DIR="$OUTER/_build"
RUNTIME="$BUILD_DIR/runtime"
CONF="$TOOLS/配置.conf"

# 耗时格式化：秒 -> 45s / 1m23s
fmt_duration() {
    d="$1"
    case "$d" in
        ''|*[!0-9]*) printf '?'; return 0 ;;
    esac
    if [ "$d" -ge 60 ]; then
        printf '%dm%02ds' "$((d / 60))" "$((d % 60))"
    else
        printf '%ds' "$d"
    fi
}

# ---------- Android 通知 ----------
NOTIFY_TAG='appmarket_build'
esc() { printf '%s' "$1" | sed "s/'/'\\\\''/g"; }

notify() {
    pct="$1"; label="$2"
    command -v cmd >/dev/null 2>&1 || return 0
    if [ "$pct" -ge 0 ]; then msg="${pct}% · $label"; else msg="$label"; fi
    full="cmd notification post -t 'AppMarket 编译' '$NOTIFY_TAG' '$(esc "$msg")'"
    if [ "$(id -u)" = 0 ] && command -v su >/dev/null 2>&1; then
        su -lp 2000 -c "$full" >/dev/null 2>&1 || su -c "$full" >/dev/null 2>&1 || true
    else
        sh -c "$full" >/dev/null 2>&1 || true
    fi
    return 0
}

# ---------- 安全读取 KEY=VALUE 配置，不执行配置文件 ----------
conf_get() {
    [ -f "$CONF" ] || return 0
    # 值原样保留（密码允许包含 #、空格）；配置文件不要写行尾注释。
    sed -n "s/^[[:space:]]*$1[[:space:]]*=[[:space:]]*//p" "$CONF" | head -n 1 | tr -d '\r'
}

load_config() {
    CONF_ROOTFS=$(conf_get ROOTFS)
    CONF_JAVA_HOME=$(conf_get JAVA_HOME)
    CONF_ANDROID_SDK=$(conf_get ANDROID_SDK_ROOT)
    CONF_BUILD_TOOLS=$(conf_get BUILD_TOOLS_VERSION)
    CONF_AAPT2=$(conf_get AAPT2_PATH)
    CONF_PYTHON=$(conf_get PYTHON_BIN)
    CONF_WORKSPACE=$(conf_get WORKSPACE)
    CONF_GRADLE_HOME=$(conf_get GRADLE_USER_HOME)
    CONF_TASK_TOTAL=$(conf_get TASK_TOTAL)
    CONF_PERF_STATS=$(conf_get PERF_STATS)
    CONF_KEYSTORE=$(conf_get KEYSTORE_PATH)
    CONF_KS_PASS=$(conf_get KEYSTORE_PASS)
    CONF_ALIAS=$(conf_get KEY_ALIAS)
    CONF_KEY_PASS=$(conf_get KEY_PASSWORD)

    APPMARKET_ROOTFS="${APPMARKET_ROOTFS:-$CONF_ROOTFS}"
    APPMARKET_JAVA_HOME="${APPMARKET_JAVA_HOME:-$CONF_JAVA_HOME}"
    APPMARKET_ANDROID_SDK_ROOT="${APPMARKET_ANDROID_SDK_ROOT:-$CONF_ANDROID_SDK}"
    APPMARKET_BUILD_TOOLS_VERSION="${APPMARKET_BUILD_TOOLS_VERSION:-$CONF_BUILD_TOOLS}"
    APPMARKET_AAPT2_PATH="${APPMARKET_AAPT2_PATH:-$CONF_AAPT2}"
    APPMARKET_PYTHON_BIN="${APPMARKET_PYTHON_BIN:-$CONF_PYTHON}"
    APPMARKET_WORKSPACE="${APPMARKET_WORKSPACE:-$CONF_WORKSPACE}"
    APPMARKET_GRADLE_USER_HOME="${APPMARKET_GRADLE_USER_HOME:-$CONF_GRADLE_HOME}"
    APPMARKET_TASK_TOTAL="${APPMARKET_TASK_TOTAL:-$CONF_TASK_TOTAL}"
    APPMARKET_PERF_STATS="${APPMARKET_PERF_STATS:-${CONF_PERF_STATS:-0}}"

    # 兼容旧环境变量名；APPMARKET_* 优先于旧变量，再优先于配置文件。
    host_keystore="${APPMARKET_KEYSTORE_PATH:-${KEYSTORE_PATH:-$CONF_KEYSTORE}}"
    APPMARKET_KEYSTORE_PASS="${APPMARKET_KEYSTORE_PASS:-${KEYSTORE_PASS:-$CONF_KS_PASS}}"
    APPMARKET_KEY_ALIAS="${APPMARKET_KEY_ALIAS:-${KEY_ALIAS:-$CONF_ALIAS}}"
    APPMARKET_KEY_PASSWORD="${APPMARKET_KEY_PASSWORD:-${KEY_PASSWORD:-$CONF_KEY_PASS}}"

    # 工程外层目录被 bind 到 chroot 的 /mnt/appmarket。
    case "$host_keystore" in
        "$OUTER"/*) KEYSTORE_PATH="/mnt/appmarket/${host_keystore#"$OUTER"/}" ;;
        *) KEYSTORE_PATH="$host_keystore" ;;
    esac
    export APPMARKET_ROOTFS APPMARKET_JAVA_HOME APPMARKET_ANDROID_SDK_ROOT
    export APPMARKET_BUILD_TOOLS_VERSION APPMARKET_AAPT2_PATH APPMARKET_PYTHON_BIN
    export APPMARKET_WORKSPACE APPMARKET_GRADLE_USER_HOME APPMARKET_TASK_TOTAL APPMARKET_PERF_STATS
    export KEYSTORE_PATH KEYSTORE_PASS="$APPMARKET_KEYSTORE_PASS"
    export KEY_ALIAS="$APPMARKET_KEY_ALIAS" KEY_PASSWORD="$APPMARKET_KEY_PASSWORD"
    # 仅供宿主侧检查使用。
    CONFIG_KEYSTORE_HOST="$host_keystore"
}

# ---------- 宿主环境检查 ----------
check_env() {
    r="$APPMARKET_ROOTFS"
    if [ -z "$r" ] || [ ! -x "$r/bin/bash" ]; then
        echo "未找到可用 Linux rootfs：${r:-未配置}（需要 rootfs/bin/bash）。" >&2
        echo "请在 tools/配置.conf 填写 ROOTFS，或设置 APPMARKET_ROOTFS。" >&2
        exit 1
    fi
    case "$r" in
        /*) ;;
        *) echo 'ROOTFS 必须填写 Android 宿主机上的绝对路径。' >&2; exit 1 ;;
    esac
    case "$r" in
        "$OUTER"|"$OUTER"/*)
            echo 'ROOTFS 不能放在外层工程目录内部，否则 bind mount 会形成递归挂载风险。' >&2
            exit 1
            ;;
    esac
    for tool in unshare setsid mount chroot; do
        command -v "$tool" >/dev/null 2>&1 || {
            echo "Android/root 环境缺少命令：$tool" >&2
            exit 1
        }
    done
    if [ ! -x "$r/usr/bin/env" ] && [ ! -x "$r/bin/env" ]; then
        echo "rootfs 缺少 env（/usr/bin/env 或 /bin/env）。" >&2
        exit 1
    fi
}

check_keystore() {
    ks="$CONFIG_KEYSTORE_HOST"
    if [ -z "$ks" ] || [ -z "$KEYSTORE_PASS" ] || [ -z "$KEY_ALIAS" ] || [ -z "$KEY_PASSWORD" ]; then
        echo "签名配置不完整：请配置 KEYSTORE_PATH / KEYSTORE_PASS / KEY_ALIAS / KEY_PASSWORD。" >&2
        echo "密钥库和口令不会内置在仓库中。" >&2
        exit 1
    fi
    case "$ks" in
        /*) ;;
        *) echo "KEYSTORE_PATH 必须是绝对路径。" >&2; exit 1 ;;
    esac
    case "$ks" in
        "$OUTER"/*) ;;
        *) echo "KEYSTORE_PATH 必须放在外层工程目录内：$OUTER" >&2; exit 1 ;;
    esac
    if [ ! -f "$ks" ]; then
        echo "未找到 Release 签名密钥：$ks" >&2
        exit 1
    fi
}

atomic_write() {
    aw_path="$1"; aw_value="$2"
    mkdir -p "$(dirname -- "$aw_path")" || return 1
    printf '%s\n' "$aw_value" > "$aw_path.tmp" && mv -f "$aw_path.tmp" "$aw_path"
}

write_status() {
    st="$1"; detail="$2"
    tmp="$RUNTIME/current-task.tmp"
    {
        printf 'channel=%s\n' "$CHANNEL"
        printf 'version=%s\n' "$TARGET_VERSION"
        printf 'status=%s\n' "$st"
        printf 'detail=%s\n' "$detail"
        printf 'worker_pid=%s\n' "$$"
        printf 'updated=%s\n' "$(date +%s)"
        printf 'log=%s\n' "$LOG"
    } > "$tmp" && mv -f "$tmp" "$RUNTIME/current-task"
}

record_history() {
    result="$1"; code="$2"; duration="$3"; tasks_count="$4"
    # TSV 字段来自版本配置/固定路径，拒绝换行，防止破坏历史记录格式。
    printf '%s\t%s\t%s\t%s\t%s\t%s\t%s\n' \
        "$(date '+%Y-%m-%d %H:%M:%S')" "$CHANNEL" "$TARGET_VERSION" \
        "$result" "$code" "$duration" "$tasks_count" >> "$BUILD_DIR/build-history.tsv"
}

# ---------- 后台 Worker ----------
worker() {
    set +e
    CHANNEL="$1"; LOG="$2"; TARGET_VERSION="$3"
    FLAG="$LOG.done"
    TOTAL_FILE="$BUILD_DIR/.task_total"
    LOCK_DIR="$RUNTIME/worker.lock"
    BUILD_PID=0
    FINALIZED=0
    TASKS=0
    START_TS=$(date +%s)
    LAST_HEARTBEAT=0
    HEARTBEAT_INTERVAL=15
    MAX_SECONDS=7200

    mkdir -p "$BUILD_DIR" "$RUNTIME" || exit 1
    cd "$OUTER" || { notify -1 "无法进入工程目录 · $TARGET_VERSION"; exit 1; }
    rm -f "$FLAG"

    # 原子目录锁。PID 存活且命令行匹配当前 Worker 才认定为有效锁。
    if ! mkdir "$LOCK_DIR" 2>/dev/null; then
        old_pid=$(cat "$LOCK_DIR/pid" 2>/dev/null)
        old_alive=0
        case "$old_pid" in
            ''|*[!0-9]*) old_alive=1 ;;
            *)
                if kill -0 "$old_pid" 2>/dev/null; then
                    if [ -r "/proc/$old_pid/cmdline" ]; then
                        old_cmd=$(tr '\000' ' ' < "/proc/$old_pid/cmdline" 2>/dev/null)
                        case "$old_cmd" in *"$SELF"*--worker*) old_alive=1 ;; esac
                    else
                        old_alive=1
                    fi
                fi
                ;;
        esac
        if [ "$old_alive" -eq 1 ]; then
            notify -1 "已有编译任务运行中"
            return 1
        fi
        rm -rf "$LOCK_DIR"
        if ! mkdir "$LOCK_DIR" 2>/dev/null; then
            notify -1 "无法取得编译锁，请检查残留任务"
            return 1
        fi
    fi
    printf '%s\n' "$$" > "$LOCK_DIR/pid"

    terminate_build() {
        tb_pid="$BUILD_PID"
        [ "$tb_pid" -gt 0 ] 2>/dev/null || return 0
        # Build 被 setsid 放入独立进程组；优先终止整个组，失败时退回 PID。
        kill -TERM -- "-$tb_pid" 2>/dev/null || kill -TERM "$tb_pid" 2>/dev/null || true
        tb_i=0
        while [ "$tb_i" -lt 6 ]; do
            kill -0 -- "-$tb_pid" 2>/dev/null || break
            sleep 1
            tb_i=$((tb_i + 1))
        done
        kill -KILL -- "-$tb_pid" 2>/dev/null || kill -KILL "$tb_pid" 2>/dev/null || true
        wait "$tb_pid" 2>/dev/null || true
        BUILD_PID=0
    }

    cleanup_worker() {
        cleanup_rc=$?
        if [ "$FINALIZED" -eq 0 ]; then
            terminate_build
            DUR_TXT=$(fmt_duration "$(( $(date +%s) - START_TS ))")
            notify -1 "编译 Worker 异常退出 · 耗时 $DUR_TXT · $TARGET_VERSION"
            write_status failed "worker-exit-$cleanup_rc · 耗时 $DUR_TXT"
            record_history failed "$cleanup_rc" "$(( $(date +%s) - START_TS ))" "$TASKS"
        fi
        if [ -f "$LOCK_DIR/pid" ] && [ "$(cat "$LOCK_DIR/pid" 2>/dev/null)" = "$$" ]; then
            rm -rf "$LOCK_DIR"
        fi
    }
    signal_worker() {
        sig="$1"
        FINALIZED=1
        terminate_build
        DUR_TXT=$(fmt_duration "$(( $(date +%s) - START_TS ))")
        notify -1 "编译被中断($sig) · 耗时 $DUR_TXT · $TARGET_VERSION"
        write_status interrupted "$sig · 耗时 $DUR_TXT"
        record_history interrupted "$sig" "$(( $(date +%s) - START_TS ))" "$TASKS"
        exit 130
    }
    trap cleanup_worker EXIT
    trap 'signal_worker INT' INT
    trap 'signal_worker TERM' TERM
    trap 'signal_worker HUP' HUP

    # 进度分母：优先使用上一次成功实测值，否则使用配置里的初始估值。
    TASK_TOTAL="${APPMARKET_TASK_TOTAL:-146}"
    [ -s "$TOTAL_FILE" ] && TASK_TOTAL=$(cat "$TOTAL_FILE")
    case "$TASK_TOTAL" in ''|*[!0-9]*) TASK_TOTAL=146 ;; esac
    [ "$TASK_TOTAL" -lt 20 ] && TASK_TOTAL=146

    write_status running "准备编译"
    notify 0 "准备编译 · $TARGET_VERSION"

    # 单独 session/process group，超时或中断时可以清理整个 chroot/Gradle 进程树。
    setsid sh -c '
        unshare -m -- sh "$1" "$2" >"$3" 2>&1
        rc=$?
        printf "%s\n" "$rc" > "$4"
        exit "$rc"
    ' appmarket-build-worker "$BUILDER" "$CHANNEL" "$LOG" "$FLAG" >/dev/null 2>&1 </dev/null &
    BUILD_PID=$!
    LAST_PCT=-1
    PACK_START_TS=0
    PACK_BASE_PCT=88

    scan_log() {
        [ -f "$LOG" ] || return 0
        TASKS=$(grep -c '^> Task ' "$LOG" 2>/dev/null | tr -d '[:space:]')
        [ -n "$TASKS" ] || TASKS=0
        p=1
        grep -q 'Staging source for' "$LOG" 2>/dev/null && p=2
        grep -q 'versionCode' "$LOG" 2>/dev/null && p=4
        if [ "$TASKS" -gt 0 ]; then
            tp=$((TASKS * 88 / TASK_TOTAL))
            [ "$tp" -gt 88 ] && tp=88
            [ "$tp" -gt "$p" ] && p=$tp
        fi
        if grep -q 'validateReleaseSigning' "$LOG" 2>/dev/null; then
            if [ "$PACK_START_TS" -eq 0 ]; then
                PACK_START_TS=$(date +%s)
                PACK_BASE_PCT="$p"
            fi
            elapsed=$(( $(date +%s) - PACK_START_TS ))
            tp=$((PACK_BASE_PCT + elapsed / 5))
            [ "$tp" -gt 96 ] && tp=96
            [ "$tp" -gt "$p" ] && p=$tp
        fi
        grep -q '^APK:' "$LOG" 2>/dev/null && p=97
        if [ "$p" -gt "$LAST_PCT" ]; then
            LAST_PCT="$p"
            DUR_TXT=$(fmt_duration "$(( $(date +%s) - START_TS ))")
            notify "$p" "编译中 · 已用 $DUR_TXT · $TARGET_VERSION"
        fi
    }

    while :; do
        scan_log
        current_time=$(date +%s)
        if [ $((current_time - LAST_HEARTBEAT)) -ge "$HEARTBEAT_INTERVAL" ]; then
            atomic_write "$RUNTIME/heartbeat" "$current_time"
            DUR_TXT=$(fmt_duration "$((current_time - START_TS ))")
            write_status running "编译中 ${LAST_PCT}% · 已用 $DUR_TXT"
            LAST_HEARTBEAT="$current_time"
        fi

        if [ -f "$FLAG" ]; then
            scan_log
            wait "$BUILD_PID" 2>/dev/null
            BUILD_PID=0
            rc=$(cat "$FLAG" 2>/dev/null)
            DURATION=$(( $(date +%s) - START_TS ))
            case "$rc" in
                0)
                    [ "$TASKS" -gt 0 ] && atomic_write "$TOTAL_FILE" "$TASKS"
                    FINALIZED=1
                    DUR_TXT=$(fmt_duration "$DURATION")
                    notify 100 "完成 · 耗时 $DUR_TXT · $TARGET_VERSION"
                    write_status success "耗时 $DUR_TXT · 请查看日志中的 APK 路径"
                    record_history success 0 "$DURATION" "$TASKS"
                    echo "编译完成：$TARGET_VERSION · 耗时 $DUR_TXT" >> "$LOG"
                    return 0
                    ;;
                *)
                    FINALIZED=1
                    DUR_TXT=$(fmt_duration "$DURATION")
                    notify -1 "编译失败(退出码 ${rc:-?}) · 耗时 $DUR_TXT · $TARGET_VERSION"
                    write_status failed "exit-code-${rc:-unknown} · 耗时 $DUR_TXT"
                    record_history failed "${rc:-1}" "$DURATION" "$TASKS"
                    echo "编译失败：$TARGET_VERSION · 退出码 ${rc:-?} · 耗时 $DUR_TXT" >> "$LOG"
                    return 1
                    ;;
            esac
        fi

        # 进程已退出却没有写完成标记，不能无限等待。
        if ! kill -0 "$BUILD_PID" 2>/dev/null; then
            sleep 1
            if [ ! -f "$FLAG" ]; then
                FINALIZED=1
                DUR_TXT=$(fmt_duration "$(( $(date +%s) - START_TS ))")
                notify -1 "构建进程意外终止 · 耗时 $DUR_TXT · $TARGET_VERSION"
                write_status failed "build-process-disappeared · 耗时 $DUR_TXT"
                record_history failed 255 "$(( $(date +%s) - START_TS ))" "$TASKS"
                BUILD_PID=0
                return 1
            fi
        fi

        if [ $((current_time - START_TS)) -gt "$MAX_SECONDS" ]; then
            terminate_build
            FINALIZED=1
            DUR_TXT=$(fmt_duration "$(( $(date +%s) - START_TS ))")
            notify -1 "超时(超过2小时) · 耗时 $DUR_TXT · $TARGET_VERSION"
            write_status timeout "超过2小时 · 耗时 $DUR_TXT"
            record_history timeout 124 "$(( $(date +%s) - START_TS ))" "$TASKS"
            return 124
        fi
        sleep 3
    done
}

case "${1:-}" in
    --worker) worker "${2:-}" "${3:-}" "${4:-}"; exit $? ;;
esac

# ---------- 前台入口 ----------
if [ "$(id -u)" != 0 ]; then
    echo '请以 root 身份运行。MT 管理器、Operit 或其他 root shell 均可。' >&2
    exit 1
fi
[ -f "$BUILDER" ] && [ -f "$CFG" ] && [ -f "$SELF" ] || {
    echo '找不到工程或编译脚本，请检查 tools/ 与工程目录结构。' >&2
    exit 1
}

load_config
check_env
check_keystore

VERSION=$(sed -n 's/.*const val VERSION_NAME[ \t]*=[ \t]*"\([^"]*\)".*/\1/p' "$CFG" | head -n 1)
[ -n "$VERSION" ] || VERSION='未知'
BASE_VERSION=$(printf '%s' "$VERSION" | sed 's/Alpha[0-9][0-9]*$//; s/RC[0-9][0-9]*$//')
mkdir -p "$OUT" "$BUILD_DIR" "$RUNTIME"

count_dirs() {
    count=0
    for item in "$OUT"/*"$1"*; do
        [ -d "$item" ] && count=$((count + 1))
    done
    printf '%s' "$count"
}
ALPHA_N=$(count_dirs Alpha)
RC_N=$(count_dirs RC)

next_of() {
    state_file="$1"; fallback="$2"; n="$fallback"
    if [ -f "$state_file" ]; then
        sbase=$(sed -n 's/.*"base"[ \t]*:[ \t]*"\([^"]*\)".*/\1/p' "$state_file")
        slast=$(sed -n 's/.*"last_success"[ \t]*:[ \t]*\([0-9][0-9]*\).*/\1/p' "$state_file")
        case "$slast" in ''|*[!0-9]*) slast='' ;; esac
        if [ -n "$slast" ] && [ "$sbase" = "$BASE_VERSION" ]; then
            n=$((slast + 1))
        elif [ -n "$sbase" ] && [ -n "$slast" ]; then
            n=1
        fi
    fi
    printf '%s' "$n"
}
ALPHA_NEXT=$(next_of "$BUILD_DIR/alpha-state/state.json" "$((ALPHA_N + 1))")
RC_NEXT=$(next_of "$BUILD_DIR/alpha-state/rc-state.json" "$((RC_N + 1))")

cat <<EOF
 AppMarket 一键编译
 当前版本: $VERSION
 已编译 Alpha: $ALPHA_N 个 (下一个 Alpha$ALPHA_NEXT)
 已编译 RC   : $RC_N 个 (下一个 RC$RC_NEXT)

 请选择要编译的版本:
   1) Alpha   -> ${BASE_VERSION}Alpha$ALPHA_NEXT
   2) RC      -> ${BASE_VERSION}RC$RC_NEXT
   3) Release -> $BASE_VERSION
EOF
printf '输入数字 [1-3]: '
IFS= read -r choice
case "$choice" in
    1|a|alpha|Alpha) CHANNEL='alpha'; TARGET_VERSION="${BASE_VERSION}Alpha$ALPHA_NEXT" ;;
    2|r|rc|RC) CHANNEL='rc'; TARGET_VERSION="${BASE_VERSION}RC$RC_NEXT" ;;
    3|release|Release) CHANNEL='release'; TARGET_VERSION="$BASE_VERSION" ;;
    *) echo '无效选择，已取消。' >&2; exit 2 ;;
esac

LOG="$BUILD_DIR/${CHANNEL}-$(date +%Y%m%d-%H%M%S).log"
nohup setsid sh "$SELF" --worker "$CHANNEL" "$LOG" "$TARGET_VERSION" \
    >/dev/null 2>&1 </dev/null &
WORKER_PID=$!
echo "已提交后台编译：$TARGET_VERSION"
echo "Worker PID: $WORKER_PID"
echo "日志: $LOG"
echo "状态: $RUNTIME/current-task"
echo "通知栏将显示进度与最终结果。"
exit 0