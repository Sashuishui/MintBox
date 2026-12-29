package com.mintbox.app.download

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit

object Pref {
    private lateinit var sp: SharedPreferences

    fun init(c: Context) {
        sp = c.getSharedPreferences("mintbox", Context.MODE_PRIVATE)
    }

    /** B 站登录态，用于提升清晰度；仅存本机 */
    var sessdata: String
        get() = sp.getString("sessdata", "").orEmpty()
        set(v) = sp.edit { putString("sessdata", v.trim()) }

    /** 抖音图文默认去水印 */
    var noWatermark: Boolean
        get() = sp.getBoolean("nowm", true)
        set(v) = sp.edit { putBoolean("nowm", v) }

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
}
