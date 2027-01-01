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
    verifyPlaintextMigration()
    verifyCrossPlatformEndToEnd()
    verifySubprocessStdio(args.firstOrNull()?.let(Path::of))
    println("PASS: Linux CLI entry, non-interactive refusal, verification, encryption, public-key import, migration")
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
    val usage = "Usage: ./homework-mcp configure | pubkey | import --file <密文文件> | import --stdin | status | clear | serve"

    fun call(args: Array<String>, hasConsole: Boolean = true, prompt: ConsolePrompt = FakePrompt(emptyList(), null), stdin: String = ""): Triple<Int, String, String> {
        val out = ByteArrayOutputStream()
        val err = ByteArrayOutputStream()
        val code = runProfile(args, { profile() }, usage, "需要交互式终端。",
            PrintStream(err, true, "UTF-8"), PrintStream(out, true, "UTF-8"), prompt, { hasConsole }, stdin = { stdin })
        return Triple(code, out.toString("UTF-8"), err.toString("UTF-8"))
    }

    check(call(arrayOf("status")).let { it.first == 1 && it.second.isEmpty() && "尚未配置" in it.third })
    check(call(arrayOf("configure"), hasConsole = false).let { it.first == 1 && "交互式终端" in it.third })
    check(call(arrayOf("bad")).let { it.first == 1 && it.third.startsWith("Usage:") })

    // 验证失败时不写入配置，也不残留密码到输出。
    cloud.failure = DavError(401)
    val failed = call(arrayOf("configure"), prompt = FakePrompt(listOf("https://example.invalid/homework/", "reader"), "wrong-pass".toCharArray()))
    check(failed.first == 1 && failed.second.isEmpty() && Files.notExists(dataDir.resolve("config.enc")))
    check("wrong-pass" !in failed.third)
    cloud.failure = null

    // 正常配置：根目录自动补全 mcp/，密码数组被清零。
    val password = "app-secret-pw".toCharArray()
    val configured = call(arrayOf("configure"), prompt = FakePrompt(listOf("https://example.invalid/homework/", "reader"), password))
    check(configured.first == 0) { configured.third }
    check(password.all { it == '\u0000' })
    check("AES-256-GCM" in configured.second && "app-secret-pw" !in configured.second)

    val configPath = dataDir.resolve("config.enc")
    val cachePath = dataDir.resolve("snapshot.enc")
    check(Files.exists(configPath) && Files.exists(cachePath))
    check(posix.read(dataDir) == rwx) { "data/ 必须为 0700" }
    check(posix.read(configPath) == rw) { "config.enc 必须为 0600" }
    check(posix.read(cachePath) == rw) { "snapshot.enc 必须为 0600" }
    // 落盘文件必须是加密内容，不含明文密码与快照字段。
    check(!String(Files.readAllBytes(configPath), Charsets.ISO_8859_1).contains("app-secret-pw"))
    check(!String(Files.readAllBytes(cachePath), Charsets.ISO_8859_1).contains("测试一班"))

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

    // ---- 公钥加密导入：pubkey 输出公钥/指纹，import 解密并加密保存，防重放与错误密钥 ----
    val pub = call(arrayOf("pubkey"))
    check(pub.first == 0 && "HMKP1:" in pub.second && "指纹:" in pub.second) { pub.second + pub.third }
    val identity = profile().publicIdentity()
    val now = System.currentTimeMillis() / 1000L
    fun payload(expIn: Long = 3600, jti: String = ConfigEnvelope.newJti(), pwd: String = "import-pass-1") =
        ConfigEnvelope.Payload("https://example.invalid/homework/", "reader", pwd, now - 5, now + expIn, jti)
    val token = ConfigEnvelope.encrypt(payload(), identity)

    val imported = call(arrayOf("import", "--stdin"), stdin = token)
    check(imported.first == 0 && "OK. 1 class(es)" in imported.second && "import-pass-1" !in imported.second) { imported.second + imported.third }
    check(Files.exists(configPath) && !String(Files.readAllBytes(configPath), Charsets.ISO_8859_1).contains("import-pass-1"))
    val afterImport = call(arrayOf("status"))
    check(afterImport.first == 0 && "\"url\":\"https://example.invalid/homework/mcp/\"".replace(" ", "") in afterImport.second.replace(" ", "")) { afterImport.second }

    // 同一密文第二次导入应被防重放拒绝，且不改变现有配置。
    val replay = call(arrayOf("import", "--stdin"), stdin = token)
    check(replay.first == 1 && "已经导入过" in replay.third) { replay.third }

    // 发给别的云电脑公钥的密文应被拒绝。
    val other = ConfigEnvelope.identity(ConfigEnvelope.generateKeyPair())
    val wrongTarget = ConfigEnvelope.encrypt(payload(), other)
    val wrong = call(arrayOf("import", "--stdin"), stdin = wrongTarget)
    check(wrong.first == 1 && "不是发给本台云电脑" in wrong.third) { wrong.third }

    // 过期密文、被篡改密文应被拒绝（用过去的“当前时间”加密，使其在真实 now 下已过期）。
    val expiredPayload = ConfigEnvelope.Payload("https://example.invalid/homework/", "reader", "pw", now - 100, now - 10, ConfigEnvelope.newJti())
    val expired = ConfigEnvelope.encrypt(expiredPayload, identity, nowSeconds = now - 100)
    check(call(arrayOf("import", "--stdin"), stdin = expired).let { it.first == 1 && "已过期" in it.third })
    val tampered = token.dropLast(4) + (if (token.endsWith("AAAA")) "BBBB" else "AAAA")
    check(call(arrayOf("import", "--stdin"), stdin = tampered).first == 1)

    // 通过 --file 从临时文件导入并删除文件（模拟手机密文经 Agent 落盘）。
    val tmpToken = dir.resolve("token.txt")
    Files.writeString(tmpToken, "请导入以下配置：\n${ConfigEnvelope.encrypt(payload(jti = ConfigEnvelope.newJti()), identity)}\n")
    val viaFile = call(arrayOf("import", "--file", tmpToken.toString()))
    check(viaFile.first == 0 && "OK. 1 class(es)" in viaFile.second) { viaFile.second + viaFile.third }
    check(call(arrayOf("import", "--file", dir.resolve("missing.txt").toString())).first == 1)

    Files.walk(dir).sorted(Comparator.reverseOrder()).forEach { Files.delete(it) }
}

