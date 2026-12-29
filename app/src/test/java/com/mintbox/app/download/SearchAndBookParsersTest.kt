package com.mintbox.app.download

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.File

class SearchAndBookParsersTest {

    private fun fixture(name: String): String {
        val res = javaClass.getResourceAsStream("/fixtures/$name")
        assertNotNull("fixture $name 不存在", res)
        return res!!.bufferedReader().use { it.readText() }
    }

    @Test
    fun biliRealSearch_parses20RealVideos() {
        val (list, err) = SearchParsers.parseBiliSearchJson(fixture("bili_search.json"))
        assertEquals(null, err)
        assertTrue("过滤无 BV 号推广卡后应不少于 15 条，实际 ${list.size}", list.size in 15..20)
        assertEquals(list.size, list.distinctBy { it.url }.size)
        val first = list.first()
        assertTrue(first.title.isNotBlank())
        assertTrue(!first.title.contains("<"))
        assertTrue(first.url.startsWith("https://www.bilibili.com/video/BV"))
        assertTrue(first.thumb.startsWith("https:"))
    }

    @Test
    fun bingImagesRealHtml_parses35OriginalImages() {
        val list = SearchParsers.parseBingImagesHtml(fixture("bing_images.html"))
        assertTrue("期望至少 30 张原图，实际 ${list.size}", list.size >= 30)
        assertTrue(list.all { it.url.startsWith("http") && it.isImage })
        assertTrue(list.any { it.title.contains("星空") })
    }

    @Test
    fun bingVideosRealHtml_parsesRealVideoLinksAndTitles() {
        val list = SearchParsers.parseBingVideosHtml(fixture("bing_videos.html"))
        assertTrue("期望至少 15 条视频，实际 ${list.size}", list.size >= 15)
        assertTrue(list.any { it.url.contains("bilibili.com/video/BV") })
        assertTrue(list.all { it.title.isNotBlank() })
    }

    @Test
    fun youtubeRealHtml_parsesVideoRenderersFromYtInitialData() {
        val list = SearchParsers.parseYoutubeSearchHtml(fixture("yt_search.html"))
        assertTrue("期望至少 10 条 YouTube 视频，实际 ${list.size}", list.size >= 10)
        val first = list.first()
        assertTrue(first.url.startsWith("https://www.youtube.com/watch?v="))
        assertTrue(first.thumb.contains("ytimg.com"))
        assertTrue(first.author.isNotBlank())
        assertTrue(first.meta.contains(":"))
    }

    @Test
    fun zlibRealAnonymousSearchJson_parsesBooksWithCoverAndHash() {
        val (list, err) = BookParsers.parseZlibSearchJson(fixture("zlib_search.json"), "https://z-lib.gd")
        assertEquals(null, err)
        assertTrue(list.size >= 10)
        val sanTi = list.first { it.title == "三体" }
        assertEquals("刘慈欣", sanTi.author)
        assertEquals("epub", sanTi.ext)
        assertTrue(sanTi.cover.endsWith(".jpg"))
        assertTrue(sanTi.hash.isNotBlank())
        assertTrue(sanTi.detailUrl.startsWith("https://"))
    }

    @Test
    fun zlibLoginAndFileJson_handlesSuccessAndAuthError() {
        val bad = BookParsers.parseZlibLoginJson("""{"success":0,"error":"Invalid credentials"}""")
        assertTrue(!bad.success && bad.error.contains("Invalid"))

        val ok = BookParsers.parseZlibLoginJson("""{"success":1,"user":{"id":12345,"remix_userkey":"abckey"}}""")
        assertTrue(ok.success && ok.uid == "12345" && ok.ukey == "abckey")

        val f = BookParsers.parseZlibFileJson("""{"success":1,"file":{"downloadLink":"https://cdn.example.com/a.epub"}}""")
        assertEquals("https://cdn.example.com/a.epub", f.first)
        val needLogin = BookParsers.parseZlibFileJson("""{"success":0,"error":"Please login"}""")
        assertEquals(null, needLogin.first)
    }

