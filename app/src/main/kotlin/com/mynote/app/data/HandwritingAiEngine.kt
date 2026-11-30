package com.mynote.app.data

import androidx.compose.ui.graphics.Color
import androidx.ink.brush.compose.composeColor
import androidx.ink.brush.compose.copyWithComposeColor
import androidx.ink.strokes.MutableStrokeInputBatch
import androidx.ink.strokes.Stroke
import androidx.ink.strokes.StrokeInput
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.round
import kotlin.math.sin
import kotlin.math.sqrt

data class LocalMathResult(
  val expression: String,
  val answer: String?,
  val needsAiFallback: Boolean,
)

data class SpellIssue(
  val word: String,
  val suggestions: List<String>,
)

/**
 * Pure algorithmic handwriting & vector AI engine covering:
 * - Item 01: Handwriting slant straighten & alignment
 * - Item 02: Handwriting reflow within target width
 * - Item 03: Live offline math solver on trailing `=` (with linear equation support)
 * - Item 04: Stroke stabilization & pressure curve shaping
 * - Item 06: Handwriting spellcheck + personal dictionary suggestions
 * - Item 25: Batch stroke recolor/resize + Snap-to-Grid
 */
object HandwritingAiEngine {

  private val ACADEMIC_VOCAB = listOf(
    "algorithm", "analysis", "anatomy", "application", "architecture", "biology", "calculus",
    "category", "chemistry", "compare", "component", "conclusion", "constitution", "context",
    "coordinate", "correlation", "definition", "derivative", "diagram", "difference", "dimension",
    "economics", "election", "empirical", "energy", "equation", "evaluate", "evidence", "example",
    "experiment", "explanation", "feature", "feedback", "formula", "function", "geometry", "grammar",
    "hypothesis", "identity", "important", "integral", "interface", "knowledge", "language", "layout",
    "library", "linear", "literature", "logic", "matrix", "meaning", "memory", "method", "molecule",
    "network", "notebook", "observation", "optimize", "parallel", "parameter", "physics", "practice",
    "principle", "probability", "process", "property", "psychology", "question", "ratio", "reaction",
    "reference", "regression", "relation", "research", "review", "science", "sentence", "sequence",
    "solution", "statistics", "strategy", "structure", "summary", "synthesis", "system", "theorem",
    "theory", "translate", "triangle", "variable", "vector", "velocity", "vocabulary",
  )

  fun stabilizeStroke(
    timedStroke: TimedStroke,
    stabilization01: Float,
    pressureGamma: Float = 1f,
  ): TimedStroke {
    val stab = stabilization01.coerceIn(0f, 1f)
    val gamma = pressureGamma.coerceIn(0.4f, 2.2f)
    if (stab <= 0.01f && abs(gamma - 1f) <= 0.02f) return timedStroke

    val src = timedStroke.stroke
    val n = src.inputs.size
    if (n <= 2) return timedStroke

    val pts = Array(n) { StrokeInput() }
    for (i in 0 until n) src.inputs.populate(i, pts[i])

    val batch = MutableStrokeInputBatch()
    val window = if (stab >= 0.65f) 3 else if (stab >= 0.25f) 2 else 1

    for (i in 0 until n) {
      val cur = pts[i]
      val (fx, fy) = if (i == 0 || i == n - 1 || stab <= 0.01f) {
        cur.x to cur.y
      } else {
        var sumX = 0f
        var sumY = 0f
        var wSum = 0f
        for (k in (i - window).coerceAtLeast(0)..(i + window).coerceAtMost(n - 1)) {
          val dist = abs(k - i)
          val w = 1f / (1f + dist * 0.7f)
          sumX += pts[k].x * w
          sumY += pts[k].y * w
          wSum += w
        }
        val avgX = sumX / wSum
        val avgY = sumY / wSum
        (cur.x * (1f - stab) + avgX * stab) to (cur.y * (1f - stab) + avgY * stab)
      }
      val adjPressure = if (cur.pressure >= 0f) {
        cur.pressure.coerceIn(0f, 1f).pow(gamma)
      } else {
        cur.pressure
      }
      batch.add(
        type = cur.toolType,
        x = fx,
        y = fy,
        elapsedTimeMillis = cur.elapsedTimeMillis,
        strokeUnitLengthCm = cur.strokeUnitLengthCm,
        pressure = adjPressure,
        tiltRadians = cur.tiltRadians,
        orientationRadians = cur.orientationRadians,
      )
    }
    return timedStroke.copy(stroke = Stroke(brush = src.brush, inputs = batch))
  }

