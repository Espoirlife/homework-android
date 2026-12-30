package com.hwt.teacher.vm

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hwt.teacher.data.HomeworkRepository
import com.hwt.teacher.ui.components.ToastBus
import com.hwt.teacher.util.XlsxUtil
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.InputStream
import javax.inject.Inject

data class WizardCol(val name: String, val samples: List<String>, val role: String)

data class WizardRow(val name: String, val note: String, val reason: String)

data class WizardState(
    val step: Int = 1,
    val targetClassId: String? = null,
    val fileName: String? = null,
    val cols: List<WizardCol> = emptyList(),
    val rows: List<Pair<String, String>> = emptyList(),
    val nameIdx: Int = 0,
    val noteIdx: Int = -1,
    val preview: List<WizardRow> = emptyList(),
    val nameColRole: String = "忽略",
    val noteColRole: String = "忽略"
)

/** Excel 导入向导（FR-3.6、附录 B）。 */
@HiltViewModel
class WizardViewModel @Inject constructor(
    private val repo: HomeworkRepository
) : ViewModel() {

    private val _state = MutableStateFlow(WizardState())
    val state: StateFlow<WizardState> = _state

    private val NAME_KEYS = listOf("学生姓名", "姓名", "名字", "学生", "name", "student", "studentname", "fullname")
    private val NOTE_KEYS = listOf("备注", "说明", "注释", "note", "remark", "comment")

    private fun norm(s: String) = s.lowercase().replace(" ", "")

    /** 读取第一个工作表（在 IO 线程解析，避免大名单阻塞主线程）；自动识别姓名/备注列。 */
    fun loadSheet(fileName: String, input: InputStream) {
        viewModelScope.launch {
            try {
                val lower = fileName.lowercase()
                if (lower.endsWith(".xls") && !lower.endsWith(".xlsx")) {
                    ToastBus.show("暂不支持旧版 .xls，请用 WPS/Excel 另存为 .xlsx 再导入")
                    input.close()
                    return@launch
                }
                val parsed = withContext(Dispatchers.IO) {
                    try {
                        XlsxUtil.readFirstSheet(input)
                    } finally {
                        input.close()
                    }
                }
                if (parsed.isEmpty()) {
                    ToastBus.show("未能读取表格内容，请确认是有效的 .xlsx 文件")
                    return@launch
                }
                val (headerRowIdx, headerRow) = findHeaderRow(parsed)
                val header = headerRow.map { it.trim() }
                val dataRows = parsed.drop(headerRowIdx + 1).filter { row -> row.any { it.isNotBlank() } }
                if (dataRows.isEmpty()) {
                    ToastBus.show("表格中没有数据行（表头行下方没有内容）")
                    return@launch
                }
                var nameIdx = -1
                var noteIdx = -1
                header.forEachIndexed { i, h ->
                    val k = norm(h)
                    if (nameIdx < 0 && NAME_KEYS.any { norm(it) == k }) nameIdx = i
                    if (noteIdx < 0 && NOTE_KEYS.any { norm(it) == k }) noteIdx = i
                }
                if (nameIdx < 0) nameIdx = 0
                val cols = header.mapIndexed { i, h ->
                    WizardCol(
                        h.ifEmpty { "列${i + 1}" },
                        dataRows.take(3).mapNotNull { it.getOrNull(i)?.takeIf { c -> c.isNotBlank() } },
                        roleOf(i, nameIdx, noteIdx)
                    )
                }
                val rows = dataRows.map { row ->
                    val name = row.getOrNull(nameIdx)?.trim() ?: ""
                    val note = if (noteIdx >= 0) row.getOrNull(noteIdx)?.trim() ?: "" else ""
                    name to note
                }
                _state.value = _state.value.copy(
                    step = 1, fileName = fileName, cols = cols, rows = rows,
                    nameIdx = nameIdx, noteIdx = noteIdx,
                    nameColRole = roleOf(nameIdx, nameIdx, noteIdx),
                    noteColRole = if (noteIdx >= 0) roleOf(noteIdx, nameIdx, noteIdx) else "忽略"
                )
            } catch (e: Exception) {
                ToastBus.show("读取失败：${e.message ?: "文件无法解析"}")
            }
        }
    }

    /**
     * 定位表头行：前 6 行里若有一行出现已知「姓名」表头关键词则取该行（兼容第 1 行为合并标题的导出登记表），
     * 否则退回第一个非空行。
     */
    private fun findHeaderRow(sheet: List<List<String>>): Pair<Int, List<String>> {
        val firstNonEmpty = sheet.indexOfFirst { r -> r.any { it.isNotBlank() } }
        val limit = minOf(sheet.size, 6)
        for (i in 0 until limit) {
            val cells = sheet[i].map { norm(it) }
            if (cells.isEmpty() || cells.all { it.isEmpty() }) continue
            if (cells.any { k -> NAME_KEYS.any { norm(it) == k } && k.isNotEmpty() }) {
                return i to sheet[i]
            }
        }
        val idx = if (firstNonEmpty >= 0) firstNonEmpty else 0
        return idx to (sheet.getOrElse(idx) { emptyList() })
    }

    private fun roleOf(i: Int, nameIdx: Int, noteIdx: Int): String = when (i) {
        nameIdx -> "姓名"
        noteIdx -> "备注"
        else -> "忽略"
    }

    fun pickCol(index: Int, role: String) {
        val s = _state.value
        var nameIdx = s.nameIdx
        var noteIdx = s.noteIdx
        when (role) {
            "姓名" -> {
                if (noteIdx == index) noteIdx = -1
                nameIdx = index
            }
            "备注" -> {
                if (nameIdx == index) nameIdx = -1
                noteIdx = index
            }
            else -> {
                if (nameIdx == index) nameIdx = -1
                if (noteIdx == index) noteIdx = -1
            }
        }
        if (nameIdx < 0) nameIdx = 0
        _state.value = s.copy(
            nameIdx = nameIdx, noteIdx = noteIdx,
            nameColRole = if (nameIdx >= 0) "姓名" else "忽略",
            noteColRole = if (noteIdx >= 0) "备注" else "忽略",
            cols = s.cols.mapIndexed { i, c -> c.copy(role = roleOf(i, nameIdx, noteIdx)) }
        )
    }

    fun next() {
        val s = _state.value
        when (s.step) {
            1 -> if (s.fileName == null) ToastBus.show("请先选择文件") else _state.value = s.copy(step = 2)
            2 -> if (s.nameIdx < 0) {
                ToastBus.show("请先指定姓名列")
            } else {
                viewModelScope.launch {
                    val preview = buildPreview(s)
                    _state.value = s.copy(step = 3, preview = preview)
                }
            }
        }
    }

    fun prev() {
        val s = _state.value
        _state.value = if (s.step > 1) s.copy(step = s.step - 1) else s
    }

    private suspend fun buildPreview(s: WizardState): List<WizardRow> {
        // 使用向导所属班级（由进入页传入），而不是全局当前班级
        val classId = s.targetClassId ?: repo.currentClassId() ?: return emptyList()
        val existNames = repo.snapshotStudents(classId).map { it.name }.toSet()
        val seen = mutableSetOf<String>()
        return s.rows.map { (name, note) ->
            val reason = when {
                name.isEmpty() -> "empty"
                seen.contains(name) -> "dup"
                existNames.contains(name) -> "exist"
                else -> ""
            }
            if (reason.isEmpty()) seen.add(name)
            WizardRow(name, note, reason)
        }
    }

    fun setTargetClass(classId: String) {
        val s = _state.value
        // 仅在首次设置目标班级时记录；用户从该班名单页进入，不会受中途切换当前班级影响
        if (s.targetClassId == null) _state.value = s.copy(targetClassId = classId)
    }

    /** 导入完成后回调 onDone（成功返回 true），由调用方决定是否关闭页面。 */
    fun commit(classId: String, onDone: (Boolean) -> Unit = {}) {
        val s = _state.value
        val ok = s.preview.filter { it.reason.isEmpty() }
        if (ok.isEmpty()) {
            ToastBus.show("没有可导入的学生")
            onDone(false)
            return
        }
        viewModelScope.launch {
            val n = repo.importStudents(classId, ok.map { it.name to it.note })
            ToastBus.show(if (n > 0) "已导入 $n 人" else "没有可导入的学生")
            if (n > 0) _state.value = WizardState()
            onDone(n > 0)
        }
    }
}
