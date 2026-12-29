package com.mintbox.app.ui.mine

import android.content.ClipboardManager
import android.content.ContentValues
import android.os.Environment
import android.provider.MediaStore
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mintbox.app.core.Dates
import com.mintbox.app.core.fmtSize
import com.mintbox.app.data.Repo
import com.mintbox.app.download.Pref
import com.mintbox.app.ui.download.NetworkSettingsDialog
import com.mintbox.app.ui.Route
import com.mintbox.app.ui.kit.CardBox
import com.mintbox.app.ui.kit.HairLine
import com.mintbox.app.ui.kit.MintField
import com.mintbox.app.ui.kit.LargeTitle
import com.mintbox.app.ui.kit.SectionTitle
import com.mintbox.app.ui.kit.EmojiAvatar
import com.mintbox.app.ui.theme.ChevronGray
import com.mintbox.app.ui.theme.ExpenseC
import com.mintbox.app.ui.theme.Ink
import com.mintbox.app.ui.theme.Mint
import com.mintbox.app.ui.theme.MintDeep
import com.mintbox.app.ui.theme.MintSoft
import com.mintbox.app.ui.theme.Sub
import com.mintbox.app.ui.theme.WarnC
import com.mintbox.app.update.ReleaseInfo
import com.mintbox.app.update.Update
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun MineScreen(go: (Route) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()

    var sessdata by remember { mutableStateOf(Pref.sessdata) }
    var noWm by remember { mutableStateOf(Pref.noWatermark) }
    var sessMsg by remember { mutableStateOf("") }
    var exportMsg by remember { mutableStateOf("") }

    val curVer = remember { Update.versionName(ctx) }
    val newVer = Update.latest
    var showUpdate by remember { mutableStateOf(false) }
    var working by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf(0f) }
    var progressText by remember { mutableStateOf("") }
    var updTip by remember { mutableStateOf("") }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        LargeTitle("我的", "数据只存在这台手机 · 不上传任何内容")

        SectionTitle("关于与更新")
        CardBox {
            Row(verticalAlignment = Alignment.CenterVertically) {
                EmojiAvatar("🍃", 44, MintSoft)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("万象盒 MintBox", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Ink)
                    Text(
                        "v$curVer · Android 13+ · 离线记账与下载",
                        fontSize = 12.sp, color = Sub
                    )
                }
                Text(
                    "本地",
                    fontSize = 10.sp,
                    color = MintDeep,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(MintSoft)
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
            HairLine()
            Text("记账数据库：mintbox.db（SQLite，存于 App 私有目录）", fontSize = 11.sp, color = Sub)
            Text("下载文件：Movies / Music / Pictures 下的「盒记」文件夹", fontSize = 11.sp, color = Sub)
        }

        CardBox {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("版本与更新", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Ink)
                        if (newVer != null) {
                            Spacer(Modifier.width(6.dp))
                            Text(
                                "有新版本",
                                fontSize = 9.sp,
                                color = Color.White,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(WarnC)
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Text(
                        if (newVer != null) "发现 v${newVer.version}，点右侧查看更新内容"
                        else "当前 v$curVer · 自动检查更新",
                        fontSize = 11.sp, color = Sub, modifier = Modifier.padding(end = 10.dp)
                    )
                }
                Text(
                    when {
                        newVer != null -> "查看"
                        Update.checking -> "检查中"
                        else -> "检查"
                    },
                    fontSize = 12.sp,
                    color = MintDeep,
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(MintSoft)
                        .clickable(enabled = !Update.checking) {
                            if (newVer != null) {
                                updTip = ""
                                showUpdate = true
                            } else {
                                scope.launch { Update.checkNow(ctx) }
                            }
                        }
                        .padding(horizontal = 14.dp, vertical = 7.dp)
                )
            }
            if (Update.lastError.isNotBlank()) {
                Text("检查失败：${Update.lastError}", fontSize = 10.sp, color = ExpenseC)
            }
            if (newVer == null && Update.checkTip.isNotBlank()) {
                Text(Update.checkTip, fontSize = 10.sp, color = MintDeep)
            }
            HairLine()
            Text(
                "更新包来自本仓库的 GitHub Releases，只在你点击后才下载；签名与本机一致才能覆盖安装，装完数据不会丢。",
                fontSize = 10.sp, color = Sub
            )
            Text(
                "也可以直接用浏览器访问 ${Update.RELEASES} 手动下载。",
                fontSize = 10.sp, color = Sub
            )
        }

        SectionTitle("账本")
        CardBox(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            MineNavRow("📂", "分类管理", "新增 / 改名 / 换图标，有流水的不能删") { go(Route.Categories) }
            HairLine(Modifier.padding(start = 48.dp))
            MineNavRow("📥", "导入外部账单", "薄荷记账等 CSV / TSV，重复自动跳过") { go(Route.BillImport) }
            HairLine(Modifier.padding(start = 48.dp))
            Column(Modifier.fillMaxWidth()) {
                MineNavRow("📤", "导出账本 CSV", "导出到 Download，可再导回不重复") {
                    scope.launch {
                        exportMsg = withContext(Dispatchers.IO) { exportCsv(ctx) }
                    }
                }
                if (exportMsg.isNotBlank()) {
                    Text(
                        exportMsg, fontSize = 11.sp, color = MintDeep,
                        modifier = Modifier.padding(start = 48.dp, bottom = 10.dp)
                    )
                }
            }
        }

        CardBox {
            Text("B 站清晰度增强", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Ink)
            Text("填 SESSDATA 后能拿到账号有权限的更高清晰度；只存在本机，用于请求 B 站接口。", fontSize = 11.sp, color = Sub)
            MintField(sessdata, { sessdata = it }, "粘贴 SESSDATA（可空）", singleLine = false)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "保存",
                    fontSize = 12.sp,
                    color = Color.White,
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(Mint)
                        .clickable {
                            Pref.sessdata = sessdata
                            sessMsg = "已保存到本机"
                        }
                        .padding(horizontal = 14.dp, vertical = 7.dp)
                )
                Text(
                    "清空",
                    fontSize = 12.sp,
                    color = Sub,
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFFF2F2F7))
                        .clickable {
                            sessdata = ""
                            Pref.sessdata = ""
                            sessMsg = "已清空"
                        }
                        .padding(horizontal = 14.dp, vertical = 7.dp)
                )
            }
            if (sessMsg.isNotBlank()) Text(sessMsg, fontSize = 11.sp, color = MintDeep)
            Text(
                "获取方式：浏览器登录 B 站 → F12 → Application → Cookies → 复制 SESSDATA 的值。",
                fontSize = 10.sp,
                color = Sub
            )
        }

        CardBox {
            Text("下载偏好", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Ink)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("抖音图文默认去水印", fontSize = 13.sp, color = Ink)
                    Text("关闭后使用带水印的下载地址", fontSize = 10.sp, color = Sub)
                }
                Switch(
                    checked = noWm,
                    onCheckedChange = {
                        noWm = it
                        Pref.noWatermark = it
                    },
                    colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = Mint)
                )
            }
        }

        CardBox {
            var showNet by remember { mutableStateOf(false) }
            var proxyState by remember { mutableStateOf(Pref.proxyEnabled to Pref.proxyAddr) }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("网络代理", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Ink)
                    Text(
                        if (proxyState.first) "已开启 · ${proxyState.second}" else "未开启",
                        fontSize = 11.sp,
                        color = if (proxyState.first) MintDeep else Sub
                    )
                }
                Text(
                    "设置",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    modifier = Modifier
                        .clip(RoundedCornerShape(percent = 50))
                        .background(Mint)
                        .clickable { showNet = true }
                        .padding(horizontal = 14.dp, vertical = 6.dp)
                )
            }
            NetworkSettingsDialog(show = showNet, onDismiss = {
                showNet = false
                proxyState = Pref.proxyEnabled to Pref.proxyAddr
            })
        }

        CardBox {
            Text("使用说明", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Ink)
            val notes = listOf(
                "• 检索结果每页显示 5 条可翻页，下载完成自动弹窗提示；下载保存：视频 → Movies/盒记，音频 → Music/盒记，图片 → Pictures/盒记，电子书与小说 → Download/盒记；文件名自动带日期前缀，走系统媒体库无需存储权限。",
                "• 解析与下载：支持抖音、B站、快手、小红书、微博、西瓜、YouTube、TikTok、Instagram、X、Vimeo、m3u8 及国内外主流站点与直链。DASH 高清档音视频分离自动合并 mp4；抖音图文默认去水印（可在上方开关调整）。海外站点与 YouTube 需网络可达。",
                "• 任务控制：进度条上方的两个图标分别为「暂停/继续」与「取消」，暂停后可随时恢复或取消。",
                "• 全网搜索：视频默认全网聚合，B站按综合排序(order=totalrank)、Bing 视频按网页相关度返回（开代理后附加 YouTube），跨源按 B站→Bing→YouTube 轮询混排去重、最多取前 50 条；顶部「总计」等于各来源统计之和。图片聚合 Bing 原图与视频封面。",
                "• 图书与书源：内置 Z-Library、安娜的档案与笔趣阁、全本小说网、玄幻阁小说源；「书源列表」支持启用/停用、删除、修改与恢复默认，右上角可手动添加或通过 JSON / URL 导入「阅读」(Legado) 书源（CSS 规则语法；含复杂 JS 脚本的书源可能无法运行）。",
                "• 图书下载：小说按章节抓取并生成带目录 EPUB 或 TXT，默认首选全文，也可选前 10/50/100 章；格式筛选（EPUB/PDF/MOBI）对电子书源生效。",
                "• Z-Library：匿名可搜索，下载需在「书源列表 → Z-Library → 修改」中登录；账号密码与 Cookie 仅保存在本机，支持镜像地址自动检测与切换。",
                "• 安娜的档案：官方站点已公告停服，若找到可用的第三方镜像，在「书源列表 → 安娜的档案 → 修改」填写保存即可使用。",
                "• 网络代理：用于海外书源（Z-Library 等）、YouTube 搜索/解析等网络请求。模拟器填 10.0.2.2:端口（需 Mac 代理端口转发）；真机与电脑同一 Wi-Fi 填电脑局域网 IP:端口（如 192.168.x.x:7890）；手机已开全局 VPN 时可关闭此开关。",
                "• 媒体工坊：全部在本机离线转换处理，不上传、不联网，输出自动存到「盒记」文件夹。",
                "• 外部账单导入：支持薄荷记账等导出的 CSV / TSV（UTF-16、UTF-8、GBK 自动识别），自动补齐缺失分类与账户并跳过重复记录；新分类可在「分类管理」中改名换图标。",
                "• 更新安装：更新包与本机签名一致才能覆盖安装，账本和下载记录不会丢失。"
            )
            notes.forEach { n ->
                Text(n, fontSize = 11.sp, color = Sub, lineHeight = 17.sp)
            }
        }

        CardBox {
            Text("权限说明", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Ink)
            Text("• 网络：下载功能与检查更新会用到；检查更新只读本仓库的公开版本号", fontSize = 11.sp, color = Sub)
            Text("• 网络状态：判断当前是否有网", fontSize = 11.sp, color = Sub)
            Text("• 安装应用：只有你点「下载并安装」时才唤起系统安装器，系统会再问你一次，不会静默安装", fontSize = 11.sp, color = Sub)
            Text("• 没有申请存储、相机、通讯录、定位、电话等任何权限；保存文件走系统媒体库，系统自己管。", fontSize = 11.sp, color = Sub)
        }

        CardBox {
            Text("版权", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Ink)
            Text("© 2026 小庄　保留所有权利", fontSize = 12.sp, color = Ink, fontWeight = FontWeight.Medium)
            Text(
                "本应用由「小庄」独立开发并免费提供，仅供个人学习、研究与交流使用，无任何商业行为，不提供任何收费服务，开发者不因本应用获取任何收益。",
                fontSize = 11.sp,
                color = Sub
            )
        }

        CardBox {
            Text("免责声明", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Ink)
            Text(
                "1. 本应用全部功能均在本机运行。除下载功能需联网获取公开链接外，记账等数据只保存在本机，开发者不收集、不上传、不共享、不出售任何用户数据，也无法远程访问你的设备。",
                fontSize = 11.sp, color = Sub
            )
            Text(
                "2. 视频 / 图文下载仅用于个人已合法获得访问权限内容的本地离线备份。请自行遵守各平台的用户协议与《中华人民共和国著作权法》等法律法规，不得用于二次传播、商业使用、付费内容规避或其他侵权场景。",
                fontSize = 11.sp, color = Sub
            )
            Text(
                "3. 下载解析依赖第三方平台公开页面结构，可能随时失效、变动或受限，本应用不构成任何可用性、准确性或持续服务承诺。",
                fontSize = 11.sp, color = Sub
            )
            Text(
                "4. 使用本应用产生的一切后果（包括但不限于账号风险、版权纠纷、数据丢失、设备异常）由使用者自行承担，开发者不承担任何直接或间接责任。",
                fontSize = 11.sp, color = Sub
            )
            Text(
                "5. 若权利人认为本应用存在侵权内容或功能，请联系开发者，核实后将及时处理。",
                fontSize = 11.sp, color = Sub
            )
            Text(
                "使用本应用即表示你已阅读、理解并同意上述全部声明。",
                fontSize = 11.sp, color = MintDeep
            )
        }

        Spacer(Modifier.height(20.dp))
    }

    val target = newVer
    if (showUpdate && target != null) {
        UpdateDialog(
            info = target,
            curVer = curVer,
            working = working,
            progress = progress,
            progressText = progressText,
            tip = updTip,
            onDismiss = { if (!working) showUpdate = false },
            onSkip = {
                if (!working) {
                    Update.skip(target)
                    showUpdate = false
                }
            },
            onStart = {
                if (!Update.canInstall(ctx)) {
                    Update.openInstallSettings(ctx)
                    updTip = "已打开系统设置，允许本应用「安装未知应用」后回来再点一次"
                } else {
                    scope.launch {
                        working = true
                        updTip = ""
                        progress = 0f
                        progressText = ""
                        runCatching {
                            Update.download(ctx, target) { p, t ->
                                scope.launch {
                                    progress = p
                                    progressText = t
                                }
                            }
                        }.onSuccess { file ->
                            working = false
                            val err = Update.install(ctx, file)
                            if (err == null) {
                                updTip = "已唤起系统安装器，按提示完成安装即可"
                                showUpdate = false
                            } else {
                                updTip = "安装失败：$err"
                            }
                        }.onFailure {
                            working = false
                            updTip = "下载失败：${it.message}"
                        }
                    }
                }
            }
        )
    }
}

