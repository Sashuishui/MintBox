package com.mintbox.app.download

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import org.jsoup.Jsoup
import java.io.File
import java.net.URLEncoder
import java.nio.charset.Charset
import java.util.concurrent.TimeUnit
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue

data class TocChapter(val name: String, val url: String)

data class NovelToc(
    val chapters: List<TocChapter>,
    val tocPageUrl: String,
    val title: String,
    val author: String,
    val intro: String,
    val coverUrl: String
)

data class SearchSpec(
    val url: String,
    val method: String,
    val body: String?,
    val headers: Map<String, String>,
    val charset: Charset
)

/**
 * Legado 风格小说书源客户端：搜索、详情/目录、章节正文（含同章节子页拼接）、TXT/EPUB 输出。
 */
object NovelClient {

    private val fetchClient: OkHttpClient by lazy {
        Net.client.newBuilder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    private fun charsetFor(raw: String?): Charset {
        val r = raw?.trim()?.uppercase().orEmpty()
        if (r.isEmpty()) return Charsets.UTF_8
        if (r == "GB2312") return Charset.forName("GBK")
        return runCatching { Charset.forName(r) }.getOrDefault(Charsets.UTF_8)
    }

    /** 纯函数：解析 Legado searchUrl（`url,{method:"POST",body:...,headers:...,charset:...}`） */
    fun buildSearchSpec(source: LegadoSource, query: String): SearchSpec {
        val raw = source.searchUrl.trim()
        val regex = Regex(""",(\s*\{[\s\S]*\})\s*$""")
        val m = regex.find(raw)
        val urlTpl: String
        var method = "GET"
        var bodyTpl: String? = null
        var charsetName: String? = null
        val extraHeaders = mutableMapOf<String, String>()

        if (m != null) {
            urlTpl = raw.substring(0, m.range.first).trim()
            val optsStr = m.groupValues[1]
            val opts = runCatching { JSONObject(optsStr) }
                .recoverCatching { JSONObject(optsStr.replace("'", "\"")) }
                .getOrNull()
            if (opts != null) {
                method = opts.optString("method", "GET").uppercase().ifBlank { "GET" }
                bodyTpl = opts.optString("body").takeIf { it.isNotBlank() && it != "null" }
                charsetName = opts.optString("charset").takeIf { it.isNotBlank() && it != "null" }
                opts.optJSONObject("headers")?.let { ho ->
                    val keys = ho.keys()
                    while (keys.hasNext()) {
                        val k = keys.next()
                        extraHeaders[k] = ho.optString(k)
                    }
                }
            } else {
                urlTplCleanFallback(urlTpl)
            }
        } else {
            urlTpl = raw
        }

        // 书源级 header（JSON 字符串或 Map）
        val sourceHeaders = mutableMapOf<String, String>()
        source.header?.let { h ->
            runCatching {
                val jo = JSONObject(h)
                val keys = jo.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    sourceHeaders[k] = jo.optString(k)
                }
            }
        }

        val cs = charsetFor(charsetName)
        val encKey = URLEncoder.encode(query, cs.name())
        val baseDir = if (source.bookSourceUrl.endsWith("/")) source.bookSourceUrl else source.bookSourceUrl + "/"
        val rawUrlReplaced = urlTpl
            .replace("{{key}}", encKey)
            .replace("{{page}}", "1")
            .replace("{{key.encode}}", encKey)
        val finalUrl = LegadoCss.resolveUrl(baseDir, rawUrlReplaced)
        val finalBody = bodyTpl
            ?.replace("{{key}}", encKey)
            ?.replace("{{page}}", "1")

        val mergedHeaders = LinkedHashMap<String, String>()
        mergedHeaders["User-Agent"] = Net.UA_PC
        sourceHeaders.forEach { (k, v) -> if (v.isNotBlank()) mergedHeaders[k] = v }
        extraHeaders.forEach { (k, v) -> if (v.isNotBlank()) mergedHeaders[k] = v }
        if (method == "POST" && !mergedHeaders.keys.any { it.equals("Content-Type", true) }) {
            mergedHeaders["Content-Type"] = "application/x-www-form-urlencoded; charset=" + cs.name()
        }
        return SearchSpec(finalUrl, method, finalBody, mergedHeaders, cs)
    }

