package com.hwt.teacher.snapshot

import okhttp3.Credentials
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit

class DavError(val status: Int) : IOException("WebDAV HTTP $status")

interface SnapshotReader {
    fun read(name: String): ByteArray
}

interface SnapshotWriter : SnapshotReader {
    fun prepare()
    fun put(name: String, bytes: ByteArray)
    fun remove(name: String)
}

/** Android 与桌面使用相同的 HTTPS 路径规则。拒绝重定向，避免把快照传给其他站点。 */
class DavStore(url: String, username: String, password: String,
               private val client: OkHttpClient = sharedClient) : SnapshotWriter {
    private val root = directory(url)
    private val auth = Credentials.basic(username, password)
    private fun request(name: String = "") = Request.Builder()
        .url(if (name.isEmpty()) root else root.newBuilder().addPathSegment(name).build())
        .header("Authorization", auth).header("Cache-Control", "no-cache")

    override fun read(name: String): ByteArray {
        val limit = if (name == Wire.MANIFEST) 4096 else Wire.MAX_BYTES
        client.newCall(request(name).build()).execute().use { response ->
            if (response.code != 200) throw DavError(response.code)
            val source = requireNotNull(response.body).source()
            require(!source.request(limit + 1L))
            return source.readByteArray()
        }
    }

    private fun execute(request: Request, allowed: Int? = null) {
        client.newCall(request).execute().use {
            if (!it.isSuccessful && it.code != allowed) throw DavError(it.code)
        }
    }
    override fun prepare() = execute(request().method("MKCOL", null).build(), 405)
    override fun put(name: String, bytes: ByteArray) = execute(request(name)
        .put(bytes.toRequestBody("application/json".toMediaType())).build())
    override fun remove(name: String) = execute(request(name).delete().build(), 404)

    companion object {
        private val sharedClient = OkHttpClient.Builder().followRedirects(false).followSslRedirects(false)
            .callTimeout(30, TimeUnit.SECONDS).build()
        fun directory(url: String) = url.trim().toHttpUrl().also {
            require(it.isHttps && it.username.isEmpty() && it.password.isEmpty() && it.query == null && it.fragment == null)
        }.newBuilder().addPathSegment("").build()
    }
}

/** 单个发布者。先写非活动槽，最后切换清单。权限缩小时先撤销，再发布新数据。 */
fun publish(store: SnapshotWriter, revision: Long, data: Snapshot?, reset: Boolean) {
    store.prepare()
    if (reset || data == null) {
        store.put(Wire.MANIFEST, Wire.encode(Manifest(revision, -1, "")))
        store.remove("snapshot-0.json")
        store.remove("snapshot-1.json")
    }
    if (data == null) return
    val old = if (reset) null else try {
        Wire.manifest(store.read(Wire.MANIFEST))
    } catch (e: DavError) {
        if (e.status != 404) throw e
        null
    }
    val bytes = Wire.encode(data.validate())
    val next = Manifest(revision, if (old?.slot == 0) 1 else 0, digest(bytes))
    store.put(next.filename, bytes)
    store.put(Wire.MANIFEST, Wire.encode(next))
    if (old != null && !old.revoked) store.remove(old.filename)
}
