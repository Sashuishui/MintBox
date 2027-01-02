package com.mintbox.app.ui.mine

import android.content.ContentValues
import android.content.Context
import android.os.Environment
import android.provider.MediaStore
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.draw.clip
import com.mintbox.app.core.Dates
import com.mintbox.app.core.fmtSize
import com.mintbox.app.data.Repo
import com.mintbox.app.download.BookClient
import com.mintbox.app.download.Pref
import com.mintbox.app.download.video.VideoPlatform
import com.mintbox.app.ui.Route
import com.mintbox.app.ui.download.NetworkSettingsDialog
import com.mintbox.app.ui.kit.AppDialog
import com.mintbox.app.ui.kit.AppIcons
import com.mintbox.app.ui.kit.Badge
import com.mintbox.app.ui.kit.Field
import com.mintbox.app.ui.kit.Group
import com.mintbox.app.ui.kit.GroupRow
import com.mintbox.app.ui.kit.HairLine
import com.mintbox.app.ui.kit.IconTile
import com.mintbox.app.ui.kit.InfoRow
import com.mintbox.app.ui.kit.Page
import com.mintbox.app.ui.kit.PrimaryButton
import com.mintbox.app.ui.kit.ProgressLine
import com.mintbox.app.ui.kit.SecondaryButton
import com.mintbox.app.ui.kit.SectionTitle
import com.mintbox.app.ui.theme.Accent
import com.mintbox.app.ui.theme.ExpenseC
import com.mintbox.app.ui.theme.IncomeC
import com.mintbox.app.ui.theme.Ink
import com.mintbox.app.ui.theme.Sub
import com.mintbox.app.ui.theme.WarnC
import com.mintbox.app.update.Changelog
import com.mintbox.app.update.Update
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import com.mintbox.app.ui.kit.SegTabs
import com.mintbox.app.ui.kit.SwitchRow
import com.mintbox.app.ui.theme.Appearance
import com.mintbox.app.ui.theme.AppearanceMode
import com.mintbox.app.ui.theme.FontScale
import com.mintbox.app.ui.theme.ThemeStyle
import com.mintbox.app.ui.theme.paletteOf
import com.mintbox.app.ui.theme.LocalPalette

/**
 * 「我的」：只放二级菜单入口，具体内容都在各自的二级页里。
 */
@Composable
fun MineScreen(go: (Route) -> Unit) {
    val ctx = LocalContext.current
    val curVer = remember { Update.versionName(ctx) }
    val newVer = Update.latest

    Page("我的", subtitle = "数据只存在这台手机 · 不上传任何内容") {
        Group {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconTile(AppIcons.ledger, size = 44)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("万象盒 MintBox", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Ink)
                    Text("v$curVer · 离线记账与下载工具", fontSize = 12.sp, color = Sub)
                }
                Badge("本地", Accent)
            }
        }

        Group(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            GroupRow("账本管理", subtitle = "分类、导入与导出", icon = AppIcons.ledger) { go(Route.MineLedger) }
            HairLine(Modifier.padding(start = 44.dp))
            GroupRow("配置", subtitle = "第三方账号与网络代理", icon = AppIcons.config) { go(Route.MineConfig) }
            HairLine(Modifier.padding(start = 44.dp))
            GroupRow("设置", subtitle = "外观模式、主题风格与字号", icon = AppIcons.settings) { go(Route.MineSettings) }
            HairLine(Modifier.padding(start = 44.dp))
            GroupRow(
                "更新",
                subtitle = if (newVer != null) "发现 v${newVer.version}" else "当前 v$curVer",
                icon = AppIcons.update,
                trailing = { if (newVer != null) Badge("有新版本", WarnC) }
            ) { go(Route.MineUpdate) }
            HairLine(Modifier.padding(start = 44.dp))
            GroupRow("使用说明", subtitle = "功能、书源与权限", icon = AppIcons.guide) { go(Route.MineGuide) }
            HairLine(Modifier.padding(start = 44.dp))
            GroupRow("关于", subtitle = "版权、声明与设计思路", icon = AppIcons.about) { go(Route.MineAbout) }
        }
        Spacer(Modifier.height(20.dp))
    }
}

