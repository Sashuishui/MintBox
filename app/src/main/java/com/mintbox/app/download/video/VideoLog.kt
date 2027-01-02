/*
 * YunX (云析) - A network drive share-link parser and high-speed downloader for Android.
 * Copyright (C) 2026 CYQawa
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU Affero General Public License for more details.
 *
 * You should have received a copy of the GNU Affero General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

/*
 * 本文件移植自开源项目 YunX（云析，https://github.com/CYQawa/YunX ，AGPL-3.0）。
 * 移植改动：包名、字符串资源（改为 Msg 常量）、网络客户端（改为本项目 Net）与文件名清洗工具。
 */

package com.mintbox.app.download.video

/**
 * 解析器共用的一句日志出口。
 *
 * YunX 有一套自己的诊断日志（`DiagnosticLog` + `LogRedactor`），本项目只需要 logcat，
 * 所以这里保留同样的调用形态、把它落到 `Log`：移植过来的解析器不必逐处改写日志语句。
 */
internal object DiagnosticLog {

    const val NETWORK = "network"

    fun warn(tag: String, event: String, detail: String = "") {
        android.util.Log.w("MintBox", "$tag/$event $detail")
    }

    fun event(tag: String, event: String, detail: String = "") {
        android.util.Log.i("MintBox", "$tag/$event $detail")
    }

    fun webview(event: String, url: String?, code: Int? = null) {
        android.util.Log.w("MintBox", "$event url=$url code=$code")
    }
}

/** 日志脱敏：只留协议与主机，路径与查询串（可能带签名或 Cookie）不落日志 */
internal object LogRedactor {

    fun url(url: String): String = runCatching {
        val u = java.net.URI(url)
        "${u.scheme}://${u.host}${u.path?.take(24).orEmpty()}"
    }.getOrDefault(url.take(40))
}
