package com.mintbox.app.media

import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import java.io.File
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

enum class AudioTarget(val label: String, val ext: String, val mime: String) {
    M4A("M4A（AAC）", "m4a", "audio/mp4"),
    OGG("OGG（Opus）", "ogg", "audio/ogg"),
    WAV("WAV（无损）", "wav", "audio/wav"),
    AAC("AAC 裸流", "aac", "audio/aac")
}

data class PcmInfo(val sampleRate: Int, val channels: Int)

/**
 * 音频互转：任何格式 → 先解成 PCM → 再按目标编码。
 * 平台没有 MP3 编码器，所以 MP3 只能作为输入。
 */
object AudioKit {

    fun convert(
        src: File,
        target: AudioTarget,
        workDir: File,
        dst: File,
        onProgress: (Float) -> Unit = {}
    ) {
        val pcm = File(workDir, "pcm_${System.nanoTime()}.raw")
        try {
            val info = decodeToPcm(src, pcm, onProgress)
            when (target) {
                AudioTarget.WAV -> writeWav(pcm, info, dst)
                else -> encode(pcm, info, target, dst)
            }
        } finally {
            pcm.delete()
        }
        if (dst.length() <= 0) throw IllegalStateException("输出为空，转换失败")
    }

    // ---------- 解码 ----------

    private fun decodeToPcm(src: File, pcm: File, onProgress: (Float) -> Unit): PcmInfo {
        val ex = MediaExtractor()
        var dec: MediaCodec? = null
        try {
            ex.setDataSource(src.absolutePath)
            var track = -1
            var fmt: MediaFormat? = null
            for (i in 0 until ex.trackCount) {
                val tf = ex.getTrackFormat(i)
                val mime = tf.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("audio/")) {
                    track = i
                    fmt = tf
                    break
                }
            }
            if (track < 0 || fmt == null) throw IllegalStateException("这个文件里没有音频轨")
            ex.selectTrack(track)
            val mime = fmt.getString(MediaFormat.KEY_MIME)!!

            val codec = MediaCodec.createDecoderByType(mime)
            dec = codec
            codec.configure(fmt, null, null, 0)
            codec.start()

            var sampleRate = fmt.intOr(MediaFormat.KEY_SAMPLE_RATE, 44100)
            var channels = fmt.intOr(MediaFormat.KEY_CHANNEL_COUNT, 2)
            var encoding = AudioFormat.ENCODING_PCM_16BIT
            val durUs = fmt.longOr(MediaFormat.KEY_DURATION, 0L)

            val t0 = System.currentTimeMillis()
            pcm.outputStream().use { out ->
                val info = MediaCodec.BufferInfo()
                var eosIn = false
                var guard = 0
                while (guard++ < 2_000_000) {
                    if (System.currentTimeMillis() - t0 > 15 * 60_000L) throw IllegalStateException("解码超时，文件可能损坏")
                    if (!eosIn) {
                        val inIdx = codec.dequeueInputBuffer(10_000)
                        if (inIdx >= 0) {
                            val ib = codec.getInputBuffer(inIdx)!!
                            ib.clear()
                            val size = ex.readSampleData(ib, 0)
                            if (size < 0) {
                                codec.queueInputBuffer(inIdx, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                eosIn = true
                            } else {
                                codec.queueInputBuffer(inIdx, 0, size, ex.sampleTime, 0)
                                ex.advance()
                            }
                        }
                    }
                    val outIdx = codec.dequeueOutputBuffer(info, 10_000)
                    if (outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        val of = codec.outputFormat
                        sampleRate = of.intOr(MediaFormat.KEY_SAMPLE_RATE, sampleRate)
                        channels = of.intOr(MediaFormat.KEY_CHANNEL_COUNT, channels)
                        encoding = of.intOr(MediaFormat.KEY_PCM_ENCODING, AudioFormat.ENCODING_PCM_16BIT)
                    } else if (outIdx >= 0) {
                        val ob = codec.getOutputBuffer(outIdx)!!
                        ob.position(info.offset)
                        ob.limit(info.offset + info.size)
                        if (info.size > 0) {
                            if (encoding == AudioFormat.ENCODING_PCM_FLOAT) {
                                out.write(floatTo16(ob))
                            } else {
                                val arr = ByteArray(info.size)
                                ob.get(arr)
                                out.write(arr)
                            }
                        }
                        codec.releaseOutputBuffer(outIdx, false)
                        if (durUs > 0) onProgress((info.presentationTimeUs.toFloat() / durUs).coerceIn(0f, 0.9f))
                        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
                    }
                }
            }
            if (pcm.length() == 0L) throw IllegalStateException("音频解码失败")
            return PcmInfo(sampleRate, channels)
        } finally {
            runCatching { dec?.stop() }
            runCatching { dec?.release() }
            runCatching { ex.release() }
        }
    }

