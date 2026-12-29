package com.mintbox.app.download

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

/**
 * 搜索联网编排：带超时控制与平台 Cookie 会话预热，失败抛出可读 ParseError。
 */
object SearchClient {

    private val searchClient: OkHttpClient
        get() = Net.client.newBuilder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(14, TimeUnit.SECONDS)
            .build()

    private val pcHeaders = mapOf(
        "User-Agent" to Net.UA_PC,
        "Accept-Language" to "zh-CN,zh;q=0.9,en;q=0.8"
    )

    private fun httpGet(url: String, headers: Map<String, String>, jar: okhttp3.CookieJar? = null): String {
        val c = if (jar != null) searchClient.newBuilder().cookieJar(jar).build() else searchClient
        val b = Request.Builder().url(url)
        headers.forEach { (k, v) -> b.header(k, v) }
        c.newCall(b.build()).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) throw ParseError("HTTP ${resp.code}（${hostLabel(url)}）")
            return body
        }
    }

    private fun hostLabel(url: String): String = runCatching { java.net.URI(url).host }.getOrNull() ?: "站点"

    private fun encode(s: String): String = URLEncoder.encode(s, "UTF-8")

    suspend fun searchBili(keyword: String): List<MediaSearchItem> = withContext(Dispatchers.IO) {
        val jar = MemoryCookieJar()
        runCatching { httpGet("https://www.bilibili.com/", pcHeaders, jar) }
        val url = "https://api.bilibili.com/x/web-interface/search/type?search_type=video&keyword=${encode(keyword)}&page=1&order=totalrank"
        val h = pcHeaders + mapOf("Referer" to "https://search.bilibili.com/")
        val body = httpGet(url, h, jar)
        val (list, err) = SearchParsers.parseBiliSearchJson(body)
        if (err != null) throw ParseError(if (err.contains("风控") || err.contains("-412")) "B站搜索触发风控，请稍后重试或切换平台" else err)
        list
    }

    suspend fun searchBingImages(keyword: String): List<MediaSearchItem> = withContext(Dispatchers.IO) {
        val jar = MemoryCookieJar()
        runCatching { httpGet("https://www.bing.com/", pcHeaders, jar) }
        val url = "https://www.bing.com/images/search?q=${encode(keyword)}&form=HDRSC2&first=1&count=35"
        val html = httpGet(url, pcHeaders + mapOf("Referer" to "https://www.bing.com/"), jar)
        SearchParsers.parseBingImagesHtml(html)
    }

    suspend fun searchBingVideos(keyword: String, platformHint: String = ""): List<MediaSearchItem> = withContext(Dispatchers.IO) {
        val jar = MemoryCookieJar()
        runCatching { httpGet("https://www.bing.com/", pcHeaders, jar) }
        val q = if (platformHint.isBlank()) keyword else "$keyword $platformHint"
        val url = "https://www.bing.com/videos/search?q=${encode(q)}&form=QBVP&first=1&count=35"
        val html = httpGet(url, pcHeaders + mapOf("Referer" to "https://www.bing.com/"), jar)
        SearchParsers.parseBingVideosHtml(html)
    }

    suspend fun searchYoutube(keyword: String): List<MediaSearchItem> = withContext(Dispatchers.IO) {
        val url = "https://www.youtube.com/results?search_query=${encode(keyword)}"
        val html = try {
            httpGet(url, mapOf("User-Agent" to Net.UA_PC, "Accept-Language" to "zh-CN,zh;q=0.9,en;q=0.8"))
        } catch (e: ParseError) {
            throw e
        } catch (e: Exception) {
            throw ParseError("YouTube 当前网络不可达（大陆直连需开启代理/VPN）：${e.javaClass.simpleName}")
        }
        val list = SearchParsers.parseYoutubeSearchHtml(html)
        if (list.isEmpty()) throw ParseError("YouTube 未返回可解析视频（可能需登录验证或页面结构变更）")
        list
    }
}
