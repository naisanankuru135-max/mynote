package com.mynote.app

import org.junit.Assert.*
import org.junit.Test

class CrashSummaryTest {
  @Test fun frameworkOnlyErrorsIncludeUsefulLocationsWithoutUserText() {
    val failure = IllegalStateException("Key private-name was already used")
    failure.stackTrace = arrayOf(StackTraceElement("androidx.compose.ui.Layout", "measure", "private-path", 42))
    val summary = crashSummary(failure)
    assertTrue(summary.contains("androidx.compose.ui.Layout.measure:42"))
    assertTrue(summary.contains("category=duplicate-key"))
    assertFalse(summary.contains("private"))
  }

  @Test fun copiesOnlyExceptionTypesAndAppLocations() {
    val error = IllegalStateException("private note content", OutOfMemoryError("confidential path"))
    val summary = crashSummary(error)
    assertTrue(summary.contains("OutOfMemoryError"))
    assertTrue(summary.contains("CrashSummaryTest"))
    assertFalse(summary.contains("private note content"))
    assertFalse(summary.contains("confidential path"))
    assertTrue(summary.length <= 1600)
  }
}
