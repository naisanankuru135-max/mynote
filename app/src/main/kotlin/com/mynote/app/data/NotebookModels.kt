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
  DOCUMENT("ドキュメント形式"),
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
  TWO_COLUMN("2カラム比較"),
  PLANNER("プランナー"),
  DARK_GRID("ダーク方眼", isDark = true),
  PERSPECTIVE_1PT("1点透視パース"),
  PERSPECTIVE_2PT("2点透視パース"),
  PERSPECTIVE_3PT("3点透視パース"),
  ISOMETRIC("アイソメトリック"),
  TRIANGULAR("三角グリッド"),
}

@Serializable
enum class PaperSize(
  val displayName: String,
  val widthDp: Float,
  val heightDp: Float,
) {
  A4("A4", 794f, 1123f),
  B5("B5", 686f, 970f),
  A5("A5", 559f, 794f),
  LETTER("レター", 816f, 1056f),
}

@Serializable
enum class PaperOrientation(val displayName: String) {
  PORTRAIT("縦"),
  LANDSCAPE("横"),
}

@Serializable
enum class PaperTexture(val displayName: String) {
  PLAIN("標準"),
  CREAM("クリーム紙"),
  CRAFT("クラフト紙"),
  CHALKBOARD("黒板"),
  PAPER_GRAIN("紙目質感"),
}

@Serializable
enum class CoverStyle(val displayName: String) {
  SOLID("単色"),
  SPINE_BAND("背表紙バンド"),
  CRAFT("クラフト調"),
  MINIMAL_GRID("ミニマル方眼"),
  PHOTO("写真表紙"),
  FIRST_PAGE_THUMBNAIL("1ページ目のプレビュー"),
}

@Serializable
enum class AppThemePreset(val displayName: String) {
  TEAL("ディープティール"),
  INDIGO("クラシック藍"),
  WARM_CREAM("ウォームクリーム"),
  SAKURA("サクラピンク"),
  FOREST("フォレスト"),
  MONOCHROME("モノクローム"),
  EINK_HIGH_CONTRAST("E-Ink 高コントラスト"),
}

@Serializable
enum class FingerTouchMode(val displayName: String) {
  DRAW("描画"),
  PAN("パン・スクロール"),
  LASSO("なげなわ選択"),
  NONE("無効"),
}

@Serializable
enum class EraserSize(val label: String, val radiusDp: Float) {
  FINE("極細", 2f), SMALL("小", 4f), MEDIUM("中", 8f), LARGE("大", 16f);

  fun radiusPx(density: Float, pressure: Float, pressureEnabled: Boolean, diameter: Float = 0f): Float {
    val factor = if (pressureEnabled && pressure.isFinite()) 0.75f + 0.5f * pressure.coerceIn(0f, 1f) else 1f
    val radius = if (diameter in ERASER_WIDTH) diameter / 2f else radiusDp
    return radius * density * factor
  }
}

@Serializable
enum class EraserMode(val displayName: String) {
  STROKE_ALL("ストローク全体"),
  HIGHLIGHTER_ONLY("蛍光ペンのみ"),
  PARTIAL_SEGMENT("部分消し"),
  ZERO_WIDTH_SLICE("0幅スライス"),
}

@Serializable
enum class ToolbarPosition(val displayName: String) {
  TOP("上部"),
  BOTTOM("下部"),
  LEFT("左端"),
  RIGHT("右端"),
}

@Serializable
enum class StylusButtonAction(val displayName: String) {
  ERASER("消しゴム"),
  LASSO("なげなわ"),
  PAN("パン移動"),
  PREVIOUS_TOOL("直前の道具"),
  SWITCH_PEN("ペン切替"),
  UNDO("元に戻す"),
  NONE("割り当てなし"),
}

@Serializable
enum class EditorEditLayerMode(val displayName: String) {
  CONTENT("本文編集"),
  BACKGROUND("背景編集"),
}

@Serializable
enum class AmbientSoundMode(val displayName: String) {
  OFF("OFF"),
  RAIN("雨音"),
  WHITE_NOISE("ホワイトノイズ"),
  CAFE("カフェ環境音"),
}

@Serializable
enum class PageLayoutMode(val displayName: String) {
  SINGLE("1ページずつ"),
  TWO_PAGE_SPREAD("見開き2ページ"),
  VERTICAL_CONTINUOUS("縦スクロール"),
  FOUR_PAGE_GRID("4ページ俯瞰"),
  HORIZONTAL_CONTINUOUS("横スクロール");

  val rememberLayout: Boolean get() = this != FOUR_PAGE_GRID
  val pageStep: Int get() = if (this == TWO_PAGE_SPREAD) 2 else 1
  val isContinuous: Boolean get() = this == VERTICAL_CONTINUOUS || this == HORIZONTAL_CONTINUOUS
}

@Serializable
enum class NotebookSortOrder(val displayName: String) {
  UPDATED_DESC("更新日順"),
  CREATED_DESC("作成日順"),
  TITLE_ASC("タイトル順"),
}

@Serializable
enum class EraserFilter(val displayName: String) {
  ALL("すべて"),
  HIGHLIGHTER_ONLY("蛍光ペンのみ"),
  TAPE_ONLY("暗記テープのみ"),
  INK_ONLY("手書きのみ"),
  SHAPES_ONLY("図形のみ"),
}

