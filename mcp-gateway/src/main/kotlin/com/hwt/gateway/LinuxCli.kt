package com.hwt.gateway

/** Linux 发行包独立入口，避免 Windows 桌面入口的类名语义。 */
object LinuxCli {
    @JvmStatic
    fun main(args: Array<String>) = linuxMain(args)
}
