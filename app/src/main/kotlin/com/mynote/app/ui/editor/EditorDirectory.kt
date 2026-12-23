package com.mynote.app.ui.editor
import com.mynote.app.data.effectiveFingerMode

import androidx.compose.foundation.combinedClickable
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import com.mynote.app.data.AppThemePreset
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.*
import androidx.compose.foundation.background
import androidx.compose.ui.unit.dp
import com.mynote.app.ui.PanelAction
import com.mynote.app.ui.editorCues
import com.mynote.app.ui.workspaceEntrance
import com.mynote.app.ui.filterActions
import kotlin.math.roundToInt

internal data class FeatureGuide(val description: String, val aliases: String = "")

internal val featureGuides = mapOf(
  "ノート内検索・置換" to FeatureGuide("このノートの文字を探して置き換える", "検索 置換 find"),
  "集中モード" to FeatureGuide("ツールを隠してページを広く使う", "全画面"),
  "タイトル・タグ" to FeatureGuide("ノートの名前と分類を変更"),
  "ペン・指・ページ表示" to FeatureGuide("消しゴムの種類、指の動作、ページの並べ方", "部分消し 蛍光ペン スライス 見開き 横スクロール 縦スクロール 1ページずつ 単ページ ページ送り"),
  "ツールバー・操作設定" to FeatureGuide("縦向きと横向きの位置、外観、片手操作"),
  "用紙・質感" to FeatureGuide("このページや標準の罫線と紙の質感を選ぶ", "方眼 白紙"),
  "スタンプ・貼り付け" to FeatureGuide("登録した図形やコピー履歴を再利用"),
  "利き手・画面表示" to FeatureGuide("左利き、ページ送り、ズームボタンを調整","左手 右手 右利き"),
  "感度・温色・音量" to FeatureGuide("塗りつぶし消去や画面の色、環境音を調整"),
  "ペンのボタン割り当て" to FeatureGuide("ペンのボタンや2回タップの動作を選ぶ"),
  "注釈一覧" to FeatureGuide("書き込みを絞り込んで該当ページへ移動", "ハイライト コメント"),
  "2ノート分割表示" to FeatureGuide("もう一冊を選んで並べて見る", "二画面 分割"),
  "クイックアクセス" to FeatureGuide("しおり、未完了の項目、画像、録音を探す", "todo 写真 ブックマーク"),
  "拡大鏡" to FeatureGuide("細かい文字を拡大して書く", "ズーム"),
  "90°回転" to FeatureGuide("今のページの向きを変える", "向き"),
  "画像・SVG挿入" to FeatureGuide("端末から写真やイラストを追加", "jpg png"),
  "書類スキャン" to FeatureGuide("カメラで紙の資料を取り込む", "撮影"),
  "整列・均等配置" to FeatureGuide("複数の図形や画像の端や間隔をそろえる", "中央揃え"),
  "定規を表示" to FeatureGuide("直線を引くためのガイドを切り替える", "ものさし"),
  "多角形を挿入" to FeatureGuide("ページに三角形を追加", "図形"),
  "PDFページ抽出" to FeatureGuide("ページ番号を指定して別のPDFに保存", "切り出し"),
  "電卓" to FeatureGuide("ノートを見ながら計算する", "計算機"),
  "Google検索・ミニブラウザ" to FeatureGuide("Webを調べてリンクや画面を貼り付ける", "ウェブ インターネット"),
  "音声を取り込む" to FeatureGuide("端末にある音声ファイルを追加", "音楽"),
  "テープ一括開閉" to FeatureGuide("暗記テープの答えをまとめて隠す・見せる", "マスク"),
  "表紙を編集" to FeatureGuide("ノートの表紙を変更"),
  "タイムラプス" to FeatureGuide("書いた過程を動画にする", "動画 mp4"),
  "外部発表ミラー" to FeatureGuide("外部画面への発表表示を切り替える", "プレゼン 投影"),
  "Gemini AIスタジオ" to FeatureGuide("このページの図解・用紙づくり・クイズ作成"),
  "AIサイドパネル" to FeatureGuide("ノートの横でAIに相談。最小化したら上部の再開から戻れます", "チャット"),
  "関数グラフ" to FeatureGuide("式と範囲を指定してグラフを描く", "数学"),
  "PDFフォーム・署名" to FeatureGuide("入力欄やサインを追加", "記入"),
  "バージョン履歴" to FeatureGuide("今の状態を保存し、以前の版から復元", "スナップショット バックアップ"),
  "全ノート検索・LaTeX" to FeatureGuide("ノートを横断して探す・数式を作る", "横断検索"),
  "内部リンク" to FeatureGuide("別のページへ移動するリンクを挿入", "ジャンプ"),
  "動画講義学習" to FeatureGuide("講義の映像を見ながら学ぶ", "ビデオ"),
  "筆順インク再生" to FeatureGuide("書いた順に手書きを再生・停止", "リプレイ"),
  "カレンダー連携" to FeatureGuide("予定とノートを結び付ける", "日程"),
  "AIスタジオ・プロ書出し" to FeatureGuide("作図・清書を開く。ファイル保存は「プロ書出し」からも選べます", "エクスポート"),
  "カスタムブラシ" to FeatureGuide("自分用のペンの描き味を調整"),
  "CAD実寸縮尺" to FeatureGuide("既知の長さをもとに図面の縮尺を設定", "計測"),
  "STEM数式・化学・単位" to FeatureGuide("数式を解く・化学や単位の計算をする", "換算"),
  "図解清書・PPTX図形" to FeatureGuide("図形を整える・PowerPointに書き出す", "スライド"),
  "A4タイルPDF・Anki(.apkg)" to FeatureGuide("分割印刷用のPDFや暗記カードを作る", "単語帳"),
  "共同編集・ミラー・PC連携" to FeatureGuide("他の端末との共有や画面表示を設定", "パソコン"),
  "Wikipedia事典" to FeatureGuide("用語を調べて記事の概要を読む", "百科 ウィキペディア 辞書"),
  "E-Ink高コントラスト" to FeatureGuide("電子ペーパー向けに表示を切り替える", "eink"),
  "挿入・余白・表" to FeatureGuide("ページに余白や表などを追加", "挿入"),
  "元に戻す" to FeatureGuide("直前の編集を取り消す", "undo"),
  "やり直し" to FeatureGuide("取り消した編集をもう一度適用", "redo"),
  "レイヤー" to FeatureGuide("表示・ロック・不透明度を調整", "層"),
  "ページ一覧・目次・しおり" to FeatureGuide("ページを探す・並べ替える", "ブックマーク"),
  "閲覧モード" to FeatureGuide("誤って書き込まずに読む", "読み取り"),
  "ジャンプ元へ戻る" to FeatureGuide("移動する前のページに戻る"),
  "ジャンプ先へ進む" to FeatureGuide("戻る前に見ていたページへ移動"),
  "スマート反転" to FeatureGuide("明暗を反転して読む", "ダーク"),
  "PDF編集" to FeatureGuide("PDFページで原稿の文字を修正・追記・署名","PDF修正 PDF文字 書き足す"),
  "用紙と背景の編集" to FeatureGuide("用紙のデザインや背景色を調整","横罫 方眼 無地 罫線 次から 用紙の変更"),
  "背景画像を追加" to FeatureGuide("写真やイラストをページの背景にする"),
  "書き出し" to FeatureGuide("保存や共有に使うファイル形式を選ぶ", "pdf エクスポート"),
  "録音を開始" to FeatureGuide("マイクで授業や会議の音声を記録・停止", "ボイスレコーダー"),
  "音声同期・AIページ分析" to FeatureGuide("録音をページと一緒に振り返る", "再生"),
  "集中タイマー・環境音" to FeatureGuide("作業と休憩の時間を区切る", "ポモドーロ"),
  "マインドマップ" to FeatureGuide("考えを枝分かれさせて整理する", "思考 地図"),
  "暗記メモ" to FeatureGuide("下書きを貼り付け、暗記テープで復習する", "付箋"),
  "リアルタイム文字起こし・AI要約" to FeatureGuide("話した内容を文字で確認する", "字幕"),
  "目に優しい温色フィルタ" to FeatureGuide("画面を暖かい色に切り替える", "アイケア"),
  "行を追う読書定規" to FeatureGuide("読みたい行にガイドを表示", "リーディング"),
  "分度器" to FeatureGuide("角度を確認する道具を表示", "角度"),
  "コンパス" to FeatureGuide("円を描く道具を表示", "作図"),
)