@Serializable
enum class LassoFilter(val displayName: String) {
  ALL("すべて"),
  INK_ONLY("手書きのみ"),
  OBJECTS_ONLY("オブジェクトのみ"),
  IMAGES_ONLY("画像のみ"),
  SHAPES_ONLY("図形のみ"),
}

@Serializable
enum class ToolbarSkin(val displayName: String) {
  DEFAULT("標準"),
  GLASS("半透明ガラス"),
  MINIMAL("ミニマル"),
  HIGH_CONTRAST("高コントラスト"),
  PASTEL("パステル"),
}

@Serializable
enum class HermesMode(val displayName: String) {
  DISCORD_WEB("Discord Web"),
  TELEGRAM_WEB("Telegram Web"),
  CUSTOM_URL("Hermes API / 任意URL"),
}

@Serializable
enum class PdfHighlightStyle(val displayName: String) {
  HIGHLIGHT("マーカー"),
  UNDERLINE("下線"),
}

enum class AiWorkspaceTab(val label: String) {
  API_CHAT("設定 API"),
  BROWSER_GEMINI("ブラウザ Gemini"),
  HERMES("Hermes"),
  MUSE("Muse"),
}

/**
 * Supported brush families mapped onto Android Ink [StockBrushes].
 */
@Serializable
enum class FsrsRating(val label: String, val stabilityFactorHint: String) {
  AGAIN("もう一度", "10分"),
  HARD("難しい", "半日"),
  GOOD("普通", "標準"),
  EASY("簡単", "余裕"),
}

@Serializable
enum class ShapeGuideMode(val displayName: String) {
  LINE("直線定規"),
  CIRCLE_ARC("円弧コンパス"),
  ANGLE("分度器ガイド"),
  ELLIPSE("楕円ガイド"),
  RECTANGLE("長方形ガイド"),
}

@Serializable
enum class PenToolType(val displayName: String, val defaultAlpha: Float = 1f) {
  FOUNTAIN_PEN("万年筆", 1f),
  BALLPOINT("ボールペン", 1f),
  DASHED_PEN("破線ペン", 1f),
  DOTTED_PEN("点線ペン", 1f),
  PENCIL_FINE("極細鉛筆(0.1mm〜)", 0.92f),
  WATERCOLOR("水彩混色ブラシ", 0.55f),
  AIRBRUSH("エアブラシ", 0.45f),
  CHISEL("チゼルペン", 1f),
  OUTLINE_GEL("白抜き縁取りゲル", 1f),
  SHADOW_GEL("影付きゲル", 1f),
  WIRE_PEN("等幅ワイヤー(CAD)", 1f),
  HIGHLIGHTER("蛍光ペン", 0.35f);

  fun toBrushFamily(): BrushFamily = when (this) {
    FOUNTAIN_PEN, CHISEL, OUTLINE_GEL, SHADOW_GEL -> StockBrushes.pressurePen()
    BALLPOINT, PENCIL_FINE, WATERCOLOR, AIRBRUSH, WIRE_PEN -> StockBrushes.marker()
    DASHED_PEN, DOTTED_PEN -> StockBrushes.dashedLine()
    HIGHLIGHTER -> StockBrushes.highlighter()
  }

  val usesCustomRenderPass: Boolean
    get() = when (this) {
      DOTTED_PEN, PENCIL_FINE, WATERCOLOR, AIRBRUSH, CHISEL, OUTLINE_GEL, SHADOW_GEL, WIRE_PEN -> true
      else -> false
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
  val stabilization: Float = 0f,
  val pressureGamma: Float = 1f,
) {
  fun toBrush(): Brush {
    val safeSize = sizeDp.coerceIn(0.1f, 64f)
    val safeEpsilon = 0.02f.coerceAtMost(safeSize)
    val baseColor = Color(colorHex).copy(alpha = alpha.coerceIn(0.05f, 1f))
    return Brush.createWithComposeColor(
      family = toolType.toBrushFamily(),
      color = baseColor,
      size = safeSize,
      epsilon = safeEpsilon,
    )
  }
}

@Serializable
data class PenCaseProfile(
  val id: String = UUID.randomUUID().toString(),
  val name: String,
  val slots: List<PenSlot> = defaultPenBox(),
)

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
 * negative values trim/crop inner PDF margins.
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
  val templateOverride: PaperTemplate? = null,
  val backgroundColorHex: Long? = null,
  val paperGradientEndHex: Long? = null,
  val paperGradientAngleDeg: Float = 135f,
  val paperTexture: PaperTexture? = null,
  val showTemplateLines: Boolean = true,
  val gridLineColorHex: Long? = null,
  val gridLineAlpha: Float = 1f,
  val gridLineSpacingDp: Float = 28f,
  val customSectionTitles: List<String> = emptyList(),
  val customSvgTemplate: String? = null,
  val pdfSourceFileName: String? = null,
  val recognizedHandwritingText: String = "",
  val isCoverPage: Boolean = false,
  val pdfOpacity: Float = 1f,
  val vanishingPoints: List<NormalizedPoint> = emptyList(),
  val infiniteTileGuide: InfiniteTileSize = InfiniteTileSize.NONE,
  val scaleConfig: PageScaleConfig = PageScaleConfig(),
  val removedFrom: Int? = null,
  val removedAt: Long? = null,
  val removedLinks: RemovedLinks? = null,
  val memoFor: String? = null,
) {
  val effectiveWidthDp: Float
    get() = if ((rotationDegrees % 180) != 0) heightDp else widthDp

  val effectiveHeightDp: Float
    get() = if ((rotationDegrees % 180) != 0) widthDp else heightDp

  val totalWidthDp: Float get() = (effectiveWidthDp + margin.leftDp + margin.rightDp).coerceAtLeast(160f)
  val totalHeightDp: Float get() = (effectiveHeightDp + margin.topDp + margin.bottomDp).coerceAtLeast(160f)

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
  SQUARE("正方形"),
  ROUNDED_RECT("角丸四角形"),
  CIRCLE("円・楕円"),
  ELLIPSE("楕円"),
  ARROW("矢印"),
  DOUBLE_ARROW("両矢印"),
  TRIANGLE("三角形"),
  RIGHT_TRIANGLE("直角三角形"),
  DIAMOND("ひし形"),
  PARALLELOGRAM("平行四辺形"),
  TRAPEZOID("台形"),
  PENTAGON("五角形"),
  HEXAGON("六角形"),
  STAR("星形"),
  HEART("ハート"),
  PARABOLA("放物線"),
  ARC("円弧"),
  SPIRAL("螺旋"),
  CLOUD("雲形"),
  CALLOUT("吹き出し"),
  BRACKET("カッコ"),
  COORDINATE_AXES("X-Y座標軸"),
  POLYGON("自由多角形"),
  CUBE_3D("立方体3D"),
  CYLINDER_3D("円柱3D"),
  PYRAMID_3D("角錐3D"),
  SPHERE_3D("球体3D"),
}

