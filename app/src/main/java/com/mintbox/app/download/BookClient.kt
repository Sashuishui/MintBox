package com.mintbox.app.download

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Headers.Companion.toHeaders
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.MediaType.Companion.toMediaType
import java.io.File
import java.io.FileOutputStream
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class AnnaDownloadPlan(
    val directUrls: List<String>,
    val pageUrls: List<String>,
    val detailUrl: String
)

object BookClient {

    private val zlibCandidates = listOf(
        "https://z-lib.gd",
        "https://z-lib.gl",
        "https://z-lib.by",
        "https://zlib.bz",
        "https://z-library.qa",
        "https://z-library.website",
        "https://article.sk",
        "https://z-library.sk"
    )

    @Volatile
    var lastGoodZlibDomain: String = ""

    private val bookHttp: OkHttpClient
        get() = Net.client.newBuilder()
            .connectTimeout(11, TimeUnit.SECONDS)
            .readTimeout(18, TimeUnit.SECONDS)
            .build()

    private fun normalizeOrigin(raw: String): String {
        var s = raw.trim()
        if (s.isEmpty()) return s
        if (!s.startsWith("http://") && !s.startsWith("https://")) s = "https://$s"
        return s.trimEnd('/')
    }

    private fun encodeForm(params: Map<String, String>): String {
        return params.entries.joinToString("&") { (k, v) ->
            "${URLEncoder.encode(k, "UTF-8")}=${URLEncoder.encode(v, "UTF-8")}"
        }
    }

    private fun zlibAuthHeaders(): MutableMap<String, String> {
        val h = mutableMapOf(
            "User-Agent" to Net.UA_PC,
            "Accept" to "application/json",
            "source" to "android"
        )
        val uid = Pref.zlibUid
        val ukey = Pref.zlibUkey
        if (uid.isNotEmpty() && ukey.isNotEmpty()) {
            h["remix-userid"] = uid
            h["remix-userkey"] = ukey
            h["Cookie"] = "remix_userid=$uid; remix_userkey=$ukey"
        }
        return h
    }

