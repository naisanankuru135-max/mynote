package com.mynote.app.data

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import androidx.core.graphics.createBitmap
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/**
 * C-31 / C-34: Pure-Kotlin mathematical function expression parser (`y = f(x)`),
 * 2D Cartesian function graph PNG renderer, and handwritten math -> LaTeX converter.
 */
object MathGraphHelper {

  data class SampledCurve(
    val expression: String,
    val points: List<Pair<Double, Double>>,
    val colorArgb: Int,
  )

  fun normalizeEquation(rawInput: String): String {
    var s = rawInput.trim()
      .replace("＝", "=")
      .replace("＋", "+")
      .replace("−", "-")
      .replace("－", "-")
      .replace("×", "*")
      .replace("÷", "/")
      .replace("π", "pi")
    if (s.contains('=')) {
      val parts = s.split('=', limit = 2)
      s = if (parts[0].trim().equals("y", ignoreCase = true) || parts[0].trim().matches(Regex("^[a-zA-Z]\\(x\\)$"))) {
        parts[1]
      } else {
        parts[1]
      }
    }
    return insertImplicitMultiplication(s.replace("\\s+".toRegex(), ""))
  }

  private fun insertImplicitMultiplication(expr: String): String {
    if (expr.isEmpty()) return expr
    val sb = StringBuilder()
    for (i in expr.indices) {
      val c = expr[i]
      if (i > 0) {
        val prev = expr[i - 1]
        val prevIsVal = prev.isDigit() || prev == ')' || prev == 'x' || prev == 'X'
        val currStartsFactor = c == '(' || c == 'x' || c == 'X' || c == 's' || c == 'c' || c == 't' || c == 'l' || c == 'e' || c == 'a' || c == 'p'
        val partOfIdent = prev.isLetter() && c.isLetter() && prev != 'x' && prev != 'X'
        if (prevIsVal && currStartsFactor && !partOfIdent) {
          sb.append('*')
        }
      }
      sb.append(c)
    }
    return sb.toString()
  }

  fun evaluateAtX(rawEquation: String, xVal: Double): Double? {
    val norm = normalizeEquation(rawEquation)
    if (norm.isBlank()) return null
    return runCatching {
      val p = ExprParser(norm, xVal)
      val y = p.parseExpression()
      if (p.pos == norm.length && !y.isNaN() && !y.isInfinite()) y else null
    }.getOrNull()
  }

  fun sampleFunction(
    rawEquation: String,
    xMin: Double = -10.0,
    xMax: Double = 10.0,
    steps: Int = 240,
  ): List<Pair<Double, Double>> {
    if (xMax <= xMin || steps < 2) return emptyList()
    val norm = normalizeEquation(rawEquation)
    if (norm.isBlank()) return emptyList()
    val out = ArrayList<Pair<Double, Double>>(steps + 1)
    val dx = (xMax - xMin) / steps
    for (i in 0..steps) {
      val x = xMin + dx * i
      val y = runCatching {
        val p = ExprParser(norm, x)
        val v = p.parseExpression()
        if (p.pos == norm.length && !v.isNaN() && !v.isInfinite()) v else Double.NaN
      }.getOrDefault(Double.NaN)
      out += (x to y)
    }
    return out
  }

  // Refine crossings on the sampled intervals and reject poles by their residual.
  internal fun intersections(equations:List<String>,left:Double,right:Double):List<Pair<Double,Double>> {
    if(equations.size !in 2..5 || left>=right) return emptyList()
    val result=mutableListOf<Pair<Double,Double>>()
    val grids=equations.map { sampleFunction(it,left,right,160) }
    for(i in grids.indices) for(j in 0 until i) {
      val first=grids[i]
      val second=grids[j]
      if(first.isEmpty() || first.size!=second.size) continue
      for(k in 1 until first.size) {
        val a=first[k-1].second-second[k-1].second
        val b=first[k].second-second[k].second
        if(!a.isFinite() || !b.isFinite() || a*b>0 || a==b) continue
        var lo=first[k-1].first
        var hi=first[k].first
        for(step in 1..24) {
          val mid=(lo+hi)*.5
          val diff=(evaluateAtX(equations[i],mid) ?: break)-(evaluateAtX(equations[j],mid) ?: break)
          if(a*diff<=0) hi=mid else lo=mid
        }
        val x=(lo+hi)*.5
        val y=evaluateAtX(equations[i],x) ?: continue
        if(abs(y-(evaluateAtX(equations[j],x) ?: continue))>1e-5 || !y.isFinite()) continue
        if(result.none {abs(it.first-x)<1e-5 && abs(it.second-y)<1e-5}) result+=x to y
        if(result.size>=16) return result
      }
    }
    return result
  }

