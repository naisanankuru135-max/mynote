package com.mynote.app

import com.mynote.app.data.*
import com.mynote.app.ui.*
import com.mynote.app.ui.home.*
import java.time.*
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.*
import org.junit.rules.TemporaryFolder

class Ux65Test {
  @get:Rule val temp = TemporaryFolder()

  @Test fun snapshotRoundTripAndRecovery() = runTest {
    val repo = FileNotebookRepository(temp.newFolder())
    val book = repo.createNotebook("試験", NotebookMode.PAGED, PaperTemplate.GRID, 0xFF3949AB)
    val id = book.id
    val page = book.pageIds.first()
    val objects = PageObjects(textBoxes = listOf(TextBoxItem(x = 1f, y = 2f, text = "元のページ")))
    repo.savePageObjects(id, page, objects)
    val layer = repo.loadNotebookDocument(id)!!.pages.first().layers.first().id
    val file = repo.getNotebookDir(id).resolve("pages/$page/layers/$layer.json")
    file.parentFile!!.mkdirs()
    val savedInk = """{"strokes":[{"inputsBase64":"AA==","brushSize":2.5,"colorLong":123,"epsilon":0.1,"toolType":"${PenToolType.entries.first().name}","timestampMs":100}]}"""
    file.writeText(savedInk)
    val snapshot = repo.captureVersion(id).getOrThrow()
    assertEquals(1, snapshot.pageCount)
    assertEquals(1, snapshot.strokeCount)
    file.writeText("""{"strokes":[]}""")
    repo.savePageObjects(id, page, PageObjects())
    assertTrue(repo.restoreVersion(id, "../").isFailure)
    repo.restoreVersion(id, snapshot.id).getOrThrow()
    assertEquals(page, repo.loadNotebookDocument(id)!!.pages.first().id)
    assertEquals(savedInk, file.readText())
    assertEquals(objects, repo.loadPageObjects(id, page))
    val recovery = SnapshotHistoryManager.listSnapshots(repo.getNotebookDir(id)).first { it.id != snapshot.id }
    repo.restoreVersion(id, recovery.id).getOrThrow()
    assertEquals("""{"strokes":[]}""", file.readText())
    assertTrue(repo.loadPageObjects(id, page).textBoxes.isEmpty())
  }

  @Test fun countdownUsesCalendarDatesAcrossDst() {
    val zone = ZoneId.of("America/New_York")
    val now = ZonedDateTime.of(2026, 3, 7, 23, 50, 0, 0, zone).toInstant().toEpochMilli()
    val target = examTarget(2, now, zone)
    assertEquals(2L, examDays(target, now, zone))
    assertEquals(1L, examDays(target, now + 1200000L, zone))
  }

  @Test fun lockedParentHidesNestedReviewAndContentHits() = runTest {
    val repo = FileNotebookRepository(temp.newFolder())
    val root = repo.createFolder("親")
    val folder = repo.createFolder("子", parentId = root.id)
    val book = repo.createNotebook("講義", NotebookMode.PAGED, PaperTemplate.GRID, 0xFF3949AB, folderId = folder.id)
    val tape = TapeItem(x = 5f, y = 3f, widthDp = 20f, heightDp = 8f, nextReviewAtMs = 1L)
    repo.savePageObjects(book.id, book.pageIds.first(), PageObjects(tapes = listOf(tape),
      textBoxes = listOf(TextBoxItem(x = 1f, y = 1f, text = "特別講習"))))
    assertEquals(1, repo.loadDueFsrsTapes(100).size)
    assertEquals(setOf(book.id), repo.findMatchingNotebookIds("特別講習"))
    repo.toggleFolderLock(root.id)
    assertTrue(repo.loadDueFsrsTapes(100).isEmpty())
    assertTrue(repo.findMatchingNotebookIds("特別講習").isEmpty())
    repo.toggleFolderLock(root.id)
    assertEquals(1, repo.loadDueFsrsTapes(100).size)
  }