// Keep the IDs when labels change. Old versions stored Japanese labels directly.
internal val featureIds = mapOf(
  "ノート内検索・置換" to "menu.001",
  "集中モード" to "menu.002",
  "タイトル・タグ" to "menu.003",
  "ペン・指・ページ表示" to "menu.004",
  "ツールバー・操作設定" to "menu.005",
  "用紙・質感" to "menu.006",
  "スタンプ・貼り付け" to "menu.007",
  "利き手・画面表示" to "menu.008",
  "感度・温色・音量" to "menu.009",
  "ペンのボタン割り当て" to "menu.010",
  "注釈一覧" to "menu.011",
  "2ノート分割表示" to "menu.012",
  "クイックアクセス" to "menu.013",
  "拡大鏡" to "menu.014",
  "90°回転" to "menu.015",
  "画像・SVG挿入" to "menu.016",
  "書類スキャン" to "menu.017",
  "整列・均等配置" to "menu.018",
  "定規を表示" to "menu.019",
  "多角形を挿入" to "menu.020",
  "PDFページ抽出" to "menu.021",
  "電卓" to "menu.022",
  "Google検索・ミニブラウザ" to "menu.023",
  "音声を取り込む" to "menu.024",
  "テープ一括開閉" to "menu.025",
  "表紙を編集" to "menu.026",
  "タイムラプス" to "menu.027",
  "外部発表ミラー" to "menu.028",
  "Gemini AIスタジオ" to "menu.029",
  "AIサイドパネル" to "menu.030",
  "関数グラフ" to "menu.031",
  "PDFフォーム・署名" to "menu.032",
  "バージョン履歴" to "menu.033",
  "全ノート検索・LaTeX" to "menu.034",
  "内部リンク" to "menu.035",
  "動画講義学習" to "menu.036",
  "筆順インク再生" to "menu.037",
  "カレンダー連携" to "menu.038",
  "AIスタジオ・プロ書出し" to "menu.039",
  "カスタムブラシ" to "menu.040",
  "CAD実寸縮尺" to "menu.041",
  "STEM数式・化学・単位" to "menu.042",
  "図解清書・PPTX図形" to "menu.043",
  "A4タイルPDF・Anki(.apkg)" to "menu.044",
  "共同編集・ミラー・PC連携" to "menu.045",
  "Wikipedia事典" to "menu.046",
  "E-Ink高コントラスト" to "menu.047",
  "挿入・余白・表" to "menu.048",
  "元に戻す" to "menu.049",
  "やり直し" to "menu.050",
  "レイヤー" to "menu.051",
  "ページ一覧・目次・しおり" to "menu.052",
  "閲覧モード" to "menu.053",
  "ジャンプ元へ戻る" to "menu.054",
  "ジャンプ先へ進む" to "menu.055",
  "スマート反転" to "menu.056",
  "PDF編集" to "menu.057",
  "用紙と背景の編集" to "menu.058",
  "背景画像を追加" to "menu.059",
  "書き出し" to "menu.060",
  "録音を開始" to "menu.061",
  "音声同期・AIページ分析" to "menu.062",
  "集中タイマー・環境音" to "menu.063",
  "マインドマップ" to "menu.064",
  "暗記メモ" to "menu.065",
  "リアルタイム文字起こし・AI要約" to "menu.066",
  "目に優しい温色フィルタ" to "menu.067",
  "行を追う読書定規" to "menu.068",
  "分度器" to "menu.069",
  "コンパス" to "menu.070",
)
private val allIds = mapOf(
  "精密作図・角度・半径・頂点" to "draw.precision",
  "Anki 暗記カード" to "study.anki",
  "A4分割印刷" to "study.tile",
  "プロ書出し" to "tool72.1",
  "ページ表示" to "tool72.2",
  "消しゴム" to "tool72.3",

  "ペンの色・太さ" to "extra.1",
  "教材＋メモ" to "extra.2",
  "左へ90°回転" to "extra.3",
  "反転プレビュー・文字と写真" to "extra.5",
  "閲覧だけ90°回転" to "extra.6",
  "作業セットをホームに固定" to "extra.7",
  "分割を入れ替える" to "extra.8",
  "このページを表紙にする" to "extra.9",
  "移動履歴とリンク" to "navigation.links",
  "ページ送りを連動" to "panes.link",
  "余白をまとめて変更" to "page.margin.batch",
  "表紙を比較して選択" to "cover.compare",
  "取り込み元の資料を開く" to "source.open",
) + featureIds
private val labelsById=allIds.entries.associate { it.value to it.key }
internal fun storeFeature(key:String)=allIds[key] ?: key
internal fun readFeature(id:String)=(labelsById[id] ?: id).let { if(it=="A4タイルPDF・Anki(.apkg)") "A4分割印刷" else it }

