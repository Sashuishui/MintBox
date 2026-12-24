package com.mintbox.app.ui.tools

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mintbox.app.core.Dates
import com.mintbox.app.core.fmtSize
import com.mintbox.app.download.Saver
import com.mintbox.app.media.AudioKit
import com.mintbox.app.media.AudioTarget
import com.mintbox.app.media.Container
import com.mintbox.app.media.ImageTarget
import com.mintbox.app.media.ImgConv
import com.mintbox.app.media.PdfKit
import com.mintbox.app.media.Probe
import com.mintbox.app.media.Remux
import com.mintbox.app.media.codecName
import com.mintbox.app.ui.kit.CardBox
import com.mintbox.app.ui.kit.MintField
import com.mintbox.app.ui.kit.PillRow
import com.mintbox.app.ui.kit.PrimaryButton
import com.mintbox.app.ui.kit.SegTabs
import com.mintbox.app.ui.theme.ExpenseC
import com.mintbox.app.ui.theme.Ink
import com.mintbox.app.ui.theme.MintDeep
import com.mintbox.app.ui.theme.Sub
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@Composable
fun MediaTool(back: () -> Unit) {
    var tab by remember { mutableStateOf(0) }
    val ctx = LocalContext.current
    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) { cleanOldCache(ctx) }
    }
    ToolScaffold("媒体工坊", back) {
        PillRow(
            items = listOf("音视频分离", "视频转换", "音频转换", "图片转换", "文档转换"),
            selected = tab
        ) { tab = it }
        Text(
            "全部在本机处理，不上传、不联网、不需要存储权限。输出自动存到「盒记」文件夹。",
            fontSize = 11.sp,
            color = Sub
        )
        when (tab) {
            0 -> SplitPanel()
            1 -> VideoPanel()
            2 -> AudioPanel()
            3 -> ImagePanel()
            else -> DocPanel()
        }
    }
}

// ---------------- 通用 ----------------

private fun Context.displayName(uri: Uri): String {    runCatching {
        contentResolver.query(uri, null, null, null, null)?.use { c ->
            val i = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (i >= 0 && c.moveToFirst()) {
                val s = c.getString(i)
                if (!s.isNullOrBlank()) return s
            }
        }
    }
    return "media_${System.currentTimeMillis()}"
}

/** 把选中的文件复制到缓存目录，后续所有处理都在本地文件上做 */
private fun Context.importToCache(uri: Uri): Pair<File, String> {
    val name = displayName(uri)
    val dir = File(cacheDir, "media").apply { mkdirs() }
    val safe = name.replace(Regex("[\\\\/:*?\"<>|]"), "_")
    val f = File(dir, "${System.currentTimeMillis()}_$safe")
    contentResolver.openInputStream(uri)?.use { input ->
        f.outputStream().use { input.copyTo(it) }
    } ?: throw IllegalStateException("无法读取这个文件")
    return f to name
}

/** 清掉一天前的临时副本，避免缓存越积越大 */
private fun cleanOldCache(ctx: Context) {
    val dir = File(ctx.cacheDir, "media")
    val cutoff = System.currentTimeMillis() - 24 * 3600_000L
    dir.listFiles()?.forEach { if (it.lastModified() < cutoff) it.delete() }
    File(ctx.cacheDir, "pdfimg").listFiles()?.forEach { if (it.lastModified() < cutoff) it.delete() }
}

private fun baseNameOf(name: String): String =
    name.substringBeforeLast('.').ifBlank { "媒体" }.take(40)

@Composable
private fun FileLine(name: String, size: Long) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(name, fontSize = 13.sp, color = Ink, modifier = Modifier.weight(1f), maxLines = 2)
        if (size > 0) Text(fmtSize(size), fontSize = 11.sp, color = Sub)
    }
}

private fun msgOf(e: Exception): String = e.message?.take(80) ?: "处理失败"

// ---------------- 音视频分离 ----------------