@Serializable
data class NormalizedPoint(
  val x: Float,
  val y: Float,
)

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
  val points: List<NormalizedPoint> = emptyList(),
  val labelText: String = "",
  val arcStart:Float=190f,
  val arcSweep:Float=160f,
  val isConnector: Boolean = false,
  val fromShapeId: String? = null,
  val toShapeId: String? = null,
  val groupId: String? = null,
)

/**
 * Image or SVG vector graphic placed on a page (supports photos, scans, AI illustrations, & SVGs).
 */
@Serializable
data class ImageItem(
  val id: String = UUID.randomUUID().toString(),
  val fileName: String,
  val isSvg: Boolean = false,
  val x: Float,
  val y: Float,
  val widthDp: Float = 240f,
  val heightDp: Float = 180f,
  val rotationDegrees: Float = 0f,
  val opacity: Float = 1f,
  val caption: String = "",
  val graphRecipe: String? = null,
  val groupId: String? = null,
  val cropPolygon: List<NormalizedPoint> = emptyList(),
  val linkedVideoUri: String? = null,
  val linkedVideoTimestampMs: Long = -1L,
  val linkedNotebookId: String? = null,
  val linkedPageIndex: Int? = null,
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
  val correctCount: Int = 0,
  val wrongCount: Int = 0,
  val fsrsStabilityDays: Float = 1f,
  val fsrsDifficulty: Float = 5f,
  val nextReviewAtMs: Long = 0L,
  val lastReviewedAtMs: Long = 0L,
  val createdAtMs:Long?=null,
  val groupId: String? = null,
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
  val customFontFileName: String? = null,
  val decorationUnderline: Boolean = false,
  val underlineColorHex: Long = 0x80FDE047L,
  val isTranslationOverlay: Boolean = false,
  val isBold: Boolean = false,
  val textAlign: Int = 0,
  val groupId: String? = null,
  val isVerticalText: Boolean = false,
  val isRtl: Boolean = false,
  val lineSpacingMultiplier: Float = 1.25f,
  val isEraserProtected: Boolean = true,
  val linkedNotebookId: String? = null,
  val linkedPageIndex: Int? = null,
)

@Serializable
data class BackgroundDecorItem(
  val id: String = UUID.randomUUID().toString(),
  val svgContent: String = "",
  val fileName: String? = null,
  val textWatermark: String? = null,
  val x: Float = 20f,
  val y: Float = 20f,
  val widthDp: Float = 240f,
  val heightDp: Float = 240f,
  val rotationDegrees: Float = 0f,
  val opacity: Float = 0.28f,
  val useTint: Boolean = false,
  val tintColorHex: Long = 0xFF334155L,
  val clipToPageBounds: Boolean = true,
)

@Serializable
data class PaperStylePreset(
  val id: String = UUID.randomUUID().toString(),
  val name: String,
  val template: PaperTemplate = PaperTemplate.GRID,
  val backgroundColorHex: Long = 0xFFFFFEFBL,
  val paperGradientEndHex: Long? = null,
  val paperGradientAngleDeg: Float = 135f,
  val paperTexture: PaperTexture = PaperTexture.PLAIN,
  val showTemplateLines: Boolean = true,
  val gridLineColorHex: Long? = null,
  val gridLineAlpha: Float = 1f,
  val gridLineSpacingDp: Float = 28f,
  val customSectionTitles: List<String> = emptyList(),
  val customSvgTemplate: String? = null,
  val backgroundDecors: List<BackgroundDecorItem> = emptyList(),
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
  val widthDp: Float = 220f,
  val heightDp: Float = 0f,
  val groupId: String? = null,
)

