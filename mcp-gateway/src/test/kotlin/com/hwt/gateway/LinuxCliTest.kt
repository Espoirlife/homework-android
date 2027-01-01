package com.hwt.gateway

import com.google.gson.JsonParser
import com.hwt.teacher.snapshot.*
import java.io.ByteArrayOutputStream
import java.io.PrintStream
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.attribute.PosixFilePermission
import java.time.Instant

private class FakePrompt(private val lines: List<String>, private val password: CharArray?) : ConsolePrompt {
    private var lineIndex = 0
    override fun readLine(prompt: String): String? = lines.getOrNull(lineIndex++)
    override fun readPassword(prompt: String): CharArray? = password
}

/** 模拟支持 POSIX 权限的文件系统权限表，使权限规则测试可在 NTFS 上运行。 */
private class SimulatedPosix : PosixPermissions {
    private val modes = mutableMapOf<Path, Set<PosixFilePermission>>()
    fun set(path: Path, perms: Set<PosixFilePermission>) { modes[path.toAbsolutePath().normalize()] = perms }
    override fun supported(dir: Path) = true
    override fun read(path: Path): Set<PosixFilePermission> =
        modes[path.toAbsolutePath().normalize()] ?: error("missing mode for $path")
    override fun write(path: Path, permissions: Set<PosixFilePermission>) { set(path, permissions) }
    override fun createDir(path: Path) { Files.createDirectories(path) }
}

private class LinuxFakeCloud : SnapshotReader {
    val files = mutableMapOf<String, ByteArray>()
    var failure: Exception? = null
    override fun read(name: String): ByteArray {
        failure?.let { throw it }
        return files[name] ?: throw DavError(404)
    }
}

private fun sampleSnapshot(): Snapshot {
    val pupils = (1..3).map { Pupil("s$it", alias("s$it")) }
    val hw = Homework("hw1", "口算练习", "2026-12-30", listOf(
        Mark("s1", "done", "fixed", "A"), Mark("s2", "miss", "pending", "C")))
    return Snapshot(3, Instant.now().toString(), true, "miss", "pending",
        listOf(Classroom("c1", "测试一班", pupils, listOf(hw)))).validate()
}

private fun publishFake(cloud: LinuxFakeCloud, snapshot: Snapshot?) {
    if (snapshot != null) {
        val bytes = Wire.encode(snapshot)
        cloud.files["snapshot-0.json"] = bytes
        cloud.files[Wire.MANIFEST] = Wire.encode(Manifest(snapshot.revision, 0, digest(bytes)))
    } else {
        cloud.files[Wire.MANIFEST] = Wire.encode(Manifest(4, -1, ""))
        cloud.files.remove("snapshot-0.json")
    }
}

private val rwx = setOf(PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_WRITE, PosixFilePermission.OWNER_EXECUTE)
private val rw = setOf(PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_WRITE)

fun main(args: Array<String>) {
    verifyLinuxDataHomeResolution()
    verifyCliProtocolAndConfigLifecycle()
    verifySubprocessStdio(args.firstOrNull()?.let(Path::of))
    println("PASS: Linux CLI entry, non-interactive refusal, verification, POSIX modes, session binding, revoke and clear")
}

private fun verifyLinuxDataHomeResolution() {
    val custom = Files.createTempDirectory("mcp-home-env-")
    try {
        check(linuxDataHome(overrideDir = custom.resolve("custom").toString(), propertyDir = "/ignored") ==
            custom.resolve("custom").toAbsolutePath().normalize())
        check(linuxDataHome(overrideDir = "  ", propertyDir = custom.resolve("prop").toString()).startsWith(custom))
        val fromJar = linuxDataHome(overrideDir = null, propertyDir = null,
            codeSource = LinuxMainMarker::class.java.protectionDomain.codeSource)
        check(fromJar.fileName.toString() == "data" && fromJar.parent.fileName.toString().isNotEmpty())
    } finally {
        Files.walk(custom).sorted(Comparator.reverseOrder()).forEach { Files.delete(it) }
    }
}

