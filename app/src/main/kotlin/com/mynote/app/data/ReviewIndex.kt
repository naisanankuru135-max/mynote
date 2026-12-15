package com.mynote.app.data

import java.io.File
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.decodeFromStream

// Keep the document's page order without materializing layers, images or text boxes.
@Serializable private data class PageRef(val id: String)
@Serializable private data class ReviewPages(val pages: List<PageRef> = emptyList())
@Serializable private data class ReviewObjects(val tapes: List<TapeItem> = emptyList())

@OptIn(ExperimentalSerializationApi::class)
private inline fun <reified T> Json.readProjection(file: File): T? =
  try {
    file.inputStream().buffered().use { decodeFromStream<T>(it) }
  } catch (_: Exception) {
    null
  }

internal fun Json.reviewPageIds(file: File): List<String>? =
  readProjection<ReviewPages>(file)?.pages?.map { it.id }

internal fun Json.reviewTapes(file: File): List<TapeItem> =
  readProjection<ReviewObjects>(file)?.tapes.orEmpty()
