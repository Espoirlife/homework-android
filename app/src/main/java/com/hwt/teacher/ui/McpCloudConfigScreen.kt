package com.hwt.teacher.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavHostController
import com.hwt.teacher.snapshot.ConfigEnvelope
import com.hwt.teacher.ui.components.AppTopBar
import com.hwt.teacher.ui.components.Banner
import com.hwt.teacher.ui.components.BannerTone
import com.hwt.teacher.ui.components.DialogBody
import com.hwt.teacher.ui.components.DialogConfig
import com.hwt.teacher.ui.components.DialogOption
import com.hwt.teacher.ui.components.GroupTitle
import com.hwt.teacher.ui.components.HwtButton
import com.hwt.teacher.ui.components.HwtCard
import com.hwt.teacher.ui.components.HwtDialogHost
import com.hwt.teacher.ui.components.HwtTextField
import com.hwt.teacher.ui.components.LayoutSpacing
import com.hwt.teacher.ui.components.ToastBus
import com.hwt.teacher.ui.components.collectAsStateCompat
import com.hwt.teacher.util.CloudConfigExport
import com.hwt.teacher.util.QrGenerator
import com.hwt.teacher.vm.SettingsViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class TtlOption(val seconds: Long, val label: String)
private val TTL_OPTIONS = listOf(
    TtlOption(600, "10 分钟"),
    TtlOption(3600, "1 小时（推荐）"),
    TtlOption(24 * 3600, "24 小时")
)

