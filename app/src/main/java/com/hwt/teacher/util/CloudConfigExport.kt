package com.hwt.teacher.util

import com.hwt.teacher.data.SettingsEntity
import com.hwt.teacher.snapshot.CloudConfigBuilder

/** App 端薄包装：把 WebDAV 设置映射到跨平台的 [CloudConfigBuilder]，方便与 Linux 导入做闭环测试。 */
object CloudConfigExport {
    fun encrypt(publicToken: String, settings: SettingsEntity, password: String, ttlSeconds: Long): CloudConfigBuilder.Result =
        CloudConfigBuilder.encrypt(publicToken, settings.webdavUrl, settings.webdavUsername, password, ttlSeconds)

    fun agentInstruction(token: String, installDir: String? = null): String =
        CloudConfigBuilder.agentInstruction(token, installDir)

    fun pubkeyInstruction(installDir: String? = null): String =
        CloudConfigBuilder.pubkeyInstruction(installDir)
}