    private fun urlTplCleanFallback(s: String) { /* noop */ }

    /** 纯函数：按 BOM / HTTP 头 / meta charset / UTF-8 回退顺序智能解码网页字节 */
    fun decodeHtml(bytes: ByteArray, contentTypeHeader: String?, charsetHint: String?): String {
        if (bytes.isEmpty()) return ""
        // BOM 检测
        if (bytes.size >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte()) {
            return String(bytes, 3, bytes.size - 3, Charsets.UTF_8)
        }
        if (bytes.size >= 2 && ((bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte()) || (bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()))) {
            return runCatching { String(bytes, Charsets.UTF_16) }.getOrDefault(String(bytes, Charsets.UTF_8))
        }
        // meta charset 从 ISO-8859-1 无损映射字节流中抽取 ASCII 片段
        val asciiHead = String(bytes, 0, minOf(bytes.size, 8192), Charsets.ISO_8859_1)
        val metaCs = Regex("""<meta[^>]*?charset\s*=\s*['"]?\s*([a-zA-Z0-9-]+)""", RegexOption.IGNORE_CASE)
            .find(asciiHead)?.groupValues?.get(1)
        val httpCs = contentTypeHeader?.let {
            Regex("""charset\s*=\s*['"]?([a-zA-Z0-9-]+)""", RegexOption.IGNORE_CASE).find(it)?.groupValues?.get(1)
        }
        val csName = (httpCs ?: metaCs ?: charsetHint).orEmpty()
        val cs = charsetFor(csName)
        val decoded = runCatching { String(bytes, cs) }.getOrElse { String(bytes, Charsets.UTF_8) }
        // 若指定了非 UTF-8 或反向解码产生大量替换字符，尝试 UTF-8 / GB18030 交叉兜底
        if (decoded.count { it == '\uFFFD' } > 5) {
            val u8 = runCatching { String(bytes, Charsets.UTF_8) }.getOrDefault(decoded)
            val gb = runCatching { String(bytes, Charset.forName("GB18030")) }.getOrDefault(decoded)
            return listOf(u8, gb, decoded).minByOrNull { it.count { c -> c == '\uFFFD' } } ?: decoded
        }
        return decoded
    }

    private fun newBuilder(url: String, headers: Map<String, String>): Request.Builder {
        val rb = Request.Builder().url(url).header("User-Agent", Net.UA_PC)
        headers.forEach { (k, v) ->
            if (!k.equals("User-Agent", true)) rb.header(k, v)
        }
        return rb
    }

    private fun fetchHtml(url: String, headers: Map<String, String>, postBody: String? = null, postCharset: Charset = Charsets.UTF_8): Pair<String, String> {
        val rb = newBuilder(url, headers)
        if (postBody != null) {
            val mt = "application/x-www-form-urlencoded; charset=${postCharset.name()}".toMediaType()
            rb.post(postBody.toRequestBody(mt))
        } else {
            rb.get()
        }
        fetchClient.newCall(rb.build()).execute().use { resp ->
            if (!resp.isSuccessful) throw ParseError("书源返回 HTTP ${resp.code}（网站暂时不可达或封禁访问）")
            val bytes = resp.body?.bytes() ?: throw ParseError("书源返回空内容")
            val html = decodeHtml(bytes, resp.header("Content-Type"), postCharset.name())
            return Pair(html, resp.request.url.toString())
        }
    }

    private fun cleanTitle(raw: String): String {
        var s = raw.replace(Regex("""^\s*\[[^\]]{1,16}\]\s*"""), "").trim()
        s = s.replace(Regex("""小说[\u4e00-\u9fa5A-Za-z0-9]{1,12}免费阅读.*$"""), "")
        s = s.replace(Regex("""\s*[-_—]\s*(小说|笔趣|全文|阅读|无弹窗|免费阅读).*$"""), "")
        return s.trim().take(40)
    }

    private fun cleanAuthor(raw: String): String =
        raw.trim().removePrefix("作者：").removePrefix("作者:").replace("作 者：", "").trim().take(40)