internal fun featureKey(label: String): String = when (label) {
  "連動送りを解除" -> "ページ送りを連動"
  "定規を隠す" -> "定規を表示"
  "発表ミラー終了" -> "外部発表ミラー"
  "インク再生停止" -> "筆順インク再生"
  "E-Inkモード解除" -> "E-Ink高コントラスト"
  "録音を停止" -> "録音を開始"
  "スマート反転を解除" -> "スマート反転"
  "AI作図スタジオ" -> "AIスタジオ・プロ書出し"
  "A4タイルPDF・Anki(.apkg)" -> "A4分割印刷"
  else -> label.substringBefore("（")
}

private fun EditorUiState.enabledFeature(key: String): Boolean? = when (key) {
  "注釈一覧" -> showAnnotationsSidebar
  "AIサイドパネル" -> showAiWorkspacePanel
  "クイックアクセス" -> showQuickAccessDrawer
  "マインドマップ" -> showMindMapPanel
  "閲覧モード" -> isReadingMode
  "集中モード" -> isFocusMode
  "拡大鏡" -> isZoomBoxVisible
  "コンパス" -> isCompassVisible
  "分度器" -> isProtractorVisible
  "電卓" -> showCalculatorOverlay
  "行を追う読書定規" -> settings.readingRulerEnabled
  "目に優しい温色フィルタ" -> settings.eyeCareFilterEnabled
  "暗記メモ" -> showPopupMiniNote
  "集中タイマー・環境音" -> pomodoro.isVisible
  "リアルタイム文字起こし・AI要約" -> showLiveCaptionPanel
  else -> null
}

private fun EditorUiState.actionHint(key: String): String? = when (key) {
  "元に戻す" -> if (!canUndo) "取り消せる操作はありません" else "直前の操作を取り消す"
  "やり直し" -> if (!canRedo) "取り消しのあとに使えます" else "取り消した操作をやり直す"
  "整列・均等配置" -> "図形や画像をなげなわで2つ以上選択してください。均等配置には3つ必要です"
  "90°回転" -> "${currentPageIndex + 1}ページ目　現在 ${currentPage?.rotationDegrees ?: 0}°　↻ 右回転。戻すには「左へ90°回転」"
  "表紙を編集" -> if (pages.any { it.isCoverPage }) "先頭の表紙を開いて編集" else "ノートの先頭に表紙を追加"
  "タイトル・タグ" -> meta?.let { "${it.title}　タグ${it.tags.size}件" }
  "ペン・指・ページ表示" -> "消しゴムは${eraserMode.displayName}、指は${settings.effectiveFingerMode.displayName}"
  "ツールバー・操作設定" -> "${settings.toolbarSkin.displayName}　位置と片手操作を設定"
  "レイヤー" -> activeLayer?.let { "編集中　${it.name}　表示・ロック・不透明度を調整" }
  "ページ一覧・目次・しおり" -> "全${pages.size}ページの${currentPageIndex + 1}ページ目　移動と並べ替え"
  "ジャンプ元へ戻る" -> jumpBackStack.lastOrNull()?.let { "${it.pageIndex + 1}ページへ戻る" } ?: "まだ移動履歴がありません"
  "ジャンプ先へ進む" -> jumpForwardStack.lastOrNull()?.let { "${it.pageIndex + 1}ページへ進む" } ?: "戻ったあとに使えます"
  "PDFページ抽出" -> currentPage?.pdfPageIndex?.let { "元PDFの${it + 1}ページ目です。範囲を指定して保存" } ?: "PDFのページで開くと元の資料を切り出せます"
  "テープ一括開閉" -> when {
    pageObjects.tapes.isEmpty() -> if(pages.size>1) "別のページのテープもまとめて変更できます" else "このページには暗記テープがありません"
    pageObjects.tapes.any { !it.isRevealed } -> "対象を選んで開閉（このページ ${pageObjects.tapes.size}件）"
    else -> "対象を選んで開閉（このページ ${pageObjects.tapes.size}件）"
  }
  "図解清書・PPTX図形" -> "図形${pageObjects.shapes.size}件 · 例　□ → ◇　PowerPointで図形を編集"
  "筆順インク再生" -> if (inkReplayActive) "再生を停止" else if (layerStrokes.values.all { it.isEmpty() }) "手書きのあるページで使えます" else "${currentPageIndex + 1}ページ目の全レイヤー · 約5秒"
  "タイムラプス" -> if (!inkReplayActive && layerStrokes.values.all { it.isEmpty() }) "手書きのあるページで使えます" else null
  "閲覧モード" -> "${pageLayoutMode.displayName}　右上のペンで書き込みに戻る"
  "スマート反転" -> "原稿の明暗を切り替えます。アプリのテーマはそのままです"
  "E-Ink高コントラスト" -> "白黒で表示し、アニメーションを抑えます"
  "目に優しい温色フィルタ" -> "強さ ${(settings.eyeCareStrength * 100).roundToInt()}%　タップで${if (settings.eyeCareFilterEnabled) "解除" else "適用"}"
  "背景画像を追加" -> "固定して下敷きにします。動かす写真は「画像・SVG挿入」から"
  "音声を取り込む" -> "音声ファイルを${currentPageIndex + 1}ページに追加"
  "外部発表ミラー" -> "接続した画面にこのページを表示。もう一度押すと停止"
  "録音を開始" -> if (audioState.isRecording) "録音中　タップで停止" else null
  else -> null
}

