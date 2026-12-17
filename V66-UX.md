# MyNote 6.6.0　操作の見直し

6.5.1 のレビューに対応した記録。C は画面をまたぐ課題 33 項目、F は編集 69 件と作成・取り込み 20 件の入口。
同じ修正が複数行に対応する。件数は対応表の行数で、テスト数や個別の不具合数とは異なる。

## ユーザー目線での判断

- 授業で書きながらペンを持ち替える場面では、アイコンの位置とタップ領域を優先。狭い画面では、登録したペンのうち省略したものを道具メニューにも出す。
- ページを渡すときには範囲と答えの表示を優先。元の PDF のページに対応するノートページを特定できなければ選び直す。出力時に閉じるテープは視覚上のカバーであり、機密情報の墨消しには使えない。
- 比較や出力枚数の確認は必要なときだけ行う。ペン入力や画面描画のたびにファイルを読み直さない。AI は既存の処理を維持し、入口と周辺表示を対象とした。
- 共有リンクは閲覧から開始する。リンクを再発行すると古いリンクは使えなくなる。ローカル HTTP のため、信頼できるネットワークで使用する。

## 検証の範囲

- Editing66Test で旧設定、消去幅、選択出力、復元、権限、バー幅、テープ設定を検査。PageDisplayTest で小画面の操作位置と選択 PDF の出力オプションを検査。
- 端末依存のスタイラスボタン、Google のスキャナ、カレンダー、外部画面、ウォッチとの通信は、実際の対応機器を使った確認が必要。見本は縮小表示。全端末の操作性や速度は計測していない。
- 「既存」は該当の挙動を以前から備えているため維持した項目。「変更」は実装または操作の案内を変更した項目。前回の提案から具体化した内容は各行の通り。

## 共通課題　33件

