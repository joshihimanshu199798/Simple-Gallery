package com.example.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * The three appearance modes of the single Simple Gallery theme: MINIMAL.
 */
enum class ThemeMode(val label: String) {
    LIGHT("Minimal Light"),
    DARK("Minimal Dark"),
    SYSTEM("Follow System")
}

/**
 * Single cohesive design token spec for the MINIMAL theme.
 * Supports Minimal Light (clean warm-white) and Minimal Dark (deep charcoal).
 */
data class MinimalThemeSpec(
    val isLight: Boolean,
    val background: Color,
    val backgroundSecondary: Color,
    val surface: Color,
    val surfaceVariant: Color,
    val primaryAccent: Color,
    val onPrimaryAccent: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val borderStroke: Color,
    val selectedSurface: Color,
    val dockBackground: Color,
    val captionOverlayBackground: Color,
    val placeholder: Color
) {
    val name: String
        get() = if (isLight) "Minimal Light" else "Minimal Dark"

    val modeLabel: String
        get() = if (isLight) "LIGHT" else "DARK"
}

object MinimalTheme {
    const val THEME_NAME = "Minimal"

    val Light: MinimalThemeSpec = MinimalThemeSpec(
        isLight = true,
        background = MinimalLightBackground,
        backgroundSecondary = MinimalLightSurfaceSubtle,
        surface = MinimalLightSurface,
        surfaceVariant = MinimalLightSurfaceVariant,
        primaryAccent = MinimalLightPrimary,
        onPrimaryAccent = MinimalLightOnPrimary,
        textPrimary = MinimalLightTextPrimary,
        textSecondary = MinimalLightTextSecondary,
        borderStroke = MinimalLightDivider,
        selectedSurface = MinimalLightSelected,
        dockBackground = MinimalLightDock,
        captionOverlayBackground = MinimalLightCaptionOverlay,
        placeholder = MinimalLightPlaceholder
    )

    val Dark: MinimalThemeSpec = MinimalThemeSpec(
        isLight = false,
        background = MinimalDarkBackground,
        backgroundSecondary = MinimalDarkSurfaceSubtle,
        surface = MinimalDarkSurface,
        surfaceVariant = MinimalDarkSurfaceVariant,
        primaryAccent = MinimalDarkPrimary,
        onPrimaryAccent = MinimalDarkOnPrimary,
        textPrimary = MinimalDarkTextPrimary,
        textSecondary = MinimalDarkTextSecondary,
        borderStroke = MinimalDarkDivider,
        selectedSurface = MinimalDarkSelected,
        dockBackground = MinimalDarkDock,
        captionOverlayBackground = MinimalDarkCaptionOverlay,
        placeholder = MinimalDarkPlaceholder
    )

    fun resolve(mode: ThemeMode, systemInDarkTheme: Boolean): MinimalThemeSpec = when (mode) {
        ThemeMode.LIGHT -> Light
        ThemeMode.DARK -> Dark
        ThemeMode.SYSTEM -> if (systemInDarkTheme) Dark else Light
    }
}
