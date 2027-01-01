package com.hwt.desktop

import java.awt.*
import java.awt.datatransfer.StringSelection
import javax.swing.*
import javax.swing.border.EmptyBorder

class IntegrationPage(private val config: ClientConfig, private val window: DesktopWindow) : Stack(14, 24) {
    private val start = button("开始自检", true) { runCheck() }
    private val progress = textBlock("")
    private val log = steps.map { label(it, secondary) }
    private var running: GatewayCheck? = null

    init {
        add(surface(10).apply {
            add(row(label("网关自检", ink, 18, true), start))
            add(progress)
            log.forEach { add(it) }
        })
        reset()
        val json = textBlock(config.full, ink).apply {
            isFocusable = true
            font = Font(Font.MONOSPACED, Font.PLAIN, 14)
            isOpaque = true; background = canvas; border = EmptyBorder(10, 12, 10, 12)
        }
        val fields = Stack(5).apply {
            for ((name, value) in config.fields) {
                add(row(textBlock(value, ink), copy("复制", value).apply { accessibleContext.accessibleName = "复制$name" },
                    label(name, secondary).apply { preferredSize = Dimension(82, 22) }))
            }
        }
        add(surface(10).apply {
            val switch = link("查看 JSON") {}
            json.isVisible = false
            switch.addActionListener {
                json.isVisible = !json.isVisible
                fields.isVisible = !json.isVisible
                switch.text = if (json.isVisible) "查看字段" else "查看 JSON"
                revalidate(); repaint()
            }
            add(row(label("AI 客户端配置", ink, 18, true), switch))
            add(textBlock("在客户端添加本地服务。已有其他服务时，只合并 homework 项，不要覆盖整个配置。"))
            add(fields); add(json)
            add(JSeparator())
            add(row(JPanel().apply { isOpaque = false }, actions(copy("复制单个服务", config.single), copy("复制完整 JSON", config.full))))
        })
        add(surface(8).apply {
            add(row(label("测试提问", ink, 16, true), copy("复制提问", QUESTION)))
            add(textBlock(QUESTION))
        })
    }

    private fun copy(title: String, value: String): JButton {
        val b = link(title, Glyph.COPY) {}
        val restore = Timer(1600) { b.text = title; b.icon = Glyph.COPY }.apply { isRepeats = false }
        b.addActionListener {
            try {
                Toolkit.getDefaultToolkit().systemClipboard.setContents(StringSelection(value), null)
                b.text = "已复制"; b.icon = Glyph.OK; restore.restart()
            } catch (_: Exception) {
                JOptionPane.showMessageDialog(window, "剪贴板暂不可用，请稍后重试。", "复制失败", JOptionPane.WARNING_MESSAGE)
            }
        }
        return b
    }

    fun reset() {
        progress.text = "用实际网关检查连接和查询。自检通过后，仍需在 AI 客户端添加服务。"
        progress.foreground = secondary
        log.forEach { it.isVisible = false; it.icon = null; it.foreground = secondary }
    }
    fun enabledForCheck(enabled: Boolean) { start.isEnabled = enabled }
    fun stop() { running?.close() }

    private fun runCheck() {
        reset()
        window.checkState(true)
        (parent as? JViewport)?.viewPosition = Point()
        start.text = "正在自检…"
        val check = GatewayCheck(config)
        running = check
        var index = 0
        fun passed(i: Int) { log[i].icon = Glyph.OK; log[i].foreground = green }
        background({ check.run { i -> SwingUtilities.invokeLater {
            index = i
            if (i > 0) passed(i - 1)
            log[i].isVisible = true; log[i].foreground = purple
            progress.text = "第 ${i + 1} / ${steps.size} 步：${steps[i]}…"
            revalidate(); repaint()
        } } }) { result ->
            running = null
            start.text = "重新自检"
            result.onSuccess { offline ->
                passed(index)
                progress.foreground = if (offline) amber else green
                progress.text = if (offline) "网关可用，但查询使用了离线缓存。请检查网络，客户端接入需另行验证。"
                    else "网关自检通过，已读取云端快照。请在 AI 客户端中单独验证接入。"
            }.onFailure {
                log[index].foreground = red; log[index].icon = Glyph.ALERT
                progress.foreground = red; progress.text = message(it)
            }
            window.checkState(false, result.isFailure, result.getOrDefault(false))
            revalidate(); repaint()
        }
    }
}
