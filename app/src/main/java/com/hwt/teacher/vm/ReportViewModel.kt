package com.hwt.teacher.vm

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hwt.teacher.data.AssignmentRowView
import com.hwt.teacher.data.ClassEntity
import com.hwt.teacher.data.EntryRowView
import com.hwt.teacher.data.HomeworkRepository
import com.hwt.teacher.data.PersonReport
import com.hwt.teacher.data.SettingsEntity
import com.hwt.teacher.data.StudentView
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class ReportViewModel @Inject constructor(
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

    /** null 表示当前班级的作业/学生尚未读出，页面先留白，避免闪出「还没有作业记录」等空态。 */
    val assignments: StateFlow<List<AssignmentRowView>?> = currentClass.flatMapLatest { c ->
        if (c == null) flowOf(emptyList()) else repo.assignmentRows(c.id)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val students: StateFlow<List<StudentView>?> = currentClass.flatMapLatest { c ->
        if (c == null) flowOf(emptyList()) else repo.studentsOf(c.id)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val _selectedAssignmentId = MutableStateFlow<String?>(null)
    val selectedAssignment: StateFlow<AssignmentRowView?> = combine(assignments, _selectedAssignmentId) { list, id ->
        list?.let { l -> l.firstOrNull { it.assignment.id == id } ?: l.firstOrNull() }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val _selectedStudentId = MutableStateFlow<String?>(null)
    val selectedStudent: StateFlow<StudentView?> = combine(students, _selectedStudentId) { list, id ->
        list?.let { l -> l.firstOrNull { it.student.id == id } ?: l.firstOrNull() }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val personReport: StateFlow<PersonReport?> =
        combine(currentClass, selectedStudent) { c, s -> (c?.id to s?.student?.id) }.distinctUntilChanged()
            .flatMapLatest { (cid, sid) ->
                // 先发出 null，切换学生时立即清空上一份报表，避免短暂展示他人的统计
                if (cid == null || sid == null) flowOf<PersonReport?>(null) else flow {
                    emit(null)
                    emitAll(repo.personReport(cid, sid))
                }
            }
            .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val assignmentEntries: StateFlow<List<EntryRowView>?> =
        selectedAssignment.map { it?.assignment?.id }.distinctUntilChanged().flatMapLatest { id ->
            if (id == null) flowOf<List<EntryRowView>?>(null) else flow<List<EntryRowView>?> {
                emit(null)
                emitAll(repo.entryRows(id))
            }
        }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    fun selectAssignment(id: String) { _selectedAssignmentId.value = id }
    fun selectStudent(id: String) { _selectedStudentId.value = id }

    fun switchClass(id: String) {
        viewModelScope.launch { repo.switchClass(id) }
    }

    var pendingExportBytes: ByteArray? = null
}
