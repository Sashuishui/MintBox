package com.mintbox.app.download

import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import org.jsoup.nodes.Node
import org.jsoup.nodes.TextNode
import org.jsoup.select.Elements
import java.net.URL

/**
 * Legado（阅读）书源 CSS 规则解析器（基于 jsoup，纯 JVM 可单测）。
 * 支持：
 * - `@` 链式选择（`tag.div`、`class.item`、`id.main`、原生 CSS 如 `#list li` / `[property="og:title"]`）
 * - 末尾属性提取：`@text`、`@textNodes`、`@href`、`@src`、`@content`、`@html` 等
 * - 简写属性规则（作用在当前元素自身）：`"href"`、`"text"`、`"src"`、`"content"`、`"html"`
 * - `text.关键词` 文本定位（如 `nextContentUrl: "text.下一页@href"`）
 * - 下标与排除：`.0`、`.-1`、`!0`（如 `tag.a.0@href`、`li!0`）
 * - 逻辑组合：`||` 回退、`&&` 拼接、`%%` 交错合并
 * - `##正则##替换`（兼容 Legado 的 `###` 结束标记；忽略 `@js:` 开头的动态脚本替换，避免不安全脚本）
 */
object LegadoCss {

    private val attrNames = setOf(
        "text", "textNodes", "href", "src", "html", "all", "data", "content", "data-src", "alt", "value"
    )

    /** 在引号与方括号/圆括号外切分规则串 */
    fun splitOutside(s: String, delim: String): List<String> {
        val out = mutableListOf<String>()
        var depthSq = 0
        var depthRd = 0
        var quote: Char? = null
        var start = 0
        var i = 0
        while (i < s.length) {
            val ch = s[i]
            if (quote != null) {
                if (ch == quote) quote = null
            } else {
                when (ch) {
                    '\'', '"' -> quote = ch
                    '[' -> depthSq++
                    ']' -> depthSq = (depthSq - 1).coerceAtLeast(0)
                    '(' -> depthRd++
                    ')' -> depthRd = (depthRd - 1).coerceAtLeast(0)
                }
            }
            if (quote == null && depthSq == 0 && depthRd == 0 && s.startsWith(delim, i)) {
                out.add(s.substring(start, i))
                i += delim.length
                start = i
                continue
            }
            i++
        }
        out.add(s.substring(start))
        return out
    }

    private fun splitTop(rule: String): List<String> = splitOutside(rule, "##")

    private fun applyRegexTail(value: String, regexPart: String): String {
        val trimmed = regexPart.trimEnd('#')
        if (trimmed.startsWith("@js") || trimmed.startsWith("js:")) return value
        val segs = splitOutside(trimmed, "##")
        val pattern = segs.firstOrNull()?.trim().orEmpty()
        val repl = if (segs.size >= 2) segs[1] else ""
        if (pattern.isEmpty()) return value
        return runCatching { Regex(pattern).replace(value, repl) }.getOrDefault(value)
    }

    data class SegSpec(val css: String?, val textFilter: String?, val index: Int?, val exclude: Int?)

    private fun parseSeg(rawSeg: String): SegSpec {
        var seg = rawSeg.trim()
        var exclude: Int? = null
        if ("!" in seg && !seg.contains("[")) {
            val parts = seg.split("!")
            seg = parts[0]
            exclude = parts.getOrNull(1)?.trim()?.toIntOrNull()
        }
        if (seg.startsWith("@css:")) return SegSpec(seg.removePrefix("@css:").trim(), null, null, exclude)
        if (seg.startsWith("css:")) return SegSpec(seg.removePrefix("css:").trim(), null, null, exclude)

        // text.xxx 文本包含选择（非末尾 @text 属性）
        if (seg.startsWith("text.") && seg.length > 5) {
            return SegSpec(null, seg.removePrefix("text."), null, exclude)
        }

        var index: Int? = null
        val mIdx = Regex("""\.(-?\d+)$""").find(seg)
        if (mIdx != null) {
            // 区分 class.foo.0 与 .foo.0 中的数字下标
            val head = seg.substring(0, mIdx.range.first)
            val headLooksLikeSel = head.matches(Regex("""^(tag\.[\w-]+|class\.[\w-]+|id\.[\w-]+|[a-zA-Z][\w-]*|\.[\w-]+|#[\w-]+)$"""))
            if (headLooksLikeSel) {
                index = mIdx.groupValues[1].toIntOrNull()
                seg = head
            }
        }

        val css: String = when {
            seg.startsWith("tag.") -> seg.removePrefix("tag.").let { if (it.contains(' ')) "tag." + it else it }
            seg.startsWith("class.") -> {
                val c = seg.removePrefix("class.").trim().replace(' ', '.')
                if ('.' in c && !c.startsWith('.')) ".$c" else ".$c"
            }
            seg.startsWith("id.") -> "#" + seg.removePrefix("id.").trim()
            else -> seg
        }
        return SegSpec(css, null, index, exclude)
    }

