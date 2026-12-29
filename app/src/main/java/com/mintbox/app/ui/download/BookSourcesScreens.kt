package com.mintbox.app.ui.download

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mintbox.app.download.BookClient
import com.mintbox.app.download.BookSourceStore
import com.mintbox.app.download.LegadoSource
import com.mintbox.app.download.NovelClient
import com.mintbox.app.download.Pref
import com.mintbox.app.download.SourceEntry
import com.mintbox.app.ui.kit.CardBox
import com.mintbox.app.ui.kit.GhostButton
import com.mintbox.app.ui.kit.HairLine
import com.mintbox.app.ui.kit.MintField
import com.mintbox.app.ui.kit.PrimaryButton
import com.mintbox.app.ui.kit.SegTabs
import com.mintbox.app.ui.kit.TopBar
import com.mintbox.app.ui.theme.ExpenseC
import com.mintbox.app.ui.theme.Ink
import com.mintbox.app.ui.theme.Mint
import com.mintbox.app.ui.theme.MintDeep
import com.mintbox.app.ui.theme.MintSoft
import com.mintbox.app.ui.theme.Sub
import com.mintbox.app.ui.theme.SurfaceSoft
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Request

/**
 * 书源列表页：左侧书源名，右侧「删除」「修改」，右上角「添加」，底部「恢复默认书源」。
 * 参考 GitHub「阅读」（Legado）书源管理。
 */
@Composable
fun BookSourceListScreen(
    onBack: () -> Unit,
    onAdd: () -> Unit,
    onEdit: (SourceEntry) -> Unit
) {
    BackHandler { onBack() }
    val ctx = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val rev = BookSourceStore.revision
    val sources = remember(rev) { BookSourceStore.all() }

    var pendingDelete by remember { mutableStateOf<SourceEntry?>(null) }
    var showResetConfirm by remember { mutableStateOf(false) }
    var tip by remember { mutableStateOf("") }

    pendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            containerColor = androidx.compose.ui.graphics.Color.White,
            shape = RoundedCornerShape(20.dp),
            title = { Text("删除书源", fontSize = 17.sp, fontWeight = FontWeight.SemiBold) },
            text = {
                Text(
                    "确定删除书源「${target.name}」吗？" +
                        if (target.builtin) "\n内置书源删除后，可通过列表底部「恢复默认书源」找回。" else "",
                    fontSize = 14.sp,
                    color = Sub
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    BookSourceStore.delete(target.key)
                    tip = "已删除书源「${target.name}」"
                    pendingDelete = null
                }) { Text("删除", color = ExpenseC) }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) { Text("取消", color = Sub) }
            }
        )
    }

    if (showResetConfirm) {
        AlertDialog(
            onDismissRequest = { showResetConfirm = false },
            containerColor = androidx.compose.ui.graphics.Color.White,
            shape = RoundedCornerShape(20.dp),
            title = { Text("恢复默认书源", fontSize = 17.sp, fontWeight = FontWeight.SemiBold) },
            text = { Text("将恢复内置的 5 个书源（Z-Library、安娜的档案、笔趣阁小说、全本小说网、玄幻阁），你自己添加的书源会被移除（Z-Library 账号和已设镜像保留）。是否继续？", fontSize = 14.sp, color = Sub) },
            confirmButton = {
                TextButton(onClick = {
                    BookSourceStore.resetDefaults()
                    tip = "已恢复默认 5 个书源"
                    showResetConfirm = false
                }) { Text("恢复", color = MintDeep) }
            },
            dismissButton = {
                TextButton(onClick = { showResetConfirm = false }) { Text("取消", color = Sub) }
            }
        )
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        TopBar(
            title = "书源列表",
            onBack = onBack,
            actions = {
                Box(
                    Modifier
                        .clip(RoundedCornerShape(9.dp))
                        .background(MintSoft)
                        .clickable { onAdd() }
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("添加", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = MintDeep)
                }
            }
        )
        Text(
            "启用 ${sources.count { it.enabled }} / 共 ${sources.size} 个书源",
            fontSize = 11.sp,
            color = Sub,
            lineHeight = 16.sp
        )

        CardBox(verticalArrangement = Arrangement.spacedBy(0.dp)) {
            sources.forEachIndexed { index, e ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(e.name, fontSize = 16.sp, fontWeight = FontWeight.Medium, color = Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            (if (e.enabled) "" else "已停用 · ") + e.kindLabel + " · " +
                                e.url.removePrefix("https://").removePrefix("http://").take(24),
                            fontSize = 11.sp,
                            color = if (e.enabled) Sub else androidx.compose.ui.graphics.Color(0xFFE69A3A),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(Modifier.width(6.dp))
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(androidx.compose.ui.graphics.Color(0xFFFFF0F0))
                            .clickable { pendingDelete = e }
                            .padding(horizontal = 9.dp, vertical = 6.dp),
                        contentAlignment = Alignment.Center
                    ) { Text("删除", fontSize = 12.sp, color = ExpenseC, fontWeight = FontWeight.Medium) }
                    Spacer(Modifier.width(6.dp))
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(MintSoft)
                            .clickable { onEdit(e) }
                            .padding(horizontal = 9.dp, vertical = 6.dp),
                        contentAlignment = Alignment.Center
                    ) { Text("修改", fontSize = 12.sp, color = MintDeep, fontWeight = FontWeight.Medium) }
                }
                if (index < sources.lastIndex) HairLine()
            }
            if (sources.isEmpty()) {
                Text("书源列表为空，点击右上角「添加」或下方「恢复默认书源」。", fontSize = 12.sp, color = Sub, modifier = Modifier.padding(vertical = 14.dp))
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            GhostButton("复制书源 JSON", modifier = Modifier.weight(1f)) {
                val js = BookSourceStore.exportLegadoJson()
                clipboard.setText(AnnotatedString(js))
                tip = "已复制 ${BookSourceStore.all().count { it.legado != null }} 个小说书源的 Legado JSON 到剪贴板"
            }
            GhostButton("恢复默认书源", modifier = Modifier.weight(1f)) { showResetConfirm = true }
        }
        if (tip.isNotBlank()) {
            Text(tip, fontSize = 12.sp, color = MintDeep, modifier = Modifier.fillMaxWidth(), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        }
    }
}


