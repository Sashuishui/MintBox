package com.mintbox.app.download

import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import java.io.File
import java.nio.ByteBuffer

/**
 * 无损封装合并：B 站 DASH 的视频轨（h264）和音频轨（aac）本来就是标准 MP4 轨，
 * 直接用系统 MediaExtractor / MediaMuxer 拷轨道，不重编码、不掉画质、不加依赖。
 * 按时间戳交错写入，保证播放器拖动不卡。
 */
object Merger {

    private class Smp(val size: Int, val timeUs: Long, val key: Boolean)

    fun merge(video: File, audio: File, out: File): Boolean {
        if (!video.exists() || !audio.exists()) return false
        if (out.exists()) out.delete()

        var muxer: MediaMuxer? = null
        val vEx = MediaExtractor()
        val aEx = MediaExtractor()
        try {
            vEx.setDataSource(video.absolutePath)
            aEx.setDataSource(audio.absolutePath)

            val vTrack = firstTrack(vEx, "video/")
            val aTrack = firstTrack(aEx, "audio/")
            if (vTrack < 0 || aTrack < 0) return false

            vEx.selectTrack(vTrack)
            aEx.selectTrack(aTrack)

            val vFormat = vEx.getTrackFormat(vTrack)
            val aFormat = aEx.getTrackFormat(aTrack)

            muxer = MediaMuxer(out.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            val vOut = muxer.addTrack(vFormat)
            val aOut = muxer.addTrack(aFormat)
            muxer.start()

            val vBuf = ByteBuffer.allocate(bufferOf(vFormat))
            val aBuf = ByteBuffer.allocate(bufferOf(aFormat))
            val info = MediaCodec.BufferInfo()

            var v = readSample(vEx, vBuf)
            var a = readSample(aEx, aBuf)
            var written = 0L

            while (v != null || a != null) {
                val takeVideo = when {
                    v == null -> false
                    a == null -> true
                    else -> v.timeUs <= a.timeUs
                }
                if (takeVideo) {
                    val s = v!!
                    vBuf.position(0)
                    info.offset = 0
                    info.size = s.size
                    info.presentationTimeUs = s.timeUs
                    info.flags = if (s.key) MediaCodec.BUFFER_FLAG_KEY_FRAME else 0
                    muxer.writeSampleData(vOut, vBuf, info)
                    written += s.size
                    v = readSample(vEx, vBuf)
                } else {
                    val s = a!!
                    aBuf.position(0)
                    info.offset = 0
                    info.size = s.size
                    info.presentationTimeUs = s.timeUs
                    info.flags = if (s.key) MediaCodec.BUFFER_FLAG_KEY_FRAME else 0
                    muxer.writeSampleData(aOut, aBuf, info)
                    written += s.size
                    a = readSample(aEx, aBuf)
                }
            }

            muxer.stop()
            muxer.release()
            muxer = null
            return written > 0 && out.length() > 0
        } catch (e: Exception) {
            return false
        } finally {
            runCatching { muxer?.stop() }
            runCatching { muxer?.release() }
            runCatching { vEx.release() }
            runCatching { aEx.release() }
        }
    }

    private fun firstTrack(ex: MediaExtractor, prefix: String): Int {
        for (i in 0 until ex.trackCount) {
            val mime = ex.getTrackFormat(i).getString(MediaFormat.KEY_MIME) ?: ""
            if (mime.startsWith(prefix)) return i
        }
        return -1
    }

    private fun bufferOf(f: MediaFormat): Int {
        val max = if (f.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) {
            runCatching { f.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE) }.getOrDefault(0)
        } else 0
        return maxOf(max, 2 * 1024 * 1024)
    }

    private fun readSample(ex: MediaExtractor, buf: ByteBuffer): Smp? {
        val size = ex.readSampleData(buf, 0)
        if (size < 0) return null
        val s = Smp(size, ex.sampleTime, ex.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC != 0)
        ex.advance()
        return s
    }
}
