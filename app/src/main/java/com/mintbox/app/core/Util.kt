package com.mintbox.app.core

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

object Dates {
    private val ymFmt = SimpleDateFormat("yyyy-MM", Locale.CHINA)
    private val dayFmt = SimpleDateFormat("M月d日", Locale.CHINA)
    private val fullFmt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.CHINA)
    private val hmFmt = SimpleDateFormat("HH:mm", Locale.CHINA)
    private val weekFmt = SimpleDateFormat("EEE", Locale.CHINA)
    private val stampFmt = SimpleDateFormat("yyyyMMdd", Locale.CHINA)

    /** 20261224 这种日期戳，用于下载文件命名 */
    fun stamp(t: Long = System.currentTimeMillis()): String = stampFmt.format(Date(t))

    fun monthKey(t: Long = System.currentTimeMillis()): String = ymFmt.format(Date(t))

    fun monthStart(key: String): Long {
        val p = key.split("-")
        val c = Calendar.getInstance()
        c.clear()
        c.set(p[0].toInt(), p[1].toInt() - 1, 1, 0, 0, 0)
        return c.timeInMillis
    }

    fun monthEnd(key: String): Long {
        val c = Calendar.getInstance()
        c.timeInMillis = monthStart(key)
        c.add(Calendar.MONTH, 1)
        return c.timeInMillis
    }

    fun shiftMonth(key: String, delta: Int): String {
        val c = Calendar.getInstance()
        c.timeInMillis = monthStart(key)
        c.add(Calendar.MONTH, delta)
        return ymFmt.format(Date(c.timeInMillis))
    }

    fun day(t: Long): String = dayFmt.format(Date(t))
    fun week(t: Long): String = weekFmt.format(Date(t))
    fun full(t: Long): String = fullFmt.format(Date(t))
    fun hm(t: Long): String = hmFmt.format(Date(t))

    fun dayStart(t: Long): Long {
        val c = Calendar.getInstance()
        c.timeInMillis = t
        c.set(Calendar.HOUR_OF_DAY, 0)
        c.set(Calendar.MINUTE, 0)
        c.set(Calendar.SECOND, 0)
        c.set(Calendar.MILLISECOND, 0)
        return c.timeInMillis
    }
}

object Money {
    /** 分 -> "12.34"（不带千分位） */
    fun plain(cents: Long): String = String.format(Locale.CHINA, "%.2f", cents / 100.0)

    /** 分 -> "1,234.56" */
    fun group(cents: Long): String = String.format(Locale.CHINA, "%,.2f", cents / 100.0)

    /** 分 -> "1,234" 或 "1,234.5"：整数不带小数，用于日历格子等窄空间 */
    fun short(cents: Long): String =
        if (cents % 100L == 0L) String.format(Locale.CHINA, "%,d", cents / 100)
        else String.format(Locale.CHINA, "%,.1f", cents / 100.0)

    /** "12.3" -> 1230；非法输入返回 null */
    fun parse(text: String): Long? {
        val t = text.trim().replace(",", "")
        if (t.isEmpty() || t == ".") return null
        return try {
            BigDecimal(t).movePointRight(2).setScale(0, RoundingMode.HALF_UP).toLong()
        } catch (e: Exception) {
            null
        }
    }
}

fun fmtSize(bytes: Long): String {
    if (bytes <= 0L) return "0 B"
    val kb = bytes / 1024.0
    return when {
        kb < 1024 -> String.format(Locale.CHINA, "%.0f KB", kb)
        kb < 1024 * 1024 -> String.format(Locale.CHINA, "%.1f MB", kb / 1024)
        else -> String.format(Locale.CHINA, "%.2f GB", kb / 1024 / 1024)
    }
}

fun safeName(raw: String, max: Int = 60): String {
    val cleaned = raw.replace(Regex("[\\\\/:*?\"<>|\\r\\n\\t]"), "_").trim().trim('.').trim()
    val base = if (cleaned.isEmpty()) "mintbox" else cleaned
    return if (base.length > max) base.substring(0, max) else base
}

/**
 * 清洗文件名里的非法字符（保留扩展名，超长时截断主干）。
 *
 * 与 [safeName] 的区别：这里不动前导/尾随点号、不加兜底名，解析器拿它拼「标题 + 扩展名」，
 * 兜底由调用方决定。移植自 YunX（云析，AGPL-3.0）的 `DownloadPathPolicy.sanitizeName`。
 */
fun sanitizeFileName(name: String): String {
    var cleaned = name
        .replace(Regex("[\\\\/:*?\"<>|\\x00-\\x1f]"), "_")
        .trim()
    if (cleaned.length > 120) {
        val ext = cleaned.substringAfterLast('.', "").take(10)
        val base = cleaned.substringBeforeLast('.').take(100)
        cleaned = if (ext.isNotBlank() && ext != cleaned) "$base.$ext" else cleaned.take(120)
    }
    return cleaned
}
