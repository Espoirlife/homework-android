package com.hwt.gateway

import com.google.gson.Gson
import java.io.PrintWriter
import kotlin.system.exitProcess

private fun configure(profile: WindowsProfile) {
    val console = System.console() ?: throw UserError("请在 Windows 终端运行 Homework-MCP.exe configure。")
    val url = console.readLine("WebDAV MCP directory (HTTPS, including /mcp/): ").trim()
    val user = console.readLine("Read-only WebDAV user: ").trim()
    val probe = profile.verifyAndSave(url, user, console.readPassword("Application password: "))
    console.printf("OK. %d class(es), snapshot %s%n", probe.data.classes.size, probe.data.generatedAt)
}

fun main(args: Array<String>) {
    try {
        val profile = WindowsProfile()
        when (args.toList()) {
            listOf("configure") -> configure(profile)
            listOf("clear") -> { profile.clear(); println("Cleared local configuration and cache.") }
            listOf("status") -> println(Gson().toJson(profile.load().metadata()))
            listOf("serve"), emptyList<String>() -> Protocol(profile.session()).serve(
                System.`in`.bufferedReader(Charsets.UTF_8), PrintWriter(System.out.writer(Charsets.UTF_8)))
            else -> throw UserError("Usage: Homework-MCP.exe configure | status | clear | serve")
        }
    } catch (e: Exception) {
        System.err.println(if (e is UserError) e.message else "操作失败，请检查 HTTPS 地址、配置和 Windows 用户权限。")
        exitProcess(1)
    }
}
