package com.mintbox.app.download

import android.content.ContentValues
import android.os.Environment
import android.provider.MediaStore
import com.mintbox.app.App
import java.io.File

/**
 * 通过 MediaStore 写入相册 / 音乐，全程不需要任何存储权限（Android 10+ 沙盒规则）。
 */
object Saver {

    fun save(displayName: String, mime: String, kind: String, src: File): String {
        val ctx = App.ctx
        val resolver = ctx.contentResolver

        val collection = when (kind) {
            "audio" -> MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
            "image" -> MediaStore.Images.Media.EXTERNAL_CONTENT_URI
            else -> MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        }
        val relative = when (kind) {
            "audio" -> Environment.DIRECTORY_MUSIC + "/万象盒"
            "image" -> Environment.DIRECTORY_PICTURES + "/万象盒"
            else -> Environment.DIRECTORY_MOVIES + "/万象盒"
        }

        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, displayName)
            put(MediaStore.MediaColumns.MIME_TYPE, mime)
            put(MediaStore.MediaColumns.RELATIVE_PATH, relative)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri = resolver.insert(collection, values) ?: throw ParseError("无法写入媒体库")
        resolver.openOutputStream(uri)?.use { out ->
            src.inputStream().use { input -> input.copyTo(out) }
        } ?: throw ParseError("打开输出流失败")

        val done = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
        resolver.update(uri, done, null, null)
        return "$relative/$displayName"
    }

    /** 文档类（PDF / 文本）写到 Download/万象盒，同样不需要存储权限 */
    fun saveDoc(displayName: String, mime: String, src: File): String {
        val ctx = App.ctx
        val resolver = ctx.contentResolver
        val relative = Environment.DIRECTORY_DOWNLOADS + "/万象盒"
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, displayName)
            put(MediaStore.MediaColumns.MIME_TYPE, mime)
            put(MediaStore.MediaColumns.RELATIVE_PATH, relative)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            ?: throw ParseError("无法写入下载目录")
        resolver.openOutputStream(uri)?.use { out ->
            src.inputStream().use { input -> input.copyTo(out) }
        } ?: throw ParseError("打开输出流失败")
        val done = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
        resolver.update(uri, done, null, null)
        return "$relative/$displayName"
    }
}
