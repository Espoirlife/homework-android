package com.hwt.gateway

import com.google.gson.Gson
import com.hwt.teacher.snapshot.ConfigEnvelope
import com.hwt.teacher.snapshot.DavStore
import com.hwt.teacher.snapshot.SnapshotReader
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.Path
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING
import java.nio.file.attribute.PosixFilePermission
import java.nio.file.attribute.PosixFilePermissions
import java.security.KeyFactory
import java.security.KeyPair
import java.security.spec.PKCS8EncodedKeySpec
import java.security.spec.X509EncodedKeySpec
import java.util.Base64
import java.util.UUID

const val LINUX_VERSION = "0.3.0"

/**
 * Linux CLI 持久化存储：
 * - identity.key（EC P-256 身份私钥）与 master.key（AES-256-GCM 主密钥）本地生成、0600 保护，从不外发；
 * - config.enc / snapshot.enc 用主密钥 AES-256-GCM 加密落盘，WebDAV 密码与快照缓存不再明文保存；
 * - 兼容旧版明文 config.json / snapshot.json：首次访问时在锁内加密迁移并删除明文文件。
 */
class LinuxProfile internal constructor(
    home: Path,
    reader: (Config) -> SnapshotReader,
    private val posixOps: PosixPermissions
) : ProfileBase(
    home,
    ProtectedFile(home.resolve("config.enc"), FileProtection.POSIX, posixOps, { KeyMaterial.load(home, posixOps).second }),
    ProtectedFile(home.resolve("snapshot.enc"), FileProtection.POSIX, posixOps, { KeyMaterial.load(home, posixOps).second }),
    reader
) {
    private val home = home

    constructor(home: Path, reader: (Config) -> SnapshotReader = { DavStore(it.url, it.user, it.password) }) :
        this(home, reader, NioPosixPermissions)

    init {
        var ancestor: Path? = home.toAbsolutePath().normalize()
        while (ancestor != null && Files.notExists(ancestor)) ancestor = ancestor.parent
        if (ancestor == null || !posixOps.supported(ancestor)) {
            throw UserError("数据目录不支持 POSIX 权限，请将 homework-mcp 放到支持 chmod 的本地持久磁盘（如 ext4），不要放在 NTFS/共享挂载盘。")
        }
    }

    override fun isDpapi() = false
    override fun createHome() = ProtectedFile.createPrivateDirectory(home, posixOps)
    override fun cannotRead() = "无法读取本地加密配置。请检查 data/ 目录权限（0700）与文件权限（0600），或重新导入/配置。"
    override fun notConfigured() = "尚未配置。请在终端运行 ./homework-mcp configure，或导入手机生成的加密配置（./homework-mcp import --file <文件>）。"

    // ---- 旧版明文迁移（锁内首次执行） ----

    override fun onExclusiveStart() {
        KeyMaterial.load(home, posixOps)
        migratePlaintext("config.json", "config.enc")
        migratePlaintext("snapshot.json", "snapshot.enc")
    }

    private fun migratePlaintext(legacyName: String, encName: String) {
        val legacy = home.resolve(legacyName)
        val target = home.resolve(encName)
        if (!Files.exists(legacy, NOFOLLOW_LINKS) || Files.exists(target, NOFOLLOW_LINKS)) return
        val plain = Files.readAllBytes(legacy)
        KeyMaterial.writePrivate(home, target, ConfigEnvelope.encryptLocal(KeyMaterial.load(home, posixOps).second, encName, plain), posixOps)
        Files.deleteIfExists(legacy)
    }

    // ---- 公钥与加密导入 ----

    /** 返回本机公钥与指纹；必要时创建身份密钥与主密钥。 */
    fun publicIdentity(): ConfigEnvelope.PublicIdentity = ConfigEnvelope.identity(KeyMaterial.load(home, posixOps).first)

    /**
     * 解密手机端公钥加密的配置，在线验证 WebDAV 后写入加密配置与缓存。
     * 密文中的字段（url/user/password）不会出现在日志或返回值里。
     */
    fun importToken(tokenText: String): Loaded = locked {
        val identity = KeyMaterial.load(home, posixOps).first
        val kid = ConfigEnvelope.identity(identity).kid
        val payload = try {
            ConfigEnvelope.decrypt(tokenText, identity.private, kid)
        } catch (e: IllegalArgumentException) {
            throw UserError(e.message ?: "加密配置无效。")
        }
        // 防重放：记录已消费的 jti，同一密文不能重复导入。
        val usedPath = home.resolve("used-jti")
        val used = if (Files.exists(usedPath, NOFOLLOW_LINKS)) {
            Files.readAllLines(usedPath, StandardCharsets.UTF_8).filter { it.isNotBlank() }
        } else emptyList()
        if (payload.jti in used) throw UserError("该加密配置已经导入过，请勿重复使用。请在手机端重新生成新的密文。")

        val config = Config(dataDirectory(payload.url), payload.user.trim(), payload.password, UUID.randomUUID().toString())
        // 与交互式 configure 相同的在线验证；失败抛出 UserError，不写入任何配置。
        val probe = WebdavSource(makeReader()(config), config.profile, null)
        val loaded = probe.load()
        saveConfigLocked(config, probe)
        try {
            KeyMaterial.writePrivate(home, usedPath,
                (used + payload.jti).takeLast(50).joinToString("\n").toByteArray(StandardCharsets.UTF_8), posixOps)
        } catch (_: Exception) { /* 防重放记录写失败不影响已成功导入的配置 */ }
        loaded
    }
}

