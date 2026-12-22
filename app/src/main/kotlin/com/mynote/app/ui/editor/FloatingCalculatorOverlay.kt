package com.mynote.app.ui.editor

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.NoteAdd
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/**
 * G-20: Pure-Kotlin recursive-descent mathematical expression evaluator (unit-testable).
 */
object FloatingCalculatorEvaluator {

  fun evaluate(rawExpr: String, useDegrees: Boolean = true): Result<Double> = runCatching {
    val cleaned = rawExpr
      .replace("×", "*")
      .replace("÷", "/")
      .replace("−", "-")
      .replace("π", "pi")
      .replace("√", "sqrt")
      .replace("\\s+".toRegex(), "")
    require(cleaned.isNotEmpty()) { "式を入力してください" }
    val parser = Parser(cleaned, useDegrees)
    val value = parser.parseExpression()
    require(parser.pos == cleaned.length) { "構文エラー: '${cleaned.substring(parser.pos)}'" }
    require(!value.isNaN() && !value.isInfinite()) { "未定義の結果です" }
    value
  }

  fun formatResult(value: Double): String {
    if (abs(value - value.roundToLongIfSafe()) < 1e-10) {
      return value.roundToInt().takeIf { abs(value) < Int.MAX_VALUE }?.toString()
        ?: "%.0f".format(value)
    }
    return "%.8f".format(value).trimEnd('0').trimEnd('.')
  }

  private fun Double.roundToLongIfSafe(): Double = kotlin.math.round(this)

  private class Parser(private val s: String, private val deg: Boolean) {
    var pos = 0

    private fun ch(): Int = if (pos < s.length) s[pos].code else -1
    private fun eat(target: Int): Boolean {
      while (ch() == ' '.code) pos++
      if (ch() == target) {
        pos++
        return true
      }
      return false
    }

    fun parseExpression(): Double {
      var x = parseTerm()
      while (true) {
        when {
          eat('+'.code) -> x += parseTerm()
          eat('-'.code) -> x -= parseTerm()
          else -> return x
        }
      }
    }

    private fun parseTerm(): Double {
      var x = parsePower()
      while (true) {
        when {
          eat('*'.code) -> x *= parsePower()
          eat('/'.code) -> {
            val denom = parsePower()
            require(denom != 0.0) { "0では割れません" }
            x /= denom
          }
          eat('%'.code) -> x %= parsePower()
          else -> return x
        }
      }
    }

    private fun parsePower(): Double {
      val base = parseFactor()
      return if (eat('^'.code)) base.pow(parsePower()) else base
    }

    private fun parseFactor(): Double {
      if (eat('+'.code)) return parseFactor()
      if (eat('-'.code)) return -parseFactor()
      val start = pos
      val x: Double
      if (eat('('.code)) {
        x = parseExpression()
        require(eat(')'.code)) { "閉じ括弧 ')' が不足しています" }
      } else if ((ch() in '0'.code..'9'.code) || ch() == '.'.code) {
        while ((ch() in '0'.code..'9'.code) || ch() == '.'.code) pos++
        x = s.substring(start, pos).toDouble()
      } else if (ch() in 'a'.code..'z'.code || ch() in 'A'.code..'Z'.code) {
        while (ch() in 'a'.code..'z'.code || ch() in 'A'.code..'Z'.code) pos++
        val name = s.substring(start, pos).lowercase()
        x = when (name) {
          "pi" -> PI
          "e" -> kotlin.math.E
          else -> {
            val arg = parseFactor()
            when (name) {
              "sqrt" -> {
                require(arg >= 0.0) { "負の平方根は計算できません" }
                sqrt(arg)
              }
              "sin" -> sin(if (deg) Math.toRadians(arg) else arg)
              "cos" -> cos(if (deg) Math.toRadians(arg) else arg)
              "tan" -> tan(if (deg) Math.toRadians(arg) else arg)
              "log" -> {
                require(arg > 0.0) { "対数の引数は正の数にしてください" }
                log10(arg)
              }
              "ln" -> {
                require(arg > 0.0) { "対数の引数は正の数にしてください" }
                ln(arg)
              }
              "abs" -> abs(arg)
              else -> error("未対応の関数: $name")
            }
          }
        }
      } else {
        error("文字 '${s.getOrNull(pos)}' を解釈できません")
      }
      return x
    }
  }
}

