package com.mintbox.app.download

import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

/**
 * 国内外主流视频平台的联网解析入口：短链展开、会话 Cookie、接口请求、HLS 清晰度展开。
 * 纯 HTML/JSON 解析在 [SiteExtractors] 中完成（离线单测覆盖）。
 */
object WebVideoParser {

    private val pcHeaders = mapOf(
        "User-Agent" to Net.UA_PC,
        "Accept-Language" to "zh-CN,zh;q=0.9,en;q=0.8",
        "Accept" to "text/html,application/xhtml+xml,application/json;q=0.9,*/*;q=0.8"
    )

    private val fileExtRe = Regex(
        """\.(mp4|m4v|mov|mkv|flv|webm|mp3|m4a|aac|flac|m3u8)(?:$|\?)""",
        RegexOption.IGNORE_CASE
    )

    fun isDirectMediaUrl(url: String): Boolean {
        val path = url.substringBefore('#')
        val last = path.substringAfterLast('/')
        val qIdx = last.indexOf('?')
        val name = if (qIdx >= 0) last.substring(0, qIdx) else last
        val dot = name.lastIndexOf('.')
        if (dot < 0) return false
        val ext = name.substring(dot).lowercase()
        return ext in listOf(".mp4", ".m4v", ".mov", ".mkv", ".flv", ".webm", ".mp3", ".m4a", ".aac", ".flac", ".m3u8")
    }

    private fun hostOf(url: String): String =
        runCatching { java.net.URI(url).host.orEmpty() }.getOrDefault("")

    suspend fun parse(link: String): ParsedMedia {
        val url = MediaParser.extract(link) ?: throw ParseError("没识别到链接，请粘贴以 http 开头的地址")
        if (isDirectMediaUrl(url)) {
            return if (url.contains(".m3u8", ignoreCase = true)) DirectParser.hls(url) else DirectParser.file(url)
        }
        val host = hostOf(url).lowercase()
        try {
            return when {
                host.endsWith("kuaishou.com") || host.contains("kuaishou.") || host.endsWith("kwai.com") ||
                    host.endsWith("chenzhongtech.com") || host.endsWith("gifshow.com") ->
                    parseKuaishou(url)
                host.endsWith("xiaohongshu.com") || host.contains("xhslink.") || host.endsWith("rednote.com") ->
                    parseXhs(url)
                host.contains("weibo.com") || host.contains("weibo.cn") || host == "t.cn" ->
                    parseWeibo(url)
                host.contains("ixigua.com") || host.contains("toutiao.com") ->
                    parseXigua(url)
                host.contains("youtube.com") || host.endsWith("youtu.be") ->
                    parseYoutube(url)
                host.contains("tiktok.com") || host.contains("tiktokv.com") || host.endsWith("vm.tiktok.com") ->
                    parseTikTok(url)
                host.contains("instagram.com") || host.endsWith("instagr.am") ->
                    parseInstagram(url)
                host.endsWith("x.com") || host.endsWith("twitter.com") || host.endsWith("vxtwitter.com") || host.endsWith("fxtwitter.com") ->
                    parseTwitter(url)
                host.contains("vimeo.com") ->
                    parseVimeo(url)
                else -> parseGenericWeb(url)
            }
        } catch (e: ParseError) {
            throw e
        } catch (e: Exception) {
            val msg = (e.message ?: "").lowercase()
            val hint = if (msg.contains("timeout") || msg.contains("timed out") || msg.contains("failed to connect") || msg.contains("unable to resolve host") || msg.contains("unknownhost")) {
                if (host.contains("youtube") || host.contains("youtu.be") || host.contains("tiktok") || host.contains("instagram") || host.endsWith("x.com") || host.contains("twitter") || host.contains("vimeo")) {
                    "连不上该平台服务器。海外平台（YouTube / TikTok / Instagram / X 等）需要手机网络能直接访问对应网站。"
                } else {
                    "网络连接超时或无法连接到 ${host}，请检查网络后重试。"
                }
            } else {
                e.message ?: "解析失败"
            }
            throw ParseError(hint.take(140))
        }
    }

    /** 把 master m3u8 展开成多档清晰度 Track（ext=ts 触发 DownloadCenter 的 HLS 分片下载） */
    private suspend fun expandHls(masters: List<String>, headers: Map<String, String>): List<Track> {
        if (masters.isEmpty()) return emptyList()
        return masters.distinct().flatMap { mUrl ->
            val vars = runCatching { Hls.variants(mUrl, headers) }.getOrNull()
            if (vars.isNullOrEmpty()) {
                listOf(Track("hls_${mUrl.hashCode()}", "HLS 流", mUrl, 0, false, false, "ts", "video/mp2t"))
            } else {
                vars.map { v ->
                    Track("hls_${v.url.hashCode()}", v.label, v.url, v.bandwidth, false, false, "ts", "video/mp2t")
                }
            }
        }.distinctBy { it.url }
    }

