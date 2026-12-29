package com.mintbox.app.download

import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 纯 JVM 搜索结果解析器：不依赖 Android 类，方便用真实响应样本做离线单元测试。
 */
data class MediaSearchItem(
    val id: String,
    val title: String,
    val author: String,
    val url: String,
    val thumb: String,
    val sourceLabel: String,
    val isImage: Boolean = false,
    val meta: String = "",
    val headers: Map<String, String> = emptyMap()
)

object SearchParsers {

    private val tagRe = Regex("<[^>]+>")
    private val spaceRe = Regex("\\s+")

    fun unescapeHtml(raw: String): String {
        var s = raw
        s = s.replace("&quot;", "\"")
            .replace("&#34;", "\"")
            .replace("&#39;", "'")
            .replace("&apos;", "'")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&nbsp;", " ")
            .replace("&hellip;", "…")
        s = Regex("&#(\\d+);").replace(s) { m ->
            m.groupValues[1].toIntOrNull()?.let { String(Character.toChars(it)) } ?: m.value
        }
        s = s.replace("&amp;", "&")
        return s
    }

    fun stripHtml(raw: String): String {
        return spaceRe.replace(unescapeHtml(raw.replace(tagRe, " ")), " ").trim()
    }

    private fun absUrl(base: String, u: String): String {
        val t = u.trim()
        return when {
            t.startsWith("//") -> "https:$t"
            t.startsWith("/") -> {
                runCatching {
                    val parsed = java.net.URI(base)
                    "${parsed.scheme}://${parsed.host}$t"
                }.getOrDefault(t)
            }
            else -> t
        }
    }

    fun hostToPlatform(url: String): String {
        val host = runCatching { java.net.URI(url).host.orEmpty().lowercase() }.getOrDefault("").removePrefix("www.")
        return when {
            host.contains("bilibili.com") || host == "b23.tv" -> "B站"
            host.contains("douyin.com") -> "抖音"
            host.contains("kuaishou.com") -> "快手"
            host.contains("weibo.com") || host.contains("weibo.cn") -> "微博"
            host.contains("xiaohongshu.com") || host == "xhslink.com" -> "小红书"
            host.contains("youtube.com") || host == "youtu.be" -> "YouTube"
            host.contains("tiktok.com") -> "TikTok"
            host.contains("ixigua.com") -> "西瓜视频"
            host.contains("instagram.com") -> "Instagram"
            host == "x.com" || host.contains("twitter.com") -> "X"
            host.contains("vimeo.com") -> "Vimeo"
            host.isNotBlank() -> host.substringBefore('.').replaceFirstChar { it.uppercase() }
            else -> "网页视频"
        }
    }

    private fun canonicalKey(url: String): String {
        return if (url.contains("watch?v=")) {
            url.substringAfter("watch?v=").substringBefore('&')
        } else {
            url.substringBefore('?').trimEnd('/')
        }
    }

