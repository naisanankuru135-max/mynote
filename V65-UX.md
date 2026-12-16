# MyNote 6.5.0 対応表

前版 v6.4.1 のレビュー順を維持。改善44項目と機能89件（編集69件・作成20件）を別に集計した。機能ごとに変更点または既存動作を生かした対応を記載。両表で同じ実装を参照する場合がある。133件の個別の端末試験を意味しない。

追加指定の作成ボタンは集計外。ホームとライブラリの右下に独立配置し、選択中やゴミ箱では隠す。スマートフォンの右下にあることと、タップしてノート作成へ進めることを [HomeDriveShelfTest](app/src/test/kotlin/com/mynote/app/HomeDriveShelfTest.kt) で検証。

## 改善項目 44件

| ID | 対象 | 変更・確認する動作 | 主な実装 |
|---|---|---|---|
| U01 | 保存に失敗しても「保存しました」 | 保存完了を確認後にクリア。失敗時は再試行と別の新規ノートへの保存、空の時は無効 | [ScreenOffMemoActivity](app/src/main/kotlin/com/mynote/app/ui/overlay/ScreenOffMemoActivity.kt) / [FloatingMiniMemoService](app/src/main/kotlin/com/mynote/app/ui/overlay/FloatingMiniMemoService.kt) |
| U02 | 保存中に書き足した線も消え得る | 保存時の線だけを除去。保存中の消去・終了・連打を抑制 | [FloatingMiniMemoService](app/src/main/kotlin/com/mynote/app/ui/overlay/FloatingMiniMemoService.kt) |
| U03 | 前回のメモに次のメモが重なる | 初回を除いて新規ページに保存。保存処理をノート更新と直列化 | [NotebookRepository](app/src/main/kotlin/com/mynote/app/data/NotebookRepository.kt) |
| U04 | 21枚目の削除で最古のページが復元一覧から消える | 直近20枚の使用数と押し出すページを確認し中止可能 | [PageOrganizer](app/src/main/kotlin/com/mynote/app/ui/editor/PageOrganizer.kt) |
| U05 | 復元したいページを見分けられない | 削除日時・元の番号と画像、元位置への復元、直後の取り消し | [PageOrganizer](app/src/main/kotlin/com/mynote/app/ui/editor/PageOrganizer.kt) / [EditorViewModel](app/src/main/kotlin/com/mynote/app/ui/editor/EditorViewModel.kt) |
| U06 | 一括操作に画面外の選択が含まれる | 表示外件数・対象名を提示し、表示分だけに絞れる確認 | [NotebookListScreen](app/src/main/kotlin/com/mynote/app/ui/home/NotebookListScreen.kt) |
| U07 | 保護されたノートの表示範囲を統一する | 保護された親階層も含めホーム・タグ・横断検索・復習の候補を制限。通常の階層からは開ける | [NotebookVisibility](app/src/main/kotlin/com/mynote/app/data/NotebookVisibility.kt) / [NotebookRepository](app/src/main/kotlin/com/mynote/app/data/NotebookRepository.kt) |
| U08 | 保存先選択から戻ると設定が変わる可能性 | PDFとPNGの出力設定を画面再生成後も復元 | [EditorScreen](app/src/main/kotlin/com/mynote/app/ui/editor/EditorScreen.kt) |
| U09 | 保存先を開けないときの案内が不揃い | 出力先を開けない場合に再選択ダイアログ | [EditorScreen](app/src/main/kotlin/com/mynote/app/ui/editor/EditorScreen.kt) |
| U10 | 横長の「続きから」で情報が左右に散る | 再開カードでタイトル・進捗・時刻・開く操作を近づける | [NotebookHome](app/src/main/kotlin/com/mynote/app/ui/home/NotebookHome.kt) |
| U11 | 「最近使ったノート」の「すべて見る」で順番が変わる | ホームの最近順を履歴付きの一覧へ引き継ぐ | [NotebookHome](app/src/main/kotlin/com/mynote/app/ui/home/NotebookHome.kt) / [NotebookListViewModel](app/src/main/kotlin/com/mynote/app/ui/home/NotebookListViewModel.kt) |
| U12 | 同じ一冊が最大3回並ぶ | 1冊のときは続きからに集約。お気に入りを履歴順から独立、未閲覧を表示 | [NotebookHome](app/src/main/kotlin/com/mynote/app/ui/home/NotebookHome.kt) |
| U13 | お気に入りだけタイトルを見分けにくい | お気に入りのカード幅を確保し更新日時を併記 | [NotebookHome](app/src/main/kotlin/com/mynote/app/ui/home/NotebookHome.kt) |
| U14 | お気に入りの解除が場所によって違う | タイトル脇に星を置き、同じピン操作を使用 | [NotebookHome](app/src/main/kotlin/com/mynote/app/ui/home/NotebookHome.kt) |
| U15 | フォルダ内で検索を始めると範囲が変わる | フォルダ内と全体の検索を切替 | [NotebookListScreen](app/src/main/kotlin/com/mynote/app/ui/home/NotebookListScreen.kt) |
| U16 | タブを往復するだけで探し直す | ライブラリの階層と条件、スクロール位置を保持。保護階層は再入場時に除外 | [NotebookListScreen](app/src/main/kotlin/com/mynote/app/ui/home/NotebookListScreen.kt) |
| U17 | 「すべて」と「絞り込み」の選択表示が食い違う | 条件・件数・本文検索の進行表示、フィルター解除 | [NotebookListScreen](app/src/main/kotlin/com/mynote/app/ui/home/NotebookListScreen.kt) |
| U18 | ゴミ箱のカードを押しても反応がない | カードから復元先を確認して復元 | [NotebookListScreen](app/src/main/kotlin/com/mynote/app/ui/home/NotebookListScreen.kt) |
| U19 | スマホのグリッドが実質1列 | 小画面のカード幅を調整。360dpで2列、さらに狭い場合は1列 | [NotebookListScreen](app/src/main/kotlin/com/mynote/app/ui/home/NotebookListScreen.kt) |
| U20 | 4種類の状態が同じ紙アイコンになる | 未読込は用紙、非公開は鍵、取得不可は文字、白紙は用紙の実画像 | [NotebookHome](app/src/main/kotlin/com/mynote/app/ui/home/NotebookHome.kt) / [NotebookListScreen](app/src/main/kotlin/com/mynote/app/ui/home/NotebookListScreen.kt) |
| U21 | 並び順を変えても先頭が動かない | お気に入り優先を切替、最近開いた順を追加 | [NotebookListScreen](app/src/main/kotlin/com/mynote/app/ui/home/NotebookListScreen.kt) |
| U22 | ページ番号を押して起きることが場面で違う | 編集・閲覧のページ番号から移動。編集時は幅に応じて表示方式の切替を併置 | [EditorHeader](app/src/main/kotlin/com/mynote/app/ui/editor/EditorHeader.kt) |
| U23 | しおりと目次の違いが伝わらない | しおりと目次に画像／一覧の対応を表示。現在ページの登録を追加 | [PageOrganizer](app/src/main/kotlin/com/mynote/app/ui/editor/PageOrganizer.kt) |
| U24 | 複数選択しても使えるのは移動中心 | 選択ページの複製・PDF・ゴミ箱と移動先の画像指定 | [PageOrganizer](app/src/main/kotlin/com/mynote/app/ui/editor/PageOrganizer.kt) / [EditorViewModel](app/src/main/kotlin/com/mynote/app/ui/editor/EditorViewModel.kt) |
| U25 | 別ページの回転に往復が必要 | ページの個別メニューから回転と画像の再取得 | [PageOrganizer](app/src/main/kotlin/com/mynote/app/ui/editor/PageOrganizer.kt) / [EditorViewModel](app/src/main/kotlin/com/mynote/app/ui/editor/EditorViewModel.kt) |
| U26 | 筆記中は消しゴムの強さを確認できない | 縮小時に消し幅・切断・線全体を区別 | [EditorScreen](app/src/main/kotlin/com/mynote/app/ui/editor/EditorScreen.kt) |
| U27 | ペンの2回タップ設定が効く範囲が不明 | 簡易バーの2回タップを任意設定化。長押しでの編集を維持 | [EditorAdvancedSheets](app/src/main/kotlin/com/mynote/app/ui/editor/EditorAdvancedSheets.kt) / [EditorScreen](app/src/main/kotlin/com/mynote/app/ui/editor/EditorScreen.kt) |
| U28 | 「ツール名ラベルを表示」をオンにしても出ない場合がある | 画面幅によるラベル設定の強制解除を廃止。縮小バーでは消去の状態を優先 | [EditorScreen](app/src/main/kotlin/com/mynote/app/ui/editor/EditorScreen.kt) |
| U29 | 分割時にペンの表示数と実際の空き幅がずれ得る | 分割後の表示幅に応じてペン本数を選択 | [EditorScreen](app/src/main/kotlin/com/mynote/app/ui/editor/EditorScreen.kt) |
| U30 | タイトル変更で元に戻す履歴が途切れる可能性 | ノートIDで文書履歴を管理し最初の変更を保持 | [DocumentEditorView](app/src/main/kotlin/com/mynote/app/ui/editor/DocumentEditorView.kt) |
| U31 | ブロックの種類が押すたびに変わる | ブロック種別の一覧選択と挿入 | [DocumentEditorView](app/src/main/kotlin/com/mynote/app/ui/editor/DocumentEditorView.kt) |
| U32 | 列が増えるほど表のセルが細くなる | 表の列幅に下限を設け横スクロール | [DocumentEditorView](app/src/main/kotlin/com/mynote/app/ui/editor/DocumentEditorView.kt) |
| U33 | 「全機能を検索」で目的の操作まで届かない | 日常語で編集機能を検索。ペンの色・太さ、消しゴム、ページ表示への入口を追加 | [EditorDirectory](app/src/main/kotlin/com/mynote/app/ui/editor/EditorDirectory.kt) / [EditorScreen](app/src/main/kotlin/com/mynote/app/ui/editor/EditorScreen.kt) |
| U34 | 関連する設定が別の分類に散る | 感度・温色は関連する設定からも調整可能 | [EditorAdvancedSheets](app/src/main/kotlin/com/mynote/app/ui/editor/EditorAdvancedSheets.kt) |
| U35 | 星を1つ変えると別の種類のノートでも初期候補が変わり得る | 既定候補との差分と初期化。従来の登録情報を引き継ぐ | [EditorDirectory](app/src/main/kotlin/com/mynote/app/ui/editor/EditorDirectory.kt) |
| U36 | 色分けしても同じ分類の行が似ている | 淡色グループと個別アイコン、直近4件の入口 | [EditorDirectory](app/src/main/kotlin/com/mynote/app/ui/editor/EditorDirectory.kt) / [ActionCatalog](app/src/main/kotlin/com/mynote/app/ui/ActionCatalog.kt) |
| U37 | 「保存」と即時反映の区別がつかない | 保存と即時反映を区別し、変更時の破棄を確認 | [NotebookListScreen](app/src/main/kotlin/com/mynote/app/ui/home/NotebookListScreen.kt) |
| U38 | 試験までの日数がウィジェットと異なる | 試験日を日付で指定。ウィジェットと同じ暦日計算で今日を判定、解除ボタンを追加 | [ExamDate](app/src/main/kotlin/com/mynote/app/data/ExamDate.kt) / [MyNoteHomeWidgetProvider](app/src/main/kotlin/com/mynote/app/widget/MyNoteHomeWidgetProvider.kt) |
| U39 | 画面回転で入力中の内容を失う可能性 | 通常の設定入力を画面再生成後も復元。PINは対象外 | [NotebookListScreen](app/src/main/kotlin/com/mynote/app/ui/home/NotebookListScreen.kt) |
| U40 | 復習時に何を思い出せばいいか分かりにくい | テープ周辺の出題画像と解答を切替え、確認後に評価 | [NotebookListViewModel](app/src/main/kotlin/com/mynote/app/ui/home/NotebookListViewModel.kt) / [HomeExtraSheets](app/src/main/kotlin/com/mynote/app/ui/home/HomeExtraSheets.kt) |
| U41 | 横長の画面で学習記録が小さく左に寄る | 学習記録の曜日、色の説明、日別の情報と集計を表示 | [HomeExtraSheets](app/src/main/kotlin/com/mynote/app/ui/home/HomeExtraSheets.kt) |
| U42 | どの設定がどの出力に効くか分かりにくい | 形式別に設定を切替え、PDFの背景・見開き・テープの組合せを文字で確認 | [EditorToolsSheets](app/src/main/kotlin/com/mynote/app/ui/editor/EditorToolsSheets.kt) |
| U43 | 横幅によって「戻る」の意味が変わる | 戻る操作でパネルを最小化。再開・全画面・閉じるの操作を区別 | [EditorDock](app/src/main/kotlin/com/mynote/app/ui/editor/EditorDock.kt) |
| U44 | 「表紙」「検索」「バックアップ」が複数の意味を持つ | 一覧の表紙、先頭の表紙ページ、ノート単体の保存と複数ノート移行の対象を明示 | [EditorDirectory](app/src/main/kotlin/com/mynote/app/ui/editor/EditorDirectory.kt) / [NotebookListScreen](app/src/main/kotlin/com/mynote/app/ui/home/NotebookListScreen.kt) |

