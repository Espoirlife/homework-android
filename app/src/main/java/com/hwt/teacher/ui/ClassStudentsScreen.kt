package com.hwt.teacher.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.hilt.navigation.compose.hiltViewModel
import com.hwt.teacher.data.ClassCardView
import com.hwt.teacher.data.ClassEntity
import com.hwt.teacher.ui.components.AppTopBar
import com.hwt.teacher.ui.components.CardHeader
import com.hwt.teacher.ui.components.DChip
import com.hwt.teacher.ui.components.DChipTone
import com.hwt.teacher.ui.components.DialogBody
import com.hwt.teacher.ui.components.DialogConfig
import com.hwt.teacher.ui.components.DialogMenuItem
import com.hwt.teacher.ui.components.EmptyState
import com.hwt.teacher.ui.components.HwtButton
import com.hwt.teacher.ui.components.HwtCard
import com.hwt.teacher.ui.components.HwtDialogHost
import com.hwt.teacher.ui.components.HwtSwitch
import com.hwt.teacher.ui.components.HwtTextField
import com.hwt.teacher.ui.components.LayoutSpacing
import com.hwt.teacher.ui.components.ShortcutTile
import com.hwt.teacher.ui.components.ToastBus
import com.hwt.teacher.ui.components.collectAsStateCompat
import com.hwt.teacher.vm.AppViewModel

/**
 * 方案 B 首页：底部保留「班级」标签，页面本身仪表盘化——
 * 顶部当前班级控制大卡 + 四个快捷入口，下方全部班级卡片列表。
 */
