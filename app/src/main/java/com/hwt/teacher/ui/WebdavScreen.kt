package com.hwt.teacher.ui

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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.border
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Visibility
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavHostController
import com.hwt.teacher.ui.components.AppTopBar
import com.hwt.teacher.ui.components.Banner
import com.hwt.teacher.ui.components.BannerTone
import com.hwt.teacher.ui.components.DialogBody
import com.hwt.teacher.ui.components.DialogConfig
import com.hwt.teacher.ui.components.HwtButton
import com.hwt.teacher.ui.components.HwtCard
import com.hwt.teacher.ui.components.HwtDialogHost
import com.hwt.teacher.ui.components.HwtSwitch
import com.hwt.teacher.ui.components.HwtTextField
import com.hwt.teacher.ui.components.LayoutSpacing
import com.hwt.teacher.ui.components.collectAsStateCompat
import com.hwt.teacher.vm.SettingsViewModel

@Composable
fun WebdavScreen(nav: NavHostController, vm: SettingsViewModel = hiltViewModel()) {
    val settings by vm.settings.collectAsStateCompat()

    var enabled by remember { mutableStateOf(false) }
    var url by remember { mutableStateOf("") }
    var user by remember { mutableStateOf("") }
    var pass by remember { mutableStateOf("") }
    var pwVisible by remember { mutableStateOf(false) }
    var dialog by remember { mutableStateOf<DialogConfig?>(null) }
    var loaded by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        enabled = settings.webdavEnabled
        url = settings.webdavUrl
        user = settings.webdavUsername
        loaded = true
    }
    LaunchedEffect(loaded) {
        if (loaded) pass = vm.webdavPassword()
    }

    fun toggleEnabled() {
        enabled = !enabled
        if (!enabled) vm.toggleWebdav(false)
    }

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        AppTopBar("WebDAV 配置", onBack = { nav.popBackStack() })

        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 12.dp)
        ) {
            Spacer(Modifier.height(8.dp))
            // 启用开关：单行无小字
            HwtCard(
                contentPadding = 0.dp,
                onClick = { toggleEnabled() },
                modifier = Modifier.padding(horizontal = LayoutSpacing.Screen)
            ) {
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("启用 WebDAV 同步", fontSize = 15.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurface)
                    HwtSwitch(enabled) { toggleEnabled() }
                }
            }

            if (enabled) {
                Spacer(Modifier.height(12.dp))
                HwtCard(contentPadding = 14.dp, modifier = Modifier.padding(horizontal = LayoutSpacing.Screen)) {
                    FieldLabel(
                        "目录地址",
                        hintLabel = "ⓘ 填写说明",
                        onHint = {
                            dialog = DialogConfig(
                                "目录地址填写说明",
                                DialogBody.Text("• 地址需以 https:// 开头并以 / 结尾，备份文件与 mcp/ 快照会直接存放在该目录下。\n• 坚果云地址形如 https://dav.jianguoyun.com/dav/文件夹名/，请使用该文件夹的 WebDAV 路径。\n• 每台发布手机建议独享一个专用文件夹，避免与普通备份互相干扰。"),
                                cancel = "知道了"
                            )
                        }
                    )
                    HwtTextField(url, { url = it }, "https://dav.jianguoyun.com/dav/hwt/", modifier = Modifier.padding(top = 6.dp))

                    Spacer(Modifier.height(10.dp))
                    FieldLabel("用户名")
                    HwtTextField(user, { user = it }, "账号", modifier = Modifier.padding(top = 6.dp))

                    Spacer(Modifier.height(10.dp))
                    FieldLabel(
                        "应用密码",
                        hintLabel = "ⓘ 加密说明",
                        onHint = {
                            dialog = DialogConfig(
                                "密码存储说明",
                                DialogBody.Text("• 密码经 Android KeyStore 加密后存入加密存储，不会写入本地或云端备份文件。\n• 密码请在网盘「安全选项」中生成专用「应用密码」，不要使用网盘登录密码。\n• 右侧眼睛图标可切换明文显示。"),
                                cancel = "知道了"
                            )
                        }
                    )
                    // 按线稿：眼睛图标叠放在密码输入框内部右端，输入框本身占满整行宽度
                    Box(
                        modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        BasicTextField(
                            value = pass,
                            onValueChange = { pass = it },
                            singleLine = true,
                            textStyle = TextStyle(fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurface),
                            visualTransformation = if (pwVisible) VisualTransformation.None else PasswordVisualTransformation(),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerLowest)
                                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
                                .padding(start = 16.dp, end = 48.dp, top = 13.dp, bottom = 13.dp)
                        )
                        Box(
                            modifier = Modifier
                                .align(Alignment.CenterEnd)
                                .padding(end = 8.dp)
                                .size(32.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { pwVisible = !pwVisible },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Filled.Visibility, contentDescription = "显示或隐藏密码",
                                tint = if (pwVisible) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                }
            }

            // 测试结果状态条（只在测试过或开启后展示）
            if (enabled || settings.webdavTested == "ok" || settings.webdavLastError != null) {
                when (settings.webdavTested) {
                    "ok" -> Banner(AppIcons.Check, "连接正常，目录可写入", BannerTone.Ok)
                    "fail" -> Banner(
                        AppIcons.Info,
                        settings.webdavLastError?.take(80) ?: "连接失败，请检查地址与密码",
                        BannerTone.Err
                    )
                }
            }
        }

        // 吸底双按钮（键盘弹出时跟随键盘上移，方便直接保存）
        Row(
            Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.background)
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = LayoutSpacing.Screen, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            HwtButton(
                "测试连接",
                onClick = { vm.testConnection(url, user, pass) },
                filled = false, modifier = Modifier.weight(1f)
            )
            HwtButton(
                "保存配置",
                onClick = { vm.saveWebdav(enabled, url, user, pass); nav.popBackStack() },
                filled = true, modifier = Modifier.weight(1f)
            )
        }
    }

    HwtDialogHost(dialog) { dialog = null }
}

@Composable
private fun FieldLabel(title: String, hintLabel: String? = null, onHint: (() -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(title, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurface)
        if (hintLabel != null && onHint != null) {
            Text(
                hintLabel, fontSize = 12.sp, color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.clickable(onClick = onHint).padding(vertical = 2.dp, horizontal = 4.dp)
            )
        }
    }
}
