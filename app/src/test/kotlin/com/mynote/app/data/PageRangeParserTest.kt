package com.mynote.app.data

import com.mynote.app.ui.home.parsePageRangeExpression
import org.junit.Assert.assertEquals
import org.junit.Test

class PageRangeParserTest {

  @Test
  fun parsePageRangeExpression_parsesSingleMixedAndJapanesePunctuation() {
    assertEquals(
      setOf(0, 1, 2, 3, 4, 11, 17, 18, 19),
      parsePageRangeExpression("1-5, 12, 18-20", maxPages = 30),
    )
    assertEquals(
      setOf(0, 1, 4, 5, 6),
      parsePageRangeExpression("1〜2、 5ー7", maxPages = 10),
    )
  }

  @Test
  fun parsePageRangeExpression_handlesReversedRangesAndClamping() {
    assertEquals(setOf(1, 2, 3, 4), parsePageRangeExpression("5-2", maxPages = 10))
    assertEquals(setOf(7, 8, 9), parsePageRangeExpression("8-99", maxPages = 10))
    assertEquals(emptySet<Int>(), parsePageRangeExpression("", maxPages = 10))
    assertEquals(emptySet<Int>(), parsePageRangeExpression("abc, 99", maxPages = 10))
  }
}