  @Test fun shelfRespectsScopePrivacyAndOrdering() {
    val folder = NotebookFolder(name = "数学")
    val parent = NotebookFolder(name = "保護", isLocked = true)
    val child = NotebookFolder(name = "子", parentId = parent.id)
    val a = NotebookMeta(title = "A", folderId = folder.id)
    val b = NotebookMeta(title = "B", isPinned = true)
    val hidden = NotebookMeta(title = "ABC", folderId = child.id, tags = listOf("非公開"))
    val locked = NotebookMeta(title = "保護", isLocked = true, tags = listOf("非公開"))
    fun shelf(local: Boolean = false, pin: Boolean = true, recent: Map<String, Long>? = null) =
      computeHomeShelfSnapshot(listOf(a,b,hidden,locked), emptyList(), listOf(folder,parent,child),
        NotebookFilter.ALL, "検索", folder.id, null, NotebookSortOrder.TITLE_ASC,
        setOf(a.id,b.id,hidden.id,locked.id), pin, local, recent)
    assertEquals(listOf(a), shelf(local = true).notebooks)
    assertEquals(listOf(b,a), shelf().notebooks)
    assertEquals(listOf(a,b), shelf(pin = false).notebooks)
    assertEquals(listOf(a,b), shelf(recent = mapOf(a.id to 5L, b.id to 2L)).notebooks)
    assertTrue(shelf().allTags.isEmpty())
  }

  @Test fun searchableActions() {
    assertEquals(setOf(
      "ノート内検索・置換",
      "集中モード",
      "タイトル・タグ",
      "用紙・質感",
      "スタンプ・貼り付け",
      "ペン・指・ページ表示",
      "ツールバー・操作設定",
      "利き手・画面表示",
      "感度・温色・音量",
      "ペンのボタン割り当て",
      "注釈一覧",
      "2ノート分割表示",
      "クイックアクセス",
      "拡大鏡",
      "90°回転",
      "画像・SVG挿入",
      "書類スキャン",
      "整列・均等配置",
      "定規を表示",
      "多角形を挿入",
      "PDFページ抽出",
      "電卓",
      "Google検索・ミニブラウザ",
      "音声を取り込む",
      "テープ一括開閉",
      "表紙を編集",
      "タイムラプス",
      "外部発表ミラー",
      "Gemini AIスタジオ",
      "AIサイドパネル",
      "関数グラフ",
      "PDFフォーム・署名",
      "バージョン履歴",
      "全ノート検索・LaTeX",
      "内部リンク",
      "動画講義学習",
      "筆順インク再生",
      "カレンダー連携",
      "AIスタジオ・プロ書出し",
      "カスタムブラシ",
      "CAD実寸縮尺",
      "STEM数式・化学・単位",
      "図解清書・PPTX図形",
      "A4タイルPDF・Anki(.apkg)",
      "共同編集・ミラー・PC連携",
      "Wikipedia事典",
      "E-Ink高コントラスト",
      "挿入・余白・表",
      "元に戻す",
      "やり直し",
      "レイヤー",
      "ページ一覧・目次・しおり",
      "閲覧モード",
      "ジャンプ元へ戻る",
      "ジャンプ先へ進む",
      "スマート反転",
      "用紙と背景の編集",
      "背景画像を追加",
      "書き出し",
      "録音を開始",
      "音声同期・AIページ分析",
      "集中タイマー・環境音",
      "マインドマップ",
      "暗記メモ",
      "リアルタイム文字起こし・AI要約",
      "目に優しい温色フィルタ",
      "行を追う読書定規",
      "分度器",
      "コンパス"
    ), editorCues.keys)
    assertEquals(setOf(
      "方眼にすぐ書く",
      "用紙・表紙を選ぶ",
      "ドキュメント形式",
      "音声録音ノート",
      "フォルダ作成",
      "デジタルダイアリー",
      "PDF読込",
      "複数PDF一括",
      "書類スキャン",
      "カメラ撮影",
      "Office / EPUB取込",
      "Markdown取込",
      "Webクリッパー",
      "メール取込 (.eml/IMAP)",
      "スマート集約",
      "AI音声要約",
      "引用AI検索",
      "ウォッチ音声同期",
      "画面オフ・常駐メモ",
      "E-Ink / PC・Web連携"
    ), creationCues.keys)
    assertEquals(69, editorCues.size)
    assertEquals(20, creationCues.size)
    assertTrue(editorCues.values.all { it.terms.isNotBlank() } && creationCues.values.all { it.isNotBlank() })
  }
}
