package com.hwt.teacher.snapshot

import com.google.gson.Gson
import com.google.gson.JsonParser
import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.PrivateKey
import java.security.PublicKey
import java.security.SecureRandom
import java.security.spec.ECGenParameterSpec
import java.security.spec.X509EncodedKeySpec
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyAgreement
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * 跨平台（Android / Linux JDK 17）配置加密信封：
 * 临时 ECDH P-256 密钥对 → ECDH 共享秘密 → HKDF-SHA256 → AES-256-GCM。
 *
 * - 公钥格式：HMKP1:<base64url(X.509 SPKI)>
 * - 密文格式：HMCP1.<base64url(Envelope JSON)>
 * - 公钥与密文本身可以公开传输（含 AI 对话框），只有持有对应私钥的云电脑能解开。
 */
object ConfigEnvelope {
    const val PUB_PREFIX = "HMKP1:"
    const val TOKEN_PREFIX = "HMCP1."
    const val ALG = "ECDH-P256-HKDF-SHA256-A256GCM"
    private const val AAD_PREFIX = "HMCP1|"
    private const val HKDF_INFO = "hwt-mcp-config-v1|"
    private const val MAX_BLOB = 64 * 1024
    private val gson = Gson()
    private val random = SecureRandom()
    private val base64 = Base64.getUrlEncoder().withoutPadding()
    private val base64Decoder = Base64.getUrlDecoder()

    data class PublicIdentity(val publicKey: PublicKey, val publicToken: String, val kid: String) {
        val fingerprint: String get() = formatFingerprint(kid)
    }

    data class Payload(
        val url: String,
        val user: String,
        val password: String,
        val iat: Long,
        val exp: Long,
        val jti: String,
        val v: Int = 1,
        val typ: String = "hwt-mcp-webdav"
    )

    private data class Envelope(val v: Int, val alg: String, val kid: String, val epk: String, val nonce: String, val ct: String)

    fun generateKeyPair(): KeyPair {
        val gen = KeyPairGenerator.getInstance("EC")
        gen.initialize(ECGenParameterSpec("secp256r1"))
        return gen.generateKeyPair()
    }

    fun publicToken(publicKey: PublicKey): String = PUB_PREFIX + base64.encodeToString(publicKey.encoded)

    fun identity(keyPair: KeyPair): PublicIdentity = identityOf(keyPair.public)

    fun identityOf(publicKey: PublicKey): PublicIdentity {
        val spki = publicKey.encoded
        require(spki.size in 40..200) { "Invalid public key encoding" }
        return PublicIdentity(publicKey, publicToken(publicKey), kidOf(spki))
    }

    private fun kidOf(spki: ByteArray): String =
        sha256(spki).take(8).joinToString("") { b -> "%02x".format(b.toInt() and 0xff) }

    fun formatFingerprint(kid: String): String = kid.chunked(4).joinToString("-")

