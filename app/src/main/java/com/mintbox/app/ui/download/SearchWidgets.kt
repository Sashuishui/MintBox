package com.mintbox.app.ui.download

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mintbox.app.download.Net
import com.mintbox.app.download.Pref
import com.mintbox.app.ui.kit.MintField
import com.mintbox.app.ui.kit.PrimaryButton
import com.mintbox.app.ui.theme.ExpenseC
import com.mintbox.app.ui.theme.Ink
import com.mintbox.app.ui.theme.Mint
import com.mintbox.app.ui.theme.Sub
import com.mintbox.app.ui.theme.SurfaceSoft
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val thumbMemCache = LruCache<String, ImageBitmap>(64)

@Composable
fun RemoteThumb(
    url: String,
    modifier: Modifier = Modifier,
    headers: Map<String, String> = emptyMap(),
    corner: Int = 10,
    fallbackText: String = "图"
) {
    var bmp by remember(url) { mutableStateOf(thumbMemCache.get(url)) }
    LaunchedEffect(url) {
        val cached = thumbMemCache.get(url)
        if (cached != null) {
            bmp = cached
            return@LaunchedEffect
        }
        if (url.isBlank()) return@LaunchedEffect
        val h = headers + mapOf("User-Agent" to (headers["User-Agent"] ?: Net.UA_PC))
        val loaded = withContext(Dispatchers.IO) {
            Net.bitmap(url, h, maxWidth = 400)
        }?.asImageBitmap()
        if (loaded != null) {
            thumbMemCache.put(url, loaded)
            bmp = loaded
        }
    }
    Box(
        modifier
            .clip(RoundedCornerShape(corner.dp))
            .background(SurfaceSoft),
        contentAlignment = Alignment.Center
    ) {
        val b = bmp
        if (b != null) {
            Image(
                bitmap = b,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
        } else {
            Text(fallbackText, fontSize = 13.sp, color = Sub)
        }
    }
}

fun openInBrowser(ctx: Context, url: String): Boolean {
    return runCatching {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
        ctx.startActivity(intent)
        true
    }.getOrDefault(false)
}

@Composable
fun NetworkSettingsDialog(show: Boolean, onDismiss: () -> Unit) {
    if (!show) return
    var proxyOn by remember(show) { mutableStateOf(Pref.proxyEnabled) }
    var addr by remember(show) { mutableStateOf(Pref.proxyAddr) }
    var err by remember(show) { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color.White,
        shape = RoundedCornerShape(20.dp),
        title = {
            Text(
                "网络与代理设置",
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
                color = Ink,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("开启 HTTP 代理", fontSize = 14.sp, color = Ink, fontWeight = FontWeight.Medium)
                    }
                    Switch(
                        checked = proxyOn,
                        onCheckedChange = { proxyOn = it },
                        colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = Mint)
                    )
                }
                MintField(addr, { addr = it }, "代理地址，如 10.0.2.2:7890")
                if (err.isNotBlank()) Text(err, fontSize = 12.sp, color = ExpenseC)
                PrimaryButton("保存网络设置") {
                    val clean = addr.trim().removePrefix("http://").removePrefix("https://").trimEnd('/')
                    if (proxyOn && (clean.isBlank() || !clean.contains(":"))) {
                        err = "开启代理时请填写 host:端口 格式，如 10.0.2.2:7890"
                    } else {
                        Pref.proxyAddr = clean
                        Pref.proxyEnabled = proxyOn
                        onDismiss()
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("关闭", color = Sub) }
        }
    )
}


@Composable
fun PagerBar(page: Int, totalCount: Int, onSelect: (Int) -> Unit) {
    if (totalCount <= 0) return
    val pageCount = maxOf(1, (totalCount + 4) / 5)
    val cur = page.coerceIn(0, pageCount - 1)
    com.mintbox.app.ui.kit.CardBox(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "共 $totalCount 条 · 第 ${cur + 1}/$pageCount 页",
                fontSize = 12.sp,
                color = Sub,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.weight(1f)
            )
            PagerBtn("上一页", cur > 0) { onSelect(cur - 1) }
            Spacer(Modifier.width(10.dp))
            PagerBtn("下一页", cur < pageCount - 1) { onSelect(cur + 1) }
        }
    }
}

@Composable
private fun PagerBtn(text: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(if (enabled) Mint else SurfaceSoft)
            .then(if (enabled) Modifier.clickable { onClick() } else Modifier)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (enabled) Color.White else Sub
        )
    }
}
