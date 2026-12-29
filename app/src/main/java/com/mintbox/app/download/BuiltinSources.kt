package com.mintbox.app.download

/**
 * 内置默认小说书源（均为 Legado 纯 CSS 规则格式，已经过真实搜索/目录/正文链路验证）。
 * 用户可在书源列表中删除、修改、停用，或通过「恢复默认书源」找回。
 */
object BuiltinSources {

    private val novelJsonList = listOf(
        """{
  "bookSourceComment": "",
  "bookSourceGroup": "内置小说源",
  "bookSourceName": "笔趣阁小说",
  "bookSourceType": 0,
  "bookSourceUrl": "https://www.conglianhao.com",
  "bookUrlPattern": "",
  "concurrentRate": "",
  "coverDecodeJs": "",
  "customOrder": 3389,
  "enabled": true,
  "enabledCookieJar": false,
  "enabledExplore": true,
  "exploreUrl": "[{\"title\":\"全部分类\",\"url\":\"/list/{{page}}/\",\"style\":{\"layout_flexGrow\":1,\"layout_flexBasisPercent\":0.25}},{\"title\":\"玄幻魔法\",\"url\":\"/list/1_{{page}}/\",\"style\":{\"layout_flexGrow\":1,\"layout_flexBasisPercent\":0.25}},{\"title\":\"武侠修真\",\"url\":\"/list/2_{{page}}/\",\"style\":{\"layout_flexGrow\":1,\"layout_flexBasisPercent\":0.25}},{\"title\":\"都市言情\",\"url\":\"/list/3_{{page}}/\",\"style\":{\"layout_flexGrow\":1,\"layout_flexBasisPercent\":0.25}},{\"title\":\"历史军事\",\"url\":\"/list/4_{{page}}/\",\"style\":{\"layout_flexGrow\":1,\"layout_flexBasisPercent\":0.25}},{\"title\":\"科幻灵异\",\"url\":\"/list/5_{{page}}/\",\"style\":{\"layout_flexGrow\":1,\"layout_flexBasisPercent\":0.25}},{\"title\":\"游戏竞技\",\"url\":\"/list/6_{{page}}/\",\"style\":{\"layout_flexGrow\":1,\"layout_flexBasisPercent\":0.25}},{\"title\":\"其他类型\",\"url\":\"/list/7_{{page}}/\",\"style\":{\"layout_flexGrow\":1,\"layout_flexBasisPercent\":0.25}}]",
  "exploreScreen": "",
  "header": "",
  "lastUpdateTime": 0,
  "loginCheckJs": "",
  "loginUi": "",
  "loginUrl": "",
  "respondTime": 590,
  "ruleBookInfo": {
    "name": "[property=\"og:title\"]@content",
    "author": "[property=\"og:novel:author\"]@content",
    "coverUrl": "[property=\"og:image\"]@content",
    "intro": "[property=\"og:description\"]@content"
  },
  "ruleContent": {
    "content": "#article@html",
    "nextContentUrl": "text.下一页@href",
    "replaceRegex": "搜书名找不到[^\\n]*\\n?|如果书架和阅读记录丢失[^\\n]*\\n?"
  },
  "ruleExplore": {
    "author": "a.2@text",
    "bookList": "[class=\"flex\"]@li",
    "bookUrl": "a.1@href",
    "coverUrl": "img@src",
    "intro": "p.0@text",
    "kind": "a.0@text",
    "lastChapter": "",
    "name": "a.1@text",
    "wordCount": "[class=\"li_bottom\"]@div.-1@text"
  },
  "ruleReview": {
    "review": ""
  },
  "ruleSearch": {
    "author": "p.0@textNodes",
    "bookList": "[class=\"searchresult\"]",
    "bookUrl": "a.1@href",
    "coverUrl": "img@src",
    "intro": "p.-2@text",
    "kind": "a.0@text",
    "lastChapter": "p.-1@text",
    "name": "a.1@text",
    "wordCount": "p.0@span.0@text"
  },
  "ruleToc": {
    "chapterList": "#ul_all_chapters li",
    "chapterName": "tag.a@text",
    "chapterUrl": "tag.a@href"
  },
  "searchUrl": "/search/,{\n\t\"body\": \"searchkey={{key}}&searchtype=all&Submit=\",\n\t\"method\": \"POST\"\n}",
  "variableComment": "",
  "weight": 1
}""",
        """{
  "bookSourceName": "全本小说网",
  "bookSourceGroup": "内置小说源",
  "bookSourceUrl": "https://www.qb5.cc",
  "bookSourceType": 0,
  "enabled": true,
  "searchUrl": "https://www.qb5.cc/search.php?q={{key}}",
  "ruleSearch": {
    "bookList": "div.box.hot dl",
    "name": "tag.h3@tag.a@text",
    "author": "class.book_other.0@tag.span.0@text",
    "coverUrl": "tag.img.0@src",
    "bookUrl": "tag.h3@tag.a@href",
    "intro": "class.book_other.3@text##最新章节："
  },
  "ruleBookInfo": {
    "coverUrl": "tag.img.0@src"
  },
  "ruleToc": {
    "chapterList": "class.book_list2@tag.li@tag.a",
    "chapterName": "text",
    "chapterUrl": "href"
  },
  "ruleContent": {
    "content": "tag.article@html",
    "nextContentUrl": "id.next@href",
    "replaceRegex": "第\\(\\d+/\\d+\\)页"
  }
}""",
        """{
  "bookSourceComment": "",
  "bookSourceGroup": "内置小说源",
  "bookSourceName": "玄幻阁",
  "bookSourceType": 0,
  "bookSourceUrl": "http://www.xuanhuange.net",
  "bookUrlPattern": "",
  "customOrder": 65,
  "enabled": true,
  "enabledCookieJar": false,
  "enabledExplore": true,
  "exploreUrl": "玄幻::/sort1/{{page}}/\n武侠::/sort2/{{page}}/\n都市::/sort3/{{page}}/\n历史::/sort4/{{page}}/\n言情::/sort5/{{page}}/\n穿越::/sort6/{{page}}/\n科幻::/sort7/{{page}}/\n恐怖::/sort8/{{page}}/\n校园::/sort9/{{page}}/\n异界::/sort10/{{page}}/\n全本::/quanben/{{page}}/",
  "lastUpdateTime": 0,
  "loginUrl": "",
  "respondTime": 1753,
  "ruleBookInfo": {
    "coverUrl": "id.fmimg@tag.img@src",
    "intro": "id.bookintro@tag.p@text",
    "tocUrl": "id.newlist@tag.a@href"
  },
  "ruleContent": {
    "content": "id.content@html",
    "replaceRegex": "随机推荐：[^\\n]*\\n?"
  },
  "ruleExplore": {},
  "ruleSearch": {
    "author": "class.book_other@tag.span.0@text",
    "bookList": "id.sitebox@tag.dl",
    "bookUrl": "tag.a.1@href",
    "coverUrl": "tag.img@src",
    "lastChapter": "class.book_other@tag.a.0@text",
    "name": "tag.a.1@text"
  },
  "ruleToc": {
    "chapterList": "id.chapterlist@tag.li",
    "chapterName": "tag.a@text",
    "chapterUrl": "tag.a@href"
  },
  "searchUrl": "http://www.xuanhuange.net/modules/article/search.php?s=7673184438602983814&s={{key}}&searchtype=articlename",
  "weight": 0
}"""
    )

    fun novels(): List<LegadoSource> = novelJsonList.map { js ->
        LegadoSource.fromJson(org.json.JSONObject(js))
    }

    val presetNames: List<String> = listOf("Z-Library", "安娜的档案", "笔趣阁小说", "全本小说网", "玄幻阁")
}
