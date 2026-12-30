package com.hwt.teacher.vm

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hwt.teacher.data.ClassCardView
import com.hwt.teacher.data.ClassEntity
import com.hwt.teacher.data.HomeworkRepository
import com.hwt.teacher.data.SettingsEntity
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class AppViewModel @Inject constructor(
    private val repo: HomeworkRepository
) : ViewModel() {

    /** 设置与班级列表来自仓库级热流；首次读库完成前为 null，AppRoot 据此等待，不先渲染引导页。 */
    val settings: StateFlow<SettingsEntity?> = repo.settingsState

    val classes: StateFlow<List<ClassEntity>> = repo.classesState
        .map { it.orEmpty() }
        .stateIn(viewModelScope, SharingStarted.Eagerly, repo.classesState.value.orEmpty())

    /** 设置和班级列表都已读出。 */
    val ready: StateFlow<Boolean> =
        combine(repo.settingsState, repo.classesState) { s, c -> s != null && c != null }
            .stateIn(
                viewModelScope,
                SharingStarted.Eagerly,
                repo.settingsState.value != null && repo.classesState.value != null
            )

    /** null 表示首帧尚未算出，页面留白而不是闪一下「还没有班级」。 */
    val classCards: StateFlow<List<ClassCardView>?> = repo.classCards()
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val currentClass: StateFlow<ClassEntity?> =
        combine(repo.classesState, repo.settingsState) { cs, s -> cs?.firstOrNull { it.id == s?.currentClassId } }
            .stateIn(
                viewModelScope,
                SharingStarted.Eagerly,
                repo.classesState.value?.firstOrNull { it.id == repo.settingsState.value?.currentClassId }
            )

    init {
        viewModelScope.launch { repo.ensureSettings() }
    }

    fun switchClass(id: String) = viewModelScope.launch { repo.switchClass(id) }

    fun completeOnboarding(name: String, note: String, prefix: String, digits: Int, recycle: Boolean) {
        viewModelScope.launch { repo.completeOnboarding(name, note, prefix, digits, recycle) }
    }

    fun createClass(name: String, prefix: String, digits: Int, recycle: Boolean) {
        viewModelScope.launch { repo.createClass(name, prefix, digits, recycle) }
    }

    fun deleteClass(id: String) = viewModelScope.launch { repo.deleteClass(id) }

    fun renameClass(id: String, name: String) = viewModelScope.launch { repo.renameClass(id, name) }

    fun updateClassNote(id: String, note: String) = viewModelScope.launch { repo.updateClassNote(id, note) }

    fun updateClassRule(id: String, prefix: String, digits: Int, recycle: Boolean) {
        viewModelScope.launch { repo.updateClassRule(id, prefix, digits, recycle) }
    }

    fun renumberClass(id: String) = viewModelScope.launch { repo.renumberClass(id) }
}
