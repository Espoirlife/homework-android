package com.hwt.teacher.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import android.view.WindowManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hwt.teacher.data.Completion
import com.hwt.teacher.data.Correction
import com.hwt.teacher.data.Grade
import com.hwt.teacher.data.Marks
import com.hwt.teacher.ui.theme.LocalHwtColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow

object LayoutSpacing {
    val Screen = 16.dp
    val SectionTop = 18.dp
    val SectionBottom = 8.dp
    val ButtonGap = 10.dp
    val FabMargin = 16.dp
    /** 悬浮 FAB 与底部胶囊导航之间的间距 */
    val FabAboveNav = 24.dp
}

private val CardRadius = 24.dp

// ---------- 顶栏（Bettbox CommonScaffold：透明、无阴影） ----------

@Composable
fun AppTopBar(
    title: String,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    leadingIcon: ImageVector? = null,
    actions: @Composable RowScope.() -> Unit = {}
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(56.dp)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (onBack != null || leadingIcon != null) {
            IconButton(
                icon = leadingIcon ?: Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "返回",
                onClick = onBack ?: {}
            )
        }
        Text(
            text = title,
            modifier = Modifier.weight(1f).padding(start = 4.dp),
            fontSize = if (onBack != null) 18.sp else 20.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            color = MaterialTheme.colorScheme.onSurface
        )
        actions()
    }
}

@Composable
fun IconButton(icon: ImageVector, contentDescription: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            icon,
            contentDescription,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(21.dp)
        )
    }
}

/** 顶栏班级切换胶囊（Bettbox 次级容器圆角块） */
@Composable
fun ClassSelector(name: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .clickable(onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Text(
            name, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis
        )
        Icon(Icons.Filled.KeyboardArrowDown, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
    }
}

// ---------- 页签 / 标题 ----------

@Composable
fun HwtTabRow(tabs: List<Pair<String, String>>, selected: String, onSelect: (String) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = LayoutSpacing.Screen, vertical = 8.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(3.dp)
    ) {
        tabs.forEach { (key, label) ->
            val active = key == selected
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(13.dp))
                    .background(if (active) LocalHwtColors.current.card else Color.Transparent)
                    .clickable(onClick = { onSelect(key) })
                    .padding(vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    label,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Medium,
                    color = if (active) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

/** 设置分组标题（Bettbox ListHeader：labelLarge + 80% 不透明灰字） */
@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        modifier = modifier.padding(
            start = 24.dp, end = LayoutSpacing.Screen, top = LayoutSpacing.SectionTop, bottom = LayoutSpacing.SectionBottom
        ),
        fontSize = 13.sp,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f)
    )
}

/** 分组小标题（可选 verticalPadding 使标题在上下两个模块之间等距居中） */
@Composable
fun GroupTitle(text: String, verticalPadding: Dp? = null) {
    if (verticalPadding == null) {
        SectionTitle(text)
    } else {
        Text(
            text = text,
            modifier = Modifier.padding(start = 20.dp, end = LayoutSpacing.Screen, top = verticalPadding, bottom = verticalPadding),
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f)
        )
    }
}

// ---------- 列表项 ----------

