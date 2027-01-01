# Linux CLI 网关设计与平台边界

本文档面向开发者，说明 Linux stdio CLI 与 Windows 网关的关系、目录契约和安全规则。面向最终用户的部署说明见 `mcp-gateway/src/dist/README.md`。

## 目录结构契约

```text
homework-mcp/
├── homework-mcp                 # POSIX sh 启动脚本（0755，LF）
├── lib/
│   └── homework-mcp.jar         # fat JAR（含 mcp-gateway、homework-core、Gson、OkHttp、Kotlin stdlib；不含 JNA）
├── data/                        # configure / pubkey / import 后创建，权限 0700
│   ├── config.enc               # WebDAV 配置（0600，AES-256-GCM 加密）
│   ├── snapshot.enc             # 快照缓存（0600，AES-256-GCM 加密）
│   ├── master.key               # 本地主密钥（0600，32B 随机，本地生成）
│   ├── identity.key             # 本机 EC P-256 身份私钥（0600，本地生成）
│   ├── used-jti                 # 已消费密文序号（0600，最近 50 条）
│   └── profile.lock             # 跨进程文件锁
├── README.md / LICENSE / THIRD-PARTY.txt / Apache-2.0.txt
```

启动脚本：

1. 解析符号链接获取真实脚本目录 `BASE_DIR`（因此 Muse 的绝对路径指向真实文件或 symlink 均可）。
2. `umask 077` 启动 JVM，追加 `-Dhomework.mcp.home=$BASE_DIR/data`。
3. `exec java -Dfile.encoding=UTF-8 -cp "$BASE_DIR/lib/homework-mcp.jar" com.hwt.gateway.LinuxCli "$@"`（优先使用 `<安装目录>/runtime/bin/java` 便携运行时）。

Java 侧 `linuxDataHome()` 的解析优先级：`-Dhomework.mcp.home` 系统属性 → `HOMEWORK_MCP_HOME` 环境变量（用于无脚本直接运行 jar 的兼容场景）→ 根据 `LinuxMainMarker` 的 `codeSource` 反推 `lib/` 同级 `data/`。正常用户不需要设置任何环境变量。

## 代码组织

- `Profile.kt`：`ProfileHandle` 接口、`ProfileBase` 抽象基类、`dataDirectory()`。基类包含配置序列化、在线验证后覆盖、`ProfileLocks`（JVM 内可重入 `ReentrantLock` + OS `FileChannel` 文件锁）、`session()` 账号绑定以及 `WebdavSource` 缓存生命周期。
- `WindowsProfile.kt`：`config.dpapi` / `snapshot.dpapi`，通过 `ProtectedFile(..., FileProtection.DPAPI)` 调用 JNA `Crypt32Util`（反射调用，仅 Windows 路径触发）。保持 `user.home/.homework-mcp` 默认位置，兼容 v0.1.0 加密格式。
- `LinuxProfile.kt`：`config.enc` / `snapshot.enc`（`ProtectedFile` 注入 `masterKey` 回调，落盘格式为 `HMENC1` + 12B nonce + AES-256-GCM，AAD 绑定文件名）。首次加锁访问时自动把旧版 `config.json` / `snapshot.json` 加密迁移并删除。`importToken()` 解密校验 → 防重放 → 在线验证 → 加密保存。
- `ConfigEnvelope.kt`（`homework-core`，Android 与 JVM 共用）：临时 ECDH P-256（`secp256r1`）+ HKDF-SHA256 + AES-256-GCM；公钥令牌 `HMKP1:<base64url SPKI>`，密文令牌 `HMCP1.<base64url envelope JSON>`。纯 JCA，Android API 26+ 与 JDK 17 原生支持，不引入额外依赖。
- `CloudConfigBuilder.kt`（`homework-core`）：手机端加密逻辑与「给 Agent 的导入指令」模板；App 的 `util/CloudConfigExport.kt` 与 `ui/McpCloudConfigScreen.kt` 为薄包装（入口在 `McpScreen` → 路由 `mcp-cloud`）。
- `Main.kt`：`runProfile()` 同时服务 Windows `MainKt`（`configure/status/clear/serve`）和 Linux `LinuxCli`（增加 `pubkey`、`import --file|--stdin`）。
- `Protocol.kt`：复用全部工具协议，`serverInfo.version` 传入 `LINUX_VERSION`（0.3.0）。

### Windows 兼容性约束

- `mcp-desktop` 继续实例化 `WindowsProfile` 并调用 `account()`、`verifyAndSave()`、`loadFor(expected)`、`session()`、`clear()`，签名保持不变。
- `SmokeTest.kt` 中的 `verifyProfile` 直接验证 DPAPI 配置、旧版加密 JSON 兼容、离线缓存、拒绝覆盖、会话隔离与 `clear` 后文件删除，已在 Windows 测试通过。

## 安全差异与已知边界

- **落盘加密与边界**：Linux 的 `data/config.enc` 与 `data/snapshot.enc` 已用本地主密钥加密（不再明文保存）。但为免交互自动运行，`identity.key` 与 `master.key` 同样以 `0600` 存在同一 `data/` 下，靠目录 `0700`、文件 `0600` 隔离系统其他用户。能防御“对话框泄露密文”和“单个文件被外发”，不能防御攻击者已取得该 Linux 用户完整文件系统权限的场景。
- **第一阶段不含手机签名**：`HMCP1` 只证明“发给本机”，不证明“来自某台特定手机”。但导入时必须通过 WebDAV 在线验证（且只允许 HTTPS），伪造者无法用自己的服务器让网关产出真实作业数据。因此仍建议通过 Agent 导入后核对 `class_count` / `data_time`。
- **用户一致性**：`configure` / `pubkey` / `import` 与 Muse 启动 `serve` 必须使用同一 Linux 用户，否则 `0600` 隔离会让 Muse 读不到配置。
- **不用 `System.getenv("HOME")` 拼默认路径**：避免 Muse 的 `HOME` 指向临时目录导致“明明配置过却提示未配置”。数据目录写死在可执行文件旁的 `data/`，并随整个目录一起持久化。
- **控制终端读取密码**：`TerminalPrompt` 优先 `System.console().readPassword()`；网页终端 stdin 非 TTY 时回退 `/dev/tty` + `stty -F /dev/tty -echo`（finally 恢复 `echo`）。两者都不可用时拒绝执行 `configure`。
- **JNA 剥离**：fat JAR 显式排除 `jna*.jar`，`ProtectedFile` 通过反射加载 `Crypt32Util`。Linux 运行不会触发任何 `java.lang.UnsatisfiedLinkError` 或 Win32 库加载。

## 测试与打包命令

```powershell
# 测试：原有 SmokeTest（DPAPI/工具/分页/撤销）+ 桌面端测试 + Linux CLI 测试 + 打包 JAR 真实子进程 stdio 测试
.\gradlew.bat :mcp-gateway:check :mcp-desktop:check --init-script "D:/Projects/.tools/mirrors.init.gradle"

# 构建并校验 Linux 发行包（检查 tar 条目与入口脚本可执行位）
.\gradlew.bat :mcp-gateway:verifyLinuxPackage --init-script "D:/Projects/.tools/mirrors.init.gradle"
```