@Composable
private fun FieldLabel(text: String) {
    Text(text, fontSize = 12.sp, color = Sub, fontWeight = FontWeight.Medium)
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, fontSize = 14.sp, color = Ink, modifier = Modifier.weight(1f))
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(checkedTrackColor = Mint)
        )
    }
}

/**
 * 添加书源：手动填写规则 / 粘贴 Legado JSON / 从 URL 拉取 Legado 书源 JSON。
 */
@Composable
fun BookSourceAddScreen(onBack: () -> Unit) {
    BackHandler { onBack() }
    val scope = rememberCoroutineScope()
    var tab by remember { mutableStateOf(0) }
    var msg by remember { mutableStateOf("") }
    var okMsg by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }

    var urlInput by remember { mutableStateOf("") }
    var jsonInput by remember { mutableStateOf("") }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        TopBar("添加书源", onBack = onBack)
        SegTabs(listOf("手动填写", "JSON 导入", "URL 导入"), selected = tab) { tab = it }

        if (tab == 2) {
            CardBox {
                FieldLabel("书源 JSON 文件地址（支持单个对象或数组）")
                MintField(urlInput, { urlInput = it }, "https://example.com/bookSources.json")
                PrimaryButton(if (busy) "正在获取并导入…" else "获取并导入") {
                    val u = urlInput.trim()
                    if (!u.startsWith("http")) {
                        msg = "请输入以 http:// 或 https:// 开头的地址"
                        okMsg = false
                        return@PrimaryButton
                    }
                    busy = true
                    msg = ""
                    scope.launch {
                        val r = runCatching {
                            withContext(Dispatchers.IO) {
                                val req = Request.Builder().url(u).header("User-Agent", "Mozilla/5.0").build()
                                com.mintbox.app.download.Net.client.newCall(req).execute().use { resp ->
                                    if (!resp.isSuccessful) throw IllegalStateException("HTTP ${resp.code}")
                                    val bytes = resp.body?.bytes() ?: throw IllegalStateException("返回为空")
                                    NovelClient.decodeHtml(bytes, resp.header("Content-Type"), "utf-8")
                                }
                            }
                        }
                        busy = false
                        r.fold(
                            onSuccess = { text ->
                                val (cands, err) = LegadoSource.parseCandidates(text)
                                if (err != null) {
                                    msg = err
                                    okMsg = false
                                } else {
                                    val st = BookSourceStore.importLegado(cands)
                                    msg = "导入完成：新增 ${st.added} 个、更新 ${st.updated} 个、跳过缺规则源 ${st.skipped} 个"
                                    okMsg = st.added + st.updated > 0
                                }
                            },
                            onFailure = {
                                msg = "获取失败：${it.message?.take(80) ?: "网络错误"}（境外链接可能需先在「我的 → 网络代理」开启代理）"
                                okMsg = false
                            }
                        )
                    }
                }
            }
        }

        if (tab == 1) {
            CardBox {
                FieldLabel("粘贴「阅读」（Legado）导出的书源 JSON")
                MintField(
                    jsonInput,
                    { jsonInput = it },
                    "[{\"bookSourceName\":\"书源名\",\"bookSourceUrl\":\"https://…\", …}]",
                    singleLine = false,
                    maxLines = 8
                )
                PrimaryButton(if (busy) "正在解析…" else "导入书源") {
                    val (cands, err) = LegadoSource.parseCandidates(jsonInput)
                    if (err != null) {
                        msg = err
                        okMsg = false
                    } else {
                        val st = BookSourceStore.importLegado(cands)
                        msg = if (st.added + st.updated == 0) {
                            "未导入任何书源：${st.skipped} 个条目缺少搜索/目录/正文等核心 CSS 规则"
                        } else {
                            "成功导入：新增 ${st.added} 个、更新 ${st.updated} 个" + if (st.skipped > 0) "，跳过缺核心规则 ${st.skipped} 个" else ""
                        }
                        okMsg = st.added + st.updated > 0
                    }
                }
            }
        }

        if (tab == 0) {
            LegadoRuleEditor(
                initial = null,
                saveLabel = "添加书源",
                onTestDone = { ok, m -> msg = m; okMsg = ok },
                onSaved = { m -> msg = m; okMsg = true }
            )
        }

        if (msg.isNotBlank()) {
            Text(msg, fontSize = 12.sp, color = if (okMsg) MintDeep else ExpenseC, modifier = Modifier.fillMaxWidth())
        }
        if (okMsg) {
            GhostButton("返回书源列表") { onBack() }
        }
    }
}

