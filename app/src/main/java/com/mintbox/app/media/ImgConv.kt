package com.mintbox.app.media

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.File

enum class ImageTarget(val label: String, val ext: String, val mime: String) {
    JPG("JPG", "jpg", "image/jpeg"),
    PNG("PNG", "png", "image/png"),
    WEBP("WEBP", "webp", "image/webp")
}

object ImgConv {

    /** 太大就先缩小，避免 OOM */
    fun decode(f: File, maxDim: Int = 4096): Bitmap {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(f.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) throw IllegalStateException("图片解码失败")
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / sample > maxDim) sample *= 2
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        return BitmapFactory.decodeFile(f.absolutePath, opts)
            ?: throw IllegalStateException("图片解码失败")
    }

    fun compress(bmp: Bitmap, target: ImageTarget, dst: File, quality: Int = 92) {
        if (dst.exists()) dst.delete()
        val format = when (target) {
            ImageTarget.JPG -> Bitmap.CompressFormat.JPEG
            ImageTarget.PNG -> Bitmap.CompressFormat.PNG
            ImageTarget.WEBP -> Bitmap.CompressFormat.WEBP_LOSSY
        }
        dst.outputStream().use { out ->
            if (!bmp.compress(format, quality, out)) throw IllegalStateException("编码失败")
        }
    }

    fun convert(src: File, target: ImageTarget, dst: File) {
        val bmp = decode(src)
        try {
            compress(bmp, target, dst)
        } finally {
            bmp.recycle()
        }
        if (dst.length() <= 0) throw IllegalStateException("输出为空")
    }
}
