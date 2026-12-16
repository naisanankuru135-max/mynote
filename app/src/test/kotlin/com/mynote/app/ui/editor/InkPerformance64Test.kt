package com.mynote.app.ui.editor

import com.mynote.app.data.*
import java.io.File
import java.io.IOException
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class InkPerformance64Test {
  @get:Rule val temp = TemporaryFolder()
  private val delta = LayerDelta(Json)
  private val file by lazy { temp.newFile("layer.json") }
  private fun encode(i: Int) = SerializedStroke("input-$i", 1.75f, 12345, .01f,
    PenToolType.BALLPOINT, 1000L + i, groupId = "g$i", anchorImageId = "x$i", customBrushId = "brush$i")

  private fun save(items: List<Int>): Int = delta.save(file, items, ::encode) { write ->
    val staged = File(temp.root, "staged")
    staged.outputStream().use { write(it) }
    staged.copyTo(file, overwrite = true)
  }
  private fun checkJson(items: List<Int>) {
    assertEquals(items.map(::encode), Json.decodeFromString<SerializedLayerStrokes>(file.readText()).strokes)
  }

  @Test fun appendReusesAllSealedRangesAndKeepsTheLegacyFile() {
    val original = InkChunks.indexed((0 until 10240).toList())
    assertEquals(10240, save(original))
    val edited = InkChunks.append(original, listOf(10240))
    assertEquals(1, save(edited))
    checkJson(edited)
    assertEquals(0, save(original))
    checkJson(original)
    assertEquals(0, save(emptyList()))
    checkJson(emptyList())
  }

  @Test fun isolatedDeletionReusesLaterBlocksAndSupportsUndo() {
    val original = InkChunks.indexed((0 until 1024).toList()) as InkChunks<Int>
    save(original)
    val edited = original.transformBlocks { b -> if (302 in b.items) b.items - 302 else null }
    assertEquals(127, save(edited))
    assertEquals((0 until 1024).toList() - 302, edited)
    checkJson(edited)
    val appended = InkChunks.append(edited, listOf(-1,-2))
    assertEquals(2, save(appended))
    checkJson(appended)
    assertEquals(128, save(original))
    checkJson(original)
  }

  @Test fun overwrittenSourceAndAbortedPublishCannotReuseBadRanges() {
    val original = InkChunks.indexed((0 until 512).toList())
    save(original)
    file.writeText(file.readText().replace("input-203", "input-999"))
    assertEquals(128, save(original))
    checkJson(original)
    val changed = InkChunks.append(original, listOf(999))
    assertThrows(IOException::class.java) {
      delta.save(file, changed, ::encode) { write ->
        write(java.io.ByteArrayOutputStream())
        throw IOException("storage full")
      }
    }
    checkJson(original)
    file.writeText("short")
    assertEquals(changed.size, save(changed))
    checkJson(changed)
  }

  private fun journal() = InkTail(temp.root, Json) { target, write ->
    val staged = File(temp.root, "committing")
    staged.outputStream().use { write(it) }
    java.nio.file.Files.move(staged.toPath(), target.toPath(),
      java.nio.file.StandardCopyOption.ATOMIC_MOVE, java.nio.file.StandardCopyOption.REPLACE_EXISTING)
  }

  private fun layer() = File(temp.root,"notebooks/book/pages/page/layers/ink.json").also { it.parentFile.mkdirs() }

  @Test fun subsequentCheckpointsReplaceTheTailAndReplayExactlyOnce() {
    val target = layer()
    val initial = InkChunks.indexed((0 until 1024).toList())
    delta.save(target,initial,::encode) { write -> target.outputStream().use { write(it) } }
    val original = target.readBytes()
    val pending = File(temp.root, "ink-tail-v1.pending")
    val writer = journal()
    var list = initial
    repeat(10) { i ->
      list = InkChunks.append(list,listOf(2000+i))
      var encoded = 0
      assertTrue(writer.stage(target,requireNotNull(delta.prefixOf(target, list)), list) { encoded++; encode(it) })
      assertEquals(1, encoded)
      assertTrue(pending.length() < original.size / 10)
      assertArrayEquals(original, target.readBytes())
    }
    val checkpoint = pending.readBytes()
    journal().flush()
    assertFalse(pending.exists())
    val committed = target.readBytes()
    assertEquals(list.map(::encode), Json.decodeFromString<SerializedLayerStrokes>(target.readText()).strokes)
    // Simulate a process death after publishing JSON but before unlinking the journal.
    pending.writeBytes(checkpoint)
    journal().flush()
    assertArrayEquals(committed, target.readBytes())
    val undo = initial.take(256)
    assertNull(delta.prefixOf(target, undo))
  }

  @Test fun badJournalAndMismatchedBaseCannotOverwriteTheOriginal() {
    val target = layer()
    val initial = InkChunks.indexed((0 until 256).toList())
    delta.save(target,initial,::encode) { write -> target.outputStream().use { write(it) } }
    val more = InkChunks.append(initial, listOf(257))
    journal().stage(target, requireNotNull(delta.prefixOf(target, more)), more, ::encode)
    val pending = File(temp.root, "ink-tail-v1.pending")
    val bytes = pending.readBytes()
    val base = target.readBytes()
    pending.writeBytes(bytes.copyOf(bytes.size - 2))
    assertThrows(IOException::class.java) { journal().flush() }
    assertArrayEquals(base, target.readBytes())
    pending.writeBytes(bytes)
    target.writeText(target.readText().replace("input-123", "input-456"))
    val replacement = target.readBytes()
    assertThrows(IOException::class.java) { journal().flush() }
    assertArrayEquals(replacement, target.readBytes())
    journal().flush()
    assertEquals(2, temp.root.listFiles().orEmpty().count { it.name.startsWith("ink-recovery-") })
  }

  @Test fun fiftyThousandItemsKeepStablePrefixesAndIndexAfterFragmentation() {
    val original = InkChunks.indexed((0 until 50000).toList()) as InkChunks<Int>
    var list: List<Int> = original
    val reference = original.toMutableList()
    repeat(40) { step ->
      val deleted = 41 + step * 439
      list = (list as InkChunks<Int>).transformBlocks { b -> if (deleted in b.items) b.items - deleted else null }
      reference.remove(deleted)
      list = InkChunks.append(list, listOf(-step))
      reference.add(-step)
    }
    assertEquals(reference, list)
    assertEquals(49999, original.last())
    assertSame(original.blocks[2], (list as InkChunks<Int>).blocks[2])
  }

  @Test fun lassoDragAndDeleteLeaveUnrelatedTilesIntact() {
    val items = InkChunks.indexed((0 until 1024).toList()) as InkChunks<Int>
    val pick = setOf(390, 130, 136, -1, 1400)
    val moved = items.editSelected(pick) { -it } as InkChunks<Int>
    assertEquals(items.map { if (it in pick) -it else it }, moved)
    assertSame(items.blocks[2], moved.blocks[2])
    assertSame(items.blocks[7], moved.blocks[7])
    val removed = items.editSelected(pick) { null }
    assertEquals(items.filterNot { it in pick }, removed)
    assertEquals(items, items.editSelected(emptySet()) { null })
  }

  @Test fun idleWorkWaitsForTheLastPointerEvenDuringALongHold() = kotlinx.coroutines.runBlocking {
    WritingLoad.start()
    WritingLoad.start()
    WritingLoad.stop()
    try {
      assertNull(kotlinx.coroutines.withTimeoutOrNull(500L) { WritingLoad.awaitIdle() })
    } finally { WritingLoad.stop() }
    kotlinx.coroutines.withTimeout(3000L) { WritingLoad.awaitIdle() }
    assertFalse(WritingLoad.busy())
  }

  @Test fun optionalWorkScalesDownBeforeTheHeapIsFull() {
    val normal = inkBudget(512L * MIB, 300L * MIB, false)
    val limited = inkBudget(512L * MIB, 60L * MIB, false)
    assertTrue(normal.nodes > limited.nodes)
    assertTrue(limited.samples < normal.samples)
    assertEquals(0, limited.neighbours)
    assertEquals(0, inkBudget(512L * MIB, 25L * MIB, false).nodes)
    assertEquals(0, inkBudget(512L * MIB, 490L * MIB, true).nodes)
  }
}
