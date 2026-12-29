package com.mintbox.app.ui.download

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.mintbox.app.download.AnnaSiteStatusException
import com.mintbox.app.download.BookClient
import com.mintbox.app.download.BookItem
import com.mintbox.app.download.BookSourceStore
import com.mintbox.app.download.DownloadCenter
import com.mintbox.app.download.LegadoSource
import com.mintbox.app.download.NovelClient
import com.mintbox.app.download.NovelToc
import com.mintbox.app.download.Pref
import com.mintbox.app.download.SourceEntry
import com.mintbox.app.download.buildNovelToFile
import com.mintbox.app.ui.kit.CardBox
import com.mintbox.app.ui.kit.EmptyBox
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
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import java.io.File

private data class BookErrCard(
    val title: String,
    val message: String,
    val kind: String, // "zlib", "anna", "legado"
    val entryKey: String = ""
)

@Composable
fun BookDownloadTab(
    onOpenSourceList: () -> Unit,
    onOpenSourceEdit: (String) -> Unit
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()

    val rev = BookSourceStore.revision
    val allSources = remember(rev) { BookSourceStore.all() }
    val enabledSources = remember(rev) { BookSourceStore.enabled() }

    var srcIdx by remember { mutableStateOf(0) }            // 0 全部书源 1..N 对应 enabledSources
    var fmtIdx by remember { mutableStateOf(0) }            // 0 全部 1 EPUB 2 PDF 3 MOBI（对电子书源生效）
    val fmtExts = listOf("", "epub", "pdf", "mobi")

    var keyword by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var books by remember { mutableStateOf<List<BookItem>>(emptyList()) }
    var pageIdx by remember { mutableStateOf(0) }
    var errCards by remember { mutableStateOf<List<BookErrCard>>(emptyList()) }
    var summary by remember { mutableStateOf("") }
    var notice by remember { mutableStateOf("") }
    var noticeOk by remember { mutableStateOf(true) }
    var history by remember { mutableStateOf(loadHistory(Pref.bookHistory)) }
    var searchToken by remember { mutableStateOf(0) }

    val safeSrcIdx = if (srcIdx in 0..enabledSources.size) srcIdx else 0
    val selectedEntry: SourceEntry? = if (safeSrcIdx > 0) enabledSources[safeSrcIdx - 1] else null

    // 小说下载弹窗
    var novelTarget by remember { mutableStateOf<Pair<BookItem, LegadoSource>?>(null) }
    NovelDownloadDialog(
        target = novelTarget,
        onDismiss = { novelTarget = null },
        onSubmitted = { msg ->
            notice = msg
            noticeOk = true
        }
    )

    // 需要登录提示弹窗
    var loginPromptBook by remember { mutableStateOf<BookItem?>(null) }
    loginPromptBook?.let { b ->
        AlertDialog(
            onDismissRequest = { loginPromptBook = null },
            containerColor = Color.White,
            shape = RoundedCornerShape(20.dp),
            title = { Text("Z-Library 下载需登录", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Ink) },
            text = { Text("Z-Library 官方接口允许匿名检索，但下载电子书文件需要登录账号。在书源列表中点击 Z-Library 右侧「修改」即可登录。你也可以用浏览器打开这本书的官方页面登录下载。", fontSize = 13.sp, color = Sub, lineHeight = 19.sp) },
            confirmButton = {
                TextButton(onClick = {
                    loginPromptBook = null
                    val zKey = allSources.firstOrNull { it.kind == "zlib" }?.key ?: "builtin:zlib"
                    onOpenSourceEdit(zKey)
                }) { Text("去登录", color = MintDeep) }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = {
                        openInBrowser(ctx, b.detailUrl)
                        loginPromptBook = null
                    }) { Text("浏览器打开", color = MintDeep) }
                    TextButton(onClick = { loginPromptBook = null }) { Text("取消", color = Sub) }
                }
            }
        )
    }

    // 安娜的档案下载方案弹窗
    var annaPlanDialog by remember { mutableStateOf<Pair<BookItem, com.mintbox.app.download.AnnaDownloadPlan>?>(null) }
    var preparingAnna by remember { mutableStateOf(false) }
    annaPlanDialog?.let { (b, plan) ->
        AlertDialog(
            onDismissRequest = { annaPlanDialog = null },
            containerColor = Color.White,
            shape = RoundedCornerShape(20.dp),
            title = { Text("下载《${b.title.take(18)}》", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Ink, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        if (plan.directUrls.isNotEmpty()) "已在这本书的详情页找到可直连的文件地址，可尝试直接下载；若失败，推荐用浏览器打开官方慢速下载页完成验证后下载。"
                        else "安娜的档案网页下载需要在官方慢速下载页完成倒计时或人机验证。推荐用浏览器打开下载页，或用下方慢速下载链接。",
                        fontSize = 13.sp,
                        color = Sub,
                        lineHeight = 19.sp
                    )
                    if (plan.directUrls.isNotEmpty()) {
                        PrimaryButton("直接下载电子书文件") {
                            val target = plan.directUrls.first()
                            annaPlanDialog = null
                            DownloadCenter.submitDoc(b.title, "${b.title}.${b.ext}", b.ext) { onP ->
                                BookClient.downloadFromDirectUrl(ctx, target, b.ext, mapOf("Referer" to b.detailUrl), onP)
                            }
                            notice = "已提交安娜的档案直链下载，见下方「下载任务」"
                            noticeOk = true
                        }
                    }
                    PrimaryButton("浏览器打开下载页") {
                        openInBrowser(ctx, plan.pageUrls.firstOrNull() ?: b.detailUrl)
                        annaPlanDialog = null
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { annaPlanDialog = null }) { Text("取消", color = Sub) }
            }
        )
    }

    fun runSearch(qRaw: String = keyword, onlyEntry: SourceEntry? = selectedEntry) {
        pageIdx = 0
        val q = qRaw.trim()
        if (q.isBlank()) {
            notice = "先输入书名、作者或关键词"
            noticeOk = false
            return
        }
        val targets: List<SourceEntry> = if (onlyEntry != null) listOf(onlyEntry) else enabledSources
        if (targets.isEmpty()) {
            notice = "当前没有启用的书源，请先到「书源列表」启用或添加书源"
            noticeOk = false
            return
        }

        keyword = q
        val tok = searchToken + 1
        searchToken = tok
        loading = true
        books = emptyList()
        errCards = emptyList()
        summary = ""
        notice = ""

        val hist = (listOf(q) + history.filter { it != q }).take(8)
        history = hist
        Pref.bookHistory = hist.joinToString("\n")
        val extFilter = fmtExts[fmtIdx]

        scope.launch {
            coroutineScope {
                val deferred = targets.map { entry ->
                    async(Dispatchers.IO) {
                        val found = mutableListOf<BookItem>()
                        var err: BookErrCard? = null
                        try {
                            when (entry.kind) {
                                "zlib" -> {
                                    val out = BookClient.zlibSearch(q, extFilter)
                                    found.addAll(out.books)
                                }
                                "anna" -> {
                                    val (list, _) = BookClient.annasSearch(q, extFilter)
                                    found.addAll(list)
                                }
                                else -> {
                                    entry.legado?.let { lg -> found.addAll(NovelClient.search(lg, q)) }
                                }
                            }
                        } catch (e: AnnaSiteStatusException) {
                            err = BookErrCard("安娜的档案提示", e.message ?: "安娜的档案暂不可用", "anna", entry.key)
                        } catch (e: Exception) {
                            val msg = e.message ?: "搜索失败"
                            val label = if (entry.kind == "zlib") "Z-Library" else if (entry.kind == "anna") "安娜的档案" else entry.name
                            val hint = if (entry.kind == "zlib" && (msg.contains("超时") || msg.contains("Failed to connect") || msg.contains("timeout"))) {
                                "（Z-Library 境外站点若无法直连，可在「视频」页开启网络代理后重试）"
                            } else ""
                            err = BookErrCard(label, msg + hint, entry.kind, entry.key)
                        }
                        Triple(entry, found.toList(), err)
                    }
                }
                deferred.awaitAll().forEach { (entry, list, err) ->
                    if (searchToken == tok) {
                        if (err != null) {
                            errCards = (errCards.filterNot { it.entryKey == entry.key } + err)
                        } else {
                            books = (books + list).distinctBy { it.source + it.detailUrl.ifBlank { it.id } }
                        }
                    }
                }
            }
            if (searchToken == tok) {
                loading = false
                summary = "检索完成：当前显示 ${books.size} 条结果（书源筛选：${onlyEntry?.name ?: "全部启用书源"}）"
            }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        CardBox {
            // iOS 风格书源列表入口行
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(SurfaceSoft)
                    .clickable { onOpenSourceList() }
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text("书源列表", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Ink)
                    Text(
                        "共 ${allSources.size} 个书源 · 启用 ${enabledSources.size} 个",
                        fontSize = 11.sp,
                        color = Sub
                    )
                }
                Text("›", fontSize = 20.sp, color = Sub)
            }

            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (Pref.zlibUkey.isNotBlank()) "Z-Lib 已登录" else "Z-Lib 未登录",
                    fontSize = 10.sp,
                    color = if (Pref.zlibUkey.isNotBlank()) MintDeep else Sub,
                    modifier = Modifier
                        .clip(RoundedCornerShape(5.dp))
                        .background(if (Pref.zlibUkey.isNotBlank()) MintSoft else SurfaceSoft)
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                )
                Spacer(Modifier.width(8.dp))
            }

            val filterLabels = listOf("全部书源") + enabledSources.map { it.name }
            PillRow(
                items = filterLabels,
                selected = safeSrcIdx,
                onSelect = { idx ->
                    if (srcIdx != idx) {
                        srcIdx = idx
                        pageIdx = 0
                        books = emptyList()
                        errCards = emptyList()
                        summary = ""
                        notice = ""
                        if (keyword.isNotBlank()) {
                            val only = if (idx > 0) enabledSources.getOrNull(idx - 1) else null
                            runSearch(keyword, only)
                        }
                    }
                }
            )

            MintField(keyword, { keyword = it }, "输入书名、作者或关键词")
            PrimaryButton(if (loading) "图书检索中…" else "搜索图书", enabled = !loading) { runSearch() }

            PillRow(items = listOf("全部格式", "EPUB", "PDF", "MOBI"), selected = fmtIdx) { idx ->
                if (fmtIdx != idx) {
                    fmtIdx = idx
                    pageIdx = 0
                    if (keyword.isNotBlank()) runSearch(keyword)
                }
            }
        }

        // 各书源异常状态卡（仅在失败/警告时展示，避免列表杂乱）
        errCards.forEach { ec ->
            val browserUrl = if (ec.kind == "anna") Pref.annasMirror else ""
            SourceStatusCard(
                title = ec.title,
                message = ec.message,
                ok = false,
                actions = when (ec.kind) {
                    "anna" -> listOf(
                        "修改镜像" to { onOpenSourceEdit(ec.entryKey.ifBlank { "builtin:anna" }) },
                        "改用 Z-Library" to {
                            val zIdx = enabledSources.indexOfFirst { it.kind == "zlib" }
                            srcIdx = if (zIdx >= 0) zIdx + 1 else 0
                            val only = enabledSources.getOrNull(zIdx)
                            if (keyword.isNotBlank()) runSearch(keyword, only) else errCards = emptyList()
                        },
                        "浏览器打开" to { openInBrowser(ctx, browserUrl.ifBlank { Pref.annasMirror }) }
                    )
                    "zlib" -> listOf(
                        "重试" to { runSearch(keyword) },
                        "修改书源" to { onOpenSourceEdit(ec.entryKey.ifBlank { "builtin:zlib" }) }
                    )
                    else -> listOf(
                        "重试" to { runSearch(keyword) },
                        "修改规则" to { onOpenSourceEdit(ec.entryKey) }
                    )
                }
            )
        }

        if (notice.isNotBlank()) {
            Text(
                notice,
                fontSize = 12.sp,
                color = if (noticeOk || notice.startsWith("已")) MintDeep else ExpenseC,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }


        val curBookPage = pageIdx.coerceIn(0, maxOf(1, (books.size + 4) / 5) - 1)
        books.drop(curBookPage * 5).take(5).forEach { b ->
            BookCard(
                book = b,
                onDownload = {
                    when (b.source) {
                        "zlib" -> {
                            if (Pref.zlibUkey.isBlank()) {
                                loginPromptBook = b
                            } else {
                                DownloadCenter.submitDoc(b.title, "${b.title}-${b.author}", b.ext.ifBlank { "epub" }) { onP ->
                                    BookClient.downloadZlibBook(ctx, b, onP)
                                }
                                notice = "已加入下载任务（见下方「下载任务」查看进度与保存位置）"
                                noticeOk = true
                            }
                        }
                        "legado" -> {
                            val ls = BookSourceStore.all().firstOrNull { it.key == b.sourceKey }?.legado
                            if (ls == null) {
                                notice = "该书源已被移除或修改，请到书源列表确认书源仍在列表中"
                                noticeOk = false
                            } else {
                                novelTarget = b to ls
                            }
                        }
                        else -> {
                            if (!preparingAnna) {
                                preparingAnna = true
                                scope.launch {
                                    try {
                                        val plan = BookClient.annasPrepareDownload(b)
                                        annaPlanDialog = b to plan
                                    } catch (e: Exception) {
                                        notice = e.message ?: "打开安娜的档案详情失败，可点「网页」在浏览器尝试"
                                        noticeOk = false
                                    } finally {
                                        preparingAnna = false
                                    }
                                }
                            }
                        }
                    }
                },
                onOpenWeb = {
                    val url = when {
                        b.source == "zlib" && b.dlPath.isNotBlank() -> {
                            val base = runCatching {
                                val u = java.net.URI(b.detailUrl)
                                "${u.scheme}://${u.host}"
                            }.getOrDefault(Pref.zlibDomain)
                            if (b.dlPath.startsWith("http")) b.dlPath else base + b.dlPath
                        }
                        b.detailUrl.isNotBlank() -> b.detailUrl
                        else -> b.id
                    }
                    openInBrowser(ctx, url)
                }
            )
        }
        if (books.isNotEmpty()) {
            PagerBar(page = curBookPage, totalCount = books.size) { pageIdx = it }
        }

        if (!loading && books.isEmpty()) {
            if (summary.isNotBlank()) {
                EmptyBox("未找到结果，换个关键词或书源试试", "🔍")
            }
            if (history.isNotEmpty()) {
                CardBox {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("搜索历史", fontSize = 12.sp, color = Sub, modifier = Modifier.weight(1f))
                        Text("清空", fontSize = 12.sp, color = MintDeep, modifier = Modifier.clickable { history = emptyList(); Pref.bookHistory = "" }.padding(4.dp))
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        history.chunked(3).forEach { rowItems ->
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                rowItems.forEach { h ->
                                    Text(
                                        h,
                                        fontSize = 12.sp,
                                        color = Ink,
                                        maxLines = 1,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(percent = 50))
                                            .background(SurfaceSoft)
                                            .clickable { runSearch(h) }
                                            .padding(horizontal = 12.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                com.mintbox.app.ui.kit.EmptyBox("输入关键词，搜索图书与小说", "📚")
            }
        }
    }
}

/**
 * 小说下载配置弹窗：先拉取目录，再选格式（EPUB / TXT）与章节范围，确认后提交后台任务。
 */
@Composable
private fun NovelDownloadDialog(
    target: Pair<BookItem, LegadoSource>?,
    onDismiss: () -> Unit,
    onSubmitted: (String) -> Unit
) {
    if (target == null) return
    val (book, source) = target
    val ctx = LocalContext.current
    var toc by remember(book.detailUrl) { mutableStateOf<NovelToc?>(null) }
    var err by remember(book.detailUrl) { mutableStateOf("") }
    var loading by remember(book.detailUrl) { mutableStateOf(true) }
    var fmtIdx by remember(book.detailUrl) { mutableStateOf(0) } // 0 EPUB 1 TXT
    var rangeIdx by remember(book.detailUrl) { mutableStateOf(0) } // 0 全文（默认） 1 前10章 2 前50章 3 前100章
    val rangeLimits = listOf(0, 10, 50, 100)
    var reloadTick by remember(book.detailUrl) { mutableStateOf(0) }

    androidx.compose.runtime.LaunchedEffect(book.detailUrl, reloadTick) {
        loading = true
        err = ""
        try {
            toc = NovelClient.fetchBookDetail(source, book)
        } catch (e: Exception) {
            err = e.message ?: "获取目录失败"
        }
        loading = false
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color.White,
        shape = RoundedCornerShape(22.dp),
        title = {
            Text(
                "下载《${toc?.title?.take(20) ?: book.title.take(20)}》",
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                color = Ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("书源：${source.bookSourceName}", fontSize = 12.sp, color = Sub)
                when {
                    loading -> Text("正在获取小说目录…", fontSize = 13.sp, color = MintDeep)
                    err.isNotBlank() -> {
                        Text("获取目录失败：$err", fontSize = 12.sp, color = ExpenseC, lineHeight = 18.sp)
                        PrimaryButton("重新获取目录") { reloadTick++ }
                    }
                    toc != null -> {
                        val t = toc!!
                        Text("作者：${t.author.ifBlank { "佚名" }} · 共 ${t.chapters.size} 章", fontSize = 12.sp, color = Ink)
                        Text("文件格式", fontSize = 12.sp, color = Sub)
                        SegTabs(listOf("EPUB（带目录）", "TXT 文本"), selected = fmtIdx) { fmtIdx = it }
                        Text("下载范围", fontSize = 12.sp, color = Sub)
                        val rangeLabels = listOf(
                            "全文（${t.chapters.size} 章）",
                            "前 10 章",
                            "前 50 章",
                            "前 100 章"
                        )
                        PillRow(items = rangeLabels, selected = rangeIdx) { rangeIdx = it }
                    }
                }
            }
        },
        confirmButton = {
            if (!loading && toc != null) {
                TextButton(onClick = {
                    val t = toc ?: return@TextButton
                    val limit = rangeLimits.getOrElse(rangeIdx) { 0 }
                    val actualCount = if (limit <= 0) t.chapters.size else minOf(limit, t.chapters.size)
                    val isEpub = fmtIdx == 0
                    val ext = if (isEpub) "epub" else "txt"
                    val bookTitle = t.title.ifBlank { book.title }
                    val rangeTag = if (limit <= 0) "全文${actualCount}章" else "前${actualCount}章"
                    DownloadCenter.submitDoc(bookTitle, "${bookTitle}_${rangeTag}", ext) { onP ->
                        val tmp = File(ctx.cacheDir, "novel_${System.currentTimeMillis()}.$ext")
                        buildNovelToFile(
                            source = source,
                            title = bookTitle,
                            author = t.author.ifBlank { book.author },
                            toc = t.chapters,
                            limit = actualCount,
                            formatEpub = isEpub,
                            outFile = tmp,
                            onProgress = onP
                        )
                    }
                    onSubmitted(if (limit <= 0) "已加入下载任务：《$bookTitle》全文（共 $actualCount 章，${ext.uppercase()}）" else "已加入下载任务：《$bookTitle》前 $actualCount 章（${ext.uppercase()}）")
                    onDismiss()
                }) { Text(if (rangeLimits.getOrElse(rangeIdx) { 0 } <= 0) "下载全文" else "下载前 ${minOf(rangeLimits.getOrElse(rangeIdx) { 10 }, (toc?.chapters?.size ?: 10))} 章", color = MintDeep, fontWeight = FontWeight.SemiBold) }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("关闭", color = Sub) }
        }
    )
}

@Composable
private fun SourceStatusCard(
    title: String,
    message: String,
    ok: Boolean,
    actions: List<Pair<String, () -> Unit>>
) {
    CardBox(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(8.dp)
                    .clip(RoundedCornerShape(50))
                    .background(if (ok) Mint else Color(0xFFE69A3A))
            )
            Spacer(Modifier.width(8.dp))
            Text(title, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Ink, modifier = Modifier.weight(1f))
        }
        Text(message, fontSize = 12.sp, color = Sub, lineHeight = 18.sp)
        if (actions.isNotEmpty()) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                actions.take(3).forEach { (label, action) ->
                    val highlight = label.contains("改用")
                    Box(
                        Modifier
                            .weight(1f)
                            .height(34.dp)
                            .clip(RoundedCornerShape(9.dp))
                            .background(if (highlight) Mint else MintSoft)
                            .clickable { action() },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(label, fontSize = 11.sp, color = if (highlight) Color.White else MintDeep, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

@Composable
private fun BookCard(
    book: BookItem,
    onDownload: () -> Unit,
    onOpenWeb: () -> Unit
) {
    CardBox(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
            RemoteThumb(book.cover, Modifier.size(width = 54.dp, height = 74.dp), corner = 6, fallbackText = if (book.source == "legado") "小说" else book.ext.uppercase().take(4))
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(book.title, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (book.author.isNotBlank()) Text(book.author, fontSize = 12.sp, color = Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val metaLine = if (book.source == "legado") {
                    listOf("小说可生成 EPUB/TXT", book.description.take(22)).filter { it.isNotBlank() }.joinToString(" · ")
                } else listOf(book.year, book.language, book.publisher).filter { it.isNotBlank() }.joinToString(" · ")
                if (metaLine.isNotBlank()) Text(metaLine, fontSize = 11.sp, color = Sub, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                book.sourceLabel,
                fontSize = 10.sp,
                color = MintDeep,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .clip(RoundedCornerShape(5.dp))
                    .background(MintSoft)
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            )
            Text(
                if (book.source == "legado") "EPUB/TXT" else book.ext.uppercase(),
                fontSize = 10.sp,
                color = Ink,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .clip(RoundedCornerShape(5.dp))
                    .background(SurfaceSoft)
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            )
            if (book.sizeText.isNotBlank()) Text(book.sizeText, fontSize = 11.sp, color = Sub)
            if (book.pages.isNotBlank()) Text("· ${book.pages}页", fontSize = 11.sp, color = Sub)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(
                Modifier
                    .weight(1f)
                    .height(38.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Mint)
                    .clickable { onDownload() },
                contentAlignment = Alignment.Center
            ) { Text("下载", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Color.White) }
            Box(
                Modifier
                    .width(96.dp)
                    .height(38.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(SurfaceSoft)
                    .clickable { onOpenWeb() },
                contentAlignment = Alignment.Center
            ) { Text("网页", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Ink) }
        }
    }
}
