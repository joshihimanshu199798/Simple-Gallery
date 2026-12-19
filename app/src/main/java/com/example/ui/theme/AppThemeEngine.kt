package com.example.ui.theme

import androidx.compose.ui.graphics.Color

enum class ThemeMode(val label: String) {
    SYSTEM("System"),
    LIGHT("Light"),
    DARK("Dark")
}

data class AccentSwatch(
    val id: String,
    val label: String,
    val lightAccent: Color,
    val darkAccent: Color
)

object AccentPaletteCatalog {
    val swatches: List<AccentSwatch> = listOf(
        AccentSwatch("electric_violet", "Electric Violet", Color(0xFF6C4EFF), Color(0xFF8B72FF)),
        AccentSwatch("lavender", "Soft Lavender", Color(0xFF7E5BEF), Color(0xFFB7A4FF)),
        AccentSwatch("cobalt", "Cobalt", Color(0xFF2563EB), Color(0xFF60A5FA)),
        AccentSwatch("sage", "Sage", Color(0xFF2E6F4E), Color(0xFF4ADE80)),
        AccentSwatch("terracotta", "Terracotta", Color(0xFFC84B28), Color(0xFFE57A5C)),
        AccentSwatch("rose", "Rose", Color(0xFFBE185D), Color(0xFFFB7185))
    )

    fun findById(id: String?): AccentSwatch? = swatches.firstOrNull { it.id == id }
}

enum class GalleryLayoutStyle(
    val displayName: String,
    val tagLabel: String,
    val cardCornerDp: Int
) {
    BENTO_SHOWCASE("Bento Showcase", "STUDIO BENTO", 22),
    MAGAZINE_SPREAD("Magazine Spread", "EDITORIAL", 18),
    SWISS_STUDIO_GRID("Swiss Studio Grid", "SWISS GRID", 14),
    POLAROID_SCRAPBOOK("Polaroid Scrapbook", "ARCHIVAL", 20),
    CINEMA_FILMSTRIP("Cinema Filmstrip", "CINEMA", 20)
}

data class CompleteUiThemeSpec(
    val id: String,
    val name: String,
    val shortBadge: String,
    val isLight: Boolean,
    val layoutStyle: GalleryLayoutStyle,
    val background: Color,
    val backgroundSecondary: Color,
    val surface: Color,
    val surfaceVariant: Color,
    val primaryAccent: Color,
    val onPrimaryAccent: Color,
    val secondaryAccent: Color,
    val onSecondaryAccent: Color,
    val tertiaryAccent: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val borderStroke: Color,
    val topStripBackground: Color,
    val topStripText: Color,
    val captionOverlayBackground: Color,
    val dockBackground: Color
) {
    val modeLabel: String
        get() = if (isLight) "LIGHT" else "DARK"

    val bannerStatusText: String
        get() = "${name.uppercase()}  •  $modeLabel  •  $shortBadge"

    val heroPillText: String
        get() = "$modeLabel • $shortBadge"
}

object AppThemeCatalog {

