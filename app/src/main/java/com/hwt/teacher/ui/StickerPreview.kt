package com.hwt.teacher.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.navigation.compose.hiltViewModel
import com.hwt.teacher.data.ClassEntity
import com.hwt.teacher.data.StudentView
import com.hwt.teacher.ui.components.HwtButton
import com.hwt.teacher.ui.components.HwtSwitch
import com.hwt.teacher.ui.components.LayoutSpacing
import com.hwt.teacher.ui.components.StatusChip
import com.hwt.teacher.ui.components.collectAsStateCompat
import com.hwt.teacher.util.QrCodec
import com.hwt.teacher.util.QrGenerator
import com.hwt.teacher.vm.QrViewModel

/**
 * 贴纸网格预览（与打印输出一致：使用学生自身 classId 编码二维码）。
 * 打印实际从左上角连续铺格；showClassTag 在跨班混排时给每枚贴纸加一行小字班级名，方便核对（打印件上不加该行）。
 */
@Composable
fun StickerGridPreview(
    students: List<StudentView>,
    perRow: Int,
    level: String,
    withNo: Boolean,
    modifier: Modifier = Modifier,
    classesById: Map<String, ClassEntity> = emptyMap(),
    showClassTag: Boolean = false
) {
    val cutColor = MaterialTheme.colorScheme.outlineVariant
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(Color.White)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(18.dp))
            .padding(10.dp)
    ) {
        students.chunked(perRow.coerceAtLeast(1)).forEach { rowStudents ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                rowStudents.forEach { s ->
                    StickerCell(
                        s = s,
                        level = level,
                        withNo = withNo,
                        cutColor = cutColor,
                        classLabel = if (showClassTag) classesById[s.student.classId]?.name else null,
                        modifier = Modifier.weight(1f)
                    )
                }
                repeat(perRow - rowStudents.size) { Spacer(Modifier.weight(1f)) }
            }
            Spacer(Modifier.height(6.dp))
        }
    }
}

@Composable
private fun StickerCell(
    s: StudentView,
    level: String,
    withNo: Boolean,
    cutColor: Color,
    classLabel: String?,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .drawBehind {
                drawRect(
                    color = cutColor,
                    style = Stroke(width = 1f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 5f), 0f))
                )
            }
            .padding(5.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        val content = remember(s.student.classId, s.student.id, s.code, s.student.name) {
            QrCodec.encode(s.student.classId, s.student.id, s.code, s.student.name)
        }
        val bmp = remember(content, level) { QrGenerator.generate(content, 180, level) }
        Image(
            bitmap = bmp.asImageBitmap(),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxWidth().aspectRatio(1f)
        )
        Text(
            s.student.name, fontSize = 11.sp, fontWeight = FontWeight.Medium,
            color = Color(0xFF1C1B1E), maxLines = 1, overflow = TextOverflow.Ellipsis
        )
        if (withNo) {
            Text(s.code, fontSize = 10.sp, color = Color(0xFF575659), maxLines = 1)
        }
        if (!classLabel.isNullOrEmpty()) {
            Text(classLabel, fontSize = 9.sp, color = Color(0xFF787680), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** 单人补打底部抽屉：预览贴纸 + 选择份数 + 一键打印（或跳转多人/跨班补打） */
@Composable
fun StudentStickerPrintSheet(
    student: StudentView,
    onDismiss: () -> Unit,
    onGoBatch: (String) -> Unit,
    vm: QrViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val settings by vm.settings.collectAsStateCompat()
    var copies by remember { mutableStateOf(1) }

    // 根据所选份数展开预览列表（与打印一样按每行个数从左往右排，仅预览列数做紧凑适配方便看清二维码）
    val previewList = remember(student, copies) { List(copies) { student } }
    val previewCols = when (copies) { 1 -> 1; 2 -> 2; 4 -> 2; else -> 3 }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier.fillMaxSize().noRippleClick(onDismiss),
            contentAlignment = Alignment.BottomCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .noRippleClick {}
                    .navigationBarsPadding()
                    .padding(horizontal = LayoutSpacing.Screen)
                    .padding(top = 12.dp, bottom = 22.dp)
            ) {
                Spacer(
                    Modifier.width(34.dp).height(4.dp).clip(RoundedCornerShape(2.dp))
                        .background(MaterialTheme.colorScheme.outlineVariant).align(Alignment.CenterHorizontally)
                )
                Spacer(Modifier.height(14.dp))
                Text(
                    "打印贴纸 · ${student.student.name}",
                    fontSize = 18.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    "学号 ${student.code} · 贴纸内容与全班打印保持一致",
                    fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp, bottom = 12.dp)
                )

                StickerGridPreview(
                    students = previewList,
                    perRow = previewCols,
                    level = settings.qrLevel,
                    withNo = settings.qrWithNo
                )

                Text(
                    "打印份数（共 $copies 枚，从纸张左上角开始排列）",
                    fontSize = 12.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 12.dp, bottom = 8.dp)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(1, 2, 4, 6).forEach { n ->
                        StatusChip("$n 份", selected = copies == n, onClick = { copies = n })
                    }
                }

                Row(
                    Modifier.fillMaxWidth().padding(top = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("包含学号", fontSize = 14.sp, modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurface)
                    HwtSwitch(settings.qrWithNo) {
                        vm.updateParams(settings.qrPerRow, settings.qrMargin, settings.qrLevel, it)
                    }
                }

                Spacer(Modifier.height(16.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    HwtButton(
                        "打印 $copies 份",
                        onClick = {
                            QrPrintHelper.print(
                                context, listOf(student),
                                settings.qrPerRow, settings.qrMargin, settings.qrLevel, settings.qrWithNo,
                                copiesPerStudent = copies
                            )
                            onDismiss()
                        },
                        filled = true, modifier = Modifier.weight(1f)
                    )
                    HwtButton(
                        "多人补打…",
                        onClick = { onGoBatch(student.student.id) },
                        filled = false, modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun Modifier.noRippleClick(onClick: () -> Unit): Modifier = clickable(
    interactionSource = remember { MutableInteractionSource() },
    indication = null,
    onClick = onClick
)
