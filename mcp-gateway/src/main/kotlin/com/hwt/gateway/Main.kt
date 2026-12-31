package com.hwt.gateway

import com.google.gson.Gson
import com.hwt.teacher.snapshot.*
import java.io.PrintWriter
import java.nio.file.Path
import java.util.UUID
import kotlin.system.exitProcess

private val home = Path.of(System.getProperty("user.home"), ".homework-mcp")
private val credentials = ProtectedFile(home.resolve("config.dpapi"))
private val cache = ProtectedFile(home.resolve("snapshot.dpapi"))

private fun connect(config: Config) = WebdavSource(DavStore(config.url, config.user, config.password), config.profile, cache)

private fun configure() {
    val console = System.console() ?: throw UserError("请在 Windows 终端运行 Homework-MCP.exe configure。")
    val url = console.readLine("WebDAV MCP directory (HTTPS, including /mcp/): ").trim()
    val root = DavStore.directory(url)
    val user = console.readLine("Read-only WebDAV user: ").trim()
    val password = console.readPassword("Application password: ")
    require(user.isNotEmpty() && password.isNotEmpty())
    val config = Config(root.toString(), user, String(password), UUID.randomUUID().toString())
    password.fill(' ')
    // 探测失败不覆盖现有凭据或缓存。
    val probe = WebdavSource(DavStore(config.url, user, config.password), config.profile, null).load()
    credentials.write(Gson().toJson(config).toByteArray())
    cache.clear()
    console.printf("OK. %d class(es), snapshot %s%n", probe.data.classes.size, probe.data.generatedAt)
}

private fun configured(): Source {
    val bytes = credentials.read() ?: throw UserError("尚未配置。请先在终端运行 Homework-MCP.exe configure。")
    return connect(Gson().fromJson(bytes.decodeToString(), Config::class.java))
}

private fun demo(): Loaded {
    val pupils = listOf("a112345678", "b212345678", "c312345678", "d412345678").map { Pupil(it, alias(it)) }
    val a = Homework("a1", "示例练习", "2026-12-30", listOf(
        Mark(pupils[0].id, "done", "fixed", "A"), Mark(pupils[1].id, "partial", "pending", "B"),
        Mark(pupils[2].id, "miss", "pending", "")))
    return Loaded(Snapshot(1, "2026-12-30T10:00:00Z", true, "miss", "pending",
        listOf(Classroom("c1", "演示班（模拟数据）", pupils, listOf(a)))), "demo")
}

fun main(args: Array<String>) {
    try {
        when (args.toList()) {
            listOf("configure") -> configure()
            listOf("clear") -> { credentials.clear(); cache.clear(); println("Cleared local configuration and cache.") }
            listOf("status") -> println(Gson().toJson(configured().load().metadata()))
            listOf("serve"), listOf("serve", "--demo"), emptyList<String>() -> {
                val remote by lazy { configured() }
                val source = if ("--demo" in args) Source { demo() } else Source { remote.load() }
                Protocol(source).serve(System.`in`.bufferedReader(Charsets.UTF_8), PrintWriter(System.out.writer(Charsets.UTF_8)))
            }
            else -> throw UserError("Usage: Homework-MCP.exe configure | status | clear | serve [--demo]")
        }
    } catch (e: Exception) {
        System.err.println(if (e is UserError) e.message else "操作失败，请检查 HTTPS 地址、配置和 Windows 用户权限。")
        exitProcess(1)
    }
}
