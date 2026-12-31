package com.hwt.teacher.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavHostController
import com.hwt.teacher.data.Completion
import com.hwt.teacher.data.Correction
import com.hwt.teacher.data.EntryRowView
import com.hwt.teacher.data.Grade
import com.hwt.teacher.data.Marks
import com.hwt.teacher.util.ShareUtil
import com.hwt.teacher.ui.components.AppTopBar
import com.hwt.teacher.ui.components.Avatar
import com.hwt.teacher.ui.components.CardHeader
import com.hwt.teacher.ui.components.DialogBody
import com.hwt.teacher.ui.components.DialogConfig
import com.hwt.teacher.ui.components.DialogOption
import com.hwt.teacher.ui.components.HwtButton
import com.hwt.teacher.ui.components.HwtCard
import com.hwt.teacher.ui.components.HwtDialogHost
import com.hwt.teacher.ui.components.HwtFab
import com.hwt.teacher.ui.components.HwtTextButton
import com.hwt.teacher.ui.components.LayoutSpacing
import com.hwt.teacher.ui.components.MarkChip
import com.hwt.teacher.ui.components.hwtCardShadow
import com.hwt.teacher.ui.components.StatusChip
import com.hwt.teacher.ui.components.StatCard
import com.hwt.teacher.ui.components.ToastBus
import com.hwt.teacher.ui.components.collectAsStateCompat
import com.hwt.teacher.ui.theme.LocalHwtColors
import com.hwt.teacher.vm.EntryViewModel
import kotlinx.coroutines.launch

