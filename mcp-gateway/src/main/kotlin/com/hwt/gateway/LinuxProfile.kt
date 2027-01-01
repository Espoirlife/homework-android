package com.hwt.gateway

import com.hwt.teacher.snapshot.DavStore
import com.hwt.teacher.snapshot.SnapshotReader
import java.nio.file.Files
import java.nio.file.Path

const val LINUX_VERSION = "0.2.0"

/** Linux CLI 只读取独立 data/ 目录中的配置与缓存，依赖目录 0700、文件 0600 保护。 */
class LinuxProfile internal constructor(
    private val home: Path,
    reader: (Config) -> SnapshotReader,
    private val posixOps: PosixPermissions
) : ProfileBase(home, ProtectedFile(home.resolve("config.json"), FileProtection.POSIX, posixOps),
    ProtectedFile(home.resolve("snapshot.json"), FileProtection.POSIX, posixOps), reader) {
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
    override fun cannotRead() = "无法读取本地配置。请检查 data/ 目录权限（0700）与文件权限（0600），或重新运行 ./homework-mcp configure。"
    override fun notConfigured() = "尚未配置。请在终端运行 ./homework-mcp configure。"
}
