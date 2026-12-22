package com.mynote.app

import android.graphics.Matrix
import android.graphics.RectF
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.core.graphics.withSave
import androidx.ink.brush.InputToolType
import androidx.ink.rendering.android.canvas.CanvasStrokeRenderer
import androidx.ink.strokes.MutableStrokeInputBatch
import androidx.ink.strokes.Stroke
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import com.mynote.app.data.*
import com.mynote.app.ui.editor.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
@SdkSuppress(minSdkVersion = 29)
class InkTileTest {
  @get:Rule val rule = createComposeRule()
  private val pens = defaultPenBox().take(3).map { it.toBrush() }

  private fun line(i: Int, x: Float, y: Float): TimedStroke {
    val input = MutableStrokeInputBatch()
    input.add(InputToolType.STYLUS, x, y, 0L)
    input.add(InputToolType.STYLUS, x + 92.3f, y + 117.1f, 18L)
    input.add(InputToolType.STYLUS, x + 184.5f, y + 47.9f, 48L)
    return TimedStroke(Stroke(brush = pens[i % 3], inputs = input), i.toLong())
  }

  @Test fun replayTenThousandAndReopen() = kotlinx.coroutines.runBlocking {
    val ctx=androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
    val root=java.io.File(ctx.cacheDir,java.util.UUID.randomUUID().toString())
    try {
      val repo=FileNotebookRepository(root)
      val book=repo.createNotebook("bench",NotebookMode.PAGED,PaperTemplate.GRID,0xff123456L,pageCount=500)
      val page=repo.loadNotebookDocument(book.id)!!.pages.first()
      val timings=ArrayList<Long>()
      val ink=List(10000) { index ->
        val start=System.nanoTime()
        line(index,(index%560).toFloat(),(index%780).toFloat()).also { timings.add(System.nanoTime()-start) }
      }
      repo.saveLayerStrokes(book.id,page.id,page.layers.first().id,ink)
      repo.flushInk()
      assertEquals(10000,repo.loadLayerStrokes(book.id,page.id,page.layers.first().id).size)
      val times=List(30) {
        val start=System.nanoTime()
        assertEquals(500,repo.loadNotebookDocument(book.id)!!.pages.size)
        System.nanoTime()-start
      }
      println("ink_create_p95_ns=${timings.sorted()[9499]} reopen_metadata_p95_ns=${times.sorted()[28]} pss_kb=${android.os.Debug.getPss()}")
    } finally { root.deleteRecursively() }
    Unit
  }

  @Test fun cachedAndDirectPixelsMatchAcrossTileEdgesAndZoom() {
    val ink = List(128) { line(it, (it * 37 % 760).toFloat(), (it * 11 % 1240).toFloat()) }
    val block = (prepareInk(ink) as InkChunks<TimedStroke>).blocks.single()
    val tiles = InkTiles()
    val renderer = CanvasStrokeRenderer.create()
    val mode = mutableIntStateOf(0)
    var used = false
    rule.setContent {
      Canvas(Modifier.fillMaxSize()) {
        drawRect(Color.White)
        val step = mode.intValue
        val canvas = drawContext.canvas.nativeCanvas
        val matrix = Matrix().apply {
          if (step >= 3) { setScale(1.875f, 1.875f); postTranslate(-157.375f, -335.625f) }
        }
        tiles.begin(size.width.toInt(), size.height.toInt(), inkBudget(512L*MIB, 256L*MIB, false))
        used = step != 0 && step != 4 && tiles.draw(canvas, renderer, block, matrix)
        if (!used) for (item in ink) canvas.withSave {
          concat(matrix)
          renderer.draw(canvas = this, stroke = item.stroke, strokeToScreenTransform = matrix)
        }
        tiles.end()
      }
    }
    fun pixels(step: Int): IntArray {
      rule.runOnIdle { mode.intValue = step }
      rule.waitForIdle()
      val b = rule.onRoot().captureToImage().asAndroidBitmap()
      val data = IntArray(b.width * b.height)
      b.getPixels(data, 0, b.width, 0, 0, b.width, b.height)
      assertTrue(data.count { it != android.graphics.Color.WHITE } > 100)
      return data
    }
    val direct = pixels(0)
    assertArrayEquals(direct, pixels(1))
    assertTrue("hardware path required", used)
    assertArrayEquals(direct, pixels(2))
    assertTrue(tiles.hits > 0)
    val directZoom = pixels(4)
    val zoomed = pixels(3)
    assertTrue(used)
    assertFalse(direct.contentEquals(zoomed))
    assertArrayEquals(directZoom, zoomed)
    assertArrayEquals(zoomed, pixels(4))
    assertEquals(0, tiles.entries)
  }

  @Test fun densePageVisitsOnlyVisibleCandidatesAndPreservesMixedInkOrder() {
    val near = List(128) { line(it, 20f, 5f * it) }
    val far = List(128) { line(it, 2200f, 5f * it) }
    val viewport = RectF(0f, 0f, 900f, 900f)
    // Reuse immutable geometry so this measures the index, not native mesh creation.
    for (size in listOf(500, 2000, 10000, 50000)) {
      val strokes = prepareInk(List(size) { if (it < 128) near[it] else far[it % 128] })
      val visited = mutableListOf<Int>()
      strokes.visitCandidates(viewport) { i, _ -> visited.add(i) }
      assertEquals((0 until 128).toList(), visited)
      assertEquals(size, strokes.size)
    }
    val brush = defaultPenBox().first { it.toolType == PenToolType.HIGHLIGHTER }.toBrush()
    val mixed = near.mapIndexed { i, item ->
      if (i % 3 == 0) item.copy(stroke = Stroke(brush = brush, inputs = item.stroke.inputs)) else item
    }
    val geometry = InkGeometry(mixed)
    assertEquals(mixed.indices.filter { it % 3 == 0 }, geometry.markers.take(geometry.markerCount))
    assertEquals(mixed.indices.filter { it % 3 != 0 }, geometry.normal.take(geometry.normalCount))
  }

  @Test fun indexSkipsDistantInkAndOnlyChangesTouchedBlock() {
    val group = List(128) { line(it, 20f, 5f * it) }
    val distant = List(128) { line(it, 2000f, 5f * it) }
    val all = prepareInk(group + distant) as InkChunks<TimedStroke>
    val found = mutableListOf<Int>()
    all.visitCandidates(RectF(0f, 0f, 600f, 1000f)) { i, _ -> found.add(i) }
    assertEquals((0 until 128).toList(), found)
    val edited = all.editNear(Offset(22f, 0f), Offset(39f, 19f), 2f) {
      if (it === group.first()) emptyList() else null
    } as InkChunks<TimedStroke>
    assertEquals(all.drop(1), edited)
    assertSame(all.blocks[1], edited.blocks[1])
    assertSame(edited, edited.editNear(Offset(5000f,5000f), Offset(5100f,5100f), 12f) {
      error("outside the eraser")
    })
  }
}
