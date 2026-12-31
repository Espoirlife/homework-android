package com.hwt.teacher.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavHostController
import com.hwt.teacher.data.StudentView
import com.hwt.teacher.ui.components.AppTopBar
import com.hwt.teacher.ui.components.DialogBody
import com.hwt.teacher.ui.components.DialogConfig
import com.hwt.teacher.ui.components.DialogMenuItem
import com.hwt.teacher.ui.components.EmptyState
import com.hwt.teacher.ui.components.HwtButton
import com.hwt.teacher.ui.components.HwtDialogHost
import com.hwt.teacher.ui.components.HwtTextField
import com.hwt.teacher.ui.components.LayoutSpacing
import com.hwt.teacher.ui.components.collectAsStateCompat
import com.hwt.teacher.ui.components.hwtCardShadow
import com.hwt.teacher.ui.theme.LocalHwtColors
import com.hwt.teacher.ui.components.ToastBus
import com.hwt.teacher.ui.components.collectAsStateCompat
import com.hwt.teacher.vm.StudentsViewModel
import kotlinx.coroutines.launch

/** 班级页的下一级：某个班级的学生名单（FR-2.1）。 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun StudentsScreen(nav: NavHostController, vm: StudentsViewModel = hiltViewModel()) {
    val classEntity by vm.classEntity.collectAsStateCompat()
    val studentsOrNull by vm.students.collectAsStateCompat()
    val students = studentsOrNull.orEmpty()
    val ready = studentsOrNull != null

    var dialog by remember { mutableStateOf<DialogConfig?>(null) }
    var printStudent by remember { mutableStateOf<StudentView?>(null) }
    val scope = rememberCoroutineScope()

    fun openStudentMenu(s: StudentView) {
        dialog = DialogConfig(
            title = "${s.code}\u3000${s.student.name}",
            body = DialogBody.Menu(
                items = listOf(
                    DialogMenuItem("stu-name", AppIcons.Groups, "修改姓名", s.student.name),
                    DialogMenuItem("stu-no", AppIcons.Qr, "修改学号序号", "当前序号 ${s.student.seq}，学号 ${s.code}"),
                    DialogMenuItem("stu-print", AppIcons.Print, "打印二维码贴纸", "单独为 ${s.student.name} 补打或打备用贴纸"),
                    DialogMenuItem("stu-note", AppIcons.Info, "修改备注", s.student.note.ifEmpty { "暂无备注" }),
                    DialogMenuItem("stu-del", AppIcons.Delete, "删除学生", "会同时删除其全部作业记录", danger = true)
                ),
                onPick = { act ->
                    when (act) {
                        "stu-name" -> dialog = DialogConfig(
                            "修改姓名",
                            DialogBody.Input(s.student.name, "学生姓名", "学号 ${s.code} 保持不变") {
                                if (it.isEmpty()) { ToastBus.show("请输入姓名"); false }
                                else { vm.updateStudentName(s.student.id, it); true }
                            },
                            confirm = "确定"
                        )
                        "stu-no" -> dialog = DialogConfig(
                            "修改学号序号",
                            DialogBody.Input(s.student.seq.toString(), "序号（1-9999）", "当前学号 ${s.code}。已打印的二维码不受影响。", numeric = true) {
                                val n = it.toIntOrNull()
                                if (n == null) { ToastBus.show("序号请输入数字"); false }
                                else if (n < 1 || n > 9999) { ToastBus.show("序号需在 1-9999 之间"); false }
                                else {
                                    scope.launch {
                                        val err = vm.updateStudentSeq(s.student.id, n)
                                        if (err != null) ToastBus.show(err)
                                    }
                                    true
                                }
                            },
                            confirm = "确定"
                        )
                        "stu-print" -> {
                            printStudent = s
                            dialog = null
                        }
                        "stu-note" -> dialog = DialogConfig(
                            "修改备注",
                            DialogBody.Input(s.student.note, "如：组长、需重点关注", "留空即清除备注") {
                                vm.updateStudentNote(s.student.id, it); true
                            },
                            confirm = "确定"
                        )
                        "stu-del" -> dialog = DialogConfig(
                            "删除${s.student.name}？",
                            DialogBody.Text("学号 ${s.code} 的全部作业记录会一并删除，不可撤销。"),
                            cancel = "取消", confirm = "删除",
                            onConfirm = { vm.deleteStudent(s.student.id) }
                        )
                    }
                }
            ),
            cancel = "关闭"
        )
    }

    var query by remember { mutableStateOf("") }
    val filteredStudents = remember(students, query) {
        val q = query.trim()
        if (q.isEmpty()) students
        else students.filter { it.student.name.contains(q, ignoreCase = true) || it.code.contains(q) || it.student.note.contains(q, ignoreCase = true) }
    }

    fun openAddDialog() {
        dialog = DialogConfig(
            "添加学生",
            DialogBody.Input("", "学生姓名", "学号将自动编排") {
                if (it.isEmpty()) { ToastBus.show("请输入姓名"); false }
                else { vm.addStudent(it); true }
            },
            confirm = "确定"
        )
    }

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        AppTopBar(classEntity?.name ?: "学生名单", onBack = { nav.popBackStack() })

        if (!ready) {
            Box(Modifier.fillMaxSize())
        } else {
            // 顶部常驻：搜索框 + 人数统计（筛选时显示 匹配数/总数）
            Row(
                Modifier.fillMaxWidth().padding(horizontal = LayoutSpacing.Screen, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(Modifier.weight(1f)) {
                    HwtTextField(query, { query = it }, "搜索姓名、学号或备注…", modifier = Modifier)
                }
                Box(
                    Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                ) {
                    Text(
                        if (query.trim().isEmpty()) "共 ${students.size} 人" else "${filteredStudents.size}/${students.size} 人",
                        fontSize = 11.5.sp, fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1
                    )
                }
            }

            Box(Modifier.weight(1f).fillMaxWidth()) {
                when {
                    students.isEmpty() -> EmptyState(AppIcons.Groups, "名单是空的", "可以从 Excel 导入，或逐个添加")
                    filteredStudents.isEmpty() -> EmptyState(AppIcons.Groups, "没有匹配的学生", "换个姓名或学号试试")
                    else -> LazyVerticalGrid(
                        columns = GridCells.Fixed(3),
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = LayoutSpacing.Screen, end = LayoutSpacing.Screen, top = 8.dp, bottom = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(filteredStudents, key = { it.student.id }) { s ->
                            val hasNote = s.student.note.isNotBlank()
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(78.dp)
                                    .hwtCardShadow(RoundedCornerShape(12.dp))
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(LocalHwtColors.current.card)
                                    .combinedClickable(
                                        onClick = { openStudentMenu(s) },
                                        onLongClick = { openStudentMenu(s) }
                                    )
                            ) {
                                // 姓名严格居中（横纵都在卡片几何正中）
                                Text(
                                    s.student.name,
                                    fontSize = 16.sp, fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    textAlign = TextAlign.Center,
                                    maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.fillMaxWidth().align(Alignment.Center).padding(horizontal = 8.dp)
                                )
                                // 学号贴左上角
                                Text(
                                    s.code, fontSize = 10.5.sp, fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1, modifier = Modifier.align(Alignment.TopStart).padding(start = 10.dp, top = 6.dp)
                                )
                                // 备注贴底部居中，不挤占姓名的居中位置
                                if (hasNote) {
                                    Text(
                                        s.student.note,
                                        fontSize = 10.sp, lineHeight = 13.sp, color = MaterialTheme.colorScheme.primary,
                                        textAlign = TextAlign.Center,
                                        maxLines = 1, overflow = TextOverflow.Ellipsis, softWrap = false,
                                        modifier = Modifier.fillMaxWidth().align(Alignment.BottomCenter).padding(horizontal = 8.dp, vertical = 5.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 底部吸底操作栏：无论名单多长都直接可点
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.background)
                    .navigationBarsPadding()
                    .padding(horizontal = LayoutSpacing.Screen, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                HwtButton("Excel 导入", onClick = { nav.navigate("wizard") }, filled = false, modifier = Modifier.weight(1f))
                HwtButton("添加学生", onClick = { openAddDialog() }, filled = true, modifier = Modifier.weight(1f))
            }
        }
    }

    HwtDialogHost(dialog) { dialog = null }

    printStudent?.let { target ->
        StudentStickerPrintSheet(
            student = target,
            onDismiss = { printStudent = null },
            onGoBatch = { stuId ->
                printStudent = null
                nav.navigate("qr?studentId=$stuId&classId=${target.student.classId}")
            }
        )
    }
}
