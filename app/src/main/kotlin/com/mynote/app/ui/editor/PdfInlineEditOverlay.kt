package com.mynote.app.ui.editor

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DragIndicator
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke as ComposeStroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mynote.app.data.ExtractedPdfParagraph
import com.mynote.app.data.PageMeta
import com.mynote.app.data.PdfDirectEditRecord
import com.mynote.app.data.PdfFontResolver
import kotlin.math.roundToInt

data class ActivePdfTextEditSession(
  val pageIndex: Int,
  val pageId: String,
  val paragraph: ExtractedPdfParagraph,
  val draftText: String,
  val boxLeftPt: Float,
  val boxTopPt: Float,
  val boxWidthPt: Float,
  val hasCollisionWarning: Boolean = false,
  val existingRecordId: String? = null,
)

data class PdfOutlinePageSlice(
  val page: PageMeta,
  val topYDp: Float,
  val leftXDp: Float = 0f,
  val paragraphs: List<ExtractedPdfParagraph>,
  val edits: List<PdfDirectEditRecord>,
)

/**
 * Acrobat-style in-place PDF text editor overlay:
 * - Highlights extractable PDF paragraph blocks subtly while [EditorTool.PDF_TEXT_EDIT] is active
 * - Displays an inline [BasicTextField] directly over the tapped paragraph with top move handle,
 *   right-edge width resize handle, blue normal border / red collision-warning border (no lower
 *   block shifting), and compact Commit / Revert / Cancel actions.
 */
