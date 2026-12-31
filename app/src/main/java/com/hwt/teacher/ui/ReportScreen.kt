package com.hwt.teacher.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.hwt.teacher.data.AssignmentRowView
import com.hwt.teacher.data.Completion
import com.hwt.teacher.data.Correction
import com.hwt.teacher.data.EntryRowView
import com.hwt.teacher.data.PersonReport
import com.hwt.teacher.data.StudentView
import com.hwt.teacher.util.DateUtil
import com.hwt.teacher.util.ReportExporter
import com.hwt.teacher.util.ShareUtil
import com.hwt.teacher.ui.components.AppTopBar
import com.hwt.teacher.ui.components.Banner
import com.hwt.teacher.ui.components.ClassSelector
import com.hwt.teacher.ui.components.DialogBody
import com.hwt.teacher.ui.components.DialogConfig
import com.hwt.teacher.ui.components.DialogOption
import com.hwt.teacher.ui.components.HwtButton
import com.hwt.teacher.ui.components.HwtDialogHost
import com.hwt.teacher.ui.components.HwtDivider
import com.hwt.teacher.ui.components.HwtTabRow
import com.hwt.teacher.ui.components.HwtCard
import com.hwt.teacher.ui.components.StatCard
import com.hwt.teacher.ui.components.ToastBus
import com.hwt.teacher.ui.components.collectAsStateCompat
import com.hwt.teacher.ui.theme.LocalHwtColors
import com.hwt.teacher.vm.ReportViewModel

@Composable
fun ReportScreen(
    initialPersonId: String?,
    onPersonConsumed: () -> Unit,
    vm: ReportViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val classes by vm.classes.collectAsStateCompat()
    val currentClass by vm.currentClass.collectAsStateCompat()
    val assignments by vm.assignments.collectAsStateCompat()
    val students by vm.students.collectAsStateCompat()
    val selectedAssignment by vm.selectedAssignment.collectAsStateCompat()
    val selectedStudent by vm.selectedStudent.collectAsStateCompat()
    val personReport by vm.personReport.collectAsStateCompat()
    val assignmentEntries by vm.assignmentEntries.collectAsStateCompat()

    var tab by rememberSaveable { mutableStateOf("assignment") }
    var dialog by remember { mutableStateOf<DialogConfig?>(null) }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
    ) { uri ->
        val bytes = vm.pendingExportBytes
        vm.pendingExportBytes = null
        if (uri != null && bytes != null) {
            val ok = runCatching {
                context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) } != null
            }.getOrDefault(false)
            ToastBus.show(if (ok) "已导出成功" else "导出失败，请重试")
        }
    }

    fun launchExport(name: String, bytes: ByteArray) {
        vm.pendingExportBytes = bytes
        exportLauncher.launch(name)
    }

    fun launchSend(name: String, bytes: ByteArray) {
        val err = ShareUtil.shareXlsx(context, name, bytes)
        if (err != null) ToastBus.show(err)
    }

    LaunchedEffect(initialPersonId) {
        if (initialPersonId != null) {
            vm.selectStudent(initialPersonId)
            tab = "person"
            onPersonConsumed()
        }
    }

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        AppTopBar("统计报表", actions = {
            currentClass?.let { c ->
                ClassSelector(c.name) {
                    dialog = DialogConfig(
                        "切换班级",
                        DialogBody.Options(
                            options = classes.map { DialogOption(it.id, it.name) },
                            value = currentClass?.id ?: "",
                            onPick = { vm.switchClass(it) }
                        ),
                        cancel = "关闭"
                    )
                }
            }
        })
        HwtTabRow(
            listOf("assignment" to "单次作业", "person" to "个人报表"),
            tab
        ) { tab = it }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 128.dp)) {
            when (tab) {
                "person" -> {
                    val st = students
                    if (st == null) {
                        // 学生名单尚未读出，留白等待，避免先闪「没有可统计的数据」
                        Box(Modifier.fillMaxSize())
                    } else {
                        PersonReportTab(
                            students = st,
                            selected = selectedStudent,
                            report = personReport,
                            onPickStudent = { vm.selectStudent(it) },
                            onExport = {
                                val p = personReport ?: return@PersonReportTab
                                launchExport(
                                    "个人-${p.student.student.name}.xlsx",
                                    ReportExporter.personReport(currentClass?.name ?: "", p)
                                )
                            },
                            onSend = {
                                val p = personReport ?: return@PersonReportTab
                                launchSend(
                                    "个人-${p.student.student.name}.xlsx",
                                    ReportExporter.personReport(currentClass?.name ?: "", p)
                                )
                            }
                        )
                    }
                }
                else -> {
                    val list = assignments
                    if (list == null) {
                        // 作业列表尚未读出，留白等待，避免先闪「还没有作业记录」
                        Box(Modifier.fillMaxSize())
                    } else {
                        AssignmentReportTab(
                            selected = selectedAssignment,
                            entries = assignmentEntries,
                            allAssignments = list,
                            onPickAssignment = { vm.selectAssignment(it) },
                            onExport = {
                                val sel = selectedAssignment ?: return@AssignmentReportTab
                                val entries = assignmentEntries ?: emptyList()
                                launchExport(
                                    "作业-${sel.assignment.title}.xlsx",
                                    ReportExporter.assignmentReport(currentClass, sel, entries)
                                )
                            },
                            onSend = {
                                val sel = selectedAssignment ?: return@AssignmentReportTab
                                val entries = assignmentEntries ?: emptyList()
                                launchSend(
                                    "作业-${sel.assignment.title}.xlsx",
                                    ReportExporter.assignmentReport(currentClass, sel, entries)
                                )
                            }
                        )
                    }
                }
            }
        }
    }

    HwtDialogHost(dialog) { dialog = null }
}

