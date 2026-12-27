package com.mintbox.app.ui.download

import com.mintbox.app.ui.kit.HairLine
import androidx.compose.ui.text.style.TextOverflow
import android.content.ClipboardManager
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mintbox.app.core.fmtSize
import com.mintbox.app.download.DTask
import com.mintbox.app.download.DownReq
import com.mintbox.app.download.DownloadCenter
import com.mintbox.app.download.MediaKind
import com.mintbox.app.download.MediaParser
import com.mintbox.app.download.Net
import com.mintbox.app.download.ParsedMedia
import com.mintbox.app.download.Pref
import com.mintbox.app.download.TaskState
import com.mintbox.app.download.Track
import com.mintbox.app.ui.kit.CardBox
import com.mintbox.app.ui.kit.EmptyBox
import com.mintbox.app.ui.kit.MintField
import com.mintbox.app.ui.kit.PillRow
import com.mintbox.app.ui.kit.PrimaryButton
import com.mintbox.app.ui.kit.SegTabs
import com.mintbox.app.ui.kit.SectionTitle
import com.mintbox.app.ui.theme.ExpenseC
import com.mintbox.app.ui.theme.Ink
import com.mintbox.app.ui.theme.Mint
import com.mintbox.app.ui.theme.MintDeep
import com.mintbox.app.ui.theme.MintSoft
import com.mintbox.app.ui.theme.Sub
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun DownloadScreen() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()

    var input by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var media by remember { mutableStateOf<ParsedMedia?>(null) }
    var error by remember { mutableStateOf("") }

    var mode by remember { mutableStateOf(0) }        // 0 视频 1 音频 2 图片
    var vIndex by remember { mutableStateOf(0) }
    var aIndex by remember { mutableStateOf(0) }
    var picked by remember { mutableStateOf(setOf<Int>()) }
    var noWm by remember { mutableStateOf(Pref.noWatermark) }
    var mergeOn by remember { mutableStateOf(true) }

    fun runParse(text: String, cid: Long = 0L) {
        if (text.isBlank()) {
            error = "先粘贴链接"
            return
        }
        loading = true
        error = ""
        media = null
        scope.launch {
            try {
                val url = MediaParser.extract(text) ?: text
                val m = if (cid > 0L) MediaParser.parseBiliPart(url, cid) else MediaParser.parse(text)
                media = m
                vIndex = 0
                aIndex = 0
                picked = m.images.indices.toSet()
                mode = if (m.kind == MediaKind.IMAGE_SET) 2 else 0
            } catch (e: Exception) {
                error = e.message ?: "解析失败"
            } finally {
                loading = false
            }
        }
    }

    fun startDownload() {
        val m = media ?: return
        val base = m.title
        when (mode) {
            0 -> {
                val v = m.videos.getOrNull(vIndex) ?: return
                val a = m.audios.getOrNull(aIndex)
                if (v.dash && a != null && mergeOn) {
                    DownloadCenter.submitMerged(m.title, "$base-${v.label}", v, a, m.headers)
                } else {
                    DownloadCenter.submit(
                        m.title, "$base-${v.label}",
                        DownReq(v.url, m.headers, v.ext == "ts", v.ext, v.mime, "video")
                    )
                    if (v.dash) {
                        a?.let {
                            DownloadCenter.submit(
                                m.title, "$base-${it.label}",
                                DownReq(it.url, m.headers, false, it.ext, it.mime, "audio")
                            )
                        }
                    }
                }
            }
            1 -> {
                val a = m.audios.getOrNull(aIndex) ?: return
                DownloadCenter.submit(
                    m.title, "$base-${a.label}",
                    DownReq(a.url, m.headers, false, a.ext, a.mime, "audio")
                )
            }
            else -> {
                picked.sorted().forEach { i ->
                    val img = m.images.getOrNull(i) ?: return@forEach
                    val url = if (noWm) img.url else img.watermarked
                    DownloadCenter.submit(
                        m.title, "${base}_${i + 1}",
                        DownReq(url, m.headers, false, "jpg", "image/jpeg", "image")
                    )
                }
            }
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Spacer(Modifier.height(8.dp))
        Text("视频下载", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Ink)
        Text("支持 B 站、抖音（视频 / 图文）、m3u8 与直链。仅用于个人备份，请遵守平台条款与版权。", fontSize = 11.sp, color = Sub)

        CardBox {
            MintField(input, { input = it }, "粘贴视频链接或分享文案", singleLine = false)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "读剪贴板",
                    fontSize = 13.sp,
                    color = MintDeep,
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFFF1F7F4))
                        .clickable {
                            val cm = ctx.getSystemService(ClipboardManager::class.java)
                            val t = cm?.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.text?.toString()
                            if (!t.isNullOrBlank()) {
                                input = t
                                runParse(t)
                            } else {
                                error = "剪贴板是空的"
                            }
                        }
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                )
                Text(
                    if (loading) "解析中…" else "解析",
                    fontSize = 13.sp,
                    color = Color.White,
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(Mint)
                        .clickable(enabled = !loading) { runParse(input) }
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                )
            }
            if (error.isNotBlank()) Text(error, color = ExpenseC, fontSize = 12.sp)
        }

        val m = media
        if (m != null) {
            CardBox {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        m.platform,
                        fontSize = 10.sp,
                        color = MintDeep,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(MintSoft)
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(m.author, fontSize = 11.sp, color = Sub, maxLines = 1)
                }
                Text(m.title, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Ink, maxLines = 3)
                if (m.tip.isNotBlank()) Text(m.tip, fontSize = 11.sp, color = Sub)

                if (m.pages.size > 1) {
                    Text("分 P（共 ${m.pages.size} 个）", fontSize = 12.sp, color = Sub)
                    PillRow(
                        items = m.pages.map { it.title.take(12) },
                        selected = m.pages.indexOfFirst { it.cid == m.currentCid }
                    ) { idx ->
                        val p = m.pages.getOrNull(idx) ?: return@PillRow
                        runParse(m.sourceUrl, p.cid)
                    }
                }
            }

            // 下载内容
            CardBox {
                Text("下载内容", fontSize = 12.sp, color = Sub)
                SegTabs(
                    labels = if (m.kind == MediaKind.IMAGE_SET) listOf("图片") else listOf("视频", "音频"),
                    selected = if (m.kind == MediaKind.IMAGE_SET) 0 else mode,
                ) { idx ->
                    mode = if (m.kind == MediaKind.IMAGE_SET) 2 else idx
                }

                if (m.kind != MediaKind.IMAGE_SET && mode == 0) {
                    Text("画质", fontSize = 12.sp, color = Sub)
                    PillRow(
                        items = m.videos.map { t ->
                            val h = hintOf(t, m.durationSec)
                            if (h.isBlank()) t.label else "${t.label} · $h"
                        },
                        selected = vIndex
                    ) { vIndex = it }

                    val cur = m.videos.getOrNull(vIndex)
                    if (cur != null && cur.dash) {
                        Text("这条是分离音轨，需要再选一个音质", fontSize = 11.sp, color = Sub)
                        if (m.audios.isEmpty()) {
                            Text("该视频没返回独立音频流，只能下载无声音的视频轨", fontSize = 11.sp, color = ExpenseC)
                        } else {
                            PillRow(
                                items = m.audios.map { t ->
                                    val h = hintOf(t, m.durationSec)
                                    if (h.isBlank()) t.label else "${t.label} · $h"
                                },
                                selected = aIndex
                            ) { aIndex = it }

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text("下载后自动合并为一个文件", fontSize = 12.sp, color = Ink)
                                    Text(
                                        if (mergeOn) "视频轨 + 音频轨 → 单个 mp4（无损封装，不转码）"
                                        else "关闭后分别保存视频轨和音频轨两个文件",
                                        fontSize = 10.sp,
                                        color = Sub
                                    )
                                }
                                Switch(
                                    checked = mergeOn,
                                    onCheckedChange = { mergeOn = it },
                                    colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = Mint)
                                )
                            }
                        }
                    }
                }

                if (m.kind != MediaKind.IMAGE_SET && mode == 1) {
                    Text("音质", fontSize = 12.sp, color = Sub)
                    if (m.audios.isEmpty()) {
                        Text("这个作品没有独立音频流，无法只下音频", fontSize = 11.sp, color = ExpenseC)
                    } else {
                        PillRow(items = m.audios.map { it.label }, selected = aIndex) { aIndex = it }
                    }
                }

                if (m.kind == MediaKind.IMAGE_SET) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("去水印", fontSize = 12.sp, color = Ink, modifier = Modifier.weight(1f))
                        Switch(
                            checked = noWm,
                            onCheckedChange = {
                                noWm = it
                                Pref.noWatermark = it
                            },
                            colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = Mint)
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("已选 ${picked.size}/${m.images.size} 张", fontSize = 12.sp, color = Sub, modifier = Modifier.weight(1f))
                        Text(
                            "全选",
                            fontSize = 12.sp,
                            color = Mint,
                            modifier = Modifier.clickable { picked = m.images.indices.toSet() }.padding(6.dp)
                        )
                        Text(
                            "清空",
                            fontSize = 12.sp,
                            color = Sub,
                            modifier = Modifier.clickable { picked = emptySet() }.padding(6.dp)
                        )
                    }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        itemsIndexed(m.images) { i, img ->
                            val on = picked.contains(i)
                            Box(
                                Modifier
                                    .size(84.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        picked = if (on) picked - i else picked + i
                                    }
                            ) {
                                NetImage(img.url, Modifier.fillMaxSize())
                                if (!on) {
                                    Box(Modifier.fillMaxSize().background(Color(0x66000000)))
                                }
                                if (on) {
                                    Text(
                                        "✓",
                                        fontSize = 13.sp,
                                        color = Color.White,
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(4.dp)
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(Mint)
                                            .padding(horizontal = 4.dp)
                                    )
                                }
                                Text(
                                    "${i + 1}",
                                    fontSize = 10.sp,
                                    color = Color.White,
                                    modifier = Modifier
                                        .align(Alignment.BottomStart)
                                        .padding(4.dp)
                                )
                            }
                        }
                    }
                }

                val canDl = when {
                    mode == 0 -> m.videos.getOrNull(vIndex) != null
                    mode == 1 -> m.audios.getOrNull(aIndex) != null
                    else -> picked.isNotEmpty()
                }
                if (!canDl) {
                    Text(
                        if (mode == 2) "还没勾选任何图片，点上面的图选一下" else "当前选项没有可下载的流，换个选项试试",
                        fontSize = 11.sp, color = ExpenseC
                    )
                }
                PrimaryButton("开始下载", enabled = canDl) { startDownload() }
            }
        }

        SectionTitle("下载任务") {
            if (DownloadCenter.tasks.isNotEmpty()) {
                Text(
                    "清空已完成",
                    fontSize = 12.sp,
                    color = Sub,
                    modifier = Modifier.clickable { DownloadCenter.clearFinished() }.padding(4.dp)
                )
            }
        }
        CardBox {
            val tasks = DownloadCenter.tasks
            if (tasks.isEmpty()) {
                EmptyBox("还没有下载任务", "📥")
            } else {
                tasks.forEachIndexed { i, t ->
                    TaskRow(t)
                    if (i != tasks.lastIndex) HairLine()
                }
            }
        }
        Text(
            "保存位置：视频 → Movies/盒记，音频 → Music/盒记，图片 → Pictures/盒记。文件名格式：日期-标题-画质。无需存储权限。",
            fontSize = 11.sp,
            color = Sub
        )
        Spacer(Modifier.height(20.dp))
    }
}

