/*
 * YunX (云析) - A network drive share-link parser and high-speed downloader for Android.
 * Copyright (C) 2026 CYQawa
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU Affero General Public License for more details.
 *
 * You should have received a copy of the GNU Affero General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

/*
 * 本文件移植自开源项目 YunX（云析，https://github.com/CYQawa/YunX ，AGPL-3.0）。
 * 移植改动：包名、字符串资源（改为 Msg 常量）、网络客户端（改为本项目 Net）与文件名清洗工具。
 */

package com.mintbox.app.download.video

/** 媒体类型：视频（mp4/flv/m3u8）、图片（图集/九宫格）、音频（单文件） */
enum class VideoMediaKind { VIDEO, IMAGE, AUDIO }

/**
 * 一条可下载的媒体。
 *
 * 每个媒体自带请求头：各平台直链往往要求特定 Referer / UA / Cookie 才不返回 403，
 * 而这个头在解析那一刻才知道，所以跟着媒体一起往上传。
 */
data class VideoMedia(
    val url: String,
    val kind: VideoMediaKind,
    val fileName: String = "",
    val size: Long = -1L,
    /** m3u8 流：交给 HLS 下载路径（AcFun 用） */
    val isHls: Boolean = false,
    val headers: Map<String, String> = emptyMap(),
    /** 清晰度/规格标签，仅用于界面展示（如 `720P`、`原图`） */
    val quality: String = "",
    /** 需要合轨的音轨地址（B 站 DASH：高清是音视频分离的两路流）；空 = 单文件直链 */
    val audioUrl: String = "",
    val audioHeaders: Map<String, String> = emptyMap(),
    /** 动图（Live Photo）的动图资源直链；本项目只下静图，保留字段不解析 */
    val motionUrl: String = ""
)

/** 一次解析的结果：一个作品（视频 / 图文 / 图集） */
data class VideoParseResult(
    val platform: VideoPlatform,
    val title: String,
    val author: String = "",
    val authorId: String = "",
    val avatar: String = "",
    val cover: String = "",
    /** 正文/文案 */
    val text: String = "",
    /** 发布时间戳（秒），0 表示未知 */
    val timestampSeconds: Long = 0L,
    /** 作品原始网页地址 */
    val url: String = "",
    val medias: List<VideoMedia> = emptyList(),
    /** 非致命提示：解析成功但部分内容降级了；空串 = 一切正常 */
    val notice: String = ""
)

/** 解析失败的原因分类 —— 决定给用户看什么话，而不是把 HTTP 状态码甩出去 */
enum class VideoParseErrorKind {
    /** 被平台风控拦截（403/418/验证码页） */
    BLOCKED,

    /** 内容不存在/已删除/私密 */
    NOT_FOUND,

    /** 网络请求失败（超时、DNS、连接被拒） */
    NETWORK,

    /** 链接形态不支持，或该平台必须登录但当前没有登录态 */
    UNSUPPORTED,

    /** 其他（响应格式变了、平台改版等） */
    UNKNOWN
}

/** 解析异常：各解析器必须用它抛出失败，上层靠 [kind] 决定提示文案 */
class VideoParseException(
    val kind: VideoParseErrorKind,
    message: String,
    cause: Throwable? = null
) : Exception(message, cause)

/** 面向用户的一句话提示（细节留在 message 里给日志用） */
fun VideoParseException.userMessage(): String = when (kind) {
    VideoParseErrorKind.BLOCKED -> "被平台风控拦截，请稍后重试"
    VideoParseErrorKind.NOT_FOUND -> "内容不存在、已删除或私密"
    VideoParseErrorKind.NETWORK -> "网络请求失败，请检查网络后重试"
    VideoParseErrorKind.UNSUPPORTED -> message?.takeIf { it.isNotBlank() } ?: "暂不支持这个链接"
    VideoParseErrorKind.UNKNOWN -> message?.takeIf { it.isNotBlank() } ?: "解析失败，请稍后重试"
}
