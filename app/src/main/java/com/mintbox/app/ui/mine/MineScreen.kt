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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import com.mintbox.app.data.Repo
import com.mintbox.app.download.Pref
import com.mintbox.app.ui.kit.CardBox
import com.mintbox.app.ui.kit.HairLine
import com.mintbox.app.ui.kit.MintField
import com.mintbox.app.ui.theme.Ink
import com.mintbox.app.ui.theme.Mint
import com.mintbox.app.ui.theme.MintDeep
import com.mintbox.app.ui.theme.MintSoft
import com.mintbox.app.ui.theme.Sub
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun MineScreen() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()

    var sessdata by remember { mutableStateOf(Pref.sessdata) }
    var noWm by remember { mutableStateOf(Pref.noWatermark) }
    var msg by remember { mutableStateOf("") }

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
                    Text("v1.1.0 · Android 16 (API 36) · 离线记账与下载工作台", fontSize = 11.sp, color = Sub)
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
            Text("• 网络：只有下载功能会用到，用于解析与拉取视频流", fontSize = 11.sp, color = Sub)
            Text("• 网络状态：判断当前是否有网", fontSize = 11.sp, color = Sub)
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