  /**
   * Estimates dominant writing slant via 2D covariance across stroke points, rotates back to
   * horizontal (clamped to +/-25 deg to avoid flipping vertical drawings), and returns adjusted strokes.
   */
  fun straightenAndAlignStrokes(strokes: List<TimedStroke>): List<TimedStroke> {
    if (strokes.isEmpty()) return strokes
    val xs = mutableListOf<Float>()
    val ys = mutableListOf<Float>()
    val reusable = StrokeInput()
    strokes.forEach { ts ->
      for (i in 0 until ts.stroke.inputs.size) {
        ts.stroke.inputs.populate(i, reusable)
        xs.add(reusable.x)
        ys.add(reusable.y)
      }
    }
    if (xs.size < 4) return strokes
    val cx = xs.average().toFloat()
    val cy = ys.average().toFloat()
    var sxx = 0.0
    var syy = 0.0
    var sxy = 0.0
    for (i in xs.indices) {
      val dx = (xs[i] - cx).toDouble()
      val dy = (ys[i] - cy).toDouble()
      sxx += dx * dx
      syy += dy * dy
      sxy += dx * dy
    }
    val rawAngle = 0.5 * atan2(2.0 * sxy, sxx - syy)
    val maxRad = 25.0 * PI / 180.0
    if (abs(rawAngle) > maxRad) {
      // Nearly vertical block: leave orientation alone
      return strokes
    }
    val corr = (-rawAngle).toFloat()
    if (abs(corr) < 0.015f) return strokes
    val cosA = cos(corr)
    val sinA = sin(corr)

    return strokes.map { ts ->
      val src = ts.stroke
      val batch = MutableStrokeInputBatch()
      val inp = StrokeInput()
      for (i in 0 until src.inputs.size) {
        src.inputs.populate(i, inp)
        val dx = inp.x - cx
        val dy = inp.y - cy
        batch.add(
          type = inp.toolType,
          x = cx + dx * cosA - dy * sinA,
          y = cy + dx * sinA + dy * cosA,
          elapsedTimeMillis = inp.elapsedTimeMillis,
          strokeUnitLengthCm = inp.strokeUnitLengthCm,
          pressure = inp.pressure,
          tiltRadians = inp.tiltRadians,
          orientationRadians = inp.orientationRadians,
        )
      }
      ts.copy(stroke = Stroke(brush = src.brush, inputs = batch))
    }
  }

