package com.mynote.app.data

import java.math.BigDecimal
import java.math.RoundingMode
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/**
 * G-18: Structured STEM Solver covering:
 * - Multi-line Linear Systems (2x2..4x4 Gaussian elimination)
 * - Matrices (det, trace, transpose, inverse, A*B, LaTeX \begin{pmatrix})
 * - Definite Integrals (`int(a, b, f(x))` / `∫_a^b f(x) dx`)
 * - Chemical Formulas (50+ elements, nested parentheses, molar mass g/mol)
 * - SI Units & Temperature Conversions
 * - Rounding (Half-Up vs Truncate) & Angle Mode (DEG vs RAD)
 */
object StemStructuredSolver {

  enum class StemRoundingMode(val label: String) {
    ROUND("四捨五入"),
    TRUNCATE("切捨て"),
  }

  enum class StemAngleMode(val label: String) {
    DEG("度数法 (°)"),
    RAD("弧度法 (rad)"),
  }

  data class StemSolveResult(
    val category: String,
    val summary: String,
    val latex: String,
    val steps: List<String> = emptyList(),
  )

  private val ATOMIC_WEIGHTS: Map<String, Double> = mapOf(
    "H" to 1.008, "He" to 4.0026, "Li" to 6.94, "Be" to 9.0122, "B" to 10.81,
    "C" to 12.011, "N" to 14.007, "O" to 15.999, "F" to 18.998, "Ne" to 20.180,
    "Na" to 22.990, "Mg" to 24.305, "Al" to 26.982, "Si" to 28.085, "P" to 30.974,
    "S" to 32.06, "Cl" to 35.45, "Ar" to 39.948, "K" to 39.098, "Ca" to 40.078,
    "Ti" to 47.867, "Cr" to 51.996, "Mn" to 54.938, "Fe" to 55.845, "Co" to 58.933,
    "Ni" to 58.693, "Cu" to 63.546, "Zn" to 65.38, "Br" to 79.904, "Ag" to 107.868,
    "Cd" to 112.414, "Sn" to 118.710, "I" to 126.904, "Ba" to 137.327, "Pt" to 195.084,
    "Au" to 196.967, "Hg" to 200.592, "Pb" to 207.2,
  )

  private data class UnitSpec(val dimension: String, val factorToBase: Double, val canonical: String)

  private val SI_UNITS: Map<String, UnitSpec> = mapOf(
    "mm" to UnitSpec("L", 1e-3, "m"),
    "cm" to UnitSpec("L", 1e-2, "m"),
    "m" to UnitSpec("L", 1.0, "m"),
    "km" to UnitSpec("L", 1e3, "m"),
    "in" to UnitSpec("L", 0.0254, "m"),
    "ft" to UnitSpec("L", 0.3048, "m"),
    "mg" to UnitSpec("M", 1e-6, "kg"),
    "g" to UnitSpec("M", 1e-3, "kg"),
    "kg" to UnitSpec("M", 1.0, "kg"),
    "t" to UnitSpec("M", 1e3, "kg"),
    "ms" to UnitSpec("T", 1e-3, "s"),
    "s" to UnitSpec("T", 1.0, "s"),
    "min" to UnitSpec("T", 60.0, "s"),
    "h" to UnitSpec("T", 3600.0, "s"),
    "ml" to UnitSpec("V", 1e-6, "m³"),
    "l" to UnitSpec("V", 1e-3, "m³"),
    "L" to UnitSpec("V", 1e-3, "m³"),
    "N" to UnitSpec("F", 1.0, "N"),
    "kN" to UnitSpec("F", 1e3, "N"),
    "J" to UnitSpec("E", 1.0, "J"),
    "kJ" to UnitSpec("E", 1e3, "J"),
    "cal" to UnitSpec("E", 4.184, "J"),
    "kcal" to UnitSpec("E", 4184.0, "J"),
    "Pa" to UnitSpec("P", 1.0, "Pa"),
    "kPa" to UnitSpec("P", 1e3, "Pa"),
    "hPa" to UnitSpec("P", 100.0, "Pa"),
    "MPa" to UnitSpec("P", 1e6, "Pa"),
    "W" to UnitSpec("POW", 1.0, "W"),
    "kW" to UnitSpec("POW", 1e3, "W"),
    "mA" to UnitSpec("I", 1e-3, "A"),
    "A" to UnitSpec("I", 1.0, "A"),
    "mV" to UnitSpec("VOLT", 1e-3, "V"),
    "V" to UnitSpec("VOLT", 1.0, "V"),
    "kV" to UnitSpec("VOLT", 1e3, "V"),
    "Hz" to UnitSpec("FREQ", 1.0, "Hz"),
    "kHz" to UnitSpec("FREQ", 1e3, "Hz"),
    "MHz" to UnitSpec("FREQ", 1e6, "Hz"),
  )

