package com.mynote.app.ui.editor

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Quiz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mynote.app.data.QuizAttemptRecord
import com.mynote.app.data.QuizQuestion
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * R4-09: Interactive 4-choice / fill-in-the-blank Active Recall Quiz UI with instant scoring
 * and score history persistence.
 */
@Composable
fun InteractiveQuizDialog(
  questions: List<QuizQuestion>,
  history: List<QuizAttemptRecord>,
  onReview: ((List<QuizQuestion>) -> Unit)? = null,
  reviewStatus: String? = null,
  onRetry: () -> Unit = {},
  onSaveAttempt: (correctCount: Int, totalCount: Int) -> Unit,
  onDismiss: () -> Unit,
) {
  val missed = remember(questions) { androidx.compose.runtime.mutableStateListOf<QuizQuestion>() }
  var currentIndex by remember(questions) { mutableIntStateOf(0) }
  var selectedChoiceIndex by remember(questions, currentIndex) { mutableIntStateOf(-1) }
  var fillInput by remember(questions, currentIndex) { mutableStateOf("") }
  var answered by remember(questions, currentIndex) { mutableStateOf(false) }
  var score by remember(questions) { mutableIntStateOf(0) }
  var finished by remember(questions) { mutableStateOf(false) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = {
      Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Icon(Icons.Filled.Quiz, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(8.dp))
        Text("インタラクティブ小テスト", modifier = Modifier.weight(1f), fontWeight = FontWeight.Bold)
        IconButton(onClick = onDismiss, modifier = Modifier.size(28.dp)) {
          Icon(Icons.Filled.Close, contentDescription = "閉じる")
        }
      }
    },
    text = {
      Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(max = 460.dp)
          .verticalScroll(rememberScrollState()),
      ) {
        if (questions.isEmpty()) {
          Text("出題できる問題が見つかりませんでした。")
        } else if (finished) {
          val pct = ((score.toFloat() / questions.size.coerceAtLeast(1)) * 100f).toInt()
          Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.primaryContainer,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(
              horizontalAlignment = Alignment.CenterHorizontally,
              modifier = Modifier.padding(16.dp),
            ) {
              Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(36.dp))
              Spacer(Modifier.height(6.dp))
              Text("テスト完了!", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
              Text("$score / ${questions.size} 問正解 ($pct%)", style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.primary)
            }
          }

          if (missed.isNotEmpty()) {
            Text("復習する問題　${missed.size}問", fontWeight = FontWeight.Bold)
            if (onReview != null && reviewStatus != "保存中…" && reviewStatus != "復習ノートを保存しました") {
              Button(onClick = { onReview(missed.toList()) }) { Text("間違えた問題をノートにまとめる") }
            }
            reviewStatus?.let { Text(it) }
            missed.forEach { item ->
              Text(item.question)
              Text("正解　${item.correctAnswer}", color = MaterialTheme.colorScheme.primary)
            }
          } else Text("全問正解です")
          if (history.isNotEmpty()) {
            HorizontalDivider()
            Text("過去のスコア履歴", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
            val fmt = remember { SimpleDateFormat("MM/dd HH:mm", Locale.getDefault()) }
            history.takeLast(6).reversed().forEach { rec ->
              Text(
                "• ${fmt.format(Date(rec.attemptedAtMs))}  —  ${rec.score}/${rec.total} (p.${rec.pageIndex + 1})",
                style = MaterialTheme.typography.bodySmall,
              )
            }
          }
        } else {
          val q = questions[currentIndex]
          LinearProgressIndicator(
            progress = { (currentIndex + 1).toFloat() / questions.size.toFloat() },
            modifier = Modifier.fillMaxWidth(),
          )
          Text(
            "問題 ${currentIndex + 1} / ${questions.size}   （現在正解数: $score）",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Text(q.question, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)

          if (q.isFillInBlank || q.options.isEmpty()) {
            val expected = q.correctAnswer
            OutlinedTextField(
              value = fillInput,
              onValueChange = { if (!answered) fillInput = it },
              label = { Text("解答を入力") },
              singleLine = true,
              enabled = !answered,
              modifier = Modifier.fillMaxWidth(),
            )
            if (!answered) {
              Button(
                onClick = {
                  answered = true
                  if (fillInput.trim().equals(expected.trim(), ignoreCase = true)) {
                    score++
                  } else missed.add(q)
                },
                enabled = fillInput.isNotBlank(),
              ) { Text("解答を確認") }
            } else {
              val isRight = fillInput.trim().equals(expected.trim(), ignoreCase = true)
              Text(
                if (isRight) "正解! ($expected)" else "不正解 — 正解: $expected",
                color = if (isRight) Color(0xFF15803D) else Color(0xFFB91C1C),
                fontWeight = FontWeight.Bold,
              )
            }
          } else {
            q.options.forEachIndexed { idx, choice ->
              val isSelected = selectedChoiceIndex == idx
              val isCorrect = choice.trim().equals(q.correctAnswer.trim(), ignoreCase = true)
              val bgColor = when {
                !answered -> MaterialTheme.colorScheme.surfaceVariant
                isCorrect -> Color(0xFFDCFCE7)
                isSelected -> Color(0xFFFEE2E2)
                else -> MaterialTheme.colorScheme.surfaceVariant
              }
              val border = when {
                answered && isCorrect -> BorderStroke(1.5.dp, Color(0xFF16A34A))
                answered && isSelected -> BorderStroke(1.5.dp, Color(0xFFDC2626))
                else -> null
              }
              Surface(
                onClick = {
                  if (!answered) {
                    selectedChoiceIndex = idx
                    answered = true
                    if (isCorrect) score++ else missed.add(q)
                  }
                },
                shape = RoundedCornerShape(10.dp),
                color = bgColor,
                border = border,
                modifier = Modifier.fillMaxWidth(),
              ) {
                Text(
                  text = "${('A' + idx)}. $choice",
                  style = MaterialTheme.typography.bodyMedium,
                  color = if (answered && (isCorrect || isSelected)) Color(0xFF1E293B) else MaterialTheme.colorScheme.onSurfaceVariant,
                  modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                )
              }
            }
          }

          if (answered && q.explanation.isNotBlank()) {
            Surface(
              shape = RoundedCornerShape(10.dp),
              color = MaterialTheme.colorScheme.secondaryContainer,
              modifier = Modifier.fillMaxWidth(),
            ) {
              Text(
                "解説: ${q.explanation}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.padding(10.dp),
              )
            }
          }
        }
      }
    },
    confirmButton = {
      if (questions.isNotEmpty() && !finished) {
        Button(
          onClick = {
            if (currentIndex + 1 < questions.size) {
              currentIndex++
            } else {
              finished = true
              onSaveAttempt(score, questions.size)
            }
          },
          enabled = answered,
        ) {
          Text(if (currentIndex + 1 < questions.size) "次の問題" else "結果を見る")
        }
      } else {
        Button(onClick = onDismiss) { Text("閉じる") }
      }
    },
    dismissButton = {
      if (finished) {
        OutlinedButton(enabled = reviewStatus != "保存中…", onClick = {
          onRetry()
          missed.clear()
          answered = false
          selectedChoiceIndex = -1
          fillInput = ""
          currentIndex = 0
          score = 0
          finished = false
        }) {
          Text("もう一度")
        }
      } else {
        TextButton(onClick = onDismiss, colors = ButtonDefaults.textButtonColors()) {
          Text("中断")
        }
      }
    },
  )
}

internal fun reviewBlocks(questions: List<QuizQuestion>, page: Int) = buildList {
  questions.forEachIndexed { index, question ->
    add(com.mynote.app.data.DocumentBlock(type = com.mynote.app.data.DocumentBlockType.CHECKLIST,
      text = "${index + 1}. ${question.question}（p.${page + 1}）"))
    add(com.mynote.app.data.DocumentBlock(text = "正解　${question.correctAnswer}"))
    if (question.explanation.isNotBlank()) add(com.mynote.app.data.DocumentBlock(text = question.explanation))
  }
}
