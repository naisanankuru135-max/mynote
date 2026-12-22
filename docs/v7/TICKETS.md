# V7 実装・確認台帳　155行

[計画へ戻る](README.md)　各行は計画段階。Fは旧記録の参照ファイル、その他は現状の関連コードを示す。

## V7.0　毎日使う編集画面とデータ保全（38行）

不完全な読込と複製を先に保護。ページIDと紙設定を共通化してからモード切替と右端＋を接続。

**判定**　旧版のコピーを使い復旧・追加・参照・保存を検証。性能、アクセシビリティ、互換性を全版で再検査。

### R01

**壊れた線を白紙と区別**　P0　コード点検

- 背景　読込例外は空リスト、個別復号失敗は除外。上書き時に欠落を確定する恐れ
- 実装　失敗と未作成を別状態にし、保全コピー後に復旧・別名保存を提示
- 合格　壊れた1本を含む層を開閉して原ファイル不変。正常な線は回収可
- 参照　[NotebookRepository.kt:976](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/data/NotebookRepository.kt#L976)、[StrokeSerialization.kt:49](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/data/StrokeSerialization.kt#L49)

### R02

**付箋・図・PDF修正の読込保護**　P0　コード点検

- 背景　ページオブジェクトも例外で空の状態に戻る
- 実装　復旧できないページを読み取り専用にして該当ページと救出手順を表示
- 合格　不完全なJSONで白紙保存も空データ同期も発生しない
- 参照　[NotebookRepository.kt:1040](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/data/NotebookRepository.kt#L1040)

### R03

**別冊コピーしたPDFの参照先**　P0　コード点検

- 背景　コピー先はpdf_sources配下、参照処理はノート直下。複製後に背景を失う恐れ
- 実装　保存・読込を同じ関数に統一。旧保存場所も救済。参照検査後のみ成功を表示
- 合格　通常PDFと結合PDFを別冊へコピーし再起動、同期、再出力後も該当原稿が同じ
- 参照　[NotebookRepository.kt:1212](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/data/NotebookRepository.kt#L1212)、[NotebookRepository.kt:3032](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/data/NotebookRepository.kt#L3032)、[PdfHelper.kt:634](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/data/PdfHelper.kt#L634)

### R04

**別冊へ最後の一筆までコピー**　P0　コード点検

- 背景　別冊コピーは層ファイルを直接読む。読込経路との書込み待ちの差がある
- 実装　編集キューとペンの未確定分を反映後、複製を一括確定。失敗時は残骸を回収
- 合格　描いた直後にコピーして両方を再起動し線数・最終点を照合。空き不足でもコピー元不変
- 参照　[NotebookRepository.kt:2969](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/data/NotebookRepository.kt#L2969)、[NotebookRepository.kt:983](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/data/NotebookRepository.kt#L983)、[EditorViewModel.kt:8314](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/editor/EditorViewModel.kt#L8314)

### R05

**複数枚挿入で参照のずれを防ぐ**　P0　コード点検

- 背景　＋5はページ配列の更新だけで、複製と同じ位置変換が見当たらない
- 実装　追加・挿入・複製・移動・削除を同じ処理に統合
- 合格　2ページの前に5枚入れると録音・しおり・履歴・マップが元の内容を示す
- 参照　[EditorViewModel.kt:8296](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/editor/EditorViewModel.kt#L8296)、[EditorViewModel.kt:4697](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/editor/EditorViewModel.kt#L4697)、[EditorViewModel.kt:4839](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/editor/EditorViewModel.kt#L4839)

### R06

**削除からの復元で関連データも戻す**　P0　コード点検

- 背景　削除時に録音・しおりの対応が外れ、マップは0へ代替。復元は残るページから再計算
- 実装　ゴミ箱内で関連情報を保留して一緒に復元。リンク先削除中はその旨を表示
- 合格　削除→終了→復元後も録音の秒位置・しおり名・参照先が元通り
- 参照　[EditorViewModel.kt:4697](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/editor/EditorViewModel.kt#L4697)、[EditorViewModel.kt:4800](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/editor/EditorViewModel.kt#L4800)

### R07

**挿入に強い内部リンク**　P0　コード点検

- 背景　リンク元と先にページ番号を持つ。別冊の並べ替えに弱い
- 実装　不変のページIDと対象位置へ移行。旧番号しかないときは確認付きで再接続
- 合格　相手側の先頭へ挿入しても同じ段落へ。削除済みなら別ページを誤表示しない
- 参照　[NotebookModels.kt:658](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/data/NotebookModels.kt#L658)、[EditorViewModel.kt:8802](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/editor/EditorViewModel.kt#L8802)

### R09

**PDF結合中断からの回復**　P0　コード点検

- 背景　結合後に原本への上書きコピーと追加資料参照が併存
- 実装　原稿を不変にしてページ参照で合成。原本を変える処理は検証した別名出力に限定
- 合格　容量不足・強制終了・通信中断後に旧原稿と編集が残り、重複ページなし
- 参照　[EditorViewModel.kt:7666](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/editor/EditorViewModel.kt#L7666)

### R22

**端末移行の誤認を防ぐ**　P0　コード点検

- 背景　Androidバックアップと端末移行設定がノート本体を除外
- 実装　設定に移行手順、最終検証日時、同期・バックアップの差、復元練習をまとめる
- 合格　機種変更前に未退避の冊数を判別でき、別端末で復元できる
- 参照　[backup_rules.xml:1](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/res/xml/backup_rules.xml#L1)、[data_extraction_rules.xml:1](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/res/xml/data_extraction_rules.xml#L1)

### R31

**Word・PowerPoint出力のメモリ急増**　P0　コード点検

- 背景　通常のDOCX・PPTX経路で各ページをBitmapにし全ページ分をリストに保持。大冊の強制終了リスク
- 実装　1枚ずつ出力し解放。進捗・中断・失敗時の再試行を設け、出力先が開けない場合も案内
- 合格　512MiB級で200頁を処理し、同時保持枚数に上限。失敗を成功扱いせず画質を維持
- 参照　[EditorViewModel.kt:9351](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/editor/EditorViewModel.kt#L9351)、[EditorViewModel.kt:9376](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/editor/EditorViewModel.kt#L9376)、[EditorScreen.kt:752](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/editor/EditorScreen.kt#L752)

### U01

**追加ページの罫線を引き継ぐ**　P0　ご要望

- 背景　ノート標準とページ固有の用紙が別。追加が前ページの上書き設定を引き継がない経路がある
- 実装　追加の初期値を「今の用紙」に。長押しで標準・白紙・用紙変更。罫線、色、間隔、向き、余白を継ぎ、PDF原稿・筆跡は複製しない
- 合格　横罫／方眼／無地×上部＋・末尾・複数・見開きで、再開・同期・書出後も同じ
- 参照　[EditorViewModel.kt:4622](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/editor/EditorViewModel.kt#L4622)、[EditorViewModel.kt:7183](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/editor/EditorViewModel.kt#L7183)、[EditorScreen.kt:896](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/editor/EditorScreen.kt#L896)、[EditorViewModel.kt:6757](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/editor/EditorViewModel.kt#L6757)

### X16

**6.9.6との性能・画質比較**　P0　横断提案

- 背景　機能追加で低メモリ環境や長時間手書きが劣化する恐れ
- 実装　同一端末・同じ録画入力で冷起動、頁切替、1万画、500頁PDF、連続30回開閉を計測
- 合格　Android 13・512MiB級でクラッシュとANRゼロ。遅延p95とメモリを比較し持続的な悪化は出荷停止。線の属性・出力画質を照合
- 参照　[DrawingSurface.kt:1](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/editor/DrawingSurface.kt#L1)、[InkTiles.kt:1](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/editor/InkTiles.kt#L1)、[WritingLoad.kt:1](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/data/WritingLoad.kt#L1)

### R08

**ゴミ箱の上限を事前に知らせる**　P1　コード点検

- 背景　ページの削除は20件、履歴も末尾20件。押し出される版がある
- 実装　消える復元候補を確認画面で示し、退避・取消を選択可に
- 合格　19件ある状態で3枚削除前に失効2件を明示。21枚選択時は理由を示す
- 参照　[EditorViewModel.kt:4800](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/editor/EditorViewModel.kt#L4800)

### R28

**設定項目を検索で直に開く**　P1　コード点検

- 背景　道具の検索語・ガイド・操作本体が複数箇所に分散。PDF本文の入口も埋もれる
- 実装　全設定を固定ID、同義語、表示条件、遷移先で一元化。非表示理由も検索対象に
- 合格　「横罫」「PDF修正」「左手」「見開き」で対象行を強調。名称変更後も固定や履歴が残る
- 参照　[ActionCatalog.kt:10](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/ActionCatalog.kt#L10)、[EditorDirectory.kt:41](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/editor/EditorDirectory.kt#L41)、[EditorDirectory.kt:245](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/editor/EditorDirectory.kt#L245)

### R29

**ページを増やす操作の重複**　P1　コード点検

- 背景　上部ボタン、末尾の長文ボタン、挿入シートで追加の場所と意味が異なる
- 実装　右端＋と末尾の小さな追加領域を同じ処理に接続。編集面に重なるときは退避
- 合格　最下行まで書ける。末尾の連打・2回タップで意図しない重複がない
- 参照　[EditorScreen.kt:2783](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/editor/EditorScreen.kt#L2783)、[EditorHeader.kt:155](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/editor/EditorHeader.kt#L155)、[EditorToolsSheets.kt:749](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/editor/EditorToolsSheets.kt#L749)

### R30

**編集画面の責務を分ける**　P1　コード点検

- 背景　巨大な画面・状態管理に入力、ページ、PDF、履歴が密結合。変更時の影響を読みづらい
- 実装　画面状態と永続化境界を先にテストし、ページ操作、モード、PDF、出力の順に分離
- 合格　各抽出前後で既存テストと操作記録が一致。起動・書込遅延・メモリの比較表を残す
- 参照　[EditorViewModel.kt:405](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/editor/EditorViewModel.kt#L405)、[EditorScreen.kt:1387](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/editor/EditorScreen.kt#L1387)、[NotebookRepository.kt:447](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/data/NotebookRepository.kt#L447)

### U02

**最初に総ページ数を指定**　P1　ご要望

- 背景　作成時は最初の1枚だけ。後からの＋5は別操作
- 実装　作成シートで1・10・30・50・自由入力。用紙付きページの合計を表示し表紙を別計上。無限・文書は隠す
- 合格　1、37、100枚で作成直後の総数一致。空・0・上限超は理由を提示。中断時に半端な本なし
- 参照　[NotebookRepository.kt:447](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/data/NotebookRepository.kt#L447)、[EditorToolsSheets.kt:749](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/editor/EditorToolsSheets.kt#L749)

### U04

**活字変換の廃止**　P1　ご要望

- 背景　自動変換ペンと選択後の活字化に別入口がある
- 実装　両方の操作・割当・自動起動を廃止予定。旧設定は通常ペンへ移行。既存の変換済み文字、検索用認識、OCR、AI、通常入力を保持
- 合格　旧設定ONで更新し書いても筆跡が残る。旧テキストの編集・検索可。残ったボタンなし
- 参照　[EditorAdvancedSheets.kt:976](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/editor/EditorAdvancedSheets.kt#L976)、[CanvasObjectsOverlay.kt:1131](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/editor/CanvasObjectsOverlay.kt#L1131)、[EditorViewModel.kt:1140](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/editor/EditorViewModel.kt#L1140)

### U05

**編集バーの＋を右端に固定**　P1　ご要望

- 背景　挿入＋の右に三点があり、ページ追加＋も別に存在。狭幅では挿入がメニュー内
- 実装　水平バーの最右端を追加専用に統一。縦は最下端。タップでページ・画像・文字など、ページ追加は先頭。ホームの右下＋は維持
- 合格　360dpでも黒青赤蛍光と消去の操作を阻害しない。右端＋と三点を誤タップしない。片手配置も試す
- 参照　[EditorScreen.kt:4687](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/editor/EditorScreen.kt#L4687)、[EditorHeader.kt:206](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/editor/EditorHeader.kt#L206)

### U06

**PDF本文編集の入口を復活させる**　P1　ご要望

- 背景　実装は残存。「道具と挿入」内の「PDF文字」で場所と名称が不明瞭
- 実装　PDFページで「PDF編集」を常設。機能検索からも直接起動。「文字修正」「書き足す」「記入・署名」を区別
- 合格　初見で1操作で編集モード。既存の日本語1字を変更して別名保存し、他の閲覧アプリでも確認
- 参照　[EditorScreen.kt:4554](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/editor/EditorScreen.kt#L4554)、[EditorScreen.kt:4690](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/editor/EditorScreen.kt#L4690)、[EditorScreen.kt:2260](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/editor/EditorScreen.kt#L2260)、[PdfHelper.kt:646](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/data/PdfHelper.kt#L646)

### U08

**手書き・文章・PDF編集を即切替**　P1　ご要望

- 背景　文書専用画面と手書き画面がノート種別で分岐
- 実装　バーにペン・文章・PDFの3モード。ペン種名は表示せず、選択中と読み上げ名は明示。紙上の文章入力は同じページの本文領域へ。PDF以外ではPDFを隠す
- 合格　1タップで往復し、ズーム・選択・IME下書き・ペン状態・履歴を保持。7.3で連続本文に接続
- 参照　[EditorScreen.kt:1386](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/editor/EditorScreen.kt#L1386)、[EditorScreen.kt:2253](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/editor/EditorScreen.kt#L2253)、[EditorViewModel.kt:775](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/editor/EditorViewModel.kt#L775)

### X01

**新規利用3秒テスト**　P1　横断提案

- 背景　白紙から最初の一筆に迷う
- 実装　空ホームに用紙見本と右下＋への短い案内。取込と作成を分離
- 合格　初見10人中9人以上が3秒以内に作成の入口を選べ、説明なしで書ける
- 参照　[NotebookHome.kt:77](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/home/NotebookHome.kt#L77)、[NotebookListScreen.kt:2951](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/home/NotebookListScreen.kt#L2951)

### X14

**UIの密度とアクセシビリティ**　P1　横断提案

- 背景　狭い分割や文字拡大では道具が重なり得る
- 実装　320・360・600・840dpと縦横、文字200%、TalkBack、左手、外付けキーの確認表を作る
- 合格　必須操作のタップ領域48dpを目標に重なり0。読上名なしとキーボード焦点の閉じ込め0
- 参照　[EditorHeader.kt:189](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/editor/EditorHeader.kt#L189)、[EditorDock.kt:1](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/editor/EditorDock.kt#L1)

### X15

**道具選択からの復帰**　P1　横断提案

- 背景　検索後に試し、一覧へ戻ると条件を失いやすい
- 実装　パネル・外部アプリ・設定の戻り先と検索語、スクロール位置を保持
- 合格　別アプリでキャンセル、回転、戻るでも以前の検索が復元。作業を確定したら閉じる
- 参照　[EditorDirectory.kt:245](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/editor/EditorDirectory.kt#L245)、[EditorScreen.kt:410](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/editor/EditorScreen.kt#L410)

### F02

**集中モード**　P2　既存機能

- 背景　6.6の記録　自動で隠した場合との違いと戻り方を明記。
- 実装　集中表示に一時ツール呼出と復帰ハンドルを置く
- 合格　ペンを持ったまま色変更し、同じ倍率・位置に戻る
- 参照　[EditorAdvancedSheets.kt](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/editor/EditorAdvancedSheets.kt)

### F04

**用紙・質感**　P2　既存機能

- 背景　6.6の記録　標準用紙の適用枚数を紙の見本と一緒に確認。
- 実装　「このページ」「次から」「全ページ」を紙の見本と並べる
- 合格　既存の個別設定とPDFを変更する対象が適用前に分かる
- 参照　[EditorAdvancedSheets.kt](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/editor/EditorAdvancedSheets.kt)

### F06

**ペン・指・ページ表示**　P2　既存機能

- 背景　6.6の記録　実際の指動作を4択で表示。専用設定への入口も整備。
- 実装　指は移動・ペンは描画を数秒試せる設定見本を追加
- 合格　横送り・連続・単頁・見開きを切替後、元のページと拡大率に復帰
- 参照　[EditorAdvancedSheets.kt](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/editor/EditorAdvancedSheets.kt)

### F07

**ツールバー・操作設定**　P2　既存機能

- 背景　6.6の記録　固定をその場で解除し縦横別の位置を変更。
- 実装　並べ替え中に実寸プレビューと初期配置への復元を提供
- 合格　縦横別・ミニ・標準で必須操作を隠せず、360dpでも長押しが届く
- 参照　[EditorAdvancedSheets.kt](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/editor/EditorAdvancedSheets.kt)

### F08

**利き手・画面表示**　P2　既存機能

- 背景　6.6の記録　片手バーの側と、利き手別配置を一緒に確認。
- 実装　左右利き変更で浮動ボタン・ページ送り・パネルを一緒に反転
- 合格　両利きと分割状態で中央の綴じ目や手の下に操作が隠れない
- 参照　[EditorAdvancedSheets.kt](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/editor/EditorAdvancedSheets.kt)

### F09

**感度・温色・音量**　P2　既存機能

- 背景　6.6の記録　温色の強さと適用スイッチ、こすって消す感度を整理。
- 実装　消去幅・筆圧の試し書きと温色・音量設定の区分を分ける
- 合格　実ペンで幅1・2・48・49・60の輪と消去領域が一致
- 参照　[EditorAdvancedSheets.kt](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/editor/EditorAdvancedSheets.kt)

### F10

**ペンのボタン割り当て**　P2　既存機能

- 背景　6.6の記録　ボタンの番号を試せる検出枠を追加。対応端末が必要。
- 実装　物理ボタンを押して割当行を特定し、非対応端末は理由を表示
- 合格　側面・後端・ダブルタップと通常切替が二重発火しない
- 参照　[EditorAdvancedSheets.kt](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/editor/EditorAdvancedSheets.kt)

### F48

**挿入・余白・表**　P2　既存機能

- 背景　6.6の記録　文字・資料、表、余白、PDF・学習、しおりの5分類。
- 実装　挿入をページ・素材・本文・表に分類し、余白は対象範囲を明示
- 合格　縦横の用紙で一度に任意枚数を挿入し、既存参照が保たれる
- 参照　[EditorToolsSheets.kt](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/editor/EditorToolsSheets.kt)

### F49

**元に戻す**　P2　既存機能

- 背景　6.6の記録　長押しで履歴内容を確認する既存操作を維持。小画面のやり直しと対に配置。
- 実装　戻す対象を「直前の線」「ページ移動」など短く予告
- 合格　複数操作の途中でモードを切り替えても別ページを意図せず変更しない
- 参照　[EditorHeader.kt](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/editor/EditorHeader.kt)

### F50

**やり直し**　P2　既存機能

- 背景　6.6の記録　録音中のやり直しを録音枠を引く前の幅で判定。
- 実装　やり直せる操作と失効条件を表示し、閲覧操作と分離
- 合格　ズーム・パンだけでやり直しが消えない
- 参照　[EditorHeader.kt](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/editor/EditorHeader.kt)

### F53

**閲覧モード**　P2　既存機能

- 背景　6.6の記録　編集に戻る操作をペンアイコンに変更。
- 実装　閲覧中のペンタッチを一時注釈か無効か選択
- 合格　読み進めるだけで誤記入せず、ペンで追記後に読書位置へ戻る
- 参照　[EditorScreen.kt](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/editor/EditorScreen.kt)

### F57

**用紙と背景の編集**　P2　既存機能

- 背景　6.6の記録　用紙選びから背景の詳細へ直接移動。
- 実装　用紙編集後に今後の追加ページへの反映を選べるようにする
- 合格　現在だけ変更、次から適用、標準変更の3結果が作例と一致
- 参照　[EditorAdvancedSheets.kt](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/editor/EditorAdvancedSheets.kt)

### F70

**方眼にすぐ書く**　P2　既存機能

- 背景　6.6の記録　方眼の絵で1タップ作成を識別。
- 実装　すぐ書くを作成シート内の既定用紙ショートカットに統合
- 合格　ホームに余分な常設ボタンを出さず、右下＋から2操作で記入開始
- 参照　[HomeExtraSheets.kt](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/home/HomeExtraSheets.kt)

### F71

**用紙・表紙を選ぶ**　P2　既存機能

- 背景　6.6の記録　紙を開いた絵で文書と区別。
- 実装　用紙、向き、総枚数、表紙の確認を1画面で完結
- 合格　37枚の横罫を作り、表紙を加えた場合も用紙数と総数を明記
- 参照　[HomeExtraSheets.kt](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/home/HomeExtraSheets.kt)

## V7.1　教材と横メモ、整理・取込（39行）

7.0のページIDに原稿とメモを結び、検索・引用・整理へ展開。

**判定**　奇数終端・右綴じ・回転・複数資料・左右反転・オフライン合流後に原稿との対応が変わらない。

### R17

**大きなOffice・EPUBの取込**　P1　コード点検

- 背景　対象XMLやHTMLをまとめてバイト配列で保持。大きな資料で負荷集中の恐れ
- 実装　章・スライド単位に処理し、展開量の目安と取消・部分再開を用意
- 合格　512MiB環境で大容量資料を取り込み、上限時は説明して安全停止。先行ノート不変
- 参照　[OfficeAndEpubConverter.kt:167](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/data/OfficeAndEpubConverter.kt#L167)

### R18

**外部素材とパックの負荷**　P1　コード点検

- 背景　素材・記事画像・パックに一括読込がある
- 実装　受信量・展開量・画素上限を分離し段階読込。キャンセル時に一時ファイル削除
- 合格　大画像やオフライン切替でもホームに戻れ、再試行時に重複しない
- 参照　[FreeMediaSearchClient.kt:74](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/data/FreeMediaSearchClient.kt#L74)、[WikipediaApiClient.kt:115](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/data/WikipediaApiClient.kt#L115)、[MyNotePackManager.kt:58](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/data/MyNotePackManager.kt#L58)

### R19

**共有から複数資料を受け取る**　P1　コード点検

- 背景　主画面の共有分岐は単一ストリーム中心。複数選択や不明形式が分かりにくい
- 実装　複数共有を受付け、順序・分冊・保存先と未対応の理由を先に表示
- 合格　PDF2件と写真3枚を共有し1件失敗でも成功分と未処理が判別可能
- 参照　[MainActivity.kt:183](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/MainActivity.kt#L183)

### R20

**集約一覧の201件目**　P1　コード点検

- 背景　各種別の取得は先頭200件まで。表示済み分の絞り込みで後方を逃す恐れ
- 実装　取得前に全件検索し段階表示。上限・除外・続きの件数を表示
- 合格　201件目だけにある語で検索し1件が見つかり元の位置へ戻れる
- 参照　[NotebookRepository.kt:3105](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/data/NotebookRepository.kt#L3105)、[EditorDock.kt:191](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/editor/EditorDock.kt#L191)

### U03

**PDFを1枚ずつ送り、隣に専用メモ**　P1　ご要望

- 背景　通常の見開きは連続2枚で進む。比較表示とも用途が違う
- 実装　「教材＋メモ」を追加。原稿1とメモ1→原稿2とメモ2。左右反転、メモ追加、奇数・偶数のみの送りも選択可
- 合格　元PDFのページ数不変。PDFを並べ替えても紐付く。縦画面でメモを開閉。原稿のみ・メモのみ・対で出力
- 参照　[BookPages.kt:4](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/data/BookPages.kt#L4)、[EditorViewModel.kt:4622](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/editor/EditorViewModel.kt#L4622)、[PdfHelper.kt:434](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/data/PdfHelper.kt#L434)

### X02

**ホームに作業セット**　P1　横断提案

- 背景　直近の本だけでは教材と解答の組合せが戻らない
- 実装　固定した組合せ、閲覧位置、左右の配置を記憶。閉じた組も再開
- 合格　朝の授業のPDFとノートが2操作以内で同じ位置に戻る
- 参照　[NotebookHome.kt:97](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/home/NotebookHome.kt#L97)、[EditorDock.kt:1](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/editor/EditorDock.kt#L1)

### X03

**ライブラリの整理を速く**　P1　横断提案

- 背景　似たタイトルの教材を学期単位で整理したい
- 実装　複数選択で移動・タグ・名前変更。パンくずと変更予定一覧、直後の取消を共通化
- 合格　100冊を選択しても対象と移動先が明瞭。1件失敗なら残りだけ再試行
- 参照　[NotebookListScreen.kt:2555](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/home/NotebookListScreen.kt#L2555)、[NotebookListViewModel.kt:207](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/home/NotebookListViewModel.kt#L207)

### X05

**白紙表紙と読込中の区別**　P1　横断提案

- 背景　表紙生成は24層の制限やオブジェクト256KiB超、PDF本文修正ありなどで省略される経路がある
- 実装　実際の用紙見本、準備中、取得失敗、ロックを別状態で表示し再取得を局所化
- 合格　低メモリ下の高速スクロールで別冊の絵や過去の施錠内容が一瞬も出ない
- 参照　[ShelfPreview.kt:81](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/data/ShelfPreview.kt#L81)、[ShelfPreview.kt:150](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/data/ShelfPreview.kt#L150)、[NotebookHome.kt:226](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/home/NotebookHome.kt#L226)

### X06

**教材の範囲引用と相互参照**　P1　横断提案

- 背景　PDFと自分の説明を何度も往復する
- 実装　投げ縄・文字選択から横メモへ引用し、元の囲みと参照先を双方向に明示
- 合格　資料の挿入・回転・並べ替え後も同じ範囲へ戻り、引用削除で原稿不変
- 参照　[NotebookModels.kt:658](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/data/NotebookModels.kt#L658)、[EditorViewModel.kt:8802](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/editor/EditorViewModel.kt#L8802)

### F01

**ノート内検索・置換**　P2　既存機能

- 背景　6.6の記録　置換対象ごとに変更後の抜粋を表示。空になる部分を明示。
- 実装　検索範囲を本文・付箋・PDF・手書き認識に分け、置換可能なものだけ選べるように
- 合格　10件中2件を除外、残りを一括置換し1回で取り消せる
- 参照　[EditorAdvancedSheets.kt](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/editor/EditorAdvancedSheets.kt)

### F03

**タイトル・タグ**　P2　既存機能

- 背景　6.6の記録　既存タグを押して追加・解除。ロック済みノートを候補から除外。
- 実装　タグの表記ゆれ統合と複数冊への一括追加
- 合格　類似タグ2個の統合件数を予告し取り消し可能
- 参照　[EditorAdvancedSheets.kt](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/editor/EditorAdvancedSheets.kt)

### F05

**スタンプ・貼り付け**　P2　既存機能

- 背景　6.6の記録　貼り付け履歴をスタンプより先に表示。
- 実装　貼付候補を文字・画像・図形別にし、直前の配置を再利用
- 合格　同じ図を3回配置しても編集は独立し、固定した素材は再起動後も残る
- 参照　[EditorAdvancedSheets.kt](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/editor/EditorAdvancedSheets.kt)

### F12

**2ノート分割表示**　P2　既存機能

- 背景　6.6の記録　2冊目の編集領域を色枠とタイトルで区別。
- 実装　ノートの組合せと左右の倍率・位置を作業セットとして保存
- 合格　教材と解答を復帰し、左右独立と連動送りを切替可
- 参照　[EditorScreen.kt](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/editor/EditorScreen.kt)

### F13

**クイックアクセス**　P2　既存機能

- 背景　6.6の記録　絞り込み後の件数と解除を表示。
- 実装　最近使ったページや録音の固定と種類別の続き表示
- 合格　固定した3件の順番が閲覧で変わらず、ロック後は内容を隠す
- 参照　[EditorDock.kt](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/editor/EditorDock.kt)

### F14

**拡大鏡**　P2　既存機能

- 背景　6.6の記録　見出しをドラッグして縦横に移動。矢印も維持。
- 実装　拡大筆記窓に改行・行末自動送り・余白を追加
- 合格　3行連続で手を止めず記入でき、原寸の線と筆圧が同じ
- 参照　[EditorAdvancedSheets.kt](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/editor/EditorAdvancedSheets.kt)

### F15

**90°回転**　P2　既存機能

- 背景　6.6の記録　回転方向・対象ページ・角度を表示。
- 実装　閲覧だけの回転とページそのものの回転を区別
- 合格　90度を4回適用後に画像、線、リンクの座標が元どおり
- 参照　[EditorDirectory.kt](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/editor/EditorDirectory.kt)

### F16

**画像・SVG挿入**　P2　既存機能

- 背景　6.6の記録　大きさと横位置に追従する見本。最終配置はページ内に収めるため補正あり。
- 実装　画像・SVGの配置前に切抜き、縦横比、背面配置を一画面で指定
- 合格　透過素材の縁が欠けず、差し替えても配置と寸法が同じ
- 参照　[ImagePlacement.kt](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/editor/ImagePlacement.kt)

### F17

**書類スキャン**　P2　既存機能

- 背景　6.6の記録　同一ページ配置に加え、ページ式では1枚ずつ次のページに挿入。
- 実装　連続スキャンの補正・順序・再撮影を取込前にまとめる
- 合格　実カメラ10枚中3枚目だけ撮り直し、元の順序と既存ページを維持
- 参照　[ImagePlacement.kt](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/editor/ImagePlacement.kt)

### F19

**定規を表示**　P2　既存機能

- 背景　6.6の記録　角度を戻す操作と固定状態を区別。
- 実装　定規の角度固定、単位、吸着の一時解除を定規のそばに置く
- 合格　拡大と回転後も同じ長さと角度で線を引ける
- 参照　[CanvasObjectsOverlay.kt](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/editor/CanvasObjectsOverlay.kt)

### F23

**Google検索・ミニブラウザ**　P2　既存機能

- 背景　6.6の記録　URLと画像の違いを操作名で表示。
- 実装　選択文の引用・URL・参照日をまとめ、ブラウザ復帰位置を保存
- 合格　ページ移動後も元記事へ戻れ、オフライン中は保存済み引用を開ける
- 参照　[EditorAdvancedSheets.kt](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/editor/EditorAdvancedSheets.kt)

### F26

**表紙を編集**　P2　既存機能

- 背景　6.6の記録　表紙を追加せず自動表示に戻せる。用紙設定からも復帰可能。
- 実装　先頭・指定ページ・自作表紙を比較し動的プレビューに戻せるように
- 合格　白紙も用紙どおり表示。ロック時は画像を残さない
- 参照　[EditorToolDialogs.kt](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/editor/EditorToolDialogs.kt)

### F34

**全ノート検索・LaTeX**　P2　既存機能

- 背景　6.6の記録　文字検索とAIへの質問の用途を区別。
- 実装　全冊検索に科目・期間・タグ・検索対象別の絞り込みと数式見本
- 合格　日本語と数式が混ざる資料を該当箇所から開け、施錠冊は結果から除外
- 参照　[V35EditorDialogs.kt](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/editor/V35EditorDialogs.kt)

### F35

**内部リンク**　P2　既存機能

- 背景　6.6の記録　番号と既存の縮小見本に前後送りを追加。
- 実装　参照元一覧、段落へのリンク、切れたリンクの再接続
- 合格　別冊のページを動かしても引用元へ往復できる
- 参照　[V35EditorDialogs.kt](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/editor/V35EditorDialogs.kt)

### F40

**カスタムブラシ**　P2　既存機能

- 背景　6.6の記録　試し書きと変更前後の関係を明示。
- 実装　ブラシ試し書き、複製、変更前との比較を同時に表示
- 合格　既存線の描画を変えずブラシ設定のみ複製・取消可能
- 参照　[V40EditorDialogs.kt](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/editor/V40EditorDialogs.kt)

### F46

**Wikipedia事典**　P2　既存機能

- 背景　6.6の記録　出典付き貼付と選択文引用を区別。
- 実装　記事の選択範囲と出典を一緒に挿入し引用ボタンを固定
- 合格　長文末尾からも引用でき、原文とリンクが対応する
- 参照　[WikipediaSidebarPanel.kt](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/editor/WikipediaSidebarPanel.kt)

### F51

**レイヤー**　P2　既存機能

- 背景　6.6の記録　非表示・ロックの理由とレイヤー設定への入口を表示。
- 実装　レイヤーにミニプレビュー、複数選択、保護と非表示の区別を追加
- 合格　ロック層が消しゴムと範囲選択で変化せず、書出範囲も確認可
- 参照　[EditorScreen.kt](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/editor/EditorScreen.kt)

### F52

**ページ一覧・目次・しおり**　P2　既存機能

- 背景　6.6の記録　同じしおりの画像表示・一覧表示を明示。
- 実装　ページ整理をサムネイル・目次・しおり・メモ対応で横断検索
- 合格　500ページで複数移動後も現在地を見失わず番号直接入力で移動
- 参照　[PageOrganizer.kt](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/editor/PageOrganizer.kt)

### F54

**ジャンプ元へ戻る**　P2　既存機能

- 背景　6.6の記録　戻り先の番号と履歴がない理由を明示。
- 実装　戻る先の冊名・ページ・抜粋を長押し表示
- 合格　3冊をまたぐ移動後に指定した元の箇所へ直接戻る
- 参照　[EditorDirectory.kt](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/editor/EditorDirectory.kt)

### F55

**ジャンプ先へ進む**　P2　既存機能

- 背景　6.6の記録　進める状態と履歴の条件を案内。
- 実装　進む履歴を戻る履歴と一つの一覧で表示
- 合格　往復後に別のリンクを開いた時の履歴更新が表示と一致
- 参照　[EditorDirectory.kt](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/editor/EditorDirectory.kt)

### F56

**スマート反転**　P2　既存機能

- 背景　6.6の記録　アプリテーマとの違いをホームの設定でも説明。
- 実装　文字・紙・写真を別々に反転するプレビューを設ける
- 合格　写真や蛍光色の可読性を保ち、原色で出力できる
- 参照　[NotebookListScreen.kt](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/home/NotebookListScreen.kt)

### F58

**背景画像を追加**　P2　既存機能

- 背景　6.6の記録　動かせる写真と下敷きの見本を切替。
- 実装　背景を敷き詰め・全体表示・位置固定から選び、繰返し適用
- 合格　背景だけを交換し、上の筆跡座標と既存の紙サイズを維持
- 参照　[ImagePlacement.kt](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/editor/ImagePlacement.kt)

### F67

**行を追う読書定規**　P2　既存機能

- 背景　6.6の記録　横帯・行を隠すなどの検索語で作図用と区別。
- 実装　行間に合わせた幅、横書き・縦書きの送りを選択
- 合格　拡大・回転後も同じ行を追え、書くときだけ一時退避
- 参照　[ActionCatalog.kt](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/ActionCatalog.kt)

### F74

**フォルダ作成**　P2　既存機能

- 背景　6.6の記録　長い親フォルダ名の末尾を名前入力時にも表示。
- 実装　作成先の階層、同名フォルダ、直前の移動先を見せる
- 合格　同名の階層でも取り違えず、作成直後に移動と取消ができる
- 参照　[NotebookListScreen.kt](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/home/NotebookListScreen.kt)

### F78

**書類スキャン**　P2　既存機能

- 背景　6.6の記録　ページを選んで撮り直し、他のページは元PDFから取り込み。
- 実装　ホームからのスキャンにも補正・回転・連続取込を共有
- 合格　同じ原稿をホームと編集中から取り込み同じ順序・画角で保存
- 参照　[ImportReview.kt](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/home/ImportReview.kt)

### F79

**カメラ撮影**　P2　既存機能

- 背景　6.6の記録　補正を行うスキャンと区別。
- 実装　撮影後に再撮影、向き、余白、用紙に合わせる設定を表示
- 合格　縦横写真が回転せず、取消で一時画像が残らない
- 参照　[ActionCatalog.kt](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/ActionCatalog.kt)

### F80

**Office / EPUB取込**　P2　既存機能

- 背景　6.6の記録　取込前にPDF変換の見本と変換時の注意を表示。
- 実装　Office・EPUBの本文抽出と原稿レイアウト保持を区別
- 合格　図表が省かれる場合に件数を予告し、元資料への参照を保つ
- 参照　[ImportReview.kt](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/home/ImportReview.kt)

### F82

**Webクリッパー**　P2　既存機能

- 背景　6.6の記録　記事をPDFで保存する場合とURLの貼付を区別。
- 実装　Web記事の本文・引用・画像の保存範囲と参照日を表示
- 合格　オフラインで保存済み部分と未取得部分を区別
- 参照　[V35HomeDialogs.kt](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/home/V35HomeDialogs.kt)

### F84

**スマート集約**　P2　既存機能

- 背景　6.6の記録　しおり、録音、画像、未完了の件数を分類ごとに確認。
- 実装　全冊集約で出典名と更新日時を提示し、元の項目へ直接戻す
- 合格　200件超でも対象を探せ、ロック変更時に一覧から消える
- 参照　[HomeExtraSheets.kt](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/home/HomeExtraSheets.kt)

### X04

**保存検索とスマートフォルダ**　P2　横断提案

- 背景　毎週同じ科目と条件を指定する手間
- 実装　タグ、期間、添付、未完了、復習日を保存条件にする
- 合格　移動しても実体は1冊。ロック済みを除外し次回起動でも条件復元
- 参照　[NotebookListViewModel.kt:192](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/home/NotebookListViewModel.kt#L192)、[PageTextIndex.kt:9](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/data/PageTextIndex.kt#L9)

## V7.2　PDF編集と配布（15行）

7.0で入口を出した既存機能を拡張し、7.1のメモも含めて出力を統合。

**判定**　他の閲覧ソフトで日本語・画像・フォームと公開範囲を照合し、原稿のハッシュが変わらない。

### F59

**書き出し**　P0　既存機能

- 背景　6.6の記録　保存範囲、答え、用紙を確認。要求時だけ縮小描画。
- 実装　閲覧配布・再編集・印刷を先に選ぶ。対象ページと容量の見積を表示
- 合格　同じ資料で通常PDF、編集用、PNG、バックアップの違いを保存前に確認
- 参照　[EditorToolsSheets.kt](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/editor/EditorToolsSheets.kt)

### R15

**答えを隠した配布を確実に**　P0　コード点検

- 背景　編集用の線は後から分離できる。見た目だけの目隠しでは解答が残り得る
- 実装　授業配布と再編集のプリセットを分け、秘匿が必要なら安全な再描画と不要情報除去。保証外の形式をブロック
- 合格　他の閲覧アプリで検索・コピー・注釈非表示を試し隠した内容が出ない。原本は保持
- 参照　[EditorToolsSheets.kt:1416](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/editor/EditorToolsSheets.kt#L1416)、[PdfHelper.kt:664](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/data/PdfHelper.kt#L664)

### R10

**混在ノートのPDF判定**　P1　コード点検

- 背景　ペンバーはmeta.hasPdf、編集面はページのPDF有無も判定。コピー先メタの更新項目は限定的
- 実装　選択中ページの原稿と権限でツール、検索、編集面を同じ判定に
- 合格　白紙から始めPDFを挿入、左右ペインを切り替えて対象側のみ編集可能
- 参照　[EditorScreen.kt:2489](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/editor/EditorScreen.kt#L2489)、[EditorScreen.kt:2253](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/editor/EditorScreen.kt#L2253)、[NotebookRepository.kt:3044](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/data/NotebookRepository.kt#L3044)

### R11

**画像PDFと読込失敗を区別**　P1　コード点検

- 背景　段落が空なら画像形式と表示。原稿なしではタップが無反応になる経路
- 実装　未選択・抽出中・画像・文字なし・権限・失敗を区別し、文字追加や再試行を提示
- 合格　白紙／スキャン／文字PDF／欠損元ファイルで案内が異なり、AI未設定でも追記可
- 参照　[EditorViewModel.kt:6180](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/editor/EditorViewModel.kt#L6180)

### R12

**長いPDFの編集メモリ**　P1　コード点検

- 背景　抽出段落がページIDの辞書に追加され、読んだ量に応じて増える
- 実装　表示周辺と編集中のページを優先し容量上限を設定。古い抽出処理を中止
- 合格　500ページを往復し、メモリが頭打ちになる。編集中テキストと筆跡は欠けない
- 参照　[EditorViewModel.kt:6152](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/editor/EditorViewModel.kt#L6152)、[EditorViewModel.kt:6205](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/editor/EditorViewModel.kt#L6205)

### R13

**ページ移動中に届く抽出結果**　P1　コード点検

- 背景　タップ時のページを保持して非同期で抽出。完了時に表示対象が変わる可能性
- 実装　要求番号と原稿・ページIDを再照合。直前の選択を誤って開かない
- 合格　抽出中に連続送り・回転・ツール切替を行い別ページに編集枠なし
- 参照　[EditorViewModel.kt:6195](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/editor/EditorViewModel.kt#L6195)

### R14

**見開き出力の文字検索**　P1　コード点検

- 背景　見開きは通常の直接編集出力より先に分岐し、元文字の画像化も案内されている
- 実装　文字保持と見た目優先を分け、文字の検索性・リンク・修正反映の可否を事前表示
- 合格　日本語を直した資料を両形式で出力。別アプリで検索・印刷・リンクを照合
- 参照　[PdfHelper.kt:434](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/data/PdfHelper.kt#L434)、[PdfHelper.kt:467](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/data/PdfHelper.kt#L467)、[EditorToolsSheets.kt:1450](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/editor/EditorToolsSheets.kt#L1450)

### U07a

**Acrobat型のPDF編集**　P1　ご要望

- 背景　既存文字修正、フォーム、抽出、注釈が離れている
- 実装　編集対象を枠で示し、文字・画像・ページ整理・フォーム・署名・注釈の道具を選択対象に合わせる。原本を保持し編集コピーを保存
- 合格　テキストPDF、スキャン、縦書き、回転、混在資料で編集可否と保存範囲を明示。未対応時に原稿不変
- 参照　[PdfDirectTextEditor.kt:352](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/data/PdfDirectTextEditor.kt#L352)、[PdfInlineEditOverlay.kt:86](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/editor/PdfInlineEditOverlay.kt#L86)、[EditorDirectory.kt:56](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/editor/EditorDirectory.kt#L56)

### X10

**PDF原本と編集結果を比較**　P1　横断提案

- 背景　編集した文字が他の閲覧環境でどう見えるか不安
- 実装　変更箇所の前後比較、置換フォントと溢れの警告、変更一覧から個別取消
- 合格　日本語の長い置換・埋め込み字体・縦書きで欠けを検知し、原本へ戻れる
- 参照　[PdfDirectTextEditor.kt:605](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/data/PdfDirectTextEditor.kt#L605)、[PdfInlineEditOverlay.kt:86](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/editor/PdfInlineEditOverlay.kt#L86)

### X11

**PDFに左右独立の筆記余白**　P1　横断提案

- 背景　隣に丸ごと1ページは不要な場合もある
- 実装　上下左右の余白量を指定し、選択ページ・奇偶・全体に適用。元のページ寸法でも出力可
- 合格　左利き用の左余白で線を引き、余白あり・なしの印刷範囲を比較
- 参照　[EditorToolsSheets.kt:505](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/editor/EditorToolsSheets.kt#L505)、[EditorViewModel.kt:6221](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/editor/EditorViewModel.kt#L6221)

### F11

**注釈一覧**　P2　既存機能

- 背景　6.6の記録　ページと注釈の移動先を区別。物理タップのテスト対象。
- 実装　ハイライト・付箋・手書き・コメントを原文付きでまとめて表示
- 合格　絞り込みから対象位置へ移動し、戻ると検索語と位置を維持
- 参照　[AnnotationsSidebarPanel.kt](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/editor/AnnotationsSidebarPanel.kt)

### F21

**PDFページ抽出**　P2　既存機能

- 背景　6.6の記録　原本の範囲を注釈付き出力に引き継ぎ、保存するノート順を確認。
- 実装　原本の抽出と注釈込み出力を同画面で選択。ページ番号対応を示す
- 合格　表紙追加済みの資料で原稿3とノート4を識別できる
- 参照　[EditorScreen.kt](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/editor/EditorScreen.kt)

### F32

**PDFフォーム・署名**　P2　既存機能

- 背景　6.6の記録　署名とフォームを切替。欄数を先に表示。
- 実装　入力欄の巡回、未記入一覧、手書きサインと証明書署名の区別
- 合格　日本語の記入値を外部閲覧ソフトで照合。見た目のサインを電子証明と表示しない
- 参照　[V35EditorDialogs.kt](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/editor/V35EditorDialogs.kt)

### F76

**PDF読込**　P2　既存機能

- 背景　6.6の記録　追記ではなく新規作成であることを明確化。
- 実装　PDF取込時に注釈、教材＋メモ、本文編集の用途を選べるように
- 合格　暗号付き・画像・文字資料ごとに可能な操作とページ数を先に表示
- 参照　[ImportReview.kt](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/home/ImportReview.kt)

### F77

**複数PDF一括**　P2　既存機能

- 背景　6.6の記録　結果を成功・未完了に分け、失敗だけ再試行。
- 実装　一括取込で結合・分冊・順番・重複を先に確認
- 合格　一部の資料が失敗しても成功済みを重複させず再開
- 参照　[NotebookListScreen.kt](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/home/NotebookListScreen.kt)

## V7.3　文章・レイアウト・図版（15行）

7.0の文章モードと既存ブロック文書を共通の本文モデルで扱う。

**判定**　日本語IME、長文、段落アンカー、DOCX再取込と旧版複製で意味と順序を照合。

### R32

**文書本文のOffice出力漏れを防ぐ**　P0　コード点検

- 背景　通常DOCX用テキストは認識文字・文字箱・付箋中心。documentBlocksを直接渡していない
- 実装　文書本文、表、チェック項目、手書きを出力モデルに統合し、非対応内容を事前提示
- 合格　文書形式だけに書いた一意の文をWordで検索・編集でき、元文書と段落数を照合
- 参照　[EditorViewModel.kt:9351](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/editor/EditorViewModel.kt#L9351)、[OfficeAndEpubConverter.kt:292](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/data/OfficeAndEpubConverter.kt#L292)、[DocumentEditorView.kt:70](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/editor/DocumentEditorView.kt#L70)

### R16

**文章の高速入力と取消**　P1　コード点検

- 背景　ブロック側の履歴と画面側の保存・履歴の二経路がある
- 実装　日本語の変換確定や貼付単位で履歴をまとめ、保存待ちを集約して終了時に確定
- 合格　変換中のEnter、Ctrl+Z、戻る、回転を繰り返して重複・文字落ちなし
- 参照　[DocumentEditorView.kt:89](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/editor/DocumentEditorView.kt#L89)、[EditorViewModel.kt:6438](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/editor/EditorViewModel.kt#L6438)、[EditorViewModel.kt:6138](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/editor/EditorViewModel.kt#L6138)

### R33

**PPTXの長文を末尾まで渡す**　P1　コード点検

- 背景　通常スライド用の本文を先頭2000文字に制限。図解用PPTXは別経路
- 実装　続きのスライドか発表者ノートへ分割。省略する場合は件数と範囲を提示
- 合格　2001字目以降の固有語、絵文字、改行が出力先で読める
- 参照　[OfficeAndEpubConverter.kt:489](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/data/OfficeAndEpubConverter.kt#L489)、[EditorViewModel.kt:9391](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/editor/EditorViewModel.kt#L9391)、[DiagramBeautifierAndPptxExporter.kt:195](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/data/DiagramBeautifierAndPptxExporter.kt#L195)

### U07b

**Word型の連続本文編集**　P1　ご要望

- 背景　文書形式は見出し・表などのブロック式。キャンバスの文字箱と用途が異なる
- 実装　カーソルで続けて打てる本文、範囲書式、段落、箇条書き、表、改ページ、余白、印刷表示。既存ブロックは移行可能に
- 合格　日本語IMEで長文を打ち、段落をまたぐ選択・貼付・取消・再開・PDF化が成立。旧文書の内容を維持
- 参照　[DocumentEditorView.kt:70](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/editor/DocumentEditorView.kt#L70)、[EditorViewModel.kt:6438](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/editor/EditorViewModel.kt#L6438)、[DocumentMarkdownHelper.kt:10](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/data/DocumentMarkdownHelper.kt#L10)

### X07

**手書きと本文の位置関係**　P1　横断提案

- 背景　改行・文字サイズ変更で添削位置がずれる恐れ
- 実装　線ごとに紙へ固定か段落に追従か選択。アンカー消滅時に保留へ
- 合格　本文に3行追加しても添削の下線が同じ語に残り、図の座標は固定
- 参照　[DocumentEditorView.kt:76](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/editor/DocumentEditorView.kt#L76)、[EditorViewModel.kt:6438](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/editor/EditorViewModel.kt#L6438)

### X08

**日本語本文を仕上げる**　P1　横断提案

- 背景　学習レポートでは原稿の体裁まで確認したい
- 実装　禁則・ルビ・行間・見出し番号・目次・ページ番号・印刷プレビューを段階導入
- 合格　和欧混在、句読点、長いURL、表を含む10ページを印刷して欠けなし
- 参照　[DocumentMarkdownHelper.kt:10](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/data/DocumentMarkdownHelper.kt#L10)、[PdfHelper.kt:512](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/data/PdfHelper.kt#L512)

### X09

**DOCX入出力の段階対応**　P1　横断提案

- 背景　Officeの本文取込と体裁を保つ編集では期待が違う
- 実装　見出し・段落・箇条書き・表・画像を優先し、互換性一覧と未対応要素の原本退避を提供
- 合格　Word側で開き直して修復ダイアログなし。未対応の変更は保存前に通知
- 参照　[OfficeAndEpubConverter.kt:148](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/data/OfficeAndEpubConverter.kt#L148)、[DocumentEditorView.kt:70](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/editor/DocumentEditorView.kt#L70)

### F18

**整列・均等配置**　P2　既存機能

- 背景　6.6の記録　選択なしの全体整列時に対象数を確認してから適用。
- 実装　整列基準を選択範囲・ページ・最後に選んだ物から選択
- 合格　回転物を含む3個の整列が見本どおりで1回で戻せる
- 参照　[EditorToolDialogs.kt](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/editor/EditorToolDialogs.kt)

### F20

**多角形を挿入**　P2　既存機能

- 背景　6.6の記録　既存の輪郭見本に1辺ずつ増減する操作を追加。
- 実装　多角形の頂点・辺数を配置後も修正可能にする
- 合格　五角形の1頂点だけ動かし色・線幅・重なり順を保持
- 参照　[EditorToolDialogs.kt](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/editor/EditorToolDialogs.kt)

### F41

**CAD実寸縮尺**　P2　既存機能

- 背景　6.6の記録　基準線のない仮計算と実測の校正を区別。
- 実装　写真やPDFの既知寸法2点で縮尺を校正
- 合格　倍率変更後も既知寸法と表示値が一致し、未校正なら明示
- 参照　[V40EditorDialogs.kt](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/editor/V40EditorDialogs.kt)

### F43

**図解清書・PPTX図形**　P2　既存機能

- 背景　6.6の記録　既存の清書・PPTX保存の分離を確認。機能一覧から検索可能。
- 実装　図解清書前後を比較し、PPTXで編集できる要素を示す
- 合格　外部ソフトで文字・線・図形の再編集可否がプレビューと一致
- 参照　[EditorToolDialogs.kt](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/editor/EditorToolDialogs.kt)

### F68

**分度器**　P2　既存機能

- 背景　6.6の記録　逆方向の調整を追加し、角度を手で隠さず微調整。
- 実装　角度を数値でも指定し、中心・基準線を図形に吸着
- 合格　30度と120度の内外角を区別して測定・取消できる
- 参照　[CanvasObjectsOverlay.kt](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/editor/CanvasObjectsOverlay.kt)

### F69

**コンパス**　P2　既存機能

- 背景　6.6の記録　中心の円と半径の角丸つまみを区別して拡大。
- 実装　半径固定と円弧の開始・終了点を入力できるようにする
- 合格　定規・コンパス間で距離を引き継ぎ、倍率によらず半径一定
- 参照　[CanvasObjectsOverlay.kt](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/editor/CanvasObjectsOverlay.kt)

### F72

**ドキュメント形式**　P2　既存機能

- 背景　6.6の記録　各段落の移動と削除を1メニューにまとめる。
- 実装　文章中心で開始してもペン注釈とページレイアウトを使えるように
- 合格　旧文書を開き本文追記・手書き・書出・再開で全内容保持
- 参照　[DocumentEditorView.kt](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/editor/DocumentEditorView.kt)

### F81

**Markdown取込**　P2　既存機能

- 背景　6.6の記録　変換見本の範囲を明記し専用アイコンを採用。
- 実装　Markdownの見出し・表・チェック・リンクの変換結果を比較
- 合格　再出力時に日本語、改行、空セル、縦棒を破損しない
- 参照　[ImportReview.kt](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/home/ImportReview.kt)

## V7.4　授業・録音・復習（28行）

安定した参照と出力を前提に教材・音声・暗記をつなぐ。AIは入口と対象表示だけを整理。

**判定**　機内モードで非AIの授業→復習が完走し、答えと個人情報の意図しない公開がない。

### R21

**音声要約の対象範囲**　P1　コード点検

- 背景　音声要約のページは先頭8枚。台本生成時は各本文2500文字、読み上げ用は3900文字の制限もある
- 実装　AI処理は維持し、送信対象のページ数と含まれない要素を事前表示
- 合格　9枚目だけに重要事項がある本を全文処理済みと誤認させない
- 参照　[NotebookListViewModel.kt:1738](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/home/NotebookListViewModel.kt#L1738)、[AudioOverviewManager.kt:32](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/data/AudioOverviewManager.kt#L32)、[AudioOverviewManager.kt:109](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/data/AudioOverviewManager.kt#L109)

### R35

**暗記カード再出力で重複を防ぐ**　P1　コード点検

- 背景　Anki出力時に毎回ランダムな識別子を生成。再取込で同じカードと判定できるか要検証
- 実装　元のカードIDに基づく安定した識別と、新規コピーとして出力する選択肢を用意
- 合格　同じデッキを2回取り込み、更新対象1枚以外の重複・採点の初期化なし
- 参照　[AnkiApkgExporter.kt:154](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/data/AnkiApkgExporter.kt#L154)

### X12

**授業から復習への一連操作**　P1　横断提案

- 背景　手書き、録音、暗記カードが別々に増える
- 実装　選択箇所から出典・時刻付きカードを手動作成し、復習から本文へ復帰
- 合格　通信なしで作成と復習を完走。カードを消しても原稿が残る
- 参照　[ReviewIndex.kt:9](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/data/ReviewIndex.kt#L9)、[AudioSyncManager.kt:1](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/data/AudioSyncManager.kt#L1)

### F22

**電卓**　P2　既存機能

- 背景　6.6の記録　上下・中央を選択。貼り付けた後も式を保持。
- 実装　計算履歴から式・結果・単位を選んで貼り付ける
- 合格　直前の式を再編集し、結果だけを選択箇所へ挿入できる
- 参照　[FloatingCalculatorOverlay.kt](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/editor/FloatingCalculatorOverlay.kt)

### F24

**音声を取り込む**　P2　既存機能

- 背景　6.6の記録　追加先のページと長さを通知。
- 実装　音声の範囲指定、速度、開始位置、ノートへの関連付けをまとめる
- 合格　講義途中の録音を正しいページと秒位置から再生
- 参照　[EditorViewModel.kt](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/editor/EditorViewModel.kt)

### F25

**テープ一括開閉**　P2　既存機能

- 背景　6.6の記録　履歴にもテープを開くか隠すかと件数を表示。
- 実装　現在のページ・選択範囲・全冊を分け、一時的に答えを見る操作を追加
- 合格　指を離せば隠れ、出力前にも公開状態を確認できる
- 参照　[EditorDirectory.kt](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/editor/EditorDirectory.kt)

### F27

**タイムラプス**　P2　既存機能

- 背景　6.6の記録　保存形式の差を案内。白紙なら必要な条件を表示。
- 実装　対象時間、ページ、速度、非公開部分を試写して選択
- 合格　途中取消で不完全な動画が通常の成功一覧に残らない
- 参照　[EditorAdvancedSheets.kt](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/editor/EditorAdvancedSheets.kt)

### F28

**外部発表ミラー**　P2　既存機能

- 背景　6.6の記録　接続画面名・投影ページ・停止操作を手元に表示。
- 実装　発表者だけのメモと観客側の表示内容を並べて確認
- 合格　外部画面に設定、答え、通知や別冊が映らず、切断後に元へ戻る
- 参照　[EditorScreen.kt](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/editor/EditorScreen.kt)

### F29

**Gemini AIスタジオ**　P2　既存機能

- 背景　6.6の記録　入口で用途を案内。AI処理は維持。
- 実装　AIスタジオの送信対象と通信の必要性を入口で説明
- 合格　既存のモデル、プロンプト、生成結果は変えず、取消時は送信なし
- 参照　[EditorDirectory.kt](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/editor/EditorDirectory.kt)

### F30

**AIサイドパネル**　P2　既存機能

- 背景　6.6の記録　共通パネルに幅選択を追加。閉じる・最小化・再開を維持。
- 実装　AIパネルに参照ページと編集中ページの違いを表示
- 合格　ページを移動しても依頼元が分かり、未送信の入力を保つ
- 参照　[EditorDock.kt](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/editor/EditorDock.kt)

### F31

**関数グラフ**　P2　既存機能

- 背景　6.6の記録　改行で複数式を入力。従来の区切り記号も使用可能。
- 実装　グラフの軸・定義域・交点を配置後に再編集
- 合格　式修正後もグラフ位置を維持し、描画不能な区間を説明
- 参照　[V35EditorDialogs.kt](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/editor/V35EditorDialogs.kt)

### F36

**動画講義学習**　P2　既存機能

- 背景　6.6の記録　リンク入力と端末から選ぶ操作を区別。
- 実装　講義動画の時刻付きメモと区間リピートを付ける
- 合格　メモから元動画の該当時刻へ戻れ、別画面往復でも維持
- 参照　[VideoPlayerDialog.kt](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/editor/VideoPlayerDialog.kt)

### F37

**筆順インク再生**　P2　既存機能

- 背景　6.6の記録　対象、進捗率と停止操作を表示。
- 実装　筆順再生に速度、シーク、ページ範囲を追加
- 合格　停止位置から再生し直しても元の線の時刻は変化しない
- 参照　[EditorScreen.kt](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/editor/EditorScreen.kt)

### F38

**カレンダー連携**　P2　既存機能

- 背景　6.6の記録　開始日時と長さを入力し、終了日時を確認。
- 実装　登録前に予定の差分・対象カレンダーと重複を提示
- 合格　同じ試験を再登録しても重複せず、権限拒否から復帰できる
- 参照　[V35EditorDialogs.kt](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/editor/V35EditorDialogs.kt)

### F39

**AIスタジオ・プロ書出し**　P2　既存機能

- 背景　6.6の記録　作図とファイル出力をタブに分け、入口ごとに初期タブを変更。
- 実装　生成とファイル出力を分類し、用途別の形式を示す
- 合格　生成処理を変えず書出だけを検索・実行できる
- 参照　[V35EditorDialogs.kt](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/editor/V35EditorDialogs.kt)

### F42

**STEM数式・化学・単位**　P2　既存機能

- 背景　6.6の記録　タップ挿入できる入力例の絞り込みを一括解除。
- 実装　入力例、単位、桁数、途中式を見比べられるようにする
- 合格　単位不一致に理由を示し入力を保持。値だけ・式ごとを選べる
- 参照　[V40EditorDialogs.kt](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/editor/V40EditorDialogs.kt)

### F44

**A4タイルPDF・Anki(.apkg)**　P2　既存機能

- 背景　6.6の記録　分割印刷枚数・カード数を要求時だけ集計。
- 実装　A4分割印刷と暗記カード出力を別の検索項目にする
- 合格　印刷は重なり・枚数、カードは表裏・重複・画像を出力前に確認できる
- 参照　[V40EditorDialogs.kt](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/editor/V40EditorDialogs.kt)

### F60

**録音を開始**　P2　既存機能

- 背景　6.6の記録　停止後に保存先のノートと開始ページを通知。
- 実装　録音中マークを全モード共通にし、一時停止・しおりを近くに置く
- 合格　着信・画面消灯・空き容量不足でも終了理由と保存位置が分かる
- 参照　[EditorViewModel.kt](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/editor/EditorViewModel.kt)

### F61

**音声同期・AIページ分析**　P2　既存機能

- 背景　6.6の記録　重複する案内を除き、空のとき録音と取込を先に表示。
- 実装　音声の波形と線の時刻を結び、筆跡をタップして再生
- 合格　該当発言の少し前から再生でき、既存のAI分析処理を変更しない
- 参照　[EditorToolsSheets.kt](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/editor/EditorToolsSheets.kt)

### F62

**集中タイマー・環境音**　P2　既存機能

- 背景　6.6の記録　開始・停止をモードや音より先に配置。
- 実装　集中中の通知、休憩、環境音の終了をまとめて管理
- 合格　途中終了・着信・アプリ終了後にも音が意図せず残らない
- 参照　[EditorToolsSheets.kt](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/editor/EditorToolsSheets.kt)

### F63

**マインドマップ**　P2　既存機能

- 背景　6.6の記録　最初の項目と枝の追加で操作名を切替。
- 実装　マップの枝から出典を開く。消えた原稿は再接続可能に
- 合格　元ページ削除で先頭へ誤移動せず、復元後は同じ枝から開ける
- 参照　[EditorNextGenPanels.kt](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/editor/EditorNextGenPanels.kt)

### F64

**暗記メモ**　P2　既存機能

- 背景　6.6の記録　メモの行き先と下書きの扱いを案内。
- 実装　暗記の今日・苦手・保留別一覧と最後の採点の取消
- 合格　誤採点を1回戻し次回期日と件数を復元できる
- 参照　[EditorNextGenPanels.kt](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/editor/EditorNextGenPanels.kt)

### F65

**リアルタイム文字起こし・AI要約**　P2　既存機能

- 背景　6.6の記録　準備中・録音中・停止を区別。AI処理は維持。
- 実装　録音中・認識中・要約中・通信待ちを別表示
- 合格　通信停止時に原音と確定済み文字を残し、既存AIの挙動は維持
- 参照　[EditorNextGenPanels.kt](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/editor/EditorNextGenPanels.kt)

### F73

**音声録音ノート**　P2　既存機能

- 背景　6.6の記録　録音タグの空ノートで開始ボタンを提示。自動録音はしない。
- 実装　録音から作成時に保存先と最初のページを確定
- 合格　権限拒否や即取消で空ノートを意図せず増やさない
- 参照　[EditorScreen.kt](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/editor/EditorScreen.kt)

### F75

**デジタルダイアリー**　P2　既存機能

- 背景　6.6の記録　範囲外の年への移動を無効化し、対応年を明記。
- 実装　年度始まり・週始まりと休講日を指定する
- 合格　月末・うるう日・年度越えのリンクが正しい
- 参照　[HomeExtraSheets.kt](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/home/HomeExtraSheets.kt)

### F85

**AI音声要約**　P2　既存機能

- 背景　6.6の記録　作成入口で対象選択と用途を案内。AI処理は維持。
- 実装　音声要約で読み上げる資料と除外ページの一覧を確認
- 合格　先頭8枚と本文の対象範囲を確認し、意図しない送信を取消可能
- 参照　[ActionCatalog.kt](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/ActionCatalog.kt)

### F86

**引用AI検索**　P2　既存機能

- 背景　6.6の記録　引用の絵を採用。検索対象の案内を維持。
- 実装　引用を原文・生成説明・出典に分けて表示
- 合格　原文にジャンプでき、削除済み引用は再参照が必要と分かる
- 参照　[HomeExtraSheets.kt](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/home/HomeExtraSheets.kt)

### X13

**今日の学習量と復習負担の調節**　P2　横断提案

- 背景　復習が溜まると着手しづらい
- 実装　5分・10分・全件の開始口と再開地点を用意。期限超過と未学習を区分
- 合格　中断後は次の未採点カードから再開し、未着手に採点が付かない
- 参照　[HomeExtraSheets.kt:213](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/home/HomeExtraSheets.kt#L213)、[FsrsScheduler.kt:1](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/data/FsrsScheduler.kt#L1)

## V7.5　長期運用と端末連携（14行）

同期・ロックの調査は7.0から並行。消失や誤公開を再現した項目は版を待たず最優先で修正。

**判定**　スマホ・タブレット実機、別回線、長期離脱、同時編集、再接続、復元の証跡を残す。

### F33

**バージョン履歴**　P0　既存機能

- 背景　6.6の記録　保存時との枚数・変更ページ・戻るページ数を表示。保存済みのページ情報と筆跡等を比較。
- 実装　同期世代、端末内スナップショット、バックアップを統合表示
- 合格　任意の版を別冊へ復元し、添付を含む差分と欠落を表示
- 参照　[V35EditorDialogs.kt](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/editor/V35EditorDialogs.kt)

### R23

**大量削除後の長期オフライン復帰**　P0　コード点検

- 背景　削除記録は本とフォルダ各500件に制限。古い端末復帰時の判定を要検証
- 実装　整理世代と端末の既読情報で安全性を確認し、不明な差分は隔離
- 合格　501件以上削除後に古い端末を戻し、意図しない復活も未送信分の消失もない
- 参照　[NotebookRepository.kt:2443](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/data/NotebookRepository.kt#L2443)、[VaultPlanner.kt:169](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/data/VaultPlanner.kt#L169)

### R25

**遅れて届いた枝と同時整理**　P0　コード点検

- 背景　分岐・複数基準では自動削除が止まる。整理済みの親を参照する変更は合流に支援が必要
- 実装　双方を保全し、統合候補の差分確認・再接続・復旧コピーを提示
- 合格　2台が同時に基準を作成、3台目が整理後に古い変更を送信。全編集を回収し再同期可
- 参照　[FolderStorage.kt:91](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/data/FolderStorage.kt#L91)、[FolderStorage.kt:124](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/data/FolderStorage.kt#L124)、[FolderVault.kt:70](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/data/FolderVault.kt#L70)

### R34

**端末履歴からの復元に添付も残す**　P0　コード点検

- 背景　端末履歴は最大15件でページ配下のJSON・線を保存。別管理の添付を後日復元できるか要検証
- 実装　全復元候補の参照を回収処理に渡し、復元前に不足するメディアを点検
- 合格　画像や背景を削除→自動整理→過去版を別冊に復元。画像・PDF・音声も照合し欠落を黙認しない
- 参照　[SnapshotHistoryManager.kt:23](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/data/SnapshotHistoryManager.kt#L23)、[SnapshotHistoryManager.kt:57](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/data/SnapshotHistoryManager.kt#L57)、[MediaGarbageCollector.kt:1](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/data/MediaGarbageCollector.kt#L1)

### X17

**同期状態を利用者の言葉に**　P0　横断提案

- 背景　端末保存と他端末での受信は異なる
- 実装　ローカル保存・送信待ち・保存先に書込・別端末確認・競合を分け、時刻と次の操作を表示
- 合格　別Wi-Fiの実機2台で画面消灯、再起動、権限喪失を試し、受信前に完了と表示しない
- 参照　[SingleFileSync.kt:910](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/data/SingleFileSync.kt#L910)、[FileSyncDialog.kt:65](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/home/FileSyncDialog.kt#L65)

### X18

**ロックと外部持出しの境界**　P0　横断提案

- 背景　画面ロックと同期データの保護は別。共有範囲を誤解し得る
- 実装　出力、Web、ウィジェット、通知、検索、直近、ミラーの公開範囲を一覧化。暗号化保管は既存ライブラリで別途設計
- 合格　施錠直後と再起動時に本文・表紙・タイトルの露出を経路別確認。既存データを無断変換しない
- 参照　[NotebookVisibility.kt:1](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/data/NotebookVisibility.kt#L1)、[FileSyncDialog.kt:54](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/home/FileSyncDialog.kt#L54)、[LocalHttpMirrorServer.kt:1](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/data/LocalHttpMirrorServer.kt#L1)

### R24

**長期利用で管理情報が増える**　P1　コード点検

- 背景　新基準に過去のIDを累積し、管理データは16MiBで作成を見送る
- 実装　世代別の必要時参照と上限接近の通知。旧世代の照合情報を検証しながら移行
- 合格　10万世代と上限直前・超過を計測。古い端末との照合を壊さず保留理由を表示
- 参照　[FolderStorage.kt:180](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/data/FolderStorage.kt#L180)、[FolderCheckpoint.kt:7](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/data/FolderCheckpoint.kt#L7)

### R26

**作成端末が戻らない場合**　P1　コード点検

- 背景　基準を作った端末以外では整理を完了できない。1台利用時も保留
- 実装　待ち理由・確認端末・期限を表示。引継ぎは別バックアップの復元検証と明示操作を条件にする
- 合格　端末紛失・機種変更・単独利用で勝手に削除しない。引継ぎ手順を完走可
- 参照　[FolderStorage.kt:124](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/data/FolderStorage.kt#L124)、[FileSyncDialog.kt:65](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/home/FileSyncDialog.kt#L65)

### R27

**容量の内訳と通信コスト**　P1　コード点検

- 背景　索引上限と同期本体は別。基準の再作成時は添付もまとまって移動
- 実装　クラウド・端末・一時領域を別に集計し、大きい転送の見積、Wi-Fi待ち、空き容量不足の案内を出す
- 合格　大容量PDFを含む再構成前に必要容量が分かり中断・再開可能
- 参照　[FolderCheckpoint.kt:80](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/data/FolderCheckpoint.kt#L80)、[FolderStorage.kt:165](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/data/FolderStorage.kt#L165)

### F47

**E-Ink高コントラスト**　P2　既存機能

- 背景　6.6の記録　白黒の適用と反転の違いを説明モード外でも表示。
- 実装　E-Ink向けにアニメーション、階調、ページ更新頻度をまとめて試す
- 合格　実機で残像、ページ送り、ペン追従を記録し標準表示へ戻せる
- 参照　[EditorDirectory.kt](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/editor/EditorDirectory.kt)

### F66

**目に優しい温色フィルタ**　P2　既存機能

- 背景　6.6の記録　強さの隣からフィルタを切替。
- 実装　時間帯ごとの温色・明るさを見本とともに設定
- 合格　画面だけに適用し、PDF・共有画像・外部表示への影響を事前表示
- 参照　[EditorAdvancedSheets.kt](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/editor/EditorAdvancedSheets.kt)

### F83

**メール取込 (.eml/IMAP)**　P2　既存機能

- 背景　6.6の記録　ファイルと受信箱接続のタブを明示。
- 実装　メールの対象期間、添付、重複、送信者の範囲を確認して取り込む
- 合格　同じメールを2度選んでも重複せず、接続解除後に自動取得しない
- 参照　[V40HomeDialogs.kt](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/home/V40HomeDialogs.kt)

### F87

**ウォッチ音声同期**　P2　既存機能

- 背景　6.6の記録　手動取込の用語を整理。最終取込時刻と失敗時の再試行を維持。
- 実装　腕時計側の送信待ち・転送中・端末保存済みの段階を分ける
- 合格　実機再接続で同じ録音が重複せず、失敗箇所から再試行
- 参照　[V35HomeDialogs.kt](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/home/V35HomeDialogs.kt)

### F88

**画面オフ・常駐メモ**　P2　既存機能

- 背景　6.6の記録　画面オフと重ねて表示を切替。必要な権限だけ案内。
- 実装　画面オフと常駐メモの保存先・破棄・再試行の操作を統一
- 合格　ロック中に他のノートが見えず、保存失敗しても原稿を回収
- 参照　[V35HomeDialogs.kt](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/home/V35HomeDialogs.kt)

## V7.6　Windows・MSI（6行）

7.0から形式検証とペン試作を開始。7.5の同期判定を共有し、読み取り→複製への編集→同期→公開の順。

**判定**　実ペンPCでAndroidとの往復、署名、更新中断、修復、アンインストール後の原本保全が合格。

### X19

**AndroidとWindowsの読書き契約**　P0　横断提案

- 背景　別実装で未知項目や線の情報が消える危険
- 実装　7.0から共通サンプルと互換仕様を整備。未知属性は保存し、非対応版は複製か読取専用
- 合格　両OSで10往復し、座標、時刻、筆圧、レイヤー、PDFハッシュ、本文、メモIDが一致
- 参照　[VaultFile.kt:35](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/data/VaultFile.kt#L35)、[StrokeSerialization.kt:27](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/data/StrokeSerialization.kt#L27)、[FolderCheckpoint.kt:1](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/data/FolderCheckpoint.kt#L1)

### X21

**MSI更新・復旧と配布**　P0　横断提案

- 背景　導入成功だけでは長期運用できない
- 実装　署名・タイムスタンプ、管理者有無、オフライン依存物、修復・更新の失敗時ロールバック、データ保全を検証
- 合格　新規導入→旧版から更新→故意に中断→修復→削除→再導入の全段階でノート原本が一致
- 参照　[README.md:1](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/companion-web/README.md#L1)

### U09

**ペン対応Windows版MSI**　P1　ご要望

- 背景　WebコンパニオンはAndroid接続が中心。単独利用できるWindows版が必要
- 実装　Windows 11のx64を先行しARM64も計画。オフライン作成・編集、筆圧、消しゴム、PDF、本文、同じ同期形式、署名付きMSIを段階提供
- 合格　Androidが停止中でも作成・保存・再開。実ペンで往復編集し、上書き更新とアンインストールで個人データ維持
- 参照　[README.md:1](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/companion-web/README.md#L1)、[LocalHttpMirrorServer.kt:1](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/data/LocalHttpMirrorServer.kt#L1)

### X20

**Windowsのペン・キーボード・高DPI**　P1　横断提案

- 背景　タッチPCではマウスとペンが混在
- 実装　Windows標準ペン入力、指パン、後端消し、ホバー、右クリック、Ctrlキー操作、複数窓、ドラッグ取込
- 合格　実ペンPCで100～200%表示、異なるDPIのモニタ間、スリープ復帰後も座標ずれと二重入力なし
- 参照　[README.md:1](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/companion-web/README.md#L1)

### F45

**共同編集・ミラー・PC連携**　P2　既存機能

- 背景　6.6の記録　閲覧専用を既定に変更し、リンクの権限をサーバー側でも確認。
- 実装　閲覧・コメント・編集権限、参加中の人、接続終了を一か所に集約
- 合格　切断後は新しい反映が止まり、編集中の内容は端末側で回収可能
- 参照　[V40EditorDialogs.kt](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/editor/V40EditorDialogs.kt)

### F89

**E-Ink / PC・Web連携**　P2　既存機能

- 背景　6.6の記録　表示とPC接続の入口を分け、サーバー待受状態を明示。
- 実装　PCブラウザ接続とWindowsアプリ、E-Ink設定を別の入口にする
- 合格　接続不要の作業とAndroid側の起動が必要な作業を選択前に判別
- 参照　[V40HomeDialogs.kt](https://github.com/naisanankuru135-max/mynote/blob/a9a74fd9a4ddab42c166796884a0eb3569e21081/app/src/main/kotlin/com/mynote/app/ui/home/V40HomeDialogs.kt)
