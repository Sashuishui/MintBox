package com.mintbox.app.download

import org.json.JSONObject
import java.io.File

/**
 * 纯 JVM 图书解析与文件头校验器：兼容 Anna's Archive 卡片结构变化与 Z-Library EAPI。
 */
data class BookItem(
    val source: String,          // "zlib"、"annas" 或 "legado"
    val id: String,              // Z-Library book id、Anna's md5 或小说详情 URL
    val hash: String = "",       // Z-Library book hash
    val title: String,
    val author: String = "",
    val publisher: String = "",
    val year: String = "",
    val language: String = "",
    val ext: String = "epub",
    val sizeText: String = "",
    val pages: String = "",
    val cover: String = "",
    val detailUrl: String = "",
    val dlPath: String = "",
    val description: String = "",
    val sourceName: String = "", // 自定义书源名称（小说书源列表展示）
    val sourceKey: String = ""   // 对应 SourceEntry.key，用于小说下载定位书源规则
) {
    val sourceLabel: String
        get() = when {
            sourceName.isNotBlank() -> sourceName
            source == "zlib" -> "Z-Library"
            else -> "安娜的档案"
        }
}

/** 安娜的档案站点状态异常（shutdown / parked / challenge） */
class AnnaSiteStatusException(val kind: String, override val message: String) : Exception(message)

data class AnnaDetailLinks(
    val directUrls: List<String>,
    val slowPages: List<String>
)

object BookParsers {

    private val annaFormats = setOf(
        "epub", "pdf", "mobi", "azw", "azw3", "djvu", "fb2", "cbz", "cbr", "txt",
        "rtf", "doc", "docx", "lit", "zip", "m4b", "m4a", "mp3"
    )

    private fun resolveUrl(base: String, u: String): String {
        val t = u.trim()
        return when {
            t.startsWith("http://") || t.startsWith("https://") -> t
            t.startsWith("//") -> "https:$t"
            t.startsWith("/") -> base.trimEnd('/') + t
            else -> base.trimEnd('/') + "/" + t
        }
    }

    private fun formatBytes(bytes: Long): String = when {
        bytes <= 0L -> ""
        bytes >= 1024 * 1024 * 1024 -> String.format("%.2f GB", bytes / (1024.0 * 1024 * 1024))
        bytes >= 1024 * 1024 -> String.format("%.2f MB", bytes / (1024.0 * 1024))
        else -> String.format("%.0f KB", bytes / 1024.0)
    }

    private fun langLabel(raw: String): String = when (raw.trim().lowercase()) {
        "chinese", "zh", "zh-cn", "zh-hans" -> "中文"
        "english", "en" -> "英文"
        "japanese", "ja" -> "日文"
        "french", "fr" -> "法文"
        "german", "de" -> "德文"
        "russian", "ru" -> "俄文"
        "spanish", "es" -> "西班牙文"
        "korean", "ko" -> "韩文"
        else -> raw.trim()
    }

    // ================= Z-Library EAPI =================