| ID | 対象 | 対応 | 内容 | 実装 |
|---|---|---|---|---|
| C01 | 消す幅を大きくしたのに細くなる | 変更 | 詳細・バー・消去処理を1〜60dpに統一。古い未指定値はプリセットを使用。 | [NotebookModels.kt](app/src/main/kotlin/com/mynote/app/data/NotebookModels.kt#L107) |
| C02 | 「描画」なのに指で書けない | 変更 | 指の4モードをホームと編集で共有。従来のペン専用＋描画は移動として表示。 | [NotebookListScreen.kt](app/src/main/kotlin/com/mynote/app/ui/home/NotebookListScreen.kt#L3656) |
| C03 | 抽出範囲が注釈付き出力に引き継がれない | 変更 | 元ファイルとページ番号で照合。欠落と重複は一覧へ、保存とDrive送信は同じ選択を使用。 | [EditorScreen.kt](app/src/main/kotlin/com/mynote/app/ui/editor/EditorScreen.kt#L4037) |
| C04 | 暗記の答えが出力に写り得る | 変更 | PNGとPDFで設定を分け、選択出力もテープを閉じて初期化。任意で先頭の見本を表示。 | [EditorToolsSheets.kt](app/src/main/kotlin/com/mynote/app/ui/editor/EditorToolsSheets.kt#L1435) |
| C05 | 共同編集リンクの初期値が編集可 | 変更 | 初期は閲覧専用。サーバーでもノート、パスワード認証、編集権限を検査し、再発行で旧リンクを失効。 | [V40EditorDialogs.kt](app/src/main/kotlin/com/mynote/app/ui/editor/V40EditorDialogs.kt#L651) |
| C06 | 複数削除をまとめて戻しにくい | 変更 | 直前に削除した複数ページを1回で元の位置に復元。個別復元も維持。 | [PageOrganizer.kt](app/src/main/kotlin/com/mynote/app/ui/editor/PageOrganizer.kt#L53) |
| C07 | 画面上部に下向きの印が3つ並ぶ | 変更 | タブに専用の絵、ページ操作にグリッドの絵。番号から直接ジャンプ。 | [EditorHeader.kt](app/src/main/kotlin/com/mynote/app/ui/editor/EditorHeader.kt#L123) |
| C08 | ページのメニューに目的が混在 | 変更 | ページ操作と全体操作を区切り、簡易時にタブ切替の重複を解消。既存の直通操作を維持。 | [EditorHeader.kt](app/src/main/kotlin/com/mynote/app/ui/editor/EditorHeader.kt#L157) |
| C09 | 360dpで投げ縄が端で切れる | 変更 | 狭い簡易バーを絵で統一。投げ縄まで7枠を確保。ほかの道具は一覧にも残す。 | [EditorScreen.kt](app/src/main/kotlin/com/mynote/app/ui/editor/EditorScreen.kt#L4659) |
| C10 | わずかな幅の差で赤が消える | 変更 | 外側の余白を調整し358dpでも7枠。省略したペンは通常バーの道具メニューから選択。 | [PenRail.kt](app/src/main/kotlin/com/mynote/app/ui/editor/PenRail.kt#L252) |
| C11 | ダブルタップの1回目が別操作になる | 変更 | ダブルタップ有効時だけ選択中の再タップを保留し、ペンの切替は即時反映。 | [EditorScreen.kt](app/src/main/kotlin/com/mynote/app/ui/editor/EditorScreen.kt#L4450) |
| C12 | 消しゴムにすると隣のボタンが動く | 変更 | 通常と縮小の簡易バーで再タップにより調整。選択後も同じ幅で状態表示。 | [EditorScreen.kt](app/src/main/kotlin/com/mynote/app/ui/editor/EditorScreen.kt#L4529) |
| C13 | ＋から何が出るか予測できない | 変更 | ＋を調整アイコンに変更。挿入を先頭に残し、道具の一覧を区別。 | [EditorScreen.kt](app/src/main/kotlin/com/mynote/app/ui/editor/EditorScreen.kt#L4644) |
| C14 | 色や幅だけ変えたいのに設定が長い | 変更 | 試し線の直下から任意色と太さを変更。ペン名の常時表示なし。 | [EditorScreen.kt](app/src/main/kotlin/com/mynote/app/ui/editor/EditorScreen.kt#L2929) |
| C15 | ペンの並べ替えと横送りが同じ方向 | 変更 | 横送りと並べ替えを区別。本数と制限を表示。読み上げ用左右移動を維持。 | [PenRail.kt](app/src/main/kotlin/com/mynote/app/ui/editor/PenRail.kt#L201) |
| C16 | 画面端の操作が同じ場所を取り合う | 変更 | 縦・片手バーの占有幅を左右別に考慮し、再開ボタンを中央上へ。 | [EditorScreen.kt](app/src/main/kotlin/com/mynote/app/ui/editor/EditorScreen.kt#L2617) |
| C17 | パネル幅の変え方が見つけにくい | 変更 | ドラッグに加え幅の選択と標準への復帰。全画面と最小化も維持。 | [EditorDock.kt](app/src/main/kotlin/com/mynote/app/ui/editor/EditorDock.kt#L101) |
| C18 | 目的の道具までに同じ項目を何度も見る | 変更 | 履歴から固定済みを除外。固定を先頭4件に絞り、全件と編集には直接移動。 | [EditorDirectory.kt](app/src/main/kotlin/com/mynote/app/ui/editor/EditorDirectory.kt#L368) |
| C19 | 星の変更で並びが変わり見失う | 変更 | 固定解除を取り消し、上下の移動で順序を保存。初期化は編集時だけ表示。 | [EditorDirectory.kt](app/src/main/kotlin/com/mynote/app/ui/editor/EditorDirectory.kt#L351) |
| C20 | 設定内の言葉から直接探せない | 変更 | 設定内部の検索語を追加。筆圧、幅、見開き、片手、左利きなどに移動して強調。 | [EditorAdvancedSheets.kt](app/src/main/kotlin/com/mynote/app/ui/editor/EditorAdvancedSheets.kt#L903) |
| C21 | 試して戻ると探し直しになる | 変更 | 機能一覧を開き直したとき、同じノートの検索、分類、位置を復元。 | [EditorScreen.kt](app/src/main/kotlin/com/mynote/app/ui/editor/EditorScreen.kt#L3611) |
| C22 | 押すと即実行か、設定が開くか分からない | 変更 | 即時操作に実行、次画面に矢印、切替に現在値を表示。履歴の録音は状態に応じて更新。 | [EditorDirectory.kt](app/src/main/kotlin/com/mynote/app/ui/editor/EditorDirectory.kt#L259) |
| C23 | 今使えない道具も同じ見え方 | 変更 | 白紙での再生、元PDFなしでの抽出、移動履歴なしなどを事前に判定。 | [EditorDirectory.kt](app/src/main/kotlin/com/mynote/app/ui/editor/EditorDirectory.kt#L251) |
| C24 | 目的別の入口から同じ長い設定が開く | 変更 | ペン・指から消しゴムとページ表示を独立させ、直接移動できるように変更。 | [EditorAdvancedSheets.kt](app/src/main/kotlin/com/mynote/app/ui/editor/EditorAdvancedSheets.kt#L939) |
| C25 | 消しゴムの細かな設定がペン側にある | 変更 | 消す対象・筆圧・幅・こする感度を同じ設定から変更。 | [EditorAdvancedSheets.kt](app/src/main/kotlin/com/mynote/app/ui/editor/EditorAdvancedSheets.kt#L950) |
| C26 | 蛍光ペンの補正が二重 | 変更 | 蛍光ペンの補正をなし・横だけ・縦と横の3択に統一。 | [EditorToolsSheets.kt](app/src/main/kotlin/com/mynote/app/ui/editor/EditorToolsSheets.kt#L1968) |
| C27 | バーを動かす設定が消える | 変更 | 位置が固定される理由と解除操作を表示。 | [EditorAdvancedSheets.kt](app/src/main/kotlin/com/mynote/app/ui/editor/EditorAdvancedSheets.kt#L1059) |
| C28 | 設定の見本が実際のバーと違う | 変更 | 登録ペンで見本を描画。バーの初期化で説明モードを変更しない。 | [WorkspaceOptions.kt](app/src/main/kotlin/com/mynote/app/ui/editor/WorkspaceOptions.kt#L101) |
| C29 | 集中時にペンを残す設定が効かないように見える | 変更 | 自動集中・手動集中・録音中の違いを設定に明記。 | [EditorAdvancedSheets.kt](app/src/main/kotlin/com/mynote/app/ui/editor/EditorAdvancedSheets.kt#L1039) |
| C30 | 変更した設定が保存済みか迷う | 変更 | ホーム設定の保存状態と入力エラーを見出しにも表示。編集設定は即時反映を明示。 | [NotebookListScreen.kt](app/src/main/kotlin/com/mynote/app/ui/home/NotebookListScreen.kt#L3648) |
| C31 | 固定優先のチェックと実際の順がずれる | 変更 | 最近順で固定を適用しない理由を表示。絞り込み時に有効な並びを表示。 | [NotebookListScreen.kt](app/src/main/kotlin/com/mynote/app/ui/home/NotebookListScreen.kt#L630) |
| C32 | 作成先と作る種類を同時に把握しにくい | 変更 | 右下の＋を維持。作成先の末尾と全文切替、用途別アイコン、文字拡大時の列数調整。 | [HomeExtraSheets.kt](app/src/main/kotlin/com/mynote/app/ui/home/HomeExtraSheets.kt#L129) |
| C33 | バックアップと持ち出しの形式が分かりにくい | 変更 | 同期、素材移行、1冊のバックアップを目的に応じて表示。 | [NotebookListScreen.kt](app/src/main/kotlin/com/mynote/app/ui/home/NotebookListScreen.kt#L3777) |

## 機能別　89件

| ID | 対象 | 対応 | 内容 | 実装 |
|---|---|---|---|---|
| F01 | ノート内検索・置換 | 変更 | 置換対象ごとに変更後の抜粋を表示。空になる部分を明示。 | [EditorAdvancedSheets.kt](app/src/main/kotlin/com/mynote/app/ui/editor/EditorAdvancedSheets.kt#L218) |
| F02 | 集中モード | 変更 | 自動で隠した場合との違いと戻り方を明記。 | [EditorAdvancedSheets.kt](app/src/main/kotlin/com/mynote/app/ui/editor/EditorAdvancedSheets.kt#L1039) |
| F03 | タイトル・タグ | 変更 | 既存タグを押して追加・解除。ロック済みノートを候補から除外。 | [EditorAdvancedSheets.kt](app/src/main/kotlin/com/mynote/app/ui/editor/EditorAdvancedSheets.kt#L1157) |
| F04 | 用紙・質感 | 変更 | 標準用紙の適用枚数を紙の見本と一緒に確認。 | [EditorAdvancedSheets.kt](app/src/main/kotlin/com/mynote/app/ui/editor/EditorAdvancedSheets.kt#L1184) |
| F05 | スタンプ・貼り付け | 変更 | 貼り付け履歴をスタンプより先に表示。 | [EditorAdvancedSheets.kt](app/src/main/kotlin/com/mynote/app/ui/editor/EditorAdvancedSheets.kt#L1237) |
| F06 | ペン・指・ページ表示 | 変更 | 実際の指動作を4択で表示。専用設定への入口も整備。 | [EditorAdvancedSheets.kt](app/src/main/kotlin/com/mynote/app/ui/editor/EditorAdvancedSheets.kt#L6) |
| F07 | ツールバー・操作設定 | 変更 | 固定をその場で解除し縦横別の位置を変更。 | [EditorAdvancedSheets.kt](app/src/main/kotlin/com/mynote/app/ui/editor/EditorAdvancedSheets.kt#L1059) |
| F08 | 利き手・画面表示 | 変更 | 片手バーの側と、利き手別配置を一緒に確認。 | [EditorAdvancedSheets.kt](app/src/main/kotlin/com/mynote/app/ui/editor/EditorAdvancedSheets.kt#L1085) |
| F09 | 感度・温色・音量 | 変更 | 温色の強さと適用スイッチ、こすって消す感度を整理。 | [EditorAdvancedSheets.kt](app/src/main/kotlin/com/mynote/app/ui/editor/EditorAdvancedSheets.kt#L1099) |
| F10 | ペンのボタン割り当て | 変更 | ボタンの番号を試せる検出枠を追加。対応端末が必要。 | [EditorAdvancedSheets.kt](app/src/main/kotlin/com/mynote/app/ui/editor/EditorAdvancedSheets.kt#L1105) |
| F11 | 注釈一覧 | 変更 | ページと注釈の移動先を区別。物理タップのテスト対象。 | [AnnotationsSidebarPanel.kt](app/src/main/kotlin/com/mynote/app/ui/editor/AnnotationsSidebarPanel.kt#L252) |
| F12 | 2ノート分割表示 | 変更 | 2冊目の編集領域を色枠とタイトルで区別。 | [EditorScreen.kt](app/src/main/kotlin/com/mynote/app/ui/editor/EditorScreen.kt#L288) |
| F13 | クイックアクセス | 変更 | 絞り込み後の件数と解除を表示。 | [EditorDock.kt](app/src/main/kotlin/com/mynote/app/ui/editor/EditorDock.kt#L191) |
| F14 | 拡大鏡 | 変更 | 見出しをドラッグして縦横に移動。矢印も維持。 | [EditorAdvancedSheets.kt](app/src/main/kotlin/com/mynote/app/ui/editor/EditorAdvancedSheets.kt#L486) |
| F15 | 90°回転 | 変更 | 回転方向・対象ページ・角度を表示。 | [EditorDirectory.kt](app/src/main/kotlin/com/mynote/app/ui/editor/EditorDirectory.kt#L136) |
| F16 | 画像・SVG挿入 | 変更 | 大きさと横位置に追従する見本。最終配置はページ内に収めるため補正あり。 | [ImagePlacement.kt](app/src/main/kotlin/com/mynote/app/ui/editor/ImagePlacement.kt#L43) |
| F17 | 書類スキャン | 変更 | 同一ページ配置に加え、ページ式では1枚ずつ次のページに挿入。 | [ImagePlacement.kt](app/src/main/kotlin/com/mynote/app/ui/editor/ImagePlacement.kt#L48) |
| F18 | 整列・均等配置 | 変更 | 選択なしの全体整列時に対象数を確認してから適用。 | [EditorToolDialogs.kt](app/src/main/kotlin/com/mynote/app/ui/editor/EditorToolDialogs.kt#L97) |
| F19 | 定規を表示 | 変更 | 角度を戻す操作と固定状態を区別。 | [CanvasObjectsOverlay.kt](app/src/main/kotlin/com/mynote/app/ui/editor/CanvasObjectsOverlay.kt#L1312) |
| F20 | 多角形を挿入 | 変更 | 既存の輪郭見本に1辺ずつ増減する操作を追加。 | [EditorToolDialogs.kt](app/src/main/kotlin/com/mynote/app/ui/editor/EditorToolDialogs.kt#L83) |
| F21 | PDFページ抽出 | 変更 | 原本の範囲を注釈付き出力に引き継ぎ、保存するノート順を確認。 | [EditorScreen.kt](app/src/main/kotlin/com/mynote/app/ui/editor/EditorScreen.kt#L4037) |
| F22 | 電卓 | 変更 | 上下・中央を選択。貼り付けた後も式を保持。 | [FloatingCalculatorOverlay.kt](app/src/main/kotlin/com/mynote/app/ui/editor/FloatingCalculatorOverlay.kt#L297) |
| F23 | Google検索・ミニブラウザ | 変更 | URLと画像の違いを操作名で表示。 | [EditorAdvancedSheets.kt](app/src/main/kotlin/com/mynote/app/ui/editor/EditorAdvancedSheets.kt#L657) |
| F24 | 音声を取り込む | 変更 | 追加先のページと長さを通知。 | [EditorViewModel.kt](app/src/main/kotlin/com/mynote/app/ui/editor/EditorViewModel.kt#L5227) |
| F25 | テープ一括開閉 | 変更 | 履歴にもテープを開くか隠すかと件数を表示。 | [EditorDirectory.kt](app/src/main/kotlin/com/mynote/app/ui/editor/EditorDirectory.kt#L260) |
| F26 | 表紙を編集 | 変更 | 表紙を追加せず自動表示に戻せる。用紙設定からも復帰可能。 | [EditorToolDialogs.kt](app/src/main/kotlin/com/mynote/app/ui/editor/EditorToolDialogs.kt#L148) |
| F27 | タイムラプス | 変更 | 保存形式の差を案内。白紙なら必要な条件を表示。 | [EditorAdvancedSheets.kt](app/src/main/kotlin/com/mynote/app/ui/editor/EditorAdvancedSheets.kt#L389) |
| F28 | 外部発表ミラー | 変更 | 接続画面名・投影ページ・停止操作を手元に表示。 | [EditorScreen.kt](app/src/main/kotlin/com/mynote/app/ui/editor/EditorScreen.kt#L3227) |
| F29 | Gemini AIスタジオ | 変更 | 入口で用途を案内。AI処理は維持。 | [EditorDirectory.kt](app/src/main/kotlin/com/mynote/app/ui/editor/EditorDirectory.kt#L63) |
| F30 | AIサイドパネル | 変更 | 共通パネルに幅選択を追加。閉じる・最小化・再開を維持。 | [EditorDock.kt](app/src/main/kotlin/com/mynote/app/ui/editor/EditorDock.kt#L101) |
| F31 | 関数グラフ | 変更 | 改行で複数式を入力。従来の区切り記号も使用可能。 | [V35EditorDialogs.kt](app/src/main/kotlin/com/mynote/app/ui/editor/V35EditorDialogs.kt#L96) |
| F32 | PDFフォーム・署名 | 変更 | 署名とフォームを切替。欄数を先に表示。 | [V35EditorDialogs.kt](app/src/main/kotlin/com/mynote/app/ui/editor/V35EditorDialogs.kt#L182) |
| F33 | バージョン履歴 | 変更 | 保存時との枚数・変更ページ・戻るページ数を表示。保存済みのページ情報と筆跡等を比較。 | [V35EditorDialogs.kt](app/src/main/kotlin/com/mynote/app/ui/editor/V35EditorDialogs.kt#L307) |
| F34 | 全ノート検索・LaTeX | 変更 | 文字検索とAIへの質問の用途を区別。 | [V35EditorDialogs.kt](app/src/main/kotlin/com/mynote/app/ui/editor/V35EditorDialogs.kt#L383) |
| F35 | 内部リンク | 変更 | 番号と既存の縮小見本に前後送りを追加。 | [V35EditorDialogs.kt](app/src/main/kotlin/com/mynote/app/ui/editor/V35EditorDialogs.kt#L468) |
| F36 | 動画講義学習 | 変更 | リンク入力と端末から選ぶ操作を区別。 | [VideoPlayerDialog.kt](app/src/main/kotlin/com/mynote/app/ui/editor/VideoPlayerDialog.kt#L99) |
| F37 | 筆順インク再生 | 変更 | 対象、進捗率と停止操作を表示。 | [EditorScreen.kt](app/src/main/kotlin/com/mynote/app/ui/editor/EditorScreen.kt#L3242) |
| F38 | カレンダー連携 | 変更 | 開始日時と長さを入力し、終了日時を確認。 | [V35EditorDialogs.kt](app/src/main/kotlin/com/mynote/app/ui/editor/V35EditorDialogs.kt#L587) |
| F39 | AIスタジオ・プロ書出し | 変更 | 作図とファイル出力をタブに分け、入口ごとに初期タブを変更。 | [V35EditorDialogs.kt](app/src/main/kotlin/com/mynote/app/ui/editor/V35EditorDialogs.kt#L608) |
| F40 | カスタムブラシ | 変更 | 試し書きと変更前後の関係を明示。 | [V40EditorDialogs.kt](app/src/main/kotlin/com/mynote/app/ui/editor/V40EditorDialogs.kt#L164) |
| F41 | CAD実寸縮尺 | 変更 | 基準線のない仮計算と実測の校正を区別。 | [V40EditorDialogs.kt](app/src/main/kotlin/com/mynote/app/ui/editor/V40EditorDialogs.kt#L360) |
| F42 | STEM数式・化学・単位 | 変更 | タップ挿入できる入力例の絞り込みを一括解除。 | [V40EditorDialogs.kt](app/src/main/kotlin/com/mynote/app/ui/editor/V40EditorDialogs.kt#L447) |
| F43 | 図解清書・PPTX図形 | 既存 | 既存の清書・PPTX保存の分離を確認。機能一覧から検索可能。 | [EditorToolDialogs.kt](app/src/main/kotlin/com/mynote/app/ui/editor/EditorToolDialogs.kt#L137) |
| F44 | A4タイルPDF・Anki(.apkg) | 変更 | 分割印刷枚数・カード数を要求時だけ集計。 | [V40EditorDialogs.kt](app/src/main/kotlin/com/mynote/app/ui/editor/V40EditorDialogs.kt#L532) |
| F45 | 共同編集・ミラー・PC連携 | 変更 | 閲覧専用を既定に変更し、リンクの権限をサーバー側でも確認。 | [V40EditorDialogs.kt](app/src/main/kotlin/com/mynote/app/ui/editor/V40EditorDialogs.kt#L651) |
| F46 | Wikipedia事典 | 変更 | 出典付き貼付と選択文引用を区別。 | [WikipediaSidebarPanel.kt](app/src/main/kotlin/com/mynote/app/ui/editor/WikipediaSidebarPanel.kt#L237) |
| F47 | E-Ink高コントラスト | 既存 | 白黒の適用と反転の違いを説明モード外でも表示。 | [EditorDirectory.kt](app/src/main/kotlin/com/mynote/app/ui/editor/EditorDirectory.kt#L156) |
| F48 | 挿入・余白・表 | 変更 | 文字・資料、表、余白、PDF・学習、しおりの5分類。 | [EditorToolsSheets.kt](app/src/main/kotlin/com/mynote/app/ui/editor/EditorToolsSheets.kt#L567) |
| F49 | 元に戻す | 既存 | 長押しで履歴内容を確認する既存操作を維持。小画面のやり直しと対に配置。 | [EditorHeader.kt](app/src/main/kotlin/com/mynote/app/ui/editor/EditorHeader.kt#L193) |
| F50 | やり直し | 変更 | 録音中のやり直しを録音枠を引く前の幅で判定。 | [EditorHeader.kt](app/src/main/kotlin/com/mynote/app/ui/editor/EditorHeader.kt#L115) |
| F51 | レイヤー | 変更 | 非表示・ロックの理由とレイヤー設定への入口を表示。 | [EditorScreen.kt](app/src/main/kotlin/com/mynote/app/ui/editor/EditorScreen.kt#L2545) |
| F52 | ページ一覧・目次・しおり | 変更 | 同じしおりの画像表示・一覧表示を明示。 | [PageOrganizer.kt](app/src/main/kotlin/com/mynote/app/ui/editor/PageOrganizer.kt#L101) |
| F53 | 閲覧モード | 変更 | 編集に戻る操作をペンアイコンに変更。 | [EditorScreen.kt](app/src/main/kotlin/com/mynote/app/ui/editor/EditorScreen.kt#L2610) |
| F54 | ジャンプ元へ戻る | 変更 | 戻り先の番号と履歴がない理由を明示。 | [EditorDirectory.kt](app/src/main/kotlin/com/mynote/app/ui/editor/EditorDirectory.kt#L143) |
| F55 | ジャンプ先へ進む | 変更 | 進める状態と履歴の条件を案内。 | [EditorDirectory.kt](app/src/main/kotlin/com/mynote/app/ui/editor/EditorDirectory.kt#L144) |
| F56 | スマート反転 | 変更 | アプリテーマとの違いをホームの設定でも説明。 | [NotebookListScreen.kt](app/src/main/kotlin/com/mynote/app/ui/home/NotebookListScreen.kt#L3701) |
| F57 | 用紙と背景の編集 | 変更 | 用紙選びから背景の詳細へ直接移動。 | [EditorAdvancedSheets.kt](app/src/main/kotlin/com/mynote/app/ui/editor/EditorAdvancedSheets.kt#L1183) |
| F58 | 背景画像を追加 | 変更 | 動かせる写真と下敷きの見本を切替。 | [ImagePlacement.kt](app/src/main/kotlin/com/mynote/app/ui/editor/ImagePlacement.kt#L43) |
| F59 | 書き出し | 変更 | 保存範囲、答え、用紙を確認。要求時だけ縮小描画。 | [EditorToolsSheets.kt](app/src/main/kotlin/com/mynote/app/ui/editor/EditorToolsSheets.kt#L1418) |
| F60 | 録音を開始 | 変更 | 停止後に保存先のノートと開始ページを通知。 | [EditorViewModel.kt](app/src/main/kotlin/com/mynote/app/ui/editor/EditorViewModel.kt#L5138) |
| F61 | 音声同期・AIページ分析 | 変更 | 重複する案内を除き、空のとき録音と取込を先に表示。 | [EditorToolsSheets.kt](app/src/main/kotlin/com/mynote/app/ui/editor/EditorToolsSheets.kt#L860) |
| F62 | 集中タイマー・環境音 | 変更 | 開始・停止をモードや音より先に配置。 | [EditorToolsSheets.kt](app/src/main/kotlin/com/mynote/app/ui/editor/EditorToolsSheets.kt#L1576) |
| F63 | マインドマップ | 変更 | 最初の項目と枝の追加で操作名を切替。 | [EditorNextGenPanels.kt](app/src/main/kotlin/com/mynote/app/ui/editor/EditorNextGenPanels.kt#L200) |
| F64 | 暗記メモ | 変更 | メモの行き先と下書きの扱いを案内。 | [EditorNextGenPanels.kt](app/src/main/kotlin/com/mynote/app/ui/editor/EditorNextGenPanels.kt#L136) |
| F65 | リアルタイム文字起こし・AI要約 | 変更 | 準備中・録音中・停止を区別。AI処理は維持。 | [EditorNextGenPanels.kt](app/src/main/kotlin/com/mynote/app/ui/editor/EditorNextGenPanels.kt#L520) |
| F66 | 目に優しい温色フィルタ | 変更 | 強さの隣からフィルタを切替。 | [EditorAdvancedSheets.kt](app/src/main/kotlin/com/mynote/app/ui/editor/EditorAdvancedSheets.kt#L1099) |
| F67 | 行を追う読書定規 | 変更 | 横帯・行を隠すなどの検索語で作図用と区別。 | [ActionCatalog.kt](app/src/main/kotlin/com/mynote/app/ui/ActionCatalog.kt#L77) |
| F68 | 分度器 | 変更 | 逆方向の調整を追加し、角度を手で隠さず微調整。 | [CanvasObjectsOverlay.kt](app/src/main/kotlin/com/mynote/app/ui/editor/CanvasObjectsOverlay.kt#L1388) |
| F69 | コンパス | 変更 | 中心の円と半径の角丸つまみを区別して拡大。 | [CanvasObjectsOverlay.kt](app/src/main/kotlin/com/mynote/app/ui/editor/CanvasObjectsOverlay.kt#L303) |
| F70 | 方眼にすぐ書く | 変更 | 方眼の絵で1タップ作成を識別。 | [HomeExtraSheets.kt](app/src/main/kotlin/com/mynote/app/ui/home/HomeExtraSheets.kt#L135) |
| F71 | 用紙・表紙を選ぶ | 変更 | 紙を開いた絵で文書と区別。 | [HomeExtraSheets.kt](app/src/main/kotlin/com/mynote/app/ui/home/HomeExtraSheets.kt#L136) |
| F72 | ドキュメント形式 | 変更 | 各段落の移動と削除を1メニューにまとめる。 | [DocumentEditorView.kt](app/src/main/kotlin/com/mynote/app/ui/editor/DocumentEditorView.kt#L338) |
| F73 | 音声録音ノート | 変更 | 録音タグの空ノートで開始ボタンを提示。自動録音はしない。 | [EditorScreen.kt](app/src/main/kotlin/com/mynote/app/ui/editor/EditorScreen.kt#L2539) |
| F74 | フォルダ作成 | 変更 | 長い親フォルダ名の末尾を名前入力時にも表示。 | [NotebookListScreen.kt](app/src/main/kotlin/com/mynote/app/ui/home/NotebookListScreen.kt#L2953) |
| F75 | デジタルダイアリー | 変更 | 範囲外の年への移動を無効化し、対応年を明記。 | [HomeExtraSheets.kt](app/src/main/kotlin/com/mynote/app/ui/home/HomeExtraSheets.kt#L971) |
| F76 | PDF読込 | 変更 | 追記ではなく新規作成であることを明確化。 | [ImportReview.kt](app/src/main/kotlin/com/mynote/app/ui/home/ImportReview.kt#L117) |
| F77 | 複数PDF一括 | 変更 | 結果を成功・未完了に分け、失敗だけ再試行。 | [NotebookListScreen.kt](app/src/main/kotlin/com/mynote/app/ui/home/NotebookListScreen.kt#L1094) |
| F78 | 書類スキャン | 変更 | ページを選んで撮り直し、他のページは元PDFから取り込み。 | [ImportReview.kt](app/src/main/kotlin/com/mynote/app/ui/home/ImportReview.kt#L109) |
| F79 | カメラ撮影 | 変更 | 補正を行うスキャンと区別。 | [ActionCatalog.kt](app/src/main/kotlin/com/mynote/app/ui/ActionCatalog.kt#L92) |
| F80 | Office / EPUB取込 | 変更 | 取込前にPDF変換の見本と変換時の注意を表示。 | [ImportReview.kt](app/src/main/kotlin/com/mynote/app/ui/home/ImportReview.kt#L96) |
| F81 | Markdown取込 | 変更 | 変換見本の範囲を明記し専用アイコンを採用。 | [ImportReview.kt](app/src/main/kotlin/com/mynote/app/ui/home/ImportReview.kt#L97) |
| F82 | Webクリッパー | 変更 | 記事をPDFで保存する場合とURLの貼付を区別。 | [V35HomeDialogs.kt](app/src/main/kotlin/com/mynote/app/ui/home/V35HomeDialogs.kt#L64) |
| F83 | メール取込 (.eml/IMAP) | 変更 | ファイルと受信箱接続のタブを明示。 | [V40HomeDialogs.kt](app/src/main/kotlin/com/mynote/app/ui/home/V40HomeDialogs.kt#L78) |
| F84 | スマート集約 | 変更 | しおり、録音、画像、未完了の件数を分類ごとに確認。 | [HomeExtraSheets.kt](app/src/main/kotlin/com/mynote/app/ui/home/HomeExtraSheets.kt#L837) |
| F85 | AI音声要約 | 変更 | 作成入口で対象選択と用途を案内。AI処理は維持。 | [ActionCatalog.kt](app/src/main/kotlin/com/mynote/app/ui/ActionCatalog.kt#L98) |
| F86 | 引用AI検索 | 変更 | 引用の絵を採用。検索対象の案内を維持。 | [HomeExtraSheets.kt](app/src/main/kotlin/com/mynote/app/ui/home/HomeExtraSheets.kt#L151) |
| F87 | ウォッチ音声同期 | 変更 | 手動取込の用語を整理。最終取込時刻と失敗時の再試行を維持。 | [V35HomeDialogs.kt](app/src/main/kotlin/com/mynote/app/ui/home/V35HomeDialogs.kt#L220) |
| F88 | 画面オフ・常駐メモ | 変更 | 画面オフと重ねて表示を切替。必要な権限だけ案内。 | [V35HomeDialogs.kt](app/src/main/kotlin/com/mynote/app/ui/home/V35HomeDialogs.kt#L253) |
| F89 | E-Ink / PC・Web連携 | 変更 | 表示とPC接続の入口を分け、サーバー待受状態を明示。 | [V40HomeDialogs.kt](app/src/main/kotlin/com/mynote/app/ui/home/V40HomeDialogs.kt#L167) |
