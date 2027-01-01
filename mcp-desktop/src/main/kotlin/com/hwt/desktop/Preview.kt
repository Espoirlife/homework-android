package com.hwt.desktop

import com.hwt.gateway.Loaded
import java.awt.*
import java.time.*
import java.time.format.DateTimeFormatter
import javax.swing.*
import javax.swing.border.EmptyBorder

// 不让 Swing 组件或事件闭包保留学生名单、成绩或作业明细。
data class ClassSummary(val name: String, val students: Int, val assignments: Int, val recent: List<String>)
data class Preview(val time: Instant, val offline: Boolean, val anonymous: Boolean, val classes: List<ClassSummary>)

fun Loaded.preview() = Preview(Instant.parse(data.generatedAt), source == "cache", data.anonymous, data.classes.map { c ->
    ClassSummary(c.name, c.students.size, c.assignments.size,
        c.assignments.sortedByDescending { it.date }.take(5).map { "${it.date}      ${it.title}" })
})

fun Instant.local(): String = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss").withZone(ZoneId.systemDefault()).format(this)

fun Preview.showIn(page: Stack, next: () -> Unit) {
    val age = Duration.between(time, Instant.now())
    val relative = when {
        age.isNegative -> "请核对手机和电脑时间"
        age.toDays() > 0 -> "${age.toDays()} 天前"
        age.toHours() > 0 -> "${age.toHours()} 小时前"
        age.toMinutes() > 0 -> "${age.toMinutes()} 分钟前"
        else -> "刚刚"
    }
    page.add(surface(10).apply {
        val origin = if (offline) "本地离线缓存" else "WebDAV 云端快照"
        val privacy = if (anonymous) "已使用学生代号" else "包含学生真实姓名"
        add(row(label(origin, if (offline) amber else green, 16, true).apply { icon = if (offline) Glyph.ALERT else Glyph.CLOUD },
            label(privacy, if (anonymous) secondary else amber).apply { icon = Glyph.LOCK }))
        add(label("更新于 ${time.local()}（$relative），非实时数据", secondary))
        if (offline || age > Duration.ofDays(1)) add(textBlock(if (offline) "当前无法连接云端。缓存可能已过时，请联网后刷新。"
            else "快照已超过 24 小时，请在手机端同步最新数据。", amber))
        add(JSeparator())
        add(label("${classes.size} 个授权班级      ${classes.sumOf { it.students }} 名学生      ${classes.sumOf { it.assignments }} 份作业", ink, 16, true))
    })
    page.add(surface(6).apply {
        add(row(label("班级与最近作业", ink, 16, true), link("前往 MCP 接入", Glyph.NEXT, next)))
        if (classes.isEmpty()) add(textBlock("暂无授权班级。请在手机端选择班级并同步。"))
        for (item in classes) {
            add(JSeparator())
            val details = Stack(9).apply {
                isVisible = false
                border = EmptyBorder(0, 30, 12, 12)
                if (item.recent.isEmpty()) add(label("暂无作业", secondary))
                item.recent.forEach { add(textBlock(it)) }
            }
            val toggle = object : JToggleButton() {
                override fun getPreferredSize(): Dimension {
                    doLayout()
                    return layout.preferredLayoutSize(this)
                }
            }.apply {
                putClientProperty("JButton.buttonType", "borderless")
                layout = BorderLayout(12, 0)
                margin = Insets(7, 8, 7, 8)
                cursor = Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)
                val arrow = label("", purple).apply { icon = Glyph.NEXT }
                val counts = "${item.students} 人      ${item.assignments} 份作业"
                accessibleContext.accessibleName = "${item.name}，$counts，最近五次作业"
                add(arrow, BorderLayout.WEST)
                add(textBlock(item.name, ink).apply { font = bodyFont.deriveFont(Font.BOLD) })
                add(label(counts, secondary), BorderLayout.EAST)
                addActionListener {
                    details.isVisible = isSelected
                    arrow.icon = if (isSelected) Glyph.DOWN else Glyph.NEXT
                    page.revalidate(); page.repaint()
                }
            }
            add(toggle)
            add(details)
        }
    })
}