@Composable
fun McpCloudConfigScreen(nav: NavHostController, vm: SettingsViewModel = hiltViewModel()) {
    val settings by vm.settings.collectAsStateCompat()
    val context = LocalContext.current

    var publicKeyText by remember { mutableStateOf("") }
    var ttl by remember { mutableStateOf(TTL_OPTIONS[1]) }
    var token by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    var dialog by remember { mutableStateOf<DialogConfig?>(null) }
    var showQr by remember { mutableStateOf(false) }
    var installDir by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    // 公钥解析是纯函数，随输入派生；解析失败或未输入时为空。
    val parsedKey = remember(publicKeyText) { runCatching { ConfigEnvelope.parsePublicToken(publicKeyText) }.getOrNull() }
    val fingerprint = parsedKey?.fingerprint ?: ""

    LaunchedEffect(settings.webdavUrl, settings.webdavUsername) { /* 依赖变化时清空已生成密文，避免旧配置 */ token = ""; error = "" }

    fun copy(text: String, label: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cm?.setPrimaryClip(ClipData.newPlainText("homework-mcp", text))
        ToastBus.show("已复制$label")
    }

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        AppTopBar("云电脑加密配置", onBack = { nav.popBackStack() })
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 24.dp)
        ) {
            GroupTitle("说明", verticalPadding = 10.dp)
            HwtCard(contentPadding = 14.dp, modifier = Modifier.padding(horizontal = LayoutSpacing.Screen)) {
                Text(
                    "用云电脑的公钥把当前 WebDAV 配置加密成一段密文，发进对话框也不会泄露密码。只有持有对应私钥的云电脑能解开。\n" +
                        "流程：① 在云电脑执行 ./homework-mcp pubkey 得到公钥，发给它下方的公钥框；② 生成密文并复制“给 Agent 的导入指令”发给 Muse；③ Muse 在云电脑执行 import 完成配置。",
                    fontSize = 13.sp, lineHeight = 19.sp, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            GroupTitle("1. 云电脑公钥", verticalPadding = 10.dp)
            HwtCard(contentPadding = 14.dp, modifier = Modifier.padding(horizontal = LayoutSpacing.Screen)) {
                Text("粘贴云电脑 ./homework-mcp pubkey 输出的公钥（HMKP1: 开头）：", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(8.dp))
                Box(
                    modifier = Modifier.fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerLowest)
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                        .height(92.dp)
                ) {
                    if (publicKeyText.isEmpty()) {
                        Text("HMKP1:...", fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f))
                    }
                    BasicTextField(
                        value = publicKeyText, onValueChange = { publicKeyText = it; token = ""; error = "" },
                        textStyle = TextStyle(fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurface),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Spacer(Modifier.height(8.dp))
                if (publicKeyText.isNotBlank()) {
                    if (parsedKey != null) {
                        Text("公钥指纹：${parsedKey.fingerprint}", fontSize = 13.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.primary)
                        Text("请与云电脑 pubkey 输出的指纹核对一致，防止粘错机器。", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        Text("公钥格式不正确（应为 HMKP1: 开头的完整字符串）。", fontSize = 12.sp, color = MaterialTheme.colorScheme.error)
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    HwtButton("复制获取公钥指令", onClick = { copy(CloudConfigExport.pubkeyInstruction(installDir.ifBlank { null }), "获取公钥指令") }, filled = false)
                }
            }

            GroupTitle("2. 有效期", verticalPadding = 10.dp)
            HwtCard(
                contentPadding = 0.dp,
                onClick = {
                    dialog = DialogConfig(
                        "密文有效期",
                        DialogBody.Options(TTL_OPTIONS.map { DialogOption(it.seconds.toString(), it.label) }, ttl.seconds.toString()) { v ->
                            TTL_OPTIONS.firstOrNull { it.seconds.toString() == v }?.let { ttl = it }
                            token = ""
                        },
                        cancel = "取消"
                    )
                },
                modifier = Modifier.padding(horizontal = LayoutSpacing.Screen)
            ) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("生成后多久内有效", fontSize = 15.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurface)
                    Text(ttl.label, fontSize = 14.sp, color = MaterialTheme.colorScheme.primary)
                }
            }

            GroupTitle("3. 生成并发送", verticalPadding = 10.dp)
            HwtCard(contentPadding = 14.dp, modifier = Modifier.padding(horizontal = LayoutSpacing.Screen)) {
                Text("当前配置：${settings.webdavUsername.ifBlank { "（未填用户名）" }} · ${settings.webdavUrl.ifBlank { "（未填 WebDAV 地址）" }}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
                Spacer(Modifier.height(8.dp))
                HwtButton(
                    text = if (busy) "正在生成…" else "生成加密配置",
                    enabled = !busy && fingerprint.isNotEmpty(),
                    onClick = {
                        busy = true; error = ""
                        scope.launch {
                            val pw = vm.webdavPassword()
                            val result = withContext(Dispatchers.Default) {
                                runCatching { CloudConfigExport.encrypt(publicKeyText, settings, pw, ttl.seconds) }
                            }
                            busy = false
                            result.onSuccess { token = it.token; ToastBus.show("已生成加密配置") }
                                .onFailure { error = it.message ?: "生成失败"; token = "" }
                        }
                    },
                    filled = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (error.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    Text(error, fontSize = 13.sp, color = MaterialTheme.colorScheme.error)
                }
            }

            if (token.isNotEmpty()) {
                GroupTitle("4. 发给 Agent", verticalPadding = 10.dp)
                HwtCard(contentPadding = 14.dp, modifier = Modifier.padding(horizontal = LayoutSpacing.Screen)) {
                    Text("下面整段内容可公开粘贴到 Muse 对话框：", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(8.dp))
                    Box(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceContainerLowest).padding(12.dp)
                    ) {
                        Text(token, fontSize = 11.sp, lineHeight = 16.sp, color = MaterialTheme.colorScheme.onSurface)
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        HwtButton("复制密文", onClick = { copy(token, "密文") }, filled = false)
                        HwtButton("复制给 Agent 的导入指令", onClick = { copy(CloudConfigExport.agentInstruction(token, installDir.ifBlank { null }), "导入指令") }, filled = true)
                    }
                    Spacer(Modifier.height(6.dp))
                    Text("显示二维码", fontSize = 13.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.primary, modifier = Modifier.clickable { showQr = !showQr }.padding(vertical = 6.dp))
                    if (showQr) {
                        val bmp = remember(token) { QrGenerator.generate(token, 720, "M") }
                        Image(bmp.asImageBitmap(), contentDescription = "加密配置二维码", contentScale = ContentScale.Fit, modifier = Modifier.fillMaxWidth().height(240.dp))
                    }
                    Spacer(Modifier.height(6.dp))
                    Text("导入成功后该密文即失效，不能重复使用；请勿截图外传（过期后自动作废）。", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            Banner(AppIcons.Info, "密文只对这台云电脑的公钥加密；到期、重复导入或发给其他电脑都会被拒绝。", BannerTone.Info)

            GroupTitle("安装目录（可选）", verticalPadding = 10.dp)
            HwtCard(contentPadding = 14.dp, modifier = Modifier.padding(horizontal = LayoutSpacing.Screen)) {
                Text("如果云电脑上的 homework-mcp 不在默认路径，填写实际安装目录以自动补全指令里的命令。", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(6.dp))
                HwtTextField(installDir, { installDir = it }, "/path/to/homework-mcp")
            }
        }
    }
    HwtDialogHost(dialog) { dialog = null }
}
