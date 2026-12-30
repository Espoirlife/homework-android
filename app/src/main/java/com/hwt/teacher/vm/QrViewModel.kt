package com.hwt.teacher.vm

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hwt.teacher.data.ClassEntity
import com.hwt.teacher.data.HomeworkRepository
import com.hwt.teacher.data.SettingsEntity
import com.hwt.teacher.data.StudentView
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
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

    fun updateParams(perRow: Int, margin: Int, level: String, withNo: Boolean) {
        viewModelScope.launch { repo.updateQrParams(perRow, margin, level, withNo) }
    }

    fun switchClass(id: String) = viewModelScope.launch { repo.switchClass(id) }
}
