package com.mynote.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream

class HandwritingAiEngineTest {

  @Test
  fun evaluateIfTrailingEquals_computesArithmeticFunctionsAndLinearEquations() {
    val arith = HandwritingAiEngine.evaluateIfTrailingEquals("125 × 4 =")
    assertNotNull(arith)
    assertEquals("500", arith!!.answer)
    assertFalse(arith.needsAiFallback)

    val rootExpr = HandwritingAiEngine.evaluateIfTrailingEquals("√(16) + 2^3 =")
    assertEquals("12", rootExpr?.answer)

    val division = HandwritingAiEngine.evaluateIfTrailingEquals("90 ÷ 3 ＋ 5 ＝")
    assertEquals("35", division?.answer)

    val linear = HandwritingAiEngine.evaluateIfTrailingEquals("2x + 5 = 13")
    assertEquals("x = 4", linear?.answer)

    val complexEq = HandwritingAiEngine.evaluateIfTrailingEquals("x^2 + 1 = 0")
    assertNotNull(complexEq)
    assertNull(complexEq!!.answer)
    assertTrue(complexEq.needsAiFallback)

    assertNull(HandwritingAiEngine.evaluateIfTrailingEquals("hello world"))
  }

  @Test
  fun checkSpelling_flagsTyposAndRespectsPersonalDictionary() {
    val issues = HandwritingAiEngine.checkSpelling(
      "calculs eqaution mywordxyz",
      personalDictionary = listOf("mywordxyz"),
    )
    assertTrue(issues.any { it.word.equals("calculs", ignoreCase = true) && "calculus" in it.suggestions })
    assertTrue(issues.any { it.word.equals("eqaution", ignoreCase = true) && "equation" in it.suggestions })
    assertFalse(issues.any { it.word == "mywordxyz" })
  }

  @Test
  fun batchStrokeHelpersHandleEmptyInputSafelyOnJvm() {
    assertTrue(HandwritingAiEngine.straightenAndAlignStrokes(emptyList()).isEmpty())
    assertTrue(HandwritingAiEngine.reflowStrokesToWidth(emptyList(), targetWidthDp = 400f).isEmpty())
    assertTrue(HandwritingAiEngine.restyleStrokes(emptyList(), colorHex = 0xFF000000L, sizeDp = 4f).isEmpty())
  }

  @Test
  fun symSpellCapsAt15000WordsSupportsDistance1AndClearsCache() {
    fun encodeAlphaWord(index: Int): String {
      val chars = CharArray(6)
      var v = index
      for (pos in 5 downTo 0) {
        chars[pos] = ('a' + (v % 26))
        v /= 26
      }
      return "word" + String(chars)
    }

    HandwritingAiEngine.clearDictionaryCache()
    assertFalse(HandwritingAiEngine.isDictionaryLoaded())
    try {
      val lines = buildString {
        appendLine("calculus 900000")
        appendLine("applebanana 800000")
        for (i in 3..15_005) {
          appendLine("${encodeAlphaWord(i)} ${20_000 - i}")
        }
      }
      HandwritingAiEngine.loadDictionaryFromStream(ByteArrayInputStream(lines.toByteArray()))
      assertTrue(HandwritingAiEngine.isDictionaryLoaded())

      val wordAtCap = encodeAlphaWord(15_000)
      val wordPastCap = encodeAlphaWord(15_005)

      // Word within top 15,000 is recognized cleanly, and distance-1 typo suggests it.
      val validCheck = HandwritingAiEngine.checkSpelling("applebanana $wordAtCap", personalDictionary = emptyList())
      assertTrue(validCheck.isEmpty())

      val typoCheck = HandwritingAiEngine.checkSpelling("applebanan", personalDictionary = emptyList())
      assertTrue(typoCheck.any { it.word == "applebanan" && "applebanana" in it.suggestions })

      // Word beyond top 15,000 limit is NOT loaded into the dictionary, so distance-1 typo won't suggest it.
      val pastTypo = wordPastCap.dropLast(1) + if (wordPastCap.last() == 'a') 'b' else 'a'
      val tailCheck = HandwritingAiEngine.checkSpelling(pastTypo, personalDictionary = emptyList())
      assertFalse(tailCheck.any { wordPastCap in it.suggestions })
    } finally {
      HandwritingAiEngine.clearDictionaryCache()
    }
    assertFalse(HandwritingAiEngine.isDictionaryLoaded())
  }
}
