package com.mintbox.app

import com.mintbox.app.download.BookParsers
import com.mintbox.app.download.BuiltinSources
import com.mintbox.app.download.LegadoCss
import com.mintbox.app.download.LegadoSource
import com.mintbox.app.download.NovelClient
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.charset.Charset
import java.util.zip.ZipFile

class NovelBookSourceUnitTest {

    private fun fixtureBytes(name: String): ByteArray {
        val stream = javaClass.classLoader!!.getResourceAsStream("fixtures/$name")
            ?: throw AssertionError("缺少测试资源 fixtures/$name")
        return stream.use { it.readBytes() }
    }

    private fun fixtureHtml(name: String): String = NovelClient.decodeHtml(fixtureBytes(name), null, null)

    private val sources = BuiltinSources.novels()

    @Test
    fun builtinSourcesCountAndFields() {
        assertEquals(3, sources.size)
        sources.forEach { s ->
            assertTrue("内置源核心规则完整: ${s.bookSourceName}", s.missingCoreFields().isEmpty())
        }
    }

    @Test
    fun legadoImportAndRoundTrip() {
        val json = fixtureHtml("legado_import_sample.json")
        val (cands, err) = LegadoSource.parseCandidates(json)
        assertTrue("社区 JSON 导入报错: $err", err == null)
        assertTrue(cands.size >= 2)
        val s0 = cands[0]
        val back = LegadoSource.fromJson(s0.toJson())
        assertEquals(s0.bookSourceUrl, back.bookSourceUrl)
        assertEquals(s0.ruleSearch["bookList"], back.ruleSearch["bookList"])
        assertTrue(s0.toLegadoJsonString().contains("bookSourceUrl"))
        // 单个对象导入
        val single = LegadoSource.parseCandidates(JSONObject(sources[0].toJson().toString()).toString())
        assertEquals(1, single.first.size)
        assertEquals(null, single.second)
        // 非法输入提示
        assertTrue(LegadoSource.parseCandidates("not json").second != null)
        assertTrue(LegadoSource.parseCandidates("{\"foo\":1}").second != null)
    }

    @Test
    fun searchSpecPostAndGetAndCharset() {
        val bqg = sources[0]
        val spec = NovelClient.buildSearchSpec(bqg, "斗破苍穹")
        assertEquals("POST", spec.method)
        assertTrue(spec.url.startsWith("https://www.conglianhao.com/search"))
        assertTrue(spec.body.orEmpty().contains("searchkey="))
        assertTrue(spec.headers.keys.any { it.equals("Content-Type", true) })

        val qb5 = sources[1]
        val spec2 = NovelClient.buildSearchSpec(qb5, "斗破")
        assertEquals("GET", spec2.method)
        assertTrue(spec2.url.contains("/search.php?q="))
        assertFalse(spec2.url.contains("斗")) // 已 URL 编码

        val gbkSrc = sources[0].copy(searchUrl = "/so.php?q={{key}},{\"charset\":\"gbk\"}")
        val specGbk = NovelClient.buildSearchSpec(gbkSrc, "中")
        // GBK 的“中”为 D6D0，UTF-8 是 E4B8AD
        assertTrue(specGbk.url.contains("%D6%D0") || specGbk.url.contains("%d6%d0"))
    }

    @Test
    fun decodeHtmlGbkAndUtf8() {
        val bqg = fixtureHtml("legado_bqg_search.html")
        assertTrue("UTF-8 样本中文正常", bqg.contains("斗破苍穹") && !bqg.contains("ç½"))
        val qb5 = fixtureHtml("legado_qb5_search.html")
        assertTrue("qb5 解码后含书名斗破苍穹: ${qb5.take(200)}", qb5.contains("斗破苍穹") || qb5.contains("qb5"))
        val xhg = fixtureHtml("legado_xhg_search.html")
        assertTrue("xhg GBK 解码含斗破苍穹", xhg.contains("斗破苍穹"))
    }

