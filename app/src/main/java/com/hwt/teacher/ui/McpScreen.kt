package com.hwt.teacher.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.navigation.NavHostController
import com.hwt.teacher.aisync.SnapshotSync
import com.hwt.teacher.data.HomeworkRepository
import com.hwt.teacher.ui.components.*
import com.hwt.teacher.util.DateUtil
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

@HiltViewModel
class McpViewModel @Inject constructor(val repo: HomeworkRepository, val sync: SnapshotSync) : ViewModel()

@Composable
fun McpScreen(nav: NavHostController, vm: McpViewModel = hiltViewModel()) {
    val settings by vm.repo.settingsState.collectAsStateCompat()
    val classes by vm.repo.classesState.collectAsStateCompat()
    val policy by vm.sync.state.collectAsStateCompat()
    val busy by vm.sync.busy.collectAsStateCompat()
    val s = settings ?: return
    val list = classes ?: return
    val ready = s.webdavEnabled && s.webdavUrl.startsWith("https://") && s.webdavUsername.isNotBlank()
    val changedAccount = (policy.enabled || policy.pending) && !policy.matches(s)
    var ids by remember(policy.ids) { mutableStateOf(policy.ids) }
    val selected = ids.intersect(list.map { it.id }.toSet())
    var anonymous by remember(policy.anonymous) { mutableStateOf(policy.anonymous) }
    var dialog by remember { mutableStateOf<DialogConfig?>(null) }
    val dirty = !policy.enabled || selected != policy.ids || anonymous != policy.anonymous
    val status = when {
        busy -> if (policy.enabled) "正在同步…" else "正在清理云端快照…"
        !policy.enabled && policy.pending -> "已停止上传 · 云端清理未完成"
        !policy.enabled -> "未启用"
        policy.pending -> "已授权 ${policy.ids.size} 个班级 · 等待同步"
        else -> "已授权 ${policy.ids.size} 个班级 · 上次同步 ${DateUtil.stamp(policy.last)}"
    }
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        AppTopBar("MCP 数据服务", onBack = { nav.popBackStack() })
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 32.dp)) {
            GroupTitle("电脑只读访问")
            SettingsGroup {
                SRow(AppIcons.Cloud, "WebDAV 配置", if (ready) "快照目录：mcp/" else "先配置并测试 HTTPS 连接",
                    onClick = { nav.navigate("webdav") })
                Column(Modifier.padding(16.dp).semantics { liveRegion = LiveRegionMode.Polite }) {
                    Text(status)
                    if (busy) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 8.dp))
                    val error = if (changedAccount) "请恢复原 WebDAV 地址和账号后重试。" else policy.error
                    if (error != null) Text(error, color = MaterialTheme.colorScheme.error)
                    if (!busy && !changedAccount && (policy.enabled || policy.pending)) {
                        TextButton(onClick = { vm.sync.retry() }, enabled = !policy.enabled || !dirty) {
                            Text(if (policy.enabled) "立即同步" else "重试清理")
                        }
                    }
                }
            }
            Hint("独立于自动备份。停止录入 30 秒后同步，两次自动上传至少间隔 5 分钟。请为此手机独享一个 WebDAV 目录。")
            GroupTitle("授权范围 · 已选 ${selected.size} 个班级")
            SettingsGroup {
                if (list.isEmpty()) Hint("还没有班级，请先创建班级。")
                list.forEach { c ->
                    val on = c.id in selected
                    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp)
                        .toggleable(on, enabled = !busy, role = Role.Checkbox) { ids = if (it) ids + c.id else ids - c.id }
                        .padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(on, onCheckedChange = null)
                        Text(c.name, Modifier.padding(start = 12.dp))
                    }
                }
                Row(Modifier.fillMaxWidth().toggleable(anonymous, enabled = !busy, role = Role.Switch) { anonymous = it }
                    .padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("用固定代号替代学生姓名", Modifier.weight(1f))
                    Switch(anonymous, onCheckedChange = null)
                }
            }
            Hint("包含班级名、作业标题、日期、完成和订正状态、评级。不会导出备注、评语、学号或账号配置。请检查标题中是否有姓名。AI 客户端可能将查询结果发送给模型服务商。")
            if (!anonymous) Hint("注意：保存后，学生真实姓名也会上传。", true)
            Button(modifier = Modifier.padding(horizontal = 16.dp).fillMaxWidth(), enabled = ready && !changedAccount &&
                !busy && selected.isNotEmpty() && dirty && (policy.enabled || !policy.pending), onClick = {
                dialog = DialogConfig("确认发布只读快照？", DialogBody.Text("将选中的 ${selected.size} 个班级${if (anonymous) "（使用代号）" else "（包含学生真名）"}上传到当前 WebDAV 的 mcp/ 子目录，替换其中的 MCP 快照。不会修改普通备份。"),
                    cancel = "取消", confirm = "授权并同步", onConfirm = { vm.sync.configure(true, selected, anonymous, s) })
            }) { Text(if (policy.enabled) "保存授权并同步" else "开启并同步") }
            if (policy.enabled) {
                TextButton(enabled = !busy, modifier = Modifier.fillMaxWidth(), onClick = {
                    dialog = DialogConfig("停止同步？", DialogBody.Text("将请求清理云端快照。网络不可用时清理会延后，已下载的副本不能远程收回。"),
                        cancel = "取消", confirm = "停止并清理", onConfirm = { vm.sync.configure(false, emptySet(), true, s) })
                }) { Text("停止同步并清理云端快照", color = MaterialTheme.colorScheme.error) }
            } else if (policy.pending && !busy) {
                TextButton(modifier = Modifier.fillMaxWidth(), onClick = {
                    dialog = DialogConfig("放弃云端清理？", DialogBody.Text("旧目录中的快照可能仍可读取，请手动删除旧 mcp/ 目录并撤销其访问权限。"),
                        cancel = "取消", confirm = "仅清除本机授权", onConfirm = { vm.sync.forgetDisabled() })
                }) { Text("无法访问旧目录？") }
            }
        }
    }
    HwtDialogHost(dialog) { dialog = null }
}

@Composable
private fun Hint(message: String, warning: Boolean = false) {
    Text(message, Modifier.padding(horizontal = 20.dp, vertical = 8.dp), style = MaterialTheme.typography.bodyMedium,
        color = if (warning) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
}
