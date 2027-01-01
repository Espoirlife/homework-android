package com.hwt.desktop

import com.hwt.gateway.*
import java.awt.*
import java.awt.event.WindowAdapter
import java.awt.event.WindowEvent
import java.nio.file.Path
import java.time.Instant
import javax.swing.*
import javax.swing.border.EmptyBorder

fun main() = SwingUtilities.invokeLater {
    theme()
    val root = System.getProperty("jpackage.app-path")?.let { Path.of(it).parent } ?: Path.of("").toAbsolutePath()
    DesktopWindow(WindowsProfile(), ClientConfig(root)).open()
}

fun message(error: Throwable) = (error as? UserError)?.message ?: "操作失败。请检查本机文件权限和磁盘空间，再重试。"

fun <T> background(task: () -> T, finish: (Result<T>) -> Unit) {
    object : SwingWorker<Result<T>, Unit>() {
        override fun doInBackground() = runCatching(task)
        override fun done() { finish(get()) }
    }.execute()
}

class DesktopWindow(private val profile: WindowsProfile, config: ClientConfig) : JFrame("作业统计 MCP 助手") {
    val tabs = JTabbedPane()
    private val status = label("正在读取", secondary)
    private val connection = Stack(14, 24)
    private val preview = Stack(14, 24)
    private val form = ConnectionForm(this)
    private val integration = IntegrationPage(config, this)
    private var account: Account? = null
    private var snapshot: Preview? = null
    private var error: String? = null
    private var note = ""
    private var checked: Instant? = null
    private var editing = false
    private var loading = true
    private var checking = false
    private var saving = false
    private var cacheNotice = false

    init {
        iconImages = listOf(16,24,32,48,64,128,256).map(::brand)
        defaultCloseOperation = EXIT_ON_CLOSE
        addWindowListener(object : WindowAdapter() {
            override fun windowClosing(e: WindowEvent) { integration.stop() }
        })
        val bounds = GraphicsEnvironment.getLocalGraphicsEnvironment().maximumWindowBounds
        minimumSize = Dimension(minOf(620, bounds.width), minOf(460, bounds.height))
        setSize(minOf(800, bounds.width), minOf(640, bounds.height))
        setLocationRelativeTo(null)
        tabs.background = paper
        tabs.font = bodyFont.deriveFont(Font.BOLD, 15f)
        tabs.putClientProperty("JTabbedPane.trailingComponent", status.apply {
            horizontalAlignment = SwingConstants.RIGHT
            isOpaque = true; background = paper; border = EmptyBorder(0, 8, 0, 24)
        })
        fun tab(title: String, icon: Glyph, page: Stack) {
            tabs.addTab(title, icon, JScrollPane(page).apply {
                border = null
                viewport.background = canvas
                horizontalScrollBarPolicy = ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER
            })
        }
        tab("数据连接", Glyph.CLOUD, connection)
        tab("数据预览", Glyph.LIST, preview)
        tab("MCP 接入", Glyph.PLUG, integration)
        tabs.addChangeListener {
            updateDefault()
            val page = tabs.selectedComponent as JScrollPane
            SwingUtilities.invokeLater { page.viewport.viewPosition = Point() }
        }
        add(tabs)
        val help = link("使用帮助", Glyph.HELP) {
            runCatching { Desktop.getDesktop().browse(config.folder.resolve("使用说明.html").toUri()) }.onFailure {
                JOptionPane.showMessageDialog(this, "无法打开默认浏览器。请在程序目录中打开「使用说明.html」。", "使用帮助", JOptionPane.WARNING_MESSAGE)
            }
        }
        add(row(label("v$WINDOWS_VERSION", secondary, 13), help).apply {
            isOpaque = true; background = paper; border = EmptyBorder(4, 24, 4, 14)
        }, BorderLayout.SOUTH)
    }

    fun open() {
        connection.add(label("正在读取本机配置…"))
        integration.enabledForCheck(false)
        isVisible = true
        background({ profile.account() }) { result ->
            account = result.getOrNull()
            loading = false
            error = result.exceptionOrNull()?.let(::message)
            if (account != null) {
                tabs.selectedIndex = 1
                refresh()
            } else render()
        }
    }

    private fun updateDefault() {
        rootPane.defaultButton = if (tabs.selectedIndex == 0 && form.isShowing) form.save else null
    }

    private fun refresh() {
        loading = true; snapshot = null; error = null; note = ""; cacheNotice = false
        integration.reset()
        render()
        val expected = account
        background({ profile.loadFor(expected).preview() }) { result ->
            loading = false
            checked = Instant.now()
            snapshot = result.getOrNull()
            error = result.exceptionOrNull()?.let(::message)
            render()
        }
    }