@Composable
fun Avatar(text: String, modifier: Modifier = Modifier, size: Int = 40) {
    Box(
        modifier = modifier
            .size(size.dp)
            .clip(RoundedCornerShape((size * 0.34f).dp))
            .background(MaterialTheme.colorScheme.primaryContainer),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text,
            fontSize = if (size >= 38) 13.sp else 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
            maxLines = 1
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ListItemRow(
    avatar: String?,
    title: String,
    sub: String?,
    trailing: @Composable (() -> Unit)? = null,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    minHeight: Int = 64
) {
    val base = Modifier.fillMaxWidth().height(minHeight.dp)
    val clickMod = when {
        onClick != null && onLongClick != null -> Modifier.combinedClickable(onClick = onClick, onLongClick = onLongClick)
        onClick != null -> Modifier.clickable(onClick = onClick)
        else -> Modifier
    }
    Row(
        modifier = base.then(clickMod).padding(horizontal = LayoutSpacing.Screen, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (avatar != null) {
            Avatar(avatar)
            Spacer(Modifier.width(12.dp))
        }
        Column(Modifier.weight(1f)) {
            if (title.isNotEmpty()) {
                Text(title, fontSize = 16.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurface)
                if (sub != null) Spacer(Modifier.height(2.dp))
            }
            if (sub != null) {
                Text(sub, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        if (trailing != null) {
            Spacer(Modifier.width(8.dp))
            trailing()
        }
    }
}

@Composable
fun HwtDivider(color: Color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)) {
    Box(Modifier.fillMaxWidth().height(0.6.dp).background(color))
}

// ---------- Bettbox 卡片（24 圆角 + 软阴影 + 卡片底色，无粗边框） ----------

@Composable
fun Modifier.hwtCardShadow(shape: RoundedCornerShape = RoundedCornerShape(CardRadius)): Modifier =
    if (LocalHwtColors.current.isDark) {
        this.shadow(2.dp, shape, ambientColor = Color.Black.copy(alpha = 0.35f), spotColor = Color.Black.copy(alpha = 0.4f))
    } else {
        this.shadow(3.dp, shape, ambientColor = Color(0x0F000000), spotColor = Color(0x14000000))
    }

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HwtCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    selected: Boolean = false,
    contentPadding: Dp = 16.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(CardRadius)
    val bg = if (selected) {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.09f).compositeOver(LocalHwtColors.current.card)
    } else LocalHwtColors.current.card
    val borderMod = when {
        selected -> Modifier.border(1.25.dp, MaterialTheme.colorScheme.primary, shape)
        else -> Modifier
    }
    val clickMod = when {
        onClick != null && onLongClick != null -> Modifier.combinedClickable(onClick = onClick, onLongClick = onLongClick)
        onClick != null -> Modifier.clickable(onClick = onClick)
        else -> Modifier
    }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .hwtCardShadow(shape)
            .clip(shape)
            .background(bg)
            .then(borderMod)
            .then(clickMod)
            .padding(contentPadding)
    ) { content() }
}

/** InfoHeader（Bettbox：小图标 + 13sp 灰字标签 + 右侧动作） */
@Composable
fun CardHeader(
    icon: ImageVector?,
    label: String,
    trailing: @Composable (() -> Unit)? = null
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            if (icon != null) Icon(icon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(17.dp))
            Text(label, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        trailing?.invoke()
    }
}

/** 参数小标签 chip（Bettbox DashboardChip：primary 11% 底 + primary 字 + 8dp 圆角） */
@Composable
fun DChip(
    text: String,
    icon: ImageVector? = null,
    tone: DChipTone = DChipTone.Primary,
    onClick: (() -> Unit)? = null
) {
    val colors = LocalHwtColors.current
    val (fg, bg) = when (tone) {
        DChipTone.Primary -> MaterialTheme.colorScheme.primary to MaterialTheme.colorScheme.primary.copy(alpha = 0.11f)
        DChipTone.Neutral -> MaterialTheme.colorScheme.onSurfaceVariant to MaterialTheme.colorScheme.surfaceContainerHigh
        DChipTone.Ok -> colors.ok to colors.okBg
        DChipTone.Miss -> colors.miss to colors.missBg
        DChipTone.Pend -> colors.pend to colors.pendBg
    }
    val mod = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier
    Row(
        modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(bg).then(mod).padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        if (icon != null) Icon(icon, null, tint = fg, modifier = Modifier.size(13.dp))
        Text(text, fontSize = 11.sp, fontWeight = FontWeight.Medium, color = fg, maxLines = 1)
    }
}

enum class DChipTone { Primary, Neutral, Ok, Miss, Pend }

/** 快捷入口小卡（Bettbox SettingInfoCard） */
@Composable
fun ShortcutTile(icon: ImageVector, label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .hwtCardShadow(RoundedCornerShape(20.dp))
            .background(LocalHwtColors.current.card)
            .clickable(onClick = onClick)
            .padding(horizontal = 13.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
        Text(label, fontSize = 13.5.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

private fun Color.compositeOver(bg: Color): Color {
    val a = this.alpha
    return Color(
        red = this.red * a + bg.red * (1 - a),
        green = this.green * a + bg.green * (1 - a),
        blue = this.blue * a + bg.blue * (1 - a),
        alpha = 1f
    )
}

// ---------- 状态标 / 选择块 ----------

fun markLabel(kind: String, value: String?): String = when (kind) {
    Marks.GROUP_COMPLETION -> Completion.mark(value)
    Marks.GROUP_CORRECTION -> Correction.mark(value)
    else -> Grade.mark(value)
}

@Composable
fun markColorFor(kind: String, value: String?): Pair<Color, Color> {
    val c = LocalHwtColors.current
    return when (kind) {
        Marks.GROUP_COMPLETION -> when (value) {
            Completion.DONE -> c.ok to c.okBg
            Completion.PARTIAL -> c.part to c.partBg
            else -> c.miss to c.missBg
        }
        Marks.GROUP_CORRECTION -> if (value == Correction.FIXED) c.ok to c.okBg else c.pend to c.pendBg
        else -> if (value.isNullOrEmpty()) c.none to Color.Transparent
        else MaterialTheme.colorScheme.primary to MaterialTheme.colorScheme.primary.copy(alpha = 0.13f)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MarkChip(
    kind: String,
    value: String?,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val (fg, bg) = markColorFor(kind, value)
    val borderColor = when {
        kind == Marks.GROUP_GRADE -> if (value.isNullOrEmpty()) MaterialTheme.colorScheme.outlineVariant else Color.Transparent
        else -> fg.copy(alpha = 0.28f)
    }
    val shape = RoundedCornerShape(11.dp)
    Box(
        modifier = Modifier
            .size(36.dp)
            .clip(shape)
            .background(bg)
            .border(1.dp, borderColor, shape)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
        contentAlignment = Alignment.Center
    ) {
        Text(markLabel(kind, value), color = fg, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

@Composable
fun StatusChip(text: String, selected: Boolean, onClick: () -> Unit) {
    val bg = if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent
    val fg = if (selected) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
    val borderColor = if (selected) Color.Transparent else MaterialTheme.colorScheme.outlineVariant
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .border(1.dp, borderColor, RoundedCornerShape(12.dp))
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (selected) {
            Icon(Icons.Filled.Check, null, tint = fg, modifier = Modifier.size(14.dp))
            Spacer(Modifier.width(4.dp))
        }
        Text(text, fontSize = 12.5.sp, fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal, color = fg)
    }
}

@Composable
fun MarkGroupPanel(
    label: String,
    options: List<Pair<String, String>>,
    selected: String?,
    onToggle: (String) -> Unit,
    dark: Boolean = false
) {
    Column {
        Text(
            label,
            modifier = Modifier.padding(start = 20.dp, top = 4.dp, bottom = 4.dp),
            fontSize = 12.sp,
            color = if (dark) Color(0xFFC9C6C9) else MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            options.forEach { (v, text) ->
                val isSel = selected == v
                val bg = if (isSel) MaterialTheme.colorScheme.secondaryContainer
                    else if (dark) Color(0xFF1E2221) else Color.Transparent
                val fg = if (isSel) MaterialTheme.colorScheme.onSecondaryContainer
                    else if (dark) Color(0xFFE5E1E5) else MaterialTheme.colorScheme.onSurfaceVariant
                val brd = if (isSel) Color.Transparent
                    else if (dark) Color(0xFF48464A) else MaterialTheme.colorScheme.outlineVariant
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(bg)
                        .border(1.dp, brd, RoundedCornerShape(12.dp))
                        .clickable { onToggle(v) }
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    Text(text, fontSize = 12.5.sp, fontWeight = if (isSel) FontWeight.Medium else FontWeight.Normal, color = fg)
                }
            }
        }
    }
}

// ---------- 统计卡片 ----------

@Composable
fun RowScope.StatCard(value: String, label: String, compact: Boolean = false, valueColor: Color? = null) {
    Column(
        modifier = Modifier
            .weight(1f)
            .height(if (compact) 78.dp else 86.dp)
            .hwtCardShadow(RoundedCornerShape(20.dp))
            .clip(RoundedCornerShape(20.dp))
            .background(LocalHwtColors.current.card)
            .padding(horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            value,
            fontSize = if (compact) 22.sp else 24.sp,
            fontWeight = FontWeight.SemiBold,
            lineHeight = if (compact) 28.sp else 30.sp,
            color = valueColor ?: MaterialTheme.colorScheme.onSurface,
            maxLines = 1, softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            label, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 3.dp),
            maxLines = 1, softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

// ---------- 按钮 ----------

@Composable
fun HwtButton(
    text: String,
    onClick: () -> Unit,
    filled: Boolean = true,
    enabled: Boolean = true,
    tall: Boolean = false,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(14.dp)
    val bg = when {
        !enabled -> if (filled) MaterialTheme.colorScheme.primary.copy(alpha = 0.12f) else Color.Transparent
        filled -> MaterialTheme.colorScheme.primary
        else -> Color.Transparent
    }
    val fg = when {
        !enabled -> MaterialTheme.colorScheme.onSurfaceVariant
        filled -> MaterialTheme.colorScheme.onPrimary
        else -> MaterialTheme.colorScheme.primary
    }
    Box(
        modifier = modifier
            .clip(shape)
            .background(bg)
            .then(if (filled) Modifier else Modifier.border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f), shape))
            .clickable(enabled = enabled, onClick = onClick)
            .height(if (tall) 48.dp else 42.dp)
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = fg)
    }
}

@Composable
fun HwtTextButton(text: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier.clip(CircleShape).clickable(onClick = onClick).padding(horizontal = 10.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.primary)
    }
}

// ---------- FAB（Bettbox：radius 20，card 底色，primary 图标文字） ----------

@Composable
fun HwtFab(icon: ImageVector, text: String? = null, onClick: () -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    Row(
        modifier = Modifier
            .shadow(6.dp, shape, ambientColor = Color(0x14000000), spotColor = Color(0x1F000000))
            .clip(shape)
            .background(LocalHwtColors.current.card)
            .then(Modifier.border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.14f), shape))
            .clickable(onClick = onClick)
            .padding(horizontal = if (text == null) 0.dp else 18.dp, vertical = 0.dp)
            .height(54.dp)
            .width(if (text == null) 54.dp else Dp.Unspecified),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterHorizontally)
    ) {
        Icon(icon, text, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(21.dp))
        if (text != null) {
            Text(text, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.primary)
        }
    }
}

// ---------- 空态 / Banner / 导航行 ----------

@Composable
fun EmptyState(icon: ImageVector, title: String, sub: String) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier.size(60.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHigh),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(28.dp))
        }
        Text(title, fontSize = 16.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurface)
        Text(sub, fontSize = 13.sp, lineHeight = 20.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
    }
}

