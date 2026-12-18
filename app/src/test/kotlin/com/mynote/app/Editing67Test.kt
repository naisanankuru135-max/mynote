package com.mynote.app

import com.mynote.app.data.*
import com.mynote.app.ui.editor.*
import org.junit.Assert.*
import org.junit.Test
import kotlinx.serialization.json.Json

class Editing67Test {
  @Test fun documentPhotoUsesIdenticalGrayscaleChannelsAndPreservesAlpha() {
    val values = com.mynote.app.ui.home.paperContrast()
    assertEquals(20,values.size)
    assertEquals(values.take(5),values.drop(5).take(5))
    assertEquals(values.take(5),values.drop(10).take(5))
    assertEquals(listOf(0f,0f,0f,1f,0f),values.takeLast(5))
  }

  @Test fun ebookMediaIsCountedWithoutChangingExtractedText() {
    val bytes = java.io.ByteArrayOutputStream()
    java.util.zip.ZipOutputStream(bytes).use { zip ->
      for ((name, text) in mapOf("content/ch1.xhtml" to "<p>sample</p>", "images/p.jpg" to "large", "content/style.css" to "font")) {
        zip.putNextEntry(java.util.zip.ZipEntry(name))
        zip.write(text.toByteArray())
        zip.closeEntry()
      }
    }
    var dropped = 0
    val sections = kotlinx.coroutines.runBlocking {
      OfficeAndEpubConverter.extractSectionsFromArchive(bytes.toByteArray().inputStream(), "epub") { dropped = it }
    }
    assertEquals(1, dropped)
    assertTrue(sections.toString().contains("sample"))
  }

  @Test fun protectedOutputsCloseRevealedAnswersUnlessExplicitlyDisabled() {
    val normal = protectedHandout()
    assertTrue(normal.includeTapes && normal.coverRevealedTapes)
    val visible = protectedHandout(false)
    assertFalse(visible.includeTapes || visible.coverRevealedTapes)
  }

  @Test fun previewBoundsMatchActualSpreadsIncludingOddRightBoundAndSeparateCovers() {
    for (n in 1..101) for (cover in listOf(false,true)) for (right in listOf(false,true)) {
      assertEquals(bookOrder(n,cover,right).count()-1, outputLastIndex(n,true,cover))
      assertEquals(n-1,outputLastIndex(n,false,cover))
    }
  }

  @Test fun pageSummaryNeverDropsLastOrDiscontinuousSelections() {
    assertEquals("1〜16、18、21〜22、25",pageRanges((1..16).toList()+listOf(18,21,22,25)))
    assertEquals("7",pageRanges(listOf(7)))
  }

  @Test fun picturesStayWithinNarrowPageWhenViewportIsOutside() {
    val a = ImageItem(fileName="a",x=0f,y=0f,widthDp=500f,heightDp=320f)
    for (x in listOf(-400f,0f,200f,1200f)) for (n in 1..32) {
      val placed = arrangePictures(List(n){ a },220f,360f,x,900f)
      assertEquals(n,placed.size)
      assertTrue(placed.all { it.x >= 15.99f && it.y >= 15.99f && it.x+it.widthDp <= 204.01f && it.y+it.heightDp <= 344.01f })
      assertTrue(placed.zipWithNext().all { (l,r) -> l.y+l.heightDp <= r.y })
    }
  }

  @Test fun searchFindsIndividualSettingsWithOrWithoutSectionTerms() {
    assertTrue(matchesSetting("消しゴム 筆圧","消しゴム","筆圧 ペンに戻る"))
    assertTrue(matchesSetting("横向き","ツールバー・操作設定","横向き 位置"))
    assertFalse(matchesSetting("横向き","ツールバー・操作設定","ボタンと片手操作"))
    assertFalse(matchesSetting("ダブルタップ","ペンのボタン割り当て","第2ボタン"))
    assertFalse(matchesSetting("","消しゴム","筆圧"))
  }

  @Test fun registeredColorsRetainPositionsAcrossOverflow() {
    val rail = penRail(defaultPenBox(),emptyList())
    val extra = rail.first().copy(id="other")
    val shown = visiblePens(rail+extra,4,extra.id)
    assertEquals(4,shown.size)
    assertTrue(extra in shown)
    assertEquals(rail.last(),shown.last())
    assertEquals(rail.take(2),shown.take(2))
  }

  @Test fun everyFingerActionSurvivesSettingsReload() {
    for (mode in FingerTouchMode.entries) {
      val encoded = Json.encodeToString(AppSettings.serializer(),AppSettings().withFingerMode(mode))
      assertEquals(mode,Json.decodeFromString(AppSettings.serializer(),encoded).effectiveFingerMode)
    }
  }
}
