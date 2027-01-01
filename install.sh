#!/bin/sh
# 作业统计 MCP · Linux CLI 在线安装/升级脚本
#
# 用法：
#   curl -fsSL https://raw.githubusercontent.com/Espoirlife/homework-android/main/install.sh | sh -s -- --dir /path/to/homework-mcp
#   sh install.sh --dir /path/to/homework-mcp
#
# 脚本只使用 sh、tar、awk/sed/grep、sha256sum（或 shasum/openssl）以及 curl 或 wget。
set -eu
umask 077

REPO="${HOMEWORK_MCP_REPO:-Espoirlife/homework-android}"
DOWNLOAD_BASE="${HOMEWORK_MCP_DOWNLOAD_BASE:-https://github.com/$REPO/releases/download}"
RELEASES_API="${HOMEWORK_MCP_RELEASES_API:-https://api.github.com/repos/$REPO/releases?per_page=30}"
JRE_API="${HOMEWORK_MCP_JRE_API:-https://api.adoptium.net/v3/assets/latest/17/hotspot}"
INSTALL_DIR="${INSTALL_DIR:-${HOMEWORK_MCP_HOME:-$HOME/.local/share/homework-mcp}}"
VERSION="${HOMEWORK_MCP_VERSION:-}"
NO_JRE=0

say() { printf '%s\n' "$*"; }
die() { printf '错误: %s\n' "$*" >&2; exit 1; }

usage() {
    cat <<'EOF'
作业统计 MCP · Linux CLI 在线安装/升级脚本

用法：
  curl -fsSL <本脚本地址> | sh -s -- [选项]
  sh install.sh [选项]

选项：
  --dir DIR          安装目录（默认 $HOME/.local/share/homework-mcp；也可用环境变量 INSTALL_DIR）
  --version VERSION  指定版本，例如 0.3.0（默认查询最新 mcp-linux-v* 发行版）
  --no-jre           找不到 Java 17+ 时不自动下载 Temurin 17 JRE
  -h, --help         显示本帮助

环境变量：
  INSTALL_DIR        安装目录（与 --dir 等价，--dir 优先）
  HOMEWORK_MCP_VERSION  指定版本（与 --version 等价）
  HTTP_PROXY / HTTPS_PROXY  由 curl 或 wget 识别

行为：
  - 首次安装会写入 <dir>/{homework-mcp,lib,...}；随后运行 <dir>/homework-mcp configure 配置 WebDAV。
  - 重复执行即升级：data/（WebDAV 凭据与缓存）会保留，旧程序文件被替换。
  - 校验安装包 SHA-256；不会以 root 身份自动安装系统软件包。
  - 若系统没有 Java 17+，默认把便携 Temurin 17 JRE 下载到 <dir>/runtime/。
EOF
}

while [ "$#" -gt 0 ]; do
    case "$1" in
        --dir)
            [ "$#" -ge 2 ] || die "--dir 需要一个目录参数。"
            INSTALL_DIR="$2"; shift 2 ;;
        --dir=*) INSTALL_DIR="${1#*=}"; shift ;;
        --version)
            [ "$#" -ge 2 ] || die "--version 需要一个版本号参数。"
            VERSION="$2"; shift 2 ;;
        --version=*) VERSION="${1#*=}"; shift ;;
        --no-jre) NO_JRE=1; shift ;;
        -h|--help) usage; exit 0 ;;
        *) die "未知参数: $1（使用 --help 查看用法）" ;;
    esac
done

