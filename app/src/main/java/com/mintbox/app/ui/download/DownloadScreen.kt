package com.mintbox.app.ui.download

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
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
import com.mintbox.app.download.TaskState
import com.mintbox.app.download.Track
import com.mintbox.app.ui.kit.AppIcons
import com.mintbox.app.ui.kit.Badge
import com.mintbox.app.ui.kit.EmptyState
import com.mintbox.app.ui.kit.Field
import com.mintbox.app.ui.kit.Group
import com.mintbox.app.ui.kit.HairLine
import com.mintbox.app.ui.kit.Page
import com.mintbox.app.ui.kit.PillRow
import com.mintbox.app.ui.kit.PrimaryButton
import com.mintbox.app.ui.kit.ProgressLine
import com.mintbox.app.ui.kit.SecondaryButton
import com.mintbox.app.ui.kit.SectionTitle
import com.mintbox.app.ui.kit.SegTabs
import com.mintbox.app.ui.kit.SwitchRow
import com.mintbox.app.ui.theme.Accent
import com.mintbox.app.ui.theme.AccentSoft
import com.mintbox.app.ui.theme.ExpenseC
import com.mintbox.app.ui.theme.FillSoft
import com.mintbox.app.ui.theme.IncomeC
import com.mintbox.app.ui.theme.Ink
import com.mintbox.app.ui.theme.OnAccent
import com.mintbox.app.ui.theme.Sub
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 下载页：视频（链接解析 / 全平台搜索）与图书两个页签 */
@Composable
fun DownloadScreen() {
    var topTab by remember { mutableStateOf(0) }
    var bookSubPage by remember { mutableStateOf(0) } // 0 图书搜索 1 书源列表 2 添加书源 3 修改书源
    var editingSourceKey by remember { mutableStateOf("") }

    // 书源相关页面是完整二级页，自己带返回栏
    if (topTab == 1 && bookSubPage != 0) {
        when (bookSubPage) {
            1 -> BookSourceListScreen(
                onBack = { bookSubPage = 0 },
                onAdd = { bookSubPage = 2 },
                onEdit = { e ->
                    editingSourceKey = e.key
                    bookSubPage = 3
                }
            )

            2 -> BookSourceAddScreen(onBack = { bookSubPage = 1 })
            else -> BookSourceEditScreen(entryKey = editingSourceKey, onBack = { bookSubPage = 1 })
        }
        return
    }

    Page(if (topTab == 0) "视频下载" else "图书下载") {
        SegTabs(labels = listOf("视频", "图书"), selected = topTab) { idx ->
            topTab = idx
            if (idx != 1) bookSubPage = 0
        }
        if (topTab == 1) {
            BookDownloadTab(
                onOpenSourceList = { bookSubPage = 1 },
                onOpenSourceEdit = { key ->
                    editingSourceKey = key
                    bookSubPage = 3
                }
            )
        } else {
            VideoTab()
        }
        TaskSection()
        Spacer(Modifier.height(20.dp))
    }
}