enum class BannerTone { Info, Ok, Err }

@Composable
fun Banner(icon: ImageVector, text: String, tone: BannerTone = BannerTone.Info) {
    val colors = LocalHwtColors.current
    val (fg, bg) = when (tone) {
        BannerTone.Ok -> colors.ok to colors.okBg
        BannerTone.Err -> colors.miss to colors.missBg
        BannerTone.Info -> MaterialTheme.colorScheme.onSurfaceVariant to LocalHwtColors.current.card
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = LayoutSpacing.Screen, vertical = 6.dp)
            .then(if (tone == BannerTone.Info) Modifier.hwtCardShadow(RoundedCornerShape(16.dp)) else Modifier)
            .clip(RoundedCornerShape(16.dp))
            .background(if (tone == BannerTone.Info) LocalHwtColors.current.card else bg)
            .padding(12.dp),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(icon, null, tint = if (tone == BannerTone.Info) MaterialTheme.colorScheme.primary else fg, modifier = Modifier.size(16.dp).padding(top = 1.dp))
        Text(text, fontSize = 12.sp, lineHeight = 18.sp, color = fg)
    }
}

/** 分组设置项容器（Bettbox SectionContainer） */
@Composable
fun SettingsGroup(content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = LayoutSpacing.Screen, vertical = 5.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(LocalHwtColors.current.card),
        content = content
    )
}

