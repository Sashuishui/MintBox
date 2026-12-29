package com.mintbox.app.download

import org.json.JSONArray
import org.json.JSONObject
import java.math.BigInteger
import java.net.URI
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.util.Base64

/**
 * 纯 JVM 的平台页面/JSON 提取器：不做网络请求、不碰 Android 类，方便离线单元测试。
 * 网络请求与重定向由 WebVideoParser 负责。
 */
object SiteExtractors {

    private val uniEsc = Regex("""\\u([0-9a-fA-F]{4})""")
    private val metaTagRe = Regex("""<meta\b[^>]*>""", RegexOption.IGNORE_CASE)
    private val videoSrcRe = Regex("""<(?:video|source)\b[^>]*?\bsrc\s*=\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE)
    private val titleRe = Regex("""<title[^>]*>(.*?)</title>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))

    /** 把 \u002F、\/、HTML 实体统一还原；保留中文 UTF-8 原样不动 */
    fun unescape(s: String): String {
        var t = s.replace("\\/", "/")
        t = uniEsc.replace(t) { m -> m.groupValues[1].toInt(16).toChar().toString() }
        return t
            .replace("&amp;", "&")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&#x27;", "'")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
    }

    fun cleanMediaUrl(u: String): String {
        var s = unescape(u).trim().trimEnd('\\')
        if (s.startsWith("//")) s = "https:$s"
        if (s.startsWith("http://")) s = "https://" + s.removePrefix("http://")
        return s
    }

    fun resolveUrl(base: String, rel: String): String {
        val r = unescape(rel).trim()
        if (r.startsWith("data:") || r.startsWith("blob:")) return ""
        return runCatching { URI(base).resolve(r).toString() }.getOrDefault(r)
    }

    fun metaContent(html: String, keys: List<String>): String? {
        val wanted = keys.map { it.lowercase() }
        for (m in metaTagRe.findAll(html)) {
            val tag = m.value
            val pm = Regex("""\b(?:property|name|itemprop)\s*=\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE).find(tag)
                ?: continue
            val prop = pm.groupValues[1].lowercase().trim()
            if (prop in wanted) {
                val cm = Regex("""\bcontent\s*=\s*["']([^"']*)["']""", RegexOption.IGNORE_CASE).find(tag)
                if (cm != null) return unescape(cm.groupValues[1]).trim()
            }
        }
        return null
    }

    fun pageTitle(html: String): String {
        metaContent(html, listOf("og:title", "twitter:title"))?.let { if (it.isNotBlank()) return it }
        return titleRe.find(html)?.groupValues?.get(1)?.let { unescape(it).trim() }.orEmpty()
    }

    /** 从 marker 之后的第一个 '{' 起按括号配平截取完整 JSON 文本 */
    fun sliceJson(html: String, marker: String): String? {
        val idx = html.indexOf(marker)
        if (idx < 0) return null
        val start = html.indexOf('{', idx + marker.length)
        if (start < 0) return null
        return sliceBalanced(html, start, '{', '}')
    }

    fun sliceBalanced(s: String, start: Int, open: Char, close: Char): String? {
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
                    open -> depth++
                    close -> {
                        depth--
                        if (depth == 0) return s.substring(start, i + 1)
                    }
                }
            }
        }
        return null
    }

    /** 清洗 JS 里的 :undefined 字面量，使 org.json 能解析（小红书 SSR 页面特性） */
    fun sanitizeJsJson(raw: String): String =
        raw.replace(Regex(""":undefined(?=\s*[,}\]])"""), ":null")

    private fun walkJson(node: Any?, depth: Int = 0, budget: IntArray = intArrayOf(20000), visit: (JSONObject) -> Unit) {
        if (node == null || budget[0] <= 0 || depth > 18) return
        when (node) {
            is JSONObject -> {
                budget[0]--
                visit(node)
                val keys = node.keys()
                while (keys.hasNext()) walkJson(node.opt(keys.next()), depth + 1, budget, visit)
            }
            is JSONArray -> {
                for (i in 0 until node.length()) walkJson(node.opt(i), depth + 1, budget, visit)
            }
        }
    }

    data class ExtractResult(
        val platform: String,
        val title: String,
        val author: String = "",
        val cover: String? = null,
        val videos: List<Track> = emptyList(),
        val audios: List<Track> = emptyList(),
        val images: List<ImageItem> = emptyList(),
        val hlsMasters: List<String> = emptyList(),
        val durationSec: Long = 0L,
        val tip: String = ""
    ) {
        val isImageSet: Boolean get() = videos.isEmpty() && images.isNotEmpty()
        val isEmpty: Boolean get() = videos.isEmpty() && audios.isEmpty() && images.isEmpty() && hlsMasters.isEmpty()
    }

    private fun qLabel(height: Int, fallback: String = "默认画质"): String = when {
        height >= 2160 -> "4K · ${height}P"
        height >= 1440 -> "2K · ${height}P"
        height >= 1080 -> "${height}P 高清"
        height >= 720 -> "${height}P 高清"
        height >= 480 -> "${height}P 标清"
        height > 0 -> "${height}P"
        else -> fallback.ifBlank { "默认画质" }
    }

    private fun trackFromUrl(id: String, label: String, rawUrl: String, dash: Boolean = false, bandwidth: Long = 0): Track? {
        val u = cleanMediaUrl(rawUrl)
        if (!u.startsWith("https://")) return null
        val isAudio = label == "__AUDIO__"
        if (u.lowercase().substringBefore('?').endsWith(".m3u8")) {
            return Track(id, label, u, bandwidth, false, false, "ts", "video/mp2t")
        }
        val isWebm = u.lowercase().substringBefore('?').endsWith(".webm") || label.contains("WebM")
        return if (isAudio) {
            Track(id, label, u, bandwidth, false, true, "m4a", "audio/mp4")
        } else {
            Track(
                id, label, u, bandwidth, dash, false,
                if (isWebm) "webm" else "mp4",
                if (isWebm) "video/webm" else "video/mp4"
            )
        }
    }

    fun fromMeta(html: String, baseUrl: String, platformName: String): ExtractResult? {
        val rawCandidates = listOf(
            "og:video:url", "og:video:secure_url", "og:video", "twitter:player:stream"
        ).mapNotNull { metaContent(html, listOf(it)) }
        val tagSrcs = videoSrcRe.findAll(html).map { resolveUrl(baseUrl, it.groupValues[1]) }.toList()
        val all = (rawCandidates.map { resolveUrl(baseUrl, it) } + tagSrcs)
            .map { cleanMediaUrl(it) }
            .filter { it.startsWith("https://") }
            .distinct()
        if (all.isEmpty()) return null
        val title = pageTitle(html).ifBlank { "网页视频" }
        val cover = metaContent(html, listOf("og:image", "twitter:image"))
        val videos = mutableListOf<Track>()
        val hls = mutableListOf<String>()
        all.forEachIndexed { i, u ->
            if (u.lowercase().substringBefore('?').contains(".m3u8")) hls.add(u)
            else {
                val lbl = if (rawCandidates.isNotEmpty() && i == 0) "网页原画" else "视频源 ${i + 1}"
                trackFromUrl("v$i", lbl, u)?.let { videos.add(it) }
            }
        }
        if (videos.isEmpty() && hls.isEmpty()) return null
        return ExtractResult(
            platform = platformName,
            title = title,
            cover = cover?.let { resolveUrl(baseUrl, it) },
            videos = videos,
            hlsMasters = hls.distinct(),
            tip = "从网页元信息中提取到的公开视频地址。"
        )
    }

    // ---------------- 快手 ----------------

    fun parseKuaishou(html: String, baseUrl: String): ExtractResult? {
        val candidates = mutableListOf<String>()
        val captioned = mutableListOf<JSONObject>()
        for (marker in listOf("__APOLLO_STATE__", "__INITIAL_STATE__", "INIT_STATE")) {
            val raw = sliceJson(html, marker) ?: continue
            val j = runCatching { JSONObject(sanitizeJsJson(raw)) }.getOrNull() ?: continue
            walkJson(j) { o ->
                val u = o.optString("photoUrl")
                if (u.startsWith("http") || u.contains("\\u002F")) captioned.add(o)
                o.optJSONArray("mainMvUrls")?.let { arr ->
                    val tmp = mutableListOf<String>()
                    for (i in 0 until arr.length()) arr.optString(i).let { if (it.startsWith("http")) tmp.add(it) }
                    if (tmp.isNotEmpty() && (o.has("duration") || o.has("caption") || o.has("coverUrl"))) {
                        captioned.add(o)
                    }
                }
            }
        }
        val obj = captioned.firstOrNull { it.optString("photoUrl").isNotBlank() } ?: captioned.firstOrNull()
        val title = obj?.optString("caption")?.lineSequence()?.firstOrNull().orEmpty()
            .ifBlank { pageTitle(html).ifBlank { "快手视频" } }
        val author = obj?.optJSONObject("user")?.optString("name").orEmpty()
            .ifBlank { obj?.optString("userName").orEmpty() }
        val ksCover: String = obj?.optString("coverUrl").orEmpty()
        val cover = ksCover.ifBlank { metaContent(html, listOf("og:image")) }
        var duration = obj?.optLong("duration", 0L) ?: 0L
        if (duration > 600L) duration /= 1000L

        obj?.optJSONArray("mainMvUrls")?.let { arr ->
            for (i in 0 until arr.length()) {
                val s = arr.optString(i)
                if (s.isNotBlank()) candidates.add(s)
            }
        }
        obj?.optString("photoUrl")?.takeIf { it.isNotBlank() }?.let { candidates.add(0, it) }

        // 兜底：直接在还原转义后的 HTML 里找 photoUrl / mp4 地址
        if (candidates.isEmpty()) {
            val u = unescape(html)
            Regex(""""(?:photoUrl|playUrl|url)":"(https?:[^"]+?\.mp4[^"]*)"""").findAll(u)
                .map { it.groupValues[1] }.toList()
                .let { candidates.addAll(it) }
        }

        val tracks = candidates.mapNotNull { trackFromUrl("ks${it.hashCode()}", "原画", it) }
            .distinctBy { it.url }.take(6)
        if (tracks.isNotEmpty()) {
            return ExtractResult(
                platform = "快手",
                title = title.take(120),
                author = author,
                cover = cover,
                videos = tracks.mapIndexed { idx, t -> t.copy(label = if (idx == 0) "原画高清" else "备用源 ${idx + 1}") },
                durationSec = duration,
                tip = "取自快手公开页面的原始播放地址（无水印）。"
            )
        }
        return fromMeta(html, baseUrl, "快手")
    }

    // ---------------- 微博 ----------------

    private const val B62 = "0123456789abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ"

    fun midFromWeiboUrl(url: String): String? {
        // 显式 fid 里的 1034:xxxx 不是微博 mid
        val withoutFid = url.replace(Regex("""(?:fid|oid)=[^&\s]+"""), "")
        Regex("""(?:\?|&)id=(\d{10,20})""").find(withoutFid)?.let { return it.groupValues[1] }
        Regex("""/(?:status|statuses|detail)/(\d{10,20})""").find(withoutFid)?.let { return it.groupValues[1] }
        Regex("""weibo\.com/\d{5,12}/(\d{10,20})(?:[/?#]|$)""").find(withoutFid)?.let { return it.groupValues[1] }
        Regex("""m\.weibo\.cn/\d{5,12}/(\d{10,20})""").find(withoutFid)?.let { return it.groupValues[1] }

        // base62 mblogid：路径最后一段（6~12 位字母数字，且不能是纯数字 fid）
        val m = Regex("""(?:weibo\.com|m\.weibo\.cn)/(?:\d{5,12}/)?([A-Za-z0-9]{6,12})(?:[/?#]|$)""").find(withoutFid)
        val code = m?.groupValues?.get(1) ?: return null
        if (code.all { it.isDigit() }) return code
        return runCatching { b62ToMid(code) }.getOrNull()
    }

    fun b62ToMid(code: String): String {
        val sb = StringBuilder()
        var end = code.length
        while (end > 0) {
            val start = (end - 4).coerceAtLeast(0)
            val chunk = code.substring(start, end)
            var value = BigInteger.ZERO
            for (ch in chunk) value = value.multiply(BigInteger.valueOf(62)).add(BigInteger.valueOf(B62.indexOf(ch).toLong()))
            val dec = value.toString()
            if (start > 0) sb.insert(0, dec.padStart(7, '0')) else sb.insert(0, dec)
            end = start
        }
        return sb.toString().trimStart('0')
    }

    fun parseWeiboStatusJson(jsonText: String): ExtractResult? {
        val root = runCatching { JSONObject(jsonText) }.getOrNull() ?: return null
        var statusObj: JSONObject? = null
        walkJson(root) { o ->
            if (statusObj == null && o.optJSONObject("page_info")?.optJSONObject("media_info") != null) statusObj = o
        }
        val st = statusObj ?: runCatching { JSONObject(jsonText).getJSONObject("data") }.getOrNull()
        val pi = st?.optJSONObject("page_info") ?: walkFirstObj(jsonText, "media_info")?.let { wrapperOf(it) }
        val media = pi?.optJSONObject("media_info") ?: return null

        val list = mutableListOf<Track>()
        val urls = LinkedHashMap<String, String>() // url -> label
        media.optJSONArray("playback_list")?.let { arr ->
            for (i in 0 until arr.length()) {
                val item = arr.optJSONObject(i) ?: continue
                val info = item.optJSONObject("play_info") ?: item
                val u = info.optString("url").ifBlank { info.optString("stream_url") }
                if (u.isNotBlank()) {
                    val lbl = info.optString("label").ifBlank { info.optString("quality_desc") }.ifBlank { "档位 ${i + 1}" }
                    urls.putIfAbsent(u, lbl)
                }
            }
        }
        for (pair in listOf("stream_url_hd" to "高清 HD", "mp4_hd_url" to "高清 MP4", "stream_url" to "流畅", "mp4_sd_url" to "标清 SD", "url" to "默认")) {
            val u = media.optString(pair.first)
            if (u.isNotBlank()) urls.putIfAbsent(u, pair.second)
        }
        urls.entries.forEachIndexed { idx, (u, lbl) ->
            trackFromUrl("wb$idx", lbl, u)?.let { list.add(it) }
        }
        if (list.isEmpty()) return null

        val coverRaw = pi.opt("page_pic")
        val cover = when (coverRaw) {
            is String -> cleanMediaUrl(coverRaw)
            is JSONObject -> cleanMediaUrl(coverRaw.optString("url"))
            else -> null
        }?.takeIf { it.startsWith("https://") }

        val text = st?.optString("text_raw")?.takeIf { it.isNotBlank() } ?: st?.optString("text").orEmpty()
        val cleanText = text.replace(Regex("<[^>]+>"), "").lineSequence().firstOrNull().orEmpty().trim()
        val title = pi.optString("content2").ifBlank { pi.optString("title") }
            .ifBlank { media.optString("name") }.ifBlank { cleanText }.ifBlank { "微博视频" }

        return ExtractResult(
            platform = "微博",
            title = title.take(100),
            author = st?.optJSONObject("user")?.optString("screen_name").orEmpty(),
            cover = cover,
            videos = list,
            durationSec = media.optLong("duration", 0L),
            tip = "来自微博公开微博正文接口，提供多个清晰度档位。"
        )
    }

    private fun walkFirstObj(jsonText: String, key: String): JSONObject? {
        val root = runCatching { JSONObject(jsonText) }.getOrNull() ?: return null
        var found: JSONObject? = null
        walkJson(root) { o -> if (found == null && o.optJSONObject(key) != null) found = o }
        return found
    }

    private fun wrapperOf(objWithMedia: JSONObject): JSONObject = JSONObject().put("media_info", objWithMedia.optJSONObject("media_info"))

    fun weiboFidOf(url: String): String? =
        Regex("""fid=(1034:[0-9a-zA-Z]+)""").find(url)?.groupValues?.get(1)
            ?: Regex("""/tv/show/(1034:\d+)""").find(url)?.groupValues?.get(1)

    // ---------------- 小红书 ----------------

    fun parseXhs(html: String, baseUrl: String): ExtractResult? {
        val raw = sliceJson(html, "__INITIAL_STATE__") ?: return fromMeta(html, baseUrl, "小红书")
        val root = runCatching { JSONObject(sanitizeJsJson(raw)) }.getOrNull() ?: return fromMeta(html, baseUrl, "小红书")
        var note: JSONObject? = null
        walkJson(root) { o ->
            if (note == null) {
                val map = o.optJSONObject("noteDetailMap")
                if (map != null) {
                    val keys = map.keys()
                    while (keys.hasNext() && note == null) {
                        val v = map.optJSONObject(keys.next())
                        val n = v?.optJSONObject("note")
                        if (n != null) note = n
                    }
                }
            }
        }
        if (note == null) {
            walkJson(root) { o ->
                if (note == null && o.has("imageList") && (o.has("desc") || o.has("title")) && (o.has("noteId") || o.has("type"))) {
                    note = o
                }
            }
        }
        val n = note ?: return fromMeta(html, baseUrl, "小红书")
        val title = n.optString("title").ifBlank { n.optString("desc").lineSequence().firstOrNull().orEmpty() }.ifBlank { "小红书笔记" }
        val author = n.optJSONObject("user")?.optString("nickname").orEmpty()
            .ifBlank { n.optJSONObject("user")?.optString("nickName").orEmpty() }

        // 视频流
        val videoObj = n.optJSONObject("video")
        val vTracks = mutableListOf<Track>()
        videoObj?.optJSONObject("media")?.optJSONObject("stream")?.let { stream ->
            for (codec in listOf("h264", "h265")) {
                val arr = stream.optJSONArray(codec) ?: continue
                for (i in 0 until arr.length()) {
                    val s = arr.optJSONObject(i) ?: continue
                    val u = s.optString("masterUrl").ifBlank {
                        s.optJSONArray("backupUrls")?.optString(0).orEmpty()
                    }
                    if (u.isBlank()) continue
                    val h = s.optInt("height")
                    val label = if (codec == "h265") "${h}P H265" else qLabel(h)
                    trackFromUrl("xhs_${codec}_$i", label, u, false, s.optLong("videoBitrate"))?.let { t ->
                        if (vTracks.none { it.url == t.url }) vTracks.add(t)
                    }
                }
                if (vTracks.isNotEmpty() && codec == "h264") break // 优先 H264，兼容性最好
            }
        }
        if (vTracks.isEmpty() && videoObj != null) {
            val direct = videoObj.optString("url").ifBlank { videoObj.optString("videoUrl") }
            if (direct.isNotBlank()) trackFromUrl("xhs_d0", "原画", direct)?.let { vTracks.add(it) }
            val key = videoObj.optString("originVideoKey")
            if (vTracks.isEmpty() && key.isNotBlank()) {
                trackFromUrl("xhs_k0", "原画", "https://sns-video-bd.xhscdn.com/$key")?.let { vTracks.add(it) }
            }
        }

        // 封面与图集
        val images = mutableListOf<ImageItem>()
        n.optJSONArray("imageList")?.let { arr ->
            for (i in 0 until arr.length()) {
                val im = arr.optJSONObject(i) ?: continue
                val u = im.optString("urlDefault").ifBlank { im.optString("url") }
                if (u.isBlank()) continue
                images.add(ImageItem(cleanMediaUrl(u), cleanMediaUrl(u), im.optInt("width"), im.optInt("height")))
            }
        }
        val cover = images.firstOrNull()?.url
            ?: n.optJSONObject("cover")?.optString("urlDefault")?.let { cleanMediaUrl(it) }

        if (vTracks.isNotEmpty()) {
            return ExtractResult(
                platform = "小红书",
                title = title.take(100),
                author = author,
                cover = cover,
                videos = vTracks,
                durationSec = (videoObj?.optLong("duration", 0L) ?: 0L).let { if (it > 600) it / 1000 else it },
                tip = "小红书公开笔记视频流，优先 H.264 编码保证手机直接播放。"
            )
        }
        if (images.isNotEmpty()) {
            return ExtractResult(
                platform = "小红书图文",
                title = title.take(100),
                author = author,
                cover = cover,
                images = images,
                tip = "共 ${images.size} 张图片，默认全选可逐张取消。"
            )
        }
        return fromMeta(html, baseUrl, "小红书")
    }

    // ---------------- YouTube ----------------

    fun youtubeVideoId(url: String): String? {
        Regex("""[?&]v=([A-Za-z0-9_-]{11})""").find(url)?.let { return it.groupValues[1] }
        Regex("""(?:youtu\.be/|/shorts/|/embed/|/live/|/v/)([A-Za-z0-9_-]{11})""").find(url)?.let { return it.groupValues[1] }
        return null
    }

    fun parseYoutubePlayerJson(jsonText: String): ExtractResult? {
        val root = runCatching { JSONObject(jsonText) }.getOrNull() ?: return null
        val details = root.optJSONObject("videoDetails") ?: return null
        val sd = root.optJSONObject("streamingData") ?: return null

        val videos = mutableListOf<Track>()
        val audios = mutableListOf<Track>()
        val hls = mutableListOf<String>()

        // 1) 完整文件（音视频合一）
        sd.optJSONArray("formats")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val u = o.optString("url")
                if (u.isBlank()) continue // signatureCipher 需要额外解密，跳过
                val h = o.optInt("height")
                val mime = o.optString("mimeType")
                val isWebm = mime.contains("webm")
                val label = qLabel(h, o.optString("qualityLabel")) + (if (isWebm) " · WebM" else " · 完整文件")
                trackFromUrl("yt_f_${o.optInt("itag", i)}", label, u, false, o.optLong("bitrate"))?.let { t ->
                    videos.add(if (isWebm) t.copy(ext = "webm", mime = "video/webm") else t)
                }
            }
        }

        // 2) 分离视频轨：优先 H.264(avc1) mp4，能无损封装成 mp4
        val h264Tracks = mutableListOf<Track>()
        val otherMp4 = mutableListOf<Track>()
        sd.optJSONArray("adaptiveFormats")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val u = o.optString("url")
                val mime = o.optString("mimeType")
                if (u.isBlank()) continue
                val bitrate = o.optLong("bitrate", 0L)
                if (mime.startsWith("video/") && mime.contains("mp4")) {
                    val h = o.optInt("height")
                    val codecs = o.optString("codecs")
                    val label = qLabel(h, o.optString("qualityLabel"))
                    val t = trackFromUrl("yt_v_${o.optInt("itag", i)}", label, u, true, bitrate) ?: continue
                    if (codecs.startsWith("avc1")) h264Tracks.add(t) else otherMp4.add(t)
                } else if (mime.startsWith("audio/mp4")) {
                    val kb = (o.optLong("averageBitrate", o.optLong("bitrate", 128000L)) / 1000).coerceIn(32, 512)
                    trackFromUrl("yt_a_${o.optInt("itag", i)}", "__AUDIO__", u, false, bitrate)
                        ?.let { t -> audios.add(t.copy(label = "${kb}K 音频")) }
                }
            }
        }
        videos.addAll(h264Tracks.sortedByDescending { it.bandwidth })
        if (h264Tracks.isEmpty()) videos.addAll(otherMp4.sortedByDescending { it.bandwidth })

        // 去重并按清晰度从高到低
        val uniqVideos = videos.distinctBy { it.label }.sortedByDescending { t ->
            Regex("""(\d+)P""").find(t.label)?.groupValues?.get(1)?.toIntOrNull() ?: 0
        }
        val uniqAudios = audios.distinctBy { it.label }.sortedByDescending { it.bandwidth }
        val thumbs = details.optJSONObject("thumbnail")?.optJSONArray("thumbnails")
        val cover = if (thumbs != null && thumbs.length() > 0) thumbs.optJSONObject(thumbs.length() - 1)?.optString("url") else null

        sd.optString("hlsManifestUrl").takeIf { it.isNotBlank() }?.let { hls.add(it) }

        val result = ExtractResult(
            platform = "YouTube",
            title = details.optString("title", "YouTube 视频"),
            author = details.optString("author"),
            cover = cover,
            videos = uniqVideos,
            audios = uniqAudios,
            hlsMasters = hls,
            durationSec = details.optLong("lengthSeconds"),
            tip = "「完整文件」自带声音直接下；高清档为音视频分离，默认自动合并成一个 mp4。海外平台需手机能访问 YouTube。"
        )
        return if (result.isEmpty) null else result
    }

    fun youtubePageResult(html: String): ExtractResult? {
        val raw = sliceJson(html, "ytInitialPlayerResponse") ?: return null
        return parseYoutubePlayerJson(raw)
    }

    fun youtubeAndroidBody(videoId: String): String {
        return JSONObject()
            .put("videoId", videoId)
            .put(
                "context",
                JSONObject().put(
                    "client",
                    JSONObject()
                        .put("clientName", "ANDROID")
                        .put("clientVersion", "19.09.37")
                        .put("androidSdkVersion", 30)
                        .put("hl", "en")
                        .put("gl", "US")
                )
            ).toString()
    }

    // ---------------- TikTok ----------------

    fun parseTikTokHtml(html: String, baseUrl: String): ExtractResult? {
        // 方案 1：新版 __UNIVERSAL_DATA_FOR_REHYDRATION__
        Regex("""<script[^>]*id=["']__UNIVERSAL_DATA_FOR_REHYDRATION__["'][^>]*>(.*?)</script>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
            .find(html)?.let { m ->
                val root = runCatching { JSONObject(m.groupValues[1].trim()) }.getOrNull()
                if (root != null) {
                    val fromScope = findItemStructInTikTok(root)
                    if (fromScope != null) return tiktokResult(fromScope.first, fromScope.second)
                }
            }
        // 方案 2：SIGI_STATE
        sliceJson(html, "SIGI_STATE")?.let { raw ->
            val root = runCatching { JSONObject(raw) }.getOrNull()
            if (root != null) {
                root.optJSONObject("ItemModule")?.let { im ->
                    val keys = im.keys()
                    if (keys.hasNext()) {
                        val item = im.optJSONObject(keys.next())
                        if (item != null) return tiktokResult(item, "TikTok")
                    }
                }
            }
        }
        // 方案 3：全文搜 itemStruct / video 对象
        val raw = sliceJson(html, "itemStruct")
        if (raw != null) {
            runCatching { JSONObject(raw) }.getOrNull()?.let { return tiktokResult(it, "TikTok") }
        }
        return fromMeta(html, baseUrl, "TikTok")
    }

    private fun findItemStructInTikTok(root: JSONObject): Pair<JSONObject, String>? {
        val scope = root.optJSONObject("__DEFAULT_SCOPE__")
        val detail = scope?.optJSONObject("webapp.video-detail")
        val item = detail?.optJSONObject("itemInfo")?.optJSONObject("itemStruct")
        if (item != null) return Pair(item, "TikTok")
        var found: JSONObject? = null
        walkJson(root) { o ->
            if (found == null && o.has("desc") && o.optJSONObject("video")?.optString("playAddr")?.isNotBlank() == true) found = o
        }
        return found?.let { Pair(it, "TikTok") }
    }

    private fun tiktokResult(item: JSONObject, platform: String): ExtractResult? {
        val video = item.optJSONObject("video") ?: return null
        val tracks = mutableListOf<Track>()
        video.optJSONArray("bitrateInfo")?.let { arr ->
            for (i in 0 until arr.length()) {
                val b = arr.optJSONObject(i) ?: continue
                val play = b.optJSONObject("PlayAddr") ?: continue
                val urls = play.optJSONArray("UrlList") ?: continue
                val h = b.optInt("Height", play.optInt("Height"))
                val label = if (h > 0) qLabel(h) else "档位 ${i + 1}"
                for (j in 0 until urls.length().coerceAtMost(2)) {
                    trackFromUrl("tt_${i}_$j", label, urls.optString(j))?.let { t ->
                        if (tracks.none { it.url == t.url }) tracks.add(t)
                    }
                }
            }
        }
        for (u in listOf(video.optString("playAddr"), video.optString("downloadAddr"))) {
            if (u.isNotBlank()) trackFromUrl("tt_${tracks.size}", "原画", u)?.let { t ->
                if (tracks.none { it.url == t.url }) tracks.add(t)
            }
        }
        if (tracks.isEmpty()) return null
        val audioUrl = item.optJSONObject("music")?.optString("playUrl").orEmpty()
        val audios = if (audioUrl.isNotBlank()) listOfNotNull(trackFromUrl("ttm", "__AUDIO__", audioUrl)?.copy(label = "原声")) else emptyList()
        return ExtractResult(
            platform = platform,
            title = item.optString("desc", "TikTok 视频").ifBlank { "TikTok 视频" },
            author = item.optJSONObject("author")?.optString("uniqueName").orEmpty()
                .ifBlank { item.optString("author") },
            cover = video.optString("cover").ifBlank { video.optString("originCover") },
            videos = tracks,
            audios = audios,
            durationSec = video.optLong("duration"),
            tip = "海外平台需手机网络能访问 TikTok；下载已附带平台 Referer。"
        )
    }

    // ---------------- Instagram ----------------

    fun parseInstagramHtml(html: String, baseUrl: String): ExtractResult? {
        fromMeta(html, baseUrl, "Instagram")?.let { return it }
        val u = unescape(html)
        val tracks = mutableListOf<Track>()
        Regex(""""video_versions"\s*:\s*\[(.*?)\]""", RegexOption.DOT_MATCHES_ALL).findAll(u).forEach { block ->
            Regex("""\{[^{}]*"url"\s*:\s*"([^"]+)"[^{}]*\}""").findAll(block.value).forEach { m ->
                val obj = runCatching { JSONObject(m.value) }.getOrNull()
                val rawUrl = obj?.optString("url") ?: m.groupValues[1]
                val h = obj?.optInt("height") ?: 0
                trackFromUrl("ig_${tracks.size}", qLabel(h, "视频源 ${tracks.size + 1}"), rawUrl)?.let { t ->
                    if (tracks.none { it.url == t.url }) tracks.add(t)
                }
            }
        }
        if (tracks.isEmpty()) return null
        return ExtractResult(
            platform = "Instagram",
            title = metaContent(html, listOf("og:title")) ?: "Instagram 视频",
            cover = metaContent(html, listOf("og:image")),
            videos = tracks.distinctBy { it.url }.sortedByDescending { Regex("""(\d+)P""").find(it.label)?.groupValues?.get(1)?.toIntOrNull() ?: 0 },
            tip = "公开 Reels/帖子提取。部分帖子需登录才能匿名读取；海外平台需网络可达 Instagram。"
        )
    }

    // ---------------- X / Twitter ----------------

    fun tweetIdOf(url: String): String? =
        Regex("""/(?:status|statuses)/(\d+)""").find(url)?.groupValues?.get(1)

    /** react-tweet 公开 token 算法：(id / 1e15 * PI).toString(36) 去掉 '.' 和 '0' */
    fun syndicationToken(id: String): String {
        val d = (id.toDouble() / 1e15) * Math.PI
        val intPart = BigInteger.valueOf(d.toLong()).toString(36)
        var frac = d - d.toLong()
        val sb = StringBuilder(intPart)
        for (i in 0 until 10) {
            frac *= 36.0
            val digit = frac.toInt().coerceIn(0, 35)
            sb.append(B62[digit])
            frac -= digit
        }
        return sb.toString().replace(".", "").replace("0", "").take(32)
    }

    fun parseTwitterVariants(
        platform: String,
        title: String,
        author: String,
        cover: String?,
        variants: List<Triple<String, Long, String>> // url, bitrate, contentType
    ): ExtractResult? {
        val mp4 = mutableListOf<Track>()
        val hls = mutableListOf<String>()
        variants.forEachIndexed { i, (rawU, bw, ct) ->
            val u = cleanMediaUrl(rawU)
            if (!u.startsWith("https://")) return@forEachIndexed
            if (ct.contains("mpegurl") || u.substringBefore('?').endsWith(".m3u8")) hls.add(u)
            else {
                val kbps = bw / 1000
                val label = if (kbps > 0) "MP4 · ${kbps}K 码率" else "MP4 原画"
                trackFromUrl("tw_$i", label, u)?.let { mp4.add(it) }
            }
        }
        val sortedMp4 = mp4.sortedByDescending { it.bandwidth }
        if (sortedMp4.isEmpty() && hls.isEmpty()) return null
        return ExtractResult(
            platform = platform,
            title = title.ifBlank { "X 视频" },
            author = author,
            cover = cover?.let { cleanMediaUrl(it) },
            videos = sortedMp4,
            hlsMasters = hls.distinct(),
            tip = "X / Twitter 公开推文视频。海外平台需手机网络能访问对应 CDN。"
        )
    }

    fun parseFxTwitterJson(jsonText: String): ExtractResult? {
        val root = runCatching { JSONObject(jsonText) }.getOrNull() ?: return null
        if (root.optInt("code", 200) != 200) return null
        val tweet = root.optJSONObject("tweet") ?: return null
        val videos = tweet.optJSONObject("media")?.optJSONArray("videos") ?: return null
        val variants = mutableListOf<Triple<String, Long, String>>()
        var cover: String? = null
        for (i in 0 until videos.length()) {
            val v = videos.optJSONObject(i) ?: continue
            if (cover == null) cover = v.optString("thumbnail_url").ifBlank { v.optString("thumbnailUrl") }
            v.optJSONArray("variants")?.let { arr ->
                for (j in 0 until arr.length()) {
                    val o = arr.optJSONObject(j) ?: continue
                    variants.add(Triple(o.optString("url"), o.optLong("bitrate"), o.optString("content_type")))
                }
            }
            if (v.optJSONArray("variants") == null) {
                variants.add(Triple(v.optString("url"), 0L, "video/mp4"))
            }
        }
        val text = tweet.optString("text").lineSequence().firstOrNull().orEmpty()
        return parseTwitterVariants(
            "X / Twitter",
            text.take(80),
            tweet.optJSONObject("author")?.optString("name").orEmpty(),
            cover,
            variants
        )
    }

    fun parseSyndicationJson(jsonText: String): ExtractResult? {
        val root = runCatching { JSONObject(jsonText) }.getOrNull() ?: return null
        val md = root.optJSONArray("mediaDetails") ?: return null
        val variants = mutableListOf<Triple<String, Long, String>>()
        var cover: String? = null
        for (i in 0 until md.length()) {
            val m = md.optJSONObject(i) ?: continue
            if (cover == null) cover = m.optString("media_url_https")
            val vi = m.optJSONObject("video_info") ?: continue
            vi.optJSONArray("variants")?.let { arr ->
                for (j in 0 until arr.length()) {
                    val o = arr.optJSONObject(j) ?: continue
                    variants.add(Triple(o.optString("url"), o.optLong("bitrate"), o.optString("content_type")))
                }
            }
        }
        return parseTwitterVariants("X / Twitter", "", root.optJSONObject("user")?.optString("screen_name").orEmpty(), cover, variants)
    }

    // ---------------- Vimeo / 通用网页 ----------------

    fun parseVimeoHtml(html: String, baseUrl: String): ExtractResult? {
        val raw = sliceJson(html, "window.playerConfig") ?: sliceJson(html, "playerConfig")
        val root = raw?.let { runCatching { JSONObject(it) }.getOrNull() }
        val videos = mutableListOf<Track>()
        val hls = mutableListOf<String>()
        if (root != null) {
            walkJson(root) { o ->
                o.optJSONArray("progressive")?.let { arr ->
                    for (i in 0 until arr.length()) {
                        val p = arr.optJSONObject(i) ?: continue
                        val u = p.optString("url")
                        val h = p.optInt("height")
                        if (u.isNotBlank()) trackFromUrl("vm_${h}_$i", qLabel(h), u)?.let { t ->
                            if (videos.none { it.url == t.url }) videos.add(t)
                        }
                    }
                }
                val hlsUrl = o.optString("url")
                if (hlsUrl.contains(".m3u8")) hls.add(cleanMediaUrl(hlsUrl))
            }
        }
        if (videos.isNotEmpty() || hls.isNotEmpty()) {
            return ExtractResult(
                platform = "Vimeo",
                title = root?.optJSONObject("video")?.optString("title").orEmpty().ifBlank { pageTitle(html).ifBlank { "Vimeo 视频" } },
                cover = metaContent(html, listOf("og:image")),
                videos = videos,
                hlsMasters = hls.distinct(),
                tip = "海外平台需手机网络能访问 Vimeo。"
            )
        }
        return fromMeta(html, baseUrl, "Vimeo")
    }

    /** 通用兜底：og:video + <video> 标签 + 页面里嵌的 mp4/m3u8 地址（过滤广告统计域名） */
    fun parseGenericHtml(html: String, baseUrl: String): ExtractResult? {
        fromMeta(html, baseUrl, "网页视频")?.let { return it }
        val u = unescape(html)
        val candidates = LinkedHashSet<String>()
        Regex("""https?://[^"'<>\s\\]{4,220}?\.(?:mp4|m3u8)(?:\?[^"'<>\s\\]*)?""", RegexOption.IGNORE_CASE)
            .findAll(u)
            .map { cleanMediaUrl(it.value) }
            .filter { url ->
                val bad = listOf("doubleclick", "google-analytics", "googletagmanager", "googlesyndication", "tracking", "placeholder", "blank.mp4")
                bad.none { url.lowercase().contains(it) }
            }
            .take(12)
            .forEach { candidates.add(it) }
        if (candidates.isEmpty()) return null
        val videos = mutableListOf<Track>()
        val hls = mutableListOf<String>()
        candidates.forEachIndexed { i, url ->
            if (url.lowercase().substringBefore('?').contains(".m3u8")) hls.add(url)
            else trackFromUrl("g$i", "网页视频 ${i + 1}", url)?.let { videos.add(it) }
        }
        if (videos.isEmpty() && hls.isEmpty()) return null
        return ExtractResult(
            platform = "网页视频",
            title = pageTitle(html).ifBlank { "网页视频" },
            cover = metaContent(html, listOf("og:image"))?.let { resolveUrl(baseUrl, it) },
            videos = videos,
            hlsMasters = hls.distinct(),
            tip = "从网页源码里提取到的公开视频流。"
        )
    }

    // ---------------- 西瓜 / 头条等字节系 SSR 页面兜底 ----------------

    fun parseXiguaHtml(html: String, baseUrl: String): ExtractResult? {
        val u = unescape(html)
        val tracks = mutableListOf<Track>()
        Regex(""""main_url"\s*:\s*"([^"]+)"""").findAll(u).forEach { m ->
            val raw = m.groupValues[1]
            val decoded = decodeMaybeBase64Url(raw)
            trackFromUrl("xg_${tracks.size}", "原画", decoded)?.let { t ->
                if (tracks.none { it.url == t.url }) tracks.add(t)
            }
        }
        if (tracks.isNotEmpty()) {
            return ExtractResult(
                platform = "西瓜视频",
                title = pageTitle(html).ifBlank { "西瓜视频" },
                cover = metaContent(html, listOf("og:image")),
                videos = tracks.take(6),
                tip = "西瓜视频公开页面提取。"
            )
        }
        return fromMeta(html, baseUrl, "西瓜视频")
    }

    private fun decodeMaybeBase64Url(raw: String): String {
        val s = raw.trim()
        if (s.startsWith("http")) return runCatching { URLDecoder.decode(s, "UTF-8") }.getOrDefault(s)
        return runCatching {
            val bytes = Base64.getDecoder().decode(s)
            String(bytes, StandardCharsets.UTF_8).trim()
        }.getOrDefault(s)
    }
}
