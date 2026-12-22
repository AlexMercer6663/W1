package com.retrowave.player.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb

/** Цвета интерфейса, собранные из настроек пользователя. */
data class Pal(
    val dark: Boolean,
    val accent: Color,
    val onAccent: Color,
    val text: Color,
    val muted: Color,
    val panel: Color,
    val menu: Color,
    val bg1: Color,
    val bg2: Color,
    val icon: Color,
)

val ACCENT_NAMES = listOf("Оранжевый", "Розовый", "Бирюзовый", "Зелёный", "Фиолетовый", "Красный", "Синий")

val ACCENTS = listOf(
    Color(0xFFFF8A3D),
    Color(0xFFFF4F9A),
    Color(0xFF22D3C5),
    Color(0xFF5BD66B),
    Color(0xFFB36BFF),
    Color(0xFFFF5252),
    Color(0xFF4F9BFF),
)

/** Первый элемент (0) означает «авто»: цвет иконок = цвет текста. */
val ICON_COLORS: List<Int> = listOf(
    0,
    Color(0xFFFFFFFF).toArgb(),
    Color(0xFFFFC857).toArgb(),
    Color(0xFFFF8A3D).toArgb(),
    Color(0xFFFF4F9A).toArgb(),
    Color(0xFF22D3C5).toArgb(),
    Color(0xFF5BD66B).toArgb(),
    Color(0xFFB36BFF).toArgb(),
    Color(0xFF4F9BFF).toArgb(),
    Color(0xFF111111).toArgb(),
)

fun makePal(dark: Boolean, accentIndex: Int, iconColor: Int): Pal {
    val accent = ACCENTS[accentIndex.coerceIn(0, ACCENTS.lastIndex)]
    val text = if (dark) Color(0xFFF3F3F7) else Color(0xFF1B1B22)
    return Pal(
        dark = dark,
        accent = accent,
        onAccent = Color(0xFF1B1000),
        text = text,
        muted = if (dark) Color(0xFFA8A8B8) else Color(0xFF5E5E6E),
        panel = if (dark) Color(0xE6181820) else Color(0xE6FFFFFF),
        menu = if (dark) Color(0xFF2E2E34) else Color(0xFFFFFFFF),
        bg1 = if (dark) Color(0xFF16161F) else Color(0xFFF4F2F8),
        bg2 = if (dark) Color(0xFF08080D) else Color(0xFFE4E0EC),
        icon = if (iconColor == 0) text else Color(iconColor),
    )
}

val LocalPal = staticCompositionLocalOf { makePal(true, 0, 0) }

@Composable
fun RetroTheme(pal: Pal, content: @Composable () -> Unit) {
    val scheme = if (pal.dark) {
        darkColorScheme(
            primary = pal.accent,
            onPrimary = pal.onAccent,
            secondary = pal.accent,
            background = pal.bg2,
            onBackground = pal.text,
            surface = pal.menu,
            onSurface = pal.text,
            surfaceVariant = pal.panel,
            onSurfaceVariant = pal.muted,
            surfaceContainer = pal.menu,
            surfaceContainerHigh = pal.menu,
            outline = pal.muted,
        )
    } else {
        lightColorScheme(
            primary = pal.accent,
            onPrimary = pal.onAccent,
            secondary = pal.accent,
            background = pal.bg2,
            onBackground = pal.text,
            surface = pal.menu,
            onSurface = pal.text,
            surfaceVariant = pal.panel,
            onSurfaceVariant = pal.muted,
            surfaceContainer = pal.menu,
            surfaceContainerHigh = pal.menu,
            outline = pal.muted,
        )
    }
    CompositionLocalProvider(LocalPal provides pal) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}