  /**
   * Groups lassoed strokes into left-to-right word/glyph clusters and reflows them cleanly
   * within [targetWidthDp] while preserving stroke shapes.
   */
  fun reflowStrokesToWidth(
    strokes: List<TimedStroke>,
    targetWidthDp: Float,
  ): List<TimedStroke> {
    if (strokes.size <= 1) return strokes
    val safeWidth = targetWidthDp.coerceAtLeast(120f)
    data class BoxedStroke(val ts: TimedStroke, val minX: Float, val minY: Float, val maxX: Float, val maxY: Float)

    val boxed = strokes.mapNotNull { ts ->
      val b = ts.stroke.shape.computeBoundingBox() ?: return@mapNotNull null
      BoxedStroke(ts, b.xMin, b.yMin, b.xMax, b.yMax)
    }
    if (boxed.isEmpty()) return strokes

    val originX = boxed.minOf { it.minX }
    val originY = boxed.minOf { it.minY }
    val avgH = boxed.map { (it.maxY - it.minY).coerceAtLeast(14f) }.average().toFloat()
    val lineBucketH = (avgH * 1.4f).coerceAtLeast(24f)
    val lineStepY = (avgH * 1.65f).coerceIn(28f, 72f)
    val wordGapX = (avgH * 0.45f).coerceIn(10f, 30f)

    val sorted = boxed.sortedWith(
      compareBy<BoxedStroke> { ((it.minY - originY) / lineBucketH).toInt() }.thenBy { it.minX },
    )

    // Group nearby strokes horizontally into connected character/word clusters so cursive glyphs stay intact
    val clusters = mutableListOf<MutableList<BoxedStroke>>()
    for (item in sorted) {
      val cur = clusters.lastOrNull()
      val prevRight = cur?.maxOf { it.maxX } ?: Float.NEGATIVE_INFINITY
      val prevBucket = cur?.let { ((it.first().minY - originY) / lineBucketH).toInt() } ?: -1
      val itemBucket = ((item.minY - originY) / lineBucketH).toInt()
      if (cur != null && prevBucket == itemBucket && item.minX <= prevRight + avgH * 0.35f) {
        cur.add(item)
      } else {
        clusters.add(mutableListOf(item))
      }
    }

    val output = mutableListOf<TimedStroke>()
    var cursorX = originX
    var cursorY = originY
    for (cluster in clusters) {
      val cMinX = cluster.minOf { it.minX }
      val cMaxX = cluster.maxOf { it.maxX }
      val cMinY = cluster.minOf { it.minY }
      val cWidth = (cMaxX - cMinX).coerceAtLeast(8f)
      if (cursorX > originX && (cursorX - originX) + cWidth > safeWidth) {
        cursorX = originX
        cursorY += lineStepY
      }
      val dx = cursorX - cMinX
      val dy = cursorY - cMinY
      cluster.forEach { bs ->
        output.add(StrokeTransform.transform(bs.ts, dx = dx, dy = dy))
      }
      cursorX += cWidth + wordGapX
    }
    return output
  }

  fun restyleStrokes(
    strokes: List<TimedStroke>,
    colorHex: Long?,
    sizeDp: Float?,
    alpha: Float? = null,
  ): List<TimedStroke> {
    if (strokes.isEmpty()) return strokes
    return strokes.map { ts ->
      var nextBrush = ts.stroke.brush
      if (colorHex != null || alpha != null) {
        val baseColor = if (colorHex != null) Color(colorHex) else nextBrush.composeColor
        val effAlpha = alpha ?: baseColor.alpha
        nextBrush = nextBrush.copyWithComposeColor(color = baseColor.copy(alpha = effAlpha.coerceIn(0.05f, 1f)))
      }
      if (sizeDp != null) {
        val safeSize = sizeDp.coerceIn(0.5f, 64f)
        val safeEps = nextBrush.epsilon.coerceIn(0.01f, safeSize)
        nextBrush = nextBrush.copy(size = safeSize, epsilon = safeEps)
      }
      ts.copy(stroke = Stroke(brush = nextBrush, inputs = ts.stroke.inputs))
    }
  }

  fun snapStrokeToGrid(timedStroke: TimedStroke, gridStepDp: Float = 24f): TimedStroke {
    val step = gridStepDp.coerceAtLeast(4f)
    val src = timedStroke.stroke
    if (src.inputs.size <= 1) return timedStroke
    val batch = MutableStrokeInputBatch()
    val reusable = StrokeInput()
    for (i in 0 until src.inputs.size) {
      src.inputs.populate(i, reusable)
      val sx = round(reusable.x / step) * step
      val sy = round(reusable.y / step) * step
      // Blend strongly toward snapped grid coordinates while keeping smooth corners
      val gx = if (i == 0 || i == src.inputs.size - 1) sx else reusable.x * 0.3f + sx * 0.7f
      val gy = if (i == 0 || i == src.inputs.size - 1) sy else reusable.y * 0.3f + sy * 0.7f
      batch.add(
        type = reusable.toolType,
        x = gx,
        y = gy,
        elapsedTimeMillis = reusable.elapsedTimeMillis,
        strokeUnitLengthCm = reusable.strokeUnitLengthCm,
        pressure = reusable.pressure,
        tiltRadians = reusable.tiltRadians,
        orientationRadians = reusable.orientationRadians,
      )
    }
    return timedStroke.copy(stroke = Stroke(brush = src.brush, inputs = batch))
  }