  fun renderGraphBitmap(
    equations: List<String>,
    xMin: Double = -8.0,
    xMax: Double = 8.0,
    yMin: Double = -6.0,
    yMax: Double = 6.0,
    widthPx: Int = 720,
    heightPx: Int = 520,
  ): Bitmap {
    val bmp = createBitmap(widthPx, heightPx)
    val canvas = Canvas(bmp)
    canvas.drawColor(Color.WHITE)

    val pad = 44f
    val plotW = (widthPx - pad * 2f).coerceAtLeast(100f)
    val plotH = (heightPx - pad * 2f).coerceAtLeast(100f)
    fun mapX(x: Double): Float = (pad + ((x - xMin) / (xMax - xMin)) * plotW).toFloat()
    fun mapY(y: Double): Float = (pad + (1.0 - (y - yMin) / (yMax - yMin)) * plotH).toFloat()

    val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = 0xFFE2E8F0.toInt()
      strokeWidth = 1.5f
    }
    val axisPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = 0xFF334155.toInt()
      strokeWidth = 3f
    }
    val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = 0xFF475569.toInt()
      textSize = 20f
    }

    val xStart = kotlin.math.ceil(xMin).toInt()
    val xEnd = kotlin.math.floor(xMax).toInt()
    for (gx in xStart..xEnd step ((xEnd.toLong()-xStart)/40).coerceAtLeast(1).toInt()) {
      val sx = mapX(gx.toDouble())
      canvas.drawLine(sx, pad, sx, pad + plotH, gridPaint)
    }
    val yStart = kotlin.math.ceil(yMin).toInt()
    val yEnd = kotlin.math.floor(yMax).toInt()
    for (gy in yStart..yEnd step ((yEnd.toLong()-yStart)/40).coerceAtLeast(1).toInt()) {
      val sy = mapY(gy.toDouble())
      canvas.drawLine(pad, sy, pad + plotW, sy, gridPaint)
    }

    if (0.0 in yMin..yMax) {
      val sy0 = mapY(0.0)
      canvas.drawLine(pad, sy0, pad + plotW, sy0, axisPaint)
      canvas.drawText("x", pad + plotW - 14f, sy0 - 8f, labelPaint)
    }
    if (0.0 in xMin..xMax) {
      val sx0 = mapX(0.0)
      canvas.drawLine(sx0, pad, sx0, pad + plotH, axisPaint)
      canvas.drawText("y", sx0 + 8f, pad + 18f, labelPaint)
    }

    val palette = listOf(0xFF2563EB.toInt(), 0xFFDC2626.toInt(), 0xFF059669.toInt(), 0xFF9333EA.toInt())
    equations.forEachIndexed { idx, eq ->
      val samples = sampleFunction(eq, xMin, xMax, steps = 320)
      val curvePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = palette[idx % palette.size]
        strokeWidth = 4.5f
        style = Paint.Style.STROKE
      }
      val path = Path()
      var started = false
      var prevY = Double.NaN
      for ((x, y) in samples) {
        if (y.isNaN() || y < yMin - (yMax - yMin) || y > yMax + (yMax - yMin) || (!prevY.isNaN() && abs(y - prevY) > (yMax - yMin) * 0.75)) {
          started = false
          prevY = y
          continue
        }
        val sx = mapX(x)
        val sy = mapY(y)
        if (!started) {
          path.moveTo(sx, sy)
          started = true
        } else {
          path.lineTo(sx, sy)
        }
        prevY = y
      }
      canvas.drawPath(path, curvePaint)
      canvas.drawText("y = ${normalizeEquation(eq)}", pad + 8f, pad + 26f + idx * 24f, labelPaint.apply { color = curvePaint.color })
    }

    for((x,y) in intersections(equations,xMin,xMax)) {
      if(y in yMin..yMax) canvas.drawCircle(mapX(x),mapY(y),5f,labelPaint.apply {color=0xff343841.toInt()})
    }

    val borderPaint = Paint().apply {
      color = 0xFFCBD5E1.toInt()
      style = Paint.Style.STROKE
      strokeWidth = 2f
    }
    canvas.drawRect(pad, pad, pad + plotW, pad + plotH, borderPaint)
    return bmp
  }

  /**
   * C-34: Pure-Kotlin heuristic fallback converting plain math/matrix text into valid LaTeX.
   */
  fun plainMathToLatex(rawText: String): String {
    var out = rawText.trim()
      .replace("×", "\\times ")
      .replace("÷", "\\div ")
      .replace("±", "\\pm ")
      .replace("≤", "\\le ")
      .replace("≥", "\\ge ")
      .replace("≠", "\\neq ")
      .replace("∞", "\\infty ")
      .replace("π", "\\pi ")
      .replace("θ", "\\theta ")
      .replace("α", "\\alpha ")
      .replace("β", "\\beta ")
      .replace("Δ", "\\Delta ")
      .replace("∑", "\\sum ")
      .replace("∫", "\\int ")
      .replace("√", "\\sqrt")
    // Convert sqrt(...) and simple fractions a/b to LaTeX
    out = Regex("""\bsqrt\(([^)]+)\)""").replace(out) { m ->
      "\\sqrt{${m.groupValues[1]}}"
    }
    out = Regex("""\b([A-Za-z0-9]+)\s*/\s*([A-Za-z0-9]+)\b""").replace(out) { m ->
      "\\frac{${m.groupValues[1]}}{${m.groupValues[2]}}"
    }
    // Convert exponents x^2 -> x^{2}
    out = Regex("""\^([A-Za-z0-9\-]+)""").replace(out) { m ->
      "^{${m.groupValues[1]}}"
    }
    return out
  }

  private class ExprParser(private val s: String, private val xVal: Double) {
    var pos = 0

    fun parseExpression(): Double {
      var x = parseTerm()
      while (pos < s.length) {
        when (s[pos]) {
          '+' -> { pos++; x += parseTerm() }
          '-' -> { pos++; x -= parseTerm() }
          else -> return x
        }
      }
      return x
    }

    private fun parseTerm(): Double {
      var x = parsePower()
      while (pos < s.length) {
        when (s[pos]) {
          '*' -> { pos++; x *= parsePower() }
          '/' -> { pos++; x /= parsePower() }
          else -> return x
        }
      }
      return x
    }

    private fun parsePower(): Double {
      val base = parseUnary()
      if (pos < s.length && s[pos] == '^') {
        pos++
        val expVal = parsePower()
        return base.pow(expVal)
      }
      return base
    }

    private fun parseUnary(): Double {
      if (pos < s.length && s[pos] == '+') { pos++; return parseUnary() }
      if (pos < s.length && s[pos] == '-') { pos++; return -parseUnary() }
      return parsePrimary()
    }

    private fun parsePrimary(): Double {
      if (pos >= s.length) throw IllegalArgumentException("Unexpected end")
      if (s[pos] == '(') {
        pos++
        val v = parseExpression()
        if (pos < s.length && s[pos] == ')') pos++
        return v
      }
      val start = pos
      if (s[pos].isDigit() || s[pos] == '.') {
        while (pos < s.length && (s[pos].isDigit() || s[pos] == '.')) pos++
        return s.substring(start, pos).toDouble()
      }
      if (s[pos].isLetter()) {
        while (pos < s.length && s[pos].isLetter()) pos++
        val name = s.substring(start, pos).lowercase()
        if (name == "x") return xVal
        if (name == "pi") return PI
        if (name == "e") return Math.E
        if (pos < s.length && s[pos] == '(') {
          pos++
          val arg = parseExpression()
          if (pos < s.length && s[pos] == ')') pos++
          return when (name) {
            "sin" -> sin(arg)
            "cos" -> cos(arg)
            "tan" -> tan(arg)
            "sqrt" -> sqrt(arg)
            "abs" -> abs(arg)
            "ln" -> ln(arg)
            "log" -> log10(arg)
            "exp" -> exp(arg)
            else -> throw IllegalArgumentException("Unknown func $name")
          }
        }
        throw IllegalArgumentException("Unknown ident $name")
      }
      throw IllegalArgumentException("Unexpected char ${s[pos]}")
    }
  }
}