@Serializable
data class PdfExportOptions(
  val includeBackground: Boolean = true,
  val includeTemplateLines: Boolean = true,
  val includeBackgroundDecors: Boolean = true,
  val includeTapes: Boolean = true,
  val includeHighlighters: Boolean = true,
  val excludedLayerIds: Set<String> = emptySet(),
  val autoInvertWhiteInkOnLightPaper: Boolean = false,
  val jpegQuality: Int = 82,
  val asSpread: Boolean = false,
  val pageSelection: Set<String> = emptySet(),
  val coverRevealedTapes: Boolean = false,
  val pdfPurpose: String = "auto",
  val originalPaper:Boolean=false,
)

/**
 * Table item supporting direct per-cell text input.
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
  val transparentCells: Boolean = false,
  val groupId: String? = null,
)

@Serializable
data class PdfHighlightItem(
  val id: String = UUID.randomUUID().toString(),
  val rectLeftDp: Float,
  val rectTopDp: Float,
  val rectRightDp: Float,
  val rectBottomDp: Float,
  val colorHex: Long = 0x80FFF176L,
  val style: PdfHighlightStyle = PdfHighlightStyle.HIGHLIGHT,
  val extractedText: String = "",
  val translatedText: String = "",
  val dictionaryNote: String = "",
)

@Serializable
data class PdfTranslationOverlayItem(
  val id: String = UUID.randomUUID().toString(),
  val leftDp: Float,
  val topDp: Float,
  val widthDp: Float,
  val heightDp: Float,
  val originalText: String,
  val translatedText: String,
)

@Serializable
data class PdfReferenceLink(
  val id: String = UUID.randomUUID().toString(),
  val label: String,
  val sourcePageIndex: Int,
  val sourceWorldY: Float,
  val excerptText: String = "",
  val createdAtMs: Long = System.currentTimeMillis(),
)

/**
 * Non-destructive PDF direct Content Stream edit record for a paragraph block on a PDF page.
 */
@Serializable
data class PdfDirectEditRecord(
  val id: String = UUID.randomUUID().toString(),
  val blockId: String,
  val originalText: String,
  val newText: String,
  val origLeftPt: Float,
  val origTopPt: Float,
  val origRightPt: Float,
  val origBottomPt: Float,
  val boxLeftPt: Float,
  val boxTopPt: Float,
  val boxWidthPt: Float,
  val fontSizePt: Float,
  val baseFontName: String,
  val colorRgbInt: Int = 0xFF000000.toInt(),
  val isSingleLine: Boolean = true,
  val lineHeightPt: Float = 16f,
  val pageWidthPt: Float = 595f,
  val pageHeightPt: Float = 842f,
)

@Serializable
data class RemovedLinks(
  val bookmarks: List<ExcerptBookmark> = emptyList(),
  val clips: List<AudioClipMeta> = emptyList(),
  val nodes: List<String> = emptyList(),
)

@Serializable
data class InternalLinkItem(
  val id: String = UUID.randomUUID().toString(),
  val label: String,
  val sourcePageIndex: Int,
  val sourceWorldX: Float,
  val sourceWorldY: Float,
  val widthDp: Float = 160f,
  val heightDp: Float = 36f,
  val targetNotebookId: String? = null,
  val targetPageIndex: Int = 0,
  val targetPageId: String? = null,
  val targetParagraphId: String? = null,
  val quotationBounds: List<Float> = emptyList(),
  val targetTitle: String = "",
  val createdAtMs: Long = System.currentTimeMillis(),
)

@Serializable
data class ClosedFillRegion(
  val id: String = UUID.randomUUID().toString(),
  val points: List<NormalizedPoint>,
  val fillColorHex: Long = 0x5538BDF8L,
  val areaCm2: Float = 0f,
)

@Serializable
data class SignatureStamp(
  val id: String = UUID.randomUUID().toString(),
  val name: String = "署名",
  val svgContent: String,
  val createdAtMs: Long = System.currentTimeMillis(),
)

@Serializable
data class NotebookSnapshotMeta(
  val id: String,
  val createdAtMs: Long,
  val label: String,
  val pageCount: Int,
  val strokeCount: Int,
  val reason: String = "自動スナップショット",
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
  val images: List<ImageItem> = emptyList(),
  val pdfTextEdits: List<PdfDirectEditRecord> = emptyList(),
  val backgroundDecors: List<BackgroundDecorItem> = emptyList(),
  val pdfHighlights: List<PdfHighlightItem> = emptyList(),
  val pageTranslations: List<PdfTranslationOverlayItem> = emptyList(),
  val referenceLinks: List<PdfReferenceLink> = emptyList(),
  val internalLinks: List<InternalLinkItem> = emptyList(),
  val fillRegions: List<ClosedFillRegion> = emptyList(),
  val formFieldValues: Map<String, String> = emptyMap(),
  val formAppearances: List<PdfDirectEditRecord> = emptyList(),
  val comments: List<PageCommentThread> = emptyList(),
)

/**
 * v4.0 Models: Infinite Tiling, Custom Brushes, Real-World CAD Scale, Co-Authoring Comments, Email-to-Note.
 */
@Serializable
enum class InfiniteTileSize(val displayName: String, val widthDp: Float, val heightDp: Float) {
  NONE("ガイドなし", 0f, 0f),
  A4_PORTRAIT("A4 縦", 794f, 1123f),
  A4_LANDSCAPE("A4 横", 1123f, 794f),
  B5_PORTRAIT("B5 縦", 688f, 972f),
}

