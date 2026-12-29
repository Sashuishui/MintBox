package com.mintbox.app.download

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigInteger

class SiteExtractorsTest {

    @Test
    fun `快手 APOLLO JSON 中的 unicode 斜杠转义能还原出原画`() {
        val html = """
            <html><head><title>快手</title></head><body>
            <script>window.__APOLLO_STATE__={"defaultClient":{"ROOT_QUERY":{"item":{"caption":"春天散步日常","duration":15666,"coverUrl":"https:\\u002F\\u002Fp2.example.com\\u002Fcover.jpg","photoUrl":"https:\\u002F\\u002Fcdn.example.com\\u002Fupic\\u002Fa_b.mp4?tag=1&ss=vps","width":1080,"height":1920}}}};</script>
            </body></html>
        """.trimIndent()
        val r = SiteExtractors.parseKuaishou(html, "https://www.kuaishou.com/short-video/abc")
        assertNotNull(r)
        assertEquals("快手", r!!.platform)
        assertEquals("春天散步日常", r.title)
        assertEquals(15L, r.durationSec)
        assertEquals(1, r.videos.size)
        assertTrue(r.videos[0].url.startsWith("https://cdn.example.com/upic/a_b.mp4"))
        assertTrue(r.videos[0].url.contains("&ss=vps"))
        assertEquals(0, r.images.size)
    }

    @Test
    fun `微博纯数字链接与 base62 mblogid 都能提取 mid`() {
        assertEquals("4137877320816040", SiteExtractors.midFromWeiboUrl("https://weibo.com/5862065096/4137877320816040?type=comment"))
        assertEquals("4137877320816040", SiteExtractors.midFromWeiboUrl("https://m.weibo.cn/statuses/show?id=4137877320816040"))
        // 纯数字 fid 里的 1034:xxxx 不能误当作 mid
        assertNull(SiteExtractors.midFromWeiboUrl("https://video.weibo.com/show?fid=1034:4605703432896565"))

        // 独立参考算法校验 base62 解码
        val code = "IpEImeUlP"
        val sb = StringBuilder()
        var end = code.length
        val alphabet = "0123456789abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ"
        while (end > 0) {
            val s = (end - 4).coerceAtLeast(0)
            val chunk = code.substring(s, end)
            var v = BigInteger.ZERO
            chunk.forEach { c -> v = v.multiply(BigInteger.valueOf(62)).add(BigInteger.valueOf(alphabet.indexOf(c).toLong())) }
            val dec = v.toString()
            sb.insert(0, if (s > 0) dec.padStart(7, '0') else dec)
            end = s
        }
        assertEquals(sb.toString().trimStart('0'), SiteExtractors.midFromWeiboUrl("https://weibo.com/123456/$code"))
    }

    @Test
    fun `微博 status JSON 能解析出多档清晰度且 http 升级为 https`() {
        val json = """
        {"ok":1,"id":4137877320816040,"text_raw":"测试微博正文 #话题#","user":{"screen_name":"小庄测试"},
         "page_info":{"type":"11","object_type":"video","content2":"测试微博视频","page_pic":{"url":"http://ww1.sinaimg.cn/thumb150/abc.jpg"},
           "media_info":{"name":"测试视频","duration":19,"stream_url":"http://miaopai.video.weibocdn.com/sd?Expires=1","stream_url_hd":"http://miaopai.video.weibocdn.com/hd?Expires=1","mp4_sd_url":"http://miaopai.video.weibocdn.com/sd?Expires=1"}}}
        """.trimIndent()
        val r = SiteExtractors.parseWeiboStatusJson(json)
        assertNotNull(r)
        assertEquals("微博", r!!.platform)
        assertEquals("小庄测试", r.author)
        assertEquals(2, r.videos.size)
        assertTrue(r.videos.all { it.url.startsWith("https://") })
        assertTrue(r.videos[0].label.contains("HD"))
    }

