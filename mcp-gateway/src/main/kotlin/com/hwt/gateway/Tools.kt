package com.hwt.gateway

import com.google.gson.JsonObject
import java.time.LocalDate

internal const val CLASS = "class_id"
internal const val STUDENT = "student_id"
internal const val ASSIGNMENT = "assignment_id"

class Tool(val name: String, val description: String, vararg val required: String,
           val dates: Boolean = false, val paged: Boolean = false) {
    private val fields = buildMap<String, Map<String, Any>> {
        required.forEach { put(it, mapOf("type" to "string", "minLength" to 1)) }
        if (dates) for (key in listOf("from", "to")) put(key, mapOf("type" to "string", "format" to "date"))
        if (paged) {
            put("offset", mapOf("type" to "integer", "minimum" to 0))
            put("limit", mapOf("type" to "integer", "minimum" to 1, "maximum" to 100))
        }
    }
    fun definition() = mapOf("name" to name, "description" to description +
        (if (dates) " from、to 为含首尾的作业日期 YYYY-MM-DD。" else "") +
        (if (paged) " 分页默认 50 条，最多 100 条。" else ""),
        "annotations" to mapOf("readOnlyHint" to true, "destructiveHint" to false),
        "inputSchema" to mapOf("type" to "object", "properties" to fields, "required" to required,
            "additionalProperties" to false))

    fun validate(args: JsonObject) {
        if (!args.keySet().all { it in fields } || !required.all { args.has(it) }) throw UserError("参数缺失或不支持。")
        for ((key, value) in args.entrySet()) {
            if (!value.isJsonPrimitive) throw UserError("参数类型错误。")
            val v = value.asJsonPrimitive
            val ok = when (key) {
                "offset" -> v.isNumber && (v.asString.toIntOrNull() ?: -1) >= 0
                "limit" -> v.isNumber && (v.asString.toIntOrNull() ?: 0) in 1..100
                "from", "to" -> v.isString && v.asString.length == 10 && runCatching { LocalDate.parse(v.asString) }.isSuccess
                else -> v.isString && v.asString.isNotBlank()
            }
            if (!ok) throw UserError("参数格式不正确：$key")
        }
        if (args.has("from") && args.has("to") && args["from"].asString > args["to"].asString) throw UserError("起始日期晚于结束日期。")
    }
}

val tools = listOf(
    Tool("get_service_status", "查看快照来源、数据时间、版本、是否使用离线缓存。"),
    Tool("list_classes", "列出授权班级及人数，返回 class_id。", paged = true),
    Tool("list_students", "列出班级学生代号或授权姓名及 student_id。", CLASS, paged = true),
    Tool("list_assignments", "按日期倒序列出作业及 assignment_id。", CLASS, dates = true, paged = true),
    Tool("get_assignment_detail", "单次作业详情。recorded=false 表示未录入，状态来自默认值。", ASSIGNMENT, paged = true),
    Tool("get_assignment_statistics", "单次统计。rate 为整数百分比，包含部分完成和默认状态。", ASSIGNMENT),
    Tool("get_class_statistics", "按学生人次统计。rate 为整数百分比，包含部分完成和默认状态。", CLASS, dates = true),
    Tool("get_student_report", "个人统计和作业明细，未录入时显示默认状态。", CLASS, STUDENT, dates = true, paged = true),
    Tool("get_missing_students", "仅已录入且明确未完成的学生，不含未录入。", ASSIGNMENT, paged = true),
    Tool("get_unrecorded_students", "尚未录入的学生，不代表未完成。", ASSIGNMENT, paged = true),
    Tool("get_pending_corrections", "待订正名单（含默认待订正，请检查 recorded）。", ASSIGNMENT, paged = true),
    Tool("get_grade_distribution", "单次作业 A、B、C 和未评人数。", ASSIGNMENT)
).associateBy { it.name }
