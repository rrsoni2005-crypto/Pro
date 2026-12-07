package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

enum class StudioThemeMode(val displayName: String) {
    OBSIDIAN_STUDIO("Obsidian Studio"),
    MIDNIGHT_OLED("Midnight OLED"),
    SLATE_CHARCOAL("Slate Charcoal")
}

private val ObsidianColorScheme = darkColorScheme(
    primary = StudioCyan,
    onPrimary = StudioObsidian,
    primaryContainer = Color(0xFF003B4D),
    onPrimaryContainer = Color(0xFFB3F0FF),
    secondary = StudioAmber,
    onSecondary = StudioObsidian,
    secondaryContainer = Color(0xFF472B00),
    onSecondaryContainer = Color(0xFFFFDFB0),
    tertiary = StudioViolet,
    onTertiary = Color.White,
    background = StudioObsidian,
    onBackground = TextPrimary,
    surface = StudioCarbon,
    onSurface = TextPrimary,
    surfaceVariant = StudioSlate,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = Color(0xFF07090D),
    surfaceContainerLow = StudioCarbon,
    surfaceContainer = StudioSlate,
    surfaceContainerHigh = StudioElevated,
    surfaceContainerHighest = Color(0xFF2A3449),
    outline = StudioBorder,
    outlineVariant = Color(0xFF1F2636),
    error = StudioCoral,
    onError = Color.White
)

private val MidnightOledColorScheme = ObsidianColorScheme.copy(
    background = MidnightObsidian,
    surface = MidnightCarbon,
    surfaceContainerLowest = MidnightObsidian,
    surfaceContainerLow = Color(0xFF07090E),
    surfaceContainer = Color(0xFF10141E),
    surfaceContainerHigh = Color(0xFF181E2C)
)

private val SlateCharcoalColorScheme = ObsidianColorScheme.copy(
    background = Color(0xFF12141B),
    surface = CharcoalSurface,
    surfaceVariant = CharcoalElevated,
    surfaceContainer = CharcoalElevated,
    surfaceContainerHigh = Color(0xFF2E3442)
)

val ProCutShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun ProCutStudioTheme(
    themeMode: StudioThemeMode = StudioThemeMode.OBSIDIAN_STUDIO,
    content: @Composable () -> Unit
) {
    val colorScheme = when (themeMode) {
        StudioThemeMode.OBSIDIAN_STUDIO -> ObsidianColorScheme
        StudioThemeMode.MIDNIGHT_OLED -> MidnightOledColorScheme
        StudioThemeMode.SLATE_CHARCOAL -> SlateCharcoalColorScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = ProCutTypography,
        shapes = ProCutShapes,
        content = content
    )
}