    fun parseZlibSearchJson(json: String, domain: String): Pair<List<BookItem>, String?> {
        val root = JSONObject(json)
        if (root.optInt("success", 0) != 1) {
            val err = root.optString("error").ifBlank { "Z-Library 返回未知错误" }
            return Pair(emptyList(), err)
        }
        val books = root.optJSONArray("books") ?: return Pair(emptyList(), null)
        val out = mutableListOf<BookItem>()
        val cleanDomain = domain.trimEnd('/')
        for (i in 0 until books.length()) {
            val b = books.optJSONObject(i) ?: continue
            val id = b.opt("id")?.toString()?.trim().orEmpty()
            val title = b.optString("title").trim()
            if (id.isEmpty() || title.isEmpty()) continue
            val ext = b.optString("extension").lowercase().ifBlank { "epub" }
            val sizeText = b.optString("filesizeString").takeIf { it.isNotBlank() && it != "null" }
                ?: formatBytes(b.opt("filesize")?.toString()?.toDoubleOrNull()?.toLong() ?: 0L)
            val yearRaw = b.opt("year")?.toString().orEmpty()
            val year = if (yearRaw == "null" || yearRaw == "0") "" else yearRaw
            val pubRaw = b.optString("publisher").trim()
            val publisher = if (pubRaw == "null") "" else pubRaw
            val coverRaw = b.optString("cover").trim()
            val cover = if (coverRaw.isBlank() || coverRaw == "null") "" else resolveUrl(cleanDomain, coverRaw)
            val hrefRaw = b.optString("href").trim()
            val detailUrl = if (hrefRaw.isNotBlank() && hrefRaw != "null") resolveUrl(cleanDomain, hrefRaw)
                else "$cleanDomain/book/$id"
            val dlRaw = b.optString("dl").trim()
            val dlPath = if (dlRaw.isNotBlank() && dlRaw != "null") dlRaw else ""
            val pagesRaw = b.opt("pages")?.toString().orEmpty()
            val pages = if (pagesRaw.isBlank() || pagesRaw == "0" || pagesRaw == "null") "" else pagesRaw
            out.add(
                BookItem(
                    source = "zlib",
                    id = id,
                    hash = b.optString("hash").trim(),
                    title = title,
                    author = b.optString("author").let { if (it == "null") "" else it.trim() },
                    publisher = publisher,
                    year = year,
                    language = langLabel(b.optString("language")),
                    ext = ext,
                    sizeText = sizeText,
                    pages = pages,
                    cover = cover,
                    detailUrl = detailUrl,
                    dlPath = dlPath,
                    description = b.optString("description").let { if (it == "null") "" else it.trim() }.take(400)
                )
            )
        }
        return Pair(out, null)
    }

    data class ZlibLoginResult(val success: Boolean, val uid: String, val ukey: String, val error: String)

    fun parseZlibLoginJson(json: String): ZlibLoginResult {
        val root = JSONObject(json)
        if (root.optInt("success", 0) != 1) {
            return ZlibLoginResult(false, "", "", root.optString("error").ifBlank { "账号或密码错误" })
        }
        val u = root.optJSONObject("user")
        val uid = u?.opt("id")?.toString()?.trim().orEmpty()
        val ukey = (u?.optString("remix_userkey").orEmpty().ifBlank { u?.optString("remix_user_key")?.orEmpty() ?: "" }).trim()
        if (uid.isEmpty() || ukey.isEmpty()) {
            return ZlibLoginResult(false, "", "", "登录响应缺少凭证字段")
        }
        return ZlibLoginResult(true, uid, ukey, "")
    }

    /** 解析 /eapi/book/<id>/<hash>/file 返回，取出最终直链 */
    fun parseZlibFileJson(json: String): Pair<String?, String?> {
        val root = JSONObject(json)
        if (root.optInt("success", 0) != 1) {
            return Pair(null, root.optString("error").ifBlank { "获取下载链接失败" })
        }
        val f = root.optJSONObject("file")
        val link = (f?.optString("downloadLink").orEmpty()
            .ifBlank { f?.optString("download_link").orEmpty() }
            .ifBlank { root.optString("downloadLink").orEmpty() }
            .ifBlank { root.optString("url").orEmpty() }
            .ifBlank { root.optString("link").orEmpty() }).trim()
        return if (link.startsWith("http")) Pair(link, null) else Pair(null, "未返回有效下载链接")
    }

