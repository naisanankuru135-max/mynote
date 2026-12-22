package com.mynote.app

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import com.mynote.app.ui.*
import com.mynote.app.ui.editor.*
import com.mynote.app.ui.theme.MyNoteTheme
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

class Editor55LogicTest {
  @Test fun rangesAreBoundedAndAtomic() {
    assertEquals(listOf(1, 2, 3, 5), pageSelection("５、 １ - ３, 2", 5))
    assertEquals(listOf(1, 3), pageSelection("1 3", 3))
    for (text in listOf("", "1,2,4", "0", "-1", "2-1", "1-2147483647", "2,x", "1,,3", "2-")) {
      assertNull(text, pageSelection(text, 3))
    }
  }

  @Test fun searchAndKeysStayStable() {
    assertEquals(70, featureGuides.size)
    assertEquals(featureGuides.keys,com.mynote.app.ui.editor.featureIds.keys)
    assertEquals(70,com.mynote.app.ui.editor.featureIds.values.distinct().size)
    for (label in listOf("レイヤー（15）", "定規を隠す", "発表ミラー終了", "インク再生停止", "録音を停止", "スマート反転を解除", "E-Inkモード解除")) {
      assertTrue(label, featureKey(label) in featureGuides)
    }
    val actions = featureGuides.keys.map { PanelAction("機能", it) {}.withGuide() }
    for(word in listOf("横罫","左手","見開き","PDF修正")) assertTrue(word,filterActions(actions,word).isNotEmpty())
    assertEquals("電卓", filterActions(actions, "計算機").single().label)
    assertTrue(filterActions(actions, "消しゴム 部分消し").any { it.label == "ペン・指・ページ表示" })
    assertTrue(filterActions(actions, "ＰＰＴＸ").isNotEmpty())
  }

  @Test fun panelNeverSqueezesThePageBelow320() {
    assertEquals(719f, dockWidth(719f, .4f, false))
    assertEquals(360f, dockWidth(720f, .44f, false))
    assertEquals(380f, dockWidth(720f, 1f, false))
    assertEquals(660f, dockWidth(1000f, .99f, false))
    assertEquals(1000f, dockWidth(1000f, .45f, true))
  }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w320dp-h640dp-mdpi")
class Editor55UiTest {
  @get:Rule val rule = createComposeRule()

  @Test fun categoryTintsStaySoftAndLegibleAcrossThemes() {
    val all = com.mynote.app.data.AppThemePreset.entries
    rule.setContent {
      for (theme in all) for (dark in listOf(false, true)) {
        MyNoteTheme(darkTheme = dark, themePreset = theme) {
          val scheme = MaterialTheme.colorScheme
          val tones = directoryStyles.keys.map { scheme.directoryColors(it, false) }
          assertEquals(8, tones.map { it.background }.distinct().size)
          for ((bg, icon) in tones) {
            for (fg in listOf(icon, scheme.onSurface, scheme.onSurfaceVariant)) {
              val a = bg.luminance()
              val b = fg.luminance()
              assertTrue("$theme dark=$dark bg=$bg fg=$fg", (maxOf(a,b)+.05f)/(minOf(a,b)+.05f) >= 4.5f)
            }
            assertTrue(kotlin.math.abs(bg.luminance() - scheme.surface.luminance()) < .2f)
          }
          for (name in directoryStyles.keys) {
            assertEquals(DirectoryColors(scheme.surface, scheme.onSurface), scheme.directoryColors(name, true))
          }
        }
      }
    }
  }

  @Test fun directoryRecoversAndPinsOnPhone() {
    var launched = false
    rule.setContent {
      MyNoteTheme {
        var group by remember { mutableStateOf("") }
        var query by remember { mutableStateOf("") }
        Column {
          EditorDirectory(listOf(PanelAction("学習", "電卓") { launched = true }),
            EditorUiState(), group, { group = it }, query, { query = it }, rememberLazyListState(), {})
        }
      }
    }
    val field = rule.onNode(hasSetTextAction())
    field.performTextInput("存在しない機能")
    rule.onNodeWithText("すべての機能を見る").assertIsDisplayed().performClick()
    rule.onNodeWithContentDescription("電卓を固定").performClick()
    rule.onNodeWithContentDescription("戻る").performClick()
    rule.onNodeWithText("電卓").assertIsDisplayed().performClick()
    assertTrue(launched)
  }