/** 设置：外观模式、主题风格、字号大小与日历视图开关 */
@Composable
fun MineSettingsScreen(back: () -> Unit) {
    val dark = LocalPalette.current.dark

    Page("设置", onBack = back) {
        SectionTitle("外观")
        Group(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text("外观模式", fontSize = 13.sp, color = Sub)
            SegTabs(AppearanceMode.entries.map { it.label }, AppearanceMode.entries.indexOf(Appearance.mode)) {
                Appearance.mode = AppearanceMode.entries[it]
            }

            Text("主题风格", fontSize = 13.sp, color = Sub)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ThemeStyle.entries.forEach { st ->
                    val on = st == Appearance.style
                    val swatch = remember(st, dark) { paletteOf(st, dark) }
                    Column(
                        Modifier.weight(1f).clickable { Appearance.style = st },
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            Modifier.size(40.dp).clip(CircleShape).background(swatch.accent),
                            contentAlignment = Alignment.Center
                        ) {
                            if (on) {
                                Icon(AppIcons.check, null, tint = swatch.onAccent, modifier = Modifier.size(20.dp))
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            st.label,
                            fontSize = 12.sp,
                            color = if (on) Accent else Sub,
                            fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal
                        )
                    }
                }
            }

            Text("字号大小", fontSize = 13.sp, color = Sub)
            SegTabs(FontScale.entries.map { it.label }, FontScale.entries.indexOf(Appearance.fontScale)) {
                Appearance.fontScale = FontScale.entries[it]
            }
        }

        SectionTitle("记账")
        Group {
            SwitchRow("显示日历视图", subtitle = "记账首页按天显示收支", checked = Appearance.calendarOn) {
                Appearance.calendarOn = it
            }
        }

        SecondaryButton("恢复默认外观", Modifier.fillMaxWidth()) { Appearance.reset() }
        Spacer(Modifier.height(20.dp))
    }
}

/** 账本管理：分类、导入、导出 */
@Composable
fun MineLedgerScreen(back: () -> Unit, go: (Route) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var exportMsg by remember { mutableStateOf("") }

    Page("账本管理", onBack = back) {
        Group(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            GroupRow("分类管理", subtitle = "新增、改名、换图标", icon = AppIcons.categories) { go(Route.Categories) }
            HairLine(Modifier.padding(start = 44.dp))
            GroupRow("导入外部账单", subtitle = "薄荷记账等 CSV / TSV，重复自动跳过", icon = AppIcons.importBill) {
                go(Route.BillImport)
            }
            HairLine(Modifier.padding(start = 44.dp))
            GroupRow(
                "导出账本 CSV",
                subtitle = exportMsg.ifBlank { "导出到 Download，可再导回不重复" },
                icon = AppIcons.exportBill
            ) {
                scope.launch { exportMsg = withContext(Dispatchers.IO) { exportCsv(ctx) } }
            }
        }
        Spacer(Modifier.height(20.dp))
    }
}