@Serializable
data class BrushCurvePoints(
  val p0: Float = 0.25f,
  val p1: Float = 0.5f,
  val p2: Float = 0.75f,
  val p3: Float = 1.0f,
)

@Serializable
enum class BrushTextureKind(val displayName: String) {
  NONE("滑らか"),
  COLD_PRESS_PAPER("水彩紙"),
  CANVAS_WEAVE("キャンバス"),
  CHARCOAL_GRAIN("木炭粒"),
  DOT_SCREEN("ドット"),
  CALLIGRAPHY_TIP("平筆"),
}

@Serializable
enum class BrushStampShape(val displayName: String) {
  ROUND("円"),
  ELLIPSE("楕円"),
  SQUARE("四角"),
  STAR("星"),
  LEAF("葉"),
}

@Serializable
data class CustomBrushProfile(
  val id: String = UUID.randomUUID().toString(),
  val name: String,
  val baseToolType: PenToolType = PenToolType.FOUNTAIN_PEN,
  val sizeDp: Float = 4f,
  val opacity: Float = 1f,
  val pressureToSize: BrushCurvePoints = BrushCurvePoints(),
  val pressureToOpacity: BrushCurvePoints = BrushCurvePoints(0.5f, 0.75f, 0.9f, 1f),
  val tiltToSize: BrushCurvePoints = BrushCurvePoints(0.8f, 0.95f, 1.15f, 1.4f),
  val speedToSize: BrushCurvePoints = BrushCurvePoints(1.1f, 1.0f, 0.85f, 0.7f),
  val textureKind: BrushTextureKind = BrushTextureKind.NONE,
  val textureStrength: Float = 0.35f,
  val scatterJitterDp: Float = 0f,
  val sizeJitterRatio: Float = 0f,
  val angleJitterDeg: Float = 0f,
  val stampShape: BrushStampShape = BrushStampShape.ROUND,
)

@Serializable
enum class RealWorldUnit(val symbol: String, val areaSymbol: String, val mmPerUnit: Float) {
  MM("mm", "mm²", 1f),
  CM("cm", "cm²", 10f),
  M("m", "m²", 1000f),
  INCH("in", "in²", 25.4f),
  FT("ft", "ft²", 304.8f),
}

@Serializable
data class PageScaleConfig(
  val enabled: Boolean = false,
  val dpPerUnit: Float = 37.81f,
  val unit: RealWorldUnit = RealWorldUnit.CM,
  val scaleRatioLabel: String = "1:1",
  val showDynamicDimensions: Boolean = true,
)

@Serializable
data class PageCommentReply(
  val id: String = UUID.randomUUID().toString(),
  val author: String,
  val text: String,
  val createdAtMs: Long = System.currentTimeMillis(),
)

@Serializable
data class PageCommentThread(
  val id: String = UUID.randomUUID().toString(),
  val x: Float,
  val y: Float,
  val author: String = "自分",
  val body: String,
  val createdAtMs: Long = System.currentTimeMillis(),
  val isResolved: Boolean = false,
  val replies: List<PageCommentReply> = emptyList(),
)

@Serializable
data class SharedWebLinkConfig(
  val token: String = UUID.randomUUID().toString(),
  val passwordHashSha256: String? = null,
  val allowGuestEdit: Boolean = true,
  val commentOnly:Boolean=false,
  val createdAtMs: Long = System.currentTimeMillis(),
)

@Serializable
data class EmailToNoteConfig(
  val enabled: Boolean = false,
  val forwardingAddress: String = "",
  val imapHost: String = "imap.gmail.com",
  val imapPort: Int = 993,
  val username: String = "",
  val subjectTag: String = "[MyNote]",
)

/**
 * Excerpt / bookmark / cross-notebook link / outline heading inside a notebook.
 */
@Serializable
data class ExcerptBookmark(
  val id: String = UUID.randomUUID().toString(),
  val label: String,
  val pageIndex: Int,
  val worldX: Float,
  val worldY: Float,
  val createdAtMs: Long = System.currentTimeMillis(),
  val targetNotebookId: String? = null,
  val webUrl: String? = null,
  val isOutlineHeading: Boolean = false,
  val outlineLevel: Int = 1,
)

@Serializable
data class AudioBookmark(
  val id: String = UUID.randomUUID().toString(),
  val offsetMs: Long,
  val label: String = "",
  val createdAtMs: Long = System.currentTimeMillis(),
)

