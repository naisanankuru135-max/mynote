package com.mynote.app.data

import androidx.compose.ui.graphics.Color
import androidx.ink.brush.Brush
import androidx.ink.brush.BrushFamily
import androidx.ink.brush.StockBrushes
import androidx.ink.brush.compose.createWithComposeColor
import androidx.ink.strokes.Stroke
import kotlinx.serialization.Serializable
import java.util.UUID

/**
 * Canvas paging style for a notebook, matching StarNote's paged and infinite canvas modes.
 */
@Serializable
enum class NotebookMode(val displayName: String) {
  PAGED("ページ形式"),
  INFINITE("無限キャンバス"),
}

/**
 * Paper templates rendered vectorially on the canvas background.
 */
@Serializable
enum class PaperTemplate(
  val displayName: String,
  val isDark: Boolean = false,
) {
  BLANK("無地"),
  RULED("横罫線"),
  GRID("方眼 (5mm)"),
  DOT("ドット方眼"),
  CORNELL("コーネル式"),
  DARK_GRID("ダーク方眼", isDark = true),
}

/**
 * Supported brush families mapped onto Android Ink [StockBrushes].
 */
@Serializable
enum class PenToolType(val displayName: String, val defaultAlpha: Float = 1f) {
  FOUNTAIN_PEN("万年筆", 1f),
  BALLPOINT("ボールペン", 1f),
  DASHED_PEN("破線ペン", 1f),
  HIGHLIGHTER("蛍光ペン", 0.35f);

  fun toBrushFamily(): BrushFamily = when (this) {
    FOUNTAIN_PEN -> StockBrushes.pressurePen()
    BALLPOINT -> StockBrushes.marker()
    DASHED_PEN -> StockBrushes.dashedLine()
    HIGHLIGHTER -> StockBrushes.highlighter()
  }
}

/**
 * A customizable slot in the 16-slot Pen Box.
 */
@Serializable
data class PenSlot(
  val id: String,
  val label: String,
  val toolType: PenToolType,
  val colorHex: Long,
  val sizeDp: Float,
  val alpha: Float = toolType.defaultAlpha,
) {
  fun toBrush(): Brush {
    val safeSize = sizeDp.coerceIn(0.5f, 64f)
    val safeEpsilon = 0.05f.coerceAtMost(safeSize)
    val baseColor = Color(colorHex).copy(alpha = alpha.coerceIn(0.05f, 1f))
    return Brush.createWithComposeColor(
      family = toolType.toBrushFamily(),
      color = baseColor,
      size = safeSize,
      epsilon = safeEpsilon,
    )
  }
}

/**
 * Metadata for a single layer inside a page (up to 20 layers per page).
 */
@Serializable
data class LayerMeta(
  val id: String = UUID.randomUUID().toString(),
  val name: String,
  val isVisible: Boolean = true,
  val opacity: Float = 1f,
  val isLocked: Boolean = false,
)

/**
 * Per-page margin adjustment in dp. Positive values expand writing margins around a PDF/page;
 * negative values trim/crop inner PDF margins (addressing StarNote's missing trim feature).
 */
@Serializable
data class PageMargin(
  val leftDp: Float = 0f,
  val topDp: Float = 0f,
  val rightDp: Float = 0f,
  val bottomDp: Float = 0f,
)

/**
 * Metadata for one page inside a notebook. Default A4 proportions in dp (794 x 1123).
 */
@Serializable
data class PageMeta(
  val id: String = UUID.randomUUID().toString(),
  val widthDp: Float = DEFAULT_PAGE_WIDTH_DP,
  val heightDp: Float = DEFAULT_PAGE_HEIGHT_DP,
  val pdfPageIndex: Int? = null,
  val rotationDegrees: Int = 0,
  val margin: PageMargin = PageMargin(),
  val layers: List<LayerMeta> = listOf(LayerMeta(name = "レイヤー 1")),
) {
  val totalWidthDp: Float get() = (widthDp + margin.leftDp + margin.rightDp).coerceAtLeast(160f)
  val totalHeightDp: Float get() = (heightDp + margin.topDp + margin.bottomDp).coerceAtLeast(160f)

  companion object {
    const val DEFAULT_PAGE_WIDTH_DP = 794f
    const val DEFAULT_PAGE_HEIGHT_DP = 1123f
    const val MAX_LAYERS = 20
  }
}

@Serializable
enum class ShapeType(val displayName: String) {
  LINE("直線"),
  RECTANGLE("四角形"),
  CIRCLE("円・楕円"),
  ARROW("矢印"),
}

/**
 * Vector shape item placed on a page with customizable stroke & fill opacity.
 */