/** 配置：所有第三方账号（各平台 Cookie、Z-Library）与网络代理 */
@Composable
fun MineConfigScreen(back: () -> Unit) {
    val scope = rememberCoroutineScope()

    // 平台 Cookie：每个平台一个输入框，底部统一保存
    val cookies = remember { mutableStateMapOf<String, String>() }
    var cookieMsg by remember { mutableStateOf("") }
    var showNet by remember { mutableStateOf(false) }
    var proxyOn by remember { mutableStateOf(Pref.proxyEnabled) }
    var proxyAddr by remember { mutableStateOf(Pref.proxyAddr) }

    // Z-Library
    var email by remember { mutableStateOf(Pref.zlibEmail) }
    var pass by remember { mutableStateOf(Pref.zlibPassword) }
    var loggedIn by remember { mutableStateOf(Pref.zlibUkey.isNotBlank()) }
    var loggingIn by remember { mutableStateOf(false) }
    var zlibMsg by remember { mutableStateOf("") }
    var zlibOk by remember { mutableStateOf(false) }

    Page("配置", onBack = back) {
        SectionTitle("平台账号")
        Group {
            Text("账号 Cookie 只保存在本机，只用于解析你有权访问的内容。", fontSize = 12.sp, color = Sub)
            VideoPlatform.loginPlatforms.forEachIndexed { i, p ->
                if (i > 0) HairLine()
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(p.displayName, fontSize = 15.sp, fontWeight = FontWeight.Medium, color = Ink)
                        Spacer(Modifier.width(8.dp))
                        Text(p.loginBenefit, fontSize = 12.sp, color = Sub, modifier = Modifier.weight(1f))
                    }
                    Field(
                        value = cookies[p.cookieDomain] ?: Pref.cookie(p.cookieDomain),
                        onChange = { cookies[p.cookieDomain] = it },
                        placeholder = "粘贴 ${p.cookieDomain} 的网页版 Cookie",
                        singleLine = false,
                        maxLines = 4
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PrimaryButton("保存", modifier = Modifier.weight(1f)) {
                    VideoPlatform.loginPlatforms.forEach { p ->
                        cookies[p.cookieDomain]?.let { Pref.setCookie(p.cookieDomain, it) }
                    }
                    cookieMsg = "已保存到本机"
                }
                SecondaryButton("清空") {
                    VideoPlatform.loginPlatforms.forEach { p ->
                        cookies[p.cookieDomain] = ""
                        Pref.setCookie(p.cookieDomain, "")
                    }
                    cookieMsg = "已清空"
                }
            }
            if (cookieMsg.isNotBlank()) Text(cookieMsg, fontSize = 12.sp, color = Accent)
        }

        SectionTitle("Z-Library")
        Group {
            InfoRow("账号状态", if (loggedIn) "已登录" else "未登录", if (loggedIn) IncomeC else Sub)
            Field(email, { email = it }, "Z-Library 账号邮箱")
            Field(
                pass,
                { pass = it },
                "登录密码（仅保存在本机）",
                keyboard = KeyboardType.Password,
                visualTransformation = PasswordVisualTransformation()
            )
            if (loggedIn) {
                SecondaryButton("退出登录") {
                    Pref.zlibUid = ""
                    Pref.zlibUkey = ""
                    Pref.zlibPassword = ""
                    pass = ""
                    loggedIn = false
                    zlibOk = false
                    zlibMsg = "已退出本机 Z-Library 登录"
                }
            } else {
                PrimaryButton(if (loggingIn) "登录中…" else "登录 Z-Library", enabled = !loggingIn) {
                    loggingIn = true
                    scope.launch {
                        val r = BookClient.zlibLogin(email, pass, Pref.zlibDomain)
                        loggingIn = false
                        zlibMsg = r.message
                        zlibOk = r.ok
                        if (r.ok) loggedIn = true
                    }
                }
            }
            if (zlibMsg.isNotBlank()) Text(zlibMsg, fontSize = 12.sp, color = if (zlibOk) IncomeC else ExpenseC)
        }

        SectionTitle("网络")
        Group {
            GroupRow(
                "网络代理",
                subtitle = if (proxyOn) "已开启 · $proxyAddr" else "未开启",
                icon = AppIcons.proxy
            ) { showNet = true }
        }
        Spacer(Modifier.height(20.dp))
    }

    NetworkSettingsDialog(show = showNet, onDismiss = {
        showNet = false
        proxyOn = Pref.proxyEnabled
        proxyAddr = Pref.proxyAddr
    })
}

