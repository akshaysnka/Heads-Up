package com.headsup.app.ui

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

// Built from Material tones, so each colour and the text on it always have enough contrast.
// Blue is for actions, amber for "due soon" and red for overdue. Everything else stays neutral.
internal val LightColors = lightColorScheme(
    primary = Color(0xFF1D60A2), onPrimary = Color(0xFFFFFFFF), primaryContainer = Color(0xFFCEE5FF), onPrimaryContainer = Color(0xFF00315E),
    secondary = Color(0xFF4F6072), onSecondary = Color(0xFFFFFFFF), secondaryContainer = Color(0xFFD1E5F9), onSecondaryContainer = Color(0xFF233241),
    tertiary = Color(0xFF855302), onTertiary = Color(0xFFFFFFFF), tertiaryContainer = Color(0xFFFEDDB8), onTertiaryContainer = Color(0xFF462A01),
    error = Color(0xFFB91C1E), onError = Color(0xFFFFFFFF), errorContainer = Color(0xFFFEDBD6), onErrorContainer = Color(0xFF680106),
    inversePrimary = Color(0xFF9CCAFF), background = Color(0xFFF5FAFF), surface = Color(0xFFF5FAFF), surfaceDim = Color(0xFFD2DBE4),
    surfaceBright = Color(0xFFF5FAFF), surfaceContainerLowest = Color(0xFFFFFFFF), surfaceContainerLow = Color(0xFFECF5FE), surfaceContainer = Color(0xFFE6EFF8),
    surfaceContainerHigh = Color(0xFFE0E9F3), surfaceContainerHighest = Color(0xFFDBE3ED), inverseSurface = Color(0xFF2A3138), onBackground = Color(0xFF161C23),
    onSurface = Color(0xFF161C23), inverseOnSurface = Color(0xFFE9F2FB), surfaceVariant = Color(0xFFDAE4EE), onSurfaceVariant = Color(0xFF444C55),
    outline = Color(0xFF6A737C), outlineVariant = Color(0xFFBEC8D2), surfaceTint = Color(0xFF1D60A2), scrim = Color(0xFF000000),
)
internal val DarkColors = darkColorScheme(
    primary = Color(0xFF9CCAFF), onPrimary = Color(0xFF00315E), primaryContainer = Color(0xFF004784), onPrimaryContainer = Color(0xFFCEE5FF),
    secondary = Color(0xFFB6C9DD), onSecondary = Color(0xFF233241), secondaryContainer = Color(0xFF384859), onSecondaryContainer = Color(0xFFD1E5F9),
    tertiary = Color(0xFFF8BB72), onTertiary = Color(0xFF462A01), tertiaryContainer = Color(0xFF653E00), onTertiaryContainer = Color(0xFFFEDDB8),
    error = Color(0xFFFEB4AB), onError = Color(0xFF680106), errorContainer = Color(0xFF93000C), onErrorContainer = Color(0xFFFEDBD6),
    inversePrimary = Color(0xFF1D60A2), background = Color(0xFF111417), surface = Color(0xFF111417), surfaceDim = Color(0xFF111417),
    surfaceBright = Color(0xFF36393D), surfaceContainerLowest = Color(0xFF0C0E12), surfaceContainerLow = Color(0xFF191C1F), surfaceContainer = Color(0xFF1D2023),
    surfaceContainerHigh = Color(0xFF272A2E), surfaceContainerHighest = Color(0xFF323539), inverseSurface = Color(0xFFDFE3E8), onBackground = Color(0xFFE4E9ED),
    onSurface = Color(0xFFE4E9ED), inverseOnSurface = Color(0xFF2D3134), surfaceVariant = Color(0xFF404850), onSurfaceVariant = Color(0xFFBEC8D2),
    outline = Color(0xFF89929B), outlineVariant = Color(0xFF404850), surfaceTint = Color(0xFF9CCAFF), scrim = Color(0xFF000000),
)
