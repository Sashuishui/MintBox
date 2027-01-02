package com.mintbox.app.download

import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import org.json.JSONArray
import org.json.JSONObject

/**
 * 统一的书源列表条目：
 * - kind = "zlib"：Z-Library（官方 EAPI，镜像与账号沿用 Pref.zlibDomain / zlibUid 等）
 * - kind = "anna"：安娜的档案（镜像沿用 Pref.annasMirror）
 * - kind = "legado"：Legado CSS 规则小说书源（含内置笔趣阁小说、全本小说网、玄幻阁与用户自行添加的源）
 */
data class SourceEntry(
    val key: String,
    val kind: String,
    val name: String,
    val enabled: Boolean = true,
    val builtin: Boolean = false,
    val url: String = "",
    val legado: LegadoSource? = null
) {
    val kindLabel: String
        get() = when (kind) {
            "zlib" -> "电子书库"
            "anna" -> "电子书库"
            else -> "小说源 · EPUB/TXT"
        }

    fun toJson(): JSONObject {
        val o = JSONObject()
        o.put("key", key)
        o.put("kind", kind)
        o.put("name", name)
        o.put("enabled", enabled)
        o.put("builtin", builtin)
        o.put("url", url)
        legado?.let { o.put("legado", it.toJson()) }
        return o
    }

    companion object {
        fun fromJson(o: JSONObject): SourceEntry? {
            val kind = o.optString("kind").ifBlank { "legado" }
            val key = o.optString("key")
            if (key.isBlank()) return null
            val leg = o.optJSONObject("legado")?.let { runCatching { LegadoSource.fromJson(it) }.getOrNull() }
            if (kind == "legado" && leg == null) return null
            val name = when (kind) {
                "zlib" -> "Z-Library"
                "anna" -> "安娜的档案"
                else -> leg?.bookSourceName ?: o.optString("name").ifBlank { "自定义书源" }
            }
            val url = when (kind) {
                "zlib" -> Pref.zlibDomain
                "anna" -> Pref.annasMirror
                else -> leg?.bookSourceUrl ?: o.optString("url")
            }
            return SourceEntry(
                key = key,
                kind = kind,
                name = name,
                enabled = o.optBoolean("enabled", true),
                builtin = o.optBoolean("builtin", false),
                url = url,
                legado = leg?.copy(enabled = o.optBoolean("enabled", true))
            )
        }
    }
}

/**
 * 书源列表持久化仓库（仿「阅读」书源管理：左侧名称、右侧删除/修改、右上角添加、支持启停与恢复默认）。
 */
object BookSourceStore {

    var revision by mutableIntStateOf(0)
        private set

    @Volatile
    private var cache: List<SourceEntry>? = null

    private fun defaultEntries(): List<SourceEntry> {
        val list = mutableListOf<SourceEntry>()
        list.add(
            SourceEntry(
                key = "builtin:zlib",
                kind = "zlib",
                name = "Z-Library",
                enabled = true,
                builtin = true,
                url = Pref.zlibDomain
            )
        )
        list.add(
            SourceEntry(
                key = "builtin:anna",
                kind = "anna",
                name = "安娜的档案",
                enabled = true,
                builtin = true,
                url = Pref.annasMirror
            )
        )
        BuiltinSources.novels().forEach { s ->
            list.add(
                SourceEntry(
                    key = s.uniqueKey,
                    kind = "legado",
                    name = s.bookSourceName,
                    enabled = true,
                    builtin = true,
                    url = s.bookSourceUrl,
                    legado = s
                )
            )
        }
        return list
    }

    private fun persist(list: List<SourceEntry>) {
        val arr = JSONArray()
        list.forEach { arr.put(it.toJson()) }
        Pref.bookSourcesJson = arr.toString()
        cache = list
        revision++
    }

