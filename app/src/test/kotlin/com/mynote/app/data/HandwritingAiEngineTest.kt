package com.mynote.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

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
}
