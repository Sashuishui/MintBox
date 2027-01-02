package com.mintbox.app.download.video

import com.mintbox.app.download.ImageItem
import com.mintbox.app.download.MediaKind
import com.mintbox.app.download.ParsedMedia
import com.mintbox.app.download.Pref
import com.mintbox.app.download.Track
import kotlinx.coroutines.CancellationException

/**
 * 平台解析入口：把「识别链接 → 展开短链 → 取本机 Cookie → 交给解析器 → 转成本项目的 [ParsedMedia]」
 * 串成一步。
 *
 * 解析器本身移植自 YunX（云析，AGPL-3.0）；这里只做本项目自己的接线：
 * Cookie 来自「我的 → 配置」，结果转成下载页已经在用的 [ParsedMedia]，下载与合轨链路不用改。
 */
object VideoBridge {

    /**
     * 识别并解析平台链接。
     *
     * 不是已支持的平台链接时返回 null，交给通用解析（m3u8 / 直链 / 网页视频）；
     * 识别到了但解析失败一律抛 [VideoParseException]。
     */
    suspend fun parse(text: String): ParsedMedia? {
        val link = VideoLinkParser.parse(text) ?: return null
        val resolved = if (link.isShortLink) expandShortLink(link) else link
        val parser = VideoParsers.of(resolved.platform)
            ?: throw VideoParseException(
                VideoParseErrorKind.UNSUPPORTED,
                "暂不支持 ${resolved.platform.displayName} 的这种链接"
            )
        val cookie = Pref.cookie(resolved.platform.cookieDomain)
        return parser.parse(resolved, cookie).secure().toParsedMedia()
    }

    /**
     * 展开短链（v.douyin.com / xhslink.com / b23.tv …）：跟随一次重定向拿到终址后重新识别。
     * 最多跟 5 跳；拿到终址却识别不出资源 id 时，退回带终址的原结果交给解析器处理。
     */
    private suspend fun expandShortLink(link: DetectedVideoLink): DetectedVideoLink {
        var current = link
        repeat(5) {
            // 抖音与快手的分享短链只认移动端 UA：桌面 UA 会被引到 SPA 页，既拿不到 Location 也没有数据
            val ua = if (current.platform == VideoPlatform.DOUYIN || current.platform == VideoPlatform.KUAISHOU) {
                VideoHttp.UA_IPHONE
            } else {
                VideoHttp.UA_CHROME
            }
            val next = VideoHttp.expandRedirect(current.url, mapOf("User-Agent" to ua)) ?: return current
            val reidentified = VideoLinkParser.parse(next) ?: return current.copy(url = next)
            if (!reidentified.isShortLink) return reidentified
            current = reidentified
        }
        return current
    }

    /**
     * 把所有直链归一化成 https。
     *
     * 小红书等平台的图片直链是明文 http，而本应用全局禁止明文流量，不升级的话下载会直接失败。
     */
    private fun VideoParseResult.secure(): VideoParseResult = copy(
        medias = medias.map {
            it.copy(url = VideoHttp.secureUrl(it.url), audioUrl = VideoHttp.secureUrl(it.audioUrl))
        }
    )

    /** 解析结果 → 下载页用的 [ParsedMedia]（每个媒体自带请求头，分轨视频带上配套音轨） */
    private fun VideoParseResult.toParsedMedia(): ParsedMedia {
        if (medias.isEmpty()) {
            throw VideoParseException(VideoParseErrorKind.UNKNOWN, "没解析到可下载的内容")
        }
        val videos = mutableListOf<Track>()
        val audios = mutableListOf<Track>()
        val images = mutableListOf<ImageItem>()
        val videoCount = medias.count { it.kind == VideoMediaKind.VIDEO }

        medias.forEachIndexed { i, m ->
            when (m.kind) {
                VideoMediaKind.VIDEO -> {
                    val label = when {
                        m.quality.isNotBlank() && videoCount > 1 -> "P${videos.size + 1} · ${m.quality}"
                        m.quality.isNotBlank() -> m.quality
                        videoCount > 1 -> "P${videos.size + 1}"
                        else -> "默认画质"
                    }
                    videos += Track(
                        id = "v$i",
                        label = label,
                        url = m.url,
                        dash = m.audioUrl.isNotBlank(),
                        ext = if (m.isHls) "ts" else extOf(m.fileName, "mp4"),
                        mime = if (m.isHls) "video/mp2t" else "video/mp4",
                        headers = m.headers,
                        audioUrl = m.audioUrl,
                        audioHeaders = m.audioHeaders
                    )
                }

                VideoMediaKind.AUDIO -> audios += Track(
                    id = "a$i",
                    label = m.quality.ifBlank { "音频" },
                    url = m.url,
                    isAudio = true,
                    ext = extOf(m.fileName, "m4a"),
                    mime = "audio/mp4",
                    headers = m.headers
                )

                VideoMediaKind.IMAGE -> images += ImageItem(
                    url = m.url,
                    width = 0,
                    height = 0,
                    headers = m.headers
                )
            }
        }

        val isImageSet = videos.isEmpty() && images.isNotEmpty()
        return ParsedMedia(
            platform = platform.displayName,
            title = title.ifBlank { "${platform.displayName} 作品" },
            author = author,
            cover = cover.ifBlank { null },
            kind = if (isImageSet) MediaKind.IMAGE_SET else MediaKind.VIDEO,
            videos = videos,
            audios = audios,
            images = images,
            tip = notice,
            sourceUrl = url
        )
    }

    /** 文件名里的扩展名（没有就用兜底） */
    private fun extOf(fileName: String, fallback: String): String =
        fileName.substringAfterLast('.', "").lowercase()
            .takeIf { it.length in 1..4 && it.all(Char::isLetterOrDigit) }
            ?: fallback
}

/** 平台解析失败时给用户看的一句话（[ParseError] 之外的解析器异常统一走这里） */
fun Throwable.toUserMessage(): String = when (this) {
    is CancellationException -> throw this
    is VideoParseException -> userMessage()
    else -> message?.takeIf { it.isNotBlank() } ?: "解析失败"
}
