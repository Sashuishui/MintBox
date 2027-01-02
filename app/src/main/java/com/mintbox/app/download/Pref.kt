package com.mintbox.app.download

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit

object Pref {
    private lateinit var sp: SharedPreferences

    fun init(c: Context) {
        sp = c.getSharedPreferences("mintbox", Context.MODE_PRIVATE)
    }

    /**
     * 各平台登录 Cookie（「我的 → 配置」里填，仅存本机）。
     *
     * B 站兼容 v2.1 及以前只存的 SESSDATA：没填新 Cookie 时自动把它拼成 Cookie 头。
     */
    fun cookie(domain: String): String {
        val saved = sp.getString("cookie_$domain", "").orEmpty()
        if (saved.isNotBlank()) return saved
        val legacy = sp.getString("sessdata", "").orEmpty()
        return if (domain == "bilibili.com" && legacy.isNotBlank()) "SESSDATA=$legacy" else ""
    }

    fun setCookie(domain: String, value: String) = sp.edit { putString("cookie_$domain", value.trim()) }

    /** 上次静默检查更新的时间戳 */
    var lastUpdateCheck: Long
        get() = sp.getLong("updCheck", 0L)
        set(v) = sp.edit { putLong("updCheck", v) }

    /** 用户主动跳过的版本号 */
    var skipVersion: String
        get() = sp.getString("updSkip", "").orEmpty()
        set(v) = sp.edit { putString("updSkip", v) }

    /** HTTP 代理（用于访问海外书源/YouTube 等，默认关闭直连） */
    var proxyEnabled: Boolean
        get() = sp.getBoolean("proxyOn", false)
        set(v) = sp.edit { putBoolean("proxyOn", v) }

    var proxyAddr: String
        get() = sp.getString("proxyAddr", "").orEmpty()
        set(v) = sp.edit { putString("proxyAddr", v.trim()) }

    var searchHistory: String
        get() = sp.getString("searchHis", "").orEmpty()
        set(v) = sp.edit { putString("searchHis", v) }

    var bookHistory: String
        get() = sp.getString("bookHis", "").orEmpty()
        set(v) = sp.edit { putString("bookHis", v) }

    var zlibDomain: String
        get() = sp.getString("zlibDomain", "https://z-lib.gd").orEmpty()
        set(v) = sp.edit { putString("zlibDomain", v.trim().removeSuffix("/")) }

    var zlibEmail: String
        get() = sp.getString("zlibEmail", "").orEmpty()
        set(v) = sp.edit { putString("zlibEmail", v.trim()) }

    var zlibPassword: String
        get() = sp.getString("zlibPass", "").orEmpty()
        set(v) = sp.edit { putString("zlibPass", v) }

    var zlibUid: String
        get() = sp.getString("zlibUid", "").orEmpty()
        set(v) = sp.edit { putString("zlibUid", v.trim()) }

    var zlibUkey: String
        get() = sp.getString("zlibUkey", "").orEmpty()
        set(v) = sp.edit { putString("zlibUkey", v.trim()) }

    /** 安娜的档案自定义镜像（官方停服后用户可自行填写存活镜像） */
    var annasMirror: String
        get() = sp.getString("annasMirror", "https://annas-archive.gd").orEmpty()
        set(v) = sp.edit { putString("annasMirror", v.trim().removeSuffix("/")) }

    /** 书源列表 JSON（含内置源启停/删除状态、修改与自定义 Legado 书源） */
    var bookSourcesJson: String
        get() = sp.getString("bookSourcesV1", "").orEmpty()
        set(v) = sp.edit { putString("bookSourcesV1", v) }

    var bookSourcesInited: Boolean
        get() = sp.getBoolean("bookSourcesInitedV1", false)
        set(v) = sp.edit { putBoolean("bookSourcesInitedV1", v) }

    // ---------------- 外观（「我的 → 设置」） ----------------

    /** 外观模式：light / dark / system */
    var themeMode: String
        get() = sp.getString("themeMode", "light").orEmpty()
        set(v) = sp.edit { putString("themeMode", v) }

    /** 主题风格 id：aqua / mars / morandi / amber / haze */
    var themeStyle: String
        get() = sp.getString("themeStyle", "aqua").orEmpty()
        set(v) = sp.edit { putString("themeStyle", v) }

    /** 字号缩放比例：0.9 / 1 / 1.15 / 1.3 */
    var fontScale: Float
        get() = sp.getFloat("fontScale", 1f)
        set(v) = sp.edit { putFloat("fontScale", v) }

    /** 记账首页是否显示日历视图卡片 */
    var calendarOn: Boolean
        get() = sp.getBoolean("calendarOn", true)
        set(v) = sp.edit { putBoolean("calendarOn", v) }
}
