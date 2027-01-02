/*
 * YunX (云析) - A network drive share-link parser and high-speed downloader for Android.
 * Copyright (C) 2026 CYQawa
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU Affero General Public License for more details.
 *
 * You should have received a copy of the GNU Affero General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

/*
 * 本文件移植自开源项目 YunX（云析，https://github.com/CYQawa/YunX ，AGPL-3.0）。
 * 移植改动：包名、字符串资源（改为 Msg 常量）、网络客户端（改为本项目 Net）与文件名清洗工具。
 */

package com.mintbox.app.download.video

/**
 * 支持解析的视频平台。
 *
 * [cookieDomain] 非空 = 解析能力依赖登录态（小红书）或登录后更强（B 站高清、Pixiv 限定作品），
 * 账号 Cookie 统一在「我的 → 配置」里填，只存本机。
 */
enum class VideoPlatform(
    val displayName: String,
    val cookieDomain: String = "",
    /** 登录后能得到什么；配置页展示用 */
    val loginBenefit: String = ""
) {
    DOUYIN("抖音"),
    KUAISHOU("快手"),
    WEIBO("微博"),
    ACFUN("AcFun"),
    WECHAT_MP("微信公众号"),
    BILIBILI("哔哩哔哩", cookieDomain = "bilibili.com", loginBenefit = "登录后可下载 DASH 高清档"),
    XHS("小红书", cookieDomain = "xiaohongshu.com", loginBenefit = "笔记页必须登录才能解析"),
    PIXIV("Pixiv", cookieDomain = "pixiv.net", loginBenefit = "登录后才能解析 R18 与限定作品");

    /** 是否需要在配置页提供 Cookie 输入 */
    val needsLogin: Boolean get() = cookieDomain.isNotBlank()

    companion object {
        /** 需要填 Cookie 的平台，配置页按这个顺序展示 */
        val loginPlatforms: List<VideoPlatform> get() = entries.filter { it.needsLogin }
    }
}