@Composable
private fun SplitPanel() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var file by remember { mutableStateOf<File?>(null) }
    var name by remember { mutableStateOf("") }
    var info by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf("") }
    var result by remember { mutableStateOf("") }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            busy = true
            msg = ""
            result = ""
            try {
                val pair = withContext(Dispatchers.IO) { ctx.importToCache(uri) }
                file = pair.first
                name = pair.second
                info = withContext(Dispatchers.IO) {
                    val p = Probe.probe(pair.first)
                    buildString {
                        append("时长 ${p.durationSec / 60}分${p.durationSec % 60}秒")
                        if (p.width > 0) append(" · ${p.width}×${p.height}")
                        append("\n视频轨：${codecName(p.videoMime)}　音频轨：${codecName(p.audioMime)}")
                    }
                }
            } catch (e: Exception) {
                msg = msgOf(e)
            } finally {
                busy = false
            }
        }
    }

    CardBox {
        Text("选一个视频，拆成「只有画面」和「只有声音」两个文件", fontSize = 11.sp, color = Sub)
        SmallAction("选择视频文件") { picker.launch(arrayOf("video/*")) }
        val f = file
        if (f != null) {
            FileLine(name, f.length())
            if (info.isNotBlank()) Hint(info)
        }
        if (msg.isNotBlank()) Text(msg, fontSize = 11.sp, color = ExpenseC)
        PrimaryButton(if (busy) "处理中…" else "开始分离", enabled = !busy && f != null) {
            scope.launch {
                busy = true
                msg = ""
                result = ""
                try {
                    result = withContext(Dispatchers.IO) { doSplit(ctx, f!!, name) }
                } catch (e: Exception) {
                    msg = msgOf(e)
                } finally {
                    busy = false
                }
            }
        }
        if (result.isNotBlank()) Text(result, fontSize = 11.sp, color = MintDeep)
    }
}

private fun doSplit(ctx: Context, src: File, originName: String): String {
    val p = Probe.probe(src)
    val stamp = Dates.stamp()
    val base = "${stamp}-${baseNameOf(originName)}"
    val vContainer = Probe.containerForVideo(p.videoMime)
    val aOut = Probe.audioOut(p.audioMime)
    if (vContainer == null && aOut == null) {
        throw IllegalStateException("这个文件里没有可分离的音视频轨")
    }
    val vTmp = File(ctx.cacheDir, "sepv_${System.nanoTime()}.${vContainer?.ext ?: "mp4"}")
    val aTmp = File(ctx.cacheDir, "sepa_${System.nanoTime()}.${aOut?.first ?: "m4a"}")
    val err = Remux.split(src, vTmp, aTmp)
    if (err != "ok") throw IllegalStateException(err)

    val out = StringBuilder()
    if (vTmp.exists() && vTmp.length() > 0) {
        val mime = vContainer?.mime ?: "video/mp4"
        val path = Saver.save("$base-纯视频.${vContainer?.ext ?: "mp4"}", mime, "video", vTmp)
        out.append("视频轨 → $path\n")
        vTmp.delete()
    }
    if (aTmp.exists() && aTmp.length() > 0) {
        val ext = aOut?.first ?: "m4a"
        val mime = aOut?.second ?: "audio/mp4"
        val path = Saver.save("$base-纯音频.$ext", mime, "audio", aTmp)
        out.append("音频轨 → $path")
        aTmp.delete()
    }
    return out.toString().trim()
}

// ---------------- 视频换容器 ----------------

@Composable
private fun VideoPanel() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var file by remember { mutableStateOf<File?>(null) }
    var name by remember { mutableStateOf("") }
    var info by remember { mutableStateOf("") }
    var target by remember { mutableStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf("") }
    var result by remember { mutableStateOf("") }

    val targets = listOf(Container.MP4, Container.M4V, Container.THREE_GP, Container.WEBM)

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            busy = true
            msg = ""
            result = ""
            try {
                val pair = withContext(Dispatchers.IO) { ctx.importToCache(uri) }
                file = pair.first
                name = pair.second
                info = withContext(Dispatchers.IO) {
                    val p = Probe.probe(pair.first)
                    "视频 ${codecName(p.videoMime)} · 音频 ${codecName(p.audioMime)} · ${p.width}×${p.height}"
                }
            } catch (e: Exception) {
                msg = msgOf(e)
            } finally {
                busy = false
            }
        }
    }

    CardBox {
        Text("无损换容器：只重新打包，不重新编码，画质音质完全不变，几秒完成", fontSize = 11.sp, color = Sub)
        SmallAction("选择视频文件") { picker.launch(arrayOf("video/*")) }
        val f = file
        if (f != null) {
            FileLine(name, f.length())
            if (info.isNotBlank()) Hint(info)
        }
        Text("目标格式", fontSize = 12.sp, color = Sub)
        PillRow(targets.map { it.label }, target) { target = it }
        Hint(
            when (targets[target]) {
                Container.WEBM -> "WebM 只接受 VP8 / VP9 / AV1 画面 + Opus / Vorbis 声音"
                Container.THREE_GP -> "3GP 只接受 H.264 / H.265 / MPEG-4 画面 + AAC 声音"
                else -> "MP4 / M4V 接受 H.264 / H.265 / MPEG-4 / AV1 画面 + AAC 声音"
            }
        )
        if (msg.isNotBlank()) Text(msg, fontSize = 11.sp, color = ExpenseC)
        PrimaryButton(if (busy) "转换中…" else "开始转换", enabled = !busy && f != null) {
            scope.launch {
                busy = true
                msg = ""
                result = ""
                try {
                    result = withContext(Dispatchers.IO) {
                        val c = targets[target]
                        val dst = File(ctx.cacheDir, "vid_${System.nanoTime()}.${c.ext}")
                        val err = Remux.remux(f!!, dst, c, keepVideo = true, keepAudio = true)
                        if (err != null) throw IllegalStateException(err)
                        val out = Saver.save(
                            "${Dates.stamp()}-${baseNameOf(name)}.${c.ext}", c.mime, "video", dst
                        )
                        dst.delete()
                        "已保存 → $out"
                    }
                } catch (e: Exception) {
                    msg = msgOf(e)
                } finally {
                    busy = false
                }
            }
        }
        if (result.isNotBlank()) Text(result, fontSize = 11.sp, color = MintDeep)
    }
}

