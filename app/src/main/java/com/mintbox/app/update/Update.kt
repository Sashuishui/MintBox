package com.mintbox.app.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.FileProvider
import com.mintbox.app.download.Net
import com.mintbox.app.download.Pref
import org.json.JSONObject
import java.io.File

/** 一个 GitHub Release 的摘要，只挑自动更新要用的字段 */
data class ReleaseInfo(
    val version: String,
    val notes: String,
    val apkUrl: String,
    val apkName: String,
    val size: Long,
    val publishedAt: String
)

/**
 * 自动更新：只读 GitHub 公开接口，不上传任何东西。
 * · checkQuietly：启动时静默检查（12 小时内只查一次，失败不打扰）
 * · 发现新版只是把 latest 置为非空，界面显示红点，用户点了才下载
 * · 下载的包走系统安装器，签名必须与本机一致，否则系统会拒绝安装
 */
object Update {

    private const val REPO = "Sashuishui/MintBox"
    const val HOME = "https://github.com/Sashuishui/MintBox"
    const val RELEASES = "$HOME/releases"

    private const val CHECK_GAP = 12 * 60 * 60 * 1000L

    /** 非空 = 远端有比本机新的版本 */
    var latest by mutableStateOf<ReleaseInfo?>(null)
        private set

    var checking by mutableStateOf(false)
        private set

    var lastError by mutableStateOf("")
        private set

    /** 主动检查后给界面的回执，如「已是最新版本」 */
    var checkTip by mutableStateOf("")
        private set

    fun versionName(c: Context): String = runCatching {
        c.packageManager.getPackageInfo(c.packageName, 0).versionName
    }.getOrNull() ?: "1.2.0"

    /** 启动后的静默检查，交给界面协程调用 */
    suspend fun checkQuietly(c: Context) {
        if (System.currentTimeMillis() - Pref.lastUpdateCheck < CHECK_GAP) return
        runCatching { query(c) }.onSuccess { Pref.lastUpdateCheck = System.currentTimeMillis() }
    }

    /** 用户主动点「检查更新」 */
    suspend fun checkNow(c: Context) {
        checking = true
        lastError = ""
        checkTip = ""
        runCatching { query(c) }
            .onSuccess {
                Pref.lastUpdateCheck = System.currentTimeMillis()
                checkTip = if (latest == null) "已是最新版本 v${versionName(c)}" else ""
            }
            .onFailure { lastError = it.message?.take(120) ?: "检查失败，请检查网络" }
        checking = false
    }

    /** 用户选择「跳过这个版本」 */
    fun skip(info: ReleaseInfo) {
        Pref.skipVersion = info.version
        latest = null
    }

    private suspend fun query(c: Context) {
        val json = Net.text(
            "https://api.github.com/repos/$REPO/releases/latest",
            mapOf(
                "Accept" to "application/vnd.github+json",
                "User-Agent" to "MintNote/${versionName(c)}"
            )
        )
        val o = JSONObject(json)
        val tag = o.optString("tag_name").trim().removePrefix("v").removePrefix("V")
        val assets = o.optJSONArray("assets") ?: return
        var name = ""
        var url = ""
        var size = 0L
        for (i in 0 until assets.length()) {
            val a = assets.optJSONObject(i) ?: continue
            val n = a.optString("name")
            if (n.endsWith(".apk", true)) {
                name = n
                url = a.optString("browser_download_url")
                size = a.optLong("size")
                break
            }
        }
        if (url.isBlank() || tag.isBlank()) return
        val info = ReleaseInfo(
            version = tag,
            notes = o.optString("body"),
            apkUrl = url,
            apkName = name,
            size = size,
            publishedAt = o.optString("published_at").take(10)
        )
        latest = if (isNewer(tag, versionName(c)) && tag != Pref.skipVersion) info else null
    }

    private fun isNewer(remote: String, local: String): Boolean {
        val a = remote.split('.', '-').mapNotNull { it.toIntOrNull() }
        val b = local.split('.', '-').mapNotNull { it.toIntOrNull() }
        if (a.isEmpty()) return false
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }
            val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return false
    }

    /** 下载到 cache/update，返回落地文件；过程中回调进度 */
    suspend fun download(c: Context, info: ReleaseInfo, onProgress: (Float, String) -> Unit): File {
        val dir = File(c.cacheDir, "update").apply { mkdirs() }
        dir.listFiles()?.forEach { runCatching { it.delete() } }
        val target = File(dir, info.apkName.ifBlank { "MintNote-${info.version}.apk" })
        return Net.downloadToFile(info.apkUrl, emptyMap(), target, onProgress)
    }

    fun canInstall(c: Context): Boolean = c.packageManager.canRequestPackageInstalls()

    /** 跳系统设置，让用户给本应用开「安装未知应用」 */
    fun openInstallSettings(c: Context) {
        runCatching {
            c.startActivity(
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${c.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }

    /** 交给系统安装器；返回 null 表示已唤起，否则是失败原因 */
    fun install(c: Context, apk: File): String? = runCatching {
        val uri: Uri = FileProvider.getUriForFile(c, "${c.packageName}.fileprovider", apk)
        c.startActivity(
            Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        )
        null
    }.getOrElse { it.message ?: "无法唤起系统安装器" }
}