/** 旧版明文 config.json/snapshot.json 首次访问时自动加密迁移并删除明文。 */
private fun verifyPlaintextMigration() {
    val dir = Files.createTempDirectory("linux-migrate-test-")
    val posix = SimulatedPosix()
    val cloud = LinuxFakeCloud()
    publishFake(cloud, sampleSnapshot())
    val dataDir = dir.resolve("data")
    Files.createDirectories(dataDir)
    val legacyConfig = dataDir.resolve("config.json")
    val legacySnapshot = dataDir.resolve("snapshot.json")
    // 旧版数据：直接写入明文配置与缓存，并登记权限模型。
    val cfg = """{"url":"https://example.invalid/homework/mcp/","user":"reader","password":"legacy-pass","profile":"legacy-1"}"""
    Files.writeString(legacyConfig, cfg)
    Files.writeString(legacySnapshot, """{"profile":"legacy-1","checked":${System.currentTimeMillis()},"manifest":{"revision":3,"slot":0,"sha256":"${"0".repeat(64)}"},"data":{}}""")
    posix.set(dataDir, rwx)
    posix.set(legacyConfig, rw)
    posix.set(legacySnapshot, rw)
    val profile = LinuxProfile(dataDir, { cloud }, posix)
    // 触发迁移：status 走 load → 在线读取失败时回退缓存（此缓存校验失败会报错，只要迁移发生即可）。
    runCatching { profile.load() }
    check(Files.notExists(legacyConfig) && Files.notExists(legacySnapshot)) { "旧明文文件应已删除" }
    check(Files.exists(dataDir.resolve("config.enc")) && Files.exists(dataDir.resolve("snapshot.enc")))
    check(!String(Files.readAllBytes(dataDir.resolve("config.enc")), Charsets.ISO_8859_1).contains("legacy-pass"))
    posix.set(dataDir.resolve("config.enc"), rw)
    posix.set(dataDir.resolve("snapshot.enc"), rw)
    // 迁移后仍可正常解密读取账号信息。
    check(profile.account()?.user == "reader")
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

/** 完整闭环：CloudConfigBuilder（手机端逻辑）→ Agent 指令文本 → LinuxProfile.importToken（云电脑）→ 加密落盘。 */
private fun verifyCrossPlatformEndToEnd() {
    val dir = Files.createTempDirectory("cross-platform-e2e-")
    val posix = SimulatedPosix()
    val cloud = LinuxFakeCloud()
    publishFake(cloud, sampleSnapshot())
    val dataDir = dir.resolve("data")
    fun profile() = LinuxProfile(dataDir, { cfg: Config ->
        // 严格验证 Linux 端解密出来的账号密码与手机输入的一致，否则模拟 401。
        if (cfg.user != "phone-reader" || cfg.password != "TopSecretAppPw!123") throw DavError(401)
        cloud
    }, posix)

    // 1) 云电脑生成公钥
    val pubOut = ByteArrayOutputStream()
    runProfile(arrayOf("pubkey"), { profile() }, "usage", "tty",
        PrintStream(ByteArrayOutputStream(), true, "UTF-8"), PrintStream(pubOut, true, "UTF-8"))
    val pubText = pubOut.toString("UTF-8")
    val pubToken = pubText.lineSequence().first { "HMKP1:" in it }.substringAfter("公钥: ").trim()

    // 2) 手机端用公钥加密当前 WebDAV 配置
    val now = System.currentTimeMillis() / 1000L
    val built = com.hwt.teacher.snapshot.CloudConfigBuilder.encrypt(
        publicToken = pubToken,
        webdavUrl = "https://dav.example.org/teacher/homework/",
        username = "phone-reader",
        password = "TopSecretAppPw!123",
        ttlSeconds = 3600,
        nowSeconds = now
    )
    check(built.directory == "https://dav.example.org/teacher/homework/mcp/") { built.directory }

    // 3) 生成给 Agent 的指令：绝不能包含密码、用户名或 WebDAV 明文地址
    val instruction = com.hwt.teacher.snapshot.CloudConfigBuilder.agentInstruction(built.token, "/workspace/homework-mcp")
    check("TopSecretAppPw!123" !in instruction) { "密码泄露到指令文本" }
    check("phone-reader" !in instruction) { "用户名泄露到指令文本" }
    check("dav.example.org" !in instruction) { "WebDAV 地址明文泄露到指令文本" }
    check("HMCP1." in instruction && "/workspace/homework-mcp/homework-mcp import --file" in instruction)

    // 4) 云电脑通过 CLI import --stdin 接收整段指令文本（其中嵌着密文），应正确解密、验证并保存
    val impOut = ByteArrayOutputStream()
    val impErr = ByteArrayOutputStream()
    val rc = runProfile(arrayOf("import", "--stdin"), { profile() }, "usage", "tty",
        PrintStream(impErr, true, "UTF-8"), PrintStream(impOut, true, "UTF-8"), stdin = { instruction })
    check(rc == 0) { "import failed: ${impErr.toString("UTF-8")}" }
    check("OK. 1 class(es)" in impOut.toString("UTF-8"))
    check("TopSecretAppPw!123" !in impOut.toString("UTF-8"))
    check(!String(Files.readAllBytes(dataDir.resolve("config.enc")), Charsets.ISO_8859_1).contains("TopSecretAppPw!123"))

    // 5) 全新实例（模拟重启后 Muse 拉起 serve）能读取已加密保存的配置并查询 12 个工具
    val protocol = Protocol(profile().session(), LINUX_VERSION)
    protocol.respond("""{"jsonrpc":"2.0","id":1,"method":"initialize","params":{"protocolVersion":"2025-06-18"}}""")
    val reply = JsonParser.parseString(protocol.respond("""{"jsonrpc":"2.0","id":2,"method":"tools/call","params":{"name":"list_classes","arguments":{}}}""")).asJsonObject
    val result = reply.getAsJsonObject("result")
    check(!result["isError"].asBoolean) { result }
    val payloadText = result.getAsJsonArray("content")[0].asJsonObject["text"].asString
    check("TopSecretAppPw!123" !in payloadText)
    check(JsonParser.parseString(payloadText).asJsonObject.getAsJsonObject("data")["total"].asInt == 1)

    Files.walk(dir).sorted(Comparator.reverseOrder()).forEach { Files.delete(it) }
    println("PASS: cross-platform CloudConfigBuilder -> Agent instruction -> Linux import -> encrypted serve")
}