/**
 * 修改书源：按类型分别编辑（Z-Library 镜像与账号 / 安娜镜像 / Legado 小说规则）。
 */
@Composable
fun BookSourceEditScreen(entryKey: String, onBack: () -> Unit) {
    BackHandler { onBack() }
    val rev = BookSourceStore.revision
    val entry = remember(rev, entryKey) { BookSourceStore.find(entryKey) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        TopBar(title = entry?.let { "修改 · ${it.name}" } ?: "修改书源", onBack = onBack)
        when {
            entry == null -> {
                CardBox {
                    Text("该书源已被删除。", fontSize = 13.sp, color = Sub)
                    PrimaryButton("返回书源列表") { onBack() }
                }
            }
            entry.kind == "zlib" -> ZlibSourceEdit(entry, onSaved = onBack)
            entry.kind == "anna" -> AnnaSourceEdit(entry, onSaved = onBack)
            else -> {
                var msg by remember { mutableStateOf("") }
                var okMsg by remember { mutableStateOf(false) }
                LegadoRuleEditor(
                    initial = entry.legado,
                    sourceEnabled = entry.enabled,
                    saveLabel = "保存修改",
                    onTestDone = { ok, m -> msg = m; okMsg = ok },
                    onSaved = { m ->
                        okMsg = true
                        msg = m
                    },
                    onFinish = onBack
                )
                if (msg.isNotBlank()) {
                    Text(msg, fontSize = 12.sp, color = if (okMsg) MintDeep else ExpenseC, modifier = Modifier.fillMaxWidth())
                }
            }
        }
    }
}