internal fun PanelAction.withGuide(): PanelAction {
  val key = featureKey(label)
  val guide = featureGuides[key] ?: FeatureGuide(key)
  return copy(keywords = "$keywords $key ${guide.description} ${guide.aliases} ${editorCues[key]?.terms.orEmpty()}")
}

internal fun directoryGroup(action: PanelAction): String = when (featureKey(action.label)) {
  "ペン・指・ページ表示", "ペンの色・太さ", "ペンのボタン割り当て", "消しゴム" -> "書く"
  "用紙・質感", "ページ一覧・目次・しおり", "90°回転", "ページ表示" -> "ページ"
  "タイトル・タグ", "スタンプ・貼り付け" -> "編集"
  "ツールバー・操作設定", "利き手・画面表示" -> "表示"
  else -> when (action.group) {
    "ノート・用紙" -> "ページ"
    "編集・挿入" -> "編集"
    "学習・録音" -> "学習"
    "表示・移動" -> "表示"
    "共有・連携" -> "保存・共有"
    "設定" -> "詳細設定"
    else -> action.group
  }
}

internal data class DirectoryStyle(val icon: ImageVector, val tint: Color)

// Keep the category order and its visual cues in one place, including mixed search results.
internal val directoryStyles = linkedMapOf(
  "書く" to DirectoryStyle(Icons.Default.Draw, Color(0xFF238D80)),
  "ページ" to DirectoryStyle(Icons.Default.Description, Color(0xFF4485CE)),
  "編集" to DirectoryStyle(Icons.Default.Edit, Color(0xFFCE6682)),
  "学習" to DirectoryStyle(Icons.Default.School, Color(0xFFD58D26)),
  "表示" to DirectoryStyle(Icons.Default.Visibility, Color(0xFF8271CA)),
  "保存・共有" to DirectoryStyle(Icons.Default.CloudUpload, Color(0xFF639646)),
  "詳細設定" to DirectoryStyle(Icons.Default.Tune, Color(0xFF73849A)),
  "AI" to DirectoryStyle(Icons.Default.AutoAwesome, Color(0xFFB064B3)),
)

internal data class DirectoryColors(val background: Color, val symbol: Color)

internal fun ColorScheme.directoryColors(group: String, monochrome: Boolean): DirectoryColors {
  val tone = directoryStyles[group]?.tint
  if (monochrome || tone == null) return DirectoryColors(surface, onSurface)
  val dark = surface.luminance() < .5f
  return DirectoryColors(
    background = lerp(surface, tone, if (dark) .17f else .105f),
    symbol = lerp(tone, onSurface, if (dark) .52f else .43f),
  )
}

