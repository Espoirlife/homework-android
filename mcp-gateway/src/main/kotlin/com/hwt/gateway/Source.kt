package com.hwt.gateway

import com.google.gson.Gson
import com.hwt.teacher.snapshot.*
import java.io.IOException
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.Path
import java.nio.file.StandardOpenOption.*
import java.nio.file.attribute.PosixFileAttributeView
import java.nio.file.attribute.PosixFilePermission
import java.time.Instant
import javax.net.ssl.SSLException

class UserError(message: String) : Exception(message)
data class Loaded(val data: Snapshot, val source: String)
fun interface Source { fun load(): Loaded }

/** POSIX 权限操作抽象，便于在非 POSIX 系统（如 NTFS）上用模拟后端验证权限规则。 */
internal interface PosixPermissions {
    fun supported(dir: Path): Boolean
    fun read(path: Path): Set<PosixFilePermission>
    fun write(path: Path, permissions: Set<PosixFilePermission>)
    fun createDir(path: Path)
}

internal object NioPosixPermissions : PosixPermissions {
    override fun supported(dir: Path): Boolean = try {
        Files.getFileAttributeView(dir, PosixFileAttributeView::class.java, NOFOLLOW_LINKS) != null
    } catch (_: Exception) { false }

    override fun read(path: Path): Set<PosixFilePermission> = Files.getPosixFilePermissions(path, NOFOLLOW_LINKS)
    override fun write(path: Path, permissions: Set<PosixFilePermission>) {
        Files.setPosixFilePermissions(path, permissions)
    }
    override fun createDir(path: Path) { Files.createDirectories(path) }
}

private val OWNER_ONLY_FILE = setOf(PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_WRITE)
private val OWNER_ONLY_DIR = setOf(PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_WRITE, PosixFilePermission.OWNER_EXECUTE)

enum class FileProtection { DPAPI, POSIX }

/**
 * DPAPI 模式用当前 Windows 用户的 CryptProtectData 保护；POSIX 模式用目录 0700、文件 0600 保护。
 * DPAPI 通过反射调用，POSIX 模式运行时完全不加载 JNA。
 */
class ProtectedFile internal constructor(
    private val path: Path,
    private val protection: FileProtection = FileProtection.DPAPI,
    private val posix: PosixPermissions = NioPosixPermissions,
    private val masterKey: (() -> ByteArray)? = null
) {
    constructor(path: Path, protection: FileProtection) : this(path, protection, NioPosixPermissions, null)
    internal constructor(path: Path, protection: FileProtection, posix: PosixPermissions) : this(path, protection, posix, null)
    private val isWindows = System.getProperty("os.name").startsWith("Windows")
    private val useDpapi = protection == FileProtection.DPAPI
    private val aad: String = path.fileName?.toString() ?: "data"

    init {
        if (useDpapi && !isWindows) throw UserError("DPAPI 仅支持 Windows；Linux 请使用 POSIX 权限模式。")
        if (!useDpapi && !posix.supported(requireNotNull(path.toAbsolutePath().normalize().parent))) {
            throw UserError("文件系统不支持 POSIX 权限，请把 homework-mcp 放在支持 chmod 的本地持久磁盘（如 ext4）。")
        }
    }

    fun read(): ByteArray? {
        if (!Files.exists(path, NOFOLLOW_LINKS)) return null
        if (!useDpapi) verifyPrivateFile(path)
        val bytes = Files.readAllBytes(path)
        if (useDpapi) return dpapi(false, bytes)
        val mk = masterKey?.invoke() ?: return bytes
        // 兼容旧版未加密的 .json 文件；正常新版 .enc 文件必须是 HMENC1 密文。
        if (bytes.size >= 6 && bytes.copyOfRange(0, 6).contentEquals("HMENC1".toByteArray(Charsets.US_ASCII))) {
            return try { ConfigEnvelope.decryptLocal(mk, aad, bytes) }
            catch (_: Exception) { throw UserError("本地加密文件解密失败（${path.fileName}），文件可能已损坏。请重新配置。") }
        }
        if (aad.endsWith(".enc")) throw UserError("本地加密文件格式异常（${path.fileName}），请重新配置。")
        return bytes
    }

    fun write(bytes: ByteArray) {
        if (useDpapi) {
            Files.createDirectories(path.parent)
            val tmp = Files.createTempFile(path.parent, "mcp-", ".tmp")
            try {
                Files.write(tmp, dpapi(true, bytes))
                Files.move(tmp, path, java.nio.file.StandardCopyOption.ATOMIC_MOVE, java.nio.file.StandardCopyOption.REPLACE_EXISTING)
            } finally { Files.deleteIfExists(tmp) }
            return
        }
        val payload = masterKey?.invoke()?.let { ConfigEnvelope.encryptLocal(it, aad, bytes) } ?: bytes
        createPrivateDirectory(path.parent, posix)
        val tmp = Files.createTempFile(path.parent, ".mcp-", ".tmp")
        try {
            posix.write(tmp, OWNER_ONLY_FILE)
            Files.write(tmp, payload)
            Files.move(tmp, path, java.nio.file.StandardCopyOption.ATOMIC_MOVE, java.nio.file.StandardCopyOption.REPLACE_EXISTING)
            posix.write(path, OWNER_ONLY_FILE)
        } finally { Files.deleteIfExists(tmp) }
    }

    fun clear() { Files.deleteIfExists(path) }

    private fun dpapi(protect: Boolean, bytes: ByteArray): ByteArray = try {
        val cls = Class.forName("com.sun.jna.platform.win32.Crypt32Util")
        val method = cls.getMethod(if (protect) "cryptProtectData" else "cryptUnprotectData", ByteArray::class.java)
        method.invoke(null, bytes) as ByteArray
    } catch (e: java.lang.reflect.InvocationTargetException) {
        val cause = e.targetException
        throw if (cause is RuntimeException) cause else IllegalStateException("DPAPI operation failed", cause)
    }

    private fun verifyPrivateFile(file: Path) {
        val perms = try { posix.read(file) } catch (_: UnsupportedOperationException) {
            throw UserError("无法验证本地文件权限，请检查文件系统。")
        }
        if (!Files.isRegularFile(file, NOFOLLOW_LINKS) || perms.any { it != PosixFilePermission.OWNER_READ && it != PosixFilePermission.OWNER_WRITE }) {
            throw UserError("本地文件权限不安全：${file.fileName} 只允许所有者读写，请执行 chmod 600 后重试。")
        }
    }

    companion object {
        fun supportsPosix(dir: Path): Boolean = NioPosixPermissions.supported(dir)
        fun createPrivateDirectory(dir: Path) = createPrivateDirectory(dir, NioPosixPermissions)

        /** 逐级创建缺失目录（0700），并把目标目录收紧为 0700，不改动已存在的上级目录权限。 */
        internal fun createPrivateDirectory(dir: Path, posix: PosixPermissions) {
            val absolute = dir.toAbsolutePath().normalize()
            if (Files.exists(absolute, NOFOLLOW_LINKS)) {
                if (posix.read(absolute) != OWNER_ONLY_DIR) posix.write(absolute, OWNER_ONLY_DIR)
                return
            }
            val parent = requireNotNull(absolute.parent)
            if (!Files.exists(parent, NOFOLLOW_LINKS)) createPrivateDirectory(parent, posix)
            posix.createDir(absolute)
            posix.write(absolute, OWNER_ONLY_DIR)
        }
    }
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