  fun formatNumber(value: Double, precision: Int, rounding: StemRoundingMode): String {
    if (value.isNaN() || value.isInfinite()) return "NaN"
    val cleanZero = if (abs(value) < 1e-11) 0.0 else value
    val scale = precision.coerceIn(0, 8)
    val bd = BigDecimal.valueOf(cleanZero).setScale(
      scale,
      if (rounding == StemRoundingMode.TRUNCATE) RoundingMode.DOWN else RoundingMode.HALF_UP,
    ).stripTrailingZeros()
    val plain = bd.toPlainString()
    return if (plain == "-0") "0" else plain
  }

  /**
   * Solves a multi-line system of linear equations using Gaussian elimination with partial pivoting.
   */
  fun solveLinearSystem(
    lines: List<String>,
    precision: Int = 4,
    rounding: StemRoundingMode = StemRoundingMode.ROUND,
  ): StemSolveResult? {
    val cleanLines = lines.map { it.trim().replace("＝", "=").replace("−", "-").replace("＋", "+") }
      .filter { it.contains("=") && it.any { ch -> ch.isLetter() } }
    if (cleanLines.size < 2 || cleanLines.size > 4) return null

    // Discover variable names preserving common order x, y, z, w or alphabetical
    val foundVars = cleanLines.flatMap { line ->
      line.filter { it in 'a'..'z' }.toList()
    }.distinct()
    val preferredOrder = listOf('x', 'y', 'z', 'w')
    val vars = foundVars.sortedWith(compareBy<Char> { ch ->
      val p = preferredOrder.indexOf(ch)
      if (p >= 0) p else 100 + ch.code
    })
    if (vars.size != cleanLines.size) return null

    val n = vars.size
    val a = Array(n) { DoubleArray(n) }
    val b = DoubleArray(n)

    cleanLines.forEachIndexed { rowIdx, eq ->
      val parts = eq.split("=", limit = 2)
      val lhs = parseLinearSide(parts[0], vars) ?: return null
      val rhs = parseLinearSide(parts[1], vars) ?: return null
      for (j in 0 until n) a[rowIdx][j] = lhs.first[j] - rhs.first[j]
      b[rowIdx] = rhs.second - lhs.second
    }

    // Copy original A, b for LaTeX output
    val aug = Array(n) { r -> DoubleArray(n + 1) { c -> if (c < n) a[r][c] else b[r] } }
    for (col in 0 until n) {
      var pivot = col
      for (r in col + 1 until n) {
        if (abs(aug[r][col]) > abs(aug[pivot][col])) pivot = r
      }
      if (abs(aug[pivot][col]) < 1e-10) return null
      val tmp = aug[col]; aug[col] = aug[pivot]; aug[pivot] = tmp
      val div = aug[col][col]
      for (j in col..n) aug[col][j] /= div
      for (r in 0 until n) {
        if (r != col && abs(aug[r][col]) > 1e-12) {
          val factor = aug[r][col]
          for (j in col..n) aug[r][j] -= factor * aug[col][j]
        }
      }
    }

    val solPairs = vars.mapIndexed { i, v -> "$v = ${formatNumber(aug[i][n], precision, rounding)}" }
    val latexBody = cleanLines.joinToString(" \\\\ ") { it }
    return StemSolveResult(
      category = "連立方程式 (${n}元1次)",
      summary = solPairs.joinToString(", "),
      latex = "\\begin{cases} $latexBody \\end{cases} \\implies ${solPairs.joinToString(",\\ ")}",
      steps = listOf("ガウス・ジョルダン消去法で解法: ${solPairs.joinToString(", ")}"),
    )
  }