    /** 搜索小说书源，返回标准化 BookItem（detailUrl = 书籍详情页地址） */
    suspend fun search(source: LegadoSource, query: String): List<BookItem> = withContext(Dispatchers.IO) {
        val spec = buildSearchSpec(source, query)
        val html: String
        val finalUrl: String
        if (spec.method == "POST") {
            val pair = fetchHtml(spec.url, spec.headers, spec.body.orEmpty(), spec.charset)
            html = pair.first
            finalUrl = pair.second
        } else {
            val pair = fetchHtml(spec.url, spec.headers)
            html = pair.first
            finalUrl = pair.second
        }
        val doc = Jsoup.parse(html, finalUrl)
        val rs = source.ruleSearch
        val items = LegadoCss.select(doc, rs["bookList"].orEmpty())
        val out = LinkedHashMap<String, BookItem>()
        for (el in items) {
            val title = cleanTitle(LegadoCss.getString(el, rs["name"] ?: "tag.a@text"))
            if (title.isBlank()) continue
            val buRule = rs["bookUrl"].orEmpty()
            var bu = if (buRule.isNotBlank()) LegadoCss.getString(el, buRule) else ""
            if (bu.isBlank() && buRule.isNotBlank() && !buRule.contains("@")) {
                bu = LegadoCss.getString(el, "$buRule@href")
            }
            if (bu.isBlank()) bu = LegadoCss.getString(el, "tag.a@href")
            val absUrl = LegadoCss.resolveUrl(finalUrl, bu)
            if (absUrl.isBlank() || !absUrl.startsWith("http")) continue

            val author = cleanAuthor(LegadoCss.getString(el, rs["author"].orEmpty()))
            val covRule = rs["coverUrl"].orEmpty()
            var cover = if (covRule.isNotBlank()) LegadoCss.getString(el, covRule) else ""
            if (cover.isBlank() || cover.startsWith("data:")) {
                val img = el.selectFirst("img")
                cover = img?.attr("data-original").orEmpty().ifBlank { img?.attr("data-src").orEmpty().ifBlank { img?.attr("src").orEmpty() } }
            }
            val coverAbs = LegadoCss.resolveUrl(finalUrl, cover)
            val lastCh = LegadoCss.getString(el, rs["lastChapter"].orEmpty()).trim()
            val intro = LegadoCss.getString(el, rs["intro"].orEmpty()).let {
                it.ifBlank { lastCh }.take(120)
            }
            val book = BookItem(
                source = "legado",
                id = absUrl,
                hash = "",
                title = title,
                author = author.ifBlank { "佚名" },
                language = "中文",
                ext = "txt",
                sizeText = "小说",
                cover = coverAbs,
                detailUrl = absUrl,
                description = intro,
                sourceName = source.bookSourceName,
                sourceKey = source.uniqueKey
            )
            if (!out.containsKey(absUrl)) out[absUrl] = book
        }
        out.values.toList()
    }