// ---------------- 音频互转 ----------------

@Composable
private fun AudioPanel() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var file by remember { mutableStateOf<File?>(null) }
    var name by remember { mutableStateOf("") }
    var target by remember { mutableStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf("") }
    var result by remember { mutableStateOf("") }

    val targets = AudioTarget.entries.toList()

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            busy = true
            msg = ""
            result = ""
            try {
                val pair = withContext(Dispatchers.IO) { ctx.importToCache(uri) }
                file = pair.first
                name = pair.second
            } catch (e: Exception) {
                msg = msgOf(e)
            } finally {
                busy = false
            }
        }
    }

    CardBox {
        Text("任何音频（含 MP3 / FLAC / M4A / OGG / WAV）都能转；MP3 只能作为输入——安卓系统没有 MP3 编码器", fontSize = 11.sp, color = Sub)
        SmallAction("选择音频文件") { picker.launch(arrayOf("audio/*")) }
        val f = file
        if (f != null) FileLine(name, f.length())
        Text("目标格式", fontSize = 12.sp, color = Sub)
        PillRow(targets.map { it.label }, target) { target = it }
        if (msg.isNotBlank()) Text(msg, fontSize = 11.sp, color = ExpenseC)
        PrimaryButton(if (busy) "转换中…" else "开始转换", enabled = !busy && f != null) {
            scope.launch {
                busy = true
                msg = ""
                result = ""
                try {
                    result = withContext(Dispatchers.IO) {
                        val t = targets[target]
                        val dst = File(ctx.cacheDir, "aud_${System.nanoTime()}.${t.ext}")
                        AudioKit.convert(f!!, t, ctx.cacheDir, dst)
                        val out = Saver.save(
                            "${Dates.stamp()}-${baseNameOf(name)}.${t.ext}", t.mime, "audio", dst
                        )
                        dst.delete()
                        "已保存 → $out"
                    }
                } catch (e: Exception) {
                    msg = msgOf(e)
                } finally {
                    busy = false
                }
            }
        }
        if (result.isNotBlank()) Text(result, fontSize = 11.sp, color = MintDeep)
    }
}

// ---------------- 图片互转 ----------------

