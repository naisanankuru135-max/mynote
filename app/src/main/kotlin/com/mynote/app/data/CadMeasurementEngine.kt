package com.mynote.app.data

import androidx.compose.ui.geometry.Offset
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * G-16: Real-World CAD Scale, Photo Blueprint Calibration & Dynamic Dimension Labels.
 */
object CadMeasurementEngine {

  // A4 standard width = 794 dp = 210 mm -> ~3.78095 dp per real mm at 1:1
  private const val BASE_DP_PER_MM_1_TO_1 = 794f / 210f

  val SCALE_PRESETS: List<Pair<String, Float>> = listOf(
    "1:1" to 1f,
    "1:10" to 10f,
    "1:20" to 20f,
    "1:50" to 50f,
    "1:100" to 100f,
    "1:200" to 200f,
    "1:500" to 500f,
  )

  fun configFromScaleRatio(
    ratioLabel: String,
    scaleDenominator: Float,
    unit: RealWorldUnit,
  ): PageScaleConfig {
    val denom = scaleDenominator.coerceAtLeast(0.01f)
    // On paper at 1:D, 1 drawing mm = D real mm -> 1 real mm = (BASE_DP_PER_MM_1_TO_1 / D) dp
    val dpPerMmReal = BASE_DP_PER_MM_1_TO_1 / denom
    val dpPerUnit = (dpPerMmReal * unit.mmPerUnit).coerceAtLeast(1e-4f)
    return PageScaleConfig(
      enabled = true,
      dpPerUnit = dpPerUnit,
      unit = unit,
      scaleRatioLabel = ratioLabel,
      showDynamicDimensions = true,
    )
  }

  /**
   * Back-calculates real-world scale directly from two reference points drawn over a photo blueprint.
   */
  fun calibrateFromKnownSegment(
    p1Dp: Offset,
    p2Dp: Offset,
    knownRealLength: Float,
    unit: RealWorldUnit,
  ): PageScaleConfig {
    val pixelDp = hypot(p2Dp.x - p1Dp.x, p2Dp.y - p1Dp.y).coerceAtLeast(2f)
    val safeReal = knownRealLength.coerceAtLeast(0.001f)
    val dpPerUnit = (pixelDp / safeReal).coerceAtLeast(1e-4f)
    val dpPerMmReal = dpPerUnit / unit.mmPerUnit
    val estDenom = (BASE_DP_PER_MM_1_TO_1 / dpPerMmReal).coerceIn(0.1f, 100_000f)
    val ratioLabel = if (estDenom >= 1.5f) "1:${estDenom.toInt()}" else "較正済み"
    return PageScaleConfig(
      enabled = true,
      dpPerUnit = dpPerUnit,
      unit = unit,
      scaleRatioLabel = ratioLabel,
      showDynamicDimensions = true,
    )
  }

  fun measureDistanceReal(p1Dp: Offset, p2Dp: Offset, config: PageScaleConfig): Float {
    val distDp = hypot(p2Dp.x - p1Dp.x, p2Dp.y - p1Dp.y)
    return distDp / config.dpPerUnit.coerceAtLeast(1e-4f)
  }

  fun measurePolygonAreaReal(pointsDp: List<NormalizedPoint>, config: PageScaleConfig): Float {
    val areaDpSq = ClosedRegionFiller.computePolygonAreaDpSq(pointsDp)
    val u = config.dpPerUnit.coerceAtLeast(1e-4f)
    return areaDpSq / (u * u)
  }

  fun formatLength(value: Float, unit: RealWorldUnit): String =
    String.format(Locale.US, "%.2f %s", value, unit.symbol)

  fun formatArea(value: Float, unit: RealWorldUnit): String =
    String.format(Locale.US, "%.2f %s", value, unit.areaSymbol)

  /**
   * Produces a concise non-destructive dimension overlay string for [shape] under [config].
   */
  fun measureShapeLabel(shape: ShapeItem, config: PageScaleConfig): String {
    val scale = config.dpPerUnit.coerceAtLeast(1e-4f)
    val left = min(shape.x1, shape.x2)
    val right = max(shape.x1, shape.x2)
    val top = min(shape.y1, shape.y2)
    val bottom = max(shape.y1, shape.y2)
    val wReal = (right - left) / scale
    val hReal = (bottom - top) / scale

    return when (shape.type) {
      ShapeType.LINE, ShapeType.ARROW, ShapeType.DOUBLE_ARROW -> {
        val len = hypot(shape.x2 - shape.x1, shape.y2 - shape.y1) / scale
        formatLength(len, config.unit)
      }
      ShapeType.CIRCLE, ShapeType.ELLIPSE, ShapeType.SPHERE_3D -> {
        val rx = wReal * 0.5f
        val ry = hReal * 0.5f
        val area = PI.toFloat() * rx * ry
        if (abs(rx - ry) < 0.05f * max(rx, ry)) {
          "Ø${String.format(Locale.US, "%.2f", wReal)}${config.unit.symbol} / ${formatArea(area, config.unit)}"
        } else {
          "${String.format(Locale.US, "%.2f×%.2f", wReal, hReal)}${config.unit.symbol} (${formatArea(area, config.unit)})"
        }
      }
      ShapeType.TRIANGLE, ShapeType.RIGHT_TRIANGLE -> {
        val area = 0.5f * wReal * hReal
        "${String.format(Locale.US, "%.2f×%.2f", wReal, hReal)}${config.unit.symbol} (${formatArea(area, config.unit)})"
      }
      ShapeType.POLYGON -> {
        val pts = shape.points
        if (pts.size >= 3) {
          val area = measurePolygonAreaReal(pts, config)
          var perimDp = 0f
          for (i in pts.indices) {
            val a = pts[i]
            val b = pts[(i + 1) % pts.size]
            perimDp += hypot(b.x - a.x, b.y - a.y)
          }
          "L=${formatLength(perimDp / scale, config.unit)} / ${formatArea(area, config.unit)}"
        } else {
          "${String.format(Locale.US, "%.2f×%.2f", wReal, hReal)}${config.unit.symbol}"
        }
      }
      else -> {
        val area = wReal * hReal
        "${String.format(Locale.US, "%.2f×%.2f", wReal, hReal)}${config.unit.symbol} (${formatArea(area, config.unit)})"
      }
    }
  }
}
