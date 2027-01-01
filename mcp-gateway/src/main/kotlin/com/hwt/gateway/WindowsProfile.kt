package com.hwt.gateway

import com.google.gson.Gson
import com.hwt.teacher.snapshot.DavStore
import com.hwt.teacher.snapshot.SnapshotReader
import java.nio.channels.FileChannel
import java.nio.channels.OverlappingFileLockException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardOpenOption.*
import java.util.UUID

const val WINDOWS_VERSION = "0.2.0"

data class Account(val directory: String, val user: String)

/** 表单可以填发布目录或 mcp/。旧版配置和 CLI 的目录始终按原值使用。 */
fun dataDirectory(input: String): String {
    val url = input.trim().trimEnd('/')
    if (!url.startsWith("https://", ignoreCase = true) || url.getOrNull(8) == '/' ||
        url.any { it.isISOControl() || it == '\\' } || '@' in url.drop(8).substringBefore('/')) {
        throw UserError("请输入完整的 HTTPS 地址，不要在地址中填写账号或密码。")
    }
    val root = try { DavStore.directory(url) } catch (_: IllegalArgumentException) {
        throw UserError("地址无效，请检查服务器、端口和目录，去掉查询参数或锚点。")
    }
    return if (root.pathSegments.dropLast(1).lastOrNull() == "mcp") root.toString()
        else root.newBuilder().addPathSegment("mcp").addPathSegment("").build().toString()
}

class WindowsProfile(
    private val home: Path = Path.of(System.getProperty("user.home"), ".homework-mcp"),
    private val reader: (Config) -> SnapshotReader = { DavStore(it.url, it.user, it.password) }
) : Source {
    private val credentials = ProtectedFile(home.resolve("config.dpapi"))
    private val cache = ProtectedFile(home.resolve("snapshot.dpapi"))
    private val gson = Gson()

    // 串行化多进程的清单检查及缓存更新。旧网关不能在清除或撤销之后写回过时缓存。
    private fun <T> exclusive(block: () -> T): T {
        Files.createDirectories(home)
        FileChannel.open(home.resolve("profile.lock"), CREATE, WRITE).use { channel ->
            repeat(100) {
                val lock = try { channel.tryLock() } catch (_: OverlappingFileLockException) { null }
                if (lock != null) return lock.use { block() }
                Thread.sleep(50)
            }
            throw UserError("其他网关正在读取数据，请稍后重试。")
        }
    }

    private fun read(): Config? = try {
        credentials.read()?.let { gson.fromJson(it.decodeToString(), Config::class.java).also { c ->
            DavStore.directory(c.url)
            require(c.user.isNotBlank() && c.password.isNotEmpty() && c.profile.isNotBlank())
        } }
    } catch (_: Exception) {
        throw UserError("无法读取加密配置。请使用原 Windows 账号，或重新验证并保存。")
    }

    fun account(): Account? = read()?.let { Account(it.url, it.user) }

    fun verifyAndSave(directory: String, username: String, password: CharArray): Loaded {
        val config = try {
            if (username.isBlank() || password.isEmpty()) throw UserError("请填写用户名和应用密码。")
            Config(DavStore.directory(directory).toString(), username.trim(), String(password), UUID.randomUUID().toString())
        } finally { password.fill('\u0000') }
        // 探测时隔离旧账号的缓存，禁止离线验证。只在远端快照校验通过后替换配置。
        val probe = WebdavSource(reader(config), config.profile, null)
        val loaded = probe.load()
        exclusive {
            credentials.write(gson.toJson(config).toByteArray())
            try { probe.persistTo(cache) } catch (_: Exception) {
                throw UserError("配置已保存，但未能更新缓存。请检查磁盘空间和权限，再重新检测。")
            }
        }
        return loaded
    }

    override fun load(): Loaded = loadFor(null)

    fun loadFor(expected: Account?): Loaded = exclusive {
        val c = configured()
        if (expected != null && Account(c.url, c.user) != expected) throw UserError("其他窗口已更改配置，请重新打开助手。")
        WebdavSource(reader(c), c.profile, cache).load()
    }

    private fun configured() = read() ?: throw UserError("尚未配置。请打开作业统计 MCP 助手或运行 Homework-MCP.exe configure。")

    /** 已打开的客户端不能在下一条查询时悄悄切换到新账号。 */
    fun session(): Source {
        var bound: String? = null
        return Source {
            exclusive {
                val c = configured()
                if (bound != null && bound != c.profile) throw UserError("本地配置已更新，请重启 MCP 服务。")
                bound = c.profile
                WebdavSource(reader(c), c.profile, cache).load()
            }
        }
    }

    fun clear() = exclusive { cache.clear(); credentials.clear() }
}