@Composable
private fun ImagePanel() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var file by remember { mutableStateOf<File?>(null) }
    var name by remember { mutableStateOf("") }
    var target by remember { mutableStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf("") }
    var result by remember { mutableStateOf("") }

    val targets = ImageTarget.entries.toList()

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            busy = true
            msg = ""
            result = ""
            try {
                val pair = withContext(Dispatchers.IO) { ctx.importToCache(uri) }
                file = pair.first
                name = pair.second
            } catch (e: Exception) {
                msg = msgOf(e)
            } finally {
                busy = false
            }
        }
    }

    CardBox {
        Text("JPG / PNG / WEBP 互转，超过 4096 像素会自动按比例缩小，避免内存溢出", fontSize = 11.sp, color = Sub)
        SmallAction("选择图片") { picker.launch(arrayOf("image/*")) }
        val f = file
        if (f != null) FileLine(name, f.length())
        Text("目标格式", fontSize = 12.sp, color = Sub)
        PillRow(targets.map { it.label }, target) { target = it }
        if (msg.isNotBlank()) Text(msg, fontSize = 11.sp, color = ExpenseC)
        PrimaryButton(if (busy) "转换中…" else "开始转换", enabled = !busy && f != null) {
            scope.launch {
                busy = true
                msg = ""
                result = ""
                try {
                    result = withContext(Dispatchers.IO) {
                        val t = targets[target]
                        val dst = File(ctx.cacheDir, "img_${System.nanoTime()}.${t.ext}")
                        ImgConv.convert(f!!, t, dst)
                        val out = Saver.save(
                            "${Dates.stamp()}-${baseNameOf(name)}.${t.ext}", t.mime, "image", dst
                        )
                        dst.delete()
                        "已保存 → $out"
                    }
                } catch (e: Exception) {
                    msg = msgOf(e)
                } finally {
                    busy = false
                }
            }
        }
        if (result.isNotBlank()) Text(result, fontSize = 11.sp, color = MintDeep)
    }
}

// ---------------- 文档转换 ----------------

@Composable
private fun DocPanel() {
    var mode by remember { mutableStateOf(0) }
    SegTabs(listOf("图片 → PDF", "文本 → PDF", "PDF → 图片"), mode) { mode = it }
    when (mode) {
        0 -> ImagesToPdfPanel()
        1 -> TextToPdfPanel()
        else -> PdfToImagePanel()
    }
}

@Composable
private fun ImagesToPdfPanel() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var files by remember { mutableStateOf(listOf<File>()) }
    var names by remember { mutableStateOf(listOf<String>()) }
    var busy by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf("") }
    var result by remember { mutableStateOf("") }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNullOrEmpty()) return@rememberLauncherForActivityResult
        scope.launch {
            busy = true
            msg = ""
            result = ""
            try {
                val picked = withContext(Dispatchers.IO) { uris.map { ctx.importToCache(it) } }
                files = picked.map { it.first }
                names = picked.map { it.second }
            } catch (e: Exception) {
                msg = msgOf(e)
            } finally {
                busy = false
            }
        }
    }

    CardBox {
        Text("按选择顺序插入，每张图一页，自动判断横竖版", fontSize = 11.sp, color = Sub)
        SmallAction("选择一张或多张图片") {
            picker.launch(arrayOf("image/*"))
        }
        if (names.isNotEmpty()) {
            Hint("已选 ${names.size} 张：${names.take(3).joinToString("、")}${if (names.size > 3) " 等" else ""}")
        }
        if (msg.isNotBlank()) Text(msg, fontSize = 11.sp, color = ExpenseC)
        PrimaryButton(if (busy) "生成中…" else "生成 PDF", enabled = !busy && files.isNotEmpty()) {
            scope.launch {
                busy = true
                msg = ""
                result = ""
                try {
                    result = withContext(Dispatchers.IO) {
                        val dst = File(ctx.cacheDir, "doc_${System.nanoTime()}.pdf")
                        PdfKit.imagesToPdf(files, dst)
                        val out = Saver.saveDoc("${Dates.stamp()}-图片合成.pdf", "application/pdf", dst)
                        dst.delete()
                        "已保存 → $out"
                    }
                } catch (e: Exception) {
                    msg = msgOf(e)
                } finally {
                    busy = false
                }
            }
        }
        if (result.isNotBlank()) Text(result, fontSize = 11.sp, color = MintDeep)
    }
}

