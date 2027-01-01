package com.hwt.desktop

import com.google.gson.*
import com.hwt.gateway.UserError
import com.hwt.gateway.WINDOWS_VERSION
import java.io.BufferedReader
import java.io.BufferedWriter
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit.SECONDS
import java.util.concurrent.atomic.AtomicBoolean

const val QUESTION = "请使用作业统计 MCP 工具，查询当前数据来源和数据更新时间，列出所有已授权班级及各班学生人数，并注明是否为实时数据。"
private const val VERSION = "2025-06-18"

/** 仅管理本次自检启动的进程。关窗、超时和异常走同一清理路径。 */
class GatewayCheck(private val config: ClientConfig) {
    private var child: Process? = null
    private var closed = false

    @Synchronized fun close() {
        closed = true
        child?.takeIf { it.isAlive }?.let { launcher ->
            // jpackage 在 Windows 上会再启动同名 JVM 子进程；仅回收本次启动器的后代。
            launcher.descendants().use { children -> children.forEach { it.destroyForcibly() } }
            launcher.destroyForcibly()
        }
    }

    @Synchronized private fun start(): Process {
        check(!closed)
        return ProcessBuilder(config.executable.toString(), "serve").directory(config.folder.toFile())
            .redirectError(ProcessBuilder.Redirect.DISCARD).start().also { child = it }
    }

    fun run(progress: (Int) -> Unit): Boolean {
        val timer = Executors.newSingleThreadScheduledExecutor()
        val timeout = AtomicBoolean()
        var stage = 0
        fun step(index: Int) { stage = index; progress(index) }
        try {
            step(0)
            check(Files.isRegularFile(config.executable))
            for (file in listOf("runtime/bin/server/jvm.dll", "runtime/lib/modules", "app/mcp-gateway.jar", "app/Homework-MCP.cfg")) {
                check(Files.isRegularFile(config.folder.resolve(file)))
            }
            step(1)
            val p = start()
            val watchdog = Runnable { timeout.set(true); close() }
            val handshake = timer.schedule(watchdog, 15, SECONDS)
            val rpc = Rpc(p.inputReader(Charsets.UTF_8), p.outputWriter(Charsets.UTF_8))
            step(2)
            rpc.initialize()
            step(3)
            val names = rpc.request("tools/list").getAsJsonArray("tools").map { it.asJsonObject["name"].asString }
            check("get_service_status" in names && "list_classes" in names)
            handshake.cancel(false)
            step(4)
            val statusTimer = timer.schedule(watchdog, 70, SECONDS)
            val status = rpc.query("get_service_status")
            check(status["read_only"].asBoolean)
            statusTimer.cancel(false)
            step(5)
            val classTimer = timer.schedule(watchdog, 70, SECONDS)
            val classes = rpc.query("list_classes")
            check(classes["total"].asInt == status["class_count"].asInt && classes["items"].isJsonArray)
            classTimer.cancel(false)
            step(6)
            p.outputStream.close()
            check(p.waitFor(5, SECONDS) && p.exitValue() == 0)
            return rpc.offline
        } catch (_: Exception) {
            val cause = if (timeout.get()) "超时" else "失败"
            throw UserError("${steps[stage]}$cause。${advice[stage]}")
        } finally {
            timer.shutdownNow()
            close()
            child?.waitFor(3, SECONDS)
        }
    }
}

private class Rpc(private val input: BufferedReader, private val output: BufferedWriter) {
    private var id = 0
    private val gson = Gson()
    var offline = false
        private set

    private fun send(message: Any) {
        output.write(gson.toJson(message))
        output.newLine()
        output.flush()
    }

    fun request(method: String, params: Map<String, Any> = emptyMap()): JsonObject {
        send(mapOf("jsonrpc" to "2.0", "id" to ++id, "method" to method, "params" to params))
        val reply = JsonParser.parseString(input.readLine()).asJsonObject
        check(reply["jsonrpc"].asString == "2.0" && reply["id"].asInt == id && !reply.has("error"))
        return reply.getAsJsonObject("result")
    }

    fun initialize() {
        val result = request("initialize", mapOf("protocolVersion" to VERSION, "capabilities" to JsonObject(),
            "clientInfo" to mapOf("name" to "homework-desktop", "version" to WINDOWS_VERSION)))
        check(result["protocolVersion"].asString == VERSION && result.getAsJsonObject("capabilities").has("tools"))
        check(result.getAsJsonObject("serverInfo")["version"].asString == WINDOWS_VERSION)
        send(mapOf("jsonrpc" to "2.0", "method" to "notifications/initialized"))
    }

    fun query(name: String): JsonObject {
        val result = request("tools/call", mapOf("name" to name, "arguments" to JsonObject()))
        check(!result["isError"].asBoolean)
        val body = JsonParser.parseString(result.getAsJsonArray("content")[0].asJsonObject["text"].asString).asJsonObject
        val source = body.getAsJsonObject("meta")["source"].asString
        check(source == "webdav" || source == "cache")
        if (source == "cache") offline = true
        return body.getAsJsonObject("data")
    }
}

class ClientConfig(val folder: Path) {
    val executable = folder.resolve("Homework-MCP.exe").toAbsolutePath().normalize()
    val fields = linkedMapOf("服务名称" to "homework", "传输方式" to "stdio", "命令" to executable.toString(), "参数" to "serve")
    private val gson = GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create()
    private val service = mapOf("command" to executable.toString(), "args" to listOf("serve"))
    val single: String = gson.toJson(service)
    val full: String = gson.toJson(mapOf("mcpServers" to mapOf("homework" to service)))
}

val steps = listOf("检查网关和运行环境", "启动网关进程", "完成 MCP 握手", "获取工具列表", "查询数据服务状态", "查询授权班级", "关闭自检进程")
private val advice = listOf("请将 ZIP 完整解压，保留 app 和 runtime 目录。", "请检查运行权限，或重新解压发行包。",
    "请确认两个程序来自同一版本。", "未找到所需工具，请使用配套网关。", "请在数据连接页重新检测账号、授权和同步状态。",
    "请在手机确认授权并同步，再刷新数据。", "网关未正常退出，请重新解压后重试。")
