package com.mintbox.app.ui.theme

import androidx.compose.runtime.mutableStateOf
import com.mintbox.app.download.Pref

/** 外观模式 */
enum class AppearanceMode(val id: String, val label: String) {
    Light("light", "浅色"),
    Dark("dark", "深色"),
    System("system", "跟随系统");

    companion object {
        fun from(id: String): AppearanceMode = entries.firstOrNull { it.id == id } ?: Light
    }
}

/** 字号档位：全应用所有 sp 文字按同一比例缩放 */
enum class FontScale(val label: String, val scale: Float) {
    Small("小", 0.9f),
    Normal("标准", 1f),
    Large("大", 1.15f),
    XLarge("特大", 1.3f);

    companion object {
        fun from(scale: Float): FontScale = entries.firstOrNull { it.scale == scale } ?: Normal
    }
}

/**
 * 外观设置（「我的 → 设置」）：外观模式、主题风格、字号与日历视图开关。
 *
 * 状态用 mutableStateOf，改动后界面立即刷新，同时写回本机 [Pref]，重启后仍然生效。
 */
object Appearance {
    private val modeState = mutableStateOf(AppearanceMode.from(Pref.themeMode))
    private val styleState = mutableStateOf(ThemeStyle.from(Pref.themeStyle))
    private val scaleState = mutableStateOf(FontScale.from(Pref.fontScale))
    private val calendarState = mutableStateOf(Pref.calendarOn)

    /** 外观模式：浅色 / 深色 / 跟随系统 */
    var mode: AppearanceMode
        get() = modeState.value
        set(v) { modeState.value = v; Pref.themeMode = v.id }

    /** 主题风格：只换强调色 */
    var style: ThemeStyle
        get() = styleState.value
        set(v) { styleState.value = v; Pref.themeStyle = v.id }

    /** 字号档位：全应用 sp 文字一起缩放 */
    var fontScale: FontScale
        get() = scaleState.value
        set(v) { scaleState.value = v; Pref.fontScale = v.scale }

    /** 记账首页是否显示日历视图卡片 */
    var calendarOn: Boolean
        get() = calendarState.value
        set(v) { calendarState.value = v; Pref.calendarOn = v }

    /** 恢复默认外观（不动日历视图开关） */
    fun reset() {
        mode = AppearanceMode.Light
        style = ThemeStyle.Aqua
        fontScale = FontScale.Normal
    }
}
