# 作业统计 MCP · Linux CLI（stdio）v0.3.0

轻量、无桌面、无常驻服务的 Linux 网关，直接读取手机发布到 WebDAV 的授权快照，通过 stdio 接入 Muse 等 AI 客户端。v0.3.0 起支持**公钥加密导入配置**与**落盘 AES-256-GCM 加密**，WebDAV 密码不需要发进对话框，也不会以明文文件保存。

## 1. 环境要求

- Linux（x86_64 或 ARM64 均可，程序为纯 Java 字节码，不含平台相关原生库）
- Java **17 或更高版本**（OpenJDK / JRE 均可，例如 `sudo apt install openjdk-17-jre-headless`）
- 持久化目录所在的文件系统支持 POSIX 权限（如 ext4、xfs；不支持 chmod 的挂载目录会被拒绝）

检查 Java 版本：

```bash
java -version
```

## 2. 在线安装（推荐）或手动放置

**在线安装/升级**：在 Muse 云电脑的交互式终端执行下面任一方式，把程序下载并校验后装到持久化目录（默认 `~/.local/share/homework-mcp`，可用 `--dir` 或环境变量 `INSTALL_DIR` 指定）：

```bash
# 方式 A：直接运行安装脚本
curl -fsSL https://raw.githubusercontent.com/Espoirlife/homework-android/main/install.sh | sh -s -- --dir <persistent-workdir>/homework-mcp

# 方式 B：指定版本（Release 标签为 mcp-linux-v<版本>，脚本会自动查询最新版本）
curl -fsSL https://raw.githubusercontent.com/Espoirlife/homework-android/main/install.sh | sh -s -- --dir <persistent-workdir>/homework-mcp --version 0.3.0
```

也可以先下载脚本再运行：`curl -fsSL -o install.sh https://raw.githubusercontent.com/Espoirlife/homework-android/main/install.sh && sh install.sh --dir <persistent-workdir>/homework-mcp`。

安装脚本会：

- 从 GitHub Release `mcp-linux-v<版本>` 下载 `homework-mcp-<版本>-linux-cli.tar.gz` 与 `SHA256SUMS.txt`，校验 SHA-256 后解压。
- 若系统没有 Java 17+，自动下载经 SHA-256 校验的便携 Temurin 17 JRE 到 `<安装目录>/runtime/`（不需要 root，不改系统软件包）；可用 `--no-jre` 关闭。
- 重复执行即为**升级**：替换程序文件，保留 `data/` 和已有的 `runtime/`；任一步失败自动回滚到旧安装。
- 拒绝覆盖非 `homework-mcp` 安装目录（如放有无关文件的目录）。
- 只使用 `sh`、`tar`、`awk`、`sed`、`grep`、`sha256sum`/`shasum`/`openssl`、`curl` 或 `wget`；无需 `bash`、Node、Python。

可配置的环境变量：`INSTALL_DIR`（安装目录）、`HOMEWORK_MCP_VERSION`（版本）、`HTTP_PROXY`/`HTTPS_PROXY`（由 curl/wget 识别）。

**手动放置**：不改脚本、也可下载 Release 中的 `homework-mcp-<版本>-linux-cli.tar.gz`，用 `sha256sum -c SHA256SUMS.txt` 校验后，解压到 Muse 云电脑确认可持久化的工作目录，例如：

```text
<persistent-workdir>/homework-mcp/
├── homework-mcp            # CLI 入口脚本（0755）
├── lib/                    # Java 程序与依赖（不含 JRE）
└── data/                   # 首次 configure / pubkey / import 后自动创建
    ├── config.enc          # WebDAV 配置（0600，AES-256-GCM 加密）
    ├── snapshot.enc        # 离线缓存（0600，AES-256-GCM 加密）
    ├── master.key          # 本地主密钥（0600，仅在本机生成，从不外发）
    ├── identity.key        # 本机 EC P-256 身份私钥（0600，仅在本机生成）
    ├── used-jti            # 已导入密文的一次性序号（0600，防重放）
    └── profile.lock        # 并发锁文件
```

入口脚本会按自身真实路径定位 `lib/` 和 `data/`，不依赖 `HOME`、当前工作目录或 shell 环境。可以整体移动目录，只需在 Muse 中更新绝对路径。

## 3. 手机端准备

