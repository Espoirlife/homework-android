package com.hwt.gateway

import com.google.gson.JsonParser
import com.hwt.teacher.snapshot.*
import java.io.IOException
import java.nio.file.Files
import java.time.Instant

private class FakeCloud : SnapshotWriter {
    val files = mutableMapOf<String, ByteArray>()
    var fail: Exception? = null
    var interruptPublish = false
    var downloads = 0
    override fun prepare() = Unit
    override fun put(name: String, bytes: ByteArray) {
        if (name == Wire.MANIFEST && interruptPublish) throw IOException()
        files[name] = bytes
    }
    override fun remove(name: String) { files.remove(name) }
    override fun read(name: String): ByteArray {
        fail?.let { throw it }
        if (name != Wire.MANIFEST) downloads++
        return files[name] ?: throw DavError(404)
    }
}

private fun verifyProfile(cloud: FakeCloud, data: Snapshot) {
    val dir = Files.createTempDirectory("profile-test-")
    val profile = WindowsProfile(dir) { cloud }
    val second = WindowsProfile(dir) { cloud }
    val url = "https://example.invalid/mcp/"
    val credentials = dir.resolve("config.dpapi")
    val snapshot = dir.resolve("snapshot.dpapi")
    // v0.1.0 加密配置结构，独立于新版写入函数。
    ProtectedFile(credentials).write("""{"url":"$url","user":"old","password":"example","profile":"old-id"}""".toByteArray())
    check(profile.account() == Account(url, "old"))
    val openClient = second.session()
    check(openClient.load().data == data)
    val saved = Files.readAllBytes(credentials)
    val cached = Files.readAllBytes(snapshot)
    for (error in listOf(DavError(401), IOException(), javax.net.ssl.SSLException("invalid"))) {
        cloud.fail = error
        check(runCatching { profile.verifyAndSave(url, "new", "test".toCharArray()) }.isFailure)
        check(saved.contentEquals(Files.readAllBytes(credentials)) && cached.contentEquals(Files.readAllBytes(snapshot)))
    }
    cloud.fail = null
    profile.verifyAndSave(url, "new", "test".toCharArray())
    check(second.account() == Account(url, "new"))
    check(runCatching { openClient.load() }.exceptionOrNull() is UserError)
    check(runCatching { second.loadFor(Account(url, "old")) }.exceptionOrNull() is UserError)
    cloud.fail = IOException()
    check(second.load().source == "cache")
    Files.write(snapshot, cached)
    check(runCatching { profile.load() }.isFailure) // 不接受旧 profile 的缓存
    cloud.fail = null
    second.load()
    profile.clear()
    check(runCatching { second.load() }.isFailure && !Files.exists(credentials) && !Files.exists(snapshot))
    Files.delete(dir.resolve("profile.lock"))
    Files.delete(dir)
    cloud.downloads = 0
    println("PASS: legacy DPAPI configuration, rejected edits, immediate cache, account isolation and clear")
}