@Composable
fun SRow(
    icon: ImageVector?,
    title: String,
    sub: String? = null,
    onClick: (() -> Unit)? = null,
    showDivider: Boolean = true,
    trailing: @Composable (() -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = LayoutSpacing.Screen, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (icon != null) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(21.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurface)
            if (!sub.isNullOrEmpty()) {
                Text(sub, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 2.dp), lineHeight = 16.sp)
            }
        }
        if (trailing != null) trailing()
    }
    if (showDivider) {
        Box(
            Modifier
                .padding(start = if (icon != null) 51.dp else 16.dp, end = 16.dp)
                .fillMaxWidth()
                .height(0.6.dp)
                .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
        )
    }
}

@Composable
fun NavRow(icon: ImageVector, title: String, sub: String?, onClick: () -> Unit) {
    SRow(icon = icon, title = title, sub = sub, onClick = onClick, trailing = {
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f), modifier = Modifier.size(18.dp))
    })
}

@Composable
fun SelectPill(text: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.width(4.dp))
        Icon(Icons.Filled.KeyboardArrowDown, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
    }
}

@Composable
fun HwtSwitch(checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    // Bettbox switchTheme：thumb 无图标，off 轨道 surfaceContainerHighest
    val w = 44.dp; val h = 26.dp
    Box(
        modifier = Modifier
            .size(w, h)
            .clip(RoundedCornerShape(13.dp))
            .background(if (checked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHighest)
            .clickable { onCheckedChange(!checked) }
    ) {
        Box(
            modifier = Modifier
                .align(if (checked) Alignment.CenterEnd else Alignment.CenterStart)
                .padding(horizontal = 3.dp)
                .size(20.dp)
                .clip(CircleShape)
                .background(if (checked) MaterialTheme.colorScheme.onPrimary else Color.White)
        )
    }
}

// ---------- 底部悬浮胶囊导航（Bettbox GoogleBottomNavBar） ----------

data class NavItem(val key: String, val label: String, val icon: ImageVector)

@Composable
fun BottomNavBar(items: List<NavItem>, selected: String, onSelect: (String) -> Unit) {
    Box(modifier = Modifier.fillMaxWidth().navigationBarsPadding()) {
        val isDark = LocalHwtColors.current.isDark
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 14.dp)
                .shadow(
                    18.dp, CircleShape,
                    ambientColor = if (isDark) Color(0x66000000) else Color(0x26000000),
                    spotColor = if (isDark) Color(0x80000000) else Color(0x33000000)
                )
                .clip(CircleShape)
                .background(LocalHwtColors.current.navBar)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (isDark) 0.6f else 0.85f), CircleShape)
                .height(60.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            items.forEach { item ->
                val active = item.key == selected
                val tint = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxSize()
                        .padding(4.dp)
                        .clip(CircleShape)
                        .background(if (active) MaterialTheme.colorScheme.primary.copy(alpha = 0.12f) else Color.Transparent)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { onSelect(item.key) },
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Icon(item.icon, item.label, tint = tint, modifier = Modifier.size(22.dp))
                        Text(item.label, fontSize = 10.5.sp, fontWeight = FontWeight.Medium, color = tint, lineHeight = 12.sp)
                    }
                }
            }
        }
    }
}

