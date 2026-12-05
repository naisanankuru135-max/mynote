package com.mynote.app.data

import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * G-04: Custom Brush Studio Engine.
 * Evaluates 4-node Bezier/piecewise response curves for Pressure/Tilt/Speed -> Size/Opacity,
 * deterministic seeded scatter/size/angle jitter, seamless grain textures, and JSON sharing.
 */
object CustomBrushEngine {

  private val json = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
    prettyPrint = true
  }

  data class DabStyle(
    val radiusDp: Float,
    val alpha: Float,
    val offsetX: Float,
    val offsetY: Float,
    val angleDeg: Float,
  )

  /**
   * Evaluates a 4-control-point curve `(p0, p1, p2, p3)` at normalized input [t] in `0..1`.
   */
  fun evaluateCurve(curve: BrushCurvePoints, t: Float): Float {
    val u = t.coerceIn(0f, 1f)
    val scaled = u * 3f
    val seg = scaled.toInt().coerceIn(0, 2)
    val f = scaled - seg
    val yA = when (seg) {
      0 -> curve.p0
      1 -> curve.p1
      else -> curve.p2
    }
    val yB = when (seg) {
      0 -> curve.p1
      1 -> curve.p2
      else -> curve.p3
    }
    // Smoothstep blend within segment
    val smooth = f * f * (3f - 2f * f)
    return (yA + (yB - yA) * smooth).coerceIn(0.05f, 2.5f)
  }

  /**
   * Computes deterministic dab geometry & opacity for sample [pointIndex] so custom strokes render identically on every redraw.
   */
  fun computeDabStyle(
    profile: CustomBrushProfile,
    pressure01: Float,
    tiltRad: Float,
    speedDpPerSec: Float,
    pointIndex: Int,
  ): DabStyle {
    val p = pressure01.coerceIn(0f, 1f)
    val tNorm = (tiltRad / (PI.toFloat() / 2f)).coerceIn(0f, 1f)
    val vNorm = (speedDpPerSec / 1400f).coerceIn(0f, 1f)

    val sizeMul = evaluateCurve(profile.pressureToSize, p) *
      evaluateCurve(profile.tiltToSize, tNorm) *
      evaluateCurve(profile.speedToSize, vNorm)
    val opacityMul = evaluateCurve(profile.pressureToOpacity, p)

    // Deterministic pseudo-random hashes in [-1, 1] from pointIndex
    val h1 = hashSigned(pointIndex * 73856093 xor 19349663)
    val h2 = hashSigned(pointIndex * 83492791 xor 297121507)
    val h3 = hashSigned(pointIndex * 49979687 xor 15485863)

    val radius = (profile.sizeDp * 0.5f * sizeMul * (1f + h1 * profile.sizeJitterRatio.coerceIn(0f, 0.85f)))
      .coerceIn(0.15f, 48f)
    val alpha = (profile.opacity * opacityMul).coerceIn(0.04f, 1f)

    val distJitter = profile.scatterJitterDp.coerceIn(0f, 28f) * ((h2 + 1f) * 0.5f)
    val angleRad = h3 * PI.toFloat()
    val ox = cos(angleRad) * distJitter
    val oy = sin(angleRad) * distJitter
    val dabAngle = h3 * profile.angleJitterDeg

    return DabStyle(radius, alpha, ox, oy, dabAngle)
  }

  private fun hashSigned(seed: Int): Float {
    var x = seed xor (seed shl 13)
    x = x xor (x ushr 17)
    x = x xor (x shl 5)
    val norm = (x and 0x7FFF) / 32767f
    return (norm * 2f - 1f).coerceIn(-1f, 1f)
  }

  fun exportBrushProfileJson(profile: CustomBrushProfile): String =
    json.encodeToString(profile)

  fun importBrushProfileJson(rawJson: String): Result<CustomBrushProfile> = runCatching {
    json.decodeFromString<CustomBrushProfile>(rawJson.trim())
  }

  fun defaultCustomBrushPresets(): List<CustomBrushProfile> = listOf(
    CustomBrushProfile(
      id = "preset_charcoal_arch",
      name = "建築ラフ木炭",
      baseToolType = PenToolType.PENCIL_FINE,
      sizeDp = 5.5f,
      opacity = 0.86f,
      pressureToSize = BrushCurvePoints(0.35f, 0.65f, 0.9f, 1.35f),
      tiltToSize = BrushCurvePoints(0.75f, 1.0f, 1.45f, 1.9f),
      textureKind = BrushTextureKind.CHARCOAL_GRAIN,
      textureStrength = 0.6f,
      scatterJitterDp = 1.8f,
      sizeJitterRatio = 0.28f,
      stampShape = BrushStampShape.ELLIPSE,
    ),
    CustomBrushProfile(
      id = "preset_watercolor_wash",
      name = "水彩滲み平筆",
      baseToolType = PenToolType.WATERCOLOR,
      sizeDp = 12f,
      opacity = 0.42f,
      pressureToSize = BrushCurvePoints(0.5f, 0.8f, 1.05f, 1.25f),
      speedToSize = BrushCurvePoints(1.25f, 1.05f, 0.85f, 0.65f),
      textureKind = BrushTextureKind.COLD_PRESS_PAPER,
      textureStrength = 0.48f,
      scatterJitterDp = 0.8f,
      sizeJitterRatio = 0.14f,
      stampShape = BrushStampShape.ROUND,
    ),
    CustomBrushProfile(
      id = "preset_calligraphy_flat",
      name = "カリグラフィ強弱",
      baseToolType = PenToolType.CHISEL,
      sizeDp = 4.2f,
      opacity = 0.96f,
      pressureToSize = BrushCurvePoints(0.25f, 0.5f, 0.95f, 1.55f),
      tiltToSize = BrushCurvePoints(0.7f, 0.9f, 1.25f, 1.6f),
      textureKind = BrushTextureKind.CALLIGRAPHY_TIP,
      textureStrength = 0.25f,
      angleJitterDeg = 12f,
      stampShape = BrushStampShape.SQUARE,
    ),
  )
}