@Composable
private fun VideoTab() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()

    var subTab by remember { mutableStateOf(0) }
    var input by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var media by remember { mutableStateOf<ParsedMedia?>(null) }
    var error by remember { mutableStateOf("") }

    var mode by remember { mutableStateOf(0) } // 0 视频 1 音频 2 图片
    var vIndex by remember { mutableStateOf(0) }
    var aIndex by remember { mutableStateOf(0) }
    var picked by remember { mutableStateOf(setOf<Int>()) }
    var mergeOn by remember { mutableStateOf(true) }

    fun runParse(text: String) {
        if (text.isBlank()) {
            error = "先粘贴链接"
            return
        }
        loading = true
        error = ""
        media = null
        scope.launch {
            try {
                val m = MediaParser.parse(text)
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
                val vh = v.headers.ifEmpty { m.headers }
                // 配套音轨：解析器直接挂在视频轨上，其次才是可选的音质列表
                val audio = when {
                    !v.dash -> null
                    v.audioUrl.isNotBlank() -> Track(
                        id = "paired",
                        label = "音轨",
                        url = v.audioUrl,
                        isAudio = true,
                        ext = "m4a",
                        mime = "audio/mp4",
                        headers = v.audioHeaders.ifEmpty { vh }
                    )

                    else -> m.audios.getOrNull(aIndex)
                }
                if (audio != null && mergeOn) {
                    DownloadCenter.submitMerged(m.title, "$base-${v.label}", v, audio, vh)
                } else {
                    DownloadCenter.submit(
                        m.title, "$base-${v.label}",
                        DownReq(v.url, vh, v.ext == "ts", v.ext, v.mime, "video")
                    )
                    audio?.let {
                        DownloadCenter.submit(
                            m.title, "$base-${it.label}",
                            DownReq(it.url, it.headers.ifEmpty { vh }, false, it.ext, it.mime, "audio")
                        )
                    }
                }
            }

            1 -> {
                val a = m.audios.getOrNull(aIndex) ?: return
                DownloadCenter.submit(
                    m.title, "$base-${a.label}",
                    DownReq(a.url, a.headers.ifEmpty { m.headers }, false, a.ext, a.mime, "audio")
                )
            }

            else -> picked.sorted().forEach { i ->
                val img = m.images.getOrNull(i) ?: return@forEach
                DownloadCenter.submit(
                    m.title, "${base}_${i + 1}",
                    DownReq(img.url, img.headers.ifEmpty { m.headers }, false, "jpg", "image/jpeg", "image")
                )
            }
        }
    }

    SegTabs(labels = listOf("链接解析", "全平台搜索"), selected = subTab) { subTab = it }

    if (subTab == 1) {
        MediaSearchPanel(onPickVideo = { url ->
            input = url
            subTab = 0
            runParse(url)
        })
        return
    }

    Group {
        Field(input, { input = it }, "粘贴视频链接或分享文案", singleLine = false, maxLines = 4)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SecondaryButton(
                "读剪贴板",
                modifier = Modifier
                    .weight(1f)
                    .height(50.dp)
            ) {
                val cm = ctx.getSystemService(ClipboardManager::class.java)
                val t = cm?.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.text?.toString()
                if (t.isNullOrBlank()) {
                    error = "剪贴板是空的"
                } else {
                    input = t
                    runParse(t)
                }
            }
            PrimaryButton(
                if (loading) "解析中…" else "解析",
                modifier = Modifier.weight(1f),
                enabled = !loading
            ) { runParse(input) }
        }
        if (error.isNotBlank()) {
            Text(error, color = ExpenseC, fontSize = 12.sp, modifier = Modifier.align(Alignment.CenterHorizontally))
        }
    }

    val m = media ?: return
    val isImages = m.kind == MediaKind.IMAGE_SET
    val cur = m.videos.getOrNull(vIndex)
    val pairedAudio = cur != null && cur.dash && cur.audioUrl.isNotBlank()

    Group {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Badge(m.platform)
            Spacer(Modifier.width(8.dp))
            Text(m.author, fontSize = 12.sp, color = Sub, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text(m.title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Ink, maxLines = 3)
        if (m.tip.isNotBlank()) Text(m.tip, fontSize = 12.sp, color = Sub)
    }

    Group {
        SegTabs(
            labels = if (isImages) listOf("图片") else listOf("视频", "音频"),
            selected = if (isImages) 0 else mode
        ) { idx -> mode = if (isImages) 2 else idx }

        if (!isImages && mode == 0) {
            Text("画质", fontSize = 12.sp, color = Sub)
            PillRow(
                items = m.videos.map { t ->
                    val h = hintOf(t, m.durationSec)
                    if (h.isBlank()) t.label else "${t.label} · $h"
                },
                selected = vIndex
            ) { vIndex = it }

            if (cur != null && cur.dash) {
                if (pairedAudio) {
                    SwitchRow("下载后自动合并", "关闭后分别保存视频轨和音频轨", mergeOn) { mergeOn = it }
                } else if (m.audios.isEmpty()) {
                    Text("该视频没返回独立音频流，只能下载无声音的视频轨", fontSize = 12.sp, color = ExpenseC)
                } else {
                    Text("音质", fontSize = 12.sp, color = Sub)
                    PillRow(
                        items = m.audios.map { t ->
                            val h = hintOf(t, m.durationSec)
                            if (h.isBlank()) t.label else "${t.label} · $h"
                        },
                        selected = aIndex
                    ) { aIndex = it }
                    SwitchRow("下载后自动合并", "关闭后分别保存视频轨和音频轨", mergeOn) { mergeOn = it }
                }
            }
        }

        if (!isImages && mode == 1) {
            Text("音质", fontSize = 12.sp, color = Sub)
            if (m.audios.isEmpty()) {
                Text("这个作品没有独立音频流，无法只下音频", fontSize = 12.sp, color = ExpenseC)
            } else {
                PillRow(items = m.audios.map { it.label }, selected = aIndex) { aIndex = it }
            }
        }

        if (isImages) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("已选 ${picked.size}/${m.images.size} 张", fontSize = 12.sp, color = Sub, modifier = Modifier.weight(1f))
                Text(
                    "全选",
                    fontSize = 13.sp,
                    color = Accent,
                    modifier = Modifier
                        .clickable { picked = m.images.indices.toSet() }
                        .padding(6.dp)
                )
                Text(
                    "清空",
                    fontSize = 13.sp,
                    color = Sub,
                    modifier = Modifier
                        .clickable { picked = emptySet() }
                        .padding(6.dp)
                )
            }
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                itemsIndexed(m.images) { i, img ->
                    val on = picked.contains(i)
                    Box(
                        Modifier
                            .size(84.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(FillSoft)
                            .clickable { picked = if (on) picked - i else picked + i }
                    ) {
                        NetImage(img.url, img.headers.ifEmpty { m.headers }, Modifier.fillMaxSize())
                        if (!on) Box(Modifier.fillMaxSize().background(Color(0x66000000)))
                        if (on) {
                            Box(
                                Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(4.dp)
                                    .size(18.dp)
                                    .clip(RoundedCornerShape(percent = 50))
                                    .background(Accent),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    AppIcons.check,
                                    contentDescription = "已选",
                                    tint = OnAccent,
                                    modifier = Modifier.size(12.dp)
                                )
                            }
                        }
                        Text(
                            "${i + 1}",
                            fontSize = 10.sp,
                            color = OnAccent,
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(4.dp)
                        )
                    }
                }
            }
        }

        val canDl = when (mode) {
            0 -> cur != null
            1 -> m.audios.getOrNull(aIndex) != null
            else -> picked.isNotEmpty()
        }
        if (!canDl) {
            Text(
                if (isImages) "还没勾选任何图片" else "当前选项没有可下载的流",
                fontSize = 12.sp,
                color = ExpenseC
            )
        }
        PrimaryButton("开始下载", enabled = canDl) { startDownload() }
    }
}

