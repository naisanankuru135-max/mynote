# MyNote 6.7.0 操作レビューと変更記録

前回のレビューにあった新規64件と、共通27・機能56の再点検83件を別々に記録しています。同じ変更で複数の指摘に対応したものがあり、合計147行は独立した新機能やテストの数ではありません。

- 今回 64行　変更 63件 ／ 既存確認 1件 ／ 一部・代替 0件 ／ 追加検証 0件
- 再点検 83行　変更 69件 ／ 既存確認 3件 ／ 一部・代替 5件 ／ 追加検証 6件
- 計 147行　変更 132件 ／ 既存確認 4件 ／ 一部・代替 5件 ／ 追加検証 6件

変更は対象の動作や表示を改めたものです。既存確認は従来から備わる操作、一部・代替は提案との差があるもの、追加検証は機器やデータを含む確認が必要なものです。端末での全操作の保証は含みません。

## ユーザー目線での判断

- 狭い画面は黒・青・赤・蛍光と消去・なげなわの領域を優先。追加操作は三点の先頭に残します。
- 教材を渡す前に範囲と答えを確認。手書き編集用PDFには編集できる線が残るため、機密情報の削除や答えの秘匿には使用できません。
- 出力プレビューは要求中だけ縮小して生成。元の筆跡・出力の解像度は変更しません。
- AI処理は維持し、入力や表示の周辺を整理。外部機器・実ペンでの性能比較は未実施です。

## 今回の64件

