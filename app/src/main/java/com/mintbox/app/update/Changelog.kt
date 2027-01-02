package com.mintbox.app.update

/**
 * 历次更新日志（「我的 → 更新」里展示）。
 *
 * 只写「加了什么功能 / 改了什么外观」，不写实现细节；新版本发版时在列表最前面加一条。
 */
data class ChangelogEntry(val version: String, val features: List<String>, val looks: List<String>)

object Changelog {

    val entries: List<ChangelogEntry> = listOf(
        ChangelogEntry(
            "2.2.0",
            features = listOf(
                "视频解析换用云析（YunX）方案，支持抖音、哔哩哔哩、快手、小红书、微博、AcFun、Pixiv、微信公众号",
                "「我的」页面改为二级菜单，新增「配置」统一管理第三方账号（各平台 Cookie、Z-Library 账号）",
                "新增「设置」：外观模式（浅色 / 深色 / 跟随系统）、主题风格与字号大小",
                "记账首页新增日历视图卡片，按天显示收支，可翻月查看",
                "分类与账户支持拖动排序，顺序与记账页同步"
            ),
            looks = listOf(
                "全面扁平化重绘：去掉渐变与发光，图标全部改用矢量图标",
                "记账分类与账户图标重绘，弹窗、列表行、按钮统一为同一套组件",
                "支持深色模式，并提供浅水蓝、马尔斯绿、莫兰迪粉、琥珀橙、雾紫五套主题色"
            )
        ),
        ChangelogEntry(
            "2.1.0",
            features = listOf(
                "统计页新增「均收支」卡片，支持日均、周均、月均、年均与收入、支出切换",
                "曲线支持点击或滑动查看各节点金额，下方分类占比随周期与收支联动"
            ),
            looks = listOf("调整统计页卡片顺序，新增圆环环比与曲线提示浮窗")
        ),
        ChangelogEntry(
            "2.0.0",
            features = listOf(
                "视频全网检索与下载、图书检索与下载（Z-Library、安娜的档案、书源）",
                "工具箱扩充：二维码、单位换算、媒体工坊、日期计算等"
            ),
            looks = listOf("界面重做，底部导航改为胶囊滑块")
        ),
        ChangelogEntry(
            "1.3.1",
            features = listOf("外部账单导入与自定义标签", "修复账户较多时只能选择四个的问题"),
            looks = listOf("底部导航色块滑动到位后图标变色")
        )
    )
}