  /**
   * Detects expressions ending with `=` (or full-width `＝`) and evaluates arithmetic,
   * functions (`sqrt`, `sin`, `cos`, `tan`, `log`, `ln`), and 1-variable linear equations cleanly offline.
   */
  fun evaluateIfTrailingEquals(recognizedText: String): LocalMathResult? {
    val normalized = recognizedText
      .replace('＝', '=')
      .replace('＋', '+')
      .replace('－', '-')
      .replace('×', '*')
      .replace('÷', '/')
      .replace("√", "sqrt")
      .trim()
    if (!normalized.contains('=')) return null

    // Case 1: linear equation e.g. "2x + 5 = 13"
    val sides = normalized.split('=')
    if (sides.size == 2 && sides[1].trim().isNotEmpty() && ('x' in normalized || 'X' in normalized)) {
      val solved = solveLinearEquation(sides[0].lowercase(), sides[1].lowercase())
      if (solved != null) {
        return LocalMathResult(normalized, "x = ${formatNumber(solved)}", needsAiFallback = false)
      }
      return LocalMathResult(normalized, null, needsAiFallback = true)
    }

    // Case 2: trailing equals expression e.g. "125 * 4 =" or "sqrt(16) + 2^3 ="
    val expr = normalized.substringBefore('=').trim()
    if (expr.isBlank()) return null
    val valResult = runCatching { MathParser(expr.lowercase()).parseExpression() }.getOrNull()
    return if (valResult != null && valResult.isFinite()) {
      LocalMathResult(expr, formatNumber(valResult), needsAiFallback = false)
    } else {
      LocalMathResult(expr, null, needsAiFallback = true)
    }
  }

  private fun solveLinearEquation(lhs: String, rhs: String): Double? {
    fun evalAt(side: String, xVal: Double): Double? {
      val substituted = insertImplicitMultiplication(side)
        .replace("x", "(${xVal})")
      return runCatching { MathParser(substituted).parseExpression() }.getOrNull()
    }
    val f0 = (evalAt(lhs, 0.0) ?: return null) - (evalAt(rhs, 0.0) ?: return null)
    val f1 = (evalAt(lhs, 1.0) ?: return null) - (evalAt(rhs, 1.0) ?: return null)
    val f2 = (evalAt(lhs, 2.0) ?: return null) - (evalAt(rhs, 2.0) ?: return null)
    val slope1 = f1 - f0
    val slope2 = f2 - f1
    // Verify equation is actually linear
    if (abs(slope1 - slope2) > 1e-4 || abs(slope1) < 1e-9) return null
    return -f0 / slope1
  }

  private fun insertImplicitMultiplication(s: String): String {
    val sb = StringBuilder()
    for (i in s.indices) {
      val ch = s[i]
      if (ch == 'x' && i > 0 && (s[i - 1].isDigit() || s[i - 1] == ')')) {
        sb.append('*')
      }
      sb.append(ch)
    }
    return sb.toString()
  }

  private fun formatNumber(value: Double): String {
    val nearestInt = round(value)
    return if (abs(value - nearestInt) < 1e-6) {
      nearestInt.toLong().toString()
    } else {
      ((value * 10_000.0).let { round(it) } / 10_000.0).toString()
    }
  }

  private class MathParser(private val str: String) {
    private var pos = -1
    private var ch = 0

    private fun nextChar() {
      pos++
      ch = if (pos < str.length) str[pos].code else -1
    }

    private fun eat(charToEat: Int): Boolean {
      while (ch == ' '.code) nextChar()
      if (ch == charToEat) {
        nextChar()
        return true
      }
      return false
    }