    fun parseZlibDomainsJson(json: String): List<String> {
        val root = JSONObject(json)
        if (root.optInt("success", 0) != 1) return emptyList()
        val arr = root.optJSONArray("domains") ?: return emptyList()
        val out = mutableListOf<String>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val d = o.optString("domain").trim().removePrefix("https://").removePrefix("http://").trimEnd('/')
            if (d.isNotBlank() && !o.optBoolean("isRedirector", false)) out.add("https://$d")
        }
        return out.distinct()
    }

    // ================= 安娜的档案 HTML =================

    private val md5AnchorRe = Regex(
        """<a\b[^>]*href\s*=\s*["']([^"']*/md5/[a-fA-F0-9]{32})[^"']*["'][^>]*>(.*?)</a>""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
    )
    private val md5InUrlRe = Regex("""/md5/([a-fA-F0-9]{32})""")
    private val divInnerRe = Regex("""<div\b[^>]*>([^<]*·[^<]*)</div>""", RegexOption.IGNORE_CASE)
    private val imgSrcRe = Regex("""<img\b[^>]*src\s*=\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE)
    private val searchLinkRe = Regex(
        """<a\b[^>]*href\s*=\s*["']([^"']*/search\?q=[^"']*)["'][^>]*>(.*?)</a>""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
    )
    private val sizeRe = Regex("""^\d+(?:\.\d+)?\s*(?:[KMGT]i?)?B$""", RegexOption.IGNORE_CASE)
    private val yearRe = Regex("""^[12]\d{3}$""")
    private val langCodeRe = Regex("""\[([a-zA-Z]{2,3}(?:-[a-zA-Z]{2,4})?)\]""")

    private fun cleanText(s: String): String {
        val withoutScripts = s.replace(Regex("(?s)<(script|style)\\b.*?</\\1>"), " ")
        val t = SearchParsers.stripHtml(withoutScripts)
        // 去掉图标字体残留（如 "user-edit xxx" 中的前缀图标名）
        return t.replace(Regex("^(?:icon|mdi)[-–\\s]*[a-z\\-]+\\s+"), "").trim()
    }

    private fun parseMetaLine(line: String): Triple<String, String, Triple<String, String, String>> {
        // 返回 (langCode, format, (size, year, 原始line))
        var langCode = ""
        var format = ""
        var size = ""
        var year = ""
        for (segRaw in line.split("·")) {
            val seg = segRaw.trim()
            if (seg.isEmpty()) continue
            val l = langCodeRe.find(seg)
            if (langCode.isEmpty() && l != null && seg.length < 40) {
                langCode = l.groupValues[1].lowercase()
                continue
            }
            if (size.isEmpty() && sizeRe.matches(seg)) {
                size = seg.replace(" ", "")
                continue
            }
            if (year.isEmpty() && yearRe.matches(seg)) {
                year = seg
                continue
            }
            val low = seg.lowercase()
            if (format.isEmpty() && annaFormats.contains(low)) {
                format = low
            }
        }
        return Triple(langCode, format, Triple(size, year, line))
    }

    fun parseAnnasSearchHtml(html: String, baseUrl: String): List<BookItem> {
        val headProbe = html.take(12000)
        if (headProbe.contains("The end of Anna's Archive")) {
            throw AnnaSiteStatusException(
                "shutdown",
                "安娜的档案官方已发布停服公告（2026年12月），官方站点已停止运营。你仍可在下方填写可用的第三方镜像继续使用。"
            )
        }
        if (headProbe.contains("abovedomains.com") || headProbe.contains("forsale.min.js") || headProbe.contains("domainforsale")) {
            throw AnnaSiteStatusException("parked", "该域名已过期并变成停放出售页（不再是安娜的档案官网），请更换镜像地址。")
        }

        val base = baseUrl.trimEnd('/')
        val matches = md5AnchorRe.findAll(html).toList()
        if (matches.isEmpty()) {
            if (html.contains("DiamWall") || html.contains("__ddg") || html.contains("challenge-platform") || html.contains("Just a moment")) {
                throw AnnaSiteStatusException("challenge", "站点返回了反爬验证页（DDoS-Guard / Cloudflare），可切换镜像或稍后重试。")
            }
            return emptyList()
        }

        // 按 md5 去重：合并同一 md5 的封面锚点与标题锚点，startIdx 取该书的第一个锚点（含封面）
        data class RawCard(val md5: String, val title: String, val startIdx: Int)

        val cardsByMd5 = LinkedHashMap<String, RawCard>()
        for (m in matches) {
            val href = m.groupValues[1]
            val md5 = md5InUrlRe.find(href)?.groupValues?.get(1)?.lowercase() ?: continue
            val innerHtml = m.groupValues[2]
            val text = cleanText(innerHtml)
            val start = m.range.first
            if (text.isBlank()) continue
            val cleanTitle = if (text.contains("·")) {
                val noDiv = cleanText(innerHtml.replace(Regex("(?s)<div\\b.*?</div>"), " "))
                noDiv.ifBlank { text.substringBefore("·").trim() }
            } else text
            val prev = cardsByMd5[md5]
            if (prev == null) {
                cardsByMd5[md5] = RawCard(md5, cleanTitle, start)
            } else {
                val betterTitle = if (!cleanTitle.contains("·") && cleanTitle.length > prev.title.length) cleanTitle else prev.title
                cardsByMd5[md5] = RawCard(md5, betterTitle, minOf(prev.startIdx, start))
            }
        }

        val coverByMd5 = HashMap<String, String>()
        for (m in matches) {
            val md5 = md5InUrlRe.find(m.groupValues[1])?.groupValues?.get(1)?.lowercase() ?: continue
            val img = imgSrcRe.find(m.groupValues[2])?.groupValues?.get(1)
            if (!img.isNullOrBlank() && !coverByMd5.containsKey(md5)) coverByMd5[md5] = img
        }

        val cardList = cardsByMd5.values.sortedBy { it.startIdx }
        val out = mutableListOf<BookItem>()
        for (idx in cardList.indices) {
            val card = cardList[idx]
            val nextMd5Pos = matches.firstOrNull { m ->
                m.range.first > card.startIdx + 20 &&
                    md5InUrlRe.find(m.groupValues[1])?.groupValues?.get(1)?.lowercase() != card.md5
            }?.range?.first
            val left = card.startIdx
            val right = minOf(html.length, nextMd5Pos ?: (card.startIdx + 6000), card.startIdx + 9000)
            val slice = html.substring(left, right)
            // 元数据行：优先含 · 的最短 div 文本（且像元数据而非导航面包屑）
            val metaCandidates = divInnerRe.findAll(slice).map { cleanText(it.groupValues[1]) }
                .filter { it.length < 200 && (sizeRe.containsMatchIn(it) || annaFormats.any { f -> it.lowercase().contains(f) }) }
                .sortedBy { it.length }.toList()
            val metaLine = metaCandidates.firstOrNull()
            val parsedMeta = metaLine?.let { parseMetaLine(it) }
            val langCode = parsedMeta?.first.orEmpty()
            val format = parsedMeta?.second.orEmpty()
            val size = parsedMeta?.third?.first.orEmpty()
            val year = parsedMeta?.third?.second.orEmpty()

            // 作者与出版社：优先带 mdi--user-edit / mdi--company 图标的链接
            val links = searchLinkRe.findAll(slice).toList()
            var author = ""
            var publisher = ""
            for (lm in links) {
                val inner = lm.groupValues[2]
                val txt = cleanText(inner).replace(Regex("""\s*\[[^\]]*\]\s*$"""), "").trim()
                if (txt.isBlank()) continue
                when {
                    inner.contains("user-edit") && author.isEmpty() -> author = txt
                    inner.contains("company") && publisher.isEmpty() -> publisher = txt
                }
            }
            if (author.isEmpty() || publisher.isEmpty()) {
                for (lm in links) {
                    val txt = cleanText(lm.groupValues[2]).replace(Regex("""\s*\[[^\]]*\]\s*$"""), "").trim()
                    if (txt.isBlank() || txt.contains("·")) continue
                    if (author.isEmpty()) author = txt
                    else if (publisher.isEmpty() && txt != author) publisher = txt
                }
            }

            var title = card.title
            if (author.isEmpty() && title.contains(" - ")) {
                val prefix = title.substringBefore(" - ")
                if (prefix.length < 60 && prefix.contains(",")) {
                    author = prefix
                    title = title.substringAfter(" - ").trim()
                }
            }
            val pubImprint = publisher.let { p ->
                val cut = listOf(p.indexOf(", "), p.indexOf(" : "), p.indexOf(";"))
                    .filter { it > 0 }.minOrNull()
                (if (cut != null) p.substring(0, cut) else p).let { if (it.length <= 80) it else "" }
            }

            val cover = coverByMd5[card.md5].let { if (it.isNullOrBlank()) "" else resolveUrl(base, it) }
            val langText = langLabel(langCode)
            val descParts = listOfNotNull(
                langText.takeIf { it.isNotBlank() },
                pubImprint.takeIf { it.isNotBlank() }
            ).joinToString(" · ")

            out.add(
                BookItem(
                    source = "annas",
                    id = card.md5,
                    hash = card.md5,
                    title = title.take(200).ifBlank { card.md5.take(8) },
                    author = author.take(80),
                    publisher = pubImprint,
                    year = year,
                    language = langText,
                    ext = format.ifBlank { "epub" },
                    sizeText = size,
                    cover = cover,
                    detailUrl = "$base/md5/${card.md5}",
                    description = descParts
                )
            )
        }
        return out
    }

    fun parseAnnasDetailLinks(html: String, baseUrl: String): AnnaDetailLinks {
        val base = baseUrl.trimEnd('/')
        val hrefs = Regex("""href\s*=\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE).findAll(html)
            .map { it.groupValues[1].trim() }.toList()
        val direct = LinkedHashSet<String>()
        val slow = LinkedHashSet<String>()
        for (h in hrefs) {
            when {
                h.startsWith("ipfs://") -> {
                    val cid = h.removePrefix("ipfs://").substringBefore('/')
                    if (cid.isNotBlank()) direct.add("https://ipfs.io/ipfs/$cid")
                }
                h.contains("/slow_download/") -> slow.add(resolveUrl(base, h))
                h.contains("get.php?") && h.contains("md5=") -> direct.add(resolveUrl(base, h))
                h.endsWith(".epub") || h.endsWith(".pdf") -> direct.add(resolveUrl(base, h))
            }
        }
        // 在详情页里把 slow_download 绝对链接补上当前域名
        if (slow.isEmpty()) {
            Regex("""/slow_download/[a-fA-F0-9]{32}/[^\s"'<>]+""").findAll(html).forEach {
                slow.add(base + it.value)
            }
        }
        return AnnaDetailLinks(direct.toList(), slow.toList().take(3))
    }

    /**
     * 电子书文件真实性校验：拒绝把 HTML 验证页/错误页当成电子书保存。
     */
    fun validateBookFile(file: File): Unit {
        if (!file.exists() || file.length() < 64) throw ParseError("下载文件为空或过小，不是有效电子书")
        val head = ByteArray(512)
        val read = file.inputStream().use { it.read(head) }
        if (read < 4) throw ParseError("下载文件不完整")
        // PDF %PDF
        if (head[0] == '%'.code.toByte() && head[1] == 'P'.code.toByte() && head[2] == 'D'.code.toByte() && head[3] == 'F'.code.toByte()) return
        // EPUB / ZIP / CBZ -> PK 头
        if (head[0] == 'P'.code.toByte() && head[1] == 'K'.code.toByte() && head[2] == 3.toByte()) return
        // MOBI / AZW: offset 60 BOOKMOBI 或 PalmDB 特征
        if (read > 68) {
            val tag = String(head, 60, 8, Charsets.US_ASCII)
            if (tag.startsWith("BOOKMOBI")) return
        }
        // DjVu AT& T
        if (head[0] == 'A'.code.toByte() && head[1] == 'T'.code.toByte() && head[2] == '&'.code.toByte()) return

        val sample = String(head, 0, read, Charsets.UTF_8).lowercase()
        if (sample.contains("<html") || sample.contains("<!doctype") || sample.contains("<head") ||
            sample.contains("diamwall") || sample.contains("cloudflare") || sample.contains("__ddg")
        ) {
            throw ParseError("返回的是网页验证或登录提示页，而不是电子书文件")
        }
        // FB2 是 XML 文本
        if (sample.trimStart().startsWith("<?xml") || sample.contains("<fictionbook")) return
        // TXT 纯文本小说：非 HTML 标签页、UTF-8 正常解码后无大量替换符即可
        if (file.extension.equals("txt", ignoreCase = true) && !sample.contains("<html") &&
            !sample.contains("<!doctype") && !sample.contains("<head")
        ) {
            val full = file.readText(Charsets.UTF_8)
            if (full.length >= 64 && !full.contains('\uFFFD')) return
        }
        throw ParseError("文件格式无法识别，可能不是有效电子书")
    }

    fun guessExtFromName(name: String, fallback: String): String {
        val n = name.lowercase()
        for (e in annaFormats) if (n.endsWith(".$e")) return e
        return fallback
    }
}