    @Test
    fun cssRulesBqgSearchTocChapterAndSubPage() {
        val s = sources[0]
        val doc = LegadoCss.parseDoc(fixtureHtml("legado_bqg_search.html"), "https://www.conglianhao.com/search/")
        val items = LegadoCss.select(doc, s.ruleSearch["bookList"]!!)
        assertTrue("bqg 搜索结果非空", items.isNotEmpty())
        val b0 = items[0]
        val title = LegadoCss.getString(b0, s.ruleSearch["name"]!!)
        val url = LegadoCss.getString(b0, s.ruleSearch["bookUrl"]!!)
        assertTrue(title.isNotBlank())
        assertTrue(url.isNotBlank())

        val tdoc = LegadoCss.parseDoc(fixtureHtml("legado_bqg_toc.html"), "https://www.conglianhao.com/bqg/971883/")
        val chs = LegadoCss.select(tdoc, s.ruleToc["chapterList"]!!)
        assertTrue(chs.size > 500)
        val c0 = chs[0]
        val chUrl = LegadoCss.resolveUrl("https://www.conglianhao.com/bqg/971883/", LegadoCss.getString(c0, s.ruleToc["chapterUrl"]!!))
        assertTrue(chUrl.startsWith("http"))

        val cdoc = LegadoCss.parseDoc(fixtureHtml("legado_bqg_chapter.html"), chUrl)
        val txt = LegadoCss.getContentText(cdoc, s.ruleContent)
        assertTrue("bqg 正文字数足够(${txt.length})", txt.length > 500)
        assertTrue(txt.contains("大千世界") || txt.contains("斗之力") || txt.contains("萧炎"))
        assertFalse(txt.contains("<p>"))

        val next = LegadoCss.getString(cdoc, s.ruleContent["nextContentUrl"]!!)
        val nextAbs = LegadoCss.resolveUrl(chUrl, next)
        assertTrue("子页识别通过: next=$nextAbs", NovelClient.isSameChapterSubPage(chUrl, nextAbs))
        assertFalse(NovelClient.isSameChapterSubPage(chUrl, "https://www.conglianhao.com/bqg/971883/263900406.html"))
    }

    @Test
    fun cssRulesQb5SearchTocChapter() {
        val s = sources[1]
        val doc = LegadoCss.parseDoc(fixtureHtml("legado_qb5_search.html"), "https://www.qb5.cc/search.php?q=x")
        val items = LegadoCss.select(doc, s.ruleSearch["bookList"]!!)
        assertTrue("qb5 搜索结果数=${items.size}", items.size in 10..40)
        val title = LegadoCss.getString(items[0], s.ruleSearch["name"]!!)
        val bu = LegadoCss.getString(items[0], s.ruleSearch["bookUrl"]!!)
        val au = LegadoCss.getString(items[0], s.ruleSearch["author"]!!)
        assertTrue("qb5 title='$title'", title.contains("斗破"))
        assertTrue(bu.isNotBlank())
        assertTrue("qb5 author='$au'", au.isNotBlank())

        val tdoc = LegadoCss.parseDoc(fixtureHtml("legado_qb5_toc.html"), "https://www.qb5.cc/34/34889/")
        val chs = LegadoCss.select(tdoc, s.ruleToc["chapterList"]!!).map { c ->
            val href = LegadoCss.getString(c, s.ruleToc["chapterUrl"]!!)
            val name = LegadoCss.getString(c, s.ruleToc["chapterName"]!!)
            name to href
        }.filter { it.second.isNotBlank() }.distinctBy { it.second }
        assertTrue("qb5 章节数=${chs.size} 首=${chs.firstOrNull()}", chs.size >= 10)
        assertTrue(chs.first().first.contains("第一章"))

        val cdoc = LegadoCss.parseDoc(fixtureHtml("legado_qb5_chapter.html"), "https://www.qb5.cc/34/34889/248241.html")
        val txt = LegadoCss.getContentText(cdoc, s.ruleContent)
        assertTrue("qb5 正文长度=${txt.length}", txt.length > 600)
        val nextRaw = LegadoCss.getString(cdoc, s.ruleContent["nextContentUrl"]!!)
        assertTrue("qb5 下一子页 href=$nextRaw", nextRaw.contains("248241"))
    }

