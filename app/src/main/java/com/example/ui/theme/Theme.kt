package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.unit.dp

private fun tuiShapesFor(frameStyle: TuiFrameStyle): Shapes {
    val radius = when (frameStyle) {
        TuiFrameStyle.ROUNDED -> 6.dp
        else -> 0.dp
    }
    return Shapes(
        extraSmall = RoundedCornerShape(radius),
        small = RoundedCornerShape(radius),
        medium = RoundedCornerShape(radius),
        large = RoundedCornerShape(radius),
        extraLarge = RoundedCornerShape(radius),
    )
}

@Composable
fun TuiLogTheme(
    themeId: TuiThemeId = TuiThemeId.TOKYO_NIGHT,
    frameStyle: TuiFrameStyle = TuiFrameStyle.SINGLE,
    fontSizePreset: TuiFontSizePreset = TuiFontSizePreset.STANDARD,
    content: @Composable () -> Unit,
) {
    val colors = tuiColorsFor(themeId)
    val colorScheme = darkColorScheme(
        primary = colors.primary,
        onPrimary = colors.onPrimary,
        primaryContainer = colors.surfaceAlt,
        onPrimaryContainer = colors.primary,
        secondary = colors.secondary,
        onSecondary = colors.onPrimary,
        secondaryContainer = colors.surfaceAlt,
        onSecondaryContainer = colors.secondary,
        tertiary = colors.accent,
        background = colors.bg,
        onBackground = colors.text,
        surface = colors.surface,
        onSurface = colors.text,
        surfaceVariant = colors.surfaceAlt,
        onSurfaceVariant = colors.muted,
        outline = colors.border,
        outlineVariant = colors.borderBright,
        error = colors.error,
        onError = colors.onPrimary,
    )

    CompositionLocalProvider(
        LocalTuiColors provides colors,
        LocalTuiThemeId provides themeId,
        LocalTuiFrameStyle provides frameStyle,
        LocalTuiFontPreset provides fontSizePreset,
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = createTuiTypography(fontSizePreset),
            shapes = tuiShapesFor(frameStyle),
            content = content,
        )
    }
}
