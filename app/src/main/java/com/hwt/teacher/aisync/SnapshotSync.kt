package com.hwt.teacher.aisync

import android.content.Context
import androidx.work.*
import com.google.gson.Gson
import com.hwt.teacher.HomeworkApplication
import com.hwt.teacher.backup.BackupUploader
import com.hwt.teacher.data.AppDatabase
import com.hwt.teacher.data.HomeworkRepository
import com.hwt.teacher.data.SettingsEntity
import com.hwt.teacher.snapshot.DavError
import com.hwt.teacher.snapshot.DavStore
import com.hwt.teacher.snapshot.publish
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.UUID
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

// 授权仅存本机，不随完整备份导出。绑定原地址、账号，恢复或换账号后不能自动向新位置发布。
data class SyncState(
    val enabled: Boolean = false, val ids: Set<String> = emptySet(), val anonymous: Boolean = true,
    val url: String = "", val username: String = "", val salt: String = UUID.randomUUID().toString(),
    val last: Long? = null, val revision: Long = 0, val pending: Boolean = false,
    val reset: Boolean = false, val error: String? = null
) {
    fun matches(s: SettingsEntity) = s.webdavEnabled && url == s.webdavUrl && username == s.webdavUsername
}

@Singleton
class SnapshotSync @Inject constructor(
    @ApplicationContext private val context: Context,
    private val db: AppDatabase,
    private val repo: HomeworkRepository
) {
    private val gson = Gson()
    private val prefs = context.getSharedPreferences("mcp-sync", Context.MODE_PRIVATE)
    private val current = MutableStateFlow(prefs.getString("state", null)?.let {
        gson.fromJson(it, SyncState::class.java)
    } ?: SyncState())
    val state = current.asStateFlow()
    val busy = MutableStateFlow(false)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Mutex()

    private fun save(value: SyncState) {
        check(prefs.edit().putString("state", gson.toJson(value)).commit())
        current.value = value
    }

    fun start() {
        scope.launch {
            lock.withLock { if (current.value.pending) schedule(current.value.reset, ExistingWorkPolicy.KEEP) }
            repo.dataChanged.collect {
                lock.withLock {
                    val s = current.value
                    if (s.enabled) {
                        if (!s.pending) save(s.copy(pending = true))
                        if (!s.reset) schedule(false)
                    }
                }
            }
        }
    }

    fun configure(enabled: Boolean, ids: Set<String>, anonymous: Boolean, settings: SettingsEntity) {
        if (enabled && (ids.isEmpty() || !settings.webdavEnabled)) return
        scope.launch {
            lock.withLock {
                val s = current.value
                if (enabled && (s.enabled || s.pending) && !s.matches(settings)) return@withLock
                save(s.copy(enabled = enabled, ids = if (enabled) ids else emptySet(), anonymous = anonymous,
                    url = if (enabled) settings.webdavUrl else s.url,
                    username = if (enabled) settings.webdavUsername else s.username,
                    last = null, error = null, pending = true, reset = true))
                schedule(true)
            }
        }
    }

    fun retry() {
        scope.launch {
            lock.withLock {
                val s = current.value
                if (s.enabled || s.pending) {
                    save(s.copy(pending = true, error = null))
                    schedule(true)
                }
            }
        }
    }

    // 旧地址不可达时必须明确确认，不能把旧清理任务发往新账号。
    fun forgetDisabled() {
        scope.launch { lock.withLock { if (!current.value.enabled) save(SyncState()) } }
    }

    private fun schedule(now: Boolean, policy: ExistingWorkPolicy = ExistingWorkPolicy.REPLACE) {
        val since = (System.currentTimeMillis() - (current.value.last ?: 0L)).coerceAtLeast(0L)
        val delay = if (now) 0L else maxOf(BackupUploader.DEBOUNCE_MS, BackupUploader.MIN_INTERVAL_MS - since)
        val job = OneTimeWorkRequestBuilder<SnapshotWorker>()
            .setInitialDelay(delay, TimeUnit.MILLISECONDS)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(if (now) "mcp-now" else "mcp-auto",
            policy, job)
    }

    suspend fun upload(): Boolean = withContext(Dispatchers.IO) {
        lock.withLock {
            val s = current.value
            if (!s.pending) return@withLock true
            busy.value = true
            try {
                val settings = repo.settingsFlow.first()
                if (!s.matches(settings)) {
                    save(s.copy(error = "WebDAV 已关闭或账号、地址已变化。请恢复原配置后重试。"))
                    return@withLock true
                }
                val url = DavStore.directory(s.url).newBuilder().addPathSegment("mcp").build().toString()
                val store = DavStore(url, s.username, repo.webdavPassword())
                val revision = maxOf(System.currentTimeMillis(), s.revision + 1)
                val data = if (s.enabled) db.authorizedSnapshot(s, revision) else null
                publish(store, revision, data, s.reset)
                save(if (s.enabled) s.copy(last = System.currentTimeMillis(), revision = revision,
                    pending = false, reset = false, error = null) else SyncState())
                true
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val reason = when (e) {
                    is DavError -> "WebDAV HTTP ${e.status}，请检查目录、应用密码及读写权限"
                    is java.io.IOException -> "连接失败，请检查网络及 WebDAV 地址"
                    else -> "请检查 HTTPS 地址、作业日期及数据格式（上限 32 MB）"
                }
                save(s.copy(error = reason))
                false
            } finally {
                busy.value = false
            }
        }
    }
}

class SnapshotWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val sync = (applicationContext as HomeworkApplication).snapshotSync
        return if (sync.upload()) Result.success() else Result.retry()
    }
}
