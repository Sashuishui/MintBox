package com.mintbox.app.download

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.mintbox.app.core.fmtSize
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit

class ParseError(message: String) : Exception(message)

object Net {
    const val UA_PC =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"
    const val UA_M =
        "Mozilla/5.0 (iPhone; CPU iPhone OS 17_5 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.5 Mobile/15E148 Safari/604.1"

    val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    private val dlClient: OkHttpClient = client.newBuilder()
        .readTimeout(0, TimeUnit.MILLISECONDS)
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
