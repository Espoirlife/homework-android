package com.hwt.teacher.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavHostController
import com.hwt.teacher.ui.components.AppTopBar
import com.hwt.teacher.ui.components.DialogBody
import com.hwt.teacher.ui.components.DialogConfig
import com.hwt.teacher.ui.components.DialogOption
import com.hwt.teacher.ui.components.EmptyState
import com.hwt.teacher.ui.components.GroupTitle
import com.hwt.teacher.ui.components.HwtButton
import com.hwt.teacher.ui.components.HwtCard
import com.hwt.teacher.ui.components.HwtDialogHost
import com.hwt.teacher.ui.components.HwtDivider
import com.hwt.teacher.ui.components.HwtSwitch
import com.hwt.teacher.ui.components.HwtTabRow
import com.hwt.teacher.ui.components.HwtTextButton
import com.hwt.teacher.ui.components.IconButton
import com.hwt.teacher.ui.components.LayoutSpacing
import com.hwt.teacher.ui.components.SelectPill
import com.hwt.teacher.ui.components.SettingsGroup
import com.hwt.teacher.ui.components.StatusChip
import com.hwt.teacher.ui.components.collectAsStateCompat
import com.hwt.teacher.vm.QrViewModel

@Composable
fun QrPrintScreen(
    nav: NavHostController,
    initialStudentId: String? = null,
    initialClassId: String? = null,
    vm: QrViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val classes by vm.classes.collectAsStateCompat()
    val currentClass by vm.currentClass.collectAsStateCompat()
    val settings by vm.settings.collectAsStateCompat()
    val students by vm.students.collectAsStateCompat()

    // 自选补打状态
    val pickerClassId by vm.pickerClassId.collectAsStateCompat()
    val selectedIds by vm.selectedStudentIds.collectAsStateCompat()
    val selectedEntries by vm.selectedEntries.collectAsStateCompat()
    val expandedStudents by vm.expandedStudents.collectAsStateCompat()
    val pickerStudents by vm.pickerStudents.collectAsStateCompat()

    var mode by rememberSaveable { mutableStateOf(if (initialStudentId != null) "pick" else "all") }
    var dialog by remember { mutableStateOf<DialogConfig?>(null) }

    // 从学生菜单「多人补打…」跳入时自动切到自选补打并预选该学生
    LaunchedEffect(initialStudentId) {
        if (initialStudentId != null) {
            mode = "pick"
            vm.preselectStudent(initialStudentId, initialClassId)
            initialClassId?.let { vm.setPickerClass(it) }
        }
    }

    fun numOptions(values: List<Int>, suffix: String = "") =
        values.map { DialogOption(it.toString(), "$it$suffix") }

    val studentList = students.orEmpty()
    val perRow = settings.qrPerRow.coerceIn(2, 8)
    val rowsPerPage = QrSheetLayout.rowsPerPage(settings.qrPerRow, settings.qrMargin, settings.qrWithNo)
    val perPage = settings.qrPerRow * rowsPerPage
    val classesById = remember(classes) { classes.associateBy { it.id } }

    val selectedCount = selectedEntries.size
    val printList = if (mode == "all") studentList else expandedStudents
    val canPrint = if (mode == "all") (currentClass != null && studentList.isNotEmpty()) else printList.isNotEmpty()
    val crossClass = mode == "pick" && selectedEntries.map { it.first.student.classId }.toSet().size > 1
    val hasCustomCopies = mode == "pick" && selectedEntries.any { it.second > 1 }

    fun doPrint() {
        if (!canPrint) return
        // pick 模式的 printList 已按每人份数展开，直接打印即可
        QrPrintHelper.print(context, printList, settings.qrPerRow, settings.qrMargin, settings.qrLevel, settings.qrWithNo)
    }

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        AppTopBar("二维码打印", onBack = { nav.popBackStack() }, actions = {
            IconButton(AppIcons.Print, "打印") { doPrint() }
        })

        HwtTabRow(
            listOf("all" to "全班打印", "pick" to "自选补打"),
            mode
        ) { mode = it }

        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 36.dp)) {
            GroupTitle("排版参数")
            SettingsGroup {
                if (mode == "all") {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("班级", fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurface)
                        SelectPill(currentClass?.name ?: "无") {
                            dialog = DialogConfig(
                                "切换班级",
                                DialogBody.Options(classes.map { DialogOption(it.id, it.name) }, currentClass?.id ?: "") { v -> vm.switchClass(v) },
                                cancel = "关闭"
                            )
                        }
                    }
                    HwtDivider()
                }
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("每行个数", fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurface)
                    SelectPill(settings.qrPerRow.toString()) {
                        dialog = DialogConfig(
                            "每行个数",
                            DialogBody.Options(numOptions((2..8).toList()), settings.qrPerRow.toString())
                            { v -> vm.updateParams(v.toInt(), settings.qrMargin, settings.qrLevel, settings.qrWithNo) },
                            cancel = "关闭"
                        )
                    }
                }
                HwtDivider()
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("容错级别", fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurface)
                    SelectPill(settings.qrLevel) {
                        dialog = DialogConfig(
                            "容错级别",
                            DialogBody.Options(listOf("L", "M", "Q", "H").map { DialogOption(it, it) }, settings.qrLevel)
                            { v -> vm.updateParams(settings.qrPerRow, settings.qrMargin, v, settings.qrWithNo) },
                            cancel = "关闭"
                        )
                    }
                }
                HwtDivider()
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("页边距", fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurface)
                    SelectPill("${settings.qrMargin} mm") {
                        dialog = DialogConfig(
                            "页边距",
                            DialogBody.Options(numOptions(QrSheetLayout.MARGIN_OPTIONS, " mm"), settings.qrMargin.toString())
                            { v -> vm.updateParams(settings.qrPerRow, v.toInt(), settings.qrLevel, settings.qrWithNo) },
                            cancel = "关闭"
                        )
                    }
                }
                HwtDivider()
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("包含学号", fontSize = 15.sp, modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurface)
                    HwtSwitch(settings.qrWithNo) {
                        vm.updateParams(settings.qrPerRow, settings.qrMargin, settings.qrLevel, it)
                    }
                }
            }

            if (mode == "pick") {
                GroupTitle("选择补打学生（可跨班级、每人可选不同份数）")
                HwtCard(
                    modifier = Modifier.padding(horizontal = LayoutSpacing.Screen),
                    contentPadding = 14.dp
                ) {
                    // 班级选择胶囊横滑
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        classes.forEach { cls ->
                            StatusChip(text = cls.name, selected = pickerClassId == cls.id, onClick = { vm.setPickerClass(cls.id) })
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row {
                            HwtTextButton("本班全选") { vm.selectAllInPickerClass() }
                            HwtTextButton("本班清空") { vm.clearPickerClassSelection() }
                        }
                        val pickedClassCount = selectedEntries.map { it.first.student.classId }.toSet().size
                        Text(
                            "已选 $selectedCount 人" + if (pickedClassCount > 1) "（$pickedClassCount 个班）" else "",
                            fontSize = 12.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Spacer(Modifier.height(8.dp))

                    // 当前浏览班级的学生勾选网格（3 列），已勾选且份数 >1 时右上角标显示 ×N
                    val countById = remember(selectedEntries) { selectedEntries.associate { it.first.student.id to it.second } }
                    pickerStudents.chunked(3).forEach { rowStu ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            rowStu.forEach { s ->
                                val sel = s.student.id in selectedIds
                                val cnt = countById[s.student.id] ?: 1
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(if (sel) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh)
                                        .clickable { vm.toggleStudent(s.student.id) }
                                        .padding(horizontal = 10.dp, vertical = 8.dp)
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                        Text(s.code, fontSize = 10.5.sp, color = if (sel) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                                        if (sel) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                if (cnt > 1) {
                                                    Text("×$cnt", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                                                    Spacer(Modifier.width(3.dp))
                                                }
                                                Icon(Icons.Filled.Check, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(13.dp))
                                            }
                                        }
                                    }
                                    Text(
                                        s.student.name, fontSize = 13.5.sp, fontWeight = FontWeight.Medium,
                                        color = if (sel) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp)
                                    )
                                }
                            }
                            repeat(3 - rowStu.size) { Spacer(Modifier.weight(1f)) }
                        }
                        Spacer(Modifier.height(8.dp))
                    }

                    // 已选学生的独立份数调节区：每个人可以打不同数量的贴纸
                    if (selectedEntries.isNotEmpty()) {
                        Spacer(Modifier.height(2.dp))
                        HwtDivider()
                        Spacer(Modifier.height(10.dp))
                        Text(
                            "份数设置（同一人的几枚连在一起排，方便剪下分发）",
                            fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("全部设为", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            listOf(1, 2, 3, 5).forEach { n ->
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                        .clickable { vm.setAllSelectedCopies(n) }
                                        .padding(horizontal = 10.dp, vertical = 5.dp)
                                ) {
                                    Text("$n 份", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface)
                                }
                            }
                        }
                        Spacer(Modifier.height(10.dp))

                        selectedEntries.chunked(2).forEach { pairRow ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                pairRow.forEach { (s, cnt) ->
                                    Row(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                            .padding(horizontal = 8.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(Modifier.weight(1f)) {
                                            Text(
                                                s.student.name, fontSize = 12.5.sp, fontWeight = FontWeight.Medium,
                                                color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                if (crossClass) "${classesById[s.student.classId]?.name.orEmpty()} · ${s.code}" else s.code,
                                                fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Spacer(Modifier.width(4.dp))
                                        StepperButton("−", enabled = cnt > 1) { vm.setStudentCopies(s.student.id, cnt - 1) }
                                        Text(
                                            "$cnt", fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                                            textAlign = TextAlign.Center,
                                            modifier = Modifier.width(28.dp),
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        StepperButton("＋", enabled = cnt < QrViewModel.MAX_COPIES_PER_STUDENT) { vm.setStudentCopies(s.student.id, cnt + 1) }
                                    }
                                }
                                repeat(2 - pairRow.size) { Spacer(Modifier.weight(1f)) }
                            }
                            Spacer(Modifier.height(6.dp))
                        }
                    } else {
                        Text(
                            "切换上方班级标签可继续勾其他班学生，已选不会丢失。",
                            fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 2.dp)
                        )
                    }
                }
            }

            GroupTitle(if (mode == "all") "A4 预览" else "补打预览")
            when {
                mode == "all" && students == null -> Unit // 名单未读出留白
                mode == "all" && studentList.isEmpty() -> EmptyState(AppIcons.Qr, "没有学生", "先导入名单才能生成贴纸")
                printList.isEmpty() -> {
                    Text(
                        "还没有勾选学生。在上面勾选 1 名或多名学生后即可预览和打印。",
                        fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp)
                    )
                }
                else -> {
                    StickerGridPreview(
                        students = printList.take(perPage),
                        perRow = perRow,
                        level = settings.qrLevel,
                        withNo = settings.qrWithNo,
                        classesById = classesById,
                        showClassTag = crossClass,
                        modifier = Modifier.padding(horizontal = LayoutSpacing.Screen)
                    )
                    val pageCount = (printList.size + perPage - 1) / perPage
                    val caption = if (mode == "all") {
                        "A4 排版预览 · ${settings.qrPerRow} × $rowsPerPage = $perPage 枚 / 页 · 共 ${studentList.size} 人 · 虚线为裁切边"
                    } else {
                        buildString {
                            append("补打预览 · 已选 $selectedCount 人")
                            if (hasCustomCopies) append(" · 共 ${printList.size} 枚")
                            append(" · 共 $pageCount 页（单页 $perPage 枚）")
                            if (crossClass) append(" · 跨班级混排")
                        }
                    }
                    Text(
                        if (pageCount > 1) "$caption\n仅展示第 1 页，其余 ${pageCount - 1} 页在打印件中依次排满" else caption,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Row(
                Modifier.fillMaxWidth().padding(horizontal = LayoutSpacing.Screen, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (mode == "pick" && selectedIds.isNotEmpty()) {
                    HwtButton("清空选择", onClick = { vm.clearSelection() }, filled = false, modifier = Modifier.weight(1f))
                }
                HwtButton(
                    when {
                        mode == "all" -> "打印 ${studentList.size} 人"
                        hasCustomCopies -> "打印 ${printList.size} 枚"
                        else -> "打印 ${printList.size} 人"
                    },
                    onClick = { doPrint() },
                    enabled = canPrint,
                    filled = true,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }

    HwtDialogHost(dialog) { dialog = null }
}

@Composable
private fun StepperButton(label: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(26.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(
                if (enabled) MaterialTheme.colorScheme.surfaceContainerLowest
                else MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.4f)
            )
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            label, fontSize = 15.sp, fontWeight = FontWeight.Medium,
            color = if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
        )
    }
}
