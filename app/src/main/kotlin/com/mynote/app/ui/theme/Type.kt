package com.mynote.app.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

private fun type(size: Int, line: Int, weight: FontWeight = FontWeight.Normal) =
  TextStyle(fontSize = size.sp, lineHeight = line.sp, fontWeight = weight, letterSpacing = 0.sp)

val Typography = Typography(
  titleLarge = type(21, 29, FontWeight.SemiBold),
  titleMedium = type(16, 24, FontWeight.SemiBold),
  titleSmall = type(14, 21, FontWeight.SemiBold),
  bodyLarge = type(16, 25),
  bodyMedium = type(14, 22),
  bodySmall = type(13, 20),
  labelLarge = type(14, 20, FontWeight.Medium),
  labelMedium = type(13, 19, FontWeight.Medium),
  labelSmall = type(12, 17, FontWeight.Medium),
)