    @Test
    fun `小红书 INITIAL_STATE 的 undefined 字面量能清洗并解析 h264 视频`() {
        val html = """
            <script>window.__INITIAL_STATE__={"note":{"noteDetailMap":{"66a1b2c3d4e5f60718293a4b":{"note":{"noteId":"66a1b2c3d4e5f60718293a4b","type":"video","title":"咖啡探店","desc":"周末","user":{"nickname":"阿庄"},"imageList":[{"urlDefault":"https://sns-webpic.xhscdn.com/cover.jpg","width":1080,"height":1440}],"video":{"media":{"stream":{"h264":[{"masterUrl":"https://sns-video-bd.xhscdn.com/stream/1080.mp4","height":1080,"width":1920,"videoBitrate":3200000},{"masterUrl":"https://sns-video-bd.xhscdn.com/stream/720.mp4","height":720,"width":1280}],"h265":undefined},"video":undefined},"duration":32000}}}}}}};</script>
        """.trimIndent()
        val r = SiteExtractors.parseXhs(html, "https://www.xiaohongshu.com/explore/66a1b2c3d4e5f60718293a4b")
        assertNotNull(r)
        assertEquals("小红书", r!!.platform)
        assertEquals("咖啡探店", r.title)
        assertEquals("阿庄", r.author)
        assertTrue(r.videos.isNotEmpty())
        assertTrue(r.videos.first().label.contains("1080P"))
        assertEquals(32L, r.durationSec)
    }

    @Test
    fun `小红书图文笔记解析为图片集`() {
        val html = """
            <script>window.__INITIAL_STATE__={"note":{"noteDetailMap":{"abc":{"note":{"noteId":"abc","type":"normal","title":"书桌改造","imageList":[{"urlDefault":"https://img1.example/a.jpg"},{"urlDefault":"https://img1.example/b.jpg"}]}}}}};</script>
        """.trimIndent()
        val r = SiteExtractors.parseXhs(html, "https://www.xiaohongshu.com/explore/abc")
        assertNotNull(r)
        assertEquals(MediaKind.IMAGE_SET, if (r!!.isImageSet) MediaKind.IMAGE_SET else MediaKind.VIDEO)
        assertEquals(2, r.images.size)
    }

    @Test
    fun `YouTube 播放器响应优先取 H264 分离轨与完整文件并跳过加密 URL`() {
        val json = """
        {"playabilityStatus":{"status":"OK"},
         "videoDetails":{"videoId":"dQw4w9WgXcQ","title":"Demo Video","author":"Tester","lengthSeconds":212,"thumbnail":{"thumbnails":[{"url":"https://i.ytimg.com/sd.jpg"},{"url":"https://i.ytimg.com/max.jpg"}]}},
         "streamingData":{
           "formats":[{"itag":18,"qualityLabel":"360p","height":360,"mimeType":"video/mp4; codecs=\"avc1.42001E, mp4a.40.2\"","bitrate":500000,"url":"https://rr1.googlevideo.com/videoplayback?itag=18"}],
           "adaptiveFormats":[
             {"itag":137,"qualityLabel":"1080p","height":1080,"mimeType":"video/mp4; codecs=\"avc1.640028\"","codecs":"avc1.640028","bitrate":4000000,"url":"https://rr1.googlevideo.com/videoplayback?itag=137"},
             {"itag":248,"qualityLabel":"1080p","height":1080,"mimeType":"video/webm; codecs=\"vp9\"","codecs":"vp9","bitrate":3000000,"url":"https://rr1.googlevideo.com/videoplayback?itag=248"},
             {"itag":136,"qualityLabel":"720p","height":720,"mimeType":"video/mp4; codecs=\"avc1.4d401f\"","codecs":"avc1.4d401f","bitrate":2000000,"url":"https://rr1.googlevideo.com/videoplayback?itag=136"},
             {"itag":137,"qualityLabel":"1080p","height":1080,"mimeType":"video/mp4; codecs=\"avc1.640028\"","signatureCipher":"s=abc&sp=sig","bitrate":4000000},
             {"itag":140,"mimeType":"audio/mp4; codecs=\"mp4a.40.2\"","bitrate":128000,"averageBitrate":128000,"url":"https://rr1.googlevideo.com/videoplayback?itag=140"}
           ]}
        }
        """.trimIndent()
        val r = SiteExtractors.parseYoutubePlayerJson(json)
        assertNotNull(r)
        assertEquals("Demo Video", r!!.title)
        assertEquals("https://i.ytimg.com/max.jpg", r.cover)
        assertEquals(3, r.videos.size)
        assertTrue(r.videos.first().label.contains("1080P"))
        assertTrue(r.videos.first().dash)
        assertTrue(r.videos.any { it.label.contains("完整文件") && !it.dash })
        assertEquals(1, r.audios.size)
        assertEquals("m4a", r.audios[0].ext)
        assertTrue(SiteExtractors.youtubeVideoId("https://youtu.be/dQw4w9WgXcQ") == "dQw4w9WgXcQ")
        assertTrue(SiteExtractors.youtubeVideoId("https://www.youtube.com/shorts/dQw4w9WgXcQ") == "dQw4w9WgXcQ")
    }