@Composable
private fun TextToPdfPanel() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var text by remember { mutableStateOf("") }
    var fileName by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf("") }
    var result by remember { mutableStateOf("") }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            busy = true
            msg = ""
            result = ""
            try {
                val pair = withContext(Dispatchers.IO) { ctx.importToCache(uri) }
                text = withContext(Dispatchers.IO) { pair.first.readText() }
                fileName = pair.second
                pair.first.delete()
            } catch (e: Exception) {
                msg = msgOf(e)
            } finally {
                busy = false
            }
        }
    }

    CardBox {
        Text("可以直接粘贴文字，也可以选一个 txt / md 文本文件", fontSize = 11.sp, color = Sub)
        MintField(text, { text = it }, "在这里粘贴要转成 PDF 的文字", singleLine = false)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SmallAction("选择文本文件") { picker.launch(arrayOf("text/*")) }
            SmallAction("清空") { text = "" }
        }
        if (fileName.isNotBlank()) Hint("已读入 $fileName · ${text.length} 字")
        if (msg.isNotBlank()) Text(msg, fontSize = 11.sp, color = ExpenseC)
        PrimaryButton(if (busy) "生成中…" else "生成 PDF", enabled = !busy && text.isNotBlank()) {
            scope.launch {
                busy = true
                msg = ""
                result = ""
                try {
                    result = withContext(Dispatchers.IO) {
                        val dst = File(ctx.cacheDir, "txt_${System.nanoTime()}.pdf")
                        PdfKit.textToPdf(text, dst)
                        val base = if (fileName.isNotBlank()) baseNameOf(fileName) else "文本"
                        val out = Saver.saveDoc("${Dates.stamp()}-$base.pdf", "application/pdf", dst)
                        dst.delete()
                        "已保存 → $out"
                    }
                } catch (e: Exception) {
                    msg = msgOf(e)
                } finally {
                    busy = false
                }
            }
        }
        if (result.isNotBlank()) Text(result, fontSize = 11.sp, color = MintDeep)
    }
}

@Composable
private fun PdfToImagePanel() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var file by remember { mutableStateOf<File?>(null) }
    var name by remember { mutableStateOf("") }
    var pages by remember { mutableStateOf(0) }
    var from by remember { mutableStateOf("1") }
    var to by remember { mutableStateOf("1") }
    var target by remember { mutableStateOf(0) }
    var scale by remember { mutableStateOf(1) }
    var busy by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf("") }
    var result by remember { mutableStateOf("") }

    val targets = listOf(ImageTarget.PNG, ImageTarget.JPG)

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            busy = true
            msg = ""
            result = ""
            try {
                val pair = withContext(Dispatchers.IO) { ctx.importToCache(uri) }
                file = pair.first
                name = pair.second
                pages = withContext(Dispatchers.IO) { runCatching { PdfKit.pageCount(pair.first) }.getOrDefault(0) }
                from = "1"
                to = pages.toString()
            } catch (e: Exception) {
                msg = msgOf(e)
            } finally {
                busy = false
            }
        }
    }

    CardBox {
        Text("把 PDF 每一页渲染成图片，可指定页码范围和清晰度", fontSize = 11.sp, color = Sub)
        SmallAction("选择 PDF 文件") { picker.launch(arrayOf("application/pdf")) }
        val f = file
        if (f != null) {
            FileLine(name, f.length())
            Hint("共 $pages 页")
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MintField(
                from, { from = it }, "起始页",
                modifier = Modifier.weight(1f), keyboard = KeyboardType.Number
            )
            MintField(
                to, { to = it }, "结束页",
                modifier = Modifier.weight(1f), keyboard = KeyboardType.Number
            )
        }
        Text("图片格式", fontSize = 12.sp, color = Sub)
        PillRow(targets.map { it.label }, target) { target = it }
        Text("清晰度", fontSize = 12.sp, color = Sub)
        PillRow(listOf("标准 1x", "高清 2x", "超清 3x"), scale) { scale = it }
        if (msg.isNotBlank()) Text(msg, fontSize = 11.sp, color = ExpenseC)
        PrimaryButton(if (busy) "渲染中…" else "开始转换", enabled = !busy && f != null && pages > 0) {
            scope.launch {
                busy = true
                msg = ""
                result = ""
                try {
                    result = withContext(Dispatchers.IO) {
                        val t = targets[target]
                        val dir = File(ctx.cacheDir, "pdfimg").apply { mkdirs() }
                        val list = PdfKit.pdfToImages(
                            f!!, dir, baseNameOf(name), t,
                            from.toIntOrNull() ?: 1,
                            to.toIntOrNull() ?: pages,
                            listOf(1f, 2f, 3f)[scale]
                        )
                        var last = ""
                        list.forEachIndexed { i, img ->
                            last = Saver.save("${Dates.stamp()}-${baseNameOf(name)}_${i + 1}.${t.ext}", t.mime, "image", img)
                            img.delete()
                        }
                        "已导出 ${list.size} 张 → $last"
                    }
                } catch (e: Exception) {
                    msg = msgOf(e)
                } finally {
                    busy = false
                }
            }
        }
        if (result.isNotBlank()) Text(result, fontSize = 11.sp, color = MintDeep)
    }
}
