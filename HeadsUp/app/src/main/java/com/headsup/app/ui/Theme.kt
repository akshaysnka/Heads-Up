package com.headsup.app.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val Light = lightColorScheme(
    primary = Color(0xFF1F4E79), onPrimary = Color.White, primaryContainer = Color(0xFFD5E4F3), onPrimaryContainer = Color(0xFF0B2A45),
    secondary = Color(0xFF4F6172), secondaryContainer = Color(0xFFDDE6EE), onSecondaryContainer = Color(0xFF17262F),
    tertiary = Color(0xFF8A5300), tertiaryContainer = Color(0xFFFFE0B5), onTertiaryContainer = Color(0xFF3B2300),
    error = Color(0xFFB3261E), errorContainer = Color(0xFFFADAD7), onErrorContainer = Color(0xFF4A0905),
    background = Color(0xFFF7F9FB), surface = Color(0xFFF7F9FB), onSurface = Color(0xFF17202A), onSurfaceVariant = Color(0xFF4A5663),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFF1F4F7), surfaceContainer = Color(0xFFEAEFF3),
    surfaceContainerHigh = Color(0xFFE4EAEF), surfaceContainerHighest = Color(0xFFDDE4EA), surfaceVariant = Color(0xFFDDE4EA), outlineVariant = Color(0xFFC8D1D9),
)
private val Dark = darkColorScheme(
    primary = Color(0xFF9CC7EE), onPrimary = Color(0xFF07304F), primaryContainer = Color(0xFF1F4461), onPrimaryContainer = Color(0xFFD5E4F3),
    secondary = Color(0xFFB7C8D7), secondaryContainer = Color(0xFF33434F), onSecondaryContainer = Color(0xFFDDE6EE),
    tertiary = Color(0xFFFFBE6B), tertiaryContainer = Color(0xFF5C3A00), onTertiaryContainer = Color(0xFFFFE0B5),
    error = Color(0xFFFFB4AB), errorContainer = Color(0xFF70201A), onErrorContainer = Color(0xFFFADAD7),
    background = Color(0xFF10161B), surface = Color(0xFF10161B), onSurface = Color(0xFFE3E9EE), onSurfaceVariant = Color(0xFFB4C0CA),
    surfaceContainerLowest = Color(0xFF0B1014), surfaceContainerLow = Color(0xFF171E24), surfaceContainer = Color(0xFF1C242B),
    surfaceContainerHigh = Color(0xFF263038), surfaceContainerHighest = Color(0xFF313B44), surfaceVariant = Color(0xFF313B44), outlineVariant = Color(0xFF3D4953),
)

@Composable
fun AppTheme(content: @Composable () -> Unit) =
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) Dark else Light, content = content)
