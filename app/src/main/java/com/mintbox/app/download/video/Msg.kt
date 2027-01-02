/*
 * 视频解析用到的中文文案。
 *
 * 移植自 YunX（云析，AGPL-3.0）的 strings_*.xml：把 Android 字符串资源改写成常量与格式化函数，
 * 解析器里 `Msg.xxx` 的调用形态与原来的 `AppStrings.get(R.string.xxx)` 一一对应。
 */
package com.mintbox.app.download.video

import java.util.Locale

object Msg {
    const val em_acfun_no_stream: String = "AcFun 未取到视频流地址"
    const val em_acfun_no_video_info: String = "AcFun 视频信息解析失败（页面里没有 videoInfo，可能已删除）"
    const val em_acfun_parse_failed: String = "AcFun 视频信息解析失败"
    fun em_bili_api_error(vararg a: Any): String = String.format(Locale.CHINA, "B站视频信息接口返回 code=%1\$d msg=%2\$s", *a)
    const val em_bili_durl_empty: String = "B站 durl 为空"
    const val em_bili_missing_data: String = "B站视频信息缺少 data 字段"
    const val em_bili_missing_ids: String = "B站视频信息缺少 bvid/cid"
    fun em_bili_no_stream(vararg a: Any): String = String.format(Locale.CHINA, "B站既未返回单文件直链、也未返回可合轨的分轨流（code=%1\$d msg=%2\$s）：该视频可能是番剧/付费内容", *a)
    const val em_bili_url_empty: String = "B站直链为空（可能需要登录或已被风控）"
    fun em_detail_length(vararg a: Any): String = String.format(Locale.CHINA, "长度 %1\$d", *a)
    const val em_detail_request_id: String = ", 请求id="
    fun em_douyin_no_data(vararg a: Any): String = String.format(Locale.CHINA, "抖音没有返回该作品的数据（作品可能已删除或不可见，也可能被风控拦截）[%1\$s]", *a)
    const val em_douyin_no_loader_data: String = "window._ROUTER_DATA 里没有 loaderData"
    const val em_douyin_no_page: String = "window._ROUTER_DATA 里既没有 video_(id)/page 也没有 note_(id)/page"
    const val em_douyin_no_router_data: String = "抖音分享页里没有 window._ROUTER_DATA（作品可能已删除或页面改版）"
    const val em_douyin_parse_failed: String = "抖音解析失败"
    const val em_douyin_router_invalid_json: String = "window._ROUTER_DATA 不是合法 JSON"
    fun em_douyin_ttwid_failed(vararg a: Any): String = String.format(Locale.CHINA, "ttwid 注册失败（HTTP %1\$d）", *a)
    const val em_douyin_ttwid_no_cookie: String = "ttwid 注册未返回可用 Cookie"
    const val em_douyin_ttwid_request_failed: String = "ttwid 注册请求失败"
    const val em_flag_missing: String = "缺失"
    const val em_flag_present: String = "存在"
    fun em_http_blocked(vararg a: Any): String = String.format(Locale.CHINA, "%1\$s 被风控拦截（HTTP %2\$d）", *a)
    fun em_http_failed(vararg a: Any): String = String.format(Locale.CHINA, "%1\$s 请求失败（HTTP %2\$d）", *a)
    fun em_http_not_found(vararg a: Any): String = String.format(Locale.CHINA, "%1\$s 不存在（HTTP %2\$d）", *a)
    fun em_http_not_json(vararg a: Any): String = String.format(Locale.CHINA, "%1\$s 返回的不是合法 JSON", *a)
    fun em_http_request_failed(vararg a: Any): String = String.format(Locale.CHINA, "请求失败：%1\$s", *a)
    const val em_kuaishou_invalid_json: String = "window.INIT_STATE 不是合法 JSON"
    const val em_kuaishou_no_init_state: String = "快手页面里没有 window.INIT_STATE（作品可能已删除或页面改版）"
    const val em_kuaishou_no_photo: String = "window.INIT_STATE 里没有作品数据"
    const val em_parse_blocked: String = "平台风控拦截了本次请求，请稍后重试"
    const val em_parse_failed: String = "解析失败，请稍后重试"
    const val em_parse_network: String = "网络请求失败，请检查网络后重试"
    const val em_parse_not_found: String = "内容不存在、已删除或不可见"
    const val em_parse_unsupported: String = "暂不支持该链接"
    fun em_pixiv_error_message(vararg a: Any): String = String.format(Locale.CHINA, "Pixiv 作品信息返回错误：%1\$s", *a)
    const val em_pixiv_login_expired: String = "Pixiv 登录态已失效，请到「账号」页重新粘贴 Cookie"
    const val em_pixiv_login_required: String = "该作品需要登录后才能解析（多为 R18 或受限作品），请在「账号」页粘贴浏览器里的 Cookie"
    const val em_pixiv_missing_body: String = "Pixiv 作品信息缺少 body"
    const val em_pixiv_no_images: String = "Pixiv 未返回任何可下载的原图"
    const val em_pixiv_ugoira_unsupported: String = "Pixiv 动图（ugoira）需要合成 GIF，当前版本暂不支持"
    fun em_quality_dash(vararg a: Any): String = String.format(Locale.CHINA, "%1\$s（分轨，下载后合轨）", *a)
    const val em_quality_motion: String = "动图"
    fun em_quality_number(vararg a: Any): String = String.format(Locale.CHINA, "画质 %1\$d", *a)
    const val em_quality_original: String = "原图"
    fun em_weibo_blocked(vararg a: Any): String = String.format(Locale.CHINA, "微博被风控拦截（HTTP %1\$d），可更换 UA/Referer 或稍后重试", *a)
    fun em_weibo_fetch_failed(vararg a: Any): String = String.format(Locale.CHINA, "微博数据获取失败（HTTP %1\$d）", *a)
    const val em_weibo_not_found: String = "微博内容不存在或已删除"
    fun em_weibo_not_found_code(vararg a: Any): String = String.format(Locale.CHINA, "微博内容不存在或已删除（HTTP %1\$d）", *a)
    fun em_weibo_not_json(vararg a: Any): String = String.format(Locale.CHINA, "微博接口返回的不是 JSON（content-type: %1\$s），多半被风控拦截", *a)
    const val em_weibo_parse_failed: String = "微博返回数据解析失败"
    fun em_weibo_unsupported_kind(vararg a: Any): String = String.format(Locale.CHINA, "不支持的微博链接形态：%1\$s", *a)
    const val em_weibo_video_empty: String = "微博视频数据为空（作品可能已删除）"
    const val em_weibo_video_parse_failed: String = "微博视频接口返回数据解析失败"
    const val em_what_acfun_video: String = "AcFun 视频"
    const val em_what_bili_cookie: String = "B站登录态校验"
    const val em_what_bili_dash: String = "B站取 DASH 直链"
    const val em_what_bili_playurl: String = "B站取直链"
    const val em_what_bili_video: String = "B站视频信息"
    const val em_what_douyin_page: String = "抖音分享页"
    const val em_what_kuaishou_page: String = "快手作品页"
    const val em_what_parse: String = "解析"
    const val em_what_pixiv_artwork: String = "Pixiv 作品信息"
    const val em_what_pixiv_pages: String = "Pixiv 原图列表"
    const val em_what_weibo_video: String = "微博视频"
    const val em_what_xhs_note: String = "小红书笔记"
    const val em_xhs_link_invalid: String = "小红书分享链接失效或内容已删除"
    const val em_xhs_login_required: String = "小红书要求登录后才能查看笔记内容，请先到「账号」页登录小红书"
    const val em_xhs_no_note: String = "小红书页面里没有该笔记数据"
    const val em_xhs_no_note_data: String = "小红书页面里没有笔记数据（可能被风控拦截或页面改版）"
    const val em_xhs_note_deleted: String = "小红书页面里没有笔记数据（内容可能已删除）"
    const val em_xhs_parse_failed: String = "小红书解析失败"
    const val em_xhs_state_parse_failed: String = "小红书页面数据解析失败"
    const val em_xhs_video_no_stream: String = "小红书视频笔记没有取到视频直链（笔记里有 video 字段，但 media.stream 里没有可用地址）"
    fun em_xhs_watermark_fallback(vararg a: Any): String = String.format(Locale.CHINA, "%1\$d 张图片没有可用的去水印原图，已改用平台地址（可能带水印）", *a)
    const val er_wechat_direct_image_title: String = "微信图片直链"
    const val er_wechat_direct_video_title: String = "微信视频直链"
    const val er_wechat_no_media: String = "该文章没有可下载的图片或视频"
    const val er_wechat_sph_unsupported: String = "由于微信限制，无法使用视频分享链接获取内容"
    const val vm_video_benefit_bilibili: String = "登录后可解析更高清晰度；未登录只能拿到很低清的单文件"
    const val vm_video_benefit_pixiv: String = "未登录只能拿到一部分公开作品；粘贴浏览器里的 Cookie 后可解析全部作品（含 R18 与受限作品）"
    const val vm_video_benefit_xhs: String = "小红书网页端要求登录后才能查看笔记，未登录解析会失败"
    const val vm_video_platform_acfun: String = "AcFun"
    const val vm_video_platform_bilibili: String = "哔哩哔哩"
    const val vm_video_platform_douyin: String = "抖音"
    const val vm_video_platform_kuaishou: String = "快手"
    const val vm_video_platform_pixiv: String = "Pixiv"
    const val vm_video_platform_wechat_mp: String = "微信公众号"
    const val vm_video_platform_weibo: String = "微博"
    const val vm_video_platform_xhs: String = "小红书"
}
