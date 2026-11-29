package com.mynote.app.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GeminiApiClientTest {

  @Test
  fun isValidModelName_acceptsStandardModelsAndRejectsPathInjection() {
    assertTrue(GeminiApiClient.isValidModelName("gemini-2.5-flash"))
    assertTrue(GeminiApiClient.isValidModelName("gemini-2.0-flash_exp"))
    assertTrue(GeminiApiClient.isValidModelName("gemini-1.5-pro.001"))

    assertFalse(GeminiApiClient.isValidModelName(""))
    assertFalse(GeminiApiClient.isValidModelName("gemini/../../secret"))
    assertFalse(GeminiApiClient.isValidModelName("gemini 2.5"))
    assertFalse(GeminiApiClient.isValidModelName("gemini?key=123"))
  }

  @Test
  fun isValidUploadUrl_requiresHttpsScheme() {
    assertTrue(GeminiApiClient.isValidUploadUrl("https://generativelanguage.googleapis.com/upload/v1beta/files?upload_id=abc"))

    assertFalse(GeminiApiClient.isValidUploadUrl(""))
    assertFalse(GeminiApiClient.isValidUploadUrl("http://generativelanguage.googleapis.com/upload"))
    assertFalse(GeminiApiClient.isValidUploadUrl("file:///etc/passwd"))
  }

  @Test
  fun isValidGeminiFileName_acceptsFilesPrefixAndRejectsTraversal() {
    assertTrue(GeminiApiClient.isValidGeminiFileName("files/abc123-def_456"))

    assertFalse(GeminiApiClient.isValidGeminiFileName(""))
    assertFalse(GeminiApiClient.isValidGeminiFileName("files/"))
    assertFalse(GeminiApiClient.isValidGeminiFileName("../other"))
    assertFalse(GeminiApiClient.isValidGeminiFileName("files/../secret"))
    assertFalse(GeminiApiClient.isValidGeminiFileName("files/abc?foo=bar"))
    assertFalse(GeminiApiClient.isValidGeminiFileName("files/abc def"))
  }
}
