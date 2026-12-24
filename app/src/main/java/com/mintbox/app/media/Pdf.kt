package com.mintbox.app.media

import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import java.io.File
import java.io.FileOutputStream

/** 文档互转：图片 → PDF、文本 → PDF、PDF → 图片 */
object PdfKit {

    private const val A4_W = 595
    private const val A4_H = 842

    fun imagesToPdf(images: List<File>, dst: File, margin: Float = 24f, onProgress: (Float) -> Unit = {}) {
        if (dst.exists()) dst.delete()
        val doc = PdfDocument()
        try {
            images.forEachIndexed { i, f ->
                val bmp = ImgConv.decode(f, 3000)
                try {
                    val landscape = bmp.width > bmp.height
                    val pw = if (landscape) A4_H else A4_W
                    val ph = if (landscape) A4_W else A4_H
                    val page = doc.startPage(PdfDocument.PageInfo.Builder(pw, ph, i + 1).create())
                    val c = page.canvas
                    c.drawColor(Color.WHITE)
                    val availW = pw - margin * 2
                    val availH = ph - margin * 2
                    val s = minOf(availW / bmp.width, availH / bmp.height)
                    val dw = bmp.width * s
                    val dh = bmp.height * s
                    val left = (pw - dw) / 2f
                    val top = (ph - dh) / 2f
                    c.drawBitmap(
                        bmp, null,
                        RectF(left, top, left + dw, top + dh),
                        Paint(Paint.FILTER_BITMAP_FLAG)
                    )
                    doc.finishPage(page)
                } finally {
                    bmp.recycle()
                }
                onProgress((i + 1f) / images.size)
            }
            FileOutputStream(dst).use { doc.writeTo(it) }
        } finally {
            doc.close()
        }
        if (dst.length() <= 0) throw IllegalStateException("PDF 生成为空")
    }

    fun textToPdf(text: String, dst: File) {
        if (dst.exists()) dst.delete()
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 11f
            color = Color.BLACK
        }
        val margin = 40f
        val lineH = 17f
        val maxW = A4_W - margin * 2
        val maxLines = ((A4_H - margin * 2) / lineH).toInt()

        val lines = mutableListOf<String>()
        text.replace("\r\n", "\n").split("\n").forEach { raw ->
            if (raw.isEmpty()) {
                lines.add("")
            } else {
                var cur = StringBuilder()
                for (ch in raw) {
                    if (paint.measureText(cur.toString() + ch) > maxW && cur.isNotEmpty()) {
                        lines.add(cur.toString())
                        cur = StringBuilder()
                    }
                    cur.append(ch)
                }
                lines.add(cur.toString())
            }
        }

        val doc = PdfDocument()
        try {
            var pageNo = 1
            var idx = 0
            while (idx < lines.size || pageNo == 1) {
                val page = doc.startPage(PdfDocument.PageInfo.Builder(A4_W, A4_H, pageNo).create())
                val c = page.canvas
                c.drawColor(Color.WHITE)
                var y = margin + 12f
                var count = 0
                while (idx < lines.size && count < maxLines) {
                    c.drawText(lines[idx], margin, y, paint)
                    idx++
                    count++
                    y += lineH
                }
                doc.finishPage(page)
                pageNo++
                if (idx >= lines.size) break
            }
            FileOutputStream(dst).use { doc.writeTo(it) }
        } finally {
            doc.close()
        }
        if (dst.length() <= 0) throw IllegalStateException("PDF 生成为空")
    }

    fun pageCount(src: File): Int {
        val pfd = open(src)
        val r = PdfRenderer(pfd)
        return try {
            r.pageCount
        } finally {
            runCatching { r.close() }
            runCatching { pfd.close() }
        }
    }

    private fun open(src: File): ParcelFileDescriptor =
        ParcelFileDescriptor.open(src, ParcelFileDescriptor.MODE_READ_ONLY)

    /** PDF 逐页渲染成图片，保存到 outDir，返回生成的文件 */
    fun pdfToImages(
        src: File,
        outDir: File,
        base: String,
        target: ImageTarget,
        from: Int,
        to: Int,
        scale: Float,
        onProgress: (Float) -> Unit = {}
    ): List<File> {
        val pfd = open(src)
        val out = mutableListOf<File>()
        val renderer = PdfRenderer(pfd)
        try {
            val start = from.coerceIn(1, renderer.pageCount)
            val end = to.coerceIn(start, renderer.pageCount)
            var done = 0
            for (i in start..end) {
                val p = renderer.openPage(i - 1)
                try {
                    val w = (p.width * scale).toInt().coerceAtLeast(1)
                    val h = (p.height * scale).toInt().coerceAtLeast(1)
                    val bmp = android.graphics.Bitmap.createBitmap(
                        w, h, android.graphics.Bitmap.Config.ARGB_8888
                    )
                    bmp.eraseColor(Color.WHITE)
                    p.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    val f = File(outDir, "${base}_第${i}页.${target.ext}")
                    ImgConv.compress(bmp, target, f)
                    bmp.recycle()
                    out.add(f)
                } finally {
                    runCatching { p.close() }
                }
                done++
                onProgress(done.toFloat() / (end - start + 1))
            }
        } finally {
            runCatching { renderer.close() }
            runCatching { pfd.close() }
        }
        if (out.isEmpty()) throw IllegalStateException("没有渲染出任何页面")
        return out
    }
}