fun main() {
    val pupils = (1..4).map { Pupil("p$it", alias("p$it")) }
    val a = Homework("a1", "测试作业", "2026-12-01", listOf(
        Mark("p1", "done", "fixed", "A"), Mark("p2", "partial", "pending", "C"), Mark("p3", "miss", "pending", "")))
    val data = Snapshot(1, Instant.now().toString(), true, "miss", "pending", listOf(
        Classroom("c1", "测试班", pupils, listOf(a, Homework("a2", "第二份", "2026-12-02", emptyList())))))
    verifyDavRequests(data)
    val cloud = FakeCloud()
    publish(cloud, 1, data, true)
    check(DavStore.directory("https://example.invalid/path/mcp/").newBuilder().addPathSegment(Wire.MANIFEST).build().encodedPath == "/path/mcp/manifest.json")
    check(runCatching { DavStore.directory("http://example.invalid/") }.isFailure)
    check(runCatching { Wire.snapshot("{\"format\":\"hwt-backup\",\"version\":1}".toByteArray()) }.isFailure)
    val bad = data.copy(classes = listOf(data.classes.single().copy(students = pupils.drop(1))))
    check(runCatching { bad.validate() }.isFailure)
    check(runCatching { data.copy(classes = listOf(data.classes.single().copy(students = listOf(Pupil("p1", "真名"))))).validate() }.isFailure)
    val temp = Files.createTempDirectory("homework-smoke-")
    val file = if (System.getProperty("os.name").startsWith("Windows")) ProtectedFile(temp.resolve("cache")) else null
    var now = 1L
    fun gateway() = WebdavSource(cloud, "test", file) { now }
    check(dataDirectory("  https://example.invalid/班 级/// ") == "https://example.invalid/%E7%8F%AD%20%E7%BA%A7/mcp/")
    check(dataDirectory("https://example.invalid/mcp/") == dataDirectory("https://example.invalid"))
    for (invalid in listOf("http://test", "https:///test", "https://a:b@test", "https://test?x", "https://test#x")) {
        check(runCatching { dataDirectory(invalid) }.exceptionOrNull() is UserError)
    }
    if (file != null) verifyProfile(cloud, data)
    val source = gateway()
    val protocol = Protocol(source)
    fun rpc(method: String, params: String = "{}") = JsonParser.parseString(protocol.respond(
        """{"jsonrpc":"2.0","id":1,"method":"$method","params":$params}""")).asJsonObject
    check(rpc("tools/list").has("error"))
    check(rpc("initialize", """{"protocolVersion":"2025-06-18"}""").has("result"))
    check(protocol.respond("""{"jsonrpc":"2.0","method":"notifications/initialized"}""") == null)
    check(rpc("tools/list").getAsJsonObject("result").getAsJsonArray("tools").size() == 12)
    fun invoke(name: String, args: String) = rpc("tools/call", """{"name":"$name","arguments":$args}""")
    fun call(name: String, args: String = """{"assignment_id":"a1"}""") = invoke(name, args).let {
        val r = it.getAsJsonObject("result")
        check(!r["isError"].asBoolean) { it }
        JsonParser.parseString(r.getAsJsonArray("content")[0].asJsonObject["text"].asString).asJsonObject.getAsJsonObject("data")
    }
    check(call("get_service_status", "{}")["read_only"].asBoolean)
    check(call("list_classes", "{}")["total"].asInt == 1)
    check(call("list_students", """{"class_id":"c1","limit":1}""")["has_more"].asBoolean)
    check(call("list_assignments", """{"class_id":"c1","to":"2026-12-01"}""")["total"].asInt == 1)
    check(call("get_assignment_detail")["total"].asInt == 4)
    check(call("get_assignment_statistics").getAsJsonObject("stats")["rate"].asInt == 50)
    check(call("get_class_statistics", """{"class_id":"c1"}""").getAsJsonObject("stats")["rate"].asInt == 25)
    check(call("get_student_report", """{"class_id":"c1","student_id":"p2"}""")["unrecorded"].asInt == 1)
    check(call("get_missing_students").getAsJsonArray("items")[0].asJsonObject["student_id"].asString == "p3")
    check(call("get_unrecorded_students")["total"].asInt == 1)
    check(call("get_pending_corrections")["total"].asInt == 3)
    check(call("get_grade_distribution")["ungraded"].asInt == 2)
    check(invoke("list_students", """{"class_id":"other"}""").getAsJsonObject("result")["isError"].asBoolean)
    check(invoke("list_classes", """{"limit":-1}""").getAsJsonObject("result")["isError"].asBoolean)
    check(invoke("update_record", "{}").has("error"))
    check(cloud.downloads == 1)
    cloud.interruptPublish = true
    check(runCatching { publish(cloud, 2, data.copy(revision = 2), false) }.isFailure)
    check(source.load().data.revision == 1L)
    cloud.interruptPublish = false
    publish(cloud, 2, data.copy(revision = 2, defaultCompletion = "done"), false)
    check(call("get_assignment_statistics").getAsJsonObject("stats")["rate"].asInt == 75)
    cloud.fail = IOException()
    check(source.load().source == "cache")
    if (file != null) check(gateway().load().source == "cache")
    now += 86_400_000
    check(runCatching { source.load() }.isFailure)
    cloud.fail = null
    source.load()
    cloud.fail = DavError(403)
    check(runCatching { source.load() }.isFailure)
    cloud.fail = IOException()
    check(runCatching { source.load() }.isFailure)
    cloud.fail = null
    source.load()
    publish(cloud, 3, null, true)
    check(runCatching { source.load() }.isFailure)
    check(cloud.files.keys == setOf(Wire.MANIFEST))
    check(file?.read() == null)
    Files.delete(temp)
    println("PASS: 12 tools, validation, pagination, statistics, interrupted publish, revision, cache, expiry, 403, revocation; DPAPI=${file != null}")
}
