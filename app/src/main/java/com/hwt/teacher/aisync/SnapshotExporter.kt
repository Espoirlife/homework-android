package com.hwt.teacher.aisync

import androidx.room.withTransaction
import com.hwt.teacher.data.*
import com.hwt.teacher.snapshot.*
import java.time.Instant

/** 事务内只查询选中的班级；固定别名不随学号重排改变。 */
suspend fun AppDatabase.authorizedSnapshot(policy: SyncState, revision: Long): Snapshot = withTransaction {
    val settings = requireNotNull(settingsDao().get())
    require(policy.matches(settings))
    val classrooms = policy.ids.mapNotNull { id ->
        val cls = classDao().getById(id) ?: return@mapNotNull null
        val ids = studentDao().listByClass(id).associateWith { s ->
            digest("${policy.salt}:${s.id}".toByteArray()).take(24)
        }
        val idsByStudent = ids.mapKeys { it.key.id }
        val records = recordDao().listByClass(id).groupBy { it.assignmentId }
        Classroom(cls.id, cls.name, ids.map { (s, key) ->
            Pupil(key, if (policy.anonymous) alias(key) else s.name)
        }, assignmentDao().listByClass(id).map { a ->
            Homework(a.id, a.title, a.assignedDate, records[a.id].orEmpty().mapNotNull mark@{ r ->
                val key = idsByStudent[r.studentId] ?: return@mark null
                Mark(key, r.completion, r.correction, r.grade ?: Grade.NONE)
            })
        })
    }
    Snapshot(revision, Instant.now().toString(), policy.anonymous, settings.defaultCompletion,
        settings.defaultCorrection, classrooms)
}
