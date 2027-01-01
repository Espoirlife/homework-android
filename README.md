# 作业统计

面向中小学教师的多班级学生作业统计工具。

## 功能

围绕「布置作业 → 逐生记录 → 统计导出 → 云端备份」闭环设计：

- **班级管理**：多班级卡片列表；学号规则（前缀 + 补零位数 + 回收空号）；一键重排、手动改号并校验重号
- **学生管理**：从 Excel 导入名单（自动识别姓名/备注列，导入前预览、同名去重）；增删改
- **作业录入**：每生三项独立状态——完成（已完成 / 未完成 / 部分完成）、订正（讲解后订正 / 订正完成）、评级（A / B / C / 未评）；单击循环切换、长按直选、批量设置
- **扫码录入**：为学生打印二维码贴在作业本封面，收作业时扫一下即写入预设状态；相同内容 1.5 秒内去重
- **二维码打印**：A4 网格排版，每行个数、页边距、纠错级别可调，四周带虚线裁切框，调用系统打印框架输出
- **统计报表**：单次作业 / 个人两个维度；完成率、待订正、未完成名单实时呈现；导出 `.xlsx`（对齐「作业登记表」版式），或经系统分享发送到金山文档、WPS、微信等
- **备份恢复**：自有格式 JSON 导出 / 导入；WebDAV 自动备份（兼容坚果云、Nextcloud 等），停止操作 30 秒后合并上传，两次自动上传至少间隔 5 分钟；WebDAV 密码经 Android KeyStore 加密存储

## Windows 作业统计 MCP 助手 v0.2.0

在「设置 → MCP 数据服务」选择授权班级，以独立的 `mcp/` 子目录同步只读快照。默认关闭，默认替换学生姓名。解压后双击「作业统计 MCP 助手.exe」验证连接、预览授权数据和生成配置。AI 客户端通过 stdio 调用同目录的 Homework-MCP.exe，无需常驻助手。详见 [配置与隐私说明](docs/mcp-guide.md) 和 [离线指南](docs/使用说明.html)。不提供实时访问或写入。

在 Windows x64、JDK 17 环境执行以下命令运行模拟测试、生成网关及压缩包：

```powershell
.\gradlew.bat :mcp-gateway:check :mcp-desktop:check :mcp-desktop:installDist
```

```powershell
.\mcp-gateway\package-windows.ps1
```

公共数据模型与统计逻辑位于 `homework-core`。`mcp-gateway` 为只读网关，发行包位于 `mcp-gateway/build/windows/` 的时间戳子目录。

## Linux CLI 网关（stdio，适用于 Muse 云电脑等 Linux 环境）

面向允许自定义 stdio MCP 的 Linux 环境（如 Muse 云电脑持久化工作目录）。入口为单个 POSIX shell 脚本 `homework-mcp`，配置与缓存保存在同目录 `data/`（`0700`/`0600`），不依赖 `HOME`、无需 root、无桌面、无 HTTP 端口。

- 运行要求：Linux + Java 17+，文件系统支持 POSIX 权限；包内为纯 Java，不含 JRE 与 JNA，x86_64 / ARM64 通用。若系统没有 Java 17+，在线安装脚本会自动下载经 SHA-256 校验的便携 Temurin 17 JRE 到 `runtime/`。
- **在线安装/升级**（发布标签 `mcp-linux-v<版本>`，安装脚本在仓库根目录 `install.sh`）：

```bash
curl -fsSL https://raw.githubusercontent.com/Espoirlife/homework-android/main/install.sh | sh -s -- --dir <persistent-workdir>/homework-mcp
```

可选 `--version 0.3.0` 指定版本、`--no-jre` 禁止自动下载 JRE；重复执行即升级并保留 `data/` 与 `runtime/`。完整说明见 `mcp-gateway/src/dist/README.md` 或 Release 页面。
- 构建与打包（Windows 或 Linux 上均可，已自动处理 LF 行尾和 tar 内 `0755` 权限）：

