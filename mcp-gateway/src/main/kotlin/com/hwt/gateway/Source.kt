package com.hwt.gateway

import com.google.gson.Gson
import com.hwt.teacher.snapshot.*
import com.sun.jna.platform.win32.Crypt32Util
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption.*
import java.time.Instant
import javax.net.ssl.SSLException

class UserError(message: String) : Exception(message)
data class Loaded(val data: Snapshot, val source: String)
fun interface Source { fun load(): Loaded }

/** 配置和离线数据均由当前 Windows 用户的 DPAPI 保护。 */
class ProtectedFile(private val path: Path) {
    fun read(): ByteArray? = if (Files.exists(path)) Crypt32Util.cryptUnprotectData(Files.readAllBytes(path)) else null
    fun write(bytes: ByteArray) {
        Files.createDirectories(path.parent)
        val tmp = Files.createTempFile(path.parent, "mcp-", ".tmp")
        try {
            Files.write(tmp, Crypt32Util.cryptProtectData(bytes))
            Files.move(tmp, path, ATOMIC_MOVE, REPLACE_EXISTING)
        } finally { Files.deleteIfExists(tmp) }
    }
    fun clear() { Files.deleteIfExists(path) }
}

data class Config(val url: String, val user: String, val password: String, val profile: String)
private data class Cached(val profile: String, val checked: Long, val manifest: Manifest, val data: Snapshot)

class WebdavSource(
    private val remote: SnapshotReader, private val profile: String, private val file: ProtectedFile?,
    private val clock: () -> Long = System::currentTimeMillis
) : Source {
    private val gson = Gson()
    private var cache: Cached? = runCatching {
        file?.read()?.let { gson.fromJson(it.decodeToString(), Cached::class.java) }
            ?.takeIf { it.profile == profile }?.also { it.data.validate() }
    }.getOrNull()

    internal fun persistTo(target: ProtectedFile) {
        target.write(gson.toJson(checkNotNull(cache)).toByteArray())
    }

    private fun invalidate() {
        cache = null
        file?.clear()
    }

    override fun load(): Loaded {
        try {
            val m = Wire.manifest(remote.read(Wire.MANIFEST))
            if (m.revoked) throw UserError("手机已停止共享，请在 APP 中重新授权。")
            val previous = cache
            if (previous?.manifest != m) invalidate() // 已看到新版本，下载失败也不能返回旧权限的数据
            val snapshot = cache?.data ?: Wire.snapshot(remote.read(m.filename), m)
            val now = clock()
            if (previous?.manifest != m || now - previous.checked > 60_000) {
                val updated = Cached(profile, now, m, snapshot)
                file?.write(gson.toJson(updated).toByteArray())
                cache = updated
            }
            return Loaded(snapshot, "webdav")
        } catch (e: Exception) {
            if (e is IOException && e !is DavError && e !is SSLException) {
                val old = cache
                if (old != null && clock() - old.checked in 0L until 86_400_000L) return Loaded(old.data, "cache")
                invalidate()
                throw UserError(if (file == null) "无法连接 WebDAV，请检查网络和服务器地址后重试。"
                    else "无法连接 WebDAV，也没有 24 小时内验证的本地缓存。请检查网络。")
            }
            invalidate()
            throw when (e) {
                is UserError -> e
                is DavError -> UserError(when (e.status) {
                    401, 403 -> "认证失败或无读取权限（${e.status}），请检查用户名、应用密码和目录授权。"
                    404 -> "找不到快照（404）。请检查数据目录，并在手机「MCP 数据服务」中开启并同步。"
                    else -> "WebDAV 返回 HTTP ${e.status}，请检查服务器和目录地址，不支持重定向。"
                })
                is SSLException -> UserError("WebDAV TLS 校验失败。")
                else -> UserError("快照版本、完整性或本地缓存异常，请重新同步。")
            }
        }
    }
}

fun Loaded.metadata(): Map<String, Any> {
    val minutes = (Instant.now().epochSecond - Instant.parse(data.generatedAt).epochSecond) / 60
    return mapOf("source" to source, "realtime" to false, "data_time" to data.generatedAt,
        "revision" to data.revision, "anonymous" to data.anonymous, "age_minutes" to minutes,
        "stale" to (source == "cache" || minutes !in 0..1440),
        "notice" to if (source == "cache") "离线缓存，可能已过期，回答时注明时间。" else "非实时数据，回答时注明快照时间。")
}