// ---------- 输入框（Bettbox _FieldInputBorder：16 圆角填充框） ----------

@Composable
fun HwtTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    numeric: Boolean = false,
    singleLine: Boolean = true
) {
    val shape = RoundedCornerShape(16.dp)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerLowest)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
            .height(48.dp)
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        if (value.isEmpty()) {
            Text(placeholder, fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f))
        }
        androidx.compose.foundation.text.BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = singleLine,
            textStyle = androidx.compose.ui.text.TextStyle(fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurface),
            keyboardOptions = if (numeric) androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number) else androidx.compose.foundation.text.KeyboardOptions.Default,
            cursorBrush = androidx.compose.ui.graphics.SolidColor(MaterialTheme.colorScheme.primary),
            modifier = Modifier.fillMaxWidth()
        )
    }
}

// ---------- Toast ----------

object ToastBus {
    data class Toast(val id: Long, val message: String)
    private var nextId = 0L
    private val _msg = kotlinx.coroutines.flow.MutableStateFlow<Toast?>(null)
    val msg: kotlinx.coroutines.flow.StateFlow<Toast?> = _msg

    fun show(m: String) { _msg.value = Toast(++nextId, m) }
    fun clear(id: Long? = null) {
        if (id == null || _msg.value?.id == id) _msg.value = null
    }
}

