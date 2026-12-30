package com.hwt.teacher.vm

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hwt.teacher.data.ClassEntity
import com.hwt.teacher.data.HomeworkRepository
import com.hwt.teacher.data.SettingsEntity
import com.hwt.teacher.data.StudentView
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class QrViewModel @Inject constructor(
    private val repo: HomeworkRepository
) : ViewModel() {

    val settings: StateFlow<SettingsEntity> = repo.settingsState
        .map { it ?: SettingsEntity() }
        .stateIn(viewModelScope, SharingStarted.Eagerly, repo.settingsState.value ?: SettingsEntity())

    val classes: StateFlow<List<ClassEntity>> = repo.classesState
        .map { it.orEmpty() }
        .stateIn(viewModelScope, SharingStarted.Eagerly, repo.classesState.value.orEmpty())

    val currentClass: StateFlow<ClassEntity?> =
        combine(repo.classesState, repo.settingsState) { cs, s -> cs?.firstOrNull { it.id == s?.currentClassId } }
            .stateIn(
                viewModelScope,
                SharingStarted.Eagerly,
                repo.classesState.value?.firstOrNull { it.id == repo.settingsState.value?.currentClassId }
            )

    /** null 表示学生名单尚未读出，页面据此留白，避免先闪「没有学生」。 */
    val students: StateFlow<List<StudentView>?> = currentClass.flatMapLatest { c ->
        if (c == null) flowOf(emptyList()) else repo.studentsOf(c.id)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    // ---------- 自选补打（支持跨班级多选、按人设置份数） ----------

    companion object {
        const val MAX_COPIES_PER_STUDENT = 50
    }

    /** 自选列表当前正在浏览的班级 ID（只影响下方显示哪班的学生，不清空已勾选的学生） */
    private val _pickerClassId = MutableStateFlow<String?>(null)
    val pickerClassId: StateFlow<String?> = _pickerClassId

    /** 跨班已勾选的学生及各自份数：studentId -> 份数（≥1） */
    private val _selectedCounts = MutableStateFlow<Map<String, Int>>(emptyMap())

    /** 已勾选学生 ID 集合（供网格高亮判断） */
    val selectedStudentIds: StateFlow<Set<String>> = _selectedCounts
        .map { it.keys }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptySet())

    /** 已勾选学生列表（按班级顺序、同班按学号顺序，每人只出现一次），用于显示份数调节行 */
    private val _selectedStudents = MutableStateFlow<List<StudentView>>(emptyList())
    val selectedStudents: StateFlow<List<StudentView>> = _selectedStudents

    /** 已选学生 + 份数的配对列表（顺序与 selectedStudents 一致） */
    val selectedEntries: StateFlow<List<Pair<StudentView, Int>>> =
        combine(_selectedStudents, _selectedCounts) { list, counts ->
            list.map { it to (counts[it.student.id] ?: 1) }
        }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** 展开后的完整打印/预览列表：同一人的 N 份相邻排列 */
    private val _expandedStudents = MutableStateFlow<List<StudentView>>(emptyList())
    val expandedStudents: StateFlow<List<StudentView>> = _expandedStudents

    /** 全部班级学生的最新快照（保持班级顺序与各班级内学号顺序），勾选时只做内存过滤 */
    private var allStudentsSnapshot: List<StudentView> = emptyList()

    /** 当前 pickerClassId 对应班级的学生列表 */
    val pickerStudents: StateFlow<List<StudentView>> = pickerClassId.flatMapLatest { cid ->
        if (cid == null) flowOf(emptyList()) else repo.studentsOf(cid)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    init {
        viewModelScope.launch {
            classes.collect { cs ->
                // 班级列表尚未加载时先不覆盖（可能刚由路由参数设置了目标班级）
                if (cs.isEmpty()) return@collect
                if (_pickerClassId.value == null || cs.none { it.id == _pickerClassId.value }) {
                    _pickerClassId.value = currentClass.value?.id?.takeIf { id -> cs.any { it.id == id } } ?: cs.first().id
                }
            }
        }
        viewModelScope.launch {
            classes.flatMapLatest { cs ->
                if (cs.isEmpty()) flowOf(emptyList())
                else combine(cs.map { cls -> repo.studentsOf(cls.id) }) { lists -> lists.flatMap { it } }
            }.collect { all ->
                allStudentsSnapshot = all
                rebuildSelectionLists()
            }
        }
        viewModelScope.launch {
            _selectedCounts.collect { rebuildSelectionLists() }
        }
    }

    private fun rebuildSelectionLists() {
        val counts = _selectedCounts.value
        if (counts.isEmpty()) {
            _selectedStudents.value = emptyList()
            _expandedStudents.value = emptyList()
            return
        }
        val picked = allStudentsSnapshot.filter { it.student.id in counts }
        _selectedStudents.value = picked
        val expanded = ArrayList<StudentView>(picked.size)
        for (s in picked) {
            repeat(counts[s.student.id] ?: 1) { expanded.add(s) }
        }
        _expandedStudents.value = expanded
    }

    fun setPickerClass(classId: String) {
        _pickerClassId.value = classId
    }

    fun toggleStudent(studentId: String) {
        val cur = _selectedCounts.value
        _selectedCounts.value = if (studentId in cur) cur - studentId else cur + (studentId to 1)
    }

    fun setStudentCopies(studentId: String, copies: Int) {
        if (studentId !in _selectedCounts.value) return
        val n = copies.coerceIn(1, MAX_COPIES_PER_STUDENT)
        _selectedCounts.value = _selectedCounts.value + (studentId to n)
    }

    /** 统一把当前所有已勾选学生的份数设为 n */
    fun setAllSelectedCopies(copies: Int) {
        val n = copies.coerceIn(1, MAX_COPIES_PER_STUDENT)
        val cur = _selectedCounts.value
        if (cur.isEmpty()) return
        _selectedCounts.value = cur.keys.associateWith { n }
    }

    fun selectAllInPickerClass() {
        val cur = _selectedCounts.value
        val next = cur.toMutableMap()
        pickerStudents.value.forEach { s -> if (s.student.id !in next) next[s.student.id] = 1 }
        _selectedCounts.value = next
    }

    /** 仅取消当前正在浏览班级的勾选，保留其他班已选学生 */
    fun clearPickerClassSelection() {
        val idsHere = pickerStudents.value.map { it.student.id }.toSet()
        _selectedCounts.value = _selectedCounts.value - idsHere
    }

    fun clearSelection() {
        _selectedCounts.value = emptyMap()
    }

    /** 从学生菜单跳入「自选补打」时预选某位学生，并切到该学生所在班级 */
    fun preselectStudent(studentId: String, preferredClassId: String? = null) {
        val cur = _selectedCounts.value
        if (studentId !in cur) _selectedCounts.value = cur + (studentId to 1)
        if (preferredClassId != null) {
            _pickerClassId.value = preferredClassId
        }
    }

    fun updateParams(perRow: Int, margin: Int, level: String, withNo: Boolean) {
        viewModelScope.launch { repo.updateQrParams(perRow, margin, level, withNo) }
    }

    fun switchClass(id: String) = viewModelScope.launch { repo.switchClass(id) }
}
