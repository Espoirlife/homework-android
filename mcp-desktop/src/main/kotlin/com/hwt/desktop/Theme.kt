package com.hwt.desktop

import com.formdev.flatlaf.FlatLightLaf
import java.awt.*
import java.awt.geom.Path2D
import java.awt.image.BufferedImage
import javax.swing.*
import javax.swing.border.EmptyBorder

val purple = Color(0x5754A8)
val tint = Color(0xE2DFFF)
val canvas = Color(0xF0ECF0)
val paper = Color(0xFEFCFC)
val ink = Color(0x1C1B1E)
val secondary = Color(0x484649)
val rule = Color(0xC9C5CA)
val green = Color(0x1B7D45)
val amber = Color(0xA06100)
val red = Color(0xBA1A1A)
val bodyFont = Font("Microsoft YaHei UI", Font.PLAIN, 14)

fun theme() {
    System.setProperty("flatlaf.useWindowDecorations", "false")
    FlatLightLaf.setup()
    UIManager.put("defaultFont", bodyFont)
    UIManager.put("Panel.background", canvas)
    UIManager.put("Label.foreground", ink)
    UIManager.put("Component.focusColor", tint)
    UIManager.put("Component.focusedBorderColor", purple)
    UIManager.put("Component.borderColor", rule)
    UIManager.put("Component.arc", 10)
    UIManager.put("Button.arc", 10)
    UIManager.put("Button.minimumWidth", 0)
    UIManager.put("Button.margin", Insets(6, 14, 6, 14))
    UIManager.put("Button.default.background", purple)
    UIManager.put("Button.default.foreground", Color.WHITE)
    UIManager.put("Button.default.borderColor", purple)
    UIManager.put("Button.default.hoverBackground", Color(0x48458F))
    UIManager.put("Button.default.pressedBackground", Color(0x3C397E))
    UIManager.put("Button.background", paper)
    UIManager.put("ToggleButton.selectedBackground", tint)
    UIManager.put("ToggleButton.toolbar.selectedBackground", tint)
    UIManager.put("TabbedPane.selectedBackground", paper)
    UIManager.put("TabbedPane.focusColor", tint)
    UIManager.put("TabbedPane.background", paper)
    UIManager.put("Button.hoverBackground", tint)
    UIManager.put("TextComponent.arc", 10)
    UIManager.put("TextField.margin", Insets(8, 10, 8, 10))
    UIManager.put("PasswordField.margin", Insets(8, 10, 8, 10))
    UIManager.put("TabbedPane.underlineColor", purple)
    UIManager.put("TabbedPane.selectedForeground", purple)
    UIManager.put("TabbedPane.hoverColor", tint)
    UIManager.put("TabbedPane.tabHeight", 46)
    UIManager.put("TabbedPane.tabInsets", Insets(0, 19, 0, 19))
    UIManager.put("TabbedPane.contentAreaColor", rule)
    UIManager.put("ScrollBar.width", 10)
}

