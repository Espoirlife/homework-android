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

interface ProfileHandle {
    fun account(): Account?
    fun load(): Loaded
    fun verifyAndSave(directory: String, username: String, password: CharArray): Loaded
    fun session(): Source
    fun clear()
    fun isDpapi(): Boolean
}

/** 两个平台共用配置校验、会话绑定、加锁和缓存规则；只有 ProtectedFile 的存储保护不同。 */
abstract class ProfileBase internal constructor(
    private val home: Path,
    private val credentials: ProtectedFile,
    private val cache: ProtectedFile,
    private val reader: (Config) -> SnapshotReader = { DavStore(it.url, it.user, it.password) }
) : ProfileHandle {
    private val gson = Gson()

    protected abstract fun cannotRead(): String
    protected abstract fun notConfigured(): String

    protected open fun createHome() {
        Files.createDirectories(home)
    }

    // 串行化多进程的清单检查及缓存更新。旧网关不能在清除或撤销之后写回过时缓存。
    private fun <T> exclusive(block: () -> T): T {
        createHome()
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
            requireNotNull(c)
            DavStore.directory(c.url)
            require(c.user.isNotBlank() && c.password.isNotEmpty() && c.profile.isNotBlank())
        } }
    } catch (e: UserError) {
        throw e
    } catch (_: Exception) {
        throw UserError(cannotRead())
    }

    override fun account(): Account? = read()?.let { Account(it.url, it.user) }

    override fun verifyAndSave(directory: String, username: String, password: CharArray): Loaded {
        val config = try {
            if (username.isBlank() || password.isEmpty()) throw UserError("请填写用户名和应用密码。")
            Config(dataDirectory(directory), username.trim(), String(password), UUID.randomUUID().toString())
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

    private fun configured() = read() ?: throw UserError(notConfigured())

    /** 已打开的客户端不能在下一条查询时悄悄切换到新账号。 */
    override fun session(): Source {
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

    override fun clear() = exclusive { cache.clear(); credentials.clear() }
}