    fun parseExpression(): Double {
      nextChar()
      val x = parseAddSub()
      while (ch == ' '.code) nextChar()
      if (pos < str.length) throw IllegalArgumentException("Unexpected char: ${ch.toChar()}")
      return x
    }

    private fun parseAddSub(): Double {
      var x = parseMulDiv()
      while (true) {
        x = when {
          eat('+'.code) -> x + parseMulDiv()
          eat('-'.code) -> x - parseMulDiv()
          else -> return x
        }
      }
    }

    private fun parseMulDiv(): Double {
      var x = parsePower()
      while (true) {
        x = when {
          eat('*'.code) -> x * parsePower()
          eat('/'.code) -> {
            val d = parsePower()
            if (abs(d) < 1e-12) Double.NaN else x / d
          }
          else -> return x
        }
      }
    }

    private fun parsePower(): Double {
      val x = parseFactor()
      return if (eat('^'.code)) x.pow(parsePower()) else x
    }

    private fun parseFactor(): Double {
      if (eat('+'.code)) return parseFactor()
      if (eat('-'.code)) return -parseFactor()
      val x: Double
      val startPos = pos
      if (eat('('.code)) {
        x = parseAddSub()
        if (!eat(')'.code)) throw IllegalArgumentException("Missing ')'")
      } else if (ch in '0'.code..'9'.code || ch == '.'.code) {
        while (ch in '0'.code..'9'.code || ch == '.'.code) nextChar()
        x = str.substring(startPos, pos).toDouble()
      } else if (ch in 'a'.code..'z'.code) {
        while (ch in 'a'.code..'z'.code) nextChar()
        val func = str.substring(startPos, pos)
        x = when (func) {
          "pi" -> PI
          "e" -> kotlin.math.E
          "sqrt" -> sqrt(parseFactor())
          "sin" -> sin(parseFactor())
          "cos" -> cos(parseFactor())
          "tan" -> kotlin.math.tan(parseFactor())
          "log" -> kotlin.math.log10(parseFactor())
          "ln" -> kotlin.math.ln(parseFactor())
          "abs" -> abs(parseFactor())
          else -> throw IllegalArgumentException("Unknown token: $func")
        }
      } else {
        throw IllegalArgumentException("Unexpected factor")
      }
      return x
    }
  }

  /**
   * Checks English words in [text] against [ACADEMIC_VOCAB] and [personalDictionary],
   * returning up to 6 spelling issues with closest suggestions (Levenshtein distance <= 2).
   */
  fun checkSpelling(
    text: String,
    personalDictionary: List<String>,
  ): List<SpellIssue> {
    val dict = (ACADEMIC_VOCAB + personalDictionary.map { it.lowercase() }).distinct()
    val dictSet = dict.toSet()
    val words = Regex("[A-Za-z]{4,}").findAll(text).map { it.value }.distinct().toList()
    val issues = mutableListOf<SpellIssue>()
    for (raw in words) {
      val low = raw.lowercase()
      if (low in dictSet) continue
      val candidates = dict
        .map { candidate -> candidate to levenshtein(low, candidate) }
        .filter { it.second in 1..2 }
        .sortedBy { it.second }
        .take(3)
        .map { it.first }
      if (candidates.isNotEmpty()) {
        issues.add(SpellIssue(word = raw, suggestions = candidates))
      }
      if (issues.size >= 6) break
    }
    return issues
  }

  private fun levenshtein(a: String, b: String): Int {
    if (a == b) return 0
    if (abs(a.length - b.length) > 2) return 3
    val dp = IntArray(b.length + 1) { it }
    for (i in 1..a.length) {
      var prev = dp[0]
      dp[0] = i
      for (j in 1..b.length) {
        val temp = dp[j]
        val cost = if (a[i - 1] == b[j - 1]) 0 else 1
        dp[j] = minOf(dp[j] + 1, dp[j - 1] + 1, prev + cost)
        prev = temp
      }
    }
    return dp[b.length]
  }
}