@Composable
fun EntryScreen(nav: NavHostController, entryVm: EntryViewModel = hiltViewModel()) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val assignment by entryVm.assignment.collectAsStateCompat()
    val rows by entryVm.rows.collectAsStateCompat()
    val stats by entryVm.stats.collectAsStateCompat()
    val bulkPick by entryVm.bulkPick.collectAsStateCompat()
    val bulkSummary by entryVm.bulkSummary.collectAsStateCompat()
    val extraColors = LocalHwtColors.current

    var dialog by remember { mutableStateOf<DialogConfig?>(null) }
    var bulkExpanded by remember { mutableStateOf(true) }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
    ) { uri ->
        val bytes = entryVm.pendingExportBytes
        entryVm.pendingExportBytes = null
        if (uri != null && bytes != null) {
            val ok = runCatching {
                context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) } != null
            }.getOrDefault(false)
            ToastBus.show(if (ok) "已导出成功" else "导出失败，请重试")
        }
    }

    fun exportReport() {
        scope.launch {
            val result = entryVm.buildAssignmentReport()
            if (result == null) { ToastBus.show("暂无可导出的记录"); return@launch }
            entryVm.pendingExportBytes = result.second
            exportLauncher.launch(result.first)
        }
    }

    fun sendReport() {
        scope.launch {
            val result = entryVm.buildAssignmentReport()
            if (result == null) { ToastBus.show("暂无可导出的记录"); return@launch }
            val err = ShareUtil.shareXlsx(context, result.first, result.second)
            if (err != null) ToastBus.show(err)
        }
    }

    val a = assignment
    val rowList = rows
    if (a == null || rowList == null) {
        Box(Modifier.fillMaxSize())
        return
    }

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        AppTopBar(title = a.title)
        Box(Modifier.fillMaxSize()) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = LayoutSpacing.Screen, end = LayoutSpacing.Screen, bottom = 110.dp)
            ) {
                // 顶部统计数据：每项独立圆角矩形卡片、数字居中
                item {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        StatCard("${stats.rate}%", "完成率", compact = true, valueColor = MaterialTheme.colorScheme.primary)
                        StatCard("${stats.pending}", "待订正", compact = true, valueColor = extraColors.pend)
                        StatCard("${stats.miss}", "未完成", compact = true, valueColor = extraColors.miss)
                        StatCard("${rowList.count { it.saved }}", "已录/共${stats.total}", compact = true)
                    }
                }

                // 批量设置卡
                item {
                    Spacer(Modifier.height(10.dp))
                    HwtCard(onClick = { bulkExpanded = !bulkExpanded }, contentPadding = 14.dp) {
                        CardHeader(icon = null, label = "批量设置") {
                            Text(
                                if (bulkExpanded) "收起" else "展开",
                                fontSize = 12.sp, color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (bulkExpanded) {
                                StatusChip("已完成", bulkPick[Marks.GROUP_COMPLETION] == Completion.DONE) { entryVm.toggleBulkPick(Marks.GROUP_COMPLETION, Completion.DONE) }
                                StatusChip("部分完成", bulkPick[Marks.GROUP_COMPLETION] == Completion.PARTIAL) { entryVm.toggleBulkPick(Marks.GROUP_COMPLETION, Completion.PARTIAL) }
                                StatusChip("未完成", bulkPick[Marks.GROUP_COMPLETION] == Completion.MISS) { entryVm.toggleBulkPick(Marks.GROUP_COMPLETION, Completion.MISS) }
                            } else {
                                Text(if (bulkSummary.isEmpty()) "点击展开选择批量标记" else "已选：$bulkSummary", fontSize = 12.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        if (bulkExpanded) {
                            Spacer(Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                StatusChip("订正完成", bulkPick[Marks.GROUP_CORRECTION] == Correction.FIXED) { entryVm.toggleBulkPick(Marks.GROUP_CORRECTION, Correction.FIXED) }
                                StatusChip("讲解后订正", bulkPick[Marks.GROUP_CORRECTION] == Correction.PENDING) { entryVm.toggleBulkPick(Marks.GROUP_CORRECTION, Correction.PENDING) }
                            }
                            Spacer(Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Grade.ALL.forEach { g ->
                                    StatusChip(Grade.label(g), bulkPick[Marks.GROUP_GRADE] == g) { entryVm.toggleBulkPick(Marks.GROUP_GRADE, g) }
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                HwtTextButton("清空") { entryVm.clearBulkPick() }
                                HwtButton("应用到全班 ${stats.total} 人", onClick = { entryVm.applyBulk(a.classId) }, enabled = bulkSummary.isNotEmpty(), filled = bulkSummary.isNotEmpty())
                            }
                        }
                    }
                }

                item {
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        HwtButton("发送到…", onClick = { sendReport() }, filled = false, modifier = Modifier.weight(1f))
                        HwtButton("导出 Excel", onClick = { exportReport() }, filled = true, modifier = Modifier.weight(1f))
                    }
                }

                items(rowList, key = { it.student.id }) { row ->
                    EntryRow(
                        row = row,
                        modifier = Modifier.padding(bottom = 8.dp),
                        onCycle = { g -> entryVm.cycleMark(row.student.id, g) },
                        onLongPick = { g ->
                            val options = when (g) {
                                Marks.GROUP_COMPLETION -> Completion.ALL.map { DialogOption(it, Completion.label(it)) }
                                Marks.GROUP_CORRECTION -> Correction.ALL.map { DialogOption(it, Correction.label(it)) }
                                else -> Grade.ALL.map { DialogOption(it, Grade.label(it)) }
                            }
                            dialog = DialogConfig(
                                title = "${row.student.name} · ${Marks.groupLabel(g)}",
                                body = DialogBody.Options(options, entryVm.currentMark(row.student.id, g)) { v ->
                                    entryVm.setMark(row.student.id, g, v)
                                },
                                cancel = "关闭"
                            )
                        }
                    )
                }
            }

            // 与「布置作业」同款的悬浮按钮：card 底色 + 主色图标与文字
            Box(Modifier.align(Alignment.BottomEnd).padding(end = LayoutSpacing.FabMargin, bottom = LayoutSpacing.FabAboveNav)) {
                HwtFab(AppIcons.Qr, "扫码录入") { nav.navigate("scan/${a.id}") }
            }
        }
    }

    HwtDialogHost(dialog) { dialog = null }
}

@Composable
private fun EntryRow(row: EntryRowView, modifier: Modifier = Modifier, onCycle: (String) -> Unit, onLongPick: (String) -> Unit) {
    val comp = Completion.label(row.completion)
    val corr = Correction.label(row.correction)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .hwtCardShadow(RoundedCornerShape(20.dp))
            .clip(RoundedCornerShape(20.dp))
            .background(LocalHwtColors.current.card)
            .padding(horizontal = 13.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Avatar(row.seqSuffix(), size = 34)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(row.student.name, fontSize = 14.5.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurface, maxLines = 1)
            Text(
                if (row.saved) "$comp · $corr" else "尚未记录",
                fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1
            )
        }
        Spacer(Modifier.width(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            MarkChip(Marks.GROUP_COMPLETION, row.completion, { onCycle(Marks.GROUP_COMPLETION) }, { onLongPick(Marks.GROUP_COMPLETION) })
            MarkChip(Marks.GROUP_CORRECTION, row.correction, { onCycle(Marks.GROUP_CORRECTION) }, { onLongPick(Marks.GROUP_CORRECTION) })
            MarkChip(Marks.GROUP_GRADE, row.grade, { onCycle(Marks.GROUP_GRADE) }, { onLongPick(Marks.GROUP_GRADE) })
        }
    }
}

private fun EntryRowView.seqSuffix(): String = student.seq.toString()