/** 下载任务列表：暂停/继续与取消都用图标 */
@Composable
private fun TaskSection() {
    SectionTitle("下载任务") {
        if (DownloadCenter.tasks.isNotEmpty()) {
            Text(
                "清空已完成",
                fontSize = 13.sp,
                color = Accent,
                modifier = Modifier
                    .clickable { DownloadCenter.clearFinished() }
                    .padding(4.dp)
            )
        }
    }
    Group(verticalArrangement = Arrangement.spacedBy(0.dp)) {
        val tasks = DownloadCenter.tasks
        if (tasks.isEmpty()) {
            EmptyState("还没有下载任务", AppIcons.cloud)
        } else {
            tasks.forEachIndexed { i, t ->
                TaskRow(t)
                if (i != tasks.lastIndex) HairLine()
            }
        }
    }
}

@Composable
private fun TaskRow(t: DTask) {
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                t.fileName,
                fontSize = 13.sp,
                color = Ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                when (t.state) {
                    TaskState.QUEUED -> "排队"
                    TaskState.RUNNING -> "${(t.progress * 100).toInt()}%"
                    TaskState.PAUSED -> "已暂停"
                    TaskState.DONE -> "完成"
                    TaskState.ERROR -> if (t.detail == "已取消") "已取消" else "失败"
                },
                fontSize = 12.sp,
                color = when (t.state) {
                    TaskState.DONE -> IncomeC
                    TaskState.ERROR -> ExpenseC
                    else -> Sub
                }
            )
            if (t.state == TaskState.RUNNING || t.state == TaskState.QUEUED || t.state == TaskState.PAUSED) {
                Spacer(Modifier.width(8.dp))
                IconAction(
                    icon = if (t.state == TaskState.PAUSED) AppIcons.play else AppIcons.pause,
                    desc = if (t.state == TaskState.PAUSED) "继续" else "暂停",
                    tint = Accent,
                    bg = AccentSoft
                ) { DownloadCenter.togglePause(t.id) }
                Spacer(Modifier.width(6.dp))
                IconAction(AppIcons.close, "取消", ExpenseC, ExpenseC.copy(alpha = 0.12f)) {
                    DownloadCenter.cancel(t.id)
                }
            }
        }
        ProgressLine(
            progress = if (t.state == TaskState.DONE) 1f else t.progress,
            color = if (t.state == TaskState.ERROR) ExpenseC else Accent
        )
        if (t.detail.isNotBlank()) Text(t.detail, fontSize = 11.sp, color = Sub, maxLines = 2)
        if (t.savedTo.isNotBlank()) Text(t.savedTo, fontSize = 11.sp, color = Accent, maxLines = 2)
    }
}

@Composable
private fun IconAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    desc: String,
    tint: Color,
    bg: Color,
    onClick: () -> Unit
) {
    Box(
        Modifier
            .size(30.dp)
            .clip(RoundedCornerShape(percent = 50))
            .background(bg)
            .semantics { contentDescription = desc }
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = desc, tint = tint, modifier = Modifier.size(16.dp))
    }
}

private fun hintOf(t: Track, durSec: Long): String {
    if (t.bandwidth <= 0L || durSec <= 0L) return ""
    return "约 ${fmtSize(t.bandwidth / 8 * durSec)}"
}

@Composable
private fun NetImage(url: String, headers: Map<String, String>, modifier: Modifier = Modifier) {
    var bmp by remember(url) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(url) {
        bmp = withContext(Dispatchers.IO) {
            Net.bitmap(url, headers.ifEmpty { mapOf("User-Agent" to Net.UA_M) }, 260)
        }?.asImageBitmap()
    }
    val cur = bmp
    if (cur != null) {
        Image(bitmap = cur, contentDescription = null, modifier = modifier, contentScale = ContentScale.Crop)
    } else {
        Box(modifier.background(FillSoft))
    }
}