    private fun pickIndex(list: List<Element>, idx: Int): List<Element> {
        val i = if (idx >= 0) idx else list.size + idx
        return if (i in list.indices) listOf(list[i]) else emptyList()
    }

    private fun selectByCss(cur: List<Element>, css: String, index: Int?, exclude: Int?): List<Element> {
        val out = ArrayList<Element>()
        for (el in cur) {
            val found = runCatching { el.select(css) }.getOrElse { Elements() }
            var step: List<Element> = found.toList()
            if (exclude != null && exclude in step.indices) {
                step = step.toMutableList().apply { removeAt(exclude) }
            }
            if (index != null) step = pickIndex(step, index)
            for (e in step) if (e !in out) out.add(e)
        }
        return out
    }

    private fun selectByText(cur: List<Element>, kw: String): List<Element> {
        val out = ArrayList<Element>()
        for (el in cur) {
            val pool: List<Element> = if (el.tagName() == "body" || el.tagName() == "html" || el.childrenSize() > 0) {
                el.select("*").toList()
            } else listOf(el)
            // 只选“最深层仍含目标文本”的叶子级节点，避免选中整页容器
            val matches = pool.filter { e ->
                val t = e.text()
                t.contains(kw) && e.children().none { c -> c.text().contains(kw) }
            }
            // 若所有候选都是 <a> 以外的更小元素，优先返回可点击链接父节点
            val refined = matches.map { m -> if (m.tagName() == "a") m else m.closest("a") ?: m }.distinct()
            for (e in refined) if (e !in out) out.add(e)
        }
        return out
    }

    /** 获取元素列表（用于 bookList、chapterList 等列表规则） */
    fun select(root: Element, ruleRaw: String): List<Element> {
        val rule = splitTop(ruleRaw).first().trim()
        if (rule.isEmpty()) return listOf(root)
        // && 分支合并
        val andParts = splitOutside(rule, "&&").map { it.trim() }.filter { it.isNotEmpty() }
        if (andParts.size > 1) {
            val out = ArrayList<Element>()
            for (p in andParts) {
                for (e in select(root, p)) if (e !in out) out.add(e)
            }
            return out
        }
        // || 取第一个非空分支
        for (alt in splitOutside(rule, "||")) {
            val a = alt.trim()
            if (a.isEmpty()) continue
            var cur = listOf(root)
            val parts = splitOutside(a, "@")
            for ((si, rawSeg) in parts.withIndex()) {
                val seg = rawSeg.trim()
                if (seg.isEmpty()) continue
                if (si == parts.lastIndex && seg in attrNames) break
                val spec = parseSeg(seg)
                cur = if (spec.textFilter != null) {
                    selectByText(cur, spec.textFilter).let { lst ->
                        spec.exclude?.let { ex -> lst.filterIndexed { i, _ -> i != ex } } ?: lst
                    }
                } else {
                    selectByCss(cur, spec.css ?: seg, spec.index, spec.exclude)
                }
                if (cur.isEmpty()) break
            }
            if (cur.isNotEmpty()) return cur
        }
        return emptyList()
    }

    private fun attrOf(e: Element, attr: String): String = when (attr) {
        "text" -> e.text().trim()
        "textNodes" -> e.textNodes().map { it.text().trim() }.filter { it.isNotEmpty() }.joinToString("\n")
        "html" -> e.html()
        "all" -> e.outerHtml()
        else -> e.attr(attr)
    }

