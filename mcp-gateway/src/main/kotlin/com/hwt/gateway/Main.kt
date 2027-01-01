package com.hwt.gateway

import com.google.gson.Gson
import java.io.BufferedReader
import java.io.Console
import java.io.InputStreamReader
import java.io.PrintStream
import java.io.PrintWriter
import java.nio.file.Files
import java.nio.file.Path
import kotlin.system.exitProcess

internal fun serveStdio(source: Source, version: String = WINDOWS_VERSION) =
    Protocol(source, version).serve(System.`in`.bufferedReader(Charsets.UTF_8), PrintWriter(System.out, true))

internal interface ConsolePrompt {
    fun readLine(prompt: String): String?
    fun readPassword(prompt: String): CharArray?
}

/**
 * 优先使用 System.console()（密码自动不回显）。网页终端 stdin 非 TTY 时回退到 /dev/tty，
 * 通过 stty -echo 关闭密码回显，避免密码进入命令行参数、shell 历史或进程列表。
 */
internal class TerminalPrompt : ConsolePrompt {
    private val ttyPath = Path.of("/dev/tty")
    private var ttyOut: PrintWriter? = null
    private var ttyIn: BufferedReader? = null

    private fun console(): Console? = System.console()

    private fun ttyAvailable(): Boolean = System.getProperty("os.name") != "Windows" &&
        runCatching { Files.isReadable(ttyPath) && Files.isWritable(ttyPath) }.getOrDefault(false)

    fun isInteractive(): Boolean = console() != null || ttyAvailable()

    private fun openTty(): Pair<BufferedReader, PrintWriter>? {
        if (!ttyAvailable()) return null
        ttyIn?.let { return it to checkNotNull(ttyOut) }
        return runCatching {
            val input = java.io.FileInputStream(ttyPath.toFile())
            val output = java.io.FileOutputStream(ttyPath.toFile())
            val reader = BufferedReader(InputStreamReader(input, Charsets.UTF_8))
            val writer = PrintWriter(output.writer(Charsets.UTF_8), true)
            ttyIn = reader
            ttyOut = writer
            reader to writer
        }.getOrNull()
    }

    override fun readLine(prompt: String): String? {
        console()?.let { return it.readLine("%s", prompt) }
        val (reader, writer) = openTty() ?: return null
        writer.print(prompt)
        writer.flush()
        return reader.readLine()
    }

    override fun readPassword(prompt: String): CharArray? {
        console()?.let { return it.readPassword("%s", prompt) }
        val (reader, writer) = openTty() ?: return null
        val tty = ttyPath.toString()
        if (!stty("stty", "-F", tty, "-echo")) return null
        try {
            writer.print(prompt)
            writer.flush()
            return reader.readLine()?.toCharArray()
        } finally {
            stty("stty", "-F", tty, "echo")
            writer.println()
            writer.flush()
        }
    }

    private fun stty(vararg command: String): Boolean = runCatching {
        val p = ProcessBuilder(*command).redirectOutput(ProcessBuilder.Redirect.DISCARD)
            .redirectError(ProcessBuilder.Redirect.DISCARD).start()
        p.waitFor(3, java.util.concurrent.TimeUnit.SECONDS) && p.exitValue() == 0
    }.getOrDefault(false)
}