    val allThemes: List<CompleteUiThemeSpec> = listOf(
        // ==================== AURORA FLAGSHIP THEMES ====================
        CompleteUiThemeSpec(
            id = "aurora_light",
            name = "Aurora Ivory (Light)",
            shortBadge = "AURORA",
            isLight = true,
            layoutStyle = GalleryLayoutStyle.SWISS_STUDIO_GRID,
            background = Color(0xFFFAF8F5),
            backgroundSecondary = Color(0xFFF0EDE8),
            surface = Color(0xFFFFFFFF),
            surfaceVariant = Color(0xFFF0EDE8),
            primaryAccent = Color(0xFF6C4EFF),
            onPrimaryAccent = Color(0xFFFFFFFF),
            secondaryAccent = Color(0xFF9D88FF),
            onSecondaryAccent = Color(0xFFFFFFFF),
            tertiaryAccent = Color(0xFF4F46E5),
            textPrimary = Color(0xFF1B1B20),
            textSecondary = Color(0xFF676670),
            borderStroke = Color(0xFFE4E0D8),
            topStripBackground = Color(0xFFFFFFFF),
            topStripText = Color(0xFF6C4EFF),
            captionOverlayBackground = Color(0xD91B1B20),
            dockBackground = Color(0xFFFFFFFF)
        ),
        CompleteUiThemeSpec(
            id = "aurora_dark",
            name = "Aurora Charcoal (Dark)",
            shortBadge = "AURORA",
            isLight = false,
            layoutStyle = GalleryLayoutStyle.SWISS_STUDIO_GRID,
            background = Color(0xFF0F0F12),
            backgroundSecondary = Color(0xFF16161B),
            surface = Color(0xFF18181D),
            surfaceVariant = Color(0xFF222229),
            primaryAccent = Color(0xFF8B72FF),
            onPrimaryAccent = Color(0xFFFFFFFF),
            secondaryAccent = Color(0xFFB7A4FF),
            onSecondaryAccent = Color(0xFF161224),
            tertiaryAccent = Color(0xFF7C66E6),
            textPrimary = Color(0xFFF5F3F0),
            textSecondary = Color(0xFF9B9AA5),
            borderStroke = Color(0xFF2C2C35),
            topStripBackground = Color(0xFF18181D),
            topStripText = Color(0xFFB7A4FF),
            captionOverlayBackground = Color(0xE00F0F12),
            dockBackground = Color(0xFF18181D)
        ),
        // ==================== 6 LIGHT / DAYLIGHT STUDIO THEMES ====================
        CompleteUiThemeSpec(
            id = "warm_editorial_light",
            name = "Warm Editorial Cream (Light)",
            shortBadge = "EDITORIAL CREAM",
            isLight = true,
            layoutStyle = GalleryLayoutStyle.BENTO_SHOWCASE,
            background = Color(0xFFFAF8F5),
            backgroundSecondary = Color(0xFFF3EFE8),
            surface = Color(0xFFFFFFFF),
            surfaceVariant = Color(0xFFF5F0E8),
            primaryAccent = Color(0xFFC84B28),
            onPrimaryAccent = Color(0xFFFFFFFF),
            secondaryAccent = Color(0xFFD9822B),
            onSecondaryAccent = Color(0xFFFFFFFF),
            tertiaryAccent = Color(0xFF4A7C59),
            textPrimary = Color(0xFF1F1C1A),
            textSecondary = Color(0xFF6B625B),
            borderStroke = Color(0xFFE6DFD5),
            topStripBackground = Color(0xFFFFFFFF),
            topStripText = Color(0xFFC84B28),
            captionOverlayBackground = Color(0xD91F1C1A),
            dockBackground = Color(0xFFFFFDFB)
        ),
        CompleteUiThemeSpec(
            id = "pure_whitewall_light",
            name = "Alabaster Studio (Light)",
            shortBadge = "STUDIO LIGHT",
            isLight = true,
            layoutStyle = GalleryLayoutStyle.BENTO_SHOWCASE,
            background = Color(0xFFFBF9F6),
            backgroundSecondary = Color(0xFFF4EFE8),
            surface = Color(0xFFFFFFFF),
            surfaceVariant = Color(0xFFF3EDE4),
            primaryAccent = Color(0xFFC84B28),
            onPrimaryAccent = Color(0xFFFFFFFF),
            secondaryAccent = Color(0xFFD9822B),
            onSecondaryAccent = Color(0xFFFFFFFF),
            tertiaryAccent = Color(0xFF4A7C59),
            textPrimary = Color(0xFF1F1C1A),
            textSecondary = Color(0xFF6B625B),
            borderStroke = Color(0xFFE5DDD3),
            topStripBackground = Color(0xFFFFFFFF),
            topStripText = Color(0xFFC84B28),
            captionOverlayBackground = Color(0xD91F1C1A),
            dockBackground = Color(0xFFFFFFFF)
        ),
        CompleteUiThemeSpec(
            id = "sakura_matcha_light",
            name = "Sakura & Rose Quartz (Light)",
            shortBadge = "PASTEL BENTO",
            isLight = true,
            layoutStyle = GalleryLayoutStyle.BENTO_SHOWCASE,
            background = Color(0xFFFDF7FA),
            backgroundSecondary = Color(0xFFF8EDF4),
            surface = Color(0xFFFFFFFF),
            surfaceVariant = Color(0xFFF5EBF0),
            primaryAccent = Color(0xFFE11D74),
            onPrimaryAccent = Color(0xFFFFFFFF),
            secondaryAccent = Color(0xFF0D9488),
            onSecondaryAccent = Color(0xFFFFFFFF),
            tertiaryAccent = Color(0xFFF59E0B),
            textPrimary = Color(0xFF281822),
            textSecondary = Color(0xFF6E5664),
            borderStroke = Color(0xFFEAD4E0),
            topStripBackground = Color(0xFFE11D74),
            topStripText = Color(0xFFFFFFFF),
            captionOverlayBackground = Color(0xD9191618),
            dockBackground = Color(0xFFFFFFFF)
        ),
        CompleteUiThemeSpec(
            id = "editorial_magazine_light",
            name = "Editorial Warm Linen (Light)",
            shortBadge = "EDITORIAL",
            isLight = true,
            layoutStyle = GalleryLayoutStyle.MAGAZINE_SPREAD,
            background = Color(0xFFFAF6F0),
            backgroundSecondary = Color(0xFFF2ECE1),
            surface = Color(0xFFFFFFFF),
            surfaceVariant = Color(0xFFEDE5D8),
            primaryAccent = Color(0xFFC84B31),
            onPrimaryAccent = Color(0xFFFFFFFF),
            secondaryAccent = Color(0xFF2D6A4F),
            onSecondaryAccent = Color(0xFFFFFFFF),
            tertiaryAccent = Color(0xFFD97706),
            textPrimary = Color(0xFF1E1915),
            textSecondary = Color(0xFF665A50),
            borderStroke = Color(0xFFDCD0C0),
            topStripBackground = Color(0xFF2B211B),
            topStripText = Color(0xFFFAF6F0),
            captionOverlayBackground = Color(0xD91E1814),
            dockBackground = Color(0xFFFFFDF9)
        ),
        CompleteUiThemeSpec(
            id = "nordic_daylight_light",
            name = "Nordic Cobalt Daylight (Light)",
            shortBadge = "SWISS GRID",
            isLight = true,
            layoutStyle = GalleryLayoutStyle.SWISS_STUDIO_GRID,
            background = Color(0xFFF4F7FB),
            backgroundSecondary = Color(0xFFEAF0F8),
            surface = Color(0xFFFFFFFF),
            surfaceVariant = Color(0xFFE3ECF6),
            primaryAccent = Color(0xFF2563EB),
            onPrimaryAccent = Color(0xFFFFFFFF),
            secondaryAccent = Color(0xFF0D9488),
            onSecondaryAccent = Color(0xFFFFFFFF),
            tertiaryAccent = Color(0xFFF59E0B),
            textPrimary = Color(0xFF0F172A),
            textSecondary = Color(0xFF475569),
            borderStroke = Color(0xFFCBD5E1),
            topStripBackground = Color(0xFF1E40AF),
            topStripText = Color(0xFFFFFFFF),
            captionOverlayBackground = Color(0xD90F172A),
            dockBackground = Color(0xFFFFFFFF)
        ),
        CompleteUiThemeSpec(
            id = "kyoto_washi_light",
            name = "Kyoto Matcha Paper (Light)",
            shortBadge = "ARCHIVAL",
            isLight = true,
            layoutStyle = GalleryLayoutStyle.POLAROID_SCRAPBOOK,
            background = Color(0xFFF4F7F2),
            backgroundSecondary = Color(0xFFE9F0E6),
            surface = Color(0xFFFFFFFF),
            surfaceVariant = Color(0xFFE1EAE0),
            primaryAccent = Color(0xFF15803D),
            onPrimaryAccent = Color(0xFFFFFFFF),
            secondaryAccent = Color(0xFFD97706),
            onSecondaryAccent = Color(0xFFFFFFFF),
            tertiaryAccent = Color(0xFFE11D48),
            textPrimary = Color(0xFF142418),
            textSecondary = Color(0xFF4B6351),
            borderStroke = Color(0xFFC7D8C9),
            topStripBackground = Color(0xFF15803D),
            topStripText = Color(0xFFFFFFFF),
            captionOverlayBackground = Color(0xD9111E15),
            dockBackground = Color(0xFFFFFFFF)
        ),

        // ==================== 6 DARK / PRO DARKROOM THEMES ====================
        CompleteUiThemeSpec(
            id = "obsidian_darkroom_dark",
            name = "Obsidian Darkroom Pro (Dark)",
            shortBadge = "DARKROOM PRO",
            isLight = false,
            layoutStyle = GalleryLayoutStyle.BENTO_SHOWCASE,
            background = Color(0xFF0D0F14),
            backgroundSecondary = Color(0xFF13161E),
            surface = Color(0xFF181C26),
            surfaceVariant = Color(0xFF222736),
            primaryAccent = Color(0xFFF59E0B),
            onPrimaryAccent = Color(0xFF1A1102),
            secondaryAccent = Color(0xFF10B981),
            onSecondaryAccent = Color(0xFF022C1E),
            tertiaryAccent = Color(0xFF38BDF8),
            textPrimary = Color(0xFFF8FAFC),
            textSecondary = Color(0xFF94A3B8),
            borderStroke = Color(0xFF2D3446),
            topStripBackground = Color(0xFF181C26),
            topStripText = Color(0xFFF59E0B),
            captionOverlayBackground = Color(0xE00A0C10),
            dockBackground = Color(0xFF161A24)
        ),
        CompleteUiThemeSpec(
            id = "cyberpunk_tokyo_dark",
            name = "Cyberpunk Neon Tokyo (Dark)",
            shortBadge = "NEON STUDIO",
            isLight = false,
            layoutStyle = GalleryLayoutStyle.CINEMA_FILMSTRIP,
            background = Color(0xFF090B14),
            backgroundSecondary = Color(0xFF101426),
            surface = Color(0xFF151A30),
            surfaceVariant = Color(0xFF1F2746),
            primaryAccent = Color(0xFFFF2A85),
            onPrimaryAccent = Color(0xFFFFFFFF),
            secondaryAccent = Color(0xFF00E5FF),
            onSecondaryAccent = Color(0xFF002026),
            tertiaryAccent = Color(0xFFFFCA3A),
            textPrimary = Color(0xFFF0F4FF),
            textSecondary = Color(0xFF94A3B8),
            borderStroke = Color(0xFF2E3A66),
            topStripBackground = Color(0xFF1A103C),
            topStripText = Color(0xFF00E5FF),
            captionOverlayBackground = Color(0xE0070912),
            dockBackground = Color(0xFF14182C)
        ),
        CompleteUiThemeSpec(
            id = "velvet_cinema_dark",
            name = "Velvet Cinema Lounge (Dark)",
            shortBadge = "CINEMA",
            isLight = false,
            layoutStyle = GalleryLayoutStyle.MAGAZINE_SPREAD,
            background = Color(0xFF14110F),
            backgroundSecondary = Color(0xFF1D1815),
            surface = Color(0xFF26201C),
            surfaceVariant = Color(0xFF332B25),
            primaryAccent = Color(0xFFE06340),
            onPrimaryAccent = Color(0xFFFFFFFF),
            secondaryAccent = Color(0xFFD9822B),
            onSecondaryAccent = Color(0xFF291A00),
            tertiaryAccent = Color(0xFF5D9B72),
            textPrimary = Color(0xFFFAF6F0),
            textSecondary = Color(0xFFC9BFB5),
            borderStroke = Color(0xFF473C35),
            topStripBackground = Color(0xFF2C221D),
            topStripText = Color(0xFFF6D5C6),
            captionOverlayBackground = Color(0xE0110E0C),
            dockBackground = Color(0xFF211B18)
        ),
        CompleteUiThemeSpec(
            id = "midnight_nordic_dark",
            name = "Midnight Nordic Slate (Dark)",
            shortBadge = "SWISS SLATE",
            isLight = false,
            layoutStyle = GalleryLayoutStyle.SWISS_STUDIO_GRID,
            background = Color(0xFF0B111E),
            backgroundSecondary = Color(0xFF111A2E),
            surface = Color(0xFF17223B),
            surfaceVariant = Color(0xFF223152),
            primaryAccent = Color(0xFF38BDF8),
            onPrimaryAccent = Color(0xFF042233),
            secondaryAccent = Color(0xFF34D399),
            onSecondaryAccent = Color(0xFF03291D),
            tertiaryAccent = Color(0xFFF59E0B),
            textPrimary = Color(0xFFF1F5F9),
            textSecondary = Color(0xFF94A3B8),
            borderStroke = Color(0xFF2E4068),
            topStripBackground = Color(0xFF0F2942),
            topStripText = Color(0xFF7DD3FC),
            captionOverlayBackground = Color(0xE0080D18),
            dockBackground = Color(0xFF152036)
        ),
        CompleteUiThemeSpec(
            id = "forest_analog_dark",
            name = "Forest Analog Film (Dark)",
            shortBadge = "ANALOG FILM",
            isLight = false,
            layoutStyle = GalleryLayoutStyle.POLAROID_SCRAPBOOK,
            background = Color(0xFF0B1510),
            backgroundSecondary = Color(0xFF12221A),
            surface = Color(0xFF182C22),
            surfaceVariant = Color(0xFF223D30),
            primaryAccent = Color(0xFF4ADE80),
            onPrimaryAccent = Color(0xFF052912),
            secondaryAccent = Color(0xFFEAB308),
            onSecondaryAccent = Color(0xFF261B00),
            tertiaryAccent = Color(0xFFF97316),
            textPrimary = Color(0xFFECFDF5),
            textSecondary = Color(0xFFA7C4B5),
            borderStroke = Color(0xFF2E5240),
            topStripBackground = Color(0xFF143324),
            topStripText = Color(0xFF86EFAC),
            captionOverlayBackground = Color(0xE009120D),
            dockBackground = Color(0xFF16281F)
        ),
        CompleteUiThemeSpec(
            id = "oled_pitch_black_dark",
            name = "Darkroom Charcoal (Dark)",
            shortBadge = "DARKROOM",
            isLight = false,
            layoutStyle = GalleryLayoutStyle.BENTO_SHOWCASE,
            background = Color(0xFF0E0E10),
            backgroundSecondary = Color(0xFF121215),
            surface = Color(0xFF18181C),
            surfaceVariant = Color(0xFF222228),
            primaryAccent = Color(0xFFE57A5C),
            onPrimaryAccent = Color(0xFFFFFFFF),
            secondaryAccent = Color(0xFFD9822B),
            onSecondaryAccent = Color(0xFFFFFFFF),
            tertiaryAccent = Color(0xFF22C55E),
            textPrimary = Color(0xFFF5F5F7),
            textSecondary = Color(0xFF9A9AA4),
            borderStroke = Color(0xFF252529),
            topStripBackground = Color(0xFF18181C),
            topStripText = Color(0xFFE57A5C),
            captionOverlayBackground = Color(0xE60E0E10),
            dockBackground = Color(0xFF18181C)
        )
    )

    val defaultDarkTheme: CompleteUiThemeSpec =
        allThemes.first { it.id == "aurora_dark" }

    val defaultLightTheme: CompleteUiThemeSpec =
        allThemes.first { it.id == "aurora_light" }

    val lightThemes: List<CompleteUiThemeSpec> = allThemes.filter { it.isLight }
    val darkThemes: List<CompleteUiThemeSpec> = allThemes.filter { !it.isLight }

    fun findById(id: String): CompleteUiThemeSpec {
        return allThemes.firstOrNull { it.id == id } ?: defaultDarkTheme
    }
}
