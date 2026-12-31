package com.hwt.gateway

import com.google.gson.JsonObject
import com.hwt.teacher.data.*
import com.hwt.teacher.snapshot.*

private fun Pupil.info() = mapOf(STUDENT to id, "display_name" to displayName)
private fun Homework.info() = mapOf(ASSIGNMENT to id, "title" to title, "date" to date)

fun Snapshot.query(name: String, args: JsonObject): Any {
    fun missing(): Nothing = throw UserError("不存在或未授权，请重新获取列表。")
    fun page(list: List<*>): Map<String, Any> {
        val offset = args["offset"]?.asInt ?: 0
        val start = offset.coerceAtMost(list.size)
        val items = list.subList(start, minOf(list.size, start + (args["limit"]?.asInt ?: 50)))
        return mapOf("total" to list.size, "offset" to offset, "items" to items,
            "has_more" to (offset.toLong() + items.size < list.size))
    }
    if (name == "get_service_status") return mapOf("read_only" to true, "class_count" to classes.size)
    if (name == "list_classes") return page(classes.map {
        mapOf(CLASS to it.id, "name" to it.name, "student_count" to it.students.size, "assignment_count" to it.assignments.size)
    })
    val assignmentId = args[ASSIGNMENT]?.asString
    val c = if (assignmentId != null) classes.firstOrNull { c -> c.assignments.any { it.id == assignmentId } }
        ?: missing() else classes.firstOrNull { it.id == args[CLASS].asString } ?: missing()
    if (name == "list_students") return page(c.students.map { it.info() })
    val assignments = c.assignments.filter {
        (assignmentId == null || it.id == assignmentId) && it.date >= (args["from"]?.asString ?: "") &&
            it.date <= (args["to"]?.asString ?: "9999-12-31")
    }.sortedByDescending { it.date }
    if (name == "list_assignments") return page(assignments.map { it.info() })
    val personal = name == "get_student_report"
    val pupils = if (personal) listOf(c.students.find { it.id == args[STUDENT].asString } ?: missing()) else c.students
    val stats = Statistics()
    val grades = mutableMapOf("A" to 0, "B" to 0, "C" to 0, "ungraded" to 0)
    val rows = mutableListOf<Map<String, Any>>()
    var unrecorded = 0
    var explicitMiss = 0
    for (a in assignments) {
        val records = a.records.associateBy { it.studentId }
        for (p in pupils) {
            val record = records[p.id]
            val completion = record?.completion ?: defaultCompletion
            val correction = record?.correction ?: defaultCorrection
            val grade = record?.grade?.ifEmpty { null } ?: "ungraded"
            stats.add(completion, correction)
            grades[grade] = grades.getValue(grade) + 1
            if (record == null) unrecorded++
            val miss = record?.completion == Completion.MISS
            if (miss) explicitMiss++
            val include = when (name) {
                "get_assignment_detail", "get_student_report" -> true
                "get_missing_students" -> miss
                "get_pending_corrections" -> correction == Correction.PENDING
                "get_unrecorded_students" -> record == null
                else -> false
            }
            if (include) rows += (if (personal) a.info() else p.info()) + mapOf(
                "recorded" to (record != null), "completion" to completion, "correction" to correction, "grade" to grade)
        }
    }
    val summary = mapOf("stats" to stats.result(), "assignment_count" to assignments.size,
        "unrecorded" to unrecorded, "explicit_miss" to explicitMiss)
    return when (name) {
        "get_assignment_statistics", "get_class_statistics" -> summary
        "get_grade_distribution" -> grades
        "get_student_report" -> summary + pupils.single().info() + page(rows)
        else -> page(rows)
    }
}
