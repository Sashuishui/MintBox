package com.mintbox.app.download

import com.mintbox.app.download.video.VideoBridge
import kotlinx.coroutines.CancellationException

/**
 * 链接路由：平台解析（抖音 / B 站 / 快手 / 小红书 / 微博 / AcFun / Pixiv / 公众号）→ 通用解析
 */
object MediaParser {

    private val urlRegex = Regex("https?://[^\\s，。、\"'<>()（）]+")

    fun extract(text: String): String? = urlRegex.find(text)?.value

    suspend fun parse(input: String): ParsedMedia {
        val url = extract(input) ?: throw ParseError("没识别到链接，请粘贴以 http 开头的地址")
        // ① 平台解析；失败时记下它的报错（更具体），再试通用解析
        var platformError: Exception? = null
        try {
            VideoBridge.parse(input)?.let { return it }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            platformError = e
        }
        // ② 通用解析：m3u8 / 直链 / 网页视频
        return try {
            generic(url)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            throw platformError ?: e
        }
    }

    private suspend fun generic(url: String): ParsedMedia = when {
        url.lowercase().substringBefore('?').contains(".m3u8") -> DirectParser.hls(url)
        WebVideoParser.isDirectMediaUrl(url) -> DirectParser.file(url)
        else -> WebVideoParser.parse(url)
    }
}

object DirectParser {

    suspend fun hls(url: String): ParsedMedia {
        val vars = Hls.variants(url, mapOf("User-Agent" to Net.UA_M))
        val tracks = vars.map {
            Track(
                id = it.url,
                label = it.label,
                url = it.url,
                bandwidth = it.bandwidth,
                ext = "ts",
                mime = "video/mp2t"
            )
        }
        return ParsedMedia(
            platform = "HLS 直链",
            title = url.substringAfterLast('/').substringBefore('?').ifBlank { "m3u8 视频" },
            author = "",
            cover = null,
            kind = MediaKind.VIDEO,
            videos = tracks,
            tip = "m3u8 会按分片下载并拼接成 .ts 文件，保存到 Movies/万象盒。",
            headers = mapOf("User-Agent" to Net.UA_M),
            sourceUrl = url
        )
    }

    suspend fun file(url: String): ParsedMedia {
        val name = url.substringAfterLast('/').substringBefore('?').ifBlank { "直链文件" }
        val lower = name.lowercase()
        val isAudio = lower.endsWith(".mp3") || lower.endsWith(".m4a") || lower.endsWith(".aac") || lower.endsWith(".flac")
        val ext = when {
            lower.endsWith(".mp3") -> "mp3"
            lower.endsWith(".m4a") -> "m4a"
            lower.endsWith(".aac") -> "aac"
            lower.endsWith(".flac") -> "flac"
            lower.endsWith(".flv") -> "flv"
            lower.endsWith(".mkv") -> "mkv"
            lower.endsWith(".webm") -> "webm"
            else -> "mp4"
        }
        val mime = when {
            isAudio && ext == "mp3" -> "audio/mpeg"
            isAudio -> "audio/mp4"
            ext == "webm" -> "video/webm"
            ext == "mkv" -> "video/x-matroska"
            ext == "flv" -> "video/x-flv"
            else -> "video/mp4"
        }
        val track = Track("d0", "原始文件", url, 0, false, isAudio, ext, mime)
        return ParsedMedia(
            platform = "直链",
            title = name,
            author = "",
            cover = null,
            kind = MediaKind.VIDEO,
            videos = if (isAudio) emptyList() else listOf(track),
            audios = if (isAudio) listOf(track) else emptyList(),
            tip = "直链模式不做平台解析，直接下载你给的地址。",
            headers = emptyMap(),
            sourceUrl = url
        )
    }
}