    /** 从任意粘贴文本（如“公钥：HMKP1:...”）中提取并解析公钥；非法时抛 IllegalArgumentException。 */
    fun parsePublicToken(text: String): PublicIdentity {
        val token = extractPublicToken(text) ?: throw IllegalArgumentException("未找到 HMKP1: 格式的公钥。")
        val raw = runCatching { base64Decoder.decode(token.removePrefix(PUB_PREFIX)) }
            .getOrElse { throw IllegalArgumentException("公钥编码无效（不是有效的 Base64url）。") }
        if (raw.size !in 40..200) throw IllegalArgumentException("公钥长度异常。")
        val key = try {
            KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(raw))
        } catch (_: Exception) {
            throw IllegalArgumentException("公钥格式不受支持（需要 ECDH P-256 公钥）。")
        }
        return identityOf(key)
    }

    fun extractPublicToken(text: String): String? {
        val match = Regex("""HMKP1:[A-Za-z0-9_\-=]+""").find(text) ?: return null
        val token = match.value.trimEnd('=')
        return token.takeIf { it.length in 60..300 }
    }

    fun extractEnvelopeToken(text: String): String? {
        val match = Regex("""HMCP1\.[A-Za-z0-9_\-]+""").find(text) ?: return null
        return match.value.takeIf { it.length in 40..100_000 }
    }

    fun encrypt(payload: Payload, recipient: PublicIdentity, nowSeconds: Long = System.currentTimeMillis() / 1000L): String {
        require(payload.url.startsWith("https://", ignoreCase = true)) { "WebDAV 地址必须是 HTTPS。" }
        require(payload.user.isNotBlank() && payload.password.isNotEmpty()) { "用户名和密码不能为空。" }
        require(payload.exp > nowSeconds && payload.exp - payload.iat in 1L..(7 * 86_400L)) { "有效期不合法。" }
        require(payload.jti.length in 8..64) { "jti 不合法。" }

        val plain = gson.toJson(payload).toByteArray(Charsets.UTF_8)
        val ephemeral = generateKeyPair()
        val nonce = ByteArray(12).also { random.nextBytes(it) }
        val key = deriveKey(ecdh(ephemeral.private, recipient.publicKey), nonce, recipient.kid)
        val ct = aesGcm(true, key, nonce, plain, "$AAD_PREFIX${recipient.kid}".toByteArray(Charsets.UTF_8))
        val envelope = Envelope(1, ALG, recipient.kid, base64.encodeToString(ephemeral.public.encoded),
            base64.encodeToString(nonce), base64.encodeToString(ct))
        return TOKEN_PREFIX + base64.encodeToString(gson.toJson(envelope).toByteArray(Charsets.UTF_8))
    }

    /** 解密并校验目标匹配与有效期；抛 IllegalArgumentException 表示密文无效/非本机/过期。 */
    fun decrypt(tokenText: String, recipientPrivate: PrivateKey, recipientKid: String, nowSeconds: Long = System.currentTimeMillis() / 1000L): Payload {
        val token = extractEnvelopeToken(tokenText) ?: throw IllegalArgumentException("未找到 HMCP1. 格式的加密配置。")
        val raw = try { base64Decoder.decode(token.removePrefix(TOKEN_PREFIX)) }
            catch (_: Exception) { throw IllegalArgumentException("密文编码无效。") }
        require(raw.size <= MAX_BLOB) { "密文过大。" }
        val env = try { gson.fromJson(String(raw, Charsets.UTF_8), Envelope::class.java) }
            catch (_: Exception) { throw IllegalArgumentException("密文格式无效。") } ?: throw IllegalArgumentException("密文格式无效。")
        if (env.v != 1 || env.alg != ALG) throw IllegalArgumentException("不支持的加密配置版本或算法。")
        if (env.kid != recipientKid) throw IllegalArgumentException("这段密文不是发给本台云电脑的（公钥不匹配），请核对后重新生成。")
        val nonce = runCatching { base64Decoder.decode(env.nonce) }.getOrElse { throw IllegalArgumentException("密文 nonce 无效。") }
        val ct = runCatching { base64Decoder.decode(env.ct) }.getOrElse { throw IllegalArgumentException("密文内容无效。") }
        val epkBytes = runCatching { base64Decoder.decode(env.epk) }.getOrElse { throw IllegalArgumentException("密文临时公钥无效。") }
        if (nonce.size != 12 || epkBytes.size !in 40..200 || ct.size !in 17..MAX_BLOB) throw IllegalArgumentException("密文结构长度异常。")

        val epk = try { KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(epkBytes)) }
            catch (_: Exception) { throw IllegalArgumentException("密文临时公钥无效。") }
        val dk = deriveKey(ecdh(recipientPrivate, epk), nonce, env.kid)
        val plain = try {
            aesGcm(false, dk, nonce, ct, "$AAD_PREFIX${env.kid}".toByteArray(Charsets.UTF_8))
        } catch (_: Exception) {
            throw IllegalArgumentException("密文无法解密：内容不完整、已被篡改，或不是用本机公钥加密的。")
        }
        val payload = try { gson.fromJson(String(plain, Charsets.UTF_8), Payload::class.java) }
            catch (_: Exception) { throw IllegalArgumentException("密文内容格式无效。") } ?: throw IllegalArgumentException("密文内容为空。")
        if (payload.v != 1 || payload.typ != "hwt-mcp-webdav") throw IllegalArgumentException("不支持的配置类型。")
        if (payload.url.isBlank() || payload.user.isBlank() || payload.password.isEmpty()) throw IllegalArgumentException("密文中的连接信息不完整。")
        if (payload.exp < nowSeconds) throw IllegalArgumentException("该加密配置已过期，请在手机端重新生成后再发送。")
        if (payload.iat > nowSeconds + 900 || payload.exp - payload.iat !in 1L..(7 * 86_400L)) throw IllegalArgumentException("密文时间戳异常，请检查云电脑系统时间。")
        if (payload.jti.length !in 8..64) throw IllegalArgumentException("密文 jti 无效。")
        return payload
    }

    fun newJti(): String = ByteArray(16).also { random.nextBytes(it) }.joinToString("") { "%02x".format(it.toInt() and 0xff) }

    // ---- 静态文件落盘加密（与网络信封无关，用本地主密钥 AES-256-GCM） ----

    fun encryptLocal(masterKey: ByteArray, aad: String, plain: ByteArray): ByteArray {
        val nonce = ByteArray(12).also { random.nextBytes(it) }
        val body = aesGcm(true, masterKey, nonce, plain, aad.toByteArray(Charsets.UTF_8))
        return "HMENC1".toByteArray(Charsets.US_ASCII) + nonce + body
    }

    fun decryptLocal(masterKey: ByteArray, aad: String, data: ByteArray): ByteArray {
        require(data.size >= 6 + 12 + 17 && data.copyOfRange(0, 6).contentEquals("HMENC1".toByteArray(Charsets.US_ASCII))) {
            "本地加密文件格式无效"
        }
        val nonce = data.copyOfRange(6, 18)
        val ct = data.copyOfRange(18, data.size)
        return aesGcm(false, masterKey, nonce, ct, aad.toByteArray(Charsets.UTF_8))
    }

    fun randomKey32(): ByteArray = ByteArray(32).also { random.nextBytes(it) }

    // ---- JCA 原语 ----

    private fun sha256(bytes: ByteArray): ByteArray = MessageDigest.getInstance("SHA-256").digest(bytes)

    private fun ecdh(privateKey: PrivateKey, publicKey: PublicKey): ByteArray {
        val ka = KeyAgreement.getInstance("ECDH")
        ka.init(privateKey)
        ka.doPhase(publicKey, true)
        return ka.generateSecret()
    }

    private fun hkdfSha256(ikm: ByteArray, salt: ByteArray, info: ByteArray, length: Int): ByteArray {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(if (salt.isEmpty()) ByteArray(32) else salt, "HmacSHA256"))
        val prk = mac.doFinal(ikm)
        mac.init(SecretKeySpec(prk, "HmacSHA256"))
        val out = ByteArray(length)
        var previous = ByteArray(0)
        var offset = 0
        var counter = 1
        while (offset < length) {
            mac.update(previous)
            mac.update(info)
            mac.update(byteArrayOf(counter.toByte()))
            previous = mac.doFinal()
            val n = minOf(previous.size, length - offset)
            System.arraycopy(previous, 0, out, offset, n)
            offset += n
            counter++
        }
        prk.fill(0)
        return out
    }

    private fun deriveKey(sharedSecret: ByteArray, salt: ByteArray, kid: String): ByteArray {
        try {
            return hkdfSha256(sharedSecret, salt, (HKDF_INFO + kid).toByteArray(Charsets.UTF_8), 32)
        } finally {
            sharedSecret.fill(0)
        }
    }

    private fun aesGcm(encrypt: Boolean, key: ByteArray, nonce: ByteArray, input: ByteArray, aad: ByteArray): ByteArray {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(if (encrypt) Cipher.ENCRYPT_MODE else Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, nonce))
        cipher.updateAAD(aad)
        return cipher.doFinal(input)
    }

    /** 辅助校验：解析 JSON 并做基本字段合法性（供 Profile 读取落盘配置复用）。 */
    fun isWellFormedConfigJson(bytes: ByteArray): Boolean = runCatching {
        val obj = JsonParser.parseString(bytes.decodeToString()).asJsonObject
        obj["url"].asString.startsWith("https://") && obj["user"].asString.isNotBlank() &&
            obj["password"].asString.isNotEmpty() && obj["profile"].asString.isNotBlank()
    }.getOrDefault(false)
}