// ---------- 单次作业 ----------

@Composable
private fun AssignmentReportTab(
    selected: AssignmentRowView?,
    entries: List<EntryRowView>?,
    allAssignments: List<AssignmentRowView>,
    onPickAssignment: (String) -> Unit,
    onExport: () -> Unit,
    onSend: () -> Unit
) {
    if (selected == null) {
        if (allAssignments.isEmpty()) {
            Banner(AppIcons.Info, "还没有作业记录")
        } else {
            // 作业列表已加载但选中项尚未算出，留白一帧即可
            Box(Modifier.fillMaxSize())
        }
        return
    }
    val rows = entries
    if (rows == null) {
        // 明细尚未读出：静态骨架占位（不做淡入淡出，避免加载很快时出现闪动）
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
            Box(Modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(20.dp)).background(MaterialTheme.colorScheme.surfaceContainerLow))
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                repeat(4) {
                    Box(Modifier.weight(1f).height(64.dp).clip(RoundedCornerShape(20.dp)).background(MaterialTheme.colorScheme.surfaceContainerLow))
                }
            }
            Spacer(Modifier.height(16.dp))
            Box(Modifier.fillMaxWidth().height(120.dp).clip(RoundedCornerShape(20.dp)).background(MaterialTheme.colorScheme.surfaceContainerLow))
        }
        return
    }
    var dialog by remember { mutableStateOf<DialogConfig?>(null) }
    val st = selected.stats
    val c = LocalHwtColors.current
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        HwtCard(onClick = {
            dialog = DialogConfig(
                "选择作业",
                DialogBody.Options(
                    allAssignments.map { DialogOption(it.assignment.id, "${it.assignment.title}（${DateUtil.monthDaySlash(it.assignment.assignedDate)}）") },
                    selected.assignment.id,
                    onPickAssignment
                ),
                cancel = "关闭"
            )
        }, contentPadding = 14.dp) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(selected.assignment.title, fontSize = 15.5.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Medium, color = MaterialTheme.colorScheme.onSurface)
                    Text("${DateUtil.monthDay(selected.assignment.assignedDate)} · 共 ${st.total} 人", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 3.dp))
                }
                Icon(AppIcons.ChevronRight, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatCard("${st.rate}%", "完成率", compact = true, valueColor = c.ok)
            StatCard("${st.done}", "已完成", compact = true)
            StatCard("${st.partial}", "部分", compact = true)
            StatCard("${st.pending}", "待订正", compact = true, valueColor = c.pend)
        }
        Spacer(Modifier.height(14.dp))
        HwtCard(contentPadding = 12.dp) {
            // 固定槽宽 + SpaceBetween：列与列之间平分剩余空间，4 个间距完全相等
            val cols = listOf(
                TableCol("学号", 32.dp),
                TableCol("姓名", 58.dp),
                TableCol("完成", 50.dp),
                TableCol("订正", 68.dp),
                TableCol("评级", 28.dp)
            )
            TableHeader(cols)
            rows.forEachIndexed { idx, e ->
                TableRow(
                    cols,
                    listOf(
                        Txt(e.seqTail(), dim = true),
                        Txt(e.student.name),
                        StatusTag(Completion.label(e.completion), completionTagStyle(e.completion)),
                        StatusTag(Correction.label(e.correction), correctionTagStyle(e.correction)),
                        Txt(e.grade.ifEmpty { "—" }, dim = e.grade.isEmpty())
                    )
                )
                if (idx != rows.lastIndex) HwtDivider()
            }
        }
        Row(Modifier.fillMaxWidth().padding(vertical = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            HwtButton("发送到…", onClick = onSend, filled = false, modifier = Modifier.weight(1f))
            HwtButton("导出 Excel", onClick = onExport, filled = true, modifier = Modifier.weight(1f))
        }
        HwtDialogHost(dialog) { dialog = null }
    }
}

// ---------- 个人报表 ----------