    /** 抓取目录（支持 ruleBookInfo.tocUrl 独立目录页与分页 index 链接过滤） */
    suspend fun fetchBookDetail(source: LegadoSource, book: BookItem): NovelToc = withContext(Dispatchers.IO) {
        val startUrl = book.detailUrl.ifBlank { book.id }
        if (!startUrl.startsWith("http")) throw ParseError("书籍详情地址无效")
        val (dHtml, dFinalUrl) = fetchHtml(startUrl, mapOf("Referer" to source.bookSourceUrl))
        val dDoc = Jsoup.parse(dHtml, dFinalUrl)

        // 尝试从详情页提取补充元信息
        val rb = source.ruleBookInfo
        val tName = LegadoCss.getString(dDoc, rb["name"].orEmpty()).trim()
        val tAuthor = LegadoCss.getString(dDoc, rb["author"].orEmpty()).trim()
        val tIntro = LegadoCss.getString(dDoc, rb["intro"].orEmpty()).trim()

        var tocUrl = dFinalUrl
        var tDoc = dDoc
        val tocRule = rb["tocUrl"].orEmpty().trim()
        if (tocRule.isNotEmpty()) {
            var tv = LegadoCss.getString(dDoc, tocRule)
            if (tv.isBlank() && !tocRule.contains("@")) tv = LegadoCss.getString(dDoc, "$tocRule@href")
            val tvAbs = LegadoCss.resolveUrl(dFinalUrl, tv)
            if (tvAbs.startsWith("http") && tvAbs.substringBefore('#') != dFinalUrl.substringBefore('#')) {
                runCatching {
                    val (h2, u2) = fetchHtml(tvAbs, mapOf("Referer" to dFinalUrl))
                    tocUrl = u2
                    tDoc = Jsoup.parse(h2, u2)
                }
            }
        }

        fun parseChaptersFrom(doc: org.jsoup.nodes.Document, pageUrl: String): List<TocChapter> {
            val listRule = source.ruleToc["chapterList"].orEmpty().ifBlank { "#chapterlist li" }
            val cnRule = source.ruleToc["chapterName"].orEmpty()
            val cuRule = source.ruleToc["chapterUrl"].orEmpty()
            val seen = HashSet<String>()
            val res = ArrayList<TocChapter>()
            val els = LegadoCss.select(doc, listRule)
            for (c in els) {
                var cn = if (cnRule.isNotBlank()) LegadoCss.getString(c, cnRule) else c.text().trim()
                cn = cn.trim().replace(Regex("""\s+"""), " ")
                var rawUrl: String
                if (cuRule == "href") {
                    rawUrl = c.attr("href")
                    if (rawUrl.isBlank()) rawUrl = LegadoCss.getString(c, "tag.a@href")
                } else if (cuRule.isNotBlank()) {
                    rawUrl = LegadoCss.getString(c, cuRule)
                    if (rawUrl.isBlank() && !cuRule.contains("@")) rawUrl = LegadoCss.getString(c, "$cuRule@href")
                } else {
                    rawUrl = c.attr("href").ifBlank { LegadoCss.getString(c, "tag.a@href") }
                }
                val lowRaw = rawUrl.trim().lowercase()
                if (cn.isBlank() || lowRaw.isBlank() || lowRaw == ".html" || lowRaw == "/" || lowRaw.startsWith("#") || lowRaw.startsWith("javascript")) continue
                if (Regex("""(^|/)index(_\d+)?\.html?""", RegexOption.IGNORE_CASE).containsMatchIn(lowRaw)) continue
                val abs = LegadoCss.resolveUrl(pageUrl, rawUrl.trim())
                if (abs.isBlank() || !abs.startsWith("http")) continue
                if (seen.add(abs)) res.add(TocChapter(cn.take(80), abs))
            }
            return res
        }

        var chapters = parseChaptersFrom(tDoc, tocUrl)
        // 独立目录页若未取到，回退详情页
        if (chapters.isEmpty() && tocUrl != dFinalUrl) {
            chapters = parseChaptersFrom(dDoc, dFinalUrl)
            if (chapters.isNotEmpty()) {
                tocUrl = dFinalUrl
                tDoc = dDoc
            }
        }
        if (chapters.isEmpty()) throw ParseError("未解析到章节目录，可能是书源规则失效或页面结构变化")

        val cover = book.cover.ifBlank {
            val cr = rb["coverUrl"].orEmpty()
            if (cr.isNotBlank()) LegadoCss.resolveUrl(dFinalUrl, LegadoCss.getString(dDoc, cr)) else ""
        }
        NovelToc(
            chapters = chapters,
            tocPageUrl = tocUrl,
            title = cleanTitle(tName).ifBlank { cleanTitle(book.title) }.ifBlank { book.title.take(40) },
            author = cleanAuthor(tAuthor).ifBlank { book.author },
            intro = tIntro.ifBlank { book.description },
            coverUrl = cover
        )
    }

    /** 判断两个地址是否属于同一章的子分页（`xxx.html` → `xxx_2.html`，而非下一章 `xxx+1.html`） */
    fun isSameChapterSubPage(curUrl: String, nextUrl: String): Boolean {
        if (nextUrl.isBlank() || curUrl == nextUrl) return false
        fun fileOf(u: String): String {
            val path = u.substringBefore('?').substringBefore('#')
            val f = path.substringAfterLast('/')
            return f.replace(Regex("""_\d+(?=\.html?$|$)"""), "")
        }
        fun hasSuffix(u: String): Boolean = Regex("""_\d+(?=\.html?$|$)""").containsMatchIn(u.substringBefore('?').substringBefore('#'))
        val cf = fileOf(curUrl)
        val nf = fileOf(nextUrl)
        if (cf.isBlank() || cf != nf) return false
        return hasSuffix(curUrl) || hasSuffix(nextUrl)
    }

