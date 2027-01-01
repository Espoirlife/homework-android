package com.hwt.gateway

import com.hwt.teacher.snapshot.DavStore
import com.hwt.teacher.snapshot.SnapshotReader
import java.nio.file.Path

class WindowsProfile(
    home: Path = Path.of(System.getProperty("user.home"), ".homework-mcp"),
    reader: (Config) -> SnapshotReader = { DavStore(it.url, it.user, it.password) }
) : ProfileBase(home, ProtectedFile(home.resolve("config.dpapi")), ProtectedFile(home.resolve("snapshot.dpapi")), reader) {
    override fun isDpapi() = true
    override fun cannotRead() = "无法读取加密配置。请使用原 Windows 账号，或重新验证并保存。"
    override fun notConfigured() = "尚未配置。请打开作业统计 MCP 助手或运行 Homework-MCP.exe configure。"
}
