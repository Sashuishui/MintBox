package com.mintbox.app.download

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.mintbox.app.core.fmtSize
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit

class ParseError(message: String) : Exception(message)

object Net {
    const val UA_PC =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"
    const val UA_M =
        "Mozilla/5.0 (iPhone; CPU iPhone OS 17_5 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.5 Mobile/15E148 Safari/604.1"

    private val directClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    private val proxyLock = Any()
    private var proxiedClient: OkHttpClient? = null
    private var proxiedFor: String = ""

    /** 解析当前生效的 HTTP 代理地址（"host:port"），未开启返回 null */
    fun currentProxy(): String? {
        return try {
            if (Pref.proxyEnabled && Pref.proxyAddr.isNotBlank()) Pref.proxyAddr.trim() else null
        } catch (_: Throwable) {
            null
        }
    }

    val client: OkHttpClient
        get() {
            val spec = currentProxy() ?: return directClient
            synchronized(proxyLock) {
                val cached = proxiedClient
                if (cached != null && proxiedFor == spec) return cached
                return runCatching {
                    val hp = spec.removePrefix("http://").removePrefix("https://").trimEnd('/')
                    val host = hp.substringBefore(':')
                    val port = hp.substringAfter(':', "8080").toIntOrNull() ?: 8080
                    val c = directClient.newBuilder()
                        .proxy(java.net.Proxy(java.net.Proxy.Type.HTTP, java.net.InetSocketAddress(host, port)))
                        .build()
                    proxiedClient = c
                    proxiedFor = spec
                    c
                }.getOrElse { directClient }
            }
        }

    private val dlClient: OkHttpClient
        get() = client.newBuilder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(45, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .build()

    private fun Request.Builder.withHeaders(headers: Map<String, String>): Request.Builder {
        headers.forEach { (k, v) -> header(k, v) }
        if (headers.keys.none { it.equals("User-Agent", true) }) header("User-Agent", UA_PC)
        return this
    }

    suspend fun text(url: String, headers: Map<String, String> = emptyMap()): String =
        withContext(Dispatchers.IO) {
            client.newCall(Request.Builder().url(url).withHeaders(headers).build()).execute().use { resp ->
                if (!resp.isSuccessful) throw ParseError("请求失败 HTTP ${resp.code}")
                resp.body?.string() ?: ""
            }
        }

    suspend fun resolve(url: String, headers: Map<String, String> = emptyMap()): String =
        withContext(Dispatchers.IO) {
            client.newCall(Request.Builder().url(url).withHeaders(headers).build()).execute().use { resp ->
                resp.request.url.toString()
            }
        }

    suspend fun bitmap(
        url: String,
        headers: Map<String, String> = emptyMap(),
        maxWidth: Int = 640
    ): Bitmap? = withContext(Dispatchers.IO) {
        runCatching {
            client.newCall(Request.Builder().url(url).withHeaders(headers).build()).execute().use { resp ->
                val bytes = resp.body?.bytes()
                if (bytes == null) {
                    null
                } else {
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                    var sample = 1
                    while (bounds.outWidth / sample > maxWidth * 2) sample *= 2
                    BitmapFactory.decodeByteArray(
                        bytes, 0, bytes.size,
                        BitmapFactory.Options().apply { inSampleSize = sample }
                    )
                }
            }
        }.getOrNull()
    }

    suspend fun downloadToFile(
        url: String,
        headers: Map<String, String>,
        target: File,
        onProgress: (Float, String) -> Unit
    ): File = withContext(Dispatchers.IO) {
        dlClient.newCall(Request.Builder().url(url).withHeaders(headers).build()).execute().use { resp ->
            if (!resp.isSuccessful) throw ParseError("下载失败 HTTP ${resp.code}")
            val body = resp.body ?: throw ParseError("响应内容为空")
            val total = body.contentLength()
            body.byteStream().use { input ->
                FileOutputStream(target).use { out ->
                    val buf = ByteArray(128 * 1024)
                    var done = 0L
                    var lastTick = 0L
                    while (true) {
                        kotlinx.coroutines.currentCoroutineContext().ensureActive()
                        val n = input.read(buf)
                        if (n <= 0) break
                        out.write(buf, 0, n)
                        done += n
                        val now = System.currentTimeMillis()
                        if (now - lastTick > 200L) {
                            lastTick = now
                            val p = if (total > 0) done.toFloat() / total else 0f
                            onProgress(
                                p,
                                if (total > 0) "${fmtSize(done)} / ${fmtSize(total)}" else fmtSize(done)
                            )
                        }
                    }
                }
            }
        }
        target
    }
}

/** 单次解析会话用的轻量内存 CookieJar：不持久化、不落盘，进程结束即消失 */
class MemoryCookieJar : okhttp3.CookieJar {
    private val store = HashMap<String, MutableList<okhttp3.Cookie>>()

    @Synchronized
    override fun saveFromResponse(url: okhttp3.HttpUrl, cookies: List<okhttp3.Cookie>) {
        val list = store.getOrPut(url.host) { mutableListOf() }
        cookies.forEach { c ->
            list.removeAll { it.name == c.name }
            list.add(c)
        }
    }

    @Synchronized
    override fun loadForRequest(url: okhttp3.HttpUrl): List<okhttp3.Cookie> {
        val now = System.currentTimeMillis()
        val out = ArrayList<okhttp3.Cookie>()
        store.values.forEach { list ->
            val it = list.iterator()
            while (it.hasNext()) {
                val c = it.next()
                if (c.expiresAt < now) { it.remove(); continue }
                val d = c.domain.removePrefix(".")
                if (url.host == d || url.host.endsWith(".$d")) out.add(c)
            }
        }
        return out.distinctBy { it.name }
    }
}

suspend fun sessionText(
    url: String,
    headers: Map<String, String>,
    jar: okhttp3.CookieJar
): Pair<String, String> = withContext(Dispatchers.IO) {
    val c = Net.client.newBuilder().cookieJar(jar).build()
    val b = okhttp3.Request.Builder().url(url)
    headers.forEach { (k, v) -> b.header(k, v) }
    c.newCall(b.build()).execute().use { resp ->
        if (!resp.isSuccessful) throw ParseError("请求失败 HTTP ${resp.code}")
        Pair(resp.request.url.toString(), resp.body?.string() ?: "")
    }
}

suspend fun sessionPost(
    url: String,
    body: String,
    contentType: String,
    headers: Map<String, String>,
    jar: okhttp3.CookieJar? = null
): String = withContext(Dispatchers.IO) {
    val bld = Net.client.newBuilder()
    if (jar != null) bld.cookieJar(jar)
    val b = okhttp3.Request.Builder().url(url)
        .post(body.toRequestBody(contentType.toMediaType()))
    headers.forEach { (k, v) -> b.header(k, v) }
    bld.build().newCall(b.build()).execute().use { resp ->
        if (!resp.isSuccessful) throw ParseError("请求失败 HTTP ${resp.code}")
        resp.body?.string() ?: ""
    }
}
