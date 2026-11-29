package com.mynote.app.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SvgSupportTest {

  @Test
  fun sanitize_stripsScriptsEventHandlersAndExternalLinks() {
    val dirty = """
      <!DOCTYPE svg [<!ENTITY xxe "bad">]>
      <svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 100 100" onload="alert(1)">
        <script>alert('xss')</script>
        <iframe src="https://evil.example"/>
        <rect x="10" y="10" width="80" height="80" onclick="evil()" fill="#0F766E"/>
        <a href="javascript:alert(2)"><circle cx="50" cy="50" r="20"/></a>
      </svg>
    """.trimIndent()

    val clean = SvgSanitizer.sanitize(dirty)
    assertFalse(clean.contains("<script", ignoreCase = true))
    assertFalse(clean.contains("<iframe", ignoreCase = true))
    assertFalse(clean.contains("onload", ignoreCase = true))
    assertFalse(clean.contains("onclick", ignoreCase = true))
    assertFalse(clean.contains("javascript:", ignoreCase = true))
    assertFalse(clean.contains("<!ENTITY", ignoreCase = true))
    assertTrue(clean.contains("<rect"))
    assertTrue(clean.contains("<circle"))
  }

  @Test
  fun extractAndSanitize_pullsSvgBlockFromMarkdownResponse() {
    val geminiReply = """
      ```xml
      <svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 400 300">
        <circle cx="200" cy="150" r="80" fill="#B45309" />
      </svg>
      ```
    """.trimIndent()

    val extracted = SvgSanitizer.extractAndSanitize(geminiReply)
    assertNotNull(extracted)
    assertTrue(extracted!!.startsWith("<svg"))
    assertTrue(extracted.endsWith("</svg>"))
    assertTrue(extracted.contains("circle"))
  }
}