@Composable
fun PdfInlineEditOverlay(
  isPdfTextToolActive: Boolean,
  pageSlices: List<PdfOutlinePageSlice>,
  session: ActivePdfTextEditSession?,
  activeSessionPage: PageMeta?,
  activeSessionPageTopYDp: Float,
  activeSessionPageLeftXDp: Float = 0f,
  camera: CanvasCamera,
  isRebuildingPreview: Boolean,
  onDraftTextChange: (String) -> Unit,
  onMoveBox: (dxPt: Float, dyPt: Float) -> Unit,
  onResizeWidth: (deltaWidthPt: Float) -> Unit,
  onCommit: () -> Unit,
  onRevert: () -> Unit,
  onCancel: () -> Unit,
  modifier: Modifier = Modifier,
  smartInversion: Boolean = false,
) {
  val density = LocalDensity.current.density
  val scale = camera.zoom * density
  val currentScale = rememberUpdatedState(scale)
  val currentMove = rememberUpdatedState(onMoveBox)
  val currentResize = rememberUpdatedState(onResizeWidth)

  Box(modifier = modifier.fillMaxSize()) {
    if (isPdfTextToolActive) {
      Canvas(modifier = Modifier.fillMaxSize()) {
        pageSlices.forEach { slice ->
          val page = slice.page
          if (page.pdfPageIndex == null || slice.paragraphs.isEmpty()) return@forEach
          val pageCamera = VerticalStripLayout.pageCameraFor(camera, slice.topYDp, density, slice.leftXDp)
          val editedIds = slice.edits.map { it.blockId }.toSet()

          slice.paragraphs.forEach { para ->
            if (session?.pageId == page.id && session.paragraph.blockId == para.blockId) return@forEach
            val sx = page.effectiveWidthDp / para.pageWidthPt.coerceAtLeast(1f)
            val sy = page.effectiveHeightDp / para.pageHeightPt.coerceAtLeast(1f)
            val worldLeft = page.margin.leftDp + para.leftPt * sx
            val worldTop = page.margin.topDp + para.topPt * sy
            val worldW = (para.rightPt - para.leftPt).coerceAtLeast(16f) * sx
            val worldH = (para.bottomPt - para.topPt).coerceAtLeast(12f) * sy
            val topLeftPx = pageCamera.worldToScreenPoint(Offset(worldLeft, worldTop), density)
            val isEdited = para.blockId in editedIds
            val strokeColor = if (isEdited) Color(0xFF047857) else Color(0xFF1D4ED8)
            drawRect(
              color = strokeColor.copy(alpha = if (isEdited) 0.10f else 0.05f),
              topLeft = topLeftPx,
              size = Size(worldW * scale, worldH * scale),
            )
            drawRect(
              color = strokeColor.copy(alpha = if (isEdited) 0.72f else 0.36f),
              topLeft = topLeftPx,
              size = Size(worldW * scale, worldH * scale),
              style = ComposeStroke(width = (1.2f * density)),
            )
          }
        }
      }
    }

    if (session != null && activeSessionPage != null) {
      val para = session.paragraph
      val sx = activeSessionPage.effectiveWidthDp / para.pageWidthPt.coerceAtLeast(1f)
      val sy = activeSessionPage.effectiveHeightDp / para.pageHeightPt.coerceAtLeast(1f)
      val pageCamera = VerticalStripLayout.pageCameraFor(camera, activeSessionPageTopYDp, density, activeSessionPageLeftXDp)

      val worldLeft = activeSessionPage.margin.leftDp + session.boxLeftPt * sx
      val worldTop = activeSessionPage.margin.topDp + session.boxTopPt * sy
      val worldWidth = session.boxWidthPt.coerceAtLeast(48f) * sx
      val screenTopLeft = pageCamera.worldToScreenPoint(Offset(worldLeft, worldTop), density)
      val widthDpUI = ((worldWidth * scale) / density).coerceAtLeast(120f)
      val fontSizeSp = (para.fontSizePt * sy * camera.zoom).coerceIn(11f, 40f)
      val borderColor = if (session.hasCollisionWarning) Color(0xFFDC2626) else Color(0xFF1D4ED8)

      Column(
        modifier = Modifier
          .offset {
            IntOffset(
              x = (screenTopLeft.x - 4f * density).roundToInt(),
              y = (screenTopLeft.y - 44f * density).roundToInt(),
            )
          },
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        // Floating Acrobat-style compact action pill
        Surface(
          shape = RoundedCornerShape(14.dp),
          tonalElevation = 6.dp,
          shadowElevation = 6.dp,
          color = MaterialTheme.colorScheme.surface,
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            Box(
              modifier = Modifier
                .padding(horizontal = 4.dp, vertical = 4.dp)
                .pointerInput(session.paragraph.blockId) {
                  detectDragGestures { change, drag ->
                    change.consume()
                    val s = currentScale.value.coerceAtLeast(0.1f)
                    currentMove.value((drag.x / s) / sx, (drag.y / s) / sy)
                  }
                },
            ) {
              Icon(
                Icons.Default.DragIndicator,
                contentDescription = "位置を移動",
                modifier = Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            Button(
              enabled = !isRebuildingPreview,
              onClick = onCommit,
              colors = ButtonDefaults.buttonColors(containerColor = borderColor),
              contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp, vertical = 2.dp),
              modifier = Modifier.height(30.dp),
            ) {
              if (isRebuildingPreview) {
                CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp, color = Color.White)
              } else {
                Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(14.dp))
              }
              Spacer(Modifier.width(4.dp))
              Text("確定", fontSize = 12.sp)
            }
            if (session.existingRecordId != null) {
              TextButton(
                enabled = !isRebuildingPreview,
                onClick = onRevert,
                modifier = Modifier.height(30.dp),
              ) {
                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(2.dp))
                Text("元に戻す", fontSize = 11.sp)
              }
            }
            IconButton(
              onClick = onCancel,
              modifier = Modifier.size(28.dp),
            ) {
              Icon(Icons.Default.Close, contentDescription = "キャンセル", modifier = Modifier.size(16.dp))
            }
          }
        }

        // Direct in-place text editor box + right-edge width handle
        val editorBg = if (smartInversion) Color(0xFF1E293B).copy(alpha = 0.92f) else Color.White.copy(alpha = 0.92f)
        val rawInkColor = Color(para.colorRgbInt).let { c -> if (c.alpha < 0.2f) Color.Black else c }
        val effectiveTextColor = if (smartInversion && (rawInkColor.red + rawInkColor.green + rawInkColor.blue) < 0.9f) {
          Color(0xFFF8FAFC)
        } else {
          rawInkColor
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
          Box(
            modifier = Modifier
              .width(widthDpUI.dp)
              .background(editorBg, RoundedCornerShape(4.dp))
              .border(2.dp, borderColor, RoundedCornerShape(4.dp))
              .padding(horizontal = 6.dp, vertical = 4.dp),
          ) {
            BasicTextField(
              value = session.draftText,
              onValueChange = onDraftTextChange,
              textStyle = TextStyle(
                color = effectiveTextColor,
                fontSize = fontSizeSp.sp,
                lineHeight = (fontSizeSp * 1.25f).sp,
                fontWeight = if (PdfFontResolver.classifyFontFamily(para.baseFontName).isBold) {
                  FontWeight.Bold
                } else {
                  FontWeight.Normal
                },
              ),
              cursorBrush = SolidColor(borderColor),
              modifier = Modifier.width(widthDpUI.dp),
            )
          }
          Box(
            modifier = Modifier
              .offset(x = (-6).dp)
              .size(22.dp)
              .background(borderColor, CircleShape)
              .pointerInput(session.paragraph.blockId) {
                detectDragGestures { change, drag ->
                  change.consume()
                  val s = currentScale.value.coerceAtLeast(0.1f)
                  currentResize.value((drag.x / s) / sx)
                }
              },
            contentAlignment = Alignment.Center,
          ) {
            Text("↔", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
          }
        }

        if (session.hasCollisionWarning) {
          Surface(
            shape = RoundedCornerShape(8.dp),
            color = Color(0xFFFEF2F2),
            modifier = Modifier.border(1.dp, Color(0xFFDC2626), RoundedCornerShape(8.dp)),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              Icon(Icons.Default.Warning, contentDescription = null, tint = Color(0xFFDC2626), modifier = Modifier.size(14.dp))
              Text(
                "下の文章と重なっています（右の↔で幅を広げるか位置をずらしてください）",
                style = MaterialTheme.typography.labelSmall,
                color = Color(0xFF991B1B),
              )
            }
          }
        }
      }
    }
  }
}