/**
 * Recorded or imported audio clip metadata for Audio-to-Ink Sync and Gemini AI transcription/summary.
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
  val bookmarks: List<AudioBookmark> = emptyList(),
  val pauses:List<AudioGap> = emptyList(),
  val peaks:List<Int> = emptyList(),
)

@Serializable
data class AudioGap(val start:Long,val end:Long)

@Serializable
enum class DocumentBlockType(val displayName: String) {
  HEADING_1("見出し1"),
  HEADING_2("見出し2"),
  PARAGRAPH("本文"),
  BULLET("箇条書き"),
  CHECKLIST("チェックリスト"),
  QUOTE("引用"),
  TABLE("表"),
}

@Serializable
data class DocumentBlock(
  val id: String = UUID.randomUUID().toString(),
  val type: DocumentBlockType = DocumentBlockType.PARAGRAPH,
  val text: String = "",
  val checked: Boolean = false,
  val tableRows: List<List<String>> = emptyList(),
  val ranges:List<DocRange> = emptyList(),
  val breakBefore:Boolean=false,
  val lineSpace:Float=1.25f,
  val paperMargin:Int=48,
  val annotations:List<DocMark> = emptyList(),
)

@Serializable data class DocRange(val from:Int,val end:Int,val style:String,val reading:String="")
@Serializable data class DocMark(val anchor:Int,val points:List<NormalizedPoint>,val pending:Boolean=false)

@Serializable
data class MindMapNode(
  val id: String = UUID.randomUUID().toString(),
  val title: String,
  val excerptText: String = "",
  val sourcePageIndex: Int = 0,
  val sourceWorldY: Float = 0f,
  val x: Float = 80f,
  val y: Float = 80f,
  val colorHex: Long = 0xFFE0F2FEL,
  val parentId: String? = null,
)

@Serializable
data class CsvTableStamp(
  val id: String = UUID.randomUUID().toString(),
  val name: String,
  val rows: Int,
  val cols: Int,
  val cells: List<String>,
)

@Serializable
data class NotebookFolder(
  val id: String = UUID.randomUUID().toString(),
  val name: String,
  val colorHex: Long = COVER_COLOR_PRESETS.first(),
  @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
  @kotlinx.serialization.EncodeDefault
  val createdAtMs: Long = System.currentTimeMillis(),
  val parentId: String? = null,
  val iconEmoji: String = "📁",
  val isLocked: Boolean = false,
  val sortOrder: Int = 0,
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
  // A clock-valued default can equal the timestamp during serialization. Never
  // let the reader replace either revision timestamp with its own current time.
  @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
  @kotlinx.serialization.EncodeDefault
  val createdAtMs: Long = System.currentTimeMillis(),
  @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
  @kotlinx.serialization.EncodeDefault
  val updatedAtMs: Long = System.currentTimeMillis(),
  val deletedAtMs: Long? = null,
  val pageIds: List<String> = emptyList(),
  val coverColorHex: Long = 0xFF3F51B5,
  val isPinned: Boolean = false,
  val isLocked: Boolean = false,
  val smartInversion: Boolean? = null,
  val tags: List<String> = emptyList(),
  val folderId: String? = null,
  val coverStyle: CoverStyle = CoverStyle.SPINE_BAND,
  val coverImageFileName: String? = null,
  val paperSize: PaperSize = PaperSize.A4,
  val paperOrientation: PaperOrientation = PaperOrientation.PORTRAIT,
  val paperBackgroundColorHex: Long = 0xFFFFFEFB,
  val paperTexture: PaperTexture = PaperTexture.PLAIN,
  val defaultHandwritingFontFileName: String? = null,
  val lastViewedPageIndex: Int = 0,
  val lastScrollYDp: Float = 0f,
  val lastCenterX: Float? = null,
  val lastCenterY: Float? = null,
  val lastZoom: Float? = null,
  val linkedSpread: Boolean = true,
  val coverAlone: Boolean = false,
  val rightBinding: Boolean = false,
  val hideSpine: Boolean = true,
  val favoritePenIds: List<String> = emptyList(),
  val localPenBox: List<PenSlot>? = null,
  val lastPageLayout: PageLayoutMode = PageLayoutMode.VERTICAL_CONTINUOUS,
  val driveSyncedAtMs: Long = 0L,
  val nextPaper: PaperTemplate? = null,
  val previewPageId: String? = null,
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
  val deletedPages: List<PageMeta> = emptyList(),
  val documentBlocks: List<DocumentBlock> = emptyList(),
  val mindMapNodes: List<MindMapNode> = emptyList(),
)

@Serializable
data class DeletedNotebookTombstone(
  val id: String,
  val deletedAtMs: Long,
)

@Serializable
data class DeletedFolderTombstone(
  val id: String,
  val deletedAtMs: Long,
)

@Serializable
data class SyncTombstones(
  val notebooks: List<DeletedNotebookTombstone> = emptyList(),
  val folders: List<DeletedFolderTombstone> = emptyList(),
)

@Serializable
data class BundleManifest(
  val version: Int = 2,
  val folders: List<NotebookFolder> = emptyList(),
  val deletedNotebooks: List<DeletedNotebookTombstone> = emptyList(),
  val deletedFolders: List<DeletedFolderTombstone> = emptyList(),
  val exportedAtMs: Long = 0L,
)

@Serializable
data class CustomStamp(
  val id: String = UUID.randomUUID().toString(),
  val name: String,
  val svgContent: String,
  val widthDp: Float = 160f,
  val heightDp: Float = 160f,
  val vectorStrokes: List<SerializedStroke> = emptyList(),
  val lastUsedAtMs: Long = 0L,
)

@Serializable
data class QuizQuestion(
  val id: String = UUID.randomUUID().toString(),
  val question: String,
  val options: List<String> = emptyList(),
  val correctAnswer: String,
  val explanation: String = "",
  val isFillInBlank: Boolean = false,
)

@Serializable
data class QuizAttemptRecord(
  val id: String = UUID.randomUUID().toString(),
  val notebookId: String,
  val pageIndex: Int,
  val score: Int,
  val total: Int,
  val attemptedAtMs: Long = System.currentTimeMillis(),
)

@Serializable
enum class WebDavProviderPreset(val displayName: String, val defaultEndpoint: String) {
  CUSTOM_WEBDAV("WebDAV (汎用)", "https://"),
  NEXTCLOUD("Nextcloud", "https://cloud.example.com/remote.php/dav/files/USER/MyNote"),
  ONEDRIVE("OneDrive", "https://d.docs.live.net/"),
  DROPBOX("Dropbox WebDAV", "https://webdav.example.com/"),
  BOX("Box", "https://dav.box.com/dav/MyNote"),
  HOME_NAS("自宅 NAS (Synology / QNAP)", "https://nas.local:5006/MyNote"),
}

@Serializable
data class WebDavConfig(
  val enabled: Boolean = false,
  val preset: WebDavProviderPreset = WebDavProviderPreset.NEXTCLOUD,
  val baseUrl: String = "",
  val username: String = "",
  val autoSyncOnSave: Boolean = false,
  val lastSyncAtMs: Long = 0L,
)

@Serializable
data class TextBoxDefaultStyle(
  val fontSizeSp: Float = 16f,
  val textColorHex: Long = 0xFF1A1C1E,
  val backgroundColorHex: Long = 0x00000000,
  val isBold: Boolean = false,
  val textAlign: Int = 0,
  val isVerticalText: Boolean = false,
  val isRtl: Boolean = false,
  val lineSpacingMultiplier: Float = 1.25f,
  val decorationUnderline: Boolean = false,
  val underlineColorHex: Long = 0x80FDE047L,
)

@Serializable
data class CustomTemplateItem(
  val id: String = UUID.randomUUID().toString(),
  val name: String,
  val svgContent: String,
)

@Serializable
data class ClipboardEntry(
  val id: String = UUID.randomUUID().toString(),
  val text: String,
  val createdAtMs: Long = System.currentTimeMillis(),
)

@Serializable
data class DailyStudyMetric(
  val dateKey: String,
  val strokeCount: Int = 0,
  val focusMinutes: Int = 0,
  val recordingMinutes: Int = 0,
  val tapeReviewCount: Int = 0,
)

/**
 * Global user preferences including PIN hash, Gemini API configuration, recent pen colors,
 * dark-mode sync, input customization, theme, backup schedule.
 */
