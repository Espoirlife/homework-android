package com.hwt.teacher.util

import com.google.gson.Gson
import com.google.gson.GsonBuilder
import com.hwt.teacher.data.AssignmentEntity
import com.hwt.teacher.data.ClassEntity
import com.hwt.teacher.data.RecordEntity
import com.hwt.teacher.data.SettingsEntity
import com.hwt.teacher.data.StudentEntity

/** 附录 D：hwt-backup 自有备份格式。 */
data class BackupFile(
    val format: String = "hwt-backup",
    val version: Int = 1,
    val exportedAt: String? = null,
    val data: BackupData? = null
)

data class BackupData(
    val settings: List<SettingsDto> = emptyList(),
    val classes: List<ClassDto> = emptyList(),
    val students: List<StudentDto> = emptyList(),
    val assignments: List<AssignmentDto> = emptyList(),
    val records: List<RecordDto> = emptyList()
)

data class SettingsDto(
    val id: String? = "app",
    val currentClassId: String? = null,
    val onboarded: Boolean = false,
    val defaultCompletion: String? = "miss",
    val defaultCorrection: String? = "pending",
    val qrPerRow: Int = 3,
    val qrMargin: Int = 8,
    val qrLevel: String? = "M",
    val qrWithNo: Boolean = true,
    val autoBackup: Boolean = false,
    val lastBackupAt: String? = null,
    val webdavEnabled: Boolean = false,
    val webdavUrl: String? = "",
    val webdavUsername: String? = "",
    val webdavKeep: Int = 5
)

data class ClassDto(
    val id: String? = null,
    val name: String? = null,
    val note: String? = "",
    val prefix: String? = "",
    val digits: Int = 2,
    val recycle: Boolean = false,
    val createdAt: String? = null,
    val updatedAt: String? = null
)

data class StudentDto(
    val id: String? = null,
    val classId: String? = null,
    val seq: Int = 1,
    val name: String? = null,
    val note: String? = "",
    val createdAt: String? = null,
    val updatedAt: String? = null
)

data class AssignmentDto(
    val id: String? = null,
    val classId: String? = null,
    val title: String? = null,
    val assignedDate: String? = null,
    val note: String? = "",
    val createdAt: String? = null,
    val updatedAt: String? = null
)

data class RecordDto(
    val id: String? = null,
    val assignmentId: String? = null,
    val studentId: String? = null,
    val classId: String? = null,
    val completion: String? = "miss",
    val correction: String? = "pending",
    val grade: String? = null,
    val comment: String? = null,
    val updatedAt: String? = null
)

object BackupManager {
    const val FORMAT = "hwt-backup"
    const val VERSION = 1

    private val gson: Gson = GsonBuilder().setPrettyPrinting().create()

    fun toJson(
        settings: SettingsEntity,
        classes: List<ClassEntity>,
        students: List<StudentEntity>,
        assignments: List<AssignmentEntity>,
        records: List<RecordEntity>
    ): String {
        val file = BackupFile(
            format = FORMAT,
            version = VERSION,
            exportedAt = DateUtil.toIso(System.currentTimeMillis()),
            data = BackupData(
                settings = listOf(
                    SettingsDto(
                        currentClassId = settings.currentClassId,
                        onboarded = settings.onboarded,
                        defaultCompletion = settings.defaultCompletion,
                        defaultCorrection = settings.defaultCorrection,
                        qrPerRow = settings.qrPerRow,
                        qrMargin = settings.qrMargin,
                        qrLevel = settings.qrLevel,
                        qrWithNo = settings.qrWithNo,
                        autoBackup = settings.autoBackup,
                        lastBackupAt = DateUtil.toIso(settings.lastBackupAt),
                        webdavEnabled = settings.webdavEnabled,
                        webdavUrl = settings.webdavUrl,
                        webdavUsername = settings.webdavUsername,
                        webdavKeep = settings.webdavKeep
                    )
                ),
                classes = classes.map {
                    ClassDto(it.id, it.name, it.note, it.prefix, it.digits, it.recycle, DateUtil.toIso(it.createdAt), DateUtil.toIso(it.updatedAt))
                },
                students = students.map {
                    StudentDto(it.id, it.classId, it.seq, it.name, it.note, DateUtil.toIso(it.createdAt), DateUtil.toIso(it.updatedAt))
                },
                assignments = assignments.map {
                    AssignmentDto(it.id, it.classId, it.title, it.assignedDate, it.note, DateUtil.toIso(it.createdAt), DateUtil.toIso(it.updatedAt))
                },
                records = records.map {
                    RecordDto(it.id, it.assignmentId, it.studentId, it.classId, it.completion, it.correction, it.grade, it.comment, DateUtil.toIso(it.updatedAt))
                }
            )
        )
        return gson.toJson(file)
    }