```powershell
.\gradlew.bat :mcp-gateway:verifyLinuxPackage --init-script "D:/Projects/.tools/mirrors.init.gradle"
```

产物：`mcp-gateway/build/linux/homework-mcp-0.3.0-linux-cli.tar.gz`、`SHA256SUMS.txt`，以及 Release 用的 `mcp-gateway/build/linux/install/{install.sh,SHA256SUMS.txt}`。

### 手机公钥加密导入与落盘加密（v0.3.0）

- 手机「MCP 数据服务」新增「云电脑加密配置」入口：粘贴云电脑 `pubkey` 公钥（核对指纹）、选择有效期（10 分钟 / 1 小时 / 24 小时），生成 `HMCP1.` 密文与「给 Agent 的导入指令」，支持一键复制、二维码与填写安装目录。
- 云电脑新增 `pubkey` 与 `import --file <文件> / --stdin` 命令。密文采用 ECDH P-256 + HKDF-SHA256 + AES-256-GCM，绑定目标公钥指纹（`kid`）、有效期（`exp`）与一次性序号（`jti` 防重放）。
- Linux 存储改为 `data/config.enc` 与 `data/snapshot.enc`（本地主密钥 AES-256-GCM 加密，`0600`）；`master.key` 与 `identity.key` 本地生成、从不外发。旧版明文 `config.json` / `snapshot.json` 首次访问自动加密迁移并删除。
- 第一阶段不包含手机签名信任绑定与主口令解锁（设计见 [docs/mcp-linux-cli.md](docs/mcp-linux-cli.md)）。

部署、WebDAV `configure` 与 Muse 配置步骤见发行包内 `README.md`，开发与平台隔离设计见 [docs/mcp-linux-cli.md](docs/mcp-linux-cli.md)。Windows 版本继续使用 `WindowsProfile`（DPAPI），行为不变。

## 技术栈

| 层 | 选型 |
| --- | --- |
| 语言 / UI | Kotlin · Jetpack Compose · Material 3 |
| 架构 | MVVM + Repository · Hilt · StateFlow 单向数据流 |
| 本地存储 | Room（SQLite） |
| 导航 | Navigation Compose |
| 扫码 | CameraX + ZXing |
| WebDAV | OkHttp |
| 凭据加密 | AndroidX Security（EncryptedSharedPreferences） |
| Excel | 手写 XLSX 读写（OOXML / sharedStrings） |

## 项目结构

```
app/src/main/java/com/hwt/teacher/
├── backup/          # WebDAV 自动备份调度（防抖 + 失败静默重试）
├── data/            # Room 实体 / DAO / Repository
├── di/              # Hilt 模块
├── ui/              # Compose 界面（班级 / 作业 / 报表 / 设置 / 扫码 / 二维码打印…）
│   ├── components/  # 通用组件与间距规范
│   └── theme/       # Material 3 主题
├── util/            # XLSX 读写、二维码生成、WebDAV 客户端、备份、分享
└── vm/              # ViewModel
```

## 构建

要求 JDK 17+ 与 Android SDK 34。

```bash
# Windows
gradlew.bat assembleDebug    # 调试包 → debug-apks/hwt-debug-<时间戳>.apk
gradlew.bat assembleRelease  # 正式包 → release-apks/hwt-v<版本号>.apk

# macOS / Linux
./gradlew assembleDebug
./gradlew assembleRelease
```

## 权限说明

| 权限 | 用途 |
| --- | --- |
| `CAMERA` | 扫码录入（进入扫码页时运行时申请） |
| `INTERNET` | 用于用户主动配置的 WebDAV 备份和可选 MCP 快照同步 |

文件读写经系统 SAF 选择器完成，不申请存储权限；不申请定位、通讯录、通知等任何无关权限。

## 许可

本项目采用 [GPL-3.0](https://www.gnu.org/licenses/gpl-3.0.html) 许可证开源。