/** 更新：检查更新 + 历次更新日志 */
@Composable
fun MineUpdateScreen(back: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()

    val curVer = remember { Update.versionName(ctx) }
    val newVer = Update.latest
    var showUpdate by remember { mutableStateOf(false) }
    var working by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf(0f) }
    var progressText by remember { mutableStateOf("") }
    var tip by remember { mutableStateOf("") }

    Page("更新", onBack = back) {
        Group {
            InfoRow("当前版本", "v$curVer")
            if (newVer != null) {
                InfoRow("最新版本", "v${newVer.version}", WarnC)
                SecondaryButton("查看更新内容") { tip = ""; showUpdate = true }
            } else {
                PrimaryButton(
                    if (Update.checking) "检查中…" else "检查更新",
                    enabled = !Update.checking
                ) { scope.launch { Update.checkNow(ctx) } }
            }
            if (Update.lastError.isNotBlank()) {
                Text("检查失败：${Update.lastError}", fontSize = 12.sp, color = ExpenseC)
            }
            if (newVer == null && Update.checkTip.isNotBlank()) {
                Text(Update.checkTip, fontSize = 12.sp, color = Accent)
            }
            Text("更新包来自 GitHub Releases，只在你点击后下载；签名一致才能覆盖安装，数据不会丢。", fontSize = 12.sp, color = Sub)
        }

        SectionTitle("更新日志")
        Changelog.entries.forEach { e ->
            Group {
                Text("v${e.version}", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Ink)
                if (e.features.isNotEmpty()) {
                    Text("新增功能", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Sub)
                    e.features.forEach { Text("· $it", fontSize = 13.sp, color = Ink) }
                }
                if (e.looks.isNotEmpty()) {
                    Text("外观与体验", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Sub)
                    e.looks.forEach { Text("· $it", fontSize = 13.sp, color = Ink) }
                }
            }
        }
        Spacer(Modifier.height(20.dp))
    }

    val target = newVer
    if (showUpdate && target != null) {
        AppDialog(
            title = "发现新版本 v${target.version}",
            onDismiss = { if (!working) showUpdate = false },
            confirmText = if (working) "下载中…" else "下载并安装",
            onConfirm = {
                if (working) return@AppDialog
                if (!Update.canInstall(ctx)) {
                    Update.openInstallSettings(ctx)
                    tip = "已打开系统设置，允许本应用「安装未知应用」后回来再点一次"
                } else {
                    scope.launch {
                        working = true
                        tip = ""
                        progress = 0f
                        progressText = ""
                        runCatching {
                            Update.download(ctx, target) { p, t -> progress = p; progressText = t }
                        }.onSuccess { file ->
                            working = false
                            val err = Update.install(ctx, file)
                            if (err == null) {
                                tip = "已唤起系统安装器，按提示完成安装即可"
                                showUpdate = false
                            } else {
                                tip = "安装失败：$err"
                            }
                        }.onFailure {
                            working = false
                            tip = "下载失败：${it.message}"
                        }
                    }
                }
            },
            dismissText = "稍后"
        ) {
            Text("当前 v$curVer · 新包 ${fmtSize(target.size)} · ${target.publishedAt}", fontSize = 12.sp, color = Sub)
            Text(
                target.notes.ifBlank { "本次更新未附说明，可直接更新。" },
                fontSize = 13.sp,
                color = Ink,
                modifier = Modifier.heightIn(max = 260.dp).verticalScroll(rememberScrollState())
            )
            if (working) {
                ProgressLine(progress)
                Text(
                    if (progress > 0f) "正在下载 ${(progress * 100).toInt()}% · $progressText" else "正在连接…",
                    fontSize = 12.sp,
                    color = Accent
                )
            }
            if (tip.isNotBlank()) Text(tip, fontSize = 12.sp, color = Accent)
        }
    }
}

/** 关于：版权、免责声明、设计思路、开源许可 */
@Composable
fun MineAboutScreen(back: () -> Unit) {
    Page("关于", onBack = back) {
        Group {
            Text("版权", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Sub)
            Text("© 2026 小庄", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Ink)
            Text(
                "本应用由「小庄」独立开发并免费提供，仅供个人学习、研究与交流使用，无任何商业行为，不提供任何收费服务，开发者不因本应用获取任何收益。",
                fontSize = 13.sp,
                color = Sub
            )
        }

        Group {
            Text("免责声明", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Sub)
            listOf(
                "本应用全部功能均在本机运行。除下载功能需联网获取公开链接外，记账等数据只保存在本机，开发者不收集、不上传、不共享、不出售任何用户数据，也无法远程访问你的设备。",
                "视频 / 图文 / 图书下载仅用于个人已合法获得访问权限内容的本地离线备份。请自行遵守各平台的用户协议与《中华人民共和国著作权法》等法律法规，不得用于二次传播、商业使用、付费内容规避或其他侵权场景。",
                "下载解析依赖第三方平台公开页面结构，可能随时失效、变动或受限，本应用不构成任何可用性、准确性或持续服务承诺。",
                "使用本应用产生的一切后果（包括但不限于账号风险、版权纠纷、数据丢失、设备异常）由使用者自行承担，开发者不承担任何直接或间接责任。",
                "若权利人认为本应用存在侵权内容或功能，请联系开发者，核实后将及时处理。"
            ).forEachIndexed { i, s -> Text("${i + 1}. $s", fontSize = 13.sp, color = Sub) }
            Text("使用本应用即表示你已阅读、理解并同意上述全部声明。", fontSize = 13.sp, color = Accent)
        }

        Group {
            Text("设计思路", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Sub)
            listOf(
                "简约扁平：只用纯色与留白表达层次，不做渐变、不做发光、不叠边框。",
                "遵循 Apple HIG：分组灰底配白色卡片，导航栏标题居中，主操作只有一个实心按钮。",
                "图标全部用矢量图标，不用表情符号；分类与账户图标可在「账本管理 → 分类管理」里更换。",
                "同一类操作全应用共用一套组件：列表行、按钮、输入框、分段控件、弹窗、空状态。",
                "数据优先：账本只做加法式升级，导入导出可往返，更新覆盖安装不丢数据。"
            ).forEach { Text("· $it", fontSize = 13.sp, color = Sub) }
        }

        Group {
            Text("开源许可与致谢", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Sub)
            Text("本应用源码以 GNU AGPL-3.0 协议开源：${Update.HOME}", fontSize = 13.sp, color = Ink)
            Text("· 视频解析模块移植自云析 YunX（AGPL-3.0）", fontSize = 13.sp, color = Sub)
            Text("· 图标来自 Material Icons（Apache-2.0）", fontSize = 13.sp, color = Sub)
            Text("· 网络请求 OkHttp、界面 Jetpack Compose 与 AndroidX（Apache-2.0）", fontSize = 13.sp, color = Sub)
        }
        Spacer(Modifier.height(20.dp))
    }
}