@Composable
fun FloatingCalculatorOverlay(
  onInsertResult: (expression: String, formattedResult: String, shift: Float) -> Unit,
  onDismiss: () -> Unit,
) {
  var offsetX by remember { mutableFloatStateOf(40f) }
  var offsetY by remember { mutableFloatStateOf(160f) }
  var expr by remember { mutableStateOf("") }
  var degMode by remember { mutableStateOf(true) }

  var unit by remember { mutableStateOf("") }
  var digits by remember { mutableStateOf(-1) }
  var history by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(arrayListOf<String>()) }
  var showHistory by remember { mutableStateOf(false) }
  var pasteChoice by remember { mutableStateOf(false) }
  val evalResult = remember(expr, degMode) {
    if (expr.isBlank()) null else FloatingCalculatorEvaluator.evaluate(expr, degMode)
  }
  val resultPreview = evalResult?.fold(
    onSuccess = { "= ${FloatingCalculatorEvaluator.formatResult(it)}" },
    onFailure = { "" },
  ).orEmpty()

  Box(
    modifier = Modifier
      .offset { IntOffset(offsetX.roundToInt(), offsetY.roundToInt()) },
  ) {
    Surface(
      shape = RoundedCornerShape(16.dp),
      color = MaterialTheme.colorScheme.surface.copy(alpha = 0.97f),
      tonalElevation = 8.dp,
      shadowElevation = 10.dp,
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
      modifier = Modifier
        .width(278.dp)
        .pointerInput(Unit) {
          detectDragGestures { change, dragAmount ->
            change.consume()
            offsetX += dragAmount.x
            offsetY += dragAmount.y
          }
        },
    ) {
      Column(
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.verticalScroll(rememberScrollState()).padding(10.dp),
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Text("フローティング電卓", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
          FilledTonalButton(
            onClick = { degMode = !degMode },
            modifier = Modifier.size(width = 58.dp, height = 48.dp),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp),
          ) {
            Text(if (degMode) "DEG" else "RAD", style = MaterialTheme.typography.labelSmall)
          }
          IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) {
            Icon(Icons.Filled.Close, contentDescription = "閉じる", modifier = Modifier.size(16.dp))
          }
        }

        Surface(
          shape = RoundedCornerShape(10.dp),
          color = MaterialTheme.colorScheme.surfaceVariant,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            Text(
              text = expr.ifBlank { "0" },
              style = MaterialTheme.typography.titleMedium,
              textAlign = TextAlign.End,
              maxLines = 2,
              modifier = Modifier.fillMaxWidth(),
            )
            if (resultPreview.isNotEmpty()) {
              Text(
                text = resultPreview,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                textAlign = TextAlign.End,
                modifier = Modifier.fillMaxWidth(),
              )
            }
          }
        }

        val sciRow = listOf("sin(", "cos(", "sqrt(", "(", ")")
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
          sciRow.forEach { tok ->
            FilledTonalButton(
              onClick = { expr += tok },
              contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp),
              modifier = Modifier.weight(1f).size(height = 48.dp, width = 48.dp),
            ) {
              Text(tok.removeSuffix("("), style = MaterialTheme.typography.labelSmall)
            }
          }
        }

        val rows = listOf(
          listOf("7", "8", "9", "÷"),
          listOf("4", "5", "6", "×"),
          listOf("1", "2", "3", "−"),
          listOf("0", ".", "^", "+"),
        )
        rows.forEach { row ->
          Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
            row.forEach { key ->
              FilledTonalButton(
                onClick = { expr += key },
                contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp),
                modifier = Modifier.weight(1f).size(height = 48.dp, width = 48.dp),
              ) {
                Text(key, fontWeight = FontWeight.SemiBold)
              }
            }
          }
        }

        androidx.compose.material3.TextButton({showHistory=!showHistory}){Text("計算履歴・例（2×3）")}
        if(showHistory) {
          var input by remember { mutableStateOf("1m+25cm") }
          androidx.compose.material3.OutlinedTextField(input,{input=it.take(96)},label={Text("単位計算　例 1m+25cm")})
          val converted=remember(input){runCatching {measuredSum(input)}}
          val value=converted.getOrNull()
          if(value!=null) {
            Text("${value.expression} = ${value.total} ${value.unit}")
            androidx.compose.material3.TextButton({expr=value.expression;unit=value.unit;showHistory=false;pasteChoice=true}){Text("換算した式を使う")}
          } else Text(converted.exceptionOrNull()?.message.orEmpty())
          if(history.isEmpty()) Text("計算結果を開くと履歴に残ります")
          history.forEach { entry ->
            androidx.compose.material3.TextButton({
              val fields=entry.split('|')
              expr=fields[0];unit=fields[1];degMode=fields[2].toBoolean();digits=fields[3].toInt()
              showHistory=false
            }) { Text(entry.substringBefore('|')+" = "+entry.substringAfterLast('|')) }
          }
          androidx.compose.material3.TextButton({expr="2*3";showHistory=false}){Text("例を試す　2×3")}
        }
        if (pasteChoice) {
          val value=evalResult?.getOrNull() ?: 0.0
          val result=if(digits<0 || !value.isFinite()) FloatingCalculatorEvaluator.formatResult(value)
            else java.math.BigDecimal.valueOf(value).setScale(digits,java.math.RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()
          val tagged=if(unit.isBlank()) result else "$result $unit"
          androidx.compose.runtime.LaunchedEffect(expr,unit,digits) {
            history=ArrayList((listOf("$expr|$unit|$degMode|$digits|$tagged")+history.filterNot{it.substringBefore('|')==expr}).take(12))
          }
          var shift by remember { mutableStateOf(0f) }
          val clip = androidx.compose.ui.platform.LocalClipboardManager.current
          androidx.compose.material3.AlertDialog(onDismissRequest = { pasteChoice = false }, title = { Text("$expr = $tagged") },
            text = { Column(Modifier.verticalScroll(rememberScrollState())) {
              androidx.compose.material3.OutlinedTextField(unit,{unit=it.replace("|","").take(16)},label={Text("結果の単位（例 cm²）")})
              Text("単位は結果のラベルです。異なる単位は同じ単位に換算してから計算してください。")
              androidx.compose.material3.TextButton({digits=when(digits){4->-1;-1->0;0->2;else->4}}){Text(if(digits<0)"自動" else "小数 $digits 桁")}
              androidx.compose.material3.TextButton({onInsertResult("",expr,shift);pasteChoice=false}){Text("式だけ貼付")}
              if(unit.isNotBlank()) androidx.compose.material3.TextButton({onInsertResult("",tagged,shift);pasteChoice=false}){Text("単位付きで貼付")}
              Row {
                listOf("上", "中央", "下").forEachIndexed { i, name ->
                  val d = (i - 1) * 64f
                  androidx.compose.material3.TextButton({ shift = d }) { Text(if (shift == d) "✓ $name" else name) }
                }
              }
              androidx.compose.material3.TextButton({ onInsertResult(expr, tagged, shift); pasteChoice = false }) { Text("式と答えを貼付") }
              androidx.compose.material3.TextButton({ onInsertResult("", result, shift); pasteChoice = false }) { Text("答えだけ貼付") }
              androidx.compose.material3.TextButton({ clip.setText(androidx.compose.ui.text.AnnotatedString(result)); pasteChoice = false }) { Text("答えをコピー") }
            } }, confirmButton = { androidx.compose.material3.TextButton({ pasteChoice = false }) { Text("閉じる") } })
        }
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
          FilledTonalButton(
            onClick = { expr = "" },
            contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp),
            modifier = Modifier.weight(1f),
          ) { Text("AC", style = MaterialTheme.typography.labelSmall) }
          FilledTonalButton(
            onClick = { if (expr.isNotEmpty()) expr = expr.dropLast(1) },
            contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp),
            modifier = Modifier.weight(1f),
          ) { Text("⌫", style = MaterialTheme.typography.labelSmall) }
          Button(
            onClick = {
              val value = evalResult?.getOrNull()
              if (value != null) {
                val formatted = FloatingCalculatorEvaluator.formatResult(value)
                pasteChoice = true
              }
            },
            enabled = evalResult?.isSuccess == true,
            modifier = Modifier.weight(2f),
          ) {
            Icon(Icons.Filled.NoteAdd, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text("貼付", style = MaterialTheme.typography.labelSmall)
          }
        }
      }
    }
  }
}
