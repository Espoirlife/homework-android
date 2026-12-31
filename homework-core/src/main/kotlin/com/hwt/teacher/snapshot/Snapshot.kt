package com.hwt.teacher.snapshot

import com.google.gson.Gson
import com.hwt.teacher.data.Completion
import com.hwt.teacher.data.Correction
import com.hwt.teacher.data.Grade
import java.security.MessageDigest
import java.time.Instant
import java.time.LocalDate

// 白名单格式，绝不序列化 Room 实体或完整备份。每个班独立包含名单和作业。
data class Pupil(val id: String, val displayName: String)
data class Mark(val studentId: String, val completion: String, val correction: String, val grade: String)
data class Homework(val id: String, val title: String, val date: String, val records: List<Mark>)
data class Classroom(val id: String, val name: String, val students: List<Pupil>, val assignments: List<Homework>)
data class Snapshot(
    val revision: Long, val generatedAt: String, val anonymous: Boolean,
    val defaultCompletion: String, val defaultCorrection: String, val classes: List<Classroom>,
    val format: String = "homework-mcp-snapshot", val version: Int = 1
) {
    fun validate(): Snapshot {
        require(format == "homework-mcp-snapshot" && version == 1 && revision > 0)
        Instant.parse(generatedAt)
        require(defaultCompletion in Completion.ALL && defaultCorrection in Correction.ALL)
        val ids = hashSetOf<String>()
        for (c in classes) {
            require(c.id.isNotBlank() && ids.add(c.id) && c.name.isNotBlank())
            val students = hashSetOf<String>()
            for (s in c.students) {
                require(s.id.isNotBlank() && students.add(s.id) && ids.add(s.id) && s.displayName.isNotBlank())
                if (anonymous) require(s.displayName == alias(s.id))
            }
            for (a in c.assignments) {
                require(a.id.isNotBlank() && ids.add(a.id) && a.title.isNotBlank())
                LocalDate.parse(a.date)
                val seen = hashSetOf<String>()
                for (r in a.records) {
                    require(r.studentId in students && seen.add(r.studentId))
                    require(r.completion in Completion.ALL && r.correction in Correction.ALL && r.grade in Grade.ALL)
                }
            }
        }
        return this
    }
}

fun alias(id: String) = "学生${id.take(10)}"
fun digest(bytes: ByteArray): String = MessageDigest.getInstance("SHA-256").digest(bytes)
    .joinToString("") { "%02x".format(it) }

/** 两个固定文件轮换，最后发布清单；网络端绝不接受由清单指定的任意路径。 */
data class Manifest(val revision: Long, val slot: Int, val sha256: String,
                    val format: String = "homework-mcp", val version: Int = 1) {
    val filename: String get() = "snapshot-$slot.json"
    val revoked: Boolean get() = slot == -1
}

object Wire {
    const val MAX_BYTES = 32 * 1024 * 1024
    const val MANIFEST = "manifest.json"
    private val gson = Gson()
    fun encode(value: Any): ByteArray = gson.toJson(value).toByteArray().also { require(it.size <= MAX_BYTES) }
    fun manifest(bytes: ByteArray): Manifest = gson.fromJson(bytes.decodeToString(), Manifest::class.java).also {
        require(it.format == "homework-mcp" && it.version == 1 && it.revision > 0 && it.slot in -1..1)
        require(it.revoked || it.sha256.matches(Regex("[a-f0-9]{64}")))
    }
    fun snapshot(bytes: ByteArray, manifest: Manifest? = null): Snapshot {
        require(bytes.size <= MAX_BYTES)
        if (manifest != null) require(!manifest.revoked && digest(bytes) == manifest.sha256)
        val data = gson.fromJson(bytes.decodeToString(), Snapshot::class.java).validate()
        require(manifest == null || data.revision == manifest.revision)
        return data
    }
}
