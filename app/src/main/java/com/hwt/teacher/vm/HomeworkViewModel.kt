package com.hwt.teacher.vm

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hwt.teacher.data.AssignmentRowView
import com.hwt.teacher.data.HomeworkRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class HomeworkViewModel @Inject constructor(
    private val repo: HomeworkRepository
) : ViewModel() {

    /** null 表示尚未读出；currentClassId 不变时不因设置里其他字段变动而重查数据库。 */
    val rows: StateFlow<List<AssignmentRowView>?> =
        repo.settingsState
            .map { it?.currentClassId }
            .distinctUntilChanged()
            .flatMapLatest { classId ->
                if (classId == null) flowOf(emptyList()) else repo.assignmentRows(classId)
            }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    fun createAssignment(classId: String, title: String, onCreated: (String) -> Unit) {
        viewModelScope.launch {
            val id = repo.createAssignment(classId, title)
            onCreated(id)
        }
    }

    fun updateAssignment(assignmentId: String, title: String? = null, assignedDate: String? = null) {
        viewModelScope.launch { repo.updateAssignment(assignmentId, title, assignedDate) }
    }

    fun deleteAssignment(assignmentId: String) {
        viewModelScope.launch { repo.deleteAssignment(assignmentId) }
    }
}