private fun verifyCliProtocolAndConfigLifecycle() {
    val dir = Files.createTempDirectory("linux-cli-test-")
    val posix = SimulatedPosix()
    val cloud = LinuxFakeCloud()
    publishFake(cloud, sampleSnapshot())
    val dataDir = dir.resolve("data")
    fun profile() = LinuxProfile(dataDir, { cloud }, posix)
    val usage = "Usage: ./homework-mcp configure | status | clear | serve"

    fun call(args: Array<String>, hasConsole: Boolean = true, prompt: ConsolePrompt = FakePrompt(emptyList(), null)): Triple<Int, String, String> {
        val out = ByteArrayOutputStream()
        val err = ByteArrayOutputStream()
        val code = runProfile(args, { profile() }, usage, "需要交互式终端。",
            PrintStream(err, true, "UTF-8"), PrintStream(out, true, "UTF-8"), prompt, { hasConsole })
        return Triple(code, out.toString("UTF-8"), err.toString("UTF-8"))
    }

    check(call(arrayOf("status")).let { it.first == 1 && it.second.isEmpty() && "尚未配置" in it.third })
    check(call(arrayOf("configure"), hasConsole = false).let { it.first == 1 && "交互式终端" in it.third })
    check(call(arrayOf("bad")).let { it.first == 1 && it.third.startsWith("Usage:") })

    // 验证失败时不写入配置，也不残留密码到输出。
    cloud.failure = DavError(401)
    val failed = call(arrayOf("configure"), prompt = FakePrompt(listOf("https://example.invalid/homework/", "reader"), "wrong-pass".toCharArray()))
    check(failed.first == 1 && failed.second.isEmpty() && Files.notExists(dataDir.resolve("config.json")))
    check("wrong-pass" !in failed.third)
    cloud.failure = null

    // 正常配置：根目录自动补全 mcp/，密码数组被清零。
    val password = "app-secret-pw".toCharArray()
    val configured = call(arrayOf("configure"), prompt = FakePrompt(listOf("https://example.invalid/homework/", "reader"), password))
    check(configured.first == 0) { configured.third }
    check(password.all { it == '\u0000' })
    check("未做静态加密" in configured.second && "app-secret-pw" !in configured.second)

    val configPath = dataDir.resolve("config.json")
    val cachePath = dataDir.resolve("snapshot.json")
    check(Files.exists(configPath) && Files.exists(cachePath))
    check(posix.read(dataDir) == rwx) { "data/ 必须为 0700" }
    check(posix.read(configPath) == rw) { "config.json 必须为 0600" }
    check(posix.read(cachePath) == rw) { "snapshot.json 必须为 0600" }

    val status = call(arrayOf("status"))
    check(status.first == 0 && status.third.isEmpty()) { "status failed: ${status.third}" }
    val statusJson = JsonParser.parseString(status.second).asJsonObject
    check(statusJson["class_count"].asInt == 1 && statusJson["source"].asString == "webdav") { status.second }
    check(statusJson["url"].asString == "https://example.invalid/homework/mcp/") { status.second }
    check(!status.second.contains("app-secret-pw"))

    // 权限过宽时拒绝读取本地配置。
    posix.set(configPath, rw + PosixFilePermission.GROUP_READ)
    check(call(arrayOf("status")).let { it.first == 1 && "chmod 600" in it.third })
    posix.set(configPath, rw)

    // 已打开的 stdio 会话在 reconfigure 后拒绝悄悄切换账号。
    val session = profile().session()
    check(session.load().data.revision == 3L)
    val protocol = Protocol(session, LINUX_VERSION)
    val init = protocol.respond("""{"jsonrpc":"2.0","id":1,"method":"initialize","params":{"protocolVersion":"2025-06-18"}}""")
    check(JsonParser.parseString(init).asJsonObject.getAsJsonObject("result").getAsJsonObject("serverInfo")["version"].asString == LINUX_VERSION)
    check(call(arrayOf("configure"), prompt = FakePrompt(listOf("https://example.invalid/homework/mcp/", "reader"), "app-secret-pw".toCharArray())).first == 0)
    check(runCatching { session.load() }.exceptionOrNull()?.message?.contains("重启 MCP 服务") == true)
    // 新会话正常工作。
    check(profile().session().load().data.revision == 3L)

    // 手机停止共享后立即拒绝，且清除本地快照缓存。
    publishFake(cloud, null)
    check(call(arrayOf("status")).let { it.first == 1 && "停止共享" in it.third })
    check(Files.notExists(cachePath))

    // 普通断网使用近 24 小时缓存，先恢复并产生缓存。
    publishFake(cloud, sampleSnapshot())
    check(call(arrayOf("status")).first == 0)
    cloud.failure = java.io.IOException("offline")
    check(call(arrayOf("status")).let { it.first == 0 && "\"source\":\"cache\"" in it.second.replace(" ", "") })
    cloud.failure = null

    // clear 只删除本地凭据和缓存，不碰其他持久文件。
    val keep = dataDir.resolve("keep.txt")
    Files.writeString(keep, "keep")
    val cleared = call(arrayOf("clear"))
    check(cleared.first == 0 && Files.notExists(configPath) && Files.notExists(cachePath) && Files.exists(keep))

    Files.walk(dir).sorted(Comparator.reverseOrder()).forEach { Files.delete(it) }
}

/**
 * 真实子进程 stdio 集成测试：模拟 Muse 作为父进程启动网关，通过 stdin/stdout 完成握手与查询。
 * 本机按平台选择入口：Linux 用 LinuxCli（POSIX 0600），Windows 用 MainKt（DPAPI）。
 */