| ID | 前回 | 判定 | 当初の要望 | 6.7での判断・変更・残り |
|---|---|---|---|---|
| [N01](app/src/main/kotlin/com/mynote/app/data/PdfAdvancedHelper.kt#L416) | P1 | 変更 | 通常PDFで答えを隠しても、DriveのPDFミラーはテープを描かない。閉じた答えも見え得る。 → 直接送信・手動ミラー・終了時ミラーで隠す既定を統一。共有済みのPDFも要確認。 | ミラーは開いた答えも閉じる。既存のクラウド上のファイルは次回更新時から反映。 |
| [N02](app/src/main/kotlin/com/mynote/app/ui/editor/EditorViewModel.kt#L7603) | P1 | 変更 | 印刷は既定オプションで、解答確認中に開いたテープが閉じない。 → 印刷前に「答えを隠す」を初期オン。開いたテープと閉じたテープを同じ紙で検査。 | 印刷の保護を既定オンにし、手動で解除可能。 |
| [N03](app/src/main/kotlin/com/mynote/app/ui/editor/EditorToolsSheets.kt#L1417) | P1 | 変更 | 編集用PDFに切り替えるとテープの確認がなくなり、/Inkの意味も読み取りにくい。 → 「他アプリで線を編集」とし、残る要素と答えの扱いを出力前に表示。 | 編集用に残る情報と答えの扱いを明示。答えを隠す通常PDFに切り替えて見本を確認できる。 |
| [N04](app/src/main/kotlin/com/mynote/app/ui/editor/EditorScreen.kt#L3556) | P1 | 変更 | 見開き出力でも見本は単独の1枚。右綴じと表紙の組合せを確認できない。 → 実出力と同じペアで先頭と任意の見開きを低負荷で確認。 | 出力と同じ表紙・綴じ順で任意の見開きを確認。 |
| [N05](app/src/main/kotlin/com/mynote/app/ui/editor/EditorToolsSheets.kt#L1444) | P1 | 変更 | 見本生成の例外と読込中が同じ「準備中」。永久に待つかページを開き直すことになる。 → 失敗を別状態にし、設定を失わず再試行できるように。 | 更新中と失敗を分け、その場で再試行。 |
| [N06](app/src/main/kotlin/com/mynote/app/ui/editor/EditorToolsSheets.kt#L1436) | P2 | 変更 | 背景等の設定を変えると確認要求も初期化。見本が消えて再びボタンが必要。 → 一度開いたら変更後に遅延再描画。前の見本には更新中の印を付ける。 | 見本を開いた間だけ設定変更に追随。描画は最長辺560px以内で原稿の出力解像度は維持。 |
| [N07](app/src/main/kotlin/com/mynote/app/ui/editor/EditorToolsSheets.kt#L1354) | P2 | 変更 | PNGの対象は表示中ページなのに「先頭の1ページを確認」。 → 「表示中の12ページを確認」のように番号と対象を合わせる。 | 表示中のページ番号で案内。 |
| [N08](app/src/main/kotlin/com/mynote/app/ui/editor/EditorToolsSheets.kt#L1586) | P2 | 変更 | 見本付近・設定要約・スイッチに答えの状態が重複。保存直前は枚数のみ。 → 保存ボタンの上に範囲と答えをまとめ、詳細設定を折りたたむ。 | 保存直前に見開き・背景・答えを集約。 |
| [N09](app/src/main/kotlin/com/mynote/app/data/EditingChoices.kt#L46) | P2 | 変更 | 13枚以上の選択で範囲説明が省略される。末尾の選択ミスを見落とす。 → 連続番号を範囲表示にし、全ページ番号を展開して確認。 | 連番を範囲に圧縮。最後まで省略しない。 |
| [N10](app/src/main/kotlin/com/mynote/app/ui/editor/EditorToolsSheets.kt#L1484) | P2 | 変更 | 「ベクターPDF圧縮設定」はJPEG画質の値。何に効くか推測が必要。 → 「画像の画質」に改称し、容量との関係を表示。 | 画像画質と容量の関係を表示。 |
| [N11](app/src/main/kotlin/com/mynote/app/ui/editor/V40EditorDialogs.kt#L687) | P1 | 変更 | 共有リンク発行済みでもボタンは「発行」。再発行で旧リンクが使えなくなることが読み取れない。 → 有効なリンクのコピーを主操作にし、再発行時は失効を明記。 | 既存リンクはコピー優先、再発行には確認を追加。 |
| [N12](app/src/main/kotlin/com/mynote/app/ui/editor/V40EditorDialogs.kt#L631) | P1 | 変更 | ミラーURL・PC連携URL・ノート共有URLが近く、意図の違うURLを渡しやすい。 → 「自分のPC」「この1冊を相手に」の2入口に分け、対象・権限をコピー前に表示。 | 1冊共有と個人用PCの入口を分離。発行前に対象名を表示。 |
| [N13](app/src/main/kotlin/com/mynote/app/ui/editor/V35EditorDialogs.kt#L316) | P1 | 変更 | 復元すると現在版が置き換わる。比較後に現在版も残すには戻って手動保存が必要。 → 「現在版を残して復元」を既定に。空き容量不足なら復元前に中止可能に。 | 復元前に自動退避する既存処理を確認。手動保存が必須と読める誤案内を訂正。 |
| [N14](app/src/main/kotlin/com/mynote/app/ui/home/NotebookListScreen.kt#L769) | P1 | 変更 | 初回案内が編集画面の「＋」を指すが、簡易バーの実際の入口は調整アイコン。 → 「道具と挿入」の絵と、指の動作→描画までを実際の構成から表示。 | 実在する設定経路を案内。 |
| [N15](app/src/main/kotlin/com/mynote/app/ui/home/NotebookHome.kt#L142) | P2 | 変更 | 1冊では「続きから」に星、2冊以上では星が消える。 → 冊数が増えてもタイトル横の星を同じ位置に保つ。 | 冊数によらず続きからの右側で星を切替。 |
| [N16](app/src/main/kotlin/com/mynote/app/ui/home/NotebookHome.kt#L150) | P2 | 変更 | 1冊の場合に最近欄が「続きから」に誘導するだけの空欄になる。 → 1冊なら最近欄を省き、書き始める場所を優先。 | 「続きから」の本は最近の欄から除外。「続きから」を隠したときは1冊でも最近の欄に表示。 |
| [N17](app/src/main/kotlin/com/mynote/app/ui/home/NotebookHome.kt#L123) | P2 | 変更 | 横長のカードで表紙は62×82dp固定、本文は最大520dp。大画面の余白を見分けに使えていない。 → 広い画面では表紙を一段大きくし、同名ノート用に親フォルダも出す。 | 広幅で表紙を拡大、親フォルダを表示。 |
| [N18](app/src/main/kotlin/com/mynote/app/ui/home/NotebookListScreen.kt#L258) | P2 | 変更 | 並び順とお気に入り優先は三点メニュー、条件は検索下で別々。 → 現在の並びを押して変更。最近順で固定が効かない理由もその場に表示。 | 並び順を検索下からも変更。最近順の理由は維持。 |
| [N19](app/src/main/kotlin/com/mynote/app/ui/home/NotebookListScreen.kt#L254) | P3 | 変更 | 三点メニューが表示・学習・設定を兼ねる。学習タブが別にある。 → 一覧操作を先頭に、共通設定はホームと同じ歯車からも開く。 | ライブラリに歯車を追加し一覧操作を優先。 |
| [N20](app/src/main/kotlin/com/mynote/app/ui/home/HomeExtraSheets.kt#L219) | P2 | 変更 | 0冊で作成方法を説明するが、その場に教材の作成操作がない。 → 方眼作成とPDF取込を空欄から呼べるように。 | 0冊の学習タブから作成へ。 |
| [N21](app/src/main/kotlin/com/mynote/app/ui/home/HomeExtraSheets.kt#L222) | P3 | 変更 | 1冊でも「複数のノートからまとめノートを作る」。 → 1冊で可能ならその冊数に合わせて名称を変更。必要条件があるなら理由を表示。 | 冊数に応じてまとめ操作の表現を切替。 |
| [N22](app/src/main/kotlin/com/mynote/app/ui/home/HomeExtraSheets.kt#L242) | P3 | 変更 | 12週間グラフは濃さから日付や件数を直接読めず、別の日別記録を探す。 → マスをタップして日付と記録を表示し、読み上げ用の日別一覧も残す。 | マスで日付・筆記・集中・復習件数を確認。読み上げ用一覧は維持。 |
| [N23](app/src/main/kotlin/com/mynote/app/ui/editor/EditorScreen.kt#L4751) | P1 | 変更 | 同じ調整アイコンが縮小時は展開、通常時は道具と挿入、ペン設定では詳細。 → 展開は上向き矢印、挿入は＋、細かな調整はスライダーに分ける。 | 道具は三点、縮小解除は上向き矢印、詳細は調整の絵。 |
| [N24](app/src/main/kotlin/com/mynote/app/ui/editor/PenRail.kt#L160) | P2 | 変更 | 入りきらない場合は選択中・蛍光・通常が優先され、別色を選んだとき表示ペンが入れ替わる。 → よく使う枠の左右位置を固定し、一時ペンを最後の1枠だけと入れ替える。 | 臨時のペンは表示中の通常枠1つだけを入れ替える。 |
| [N25](app/src/main/kotlin/com/mynote/app/ui/editor/EditorScreen.kt#L4630) | P2 | 変更 | 通常は省略本数があるが、縮小時は本数なし。小さな＋数字は新規追加にも見える。 → 残数を展開側に統一し、読み上げにも「ほか2本」を渡す。 | 縮小時の省略本数を見た目と読み上げに追加。 |
| [N26](app/src/main/kotlin/com/mynote/app/ui/editor/EditorScreen.kt#L4764) | P2 | 変更 | ズームとロック、画面固定、背景編集、並べ替え、指の動作が挿入と同居。 → 書く・選ぶ操作を上に固定。配置編集や固定は設定にまとめて直通も残す。 | 簡易バーのメニューを「道具」「操作設定」に分け、ペン選択と配置変更の混在を解消。 |
| [N27](app/src/main/kotlin/com/mynote/app/ui/editor/EditorScreen.kt#L4685) | P2 | 変更 | 詳細バーでは消しゴム選択後にチップが出現し、隣の操作位置がずれる可能性。 → 簡易と同じ再タップで設定し、詳細は幅を予約する。 | 横の詳細バーは消しゴムの幅を予約。簡易と縦は再タップ。 |
| [N28](app/src/main/kotlin/com/mynote/app/ui/editor/PenRail.kt#L229) | P2 | 変更 | ペン並べ替えと横スクロールが同じ方向。長押しが必要と知っていても操作を分けにくい。 → 選択したペンに左右1枠移動を出す。長押しは維持。 | 横移動はボタンでも可能。既存の長押しと読み上げを維持。 |
| [N29](app/src/main/kotlin/com/mynote/app/ui/editor/WorkspaceOptions.kt#L117) | P2 | 変更 | バーの見本で固定の道具が並ぶ。実際の表示幅・登録順・省略結果と違い得る。 → 実バーと同じ表示判定で操作不能な見本を描く。 | 実際のツールバーを見本に使用。分割ペインの幅は端末幅で近似。 |
| [N30](app/src/main/kotlin/com/mynote/app/ui/editor/EditorHeader.kt#L199) | P2 | 変更 | PDFの有無で同じ右上の位置が検索と挿入に入れ替わる。 → 検索位置を固定。挿入は下の共通位置から。 | 一般ノートとPDFの検索位置を統一。 |
| [N31](app/src/main/kotlin/com/mynote/app/ui/editor/EditorHeader.kt#L218) | P2 | 変更 | 録音時間を確認するつもりで押すとそのまま停止。 → 経過時間を非操作領域にし、停止だけ独立させる。 | 経過時間を停止ボタンから分離。 |
| [N32](app/src/main/kotlin/com/mynote/app/ui/editor/EditorHeader.kt#L152) | P2 | 変更 | 幅が変わると縦・横・単頁・見開きの切替が画面上部から消える。 → 狭幅でもページ番号の隣から1段で表示方法を選ぶ。 | 狭い幅にもページ操作の先頭に表示切替を維持。 |
| [N33](app/src/main/kotlin/com/mynote/app/ui/editor/EditorHeader.kt#L132) | P2 | 変更 | グリッドの絵がページ一覧への直行に見えるが開くのは操作メニュー。 → 一覧は直接開き、メニューを三点にする。 | グリッドは直接一覧、操作メニューは矢印に変更。 |
| [N34](app/src/main/kotlin/com/mynote/app/ui/editor/EditorHeader.kt#L155) | P2 | 変更 | ページの前後移動から、ノート全体の検索・書出しを挟んで再びページ挿入・比較が並ぶ。 → ページ操作を連続配置し、全体操作のまとまりを末尾へ。 | 挿入・比較・用紙を連続配置し、全体操作は後にまとめる。 |
| [N35](app/src/main/kotlin/com/mynote/app/ui/editor/EditorHeader.kt#L103) | P3 | 変更 | マイ用紙の登録数だけ縦にメニューが伸びる。 → 最近2枚と全用紙を表示し、お気に入りの直通を維持。 | 用紙は先頭2件と全件展開。 |
| [N36](app/src/main/kotlin/com/mynote/app/ui/editor/PageOrganizer.kt#L62) | P2 | 変更 | タブ切替で検索語が消え、すべてに戻ると現在ページまで戻される。 → タブごとに検索語と位置を保存し現在地へ戻るボタンを分ける。 | 画像一覧の位置とタブ別入力を保持し、現在地へ戻れるように。 |
| [N37](app/src/main/kotlin/com/mynote/app/ui/editor/PageOrganizer.kt#L105) | P2 | 変更 | 「しおり」「目次」という別タブが同じ情報を画像・一覧で見せる。 → しおり内で画像と一覧を切替。独立したPDF目次は別と明示。 | 目次の中で画像と一覧を選択。 |
| [N38](app/src/main/kotlin/com/mynote/app/ui/editor/PageOrganizer.kt#L134) | P2 | 変更 | 移動先の番号は移動後の先頭、画像指定は移動前の挿入位置。 → 確定前に「移動後は5〜7ページ」と共通表示。 | 確定前に移動後の範囲を表示。 |
| [N39](app/src/main/kotlin/com/mynote/app/ui/editor/PageOrganizer.kt#L135) | P2 | 変更 | 21枚を選んでから削除の上限に気付く。 → 選択開始時に上限を表示。21枚以上でも書出し・複製はできると明示。 | 選択時から削除の制限を案内。 |
| [N40](app/src/main/kotlin/com/mynote/app/ui/editor/PageOrganizer.kt#L108) | P2 | 変更 | 一部のページを個別復元すると一括取消の全件条件が崩れる。 → 残りだけを復元できる操作と残数を表示。 | 個別復元後は残りだけ戻せる。 |
| [N41](app/src/main/kotlin/com/mynote/app/ui/editor/EditorDirectory.kt#L355) | P2 | 変更 | 「はじめて」「上級」が自分の習熟度を選ばせる。実際には説明の有無と分類の見え方も変わる。 → 「説明を表示」の切替にし、分類位置を保つ。 | 習熟度の選択をなくし、説明の有無を切替。 |
| [N42](app/src/main/kotlin/com/mynote/app/ui/editor/EditorDirectory.kt#L454) | P2 | 変更 | 説明ありでは分類メニューと下部の分類一覧、説明なしでは横スクロール。 → 分類の入口を1列で共通化し、説明だけ追加する。 | 両モードで同じ2列の分類。 |
| [N43](app/src/main/kotlin/com/mynote/app/ui/editor/EditorDirectory.kt#L317) | P2 | 変更 | 履歴の全ボタンに「履歴」が繰り返され、長い名称と次の候補が隠れる。 → 見出しを1つ置き、各ボタンは道具名だけにする。 | 履歴は共通の見出しでまとめる。 |
| [N44](app/src/main/kotlin/com/mynote/app/ui/editor/EditorDirectory.kt#L308) | P2 | 変更 | 直近4件を保存してから固定済みを除外。固定4件を使うとそれ以前の未固定履歴まで見えなくなる。 → より長い履歴から固定を除いて4件を選ぶ。 | 固定を除外する前の履歴を48件に拡大し、表示は4件。 |
| [N45](app/src/main/kotlin/com/mynote/app/ui/editor/EditorDirectory.kt#L446) | P2 | 変更 | 履歴側の無効ボタンには理由がない。通常一覧に戻らないと使えない理由が分からない。 → 押せない条件を短く表示し、条件を満たす操作へ案内。 | 使用不可の履歴にも条件を表示。 |
| [N46](app/src/main/kotlin/com/mynote/app/ui/editor/EditorDirectory.kt#L347) | P2 | 変更 | 下の方で星を外した場合、取り消しは一覧上部に挿入され見逃しやすい。 → 下部の固定通知で元に戻せるようにする。 | 解除取消を検索欄の下に固定。 |
| [N47](app/src/main/kotlin/com/mynote/app/ui/editor/EditorDirectory.kt#L419) | P2 | 変更 | 編集中は各行右に上下と星の3ボタン。狭い画面ほど名称を読む幅を圧迫。 → つまみ1つと選択行の操作に集約。読み上げによる上下移動は残す。 | 上下の操作を対象行だけに集約。 |
| [N48](app/src/main/kotlin/com/mynote/app/ui/editor/EditorDirectory.kt#L364) | P3 | 変更 | 固定、☆、お気に入りの3表現が混在。ホームのノートのお気に入りとも似ている。 → 機能は「固定」、ノートは「お気に入り」に区別し読み上げも統一。 | 機能は固定、ノートはお気に入り。内部の保存キーは維持。 |
| [N49](app/src/main/kotlin/com/mynote/app/ui/editor/EditorDirectory.kt#L373) | P2 | 変更 | 空のお気に入り一覧にも検索0件向けの短い語を勧める案内が出る。 → 固定0件と検索0件で説明と次の操作を変える。 | 固定なしと検索の該当なしを分ける。 |
| [N50](app/src/main/kotlin/com/mynote/app/ui/editor/EditorDirectory.kt#L318) | P2 | 変更 | 全件表示では各行に分類名・色・アイコン・機能名・星・実行種別が並ぶ。 → 通常は分類見出しを共有し、検索結果だけ行に分類を付ける。 | 全件を分類順にし共通の見出しを付ける。 |
| [N51](app/src/main/kotlin/com/mynote/app/ui/editor/EditorDirectory.kt#L426) | P2 | 変更 | 次画面の印が小さな文字の「›」。実行との区別が読み上げで伝わりにくい。 → 共通の矢印アイコンと動作の読み上げ説明を用意。 | 記号を読み上げ説明付きの矢印に変更。 |
| [N52](app/src/main/kotlin/com/mynote/app/ui/editor/EditorAdvancedSheets.kt#L1141) | P1 | 変更 | 横向きで検索するとバー位置より下の「ボタンと片手操作」が強調される。 → 縦向き・横向きの実際の位置選択にリンクする。 | 縦・横の設定または詳細への切替に移動。 |
| [N53](app/src/main/kotlin/com/mynote/app/ui/editor/EditorAdvancedSheets.kt#L1216) | P2 | 変更 | ダブルタップで検索すると第2ボタンの見出しが強調され、2回タップは下にある。 → 割り当て項目ごとに独立した移動先を設定。 | 第2ボタンの設定とペン再タップを分離。 |
| [N54](app/src/main/kotlin/com/mynote/app/ui/editor/WorkspaceOptions.kt#L134) | P2 | 変更 | 機能検索は単語ごと、設定内移動は全文の連続一致。「消しゴム 筆圧」で結果が出ても強調されない。 → 検索語を同じ方法で分割し、設定項目ごとに一致度を判定。 | 設定名を取り除いて複数語の一致を検査。 |
| [N55](app/src/main/kotlin/com/mynote/app/ui/editor/EditorAdvancedSheets.kt#L886) | P2 | 変更 | ページ表示が独立しても旧名「ペン・指・ページ表示」が残る。 → 「ペンと指」に改名し、古い名称は検索用だけに残す。 | 旧名は索引に維持し、表示名を短縮。 |
| [N56](app/src/main/kotlin/com/mynote/app/ui/editor/EditorAdvancedSheets.kt#L1137) | P2 | 変更 | 位置の固定を外す操作が実際には簡易バーの切替になっている。 → 「詳細バーに変更して位置を選ぶ」と先に結果を示す。 | 切替で外観も変わると明示。 |
| [N57](app/src/main/kotlin/com/mynote/app/ui/editor/EditorAdvancedSheets.kt#L971) | P2 | 変更 | 編集設定は即時、タイトル・タグとホームは保存式。場所ごとの覚え直しが必要。 → 即時設定には「反映済み」、要保存の欄には常に保存と取消を表示。 | 即時反映の案内、タイトル・タグは保存と取消を固定。ホームの設定は既存の保存・キャンセルと反映前の表示を維持。 |
| [N58](app/src/main/kotlin/com/mynote/app/ui/home/NotebookListScreen.kt#L4133) | P2 | 既存確認 | PIN不一致では見出しと入力欄にエラーが出るが、長い設定で該当欄を自分で探す。 → 入力値を保ったまま最初のエラー項目へスクロールしフォーカス。 | 旧版からエラー時に展開・スクロールあり。キーボードフォーカスまでの確認は別。 |
| [N59](app/src/main/kotlin/com/mynote/app/ui/editor/EditorAdvancedSheets.kt#L1124) | P3 | 変更 | dp・スキンなどは一般の人が検索に使いにくい。 → 「太さ」「バーの外観」を前に出し単位や旧称は補助に。 | スキンを外観に言い換え、検索には旧名を維持。 |
| [N60](app/src/main/kotlin/com/mynote/app/ui/editor/ImagePlacement.kt#L121) | P2 | 変更 | 複数画像から途中の1枚を除外すると表示が先頭に戻る。 → 次の1枚か直前を選び、除外を取り消せるように。 | 除外後は最寄りへ。1回戻せる。 |
| [N61](app/src/main/kotlin/com/mynote/app/ui/editor/ImagePlacement.kt#L74) | P2 | 変更 | 実際の紙と異なる枠で横ずれを3分の1にして表示するので端の余白を予測しにくい。 → 実用紙の縦横比と補正後の座標で縮小表示する。 | ページ式の単一・複数画像を共通の配置計算で縮小表示。ほかの画像の位置は枠で表現。 |
| [N62](app/src/main/kotlin/com/mynote/app/ui/home/ImportReview.kt#L110) | P2 | 変更 | 1ページ撮り直しと全ページ撮り直しが近く、対象ページ番号をボタンから読めない。 → 「3ページ目だけ撮り直す」を主操作にし、全体は確認を挟む。 | 番号付き1枚撮り直しと全体確認。 |
| [N63](app/src/main/kotlin/com/mynote/app/ui/home/ImportReview.kt#L118) | P2 | 変更 | 読み取りエラーとメモリ不足を同じ説明にしているため、再読み込みを繰り返しやすい。 → 原因別に低解像度再試行・別ファイル選択・見本なし取込を案内。 | メモリと一般エラーを分離。再読込または見本なし取込。 |
| [N64](app/src/main/kotlin/com/mynote/app/ui/home/ImportReview.kt#L143) | P3 | 変更 | 取込見本画像の読み上げ説明がない。 → ファイル名と表示中のページ番号を読み上げる。 | 見本にファイル識別情報とページ番号を付与。 |

## 共通の再点検

| ID | 前回 | 判定 | 当初の要望 | 6.7での判断・変更・残り |
|---|---|---|---|---|
| [C01](app/src/main/kotlin/com/mynote/app/data/NotebookModels.kt#L105) | 検証 | 追加検証 | 消す幅を大きくしたのに細くなる → 1〜60を一貫して反映。未指定だけ既定値にし、1・2・48・49・60で輪と消去跡を照合。 | 各幅の計算は既存テストで検査。実ペンの圧力と消去跡の実測は未実施。 |
| [C02](app/src/main/kotlin/com/mynote/app/data/EditingChoices.kt#L9) | 検証 | 変更 | 「描画」なのに指で書けない → 実際の指動作を一つの選択欄で共有。ホーム→ノート→バー→再起動で4状態を確認。 | 指4モードを保存形式に往復するテストを追加。 |
| [C04](app/src/main/kotlin/com/mynote/app/ui/editor/EditorToolsSheets.kt#L1531) | 一部 | 一部・代替 | 暗記の答えが出力に写り得る → 全経路で「答えを隠す／見せる」を明示し、実際に出る1枚を確認可能に。 | 通常PDF・PNG・印刷・ミラーの保護に対応。編集用は線を分離できるため用途警告を採用。 |
| [C05](app/src/main/kotlin/com/mynote/app/ui/editor/V40EditorDialogs.kt#L601) | 一部 | 変更 | 共同編集リンクの初期値が編集可 → 初期値は閲覧。リンク作成前に権限と対象を表示。実際のサーバー権限は別途検証。 | ノート名・権限・旧URL失効を発行前に明示。 |
| [C07](app/src/main/kotlin/com/mynote/app/ui/editor/EditorHeader.kt#L125) | 一部 | 変更 | 画面上部に下向きの印が3つ並ぶ → タイトルにタブの絵。ページ数は直接移動。隣の矢印をページ一覧の絵に。 | 詳細表示でもタブ・番号・矢印を区別。 |
| [C08](app/src/main/kotlin/com/mynote/app/ui/editor/EditorHeader.kt#L158) | 代替 | 変更 | ページのメニューに目的が混在 → ページ関連を同じ場所へ。検索・共有は共通の場所、閲覧でも移動方法を揃える。 | ページ操作の並びを揃え、画面幅に応じて検索・共有・挿入がヘッダーに出る場合はメニュー内の重複を省く。 |
| [C09](app/src/main/kotlin/com/mynote/app/ui/editor/EditorScreen.kt#L4764) | 検証 | 変更 | 360dpで投げ縄が端で切れる → 消しゴムも絵にして選択状態を強調。常用操作は固定し、残りは明示的な一覧へ。タップ領域は保持。 | 通常簡易バーの7枠を維持。筆記時は矢印から展開。 |
| [C10](app/src/main/kotlin/com/mynote/app/ui/editor/PenRail.kt#L160) | 一部 | 変更 | わずかな幅の差で赤が消える → まず外側の余白で吸収し、入り切らない時だけ残りの本数を表示。頻用色の順を固定。 | 背景色に依存しない省略本数と選択枠を維持。 |
| [C11](app/src/main/kotlin/com/mynote/app/ui/editor/EditorScreen.kt#L4604) | 検証 | 追加検証 | ダブルタップの1回目が別操作になる → 割り当て時のみ再タップの処理を分離。ペン切替は遅らせず、長押しで必ず設定。 | 切替とダブルタップを分離する経路を確認。端末側ボタンとの併用は実機確認が必要。 |
| [C12](app/src/main/kotlin/com/mynote/app/ui/editor/EditorScreen.kt#L4685) | 一部 | 変更 | 消しゴムにすると隣のボタンが動く → 同じ位置の消しゴムを再タップで幅とモードを開く。切替後も＋の中心位置は固定。 | 詳細でも選択前後で隣の操作が動かないようにした。 |
| [C13](app/src/main/kotlin/com/mynote/app/ui/editor/EditorScreen.kt#L4746) | 代替 | 変更 | ＋から何が出るか予測できない → 編集の＋は挿入に絞り、ほかは同じ階層の道具一覧に残す。重複を増やさない。 | ＋は挿入専用で三点との重複を廃止。狭い画面では黒・青・赤・蛍光と消去・なげなわを優先し三点内の先頭へ。 |
| [C15](app/src/main/kotlin/com/mynote/app/ui/editor/PenRail.kt#L229) | 一部 | 変更 | ペンの並べ替えと横送りが同じ方向 → 編集時だけつまみと左右移動を表示。現在数・上限・共有範囲を見せる。 | 選択したペンの移動ボタンを追加。 |
| [C16](app/src/main/kotlin/com/mynote/app/ui/editor/EditorScreen.kt#L2662) | 一部 | 一部・代替 | 画面端の操作が同じ場所を取り合う → 左右別に置き場所を一括計算。中間ページ・左右利き・分割画面で全ボタンを押せるか検証。 | ページ送り・片手ミニバー・ズームは左右別の予約幅を共有。極小ペインでの浮動パネルの全組み合わせは未確認。 |
| [C17](app/src/main/kotlin/com/mynote/app/ui/editor/EditorDock.kt#L122) | 検証 | 変更 | パネル幅の変え方が見つけにくい → つまみに幅の選択肢と初期幅を用意。狭い画面はノートへ戻る操作を固定。 | 狭幅では最小化で本文に戻ることを明示。 |
| [C18](app/src/main/kotlin/com/mynote/app/ui/editor/EditorDirectory.kt#L358) | 一部 | 変更 | 目的の道具までに同じ項目を何度も見る → 検索直下は重複なしの固定枠と最近の数件に限定。初期化は並べ替えの中へ。 | 固定・履歴・分類の順に配置。 |
| [C19](app/src/main/kotlin/com/mynote/app/ui/editor/EditorDirectory.kt#L349) | 一部 | 変更 | 星の変更で並びが変わり見失う → 固定と履歴を区別し、解除直後に戻せるように。固定枠の順序を保存。 | 直前の固定解除の復帰をスクロール外に固定。 |
| [C20](app/src/main/kotlin/com/mynote/app/ui/editor/EditorAdvancedSheets.kt#L958) | 一部 | 一部・代替 | 設定内の言葉から直接探せない → 「筆圧」「横向き」「左利き」等を個別に索引化し、該当欄まで移動して強調。 | 複数語、縦横、筆圧、ダブルタップの移動を調整。設定全行の索引化は未完。 |
| [C21](app/src/main/kotlin/com/mynote/app/ui/editor/EditorScreen.kt#L410) | 代替 | 一部・代替 | 試して戻ると探し直しになる → 戻るで検索語・カテゴリ・位置を復元。実行して書き始めた場合は閉じる。 | 一覧から開く拡張ダイアログは閉じると検索・分類に復帰。サイドパネルや外部アプリは対象外。 |
| [C22](app/src/main/kotlin/com/mynote/app/ui/editor/EditorDirectory.kt#L401) | 一部 | 変更 | 押すと即実行か、設定が開くか分からない → 即実行は動詞、切替は現在値、次の画面には矢印。録音中は停止であることを履歴にも表示。 | 履歴に実行と遷移の印を追加。ジャンプは戻り先も表示。 |
| [C23](app/src/main/kotlin/com/mynote/app/ui/editor/EditorDirectory.kt#L266) | 一部 | 変更 | 今使えない道具も同じ見え方 → 一覧には残し、利用条件と移動先を常に添える。空の状態でエラーまで進ませない。 | 外部ディスプレイを動的に検知。録音の権限、履歴・整列・PDF・暗記等の前提条件を表示。 |
| [C24](app/src/main/kotlin/com/mynote/app/ui/editor/EditorAdvancedSheets.kt#L886) | 一部 | 変更 | 目的別の入口から同じ長い設定が開く → 入口ごとに該当部分を先頭にし、同じ設定値を参照。 | 名称整理と独立設定への導線。 |
| [C25](app/src/main/kotlin/com/mynote/app/ui/editor/EditorAdvancedSheets.kt#L1033) | 一部 | 変更 | 消しゴムの細かな設定がペン側にある → 幅・消し方・対象・筆圧を一か所に。こすって消す操作は動作例と一緒に分離。 | 消し方・幅・対象・筆圧の下に、ペンでこする動作例を図で示し、感度とオン・オフをまとめた。 |
| [C27](app/src/main/kotlin/com/mynote/app/ui/editor/EditorAdvancedSheets.kt#L1137) | 代替 | 変更 | バーを動かす設定が消える → 現在位置と理由を残し、その場で固定を外せるように。 | 下固定の理由を残し、同じ場所で簡易バーを解除して縦横別の位置を選べる。 |
| [C28](app/src/main/kotlin/com/mynote/app/ui/editor/WorkspaceOptions.kt#L117) | 一部 | 変更 | 設定の見本が実際のバーと違う → 実際の構成で見本を描き、初期化対象を明記。 | 筆記画面と同じバーで登録順・向き・省略・縮小表示を確認。画面幅基準のため分割ペイン内では差があり得る。 |
| [C30](app/src/main/kotlin/com/mynote/app/ui/editor/EditorAdvancedSheets.kt#L860) | 一部 | 変更 | 変更した設定が保存済みか迷う → 各画面で保存方式を明示。未保存なら戻る前に案内し、最初のエラーまで移動。 | 新タグの未確定入力も保護。ホームは従来のエラー欄へのスクロールを確認。 |
| [C31](app/src/main/kotlin/com/mynote/app/ui/home/NotebookListScreen.kt#L631) | 一部 | 変更 | 固定優先のチェックと実際の順がずれる → 有効な順序と条件を同じ行に集約。適用外の理由と一括解除を表示。 | 検索下から並べ替えを直接変更。 |
| [C33](app/src/main/kotlin/com/mynote/app/ui/editor/EditorToolsSheets.kt#L1515) | 一部 | 変更 | バックアップと持ち出しの形式が分かりにくい → 「端末を移す」「1冊を渡す」「同期する」に分け、形式と復元方法を補足。 | 1冊の共有・全冊の端末移行・同期に分類しZIP復元とPDFミラーの違いを説明。 |

## 機能別の再点検

| ID | 前回 | 判定 | 当初の要望 | 6.7での判断・変更・残り |
|---|---|---|---|---|
| [F01](app/src/main/kotlin/com/mynote/app/ui/editor/EditorAdvancedSheets.kt#L142) | 一部 | 変更 | ノート内検索・置換 → 変更前後を1件ずつ確認できるようにし、削除時は対象件数を強調。 | テキスト・付箋・表のセル単位で選別。全解除時は実行を止め、変更前後と削除件数を確認。 |
| [F02](app/src/main/kotlin/com/mynote/app/ui/editor/EditorAdvancedSheets.kt#L1112) | 代替 | 変更 | 集中モード → 起動前に残る操作を小さな図で示す。 | 手動・自動の違いを並べる見本を追加。 |
| [F03](app/src/main/kotlin/com/mynote/app/ui/editor/EditorAdvancedSheets.kt#L1246) | 一部 | 変更 | タイトル・タグ → 確定でタグ化し、既存タグを候補に出す。 | 確定キー・追加でタグ化、区切り文字の一括入力を維持。 |
| [F04](app/src/main/kotlin/com/mynote/app/ui/editor/EditorAdvancedSheets.kt#L1270) | 一部 | 変更 | 用紙・質感 → 現在・新規・全ページを枚数と見本で区別。 | 変更対象と個別指定を維持する枚数を表示。 |
| [F05](app/src/main/kotlin/com/mynote/app/ui/editor/EditorAdvancedSheets.kt#L1324) | 検証 | 変更 | スタンプ・貼り付け → クリップボードの内容と貼る操作を先頭に。 | 貼付前にタップで端末の文字を確認。空・長文の対処とアプリ内履歴を先頭に表示。 |
| [F08](app/src/main/kotlin/com/mynote/app/ui/editor/WorkspaceOptions.kt#L158) | 代替 | 変更 | 利き手・画面表示 → 手で隠れる側と実際の配置を同じ図に示す。 | 利き手と配置の左右見本を追加。 |
| [F09](app/src/main/kotlin/com/mynote/app/ui/editor/EditorToolsSheets.kt#L1700) | 一部 | 変更 | 感度・温色・音量 → 各用途の画面からも同じ調整欄を開けるように。 | タイマーから環境音量、機能一覧から温色を調整。 |
| [F10](app/src/main/kotlin/com/mynote/app/ui/editor/EditorAdvancedSheets.kt#L1188) | 代替 | 追加検証 | ペンのボタン割り当て → 実際に押したボタンの行を光らせて確認。 | 押した番号の設定行も強調。対応スタイラスの物理試験は未実施。 |
| [F11](app/src/main/kotlin/com/mynote/app/ui/editor/AnnotationsSidebarPanel.kt#L255) | 代替 | 変更 | 注釈一覧 → 展開の矢印と該当ページへ移動する行を分ける。 | 複数注釈を折りたためるようにした。ページへのジャンプを維持。 |
| [F12](app/src/main/kotlin/com/mynote/app/ui/editor/EditorScreen.kt#L236) | 一部 | 変更 | 2ノート分割表示 → 編集中の側にノート名と枠を出し、切替時も表示。 | 最後にタッチしたノートを枠で表示。上下と左右で共通。 |
| [F14](app/src/main/kotlin/com/mynote/app/ui/editor/EditorAdvancedSheets.kt#L17) | 一部 | 変更 | 拡大鏡 → ドラッグと長押し連続移動を併用。 | 矢印の長押しで連続移動。 |
| [F15](app/src/main/kotlin/com/mynote/app/ui/editor/EditorViewModel.kt#L1487) | 一部 | 変更 | 90°回転 → ページの向きが変わる方向を矢印で示し、直後の戻し方を案内。 | 左90度の直接操作を追加。右回転の説明に戻し方を表示。 |
| [F16](app/src/main/kotlin/com/mynote/app/ui/editor/ImagePlacement.kt#L74) | 代替 | 変更 | 画像・SVG挿入 → ページ枠の中で挿入位置と大きさを反映。 | 用紙の縦横比、縮尺、余白補正を共通化。複数画像は他の位置も枠で示す。SVGは512KiB未満のみ見本を描く。 |
| [F17](app/src/main/kotlin/com/mynote/app/ui/editor/EditorViewModel.kt#L3823) | 検証 | 追加検証 | 書類スキャン → 1枚ずつ新しいページに置く選択肢を並べる。 | 新しいページを現在の直後に挿入し既存ページを移動する処理を確認。実スキャンは未検証。 |
| [F18](app/src/main/kotlin/com/mynote/app/ui/editor/EditorToolDialogs.kt#L101) | 一部 | 変更 | 整列・均等配置 → 実行ボタンに対象数を表示し、全体なら配置見本を出す。 | 実際の配置計算から全体整列後を描画。 |
| [F19](app/src/main/kotlin/com/mynote/app/ui/editor/CanvasObjectsOverlay.kt#L1306) | 一部 | 変更 | 定規を表示 → 固定した辺に鍵、回転する端に円弧を表示。 | 固定状態と回転可能の印を配置。 |
| [F26](app/src/main/kotlin/com/mynote/app/ui/editor/EditorToolDialogs.kt#L164) | 一部 | 変更 | 表紙を編集 → 現在のページプレビューと自動に戻す操作を並べる。 | 自動へ戻す前に先頭ページの保存済み見本を表示。 |
| [F28](app/src/main/kotlin/com/mynote/app/ui/editor/EditorScreen.kt#L3299) | 一部 | 変更 | 外部発表ミラー → 出力中の画面名と縮小見本、停止を手元に固定。 | 画面名・保存ページの縮小見本・停止を固定表示。見本は折りたたみ可で、ライブ映像とは異なる。 |
| [F30](app/src/main/kotlin/com/mynote/app/ui/editor/EditorDock.kt#L146) | 検証 | 変更 | AIサイドパネル → 閉じると最小化を分け、再開場所を明示。 | 最小化と終了を分け、再開場所を機能の説明に追加。 |
| [F33](app/src/main/kotlin/com/mynote/app/ui/editor/V35EditorDialogs.kt#L316) | 一部 | 変更 | バージョン履歴 → 日時・枚数と変更ページを比較し、現在版へ戻る操作を提示。 | 現在版を退避した上で復元。履歴に戻り方を明示。 |
| [F34](app/src/main/kotlin/com/mynote/app/ui/editor/V35EditorDialogs.kt#L360) | 代替 | 変更 | 全ノート検索・LaTeX → 文字列検索と質問を別の入口として明示。 | 文字検索とAI質問を同じ入力で切替。質問処理は変更なし。 |
| [F35](app/src/main/kotlin/com/mynote/app/ui/editor/EditorScreen.kt#L4264) | 一部 | 変更 | 内部リンク → 番号入力に縮小見本とページ名を併設。 | 同じノートも他ノートもリンク先の見本としおりを併記。ロックされた他ノートは対象外。 |
| [F38](app/src/main/kotlin/com/mynote/app/ui/editor/V35EditorDialogs.kt#L620) | 代替 | 変更 | カレンダー連携 → 終了時刻を編集可能にし、日付を含めて確認。 | 終了日時と所要時間を相互に切替。 |
| [F40](app/src/main/kotlin/com/mynote/app/ui/editor/V40EditorDialogs.kt#L166) | 代替 | 変更 | カスタムブラシ → 適用先と適用前後の同じ線を並べる。 | 同一条件の線を並べて比較。試し書きの切替も維持。 |
| [F41](app/src/main/kotlin/com/mynote/app/ui/editor/V40EditorDialogs.kt#L404) | 一部 | 変更 | CAD実寸縮尺 → 未校正を表示し、基準線と単位を確認するまで仮表示。 | 仮値を適用した後も寸法ラベルに未校正を残す。 |
| [F44](app/src/main/kotlin/com/mynote/app/ui/editor/V40EditorDialogs.kt#L558) | 代替 | 既存確認 | A4タイルPDF・Anki(.apkg) → 印刷の枚数とカードの件数を別々に提示。 | 要求時のみ集計する既存方式を維持。常時の再読込を避ける。 |
| [F45](app/src/main/kotlin/com/mynote/app/ui/editor/V40EditorDialogs.kt#L630) | 一部 | 変更 | 共同編集・ミラー・PC連携 → 権限を最初に選択。E-Inkは表示設定からも到達可能に。 | 共有先と権限を最初に表示。PC用設定を分離。 |
| [F46](app/src/main/kotlin/com/mynote/app/ui/editor/WikipediaSidebarPanel.kt#L237) | 検証 | 追加検証 | Wikipedia事典 → 閲覧中の記事に引用元付きの挿入操作を固定。 | 記事と選択文の引用ボタンを確認。長文サイトでの操作は未検証。 |
| [F47](app/src/main/kotlin/com/mynote/app/ui/editor/WorkspaceOptions.kt#L140) | 未達 | 変更 | E-Ink高コントラスト → 小さな同一見本で白黒と反転を比較。 | 原稿・E-Ink・反転の比較見本を同時表示。 |
| [F48](app/src/main/kotlin/com/mynote/app/ui/editor/EditorScreen.kt#L3441) | 一部 | 変更 | 挿入・余白・表 → 追加先で分類し、選択中の対象に合う候補を先頭に。 | 表・図形なら表とスタンプ、テープ・ハイライトならPDFと学習のタブを優先。 |
| [F50](app/src/main/kotlin/com/mynote/app/ui/editor/EditorHeader.kt#L218) | 一部 | 変更 | やり直し → 取り消しの隣を確保し、録音時間は可変幅に。 | 経過時間を別行に移し、元に戻す・やり直すの横幅を確保。 |
| [F51](app/src/main/kotlin/com/mynote/app/ui/editor/EditorScreen.kt#L374) | 代替 | 変更 | レイヤー → 対象レイヤー名と解除操作を書こうとした位置の近くに表示。 | ペンで書こうとした位置の上下に短時間の解除・再表示操作を追加。固定位置の操作も維持。 |
| [F52](app/src/main/kotlin/com/mynote/app/ui/editor/PageOrganizer.kt#L104) | 代替 | 変更 | ページ一覧・目次・しおり → 同じ印を参照する場合は一覧と階層の表示切替に。 | 目次内で画像と一覧表示を切替。 |
| [F54](app/src/main/kotlin/com/mynote/app/ui/editor/EditorDirectory.kt#L89) | 一部 | 変更 | ジャンプ元へ戻る → 移動履歴の矢印の中にも戻り先の番号を添える。 | 履歴のボタンにも移動先番号を表示。 |
| [F56](app/src/main/kotlin/com/mynote/app/ui/editor/WorkspaceOptions.kt#L140) | 未達 | 変更 | スマート反転 → 原稿だけ変わる見本を設定画面にも表示。 | テーマを変更せず同じ見本で反転後を確認。 |
| [F58](app/src/main/kotlin/com/mynote/app/ui/editor/ImagePlacement.kt#L81) | 一部 | 変更 | 背景画像を追加 → 同じ写真で「動かせる」「下敷き」を比較して選択。 | 同じ画像で可動と下敷きの見本を並べる。実際のトリミングは用紙によって異なる。 |
| [F59](app/src/main/kotlin/com/mynote/app/ui/editor/EditorToolsSheets.kt#L1444) | 一部 | 変更 | 書き出し → 用紙、答え、ページ範囲を最後に1枚の見本で確認。 | 設定追随・見開き・ページ送り・失敗時の再試行を追加。 |
| [F60](app/src/main/kotlin/com/mynote/app/ui/editor/EditorHeader.kt#L218) | 一部 | 変更 | 録音を開始 → 停止操作と経過表示を視覚的に分け、保存先を直後に表示。 | 停止と時間のタップ領域を分離。 |
| [F62](app/src/main/kotlin/com/mynote/app/ui/editor/EditorToolsSheets.kt#L1702) | 一部 | 変更 | 集中タイマー・環境音 → 開始・残り時間を主役にし、音は任意で展開。 | 音量・種類を必要時に展開。 |
| [F63](app/src/main/kotlin/com/mynote/app/ui/editor/EditorNextGenPanels.kt#L267) | 一部 | 変更 | マインドマップ → 中心の項目のそばに最初の枝を追加する操作を出す。 | 最初の親項目の横で枝追加と入力先を案内。 |
| [F64](app/src/main/kotlin/com/mynote/app/ui/editor/EditorNextGenPanels.kt#L168) | 未達 | 変更 | 暗記メモ → 未登録時は1枚作成、登録後は復習件数を優先。 | 0件なら短い問題と答えから1枚作成。登録後はページのテープ数と開閉を優先。 |
| [F65](app/src/main/kotlin/com/mynote/app/ui/editor/EditorViewModel.kt#L336) | 一部 | 変更 | リアルタイム文字起こし・AI要約 → 処理段階と保存済み範囲を同じ場所で案内。 | 文字起こしの貼付後、保存キューで書込結果のIDと本文を照合。保存中・保存済みの範囲・確認失敗を表示。 |
| [F66](app/src/main/kotlin/com/mynote/app/ui/editor/EditorDirectory.kt#L221) | 一部 | 変更 | 目に優しい温色フィルタ → 現在の強さの横から直接調整。 | 機能一覧から強さを直接変更。 |
| [F67](app/src/main/kotlin/com/mynote/app/ui/ActionCatalog.kt#L77) | 一部 | 既存確認 | 行を追う読書定規 → 読書用には横帯の絵と「行を隠す」の検索語を追加。 | 作図用と別の横帯アイコン・検索語を既存コードで確認。 |
| [F68](app/src/main/kotlin/com/mynote/app/ui/editor/CanvasObjectsOverlay.kt#L1331) | 未達 | 変更 | 分度器 → 角度表示を指の反対側にも移せるように。 | 角度表示を上下に移動可能にした。 |
| [F69](app/src/main/kotlin/com/mynote/app/ui/editor/CanvasObjectsOverlay.kt#L1477) | 一部 | 既存確認 | コンパス → 中心と端でつまみの形を変え、固定状態を表示。 | 半径の明示・固定切替・つまみの形の違いを既存コードで確認。 |
| [F72](app/src/main/kotlin/com/mynote/app/ui/editor/DocumentEditorView.kt#L85) | 代替 | 変更 | ドキュメント形式 → 選択した段落のみ詳細操作を表示し、書き始めを優先。 | 選択中の段落だけ追加・並べ替え・削除を表示。 |
| [F74](app/src/main/kotlin/com/mynote/app/ui/home/NotebookListScreen.kt#L2967) | 一部 | 変更 | フォルダ作成 → 名前入力の横にも親の末尾を表示し、移動可能に。 | フォルダ名を失わず親を変更可能。 |
| [F79](app/src/main/kotlin/com/mynote/app/ui/home/ImportReview.kt#L41) | 未達 | 変更 | カメラ撮影 → 写真そのまま・書類補正の結果見本を並べる。 | 同じ写真で元画像と書類用の白黒補正を比較・選択。原本は変更せず、白黒の保存時だけ長辺最大2560px。 |
| [F80](app/src/main/kotlin/com/mynote/app/ui/home/ImportReview.kt#L88) | 一部 | 変更 | Office / EPUB取込 → 取込前に変換結果の先頭と未対応部分を案内。 | 変換した先頭ページと省かれる図・メディア等の件数を表示。アーカイブ内の未使用画像を保持しない。 |
| [F82](app/src/main/kotlin/com/mynote/app/ui/home/V35HomeDialogs.kt#L65) | 一部 | 変更 | Webクリッパー → 保存先と残る内容を実行前に1行で示す。 | 保存先とPDF化対象を表示。 |
| [F83](app/src/main/kotlin/com/mynote/app/ui/home/V40HomeDialogs.kt#L82) | 代替 | 変更 | メール取込 (.eml/IMAP) → 端末のメールファイルを先頭に、接続設定は別に展開。 | メールファイルを先頭に固定し接続設定を折りたたむ。 |
| [F84](app/src/main/kotlin/com/mynote/app/ui/home/HomeExtraSheets.kt#L119) | 検証 | 変更 | スマート集約 → 実際の分類名と該当件数を入口に添える。 | 分類名と前回集計を入口に表示。初回のみ開いて集計し、作成メニューを開くたびの全件走査を回避。 |
| [F85](app/src/main/kotlin/com/mynote/app/ui/home/V35HomeDialogs.kt#L118) | 検証 | 変更 | AI音声要約 → 対象を先に選び、未選択なら利用可能な音声へ案内。 | 対象は既存仕様のノート。0件の案内、13冊目以降の検索を追加。 |
| [F87](app/src/main/kotlin/com/mynote/app/data/WearVoiceSyncBridge.kt#L176) | 一部 | 一部・代替 | ウォッチ音声同期 → 接続、転送、受信済みの順に分け、最後の成功時刻を表示。 | 自動受信と手動取込の最終成功を別に記録。接続は端末の設定で確認し、アプリは受信状況を表示。 |
| [F89](app/src/main/kotlin/com/mynote/app/ui/home/V40HomeDialogs.kt#L164) | 検証 | 追加検証 | E-Ink / PC・Web連携 → 表示設定とPC接続を分け、ホームの連携からも呼べるように。 | 表示とPC接続を分離した既存動作を確認。ホームにも比較見本。別端末との接続は未検証。 |