@Composable
private fun AnnaSourceEdit(entry: SourceEntry, onSaved: () -> Unit) {
    var enabled by remember { mutableStateOf(entry.enabled) }
    var mirror by remember { mutableStateOf(Pref.annasMirror) }
    var msg by remember { mutableStateOf("") }
    CardBox {
        ToggleRow("启用此书源", enabled) { enabled = it }
        HairLine()
        FieldLabel("安娜的档案镜像地址")
        MintField(mirror, { mirror = it }, "https://annas-archive.gd")
        PrimaryButton("保存修改") {
            BookSourceStore.saveAnna(enabled, mirror)
            onSaved()
        }
    }
}

@Composable
private fun ZlibSourceEdit(entry: SourceEntry, onSaved: () -> Unit) {
    val scope = rememberCoroutineScope()
    var enabled by remember { mutableStateOf(entry.enabled) }
    var zlibDomain by remember { mutableStateOf(Pref.zlibDomain) }
    var email by remember { mutableStateOf(Pref.zlibEmail) }
    var pass by remember { mutableStateOf(Pref.zlibPassword) }
    var loggedIn by remember { mutableStateOf(Pref.zlibUkey.isNotBlank()) }
    var loginMsg by remember { mutableStateOf("") }
    var loginOk by remember { mutableStateOf(false) }
    var loggingIn by remember { mutableStateOf(false) }
    var probingMirrors by remember { mutableStateOf(false) }
    var mirrors by remember { mutableStateOf<List<String>>(emptyList()) }

    CardBox {
        ToggleRow("启用此书源", enabled) { enabled = it }
        HairLine()
        FieldLabel("Z-Library 镜像地址")
        MintField(zlibDomain, { zlibDomain = it }, "https://z-lib.gd")
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (probingMirrors) "正在检测镜像…" else "自动检测可用镜像",
                fontSize = 12.sp,
                color = MintDeep,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(MintSoft)
                    .clickable(enabled = !probingMirrors) {
                        probingMirrors = true
                        scope.launch {
                            mirrors = BookClient.zlibDiscoverMirrors()
                            probingMirrors = false
                            if (mirrors.isEmpty()) {
                                loginMsg = "未检测到可直接应答的镜像，可切换镜像或开启网络代理后重试"
                                loginOk = false
                            }
                        }
                    }
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            )
            if (mirrors.isNotEmpty()) {
                Spacer(Modifier.width(8.dp))
                Text("找到 ${mirrors.size} 个（点选切换）", fontSize = 11.sp, color = Sub)
            }
        }
        if (mirrors.isNotEmpty()) {
            mirrors.chunked(2).forEach { pair ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    pair.forEach { m ->
                        Text(
                            m.removePrefix("https://"),
                            fontSize = 11.sp,
                            color = if (zlibDomain == m) androidx.compose.ui.graphics.Color.White else Ink,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (zlibDomain == m) Mint else SurfaceSoft)
                                .clickable { zlibDomain = m }
                                .padding(horizontal = 6.dp, vertical = 7.dp)
                        )
                    }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }

        HairLine()
        Text(if (loggedIn) "账号状态：已登录" else "账号状态：未登录", fontSize = 12.sp, color = if (loggedIn) MintDeep else Sub)
        MintField(email, { email = it }, "Z-Library 账号邮箱")
        MintField(
            pass,
            { pass = it },
            "登录密码（仅保存在本机）",
            keyboard = KeyboardType.Password,
            visualTransformation = PasswordVisualTransformation()
        )
        PrimaryButton(if (loggingIn) "登录中…" else "登录 Z-Library", enabled = !loggingIn) {
            loggingIn = true
            scope.launch {
                val r = BookClient.zlibLogin(email, pass, zlibDomain)
                loggingIn = false
                loginMsg = r.message
                loginOk = r.ok
                if (r.ok) {
                    loggedIn = true
                    zlibDomain = r.domain
                }
            }
        }
        if (loggedIn) {
            Text(
                "退出登录（清除本机保存的登录凭证）",
                fontSize = 12.sp,
                color = ExpenseC,
                modifier = Modifier.clickable {
                    Pref.zlibUid = ""
                    Pref.zlibUkey = ""
                    Pref.zlibPassword = ""
                    loggedIn = false
                    loginMsg = "已退出本机 Z-Library 登录"
                    loginOk = false
                }.padding(vertical = 4.dp)
            )
        }
        if (loginMsg.isNotBlank()) Text(loginMsg, fontSize = 12.sp, color = if (loginOk) MintDeep else ExpenseC)

        PrimaryButton("保存书源设置") {
            BookSourceStore.saveZlib(enabled, zlibDomain)
            onSaved()
        }
    }
}

