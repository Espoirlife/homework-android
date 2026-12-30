package com.hwt.teacher.vm

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hwt.teacher.backup.BackupUploader
import com.hwt.teacher.data.HomeworkRepository
import com.hwt.teacher.data.SettingsEntity
import com.hwt.teacher.ui.components.ToastBus
import com.hwt.teacher.util.CloudFile
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val repo: HomeworkRepository,
    private val uploader: BackupUploader
) : ViewModel() {

    val settings: StateFlow<SettingsEntity> = repo.settingsState
        .map { it ?: SettingsEntity() }
        .stateIn(viewModelScope, SharingStarted.Eagerly, repo.settingsState.value ?: SettingsEntity())

    fun updateDefaults(completion: String, correction: String) {
        viewModelScope.launch { repo.updateDefaults(completion, correction) }
    }

    fun updateQrParams(perRow: Int, margin: Int, level: String, withNo: Boolean) {
        viewModelScope.launch { repo.updateQrParams(perRow, margin, level, withNo) }
    }

    fun updateAutoBackup(on: Boolean) {
        viewModelScope.launch { repo.updateAutoBackup(on) }
    }

    fun testConnection(url: String, username: String, password: String) {
        viewModelScope.launch {
            // 只保存连接参数，不擅自把「启用 WebDAV」开关打开
            repo.saveWebdavConfig(settings.value.webdavEnabled, url, username, password)
            val err = uploader.testConnection()
            ToastBus.show(err ?: "连接正常")
        }
    }

    fun saveWebdav(enabled: Boolean, url: String, username: String, password: String) {
        viewModelScope.launch {
            repo.saveWebdavConfig(enabled, url, username, password)
            ToastBus.show("已保存 WebDAV 配置")
        }
    }

    fun toggleWebdav(enabled: Boolean) {
        viewModelScope.launch {
            repo.saveWebdavConfig(
                enabled, settings.value.webdavUrl, settings.value.webdavUsername,
                repo.webdavPassword()
            )
        }
    }

    fun uploadNow() {
        viewModelScope.launch {
            val err = uploader.uploadNow()
            ToastBus.show(err ?: "已上传一份备份")
        }
    }

    fun listCloud(onDone: (List<CloudFile>) -> Unit) {
        viewModelScope.launch {
            try {
                onDone(uploader.listCloud())
            } catch (e: Exception) {
                ToastBus.show(e.message ?: "读取云端备份失败")
                onDone(emptyList())
            }
        }
    }

    fun restoreFromCloud(name: String) {
        viewModelScope.launch {
            val err = uploader.restoreFromCloud(name)
            ToastBus.show(err ?: "已恢复")
        }
    }

    suspend fun webdavPassword(): String = repo.webdavPassword()

    fun importBackup(json: String) {
        viewModelScope.launch {
            val ok = repo.importBackup(json)
            ToastBus.show(if (ok) "已恢复" else "备份文件格式不正确")
        }
    }

    /** 在 IO 线程读取文件内容并恢复备份，避免大备份在 UI 线程读取/解析卡顿。 */
    fun importBackupFrom(openStream: () -> java.io.InputStream?) {
        viewModelScope.launch {
            val text = runCatching {
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    openStream()?.bufferedReader()?.use { it.readText() }
                }
            }.getOrNull()
            if (text == null) {
                ToastBus.show("无法读取备份文件")
                return@launch
            }
            val ok = repo.importBackup(text)
            ToastBus.show(if (ok) "已恢复" else "备份文件格式不正确")
        }
    }

    fun exportBackupTo(openStream: () -> java.io.OutputStream?) {
        viewModelScope.launch {
            val json = repo.exportBackup()
            val ok = runCatching {
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    openStream()?.use { it.write(json.toByteArray(Charsets.UTF_8)) } != null
                }
            }.getOrDefault(false)
            ToastBus.show(if (ok) "备份已导出" else "导出失败，请重试")
        }
    }
}
