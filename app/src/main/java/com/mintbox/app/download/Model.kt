package com.mintbox.app.download

enum class MediaKind { VIDEO, IMAGE_SET }

data class Track(
    val id: String,
    val label: String,
    val url: String,
    val bandwidth: Long = 0,
    val dash: Boolean = false,
    val isAudio: Boolean = false,
    val ext: String = "mp4",
    val mime: String = "video/mp4",
    /** 本条直链需要的请求头；空 = 用 [ParsedMedia.headers] */
    val headers: Map<String, String> = emptyMap(),
    /** 配套音轨（分轨视频下载后自动合轨）；空 = 单文件，或音轨在 [ParsedMedia.audios] 里选 */
    val audioUrl: String = "",
    val audioHeaders: Map<String, String> = emptyMap()
)

data class ImageItem(
    val url: String,
    val width: Int,
    val height: Int,
    /** 本条直链需要的请求头；空 = 用 [ParsedMedia.headers] */
    val headers: Map<String, String> = emptyMap()
)

data class ParsedMedia(
    val platform: String,
    val title: String,
    val author: String,
    val cover: String?,
    val kind: MediaKind,
    val videos: List<Track> = emptyList(),
    val audios: List<Track> = emptyList(),
    val images: List<ImageItem> = emptyList(),
    val durationSec: Long = 0L,
    val tip: String = "",
    val headers: Map<String, String> = emptyMap(),
    val sourceUrl: String = ""
)