    /** 校验 format 与 version 并解析备份；不合法返回 null。Gson 对缺失非空字段会赋 null，故这里统一兜底。 */
    fun parse(json: String): BackupFile? {
        return try {
            val file = gson.fromJson(json, BackupFile::class.java)
            if (file?.format != FORMAT || file.version != VERSION) return null
            file
        } catch (e: Exception) {
            null
        }
    }

    fun toSettings(dto: SettingsDto): SettingsEntity = SettingsEntity(
        id = "app",
        currentClassId = dto.currentClassId,
        onboarded = dto.onboarded,
        defaultCompletion = dto.defaultCompletion ?: "miss",
        defaultCorrection = dto.defaultCorrection ?: "pending",
        qrPerRow = dto.qrPerRow.coerceIn(1, 10),
        qrMargin = dto.qrMargin.coerceIn(0, 50),
        qrLevel = dto.qrLevel ?: "M",
        qrWithNo = dto.qrWithNo,
        autoBackup = dto.autoBackup,
        lastBackupAt = DateUtil.fromIso(dto.lastBackupAt),
        webdavEnabled = dto.webdavEnabled,
        webdavUrl = dto.webdavUrl.orEmpty(),
        webdavUsername = dto.webdavUsername.orEmpty(),
        webdavKeep = dto.webdavKeep
    )

    fun toClass(dto: ClassDto): ClassEntity = ClassEntity(
        id = dto.id ?: Ids.new(), name = dto.name.orEmpty(), note = dto.note.orEmpty(),
        prefix = dto.prefix.orEmpty(),
        digits = dto.digits.coerceIn(1, 4), recycle = dto.recycle,
        createdAt = DateUtil.fromIso(dto.createdAt) ?: System.currentTimeMillis(),
        updatedAt = DateUtil.fromIso(dto.updatedAt) ?: System.currentTimeMillis()
    )

    fun toStudent(dto: StudentDto): StudentEntity = StudentEntity(
        id = dto.id ?: Ids.new(), classId = dto.classId.orEmpty(), seq = dto.seq,
        name = dto.name.orEmpty(), note = dto.note.orEmpty(),
        createdAt = DateUtil.fromIso(dto.createdAt) ?: System.currentTimeMillis(),
        updatedAt = DateUtil.fromIso(dto.updatedAt) ?: System.currentTimeMillis()
    )

    fun toAssignment(dto: AssignmentDto): AssignmentEntity = AssignmentEntity(
        id = dto.id ?: Ids.new(), classId = dto.classId.orEmpty(),
        title = dto.title.orEmpty(), assignedDate = dto.assignedDate ?: DateUtil.today(),
        note = dto.note.orEmpty(),
        createdAt = DateUtil.fromIso(dto.createdAt) ?: System.currentTimeMillis(),
        updatedAt = DateUtil.fromIso(dto.updatedAt) ?: System.currentTimeMillis()
    )

    fun toRecord(dto: RecordDto): RecordEntity = RecordEntity(
        id = dto.id ?: Ids.new(), assignmentId = dto.assignmentId.orEmpty(),
        studentId = dto.studentId.orEmpty(),
        classId = dto.classId.orEmpty(), completion = dto.completion ?: "miss",
        correction = dto.correction ?: "pending",
        grade = dto.grade, comment = dto.comment,
        updatedAt = DateUtil.fromIso(dto.updatedAt) ?: System.currentTimeMillis()
    )
}