    private fun evalAlt(node: Element, altRule: String): String {
        val segs = splitOutside(altRule, "@").map { it.trim() }.filter { it.isNotEmpty() }
        if (segs.isEmpty()) return ""
        var attr = "text"
        val elSegs: List<String>
        if (segs.size == 1 && segs[0] in attrNames) {
            attr = segs[0]
            elSegs = emptyList()
        } else {
            if (segs.last() in attrNames) attr = segs.last()
            elSegs = if (segs.last() in attrNames) segs.dropLast(1) else segs
        }
        var els = listOf(node)
        for (seg in elSegs) {
            val spec = parseSeg(seg)
            els = if (spec.textFilter != null) selectByText(els, spec.textFilter) else selectByCss(els, spec.css ?: seg, spec.index, spec.exclude)
            if (els.isEmpty()) return ""
        }
        val first = els.firstOrNull() ?: return ""
        return attrOf(first, attr).trim()
    }

    /** 提取字符串值（name、author、bookUrl、chapterUrl 等） */
    fun getString(node: Element, ruleRaw: String): String {
        val parts = splitTop(ruleRaw)
        val body = parts[0].trim()
        val regexPart = if (parts.size > 1) parts.drop(1).joinToString("##") else null
        if (body.isEmpty() && regexPart != null) return applyRegexTail("", regexPart)
        val out = run {
            for (alt in splitOutside(body, "||")) {
                val a = alt.trim()
                if (a.isEmpty()) continue
                val v = runCatching { evalAlt(node, a) }.getOrDefault("")
                if (v.isNotBlank()) return@run v
            }
            ""
        }
        return if (regexPart != null) applyRegexTail(out, regexPart) else out
    }

    /** 相对 URL 转绝对 URL */
    fun resolveUrl(baseUrl: String, link: String): String {
        val u = link.trim()
        if (u.isEmpty()) return ""
        if (u.startsWith("javascript:", true) || u.startsWith("data:", true)) return ""
        if (u.startsWith("//")) return "https:$u"
        return try {
            URL(URL(baseUrl), u).toExternalForm()
        } catch (_: Exception) {
            when {
                u.startsWith("http://") || u.startsWith("https://") -> u
                else -> {
                    val b = baseUrl.trimEnd('/')
                    "$b/${u.trimStart('/')}"
                }
            }
        }
    }

    private val blockTags = setOf(
        "p", "div", "li", "h1", "h2", "h3", "h4", "section", "article", "tr", "blockquote", "dd", "dt"
    )

    private fun renderNode(n: Node): String = when (n) {
        is TextNode -> n.text()
        is Element -> {
            val tag = n.tagName().lowercase()
            if (tag in setOf("script", "style", "noscript")) ""
            else if (tag == "br") "\n"
            else {
                val inner = buildString { for (c in n.childNodes()) append(renderNode(c)) }
                if (tag in blockTags) "\n$inner\n" else inner
            }
        }
        else -> ""
    }

    private fun cleanChapterText(raw: String): String {
        val lines = raw.replace(' ', ' ').split('\n')
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.matches(Regex("""^第\(\d+/\d+\)页$""")) }
        return lines.joinToString("\n")
    }

    /** 提取章节正文文本（按段落换行、清洗广告规则、拒绝执行 @js 脚本） */
    fun getContentText(doc: org.jsoup.nodes.Document, ruleContent: Map<String, String>): String {
        val contentRuleRaw = ruleContent["content"].orEmpty().ifBlank { "id.content" }
        val parts = splitTop(contentRuleRaw)
        val bodyRule = parts[0].trim()
        val regexPart = if (parts.size > 1) parts.drop(1).joinToString("##") else null
        val els = select(doc, bodyRule)
        var txt = els.joinToString("\n") { cleanChapterText(renderNode(it)) }.let { cleanChapterText(it) }

        // 支持正文字段内的 ##正则##替换
        if (regexPart != null) txt = applyRegexTail(txt, regexPart)

        // Legado replaceRegex：跳过 @js 动态脚本，仅应用纯正则替换
        val rr = ruleContent["replaceRegex"].orEmpty().trim()
        if (rr.isNotEmpty() && !rr.startsWith("@js") && !rr.startsWith("javascript", true)) {
            txt = runCatching { Regex(rr).replace(txt, "") }.getOrDefault(txt)
        }
        return txt.split('\n').map { it.trimEnd() }.filter { it.isNotBlank() }.joinToString("\n").trim()
    }

    fun parseDoc(html: String, baseUrl: String = ""): org.jsoup.nodes.Document =
        if (baseUrl.isNotBlank()) Jsoup.parse(html, baseUrl) else Jsoup.parse(html)
}