internal fun runProfile(
    args: Array<String>,
    profileProvider: () -> ProfileHandle,
    usage: String,
    missingConsole: String,
    err: PrintStream = System.err,
    out: PrintStream = System.out,
    prompt: ConsolePrompt = TerminalPrompt(),
    hasConsole: () -> Boolean = { (prompt as? TerminalPrompt)?.isInteractive() ?: true },
    serve: (Source) -> Unit = { serveStdio(it) },
    stdin: () -> String = { System.`in`.bufferedReader(Charsets.UTF_8).readText() }
): Int {
    return try {
        when (args.firstOrNull()) {
            "configure" -> {
                if (args.size != 1) throw UserError(usage)
                if (!hasConsole()) throw UserError(missingConsole)
                val profile = profileProvider()
                val url = prompt.readLine("WebDAV MCP directory (HTTPS, including /mcp/): ")?.trim()
                    ?: throw UserError("已取消输入。")
                val user = prompt.readLine("Read-only WebDAV user: ")?.trim()
                    ?: throw UserError("已取消输入。")
                val password = prompt.readPassword("Application password: ")
                    ?: throw UserError("无法从终端安全读取密码。请换用支持 TTY 的 SSH 或终端窗口执行。")
                val loaded = profile.verifyAndSave(url, user, password)
                out.printf("OK. %d class(es), snapshot %s%n", loaded.data.classes.size, loaded.data.generatedAt)
                out.println(when {
                    profile.isDpapi() -> "凭据由当前 Windows 用户 DPAPI 加密保存。"
                    profile is LinuxProfile -> "配置已加密保存在 data/config.enc（AES-256-GCM，0600）。"
                    else -> "配置已保存。"
                })
            }
            "pubkey" -> {
                if (args.size != 1) throw UserError(usage)
                val profile = profileProvider()
                if (profile !is LinuxProfile) throw UserError("pubkey 仅适用于 Linux CLI 版本。")
                val id = profile.publicIdentity()
                out.println("公钥: ${id.publicToken}")
                out.println("指纹: ${id.fingerprint}")
                out.println("请把公钥粘贴到手机端「MCP 数据服务 → 云电脑加密配置」，核对指纹一致后生成密文。")
            }
            "import" -> {
                val profile = profileProvider()
                if (profile !is LinuxProfile) throw UserError("import 仅适用于 Linux CLI 版本。")
                val token = when {
                    args.size == 1 -> stdin()
                    args.size == 3 && args[1] == "--file" -> {
                        val file = Path.of(args[2])
                        if (!Files.isRegularFile(file)) throw UserError("找不到导入文件：${args[2]}")
                        Files.readString(file, Charsets.UTF_8)
                    }
                    args.size == 2 && args[1] == "--stdin" -> stdin()
                    else -> throw UserError("用法: ./homework-mcp import --file <密文文件> 或 ./homework-mcp import --stdin")
                }
                val loaded = profile.importToken(token)
                out.printf("OK. %d class(es), snapshot %s%n", loaded.data.classes.size, loaded.data.generatedAt)
                out.println("配置已加密保存（AES-256-GCM）。")
            }
            "clear" -> { if (args.size != 1) throw UserError(usage); profileProvider().clear(); out.println("Cleared local configuration and cache.") }
            "status" -> {
                if (args.size != 1) throw UserError(usage)
                val profile = profileProvider()
                val loaded = profile.load()
                val account = profile.account()
                out.println(Gson().toJson(loaded.metadata() + mapOf("class_count" to loaded.data.classes.size,
                    "url" to (account?.directory ?: ""), "user" to (account?.user ?: ""))))
            }
            "serve", null -> {
                if (args.isNotEmpty() && args.size != 1) throw UserError(usage)
                serve(profileProvider().session())
            }
            "help", "--help", "-h" -> out.println(usage)
            else -> throw UserError(usage)
        }
        0
    } catch (e: Exception) {
        val detail = e.message?.take(160)?.replace(Regex("[\\r\\n]+"), " ")
        err.println((e as? UserError)?.message ?: detail ?: "操作失败，请检查 HTTPS 地址、配置和本机文件权限。")
        1
    }
}

fun main(args: Array<String>) {
    val exit = runProfile(args, { WindowsProfile() },
        "Usage: Homework-MCP.exe configure | status | clear | serve",
        "请在 Windows 终端运行 Homework-MCP.exe configure。")
    if (exit != 0) exitProcess(exit)
}

/** Linux CLI 入口：配置固定在 lib/ 上一级的 data/，不依赖 HOME 或当前工作目录。 */
fun linuxMain(args: Array<String>) {
    val exit = runProfile(args, { LinuxProfile(linuxDataHome()) },
        "Usage: ./homework-mcp configure | pubkey | import --file <密文文件> | import --stdin | status | clear | serve",
        "请在云电脑交互式终端（SSH 或带 TTY 的网页终端）中运行 ./homework-mcp configure；或使用 ./homework-mcp pubkey / import 通过手机加密配置完成配置。",
        serve = { serveStdio(it, LINUX_VERSION) })
    if (exit != 0) exitProcess(exit)
}

internal fun linuxDataHome(
    overrideDir: String? = System.getenv("HOMEWORK_MCP_HOME"),
    propertyDir: String? = System.getProperty("homework.mcp.home"),
    codeSource: java.security.CodeSource? = LinuxMainMarker::class.java.protectionDomain.codeSource
): Path {
    if (!overrideDir.isNullOrBlank()) return Path.of(overrideDir).toAbsolutePath().normalize()
    if (!propertyDir.isNullOrBlank()) return Path.of(propertyDir).toAbsolutePath().normalize()
    val location = codeSource?.location ?: throw UserError("无法确定程序目录，请确认 lib/homework-mcp.jar 完整存在。")
    val libDir = Path.of(location.toURI()).toAbsolutePath().normalize().parent
    return libDir.parent.resolve("data")
}

internal object LinuxMainMarker
