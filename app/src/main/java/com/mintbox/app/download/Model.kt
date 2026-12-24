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
    val mime: String = "video/mp4"
)

data class ImageItem(
    val url: String,
    val watermarked: String,
    val width: Int,
    val height: Int
)

data class PageRef(val cid: Long, val title: String)

data class ParsedMedia(
    val platform: String,
    val title: String,
    val author: String,
    val cover: String?,
    val kind: MediaKind,
    val videos: List<Track> = emptyList(),
    val audios: List<Track> = emptyList(),
    val images: List<ImageItem> = emptyList(),
    val pages: List<PageRef> = emptyList(),
    val currentCid: Long = 0L,
    val durationSec: Long = 0L,
    val tip: String = "",
    val headers: Map<String, String> = emptyMap(),
    val sourceUrl: String = ""
)
