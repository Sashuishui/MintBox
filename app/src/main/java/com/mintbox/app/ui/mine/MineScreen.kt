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
import com.mintbox.app.ui.Route
import com.mintbox.app.ui.kit.CardBox
import com.mintbox.app.ui.kit.HairLine
import com.mintbox.app.ui.kit.MintField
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
    var msg by remember { mutableStateOf("") }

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
        Spacer(Modifier.height(8.dp))
        Text("我的", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Ink)
        Text("数据只存在这台手机，App 不上传任何内容", fontSize = 11.sp, color = Sub)

        CardBox {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("盒记 MintNote", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Ink)
                    Text(
                        "v$curVer · Android 16 (API 36) · 离线记账与下载工作台",
                        fontSize = 11.sp, color = Sub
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
                        else "当前 v$curVer · 启动时自动向 GitHub 查一次，12 小时内不重复",
                        fontSize = 11.sp, color = Sub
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

        CardBox {
            Text("账本", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Ink)
            Row(
                Modifier.fillMaxWidth().clickable { go(Route.Categories) }.padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text("分类管理", fontSize = 13.sp, color = Ink)
                    Text("新增 / 改名 / 换图标 / 删除，有流水的不能删", fontSize = 11.sp, color = Sub)
                }
                Text("›", fontSize = 18.sp, color = Sub)
            }
            HairLine()
            Row(
                Modifier.fillMaxWidth().clickable { go(Route.BillImport) }.padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text("导入外部账单", fontSize = 13.sp, color = Ink)
                    Text("薄荷记账等导出的 CSV / TSV，自动补分类，重复自动跳过", fontSize = 11.sp, color = Sub)
                }
                Text("›", fontSize = 18.sp, color = Sub)
            }
            HairLine()
            Text(
                "导入前建议先把分类补齐；导进来的分类也能在这里慢慢整理。",
                fontSize = 10.sp, color = Sub
            )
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
                            msg = "已保存到本机"
                        }
                        .padding(horizontal = 14.dp, vertical = 7.dp)
                )
                Text(
                    "清空",
                    fontSize = 12.sp,
                    color = Sub,
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFFF1F7F4))
                        .clickable {
                            sessdata = ""
                            Pref.sessdata = ""
                            msg = "已清空"
                        }
                        .padding(horizontal = 14.dp, vertical = 7.dp)
                )
            }
            Text(
                "获取方式：浏览器登录 B 站 → F12 → Application → Cookies → 复制 SESSDATA 的值。",
                fontSize = 10.sp,
                color = Sub
            )
        }

        CardBox {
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
            HairLine()
            Text(
                "导出账本 CSV",
                fontSize = 13.sp,
                color = Ink,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .clickable {
                        scope.launch {
                            msg = withContext(Dispatchers.IO) { exportCsv(ctx) }
                        }
                    }
                    .padding(vertical = 8.dp)
            )
            Text("导出到 Download 目录，可直接用 Excel / WPS 打开", fontSize = 10.sp, color = Sub)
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

        if (msg.isNotBlank()) {
            Text(
                msg,
                fontSize = 12.sp,
                color = MintDeep,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(MintSoft)
                    .padding(12.dp)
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
                Text(
                    "提示：更新包与本机签名一致才能覆盖安装，账本和下载记录不会丢。",
                    fontSize = 10.sp, color = Sub
                )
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
