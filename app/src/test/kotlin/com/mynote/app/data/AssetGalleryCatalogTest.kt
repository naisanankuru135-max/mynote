package com.mynote.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AssetGalleryCatalogTest {

  @Test
  fun builtinCatalogsContainExpectedPresetsAndFonts() {
    assertTrue(AssetGalleryCatalog.HARMONY_COLOR_PALETTES.all { it.colors.size == 5 })
    assertTrue(AssetGalleryCatalog.GALLERY_COVER_PRESETS.isNotEmpty())
    assertTrue(AssetGalleryCatalog.LEARNING_STICKER_PRESETS.all { it.svgContent.contains("<svg") })
    assertTrue(AssetGalleryCatalog.GALLERY_PAPER_PRESETS.all { it.svgContent.contains("<svg") })
    assertEquals(15, AssetGalleryCatalog.FONT_STORE_ITEMS.size)
    assertTrue(AssetGalleryCatalog.BUILTIN_CSV_TABLE_STAMPS.size >= 4)
  }

  @Test
  fun parseCsvToTableStampHandlesQuotedCommasAndRectangularPadding() {
    val stamp = AssetGalleryCatalog.parseCsvToTableStamp(
      name = "テスト表",
      csvText = "項目,\"メモ, 補足\",状態\nA,\"1行目\"\nB,OK,完了",
    )
    assertNotNull(stamp)
    assertEquals("テスト表", stamp!!.name)
    assertEquals(3, stamp.rows)
    assertEquals(3, stamp.cols)
    assertEquals("メモ, 補足", stamp.cells[1])
    assertEquals("", stamp.cells[5])

    assertNull(AssetGalleryCatalog.parseCsvToTableStamp("空", "   \n  "))
  }
}