  @Test @Config(sdk = [33], qualifiers = "w1000dp-h720dp-mdpi")
  fun maximizeAndMinimizePreserveDraft() {
    rule.setContent {
      MyNoteTheme {
        EditorWorkspace("資料", {}, Modifier.fillMaxSize(), panel = {
          Column {
            Row { DockTools {} }
            var draft by remember { mutableStateOf("") }
            TextField(draft, { draft = it })
          }
        }) { Text("本文") }
      }
    }
    rule.onNodeWithTag("workspace_panel").assertWidthIsEqualTo(440.dp)
    rule.onNode(hasSetTextAction()).performTextInput("下書き")
    rule.onNodeWithContentDescription("パネルを全画面にする").performClick()
    rule.onNodeWithTag("workspace_panel").assertWidthIsEqualTo(1000.dp)
    rule.onNodeWithContentDescription("パネルを最小化").performClick()
    rule.onNodeWithText("資料 を再開").performClick()
    rule.onNodeWithText("下書き").assertIsDisplayed()
    rule.onNodeWithContentDescription("ノートと並べる").performClick()
    rule.onNodeWithText("本文").assertIsDisplayed()
  }

  @Test fun allSettingsReturnToSearchAndWikiLaunches() {
    var launched = ""
    rule.setContent {
      MyNoteTheme {
        EditorMoreMenuSheet(EditorUiState(), emptyList(), onDismiss = {},
          onSetFingerMode = {}, onSetEraserMode = {}, onRotatePage = {}, onSetPageLayout = {},
          onToggleZoomBox = {}, onToggleRuler = {}, onToggleAllTapes = {},
          onEditTitle = {}, onEditTags = {}, onSetTemplateCurrentOnly = {}, onSetTemplateDefault = {},
          onSetPaperStyle = { _, _ -> }, onOpenCoverPage = {}, onOpenSplitNotePicker = {},
          onTogglePresentationMirror = {}, isPresentationActive = false, onToggleToolLabels = {},
          onToggleOneHandedBar = {}, onOpenGeminiStudio = {}, onOpenTimelapse = {}, onOpenSearch = {},
          onOpenWebSearch = {}, onInsertImage = {}, onInsertScan = {}, onImportAudio = {}, onInsertStamp = {},
          onPasteClipboard = {}, onApplyCustomTemplate = {}, onAddPolygonTriangle = {},
          onSetOrientationToolbarPosition = { _, _ -> }, onOpenV35ProHub = { launched = it })
      }
    }
    for (label in listOf("タイトル・タグ", "用紙・質感", "スタンプ・貼り付け", "ペン・指・ページ表示",
        "ツールバー・操作設定", "利き手・画面表示", "感度・温色・音量", "ペンのボタン割り当て")) {
      rule.onNode(hasSetTextAction()).performTextReplacement(label)
      val shown = if (label == "ペン・指・ページ表示") "ペンと指" else label
      rule.onNode(hasText(shown) and hasClickAction() and !hasSetTextAction()).assertIsDisplayed().performClick()
      rule.onNodeWithContentDescription("機能一覧へ").performClick()
      rule.onNode(hasSetTextAction()).assertTextContains(label)
    }
    rule.onNode(hasSetTextAction()).performTextReplacement("百科")
    rule.onNodeWithText("Wikipedia事典").performClick()
    assertEquals("wikipedia", launched)
  }

  @Test fun deletionRequiresExplicitConfirmation() {
    var count = 0
    rule.setContent { MyNoteTheme { DeleteItem("録音", "a", "授業") { count++ } } }
    val remove = rule.onNodeWithContentDescription("録音「授業」を削除")
    remove.performClick()
    rule.onNodeWithText("キャンセル").performClick()
    assertEquals(0, count)
    remove.performClick()
    rule.onNodeWithText("削除する").performClick()
    assertEquals(1, count)
  }


  @Test fun phonePanelCanRetryAndReturnToNote() {
    rule.setContent {
      MyNoteTheme {
        var visible by remember { mutableStateOf(true) }
        var failed by remember { mutableStateOf(true) }
        val close = { visible = false }
        EditorWorkspace(if (visible) "資料" else null, close, Modifier.fillMaxSize(), panel = {
          QuickAccessPanel(com.mynote.app.data.SmartAccessBundle(), failed, { failed = false }, { _, _ -> }, close)
        }) { Text("本文") }
      }
    }
    rule.onNodeWithTag("workspace_panel").assertWidthIsEqualTo(320.dp)
    rule.onNodeWithText("再読み込み").performClick()
    rule.onNodeWithText("録音を追加すると", substring = true).assertIsDisplayed()
    rule.onNodeWithContentDescription("閉じる").performClick()
    rule.onNodeWithText("本文").assertIsDisplayed()
  }

  @Test fun internalLinkDoesNotSilentlyClampPage() {
    var target = -1
    rule.setContent {
      MyNoteTheme {
        InternalLinkPickerDialog("a", 3, emptyList(), emptyList(), { _, _, index, _ -> target = index }, {}, {}, {})
      }
    }
    val field = rule.onAllNodes(hasSetTextAction())[0]
    val add = rule.onNodeWithText("このページに双方向リンクを貼付")
    field.performTextReplacement("4")
    add.assertIsNotEnabled()
    field.performTextReplacement("3")
    add.performScrollTo().performClick()
    assertEquals(2, target)
  }
}