@Serializable
data class ShapeItem(
  val id: String = UUID.randomUUID().toString(),
  val type: ShapeType,
  val x1: Float,
  val y1: Float,
  val x2: Float,
  val y2: Float,
  val strokeColorHex: Long = 0xFF1565C0,
  val strokeWidthDp: Float = 3f,
  val fillColorHex: Long = 0xFF42A5F5,
  val fillAlpha: Float = 0.15f,
)

/**
 * Active-recall memorization tape item covering answers or formulas; tap to reveal/hide.
 */
@Serializable
data class TapeItem(
  val id: String = UUID.randomUUID().toString(),
  val x: Float,
  val y: Float,
  val widthDp: Float,
  val heightDp: Float,
  val colorHex: Long = 0xFF26A69A,
  val isRevealed: Boolean = false,
  val label: String = "",
)

/**
 * Draggable text box placed on the canvas.
 */
@Serializable
data class TextBoxItem(
  val id: String = UUID.randomUUID().toString(),
  val x: Float,
  val y: Float,
  val widthDp: Float = 260f,
  val text: String = "テキスト",
  val fontSizeSp: Float = 16f,
  val textColorHex: Long = 0xFF1A1C1E,
  val backgroundColorHex: Long = 0x00000000,
)

/**
 * Collapsible sticky note item that stays compact on the canvas and opens on tap.
 */
@Serializable
data class StickyNoteItem(
  val id: String = UUID.randomUUID().toString(),
  val x: Float,
  val y: Float,
  val title: String = "付箋メモ",
  val body: String = "",
  val colorHex: Long = 0xFFFFF59D,
  val isExpanded: Boolean = false,
)

/**
 * Table item supporting direct per-cell text input (solving StarNote's overlay-only limitation).
 */
@Serializable
data class TableItem(
  val id: String = UUID.randomUUID().toString(),
  val x: Float,
  val y: Float,
  val rows: Int = 3,
  val cols: Int = 3,
  val cellWidthDp: Float = 110f,
  val cellHeightDp: Float = 44f,
  val borderColorHex: Long = 0xFF546E7A,
  val headerColorHex: Long = 0xFFE3F2FD,
  val cells: List<String> = List(9) { "" },
)

/**
 * Stored structured objects for a single page.
 */
@Serializable
data class PageObjects(
  val shapes: List<ShapeItem> = emptyList(),
  val tapes: List<TapeItem> = emptyList(),
  val textBoxes: List<TextBoxItem> = emptyList(),
  val stickyNotes: List<StickyNoteItem> = emptyList(),
  val tables: List<TableItem> = emptyList(),
)

/**
 * Excerpt / bookmark jump point inside a notebook (supports Linked Excerpt + Back history).
 */
@Serializable
data class ExcerptBookmark(
  val id: String = UUID.randomUUID().toString(),
  val label: String,
  val pageIndex: Int,
  val worldX: Float,
  val worldY: Float,
  val createdAtMs: Long = System.currentTimeMillis(),
)

/**
 * Recorded audio clip metadata for Audio-to-Ink Sync and Gemini AI transcription/summary.
 */
@Serializable
data class AudioClipMeta(
  val id: String = UUID.randomUUID().toString(),
  val title: String,
  val fileName: String,
  val pageIndex: Int,
  val startedAtMs: Long,
  val durationMs: Long,
  val transcript: String = "",
  val aiSummary: String = "",
)

@Serializable
data class NotebookFolder(
  val id: String = UUID.randomUUID().toString(),
  val name: String,
  val colorHex: Long = COVER_COLOR_PRESETS.first(),
  val createdAtMs: Long = System.currentTimeMillis(),
)

/**
 * Top-level metadata for a notebook stored in local-first JSON files.
 */
@Serializable
data class NotebookMeta(
  val id: String = UUID.randomUUID().toString(),
  val title: String,
  val mode: NotebookMode = NotebookMode.PAGED,
  val template: PaperTemplate = PaperTemplate.GRID,
  val hasPdf: Boolean = false,
  val createdAtMs: Long = System.currentTimeMillis(),
  val updatedAtMs: Long = System.currentTimeMillis(),
  val deletedAtMs: Long? = null,
  val pageIds: List<String> = emptyList(),
  val coverColorHex: Long = 0xFF3F51B5,
  val isPinned: Boolean = false,
  val isLocked: Boolean = false,
  val smartInversion: Boolean? = null,
  val tags: List<String> = emptyList(),
  val folderId: String? = null,
)

/**
 * Full notebook manifest loaded into the editor.
 */
@Serializable
data class NotebookDocument(
  val meta: NotebookMeta,
  val pages: List<PageMeta>,
  val bookmarks: List<ExcerptBookmark> = emptyList(),
  val audioClips: List<AudioClipMeta> = emptyList(),
)

@Serializable
data class BundleManifest(
  val version: Int = 1,
  val folders: List<NotebookFolder> = emptyList(),
)