    /** 抓取单章正文（自动拼接同章节后续 _2、_3 子页） */
    suspend fun fetchChapterText(source: LegadoSource, chapterUrl: String, referer: String): String = withContext(Dispatchers.IO) {
        var curUrl = chapterUrl
        var page = 0
        val visited = HashSet<String>()
        val parts = ArrayList<String>()
        val nextRule = source.ruleContent["nextContentUrl"].orEmpty().trim()

        while (page < 6 && curUrl.isNotBlank() && visited.add(curUrl)) {
            ensureActive()
            val (html, finalUrl) = fetchHtml(curUrl, mapOf("Referer" to referer))
            val doc = Jsoup.parse(html, finalUrl)
            val text = LegadoCss.getContentText(doc, source.ruleContent)
            if (text.isNotBlank()) parts.add(text)
            page++
            if (nextRule.isBlank()) break
            var nextHref = LegadoCss.getString(doc, nextRule)
            if (nextHref.isBlank() && !nextRule.contains("@")) nextHref = LegadoCss.getString(doc, "$nextRule@href")
            val nextAbs = LegadoCss.resolveUrl(finalUrl, nextHref)
            if (!isSameChapterSubPage(curUrl, nextAbs)) break
            curUrl = nextAbs
            delay(180)
        }
        val joined = parts.joinToString("\n")
        if (joined.isBlank()) throw ParseError("正文为空（规则失效或页面为验证码页）")
        joined
    }

    /** 纯 Kotlin 生成标准 UTF-8 TXT 文件 */
    fun writeTxtFile(title: String, author: String, chapters: List<Pair<String, String>>, file: File) {
        file.parentFile?.mkdirs()
        val sb = StringBuilder()
        sb.append(title).append("\n\n作者：").append(author).append("\n\n")
        for ((cn, body) in chapters) {
            sb.append(cn.trim()).append("\n\n").append(body.trim()).append("\n\n")
        }
        file.writeText(sb.toString(), Charsets.UTF_8)
    }

    private fun xmlEsc(s: String): String = s
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")

    /** 纯 Kotlin 生成标准 EPUB3 电子书（mimetype STORED 首条 + OPF + nav + 章节 xhtml） */
    fun writeEpubFile(title: String, author: String, chapters: List<Pair<String, String>>, file: File) {
        file.parentFile?.mkdirs()
        ZipOutputStream(file.outputStream().buffered()).use { zos ->
            fun putStr(name: String, content: String, stored: Boolean = false) {
                val bytes = content.toByteArray(Charsets.UTF_8)
                val entry = ZipEntry(name)
                if (stored) {
                    val crc = CRC32()
                    crc.update(bytes)
                    entry.method = ZipEntry.STORED
                    entry.size = bytes.size.toLong()
                    entry.crc = crc.value
                    entry.time = 0L
                }
                zos.putNextEntry(entry)
                zos.write(bytes)
                zos.closeEntry()
            }

            // 1. mimetype 必须第一条且不压缩
            putStr("mimetype", "application/epub+zip", stored = true)

            // 2. container.xml
            putStr(
                "META-INF/container.xml",
                """<?xml version="1.0" encoding="UTF-8"?>""" +
                    """<container version="1.0" xmlns="urn:oasis:names:tc:opendocument:xmlns:container">""" +
                    """<rootfiles><rootfile full-path="OEBPS/content.opf" media-type="application/oebps-package+xml"/></rootfiles></container>"""
            )

            val stamp = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", java.util.Locale.US)
                .apply { timeZone = java.util.TimeZone.getTimeZone("UTC") }
                .format(java.util.Date())
            val uid = "mintbox-" + Integer.toHexString(title.hashCode())

            val manifest = StringBuilder()
            val spine = StringBuilder()
            val navList = StringBuilder()
            manifest.append("""<item id="nav" href="nav.xhtml" media-type="application/xhtml+xml" properties="nav"/>""")

            chapters.forEachIndexed { i, (cn, body) ->
                val idx = i + 1
                val href = "ch_$idx.xhtml"
                manifest.append("""<item id="ch$idx" href="$href" media-type="application/xhtml+xml"/>""")
                spine.append("""<itemref idref="ch$idx"/>""")
                navList.append("""<li><a href="$href">${xmlEsc(cn.trim())}</a></li>""")

                val paras = body.split('\n').map { it.trim() }.filter { it.isNotEmpty() }
                val bodyXml = paras.joinToString("\n") { "<p>${xmlEsc(it)}</p>" }
                val safeTitle = xmlEsc(cn.trim())
                putStr(
                    "OEBPS/$href",
                    """<?xml version="1.0" encoding="UTF-8"?>""" +
                        """<!DOCTYPE html><html xmlns="http://www.w3.org/1999/xhtml"><head><meta charset="utf-8"/><title>$safeTitle</title></head>""" +
                        """<body><h2>$safeTitle</h2>$bodyXml</body></html>"""
                )
            }

            putStr(
                "OEBPS/nav.xhtml",
                """<?xml version="1.0" encoding="UTF-8"?>""" +
                    """<!DOCTYPE html><html xmlns="http://www.w3.org/1999/xhtml" xmlns:epub="http://www.idpf.org/2007/ops">""" +
                    """<head><meta charset="utf-8"/><title>目录</title></head><body><nav epub:type="toc"><h1>目录</h1><ol>$navList</ol></nav></body></html>"""
            )

            putStr(
                "OEBPS/content.opf",
                """<?xml version="1.0" encoding="UTF-8"?>""" +
                    """<package xmlns="http://www.idpf.org/2007/opf" version="3.0" unique-identifier="bookid">""" +
                    """<metadata xmlns:dc="http://purl.org/dc/elements/1.1/">""" +
                    """<dc:identifier id="bookid">$uid</dc:identifier>""" +
                    """<dc:title>${xmlEsc(title)}</dc:title>""" +
                    """<dc:creator>${xmlEsc(author)}</dc:creator>""" +
                    """<dc:language>zh-CN</dc:language>""" +
                    """<meta property="dcterms:modified">$stamp</meta>""" +
                    """</metadata><manifest>$manifest</manifest><spine>$spine</spine></package>"""
            )
        }
    }
}

