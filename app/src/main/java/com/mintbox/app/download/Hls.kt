package com.mintbox.app.download

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

object Hls {

    data class Variant(val url: String, val label: String, val bandwidth: Long)

    suspend fun variants(url: String, headers: Map<String, String>): List<Variant> =
        withContext(Dispatchers.IO) {
            val text = Net.text(url, headers)
            if (!text.contains("#EXT-X-STREAM-INF")) {
                return@withContext listOf(Variant(url, "原始画质", 0))
            }
            val out = mutableListOf<Variant>()
            val lines = text.lines()
            for (i in lines.indices) {
                val line = lines[i].trim()
                if (!line.startsWith("#EXT-X-STREAM-INF")) continue
                val bw = Regex("BANDWIDTH=(\\d+)").find(line)?.groupValues?.get(1)?.toLongOrNull() ?: 0L
                val res = Regex("RESOLUTION=(\\d+)x(\\d+)").find(line)
                val label = if (res != null) {
                    val h = res.groupValues[2]
                    if (bw > 0) "${h}P · ${bw / 1000}Kbps" else "${h}P"
                } else {
                    if (bw > 0) "${bw / 1000}Kbps" else "默认"
                }
                var j = i + 1
                while (j < lines.size && (lines[j].isBlank() || lines[j].trim().startsWith("#"))) j++
                if (j < lines.size) {
                    val abs = url.toHttpUrlOrNull()?.resolve(lines[j].trim())?.toString() ?: lines[j].trim()
                    out.add(Variant(abs, label, bw))
                }
            }
            if (out.isEmpty()) listOf(Variant(url, "原始画质", 0))
            else out.sortedByDescending { it.bandwidth }
        }

    suspend fun download(
        url: String,
        headers: Map<String, String>,
        target: File,
        onProgress: (Float) -> Unit
    ) = withContext(Dispatchers.IO) {
        var playlistUrl = url
        var text = Net.text(playlistUrl, headers)
        if (text.contains("#EXT-X-STREAM-INF")) {
            val lines = text.lines()
            for (i in lines.indices) {
                if (!lines[i].trim().startsWith("#EXT-X-STREAM-INF")) continue
                var j = i + 1
                while (j < lines.size && (lines[j].isBlank() || lines[j].trim().startsWith("#"))) j++
                if (j < lines.size) {
                    playlistUrl = url.toHttpUrlOrNull()?.resolve(lines[j].trim())?.toString() ?: playlistUrl
                    text = Net.text(playlistUrl, headers)
                }
                break
            }
        }

        val base = playlistUrl
        val segments = mutableListOf<String>()
        var keyUri: String? = null
        var ivHex: String? = null
        text.lines().forEach { raw ->
            val line = raw.trim()
            when {
                line.startsWith("#EXT-X-KEY") -> {
                    if (line.contains("METHOD=AES-128")) {
                        keyUri = Regex("URI=\"([^\"]+)\"").find(line)?.groupValues?.get(1)
                        ivHex = Regex("IV=0x([0-9A-Fa-f]+)").find(line)?.groupValues?.get(1)
                    }
                }
                line.isEmpty() || line.startsWith("#") -> Unit
                else -> segments.add(line)
            }
        }
        if (segments.isEmpty()) throw ParseError("m3u8 里没找到分片")

        val key = keyUri?.let { uri ->
            val abs = base.toHttpUrlOrNull()?.resolve(uri)?.toString() ?: uri
            fetchBytes(abs, headers)
        }

        FileOutputStream(target).use { out ->
            segments.forEachIndexed { idx, seg ->
                val abs = base.toHttpUrlOrNull()?.resolve(seg)?.toString() ?: seg
                var data = fetchBytes(abs, headers)
                if (key != null) data = decrypt(data, key, ivHex, idx)
                out.write(data)
                onProgress((idx + 1).toFloat() / segments.size)
            }
        }
    }

    private suspend fun fetchBytes(url: String, headers: Map<String, String>): ByteArray =
        withContext(Dispatchers.IO) {
            val b = Request.Builder().url(url)
            headers.forEach { (k, v) -> b.header(k, v) }
            if (headers.keys.none { it.equals("User-Agent", true) }) b.header("User-Agent", Net.UA_PC)
            Net.client.newCall(b.build()).execute().use { r ->
                if (!r.isSuccessful) throw ParseError("分片下载失败 HTTP ${r.code}")
                r.body?.bytes() ?: ByteArray(0)
            }
        }

    private fun decrypt(data: ByteArray, key: ByteArray, ivHex: String?, seq: Int): ByteArray {
        val iv = if (ivHex != null) {
            hexToBytes(ivHex)
        } else {
            val b = ByteArray(16)
            var v = seq.toLong()
            for (i in 15 downTo 8) {
                b[i] = (v and 0xFF).toByte()
                v = v shr 8
            }
            b
        }
        val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), IvParameterSpec(iv))
        return cipher.doFinal(data)
    }

    private fun hexToBytes(hex: String): ByteArray {
        val clean = if (hex.length % 2 == 0) hex else "0$hex"
        return ByteArray(clean.length / 2) { i ->
            clean.substring(i * 2, i * 2 + 2).toInt(16).toByte()
        }
    }
}