[ -n "$INSTALL_DIR" ] || die "安装目录不能为空。"
case "$INSTALL_DIR" in
    /*) ;;
    *) INSTALL_DIR="$PWD/$INSTALL_DIR" ;;
esac

# ---- 基础命令与下载工具 ----

if command -v curl >/dev/null 2>&1; then
    HTTP_TOOL=curl
elif command -v wget >/dev/null 2>&1; then
    HTTP_TOOL=wget
else
    die "缺少 curl 或 wget，无法下载安装包。"
fi
command -v tar >/dev/null 2>&1 || die "缺少 tar，无法解压安装包。"
command -v awk >/dev/null 2>&1 || die "缺少 awk。"

download() { # url output-file
    _url="$1"; _out="$2"
    if [ "$HTTP_TOOL" = curl ]; then
        curl -fsSL --retry 3 --retry-delay 1 --connect-timeout 20 --max-time 900 -o "$_out" "$_url"
    else
        wget -q --tries=3 --timeout=30 -O "$_out" "$_url"
    fi
}

download_text() { # url -> stdout
    if [ "$HTTP_TOOL" = curl ]; then
        curl -fsSL --retry 2 --connect-timeout 20 --max-time 60 "$1"
    else
        wget -q --tries=2 --timeout=30 -O - "$1"
    fi
}

sha256_of() {
    if command -v sha256sum >/dev/null 2>&1; then
        sha256sum "$1" | awk '{ print $1 }'
    elif command -v shasum >/dev/null 2>&1; then
        shasum -a 256 "$1" | awk '{ print $1 }'
    elif command -v openssl >/dev/null 2>&1; then
        openssl dgst -sha256 "$1" | awk '{ print $NF }'
    else
        return 1
    fi
}

verify_sha256() { # file expected label
    _actual="$(sha256_of "$1")" || die "缺少 sha256sum、shasum 或 openssl，无法校验下载内容。"
    [ "$_actual" = "$2" ] || die "$3 SHA-256 校验失败（期望 $2，实际 $_actual）。下载可能不完整，请重试。"
}

is_sha256() { # value
    case "$1" in *[!0-9a-f]*|'') return 1 ;; esac
    [ "${#1}" -eq 64 ]
}

# ---- Java 检测 ----

java_major() { # java-executable -> major version on stdout
    [ -x "$1" ] || return 1
    _ver="$("$1" -version 2>&1 | awk -F'"' '/version/ { print $2; exit }')" || return 1
    [ -n "$_ver" ] || return 1
    case "$_ver" in
        1.*) printf '%s\n' "$_ver" | cut -d. -f2 ;;
        *) printf '%s\n' "$_ver" | cut -d. -f1 ;;
    esac
}

java_ok() { # java-executable
    _major="$(java_major "$1" 2>/dev/null)" || return 1
    case "$_major" in ''|*[!0-9]*) return 1 ;; esac
    [ "$_major" -ge 17 ]
}

# ---- 解析版本 ----

if [ -z "$VERSION" ]; then
    say "正在查询最新 Linux CLI 发行版…"
    releases_json="$(download_text "$RELEASES_API")" || die "无法查询 GitHub Releases。请检查网络，或用 --version 指定版本。"
    TAG="$(printf '%s' "$releases_json" | grep -o '"tag_name"[[:space:]]*:[[:space:]]*"mcp-linux-v[^"]*"' | head -n 1 | sed 's/.*"\(mcp-linux-v[^"]*\)"$/\1/')"
    [ -n "$TAG" ] || die "没有找到 Linux CLI 发行版（tag 前缀 mcp-linux-v）。可用 --version 指定版本，或确认仓库已发布。"
    VERSION="${TAG#mcp-linux-v}"
else
    VERSION="${VERSION#mcp-linux-v}"
    VERSION="${VERSION#v}"
    case "$VERSION" in ''|*[!0-9.]*) die "版本号格式应为 0.3.0（当前: $VERSION）。" ;; esac
    TAG="mcp-linux-v$VERSION"
fi
say "目标版本: $VERSION（$TAG）"

ARCHIVE_NAME="homework-mcp-$VERSION-linux-cli.tar.gz"
ARCHIVE_URL="$DOWNLOAD_BASE/$TAG/$ARCHIVE_NAME"
CHECKSUMS_URL="$DOWNLOAD_BASE/$TAG/SHA256SUMS.txt"

# ---- 检查安装目录 ----

PARENT="$(dirname -- "$INSTALL_DIR")"
mkdir -p "$PARENT" 2>/dev/null || die "无法创建安装目录的上级目录：$PARENT"
PARENT="$(CDPATH= cd -- "$PARENT" && pwd -P)"
INSTALL_DIR="$PARENT/$(basename -- "$INSTALL_DIR")"

if [ -e "$INSTALL_DIR" ]; then
    [ -d "$INSTALL_DIR" ] || die "目标路径已存在且不是目录：$INSTALL_DIR"
    if [ -n "$(ls -A "$INSTALL_DIR" 2>/dev/null)" ]; then
        if [ ! -f "$INSTALL_DIR/homework-mcp" ] || [ ! -f "$INSTALL_DIR/lib/homework-mcp.jar" ]; then
            die "目标目录非空且不像 homework-mcp 安装目录，拒绝覆盖：$INSTALL_DIR"
        fi
        EXISTING=1
    else
        EXISTING=0
    fi
else
    EXISTING=0
fi

# ---- 准备暂存目录与退出清理 ----

STAGE="$(mktemp -d "$PARENT/.homework-mcp-install.XXXXXX")" || die "无法在 $PARENT 中创建临时目录。"
BACKUP=""
SWAPPED=0
DATA_MOVED=0
RUNTIME_MOVED=0

cleanup() {
    _rc=$?
    trap - EXIT HUP INT TERM
    set +e
    if [ "$SWAPPED" = 1 ]; then
        # 新目录已就位但后续步骤失败：尽量恢复旧安装。
        if [ -e "$BACKUP" ]; then
            if [ "$DATA_MOVED" = 1 ] && [ -d "$INSTALL_DIR/data" ] && [ ! -e "$BACKUP/data" ]; then
                mv "$INSTALL_DIR/data" "$BACKUP/data"
            fi
            if [ "$RUNTIME_MOVED" = 1 ] && [ -d "$INSTALL_DIR/runtime" ] && [ ! -e "$BACKUP/runtime" ]; then
                mv "$INSTALL_DIR/runtime" "$BACKUP/runtime"
            fi
            rm -rf "$INSTALL_DIR"
            mv "$BACKUP" "$INSTALL_DIR"
        fi
    elif [ -n "$BACKUP" ] && [ -e "$BACKUP" ] && [ ! -e "$INSTALL_DIR" ]; then
        mv "$BACKUP" "$INSTALL_DIR"
    fi
    if [ "$_rc" != 0 ]; then
        printf '安装未完成，已完成的和未完成的改动均已回滚，详情见上方错误信息。\n' >&2
    fi
    [ -n "$STAGE" ] && [ -d "$STAGE" ] && rm -rf "$STAGE"
    exit "$_rc"
}
trap cleanup EXIT
trap 'exit 130' INT
trap 'exit 143' TERM

# ---- 下载并校验安装包 ----

mkdir -p "$STAGE/dl"
ARCHIVE="$STAGE/dl/$ARCHIVE_NAME"
CHECKSUMS="$STAGE/dl/SHA256SUMS.txt"
say "正在下载 $ARCHIVE_NAME …"
download "$ARCHIVE_URL" "$ARCHIVE" || die "下载安装包失败：$ARCHIVE_URL"
download "$CHECKSUMS_URL" "$CHECKSUMS" || die "下载校验文件失败：$CHECKSUMS_URL"

expected="$(awk -v f="$ARCHIVE_NAME" '{ name=$2; sub(/^\*/, "", name); if (name == f) { print $1; exit } }' "$CHECKSUMS")"
is_sha256 "$expected" || die "SHA256SUMS.txt 中没有有效的 $ARCHIVE_NAME 校验值。"
verify_sha256 "$ARCHIVE" "$expected" "$ARCHIVE_NAME"
say "SHA-256 校验通过。"

