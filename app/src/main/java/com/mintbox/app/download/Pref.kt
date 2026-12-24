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
}