/**
 * Global user preferences including PIN hash, Gemini API configuration, recent pen colors,
 * dark-mode sync, and optional Google Drive API token.
 */
@Serializable
data class AppSettings(
  val geminiApiKey: String = "",
  val geminiModel: String = DEFAULT_GEMINI_MODEL,
  val pinHashSha256: String? = null,
  val syncSmartInversionWithOs: Boolean = false,
  val laserDurationMs: Long = 1800L,
  val stylusOnlyDrawing: Boolean = false,
  val recentPenColors: List<Long> = DEFAULT_RECENT_PEN_COLORS,
  val googleDriveAccessToken: String = "",
)

const val DEFAULT_GEMINI_MODEL = "gemini-3.8-flash"

val RECOMMENDED_GEMINI_MODELS = listOf(
  "gemini-3.8-flash",
  "gemini-3.5-flash-lite",
  "gemini-4-hydrogen",
  "gemini-4-neon",
  "gemini-4-carbon",
)

val DEFAULT_RECENT_PEN_COLORS = listOf(
  0xFF1A1C1E,
  0xFF1565C0,
  0xFFC62828,
  0xFF2E7D32,
  0xFFFFEB3B,
)

/**
 * Runtime wrapper pairing an immutable Ink [Stroke] with its creation epoch timestamp.
 */
data class TimedStroke(
  val stroke: Stroke,
  val timestampMs: Long = System.currentTimeMillis(),
)

/**
 * Serialized stroke record containing compressed input bytes, brush params, and creation timestamp.
 */
@Serializable
data class SerializedStroke(
  val inputsBase64: String,
  val brushSize: Float,
  val colorLong: Long,
  val epsilon: Float,
  val toolType: PenToolType,
  val timestampMs: Long = System.currentTimeMillis(),
)

@Serializable
data class SerializedLayerStrokes(
  val strokes: List<SerializedStroke> = emptyList(),
)

/**
 * Provides the default 16-slot Pen Box matching StarNote's quick-switch workflow.
 */
fun defaultPenBox(): List<PenSlot> = listOf(
  PenSlot("slot_01", "万年筆 黒", PenToolType.FOUNTAIN_PEN, 0xFF1A1C1E, 2.8f),
  PenSlot("slot_02", "万年筆 青", PenToolType.FOUNTAIN_PEN, 0xFF1565C0, 2.8f),
  PenSlot("slot_03", "万年筆 赤", PenToolType.FOUNTAIN_PEN, 0xFFC62828, 2.8f),
  PenSlot("slot_04", "万年筆 緑", PenToolType.FOUNTAIN_PEN, 0xFF2E7D32, 2.8f),
  PenSlot("slot_05", "極細 黒", PenToolType.BALLPOINT, 0xFF1A1C1E, 1.4f),
  PenSlot("slot_06", "ボールペン 黒", PenToolType.BALLPOINT, 0xFF263238, 2.4f),
  PenSlot("slot_07", "ボールペン 青", PenToolType.BALLPOINT, 0xFF0277BD, 2.4f),
  PenSlot("slot_08", "ボールペン 紫", PenToolType.BALLPOINT, 0xFF6A1B9A, 2.4f),
  PenSlot("slot_09", "破線 青", PenToolType.DASHED_PEN, 0xFF1565C0, 2.4f),
  PenSlot("slot_10", "破線 橙", PenToolType.DASHED_PEN, 0xFFEF6C00, 2.4f),
  PenSlot("slot_11", "蛍光 黄", PenToolType.HIGHLIGHTER, 0xFFFFEB3B, 14f, 0.35f),
  PenSlot("slot_12", "蛍光 桃", PenToolType.HIGHLIGHTER, 0xFFFF80AB, 14f, 0.35f),
  PenSlot("slot_13", "蛍光 水", PenToolType.HIGHLIGHTER, 0xFF40C4FF, 14f, 0.35f),
  PenSlot("slot_14", "蛍光 緑", PenToolType.HIGHLIGHTER, 0xFF69F0AE, 14f, 0.35f),
  PenSlot("slot_15", "蛍光 橙", PenToolType.HIGHLIGHTER, 0xFFFFAB40, 14f, 0.35f),
  PenSlot("slot_16", "白ペン", PenToolType.BALLPOINT, 0xFFFFFFFF, 3.0f),
)

val COVER_COLOR_PRESETS = listOf(
  0xFF3949AB, // Indigo
  0xFF00897B, // Teal
  0xFFD81B60, // Pink
  0xFF5E35B1, // Deep Purple
  0xFF1E88E5, // Blue
  0xFF43A047, // Green
  0xFFFB8C00, // Orange
  0xFF455A64, // Blue Grey
)
