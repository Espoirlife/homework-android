package com.hwt.desktop

import com.hwt.gateway.*
import javax.swing.*
import javax.swing.event.DocumentEvent
import javax.swing.event.DocumentListener

class ConnectionForm(private val window: DesktopWindow) : Stack(14) {
    private val url = JTextField()
    private val user = JTextField()
    private val password = JPasswordField()
    private val directory = textBlock("")
    private val warning = textBlock("", red)
    private val cancel = button("取消修改") { window.cancelEdit() }
    val save = button("验证并保存", true) { submit() }

    init {
        url.putClientProperty("JTextField.placeholderText", "https://dav.example.org/homework/")
        user.putClientProperty("JTextField.placeholderText", "建议使用仅有读取权限的账号")
        password.putClientProperty("JTextField.placeholderText", "请输入 WebDAV 应用密码")
        add(surface(10).apply {
            add(label("连接 WebDAV", ink, 20, true))
            add(textBlock("请先在手机「设置 → MCP 数据服务」中选择班级，开启并同步。"))
            fun field(title: String, input: JTextField) {
                add(Stack(4).apply {
                    add(label(title, ink, 14, true).apply { labelFor = input })
                    add(input)
                })
            }
            field("服务器地址", url)
            add(directory)
            field("用户名", user)
            field("应用密码", password)
            add(warning)
            add(row(label("凭据由当前 Windows 用户加密保存", secondary, 13).apply { icon = Glyph.LOCK },
                JPanel(java.awt.BorderLayout(8,0)).apply { isOpaque = false; add(cancel, java.awt.BorderLayout.WEST); add(save) }))
        })
        url.document.addDocumentListener(object : DocumentListener {
            override fun insertUpdate(e: DocumentEvent) = updateDirectory()
            override fun removeUpdate(e: DocumentEvent) = updateDirectory()
            override fun changedUpdate(e: DocumentEvent) = updateDirectory()
        })
        reset(null)
    }

    private fun updateDirectory() {
        directory.foreground = secondary
        directory.text = if (url.text.isBlank()) "数据目录将自动补全为服务器地址下的 mcp/" else try {
            "数据目录：${dataDirectory(url.text)}"
        } catch (e: UserError) { directory.foreground = red; message(e) }
        problem("")
    }

    fun problem(value: String) {
        warning.text = value
        warning.isVisible = value.isNotEmpty()
        revalidate(); repaint()
    }

    fun reset(account: Account?) {
        url.text = account?.directory ?: ""
        user.text = account?.user ?: ""
        password.text = ""
        cancel.isVisible = account != null
        updateDirectory()
    }

    fun busy(active: Boolean) {
        listOf(url, user, password, save, cancel).forEach { it.isEnabled = !active }
        save.text = if (active) "请稍候…" else "验证并保存"
    }

    private fun submit() {
        val resolved = try { dataDirectory(url.text) } catch (_: UserError) {
            url.requestFocusInWindow()
            if (url.text.isBlank()) problem("请填写 WebDAV 服务器地址。")
            return
        }
        if (user.text.isBlank()) { user.requestFocusInWindow(); problem("请填写用户名。"); return }
        if (password.document.length == 0) { password.requestFocusInWindow(); problem("请填写应用密码。"); return }
        problem("")
        val secret = password.password
        password.text = ""
        window.save(resolved, user.text, secret)
        save.text = "正在验证…"
    }
}