    private fun executeString(req: Request): Pair<Int, String> {
        bookHttp.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            return Pair(resp.code, body)
        }
    }

    private fun looksLikeChallenge(code: Int, body: String): Boolean {
        if (body.trimStart().startsWith("{")) return false
        val head = body.take(6000)
        return code == 503 || code == 403 || code == 517 ||
            head.contains("DiamWall", true) || head.contains("challenge", true) || head.contains("__ddg")
    }

    /** 从单个镜像尝试 EAPI 搜索 */
    private fun zlibSearchOnce(domain: String, query: String, ext: String): Pair<List<BookItem>, String?> {
        val params = linkedMapOf(
            "message" to query,
            "page" to "1",
            "limit" to "30"
        )
        if (ext.isNotBlank()) params["extensions[]"] = ext.lowercase()
        val bodyForm = encodeForm(params).toRequestBody("application/x-www-form-urlencoded; charset=utf-8".toMediaType())
        val req = Request.Builder()
            .url("$domain/eapi/book/search")
            .headers(zlibAuthHeaders().toHeaders())
            .post(bodyForm)
            .build()
        val (code, body) = executeString(req)
        if (looksLikeChallenge(code, body)) return Pair(emptyList(), "镜像触发反爬验证 (HTTP $code)")
        if (code !in 200..299 && !body.trimStart().startsWith("{")) return Pair(emptyList(), "HTTP $code")
        val (books, err) = BookParsers.parseZlibSearchJson(body, domain)
        if (err != null) {
            val mapped = when {
                err.equals("Please login", true) -> "该镜像要求登录后搜索"
                else -> err
            }
            return Pair(books, mapped)
        }
        return Pair(books, null)
    }

    data class ZlibSearchOutcome(val books: List<BookItem>, val usedDomain: String)

    suspend fun zlibSearch(query: String, extFilter: String): ZlibSearchOutcome = withContext(Dispatchers.IO) {
        val userDomain = normalizeOrigin(Pref.zlibDomain)
        val ordered = LinkedHashSet<String>()
        if (userDomain.isNotBlank()) ordered.add(userDomain)
        if (lastGoodZlibDomain.isNotBlank()) ordered.add(lastGoodZlibDomain)
        ordered.addAll(zlibCandidates)

        val failures = mutableListOf<String>()
        for (domain in ordered) {
            try {
                val (books, err) = zlibSearchOnce(domain, query, extFilter)
                if (err == null) {
                    lastGoodZlibDomain = domain
                    return@withContext ZlibSearchOutcome(books, domain)
                }
                failures.add("${runCatching { java.net.URI(domain).host }.getOrDefault(domain)}: $err")
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                failures.add("${runCatching { java.net.URI(domain).host }.getOrDefault(domain)}: ${e.javaClass.simpleName}")
            }
        }
        throw ParseError(
            "Z-Library 搜索未能连通（大陆直连需科学上网/代理；若已开启代理请在「我的 → 配置」中确认代理地址）。\n" +
                (failures.take(2).joinToString("\n").take(140))
        )
    }

    data class ZlibLoginOutcome(val ok: Boolean, val message: String, val domain: String)

    suspend fun zlibLogin(email: String, password: String, domainInput: String): ZlibLoginOutcome = withContext(Dispatchers.IO) {
        if (email.isBlank() || password.isBlank()) return@withContext ZlibLoginOutcome(false, "请填写邮箱和密码", domainInput)
        val domain = normalizeOrigin(domainInput.ifBlank { Pref.zlibDomain }).ifBlank { "https://z-lib.gd" }
        val params = mapOf("email" to email.trim(), "password" to password)
        val form = encodeForm(params).toRequestBody("application/x-www-form-urlencoded; charset=utf-8".toMediaType())
        val req = Request.Builder().url("$domain/eapi/user/login")
            .headers(zlibAuthHeaders().toHeaders())
            .post(form).build()
        try {
            val (code, body) = executeString(req)
            if (looksLikeChallenge(code, body)) {
                return@withContext ZlibLoginOutcome(false, "登录接口触发反爬验证（HTTP $code），可换镜像重试", domain)
            }
            val r = BookParsers.parseZlibLoginJson(body)
            if (r.success) {
                Pref.zlibUid = r.uid
                Pref.zlibUkey = r.ukey
                Pref.zlibEmail = email.trim()
                Pref.zlibPassword = password
                Pref.zlibDomain = domain
                lastGoodZlibDomain = domain
                ZlibLoginOutcome(true, "登录成功，下载凭证已保存在本机", domain)
            } else {
                ZlibLoginOutcome(false, "登录失败：${r.error}", domain)
            }
        } catch (e: Exception) {
            ZlibLoginOutcome(false, "连接登录接口失败：${e.message?.take(50) ?: e.javaClass.simpleName}（可换镜像或检查代理）", domain)
        }
    }

    /** 从官方 /eapi/info/domains 发现域名并并发验证哪些 EAPI 可直接应答 */
    suspend fun zlibDiscoverMirrors(): List<String> = coroutineScope {
        val seeds = LinkedHashSet<String>()
        val userD = normalizeOrigin(Pref.zlibDomain)
        if (userD.isNotBlank()) seeds.add(userD)
        seeds.addAll(zlibCandidates)
        val discovered = LinkedHashSet<String>()
        for (s in seeds) {
            try {
                val req = Request.Builder().url("$s/eapi/info/domains")
                    .headers((mapOf("source" to "android", "Accept" to "application/json", "User-Agent" to Net.UA_PC)).toHeaders())
                    .build()
                val (code, body) = executeString(req)
                if (code == 200 && body.trimStart().startsWith("{")) {
                    discovered.addAll(BookParsers.parseZlibDomainsJson(body))
                    break
                }
            } catch (_: Exception) {
            }
        }
        val toProbe = (seeds + discovered).distinct().take(14)
        val results = toProbe.map { d ->
            async(Dispatchers.IO) {
                try {
                    val req = Request.Builder().url("$d/eapi/info/domains")
                        .headers((mapOf("source" to "android", "Accept" to "application/json", "User-Agent" to Net.UA_PC)).toHeaders())
                        .build()
                    val (code, body) = executeString(req)
                    if (code == 200 && body.trimStart().startsWith("{") && body.contains("\"success\":1")) d else null
                } catch (_: Exception) {
                    null
                }
            }
        }
        results.mapNotNull { it.await() }
    }

    private fun streamBodyToFile(
        url: String,
        headers: Map<String, String>,
        target: File,
        onProgress: (Float, String) -> Unit
    ) {
        val req = Request.Builder().url(url)
        headers.forEach { (k, v) -> req.header(k, v) }
        val dlClient = Net.client.newBuilder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(40, TimeUnit.SECONDS)
            .build()
        dlClient.newCall(req.build()).execute().use { resp ->
            if (!resp.isSuccessful) throw ParseError("下载失败 HTTP ${resp.code}")
            val ctype = resp.header("Content-Type").orEmpty().lowercase()
            val body = resp.body ?: throw ParseError("服务器返回空内容")
            if (ctype.contains("text/html")) throw ParseError("返回了网页而非电子书（可能登录失效或链接过期）")
            val total = body.contentLength()
            body.byteStream().use { input ->
                FileOutputStream(target).use { out ->
                    val buf = ByteArray(128 * 1024)
                    var done = 0L
                    var last = 0L
                    while (true) {
                        val n = input.read(buf)
                        if (n <= 0) break
                        out.write(buf, 0, n)
                        done += n
                        val now = System.currentTimeMillis()
                        if (now - last > 200L) {
                            last = now
                            val pct = if (total > 0) done.toFloat() / total else 0f
                            val msg = if (total > 0) "下载中 ${(pct * 100).toInt()}%" else "已下载 ${done / 1024} KB"
                            onProgress(pct, msg)
                        }
                    }
                }
            }
        }
    }

    private fun freshBookTmp(context: Context, tag: String, ext: String): File {
        val dir = File(context.cacheDir, "book_dl").apply { mkdirs() }
        return File(dir, "${tag}_${System.currentTimeMillis()}.$ext")
    }

    /**
     * Z-Library EAPI 下载：/file 拿 downloadLink（或直接流），下载后做文件头魔数校验。
     */
    suspend fun downloadZlibBook(
        context: Context,
        book: BookItem,
        onProgress: (Float, String) -> Unit
    ): File = withContext(Dispatchers.IO) {
        if (Pref.zlibUid.isBlank() || Pref.zlibUkey.isBlank()) {
            throw ParseError("下载需先登录 Z-Library 账号（在「我的 → 配置」中登录，或点「网页」用浏览器下载）")
        }
        val ext = book.ext.lowercase().ifBlank { "epub" }
        val tmp = freshBookTmp(context, "zlib_${book.id}", ext)
        try {
            val preferred = lastGoodZlibDomain.ifBlank { normalizeOrigin(Pref.zlibDomain) }.ifBlank { "https://z-lib.gd" }
            onProgress(0f, "正在解析官方下载直链…")
            val fileApiUrl = "$preferred/eapi/book/${book.id}/${book.hash}/file"
            val req = Request.Builder().url(fileApiUrl)
                .headers(zlibAuthHeaders().toHeaders())
                .build()

            var directLink: String? = null
            var servedDirectFile = false
            bookHttp.newCall(req).execute().use { resp ->
                val rawBody = resp.body
                val ctype = rawBody?.contentType()?.toString().orEmpty().lowercase()
                if (resp.isSuccessful && !ctype.contains("json") && !ctype.contains("text/html") && ctype.isNotBlank()) {
                    // 少数镜像直接流式返回文件
                    servedDirectFile = true
                    if (rawBody == null) throw ParseError("文件响应为空")
                    rawBody.byteStream().use { input ->
                        FileOutputStream(tmp).use { input.copyTo(it) }
                    }
                } else {
                    val text = rawBody?.string().orEmpty()
                    if (!text.trimStart().startsWith("{")) {
                        if (looksLikeChallenge(resp.code, text)) throw ParseError("下载接口触发站点反爬验证，请更换镜像或稍后重试")
                        throw ParseError("获取下载链接失败 (HTTP ${resp.code})")
                    }
                    val (link, err) = BookParsers.parseZlibFileJson(text)
                    if (link == null) {
                        val friendly = when {
                            err?.contains("login", true) == true -> "登录已失效，请在「我的 → 配置」重新登录（或点「网页」浏览器下载）"
                            else -> "获取下载链接失败：$err"
                        }
                        throw ParseError(friendly)
                    }
                    directLink = link
                }
            }

            if (!servedDirectFile) {
                val link = directLink ?: throw ParseError("未获得下载链接")
                streamBodyToFile(link, zlibAuthHeaders() + mapOf("Referer" to "$preferred/"), tmp, onProgress)
            } else {
                onProgress(0.98f, "校验文件完整性…")
            }
            BookParsers.validateBookFile(tmp)
            onProgress(1f, "文件校验通过")
            tmp
        } catch (e: Exception) {
            tmp.delete()
            throw e
        }
    }

    // ================= 安娜的档案 =================

    suspend fun annasSearch(query: String, extFilter: String): Pair<List<BookItem>, String> = withContext(Dispatchers.IO) {
        val mirror = normalizeOrigin(Pref.annasMirror).ifBlank { "https://annas-archive.gd" }
        var url = "$mirror/search?q=${URLEncoder.encode(query, "UTF-8")}"
        if (extFilter.isNotBlank()) url += "&ext=${URLEncoder.encode(extFilter.lowercase(), "UTF-8")}"
        val html = try {
            val req = Request.Builder().url(url)
                .header("User-Agent", Net.UA_PC)
                .header("Accept", "text/html,application/xhtml+xml")
                .build()
            bookHttp.newCall(req).execute().use { resp ->
                val text = resp.body?.string().orEmpty()
                if (resp.code != 200) {
                    if (looksLikeChallenge(resp.code, text)) throw AnnaSiteStatusException("challenge", "镜像返回反爬验证页（HTTP ${resp.code}），可换镜像或稍后重试")
                    // 部分官方域名 /search 直接返回 404，而根路径仍展示官方停服公告或停放说明，回查根路径精确归类
                    val rootHtml = runCatching {
                        val rreq = Request.Builder().url("$mirror/").header("User-Agent", Net.UA_PC).header("Accept", "text/html").build()
                        bookHttp.newCall(rreq).execute().use { it.body?.string().orEmpty() }
                    }.getOrNull()
                    if (!rootHtml.isNullOrBlank()) {
                        try {
                            BookParsers.parseAnnasSearchHtml(rootHtml, mirror)
                        } catch (st: AnnaSiteStatusException) {
                            throw st
                        }
                    }
                    throw ParseError("安娜的档案镜像返回 HTTP ${resp.code}")
                }
                text
            }
        } catch (e: AnnaSiteStatusException) {
            throw e
        } catch (e: ParseError) {
            throw e
        } catch (e: Exception) {
            throw ParseError("无法连接镜像（$mirror）：${e.javaClass.simpleName}。海外站点通常需代理/VPN，可在「我的 → 配置」配置代理或填写其他存活镜像。")
        }
        Pair(BookParsers.parseAnnasSearchHtml(html, mirror), mirror)
    }

    suspend fun annasPrepareDownload(book: BookItem): AnnaDownloadPlan = withContext(Dispatchers.IO) {
        val mirror = normalizeOrigin(Pref.annasMirror).ifBlank { "https://annas-archive.gd" }
        val page = book.detailUrl.ifBlank { "$mirror/md5/${book.id}" }
        val html = try {
            val req = Request.Builder().url(page).header("User-Agent", Net.UA_PC).build()
            bookHttp.newCall(req).execute().use { resp ->
                val text = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) throw ParseError("打开详情页失败 HTTP ${resp.code}")
                text
            }
        } catch (e: ParseError) {
            throw e
        } catch (e: Exception) {
            throw ParseError("详情页无法访问：${e.message?.take(50) ?: "网络错误"}。可点「网页」在浏览器中尝试。")
        }
        if (html.take(10000).contains("The end of Anna's Archive")) {
            throw AnnaSiteStatusException("shutdown", "安娜的档案官方已停服，该详情页仅显示停服公告。")
        }
        val links = BookParsers.parseAnnasDetailLinks(html, mirror)
        val pageUrls = links.slowPages.ifEmpty { listOf(page) }
        AnnaDownloadPlan(links.directUrls, pageUrls, page)
    }

    suspend fun downloadFromDirectUrl(
        context: Context,
        directUrl: String,
        ext: String,
        headers: Map<String, String>,
        onProgress: (Float, String) -> Unit
    ): File = withContext(Dispatchers.IO) {
        val tmp = freshBookTmp(context, "anna", ext)
        try {
            streamBodyToFile(directUrl, headers + mapOf("User-Agent" to Net.UA_PC), tmp, onProgress)
            BookParsers.validateBookFile(tmp)
            onProgress(1f, "文件校验通过")
            tmp
        } catch (e: Exception) {
            tmp.delete()
            throw e
        }
    }
}
