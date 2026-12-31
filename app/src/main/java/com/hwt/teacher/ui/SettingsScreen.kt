package com.hwt.teacher.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavHostController
import com.hwt.teacher.BuildConfig
import com.hwt.teacher.data.Completion
import com.hwt.teacher.data.Correction
import com.hwt.teacher.util.DateUtil
import com.hwt.teacher.ui.components.AppTopBar
import com.hwt.teacher.ui.components.DialogBody
import com.hwt.teacher.ui.components.DialogConfig
import com.hwt.teacher.ui.components.DialogOption
import com.hwt.teacher.ui.components.GroupTitle
import com.hwt.teacher.ui.components.HwtDialogHost
import com.hwt.teacher.ui.components.SRow
import com.hwt.teacher.ui.components.SettingsGroup
import com.hwt.teacher.ui.components.collectAsStateCompat
import com.hwt.teacher.vm.SettingsViewModel

@Composable
fun SettingsScreen(nav: NavHostController, vm: SettingsViewModel = hiltViewModel()) {
    val context = LocalContext.current
    val settings by vm.settings.collectAsStateCompat()

    var dialog by remember { mutableStateOf<DialogConfig?>(null) }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            vm.exportBackupTo { context.contentResolver.openOutputStream(uri, "wt") }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            vm.importBackupFrom { context.contentResolver.openInputStream(uri) }
        }
    }

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        AppTopBar("设置")
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 128.dp)) {
            GroupTitle("记录默认值")
            SettingsGroup {
                SRow(icon = AppIcons.Check, title = "默认完成状态", onClick = {
                    dialog = DialogConfig(
                        "默认完成状态",
                        DialogBody.Options(Completion.ALL.map { DialogOption(it, Completion.label(it)) }, settings.defaultCompletion)
                        { v -> vm.updateDefaults(v, settings.defaultCorrection) },
                        cancel = "关闭"
                    )
                }, trailing = { Text(Completion.label(settings.defaultCompletion), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) })
                SRow(icon = AppIcons.Restore, title = "默认订正状态", showDivider = false, onClick = {
                    dialog = DialogConfig(
                        "默认订正状态",
                        DialogBody.Options(Correction.ALL.map { DialogOption(it, Correction.label(it)) }, settings.defaultCorrection)
                        { v -> vm.updateDefaults(settings.defaultCompletion, v) },
                        cancel = "关闭"
                    )
                }, trailing = { Text(Correction.label(settings.defaultCorrection), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) })
            }
            Text(
                "修改后立即作用于所有尚无记录的学生，已手动改过的记录不受影响。评级永远默认「未评」。",
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 6.dp),
                fontSize = 12.sp, lineHeight = 17.sp, color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            GroupTitle("二维码与打印")
            SettingsGroup {
                SRow(icon = AppIcons.Qr, title = "二维码贴纸打印", sub = "排版参数、预览与打印当前班级贴纸", showDivider = false, onClick = { nav.navigate("qr") })
            }

            GroupTitle("云同步")
            SettingsGroup {
                SRow(
                    icon = AppIcons.Cloud, title = "WebDAV 配置",
                    sub = if (settings.webdavEnabled) (if (settings.webdavUrl.isNotEmpty()) "已启用" else "已启用 · 尚未填写地址") else "未启用",
                    onClick = { nav.navigate("webdav") }
                )
                SRow(
                    icon = AppIcons.Sync, title = "自动备份",
                    sub = if (settings.autoBackup) "开 · 上次上传 ${DateUtil.stamp(settings.lastBackupAt)}" else "关",
                    showDivider = false, onClick = { nav.navigate("backup") }
                )
            }

            GroupTitle("AI 与自动化")
            SettingsGroup {
                SRow(icon = AppIcons.CloudUp, title = "MCP 数据服务", sub = "通过 WebDAV 向电脑提供只读作业快照",
                    showDivider = false, onClick = { nav.navigate("mcp") })
            }

            GroupTitle("数据管理")
            SettingsGroup {
                SRow(icon = AppIcons.CloudUp, title = "导出备份文件", sub = "hwt-backup · JSON · 不含 WebDAV 密码", onClick = {
                    exportLauncher.launch(DateUtil.backupName())
                })
                SRow(icon = AppIcons.CloudDown, title = "从文件恢复", sub = "覆盖当前本地数据", showDivider = false, onClick = {
                    dialog = DialogConfig(
                        "从文件恢复？",
                        DialogBody.Text("将校验 format（hwt-backup）与 version，校验通过后覆盖当前本地数据。"),
                        cancel = "取消", confirm = "选择文件",
                        onConfirm = { importLauncher.launch(arrayOf("application/json", "*/*")) }
                    )
                })
            }

            GroupTitle("关于")
            SettingsGroup {
                SRow(icon = null, title = "版本", showDivider = false, trailing = {
                    Text("v${BuildConfig.VERSION_NAME}", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                })
            }
        }
    }

    HwtDialogHost(dialog) { dialog = null }
}
