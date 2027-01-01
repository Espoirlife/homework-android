package com.hwt.teacher.snapshot

/**
 * 手机端「云电脑加密配置」生成逻辑（纯 Kotlin，放在 homework-core 以便与 Linux 端导入做端到端测试）。
 * 只使用云电脑公钥加密，生成的 token 与指令模板均不包含明文密码。
 */
object CloudConfigBuilder {

    /** 与手机端发布逻辑一致的 mcp/ 目录：输入发布根目录自动补全 mcp/，已带 mcp/ 的不重复追加。 */
    fun mcpDirectory(webdavUrl: String): String {
        val url = webdavUrl.trim()
        require(url.startsWith("https://", ignoreCase = true) && url.length > 8) {
            "请先在「WebDAV 配置」填写以 https:// 开头的目录地址并保存。"
        }
        val root = runCatching { DavStore.directory(url) }.getOrElse {
            throw IllegalArgumentException("WebDAV 目录地址无效，请检查是否含查询参数、用户名或非法字符。")
        }
        return if (root.pathSegments.dropLast(1).lastOrNull() == "mcp") root.toString()
        else root.newBuilder().addPathSegment("mcp").addPathSegment("").build().toString()
    }

    data class Result(val token: String, val identity: ConfigEnvelope.PublicIdentity, val directory: String)

    fun encrypt(
        publicToken: String,
        webdavUrl: String,
        username: String,
        password: String,
        ttlSeconds: Long,
        nowSeconds: Long = System.currentTimeMillis() / 1000L
    ): Result {
        val identity = runCatching { ConfigEnvelope.parsePublicToken(publicToken) }
            .getOrElse { throw IllegalArgumentException(it.message ?: "公钥格式无效。") }
        require(username.isNotBlank()) { "请先在「WebDAV 配置」填写用户名。" }
        require(password.isNotEmpty()) { "请先在「WebDAV 配置」填写应用密码。" }
        val url = mcpDirectory(webdavUrl)
        require(ttlSeconds in 60L..(24 * 3600L)) { "有效期超出范围。" }
        val payload = ConfigEnvelope.Payload(
            url = url,
            user = username.trim(),
            password = password,
            iat = nowSeconds,
            exp = nowSeconds + ttlSeconds,
            jti = ConfigEnvelope.newJti()
        )
        return Result(ConfigEnvelope.encrypt(payload, identity, nowSeconds), identity, url)
    }

    /** 给 Agent 的导入指令模板（只包含密文，不含任何密码）。 */
    fun agentInstruction(token: String, installDir: String? = null): String {
        val dir = installDir?.trim()?.trimEnd('/')?.takeIf { it.isNotEmpty() } ?: "<安装目录>"
        return buildString {
            appendLine("请把下面的作业统计云电脑加密配置导入 homework-mcp：")
            appendLine(token)
            appendLine("要求：")
            appendLine("1. 不要把密文写入命令行参数，也不要在回复中复述或解码密文。")
            appendLine("2. 将密文整段写入临时文件 /tmp/hmcp-import（权限 600），执行：")
            appendLine("   $dir/homework-mcp import --file /tmp/hmcp-import")
            appendLine("3. 执行后立即删除 /tmp/hmcp-import。")
            appendLine("4. 只回复导入是否成功、授权班级数和快照时间，不要输出其他内容。")
        }.trimEnd()
    }

    /** 云电脑获取公钥的指令（公钥可公开）。 */
    fun pubkeyInstruction(installDir: String? = null): String {
        val dir = installDir?.trim()?.trimEnd('/')?.takeIf { it.isNotEmpty() } ?: "<安装目录>"
        return "请在云电脑执行 $dir/homework-mcp pubkey，把输出的“公钥: HMKP1:...”和“指纹: ...”原样发给我。"
    }
}