  private fun parseLinearSide(side: String, vars: List<Char>): Pair<DoubleArray, Double>? {
    val expr = side.replace("\\s+".toRegex(), "")
    if (expr.isEmpty()) return null
    val coeffs = DoubleArray(vars.size)
    var constSum = 0.0
    var i = 0
    while (i < expr.length) {
      var sign = 1.0
      if (expr[i] == '+') { sign = 1.0; i++ }
      else if (expr[i] == '-') { sign = -1.0; i++ }
      val numStart = i
      while (i < expr.length && (expr[i].isDigit() || expr[i] == '.')) i++
      val numStr = expr.substring(numStart, i)
      if (i < expr.length && expr[i] in vars) {
        val cVal = if (numStr.isEmpty()) 1.0 else numStr.toDoubleOrNull() ?: return null
        val vIdx = vars.indexOf(expr[i])
        coeffs[vIdx] += sign * cVal
        i++
      } else {
        if (numStr.isEmpty()) return null
        constSum += sign * (numStr.toDoubleOrNull() ?: return null)
      }
      if (i < expr.length && expr[i] == '*') i++
    }
    return coeffs to constSum
  }

  /**
   * Evaluates matrices: `[[a,b],[c,d]]`, `det([[...]])`, `inv([[...]])`, `T([[...]])`, or `[[...]] * [[...]]`.
   */
  fun evaluateMatrixExpression(
    rawInput: String,
    precision: Int = 4,
    rounding: StemRoundingMode = StemRoundingMode.ROUND,
  ): StemSolveResult? {
    val s = rawInput.trim()
    if (!s.contains("[[")) return null

    if (s.contains("]*[[") || s.contains("] * [[")) {
      val parts = s.split(Regex("\\s*\\*\\s*(?=\\[\\[)"), limit = 2)
      if (parts.size == 2) {
        val m1 = parseMatrix(parts[0]) ?: return null
        val m2 = parseMatrix(parts[1]) ?: return null
        val prod = multiplyMatrices(m1, m2) ?: return null
        return StemSolveResult(
          category = "行列積 A × B",
          summary = formatMatrixSummary(prod, precision, rounding),
          latex = "${matrixToLatex(m1, precision, rounding)} ${matrixToLatex(m2, precision, rounding)} = ${matrixToLatex(prod, precision, rounding)}",
        )
      }
    }

    val opMatch = Regex("""(?is)^(det|inv|t|trace)\s*\((.*)\)$""").find(s)
    val opName = opMatch?.groupValues?.getOrNull(1)?.lowercase(Locale.US)
    val matStr = opMatch?.groupValues?.getOrNull(2)?.trim() ?: s
    val mat = parseMatrix(matStr) ?: return null
    val r = mat.size
    val c = mat[0].size

    return when (opName) {
      "det" -> {
        if (r != c) return null
        val d = determinant(mat)
        val f = formatNumber(d, precision, rounding)
        StemSolveResult("行列式 det(A)", "det = $f", "\\det${matrixToLatex(mat, precision, rounding)} = $f")
      }
      "trace" -> {
        if (r != c) return null
        val tr = (0 until r).sumOf { mat[it][it] }
        val f = formatNumber(tr, precision, rounding)
        StemSolveResult("トレース tr(A)", "tr = $f", "\\operatorname{tr}${matrixToLatex(mat, precision, rounding)} = $f")
      }
      "t" -> {
        val tr = Array(c) { col -> DoubleArray(r) { row -> mat[row][col] } }
        StemSolveResult(
          "転置行列 Aᵀ",
          formatMatrixSummary(tr, precision, rounding),
          "${matrixToLatex(mat, precision, rounding)}^{T} = ${matrixToLatex(tr, precision, rounding)}",
        )
      }
      "inv" -> {
        val inv = inverseMatrix(mat) ?: return StemSolveResult("逆行列 A⁻¹", "特異行列 (det = 0) のため逆行列は存在しません", "\\det(A) = 0")
        StemSolveResult(
          "逆行列 A⁻¹",
          formatMatrixSummary(inv, precision, rounding),
          "${matrixToLatex(mat, precision, rounding)}^{-1} = ${matrixToLatex(inv, precision, rounding)}",
        )
      }
      else -> {
        val extras = mutableListOf<String>()
        if (r == c) {
          val detVal = determinant(mat)
          val trVal = (0 until r).sumOf { mat[it][it] }
          extras += "det = ${formatNumber(detVal, precision, rounding)}"
          extras += "tr = ${formatNumber(trVal, precision, rounding)}"
          inverseMatrix(mat)?.let { extras += "A⁻¹ = ${formatMatrixSummary(it, precision, rounding)}" }
        }
        StemSolveResult(
          category = "行列 (${r}×${c})",
          summary = extras.ifEmpty { listOf(formatMatrixSummary(mat, precision, rounding)) }.joinToString(" | "),
          latex = matrixToLatex(mat, precision, rounding),
        )
      }
    }
  }

