package com.hwt.teacher.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.navigation.NavHostController
import com.hwt.teacher.aisync.SnapshotSync
import com.hwt.teacher.data.HomeworkRepository
import com.hwt.teacher.ui.components.AppTopBar
import com.hwt.teacher.ui.components.Banner
import com.hwt.teacher.ui.components.BannerTone
import com.hwt.teacher.ui.components.DChipTone
import com.hwt.teacher.ui.components.DialogBody
import com.hwt.teacher.ui.components.DialogConfig
import com.hwt.teacher.ui.components.EmptyState
import com.hwt.teacher.ui.components.GroupTitle
import com.hwt.teacher.ui.components.HwtButton
import com.hwt.teacher.ui.components.HwtCard
import com.hwt.teacher.ui.components.HwtDialogHost
import com.hwt.teacher.ui.components.HwtSwitch
import com.hwt.teacher.ui.components.HwtTextButton
import com.hwt.teacher.ui.components.LayoutSpacing
import com.hwt.teacher.ui.components.ToastBus
import com.hwt.teacher.ui.components.collectAsStateCompat
import com.hwt.teacher.ui.theme.LocalHwtColors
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
    val c = LocalHwtColors.current

    // 草稿状态：只有点底部主按钮才会下发到 SnapshotSync，避免误拨总开关立即停服
    var draftEnabled by remember { mutableStateOf(false) }
    var ids by remember { mutableStateOf<Set<String>>(emptySet()) }
    var anonymous by remember { mutableStateOf(true) }
    var initialized by remember { mutableStateOf(false) }
    var dialog by remember { mutableStateOf<DialogConfig?>(null) }

    LaunchedEffect(policy.enabled, policy.ids, policy.anonymous, initialized) {
        if (!initialized) {
            draftEnabled = policy.enabled
            ids = policy.ids
            anonymous = policy.anonymous
            initialized = true
        }
    }

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        AppTopBar("MCP 数据服务", onBack = { nav.popBackStack() })

        val s = settings
        val list = classes
        if (s == null || list == null || !initialized) return@Column

        val webdavReady = s.webdavEnabled && s.webdavUrl.startsWith("https://") && s.webdavUsername.isNotBlank()
        val changedAccount = (policy.enabled || policy.pending) && !policy.matches(s)
        val classIds = remember(list) { list.map { it.id }.toSet() }
        val selected = ids.intersect(classIds)
        // 草稿相对已生效配置是否有变更
        val dirty = draftEnabled != policy.enabled ||
            (draftEnabled && (selected != policy.ids || anonymous != policy.anonymous))
        // 未开启但云端仍有待清理快照时，允许底部按钮下发清理指令
        val pendingCleanup = !policy.enabled && policy.pending

        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp)
        ) {
            // 四个单行模块统一行高 56dp，标题垂直居中；状态胶囊统一最小宽度实现严格对齐
            val chipMinWidth = 68.dp
            @Composable
            fun SingleModuleCard(
                title: String,
                onClick: (() -> Unit)? = null,
                trailing: @Composable () -> Unit
            ) {
                HwtCard(
                    contentPadding = 0.dp,
                    onClick = onClick,
                    modifier = Modifier.padding(horizontal = LayoutSpacing.Screen)
                ) {
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            title, fontSize = 15.sp, fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis
                        )
                        trailing()
                    }
                }
            }


            @Composable
            fun FixedStatusChip(text: String, tone: DChipTone) {
                val (fg, bg) = when (tone) {
                    DChipTone.Primary -> MaterialTheme.colorScheme.primary to MaterialTheme.colorScheme.primary.copy(alpha = 0.11f)
                    DChipTone.Neutral -> MaterialTheme.colorScheme.onSurfaceVariant to MaterialTheme.colorScheme.surfaceContainerHigh
                    DChipTone.Ok -> c.ok to c.okBg
                    DChipTone.Miss -> c.miss to c.missBg
                    DChipTone.Pend -> c.pend to c.pendBg
                }
                Box(
                    modifier = Modifier
                        .width(chipMinWidth)
                        .clip(RoundedCornerShape(8.dp))
                        .background(bg)
                        .padding(vertical = 4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(text, fontSize = 11.sp, fontWeight = FontWeight.Medium, color = fg, maxLines = 1, softWrap = false)
                }
            }

            Spacer(Modifier.height(10.dp))
            SingleModuleCard("允许电脑读取作业数据") {
                HwtSwitch(draftEnabled) { want -> if (!busy) draftEnabled = want }
            }

            Spacer(Modifier.height(12.dp))

            val syncChipText: String
            val syncChipTone: DChipTone
            when {
                busy -> { syncChipText = "同步中"; syncChipTone = DChipTone.Pend }
                changedAccount -> { syncChipText = "账号变更"; syncChipTone = DChipTone.Miss }
                pendingCleanup -> { syncChipText = "待清理"; syncChipTone = DChipTone.Pend }
                !draftEnabled && !policy.enabled -> { syncChipText = "未开启"; syncChipTone = DChipTone.Neutral }
                draftEnabled && policy.enabled && !dirty && !policy.pending -> { syncChipText = "已同步"; syncChipTone = DChipTone.Ok }
                dirty -> { syncChipText = "待保存"; syncChipTone = DChipTone.Pend }
                policy.enabled && policy.pending -> { syncChipText = "待同步"; syncChipTone = DChipTone.Pend }
                policy.enabled -> { syncChipText = "运行中"; syncChipTone = DChipTone.Ok }
                else -> { syncChipText = "未开启"; syncChipTone = DChipTone.Neutral }
            }
            SingleModuleCard("同步状态") {
                FixedStatusChip(syncChipText, syncChipTone)
            }

            Spacer(Modifier.height(12.dp))

            SingleModuleCard("WebDAV 连接", onClick = { nav.navigate("webdav") }) {
                FixedStatusChip(if (webdavReady) "已就绪" else "未就绪", if (webdavReady) DChipTone.Ok else DChipTone.Miss)
            }

            Spacer(Modifier.height(12.dp))

            SingleModuleCard("云电脑加密配置", onClick = { nav.navigate("mcp-cloud") }) {
                FixedStatusChip("密码不外发", DChipTone.Primary)
            }

            if (changedAccount) {
                Banner(AppIcons.Info, "请恢复原 WebDAV 地址和账号后重试（为保护旧数据，不会向新目录或新账号上传快照）。", BannerTone.Err)
            }
            policy.error?.let { err ->
                if (!changedAccount) Banner(AppIcons.Info, err, BannerTone.Err)
            }

            // ---------- 3. 授权班级（双列胶囊选择） ----------
            GroupTitle("授权班级 · 已选 ${selected.size} 个", verticalPadding = 10.dp)
            HwtCard(
                contentPadding = 12.dp,
                modifier = Modifier.padding(horizontal = LayoutSpacing.Screen)
            ) {
                if (list.isEmpty()) {
                    Text("还没有班级，请先在「班级」页创建班级。", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(4.dp))
                } else {
                    list.chunked(2).forEach { row ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            row.forEach { cls ->
                                val sel = cls.id in selected
                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(if (sel) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh)
                                        .clickable(enabled = !busy) {
                                            ids = if (sel) ids - cls.id else ids + cls.id
                                        }
                                        .padding(horizontal = 10.dp, vertical = 11.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    if (sel) {
                                        Icon(Icons.Filled.Check, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                                    }
                                    Text(
                                        cls.name,
                                        fontSize = 13.5.sp,
                                        fontWeight = if (sel) FontWeight.Medium else FontWeight.Normal,
                                        color = if (sel) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                            if (row.size < 2) Spacer(Modifier.weight(1f))
                        }
                        Spacer(Modifier.height(8.dp))
                    }
                    Row(
                        Modifier.fillMaxWidth().padding(start = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("未勾选班级不上传", fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row {
                            HwtTextButton("全选") { if (!busy) ids = classIds }
                            HwtTextButton("清空") { if (!busy) ids = emptySet() }
                        }
                    }
                }
            }

            GroupTitle("隐私保护", verticalPadding = 10.dp)
            HwtCard(
                contentPadding = 0.dp,
                onClick = { if (!busy) anonymous = !anonymous },
                modifier = Modifier.padding(horizontal = LayoutSpacing.Screen)
            ) {
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        "用代号替代学生姓名", fontSize = 15.sp, fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    HwtSwitch(anonymous) { want -> if (!busy) anonymous = want }
                }
            }
            if (!anonymous) {
                Banner(AppIcons.Info, "保存后，学生真实姓名也会上传给 AI 客户端。", BannerTone.Err)
            }

            if (pendingCleanup && !busy) {
                Text(
                    "旧目录可能无法访问？清除本机残留授权",
                    fontSize = 12.sp, color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .clickable {
                            dialog = DialogConfig(
                                "放弃云端清理？",
                                DialogBody.Text("旧目录中的快照可能仍可读取，请手动删除旧 mcp/ 目录并撤销其访问权限。"),
                                cancel = "取消", confirm = "仅清除本机授权",
                                onConfirm = { vm.sync.forgetDisabled() }
                            )
                        }
                        .padding(vertical = 8.dp, horizontal = 12.dp)
                )
            }

            // ---------- 6. 吸底主操作按钮 ----------
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.background)
                    .navigationBarsPadding()
                    .padding(horizontal = LayoutSpacing.Screen, vertical = 8.dp)
            ) {
                val syncedNow = draftEnabled && policy.enabled && !dirty && !policy.pending
                val btnText = when {
                    busy -> if (policy.enabled) "正在同步…" else "正在清理…"
                    !draftEnabled -> if (policy.enabled || pendingCleanup) "停止同步并清理云端快照" else "开启并同步"
                    syncedNow -> "立即同步"
                    !webdavReady -> "请先配置 HTTPS WebDAV"
                    selected.isEmpty() -> "请至少选择一个班级"
                    policy.enabled -> "应用设置并同步（${selected.size} 个班）"
                    else -> "开启并同步（${selected.size} 个班）"
                }
                val btnEnabled = !busy && !changedAccount && if (syncedNow) {
                    true
                } else if (draftEnabled) {
                    webdavReady && selected.isNotEmpty() && (!policy.enabled || dirty || policy.pending)
                } else {
                    policy.enabled || pendingCleanup
                }
                HwtButton(
                    text = btnText,
                    onClick = {
                        if (syncedNow) {
                            vm.sync.retry()
                        } else if (draftEnabled) {
                            dialog = DialogConfig(
                                if (policy.enabled) "确认更新授权并同步？" else "确认发布只读快照？",
                                DialogBody.Text(
                                    "将选中的 ${selected.size} 个班级${if (anonymous) "（使用代号）" else "（包含学生真名）"}上传到当前 WebDAV 的 mcp/ 子目录，替换其中的 MCP 快照。不会修改普通备份。"
                                ),
                                cancel = "取消", confirm = "授权并同步",
                                onConfirm = { vm.sync.configure(true, selected, anonymous, s) }
                            )
                        } else {
                            dialog = DialogConfig(
                                "停止同步？",
                                DialogBody.Text("将请求清理云端快照。网络不可用时清理会延后，已下载的副本不能远程收回。"),
                                cancel = "取消", confirm = "停止并清理",
                                onConfirm = { vm.sync.configure(false, emptySet(), true, s) }
                            )
                        }
                    },
                    enabled = btnEnabled,
                    filled = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }

    HwtDialogHost(dialog) { dialog = null }
}
