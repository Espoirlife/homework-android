package com.hwt.desktop

import com.google.gson.JsonParser
import com.hwt.gateway.*
import com.hwt.teacher.snapshot.*
import java.awt.Component
import java.awt.Container
import java.awt.image.BufferedImage
import java.nio.file.Files
import java.nio.file.Path
import java.time.Instant
import java.util.concurrent.FutureTask
import javax.imageio.ImageIO
import javax.swing.*

private fun sample() = Snapshot(1, Instant.now().minusSeconds(900).toString(), true, "miss", "pending",
    listOf("三年级一班", "三年级二班", "三年级三班").mapIndexed { i, name ->
        val titles = listOf("口算练习", "时间单位换算", "整理错题", "倍的认识", "测量与估算", "多位数乘一位数", "长方形和正方形的周长")
        Classroom("c$i", name, (1..(36 + i)).map { Pupil("p$i-$it", alias("p$i-$it")) },
            titles.mapIndexed { j, title -> Homework("a$i-$j", title, "2026-12-${21+j}", emptyList()) })
    }).validate()

fun main(args: Array<String>) {
    val temp = Files.createTempDirectory("desktop-test-")
    val config = ClientConfig(temp.resolve("中文 目录"))
    val single = JsonParser.parseString(config.single).asJsonObject
    check(single == JsonParser.parseString(config.full).asJsonObject["mcpServers"].asJsonObject["homework"])
    check(single["command"].asString == config.executable.toString())
    check(single["args"].asJsonArray.single().asString == "serve")
    check(config.fields.values.toList() == listOf("homework", "stdio", config.executable.toString(), "serve"))
    val progress = mutableListOf<Int>()
    check(runCatching { GatewayCheck(config).run { progress.add(it) } }.exceptionOrNull() is UserError)
    check(progress == listOf(0))
    val preview = Loaded(sample(), "cache").preview()
    check(preview.offline && preview.anonymous && preview.classes.sumOf { it.students } == 111)
    check(preview.classes.all { it.assignments == 7 && it.recent.size == 5 && it.recent.first().startsWith("2026-12-27") })
    Files.delete(temp)
    println("PASS: paths, JSON, fields, missing gateway, preview totals and five most recent assignments")
    if (args.size == 2) {
        try { exerciseWindow(Path.of(args[0]), Path.of(args[1])) }
        catch (e: Throwable) { e.printStackTrace(); kotlin.system.exitProcess(1) }
        kotlin.system.exitProcess(0)
    }
}

private fun <T> edt(block: () -> T): T {
    val work = FutureTask(block)
    SwingUtilities.invokeAndWait(work)
    return work.get()
}
private fun Container.tree(): List<Component> = components.flatMap { listOf(it) + if (it is Container) it.tree() else emptyList() }
private fun await(name: String, test: () -> Boolean) {
    repeat(200) { if (edt(test)) return; Thread.sleep(50) }
    error("Timeout: $name")
}

// 可选的 Windows 集成测试。由独立进程提供空白用户目录，绝不操作真实账号。
private fun exerciseWindow(folder: Path, output: Path) {
    val home = Path.of(System.getProperty("user.home"))
    check(home == output.resolve("test-home") && Files.notExists(home.resolve(".homework-mcp")))
    check(System.getenv("JAVA_TOOL_OPTIONS").contains("-Duser.home=" + home.toString().replace('\\', '/')))
    val profile = WindowsProfile(home.resolve(".homework-mcp")) { object : SnapshotReader {
        val bytes = Wire.encode(sample())
        override fun read(name: String) = if (name == Wire.MANIFEST) Wire.encode(Manifest(1, 0, digest(bytes))) else bytes
    } }
    val config = ClientConfig(folder)
    val window = edt { theme(); DesktopWindow(profile, config).apply { open() } }
    fun visible() = window.tree().filter { it.isShowing }
    fun btn(text: String) = visible().filterIsInstance<JButton>().first { it.text == text }
    fun capture(name: String) {
        Thread.sleep(250)
        edt {
            val p = window.contentPane
            val image = BufferedImage(p.width, p.height, BufferedImage.TYPE_INT_RGB)
            val g = image.createGraphics()
            p.printAll(g); g.dispose()
            ImageIO.write(image, "png", output.resolve("$name.png").toFile())
        }
    }
    try {
        await("form") { visible().any { it is JPasswordField } }
        capture("connection")
        edt {
            val fields = visible().filterIsInstance<JTextField>()
            fields[0].text = "http://invalid"
            btn("验证并保存").doClick()
            check(visible().filterIsInstance<JTextArea>().any { "HTTPS" in it.text })
            fields[0].text = "https://127.0.0.1:1/homework/"
            fields[1].text = "example"
            fields[2].text = "test-only"
            btn("验证并保存").doClick()
        }
        await("preview") { window.tabs.selectedIndex == 1 && visible().any { it is JToggleButton } }
        capture("preview")
        edt { visible().filterIsInstance<JToggleButton>().first().doClick() }
        capture("expanded")
        edt {
            check(visible().filterIsInstance<JTextArea>().count { it.text.startsWith("2026-12-") } == 5)
            window.tabs.selectedIndex = 0
        }
        capture("saved")
        edt { window.tabs.selectedIndex = 2 }
        capture("integration")
        edt { btn("查看 JSON").doClick() }
        capture("json")
        edt { btn("开始自检").doClick() }
        await("check") { visible().any { it is JButton && it.text == "重新自检" } }
        capture("check")
        edt { check(visible().filterIsInstance<JTextArea>().any { "查询使用了离线缓存" in it.text }) }
        println("PASS: Swing first run, validation, save, preview, expand, JSON, real process offline self-check")
    } finally { edt { window.dispose() } }
}