fun verifySubprocessStdio(builtJar: Path?) {
    if (builtJar == null) return // Gradle 测试未传入独立发行 jar 时跳过
    check(Files.isRegularFile(builtJar)) { "Missing packaged jar: $builtJar" }

    // 1) 直接启动发行 jar（独立 lib 目录布局），未配置时 --help 可用、serve 握手成功且工具调用给出明确未配置提示。
    val layoutRoot = Files.createTempDirectory("pkg layout 测试 ")
    val libDir = layoutRoot.resolve("lib")
    val binDir = layoutRoot.resolve("bin")
    Files.createDirectories(libDir)
    Files.createDirectories(binDir)
    val deployedJar = libDir.resolve("homework-mcp.jar")
    Files.copy(builtJar, deployedJar)

    val javaBin = Path.of(System.getProperty("java.home"), "bin", if (System.getProperty("os.name").startsWith("Windows")) "java.exe" else "java")
    val mainClass = if (System.getProperty("os.name").startsWith("Windows")) "com.hwt.gateway.MainKt" else "com.hwt.gateway.LinuxCli"
    // Windows 的 MainKt 默认读 user.home/.homework-mcp，传独立 user.home 隔离真实用户配置。
    val fakeUserHome = layoutRoot.resolve("user home")
    Files.createDirectories(fakeUserHome)

    fun start(vararg cliArgs: String): Process = ProcessBuilder(javaBin.toString(), "-Dfile.encoding=UTF-8",
        "-Duser.home=${fakeUserHome.toString().replace('\\', '/')}", "-cp", "$libDir${java.io.File.separator}*", mainClass, *cliArgs)
        .directory(binDir.toFile()).redirectErrorStream(false).start()

    // --help
    val help = start("--help")
    val helpOutFuture = java.util.concurrent.CompletableFuture.supplyAsync { help.inputStream.bufferedReader(Charsets.UTF_8).readText() }
    val helpErrFuture = java.util.concurrent.CompletableFuture.supplyAsync { help.errorStream.bufferedReader(Charsets.UTF_8).readText() }
    val helpOk = help.waitFor(15, java.util.concurrent.TimeUnit.SECONDS)
    val helpText = helpOutFuture.get()
    val helpErr = helpErrFuture.get()
    check(helpOk && help.exitValue() == 0 && "Usage:" in helpText) { "help ok=$helpOk code=${if (help.isAlive) -1 else help.exitValue()} out=$helpText err=$helpErr" }

    // stdio：不同当前工作目录下启动，确认 stdout 只含 JSON-RPC。
    val proc = start("serve")
    val writer = proc.outputStream.bufferedWriter(Charsets.UTF_8)
    val reader = proc.inputReader(Charsets.UTF_8)
    fun send(line: String) { writer.write(line); writer.newLine(); writer.flush() }
    fun readReply(id: Int): com.google.gson.JsonObject {
        if (!proc.isAlive) error("Gateway exited before reply $id (code=${proc.exitValue()})")
        val line = reader.readLine() ?: error("Gateway closed stdout early")
        val obj = JsonParser.parseString(line).asJsonObject
        check(obj["jsonrpc"].asString == "2.0" && obj["id"].asInt == id) { line }
        return obj
    }
    try {
        send("""{"jsonrpc":"2.0","id":1,"method":"initialize","params":{"protocolVersion":"2025-06-18","capabilities":{},"clientInfo":{"name":"test-client","version":"1"}}}""")
        val initResult = readReply(1).getAsJsonObject("result")
        check(initResult.getAsJsonObject("serverInfo")["name"].asString == "homework")
        val expectedVersion = if (mainClass.endsWith("LinuxCli")) LINUX_VERSION else WINDOWS_VERSION
        check(initResult.getAsJsonObject("serverInfo")["version"].asString == expectedVersion)
        send("""{"jsonrpc":"2.0","method":"notifications/initialized"}""")
        send("""{"jsonrpc":"2.0","id":2,"method":"tools/list","params":{}}""")
        val tools = readReply(2).getAsJsonObject("result").getAsJsonArray("tools")
        check(tools.size() == 12) { "Expected 12 tools, got $tools" }
        send("""{"jsonrpc":"2.0","id":3,"method":"tools/call","params":{"name":"list_classes","arguments":{}}}""")
        val unconfiguredCall = readReply(3).getAsJsonObject("result")
        check(unconfiguredCall["isError"].asBoolean)
        writer.close()
        check(proc.waitFor(10, java.util.concurrent.TimeUnit.SECONDS) && proc.exitValue() == 0)
    } finally {
        proc.destroyForcibly()
    }

    Files.walk(layoutRoot).sorted(Comparator.reverseOrder()).forEach { Files.delete(it) }


    println("PASS: packaged fat JAR subprocess stdio handshake, 12 tools and clean shutdown")
}
