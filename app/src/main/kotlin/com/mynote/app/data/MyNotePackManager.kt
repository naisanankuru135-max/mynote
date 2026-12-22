package com.mynote.app.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

@Serializable
data class MyNotePackBundle(
  val version: Int = 1,
  val packName: String = "MyNote Pack",
  val createdAtMs: Long = System.currentTimeMillis(),
  val paperPresets: List<PaperStylePreset> = emptyList(),
  val customStamps: List<CustomStamp> = emptyList(),
  val penCases: List<PenCaseProfile> = emptyList(),
  val colorPalette: List<Long> = emptyList(),
)

/**
 * Ticket G-46: Exports and imports `.mynotepack` bundles containing user templates,
 * editable vector/SVG stamps, pen case profiles, and custom color palettes.
 */
object MyNotePackManager {

  private val json = Json {
    ignoreUnknownKeys = true
    prettyPrint = true
    encodeDefaults = true
  }

  private const val ENTRY_PACK_JSON = "mynotepack.json"

  fun encodePack(bundle: MyNotePackBundle): String = json.encodeToString(bundle)

  fun decodePack(raw: String): MyNotePackBundle = json.decodeFromString(raw)

  fun exportPackZip(
    bundle: MyNotePackBundle,
    outputStream: OutputStream,
  ) {
    val payload = encodePack(bundle).toByteArray(Charsets.UTF_8)
    ZipOutputStream(outputStream.buffered()).use { zos ->
      zos.putNextEntry(ZipEntry(ENTRY_PACK_JSON))
      zos.write(payload)
      zos.closeEntry()
    }
  }

  fun importPackZip(inputStream: InputStream): MyNotePackBundle? {
    ZipInputStream(inputStream.buffered()).use { zis ->
      var budget=24*MIB
      var entry = zis.nextEntry
      while (entry != null) {
        if (entry.name == ENTRY_PACK_JSON) {
          val text = zis.limitedBytes(minOf(budget,8*MIB)).toString(Charsets.UTF_8)
          return runCatching { decodePack(text) }.getOrNull()
        }
        budget-=zis.limitedBytes(budget).size
        entry = zis.nextEntry
      }
    }
    return null
  }
}
