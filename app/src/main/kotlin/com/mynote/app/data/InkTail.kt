package com.mynote.app.data

import java.io.*
import java.util.zip.CRC32
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** One active writing layer, serialized under the same lock as layer saves.
 * Each checkpoint replaces the WHOLE pending suffix. Replaying it twice yields identical JSON.
 * Uncommitted temporary files are never read. A different layer first drains this journal.
 */
internal class InkTail(private val root: File, private val json: Json,
  private val atomic: (File, (OutputStream) -> Unit) -> Unit) {
  private val journal = File(root, "ink-tail-v1.pending")
  private val library = File(root, "notebooks")
  private var active: File? = null
  private var verified: LayerDelta.Prefix? = null
  private var modified = 0L
  private class Encoded(item: Any, val bytes: ByteArray) {
    val key = java.lang.ref.WeakReference(item)
  }
  private var recent: List<Encoded> = emptyList()

  fun <T : Any> stage(file: File, prefix: LayerDelta.Prefix, items: List<T>, encode: (T) -> SerializedStroke): Boolean {
    if (!file.isFile || file.length() < prefix.length) return false
    if (active != file) flush()
    val path = file.relativeTo(library).invariantSeparatorsPath
    if (resolve(path) != file) return false
    if (prefix != verified || modified != file.lastModified()) {
      if (copyPrefix(file, prefix.length, null) != prefix.checksum) return false
      verified = prefix
      modified = file.lastModified()
    }
    val data = ByteArrayOutputStream()
    val body = DataOutputStream(data)
    body.writeUTF(path)
    body.writeLong(prefix.length)
    body.writeLong(prefix.checksum)
    val next = ArrayList<Encoded>()
    for (i in prefix.count until items.size) {
      val item = items[i]
      val encoded = recent.getOrNull(i - prefix.count)?.takeIf { it.key.get() === item }
        ?: Encoded(item, json.encodeToString(encode(item)).toByteArray())
      next.add(encoded)
      body.writeByte(44)
      body.write(encoded.bytes)
      if (data.size() > 1024 * 1024) return false
    }
    body.writeBytes("]}")
    val bytes = data.toByteArray()
    atomic(journal) { output ->
      DataOutputStream(output).writeLong(CRC32().apply { update(bytes) }.value)
      output.write(bytes)
    }
    active = file
    recent = next
    return true
  }

  private fun resolve(path: String): File? {
    val parts = path.split('/')
    if (parts.size != 5 || parts[1] != "pages" || parts[3] != "layers" ||
      !parts[4].endsWith(".json") || parts.any { it.isBlank() || it == ".." || it == "." || '\\' in it }) return null
    return runCatching { library.within(*parts.toTypedArray()) }.getOrNull()
  }

  private fun copyPrefix(file: File, length: Long, output: OutputStream?): Long {
    val crc = CRC32()
    file.inputStream().use { input ->
      val buffer = ByteArray(65536)
      var remaining = length
      while (remaining > 0) {
        val read = input.read(buffer, 0, minOf(buffer.size.toLong(), remaining).toInt())
        if (read < 1) throw EOFException()
        crc.update(buffer, 0, read)
        output?.write(buffer, 0, read)
        remaining -= read
      }
    }
    return crc.value
  }

  fun flush() {
    verified = null
    recent = emptyList()
    if (!journal.isFile) { active = null; return }
    try {
      merge()
    } catch (invalid: InvalidCheckpoint) {
      // Preserve both sources for recovery without blocking unrelated notebooks indefinitely.
      // Storage errors are NOT quarantined: retry a valid pending write when space is available.
      java.nio.file.Files.move(journal.toPath(), File(root, "ink-recovery-${java.util.UUID.randomUUID()}.bin").toPath())
      active = null
      throw invalid
    }
  }

  private class InvalidCheckpoint(message: String) : IOException(message)

  private fun merge() {
    if (journal.length() !in 20L..(2L shl 20)) throw InvalidCheckpoint("Invalid ink checkpoint length")
    val record = DataInputStream(journal.readBytes().inputStream())
    val checksum = record.readLong()
    val bytes = record.readBytes()
    if (CRC32().apply { update(bytes) }.value != checksum) throw InvalidCheckpoint("Damaged ink checkpoint")
    val data = DataInputStream(bytes.inputStream())
    val target = resolve(data.readUTF()) ?: throw InvalidCheckpoint("Unknown ink layer")
    val length = data.readLong()
    val originalCrc = data.readLong()
    if (!target.isFile || length !in 1L..target.length()) throw InvalidCheckpoint("Missing base ink")
    atomic(target) { stream ->
      if (copyPrefix(target, length, stream) != originalCrc) throw InvalidCheckpoint("Ink changed since checkpoint")
      data.copyTo(stream)
    }
    if (!journal.delete()) throw IOException("Cannot finish ink checkpoint")
    active = null
  }
}