1. 手机「设置 → WebDAV 配置」启用并测试 **HTTPS** 目录，例如 `https://dav.example.org/homework/`。每台发布手机独享一个目录。
2. 「设置 → MCP 数据服务」勾选允许分享的班级（建议保留学生代号），点击「开启并同步」。
3. 确认成功时间后，云盘目录下会出现 `mcp/manifest.json` 和快照文件。

## 4. 配置 WebDAV

> **重要：必须使用运行 Muse 的同一个 Linux 用户执行。** `data/` 强制为 `0700`，凭据和密钥文件为 `0600`；用别的用户（如 root）配置后，Muse 会读不到。可用 `sudo -u <muse运行用户> ...` 切换。

### 方式 A：手机公钥加密导入（推荐，密码不进对话框）

1. 在云电脑终端执行 `./homework-mcp pubkey`，输出 `公钥: HMKP1:...` 与 `指纹: xxxx-xxxx-xxxx-xxxx`（**公钥可公开**）。
2. 打开手机「设置 → MCP 数据服务 → 云电脑加密配置」：粘贴公钥，核对**公钥指纹**一致，选择有效期（默认 1 小时，可选 10 分钟 / 24 小时），点「生成加密配置」。
3. 点「**复制给 Agent 的导入指令**」，把整段内容直接发给 Muse（或手动保存为文件执行 `./homework-mcp import --file <文件>`）。模板里只有 `HMCP1....` 密文与导入要求，**不含 WebDAV 密码、用户名或明文地址**。
4. Muse 在云电脑执行 `./homework-mcp import --file ...`（或 `--stdin`），网关自动完成：
   - 校验这段密文是否发给本机（`kid`）、未过期（`exp`）、未使用过（`jti` 防重放）；
   - 用本机私钥（`data/identity.key`）解密；
   - **在线连接并验证 WebDAV 快照**，验证通过才写入（失败不影响原有可用配置）；
   - 用本机主密钥以 AES-256-GCM 加密写入 `data/config.enc` 和 `data/snapshot.enc`（`0600`）。

**导入成功后的同一段密文不能再次导入**；想换账号或重配，在手机重新生成一次即可。加密在纯内存中完成，`identity.key` 与 `master.key` 从不外发。

### 方式 B：终端交互式配置（保留）

**请在云电脑的交互式终端中运行**（SSH 或带 TTY 的网页终端；纯管道输入会被拒绝，密码不要写进命令参数或环境变量）：

```bash
sudo -u <muse运行用户> ./homework-mcp configure
```

**请在云电脑的交互式终端中运行**（SSH 或带 TTY 的网页终端；纯管道输入会被拒绝，密码不要写进命令参数或环境变量）：

```bash
cd <persistent-workdir>/homework-mcp
./homework-mcp configure
```

如果网页终端 stdin 不是标准 TTY，程序会自动回退到 `/dev/tty` 读取并用 `stty -echo` 关闭密码回显；若环境完全没有可写控制终端（如纯后台管道），会明确提示换用交互式终端。

按提示输入：

| 提示 | 填写内容 |
| --- | --- |
| `WebDAV MCP directory` | `https://dav.example.org/homework/mcp/`（也可填发布根目录，会自动补全 `mcp/`） |
| `Read-only WebDAV user` | 建议为该 `mcp/` 子目录单独创建的**只读账号** |
| `Application password` | 应用密码（输入时不回显） |

行为规则：

- 只接受 `https://` 地址，不接受重定向，不在 URL 里写账号密码、查询参数或锚点。
- 先在线验证并校验远端快照，**验证通过后才覆盖旧配置**；失败时原有可用配置保持不变。
- 再次运行 `configure` 可换账号或换目录；已运行的 MCP 会话不会悄悄切到新账号，重启 Muse 的 MCP 服务即可。
- `data/` 权限为 `0700`，`config.enc` / `snapshot.enc` / `identity.key` / `master.key` 权限为 `0600`。若文件被其他账号可读，网关拒绝读取并提示 `chmod 600`。
- **旧版迁移**：若目录中已有旧版明文 `config.json` / `snapshot.json`，首次执行 `status`、`serve` 或 `import` 时会在锁内加密迁移为 `.enc` 文件并删除明文文件。
- 解压后如果脚本缺少执行权限（例如经由 zip 工具中转），执行一次 `chmod 755 homework-mcp` 即可。

## 5. 自检命令