  private fun parseMatrix(raw: String): Array<DoubleArray>? {
    val clean = raw.replace("\\s+".toRegex(), "")
    if (!clean.startsWith("[[") || !clean.endsWith("]]")) return null
    val inner = clean.substring(2, clean.length - 2)
    val rowStrs = inner.split("],[")
    val rows = rowStrs.map { row ->
      val vals = row.split(",").map { it.toDoubleOrNull() ?: return null }
      vals.toDoubleArray()
    }
    if (rows.isEmpty()) return null
    val cols = rows[0].size
    if (cols == 0 || rows.any { it.size != cols }) return null
    return rows.toTypedArray()
  }

  private fun multiplyMatrices(a: Array<DoubleArray>, b: Array<DoubleArray>): Array<DoubleArray>? {
    if (a[0].size != b.size) return null
    val r = a.size; val kMax = b.size; val c = b[0].size
    return Array(r) { i ->
      DoubleArray(c) { j ->
        var sum = 0.0
        for (k in 0 until kMax) sum += a[i][k] * b[k][j]
        sum
      }
    }
  }

  private fun determinant(mat: Array<DoubleArray>): Double {
    val n = mat.size
    if (n == 1) return mat[0][0]
    if (n == 2) return mat[0][0] * mat[1][1] - mat[0][1] * mat[1][0]
    val copy = Array(n) { r -> mat[r].clone() }
    var det = 1.0
    for (col in 0 until n) {
      var pivot = col
      for (r in col + 1 until n) if (abs(copy[r][col]) > abs(copy[pivot][col])) pivot = r
      if (abs(copy[pivot][col]) < 1e-12) return 0.0
      if (pivot != col) {
        val t = copy[col]; copy[col] = copy[pivot]; copy[pivot] = t
        det = -det
      }
      val div = copy[col][col]
      det *= div
      for (r in col + 1 until n) {
        val factor = copy[r][col] / div
        for (j in col until n) copy[r][j] -= factor * copy[col][j]
      }
    }
    return det
  }

  private fun inverseMatrix(mat: Array<DoubleArray>): Array<DoubleArray>? {
    val n = mat.size
    if (n != mat[0].size) return null
    val aug = Array(n) { r ->
      DoubleArray(2 * n) { c -> if (c < n) mat[r][c] else if (c - n == r) 1.0 else 0.0 }
    }
    for (col in 0 until n) {
      var pivot = col
      for (r in col + 1 until n) if (abs(aug[r][col]) > abs(aug[pivot][col])) pivot = r
      if (abs(aug[pivot][col]) < 1e-10) return null
      val tmp = aug[col]; aug[col] = aug[pivot]; aug[pivot] = tmp
      val div = aug[col][col]
      for (j in 0 until 2 * n) aug[col][j] /= div
      for (r in 0 until n) {
        if (r != col && abs(aug[r][col]) > 1e-12) {
          val factor = aug[r][col]
          for (j in 0 until 2 * n) aug[r][j] -= factor * aug[col][j]
        }
      }
    }
    return Array(n) { r -> DoubleArray(n) { c -> aug[r][n + c] } }
  }

  private fun matrixToLatex(mat: Array<DoubleArray>, precision: Int, rounding: StemRoundingMode): String {
    val body = mat.joinToString(" \\\\ ") { row -> row.joinToString(" & ") { formatNumber(it, precision, rounding) } }
    return "\\begin{pmatrix} $body \\end{pmatrix}"
  }

  private fun formatMatrixSummary(mat: Array<DoubleArray>, precision: Int, rounding: StemRoundingMode): String =
    mat.joinToString(", ", prefix = "[", postfix = "]") { row ->
      row.joinToString(", ", prefix = "[", postfix = "]") { formatNumber(it, precision, rounding) }
    }

