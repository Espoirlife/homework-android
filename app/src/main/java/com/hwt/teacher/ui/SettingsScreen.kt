package com.hwt.teacher.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavHostController
import com.hwt.teacher.BuildConfig
import com.hwt.teacher.data.Completion
import com.hwt.teacher.data.Correction
import com.hwt.teacher.ui.components.AppTopBar
import com.hwt.teacher.ui.components.DialogBody
import com.hwt.teacher.ui.components.DialogConfig
import com.hwt.teacher.ui.components.DialogOption
import com.hwt.teacher.ui.components.GroupTitle
import com.hwt.teacher.ui.components.HwtDialogHost
import com.hwt.teacher.ui.components.HwtCard
import com.hwt.teacher.ui.components.LayoutSpacing
import com.hwt.teacher.ui.components.collectAsStateCompat
import com.hwt.teacher.ui.theme.LocalHwtColors
import com.hwt.teacher.util.DateUtil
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
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 128.dp)
        ) {
            // 记录默认值（去掉下方说明小字）
            GroupTitle("记录默认值", verticalPadding = 10.dp)
            SettingsLineGroup {
                SettingsLine(
                    title = "默认完成状态",
                    onClick = {
                        dialog = DialogConfig(
                            "默认完成状态",
                            DialogBody.Options(Completion.ALL.map { DialogOption(it, Completion.label(it)) }, settings.defaultCompletion)
                            { v -> vm.updateDefaults(v, settings.defaultCorrection) },
                            cancel = "关闭"
                        )
                    },
                    trailing = { LineValue(Completion.label(settings.defaultCompletion)) }
                )
                SettingsLine(
                    title = "默认订正状态",
                    showDivider = false,
                    onClick = {
                        dialog = DialogConfig(
                            "默认订正状态",
                            DialogBody.Options(Correction.ALL.map { DialogOption(it, Correction.label(it)) }, settings.defaultCorrection)
                            { v -> vm.updateDefaults(settings.defaultCompletion, v) },
                            cancel = "关闭"
                        )
                    },
                    trailing = { LineValue(Correction.label(settings.defaultCorrection)) }
                )
            }

            GroupTitle("二维码与打印", verticalPadding = 10.dp)
            SettingsLineGroup {
                SettingsLine("二维码贴纸打印", onClick = { nav.navigate("qr") })
            }

            GroupTitle("云同步", verticalPadding = 10.dp)
            SettingsLineGroup {
                val c = LocalHwtColors.current
                SettingsLine(
                    "WebDAV 配置",
                    onClick = { nav.navigate("webdav") },
                    trailing = {
                        LineChip(if (settings.webdavEnabled) "已启用" else "未启用", fg = if (settings.webdavEnabled) c.ok else MaterialTheme.colorScheme.onSurfaceVariant, bg = if (settings.webdavEnabled) c.okBg else MaterialTheme.colorScheme.surfaceContainerHigh)
                    }
                )
                SettingsLine(
                    "自动备份",
                    showDivider = false,
                    onClick = { nav.navigate("backup") },
                    trailing = {
                        LineChip(if (settings.autoBackup) "已开启" else "未开启", fg = if (settings.autoBackup) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant, bg = if (settings.autoBackup) MaterialTheme.colorScheme.primary.copy(alpha = 0.11f) else MaterialTheme.colorScheme.surfaceContainerHigh)
                    }
                )
            }

            GroupTitle("AI 与自动化", verticalPadding = 10.dp)
            SettingsLineGroup {
                SettingsLine("MCP 数据服务", onClick = { nav.navigate("mcp") })
            }

            GroupTitle("数据管理", verticalPadding = 10.dp)
            SettingsLineGroup {
                SettingsLine("导出备份文件", onClick = { exportLauncher.launch(DateUtil.backupName()) })
                SettingsLine(
                    "从文件恢复",
                    showDivider = false,
                    onClick = {
                        dialog = DialogConfig(
                            "从文件恢复？",
                            DialogBody.Text("将校验 format（hwt-backup）与 version，校验通过后覆盖当前本地数据。"),
                            cancel = "取消", confirm = "选择文件",
                            onConfirm = { importLauncher.launch(arrayOf("application/json", "*/*")) }
                        )
                    }
                )
            }

            GroupTitle("关于", verticalPadding = 10.dp)
            SettingsLineGroup {
                SettingsLine("版本", showDivider = false, onClick = null, showChevron = false, trailing = {
                    LineValue("v${BuildConfig.VERSION_NAME}")
                })
            }
            Spacer(Modifier.height(12.dp))
        }
    }

    HwtDialogHost(dialog) { dialog = null }
}

@Composable
private fun SettingsLineGroup(content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    HwtCard(
        contentPadding = 0.dp,
        modifier = Modifier.padding(horizontal = LayoutSpacing.Screen)
    ) {
        content()
    }
}

/** 去小字的单行设置项：56dp 高，标题垂直居中靠左，右侧放值/胶囊 + 细箭头 */
@Composable
private fun SettingsLine(
    title: String,
    showDivider: Boolean = true,
    onClick: (() -> Unit)? = null,
    showChevron: Boolean = onClick != null,
    trailing: (@Composable () -> Unit)? = null
) {
    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
                .heightIn(min = 56.dp)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                title, fontSize = 15.sp, fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.width(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                trailing?.invoke()
                if (showChevron) {
                    Icon(
                        Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null,
                        tint = MaterialTheme.colorScheme.outlineVariant, modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
        if (showDivider) {
            androidx.compose.foundation.layout.Box(Modifier.padding(start = 16.dp).fillMaxWidth().height(0.6.dp).background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)))
        }
    }
}

@Composable
private fun LineValue(text: String) {
    Text(
        text, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1, overflow = TextOverflow.Ellipsis
    )
}

@Composable
private fun LineChip(text: String, fg: androidx.compose.ui.graphics.Color, bg: androidx.compose.ui.graphics.Color) {
    androidx.compose.foundation.layout.Box(
        modifier = Modifier
            .background(bg, androidx.compose.foundation.shape.RoundedCornerShape(9.dp))
            .padding(horizontal = 8.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text, fontSize = 11.sp, fontWeight = FontWeight.Medium, color = fg, maxLines = 1)
    }
}
