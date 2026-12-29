package com.mintbox.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// 琉璃鸢尾紫 → 天青：2026 朦胧玻璃主题强调色
val Mint = Color(0xFF6D5DF6)
val MintDeep = Color(0xFF4F40D8)
val MintSoft = Color(0xB8ECE9FF)
val BrandGradTop = Color(0xFF7C5CFF)
val BrandGradBottom = Color(0xFF4D8BFF)

// 半透明磨砂玻璃材质（透出背景弥散柔光）
val GlassCardTop = Color(0xA6FFFFFF)
val GlassCardBottom = Color(0x7AF2EEFF)
val GlassStroke = Color(0xC8FFFFFF)
val GlassHighlight = Color(0xE8FFFFFF)

val PageGradColors = listOf(
    Color(0xFFEAE7FF),
    Color(0xFFF7EBFF),
    Color(0xFFE5F0FF),
    Color(0xFFE7FAF2)
)

// Apple HIG 语义色：Label / Secondary Label / Separator / Grouped Background
val Ink = Color(0xFF171A30)
val Sub = Color(0xFF585E7C)
val LineC = Color(0x2E6D5DF6)
val PageBg = Color(0xFFEFEBFF)
val SurfaceSoft = Color(0x99EFEEFF)
val SegmentTrack = Color(0x336D5DF6)
val ChevronGray = Color(0xFF969EBB)

val ExpenseC = Color(0xFFE5484D)
val IncomeC = Color(0xFF17A865)
val WarnC = Color(0xFFFF9F0A)

private val Scheme = lightColorScheme(
    primary = Mint,
    onPrimary = Color.White,
    primaryContainer = MintSoft,
    onPrimaryContainer = MintDeep,
    secondary = MintDeep,
    onSecondary = Color.White,
    secondaryContainer = MintSoft,
    onSecondaryContainer = MintDeep,
    background = PageBg,
    onBackground = Ink,
    surface = Color(0xF7F5FF),
    onSurface = Ink,
    surfaceVariant = SurfaceSoft,
    onSurfaceVariant = Sub,
    surfaceContainer = Color(0xF7F5FF),
    outline = LineC,
    outlineVariant = LineC,
    error = ExpenseC,
    onError = Color.White
)

@Composable
fun MintBoxTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = Scheme, content = content)
}
