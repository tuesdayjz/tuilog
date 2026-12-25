package com.example.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

enum class TuiThemeId(val storageKey: String, val label: String, val shortTag: String) {
    TOKYO_NIGHT("tokyo_night", "Tokyo Night", "TOKYO"),
    AMBER("amber", "Amber CRT", "AMBER"),
    GREEN("green", "CRT Green", "GREEN");

    companion object {
        fun fromKey(key: String?): TuiThemeId =
            entries.firstOrNull { it.storageKey == key } ?: TOKYO_NIGHT
    }
}

enum class TuiFrameStyle(val storageKey: String, val label: String, val preview: String) {
    SINGLE("single", "Single", "┌─┐"),
    DOUBLE("double", "Double", "╔═╗"),
    ROUNDED("rounded", "Rounded", "╭─╮"),
    ASCII("ascii", "ASCII", "+-+");

    companion object {
        fun fromKey(key: String?): TuiFrameStyle =
            entries.firstOrNull { it.storageKey == key } ?: SINGLE
    }
}

enum class TuiFontSizePreset(val storageKey: String, val label: String, val bodySp: Float, val smallSp: Float, val titleSp: Float) {
    COMPACT("compact", "S / Compact", 12f, 10f, 14f),
    STANDARD("standard", "M / Standard", 14f, 11.5f, 16f),
    LARGE("large", "L / Large", 16f, 13f, 18f);

    companion object {
        fun fromKey(key: String?): TuiFontSizePreset =
            entries.firstOrNull { it.storageKey == key } ?: STANDARD
    }
}

@Immutable
data class TuiColors(
    val bg: Color,
    val surface: Color,
    val surfaceAlt: Color,
    val primary: Color,
    val onPrimary: Color,
    val secondary: Color,
    val accent: Color,
    val text: Color,
    val muted: Color,
    val border: Color,
    val borderBright: Color,
    val ok: Color,
    val warn: Color,
    val error: Color,
    val isDark: Boolean = true,
)

val TokyoNightTuiColors = TuiColors(
    bg = Color(0xFF16161E),
    surface = Color(0xFF1A1B26),
    surfaceAlt = Color(0xFF24283B),
    primary = Color(0xFF7AA2F7),
    onPrimary = Color(0xFF10121A),
    secondary = Color(0xFFBB9AF7),
    accent = Color(0xFF7DCFFF),
    text = Color(0xFFC0CAF5),
    muted = Color(0xFF6B7399),
    border = Color(0xFF3B4261),
    borderBright = Color(0xFF565F89),
    ok = Color(0xFF9ECE6A),
    warn = Color(0xFFE0AF68),
    error = Color(0xFFF7768E),
)

val AmberCrtTuiColors = TuiColors(
    bg = Color(0xFF0D0A06),
    surface = Color(0xFF161109),
    surfaceAlt = Color(0xFF21190D),
    primary = Color(0xFFFFB000),
    onPrimary = Color(0xFF171005),
    secondary = Color(0xFFFF7A00),
    accent = Color(0xFFFFD166),
    text = Color(0xFFFFE4B5),
    muted = Color(0xFFA68446),
    border = Color(0xFF5C4315),
    borderBright = Color(0xFF9C7022),
    ok = Color(0xFFB6E354),
    warn = Color(0xFFFF9500),
    error = Color(0xFFFF5A36),
)

val CrtGreenTuiColors = TuiColors(
    bg = Color(0xFF050B06),
    surface = Color(0xFF0B150D),
    surfaceAlt = Color(0xFF122416),
    primary = Color(0xFF33FF66),
    onPrimary = Color(0xFF031407),
    secondary = Color(0xFF00D47E),
    accent = Color(0xFF8CFFAD),
    text = Color(0xFFC8FFD6),
    muted = Color(0xFF5A9C6B),
    border = Color(0xFF1E522B),
    borderBright = Color(0xFF348A49),
    ok = Color(0xFF7CFF9B),
    warn = Color(0xFFE6D44B),
    error = Color(0xFFFF5F56),
)

fun tuiColorsFor(themeId: TuiThemeId): TuiColors = when (themeId) {
    TuiThemeId.TOKYO_NIGHT -> TokyoNightTuiColors
    TuiThemeId.AMBER -> AmberCrtTuiColors
    TuiThemeId.GREEN -> CrtGreenTuiColors
}

val LocalTuiColors = staticCompositionLocalOf { TokyoNightTuiColors }
val LocalTuiThemeId = staticCompositionLocalOf { TuiThemeId.TOKYO_NIGHT }
val LocalTuiFrameStyle = staticCompositionLocalOf { TuiFrameStyle.SINGLE }
val LocalTuiFontPreset = staticCompositionLocalOf { TuiFontSizePreset.STANDARD }