/** 身份密钥与主密钥的加载/创建，全部经注入的 POSIX 权限后端操作与同一目录的文件锁保护。 */
private object KeyMaterial {
    private val FILE_600 = PosixFilePermissions.fromString("rw-------")

    // 不加 @Synchronized：内部已统一使用 ProfileLocks 的文件锁；混合两种锁在不同入口会导致锁顺序反转死锁。
    fun load(home: Path, posixOps: PosixPermissions): Pair<KeyPair, ByteArray> =
        ProfileLocks.withLock(home, { ProtectedFile.createPrivateDirectory(home, posixOps) }, {}) {
            val masterPath = home.resolve("master.key")
            val master = if (Files.exists(masterPath, NOFOLLOW_LINKS)) {
                requirePrivate(posixOps, masterPath, "主密钥")
                val bytes = Files.readAllBytes(masterPath)
                if (bytes.size != 32) throw UserError("主密钥已损坏（长度异常）。请删除 data/master.key 后重新导入配置。")
                bytes
            } else ConfigEnvelope.randomKey32().also { writePrivate(home, masterPath, it, posixOps) }

            val idPath = home.resolve("identity.key")
            val identity = if (Files.exists(idPath, NOFOLLOW_LINKS)) {
                readIdentity(posixOps, idPath)
            } else {
                val pair = ConfigEnvelope.generateKeyPair()
                val json = Gson().toJson(mapOf(
                    "v" to 1, "alg" to ConfigEnvelope.ALG,
                    "private" to Base64.getEncoder().encodeToString(pair.private.encoded),
                    "public" to Base64.getEncoder().encodeToString(pair.public.encoded)))
                writePrivate(home, idPath, json.toByteArray(StandardCharsets.UTF_8), posixOps)
                pair
            }
            identity to master
        }

    private fun requirePrivate(posixOps: PosixPermissions, path: Path, label: String) {
        if (!Files.isRegularFile(path, NOFOLLOW_LINKS)) throw UserError("$label 文件类型异常：$path")
        val perms = posixOps.read(path)
        if (perms.any { it != PosixFilePermission.OWNER_READ && it != PosixFilePermission.OWNER_WRITE }) {
            throw UserError("$label 权限不安全，只允许所有者读写，请执行 chmod 600 \"$path\" 后重试。")
        }
    }

    fun writePrivate(home: Path, path: Path, bytes: ByteArray, posixOps: PosixPermissions) {
        ProtectedFile.createPrivateDirectory(home, posixOps)
        val tmp = Files.createTempFile(home, ".mcp-new-", ".tmp")
        try {
            posixOps.write(tmp, FILE_600)
            Files.write(tmp, bytes)
            Files.move(tmp, path, ATOMIC_MOVE, REPLACE_EXISTING)
            posixOps.write(path, FILE_600)
        } finally { Files.deleteIfExists(tmp) }
    }

    private fun readIdentity(posixOps: PosixPermissions, path: Path): KeyPair {
        requirePrivate(posixOps, path, "云电脑身份私钥")
        return try {
            @Suppress("UNCHECKED_CAST")
            val obj = Gson().fromJson(String(Files.readAllBytes(path), StandardCharsets.UTF_8), Map::class.java) as Map<*, *>
            val priv = Base64.getDecoder().decode(obj["private"] as String)
            val pub = Base64.getDecoder().decode(obj["public"] as String)
            val kf = KeyFactory.getInstance("EC")
            KeyPair(kf.generatePublic(X509EncodedKeySpec(pub)), kf.generatePrivate(PKCS8EncodedKeySpec(priv)))
        } catch (_: Exception) {
            throw UserError("云电脑身份密钥已损坏。请恢复 data/identity.key，或删除它后在手机端重新获取公钥并生成新密文。")
        }
    }
}