```bash
./homework-mcp status      # 查看来源、快照时间、班级数、数据目录与账号（不输出密码和名单）
./homework-mcp clear       # 清除本地加密配置与缓存（不影响手机和云盘数据；保留本机公钥身份）
./homework-mcp pubkey      # 输出本机公钥与指纹（可公开）
```

## 6. 接入 Muse

在 Muse 的自定义 MCP 配置中添加 stdio 服务，`command` 填入口脚本的**绝对路径**（将 `/path/to` 换成实际路径）：

```json
{
  "mcpServers": {
    "homework": {
      "command": "/path/to/homework-mcp/homework-mcp",
      "args": ["serve"]
    }
  }
}
```

不需要 HTTP 端口、域名或公网地址；云电脑只需能出站访问 WebDAV。Muse 无需填写 WebDAV 密码。保存后重启/重载 MCP 服务，发送测试问题：

> 请使用作业统计 MCP 工具，查询当前数据来源和数据更新时间，列出所有已授权班级及各班学生人数，并注明是否为实时数据。

## 7. 缓存、撤销与安全边界

- **非实时数据**：Muse 读到的是手机最近发布的快照。工具结果中的 `meta.data_time`（UTC）是快照时间，`meta.source` 为 `webdav` 或 `cache`。
- **离线缓存**：每次查询都会先检查远端 `manifest.json`。仅在网络故障（超时/断连）且缓存于 24 小时内验证过时降级为 `cache` 并提示过期；401/403、快照损坏、校验失败**不会**回退到旧数据。
- **手机停止共享**：手机撤销授权后，网关读取到撤销清单立即拒绝服务并清除本地缓存。
- **对话框安全**：发进对话的密文只对目标云电脑公钥加密，聊天历史泄露也解不开密码。落盘的 `config.enc`、`snapshot.enc` 同样以 AES-256-GCM 加密，不再出现明文配置或明文缓存。
- **本机边界**：为了重启后无需人工解锁即可工作，`identity.key` 与 `master.key` 保存在同一目录的 `data/` 中（`0600`），未再用额外口令加密。因此“防护边界”是**对话框/日志泄露**与**配置/缓存文件单独外发**；如果攻击者拿到了你云电脑账号的完整文件访问权限（或 root），仍可读本地私钥解密。第一阶段未实现手机签名信任绑定，任何拿到你公钥的人都能构造密文，但只有能通过网络访问你自己 WebDAV 且密码正确的密文才会通过在线校验；请勿让他人随意在你的机器上执行 `import`。
- **卸载/清理**：先停止 Muse 的 MCP 服务，执行 `./homework-mcp clear`（仅清除配置与缓存，保留本机公钥身份，之后重新发新密文即可，无需重新配置 Muse）；彻底卸载则直接删除整个 `homework-mcp` 目录，并在手机端停止共享、在 WebDAV 服务端废止应用密码。

## 8. 升级

**在线升级**：先停止 Muse 中正在运行的网关进程（或重启 MCP 服务），然后对同一目录再次运行安装脚本即可（无需重新 `configure`）：

```bash
curl -fsSL https://raw.githubusercontent.com/Espoirlife/homework-android/main/install.sh | sh -s -- --dir <persistent-workdir>/homework-mcp
```

脚本会保留 `data/`（WebDAV 凭据与缓存）和已有的 `runtime/`，替换程序文件；校验或写入失败会自动回滚，原安装不受影响。若安装目录位置改变，更新 Muse 配置中的绝对路径。

**手动升级**：

1. 退出 Muse 中正在运行的网关进程。
2. 备份并保留旧目录的 `data/`，将新版解压到新目录后，把旧 `data/` 移入新目录（保持权限 `0700/0600`），或在新目录重新执行 `./homework-mcp configure`。
3. 若目录位置改变，更新 Muse 配置中的绝对路径。

## 查询工具

先用 `get_service_status`、`list_classes`，再用 `list_students`、`list_assignments` 取 ID。

- 班级与个人：`get_class_statistics`、`get_student_report`
- 单次作业：`get_assignment_detail`、`get_assignment_statistics`、`get_grade_distribution`、`get_missing_students`、`get_unrecorded_students`、`get_pending_corrections`

`from` / `to` 为日期（`YYYY-MM-DD`，含边界）；分页默认 50 条、最多 100 条。`rate` 为整数百分比（含部分完成和默认状态）；`unrecorded`（未录入）**不代表未交**；`get_missing_students` 只含明确未完成的学生。所有工具均为只读。