@Composable
private fun TaskRow(t: DTask) {
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                t.fileName,
                fontSize = 12.sp,
                color = Ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(8.dp))
            val label = when (t.state) {
                TaskState.QUEUED -> "排队"
                TaskState.RUNNING -> "${(t.progress * 100).toInt()}%"
                TaskState.DONE -> "完成"
                TaskState.ERROR -> if (t.detail == "已取消") "已取消" else "失败"
            }
            Text(
                label,
                fontSize = 11.sp,
                color = when (t.state) {
                    TaskState.DONE -> Mint
                    TaskState.ERROR -> ExpenseC
                    else -> Sub
                }
            )
            if (t.state == TaskState.RUNNING || t.state == TaskState.QUEUED) {
                Spacer(Modifier.width(8.dp))
                Text(
                    "取消",
                    fontSize = 11.sp,
                    color = ExpenseC,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xFFFDF0EF))
                        .clickable { DownloadCenter.cancel(t.id) }
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }
        LinearProgressIndicator(
            progress = { if (t.state == TaskState.DONE) 1f else t.progress },
            modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)),
            color = if (t.state == TaskState.ERROR) ExpenseC else Mint,
            trackColor = Color(0xFFEFF5F2)
        )
        Text(t.detail, fontSize = 10.sp, color = Sub, maxLines = 2)
        if (t.savedTo.isNotBlank()) Text(t.savedTo, fontSize = 10.sp, color = MintDeep, maxLines = 2)
    }
}

private fun hintOf(t: Track, durSec: Long): String {
    if (t.bandwidth <= 0L || durSec <= 0L) return ""
    return "约 ${fmtSize(t.bandwidth / 8 * durSec)}"
}

@Composable
private fun NetImage(url: String, modifier: Modifier = Modifier) {
    var bmp by remember(url) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(url) {
        bmp = withContext(Dispatchers.IO) {
            Net.bitmap(url, mapOf("User-Agent" to Net.UA_M), 260)
        }?.asImageBitmap()
    }
    val cur = bmp
    if (cur != null) {
        Image(
            bitmap = cur,
            contentDescription = null,
            modifier = modifier,
            contentScale = ContentScale.Crop
        )
    } else {
        Box(modifier.background(Color(0xFFEFF5F2)))
    }
}
