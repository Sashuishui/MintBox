package com.mintbox.app.download

import org.json.JSONArray
import org.json.JSONObject

/**
 * 兼容 GitHub「阅读」（Legado，gedoor/legado 系）导出的书源 JSON 模型。
 * 只针对纯 CSS/文本规则进行解析执行；导入时保留原始 JSON 额外字段以便再次导出。
 */
data class LegadoSource(
    val bookSourceUrl: String,
    val bookSourceName: String,
    val bookSourceGroup: String = "",
    val bookSourceType: Int = 0,
    val searchUrl: String = "",
    val enabled: Boolean = true,
    val header: String? = null,
    val ruleSearch: Map<String, String> = emptyMap(),
    val ruleBookInfo: Map<String, String> = emptyMap(),
    val ruleToc: Map<String, String> = emptyMap(),
    val ruleContent: Map<String, String> = emptyMap(),
    val extraJson: JSONObject = JSONObject()
) {
    val uniqueKey: String get() = "legado:" + bookSourceUrl

    fun toJson(): JSONObject {
        val root = runCatching { JSONObject(extraJson.toString()) }.getOrElse { JSONObject() }
        root.put("bookSourceName", bookSourceName)
        root.put("bookSourceUrl", bookSourceUrl)
        if (bookSourceGroup.isNotBlank()) root.put("bookSourceGroup", bookSourceGroup)
        root.put("bookSourceType", bookSourceType)
        root.put("searchUrl", searchUrl)
        root.put("enabled", enabled)
        if (!header.isNullOrBlank()) root.put("header", header)
        root.put("ruleSearch", mapToObj(ruleSearch))
        root.put("ruleBookInfo", mapToObj(ruleBookInfo))
        root.put("ruleToc", mapToObj(ruleToc))
        root.put("ruleContent", mapToObj(ruleContent))
        return root
    }

    /** 导出为「阅读」兼容的 JSON 数组字符串 */
    fun toLegadoJsonString(): String = JSONArray().put(toJson()).toString(2)

    /** 书源缺少执行所需的核心规则时不能入库 */
    fun missingCoreFields(): List<String> {
        val miss = mutableListOf<String>()
        if (bookSourceName.isBlank()) miss.add("书源名称")
        if (bookSourceUrl.isBlank()) miss.add("书源网址")
        if (searchUrl.isBlank()) miss.add("搜索地址")
        if (ruleSearch["bookList"].isNullOrBlank()) miss.add("搜索结果列表规则")
        if (ruleToc["chapterList"].isNullOrBlank()) miss.add("章节目录规则")
        if (ruleContent["content"].isNullOrBlank()) miss.add("正文规则")
        return miss
    }

    companion object {
        private fun objToMap(o: JSONObject?): Map<String, String> {
            if (o == null) return emptyMap()
            val m = linkedMapOf<String, String>()
            val it = o.keys()
            while (it.hasNext()) {
                val k = it.next()
                val v = o.opt(k)
                m[k] = if (v is String) v else (v?.toString() ?: "")
            }
            return m
        }

        private fun mapToObj(m: Map<String, String>): JSONObject {
            val o = JSONObject()
            for ((k, v) in m) if (v.isNotBlank()) o.put(k, v)
            return o
        }

        fun fromJson(o: JSONObject): LegadoSource {
            val url = o.optString("bookSourceUrl").trim()
            val name = o.optString("bookSourceName").trim()
            return LegadoSource(
                bookSourceUrl = url,
                bookSourceName = name,
                bookSourceGroup = o.optString("bookSourceGroup", "").let { if (it == "null") "" else it },
                bookSourceType = o.optInt("bookSourceType", 0),
                searchUrl = o.optString("searchUrl", "").let { if (it == "null") "" else it.replace("\n", " ").replace("\r", " ") },
                enabled = o.optBoolean("enabled", true),
                header = o.optString("header").takeIf { it.isNotBlank() && it != "null" },
                ruleSearch = objToMap(o.optJSONObject("ruleSearch")),
                ruleBookInfo = objToMap(o.optJSONObject("ruleBookInfo")),
                ruleToc = objToMap(o.optJSONObject("ruleToc")),
                ruleContent = objToMap(o.optJSONObject("ruleContent")),
                extraJson = JSONObject(o.toString())
            )
        }

        /**
         * 解析「阅读」书源 JSON（支持单个 JSON 对象或导出的 JSON 数组），
         * 返回所有带 bookSourceUrl 的候选规则（核心字段校验由调用方展示/决定）。
         */
        fun parseCandidates(text: String): Pair<List<LegadoSource>, String?> {
            val t = text.trim()
            if (t.isEmpty()) return Pair(emptyList(), "内容为空，请粘贴书源 JSON")
            return try {
                if (t.startsWith("[")) {
                    val arr = JSONArray(t)
                    val out = mutableListOf<LegadoSource>()
                    for (i in 0 until arr.length()) {
                        val o = arr.optJSONObject(i) ?: continue
                        val s = runCatching { fromJson(o) }.getOrNull() ?: continue
                        if (s.bookSourceUrl.isNotBlank()) out.add(s)
                    }
                    if (out.isEmpty()) Pair(emptyList(), "JSON 数组中未找到书源对象（缺少 bookSourceUrl）")
                    else Pair(out, null)
                } else if (t.startsWith("{")) {
                    val o = JSONObject(t)
                    val s = fromJson(o)
                    if (s.bookSourceUrl.isBlank()) Pair(emptyList(), "JSON 对象缺少 bookSourceUrl 字段，不是「阅读」书源格式")
                    else Pair(listOf(s), null)
                } else {
                    Pair(emptyList(), "不是有效的 JSON（应以 [ 或 { 开头）")
                }
            } catch (e: Exception) {
                Pair(emptyList(), "JSON 解析失败：${e.message?.take(60) ?: "格式错误"}")
            }
        }
    }
}