    @Test
    fun annasSampleHtml_parsesTitleAuthorPublisherMetaWithoutCrossCardBleed() {
        val list = BookParsers.parseAnnasSearchHtml(fixture("anna_search_sample.html"), "https://annas-archive.gd")
        assertEquals(2, list.size)
        val a = list[0]
        assertEquals("活着", a.title)
        assertEquals("余华", a.author)
        assertEquals("作家出版社", a.publisher)
        assertEquals("epub", a.ext)
        assertEquals("3.0MB", a.sizeText)
        assertEquals("2019", a.year)
        assertEquals("中文", a.language)
        assertEquals("https://annas-archive.gd/covers/111.jpg", a.cover)

        val b = list[1]
        assertEquals("Python Cookbook", b.title)
        assertEquals("David Beazley", b.author)
        assertEquals("pdf", b.ext)
        assertEquals("12.4MB", b.sizeText)
        assertEquals("英文", b.language)
    }

    @Test
    fun annasOfficialNoticeAndParkedAndChallenge_areClassifiedHonestly() {
        try {
            BookParsers.parseAnnasSearchHtml(fixture("anna_notice.html"), "https://annas-archive.gd")
            fail("官方停服公告应抛出 AnnaSiteStatusException(shutdown)")
        } catch (e: AnnaSiteStatusException) {
            assertEquals("shutdown", e.kind)
        }

        try {
            BookParsers.parseAnnasSearchHtml("<html><script src=\"https://assets.abovedomains.com/javascript/forsale.min.js\"></script></html>", "https://annas-archive.li")
            fail("停放域名应抛出 parked")
        } catch (e: AnnaSiteStatusException) {
            assertEquals("parked", e.kind)
        }

        val challenge = BookParsers.parseAnnasSearchHtml("<html><body>No results here</body></html>", "https://m.example.com")
        assertEquals(0, challenge.size)
    }

    @Test
    fun annasDetailLinks_extractsIpfsAndSlowPages() {
        val html = """<html><body>
            <a href="/slow_download/11111111111111111111111111111111/0/100">Slow</a>
            <a href="ipfs://bafybeigabcdef1234567890">IPFS</a>
        </body></html>"""
        val links = BookParsers.parseAnnasDetailLinks(html, "https://annas-archive.gd")
        assertEquals(1, links.slowPages.size)
        assertTrue(links.slowPages[0].startsWith("https://annas-archive.gd/slow_download/"))
        assertTrue(links.directUrls.contains("https://ipfs.io/ipfs/bafybeigabcdef1234567890"))
    }

    @Test
    fun magicByteValidation_acceptsPdfAndZip_rejectsHtmlPage() {
        val dir = File(System.getProperty("java.io.tmpdir"), "mint_book_test_${System.nanoTime()}")
        dir.mkdirs()
        try {
            val pdf = File(dir, "t.pdf")
            pdf.writeBytes("%PDF-1.4\n%test".toByteArray() + ByteArray(200) { 65 })
            BookParsers.validateBookFile(pdf)

            val epub = File(dir, "t.epub")
            epub.writeBytes(byteArrayOf('P'.code.toByte(), 'K'.code.toByte(), 3, 4) + ByteArray(200) { 0 })
            BookParsers.validateBookFile(epub)

            val html = File(dir, "fake.epub")
            html.writeBytes("<!DOCTYPE html><html><head><title>Verify</title></head><body>DiamWall</body></html>".toByteArray())
            try {
                BookParsers.validateBookFile(html)
                fail("HTML 页面必须被文件头校验拒绝")
            } catch (e: ParseError) {
                assertTrue(e.message!!.contains("网页"))
            }
        } finally {
            dir.deleteRecursively()
        }
    }
}