/**
 * 批量抓取小说章节并生成 EPUB 或 TXT 文件（供 DownloadCenter.submitDoc 调用）。
 * - 每批 3 章并发、保持章节原顺序；批次间短延时与协程取消检查；单章失败容忍
 */
suspend fun buildNovelToFile(
    source: LegadoSource,
    title: String,
    author: String,
    toc: List<TocChapter>,
    limit: Int,
    formatEpub: Boolean,
    outFile: File,
    onProgress: (Float, String) -> Unit
): File {
    val selected = if (limit <= 0) toc else toc.take(limit)
    if (selected.isEmpty()) throw ParseError("目录为空，无法下载")
    val total = selected.size
    val results = java.util.concurrent.ConcurrentHashMap<Int, Pair<String, String>>()
    var doneCount = 0

    for (batch in selected.withIndex().toList().chunked(3)) {
        kotlinx.coroutines.coroutineScope {
            val deferred = batch.map { (idx, ch) ->
                async(Dispatchers.IO) {
                    val txt = try {
                        NovelClient.fetchChapterText(source, ch.url, ch.url)
                    } catch (ce: kotlinx.coroutines.CancellationException) {
                        throw ce
                    } catch (_: Exception) {
                        null
                    }
                    if (txt != null) results[idx] = Pair(ch.name, txt)
                }
            }
            deferred.awaitAll()
        }
        doneCount += batch.size
        val okNow = results.size
        onProgress(
            (doneCount.toFloat() / total) * 0.95f,
            "正在抓取 $doneCount/$total 章（成功 $okNow）"
        )
        kotlinx.coroutines.delay(150)
    }

    val okChapters = (0 until total).mapNotNull { results[it] }
    if (okChapters.isEmpty()) throw ParseError("章节全部抓取失败，请修改书源规则或换其他源")
    val failedCount = total - okChapters.size
    onProgress(0.97f, "正在生成电子书文件…")
    if (formatEpub) {
        NovelClient.writeEpubFile(title, author, okChapters, outFile)
    } else {
        NovelClient.writeTxtFile(title, author, okChapters, outFile)
    }
    BookParsers.validateBookFile(outFile)
    val note = if (failedCount > 0) "已生成（含 ${okChapters.size} 章，${failedCount} 章抓取失败已跳过）" else "已生成 ${okChapters.size} 章"
    onProgress(1f, note)
    return outFile
}
