# HomeworkStats Code Wiki

> 面向中小学教师的多班级学生作业统计工具
> 单机离线 · 本地优先 · 隐私优先 · 全功能离线可用

---

## 目录

- [1. 项目概览](#1-项目概览)
- [2. 技术栈与依赖](#2-技术栈与依赖)
- [3. 项目构建与运行](#3-项目构建与运行)
- [4. 整体架构](#4-整体架构)
  - [4.1 架构模式](#41-架构模式)
  - [4.2 分层图](#42-分层图)
  - [4.3 数据流](#43-数据流)
- [5. 目录结构](#5-目录结构)
- [6. 数据层 (data/)](#6-数据层-data)
  - [6.1 Room 实体](#61-room-实体)
  - [6.2 DAO 接口](#62-dao-接口)
  - [6.3 AppDatabase](#63-appdatabase)
  - [6.4 HomeworkRepository](#64-homeworkrepository)
  - [6.5 Marks 常量对象](#65-marks-常量对象)
- [7. 依赖注入层 (di/)](#7-依赖注入层-di)
- [8. ViewModel 层 (vm/)](#8-viewmodel-层-vm)
- [9. 工具层 (util/)](#9-工具层-util)
- [10. 备份层 (backup/)](#10-备份层-backup)
- [11. UI 层 (ui/)](#11-ui-层-ui)
- [12. 应用入口](#12-应用入口)
- [13. 依赖关系图](#13-依赖关系图)
- [14. 核心业务流程](#14-核心业务流程)
- [15. 数据库 Schema](#15-数据库-schema)
- [16. 权限声明](#16-权限声明)

---

## 1. 项目概览

| 属性 | 值 |
| --- | --- |
| 项目名称 | HomeworkStats (作业统计) |
| 包名 | `com.hwt.teacher` |
| 应用类型 | Android 原生应用 |
| 最低 SDK | 26 (Android 8.0) |
| 目标 SDK | 34 (Android 14) |
| 版本 | v1.0 (versionCode=10) |
| 开源许可 | GPL-3.0 |

### 核心功能

| 功能 | 说明 |
| --- | --- |
| 班级管理 | 多班级卡片列表；学号规则（前缀 + 补零位数 + 回收空号）；一键重排、手动改号并校验重号 |
| 学生管理 | 从 Excel 导入名单；增删改；学号自动分配 |
| 作业录入 | 每生三项独立状态 — 完成 / 订正 / 评级；单击循环切换、长按直选、批量设置 |
| 扫码录入 | 为学生打印二维码；收作业时扫一下即写入预设状态；相同内容 1.5 秒内去重 |
| 二维码打印 | A4 网格排版；行个数、页边距、纠错级别可调；虚线裁切框 |
| 统计报表 | 单次作业 / 个人两个维度；完成率、待订正、未完成名单；导出 `.xlsx` |
| 备份恢复 | 自有格式 JSON 导入/导出；WebDAV 自动备份；密码经 KeyStore 加密 |

---

## 2. 技术栈与依赖

### 语言与 UI

| 技术 | 版本 | 用途 |
| --- | --- | --- |
| Kotlin | 1.9.24 | 主开发语言 |
| Jetpack Compose | BOM 2024.06.00 | 声明式 UI 框架 |
| Material 3 | (Compose BOM 内置) | Material Design 3 设计系统 |
| kotlinx-coroutines-android | 1.8.1 | 异步协程 |

### 架构组件

| 技术 | 版本 | 用途 |
| --- | --- | --- |
| Lifecycle ViewModel Compose | 2.8.2 | ViewModel + StateFlow |
| Lifecycle Runtime KTX | 2.8.2 | 生命周期感知组件 |
| Navigation Compose | 2.7.7 | Compose 导航 |
| Hilt (Dagger) | 2.51.1 | 依赖注入 |
| Hilt Navigation Compose | 1.2.0 | Hilt 与导航集成 |

### 本地存储

| 技术 | 版本 | 用途 |
| --- | --- | --- |
| Room Runtime | 2.6.1 | SQLite ORM |
| Room KTX | 2.6.1 | Room 协程支持 |
| Room Compiler (KSP) | 2.6.1 | Room 编译时代码生成 |

### 扫码与相机

| 技术 | 版本 | 用途 |
| --- | --- | --- |
| CameraX Core/Camera2/Lifecycle/View | 1.3.4 | 相机 API 抽象层 |
| ZXing Core | 3.5.3 | 二维码解码 |

### 网络与加密

| 技术 | 版本 | 用途 |
| --- | --- | --- |
| OkHttp | 4.12.0 | WebDAV HTTP 客户端 |
| Gson | 2.11.0 | JSON 序列化/反序列化 |
| AndroidX Security Crypto | 1.1.0-alpha06 | EncryptedSharedPreferences 加密凭据 |
| Work Runtime KTX | 2.9.1 | 后台重试任务调度 |

### AGP 与构建

| 技术 | 版本 |
| --- | --- |
| Android Gradle Plugin | 8.4.2 |
| KSP | 1.9.24-1.0.20 |
| JVM Target | 11 |

---

## 3. 项目构建与运行

### 环境要求

- **JDK 17+**
- **Android SDK 34**
- Android Studio Hedgehog 或更新版本（推荐）

### Gradle 命令

```bash
# macOS / Linux
./gradlew assembleDebug          # 调试包
./gradlew assembleRelease        # 正式包

# Windows
gradlew.bat assembleDebug
gradlew.bat assembleRelease
```

### 输出位置

| 构建类型 | 输出路径 | 命名规则 |
| --- | --- | --- |
| Debug | `debug-apks/hwt-debug-<时间戳>.apk` | `hwt-debug-20260401-143000.apk` |
| Release | `release-apks/hwt-v1.0.apk` | `hwt-v<versionName>.apk` |

### 签名配置

Debug 构建使用 Android 默认调试密钥。Release 构建使用本地 `~/.android/debug.keystore`（开发用）。

---

## 4. 整体架构

### 4.1 架构模式

采用 **MVVM + Repository + Hilt** 的经典 Android 分层架构：

- **单向数据流**：UI → ViewModel → Repository → DAO → SQLite
- **响应式**：Room DAO 暴露 `Flow`，ViewModel 转换为 `StateFlow`，UI 层 `collect` 订阅
- **依赖倒置**：ViewModel 依赖 Repository 接口，Repository 依赖 DAO，通过 Hilt 注入
- **线程安全**：所有数据操作在 Dispatchers.IO 执行，UI 更新在主线程

### 4.2 分层图

```
┌─────────────────────────────────────────────────────────────────┐
│                        UI Layer (ui/)                           │
│  Compose Screens · Components · Theme · Navigation              │
└──────────────────────────────┬──────────────────────────────────┘
                               │ StateFlow<UIState>
┌──────────────────────────────▼──────────────────────────────────┐
│                     ViewModel Layer (vm/)                        │
│  AppViewModel · EntryViewModel · HomeworkViewModel · ...        │
└──────────────────────────────┬──────────────────────────────────┘
                               │ suspend / Flow
┌──────────────────────────────▼──────────────────────────────────┐
│                    Repository Layer (data/)                      │
│  HomeworkRepository — 业务编排 · Flow 组合 · 事务管理            │
└──────────────────────────────┬──────────────────────────────────┘
                               │ suspend / Flow
┌──────────────────────────────▼──────────────────────────────────┐
│                       DAO Layer (data/)                          │
│  SettingsDao · ClassDao · StudentDao · AssignmentDao · RecordDao│
└──────────────────────────────┬──────────────────────────────────┘
                               │ SQL
┌──────────────────────────────▼──────────────────────────────────┐
│                    Room Database (SQLite)                        │
│                    hwt.db (5 张表)                               │
└─────────────────────────────────────────────────────────────────┘

横向交叉层:
┌──────────────────────────────────────────────────────────────────┐
│  di/ (Hilt Module) · util/ (工具类) · backup/ (后台备份 Worker)   │
└──────────────────────────────────────────────────────────────────┘
```

### 4.3 数据流示例 — 班级列表

```
SQLite "classes" table
        │
        ▼ Room DAO (classDao.observeAll() → Flow<List<ClassEntity>>)
        │
        ▼ Repository repo.classesFlow
        │
        ▼ ViewModel (AppViewModel.classes: StateFlow<List<ClassEntity>>)
        │
        ▼ Compose UI (collectAsState → state.value)
        │
        ▼ 班级卡片列表渲染
```

---

## 5. 目录结构

```
app/src/main/java/com/hwt/teacher/
├── HomeworkApplication.kt       # Application 入口 (HiltAndroidApp)
├── MainActivity.kt              # Activity 入口 (@AndroidEntryPoint)
│
├── backup/                      # 后台备份层
│   └── BackupUploader.kt        # 上传器 + WorkManager 重试 Worker
│
├── data/                        # 数据层
│   ├── Entities.kt              # Room 实体 (5 张表)
│   ├── Daos.kt                  # DAO 接口 (5 个)
│   ├── AppDatabase.kt           # RoomDatabase 抽象类
│   ├── HomeworkRepository.kt    # 核心业务编排类
│   └── Marks.kt                 # 状态常量 (Completion/Correction/Grade)
│
├── di/                          # Hilt 依赖注入
│   └── AppModule.kt             # 单例 Provider 模块
│
├── ui/                          # UI 层
│   ├── AppRoot.kt               # 根 Composable + 导航图
│   ├── theme/                   # Material 3 主题
│   │   ├── Color.kt
│   │   └── Theme.kt
│   ├── components/              # 通用 Compose 组件
│   │   └── Common.kt            # 顶部栏/卡片/按钮/Toast/对话框等
│   └── *.kt                     # 各功能页面 (11 个 Screen)
│
├── util/                        # 工具类
│   ├── Ids.kt                   # UUID 生成 + 日期工具
│   ├── BackupManager.kt         # JSON 备份格式 (DTO + Gson)
│   ├── PasswordStore.kt         # EncryptedSharedPreferences
│   ├── CryptoManager.kt         # Android KeyStore AES/GCM
│   ├── QrGenerator.kt           # ZXing 二维码生成
│   ├── WebdavClient.kt          # 手写 WebDAV (OkHttp)
│   ├── XlsxUtil.kt              # 手写 OOXML 读写
│   ├── ReportExporter.kt        # 报表组装
│   └── ShareUtil.kt             # FileProvider + Intent 分享
│
└── vm/                          # ViewModel 层 (8 个)
    ├── AppViewModel.kt          # 全局状态 + 班级管理
    ├── WizardViewModel.kt       # Excel 导入向导
    ├── HomeworkViewModel.kt     # 作业列表 + CRUD
    ├── EntryViewModel.kt        # 作业录入 + 批量设置 + 导出
    ├── StudentsViewModel.kt     # 学生名单 + CRUD
    ├── ScanViewModel.kt         # 扫码录入
    ├── QrViewModel.kt           # 二维码打印参数
    ├── ReportViewModel.kt       # 统计报表双维度
    └── SettingsViewModel.kt     # 设置 + WebDAV + 备份
```

---

## 6. 数据层 (data/)

数据层是整个应用的 **单一数据源 (Single Source of Truth)**。所有 UI 状态最终来自这里。

### 6.1 Room 实体

#### SettingsEntity (设置表)
**表名**: `settings` | **主键**: `id` (固定 `"app"`)

| 字段 | 类型 | 默认值 | 说明 |
| --- | --- | --- | --- |
| id | String | `"app"` | 单行配置 |
| currentClassId | String? | `null` | 当前班级 ID |
| onboarded | Boolean | `false` | 是否已完成首次引导 |
| defaultCompletion | String | `"miss"` | 默认完成状态 |
| defaultCorrection | String | `"pending"` | 默认订正状态 |
| qrPerRow | Int | `3` | 二维码每行个数 |
| qrMargin | Int | `8` | 二维码页边距 |
| qrLevel | String | `"M"` | 二维码纠错级别 |
| qrWithNo | Boolean | `true` | 二维码是否带学号 |
| autoBackup | Boolean | `false` | 是否启用自动备份 |
| lastBackupAt | Long? | `null` | 上次成功备份时间戳 |
| webdavEnabled | Boolean | `false` | WebDAV 开关 |
| webdavUrl | String | `""` | WebDAV 地址 |
| webdavUsername | String | `""` | WebDAV 用户名 |
| webdavKeep | Int | `5` | 云端保留份数 |
| webdavTested | String? | `null` | 连接测试结果 |
| webdavLastError | String? | `null` | 上次备份错误 |

#### ClassEntity (班级表)
**表名**: `classes` | **主键**: `id`

| 字段 | 类型 | 默认值 | 说明 |
| --- | --- | --- | --- |
| id | String | — | UUID |
| name | String | — | 班级名称 |
| note | String | `""` | 备注 |
| prefix | String | `""` | 学号前缀 |
| digits | Int | `2` | 学号补零位数 |
| recycle | Boolean | `false` | 是否回收空号 |
| createdAt | Long | `0L` | 创建时间戳 |
| updatedAt | Long | `0L` | 更新时间戳 |

#### StudentEntity (学生表)
**表名**: `students` | **主键**: `id` | **索引**: `classId`

| 字段 | 类型 | 默认值 | 说明 |
| --- | --- | --- | --- |
| id | String | — | UUID |
| classId | String | — | 所属班级 |
| seq | Int | — | 班级内序号 |
| name | String | — | 姓名 |
| note | String | `""` | 备注 |
| createdAt | Long | `0L` | 创建时间戳 |
| updatedAt | Long | `0L` | 更新时间戳 |

#### AssignmentEntity (作业表)
**表名**: `assignments` | **主键**: `id` | **索引**: `classId`

| 字段 | 类型 | 默认值 | 说明 |
| --- | --- | --- | --- |
| id | String | — | UUID |
| classId | String | — | 所属班级 |
| title | String | — | 作业标题 |
| assignedDate | String | — | 布置日期 (yyyy-MM-dd) |
| note | String | `""` | 备注 |
| createdAt | Long | `0L` | 创建时间戳 |
| updatedAt | Long | `0L` | 更新时间戳 |

#### RecordEntity (记录表)
**表名**: `records` | **主键**: `id` | **索引**: `(assignmentId, studentId)` 唯一, `studentId`, `classId`

| 字段 | 类型 | 默认值 | 说明 |
| --- | --- | --- | --- |
| id | String | — | UUID |
| assignmentId | String | — | 作业 ID |
| studentId | String | — | 学生 ID |
| classId | String | — | 班级 ID |
| completion | String | `"miss"` | 完成状态 (Completion) |
| correction | String | `"pending"` | 订正状态 (Correction) |
| grade | String? | `null` | 评级 (Grade) |
| comment | String? | `null` | 备注 |
| updatedAt | Long | `0L` | 更新时间戳 |

### 6.2 DAO 接口

所有 DAO 都使用 `suspend` 函数 + `Flow` 暴露查询结果。

#### SettingsDao
```kotlin
interface SettingsDao {
    fun observe(): Flow<SettingsEntity?>          // 观察设置变化
    suspend fun get(): SettingsEntity?            // 同步获取当前设置
    suspend fun upsert(s: SettingsEntity)         // 插入或更新设置
}
```

#### ClassDao
```kotlin
interface ClassDao {
    fun observeAll(): Flow<List<ClassEntity>>
    fun observeById(id: String): Flow<ClassEntity?>
    suspend fun getById(id: String): ClassEntity?
    suspend fun listAll(): List<ClassEntity>
    suspend fun upsert(c: ClassEntity)
    suspend fun delete(id: String)
    suspend fun deleteAll()
}
```

#### StudentDao
```kotlin
interface StudentDao {
    fun observeByClass(classId: String): Flow<List<StudentEntity>>
    fun observeAll(): Flow<List<StudentEntity>>
    fun observeById(id: String): Flow<StudentEntity?>
    suspend fun listByClass(classId: String): List<StudentEntity>
    suspend fun listAll(): List<StudentEntity>
    suspend fun getById(id: String): StudentEntity?
    suspend fun upsert(s: StudentEntity)
    suspend fun upsertAll(list: List<StudentEntity>)
    suspend fun delete(id: String)
    suspend fun deleteByClass(classId: String)
    suspend fun deleteAll()
    suspend fun countByClass(classId: String): Int
    suspend fun maxSeq(classId: String): Int?
    suspend fun bySeq(classId: String, seq: Int): StudentEntity?
    suspend fun names(classId: String): List<String>
}
```

#### AssignmentDao
```kotlin
interface AssignmentDao {
    fun observeByClass(classId: String): Flow<List<AssignmentEntity>>
    fun observeById(id: String): Flow<AssignmentEntity?>
    suspend fun listByClass(classId: String): List<AssignmentEntity>
    suspend fun listAll(): List<AssignmentEntity>
    suspend fun upsert(a: AssignmentEntity)
    suspend fun upsertAll(list: List<AssignmentEntity>)
    suspend fun delete(id: String)
    suspend fun deleteByClass(classId: String)
    suspend fun deleteAll()
    suspend fun countByClass(classId: String): Int
}
```

#### RecordDao
```kotlin
interface RecordDao {
    fun observeByAssignment(assignmentId: String): Flow<List<RecordEntity>>
    fun observeByClass(classId: String): Flow<List<RecordEntity>>
    fun observeAll(): Flow<List<RecordEntity>>
    suspend fun listByAssignment(assignmentId: String): List<RecordEntity>
    suspend fun listByClass(classId: String): List<RecordEntity>
    suspend fun listAll(): List<RecordEntity>
    suspend fun get(assignmentId: String, studentId: String): RecordEntity?
    suspend fun upsert(r: RecordEntity)
    suspend fun upsertAll(list: List<RecordEntity>)
    suspend fun deleteByStudent(studentId: String)
    suspend fun deleteByAssignment(assignmentId: String)
    suspend fun deleteByClass(classId: String)
    suspend fun deleteAll()
}
```

### 6.3 AppDatabase

```kotlin
@Database(
    entities = [SettingsEntity::class, ClassEntity::class, StudentEntity::class, AssignmentEntity::class, RecordEntity::class],
    version = 1,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun settingsDao(): SettingsDao
    abstract fun classDao(): ClassDao
    abstract fun studentDao(): StudentDao
    abstract fun assignmentDao(): AssignmentDao
    abstract fun recordDao(): RecordDao

    companion object {
        fun build(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, "hwt.db")
                .fallbackToDestructiveMigration()   // 版本变更时重建
                .build()
    }
}
```

数据库文件路径：`/data/data/com.hwt.teacher/databases/hwt.db`

### 6.4 HomeworkRepository

这是应用的 **核心业务编排层**，协调 DAO 调用、Flow 组合、事务管理和通知机制。

#### 依赖注入
```kotlin
class HomeworkRepository(
    private val db: AppDatabase,          // RoomDatabase 引用（用于事务）
    private val passwordStore: PasswordStore  // WebDAV 密码存储
)
```

#### 通知机制
```kotlin
private val _dataChanged = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
val dataChanged: SharedFlow<Unit> = _dataChanged
private fun notifyChanged() { _dataChanged.tryEmit(Unit) }
```
每次写操作后调用 `notifyChanged()`，BackupUploader 监听此 Flow 触发自动备份。

#### 组合 Flow (派生状态)

| 方法 | 返回类型 | 说明 |
| --- | --- | --- |
| `settingsFlow` | `Flow<SettingsEntity>` | 带默认值的设置流 |
| `classesFlow` | `Flow<List<ClassEntity>>` | 所有班级 |
| `classById(id)` | `Flow<ClassEntity?>` | 单个班级 |
| `assignmentById(id)` | `Flow<AssignmentEntity?>` | 单个作业 |
| `classCards()` | `Flow<List<ClassCardView>>` | 班级卡片（含学生/作业计数） |
| `studentsOf(classId)` | `Flow<List<StudentView>>` | 班级学生（含学号码） |
| `entryRows(assignmentId)` | `Flow<List<EntryRowView>>` | 作业录入页行数据 |
| `assignmentRows(classId)` | `Flow<List<AssignmentRowView>>` | 作业列表（含统计） |
| `classSummary(classId)` | `Flow<ClassSummary?>` | 班级汇总（最近5次） |
| `missListFlow(classId)` | `Flow<List<MissEntry>>` | 未完成名单 |
| `personReport(classId, studentId)` | `Flow<PersonReport?>` | 个人报表 |

#### 数据写入方法

**首次引导**
- `completeOnboarding(name, note, prefix, digits, recycle): String` — 事务内创建班级并标记已引导

**班级管理**
- `createClass(name, prefix, digits, recycle): String` — 创建新班级并切换
- `switchClass(classId)` — 切换当前班级
- `renameClass(classId, name)` / `updateClassNote(classId, note)` — 更新班级信息
- `updateClassRule(classId, prefix, digits, recycle)` — 更新学号规则
- `renumberClass(classId): Int` — 一键重排学号
- `deleteClass(classId)` — 级联删除（records → students → assignments → class）

**学生管理**
- `addStudent(classId, name): String` — 自动分配序号
- `importStudents(classId, items): Int` — 批量导入
- `updateStudentName(studentId, name)` / `updateStudentNote(studentId, note)`
- `updateStudentSeq(studentId, seq): String?` — 返回错误信息
- `deleteStudent(studentId)` — 级联删除 records

**作业管理**
- `createAssignment(classId, title): String`
- `updateAssignment(assignmentId, title?, assignedDate?)`
- `deleteAssignment(assignmentId)` — 级联删除 records

**记录管理**
- `writeRecord(assignmentId, studentId, patch: Map<String, String>)` — 单条写入
- `bulkApply(assignmentId, classId, patch)` — 批量设置

**设置管理**
- `updateDefaults(completion, correction)` / `updateQrParams(...)`
- `updateAutoBackup(on)` / `saveWebdavConfig(enabled, url, username, password)`
- `markBackupUploaded()` / `setBackupError(err)`

**备份**
- `exportBackup(): String` — 返回 JSON
- `importBackup(json): Boolean` — 事务内全量替换

**扫码解析**
```kotlin
sealed class ScanResolution {
    object NotOurs : ScanResolution()     // 不是 HWT 二维码
    object WrongClass : ScanResolution()   // 非本班
    object NotFound : ScanResolution()     // 未找到学生
    data class Student(val studentId: String, val name: String) : ScanResolution()
}
fun resolveScan(assignmentId: String, raw: String): ScanResolution
```

#### 辅助方法
- `codeOf(cls, seq): String` — 根据班级规则生成学号（如 "001"、"C015"）
- `nextSeq(recycle, used): Int` — 计算下一个可用序号（支持回收空号）
- `computeStats(students, assignmentId, map, settings): AssignmentStats` — 统计计算

#### 事务使用
涉及多表操作时使用 `db.withTransaction { ... }`：
- `completeOnboarding` — 新建班级 + 更新设置
- `createClass` — 新建班级 + 切换当前
- `deleteClass` — 删除 records + students + assignments + class
- `deleteStudent` — 删除 records + student
- `deleteAssignment` — 删除 records + assignment
- `importBackup` — 全量替换所有表

### 6.5 Marks 常量对象

完成状态、订正状态、评级三组合一的常量体系。

#### Completion (完成状态)

| 常量 | 值 | 中文标签 | 标记符号 | counted |
| --- | --- | --- | --- | --- |
| MISS | `"miss"` | 未完成 | ✗ | — |
| DONE | `"done"` | 已完成 | ✓ | ✓ |
| PARTIAL | `"partial"` | 部分完成 | 半 | ✓ |

**循环切换**：MISS → DONE → PARTIAL → MISS ...

#### Correction (订正状态)

| 常量 | 值 | 中文标签 | 标记符号 |
| --- | --- | --- | --- |
| PENDING | `"pending"` | 讲解后订正 | 待 |
| FIXED | `"fixed"` | 订正完成 | ✓ |

#### Grade (评级)

| 常量 | 值 | 中文标签 | 标记符号 |
| --- | --- | --- | --- |
| NONE | `""` | 未评 | — |
| — | `"A"` | A | A |
| — | `"B"` | B | B |
| — | `"C"` | C | C |

#### Marks (分组常量)

```kotlin
object Marks {
    const val GROUP_COMPLETION = "completion"
    const val GROUP_CORRECTION = "correction"
    const val GROUP_GRADE = "grade"
    fun groupLabel(key: String): String
}
```

---

## 7. 依赖注入层 (di/)

使用 Hilt 框架。`AppModule.kt` 提供三个单例对象。

```kotlin
@Module
@InstallIn(SingletonComponent::class)
object AppModule {
    @Provides @Singleton
    fun provideDatabase(@ApplicationContext context: Context): AppDatabase

    @Provides @Singleton
    fun providePasswordStore(@ApplicationContext context: Context): PasswordStore

    @Provides @Singleton
    fun provideRepository(db: AppDatabase, passwordStore: PasswordStore): HomeworkRepository
}
```

### 注入点

| 组件 | 注解 | 注入内容 |
| --- | --- | --- |
| `MainActivity` | `@AndroidEntryPoint` | — |
| `HomeworkApplication` | `@HiltAndroidApp` | `BackupUploader` |
| 所有 ViewModel | `@HiltViewModel` | `HomeworkRepository` + 其他依赖 |
| `BackupUploader` | `@Inject constructor` | `HomeworkRepository` + `Context` |

### 组件层级

```
SingletonComponent
  └── ActivityRetainedComponent (ViewModel 作用域)
        └── ViewModel (AppViewModel, EntryViewModel, ...)
```

---

## 8. ViewModel 层 (vm/)

所有 ViewModel 使用 `@HiltViewModel` 注解，通过 `hiltViewModel()` 在 Composable 中获取。

### AppViewModel

**页面**: 班级列表页 / 首次引导页 / 设置页（全局）

**状态**:
```kotlin
val settings: StateFlow<SettingsEntity>       // Eagerly 共享
val classes: StateFlow<List<ClassEntity>>
val classCards: StateFlow<List<ClassCardView>> // WhileSubscribed(5000)
val currentClass: StateFlow<ClassEntity?>
```

**方法**:
| 方法 | 说明 |
| --- | --- |
| `switchClass(id)` | 切换当前班级 |
| `completeOnboarding(...)` | 完成首次引导 |
| `createClass(...)` / `deleteClass(id)` | 班级 CRUD |
| `renameClass` / `updateClassNote` / `updateClassRule` | 班级信息更新 |
| `renumberClass(id)` | 一键重排学号 |

### WizardViewModel

**页面**: Excel 导入向导页 (WizardScreen)

**状态**: 三步骤向导
```kotlin
data class WizardState(
    val step: Int = 1,          // 1=文件选择 2=列映射 3=预览确认
    val fileName: String?,
    val cols: List<WizardCol>,  // Excel 列信息
    val rows: List<Pair<String, String>>, // 解析出的姓名-备注对
    val nameIdx: Int,            // 姓名列索引
    val noteIdx: Int,            // 备注列索引
    val preview: List<WizardRow> // 预览行（含重复/已存在标记）
)
```

**自动列名识别关键词**:
- 姓名列: `"学生姓名"`, `"姓名"`, `"名字"`, `"学生"`, `"name"`, `"student"`, `"studentname"`, `"fullname"`
- 备注列: `"备注"`, `"说明"`, `"注释"`, `"note"`, `"remark"`, `"comment"`

### EntryViewModel

**页面**: 作业录入页 (EntryScreen)

**构造参数**: `SavedStateHandle["assignmentId"]`

**状态**:
```kotlin
val assignment: StateFlow<AssignmentEntity?>
val rows: StateFlow<List<EntryRowView>>       // 全班学生的录入行
val stats: StateFlow<EntryStats>              // 实时统计 (rate, pending, miss, total)
val bulkPick: StateFlow<Map<String, String?>> // 批量设置选择
val bulkSummary: StateFlow<String>            // 批量设置摘要文本
```

**核心方法**:

| 方法 | 说明 |
| --- | --- |
| `cycleMark(studentId, group)` | 单击循环切换状态 |
| `setMark(studentId, group, value)` | 长按直选状态 |
| `toggleBulkPick(group, value)` | 选择批量设置项 |
| `clearBulkPick()` | 清空批量选择 |
| `applyBulk(classId)` | 一键批量应用 |
| `buildAssignmentReport()` | 组装单次作业报表 xlsx 字节 |
| `currentMark(studentId, group)` | 查询当前状态值 |

**循环提示机制**: 每单击3次自动提示"长按可直选"。

### HomeworkViewModel

**页面**: 作业列表页 (HomeworkScreen)

**状态**:
```kotlin
val rows: StateFlow<List<AssignmentRowView>> // 作业列表（含统计）
val ready: StateFlow<Boolean>                // 数据就绪标记
```

**方法**:
| 方法 | 说明 |
| --- | --- |
| `createAssignment(classId, title, onCreated)` | 新建作业并回调 ID |
| `updateAssignment(id, title?, date?)` | 更新作业 |
| `deleteAssignment(id)` | 删除作业 |

### StudentsViewModel

**页面**: 学生名单页 (StudentsScreen)

**构造参数**: `SavedStateHandle["classId"]`

**状态**:
```kotlin
val classEntity: StateFlow<ClassEntity?>
val students: StateFlow<List<StudentView>>  // 含学号码
val ready: StateFlow<Boolean>
```

**方法**:
| 方法 | 说明 |
| --- | --- |
| `addStudent(name)` | 添加学生 |
| `updateStudentName(id, name)` / `updateStudentNote(id, note)` | 更新信息 |
| `deleteStudent(id)` | 删除学生 |
| `updateStudentSeq(id, seq): String?` | 更新序号（返回错误） |

### ScanViewModel

**页面**: 扫码录入页 (ScanScreen)

**构造参数**: `SavedStateHandle["assignmentId"]`

**状态**:
```kotlin
val scanPick: StateFlow<Map<String, String?>>   // 默认: completion=DONE
val scanSummary: StateFlow<String>               // 预设状态摘要
val lastMessage: StateFlow<String?>              // 操作反馈消息
```

**扫码去重机制**: 相同内容 1.5 秒内忽略，避免相机重复识别。

**方法**:
| 方法 | 说明 |
| --- | --- |
| `toggleScanPick(group, value)` | 设置扫码预设状态 |
| `onScan(raw)` | 处理扫码原始内容 |

### QrViewModel

**页面**: 二维码打印页 (QrPrintScreen)

**状态**:
```kotlin
val settings: StateFlow<SettingsEntity>
val currentClass: StateFlow<ClassEntity?>
val students: StateFlow<List<StudentView>>  // 含学号码
```

**方法**: `updateParams(perRow, margin, level, withNo)` / `switchClass(id)`

### ReportViewModel

**页面**: 统计报表页 (ReportScreen)

**状态**:
```kotlin
val assignments: StateFlow<List<AssignmentRowView>>
val students: StateFlow<List<StudentView>>
val selectedAssignment: StateFlow<AssignmentRowView?>   // 当前选中作业
val selectedStudent: StateFlow<StudentView?>            // 当前选中学生
val personReport: StateFlow<PersonReport?>               // 个人报表
val assignmentEntries: StateFlow<List<EntryRowView>?>   // 作业详情
```

**双维度切换**:
1. 单次作业维度 — 所有学生在该作业的完成情况
2. 个人维度 — 该学生所有作业的完成情况

### SettingsViewModel

**页面**: 设置页 + WebDAV 配置页 + 备份页

**方法**:
| 方法 | 说明 |
| --- | --- |
| `updateDefaults(completion, correction)` | 更新默认状态 |
| `updateQrParams(perRow, margin, level, withNo)` | 更新打印参数 |
| `updateAutoBackup(on)` | 开关自动备份 |
| `testConnection(url, username, password)` | 测试 WebDAV 连接 |
| `saveWebdav(enabled, url, username, password)` | 保存 WebDAV 配置 |
| `toggleWebdav(enabled)` | 开关 WebDAV |
| `uploadNow()` | 立即上传备份 |
| `listCloud(onDone)` | 列出云端备份文件 |
| `restoreFromCloud(name)` | 从云端恢复 |
| `exportBackup()` | 导出本地备份 |
| `buildBackupJson()` | 组装备份 JSON |
| `importBackup(json)` | 导入备份 JSON |

---

## 9. 工具层 (util/)

### Ids + DateUtil (Ids.kt)

```kotlin
object Ids {
    fun new(): String = UUID.randomUUID().toString()
}

object DateUtil {
    fun today(): String              // "yyyy-MM-dd"
    fun monthDay(dateStr): String    // "MM月dd日"
    fun monthDaySlash(dateStr): String // "MM/dd"
    fun nowStamp(): String           // "MM-dd HH:mm"
    fun stamp(epoch): String         // 时间戳格式化
    fun backupName(): String         // "hwt-backup-yyyyMMdd-HHmm.json"
    fun toIso(epoch): String?        // epoch → ISO 8601
    fun fromIso(iso): Long?          // ISO 8601 → epoch
}
```

### BackupManager (BackupManager.kt)

自有备份格式 `hwt-backup v1`，将 Entity 映射为 DTO（时间戳统一 ISO 8601 字符串）。

```kotlin
data class BackupFile(
    val format: String = "hwt-backup",
    val version: Int = 1,
    val exportedAt: String?,
    val data: BackupData?
)

data class BackupData(
    val settings: List<SettingsDto>,
    val classes: List<ClassDto>,
    val students: List<StudentDto>,
    val assignments: List<AssignmentDto>,
    val records: List<RecordDto>
)
```

| 方法 | 说明 |
| --- | --- |
| `toJson(settings, classes, students, assignments, records): String` | 序列化 |
| `parse(json): BackupFile?` | 校验 + 解析（格式不符返回 null） |
| `toSettings(dto)` / `toClass(dto)` / `toStudent(dto)` / `toAssignment(dto)` / `toRecord(dto)` | DTO → Entity |

### PasswordStore (PasswordStore.kt)

使用 `EncryptedSharedPreferences` 持久化 WebDAV 密码。

```kotlin
class PasswordStore(context: Context) {
    fun get(): String   // 读取
    fun set(value)      // 写入
    fun clear()         // 删除
}
```

底层加密：`AES256_GCM` 值加密 + `AES256_SIV` 键加密，MasterKey 由 Android KeyStore 生成。

### CryptoManager (CryptoManager.kt)

备用方案：直接操作 `AndroidKeyStore` 使用 `AES/GCM/NoPadding`。

```kotlin
class CryptoManager(context: Context) {
    fun encrypt(plain: String): String   // IV (12字节) + 密文 → Base64
    fun decrypt(encrypted: String): String
}
```

### QrGenerator + QrCodec (QrGenerator.kt)

#### QrGenerator — 二维码位图生成
```kotlin
object QrGenerator {
    fun generate(content: String, sizePx: Int, level: String = "M"): Bitmap
}
```
纠错级别: `L` (7%), `M` (15%), `Q` (25%), `H` (30%)

#### QrCodec — 二维码内容协议

```
格式: HWT|classId|studentId|code|name   (5段, 新版)
      HWT|classId|code|name             (4段, 兼容旧版)
```

```kotlin
object QrCodec {
    fun encode(classId, studentId, code, name): String  // 生成内容
    data class Parsed(val classId, val studentId?, val code, val name)
    fun parse(raw): Parsed?   // null = 非 HWT 二维码
}
```

### WebdavClient (WebdavClient.kt)

手写 WebDAV 客户端，仅实现需要的 5 个方法。

```kotlin
class WebdavClient(baseUrlRaw, username, password) {
    suspend fun testConnection(): String     // "ok" 或 "fail:原因"
    suspend fun ensureDir()                  // MKCOL
    suspend fun upload(name, bytes)           // PUT
    suspend fun download(name): ByteArray?    // GET
    suspend fun delete(name)                 // DELETE
    suspend fun list(): List<CloudFile>      // PROPFIND depth=1
}
```

| HTTP 方法 | 用途 |
| --- | --- |
| `PROPFIND` (depth=0) | 测试连接 |
| `MKCOL` | 创建目录（幂等） |
| `PUT` | 上传文件 |
| `GET` | 下载文件 |
| `DELETE` | 删除文件 |
| `PROPFIND` (depth=1) | 列出目录 |

**错误处理**:
- 401/403 → 账号密码错误（坚果云需应用密码）
- 404 → 目录不存在
- 405 → 非 WebDAV 地址

### XlsxUtil (XlsxUtil.kt)

手写 OOXML XLSX 读写，**避免 Apache POI 的体积问题**。

#### 读取
```kotlin
object XlsxUtil {
    fun readFirstSheet(input: InputStream): List<List<String>>
}
```
支持 `sharedStrings.xml`、`inlineStr`、数值、布尔单元格类型。

#### 写入

| 方法 | 说明 |
| --- | --- |
| `write(out, sheetName, columns, rows, widths, titles, centerFrom)` | 通用报表（冻结首行 + 筛选） |
| `writeForm(out, sheetName, title, columns, rows, numericCols)` | 登记表模板（合并标题 + 六列等宽 + 细黑框） |

#### 内置样式

| 样式 ID | 字体 | 说明 |
| --- | --- | --- |
| S_TITLE (1) | 等线 14 加粗 | 大标题 |
| S_HEADER (3) | 等线 11 加粗 | 紫底白字表头 |
| S_CELL (4) / S_CELL_CENTER (5) | 等线 11 | 数据单元格 |
| S_FORM_TITLE (6) | 微软雅黑 16 加粗 | 登记表标题 |
| S_FORM_CELL (7) | 华文中宋 14 | 登记表单元格 |

#### 列宽计算
```kotlin
fun displayWidth(s: String): Int  // 中文算 2 字符
```

### ReportExporter (ReportExporter.kt)

两种报表模板：

| 方法 | 版式 | 输出 |
| --- | --- | --- |
| `assignmentReport(cls, row, entries)` | 登记表模板（华文中宋） | `作业-<标题>.xlsx` |
| `personReport(className, person)` | 通用模板（等线） | 个人报表 xlsx |

登记表列：`序号 | 姓名 | 完成情况 | 评级 | 订正情况 | 备注`

### ShareUtil (ShareUtil.kt)

```kotlin
object ShareUtil {
    fun shareXlsx(context, fileName, bytes): String?  // null=成功
}
```

流程:
1. 写入 `context.cacheDir/exports/`
2. 清理旧文件
3. 通过 `FileProvider.getUriForFile` 获取 content:// URI
4. `Intent.ACTION_SEND` → 系统分享面板

---

## 10. 备份层 (backup/)

### BackupUploader (BackupUploader.kt)

自动备份 + 手动上传 + 云端管理的统一入口。

#### 自动备份策略

```
┌─ 数据变更 ──────┐
│                  ▼
│   取消上一个 pendingJob
│   重新计时 30s (DEBOUNCE_MS)
│                  ▼
│   防抖触发 ──→ 距上次成功 < 5min?
│                  ▼ 是
│   顺延到 5min 后
│                  ▼
│   执行 autoUpload()
│                  ▼
│   失败 ──→ scheduleRetry() [WorkManager 指数退避]
│   成功 ──→ markBackupUploaded()
```

| 常量 | 值 | 说明 |
| --- | --- | --- |
| `DEBOUNCE_MS` | 30_000L | 停止操作后延迟 |
| `MIN_INTERVAL_MS` | 5 * 60_000L | 两次自动上传最小间隔 |

#### 公开 API

| 方法 | 返回 | 说明 |
| --- | --- | --- |
| `startAutoBackupLoop()` | — | 监听 `repository.dataChanged` |
| `uploadNow(notifyError)` | `String?` | 立即上传（null=成功） |
| `testConnection()` | `String?` | 测试 WebDAV |
| `listCloud()` | `List<CloudFile>` | 列出云端 `.json` 文件 |
| `restoreFromCloud(name)` | `String?` | 下载并导入 |

#### 错误分类

| 异常类型 | 提示 |
| --- | --- |
| `NetworkOnMainThreadException` | 内部错误 |
| `UnknownHostException` | 无法解析域名 |
| `SocketTimeoutException` | 连接超时 |
| `ConnectException` | 无法连接 |
| `SSLException` | HTTPS 握手失败 |
| `IllegalArgumentException` | 地址格式不正确 |

### BackupRetryWorker

`WorkManager.CoroutineWorker`，指数退避重试（初始 10s）。静默执行，不产生通知。

```kotlin
// 调度
OneTimeWorkRequestBuilder<BackupRetryWorker>()
    .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 10, TimeUnit.SECONDS)
    .build()
// enqueueUniqueWork("hwt-backup-retry", REPLACE, request)
```

---

## 11. UI 层 (ui/)

### AppRoot.kt — 导航图

```kotlin
NavHost(startDestination = "main") {
    composable("main")          { MainTabs() }          // 底部4标签主页
    composable("entry/{id}")    { EntryScreen() }       // 作业录入
    composable("students/{id}") { StudentsScreen() }    // 学生名单
    composable("scan/{id}")     { ScanScreen() }        // 扫码
    composable("qr")            { QrPrintScreen() }     // 二维码打印
    composable("webdav")        { WebdavScreen() }      // WebDAV 配置
    composable("backup")        { BackupScreen() }      // 备份管理
    composable("wizard")        { WizardScreen() }      // Excel 导入
}
```

### 底部 4 标签

| key | 页面 | 图标 |
| --- | --- | --- |
| `class` | ClassStudentsScreen | Groups |
| `homework` | HomeworkScreen | Assignment |
| `report` | ReportScreen | BarChart |
| `settings` | SettingsScreen | Settings |

### 组件库 (Common.kt)

#### 布局常量 `LayoutSpacing`
```kotlin
object LayoutSpacing {
    val Screen = 16.dp
    val SectionTop = 16.dp
    val SectionBottom = 8.dp
    val CardGap = 8.dp
    val CardRowHeight = 72
    val ButtonGap = 12.dp
    val FabMargin = 16.dp
    val FabListBottom = 88.dp
}
```

#### 常用 Composable

| Composable | 用途 |
| --- | --- |
| `AppTopBar(title, onBack, leadingIcon, actions)` | 顶部栏（返回 + 标题 + 右侧操作） |
| `ClassSelector(name, onClick)` | 班级选择器下拉框 |
| `HwtTabRow(tabs, selected, onSelect)` | 顶部页签行（选中下划线） |
| `SectionTitle(text)` / `GroupTitle(text)` | 分组标题 |
| `ListItemRow(avatar, title, sub, trailing, onClick, onLongClick)` | 列表项（长按支持） |
| `Avatar(text, size)` | 圆形头像（自动填色） |
| `HwtCard(content)` | 圆角卡片（可选动画） |
| `MarkBox(text, color)` / `MarkChip(kind, value, onClick, onLongClick)` | 状态标（循环/长按） |
| `StatusChip(text, selected, onClick)` | 状态选择芯片 |
| `MarkGroupPanel(label, options, selected, onToggle)` | 状态组面板（3 组：完成/订正/评级） |
| `StatCard(value, label)` | 统计数字卡片 |
| `EmptyState(icon, title, sub)` | 空态占位 |
| `Banner(icon, text, tone)` | 提示横幅（Info/Ok/Err） |
| `NavRow(icon, title, sub, onClick)` | 设置列表导航项 |
| `HwtButton(text, onClick, filled, tall)` | 圆角按钮 |
| `HwtFab(icon, text?, onClick)` | 浮动按钮（图标/文字） |
| `BottomNavBar(items, selected, onSelect)` | 底部导航栏 |
| `HwtTextField(value, onValueChange, placeholder, numeric)` | 输入框 |
| `HwtSwitch(checked, onCheckedChange)` | 自定义开关 |
| `ToastBus.show(msg)` / `ToastHost()` | 全局 Toast（1.8s 自动消失） |
| `HwtDialogHost(config, onDismiss)` | 统一对话框 |

#### ToastBus — 全局消息通道
```kotlin
object ToastBus {
    private val _msg = MutableStateFlow<String?>(null)
    val msg: StateFlow<String?>
    fun show(m: String)
    fun clear()
}
```
ViewModel 中调用 `ToastBus.show("已导入 10 人")`，UI 层 `ToastHost()` 自动显示。

#### collectAsStateCompat — StateFlow 扩展
```kotlin
@Composable
fun <T> StateFlow<T>.collectAsStateCompat(): State<T>
```
兼容旧版本 Compose 的 StateFlow 收集方式。

---

## 12. 应用入口

### HomeworkApplication.kt

```kotlin
@HiltAndroidApp
class HomeworkApplication : Application() {
    @Inject lateinit var uploader: BackupUploader

    override fun onCreate() {
        super.onCreate()
        uploader.startAutoBackupLoop()    // 应用启动时开启自动备份监听
    }
}
```

### MainActivity.kt

```kotlin
@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()                  // 全屏沉浸式
        setContent {
            HomeworkTheme {
                Surface { AppRoot() }       // 根 Composable
            }
        }
    }
}
```

### 启动流程

```
Application.onCreate()
  → Hilt 依赖注入
  → uploader.startAutoBackupLoop()    // 协程监听 dataChanged Flow

Activity.onCreate()
  → Compose 渲染 AppRoot()
  → AppViewModel.ensureSettings()      // init 中首次查询
  → settings.onboarded == false?
      → OnboardingScreen               // 首次引导
      → MainNav → MainTabs             // 4 标签主页
```

---

## 13. 依赖关系图

### 静态依赖

```
BackupUploader ──→ HomeworkRepository ──→ PasswordStore
        │                      │
        │                      ├──→ AppDatabase ──→ 5 DAOs
        │                      │
        └──→ webdavClient.kt (直接实例化)

所有 ViewModel ──→ HomeworkRepository

UI Screens ──→ ViewModels (通过 hiltViewModel())

WizardViewModel ──→ XlsxUtil
EntryViewModel ──→ ReportExporter
ScanViewModel ──→ HomeworkRepository (扫码解析)

SettingsViewModel ──→ BackupUploader

AppModule ──→ AppDatabase, PasswordStore, HomeworkRepository
```

### 运行时对象关系

```
SingletonComponent
├── AppDatabase (单例)
│   ├── SettingsDao
│   ├── ClassDao
│   ├── StudentDao
│   ├── AssignmentDao
│   └── RecordDao
├── PasswordStore (单例)
├── HomeworkRepository (单例)
│   └── dataChanged SharedFlow
└── BackupUploader (单例, @Inject constructor)
    └── 收集 repository.dataChanged

ViewModel (每次导航创建)
├── AppViewModel       ──→ repo
├── WizardViewModel    ──→ repo
├── HomeworkViewModel  ──→ repo
├── EntryViewModel     ──→ repo + SavedStateHandle
├── StudentsViewModel  ──→ repo + SavedStateHandle
├── ScanViewModel      ──→ repo + SavedStateHandle
├── QrViewModel        ──→ repo
├── ReportViewModel    ──→ repo
└── SettingsViewModel  ──→ repo + uploader
```

---

## 14. 核心业务流程

### 14.1 首次引导流程

```
AppRoot 检测 settings.onboarded == false
  │
  ▼ OnboardingScreen 填写班级信息
  │
  ▼ AppViewModel.completeOnboarding()
  │
  ▼ HomeworkRepository.completeOnboarding()
  │
  ▼ db.withTransaction {
  │     classDao.upsert(newClass)
  │     settingsDao.upsert(onboarded=true, currentClassId=newClass.id)
  │   }
  │
  ▼ notifyChanged()
  │
  ▼ AppRoot 检测到 onboarded == true
  │
  ▼ MainNav → MainTabs
```

### 14.2 Excel 导入流程

```
WizardScreen
  │ Step 1: 选择 xlsx 文件 (SAF + ActivityResultContracts.OpenDocument)
  ▼ WizardViewModel.loadSheet()
  │
  │   XlsxUtil.readFirstSheet(input) → List<List<String>>
  │   自动识别: NAME_KEYS / NOTE_KEYS 关键词匹配
  │   cols: List<WizardCol(name, samples, role))
  │
  │ Step 2: 用户确认/调整列映射
  ▼ WizardViewModel.next()
  │
  ▼ WizardViewModel.buildPreview()
  │   对比现有学生名单 + 内部重复检查
  │   preview: List<WizardRow(name, note, reason="dup"/"exist"/"empty"/""))
  │
  │ Step 3: 预览确认
  ▼ WizardViewModel.commit()
  │   ok = preview.filter { reason.isEmpty() }
  │   repo.importStudents(classId, ok.map { name to note })
  │     → 自动分配序号 (nextSeq)
  │     → studentDao.upsertAll()
  │     → notifyChanged()
```

### 14.3 扫码录入流程

```
ScanScreen (CameraX PreviewView + MLKit 或手动 ZXing 解析)
  │
  ▼ ScanViewModel.onScan(raw)
  │
  │   1. 去重: raw == lastRaw && now - lastAt < 1500ms → 忽略
  │   2. repo.resolveScan(assignmentId, raw)
  │
  │     QrCodec.parse(raw) → Parsed(classId, studentId?, code, name)
  │       ├─ null → ScanResolution.NotOurs
  │       ├─ parsed.classId != assignment.classId → WrongClass
  │       ├─ 通过 studentId 或 code+seq 查找
  │       │   └─ null → NotFound
  │       └─ 找到 → Student(studentId, name)
  │
  ▼ 写入 repo.writeRecord(assignmentId, studentId, scanPick)
  │
  ▼ lastMessage.value = "已记录：张三 · 已完成"
  │
  ▼ notifyChanged() → 自动备份防抖计时开始
```

### 14.4 WebDAV 自动备份流程

```
[任意数据写操作]
  │
  ▼ repository.notifyChanged() → _dataChanged.tryEmit(Unit)
  │
  ▼ BackupUploader.startAutoBackupLoop() 收集 dataChanged
  │
  ▼ pendingJob?.cancel()
  │   pendingJob = scope.launch { delay(30_000); autoUpload() }
  │
  ▼ autoUpload() (防抖触发)
  │
  │   if (!settings.autoBackup || !settings.webdavEnabled) return
  │   if (now - lastBackupAt < 5min) delay(剩余时间)
  │
  ▼ uploadNow(notifyError=true)
  │
  │   1. synchronized(lock) { uploading = true }
  │   2. WebdavClient(settings.url, user, password)
  │   3. repo.exportBackup() → BackupManager.toJson()
  │   4. client.upload(DateUtil.backupName(), json.bytes)
  │   5. repo.markBackupUploaded()
  │
  │   catch Exception → describe → repo.setBackupError(msg)
  │                      scheduleRetry() → WorkManager 指数退避
  │
  ▼ 成功: 记录时间戳, 错误: 设置 lastError + 排队重试
```

---

## 15. 数据库 Schema

```sql
-- Settings (单行配置)
CREATE TABLE settings (
    id TEXT PRIMARY KEY,
    currentClassId TEXT,
    onboarded INTEGER NOT NULL,
    defaultCompletion TEXT NOT NULL,
    defaultCorrection TEXT NOT NULL,
    qrPerRow INTEGER NOT NULL,
    qrMargin INTEGER NOT NULL,
    qrLevel TEXT NOT NULL,
    qrWithNo INTEGER NOT NULL,
    autoBackup INTEGER NOT NULL,
    lastBackupAt INTEGER,
    webdavEnabled INTEGER NOT NULL,
    webdavUrl TEXT NOT NULL,
    webdavUsername TEXT NOT NULL,
    webdavKeep INTEGER NOT NULL,
    webdavTested TEXT,
    webdavLastError TEXT
);

-- Classes
CREATE TABLE classes (
    id TEXT PRIMARY KEY,
    name TEXT NOT NULL,
    note TEXT NOT NULL,
    prefix TEXT NOT NULL,
    digits INTEGER NOT NULL,
    recycle INTEGER NOT NULL,
    createdAt INTEGER NOT NULL,
    updatedAt INTEGER NOT NULL
);

-- Students
CREATE TABLE students (
    id TEXT PRIMARY KEY,
    classId TEXT NOT NULL,
    seq INTEGER NOT NULL,
    name TEXT NOT NULL,
    note TEXT NOT NULL,
    createdAt INTEGER NOT NULL,
    updatedAt INTEGER NOT NULL,
    INDEX (classId)
);

-- Assignments
CREATE TABLE assignments (
    id TEXT PRIMARY KEY,
    classId TEXT NOT NULL,
    title TEXT NOT NULL,
    assignedDate TEXT NOT NULL,
    note TEXT NOT NULL,
    createdAt INTEGER NOT NULL,
    updatedAt INTEGER NOT NULL,
    INDEX (classId)
);

-- Records
CREATE TABLE records (
    id TEXT PRIMARY KEY,
    assignmentId TEXT NOT NULL,
    studentId TEXT NOT NULL,
    classId TEXT NOT NULL,
    completion TEXT NOT NULL,
    correction TEXT NOT NULL,
    grade TEXT,
    comment TEXT,
    updatedAt INTEGER NOT NULL,
    UNIQUE(assignmentId, studentId),
    INDEX (studentId),
    INDEX (classId)
);
```

---

## 16. 权限声明

| 权限 | 位置 | 用途 |
| --- | --- | --- |
| `android.permission.CAMERA` | 扫码页运行时申请 | 扫码录入 |
| `android.permission.INTERNET` | 仅用于 WebDAV 备份 | OkHttp |
| — | — | 不申请存储权限（通过 SAF + FileProvider） |
| — | — | 不申请定位、通讯录、通知等无关权限 |

### FileProvider 配置

```xml
<!-- res/xml/file_paths.xml -->
<paths>
    <cache-path name="exports" path="exports/" />
    <files-path name="backups" path="backups/" />
</paths>
```

---

*文档由代码分析自动生成，最后更新：2026-11-04*