/** 使用说明与权限说明 */
@Composable
fun MineGuideScreen(back: () -> Unit) {
    Page("使用说明", onBack = back) {
        Group {
            Text("功能", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Sub)
            listOf(
                "解析与下载：支持抖音、哔哩哔哩、快手、小红书、微博、AcFun、Pixiv、微信公众号，以及 m3u8、直链和国内外主流网页视频；B 站 DASH 高清档音视频分离，下载后自动合并。",
                "检索结果每页显示 5 条，可翻页；下载完成自动弹窗提示。",
                "全网搜索：视频默认全网聚合，跨源轮询混排去重，最多取前 50 条；每条结果下方标注来源平台。",
                "图书与书源：内置 Z-Library、安娜的档案与笔趣阁等小说源；「书源列表」支持停用、删除、修改与添加，也能导入「阅读」(Legado) 书源。",
                "图书下载：小说按章节抓取并生成带目录的 EPUB 或 TXT，首选下载全文，也可只下前若干章。",
                "媒体工坊：全部在本机离线转换，不上传、不联网，输出存到「万象盒」文件夹。",
                "外部账单导入：支持薄荷记账等导出的 CSV / TSV，自动补齐缺失分类与账户并跳过重复记录。",
                "任务控制：进度条右侧的两个图标分别是「暂停 / 继续」与「取消」。",
                "账号与网络：各平台 Cookie、Z-Library 账号与网络代理都在「我的 → 配置」里设置，只保存在本机。",
                "日历视图：记账首页按天显示收支，可翻月，点某一天看当天合计；也能在「我的 → 设置」里关掉。",
                "分类与账户顺序：在「账本管理」里按住右侧的拖动柄上下拖动，松手即保存，记账页与首页按同一顺序显示。",
                "外观：深色 / 浅色 / 跟随系统、主题风格与字号大小都在「我的 → 设置」里调整，改动即时生效并记住。"
            ).forEach { Text("· $it", fontSize = 13.sp, color = Sub) }
        }

        Group {
            Text("文件位置", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Sub)
            Text("视频存 Movies / 万象盒，音频存 Music / 万象盒，图片存 Pictures / 万象盒，电子书与小说存 Download / 万象盒；文件名自动带日期前缀。", fontSize = 13.sp, color = Sub)
        }

        Group {
            Text("权限", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Sub)
            listOf(
                "网络：下载功能与检查更新会用到；检查更新只读取本仓库的公开版本号。",
                "网络状态：判断当前是否有网。",
                "安装应用：只有你点「下载并安装」时才唤起系统安装器，系统会再问你一次，不会静默安装。",
                "没有申请存储、相机、通讯录、定位、电话等任何权限；保存文件走系统媒体库。"
            ).forEach { Text("· $it", fontSize = 13.sp, color = Sub) }
        }
        Spacer(Modifier.height(20.dp))
    }
}

private suspend fun exportCsv(ctx: Context): String = try {
    val csv = Repo.exportCsv()
    val name = "万象盒账本_${Dates.monthKey()}_${System.currentTimeMillis() / 1000}.csv"
    val values = ContentValues().apply {
        put(MediaStore.MediaColumns.DISPLAY_NAME, name)
        put(MediaStore.MediaColumns.MIME_TYPE, "text/csv")
        put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
    }
    val uri = ctx.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
        ?: return "创建文件失败"
    ctx.contentResolver.openOutputStream(uri)?.use { out ->
        out.write(byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()))
        out.write(csv.toByteArray())
    }
    "已导出到 Download/$name"
} catch (e: Exception) {
    "导出失败：${e.message}"
}