// 与 Android ic_launcher_foreground 使用同一条路径，裁至 66dp 安全区域。
fun brand(size: Int) = BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB).apply {
    val g = createGraphics()
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
    g.scale(size / 66.0, size / 66.0)
    g.color = purple
    g.fillRoundRect(0, 0, 66, 66, 18, 18)
    g.translate(-21, -21)
    g.color = Color.WHITE
    g.stroke = BasicStroke(7.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
    g.draw(Path2D.Double().apply { moveTo(38.6, 52.1); lineTo(49.4, 64.5); lineTo(69.3, 42.9) })
    g.dispose()
}

enum class Glyph : Icon {
    CLOUD, LIST, PLUG, HELP, OK, ALERT, COPY, NEXT, DOWN, LOCK, REFRESH;
    override fun getIconWidth() = 18
    override fun getIconHeight() = 18
    override fun paintIcon(c: Component, graphics: Graphics, x: Int, y: Int) {
        val g = graphics.create() as Graphics2D
        g.translate(x, y)
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        g.stroke = BasicStroke(1.6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
        g.color = c.foreground
        fun line(vararg p: Int) = g.draw(Path2D.Double().apply {
            moveTo(p[0].toDouble(), p[1].toDouble())
            for (i in 2 until p.size step 2) lineTo(p[i].toDouble(), p[i+1].toDouble())
        })
        when (this) {
            CLOUD -> g.draw(Path2D.Double().apply {
                moveTo(5.0,14.0); curveTo(0.0,14.0,0.0,7.0,4.0,7.0); curveTo(5.0,1.0,13.0,2.0,13.0,8.0)
                curveTo(17.5,8.0,18.0,14.0,13.0,14.0); closePath()
            })
            LIST -> for (i in 4..14 step 5) { line(3,i,4,i); line(8,i,15,i) }
            PLUG -> { line(6,2,6,6); line(12,2,12,6); line(3,6,15,6); line(4,6,4,10,7,13,11,13,14,10,14,6); line(9,13,9,16) }
            HELP -> { g.drawOval(2,2,14,14); g.drawArc(7,5,4,4,-90,270); line(9,9,9,10); line(9,13,9,13) }
            OK -> { g.drawOval(2,2,14,14); line(5,9,8,12,13,6) }
            ALERT -> { g.drawOval(2,2,14,14); line(9,5,9,10); line(9,13,9,13) }
            COPY -> { g.drawRoundRect(6,6,10,10,3,3); line(3,12,2,12,2,2,12,2,12,3) }
            NEXT -> line(7,4,12,9,7,14)
            DOWN -> line(4,7,9,12,14,7)
            LOCK -> { g.drawRoundRect(3,8,12,8,3,3); g.drawArc(5,2,8,11,0,180); line(9,11,9,13) }
            REFRESH -> { g.drawArc(2,2,13,13,50,285); line(10,5,15,5,15,1) }
        }
        g.dispose()
    }
}

fun label(value: String, color: Color = ink, size: Int = 14, bold: Boolean = false) = JLabel().apply {
    putClientProperty("html.disable", true)
    text = value
    foreground = color
    font = bodyFont.deriveFont(if (bold) Font.BOLD else Font.PLAIN, size.toFloat())
    iconTextGap = 7
}

fun textBlock(value: String, color: Color = secondary) = object : JTextArea(value) {
    // 只读说明文字的光标不应在页面首次布局时把外层滚动区拉到列表底部。
    override fun scrollRectToVisible(rect: Rectangle) { if (isFocusOwner) super.scrollRectToVisible(rect) }
    override fun contains(x: Int, y: Int) = parent !is AbstractButton && super.contains(x, y)
}.apply {
    isEditable = false
    (caret as? javax.swing.text.DefaultCaret)?.updatePolicy = javax.swing.text.DefaultCaret.NEVER_UPDATE
    isFocusable = false
    lineWrap = true
    wrapStyleWord = true
    isOpaque = false
    foreground = color
    font = bodyFont
    border = null
}

fun button(title: String, primary: Boolean = false, glyph: Glyph? = null, action: () -> Unit) = JButton(title, glyph).apply {
    if (primary) putClientProperty("FlatLaf.style", "background: #5754A8; foreground: #ffffff; hoverBackground: #48458F; pressedBackground: #3C397E; borderColor: #5754A8")
    cursor = Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)
    iconTextGap = 6
    addActionListener { action() }
}

fun link(title: String, glyph: Glyph? = null, action: () -> Unit) = button(title, false, glyph, action).apply {
    putClientProperty("JButton.buttonType", "borderless")
    margin = Insets(5, 8, 5, 8)
    foreground = purple
}

fun row(main: Component, right: Component? = null, left: Component? = null) = JPanel(BorderLayout(12,0)).apply {
    isOpaque = false
    add(main)
    if (right != null) add(right, BorderLayout.EAST)
    if (left != null) add(left, BorderLayout.WEST)
}

fun actions(vararg buttons: Component) = JPanel(GridLayout(1, 0, 8, 0)).apply {
    isOpaque = false
    buttons.forEach { add(it) }
}

/** 先按视口宽度测量可换行文本，再纵向排列；滚动仅发生在页面层。 */
open class Stack(private val gap: Int = 12, padding: Int = 0) : JPanel(null), Scrollable {
    init { isOpaque = false; border = EmptyBorder(padding, padding, padding, padding) }
    private fun measure(place: Boolean): Int {
        val w = (width - insets.left - insets.right).coerceAtLeast(1)
        var y = insets.top
        for (child in components) {
            if (!child.isVisible) continue
            if (y > insets.top) y += gap
            child.setSize(w, child.height)
            if (child is JPanel && child.layout is BorderLayout) child.doLayout()
            val h = child.preferredSize.height
            if (place) child.setBounds(insets.left, y, w, h)
            y += h
        }
        return y + insets.bottom
    }
    override fun doLayout() { measure(true) }
    override fun getPreferredSize() = Dimension(500, measure(false))
    override fun getPreferredScrollableViewportSize() = preferredSize
    override fun getScrollableTracksViewportWidth() = true
    override fun getScrollableTracksViewportHeight() = false
    override fun getScrollableUnitIncrement(r: Rectangle, orientation: Int, direction: Int) = 24
    override fun getScrollableBlockIncrement(r: Rectangle, orientation: Int, direction: Int) = r.height - 24
}

fun surface(gap: Int = 12) = object : Stack(gap, 22) {
    override fun paintComponent(graphics: Graphics) {
        val g = graphics.create() as Graphics2D
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        g.color = paper
        g.fillRoundRect(0, 0, width, height, 20, 20)
        g.dispose()
    }
}
