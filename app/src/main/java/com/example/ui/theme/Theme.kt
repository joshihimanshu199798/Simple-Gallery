package com.example.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

val LocalMinimalTheme = staticCompositionLocalOf {
    MinimalTheme.Dark
}

fun MinimalThemeSpec.toMaterialColorScheme(): ColorScheme {
    return if (isLight) {
        lightColorScheme(
            primary = primaryAccent,
            onPrimary = onPrimaryAccent,
            primaryContainer = selectedSurface,
            onPrimaryContainer = textPrimary,
            secondary = textSecondary,
            onSecondary = onPrimaryAccent,
            secondaryContainer = surfaceVariant,
            onSecondaryContainer = textPrimary,
            tertiary = textPrimary,
            onTertiary = onPrimaryAccent,
            tertiaryContainer = surfaceVariant,
            onTertiaryContainer = textPrimary,
            background = background,
            onBackground = textPrimary,
            surface = surface,
            onSurface = textPrimary,
            surfaceVariant = surfaceVariant,
            onSurfaceVariant = textSecondary,
            outline = borderStroke,
            outlineVariant = borderStroke,
            error = MinimalLightError,
            onError = Color.White
        )
    } else {
        darkColorScheme(
            primary = primaryAccent,
            onPrimary = onPrimaryAccent,
            primaryContainer = selectedSurface,
            onPrimaryContainer = textPrimary,
            secondary = textSecondary,
            onSecondary = onPrimaryAccent,
            secondaryContainer = surfaceVariant,
            onSecondaryContainer = textPrimary,
            tertiary = textPrimary,
            onTertiary = onPrimaryAccent,
            tertiaryContainer = surfaceVariant,
            onTertiaryContainer = textPrimary,
            background = background,
            onBackground = textPrimary,
            surface = surface,
            onSurface = textPrimary,
            surfaceVariant = surfaceVariant,
            onSurfaceVariant = textSecondary,
            outline = borderStroke,
            outlineVariant = borderStroke,
            error = MinimalDarkError,
            onError = MinimalDarkOnError
        )
    }
}

@Composable
fun SimpleGalleryTheme(
    themeSpec: MinimalThemeSpec = MinimalTheme.Dark,
    content: @Composable () -> Unit
) {
    val colorScheme = themeSpec.toMaterialColorScheme()

    CompositionLocalProvider(LocalMinimalTheme provides themeSpec) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            content = content
        )
    }
}