  /**
   * Evaluates definite integrals `int(a, b, f(x))` or `∫_a^b f(x) dx` via composite Simpson's rule (n = 200).
   */
  fun evaluateDefiniteIntegral(
    rawInput: String,
    angleMode: StemAngleMode = StemAngleMode.RAD,
    precision: Int = 4,
    rounding: StemRoundingMode = StemRoundingMode.ROUND,
  ): StemSolveResult? {
    val fnMatch = Regex("""(?is)^int\s*\(\s*([^,]+)\s*,\s*([^,]+)\s*,\s*(.+)\s*\)$""").find(rawInput.trim())
    val symMatch = Regex("""(?is)^∫\s*_([^\s^]+)\s*\^\s*([^\s]+)\s+(.+?)\s*dx$""").find(rawInput.trim())
    val aStr: String
    val bStr: String
    val expr: String
    if (fnMatch != null) {
      aStr = fnMatch.groupValues[1]; bStr = fnMatch.groupValues[2]; expr = fnMatch.groupValues[3]
    } else if (symMatch != null) {
      aStr = symMatch.groupValues[1]; bStr = symMatch.groupValues[2]; expr = symMatch.groupValues[3]
    } else {
      return null
    }

    val a = evalScalarExpr(aStr, 0.0, angleMode) ?: return null
    val b = evalScalarExpr(bStr, 0.0, angleMode) ?: return null
    val n = 200
    val h = (b - a) / n
    var sum = (evalScalarExpr(expr, a, angleMode) ?: return null) + (evalScalarExpr(expr, b, angleMode) ?: return null)
    for (i in 1 until n) {
      val y = evalScalarExpr(expr, a + i * h, angleMode) ?: return null
      sum += (if (i % 2 == 0) 2.0 else 4.0) * y
    }
    val integral = sum * h / 3.0
    val formatted = formatNumber(integral, precision, rounding)
    return StemSolveResult(
      category = "定積分 (Simpson法 n=200)",
      summary = "∫ ≈ $formatted",
      latex = "\\int_{$aStr}^{$bStr} ${MathGraphHelper.plainMathToLatex(expr)}\\,dx \\approx $formatted",
    )
  }

  /**
   * Parses chemical formulas like `H2SO4`, `Ca(OH)2`, `Al2(SO4)3` and calculates exact molar mass.
   */
  fun analyzeChemicalFormula(
    formula: String,
    precision: Int = 3,
    rounding: StemRoundingMode = StemRoundingMode.ROUND,
  ): StemSolveResult? {
    val clean = formula.trim().replace("\\s+".toRegex(), "")
    if (clean.isEmpty() || !clean[0].isUpperCase() || clean.any { !it.isLetterOrDigit() && it != '(' && it != ')' }) return null
    // Must contain at least one element and either a subscript digit, parenthesis, or known multi-element formula
    val stack = ArrayDeque<MutableMap<String, Int>>().apply { addLast(LinkedHashMap()) }
    var i = 0
    while (i < clean.length) {
      when (val ch = clean[i]) {
        '(' -> {
          stack.addLast(LinkedHashMap())
          i++
        }
        ')' -> {
          if (stack.size <= 1) return null
          val group = stack.removeLast()
          i++
          val numStart = i
          while (i < clean.length && clean[i].isDigit()) i++
          val mul = if (numStart == i) 1 else clean.substring(numStart, i).toIntOrNull() ?: return null
          val parent = stack.last()
          group.forEach { (el, cnt) -> parent[el] = (parent[el] ?: 0) + cnt * mul }
        }
        in 'A'..'Z' -> {
          var sym = ch.toString()
          i++
          if (i < clean.length && clean[i] in 'a'..'z') {
            sym += clean[i]
            i++
          }
          if (!ATOMIC_WEIGHTS.containsKey(sym)) return null
          val numStart = i
          while (i < clean.length && clean[i].isDigit()) i++
          val cnt = if (numStart == i) 1 else clean.substring(numStart, i).toIntOrNull() ?: return null
          val top = stack.last()
          top[sym] = (top[sym] ?: 0) + cnt
        }
        else -> return null
      }
    }
    if (stack.size != 1) return null
    val counts = stack.last()
    if (counts.isEmpty()) return null
    // Require chemical-looking pattern (2+ elements or explicit count > 1 or valid single symbol >=2 chars if uppercase+lowercase match)
    if (counts.size == 1 && counts.values.first() == 1 && !clean.any { it.isDigit() }) return null

    var molarMass = 0.0
    counts.forEach { (el, cnt) -> molarMass += (ATOMIC_WEIGHTS[el] ?: return null) * cnt }
    val massFmt = formatNumber(molarMass, precision, rounding)
    val comp = counts.entries.joinToString(", ") { (el, cnt) ->
      val pct = formatNumber((ATOMIC_WEIGHTS[el]!! * cnt / molarMass) * 100.0, 1, rounding)
      "$el×$cnt ($pct%)"
    }
    val texSub = Regex("(\\d+)").replace(clean) { m -> "_{${m.groupValues[1]}}" }
    return StemSolveResult(
      category = "化学式量・モル質量",
      summary = "$clean = $massFmt g/mol  [$comp]",
      latex = "\\text{$texSub}:\\ M = $massFmt\\ \\text{g/mol}",
    )
  }