@Composable
private fun UpdateDialog(
    info: ReleaseInfo,
    curVer: String,
    working: Boolean,
    progress: Float,
    progressText: String,
    tip: String,
    onDismiss: () -> Unit,
    onSkip: () -> Unit,
    onStart: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color.White,
        title = {
            Column {
                Text("发现新版本 v${info.version}", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Ink)
                Text(
                    "当前 v$curVer · 新包 ${fmtSize(info.size)} · ${info.publishedAt}",
                    fontSize = 10.sp, color = Sub
                )
            }
        },
        text = {
            Column(
                Modifier
                    .heightIn(max = 300.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text("更新说明", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Ink)
                Text(
                    info.notes.ifBlank { "本次更新未附说明，可直接更新。" },
                    fontSize = 11.sp, color = Sub
                )
                if (working) {
                    Spacer(Modifier.height(4.dp))
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp)),
                        color = Mint,
                        trackColor = MintSoft
                    )
                    Text(
                        if (progress > 0f) "正在下载 ${(progress * 100).toInt()}% · $progressText" else "正在连接…",
                        fontSize = 10.sp, color = MintDeep
                    )
                }
                if (tip.isNotBlank()) {
                    Text(tip, fontSize = 11.sp, color = MintDeep)
                }
            }
        },
        confirmButton = {
            Text(
                if (working) "下载中…" else "下载并安装",
                fontSize = 13.sp,
                color = Color.White,
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (working) Color(0xFFCBD9D3) else Mint)
                    .clickable(enabled = !working) { onStart() }
                    .padding(horizontal = 16.dp, vertical = 9.dp)
            )
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "跳过此版本",
                    fontSize = 12.sp,
                    color = Sub,
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(enabled = !working) { onSkip() }
                        .padding(horizontal = 10.dp, vertical = 9.dp)
                )
                Text(
                    "稍后",
                    fontSize = 12.sp,
                    color = Sub,
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(enabled = !working) { onDismiss() }
                        .padding(horizontal = 10.dp, vertical = 9.dp)
                )
            }
        }
    )
}

@Composable
private fun MineNavRow(emoji: String, title: String, sub: String, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable { onClick() }
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        EmojiAvatar(emoji, 32, com.mintbox.app.ui.theme.SurfaceSoft)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 15.sp, color = Ink, fontWeight = FontWeight.Medium)
            Text(sub, fontSize = 11.sp, color = Sub, maxLines = 1)
        }
        Spacer(Modifier.width(8.dp))
        Text("›", fontSize = 22.sp, color = ChevronGray)
    }
}

private suspend fun exportCsv(ctx: android.content.Context): String {
    return try {
        val csv = Repo.exportCsv()
        val name = "盒记账本_${Dates.monthKey()}_${System.currentTimeMillis() / 1000}.csv"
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
}
