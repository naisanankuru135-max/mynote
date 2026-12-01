package com.mynote.app.data

import org.junit.Assert.assertEquals
import org.junit.Test

class PaperGradientMathTest {

  @Test
  fun endpoints_0deg_runsLeftToRightAtVerticalCenter() {
    val ep = PaperGradientMath.endpoints(angleDeg = 0f, left = 10f, top = 20f, width = 200f, height = 100f)
    assertEquals(10f, ep.startX, 1e-3f)
    assertEquals(70f, ep.startY, 1e-3f)
    assertEquals(210f, ep.endX, 1e-3f)
    assertEquals(70f, ep.endY, 1e-3f)
  }

  @Test
  fun endpoints_90deg_runsTopToBottomAtHorizontalCenter() {
    val ep = PaperGradientMath.endpoints(angleDeg = 90f, left = 10f, top = 20f, width = 200f, height = 100f)
    assertEquals(110f, ep.startX, 1e-3f)
    assertEquals(20f, ep.startY, 1e-3f)
    assertEquals(110f, ep.endX, 1e-3f)
    assertEquals(120f, ep.endY, 1e-3f)
  }

  @Test
  fun endpoints_135deg_runsTopRightTowardBottomLeftWithMidpointSymmetry() {
    val ep = PaperGradientMath.endpoints(angleDeg = 135f, left = 0f, top = 0f, width = 200f, height = 100f)
    // cos(135) = -sqrt(2)/2 -> startX > endX; sin(135) = +sqrt(2)/2 -> startY < endY
    val halfDiagRatio = 0.70710677f
    assertEquals(100f + 100f * halfDiagRatio, ep.startX, 1e-2f)
    assertEquals(50f - 50f * halfDiagRatio, ep.startY, 1e-2f)
    assertEquals(100f - 100f * halfDiagRatio, ep.endX, 1e-2f)
    assertEquals(50f + 50f * halfDiagRatio, ep.endY, 1e-2f)
    assertEquals(100f, (ep.startX + ep.endX) / 2f, 1e-3f)
    assertEquals(50f, (ep.startY + ep.endY) / 2f, 1e-3f)
  }

  @Test
  fun endpoints_180deg_runsRightToLeftAtVerticalCenter() {
    val ep = PaperGradientMath.endpoints(angleDeg = 180f, left = 10f, top = 20f, width = 200f, height = 100f)
    assertEquals(210f, ep.startX, 1e-3f)
    assertEquals(70f, ep.startY, 1e-3f)
    assertEquals(10f, ep.endX, 1e-3f)
    assertEquals(70f, ep.endY, 1e-3f)
  }
}