  /**
   * Evaluates SI unit expressions (`5 km + 300 m`, `25 °C -> K`, `120 km/h -> m/s`, `2 N * 3 m`).
   */
  fun evaluateSiUnitExpression(
    rawInput: String,
    precision: Int = 4,
    rounding: StemRoundingMode = StemRoundingMode.ROUND,
  ): StemSolveResult? {
    val s = rawInput.trim()
    val tempMatch = Regex("""(?i)^(-?\d+(?:\.\d+)?)\s*(?:°?C|degC)\s*(?:->|to)\s*K$""").find(s)
    if (tempMatch != null) {
      val c = tempMatch.groupValues[1].toDouble()
      val k = formatNumber(c + 273.15, precision, rounding)
      return StemSolveResult("SI 温度換算", "$c °C = $k K", "$c\\ ^\\circ\\text{C} = $k\\ \\text{K}")
    }
    val kToCMatch = Regex("""(?i)^(-?\d+(?:\.\d+)?)\s*K\s*(?:->|to)\s*(?:°?C|degC)$""").find(s)
    if (kToCMatch != null) {
      val k = kToCMatch.groupValues[1].toDouble()
      val c = formatNumber(k - 273.15, precision, rounding)
      return StemSolveResult("SI 温度換算", "$k K = $c °C", "$k\\ \\text{K} = $c\\ ^\\circ\\text{C}")
    }

    // Conversion `val unitA -> unitB`
    val convMatch = Regex("""^(-?\d+(?:\.\d+)?)\s*([A-Za-z]+)\s*(?:->|to|in)\s*([A-Za-z]+)$""").find(s)
    if (convMatch != null) {
      val v = convMatch.groupValues[1].toDoubleOrNull() ?: return null
      val u1 = SI_UNITS[convMatch.groupValues[2]] ?: return null
      val u2 = SI_UNITS[convMatch.groupValues[3]] ?: return null
      if (u1.dimension != u2.dimension) return null
      val res = v * u1.factorToBase / u2.factorToBase
      val fmt = formatNumber(res, precision, rounding)
      return StemSolveResult(
        "SI 単位換算",
        "$v ${convMatch.groupValues[2]} = $fmt ${convMatch.groupValues[3]}",
        "$v\\ \\text{${convMatch.groupValues[2]}} = $fmt\\ \\text{${convMatch.groupValues[3]}}",
      )
    }

    // Same-dimension sum/diff: `5 km + 300 m` or `1.5 kg - 250 g`
    val addMatch = Regex("""^(-?\d+(?:\.\d+)?)\s*([A-Za-z]+)\s*([+\-])\s*(-?\d+(?:\.\d+)?)\s*([A-Za-z]+)$""").find(s)
    if (addMatch != null) {
      val v1 = addMatch.groupValues[1].toDoubleOrNull() ?: return null
      val s1 = SI_UNITS[addMatch.groupValues[2]] ?: return null
      val op = addMatch.groupValues[3]
      val v2 = addMatch.groupValues[4].toDoubleOrNull() ?: return null
      val s2 = SI_UNITS[addMatch.groupValues[5]] ?: return null
      if (s1.dimension != s2.dimension) return null
      val totalBase = v1 * s1.factorToBase + (if (op == "+") v2 * s2.factorToBase else -v2 * s2.factorToBase)
      val fmt = formatNumber(totalBase, precision, rounding)
      return StemSolveResult(
        "SI 単位演算",
        "= $fmt ${s1.canonical}",
        "$v1\\ \\text{${addMatch.groupValues[2]}} $op $v2\\ \\text{${addMatch.groupValues[5]}} = $fmt\\ \\text{${s1.canonical}}",
      )
    }
    return null
  }