/**
 * Legado 规则编辑表单（手动添加与修改共用）：
 * 测试按钮直接以当前表单规则实测搜索，保存前校验核心字段。
 */
@Composable
private fun LegadoRuleEditor(
    initial: LegadoSource?,
    sourceEnabled: Boolean = initial?.enabled ?: true,
    saveLabel: String,
    onTestDone: (Boolean, String) -> Unit,
    onSaved: (String) -> Unit,
    onFinish: (() -> Unit)? = null
) {
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf(initial?.bookSourceName.orEmpty()) }
    var srcUrl by remember { mutableStateOf(initial?.bookSourceUrl.orEmpty()) }
    var enabled by remember { mutableStateOf(sourceEnabled) }
    var searchUrl by remember { mutableStateOf(initial?.searchUrl.orEmpty()) }
    var bookList by remember { mutableStateOf(initial?.ruleSearch?.get("bookList").orEmpty()) }
    var bName by remember { mutableStateOf(initial?.ruleSearch?.get("name").orEmpty()) }
    var bAuthor by remember { mutableStateOf(initial?.ruleSearch?.get("author").orEmpty()) }
    var bBookUrl by remember { mutableStateOf(initial?.ruleSearch?.get("bookUrl").orEmpty()) }
    var bCover by remember { mutableStateOf(initial?.ruleSearch?.get("coverUrl").orEmpty()) }
    var tocUrl by remember { mutableStateOf(initial?.ruleBookInfo?.get("tocUrl").orEmpty()) }
    var chapterList by remember { mutableStateOf(initial?.ruleToc?.get("chapterList").orEmpty()) }
    var chapterName by remember { mutableStateOf(initial?.ruleToc?.get("chapterName").orEmpty()) }
    var chapterUrl by remember { mutableStateOf(initial?.ruleToc?.get("chapterUrl").orEmpty()) }
    var content by remember { mutableStateOf(initial?.ruleContent?.get("content").orEmpty()) }
    var nextContent by remember { mutableStateOf(initial?.ruleContent?.get("nextContentUrl").orEmpty()) }
    var replaceRegex by remember { mutableStateOf(initial?.ruleContent?.get("replaceRegex").orEmpty()) }

    var testing by remember { mutableStateOf(false) }
    var testKw by remember { mutableStateOf("斗破苍穹") }
    var localErr by remember { mutableStateOf("") }

    fun buildDraft(): LegadoSource {
        val base = initial ?: LegadoSource(bookSourceUrl = srcUrl.trim(), bookSourceName = name.trim())
        val rs = (base.ruleSearch.toMutableMap()).apply {
            put("bookList", bookList.trim())
            if (bName.isNotBlank()) put("name", bName.trim()) else remove("name")
            if (bAuthor.isNotBlank()) put("author", bAuthor.trim()) else remove("author")
            if (bBookUrl.isNotBlank()) put("bookUrl", bBookUrl.trim()) else remove("bookUrl")
            if (bCover.isNotBlank()) put("coverUrl", bCover.trim()) else remove("coverUrl")
        }
        val rb = (base.ruleBookInfo.toMutableMap()).apply {
            if (tocUrl.isNotBlank()) put("tocUrl", tocUrl.trim()) else remove("tocUrl")
        }
        val rt = (base.ruleToc.toMutableMap()).apply {
            put("chapterList", chapterList.trim())
            if (chapterName.isNotBlank()) put("chapterName", chapterName.trim()) else remove("chapterName")
            if (chapterUrl.isNotBlank()) put("chapterUrl", chapterUrl.trim()) else remove("chapterUrl")
        }
        val rc = (base.ruleContent.toMutableMap()).apply {
            put("content", content.trim())
            if (nextContent.isNotBlank()) put("nextContentUrl", nextContent.trim()) else remove("nextContentUrl")
            if (replaceRegex.isNotBlank()) put("replaceRegex", replaceRegex.trim()) else remove("replaceRegex")
        }
        return base.copy(
            bookSourceName = name.trim(),
            bookSourceUrl = srcUrl.trim().removeSuffix("/").ifBlank { srcUrl.trim() },
            enabled = enabled,
            searchUrl = searchUrl.trim(),
            ruleSearch = rs,
            ruleBookInfo = rb,
            ruleToc = rt,
            ruleContent = rc
        )
    }

    CardBox {
        FieldLabel("书源名称")
        MintField(name, { name = it }, "例如：笔趣阁小说")
        ToggleRow("启用此书源", enabled) { enabled = it }
        FieldLabel("书源网址 bookSourceUrl")
        MintField(srcUrl, { srcUrl = it }, "https://…")
        FieldLabel("搜索地址 searchUrl（支持 {{key}} 占位）")
        MintField(searchUrl, { searchUrl = it }, "https://example.com/search?q={{key}}")

        HairLine()
        FieldLabel("搜索规则（ruleSearch）")
        MintField(bookList, { bookList = it }, "搜索结果列表 bookList，如 div.result-item")
        MintField(bName, { bName = it }, "书名规则 name，如 tag.h3@tag.a@text")
        MintField(bAuthor, { bAuthor = it }, "作者规则 author（可空）")
        MintField(bBookUrl, { bBookUrl = it }, "详情链接规则 bookUrl，如 tag.h3@tag.a@href")
        MintField(bCover, { bCover = it }, "封面规则 coverUrl（可空）")

        HairLine()
        FieldLabel("目录规则（ruleBookInfo / ruleToc）")
        MintField(tocUrl, { tocUrl = it }, "独立目录页地址规则 tocUrl（可空）")
        MintField(chapterList, { chapterList = it }, "目录列表 chapterList，如 #chapterlist li")
        MintField(chapterName, { chapterName = it }, "章节名 chapterName，如 tag.a@text 或 text")
        MintField(chapterUrl, { chapterUrl = it }, "章节链接 chapterUrl，如 tag.a@href 或 href")

        HairLine()
        FieldLabel("正文规则（ruleContent）")
        MintField(content, { content = it }, "正文容器 content，如 id.content")
        MintField(nextContent, { nextContent = it }, "本章下一子页 nextContentUrl，如 text.下一页@href（可空）")
        MintField(replaceRegex, { replaceRegex = it }, "正文去广告正则 replaceRegex（可空）")

        FieldLabel("测试搜索关键词")
        MintField(testKw, { testKw = it }, "斗破苍穹")

        PrimaryButton(if (testing) "正在实测搜索…" else "测试此书源", enabled = !testing) {
            val draft = buildDraft()
            val miss = draft.missingCoreFields()
            if (miss.isNotEmpty()) {
                localErr = "先补全核心字段再测试：${miss.joinToString("、")}"
                onTestDone(false, localErr)
                return@PrimaryButton
            }
            localErr = ""
            testing = true
            scope.launch {
                try {
                    val list = NovelClient.search(draft, testKw.trim().ifBlank { "斗破苍穹" })
                    if (list.isNotEmpty()) {
                        onTestDone(true, "测试通过：搜索到 ${list.size} 本，首本《${list.first().title}》")
                    } else {
                        onTestDone(false, "未搜到结果：请求成功但 bookList/name 规则未匹配到条目")
                    }
                } catch (e: Exception) {
                    onTestDone(false, "测试未通过：${e.message?.take(100) ?: "网络或解析异常"}")
                } finally {
                    testing = false
                }
            }
        }

        PrimaryButton(saveLabel) {
            val draft = buildDraft()
            val miss = draft.missingCoreFields()
            if (miss.isNotEmpty()) {
                localErr = "无法保存，缺少必填项：${miss.joinToString("、")}"
                onSaved(localErr)
                return@PrimaryButton
            }
            val tip = BookSourceStore.upsertLegado(draft, originalKey = initial?.uniqueKey)
            onSaved(tip)
            if (onFinish != null) onFinish() else {
                // 手动添加成功后清空名称与网址便于连续添加，其余规则保留
                name = ""
                srcUrl = ""
            }
        }
    }
}
