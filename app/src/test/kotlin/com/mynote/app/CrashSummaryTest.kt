package com.mynote.app

import org.junit.Assert.*
import org.junit.Test

class CrashSummaryTest {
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