@Composable
internal fun EditorDirectory(
  source: List<PanelAction>, state: EditorUiState,
  group: String, setGroup: (String) -> Unit, query: String, setQuery: (String) -> Unit,
  scroll: LazyListState, dismiss: () -> Unit, onWarmth: ((Float) -> Unit)? = null, onGuide: (Boolean) -> Unit = {},
) {
  val actions = source.distinctBy { featureKey(it.label) }.map { it.copy(group = directoryGroup(it), keywords = it.group + " " + it.keywords) }
  val context = LocalContext.current
  val prefs = remember(context) { context.getSharedPreferences("editor_workspace", 0) }
  var legacy by remember { mutableStateOf(prefs.getStringSet("pins", null)?.map(::readFeature)?.toSet()) }
  var added by remember { mutableStateOf(prefs.getStringSet("added", null)?.map(::readFeature)?.toSet().orEmpty()) }
  var removed by remember { mutableStateOf(prefs.getStringSet("removed", null)?.map(::readFeature)?.toSet().orEmpty()) }
  fun pinnedAction(action: PanelAction): Boolean {
    val key = featureKey(action.label)
    return key in added || (key !in removed && (legacy?.contains(key) ?: action.featured))
  }
  val focus = LocalFocusManager.current
  val order = directoryStyles.keys.toList()
  val mono = state.settings.einkModeEnabled || state.settings.themePreset == AppThemePreset.EINK_HIGH_CONTRAST ||
    state.settings.themePreset == AppThemePreset.MONOCHROME
  val scheme = MaterialTheme.colorScheme
  val row = Modifier.padding(horizontal = 12.dp, vertical = 3.dp).clip(RoundedCornerShape(14.dp))
  @Composable fun symbol(name: String) {
    val style = directoryStyles[name] ?: return
    Icon(style.icon, null, Modifier.size(20.dp), tint = scheme.directoryColors(name, mono).symbol)
  }
  val groups = actions.groupBy { it.group }.toSortedMap(compareBy<String> { order.indexOf(it) }.thenBy { it })
  val recentKeys = remember { prefs.getString("recent", "").orEmpty().split("\n").map(::readFeature).filter { it.isNotBlank() } }
  val recent = recentKeys.mapNotNull { id -> actions.firstOrNull { featureKey(it.label) == id } }.filterNot(::pinnedAction).take(4)
  var sortKeys by remember { mutableStateOf(prefs.getString("pin_order", "").orEmpty().split("\n").map(::readFeature)) }
  var arranging by remember { mutableStateOf(false) }
  var lastRemoved by remember { mutableStateOf<String?>(null) }
  fun pin(key: String, checked: Boolean) {
    if (checked && key != lastRemoved) {
      sortKeys = listOf(key) + sortKeys.filter { it.isNotBlank() && it != key }
      prefs.edit().putString("pin_order", sortKeys.joinToString("\n",transform=::storeFeature)).apply()
    }
    added = if (checked) added + key else added - key
    removed = if (checked) removed - key else removed + key
    lastRemoved = if (checked) null else key
    prefs.edit().putStringSet("added", added.map(::storeFeature).toSet()).putStringSet("removed", removed.map(::storeFeature).toSet()).apply()
  }
  val alignable by remember(state.pageObjects,state.selectedObjectIds) { lazy {
    com.mynote.app.data.ObjectLayoutHelper.collectBounds(state.pageObjects,targetIds=state.selectedObjectIds).size >= 2
  } }
  val mirror = actions.firstOrNull { featureKey(it.label) == "外部発表ミラー" }
  val displayManager = remember(context) {
    context.getSystemService(android.content.Context.DISPLAY_SERVICE) as? android.hardware.display.DisplayManager
  }
  var monitorReady by remember(context) { mutableStateOf(runCatching { findExternalPresentationDisplay(context) != null }.getOrDefault(false)) }
  androidx.compose.runtime.DisposableEffect(displayManager, mirror?.label) {
    val listener = object : android.hardware.display.DisplayManager.DisplayListener {
      fun refresh() { monitorReady = runCatching { findExternalPresentationDisplay(context) != null }.getOrDefault(false) }
      override fun onDisplayAdded(displayId: Int) = refresh()
      override fun onDisplayChanged(displayId: Int) = refresh()
      override fun onDisplayRemoved(displayId: Int) = refresh()
    }
    if (mirror != null) displayManager?.registerDisplayListener(listener,android.os.Handler(android.os.Looper.getMainLooper()))
    onDispose { if (mirror != null) displayManager?.unregisterDisplayListener(listener) }
  }
  val microphone = androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.RECORD_AUDIO) ==
    android.content.pm.PackageManager.PERMISSION_GRANTED
  fun hint(key: String) = when {
    key == "外部発表ミラー" && mirror?.label == "発表ミラー終了" -> "発表を停止して端末だけに表示"
    key == "外部発表ミラー" && !monitorReady -> "外部モニターを接続すると、ここから発表できます"
    key == "録音を開始" && !microphone && !state.audioState.isRecording -> "タップしてマイクの使用を許可してから録音"
    else -> state.actionHint(key)
  }
  fun unavailable(key:String) = state.pageActionUnavailable(storeFeature(key),monitorReady,mirror?.label=="発表ミラー終了") { alignable }
  val instant = setOf("左へ90°回転","90°回転","元に戻す","やり直し","録音を開始","テープ一括開閉","ジャンプ元へ戻る","ジャンプ先へ進む","筆順インク再生","集中モード","閲覧モード")
  fun verb(action: PanelAction) = when (featureKey(action.label)) {
    "録音を開始" -> if (state.audioState.isRecording) "録音を停止" else "録音を開始"
    "テープ一括開閉", "ジャンプ元へ戻る", "ジャンプ先へ進む" -> state.actionHint(featureKey(action.label)) ?: action.label
    "ペン・指・ページ表示" -> "ペンと指"
    else -> action.label
  }
  fun use(action: PanelAction) {
    focus.clearFocus()
    val key = featureKey(action.label)
    val keys = prefs.getString("recent", "").orEmpty().split("\n").map(::readFeature).filter { it.isNotBlank() }
    prefs.edit().putString("recent", (listOf(key) + keys).distinct().take(48).joinToString("\n",transform=::storeFeature)).apply()
    action.run()
  }
  val searching = query.isNotBlank()
  val home = !searching && group.isEmpty()
  val visible = when {
    searching -> filterActions(actions.map { a-> val guided=a.withGuide();guided.copy(keywords=guided.keywords+" "+hint(featureKey(a.label)).orEmpty()) }, query).sortedBy { if (it.label.contains(query.trim())) 0 else if (it.label == "ペン・指・ページ表示") 2 else 1 }
    home -> actions.filter(::pinnedAction).sortedBy { sortKeys.indexOf(featureKey(it.label)).let { i -> if (i < 0) Int.MAX_VALUE else i } }
    group == "お気に入り" -> actions.filter(::pinnedAction).sortedBy { sortKeys.indexOf(featureKey(it.label)).let { i -> if (i < 0) Int.MAX_VALUE else i } }
    group == "最近使った機能" -> recent
    group == "すべて" -> groups.values.flatten()
    else -> groups[group].orEmpty()
  }
  var moving by remember { mutableStateOf<String?>(null) }
  fun search(value: String) {
    scroll.requestScrollToItem(0)
    setQuery(value)
  }
  fun navigate(name: String) {
    focus.clearFocus()
    scroll.requestScrollToItem(0)
    setGroup(name)
  }
  Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
    if (!home) IconButton(onClick = { if (searching) search("") else navigate("") }) {
      Icon(Icons.AutoMirrored.Filled.ArrowBack, "戻る")
    }
    Text(if (searching) "検索結果（${visible.size}）" else if (group == "お気に入り") "固定" else group.ifEmpty { "機能と設定" },
      Modifier.weight(1f).padding(start = 8.dp), style = MaterialTheme.typography.titleLarge)
    IconButton(onClick = dismiss) { Icon(Icons.Default.Close, "閉じる") }
  }
  OutlinedTextField(query, { search(it) }, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
    singleLine = true, label = { Text("全機能を検索") }, placeholder = { Text("例　消しゴム、録音、PDF") },
    leadingIcon = { Icon(Icons.Default.Search, null) },
    trailingIcon = {
      if (query.isNotEmpty()) IconButton(onClick = { search("") }) { Icon(Icons.Default.Clear, "検索をクリア") }
    },
    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Search),
    keyboardActions = androidx.compose.foundation.text.KeyboardActions(onSearch = { focus.clearFocus() }))
  lastRemoved?.let { name ->
    Surface(color = scheme.secondaryContainer) {
      TextButton({ pin(name, true) }, Modifier.fillMaxWidth()) { Text("「$name」の固定を元に戻す") }
    }
  }
  LazyColumn(state = scroll, modifier = Modifier.fillMaxWidth().imePadding().workspaceEntrance(group, state.settings.einkModeEnabled), contentPadding = PaddingValues(vertical = 8.dp)) {
    if (home) item {
      Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        FilterChip(state.settings.guideMode, { onGuide(!state.settings.guideMode) }, label = { Text("説明を表示") },
          leadingIcon = if (state.settings.guideMode) ({ Icon(Icons.Default.Check, null) }) else null)
        Spacer(Modifier.weight(1f))
        TextButton({ arranging = !arranging; moving = null }) { Text(if (arranging) "完了" else "固定を編集") }
        if (!arranging) TextButton({ navigate("すべて") }) { Text("全${actions.size}件") }
      }
    }
    if (home && arranging) item {
      var reset by remember { mutableStateOf(false) }
      TextButton({ reset = true }, Modifier.padding(horizontal = 12.dp)) { Text("固定を初期設定に戻す") }
      if (reset) AlertDialog(onDismissRequest = { reset = false }, title = { Text("機能の固定を初期設定に戻しますか？") },
        confirmButton = { TextButton({
          sortKeys = emptyList(); lastRemoved = null
          prefs.edit().remove("pin_order").remove("pins").remove("added").remove("removed").apply()
          added = emptySet(); removed = emptySet(); legacy = null; reset = false
        }) { Text("戻す") } }, dismissButton = { TextButton({ reset = false }) { Text("キャンセル") } })
    }
    if (visible.isEmpty()) item {
      val emptyPins = home || (!searching && group == "お気に入り")
      Text(if (emptyPins) "機能の ☆ を押して固定できます" else "該当する機能がありません。短い言葉で検索してください。", Modifier.padding(16.dp))
      if (!home) TextButton(onClick = { search(""); navigate("すべて") }) { Text("すべての機能を見る") }
    }
    if (home && visible.isNotEmpty()) item {
      Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("固定",Modifier.weight(1f),style = MaterialTheme.typography.titleSmall)
        if (!arranging && visible.size > 4) TextButton({ navigate("お気に入り") }) { Text("すべて見る（${visible.size}）") }
      }
    }
    items(if (home && !arranging) visible.take(4) else visible, key = { featureKey(it.label) }) { action ->
      val key = featureKey(action.label)
      if (group == "すべて" && !searching && groups[action.group]?.firstOrNull() == action)
        Text(action.group, Modifier.padding(horizontal = 16.dp, vertical = 8.dp), style = MaterialTheme.typography.titleSmall)
      val pinned = pinnedAction(action)
      val status = state.enabledFeature(key)
      ListItem(
        modifier = row.testTag("feature."+storeFeature(key)).combinedClickable(enabled = (home && arranging) || !unavailable(key),
          onLongClickLabel=if(key=="ジャンプ元へ戻る" || key=="ジャンプ先へ進む")"移動履歴を表示" else null,
          onLongClick=if(key=="ジャンプ元へ戻る" || key=="ジャンプ先へ進む") ({actions.firstOrNull{it.label=="移動履歴とリンク"}?.let{use(it)}}) else null,
          onClick={if (home && arranging) moving = if (moving == key) null else key else use(action)}),
        colors = ListItemDefaults.colors(containerColor = if (moving == key && arranging || searching && key==featureKey(visible.first().label)) scheme.secondaryContainer else scheme.surface),
        leadingContent = {
          Box(Modifier.background(scheme.directoryColors(action.group, mono).background, RoundedCornerShape(10.dp)).padding(8.dp)) {
          val cue = editorCues[key]
          if (cue == null) symbol(action.group) else Icon(cue.icon(), null, Modifier.size(22.dp),
            tint = scheme.directoryColors(action.group, mono).symbol)
          }
        },
        headlineContent = { Text(if (key == "録音を開始") verb(action) else if (key == "ペン・指・ページ表示") "ペンと指" else action.label, color = if (unavailable(key)) scheme.onSurfaceVariant else scheme.onSurface) },
        supportingContent = if (unavailable(key) || state.settings.guideMode || key in setOf("E-Ink高コントラスト", "筆順インク再生", "90°回転",
          "録音を開始", "テープ一括開閉", "ジャンプ元へ戻る", "ジャンプ先へ進む", "目に優しい温色フィルタ", "外部発表ミラー", "音声を取り込む")) {
          { Text(hint(key) ?: featureGuides[key]?.description ?: action.group) }
        } else null,
        overlineContent = if (status != null || searching) {
          { Text(action.group + when (status) { true -> "　オン"; false -> "　オフ"; null -> "" }, color = scheme.directoryColors(action.group, mono).symbol) }
        } else null,
        trailingContent = {
          Row(verticalAlignment = Alignment.CenterVertically) {
            if (home && arranging) {
              val index = visible.indexOf(action)
              fun move(to: Int) {
                val orderKeys = visible.map { featureKey(it.label) }.toMutableList()
                orderKeys.add(to, orderKeys.removeAt(index))
                sortKeys = orderKeys
                prefs.edit().putString("pin_order", orderKeys.joinToString("\n",transform=::storeFeature)).apply()
              }
              if (moving != key) IconButton({ moving = key }) { Icon(Icons.Default.SwapVert,"順序を変更") }
              else Column {
              IconButton(enabled = index > 0, onClick = { move(index - 1) }) { Icon(Icons.Default.KeyboardArrowUp, "上へ") }
              IconButton(enabled = index < visible.lastIndex, onClick = { move(index + 1) }) { Icon(Icons.Default.KeyboardArrowDown, "下へ") }
              }
            } else if (status == null && !unavailable(key)) {
              if (key in instant) Text("実行", style = MaterialTheme.typography.labelSmall)
              else Icon(Icons.Default.KeyboardArrowRight, "次の画面を開く")
            }
          IconToggleButton(checked = pinned, onCheckedChange = { pin(key, it) }) {
            Icon(if (pinned) Icons.Default.Star else Icons.Default.StarBorder,
              action.label + if (pinned) "の固定を解除" else "を固定")
          }
          }
        })
      if (key == "目に優しい温色フィルタ" && !arranging && onWarmth != null) {
        Column(Modifier.padding(horizontal = 20.dp)) {
          SettingLevel("強さ", state.settings.eyeCareStrength,.05f..0.55f, com.mynote.app.data.AppSettings().eyeCareStrength,onWarmth)
        }
      }
    }
    if (home && !arranging) {
      if (recent.isNotEmpty()) {
        item { Text("最近使った機能", Modifier.padding(16.dp), style = MaterialTheme.typography.titleSmall) }
        item { LazyRow(contentPadding = PaddingValues(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          items(recent) { action ->
            val key = featureKey(action.label)
            val reason = if (unavailable(key)) hint(key) ?: "今は使えません" else null
            AssistChip(enabled = reason == null, onClick = { use(action) }, label = {
              Text(verb(action) + (reason?.let { "　$it" } ?: if (key in instant) "　実行" else " ›"))
            })
          }
        } }
      }
      item { Text("分類から探す", Modifier.padding(16.dp), style = MaterialTheme.typography.titleSmall) }
      items(groups.keys.chunked(2)) { pair ->
        Row(Modifier.padding(horizontal = 12.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          pair.forEach { name ->
            val entries = groups.getValue(name)
            Surface(onClick = { navigate(name) }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(14.dp),
              color = scheme.directoryColors(name, mono).background) {
              Column(Modifier.padding(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                  symbol(name)
                  Text(name, Modifier.padding(start = 6.dp), style = MaterialTheme.typography.titleSmall)
                }
                if (state.settings.guideMode) Text(entries.filterNot(::pinnedAction).take(2).joinToString("・") { it.label }.ifBlank { "すべて固定済み" }, maxLines = 2,
                  overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
              }
            }
          }
          if (pair.size == 1) Spacer(Modifier.weight(1f))
        }
      }
    }
  }
}

@Composable
internal fun SettingSwitch(label: String, value: Boolean, change: () -> Unit) {
  Row(Modifier.testTag(settingId(label)).fillMaxWidth().heightIn(min = 48.dp).toggleable(value, role = Role.Switch) { change() }, verticalAlignment = Alignment.CenterVertically) {
    Text(label, Modifier.weight(1f))
    Switch(checked = value, onCheckedChange = null)
  }
}

@Composable
internal fun ResetSetting(label: String, changed: Boolean, reset: () -> Unit) {
  if (changed) TextButton(onClick = reset) { Text("$label を初期値に戻す") }
}

@Composable
internal fun DefaultSwitch(label: String, value: Boolean, initial: Boolean, change: () -> Unit) {
  Row(Modifier.testTag(settingId(label)),verticalAlignment = Alignment.CenterVertically) {
    Box(Modifier.weight(1f)) { SettingSwitch(label, value, change) }
    if (initial != value) IconButton(change) { Icon(Icons.Default.Restore, "$label を初期値に戻す") }
  }
}

@Composable
internal fun SettingLevel(label: String, value: Float, range: ClosedFloatingPointRange<Float>, initial: Float, save: (Float) -> Unit) {
  var draft by remember(value) { mutableFloatStateOf(value) }
  Row(verticalAlignment = Alignment.CenterVertically) {
    Text("$label　${(draft * 100).roundToInt()}%", Modifier.weight(1f))
    if (value != initial) IconButton({ save(initial) }) { Icon(Icons.Default.Restore, "$label を初期値に戻す") }
  }
  Slider(modifier=Modifier.testTag(settingId(label)),value = draft, onValueChange = { draft = it }, valueRange = range, onValueChangeFinished = { save(draft) })
}

internal fun com.mynote.app.data.AppSettings.showsOption(id:String):Boolean=when(id) {
  "setting.19" -> hideToolsWhileWriting && simpleToolbar
  "setting.20" -> hideToolsWhileWriting
  "setting.24" -> simpleToolbar
  "setting.28" -> oneHandedFloatingBar
  "setting.35","setting.44","setting.45" -> !simpleToolbar
  "settings.dimming" -> eveningEnabled
  else -> true
}

internal val settingIds=mapOf(
  "時間帯 減光 明るさ 夜間" to "settings.evening.anchor",
  "時間帯で温色・減光" to "settings.evening", "夜間の減光" to "settings.dimming",
  "1枚ずつ新しいページに追加" to "switch72.1",
  "こすって消す" to "switch72.2",
  "こすって消す感度" to "switch72.3",
  "このノート専用の色・太さにする" to "switch72.4",
  "ページ背景・PDF元データを含める" to "switch72.5",
  "印刷で答えを隠す" to "switch72.6",
  "強さ" to "switch72.7",
  "白・明色ペンを白紙印刷時に自動黒反転" to "switch72.8",
  "答えを隠す" to "switch72.9",
  "終了日時を直接入力" to "switch72.10",
  "罫線・方眼テンプレを含める" to "switch72.11",
  "背景を含める" to "switch72.12",
  "背景デコ・透かしを含める" to "switch72.13",
  "蛍光ペンを含める" to "switch72.14",
  "追加余白を除く" to "switch72.15",
  "通常PDFを見開きで書き出す" to "switch72.16",
  "音量" to "switch72.17",
  "タッチ パン 移動 なげなわ 無効 指で描く" to "setting.1",
  "消す対象 フィルタ" to "setting.2",
  "筆圧 ペンに戻る" to "setting.3",
  "筆圧で消す幅を変える" to "setting.4",
  "消したらペンに戻る" to "setting.5",
  "部分消し 線全体 スライス" to "setting.6",
  "消去幅 消し幅 消す幅 太さ" to "setting.7",
  "こすって 感度 往復" to "setting.8",
  "こすって消す（線を往復）" to "setting.9",
  "こすって消す感度（線を往復して塗りつぶす）" to "setting.10",
  "横向き 横送り スクロール 1ページ 単ページ レイアウト" to "setting.11",
  "見開き 綴じ 右開き 中央 表紙 A3" to "setting.12",
  "左右を一緒に拡大・移動" to "setting.13",
  "中央の余白をなくして両ページに書く" to "setting.14",
  "表紙を1枚で表示" to "setting.15",
  "右開き" to "setting.16",
  "上下2本にまとめる" to "setting.17",
  "書き始めたら道具を隠す" to "setting.18",
  "筆記中もお気に入りペンを残す" to "setting.19",
  "隠す 時間 自動" to "setting.20",
  "ガイド 初心者 上級者" to "setting.21",
  "機能一覧に使い方の説明を表示" to "setting.22",
  "スキン 外観" to "setting.23",
  "横向き 縦向き 位置" to "setting.24",
  "片手 ミニバー ラベル" to "setting.25",
  "ツール名ラベルを表示" to "setting.26",
  "片手で使うミニバー" to "setting.27",
  "片手ミニバーを右側に配置" to "setting.28",
  "目に優しい 温色 アイケア フィルタ 強さ" to "setting.29",
  "目に優しい温色フィルタの強さ" to "setting.30",
  "左利き HUD 白紙 ページ番号 ダーク ズーム" to "setting.31",
  "左利き用にペン色・ズーム・片手バー・ページ送り・パネルを左右反転" to "setting.32",
  "ダークUIでも白紙キャンバスを維持" to "setting.33",
  "ページ番号を表示" to "setting.34",
  "ズームとロックのボタンを表示" to "setting.35",
  "画面端「前へ/次へ」ページ送りボタンを表示" to "setting.36",
  "温色フィルタを適用" to "setting.37",
  "環境音 音量 ボリューム" to "setting.38",
  "環境音の音量" to "setting.39",
  "第1ボタン" to "setting.40",
  "第2ボタン" to "setting.41",
  "ダブルタップ 2回タップ" to "setting.42",
  "横罫 方眼 無地" to "setting.43",
)
internal fun settingId(label:String)=when(label){
  "横向き 位置"->"setting.44"
  "縦向き 位置"->"setting.45"
  else->settingIds[label] ?: settingIds[label.substringBefore("（")] ?: "setting."+label
}

internal data class EditorSetting(val id:String,val title:String,val terms:String,val featured:Boolean)
internal val editorSettings=listOf(
  EditorSetting("menu.003","タイトル・タグ","ノート名 名前 変更",true),
  EditorSetting("menu.006","用紙・質感","テンプレート 背景 横罫 方眼 無地",false),
  EditorSetting("menu.007","スタンプ・貼り付け","図形 クリップボード 履歴",false),
  EditorSetting("tool72.3","消しゴム","部分消し 線全体 スライス 消去幅 消し幅 消す幅 太さ 感度 筆圧 対象 フィルタ こすって ペンに戻る",false),
  EditorSetting("tool72.2","ページ表示","横向き 横送り 見開き スクロール 1ページ 縦 横 単ページ レイアウト 右開き 表紙 見開き 中央 綴じ A3",false),
  EditorSetting("menu.004","ペン・指・ページ表示","ペンと指 タッチ パン 移動 なげなわ 無効 指で描く",false),
  EditorSetting("menu.005","ツールバー・操作設定","位置 横向き 縦向き 片手 ミニバー 向き ラベル 外観 スキン 筆記 隠す 時間 自動 ガイド 初心者 上級者",true),
  EditorSetting("menu.008","利き手・画面表示","左利き HUD 白紙 ページ番号 ダーク ズーム ページ送り 前へ 次へ 左手 右手",false),
  EditorSetting("menu.009","感度・温色・音量","夜間 減光 明るさ 時間帯 消しゴム 環境音 アイケア ボリューム 目に優しい 温色 フィルタ 強さ",false),
  EditorSetting("menu.010","ペンのボタン割り当て","スタイラス 第1ボタン 第2ボタン ダブルタップ ショートカット",false),
)

internal data class OptionHint(val section:String,val id:String,val terms:String,val reason:String)
internal val optionHints=listOf(
  OptionHint("menu.005","setting.19","お気に入り ペン 残す","上下2本と筆記中の自動非表示を両方オンにすると表示されます"),
  OptionHint("menu.005","setting.20","自動 時間 待ち時間","書き始めたら道具を隠すと時間を選べます"),
  OptionHint("menu.005","setting.44","横向き 横位置 縦向き 縦位置","上下2本をオフにすると位置を選べます"),
  OptionHint("menu.005","setting.28","片手 ミニバー 右側","片手で使うミニバーをオンにしてください"),
  OptionHint("menu.008","setting.35","ズーム ロック HUD","上下2本をオフにすると表示されます"),
  OptionHint("menu.009","settings.dimming","夜間 明るさ 減光","時間帯で温色・減光をオンにしてください")
)

internal fun EditorUiState.pageActionUnavailable(id:String,monitorReady:Boolean,mirrorActive:Boolean,alignable:()->Boolean):Boolean =
  when (readFeature(id)) {
    "外部発表ミラー" -> !mirrorActive && !monitorReady
    "元に戻す" -> !canUndo
    "やり直し" -> !canRedo
    "整列・均等配置" -> !alignable()
    "PDFページ抽出" -> currentPage?.pdfPageIndex == null
    "タイムラプス", "筆順インク再生" -> !inkReplayActive && layerStrokes.values.all { it.isEmpty() }
    "テープ一括開閉" -> pages.size==1 && pageObjects.tapes.isEmpty()
    "ジャンプ元へ戻る" -> jumpBackStack.isEmpty()
    "ジャンプ先へ進む" -> jumpForwardStack.isEmpty()
    else -> false
  }
