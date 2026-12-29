package com.mintbox.app.ui.download

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mintbox.app.download.DownloadCenter
import com.mintbox.app.download.DownReq
import com.mintbox.app.download.MediaSearchItem
import com.mintbox.app.download.Pref
import com.mintbox.app.download.SearchClient
import com.mintbox.app.download.SearchParsers
import com.mintbox.app.ui.kit.CardBox
import com.mintbox.app.ui.kit.MintField
import com.mintbox.app.ui.kit.PillRow
import com.mintbox.app.ui.kit.PrimaryButton
import com.mintbox.app.ui.kit.SegTabs
import com.mintbox.app.ui.theme.ExpenseC
import com.mintbox.app.ui.theme.Ink
import com.mintbox.app.ui.theme.Mint
import com.mintbox.app.ui.theme.MintDeep
import com.mintbox.app.ui.theme.MintSoft
import com.mintbox.app.ui.theme.Sub
import com.mintbox.app.ui.theme.SurfaceSoft
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.URLEncoder

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MediaSearchPanel(onPickVideo: (String) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()

    var keyword by remember { mutableStateOf("") }
    var typeIdx by remember { mutableStateOf(0) }          // 0 视频 1 图片
    val platformIdx = 0 // 固定全网聚合，不按单一平台过滤
    var imgSourceIdx by remember { mutableStateOf(0) }     // 0 全网原图 1 视频封面
    var loading by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf("") }

    var results by remember { mutableStateOf<List<MediaSearchItem>>(emptyList()) }
    var sourceStatus by remember { mutableStateOf<List<Pair<String, Boolean>>>(emptyList()) }
    var picked by remember { mutableStateOf(setOf<String>()) }
    var pageIdx by remember { mutableStateOf(0) }
    var history by remember { mutableStateOf(loadHistory(Pref.searchHistory)) }
    var lastSearchSig by remember { mutableStateOf("") }


    fun doSearch(rawQuery: String = keyword) {
        val q = rawQuery.trim()
        if (q.isBlank()) {
            notice = "先输入搜索关键词"
            return
        }
        keyword = q
        loading = true
        notice = ""
        results = emptyList()
        sourceStatus = emptyList()
        picked = emptySet()
        pageIdx = 0

        val histList = (listOf(q) + history.filter { it != q }).take(8)
        history = histList
        Pref.searchHistory = histList.joinToString("\n")

        val sig = "$q|$typeIdx|$platformIdx|$imgSourceIdx"
        lastSearchSig = sig

        scope.launch {
            if (typeIdx == 1) {
                // 图片模式
                val imgs = mutableListOf<MediaSearchItem>()
                val statuses = mutableListOf<Pair<String, Boolean>>()
                coroutineScope {
                    val jobs = mutableListOf<kotlinx.coroutines.Job>()
                    if (imgSourceIdx == 0 || platformIdx == 0 || platformIdx == 1) {
                        jobs.add(launch(Dispatchers.IO) {
                            runCatching { SearchClient.searchBili(q) }.fold(
                                onSuccess = { vids ->
                                    val covers = vids.filter { it.thumb.isNotBlank() }.map {
                                        it.copy(url = it.thumb, isImage = true, sourceLabel = "B站封面", meta = "视频封面原图")
                                    }
                                    withContext(Dispatchers.Main) {
                                        if (lastSearchSig == sig) {
                                            imgs.addAll(covers)
                                            results = (results + covers).distinctBy { it.url }
                                        }
                                    }
                                },
                                onFailure = {
                                    withContext(Dispatchers.Main) {
                                        if (lastSearchSig == sig) statuses.add("B站封面 未获取" to false)
                                    }
                                }
                            )
                        })
                    }
                    if (imgSourceIdx == 0) {
                        jobs.add(launch(Dispatchers.IO) {
                            runCatching { SearchClient.searchBingImages(q) }.fold(
                                onSuccess = { list ->
                                    withContext(Dispatchers.Main) {
                                        if (lastSearchSig == sig) {
                                            imgs.addAll(list)
                                            results = (results + list).distinctBy { it.url }
                                        }
                                    }
                                },
                                onFailure = {
                                    withContext(Dispatchers.Main) {
                                        if (lastSearchSig == sig) statuses.add("全网原图 未获取" to false)
                                    }
                                }
                            )
                        })
                    }
                    if (platformIdx == 5) {
                        jobs.add(launch(Dispatchers.IO) {
                            runCatching { SearchClient.searchYoutube(q) }.fold(
                                onSuccess = { vids ->
                                    val covers = vids.filter { it.thumb.isNotBlank() }.map {
                                        it.copy(url = it.thumb, isImage = true, sourceLabel = "YouTube封面", meta = "封面高清图")
                                    }
                                    withContext(Dispatchers.Main) {
                                        if (lastSearchSig == sig) {
                                            statuses.add("YouTube封面 ${covers.size}张" to true)
                                            results = (results + covers).distinctBy { it.url }
                                        }
                                    }
                                },
                                onFailure = {
                                    withContext(Dispatchers.Main) {
                                        if (lastSearchSig == sig) statuses.add("YouTube 未连通" to false)
                                    }
                                }
                            )
                        })
                    }
                    jobs.forEach { it.join() }
                }
                // 汇总图片源状态：总计永远等于各平台来源之和，且与卡片「来源」标签一致
                results = results.distinctBy { it.url }
                val totalImgs = results.size
                val finalStatus = mutableListOf<Pair<String, Boolean>>()
                if (totalImgs > 0) {
                    finalStatus.add("总计 ${totalImgs}张" to true)
                    results.groupingBy { it.sourceLabel }.eachCount().forEach { (label, cnt) ->
                        finalStatus.add("${label} ${cnt}张" to true)
                    }
                } else {
                    finalStatus.add("未搜到图片（可换个关键词或检查网络）" to false)
                    notice = "没有搜到图片，换个关键词试试"
                }
                sourceStatus = finalStatus
                loading = false
            } else {
                // 视频模式：写死规则——B站综合排序(order=totalrank) + Bing全网视频(网页相关度排序) [+ YouTube(开代理时)]
                // 各源内部保持接口返回的综合排序，跨源固定按「B站 → Bing视频 → YouTube」轮询混排，URL 去重后最多保留前 50 条。
                val buckets = java.util.concurrent.ConcurrentHashMap<String, List<MediaSearchItem>>()
                val failedSrc = java.util.concurrent.CopyOnWriteArrayList<String>()
                val MAX_VIDEO_RESULTS = 50

                fun rebuildVideoOnMain() {
                    val dedup = mutableListOf<MediaSearchItem>()
                    val seenUrl = HashSet<String>()
                    val orderKeys = listOf("bili", "bing", "yt").filter { buckets.containsKey(it) }
                    val maxLen = orderKeys.maxOfOrNull { buckets[it]?.size ?: 0 } ?: 0
                    outer@ for (i in 0 until maxLen) {
                        for (k in orderKeys) {
                            val item = buckets[k]?.getOrNull(i) ?: continue
                            val urlKey = item.url.substringBefore('?').trimEnd('/')
                            if (seenUrl.add(urlKey)) {
                                dedup.add(item)
                                if (dedup.size >= MAX_VIDEO_RESULTS) break@outer
                            }
                        }
                    }
                    val out = dedup.take(MAX_VIDEO_RESULTS)
                    results = out
                    val chips = mutableListOf<Pair<String, Boolean>>()
                    if (out.isNotEmpty()) {
                        chips.add("总计 ${out.size}条" to true)
                        out.groupingBy { it.sourceLabel }.eachCount().forEach { (plat, cnt) ->
                            chips.add("${plat} ${cnt}条" to true)
                        }
                    }
                    failedSrc.forEach { f -> chips.add("$f 未返回" to false) }
                    sourceStatus = chips
                }

                coroutineScope {
                    val jobs = mutableListOf<kotlinx.coroutines.Job>()
                    fun launchVideoSource(key: String, failLabel: String, fetcher: suspend () -> List<MediaSearchItem>) {
                        jobs.add(launch(Dispatchers.IO) {
                            runCatching { fetcher() }.fold(
                                onSuccess = { list ->
                                    buckets[key] = list
                                    if (list.isEmpty()) {
                                        withContext(Dispatchers.Main) { failedSrc.remove(failLabel) }
                                    }
                                    withContext(Dispatchers.Main) {
                                        if (lastSearchSig == sig) rebuildVideoOnMain()
                                    }
                                },
                                onFailure = {
                                    withContext(Dispatchers.Main) {
                                        if (lastSearchSig == sig) {
                                            if (!failedSrc.contains(failLabel)) failedSrc.add(failLabel)
                                            rebuildVideoOnMain()
                                        }
                                    }
                                }
                            )
                        })
                    }

                    launchVideoSource("bili", "B站") { SearchClient.searchBili(q) }
                    launchVideoSource("bing", "Bing视频") { SearchClient.searchBingVideos(q, "") }
                    if (Pref.proxyEnabled) {
                        launchVideoSource("yt", "YouTube") { SearchClient.searchYoutube(q) }
                    }
                    jobs.forEach { it.join() }
                }

                withContext(Dispatchers.Main) {
                    if (lastSearchSig == sig) {
                        rebuildVideoOnMain()
                        if (results.isEmpty()) {
                            notice = "这次没有搜到视频，换个关键词试试"
                        }
                        loading = false
                    }
                }
            }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        CardBox {
            MintField(keyword, { keyword = it }, "输入关键词，搜索视频或图片")
            PrimaryButton(if (loading) "正在搜索…" else "搜索", enabled = !loading) { doSearch() }
            SegTabs(labels = listOf("视频", "图片"), selected = typeIdx) { idx ->
                if (typeIdx != idx) {
                    typeIdx = idx
                    pageIdx = 0
                    picked = emptySet()
                    results = emptyList()
                    sourceStatus = emptyList()
                    notice = ""
                    if (keyword.isNotBlank()) doSearch(keyword)
                }
            }

        }

        if (sourceStatus.isNotEmpty()) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(sourceStatus) { (label, ok) ->
                    Text(
                        label,
                        fontSize = 11.sp,
                        color = if (ok) MintDeep else Sub,
                        modifier = Modifier
                            .clip(RoundedCornerShape(percent = 50))
                            .background(if (ok) MintSoft else SurfaceSoft)
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }
        }

        if (notice.isNotBlank()) {
            Text(notice, fontSize = 12.sp, color = if (notice.startsWith("已")) MintDeep else ExpenseC, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        }

        // 结果展示（默认全网聚合，不过滤平台；每页 5 条翻页显示）
        val displayList = results.filter { if (typeIdx == 1) it.isImage else !it.isImage }
        val curPage = pageIdx.coerceIn(0, maxOf(1, (displayList.size + 4) / 5) - 1)
        val pageItems = displayList.drop(curPage * 5).take(5)

        if (typeIdx == 1 && displayList.isNotEmpty()) {
            CardBox(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("已选 ${picked.size}/${displayList.size} 张", fontSize = 13.sp, color = Ink, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    Text("选本页", fontSize = 12.sp, color = MintDeep, modifier = Modifier.clickable { picked = picked + pageItems.map { it.id }.toSet() }.padding(6.dp))
                    Text("清空", fontSize = 12.sp, color = Sub, modifier = Modifier.clickable { picked = emptySet() }.padding(6.dp))
                }
                PrimaryButton("下载所选图片 (${picked.size})", enabled = picked.isNotEmpty() && !loading) {
                    val chosen = displayList.filter { picked.contains(it.id) }
                    chosen.forEachIndexed { idx, item ->
                        val ext = SearchParsers.imageExtOf(item.url)
                        DownloadCenter.submit(
                            item.title,
                            "图片_${idx + 1}",
                            DownReq(item.url, item.headers, false, ext, SearchParsers.imageMimeOf(ext), "image")
                        )
                    }
                    notice = "已提交 ${chosen.size} 张图片下载任务，可在下方「下载任务」查看进度"
                }
            }

            val shown = pageItems
            shown.chunked(2).forEach { pair ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    pair.forEach { item ->
                        val on = picked.contains(item.id)
                        ImageGridCard(
                            item = item,
                            selected = on,
                            modifier = Modifier.weight(1f),
                            onToggle = { picked = if (on) picked - item.id else picked + item.id },
                            onSaveOne = {
                                val ext = SearchParsers.imageExtOf(item.url)
                                DownloadCenter.submit(
                                    item.title,
                                    item.title.take(24),
                                    DownReq(item.url, item.headers, false, ext, SearchParsers.imageMimeOf(ext), "image")
                                )
                                notice = "已提交这张原图下载（见下方下载任务）"
                            }
                        )
                    }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }
            PagerBar(page = curPage, totalCount = displayList.size) { pageIdx = it }
        } else if (typeIdx == 0 && displayList.isNotEmpty()) {
            pageItems.forEach { item ->
                CardBox(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                        RemoteThumb(item.thumb, Modifier.size(width = 112.dp, height = 68.dp), headers = item.headers, corner = 8, fallbackText = item.sourceLabel)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(item.title, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    "来源：${item.sourceLabel}",
                                    fontSize = 10.sp,
                                    color = MintDeep,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(5.dp))
                                        .background(MintSoft)
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                                if (item.meta.isNotBlank()) {
                                    Text(item.meta, fontSize = 10.sp, color = Sub, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                }
                            }
                            if (item.author.isNotBlank()) Text(item.author, fontSize = 11.sp, color = Sub, maxLines = 1)
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(
                            Modifier
                                .weight(1f)
                                .height(36.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(Mint)
                                .clickable { onPickVideo(item.url) },
                            contentAlignment = Alignment.Center
                        ) {
                            Text("解析视频", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                        }
                        Box(
                            Modifier
                                .width(96.dp)
                                .height(36.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(SurfaceSoft)
                                .clickable {
                                    if (item.thumb.isBlank()) {
                                        notice = "这条结果没有封面图"
                                    } else {
                                        DownloadCenter.submit(
                                            item.title,
                                            "${item.title.take(24)}-封面",
                                            DownReq(item.thumb, item.headers, false, "jpg", "image/jpeg", "image")
                                        )
                                        notice = "已提交封面下载（见下方下载任务）"
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text("存封面", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = MintDeep)
                        }
                    }
                }
            }
            PagerBar(page = curPage, totalCount = displayList.size) { pageIdx = it }
        }

        if (!loading && results.isEmpty()) {
            CardBox {
                if (history.isNotEmpty()) {
                    SectionHistory(
                        history = history,
                        onPick = { doSearch(it) },
                        onClear = { history = emptyList(); Pref.searchHistory = "" }
                    )
                }
            }
        }

    }
}

@Composable
private fun ImageGridCard(
    item: MediaSearchItem,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onToggle: () -> Unit,
    onSaveOne: () -> Unit
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(12.dp))
                .border(if (selected) 2.5.dp else 1.dp, if (selected) Mint else Color(0xFFE5E5EA), RoundedCornerShape(12.dp))
                .clickable { onToggle() }
        ) {
            RemoteThumb(item.thumb.ifBlank { item.url }, Modifier.fillMaxSize(), headers = item.headers, corner = 10, fallbackText = "图片")
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(if (selected) Mint else Color(0x99FFFFFF)),
                contentAlignment = Alignment.Center
            ) {
                if (selected) Text("✓", fontSize = 12.sp, color = Color.White, fontWeight = FontWeight.Bold)
            }
            Box(
                Modifier
                    .align(Alignment.BottomEnd)
                    .padding(6.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0x99000000))
                    .clickable { onSaveOne() }
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Text("单存", fontSize = 10.sp, color = Color.White)
            }
        }
        Text(
            "来源：" + item.sourceLabel,
            fontSize = 10.sp,
            color = MintDeep
        )
        Text(item.title, fontSize = 11.sp, color = Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun GhostSearchButton(text: String, onClick: () -> Unit) {
    Box(
        Modifier
            .fillMaxWidth()
            .height(36.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(MintSoft)
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(text, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = MintDeep)
    }
}

@Composable
private fun SectionHistory(
    history: List<String>,
    onPick: (String) -> Unit,
    onClear: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("搜索历史", fontSize = 12.sp, color = Sub, modifier = Modifier.weight(1f))
            Text("清空", fontSize = 12.sp, color = MintDeep, modifier = Modifier.clickable { onClear() }.padding(4.dp))
        }
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(history) { h ->
                Text(
                    h,
                    fontSize = 12.sp,
                    color = Ink,
                    modifier = Modifier
                        .clip(RoundedCornerShape(percent = 50))
                        .background(SurfaceSoft)
                        .clickable { onPick(h) }
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
        }
    }
}

internal fun loadHistory(raw: String): List<String> =
    raw.split("\n").map { it.trim() }.filter { it.isNotBlank() }.distinct().take(8)