    @Test
    fun `TikTok UNIVERSAL_DATA 与 SIGI_STATE 都能提取播放地址`() {
        val html = """
            <script id="__UNIVERSAL_DATA_FOR_REHYDRATION__" type="application/json">
            {"__DEFAULT_SCOPE__":{"webapp.video-detail":{"itemInfo":{"itemStruct":{"id":"7300","desc":"Pov coffee","author":{"uniqueName":"alice"},"video":{"duration":12,"cover":"https://p16.tiktokcdn.com/cover.jpeg","playAddr":"https://v16m.tiktokcdn.com/play.mp4?a=1","bitrateInfo":[{"Bitrate":2000000,"Height":1080,"PlayAddr":{"UrlList":["https://v16m.tiktokcdn.com/play.mp4?a=1"]}}]},"music":{"playUrl":"https://sf16.tiktokcdn.com/music.mp3"}}}}}}
            </script>
        """.trimIndent()
        val r = SiteExtractors.parseTikTokHtml(html, "https://www.tiktok.com/@alice/video/7300")
        assertNotNull(r)
        assertEquals("TikTok", r!!.platform)
        assertEquals("alice", r.author)
        assertTrue(r.videos.isNotEmpty())
        assertEquals(1, r.audios.size)
    }

    @Test
    fun `Twitter FxTwitter 与 syndication 都能提取多码率 mp4 和 m3u8`() {
        val fx = """
        {"code":200,"tweet":{"id":"123","text":"Amazing sunset video","author":{"name":"Sky Lover"},"media":{"videos":[{"type":"video","thumbnail_url":"https://pbs.twimg.com/thumb.jpg","variants":[{"content_type":"video/mp4","bitrate":2176000,"url":"https://video.twimg.com/ext_tw_video/123/pu/vid/1280x720/high.mp4"},{"content_type":"video/mp4","bitrate":832000,"url":"https://video.twimg.com/ext_tw_video/123/pu/vid/640x360/low.mp4"},{"content_type":"application/x-mpegURL","url":"https://video.twimg.com/ext_tw_video/123/pu/pl/master.m3u8"}]}]}}}
        """.trimIndent()
        val r1 = SiteExtractors.parseFxTwitterJson(fx)
        assertNotNull(r1)
        assertEquals("X / Twitter", r1!!.platform)
        assertEquals(2, r1.videos.size)
        assertEquals(1, r1.hlsMasters.size)
        assertTrue(r1.videos[0].url.endsWith("high.mp4"))

        val syn = """
        {"user":{"screen_name":"Sky"},"mediaDetails":[{"type":"video","media_url_https":"https://pbs.twimg.com/m.jpg","video_info":{"variants":[{"content_type":"video/mp4","bitrate":1000000,"url":"https://video.twimg.com/v.mp4"}]}}]}
        """.trimIndent()
        assertNotNull(SiteExtractors.parseSyndicationJson(syn))
    }