    @Synchronized
    fun all(): List<SourceEntry> {
        val c = cache
        if (c != null && Pref.bookSourcesInited) {
            // 每次同步最新 Z-Lib / Anna 镜像地址
            return c.map {
                when (it.kind) {
                    "zlib" -> it.copy(url = Pref.zlibDomain)
                    "anna" -> it.copy(url = Pref.annasMirror)
                    else -> it
                }
            }
        }
        if (!Pref.bookSourcesInited || Pref.bookSourcesJson.isBlank()) {
            val def = defaultEntries()
            Pref.bookSourcesInited = true
            persist(def)
            return def
        }
        val out = mutableListOf<SourceEntry>()
        runCatching {
            val arr = JSONArray(Pref.bookSourcesJson)
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val e = SourceEntry.fromJson(o)
                if (e != null) out.add(e)
            }
        }
        if (out.isEmpty() && Pref.bookSourcesJson != "[]") {
            val def = defaultEntries()
            persist(def)
            return def
        }
        cache = out
        return out.map {
            when (it.kind) {
                "zlib" -> it.copy(url = Pref.zlibDomain)
                "anna" -> it.copy(url = Pref.annasMirror)
                else -> it
            }
        }
    }

    fun enabled(): List<SourceEntry> = all().filter { it.enabled }

    fun find(key: String): SourceEntry? = all().firstOrNull { it.key == key }

    fun delete(key: String) {
        val next = all().filterNot { it.key == key }
        persist(next)
    }

    fun setEnabled(key: String, enabled: Boolean) {
        val next = all().map { e ->
            if (e.key == key) {
                e.legado?.let { lg -> return@map e.copy(enabled = enabled, legado = lg.copy(enabled = enabled)) }
                e.copy(enabled = enabled)
            } else e
        }
        persist(next)
    }

    fun saveZlib(enabled: Boolean, domain: String) {
        if (domain.trim().isNotBlank()) Pref.zlibDomain = domain.trim()
        val next = all().map { if (it.key == "builtin:zlib") it.copy(enabled = enabled, url = Pref.zlibDomain) else it }
        persist(next)
    }

    fun saveAnna(enabled: Boolean, mirror: String) {
        if (mirror.trim().isNotBlank()) Pref.annasMirror = mirror.trim()
        val next = all().map { if (it.key == "builtin:anna") it.copy(enabled = enabled, url = Pref.annasMirror) else it }
        persist(next)
    }

    /** 添加或修改 Legado 小说源；返回提示语 */
    fun upsertLegado(source: LegadoSource, originalKey: String? = null): String {
        val cur = all()
        val newEntry = SourceEntry(
            key = source.uniqueKey,
            kind = "legado",
            name = source.bookSourceName,
            enabled = source.enabled,
            builtin = cur.any { it.key == originalKey && it.builtin } && source.bookSourceUrl == (find(originalKey ?: "")?.url ?: source.bookSourceUrl),
            url = source.bookSourceUrl,
            legado = source.copy(enabled = source.enabled)
        )
        val out = cur.toMutableList()
        if (originalKey != null) {
            val idx = out.indexOfFirst { it.key == originalKey }
            // 去掉目标新 key 冲突的其他项（若改了 bookSourceUrl）
            out.removeAll { it.key == newEntry.key }
            if (idx >= 0 && idx <= out.size) {
                out.add(idx.coerceAtMost(out.size), newEntry)
                // 修正 removeAll 造成的原位置偏移：先删后插简化为整体替换即可
            } else {
                out.add(newEntry)
            }
        } else {
            val existIdx = out.indexOfFirst { it.key == newEntry.key }
            if (existIdx >= 0) out[existIdx] = newEntry else out.add(newEntry)
        }
        // 清理因 URL 改变遗留的旧条目
        val cleaned = out.distinctBy { it.key }
        persist(cleaned)
        val wasEdit = originalKey != null && cur.any { it.key == originalKey }
        val existedBefore = cur.any { it.key == newEntry.key }
        return when {
            wasEdit -> "书源「${source.bookSourceName}」已保存"
            existedBefore -> "书源「${source.bookSourceName}」已存在，已覆盖更新规则"
            else -> "已添加书源「${source.bookSourceName}」"
        }
    }

    data class ImportStat(val added: Int, val updated: Int, val skipped: Int)

    /** 导入 Legado 书源（自动跳过缺少搜索/目录/正文核心规则的条目） */
    fun importLegado(list: List<LegadoSource>): ImportStat {
        var added = 0
        var updated = 0
        var skipped = 0
        val cur = all().toMutableList()
        for (s0 in list) {
            val s = s0.copy(enabled = s0.enabled)
            if (s.missingCoreFields().isNotEmpty()) {
                skipped++
                continue
            }
            val entry = SourceEntry(
                key = s.uniqueKey,
                kind = "legado",
                name = s.bookSourceName,
                enabled = s.enabled,
                builtin = false,
                url = s.bookSourceUrl,
                legado = s
            )
            val idx = cur.indexOfFirst { it.key == entry.key }
            if (idx >= 0) {
                cur[idx] = entry
                updated++
            } else {
                cur.add(entry)
                added++
            }
        }
        persist(cur)
        return ImportStat(added, updated, skipped)
    }

    fun resetDefaults() {
        Pref.bookSourcesInited = true
        persist(defaultEntries())
    }

    /** 导出全部 Legado 类型书源为「阅读」标准 JSON 数组 */
    fun exportLegadoJson(): String {
        val arr = JSONArray()
        all().mapNotNull { it.legado }.forEach { arr.put(it.toJson()) }
        return arr.toString(2)
    }
}