    /** B 站搜索 API 返回 JSON（data.result[]） */
    fun parseBiliSearchJson(json: String): Pair<List<MediaSearchItem>, String?> {
        val root = JSONObject(json)
        val code = root.optInt("code", -1)
        if (code != 0) {
            val msg = root.optString("message").ifBlank { "B站搜索返回错误码 $code" }
            return Pair(emptyList(), msg)
        }
        val arr = root.optJSONObject("data")?.optJSONArray("result") ?: JSONArray()
        val out = mutableListOf<MediaSearchItem>()
        val seen = HashSet<String>()
        val df = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val bvid = o.optString("bvid").trim()
            if (bvid.isBlank() || !seen.add(bvid)) continue
            val title = stripHtml(o.optString("title")).ifBlank { "B站视频 $bvid" }
            val author = o.optString("author").trim()
            val pic = o.optString("pic").let { if (it.startsWith("//")) "https:$it" else it }
            val durRaw = o.opt("duration")?.toString()?.trim().orEmpty()
            val dur = when {
                durRaw.contains(":") -> durRaw
                durRaw.toLongOrNull() != null -> {
                    val sec = durRaw.toLong()
                    if (sec % 3600 > 0 && sec >= 3600) String.format(Locale.getDefault(), "%d:%02d:%02d", sec / 3600, (sec % 3600) / 60, sec % 60)
                    else String.format(Locale.getDefault(), "%02d:%02d", sec / 60, sec % 60)
                }
                else -> ""
            }
            val playNum = o.opt("play")?.toString()?.toLongOrNull() ?: -1L
            val playText = when {
                playNum < 0 -> ""
                playNum >= 10000 -> String.format(Locale.getDefault(), "播放 %.1f万", playNum / 10000.0)
                else -> "播放 $playNum"
            }
            val pub = o.optLong("pubdate", 0L)
            val dateStr = if (pub > 0) df.format(Date(pub * 1000L)) else ""
            val meta = listOf(dur, playText, dateStr).filter { it.isNotBlank() }.joinToString(" · ")
            out.add(
                MediaSearchItem(
                    id = "bili:$bvid",
                    title = title,
                    author = author,
                    url = "https://www.bilibili.com/video/$bvid",
                    thumb = pic,
                    sourceLabel = "B站",
                    isImage = false,
                    meta = meta,
                    headers = mapOf("Referer" to "https://www.bilibili.com/")
                )
            )
        }
        return Pair(out, null)
    }

    private val bingImgTagRe = Regex("""<a\b[^>]*class="[^"]*\biusc\b[^"]*"[^>]*>""", RegexOption.IGNORE_CASE)
    private val mAttrRe = Regex("""\bm="([^"]+)"""")
    private val hrefAttrRe = Regex("""\bhref="([^"]+)" """.trim())

    /** Bing 图片搜索 HTML：解析 iusc 标签里的 m JSON（murl 原图 / turl 缩略图） */
    fun parseBingImagesHtml(html: String): List<MediaSearchItem> {
        val out = mutableListOf<MediaSearchItem>()
        val seen = HashSet<String>()
        for (tagMatch in bingImgTagRe.findAll(html)) {
            val tag = tagMatch.value
            val mRaw = mAttrRe.find(tag)?.groupValues?.get(1) ?: continue
            val obj = runCatching { JSONObject(unescapeHtml(mRaw)) }.getOrNull() ?: continue
            val murl = obj.optString("murl").trim()
            if (murl.isBlank() || !murl.startsWith("http")) continue
            if (!seen.add(murl)) continue
            val turl = obj.optString("turl").ifBlank { murl }
            val title = obj.optString("t").trim().ifBlank { hostToPlatform(murl) + " 图片" }
            val purl = obj.optString("purl")
            val from = runCatching { java.net.URI(purl).host?.removePrefix("www.") }.getOrNull().orEmpty()
            out.add(
                MediaSearchItem(
                    id = "img:" + Integer.toHexString(murl.hashCode()),
                    title = title,
                    author = from,
                    url = murl,
                    thumb = turl,
                    sourceLabel = "Bing图片",
                    isImage = true,
                    meta = from.ifBlank { "高清图片" }
                )
            )
        }
        return out
    }

    private val bingCardStartRe = Regex("""<div\b[^>]*\bmmeta="[^"]+"[^>]*>""", RegexOption.IGNORE_CASE)
    private val mmetaRe = Regex("""\bmmeta="([^"]+)" """.trim())
    private val altRe = Regex("""\balt="([^"]*)" """.trim())
    private val dataSrcHqRe = Regex("""\bdata-src-hq="([^"]+)" """.trim())
    private val bingDurRe = Regex("""class="mc_bc_rc items">([^<]+)<""")
    private val ariaRe = Regex("""\baria-label="([^"]*)" """.trim())
    private val sourceFromAriaRe = Regex("""来源[:：]\s*([^·\n]+)""")
    private val uploaderFromAriaRe = Regex("""上传人[:：]\s*([^·\n]+)""")

    /** Bing 视频搜索 HTML：按 mmeta 卡片切片提取 murl、turl、alt 标题、时长、上传者 */
    fun parseBingVideosHtml(html: String): List<MediaSearchItem> {
        val starts = bingCardStartRe.findAll(html).toList()
        val out = mutableListOf<MediaSearchItem>()
        val seen = HashSet<String>()
        for (i in starts.indices) {
            val s = starts[i].range.first
            val end = if (i + 1 < starts.size) starts[i + 1].range.first else minOf(html.length, s + 12000)
            val block = html.substring(s, minOf(end, s + 12000))
            val tag = starts[i].value
            val mRaw = mmetaRe.find(tag)?.groupValues?.get(1) ?: continue
            val obj = runCatching { JSONObject(unescapeHtml(mRaw)) }.getOrNull() ?: continue
            val murl = obj.optString("murl").ifBlank { obj.optString("pgurl") }.trim()
            if (murl.isBlank() || !murl.startsWith("http")) continue
            val lower = murl.lowercase()
            if (lower.endsWith(".jpg") || lower.endsWith(".png") || lower.endsWith(".webp")) continue
            if (!seen.add(canonicalKey(murl))) continue

            val alt = altRe.find(block)?.let { unescapeHtml(it.groupValues[1]).trim() }.orEmpty()
            val aria = ariaRe.find(block)?.let { unescapeHtml(it.groupValues[1]) }.orEmpty()
            val title = alt.ifBlank {
                aria.substringBefore("来源:").substringBefore("来源：").trim().ifBlank { "来自 ${hostToPlatform(murl)} 的视频" }
            }
            val thumb = dataSrcHqRe.find(block)?.groupValues?.get(1)?.let { unescapeHtml(it) }
                ?: obj.optString("turl").let { unescapeHtml(it) }
            val dur = bingDurRe.find(block)?.groupValues?.get(1)?.trim().orEmpty()
            val uploader = uploaderFromAriaRe.find(aria)?.groupValues?.get(1)?.trim().orEmpty()
            val plat = hostToPlatform(murl)
            out.add(
                MediaSearchItem(
                    id = "bv:" + Integer.toHexString(canonicalKey(murl).hashCode()),
                    title = title.take(120),
                    author = uploader,
                    url = murl,
                    thumb = thumb,
                    sourceLabel = plat,
                    isImage = false,
                    meta = dur
                )
            )
        }
        return out
    }

    /** 从 start 位置的 '{' 开始按括号配平截取 JSON（忽略字符串内部括号） */
    fun sliceBalancedJson(s: String, start: Int): String? {
        var depth = 0
        var inStr = false
        var esc = false
        for (i in start until s.length) {
            val c = s[i]
            if (inStr) {
                when {
                    esc -> esc = false
                    c == '\\' -> esc = true
                    c == '"' -> inStr = false
                }
            } else {
                when (c) {
                    '"' -> inStr = true
                    '{' -> depth++
                    '}' -> {
                        depth--
                        if (depth == 0) return s.substring(start, i + 1)
                    }
                }
            }
        }
        return null
    }

    private fun textOfRuns(obj: JSONObject?): String {
        if (obj == null) return ""
        obj.optString("simpleText").takeIf { it.isNotBlank() }?.let { return it }
        val runs = obj.optJSONArray("runs") ?: return ""
        val sb = StringBuilder()
        for (i in 0 until runs.length()) sb.append(runs.optJSONObject(i)?.optString("text").orEmpty())
        return sb.toString().trim()
    }

    /** YouTube 搜索结果页（提取 ytInitialData 中的 videoRenderer） */
    fun parseYoutubeSearchHtml(html: String): List<MediaSearchItem> {
        val m = Regex("(?:var\\s+ytInitialData\\s*=|\"ytInitialData\"\\s*\\]\\s*=)").find(html) ?: return emptyList()
        val start = html.indexOf('{', m.range.last)
        if (start < 0) return emptyList()
        val raw = sliceBalancedJson(html, start) ?: return emptyList()
        val root = runCatching { JSONObject(raw) }.getOrNull() ?: return emptyList()
        val renderers = mutableListOf<JSONObject>()
        fun walk(node: Any?, depth: Int) {
            if (node == null || depth > 40 || renderers.size > 80) return
            when (node) {
                is JSONObject -> {
                    node.optJSONObject("videoRenderer")?.let { renderers.add(it) }
                    val keys = node.keys()
                    while (keys.hasNext()) walk(node.opt(keys.next()), depth + 1)
                }
                is JSONArray -> for (i in 0 until node.length()) walk(node.opt(i), depth + 1)
            }
        }
        walk(root, 0)
        val out = mutableListOf<MediaSearchItem>()
        val seen = HashSet<String>()
        for (r in renderers) {
            val vid = r.optString("videoId").trim()
            if (vid.isBlank() || !seen.add(vid)) continue
            val title = textOfRuns(r.optJSONObject("title")).ifBlank { "YouTube 视频" }
            val author = textOfRuns(r.optJSONObject("ownerText")).ifBlank { textOfRuns(r.optJSONObject("shortBylineText")) }
            val dur = textOfRuns(r.optJSONObject("lengthText"))
            val views = textOfRuns(r.optJSONObject("viewCountText"))
                .replace(" views", " 次观看").replace(" view", " 次观看")
            val thumbs = r.optJSONObject("thumbnail")?.optJSONArray("thumbnails")
            val thumb = if (thumbs != null && thumbs.length() > 0) thumbs.optJSONObject(thumbs.length() - 1)?.optString("url").orEmpty() else ""
            out.add(
                MediaSearchItem(
                    id = "yt:$vid",
                    title = title,
                    author = author,
                    url = "https://www.youtube.com/watch?v=$vid",
                    thumb = if (thumb.startsWith("//")) "https:$thumb" else thumb,
                    sourceLabel = "YouTube",
                    isImage = false,
                    meta = listOf(dur, views).filter { it.isNotBlank() }.joinToString(" · ")
                )
            )
        }
        return out
    }

    /** 从文本里尽可能提取纯图片直链后缀用于保存文件名 */
    fun imageExtOf(url: String): String {
        val p = url.substringBefore('?').lowercase()
        return when {
            p.endsWith(".png") -> "png"
            p.endsWith(".webp") -> "webp"
            else -> "jpg"
        }
    }

    fun imageMimeOf(ext: String): String = when (ext) {
        "png" -> "image/png"
        "webp" -> "image/webp"
        else -> "image/jpeg"
    }
}