@Composable
fun BoxScope.ToastHost() {
    val toast by ToastBus.msg.collectAsStateCompat()
    if (toast != null) {
        LaunchedEffect(toast!!.id) {
            delay(1800)
            ToastBus.clear(toast!!.id)
        }
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(16.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(Color(0xFF322F35))
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Text(toast!!.message, fontSize = 13.sp, color = Color(0xFFF5EFF7))
        }
    }
}

@Composable
fun <T> StateFlow<T>.collectAsStateCompat(): State<T> = collectAsStateWithLifecycle()

// ---------- 底部抽屉弹窗（Bettbox BottomSheet 风格替代居中弹窗） ----------

data class DialogOption(val v: String, val label: String)
data class DialogMenuItem(val act: String, val icon: ImageVector, val label: String, val sub: String, val danger: Boolean = false)

sealed interface DialogBody {
    data class Text(val text: String) : DialogBody
    data class Options(val options: List<DialogOption>, val value: String, val onPick: (String) -> Unit) : DialogBody
    data class Menu(val items: List<DialogMenuItem>, val onPick: (String) -> Unit) : DialogBody
    data class Input(
        val value: String,
        val placeholder: String,
        val hint: String,
        val numeric: Boolean = false,
        val onOk: (String) -> Boolean
    ) : DialogBody
    /** 自定义表单内容（由业务在确认回调里校验通过后再自行调用 onDismiss 关闭弹窗） */
    data class Custom(val content: @Composable ColumnScope.() -> Unit) : DialogBody
}

data class DialogConfig(
    val title: String,
    val body: DialogBody,
    val cancel: String = "取消",
    val confirm: String? = null,
    val onConfirm: (() -> Unit)? = null
)

