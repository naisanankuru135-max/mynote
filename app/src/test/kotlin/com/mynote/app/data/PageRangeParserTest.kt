package com.mynote.app.data

import com.mynote.app.ui.home.StudyBundleSelection
import com.mynote.app.ui.home.parsePageRangeExpression
import org.junit.Assert.assertEquals
import org.junit.Test

class PageRangeParserTest {

  @Test
  fun incompleteRangeClearsStalePagesAndRestoresMergeOrderWhenCompleted() {
    val state = StudyBundleSelection()
    state.updateSelection("A", setOf(0))
    state.updateSelection("B", setOf(1))
    state.updateSelection("A", parsePageRangeExpression("1-", 5), editingRange = true)
    assertEquals(emptySet<Int>(), state.selectedPages["A"])
    assertEquals(listOf("B"), state.selectionOrder)
    state.updateSelection("A", parsePageRangeExpression("1-3", 5), editingRange = true)
    assertEquals(listOf("A", "B"), state.selectionOrder)
    assertEquals(setOf(0, 1, 2), state.selectedPages["A"])
    state.updateSelection("A", emptySet())
    state.updateSelection("A", setOf(2))
    assertEquals(listOf("B", "A"), state.selectionOrder)
  }

  @Test
  fun ignoresMissingPagesAndMalformedRanges() {
    for (input in listOf("99-100", "100-99", "0-0", "2--4", "1-", "1-999999999999")) {
      assertEquals(input, emptySet<Int>(), parsePageRangeExpression(input, 10))
    }
    assertEquals(setOf(2), parsePageRangeExpression("99-100, 3", 10))
    assertEquals(emptySet<Int>(), parsePageRangeExpression("1-5", 0))
  }

  @Test
  fun acceptsSpacedRangesAndDeduplicatesOverlaps() {
    assertEquals(setOf(0, 1, 2, 3, 5, 7, 8, 9),
      parsePageRangeExpression("１　〜　３、2 - 4　6, 99 − 8", 10))
  }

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