# ---- 解压到暂存目录 ----

mkdir -p "$STAGE/new"
if tar -tzf "$ARCHIVE" | awk '/^\// || /(^|\/)\.\.(\/|$)/ { bad=1 } END { exit bad ? 0 : 1 }'; then
    die "安装包包含不安全的绝对路径或上级目录，已拒绝解压。"
fi
tar -xzf "$ARCHIVE" -C "$STAGE/new" || die "解压安装包失败。"
NEW="$STAGE/new/homework-mcp"
[ -f "$NEW/homework-mcp" ] && [ -f "$NEW/lib/homework-mcp.jar" ] || die "安装包结构异常：缺少入口脚本或 lib/homework-mcp.jar。"
chmod 755 "$NEW/homework-mcp" 2>/dev/null || chmod u+x "$NEW/homework-mcp"

# ---- 选择 Java 17+，必要时安装便携 JRE ----

JAVA_BIN=""
if java_ok "$INSTALL_DIR/runtime/bin/java"; then
    JAVA_BIN="$INSTALL_DIR/runtime/bin/java"
elif [ -n "${JAVA_HOME:-}" ] && java_ok "$JAVA_HOME/bin/java"; then
    JAVA_BIN="$JAVA_HOME/bin/java"
elif command -v java >/dev/null 2>&1 && java_ok "$(command -v java)"; then
    JAVA_BIN="$(command -v java)"