@Serializable
data class AppSettings(
  val geminiApiKey: String = "",
  val geminiModel: String = DEFAULT_GEMINI_MODEL,
  val pinHashSha256: String? = null,
  val syncSmartInversionWithOs: Boolean = false,
  val laserDurationMs: Long = 1800L,
  val stylusOnlyDrawing: Boolean = true,
  val stylusPrimaryButtonAction: StylusButtonAction = StylusButtonAction.LASSO,
  val stylusSecondaryButtonAction: StylusButtonAction = StylusButtonAction.ERASER,
  val stylusDoubleTapAction: StylusButtonAction = StylusButtonAction.PREVIOUS_TOOL,
  val scribbleEraseSensitivity: Float = 0.55f,
  val leftHandedMode: Boolean = false,
  val recentPenColors: List<Long> = DEFAULT_RECENT_PEN_COLORS,
  val fingerTouchMode: FingerTouchMode = FingerTouchMode.DRAW,
  val holdToShapeEnabled: Boolean = true,
  val autoStraightenHighlighter: Boolean = true,
  val scratchOutToErase: Boolean = true,
  val toolbarPosition: ToolbarPosition = ToolbarPosition.TOP,
  val showToolLabels: Boolean = true,
  val enabledTools: List<String> = emptyList(),
  val oneHandedFloatingBar: Boolean = false,
  val oneHandedBarOnRight: Boolean = false,
  val themePreset: AppThemePreset = AppThemePreset.TEAL,
  val accentRgb: Int? = null,
  val lastBackupAtMs: Long = 0L,
  val autoBackupTreeUri: String = "",
  val hasCreatedSampleNotebook: Boolean = false,
  val imageGenModel: String = DEFAULT_IMAGE_GEN_MODEL,
  val activePenCaseId: String = "default",
  val personalDictionary: List<String> = emptyList(),
  val priorPaperTheme: AppThemePreset? = null,
  val eveningEnabled:Boolean=false,
  val eveningFrom:Int=20,
  val eveningTo:Int=7,
  val eveningDim:Float=.12f,
  val eyeCareFilterEnabled: Boolean = false,
  val eyeCareStrength: Float = 0.22f,
  val readingRulerEnabled: Boolean = false,
  val ambientSoundMode: AmbientSoundMode = AmbientSoundMode.OFF,
  val ambientSoundVolume: Float = 0.5f,
  val snapToGridEnabled: Boolean = false,
  val openNotebookTabIds: List<String> = emptyList(),
  val defaultHandwritingFontFileName: String? = null,
  val simpleToolbar: Boolean = true,
  val hideToolsWhileWriting: Boolean = true,
  val keepPenBar: Boolean = true,
  val focusDelayMs: Int = 0,
  val returnAfterErase: Boolean = false,
  val guideMode: Boolean = true,
  val portraitToolbarPosition: ToolbarPosition = ToolbarPosition.BOTTOM,
  val landscapeToolbarPosition: ToolbarPosition = ToolbarPosition.BOTTOM,
  val showPageNumberHud: Boolean = true,
  val showQuickHud: Boolean = true,
  val keepPaperWhiteInDarkMode: Boolean = false,
  val showPersistentPageNavButtons: Boolean = true,
  val eraserFilter: EraserFilter = EraserFilter.ALL,
  val lassoFilter: LassoFilter = LassoFilter.ALL,
  val customEraserDiameter: Float = 0f,
  val favoriteTools: List<String> = listOf("LASSO", "SHAPE"),
  val toolGroupOrder: List<String> = emptyList(),
  val compactTools: Boolean = true,
  val eraserSize: EraserSize = EraserSize.SMALL,
  val eraserMode: EraserMode = EraserMode.PARTIAL_SEGMENT,
  val pressureEraseEnabled: Boolean = true,
  val protectTypedTextFromEraser: Boolean = true,
  val highlighterMultiplyUnderInk: Boolean = true,
  val autoLayerByBrush: Boolean = false,
  val penHapticsEnabled: Boolean = false,
  val penSoundEnabled: Boolean = false,
  val sPenAirActionsEnabled: Boolean = true,
  val toolbarSkin: ToolbarSkin = ToolbarSkin.DEFAULT,
  val textBoxDefaultStyle: TextBoxDefaultStyle = TextBoxDefaultStyle(),
  val hermesMode: HermesMode = HermesMode.DISCORD_WEB,
  val hermesCustomUrl: String = "https://discord.com/app",
  val hermesHideDiscordSidebar: Boolean = false,
  val webDavConfig: WebDavConfig = WebDavConfig(),
  val safSyncTreeUri: String = "",
  val mediaSearchGiphyKey: String = "",
  val mediaSearchUnsplashKey: String = "",
  val mediaSearchPixabayKey: String = "",
  val mediaSearchPexelsKey: String = "",
  val compactHomeListMode: Boolean = false,
  val examCountdownTitle: String = "",
  val examCountdownDateMs: Long = 0L,
  val recentStampIds: List<String> = emptyList(),
  val customFontPaths: List<String> = emptyList(),
  val savedSignatures: List<SignatureStamp> = emptyList(),
  val highlighterAutoHorizontalSnap: Boolean = false,
  val zeroSwitchPenGesturesEnabled: Boolean = false,
  val magneticSnapEnabled: Boolean = false,
  val floatingMemoOpacity: Float = 0.85f,
  val screenOffMemoDefaultNotebookId: String = "",
  val wearSyncAutoCreateNotebook: Boolean = true,
  val einkModeEnabled: Boolean = false,
  val autoReflowOnRotation: Boolean = false,
  val customBrushes: List<CustomBrushProfile> = emptyList(),
  val activeCustomBrushId: String? = null,
  val emailToNoteConfig: EmailToNoteConfig = EmailToNoteConfig(),
  val collabRelayUrl: String = "",
  val collabDisplayName: String = "ユーザー",
  val simplePenDoubleTap: Boolean = false,
)