@Composable
fun ClassStudentsScreen(
    nav: androidx.navigation.NavHostController,
    vm: AppViewModel = hiltViewModel(),
    onOpenHomework: () -> Unit = {},
    onOpenReport: () -> Unit = {}
) {
    val classCards by vm.classCards.collectAsStateCompat()
    val currentClass by vm.currentClass.collectAsStateCompat()

    var dialog by remember { mutableStateOf<DialogConfig?>(null) }
    var newClassDialog by remember { mutableStateOf(false) }
    var ruleDialogClass by remember { mutableStateOf<String?>(null) }
    var switchSheet by remember { mutableStateOf(false) }

    fun openClassMenu(c: ClassCardView) {
        dialog = DialogConfig(
            title = "${c.classEntity.name} · 班级设置",
            body = DialogBody.Menu(
                items = listOf(
                    DialogMenuItem("cls-rename", AppIcons.Groups, "修改班级名称", c.classEntity.name),
                    DialogMenuItem("cls-note", AppIcons.Info, "修改备注", c.classEntity.note.ifEmpty { "暂无备注" }),
                    DialogMenuItem("cls-rule", AppIcons.Qr, "学号规则", "前缀 ${c.classEntity.prefix.ifEmpty { "无" }} · 补零 ${c.classEntity.digits} 位 · 回收空号 ${if (c.classEntity.recycle) "开" else "关"}"),
                    DialogMenuItem("cls-renumber", AppIcons.Restore, "一键重排学号", "按当前顺序重新连续编号"),
                    DialogMenuItem("cls-del", AppIcons.Delete, "删除班级", "${c.studentCount} 名学生 · ${c.assignmentCount} 份作业将一并删除", danger = true)
                ),
                onPick = { act ->
                    when (act) {
                        "cls-rename" -> dialog = DialogConfig(
                            "修改班级名称",
                            DialogBody.Input(c.classEntity.name, "班级名称", "") {
                                if (it.isEmpty()) { ToastBus.show("请输入班级名称"); false }
                                else { vm.renameClass(c.classEntity.id, it); true }
                            },
                            confirm = "确定"
                        )
                        "cls-note" -> dialog = DialogConfig(
                            "修改备注",
                            DialogBody.Input(c.classEntity.note, "如：2025 秋季 · 数学", "") {
                                vm.updateClassNote(c.classEntity.id, it); true
                            },
                            confirm = "确定"
                        )
                        "cls-rule" -> {
                            ruleDialogClass = c.classEntity.id
                            dialog = null
                        }
                        "cls-renumber" -> dialog = DialogConfig(
                            "重排${c.classEntity.name}学号？",
                            DialogBody.Text(
                                "将按当前顺序重编为 01-${c.studentCount.toString().padStart(c.classEntity.digits.coerceIn(1, 4), '0')}（${c.studentCount} 人）。\n" +
                                    "已打印贴纸上的学号将与系统不一致，建议重新打印；二维码按学生身份定位，扫码录入仍能对应到正确的人。"
                            ),
                            cancel = "取消", confirm = "重排",
                            onConfirm = { vm.renumberClass(c.classEntity.id) }
                        )
                        "cls-del" -> dialog = DialogConfig(
                            "删除${c.classEntity.name}？",
                            DialogBody.Text("${c.studentCount} 名学生、${c.assignmentCount} 份作业及全部记录将一并删除，不可撤销。"),
                            cancel = "取消", confirm = "删除",
                            onConfirm = { vm.deleteClass(c.classEntity.id) }
                        )
                    }
                }
            ),
            cancel = "关闭"
        )
    }

    Column(Modifier.fillMaxSize()) {
        AppTopBar("班级")

        val cards = classCards
        if (cards == null) {
            // 首帧数据未就绪留白，避免闪烁
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 128.dp)
            ) {
                    if (currentClass != null) {
                        val cur = currentClass!!
                        val curCard = cards.firstOrNull { it.classEntity.id == cur.id }
                        item {
                            HwtCard(
                                modifier = Modifier.padding(horizontal = LayoutSpacing.Screen),
                                onClick = { nav.navigate("students/${cur.id}") }
                            ) {
                                CardHeader(AppIcons.Groups, "当前班级") {
                                    DChip(text = "切换班级", icon = AppIcons.Restore, onClick = { switchSheet = true })
                                }
                                Row(
                                    Modifier.fillMaxWidth().padding(bottom = 12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text(cur.name, fontSize = 26.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
                                        Text(
                                            "前缀 ${cur.prefix.ifEmpty { "无" }} · ${cur.digits} 位补零 · ${curCard?.studentCount ?: 0} 名学生",
                                            fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 5.dp)
                                        )
                                    }
                                    Spacer(Modifier.width(12.dp))
                                    Box(
                                        modifier = Modifier
                                            .size(56.dp)
                                            .clip(RoundedCornerShape(28.dp))
                                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.13f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(AppIcons.Qr, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(28.dp))
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    DChip("进入学生名单", icon = AppIcons.ChevronRight)
                                    curCard?.let { DChip("${it.assignmentCount} 份作业", tone = DChipTone.Neutral, onClick = onOpenReport) }
                                }
                            }
                        }
                        item {
                            Column(Modifier.padding(horizontal = LayoutSpacing.Screen).padding(top = 10.dp)) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    ShortcutTile(AppIcons.Groups, "学生名单", Modifier.weight(1f)) { nav.navigate("students/${cur.id}") }
                                    ShortcutTile(AppIcons.Folder, "Excel 导入", Modifier.weight(1f)) { nav.navigate("wizard") }
                                }
                                Spacer(Modifier.height(10.dp))
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    ShortcutTile(AppIcons.Assignment, "作业录入", Modifier.weight(1f)) { onOpenHomework() }
                                    ShortcutTile(AppIcons.Print, "打印贴纸", Modifier.weight(1f)) { nav.navigate("qr") }
                                }
                            }
                        }
                        item {
                            Row(
                                Modifier.fillMaxWidth().padding(start = 24.dp, end = LayoutSpacing.Screen, top = 16.dp, bottom = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("全部班级（${cards.size}）", fontSize = 13.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f))
                                HwtButton("新建班级", onClick = { newClassDialog = true }, filled = false)
                            }
                        }
                    } else {
                        item {
                            Row(
                                Modifier.fillMaxWidth().padding(start = 24.dp, end = LayoutSpacing.Screen, top = 16.dp, bottom = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("我的班级（${cards.size}）", fontSize = 13.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f))
                                HwtButton("新建班级", onClick = { newClassDialog = true }, filled = false)
                            }
                        }
                    }

                    if (cards.isEmpty()) {
                        item { EmptyState(AppIcons.School, "还没有班级", "点上方「新建班级」创建一个班级开始使用") }
                    } else {
                        items(cards.size, key = { cards[it].classEntity.id }) { i ->
                            val card = cards[i]
                            val isCur = card.classEntity.id == currentClass?.id
                            HwtCard(
                                modifier = Modifier.padding(horizontal = LayoutSpacing.Screen, vertical = 5.dp),
                                onClick = {
                                    vm.switchClass(card.classEntity.id)
                                    nav.navigate("students/${card.classEntity.id}")
                                },
                                onLongClick = { openClassMenu(card) },
                                selected = isCur
                            ) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text(card.classEntity.name, fontSize = 15.5.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
                                        Text(
                                            "${card.studentCount} 名学生 · ${card.assignmentCount} 份作业" +
                                                if (card.classEntity.note.isNotEmpty()) " · ${card.classEntity.note}" else "",
                                            fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 3.dp)
                                        )
                                    }
                                    if (isCur) {
                                        DChip("当前", icon = AppIcons.Check)
                                    } else {
                                        Icon(AppIcons.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
                                    }
                                }
                            }
                        }
                    }
            }
        }
    }

    HwtDialogHost(dialog) { dialog = null }

    // 切换班级底部弹层
    HwtDialogHost(
        if (switchSheet) DialogConfig(
            title = "切换班级",
            body = DialogBody.Options(
                options = classCards.orEmpty().map { com.hwt.teacher.ui.components.DialogOption(it.classEntity.id, it.classEntity.name) },
                value = currentClass?.id ?: "",
                onPick = { vm.switchClass(it) }
            ),
            cancel = "关闭"
        ) else null
    ) { switchSheet = false }

    if (newClassDialog) {
        NewClassDialog(
            onCreate = { name, prefix, digits, recycle -> vm.createClass(name, prefix, digits, recycle) },
            onDismiss = { newClassDialog = false }
        )
    }

    val ruleClass = ruleDialogClass
    val ruleEntity = classCards?.firstOrNull { it.classEntity.id == ruleClass }?.classEntity
    if (ruleClass != null && ruleEntity != null) {
        ClassRuleDialog(
            initial = ruleEntity,
            onSave = { prefix, digits, recycle ->
                vm.updateClassRule(ruleClass, prefix, digits, recycle)
                ruleDialogClass = null
            },
            onDismiss = { ruleDialogClass = null }
        )
    }
}