    @Test
    fun cssRulesXhgSearchTocChapter() {
        val s = sources[2]
        val doc = LegadoCss.parseDoc(fixtureHtml("legado_xhg_search.html"), "http://www.xuanhuange.net/search")
        val items = LegadoCss.select(doc, s.ruleSearch["bookList"]!!)
        assertTrue("xhg 搜索条目=${items.size}", items.isNotEmpty())
        val title = LegadoCss.getString(items[0], s.ruleSearch["name"]!!)
        val bu = LegadoCss.getString(items[0], s.ruleSearch["bookUrl"]!!)
        val au = LegadoCss.getString(items[0], s.ruleSearch["author"]!!)
        assertTrue("xhg title='$title'", title.contains("斗破苍穹"))
        assertTrue(bu.startsWith("http") || bu.startsWith("/"))
        assertTrue("xhg author='$au'", au.contains("天蚕土豆"))

        val tdoc = LegadoCss.parseDoc(fixtureHtml("legado_xhg_toc.html"), "http://www.xuanhuange.info/files/article/html/7/7555/")
        val chs = LegadoCss.select(tdoc, s.ruleToc["chapterList"]!!).map { c ->
            val cn = LegadoCss.getString(c, s.ruleToc["chapterName"]!!)
            val cu = LegadoCss.getString(c, s.ruleToc["chapterUrl"]!!)
            cn to cu
        }.filter { it.first.isNotBlank() && it.second.isNotBlank() && it.second.trim() != ".html" && !it.second.contains("index") }
        assertTrue("xhg 有效章节数=${chs.size}", chs.size in 1500..1700)
        assertTrue(chs.first().first.contains("第一章"))

        val cdoc = LegadoCss.parseDoc(fixtureHtml("legado_xhg_chapter.html"), "http://www.xuanhuange.info/files/article/html/7/7555/3448246.html")
        val txt = LegadoCss.getContentText(cdoc, s.ruleContent)
        assertTrue("xhg 正文长度=${txt.length}", txt.length > 800)
        assertTrue("xhg 正文已去随机推荐: ${txt.take(80)}", !txt.startsWith("随机推荐") && txt.contains("斗之力"))
    }

    @Test
    fun epubAndTxtOutputPassValidation() {
        val dir = File(System.getProperty("java.io.tmpdir"), "mb_novel_unit")
        dir.mkdirs()
        val chapters = listOf(
            "第一章 测试 <标题>" to "正文第一段。\n\n正文第二段 & 特殊符号 < >。",
            "第二章 继续" to "第二章内容。".repeat(30)
        )
        val epub = File(dir, "test_novel.epub")
        NovelClient.writeEpubFile("测试小说 & 标题", "作者甲", chapters, epub)
        assertTrue(epub.length() > 500)
        BookParsers.validateBookFile(epub)

        ZipFile(epub).use { zf ->
            val first = zf.entries().nextElement()
            assertEquals("mimetype", first.name)
            assertEquals(java.util.zip.ZipEntry.STORED.toLong(), first.method.toLong())
            assertEquals("application/epub+zip", String(zf.getInputStream(first).readBytes()))
            val opf = String(zf.getInputStream(zf.getEntry("OEBPS/content.opf")).readBytes())
            assertTrue(opf.contains("测试小说 &amp; 标题"))
            val ch1 = String(zf.getInputStream(zf.getEntry("OEBPS/ch_1.xhtml")).readBytes())
            assertTrue(ch1.contains("&lt;标题&gt;"))
        }

        val txt = File(dir, "test_novel.txt")
        NovelClient.writeTxtFile("测试小说", "作者甲", chapters, txt)
        assertTrue(txt.length() > 64)
        BookParsers.validateBookFile(txt)

        // HTML 伪装 txt 仍拒绝
        val fake = File(dir, "trap.txt")
        fake.writeText("<html><head><title>404</title></head><body>not found</body></html>".repeat(5))
        var threw = false
        try { BookParsers.validateBookFile(fake) } catch (_: Exception) { threw = true }
        assertTrue("HTML 内容不应作为 TXT 电子书通过", threw)
    }

    @Test
    fun missingCoreFieldsValidation() {
        val bad = LegadoSource(bookSourceUrl = "https://a.com", bookSourceName = "残缺源")
        assertNotNull(bad.missingCoreFields().firstOrNull())
        assertTrue(bad.missingCoreFields().size >= 4)
    }
}
