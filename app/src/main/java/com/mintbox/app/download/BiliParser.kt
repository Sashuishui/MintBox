package com.mintbox.app.download

import org.json.JSONObject

object BiliParser {

    private val bvRegex = Regex("BV[0-9A-Za-z]{10}")
    private val avRegex = Regex("av(\\d+)", RegexOption.IGNORE_CASE)

    private fun headers(): MutableMap<String, String> {
        val h = mutableMapOf(
            "User-Agent" to Net.UA_PC,
            "Referer" to "https://www.bilibili.com/",
            "Origin" to "https://www.bilibili.com"
        )
        val cookie = Pref.sessdata
        if (cookie.isNotBlank()) h["Cookie"] = "SESSDATA=$cookie"
        return h
    }

    suspend fun parse(link: String, cid: Long = 0L): ParsedMedia {
        var url = link
        if (url.contains("b23.tv")) {
            url = runCatching { Net.resolve(url, headers()) }.getOrDefault(url)
        }
        val bvid = bvRegex.find(url)?.value
        val aid = if (bvid == null) avRegex.find(url)?.groupValues?.get(1) else null
        if (bvid == null && aid == null) throw ParseError("没识别到 BV 号，请粘贴 B 站视频链接")

        val idQuery = if (bvid != null) "bvid=$bvid" else "aid=$aid"
        val viewRoot = JSONObject(Net.text("https://api.bilibili.com/x/web-interface/view?$idQuery", headers()))
        if (viewRoot.optInt("code") != 0) {
            throw ParseError("B 站接口返回：${viewRoot.optString("message", "未知错误")}")
        }
        val d = viewRoot.getJSONObject("data")
        val title = d.optString("title", "B 站视频")
        val author = d.optJSONObject("owner")?.optString("name").orEmpty()
        val cover = d.optString("pic").ifBlank { null }
        val duration = d.optLong("duration")

        val pages = mutableListOf<PageRef>()
        d.optJSONArray("pages")?.let { arr ->
            for (i in 0 until arr.length()) {
                val p = arr.getJSONObject(i)
                pages.add(PageRef(p.optLong("cid"), p.optString("part", "P${i + 1}")))
            }
        }
        val useCid = if (cid > 0L) cid else (pages.firstOrNull()?.cid ?: d.optLong("cid"))

        val playUrl =
            "https://api.bilibili.com/x/player/playurl?$idQuery&cid=$useCid&qn=127&fnval=17&fourk=1&platform=html5"
        val playRoot = JSONObject(Net.text(playUrl, headers()))
        if (playRoot.optInt("code") != 0) {
            throw ParseError("取播放地址失败：${playRoot.optString("message", "未知错误")}")
        }
        val pd = playRoot.getJSONObject("data")

        val videoMap = LinkedHashMap<Int, Track>()
        val audioMap = LinkedHashMap<Int, Track>()

        pd.optJSONObject("dash")?.let { dash ->
            dash.optJSONArray("video")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val u = o.optString("baseUrl").ifBlank { o.optString("base_url") }
                    if (u.isBlank()) continue
                    val qid = o.optInt("id")
                    val bw = o.optLong("bandwidth")
                    val old = videoMap[qid]
                    if (old == null || bw > old.bandwidth) {
                        val h = o.optInt("height")
                        val label = qLabel(qid) + if (h > 0) " · ${h}P" else ""
                        videoMap[qid] = Track(
                            id = "v$qid",
                            label = label,
                            url = u,
                            bandwidth = bw,
                            dash = true,
                            ext = "mp4",
                            mime = "video/mp4"
                        )
                    }
                }
            }
            dash.optJSONArray("audio")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val u = o.optString("baseUrl").ifBlank { o.optString("base_url") }
                    if (u.isBlank()) continue
                    val qid = o.optInt("id")
                    val bw = o.optLong("bandwidth")
                    val old = audioMap[qid]
                    if (old == null || bw > old.bandwidth) {
                        audioMap[qid] = Track(
                            id = "a$qid",
                            label = audioLabel(qid),
                            url = u,
                            bandwidth = bw,
                            isAudio = true,
                            ext = "m4a",
                            mime = "audio/mp4"
                        )
                    }
                }
            }
        }

        // 低清晰度完整文件（自带声音）：durl 仅一个分片时才可直接用
        var combined: Track? = null
        pd.optJSONArray("durl")?.let { arr ->
            if (arr.length() == 1) {
                val u = arr.optJSONObject(0)?.optString("url").orEmpty()
                if (u.isNotBlank()) {
                    val qid = pd.optInt("quality", 32)
                    combined = Track(
                        id = "c$qid",
                        label = qLabel(qid) + " · 完整文件",
                        url = u,
                        dash = false,
                        ext = "mp4",
                        mime = "video/mp4"
                    )
                }
            }
        }

        val videos = mutableListOf<Track>()
        combined?.let { videos.add(it) }
        videos.addAll(videoMap.values.sortedByDescending { it.id.removePrefix("v").toIntOrNull() ?: 0 })
        val audios = audioMap.values.sortedByDescending { it.id.removePrefix("a").toIntOrNull() ?: 0 }

        if (videos.isEmpty()) throw ParseError("没取到可下载的视频流，可能需要在「我的」里配置 SESSDATA")

        val tip = StringBuilder("DASH 高清档是音视频分离的，App 会把视频轨和音频轨分别存好；720P 及以下可选「完整文件」。")
        if (Pref.sessdata.isBlank()) tip.append(" 未登录时清晰度一般最高 480P/720P。")

        return ParsedMedia(
            platform = "哔哩哔哩",
            title = title,
            author = author,
            cover = cover,
            kind = MediaKind.VIDEO,
            videos = videos,
            audios = audios,
            pages = pages,
            currentCid = useCid,
            durationSec = duration,
            tip = tip.toString(),
            headers = headers(),
            sourceUrl = link
        )
    }

    private fun qLabel(id: Int): String = when (id) {
        127 -> "8K 超清"
        126 -> "杜比视界"
        125 -> "HDR 真彩"
        120 -> "4K 超清"
        116 -> "1080P60"
        112 -> "1080P+"
        80 -> "1080P 高清"
        74 -> "720P60"
        64 -> "720P 高清"
        32 -> "480P 清晰"
        16 -> "360P 流畅"
        6 -> "240P 极速"
        else -> "${id}P"
    }

    private fun audioLabel(id: Int): String = when (id) {
        30216 -> "64K 流畅"
        30232 -> "132K 标准"
        30280 -> "192K 高品质"
        30250 -> "杜比全景声"
        30251 -> "Hi-Res 无损"
        else -> "音频 $id"
    }
}