@Composable
fun NewClassDialog(
    onCreate: (String, String, Int, Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf("") }
    var prefix by remember { mutableStateOf("") }
    var digits by remember { mutableStateOf("2") }
    var recycle by remember { mutableStateOf(false) }
    FormSheet(title = "新建班级", onDismiss = onDismiss, confirmText = "创建", onConfirm = {
        if (name.isBlank()) { ToastBus.show("请输入班级名称") } else {
            onCreate(name, prefix, digits.toIntOrNull()?.coerceIn(1, 4) ?: 2, recycle)
            onDismiss()
        }
    }) {
        Text("班级名称", fontSize = 12.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(6.dp))
        HwtTextField(name, { name = it }, "例：五班（3）")
        Spacer(Modifier.height(12.dp))
        SampleForm(prefix, { prefix = it }, digits, { digits = it }, recycle, { recycle = it })
    }
}

@Composable
fun ClassRuleDialog(
    initial: ClassEntity,
    onSave: (String, Int, Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    var prefix by remember { mutableStateOf(initial.prefix) }
    var digits by remember { mutableStateOf(initial.digits.toString()) }
    var recycle by remember { mutableStateOf(initial.recycle) }
    FormSheet(title = "学号规则", onDismiss = onDismiss, confirmText = "保存", onConfirm = {
        onSave(prefix, digits.toIntOrNull()?.coerceIn(1, 4) ?: 2, recycle)
        onDismiss()
    }) {
        SampleForm(prefix, { prefix = it }, digits, { digits = it }, recycle, { recycle = it })
    }
}

/** 表单类底部弹层（统一与 HwtDialogHost 的 BottomSheet 风格一致） */
@Composable
fun FormSheet(
    title: String,
    onDismiss: () -> Unit,
    confirmText: String,
    onConfirm: () -> Unit,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier.fillMaxSize().clickable(onClick = onDismiss),
            contentAlignment = Alignment.BottomCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .clickable(enabled = false, onClick = {})
                    .padding(horizontal = 16.dp)
                    .navigationBarsPadding()
                    .padding(top = 12.dp, bottom = 22.dp)
            ) {
                Box(
                    Modifier.width(34.dp).height(4.dp).clip(RoundedCornerShape(2.dp))
                        .background(MaterialTheme.colorScheme.outlineVariant).align(Alignment.CenterHorizontally)
                )
                Spacer(Modifier.height(14.dp))
                Text(title, fontSize = 18.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Medium, color = MaterialTheme.colorScheme.onSurface)
                Spacer(Modifier.height(12.dp))
                content()
                Spacer(Modifier.height(16.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    HwtButton("取消", onClick = onDismiss, filled = false)
                    Spacer(Modifier.width(10.dp))
                    HwtButton(confirmText, onClick = onConfirm)
                }
            }
        }
    }
}

@Composable
private fun SampleForm(
    prefix: String,
    onPrefix: (String) -> Unit,
    digits: String,
    onDigits: (String) -> Unit,
    recycle: Boolean,
    onRecycle: (Boolean) -> Unit
) {
    Text("学号前缀（可空）", fontSize = 12.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Spacer(Modifier.height(6.dp))
    HwtTextField(prefix, onPrefix, "如：43")
    Spacer(Modifier.height(10.dp))
    Text("补零位数", fontSize = 12.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Spacer(Modifier.height(6.dp))
    HwtTextField(digits, { onDigits(it.filter { c -> c.isDigit() }.take(1)) }, "2", numeric = true)
    Spacer(Modifier.height(4.dp))
    val d = digits.toIntOrNull()?.coerceIn(1, 4) ?: 2
    val sample = listOf(1, 2, 3).joinToString("、") { prefix + it.toString().padStart(d, '0') }
    Text("示例学号：$sample…", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Spacer(Modifier.height(10.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("回收空号", fontSize = 14.sp, modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurface)
        HwtSwitch(recycle, onRecycle)
    }
}