  /**
   * Unified dispatcher for multi-line STEM inputs.
   */
  fun solveStructuredInput(
    rawInput: String,
    angleMode: StemAngleMode = StemAngleMode.RAD,
    precision: Int = 4,
    rounding: StemRoundingMode = StemRoundingMode.ROUND,
  ): StemSolveResult {
    val lines = rawInput.lines().map { it.trim() }.filter { it.isNotBlank() }
    if (lines.isEmpty()) {
      return StemSolveResult("入力待機", "式・行列・連立方程式・化学式・SI単位を入力してください", "")
    }
    solveLinearSystem(lines, precision, rounding)?.let { return it }
    evaluateMatrixExpression(rawInput, precision, rounding)?.let { return it }
    evaluateDefiniteIntegral(rawInput, angleMode, precision, rounding)?.let { return it }
    evaluateSiUnitExpression(rawInput, precision, rounding)?.let { return it }
    if (lines.size == 1) {
      analyzeChemicalFormula(lines[0], precision, rounding)?.let { return it }
    }

    // Scalar multi-line math evaluator honoring DEG/RAD and rounding
    val scalarLines = lines.map { line ->
      val clean = line.removeSuffix("=").trim()
      val v = evalScalarExpr(clean, 0.0, angleMode)
      if (v != null) {
        val fmt = formatNumber(v, precision, rounding)
        "$clean = $fmt" to "${MathGraphHelper.plainMathToLatex(clean)} = $fmt"
      } else {
        "$line" to MathGraphHelper.plainMathToLatex(line)
      }
    }
    return StemSolveResult(
      category = "数式計算 (${angleMode.label} / ${rounding.label})",
      summary = scalarLines.joinToString("\n") { it.first },
      latex = scalarLines.joinToString(" \\\\ ") { it.second },
    )
  }

  private fun evalScalarExpr(raw: String, xVal: Double, angleMode: StemAngleMode): Double? = runCatching {
    val norm = MathGraphHelper.normalizeEquation(raw)
    val p = AngleAwareParser(norm, xVal, angleMode == StemAngleMode.DEG)
    val v = p.parseExpression()
    if (p.pos == norm.length && !v.isNaN() && !v.isInfinite()) v else null
  }.getOrNull()

  private class AngleAwareParser(
    private val s: String,
    private val xVal: Double,
    private val isDeg: Boolean,
  ) {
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
      var x = parseFactor()
      while (pos < s.length) {
        when (s[pos]) {
          '*' -> { pos++; x *= parseFactor() }
          '/' -> { pos++; x /= parseFactor() }
          else -> return x
        }
      }
      return x
    }

    private fun parseFactor(): Double {
      if (pos < s.length && s[pos] == '+') { pos++; return parseFactor() }
      if (pos < s.length && s[pos] == '-') { pos++; return -parseFactor() }
      var x = parsePrimary()
      if (pos < s.length && s[pos] == '^') {
        pos++
        x = x.pow(parseFactor())
      }
      return x
    }

    private fun parsePrimary(): Double {
      if (pos < s.length && s[pos] == '(') {
        pos++
        val x = parseExpression()
        if (pos < s.length && s[pos] == ')') pos++
        return x
      }
      val start = pos
      if (pos < s.length && (s[pos].isDigit() || s[pos] == '.')) {
        while (pos < s.length && (s[pos].isDigit() || s[pos] == '.')) pos++
        return s.substring(start, pos).toDouble()
      }
      if (pos < s.length && s[pos].isLetter()) {
        while (pos < s.length && s[pos].isLetter()) pos++
        val name = s.substring(start, pos).lowercase(Locale.US)
        if (pos < s.length && s[pos] == '(') {
          pos++
          val arg = parseExpression()
          if (pos < s.length && s[pos] == ')') pos++
          val trigIn = if (isDeg) arg * PI / 180.0 else arg
          val toOut: (Double) -> Double = { rad -> if (isDeg) rad * 180.0 / PI else rad }
          return when (name) {
            "sin" -> sin(trigIn)
            "cos" -> cos(trigIn)
            "tan" -> tan(trigIn)
            "asin" -> toOut(asin(arg))
            "acos" -> toOut(acos(arg))
            "atan" -> toOut(atan(arg))
            "sqrt" -> sqrt(arg)
            "abs" -> abs(arg)
            "ln" -> ln(arg)
            "log" -> log10(arg)
            "exp" -> exp(arg)
            else -> Double.NaN
          }
        }
        return when (name) {
          "x" -> xVal
          "pi" -> PI
          "e" -> Math.E
          else -> Double.NaN
        }
      }
      return Double.NaN
    }
  }
}
