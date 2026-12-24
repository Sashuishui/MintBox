package com.mintbox.app.media

import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import java.io.File
import java.nio.ByteBuffer

/** 容器：MediaMuxer 支持的就这三种（OGG 在音频模块单独处理） */
enum class Container(val label: String, val ext: String, val mime: String, val muxFormat: Int) {
    MP4("MP4", "mp4", "video/mp4", MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4),
    M4V("M4V", "m4v", "video/x-m4v", MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4),
    THREE_GP("3GP", "3gp", "video/3gpp", MediaMuxer.OutputFormat.MUXER_OUTPUT_3GPP),
    WEBM("WebM", "webm", "video/webm", MediaMuxer.OutputFormat.MUXER_OUTPUT_WEBM)
}

data class ProbeInfo(
    val durationUs: Long,
    val videoMime: String?,
    val audioMime: String?,
    val width: Int,
    val height: Int
) {
    val durationSec: Long get() = durationUs / 1_000_000L
}

internal fun MediaFormat.intOr(key: String, def: Int): Int =
    if (containsKey(key)) runCatching { getInteger(key) }.getOrDefault(def) else def

internal fun MediaFormat.longOr(key: String, def: Long): Long =
    if (containsKey(key)) runCatching { getLong(key) }.getOrDefault(def) else def

internal fun codecName(mime: String?): String = when (mime) {
    null -> "无"
    "video/avc" -> "H.264"
    "video/hevc" -> "H.265"
    "video/mp4v-es" -> "MPEG-4"
    "video/x-vnd.on2.vp8" -> "VP8"
    "video/x-vnd.on2.vp9" -> "VP9"
    "video/av01" -> "AV1"
    "audio/mp4a-latm" -> "AAC"
    "audio/opus" -> "Opus"
    "audio/vorbis" -> "Vorbis"
    "audio/mpeg" -> "MP3"
    "audio/flac" -> "FLAC"
    "audio/raw" -> "PCM"
    "audio/amr-wb" -> "AMR-WB"
    "audio/3gpp" -> "AMR-NB"
    else -> mime.substringAfter('/')
}

object Probe {

    fun probe(f: File): ProbeInfo {
        val ex = MediaExtractor()
        try {
            ex.setDataSource(f.absolutePath)
            var v: String? = null
            var a: String? = null
            var w = 0
            var h = 0
            var dur = 0L
            for (i in 0 until ex.trackCount) {
                val tf = ex.getTrackFormat(i)
                val mime = tf.getString(MediaFormat.KEY_MIME) ?: continue
                dur = maxOf(dur, tf.longOr(MediaFormat.KEY_DURATION, 0L))
                if (mime.startsWith("video/") && v == null) {
                    v = mime
                    w = tf.intOr(MediaFormat.KEY_WIDTH, 0)
                    h = tf.intOr(MediaFormat.KEY_HEIGHT, 0)
                } else if (mime.startsWith("audio/") && a == null) {
                    a = mime
                }
            }
            return ProbeInfo(dur, v, a, w, h)
        } finally {
            runCatching { ex.release() }
        }
    }

    /** 该编码能不能放进这个容器（放不进就不做，避免产出坏文件） */
    fun canAccept(c: Container, mime: String): Boolean = when (c) {
        Container.MP4, Container.M4V ->
            mime in setOf("video/avc", "video/hevc", "video/mp4v-es", "video/av01", "audio/mp4a-latm")
        Container.THREE_GP ->
            mime in setOf("video/avc", "video/hevc", "video/mp4v-es", "audio/mp4a-latm")
        Container.WEBM ->
            mime in setOf("video/x-vnd.on2.vp8", "video/x-vnd.on2.vp9", "video/av01", "audio/opus", "audio/vorbis")
    }

    /** 视频轨想放进哪个容器 */
    fun containerForVideo(mime: String?): Container? = when (mime) {
        "video/avc", "video/hevc", "video/mp4v-es" -> Container.MP4
        "video/av01" -> Container.MP4
        "video/x-vnd.on2.vp9", "video/x-vnd.on2.vp8" -> Container.WEBM
        else -> null
    }

    /** 音频轨单独分离时的扩展名与 mime */
    fun audioOut(mime: String?): Triple<String, String, Int>? = when (mime) {
        "audio/mp4a-latm" -> Triple("m4a", "audio/mp4", MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        "audio/opus", "audio/vorbis" -> Triple("ogg", "audio/ogg", MediaMuxer.OutputFormat.MUXER_OUTPUT_OGG)
        else -> null
    }
}

object Remux {

    private class Slot(val trackIdx: Int, val fmt: MediaFormat) {
        var outIdx = -1
        val buf: ByteBuffer = ByteBuffer.allocate(bufSize(fmt))
        var size = -1
        var pts = 0L
        var key = false

        fun read(ex: MediaExtractor) {
            size = ex.readSampleData(buf, 0)
            if (size >= 0) {
                pts = ex.sampleTime
                key = ex.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC != 0
                ex.advance()
            }
        }
    }

