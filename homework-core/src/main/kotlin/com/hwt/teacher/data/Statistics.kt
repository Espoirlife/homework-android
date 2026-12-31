package com.hwt.teacher.data

import kotlin.math.roundToInt

data class AssignmentStats(
    val total: Int, val done: Int, val miss: Int, val partial: Int,
    val pending: Int, val counted: Int, val rate: Int
)

/** APP 报表和 MCP 都对有效状态计数（包含默认值），不能把无记录等同于明确未完成。 */
class Statistics {
    private var total = 0
    private var done = 0
    private var partial = 0
    private var pending = 0
    private var counted = 0

    fun add(completion: String, correction: String) {
        total++
        if (completion == Completion.DONE) done++
        if (completion == Completion.PARTIAL) partial++
        if (Completion.counted(completion)) counted++
        if (correction == Correction.PENDING) pending++
    }

    fun result() = AssignmentStats(total, done, total - done - partial, partial, pending, counted,
        if (total == 0) 0 else (counted * 100.0 / total).roundToInt())
}