@Composable
fun HwtDialogHost(config: DialogConfig?, onDismiss: () -> Unit) {
    if (config == null) return
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        // 锁死系统不自动推/缩弹窗窗口（部分 ROM 会把 fitTypes 内缩与 imePadding 叠加，导致双重抬升），
        // 改为实测窗口根布局底边在屏幕上的坐标与输入法顶边坐标，动态算出贴合间距，保证底边正好贴在键盘上沿。
        val dialogWindow = (LocalView.current.parent as? DialogWindowProvider)?.window
        LaunchedEffect(dialogWindow) {
            dialogWindow?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING)
        }
        val density = LocalDensity.current
        val liftDp = with(density) { WindowInsets.ime.getBottom(density).toDp() }

        Box(
            modifier = Modifier.fillMaxSize()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                ),
            contentAlignment = Alignment.BottomCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (liftDp > 0.dp) Modifier.padding(bottom = liftDp) else Modifier.navigationBarsPadding())
                    .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .clickable(enabled = false) {}
                    .padding(horizontal = 16.dp)
                    .padding(top = 10.dp, bottom = 22.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                Box(
                    Modifier.width(34.dp).height(4.dp).clip(RoundedCornerShape(2.dp))
                        .background(MaterialTheme.colorScheme.outlineVariant).align(Alignment.CenterHorizontally)
                )
                Spacer(Modifier.height(14.dp))
                Text(config.title, fontSize = 18.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurface)
                Spacer(Modifier.height(12.dp))
                when (val body = config.body) {
                    is DialogBody.Text -> {
                        Text(body.text, fontSize = 14.sp, lineHeight = 21.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(20.dp))
                    }
                    is DialogBody.Options -> {
                        SettingsGroup {
                            body.options.forEachIndexed { i, opt ->
                                val sel = opt.v == body.value
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { body.onPick(opt.v); onDismiss() }
                                        .padding(horizontal = 16.dp, vertical = 13.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        opt.label, fontSize = 15.sp,
                                        fontWeight = if (sel) FontWeight.Medium else FontWeight.Normal,
                                        color = if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                    )
                                    if (sel) Icon(Icons.Filled.Check, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(19.dp))
                                }
                                if (i != body.options.lastIndex) {
                                    Box(Modifier.padding(start = 16.dp).fillMaxWidth().height(0.6.dp).background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)))
                                }
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                    }
                    is DialogBody.Menu -> {
                        SettingsGroup {
                            body.items.forEachIndexed { i, item ->
                                val tint = if (item.danger) LocalHwtColors.current.miss else MaterialTheme.colorScheme.onSurfaceVariant
                                Row(
                                    modifier = Modifier.fillMaxWidth().clickable { body.onPick(item.act) }.padding(horizontal = 16.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                                ) {
                                    Icon(item.icon, null, tint = tint, modifier = Modifier.size(21.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(item.label, fontSize = 15.sp, color = if (item.danger) LocalHwtColors.current.miss else MaterialTheme.colorScheme.onSurface)
                                        if (item.sub.isNotEmpty()) {
                                            Text(item.sub, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp))
                                        }
                                    }
                                }
                                if (i != body.items.lastIndex) {
                                    Box(Modifier.padding(start = 51.dp).fillMaxWidth().height(0.6.dp).background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)))
                                }
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                    }
                    is DialogBody.Input -> {
                        var text by remember { mutableStateOf(body.value) }
                        HwtTextField(text, { text = it }, body.placeholder, numeric = body.numeric)
                        if (body.hint.isNotEmpty()) {
                            Text(body.hint, fontSize = 12.sp, lineHeight = 17.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 4.dp, top = 8.dp))
                        }
                        Spacer(Modifier.height(18.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            HwtButton(config.cancel, onClick = onDismiss, filled = false)
                            if (config.confirm != null) {
                                Spacer(Modifier.width(10.dp))
                                HwtButton(config.confirm, onClick = {
                                    if (body.onOk(text.trim()) != false) onDismiss()
                                })
                            }
                        }
                        return@Column
                    }
                    is DialogBody.Custom -> {
                        body.content(this@Column)
                        Spacer(Modifier.height(16.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            HwtButton(config.cancel, onClick = onDismiss, filled = false)
                            if (config.confirm != null) {
                                Spacer(Modifier.width(10.dp))
                                HwtButton(config.confirm, onClick = { config.onConfirm?.invoke() })
                            }
                        }
                        return@Column
                    }
                }
                if (bodyIsConfirmable(config)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                        if (config.cancel.isNotEmpty()) HwtButton(config.cancel, onClick = onDismiss, filled = false)
                        if (config.confirm != null && config.onConfirm != null) {
                            Spacer(Modifier.width(10.dp))
                            HwtButton(config.confirm, onClick = { config.onConfirm.invoke(); onDismiss() })
                        }
                    }
                }
            }
        }
    }
}

private fun bodyIsConfirmable(config: DialogConfig): Boolean =
    config.body is DialogBody.Text || config.body is DialogBody.Input
