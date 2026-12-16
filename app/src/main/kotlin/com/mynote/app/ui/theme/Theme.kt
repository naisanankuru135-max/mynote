package com.mynote.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import com.mynote.app.data.AppThemePreset

private fun lightSchemeFor(preset: AppThemePreset): ColorScheme = when (preset) {
  AppThemePreset.TEAL -> lightColorScheme(
    primary = Color(0xFF0F766E),
    background = Color(0xFFF5F8F7), surface = Color(0xFFFCFEFD),
    onBackground = Color(0xFF182C30), onSurface = Color(0xFF182C30),
    surfaceContainerLow = Color(0xFFF1F6F5), surfaceContainer = Color(0xFFECF2F1),
    surfaceContainerHigh = Color(0xFFE4EEEB), outlineVariant = Color(0xFFCBDAD7),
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
  AppThemePreset.EINK_HIGH_CONTRAST -> lightColorScheme(
    primary = Color(0xFF000000),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFFFFFFF),
    onPrimaryContainer = Color(0xFF000000),
    secondary = Color(0xFF000000),
    onSecondary = Color(0xFFFFFFFF),
    background = Color(0xFFFFFFFF),
    onBackground = Color(0xFF000000),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF000000),
    surfaceVariant = Color(0xFFF3F4F6),
    onSurfaceVariant = Color(0xFF000000),
    outline = Color(0xFF000000),
  )
}

private fun darkSchemeFor(preset: AppThemePreset): ColorScheme = when (preset) {
  AppThemePreset.TEAL -> darkColorScheme(
    primary = Color(0xFF5EEAD4), onPrimary = Color(0xFF012D2A),
    onPrimaryContainer = Color(0xFFC3FFF4),
    background = Color(0xFF101A1E), surface = Color(0xFF142126),
    onSurface = Color(0xFFE3EFEE), onBackground = Color(0xFFE3EFEE),
    surfaceContainerLow = Color(0xFF19272C), surfaceContainer = Color(0xFF213137),
    surfaceContainerHigh = Color(0xFF2A3E43), outlineVariant = Color(0xFF40555A),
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
  AppThemePreset.EINK_HIGH_CONTRAST -> darkColorScheme(
    primary = Color(0xFFFFFFFF),
    onPrimary = Color(0xFF000000),
    primaryContainer = Color(0xFF000000),
    onPrimaryContainer = Color(0xFFFFFFFF),
    secondary = Color(0xFFFFFFFF),
    onSecondary = Color(0xFF000000),
    background = Color(0xFF000000),
    onBackground = Color(0xFFFFFFFF),
    surface = Color(0xFF000000),
    onSurface = Color(0xFFFFFFFF),
    outline = Color(0xFFFFFFFF),
  )
}

private fun foreground(background: Color) = if (background.luminance() > .179f) Color.Black else Color.White

internal fun ColorScheme.withAccent(rgb: Int?): ColorScheme {
  if (rgb == null) return this
  val raw = Color(rgb or 0xff000000.toInt())
  val target = foreground(surface)
  var accent = raw
  // Keep primary text readable on the theme surface, even for yellow or white.
  for (step in 1..20) {
    val a = accent.luminance()
    val b = surface.luminance()
    if ((maxOf(a,b) + .05f) / (minOf(a,b) + .05f) >= 4.5f) break
    accent = lerp(raw, target, step / 20f)
  }
  val container = lerp(surface, raw, .24f)
  return copy(primary = accent, onPrimary = foreground(accent),
    primaryContainer = container, onPrimaryContainer = foreground(container),
    secondary = accent, onSecondary = foreground(accent), secondaryContainer = container,
    onSecondaryContainer = foreground(container), surfaceTint = accent)
}

@Composable
fun MyNoteTheme(
  darkTheme: Boolean = isSystemInDarkTheme(),
  themePreset: AppThemePreset = AppThemePreset.TEAL,
  accentRgb: Int? = null,
  content: @Composable () -> Unit,
) {
  val effectiveDark = if (themePreset == AppThemePreset.EINK_HIGH_CONTRAST) false else darkTheme
  val colorScheme = if (effectiveDark) darkSchemeFor(themePreset) else lightSchemeFor(themePreset)
  MaterialTheme(
    colorScheme = if (themePreset == AppThemePreset.EINK_HIGH_CONTRAST) colorScheme else colorScheme.withAccent(accentRgb),
    shapes = Shapes(small = RoundedCornerShape(12.dp), medium = RoundedCornerShape(16.dp), large = RoundedCornerShape(20.dp)),
    typography = Typography,
    content = content,
  )
}

/**
 * C-26: Returns a high-contrast Japanese color label so E-Ink monochrome displays clearly distinguish ink colors.
 */
fun einkColorDisplayName(colorHex: Long): String {
  val r = ((colorHex ushr 16) and 0xFF).toInt()
  val g = ((colorHex ushr 8) and 0xFF).toInt()
  val b = (colorHex and 0xFF).toInt()
  val maxC = maxOf(r, g, b)
  val minC = minOf(r, g, b)
  if (maxC - minC < 26) {
    return when {
      maxC < 55 -> "黒"
      maxC > 225 -> "白"
      else -> "灰"
    }
  }
  return when {
    r >= 220 && g >= 200 && b < 110 -> "黄"
    r >= 210 && g in 110..195 && b < 90 -> "橙"
    r >= 210 && b >= 145 && g < 165 -> "桃"
    r > g + 50 && r > b + 50 -> "赤"
    g > r + 40 && g > b + 35 -> "緑"
    b >= 180 && g >= 165 && r < 110 -> "水"
    b > r + 45 && r > 110 && g < 110 -> "紫"
    b >= r + 35 && b >= g -> "青"
    else -> "濃"
  }
}
