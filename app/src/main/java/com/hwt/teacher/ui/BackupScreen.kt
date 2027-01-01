package com.hwt.teacher.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavHostController
import com.hwt.teacher.util.CloudFile
import com.hwt.teacher.util.DateUtil
import com.hwt.teacher.ui.components.AppTopBar
import com.hwt.teacher.ui.components.Banner
import com.hwt.teacher.ui.components.BannerTone
import com.hwt.teacher.ui.components.DialogBody
import com.hwt.teacher.ui.components.DialogConfig
import com.hwt.teacher.ui.components.GroupTitle
import com.hwt.teacher.ui.components.HwtCard
import com.hwt.teacher.ui.components.HwtDialogHost
import com.hwt.teacher.ui.components.HwtSwitch
import com.hwt.teacher.ui.components.LayoutSpacing
import com.hwt.teacher.ui.components.ToastBus
import com.hwt.teacher.ui.components.collectAsStateCompat
import com.hwt.teacher.vm.SettingsViewModel

@Composable
fun BackupScreen(nav: NavHostController, vm: SettingsViewModel = hiltViewModel()) {
    val context = LocalContext.current
    val settings by vm.settings.collectAsStateCompat()

    var dialog by remember { mutableStateOf<DialogConfig?>(null) }
    var cloudFiles by remember { mutableStateOf<List<CloudFile>>(emptyList()) }
    var cloudLoaded by remember { mutableStateOf(false) }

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

    fun refreshCloud() {
        if (!settings.webdavEnabled) return
        cloudLoaded = true
        vm.listCloud { cloudFiles = it }
    }

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        AppTopBar("自动备份", onBack = { nav.popBackStack() }, actions = {
            com.hwt.teacher.ui.components.IconButton(AppIcons.CloudUp, "立即上传") {
                if (settings.webdavEnabled) {
                    vm.uploadNow()
                    refreshCloud()
                } else {
                    ToastBus.show("请先在 WebDAV 配置中开启同步")
                }
            }
        })
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 20.dp)
        ) {
            GroupTitle("自动备份", verticalPadding = 10.dp)
            HwtCard(contentPadding = 0.dp, modifier = Modifier.padding(horizontal = LayoutSpacing.Screen)) {
                CompactRow(
                    "变更后自动上传",
                    showDivider = true,
                    onClick = { vm.updateAutoBackup(!settings.autoBackup) },
                    trailing = { HwtSwitch(settings.autoBackup) { vm.updateAutoBackup(it) } }
                )
                CompactRow("上次备份", showDivider = false, onClick = null, trailing = {
                    Text(
                        if ((settings.lastBackupAt ?: 0L) > 0L) DateUtil.stamp(settings.lastBackupAt) else "从未上传",
                        fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                })
            }
            if (settings.webdavLastError != null) {
                Banner(AppIcons.Info, "最近备份失败：${settings.webdavLastError?.take(60)}", BannerTone.Err)
            }

            GroupTitle("本地文件", verticalPadding = 10.dp)
            HwtCard(contentPadding = 0.dp, modifier = Modifier.padding(horizontal = LayoutSpacing.Screen)) {
                CompactRow("导出备份文件", showDivider = true, onClick = { exportLauncher.launch(DateUtil.backupName()) }) {
                    Chevron()
                }
                CompactRow("从文件恢复", showDivider = false, onClick = {
                    dialog = DialogConfig(
                        "从文件恢复？",
                        DialogBody.Text("将校验 format（hwt-backup）与 version，校验通过后覆盖当前本地数据。"),
                        cancel = "取消", confirm = "选择文件",
                        onConfirm = { importLauncher.launch(arrayOf("application/json", "*/*")) }
                    )
                }) { Chevron() }
            }

            GroupTitle("云端备份", verticalPadding = 10.dp)
            if (!settings.webdavEnabled) {
                HwtCard(
                    contentPadding = 0.dp,
                    onClick = { nav.navigate("webdav") },
                    modifier = Modifier.padding(horizontal = LayoutSpacing.Screen)
                ) {
                    CompactRow("去配置 WebDAV 开启云备份", showDivider = false, onClick = { nav.navigate("webdav") }) { Chevron() }
                }
            } else {
                HwtCard(contentPadding = 0.dp, modifier = Modifier.padding(horizontal = LayoutSpacing.Screen)) {
                    CompactRow(
                        "云端备份列表",
                        showDivider = cloudFiles.isNotEmpty(),
                        onClick = { refreshCloud() },
                        trailing = {
                            Text(
                                if (cloudLoaded) "刷新" else "加载 / 刷新",
                                fontSize = 12.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.primary
                            )
                        }
                    )
                    if (cloudFiles.isEmpty()) {
                        if (cloudLoaded) {
                            Text(
                                "云端暂无备份",
                                fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)
                            )
                        }
                    } else {
                        cloudFiles.forEachIndexed { index, f ->
                            Row(
                                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        f.name, fontSize = 13.5.sp, fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        "${formatSize(f.size)} · ${DateUtil.stamp(f.lastModified)}${if (f.latest) " · 最新" else ""}",
                                        fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp)
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(9.dp))
                                        .background(if (f.latest) MaterialTheme.colorScheme.primary.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surfaceContainerHigh)
                                        .clickable {
                                            dialog = DialogConfig(
                                                "从云端恢复？",
                                                DialogBody.Text("${f.name}\n将覆盖当前本地数据。"),
                                                cancel = "取消", confirm = "恢复",
                                                onConfirm = { vm.restoreFromCloud(f.name); refreshCloud() }
                                            )
                                        }
                                        .padding(horizontal = 10.dp, vertical = 6.dp)
                                ) {
                                    Text(
                                        "恢复", fontSize = 12.sp, fontWeight = FontWeight.Medium,
                                        color = if (f.latest) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            if (index != cloudFiles.lastIndex) {
                                Box(Modifier.padding(start = 16.dp).fillMaxWidth().height(0.6.dp).background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)))
                            }
                        }
                    }
                }
                LaunchedEffectUnitAutoLoad(webdavOn = settings.webdavEnabled, loaded = cloudLoaded) { refreshCloud() }
            }
        }
    }

    HwtDialogHost(dialog) { dialog = null }
}

@Composable
private fun LaunchedEffectUnitAutoLoad(webdavOn: Boolean, loaded: Boolean, onLoad: () -> Unit) {
    androidx.compose.runtime.LaunchedEffect(webdavOn) {
        if (webdavOn && !loaded) onLoad()
    }
}

@Composable
private fun CompactRow(
    title: String,
    showDivider: Boolean,
    onClick: (() -> Unit)?,
    trailing: @Composable () -> Unit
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
            Text(title, fontSize = 15.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.width(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) { trailing() }
        }
        if (showDivider) {
            Box(Modifier.padding(start = 16.dp).fillMaxWidth().height(0.6.dp).background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)))
        }
    }
}

@Composable
private fun Chevron() {
    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.outlineVariant, modifier = Modifier.size(20.dp))
}

private fun formatSize(bytes: Long): String = when {
    bytes >= 1024 * 1024 -> "%.1f MB".format(bytes / 1024.0 / 1024.0)
    bytes >= 1024 -> "%.0f KB".format(bytes / 1024.0)
    else -> "$bytes B"
}