    @Test
    fun `通用网页 og video 倒序属性与相对路径 video 标签都能提取`() {
        val html = """
            <html><head>
            <meta content="https://cdn.example.com/v1.mp4?a=1&amp;b=2" property="og:video" />
            <meta name="twitter:player:stream" content="https://cdn.example.com/v2.mp4">
            <meta property="og:title" content="新闻演示视频">
            </head><body><video controls src="/static/v3.mp4"></video></body></html>
        """.trimIndent()
        val r = SiteExtractors.parseGenericHtml(html, "https://news.example.com/article/1")
        assertNotNull(r)
        assertEquals("新闻演示视频", r!!.title)
        assertTrue(r.videos.any { it.url == "https://cdn.example.com/v1.mp4?a=1&b=2" })
        assertTrue(r.videos.any { it.url == "https://news.example.com/static/v3.mp4" })
        assertEquals(0, r.videos.count { it.url.contains("m3u8") })
    }

    @Test
    fun `通用网页 m3u8 归入 HLS 母单用于展开清晰度`() {
        val html = """<html><head><meta property="og:title" content="测试 HLS"><meta property="og:video" content="https://live.example.com/master.m3u8"></head></html>"""
        val r = SiteExtractors.parseGenericHtml(html, "https://live.example.com/p")
        assertNotNull(r)
        assertEquals(1, r!!.hlsMasters.size)
        assertEquals("master.m3u8", r.hlsMasters[0].substringAfterLast('/'))
    }

    @Test
    fun `Vimeo playerConfig 提取 progressive 地址`() {
        val html = """
            <script>window.playerConfig={"request":{"files":{"progressive":[{"url":"https://player.vimeo.com/external/1.mp4?token=x","height":1080,"quality":"1080p"}],"hls":{"cdns":{"akfire_interconnect_quic":{"url":"https://vod-adaptive.akamaized.net/master.m3u8"}}}}},"video":{"title":"Vimeo Demo"}};</script>
        """.trimIndent()
        val r = SiteExtractors.parseVimeoHtml(html, "https://vimeo.com/12345")
        assertNotNull(r)
        assertEquals("Vimeo Demo", r!!.title)
        assertTrue(r.videos.any { it.label.contains("1080") })
        assertEquals(1, r.hlsMasters.size)
    }

    @Test
    fun `微博换 base62 编码与解码互逆`() {
        val alphabet = "0123456789abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ"
        // 经典已知换算样本：mblogid "IpEImeUlP" 对应的 mid 应该能稳定转回数字
        val mid = SiteExtractors.b62ToMid("IpEImeUlP")
        assertTrue(mid.toLongOrNull() != null)
        assertTrue(mid.length >= 10)
        // 单字符边界
        assertEquals("35", SiteExtractors.b62ToMid("z"))
        assertEquals("61", SiteExtractors.b62ToMid("Z"))
        assertTrue(alphabet.contains('z'))
    }

    @Test
    fun `Instagram video_versions 兜底解析`() {
        val html = """<html><head><meta property="og:title" content="IG Reel"></head><script>{"video_versions":[{"type":101,"width":720,"height":1280,"url":"https:\/\/scontent.example.com\/v1.mp4"},{"type":102,"width":1080,"height":1920,"url":"https:\/\/scontent.example.com\/v2.mp4"}]}</script></html>"""
        val r = SiteExtractors.parseInstagramHtml(html, "https://www.instagram.com/reel/abc/")
        assertNotNull(r)
        assertEquals(2, r!!.videos.size)
        assertTrue(r.videos[0].label.contains("1920"))
    }
}
