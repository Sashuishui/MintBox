package com.mintbox.app.download

import org.json.JSONObject

object DouyinParser {

    private val idRegex = Regex("(?:/video/|/note/|/share/video/|/share/note/|modal_id=)(\\d{15,25})")

    private fun mobileHeaders(): MutableMap<String, String> = mutableMapOf(
        "User-Agent" to Net.UA_M,
        "Referer" to "https://www.douyin.com/",
        "Accept" to "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8",
        "Accept-Language" to "zh-CN,zh;q=0.9"
    )

    private fun clean(u: String): String = u
        .replace("playwm", "play")
        .replace("watermark=1", "watermark=0")

    suspend fun parse(link: String): ParsedMedia {
        var finalUrl = link
        if (link.contains("v.douyin.com")) {
            finalUrl = runCatching { Net.resolve(link, mobileHeaders()) }.getOrDefault(link)
        }
        val id = idRegex.find(finalUrl)?.groupValues?.get(1)
            ?: idRegex.find(link)?.groupValues?.get(1)
            ?: throw ParseError("没识别到抖音作品 ID，请用「分享 → 复制链接」得到的短链")

        val pageUrl = "https://www.iesdouyin.com/share/video/$id/"
        var item: JSONObject? = null
        runCatching { findItem(Net.text(pageUrl, mobileHeaders())) }.getOrNull()?.let { item = it }
        if (item == null) {
            runCatching {
                val j = JSONObject(
                    Net.text("https://www.iesdouyin.com/web/api/v2/aweme/iteminfo/?item_ids=$id", mobileHeaders())
                )
                j.optJSONArray("item_list")?.optJSONObject(0)
            }.getOrNull()?.let { item = it }
        }
        val it0 = item ?: throw ParseError("抖音解析失败：链接可能过期或接口调整，可改用「直链下载」")

        val desc = it0.optString("desc", "抖音作品")
        val author = it0.optJSONObject("author")?.optString("nickname").orEmpty()

        // 图文 / 图集
        val imagesArr = it0.optJSONArray("images")
        if (imagesArr != null && imagesArr.length() > 0) {
            val list = mutableListOf<ImageItem>()
            for (i in 0 until imagesArr.length()) {
                val o = imagesArr.optJSONObject(i) ?: continue
                val urls = o.optJSONArray("url_list") ?: o.optJSONArray("download_url_list") ?: continue
                if (urls.length() == 0) continue
                val orig = urls.optString(0)
                val dl = o.optJSONArray("download_url_list")
                val wm = if (dl != null && dl.length() > 0) dl.optString(0) else urls.optString(urls.length() - 1)
                list.add(ImageItem(clean(orig), clean(wm), o.optInt("width"), o.optInt("height")))
            }
            if (list.isEmpty()) throw ParseError("这组图文没解析到可用图片")
            return ParsedMedia(
                platform = "抖音图文",
                title = desc,
                author = author,
                cover = list.first().url,
                kind = MediaKind.IMAGE_SET,
                images = list,
                tip = "共 ${list.size} 张，默认全选可逐张取消；「去水印」取原始地址，「带水印」取下载地址。",
                headers = mobileHeaders(),
                sourceUrl = link
            )
        }

        // 视频
        val videoObj = it0.optJSONObject("video")
        val tracks = mutableListOf<Track>()
        videoObj?.optJSONArray("bit_rate")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val addr = o.optJSONObject("play_addr") ?: continue
                val u = addr.optJSONArray("url_list")?.optString(0).orEmpty()
                if (u.isBlank()) continue
                val h = addr.optInt("height")
                val gear = o.optString("gear_name")
                val label = buildString {
                    if (h > 0) append("${h}P")
                    if (gear.isNotBlank()) {
                        if (isNotEmpty()) append(" · ")
                        append(gear)
                    }
                    if (isEmpty()) append("原画")
                }
                tracks.add(Track("b$i", label, clean(u), o.optLong("bit_rate"), false, false, "mp4", "video/mp4"))
            }
        }
        if (tracks.isEmpty()) {
            val u = videoObj?.optJSONObject("play_addr")?.optJSONArray("url_list")?.optString(0).orEmpty()
            if (u.isNotBlank()) tracks.add(Track("v0", "原画", clean(u), 0, false, false, "mp4", "video/mp4"))
        }
        if (tracks.isEmpty()) throw ParseError("没取到抖音视频地址，可能是直播或受限作品")

        val audios = mutableListOf<Track>()
        val musicUrl = it0.optJSONObject("music")
            ?.optJSONObject("play_url")
            ?.optJSONArray("url_list")
            ?.optString(0)
            .orEmpty()
        if (musicUrl.isNotBlank()) {
            audios.add(Track("m0", "原声", clean(musicUrl), 0, false, true, "m4a", "audio/mp4"))
        }

        val uniq = tracks.distinctBy { it.url }
            .sortedByDescending { it.label.substringBefore("P").toIntOrNull() ?: 0 }
        val durationSec = (videoObj?.optLong("duration") ?: 0L) / 1000

        return ParsedMedia(
            platform = "抖音",
            title = desc,
            author = author,
            cover = null,
            kind = MediaKind.VIDEO,
            videos = uniq,
            audios = audios,
            durationSec = durationSec,
            tip = "默认取无水印地址；多条清晰度来自接口的码率列表，能不能选到高清取决于作品本身。",
            headers = mobileHeaders(),
            sourceUrl = link
        )
    }

    private fun findItem(html: String): JSONObject? {
        val key = "_ROUTER_DATA"
        val idx = html.indexOf(key)
        if (idx < 0) return null
        val start = html.indexOf('{', idx)
        if (start < 0) return null
        val json = sliceJson(html, start) ?: return null
        val root = JSONObject(json)
        val loader = root.optJSONObject("loaderData") ?: return null
        val keys = loader.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            val page = loader.optJSONObject(k) ?: continue
            val res = page.optJSONObject("videoInfoRes") ?: continue
            val list = res.optJSONArray("item_list") ?: continue
            if (list.length() > 0) return list.optJSONObject(0)
        }
        return null
    }

    /** 从 start 位置的 '{' 开始按括号配平截取一个完整 JSON 对象 */
    private fun sliceJson(s: String, start: Int): String? {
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
}