    private fun bufSize(f: MediaFormat): Int {
        val m = f.intOr(MediaFormat.KEY_MAX_INPUT_SIZE, 0)
        return maxOf(m, 4 * 1024 * 1024)
    }

    /**
     * 无损换容器：只搬轨道，不重新编码。
     * @return 失败原因，null 表示成功
     */
    fun remux(src: File, dst: File, container: Container, keepVideo: Boolean, keepAudio: Boolean): String? {
        if (dst.exists()) dst.delete()
        val ex = MediaExtractor()
        var muxer: MediaMuxer? = null
        try {
            ex.setDataSource(src.absolutePath)
            val slots = mutableListOf<Slot>()
            for (i in 0 until ex.trackCount) {
                val tf = ex.getTrackFormat(i)
                val mime = tf.getString(MediaFormat.KEY_MIME) ?: continue
                val isV = mime.startsWith("video/")
                val isA = mime.startsWith("audio/")
                if (!isV && !isA) continue
                if (isV && !keepVideo) continue
                if (isA && !keepAudio) continue
                if (!Probe.canAccept(container, mime)) {
                    return "${codecName(mime)} 编码放不进 ${container.label} 容器"
                }
                slots.add(Slot(i, tf))
            }
            if (slots.isEmpty()) return "文件里没有可用的音视频轨"

            muxer = MediaMuxer(dst.absolutePath, container.muxFormat)
            slots.forEach { s ->
                s.outIdx = muxer.addTrack(s.fmt)
                ex.selectTrack(s.trackIdx)
                s.read(ex)
            }
            muxer.start()

            val info = MediaCodec.BufferInfo()
            var guard = 0
            while (guard++ < 20_000_000) {
                var pick: Slot? = null
                for (s in slots) {
                    if (s.size < 0) continue
                    if (pick == null || s.pts < pick.pts) pick = s
                }
                val s = pick ?: break
                s.buf.position(0)
                info.set(0, s.size, s.pts, if (s.key) MediaCodec.BUFFER_FLAG_KEY_FRAME else 0)
                muxer.writeSampleData(s.outIdx, s.buf, info)
                s.read(ex)
            }
            muxer.stop()
            muxer.release()
            muxer = null
            return if (dst.length() > 0) null else "输出文件为空"
        } catch (e: Exception) {
            return e.message?.take(70) ?: "封装失败"
        } finally {
            runCatching { muxer?.stop() }
            runCatching { muxer?.release() }
            runCatching { ex.release() }
        }
    }

    /** 从任意视频里抽出「纯视频轨」和「纯音频轨」两个文件 */
    fun split(src: File, videoOut: File, audioOut: File): String {
        val p = Probe.probe(src)
        val vMime = p.videoMime
        val aMime = p.audioMime
        if (vMime == null && aMime == null) return "这个文件里没有音视频轨"

        if (vMime != null) {
            val c = Probe.containerForVideo(vMime)
                ?: return "${codecName(vMime)} 编码暂不支持分离"
            remux(src, videoOut, c, keepVideo = true, keepAudio = false)?.let { return "视频轨分离失败：$it" }
        }
        if (aMime != null) {
            val a = Probe.audioOut(aMime) ?: return "${codecName(aMime)} 音频暂不支持分离"
            val r = if (a.first == "ogg") {
                remuxOgg(src, audioOut)
            } else {
                remux(src, audioOut, Container.MP4, keepVideo = false, keepAudio = true)
            }
            if (r != null) return "音频轨分离失败：$r"
        }
        return "ok"
    }

    private fun remuxOgg(src: File, dst: File): String? {
        if (dst.exists()) dst.delete()
        val ex = MediaExtractor()
        var muxer: MediaMuxer? = null
        try {
            ex.setDataSource(src.absolutePath)
            var idx = -1
            var fmt: MediaFormat? = null
            for (i in 0 until ex.trackCount) {
                val tf = ex.getTrackFormat(i)
                val mime = tf.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime == "audio/opus" || mime == "audio/vorbis") {
                    idx = i
                    fmt = tf
                    break
                }
            }
            if (idx < 0 || fmt == null) return "没有找到 Opus/Vorbis 音轨"
            ex.selectTrack(idx)
            muxer = MediaMuxer(dst.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_OGG)
            val out = muxer.addTrack(fmt)
            muxer.start()
            val buf = ByteBuffer.allocate(bufSize(fmt))
            val info = MediaCodec.BufferInfo()
            while (true) {
                val size = ex.readSampleData(buf, 0)
                if (size < 0) break
                buf.position(0)
                info.set(
                    0, size, ex.sampleTime,
                    if (ex.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC != 0) MediaCodec.BUFFER_FLAG_KEY_FRAME else 0
                )
                muxer.writeSampleData(out, buf, info)
                ex.advance()
            }
            muxer.stop()
            muxer.release()
            muxer = null
            return if (dst.length() > 0) null else "输出为空"
        } catch (e: Exception) {
            return e.message?.take(60)
        } finally {
            runCatching { muxer?.stop() }
            runCatching { muxer?.release() }
            runCatching { ex.release() }
        }
    }
}