const val DEFAULT_GEMINI_MODEL = "gemini-3.8-flash"
const val DEFAULT_IMAGE_GEN_MODEL = "gemini-3.1-flash-lite-image"

val RECOMMENDED_GEMINI_MODELS = listOf(
  "gemini-3.8-flash",
  "gemini-3.5-flash-lite",
  "gemini-4-hydrogen",
  "gemini-4-neon",
  "gemini-4-carbon",
)

val RECOMMENDED_IMAGE_GEN_MODELS = listOf(
  "gemini-3.1-flash-lite-image",
  "gemini-nano-banana-2.1",
  "gemini-3-pro-image",
)

val DEFAULT_RECENT_PEN_COLORS = listOf(
  0xFF1A1C1E,
  0xFF1565C0,
  0xFFC62828,
  0xFF2E7D32,
  0xFFFFEB3B,
)

val PAPER_BG_COLOR_PRESETS = listOf(
  0xFFFFFEFBL, // Crisp White
  0xFFFDF6E3L, // Warm Cream
  0xFFEBF5FBL, // Pale Blue
  0xFFEDF7EDL, // Mint Pastel
  0xFFF3E5F5L, // Lavender Pastel
  0xFFF3E1C8L, // Kraft Paper
  0xFF1D2026L, // Dark Paper
  0xFF1E3A2FL, // Chalkboard Green
)

/**
 * Runtime wrapper pairing an immutable Ink [Stroke] with its creation epoch timestamp.
 */
data class TimedStroke(
  val stroke: Stroke,
  val timestampMs: Long = System.currentTimeMillis(),
  val groupId: String? = null,
  val anchorImageId: String? = null,
  val toolTypeOverride: PenToolType? = null,
  val customBrushId: String? = null,
) {
  val effectiveToolType: PenToolType
    get() = toolTypeOverride ?: when (stroke.brush.family) {
      StockBrushes.highlighter() -> PenToolType.HIGHLIGHTER
      StockBrushes.dashedLine() -> PenToolType.DASHED_PEN
      StockBrushes.pressurePen() -> PenToolType.FOUNTAIN_PEN
      else -> PenToolType.BALLPOINT
    }
}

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
  @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
  @kotlinx.serialization.EncodeDefault
  val timestampMs: Long = System.currentTimeMillis(),
  val groupId: String? = null,
  val anchorImageId: String? = null,
  val customBrushId: String? = null,
)

@Serializable
data class SerializedLayerStrokes(
  val strokes: List<SerializedStroke> = emptyList(),
)

/**
 * Provides the default 16-slot Pen Box.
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