fi

if [ -z "$JAVA_BIN" ]; then
    if [ "$NO_JRE" = 1 ]; then
        die "未找到 Java 17+。请安装 OpenJDK 17 后重试，或去掉 --no-jre 让安装脚本自动下载便携 Temurin 17 JRE。"
    fi
    case "$(uname -s)" in
        Linux) ;;
        *) die "未找到 Java 17+，且自动下载便携 JRE 仅支持 Linux。请安装 Java 17+ 或使用支持的平台。" ;;
    esac
    case "$(uname -m)" in
        x86_64|amd64) JRE_ARCH=x64 ;;
        aarch64|arm64) JRE_ARCH=aarch64 ;;
        *) die "未找到 Java 17+，且不支持的 CPU 架构 $(uname -m)。请手动安装 OpenJDK 17。" ;;
    esac

    say "未找到 Java 17+，正在查询便携 Temurin 17 JRE（$JRE_ARCH）…"
    jre_json="$(download_text "$JRE_API?architecture=$JRE_ARCH&image_type=jre&os=linux&vendor=eclipse")" || die "无法查询 Adoptium JRE 元数据。请检查网络，或手动安装 OpenJDK 17。"
    jre_link="$(printf '%s' "$jre_json" | grep -o '"link"[[:space:]]*:[[:space:]]*"https[^"]*"' | head -n 1 | sed 's/.*"\(https[^"]*\)"$/\1/')"
    jre_sum="$(printf '%s' "$jre_json" | grep -o '"checksum"[[:space:]]*:[[:space:]]*"[0-9a-f]*"' | head -n 1 | sed 's/.*"\([0-9a-f]*\)"$/\1/')"
    case "$jre_link" in https://*) ;; *) die "Adoptium 返回的 JRE 下载地址无效。请手动安装 OpenJDK 17。" ;; esac
    is_sha256 "$jre_sum" || die "Adoptium 返回的 JRE 校验值无效。请手动安装 OpenJDK 17。"

    say "正在下载 Temurin 17 JRE（约 46 MB）…"
    JRE_ARCHIVE="$STAGE/dl/temurin17-jre.tar.gz"
    download "$jre_link" "$JRE_ARCHIVE" || die "下载 Temurin JRE 失败。请检查网络，或手动安装 OpenJDK 17。"
    verify_sha256 "$JRE_ARCHIVE" "$jre_sum" "Temurin JRE"
    mkdir -p "$STAGE/jre"
    tar -xzf "$JRE_ARCHIVE" -C "$STAGE/jre" --strip-components=1 || die "解压 Temurin JRE 失败（需要支持 --strip-components 的 tar）。"
    [ -x "$STAGE/jre/bin/java" ] || die "Temurin JRE 目录结构异常。请手动安装 OpenJDK 17。"
    mv "$STAGE/jre" "$NEW/runtime"
    JAVA_BIN="$NEW/runtime/bin/java"
    java_ok "$JAVA_BIN" || die "新下载的 Temurin JRE 无法运行。"
    say "便携运行时已准备好（<安装目录>/runtime，不依赖系统 Java）。"
