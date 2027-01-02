package com.mintbox.app

import android.app.Application
import android.content.Context
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import com.mintbox.app.data.BookDb
import com.mintbox.app.download.Pref
import com.mintbox.app.download.video.HeadlessWebView

class App : Application() {

    override fun onCreate() {
        super.onCreate()
        inst = this
        Pref.init(this)
        HeadlessWebView.install(this)
        Store.db = BookDb(this)
    }

    companion object {
        lateinit var inst: App
            private set

        val ctx: Context get() = inst.applicationContext
    }
}

/**
 * 全局轻量状态：数据库实例 + 一个自增版本号。
 * 任何写操作后调用 touch()，界面靠 rev 重新查询，省掉一堆 ViewModel。
 */
object Store {
    lateinit var db: BookDb

    var rev by mutableIntStateOf(0)
        private set

    fun touch() {
        rev++
    }
}