    fun save(url: String, user: String, password: CharArray) {
        saving = true
        form.busy(true)
        integration.enabledForCheck(false)
        status.text = "正在验证"
        background({ profile.verifyAndSave(url, user, password).preview() }) { result ->
            saving = false
            form.busy(false)
            result.onSuccess {
                note = if (account == null) "验证成功，配置已加密保存。" else "配置已更新。请在 AI 客户端重启 MCP 服务。"
                account = Account(url, user.trim())
                snapshot = it; error = null; checked = Instant.now(); editing = false
                form.reset(null)
                integration.reset()
                tabs.selectedIndex = 1
            }.onFailure {
                snapshot = null; cacheNotice = false; note = ""
                integration.reset()
                form.problem(message(it))
            }
            render()
        }
    }

    fun cancelEdit() { editing = false; form.reset(null); render() }

    private fun clear() {
        val answer = JOptionPane.showOptionDialog(this,
            "请先在 AI 客户端停止所有正在运行的 MCP 网关。\n\n将删除本机 WebDAV 凭据和快照缓存。\n不会删除手机或 WebDAV 云端数据，也不会修改 AI 客户端配置。",
            "清除本地配置及缓存？", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE, null,
            arrayOf("清除本地数据", "取消"), "取消")
        if (answer != 0) return
        loading = true; snapshot = null; render()
        background({ profile.clear() }) { result ->
            loading = false
            result.onSuccess {
                account = null; editing = false; checked = null; note = ""; error = null
                form.reset(null); integration.reset(); tabs.selectedIndex = 0
            }.onFailure { error = message(it) }
            render()
        }
    }

    fun checkState(active: Boolean, failed: Boolean = false, offline: Boolean = false) {
        checking = active
        if (!active) cacheNotice = offline
        if (failed || (offline && snapshot?.offline == false)) {
            snapshot = null
            note = ""
            error = if (offline) "自检使用了缓存，请刷新数据。" else "网关自检未通过，请重新检测数据连接。"
        }
        render()
    }

    private fun render() {
        val current = account
        val data = snapshot
        val busy = loading || checking || saving
        val (state, tone) = when {
            loading -> "正在检测" to secondary
            cacheNotice && data == null && current != null -> "离线缓存" to amber
            error != null -> "需要检查" to red
            current == null -> "未配置" to secondary
            data == null -> "待检测" to secondary
            data.offline -> "离线缓存" to amber
            else -> "连接正常" to green
        }
        status.text = state; status.foreground = tone
        status.icon = when (tone) { green -> Glyph.OK; secondary -> Glyph.CLOUD; else -> Glyph.ALERT }
        connection.removeAll(); preview.removeAll()
        if (current == null || editing) {
            if (error != null && current == null) connection.add(textBlock(error!!, red))
            form.busy(busy)
            connection.add(form)
            if (error != null && current == null) connection.add(link("清除本地配置及缓存") { clear() }.apply { isEnabled = !busy })
        } else {
            connection.add(surface(15).apply {
                add(row(label("WebDAV 连接", ink, 20, true), link("修改配置") {
                    editing = true; form.reset(current); render()
                }.apply { isEnabled = !busy }))
                fun info(key: String, value: String) {
                    add(row(textBlock(value, ink), left = label(key, secondary).apply { preferredSize = Dimension(106, 22) }))
                }
                info("服务器地址", current.directory.removeSuffix("mcp/"))
                info("数据目录", current.directory)
                info("用户名", current.user)
                info("应用密码", "已通过 Windows 加密保存")
                add(JSeparator())
                info("连接状态", state + (data?.let { "，已授权 ${it.classes.size} 个班级" } ?: ""))
                info("最近检测", checked?.local() ?: "尚未检测")
                error?.let { add(textBlock(it, red)) }
                add(row(link("清除本地配置及缓存") { clear() }.apply { foreground = red; isEnabled = !busy },
                    actions(button("重新检测", glyph = Glyph.REFRESH) { refresh() }.apply { isEnabled = !busy },
                        button("查看数据预览", true) { tabs.selectedIndex = 1 })))
            })
        }
        preview.add(row(label("授权数据预览", ink, 20, true),
            if (current == null) null else button(if (loading) "正在刷新…" else "刷新数据", glyph = Glyph.REFRESH) {
                refresh()
            }.apply { isEnabled = !busy && !editing }))
        if (note.isNotEmpty() && data != null) preview.add(textBlock(note, green))
        if (data != null) data.showIn(preview) { tabs.selectedIndex = 2 }
        else preview.add(surface().apply {
            add(textBlock(when {
                loading -> "正在检查数据清单和快照…"
                current == null -> "请先连接 WebDAV，验证成功后就能查看已授权的班级和作业。"
                else -> error ?: "请重新检测数据连接。"
            }, if (error != null) red else secondary))
            if (!loading) add(row(JPanel().apply { isOpaque = false }, button("前往数据连接", true) { tabs.selectedIndex = 0 }))
        })
        integration.enabledForCheck(!busy && !editing)
        connection.revalidate(); connection.repaint(); preview.revalidate(); preview.repaint()
        if (tabs.selectedIndex == 1) SwingUtilities.invokeLater {
            (tabs.getComponentAt(1) as JScrollPane).viewport.viewPosition = Point()
        }
        updateDefault()
    }
}