fi

# 入口脚本自检：只运行 --help，不创建 data/、不触碰现有配置。
if ! help_out="$(JAVA_HOME="${JAVA_BIN%/bin/java}" "$NEW/homework-mcp" --help 2>&1)"; then
    die "安装包自检失败（无法启动网关）：$help_out"
fi
case "$help_out" in
    *Usage:*) ;;
    *) die "安装包自检失败（输出异常）：$help_out" ;;
esac

# ---- 替换安装目录，保留 data/ 与既有便携 runtime/ ----

if [ "$EXISTING" = 1 ]; then
    [ -f "$INSTALL_DIR/homework-mcp" ] && [ -f "$INSTALL_DIR/lib/homework-mcp.jar" ] || die "目标目录已变化，请重新运行安装脚本。"
    say "检测到已有安装，将保留 data/ 并升级程序文件。请确保已在 Muse 中停止正在运行的网关。"
    BACKUP="$PARENT/.homework-mcp-backup.XXXXXX"
    BACKUP="$(mktemp -d "$BACKUP")" || die "无法创建备份目录。"
    rmdir "$BACKUP" || true
    mv "$INSTALL_DIR" "$BACKUP" || die "无法备份旧安装目录。"
    if ! mv "$NEW" "$INSTALL_DIR"; then
        mv "$BACKUP" "$INSTALL_DIR" || true
        die "替换程序文件失败，已恢复旧安装。"
    fi
    SWAPPED=1
    if [ -d "$BACKUP/data" ]; then
        mv "$BACKUP/data" "$INSTALL_DIR/data" || die "迁回 data/ 失败，已回滚。"
        DATA_MOVED=1
    fi
    if [ ! -x "$INSTALL_DIR/runtime/bin/java" ] && [ -d "$BACKUP/runtime" ]; then
        # 本次未下载新 JRE 时沿用旧的便携运行时。
        mv "$BACKUP/runtime" "$INSTALL_DIR/runtime" || die "迁回 runtime/ 失败，已回滚。"
        RUNTIME_MOVED=1
    fi
    SWAPPED=0
    rm -rf "$BACKUP" || true
    BACKUP=""
else
    if [ -d "$INSTALL_DIR" ]; then
        rmdir "$INSTALL_DIR" 2>/dev/null || die "目标目录已存在且非空：$INSTALL_DIR"
    fi
    mv "$NEW" "$INSTALL_DIR" || die "安装失败，无法写入 $INSTALL_DIR。"
fi
chmod 755 "$INSTALL_DIR" 2>/dev/null || true
chmod 755 "$INSTALL_DIR/homework-mcp" 2>/dev/null || true

say ""
say "安装完成：homework-mcp $VERSION"
say "安装目录: $INSTALL_DIR"
if [ -x "$INSTALL_DIR/runtime/bin/java" ]; then
    say "Java 运行时: 内置（$INSTALL_DIR/runtime，不依赖系统 Java）"
else
    say "Java 运行时: $JAVA_BIN"
fi
say ""
say "下一步（请在与 Muse 相同的 Linux 用户下运行）："
say "  cd \"$INSTALL_DIR\""
say "  ./homework-mcp pubkey                 # 公钥可公开：粘贴到手机「云电脑加密配置」生成密文"
say "  # 收到手机密文后导入（密码不进对话框，落盘自动加密）："
say "  # ./homework-mcp import --file <密文文件>"
say "  # 或在交互终端直接填写密码：./homework-mcp configure"
say "  ./homework-mcp status"
say ""
say "Muse 自定义 stdio MCP 配置："
say "  command: $INSTALL_DIR/homework-mcp"
say "  args:    [\"serve\"]"
