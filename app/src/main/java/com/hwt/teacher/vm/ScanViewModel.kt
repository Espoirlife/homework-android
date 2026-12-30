package com.hwt.teacher.vm

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hwt.teacher.data.Completion
import com.hwt.teacher.data.HomeworkRepository
import com.hwt.teacher.data.Marks
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Inject

/** 扫码提示事件：带自增序号，保证连续扫到同一学生时界面也能刷新提示。 */
data class ScanFeedback(val text: String, val seq: Long)

@HiltViewModel
class ScanViewModel @Inject constructor(
    private val repo: HomeworkRepository,
    savedStateHandle: SavedStateHandle
) : ViewModel() {

    private val assignmentId: String = checkNotNull(savedStateHandle["assignmentId"])

    private val _scanPick = MutableStateFlow<Map<String, String?>>(
        mapOf(
            Marks.GROUP_COMPLETION to Completion.DONE,
            Marks.GROUP_CORRECTION to null,
            Marks.GROUP_GRADE to null
        )
    )
    val scanPick: StateFlow<Map<String, String?>> = _scanPick

    val scanSummary: StateFlow<String> = _scanPick
        .map(EntryViewModel::summarizePick)
        .stateIn(viewModelScope, SharingStarted.Eagerly, Completion.label(Completion.DONE))

    private val _lastMessage = MutableStateFlow<ScanFeedback?>(null)
    val lastMessage: StateFlow<ScanFeedback?> = _lastMessage
    private val feedbackSeq = AtomicLong(0L)

    // 按原始二维码文本分别记录上次处理时间：既挡住同一贴纸被连续帧重复识别，又不会因轮流扫 A/B 两人互相顶掉去重
    private val lastSeen = HashMap<String, Long>()

    fun toggleScanPick(group: String, value: String) {
        val cur = _scanPick.value
        _scanPick.value = cur + (group to if (cur[group] == value) null else value)
    }

    /** 相同内容 1.5s 内去重（FR-7.5）。 */
    fun onScan(raw: String) {
        val now = System.currentTimeMillis()
        synchronized(lastSeen) {
            val prev = lastSeen[raw]
            if (prev != null && now - prev < 1500L) return
            lastSeen[raw] = now
            if (lastSeen.size > 256) {
                lastSeen.entries.removeAll { now - it.value >= 1500L }
            }
        }
        val patch = EntryViewModel.buildPatch(_scanPick.value)
        if (patch.isEmpty()) {
            emit("请先选择要标记的状态")
            return
        }
        viewModelScope.launch {
            when (val res = repo.resolveScan(assignmentId, raw)) {
                is HomeworkRepository.ScanResolution.Student -> {
                    repo.writeRecord(assignmentId, res.studentId, patch)
                    emit("已记录：${res.name} · ${summarizePatch(patch)}")
                }
                is HomeworkRepository.ScanResolution.NotOurs -> emit("不是本应用二维码")
                is HomeworkRepository.ScanResolution.WrongClass -> emit("非本班二维码")
                is HomeworkRepository.ScanResolution.NotFound -> emit("未找到该学生")
            }
        }
    }

    private fun emit(msg: String) {
        _lastMessage.value = ScanFeedback(msg, feedbackSeq.incrementAndGet())
    }

    private fun summarizePatch(patch: Map<String, String>): String = buildList {
        patch[Marks.GROUP_COMPLETION]?.let { add(Completion.label(it)) }
        patch[Marks.GROUP_CORRECTION]?.let { add(com.hwt.teacher.data.Correction.label(it)) }
        patch[Marks.GROUP_GRADE]?.let { add(com.hwt.teacher.data.Grade.label(it)) }
    }.joinToString(" · ")
}