    private fun floatTo16(buf: ByteBuffer): ByteArray {
        val fb = buf.asFloatBuffer()
        val n = fb.remaining()
        val arr = ByteArray(n * 2)
        val bb = ByteBuffer.wrap(arr).order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until n) {
            val v = (fb.get() * 32767f).toInt().coerceIn(-32768, 32767)
            bb.putShort(v.toShort())
        }
        return arr
    }

    // ---------- 编码 ----------

    private fun encode(pcm: File, info: PcmInfo, target: AudioTarget, dst: File) {
        if (dst.exists()) dst.delete()
        val mime = if (target == AudioTarget.OGG) MediaFormat.MIMETYPE_AUDIO_OPUS else MediaFormat.MIMETYPE_AUDIO_AAC
        val fmt = MediaFormat.createAudioFormat(mime, info.sampleRate, info.channels).apply {
            setInteger(MediaFormat.KEY_BIT_RATE, if (target == AudioTarget.OGG) 96_000 else 128_000)
            if (target != AudioTarget.OGG) {
                setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
            }
            setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 32 * 1024)
        }
        val enc = try {
            MediaCodec.createEncoderByType(mime)
        } catch (e: Exception) {
            throw IllegalStateException(
                if (target == AudioTarget.OGG) "这台设备没有 Opus 编码器，换个目标格式试试" else "这台设备不支持 AAC 编码"
            )
        }

        var muxer: MediaMuxer? = null
        var track = -1
        var started = false
        var rawOut: OutputStream? = null
        try {
            enc.configure(fmt, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            enc.start()
            if (target == AudioTarget.AAC) rawOut = dst.outputStream()

            val bInfo = MediaCodec.BufferInfo()
            var pts = 0L
            val chunk = 8192 * info.channels * 2
            val bytes = ByteArray(chunk)
            var eof = false
            var guard = 0

            val t0 = System.currentTimeMillis()
            pcm.inputStream().use { input ->
                while (guard++ < 2_000_000) {
                    if (System.currentTimeMillis() - t0 > 15 * 60_000L) throw IllegalStateException("编码超时")
                    if (!eof) {
                        val inIdx = enc.dequeueInputBuffer(10_000)
                        if (inIdx >= 0) {
                            val ib = enc.getInputBuffer(inIdx)!!
                            ib.clear()
                            val n = input.read(bytes)
                            if (n <= 0) {
                                enc.queueInputBuffer(inIdx, 0, 0, pts, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                eof = true
                            } else {
                                ib.put(bytes, 0, n)
                                val samples = n / (2 * info.channels)
                                enc.queueInputBuffer(inIdx, 0, n, pts, 0)
                                pts += samples * 1_000_000L / info.sampleRate
                            }
                        }
                    }
                    val outIdx = enc.dequeueOutputBuffer(bInfo, 10_000)
                    if (outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        if (target != AudioTarget.AAC) {
                            val m = MediaMuxer(
                                dst.absolutePath,
                                if (target == AudioTarget.OGG) MediaMuxer.OutputFormat.MUXER_OUTPUT_OGG
                                else MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4
                            )
                            muxer = m
                            track = m.addTrack(enc.outputFormat)
                            m.start()
                            started = true
                        }
                    } else if (outIdx >= 0) {
                        val ob = enc.getOutputBuffer(outIdx)!!
                        val isConfig = bInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0
                        if (bInfo.size > 0 && !isConfig) {
                            ob.position(bInfo.offset)
                            ob.limit(bInfo.offset + bInfo.size)
                            if (target == AudioTarget.AAC) {
                                val data = ByteArray(bInfo.size)
                                ob.get(data)
                                writeAdts(rawOut!!, data, info)
                            } else if (started) {
                                muxer!!.writeSampleData(track, ob, bInfo)
                            }
                        }
                        enc.releaseOutputBuffer(outIdx, false)
                        if (bInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
                    }
                }
            }
        } finally {
            if (started) runCatching { muxer?.stop() }
            runCatching { muxer?.release() }
            runCatching { enc.stop() }
            runCatching { enc.release() }
            runCatching { rawOut?.close() }
        }
    }

    // ---------- 工具 ----------

    private val freqTable = intArrayOf(
        96000, 88200, 64000, 48000, 44100, 32000, 24000,
        22050, 16000, 12000, 11025, 8000, 7350
    )

    private fun writeAdts(out: OutputStream, frame: ByteArray, info: PcmInfo) {
        val freqIdx = freqTable.indexOf(info.sampleRate).let { if (it < 0) 4 else it }
        val ch = info.channels.coerceIn(1, 2)
        val len = frame.size + 7
        val h = ByteArray(7)
        h[0] = 0xFF.toByte()
        h[1] = 0xF1.toByte()
        h[2] = (((2 - 1) shl 6) or (freqIdx shl 2) or (ch shr 2)).toByte()
        h[3] = (((ch and 3) shl 6) or (len shr 11)).toByte()
        h[4] = ((len shr 3) and 0xFF).toByte()
        h[5] = (((len and 7) shl 5) or 0x1F).toByte()
        h[6] = 0xFC.toByte()
        out.write(h)
        out.write(frame)
    }

    private fun writeWav(pcm: File, info: PcmInfo, dst: File) {
        if (dst.exists()) dst.delete()
        val dataLen = pcm.length().toInt()
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray())
            putInt(36 + dataLen)
            put("WAVE".toByteArray())
            put("fmt ".toByteArray())
            putInt(16)
            putShort(1.toShort())                                    // PCM
            putShort(info.channels.toShort())
            putInt(info.sampleRate)
            putInt(info.sampleRate * info.channels * 2)              // byte rate
            putShort((info.channels * 2).toShort())                  // block align
            putShort(16.toShort())                                   // bits per sample
            put("data".toByteArray())
            putInt(dataLen)
        }
        dst.outputStream().use { out ->
            out.write(header.array())
            pcm.inputStream().use { it.copyTo(out) }
        }
    }
}
