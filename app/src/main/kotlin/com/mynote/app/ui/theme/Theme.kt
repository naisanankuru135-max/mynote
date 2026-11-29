package com.mynote.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.mynote.app.data.AppThemePreset

private fun lightSchemeFor(preset: AppThemePreset): ColorScheme = when (preset) {
  AppThemePreset.TEAL -> lightColorScheme(
    primary = Color(0xFF0F766E),
    primaryContainer = Color(0xFFCCFBF1),
    onPrimaryContainer = Color(0xFF134E4A),
    secondary = Color(0xFF475569),
    secondaryContainer = Color(0xFFE2E8F0),
    tertiary = Color(0xFFB45309),
  )
  AppThemePreset.INDIGO -> lightColorScheme(
    primary = primaryLight,
    primaryContainer = Color(0xFFD1E4FF),
    onPrimaryContainer = Color(0xFF001D36),
    secondary = secondaryLight,
    tertiary = tertiaryLight,
  )
  AppThemePreset.WARM_CREAM -> lightColorScheme(
    primary = Color(0xFF8D5524),
    primaryContainer = Color(0xFFFFE5CC),
    onPrimaryContainer = Color(0xFF4E2A0B),
    secondary = Color(0xFF7D6B5D),
    background = Color(0xFFFDF8F2),
    surface = Color(0xFFFDF8F2),
  )
  AppThemePreset.SAKURA -> lightColorScheme(
    primary = Color(0xFFC2185B),
    primaryContainer = Color(0xFFFCE4EC),
    onPrimaryContainer = Color(0xFF6A0B33),
    secondary = Color(0xFF7B5263),
    tertiary = Color(0xFF8E24AA),
  )
  AppThemePreset.FOREST -> lightColorScheme(
    primary = Color(0xFF2E7D32),
    primaryContainer = Color(0xFFC8E6C9),
    onPrimaryContainer = Color(0xFF1B5E20),
    secondary = Color(0xFF4F6F52),
    tertiary = Color(0xFF558B2F),
  )
  AppThemePreset.MONOCHROME -> lightColorScheme(
    primary = Color(0xFF1F2937),
    primaryContainer = Color(0xFFE5E7EB),
    onPrimaryContainer = Color(0xFF111827),
    secondary = Color(0xFF4B5563),
    tertiary = Color(0xFF6B7280),
  )
}

private fun darkSchemeFor(preset: AppThemePreset): ColorScheme = when (preset) {
  AppThemePreset.TEAL -> darkColorScheme(
    primary = Color(0xFF5EEAD4),
    primaryContainer = Color(0xFF115E59),
    secondary = Color(0xFF94A3B8),
    tertiary = Color(0xFFFBBF24),
  )
  AppThemePreset.INDIGO -> darkColorScheme(
    primary = primaryDark,
    primaryContainer = primaryContainerDark,
    secondary = secondaryDark,
    tertiary = tertiaryDark,
  )
  AppThemePreset.WARM_CREAM -> darkColorScheme(
    primary = Color(0xFFE6B17E),
    primaryContainer = Color(0xFF5D3A1A),
    secondary = Color(0xFFC8B6A6),
  )
  AppThemePreset.SAKURA -> darkColorScheme(
    primary = Color(0xFFF48FB1),
    primaryContainer = Color(0xFF880E4F),
    secondary = Color(0xFFCE93D8),
  )
  AppThemePreset.FOREST -> darkColorScheme(
    primary = Color(0xFF81C784),
    primaryContainer = Color(0xFF1B5E20),
    secondary = Color(0xFFA5D6A7),
  )
  AppThemePreset.MONOCHROME -> darkColorScheme(
    primary = Color(0xFFE5E7EB),
    primaryContainer = Color(0xFF374151),
    secondary = Color(0xFF9CA3AF),
  )
}

@Composable
fun MyNoteTheme(
  darkTheme: Boolean = isSystemInDarkTheme(),
  themePreset: AppThemePreset = AppThemePreset.TEAL,
  content: @Composable () -> Unit,
) {
  val colorScheme = if (darkTheme) darkSchemeFor(themePreset) else lightSchemeFor(themePreset)
  MaterialTheme(
    colorScheme = colorScheme,
    typography = Typography,
    content = content,
  )
}