## 機能 89件

| ID | 対象 | 変更・確認する動作 | 主な実装 |
|---|---|---|---|
| F01 | ノート内検索・置換 | 検索のみの内容と置換可能な文字を区別。表セルと変更件数を含む確認 | [EditorAdvancedSheets](app/src/main/kotlin/com/mynote/app/ui/editor/EditorAdvancedSheets.kt) / [EditorViewModel](app/src/main/kotlin/com/mynote/app/ui/editor/EditorViewModel.kt) |
| F02 | 集中モード | 初回のみ終了方法を案内 | [EditorScreen](app/src/main/kotlin/com/mynote/app/ui/editor/EditorScreen.kt) |
| F03 | タイトル・タグ | タイトルとタグに個別のリセット操作 | [EditorAdvancedSheets](app/src/main/kotlin/com/mynote/app/ui/editor/EditorAdvancedSheets.kt) |
| F04 | 用紙・質感 | 用紙の反映先を見本と併記 | [EditorAdvancedSheets](app/src/main/kotlin/com/mynote/app/ui/editor/EditorAdvancedSheets.kt) |
| F05 | スタンプ・貼り付け | 貼付先表示と履歴の個別削除 | [EditorAdvancedSheets](app/src/main/kotlin/com/mynote/app/ui/editor/EditorAdvancedSheets.kt) |
| F06 | ペン・指・ページ表示 | 消しゴムとページ表示を直接開く | [EditorAdvancedSheets](app/src/main/kotlin/com/mynote/app/ui/editor/EditorAdvancedSheets.kt) |
| F07 | ツールバー・操作設定 | 縦横の位置設定とバーの図 | [EditorAdvancedSheets](app/src/main/kotlin/com/mynote/app/ui/editor/EditorAdvancedSheets.kt) |
| F08 | 利き手・画面表示 | 利き手に合わせた配置図 | [EditorAdvancedSheets](app/src/main/kotlin/com/mynote/app/ui/editor/EditorAdvancedSheets.kt) |
| F09 | 感度・温色・音量 | 消しゴムと表示設定から感度・温色を調整、環境音の音量を検索 | [EditorAdvancedSheets](app/src/main/kotlin/com/mynote/app/ui/editor/EditorAdvancedSheets.kt) |
| F10 | ペンのボタン割り当て | スタイラスの対応条件、簡易バーの2回タップ切替 | [EditorAdvancedSheets](app/src/main/kotlin/com/mynote/app/ui/editor/EditorAdvancedSheets.kt) / [EditorScreen](app/src/main/kotlin/com/mynote/app/ui/editor/EditorScreen.kt) |
| F11 | 注釈一覧 | 一覧位置を保持し、行タップでページ内の対応する高さを短く強調 | [AnnotationsSidebarPanel](app/src/main/kotlin/com/mynote/app/ui/editor/AnnotationsSidebarPanel.kt) / [EditorScreen](app/src/main/kotlin/com/mynote/app/ui/editor/EditorScreen.kt) |
| F12 | 2ノート分割表示 | 各ペインのタイトルと2冊目の識別子、ペイン幅ごとのバー | [EditorScreen](app/src/main/kotlin/com/mynote/app/ui/editor/EditorScreen.kt) |
| F13 | クイックアクセス | 種類別チップとキーワードによる絞り込み | [EditorDock](app/src/main/kotlin/com/mynote/app/ui/editor/EditorDock.kt) |
| F14 | 拡大鏡 | ページ上に拡大対象と同色の枠 | [EditorScreen](app/src/main/kotlin/com/mynote/app/ui/editor/EditorScreen.kt) |
| F15 | 90°回転 | 対象の番号と回転角を表示。現在ページの回転は履歴で取り消し | [EditorDirectory](app/src/main/kotlin/com/mynote/app/ui/editor/EditorDirectory.kt) / [EditorViewModel](app/src/main/kotlin/com/mynote/app/ui/editor/EditorViewModel.kt) |
| F16 | 画像・SVG挿入 | 画像見本・左右の配置・倍率・背景固定。SVGなど画像化できない場合はファイル名 | [ImagePlacement](app/src/main/kotlin/com/mynote/app/ui/editor/ImagePlacement.kt) / [EditorViewModel](app/src/main/kotlin/com/mynote/app/ui/editor/EditorViewModel.kt) |
| F17 | 書類スキャン | 最大3枚を並べ替え・除外して同一ページに一括挿入 | [ImagePlacement](app/src/main/kotlin/com/mynote/app/ui/editor/ImagePlacement.kt) / [EditorScreen](app/src/main/kotlin/com/mynote/app/ui/editor/EditorScreen.kt) |
| F18 | 整列・均等配置 | 対象件数と方向記号を表示 | [EditorToolDialogs](app/src/main/kotlin/com/mynote/app/ui/editor/EditorToolDialogs.kt) |
| F19 | 定規を表示 | 定規のピンチ伸縮、長さ・角度の固定と解除、水平リセット | [CanvasObjectsOverlay](app/src/main/kotlin/com/mynote/app/ui/editor/CanvasObjectsOverlay.kt) |
| F20 | 多角形を挿入 | 正多角形の辺数と見本 | [EditorToolDialogs](app/src/main/kotlin/com/mynote/app/ui/editor/EditorToolDialogs.kt) |
| F21 | PDFページ抽出 | 元PDFの抽出と注釈を含めた書き出しを分離 | [EditorToolDialogs](app/src/main/kotlin/com/mynote/app/ui/editor/EditorToolDialogs.kt) |
| F22 | 電卓 | 直前の結果を貼り付ける方法を選択 | [FloatingCalculatorOverlay](app/src/main/kotlin/com/mynote/app/ui/editor/FloatingCalculatorOverlay.kt) |
| F23 | Google検索・ミニブラウザ | 外部ブラウザへ移動。最小化で検索画面を維持 | [EditorAdvancedSheets](app/src/main/kotlin/com/mynote/app/ui/editor/EditorAdvancedSheets.kt) / [EditorDock](app/src/main/kotlin/com/mynote/app/ui/editor/EditorDock.kt) |
| F24 | 音声を取り込む | 音声取込の対象ページを案内し、一覧に開始日時とページを表示 | [EditorDirectory](app/src/main/kotlin/com/mynote/app/ui/editor/EditorDirectory.kt) |
| F25 | テープ一括開閉 | このページの件数と次の開閉動作を表示 | [EditorDirectory](app/src/main/kotlin/com/mynote/app/ui/editor/EditorDirectory.kt) |
| F26 | 表紙を編集 | 先頭に追加する表紙と既存表紙の編集を区別 | [EditorDirectory](app/src/main/kotlin/com/mynote/app/ui/editor/EditorDirectory.kt) |
| F27 | タイムラプス | MP4の時間・容量の目安 | [EditorAdvancedSheets](app/src/main/kotlin/com/mynote/app/ui/editor/EditorAdvancedSheets.kt) |
| F28 | 外部発表ミラー | 外部画面に映る範囲を手元の機能案内に表示 | [EditorDirectory](app/src/main/kotlin/com/mynote/app/ui/editor/EditorDirectory.kt) |
| F29 | Gemini AIスタジオ | 既存AIを維持し名称と検索語を整理 | [EditorDirectory](app/src/main/kotlin/com/mynote/app/ui/editor/EditorDirectory.kt) / [ActionCatalog](app/src/main/kotlin/com/mynote/app/ui/ActionCatalog.kt) |
| F30 | AIサイドパネル | 最小化・再開・終了のパネル操作を共通化 | [EditorDock](app/src/main/kotlin/com/mynote/app/ui/editor/EditorDock.kt) |
| F31 | 関数グラフ | 入力式と軸・範囲を描画 | [V35EditorDialogs](app/src/main/kotlin/com/mynote/app/ui/editor/V35EditorDialogs.kt) |
| F32 | PDFフォーム・署名 | 記入済み出力と原本の違いを明示 | [V35EditorDialogs](app/src/main/kotlin/com/mynote/app/ui/editor/V35EditorDialogs.kt) |
| F33 | バージョン履歴 | 日時・ページ数・代表画像。現行の保存構造に合わせ、復元前に退避 | [V35EditorDialogs](app/src/main/kotlin/com/mynote/app/ui/editor/V35EditorDialogs.kt) / [SnapshotHistoryManager](app/src/main/kotlin/com/mynote/app/data/SnapshotHistoryManager.kt) |
| F34 | 全ノート検索・LaTeX | 横断検索と数式の操作をタブで分離 | [V35EditorDialogs](app/src/main/kotlin/com/mynote/app/ui/editor/V35EditorDialogs.kt) |
| F35 | 内部リンク | リンク先の画像、移動履歴の戻る・進む | [V35EditorDialogs](app/src/main/kotlin/com/mynote/app/ui/editor/V35EditorDialogs.kt) |
| F36 | 動画講義学習 | キャプチャ時に一時停止。動画と時刻を保持し同じ位置から再開 | [VideoPlayerDialog](app/src/main/kotlin/com/mynote/app/ui/editor/VideoPlayerDialog.kt) / [EditorScreen](app/src/main/kotlin/com/mynote/app/ui/editor/EditorScreen.kt) |
| F37 | 筆順インク再生 | 再生対象と約5秒の案内 | [EditorDirectory](app/src/main/kotlin/com/mynote/app/ui/editor/EditorDirectory.kt) / [EditorViewModel](app/src/main/kotlin/com/mynote/app/ui/editor/EditorViewModel.kt) |
| F38 | カレンダー連携 | 登録日時とカレンダーの確認 | [V35EditorDialogs](app/src/main/kotlin/com/mynote/app/ui/editor/V35EditorDialogs.kt) |
| F39 | AIスタジオ・プロ書出し | 共有・連携からプロ書出しへの入口 | [EditorAdvancedSheets](app/src/main/kotlin/com/mynote/app/ui/editor/EditorAdvancedSheets.kt) |
| F40 | カスタムブラシ | 同じ試し書きに変更前と変更後の設定を適用 | [V40EditorDialogs](app/src/main/kotlin/com/mynote/app/ui/editor/V40EditorDialogs.kt) |
| F41 | CAD実寸縮尺 | 既知の長さから単位と1dp当たりの実寸を表示 | [V40EditorDialogs](app/src/main/kotlin/com/mynote/app/ui/editor/V40EditorDialogs.kt) |
| F42 | STEM数式・化学・単位 | 数式・化学・単位の例を検索 | [V40EditorDialogs](app/src/main/kotlin/com/mynote/app/ui/editor/V40EditorDialogs.kt) |
| F43 | 図解清書・PPTX図形 | 図形の件数と清書例、PowerPointで編集可能な対象を表示 | [EditorDirectory](app/src/main/kotlin/com/mynote/app/ui/editor/EditorDirectory.kt) / [EditorToolDialogs](app/src/main/kotlin/com/mynote/app/ui/editor/EditorToolDialogs.kt) |
| F44 | A4タイルPDF・Anki(.apkg) | 分割印刷と暗記カードのタブ | [V40EditorDialogs](app/src/main/kotlin/com/mynote/app/ui/editor/V40EditorDialogs.kt) |
| F45 | 共同編集・ミラー・PC連携 | 起動・停止と共有リンクの閲覧／編集権限を明示 | [V40EditorDialogs](app/src/main/kotlin/com/mynote/app/ui/editor/V40EditorDialogs.kt) |
| F46 | Wikipedia事典 | 出典と貼付先のページ番号 | [WikipediaSidebarPanel](app/src/main/kotlin/com/mynote/app/ui/editor/WikipediaSidebarPanel.kt) |
| F47 | E-Ink高コントラスト | 白黒表示とアニメーションの変化を案内 | [EditorDirectory](app/src/main/kotlin/com/mynote/app/ui/editor/EditorDirectory.kt) |
| F48 | 挿入・余白・表 | 前回使った文字・付箋・PDF・画像の挿入を余白設定から分離 | [EditorToolsSheets](app/src/main/kotlin/com/mynote/app/ui/editor/EditorToolsSheets.kt) |
| F49 | 元に戻す | 履歴から操作の種類を長押しで表示 | [EditorHeader](app/src/main/kotlin/com/mynote/app/ui/editor/EditorHeader.kt) / [EditorHistoryManager](app/src/main/kotlin/com/mynote/app/ui/editor/EditorHistoryManager.kt) |
| F50 | やり直し | やり直しの種類を長押しで表示 | [EditorHeader](app/src/main/kotlin/com/mynote/app/ui/editor/EditorHeader.kt) / [EditorHistoryManager](app/src/main/kotlin/com/mynote/app/ui/editor/EditorHistoryManager.kt) |
| F51 | レイヤー | 描画先とロック状態の表示 | [EditorScreen](app/src/main/kotlin/com/mynote/app/ui/editor/EditorScreen.kt) |
| F52 | ページ一覧・目次・しおり | 画像と一覧、しおり登録、複数操作、復元 | [PageOrganizer](app/src/main/kotlin/com/mynote/app/ui/editor/PageOrganizer.kt) |
| F53 | 閲覧モード | 表示方式と筆記への戻り方 | [EditorHeader](app/src/main/kotlin/com/mynote/app/ui/editor/EditorHeader.kt) / [EditorDirectory](app/src/main/kotlin/com/mynote/app/ui/editor/EditorDirectory.kt) |
| F54 | ジャンプ元へ戻る | 戻り先の番号を機能行に表示 | [EditorDirectory](app/src/main/kotlin/com/mynote/app/ui/editor/EditorDirectory.kt) |
| F55 | ジャンプ先へ進む | 進み先の番号を機能行に表示 | [EditorDirectory](app/src/main/kotlin/com/mynote/app/ui/editor/EditorDirectory.kt) |
| F56 | スマート反転 | 原稿だけの反転であることを明示 | [EditorDirectory](app/src/main/kotlin/com/mynote/app/ui/editor/EditorDirectory.kt) |
| F57 | 用紙と背景の編集 | 現在の用紙と背景の適用先を表示 | [PaperBackgroundStudioSheet](app/src/main/kotlin/com/mynote/app/ui/editor/PaperBackgroundStudioSheet.kt) |
| F58 | 背景画像を追加 | 挿入時に固定背景と移動できる画像を切替 | [ImagePlacement](app/src/main/kotlin/com/mynote/app/ui/editor/ImagePlacement.kt) |
| F59 | 書き出し | PDF・PNG・編集用PDF・バックアップ・その他を分離 | [EditorToolsSheets](app/src/main/kotlin/com/mynote/app/ui/editor/EditorToolsSheets.kt) |
| F60 | 録音を開始 | 録音中の経過時間と停止操作を筆記画面に表示。再開は録音開始から | [EditorHeader](app/src/main/kotlin/com/mynote/app/ui/editor/EditorHeader.kt) |
| F61 | 音声同期・AIページ分析 | クリップの開始日時、ページ、長さを併記 | [EditorToolsSheets](app/src/main/kotlin/com/mynote/app/ui/editor/EditorToolsSheets.kt) |
| F62 | 集中タイマー・環境音 | タイマー・環境音それぞれで検索 | [ActionCatalog](app/src/main/kotlin/com/mynote/app/ui/ActionCatalog.kt) |
| F63 | マインドマップ | ノードに表示中のページと選択を表示 | [EditorNextGenPanels](app/src/main/kotlin/com/mynote/app/ui/editor/EditorNextGenPanels.kt) |
| F64 | 暗記メモ | 貼付後の下書きの扱いを説明 | [EditorNextGenPanels](app/src/main/kotlin/com/mynote/app/ui/editor/EditorNextGenPanels.kt) |
| F65 | リアルタイム文字起こし・AI要約 | モデル準備・文字起こし・停止を明示 | [EditorNextGenPanels](app/src/main/kotlin/com/mynote/app/ui/editor/EditorNextGenPanels.kt) |
| F66 | 目に優しい温色フィルタ | 現在の強さと適用・解除を併記 | [EditorDirectory](app/src/main/kotlin/com/mynote/app/ui/editor/EditorDirectory.kt) |
| F67 | 行を追う読書定規 | 作図と区別できる名称・検索語・アイコン | [ActionCatalog](app/src/main/kotlin/com/mynote/app/ui/ActionCatalog.kt) |
| F68 | 分度器 | 角度、15°送り、水平リセット | [CanvasObjectsOverlay](app/src/main/kotlin/com/mynote/app/ui/editor/CanvasObjectsOverlay.kt) |
| F69 | コンパス | 半径を別位置に表示し、固定と解除を切替 | [CanvasObjectsOverlay](app/src/main/kotlin/com/mynote/app/ui/editor/CanvasObjectsOverlay.kt) |
| F70 | 方眼にすぐ書く | 右下の＋から作成先を確認 | [HomeExtraSheets](app/src/main/kotlin/com/mynote/app/ui/home/HomeExtraSheets.kt) / [ActionCatalog](app/src/main/kotlin/com/mynote/app/ui/ActionCatalog.kt) |
| F71 | 用紙・表紙を選ぶ | 前回の用紙を初期選択 | [NotebookListScreen](app/src/main/kotlin/com/mynote/app/ui/home/NotebookListScreen.kt) |
| F72 | ドキュメント形式 | 見出し、本文、表の短い例 | [ActionCatalog](app/src/main/kotlin/com/mynote/app/ui/ActionCatalog.kt) |
| F73 | 音声録音ノート | 作成後に録音を開始し、そのノートに保存する旨を表示 | [ActionCatalog](app/src/main/kotlin/com/mynote/app/ui/ActionCatalog.kt) |
| F74 | フォルダ作成 | 作成先を表示 | [NotebookListScreen](app/src/main/kotlin/com/mynote/app/ui/home/NotebookListScreen.kt) |
| F75 | デジタルダイアリー | 対象月と生成ページ数を確認 | [HomeExtraSheets](app/src/main/kotlin/com/mynote/app/ui/home/HomeExtraSheets.kt) |
| F76 | PDF読込 | 保存先と先頭ページの縮小画像 | [ImportReview](app/src/main/kotlin/com/mynote/app/ui/home/ImportReview.kt) |
| F77 | 複数PDF一括 | ファイルごとの結果と失敗分だけの再試行 | [NotebookListViewModel](app/src/main/kotlin/com/mynote/app/ui/home/NotebookListViewModel.kt) |
| F78 | 書類スキャン | スキャナの並べ替え・回転と取込確認からのやり直し | [ImportReview](app/src/main/kotlin/com/mynote/app/ui/home/ImportReview.kt) |
| F79 | カメラ撮影 | 撮り直しと追加を選択 | [ImportReview](app/src/main/kotlin/com/mynote/app/ui/home/ImportReview.kt) |
| F80 | Office / EPUB取込 | 変換後の先頭ページを縮小表示 | [ImportReview](app/src/main/kotlin/com/mynote/app/ui/home/ImportReview.kt) |
| F81 | Markdown取込 | 先頭部分を解析し変換内容を確認 | [ImportReview](app/src/main/kotlin/com/mynote/app/ui/home/ImportReview.kt) |
| F82 | Webクリッパー | 出典ホストと保存範囲を確認 | [V35HomeDialogs](app/src/main/kotlin/com/mynote/app/ui/home/V35HomeDialogs.kt) |
| F83 | メール取込 (.eml/IMAP) | ファイル1件と受信箱設定をタブで分ける | [V40HomeDialogs](app/src/main/kotlin/com/mynote/app/ui/home/V40HomeDialogs.kt) |
| F84 | スマート集約 | しおり、タスク、画像、録音を列挙 | [ActionCatalog](app/src/main/kotlin/com/mynote/app/ui/ActionCatalog.kt) |
| F85 | AI音声要約 | 要約する冊数を選択に連動して表示 | [V35HomeDialogs](app/src/main/kotlin/com/mynote/app/ui/home/V35HomeDialogs.kt) |
| F86 | 引用AI検索 | 複数ノートを対象にすることを入口で説明 | [ActionCatalog](app/src/main/kotlin/com/mynote/app/ui/ActionCatalog.kt) |
| F87 | ウォッチ音声同期 | 音声ファイルの最終取込日時と失敗時の再試行 | [V35HomeDialogs](app/src/main/kotlin/com/mynote/app/ui/home/V35HomeDialogs.kt) / [NotebookListViewModel](app/src/main/kotlin/com/mynote/app/ui/home/NotebookListViewModel.kt) |
| F88 | 画面オフ・常駐メモ | 保存先の説明、保存結果と未保存時の確認 | [V35HomeDialogs](app/src/main/kotlin/com/mynote/app/ui/home/V35HomeDialogs.kt) / [ScreenOffMemoActivity](app/src/main/kotlin/com/mynote/app/ui/overlay/ScreenOffMemoActivity.kt) / [FloatingMiniMemoService](app/src/main/kotlin/com/mynote/app/ui/overlay/FloatingMiniMemoService.kt) |
| F89 | E-Ink / PC・Web連携 | 電子ペーパーとPC接続を分離し、稼働中は接続画面を優先 | [V40HomeDialogs](app/src/main/kotlin/com/mynote/app/ui/home/V40HomeDialogs.kt) |

## 検証と制約

[Ux65Test](app/src/test/kotlin/com/mynote/app/Ux65Test.kt) で2種類のメニューの名称集合を個別に照合。同名の書類スキャンは各入口で1件ずつ数える。ほかにファイル復元、検索範囲、保護された親階層、並び替え、暦日計算を確認。

[ユーザー目線での判断] 講義中に片手で資料とノートを往復する利用者を想定。作成は親指の届く位置に置き、余白が少ない場面では筆記領域を優先。失敗時は書いた内容を残し、削除前に対象を確認できるようにした。

[ユーザー目線での判断] 書類の見本は先頭ページ、Markdown は冒頭、復習はテープ周辺に限定。大きい資料の全ページを先読みしない。書き出しの見本はオプションを示す簡易表示。Office の変換は確定時に再実行する。画像確認に失敗した場合も原本の取込を選べる。

実機のスタイラス、実録音、外部ディスプレイ、Wear OS、IMAP、PC接続と大容量ノートのフレーム時間は別途実機評価が必要。AIのモデルや生成処理、筆跡の精度、通常のインク描画の高速化設定は変更しない。
