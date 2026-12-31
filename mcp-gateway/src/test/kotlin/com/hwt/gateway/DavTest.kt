package com.hwt.gateway

import com.hwt.teacher.snapshot.*
import okhttp3.*
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer

/** 通过内存拦截器执行真实的 OkHttp 请求构造、响应读取及路径编码，不连接云盘。 */
fun verifyDavRequests(data: Snapshot) {
    val files = mutableMapOf<String, ByteArray>()
    val methods = mutableListOf<String>()
    val http = OkHttpClient.Builder().addInterceptor { chain ->
        val request = chain.request()
        val path = request.url.encodedPath
        check(path.startsWith("/dav/test%20dir/mcp/")) { path }
        check(request.header("Authorization") == Credentials.basic("demo", "example"))
        methods += request.method
        var bytes = ByteArray(0)
        val code = when (request.method) {
            "MKCOL" -> 405
            "PUT" -> {
                val buffer = Buffer()
                request.body!!.writeTo(buffer)
                files[path] = buffer.readByteArray()
                201
            }
            "DELETE" -> if (files.remove(path) == null) 404 else 204
            "GET" -> if (files.containsKey(path)) { bytes = files.getValue(path); 200 } else 404
            else -> error("Unexpected method")
        }
        Response.Builder().request(request).protocol(okhttp3.Protocol.HTTP_1_1).code(code).message("mock")
            .body(bytes.toResponseBody()).build()
    }.build()
    val url = DavStore.directory("https://example.invalid/dav/test dir/").newBuilder().addPathSegment("mcp").build()
    val phone = DavStore(url.toString(), "demo", "example", http)
    publish(phone, data.revision, data, true)
    methods.clear()
    val desktop = DavStore("https://example.invalid/dav/test%20dir/mcp/", "demo", "example", http)
    val source = WebdavSource(desktop, "test", null)
    check(source.load().data == data)
    check(source.load().data == data)
    check(methods == listOf("GET", "GET", "GET"))
    files["/dav/test%20dir/mcp/snapshot-0.json"] = "bad content".toByteArray()
    check(runCatching { WebdavSource(desktop, "test", null).load() }.isFailure)
    publish(phone, data.revision + 1, null, true)
    check(files.keys.single().endsWith("/manifest.json"))
    println("PASS: WebDAV MKCOL/PUT/DELETE/GET, directory encoding, read-only client, corrupted content")
}
