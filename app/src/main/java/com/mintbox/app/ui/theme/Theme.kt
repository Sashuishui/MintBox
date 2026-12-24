package com.mintbox.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val Mint = Color(0xFF10B981)
val MintDeep = Color(0xFF0B8F6A)
val MintSoft = Color(0xFFDFF7EE)
val Ink = Color(0xFF16241F)
val Sub = Color(0xFF6F817B)
val LineC = Color(0xFFE8F0EC)
val PageBg = Color(0xFFF6FAF8)
val ExpenseC = Color(0xFFE45B57)
val IncomeC = Color(0xFF10B981)
val WarnC = Color(0xFFF59E0B)

private val Scheme = lightColorScheme(
    primary = Mint,
    onPrimary = Color.White,
    primaryContainer = MintSoft,
    onPrimaryContainer = Color(0xFF07513C),
    secondary = Color(0xFF4FBF9F),
    onSecondary = Color.White,
    secondaryContainer = MintSoft,
    onSecondaryContainer = Color(0xFF07513C),
    background = PageBg,
    onBackground = Ink,
    surface = Color.White,
    onSurface = Ink,
    surfaceVariant = Color(0xFFF1F7F4),
    onSurfaceVariant = Sub,
    outline = LineC,
    outlineVariant = LineC,
    error = Color(0xFFE5484D),
    onError = Color.White
)

@Composable
fun MintBoxTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = Scheme, content = content)
}
