package com.mintbox.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density

/**
 * 配色：Apple HIG 系统色，只用纯色 —— 不做渐变、不做发光、不叠边框。
 *
 * 一套 [Palette] 描述全部语义色；深浅模式与主题风格只换 [Palette]，
 * 界面代码统一读下面的语义属性（Ink / Sub / Accent …），不各自写死色值。
 */
data class Palette(
    val dark: Boolean,
    val ink: Color,
    val sub: Color,
    val tertiary: Color,
    val pageBg: Color,
    val cardBg: Color,
    val fillSoft: Color,
    val separator: Color,
    val accent: Color,
    val expense: Color,
    val income: Color,
    val warn: Color
) {
    /** 强调色上的文字：浅色强调配黑字，深色强调配白字 */
    val onAccent: Color get() = if (accent.luminance() > 0.35f) Color(0xFF000000) else Color(0xFFFFFFFF)

    /** 淡强调底：次按钮、选中底 */
    val accentSoft: Color get() = accent.copy(alpha = if (dark) 0.24f else 0.10f)
}

/** 主题风格：只换强调色，其余语义色跟随深浅模式 */
enum class ThemeStyle(val id: String, val label: String, val light: Color, val dark: Color) {
    Aqua("aqua", "浅水蓝", Color(0xFF1296E6), Color(0xFF4CB8FF)),
    Mars("mars", "马尔斯绿", Color(0xFF239062), Color(0xFF4FC98F)),
    Morandi("morandi", "莫兰迪粉", Color(0xFFC96F86), Color(0xFFE79AA9)),
    Amber("amber", "琥珀橙", Color(0xFFE07B12), Color(0xFFFFB341)),
    Haze("haze", "雾紫", Color(0xFF6C5CE0), Color(0xFFA99BFF));

    companion object {
        fun from(id: String): ThemeStyle = entries.firstOrNull { it.id == id } ?: Aqua
    }
}

private fun lightPalette(accent: Color) = Palette(
    dark = false,
    ink = Color(0xFF000000),
    sub = Color(0x993C3C43),
    tertiary = Color(0x4D3C3C43),
    pageBg = Color(0xFFF2F2F7),
    cardBg = Color(0xFFFFFFFF),
    fillSoft = Color(0xFFEFEFF0),
    separator = Color(0x4D3C3C43),
    accent = accent,
    expense = Color(0xFFFF3B30),
    income = Color(0xFF34C759),
    warn = Color(0xFFFF9500)
)

private fun darkPalette(accent: Color) = Palette(
    dark = true,
    ink = Color(0xFFFFFFFF),
    sub = Color(0x99EBEBF5),
    tertiary = Color(0x4DEBEBF5),
    pageBg = Color(0xFF000000),
    cardBg = Color(0xFF1C1C1E),
    fillSoft = Color(0xFF2C2C2E),
    separator = Color(0x4D545458),
    accent = accent,
    expense = Color(0xFFFF453A),
    income = Color(0xFF30D158),
    warn = Color(0xFFFF9F0A)
)

fun paletteOf(style: ThemeStyle, dark: Boolean): Palette =
    if (dark) darkPalette(style.dark) else lightPalette(style.light)

val LocalPalette = staticCompositionLocalOf { lightPalette(ThemeStyle.Aqua.light) }

// 语义色：界面里只用这些，不直接写色值
val Ink: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.ink
val Sub: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.sub
val Tertiary: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.tertiary
val PageBg: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.pageBg
val CardBg: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.cardBg
val FillSoft: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.fillSoft
val Separator: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.separator
val Accent: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.accent
val AccentSoft: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.accentSoft
val OnAccent: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.onAccent
val ExpenseC: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.expense
val IncomeC: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.income
val WarnC: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.warn

/**
 * 应用主题：外观模式、主题风格与字号来自 [Appearance]（「我的 → 设置」）。
 * 字号通过覆盖 [LocalDensity] 的 fontScale 实现，全应用所有 sp 文字一起缩放。
 */
@Composable
fun MintBoxTheme(content: @Composable () -> Unit) {
    val dark = when (Appearance.mode) {
        AppearanceMode.Light -> false
        AppearanceMode.Dark -> true
        AppearanceMode.System -> isSystemInDarkTheme()
    }
    val palette = remember(dark, Appearance.style) { paletteOf(Appearance.style, dark) }
    val base = LocalDensity.current
    val density = remember(base.density, base.fontScale, Appearance.fontScale) {
        Density(base.density, base.fontScale * Appearance.fontScale.scale)
    }

    CompositionLocalProvider(
        LocalPalette provides palette,
        LocalDensity provides density
    ) {
        val scheme = if (palette.dark) {
            darkColorScheme(
                primary = palette.accent,
                onPrimary = palette.onAccent,
                primaryContainer = palette.accentSoft,
                onPrimaryContainer = palette.accent,
                secondary = palette.accent,
                onSecondary = palette.onAccent,
                background = palette.pageBg,
                onBackground = palette.ink,
                surface = palette.cardBg,
                onSurface = palette.ink,
                surfaceVariant = palette.fillSoft,
                onSurfaceVariant = palette.sub,
                outline = palette.separator,
                outlineVariant = palette.separator,
                error = palette.expense,
                onError = Color(0xFFFFFFFF)
            )
        } else {
            lightColorScheme(
                primary = palette.accent,
                onPrimary = palette.onAccent,
                primaryContainer = palette.accentSoft,
                onPrimaryContainer = palette.accent,
                secondary = palette.accent,
                onSecondary = palette.onAccent,
                background = palette.pageBg,
                onBackground = palette.ink,
                surface = palette.cardBg,
                onSurface = palette.ink,
                surfaceVariant = palette.fillSoft,
                onSurfaceVariant = palette.sub,
                outline = palette.separator,
                outlineVariant = palette.separator,
                error = palette.expense,
                onError = Color(0xFFFFFFFF)
            )
        }
        MaterialTheme(colorScheme = scheme, content = content)
    }
}