@Composable
private fun PersonReportTab(
    students: List<StudentView>,
    selected: StudentView?,
    report: PersonReport?,
    onPickStudent: (String) -> Unit,
    onExport: () -> Unit,
    onSend: () -> Unit
) {
    if (students.isEmpty()) {
        Banner(AppIcons.Info, "没有可统计的数据")
        return
    }
    if (selected == null || report == null) {
        Box(Modifier.fillMaxSize())
        return
    }
    var dialog by remember { mutableStateOf<DialogConfig?>(null) }
    val c = LocalHwtColors.current
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        HwtCard(onClick = {
            dialog = DialogConfig(
                "选择学生",
                DialogBody.Options(students.map { DialogOption(it.student.id, "${it.code} ${it.student.name}") }, selected.student.id, onPickStudent),
                cancel = "关闭"
            )
        }, contentPadding = 14.dp) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column {
                    Text("${selected.student.name}", fontSize = 15.5.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Medium, color = MaterialTheme.colorScheme.onSurface)
                    Text("学号 ${selected.code}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 3.dp))
                }
                Icon(AppIcons.ChevronRight, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatCard("${report.rate}%", "个人完成率", valueColor = c.ok)
            StatCard("${report.doneCount}", "已完成")
            StatCard("${report.items.size - report.doneCount}", "未完成", valueColor = if (report.items.size - report.doneCount > 0) c.miss else null)
        }
        Spacer(Modifier.height(14.dp))
        HwtCard(contentPadding = 12.dp) {
            val cols = listOf(
                TableCol("作业", 82.dp, TextAlign.Start),
                TableCol("日期", 50.dp),
                TableCol("完成", 50.dp),
                TableCol("订正", 68.dp),
                TableCol("评级", 26.dp)
            )
            TableHeader(cols)
            report.items.forEachIndexed { idx, item ->
                TableRow(
                    cols,
                    listOf(
                        Txt(item.assignment.title),
                        Txt(DateUtil.monthDaySlash(item.assignment.assignedDate), dim = true),
                        StatusTag(Completion.label(item.completion), completionTagStyle(item.completion)),
                        StatusTag(Correction.label(item.correction), correctionTagStyle(item.correction)),
                        Txt(item.grade.ifEmpty { "—" }, dim = item.grade.isEmpty())
                    )
                )
                if (idx != report.items.lastIndex) HwtDivider()
            }
        }
        Row(Modifier.fillMaxWidth().padding(vertical = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            HwtButton("发送到…", onClick = onSend, filled = false, modifier = Modifier.weight(1f))
            HwtButton("导出 Excel", onClick = onExport, filled = true, modifier = Modifier.weight(1f))
        }
        HwtDialogHost(dialog) { dialog = null }
    }
}

private fun EntryRowView.seqTail(): String = student.seq.toString()

@Composable
private fun completionTagStyle(v: String): Pair<Color, Color> {
    val c = LocalHwtColors.current
    return when (v) {
        Completion.DONE -> c.ok to c.okBg
        Completion.PARTIAL -> c.part to c.partBg
        else -> c.miss to c.missBg
    }
}

@Composable
private fun correctionTagStyle(v: String): Pair<Color, Color> {
    val c = LocalHwtColors.current
    return if (v == Correction.FIXED) c.ok to c.okBg else c.pend to c.pendBg
}

private sealed interface TableCell
private data class Txt(val text: String, val dim: Boolean = false) : TableCell
private data class StatusTag(val text: String, val style: Pair<Color, Color>) : TableCell

private data class TableCol(val label: String, val width: Dp, val align: TextAlign = TextAlign.Center)

@Composable
private fun TableHeader(cols: List<TableCol>) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 2.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        cols.forEach { col ->
            Box(Modifier.width(col.width), contentAlignment = if (col.align == TextAlign.Start) Alignment.CenterStart else Alignment.Center) {
                Text(
                    col.label, fontSize = 12.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1, softWrap = false, overflow = TextOverflow.Clip,
                    textAlign = col.align
                )
            }
        }
    }
    HwtDivider()
    Spacer(Modifier.height(2.dp))
}

@Composable
private fun TableRow(cols: List<TableCol>, cells: List<TableCell>) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 2.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        cells.forEachIndexed { i, cell ->
            val col = cols[i]
            Box(
                Modifier.width(col.width),
                contentAlignment = if (col.align == TextAlign.Start) Alignment.CenterStart else Alignment.Center
            ) {
                when (cell) {
                    is Txt -> Text(
                        cell.text, fontSize = 12.5.sp,
                        color = if (cell.dim) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, softWrap = false, textAlign = col.align
                    )
                    is StatusTag -> Box(
                        // 状态胶囊固定尺寸：同一列所有行宽度完全一致，列间距在视觉上也完全相等
                        Modifier.width(col.width - 2.dp).clip(RoundedCornerShape(7.dp)).background(cell.style.second).padding(vertical = 3.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(cell.text, fontSize = 10.5.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Medium, color = cell.style.first, maxLines = 1, softWrap = false, textAlign = TextAlign.Center)
                    }
                }
            }
        }
    }
}