    private suspend fun toParsed(r: SiteExtractors.ExtractResult, headers: Map<String, String>, sourceUrl: String): ParsedMedia {
        val hlsTracks = expandHls(r.hlsMasters, headers)
        val allVideos = (r.videos + hlsTracks).distinctBy { it.url }
        val kind = if (r.isImageSet) MediaKind.IMAGE_SET else MediaKind.VIDEO
        return ParsedMedia(
            platform = r.platform,
            title = r.title,
            author = r.author,
            cover = r.cover,
            kind = kind,
            videos = if (kind == MediaKind.IMAGE_SET) emptyList() else allVideos,
            audios = r.audios,
            images = r.images,
            durationSec = r.durationSec,
            tip = r.tip,
            headers = headers,
            sourceUrl = sourceUrl
        )
    }

    // ---------------- 快手 ----------------

    private suspend fun parseKuaishou(url: String): ParsedMedia {
        val headers = mapOf("User-Agent" to Net.UA_PC, "Referer" to "https://www.kuaishou.com/", "Accept-Language" to "zh-CN,zh;q=0.9")
        val jar = MemoryCookieJar()
        val (finalUrl, html) = sessionText(url, headers, jar)
        val r = SiteExtractors.parseKuaishou(html, finalUrl)
        if (r != null && !r.isEmpty) return toParsed(r, mapOf("User-Agent" to Net.UA_PC, "Referer" to "https://www.kuaishou.com/"), url)
        throw ParseError("快手没解析到视频地址：请确认是单条作品分享链接（而非直播或主页），或作品已删除/设为私密")
    }

    // ---------------- 小红书 ----------------

    private suspend fun parseXhs(url: String): ParsedMedia {
        val headers = mapOf("User-Agent" to Net.UA_PC, "Referer" to "https://www.xiaohongshu.com/", "Accept-Language" to "zh-CN,zh;q=0.9")
        val jar = MemoryCookieJar()
        runCatching { sessionText("https://www.xiaohongshu.com/explore", headers, jar) }
        val (finalUrl, html) = sessionText(url, headers, jar)
        val r = SiteExtractors.parseXhs(html, finalUrl)
        if (r != null && !r.isEmpty) {
            val dlHeaders = mapOf("User-Agent" to Net.UA_PC, "Referer" to "https://www.xiaohongshu.com/")
            val m = toParsed(r, dlHeaders, url)
            if (m.kind == MediaKind.IMAGE_SET || m.videos.isNotEmpty()) return m
        }
        throw ParseError("小红书没解析到内容：请用 App 内「分享 → 复制链接」（带 xsec_token 参数），纯 explore/数字ID 短地址会被平台拦截")
    }

    // ---------------- 微博 ----------------

