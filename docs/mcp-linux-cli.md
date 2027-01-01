# Linux CLI 网关设计与平台边界

本文档面向开发者，说明 Linux stdio CLI 与 Windows 网关的关系、目录契约和安全规则。面向最终用户的部署说明见 `mcp-gateway/src/dist/README.md`。

## 目录结构契约

```text
homework-mcp/
├── homework-mcp                 # POSIX sh 启动脚本（0755，LF）
├── lib/
│   └── homework-mcp.jar         # fat JAR（含 mcp-gateway、homework-core、Gson、OkHttp、Kotlin stdlib；不含 JNA）
├── data/                        # configure 后创建，权限 0700
│   ├── config.json              # 明文 JSON 凭据，权限 0600
│   ├── snapshot.json            # 明文快照缓存，权限 0600
│   └── profile.lock             # 跨进程文件锁
├── README.md / LICENSE / THIRD-PARTY.txt / Apache-2.0.txt
```

启动脚本：

1. 解析符号链接获取真实脚本目录 `BASE_DIR`（因此 Muse 的绝对路径指向真实文件或 symlink 均可）。
2. `umask 077` 启动 JVM，追加 `-Dhomework.mcp.home=$BASE_DIR/data`。
3. `exec java -Dfile.encoding=UTF-8 -cp "$BASE_DIR/lib/*" com.hwt.gateway.LinuxCli "$@"`。

Java 侧 `linuxDataHome()` 的解析优先级：`-Dhomework.mcp.home` 系统属性 → `HOMEWORK_MCP_HOME` 环境变量（用于无脚本直接运行 jar 的兼容场景）→ 根据 `LinuxMainMarker` 的 `codeSource` 反推 `lib/` 同级 `data/`。正常用户不需要设置任何环境变量。

## 代码组织

- `Profile.kt`：`ProfileHandle` 接口、`ProfileBase` 抽象基类、`dataDirectory()`。基类包含配置 JSON 序列化、在线验证后覆盖、`profile.lock` 跨进程互斥（100 次 × 50ms 尝试）、`session()` 账号绑定（配置变更后拒绝旧会话静默切换）以及 `WebdavSource` 缓存生命周期。
- `WindowsProfile.kt`：`config.dpapi` / `snapshot.dpapi`，通过 `ProtectedFile(..., FileProtection.DPAPI)` 调用 JNA `Crypt32Util`（反射调用，仅 Windows 路径触发）。保持 `user.home/.homework-mcp` 默认位置，兼容 v0.1.0 加密格式。
- `LinuxProfile.kt`：`config.json` / `snapshot.json`，`FileProtection.POSIX`。启动检查文件系统支持 POSIX 权限；创建目录强制 `0700`，读写文件强制 `0600`，权限过宽（含任何 group/other 位）时拒绝读取并提示 `chmod 600`。
- `Main.kt`：`runProfile()` 同时服务 Windows `MainKt` 和 Linux `LinuxCli`（`linuxMain`）。
- `Protocol.kt`：完全复用，仅在 `serverInfo.version` 传入 `LINUX_VERSION`（当前与 `WINDOWS_VERSION` 同为 `0.2.0`）。

### Windows 兼容性约束

- `mcp-desktop` 继续实例化 `WindowsProfile` 并调用 `account()`、`verifyAndSave()`、`loadFor(expected)`、`session()`、`clear()`，签名保持不变。
- `SmokeTest.kt` 中的 `verifyProfile` 直接验证 DPAPI 配置、旧版加密 JSON 兼容、离线缓存、拒绝覆盖、会话隔离与 `clear` 后文件删除，已在 Windows 测试通过。

## 安全差异与已知边界

- **未做静态加密**：Linux 的 `data/config.json` 是明文 JSON（与 Windows DPAPI 不同），靠单用户隔离和 `0700/0600` 权限保护。因此 `configure` 与 Muse 进程运行网关必须使用同一系统用户。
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