    private suspend fun ensureWeiboVisitorCookie(jar: MemoryCookieJar) {
        sessionText("https://weibo.com/", pcHeaders, jar)
        val g = sessionPost(
            "https://passport.weibo.com/visitor/genvisitor",
            "cb=gen_callback&fp=%7B%22os%22%3A%221%22%7D",
            "application/x-www-form-urlencoded",
            mapOf("User-Agent" to Net.UA_PC, "Referer" to "https://weibo.com/"),
            jar
        )
        val tid = Regex(""""tid":"([^"]+)"""").find(g)?.groupValues?.get(1)
            ?: throw ParseError("微博访客授权失败（genvisitor）")
        sessionText(
            "https://passport.weibo.com/visitor/visitor?a=incarnate&t=$tid&w=2&c=095&gc=&cb=cross_domain&from=weibo",
            mapOf("User-Agent" to Net.UA_PC, "Referer" to "https://weibo.com/"),
            jar
        )
    }

    private suspend fun parseWeibo(url: String): ParsedMedia {
        val jar = MemoryCookieJar()
        ensureWeiboVisitorCookie(jar)
        val finalUrl: String = if (url.contains("t.cn/") || url.contains("weibo.cn/sinaurl")) {
            runCatching { sessionText(url, pcHeaders, jar).first }.getOrDefault(url)
        } else url

        val mid = SiteExtractors.midFromWeiboUrl(finalUrl) ?: SiteExtractors.midFromWeiboUrl(url)
        val h = mapOf(
            "User-Agent" to Net.UA_PC,
            "Referer" to finalUrl.ifBlank { "https://weibo.com/" },
            "X-Requested-With" to "XMLHttpRequest"
        )
        if (mid != null) {
            val body = runCatching { sessionText("https://weibo.com/ajax/statuses/show?id=$mid", h, jar).second }.getOrNull()
            if (body != null) {
                val r = SiteExtractors.parseWeiboStatusJson(body)
                if (r != null && !r.isEmpty) {
                    // 下载头里不带 Cookie（视频 CDN 用签名 URL 鉴权），保护账号凭据不外发给 CDN
                    return toParsed(r, mapOf("User-Agent" to Net.UA_PC, "Referer" to "https://weibo.com/"), url)
                }
            }
        }
        // 若接口未出流，退而抓公开页面 og:video
        val page = runCatching { sessionText(finalUrl, h, jar).second }.getOrNull()
        if (page != null) {
            val r = SiteExtractors.fromMeta(page, finalUrl, "微博") ?: SiteExtractors.parseGenericHtml(page, finalUrl)
            if (r != null && !r.isEmpty) return toParsed(r, mapOf("User-Agent" to Net.UA_PC, "Referer" to "https://weibo.com/"), url)
        }
        throw ParseError("微博没解析到视频：可能是非公开微博（仅粉丝/好友可见）、链接已删除，或链接不含微博正文 ID。推荐粘贴「微博正文」链接 weibo.com/用户名/正文ID")
    }

    // ---------------- 西瓜 / 头条 ----------------

    private suspend fun parseXigua(url: String): ParsedMedia {
        val headers = mapOf("User-Agent" to Net.UA_PC, "Referer" to "https://www.ixigua.com/", "Accept-Language" to "zh-CN,zh;q=0.9")
        val (finalUrl, html) = sessionText(url, headers, MemoryCookieJar())
        val r = SiteExtractors.parseXiguaHtml(html, finalUrl) ?: SiteExtractors.fromMeta(html, finalUrl, "西瓜视频")
        if (r != null && !r.isEmpty) return toParsed(r, headers, url)
        throw ParseError("西瓜视频网页触发了平台滑块验证（需要浏览器执行 JS），暂时没拿到播放流。可以改用分享链接里的直链，或换其他平台")
    }

    // ---------------- YouTube ----------------

    private suspend fun parseYoutube(url: String): ParsedMedia {
        val resolved = if (SiteExtractors.youtubeVideoId(url) == null && url.contains("youtu.be")) {
            runCatching { Net.resolve(url, pcHeaders) }.getOrDefault(url)
        } else url
        val id = SiteExtractors.youtubeVideoId(resolved)
            ?: throw ParseError("没识别到 YouTube 视频 ID，请粘贴 watch?v=...、youtu.be/... 或 Shorts 链接")

        val headers = mapOf(
            "User-Agent" to Net.UA_PC,
            "Accept-Language" to "en-US,en;q=0.9",
            "Cookie" to "SOCS=CAI"
        )
        val jar = MemoryCookieJar()
        var r: SiteExtractors.ExtractResult? = null
        val webTry = runCatching { sessionText("https://www.youtube.com/watch?v=$id&hl=en", headers, jar).second }.getOrNull()
        if (webTry != null) r = SiteExtractors.youtubePageResult(webTry)

        if (r == null || (r.videos.isEmpty() && r.hlsMasters.isEmpty())) {
            val body = SiteExtractors.youtubeAndroidBody(id)
            val inner = runCatching {
                sessionPost(
                    "https://www.youtube.com/youtubei/v1/player?key=AIzaSyAO_FJ2SlqU8Q4STEHLGCilw_Y9_11qcW8",
                    body,
                    "application/json; charset=utf-8",
                    mapOf("User-Agent" to "com.google.android.youtube/19.09.37 (Linux; U; Android 11) gzip", "Content-Type" to "application/json")
                )
            }.getOrNull()
            if (inner != null) r = SiteExtractors.parseYoutubePlayerJson(inner)
        }
        if (r == null || (r.videos.isEmpty() && r.hlsMasters.isEmpty())) {
            throw ParseError("YouTube 未返回可下载流：该视频可能要求登录验证（仅限会员/私密/年龄限制），或当前网络无法访问 YouTube")
        }
        return toParsed(r, headers, url)
    }

    // ---------------- TikTok ----------------

    private suspend fun parseTikTok(url: String): ParsedMedia {
        val headers = mapOf("User-Agent" to Net.UA_PC, "Referer" to "https://www.tiktok.com/", "Accept-Language" to "en-US,en;q=0.9")
        val (finalUrl, html) = sessionText(url, headers, MemoryCookieJar())
        val r = SiteExtractors.parseTikTokHtml(html, finalUrl)
        if (r != null && !r.isEmpty) return toParsed(r, headers, url)
        throw ParseError("TikTok 没解析到视频：可能触发了验证码、作品受限或需要登录。海外平台需手机网络能访问 TikTok")
    }

    // ---------------- Instagram ----------------

    private suspend fun parseInstagram(url: String): ParsedMedia {
        val headers = mapOf("User-Agent" to Net.UA_PC, "Referer" to "https://www.instagram.com/", "Accept-Language" to "en-US,en;q=0.9")
        val (finalUrl, html) = sessionText(url, headers, MemoryCookieJar())
        val r = SiteExtractors.parseInstagramHtml(html, finalUrl)
        if (r != null && !r.isEmpty) return toParsed(r, headers, url)
        throw ParseError("Instagram 没解析到视频：公开 Reels/帖子在不登录时可能被风控拦截，海外平台需手机网络能访问 Instagram")
    }

    // ---------------- X / Twitter ----------------

    private suspend fun parseTwitter(url: String): ParsedMedia {
        var id = SiteExtractors.tweetIdOf(url)
        if (id == null && !url.contains("/status")) {
            val resolved = runCatching { Net.resolve(url, pcHeaders) }.getOrDefault(url)
            id = SiteExtractors.tweetIdOf(resolved)
        }
        if (id == null) throw ParseError("没识别到推文 ID，请粘贴含 /status/数字 的 X（推特）推文链接")

        val headers = mapOf("User-Agent" to Net.UA_PC, "Referer" to "https://x.com/")
        val tasks = coroutineScope {
            val fxt = async {
                runCatching {
                    sessionText("https://api.fxtwitter.com/status/$id", mapOf("User-Agent" to "Mozilla/5.0"), MemoryCookieJar()).second
                }.getOrNull()
            }
            val syn = async {
                runCatching {
                    val tok = SiteExtractors.syndicationToken(id)
                    sessionText("https://cdn.syndication.twimg.com/tweet-result?id=$id&lang=en&token=$tok", pcHeaders, MemoryCookieJar()).second
                }.getOrNull()
            }
            Pair(fxt.await(), syn.await())
        }
        tasks.first?.let { body -> SiteExtractors.parseFxTwitterJson(body)?.let { if (!it.isEmpty) return toParsed(it, headers, url) } }
        tasks.second?.let { body -> SiteExtractors.parseSyndicationJson(body)?.let { if (!it.isEmpty) return toParsed(it, headers, url) } }
        throw ParseError("X / Twitter 没解析到视频：可能是私密/已删除推文或需要登录，也可能是当前网络无法访问 X 的服务器")
    }

    // ---------------- Vimeo 与通用网页 ----------------

    private suspend fun parseVimeo(url: String): ParsedMedia {
        val headers = mapOf("User-Agent" to Net.UA_PC, "Referer" to "https://vimeo.com/")
        val (finalUrl, html) = sessionText(url, headers, MemoryCookieJar())
        val r = SiteExtractors.parseVimeoHtml(html, finalUrl) ?: SiteExtractors.parseGenericHtml(html, finalUrl)
        if (r != null && !r.isEmpty) return toParsed(r, headers, url)
        throw ParseError("Vimeo 没解析到视频，海外平台需手机网络能访问 Vimeo")
    }

    private suspend fun parseGenericWeb(url: String): ParsedMedia {
        val headers = mapOf("User-Agent" to Net.UA_PC, "Referer" to url, "Accept-Language" to "zh-CN,zh;q=0.9")
        val (finalUrl, html) = sessionText(url, headers, MemoryCookieJar())
        val r = SiteExtractors.fromMeta(html, finalUrl, siteLabel(hostOf(finalUrl)))
            ?: SiteExtractors.parseGenericHtml(html, finalUrl)
        if (r != null && !r.isEmpty) return toParsed(r, headers, url)
        throw ParseError("没在这个网页里找到公开视频地址。如果是直链文件，请直接粘贴 .mp4 或 .m3u8 结尾的地址")
    }

    private fun siteLabel(host: String): String = when {
        host.contains("weishi") || host.contains("qq.com") -> "微视 / 腾讯"
        host.contains("zhihu") -> "知乎"
        host.contains("sohu") -> "搜狐"
        host.contains("163") -> "网易"
        else -> host.removePrefix("www.").ifBlank { "网页" }
    }
}
