# MyNote

ローカルファーストで動作する、自分専用の Android ネイティブ手書きノート・PDF注釈・AI学習アプリ（Kotlin + Jetpack Compose + `androidx.ink`）。

## MyNote 5.0.0 プレビュー

- **すぐ書く** を押すと日時入りの方眼ノートが開きます。ペンと消しゴムはツールバーの先頭です。指で書くには「指で移動」をタップして「指で描く」に切り替えます。
- **作成** から用紙・表紙、スキャン、音声などを選べます。右上のメニューには表示変更、複数選択、バックアップ、学習機能、設定があります。
- **続ける** は現在の階層にノートが2冊以上あるときに、ロックされていない直近の更新ノートを開きます。
- 検索ではノート名とタグをまたいで「数学 中間」のように空白で絞れます。本文検索は別途実行されます。
- ゴミ箱への移動直後は **元に戻す** が使えます。案内が消えた後もゴミ箱から復元できます。完全削除は取り消せません。

### 既存版と並べて試す

JDK 21 と Android SDK 36 を用意し、プロジェクトのルートで実行します。Windows では ./gradlew を .\gradlew.bat に置き換えてください。

~~~sh
./gradlew testDebugUnitTest assembleDebug -PmynotePreview=true
~~~

出力は app/build/outputs/apk/debug/app-debug.apk です。MyNote 5 Preview は com.mynote.app.preview として既存版とは別の保存領域を使います。確認用にコピーしたデータを使い、運用中の同期先には接続しないでください。通常のビルドではプレビュー用の指定を省きます。外部AIの利用条件や費用は各サービスに依存します。

## 主な機能

* **超低遅延手書き (`androidx.ink` + `input-motionprediction`)**
  * 万年筆（筆圧対応）・ボールペン・破線ペン・蛍光ペン（`BlendMode.Multiply` 合成）
  * 16スロットのカスタマイズ可能なペンボックス（HEX色指定・太さ・不透明度）
  * ストローク単位のジオメトリ消しゴム ＆ スタイラス消しゴム端自動検知
  * 2本指タップで元に戻す（Undo）／3本指タップでやり直し（Redo）／2本指ピンチズーム＆パン
* **編集・構造化ツール**
  * **マジックなげなわ**: 囲んだ筆跡の移動・複製・削除
  * **縦スペース挿入 (`縦余白`)**: 指定ライン以下の筆跡・図形・オブジェクトを一括上下移動
  * **図形（直線・四角・円・矢印）**、**レーザーポインター**（残光時間調整可）
  * **セル直接入力対応の表**、テキストボックス、折りたたみ付箋
* **PDF注釈・ページ管理・書き出し**
  * 端末PDFのインポート ＆ 注釈レイヤー保存
  * **ページ余白の拡張 ＆ トリミング**
  * 最大20層レイヤー（表示切替・ロック・不透明度・削除復元）
  * ページ形式 / 無限キャンバス切替、6種のベクター用紙テンプレート、抜粋ブックマーク（戻るボタン付き）
  * 圧縮品質調整付き PDF 書き出し・PNG 書き出し・`.mynote.zip` 丸ごとバックアップ
* **学習支援・音声同期・Gemini AI**
  * **暗記テープ**: タップで開閉でき、書き出し時の含める／除外を切替可能
  * **集中タイマー**: 超過カウントアップ対応ポモドーロタイマー
  * **録音 ＆ Audio-to-Ink Sync**: 音声再生に合わせて書かれた筆跡を同期表示
  * **Gemini API 連携（自分のAPIキー使用）**: 音声文字起こし＆要約、手書きOCR、数式→LaTeX変換、ページ要約＆Q&A
  * ゴミ箱（復元／完全削除）、4〜12桁PINロック、スマート反転（OSダークモード連動可）

## 技術スタック

* **言語 / UI**: Kotlin 2.3 / Jetpack Compose (Material 3 / Navigation 3)
* **手書きエンジン**: `androidx.ink` (`1.0.0`) + `androidx.input:input-motionprediction` (`1.0.1`)
* **PDF処理**: Android `PdfRenderer` / `PdfDocument`
* **保存**: ローカルファイルベース JSON + Base64圧縮 `StrokeInputBatch`（`kotlinx.serialization`）

## ビルド方法

```bash
./gradlew :app:testDebugUnitTest :app:assembleDebug
```

* `minSdk = 26` / `compileSdk = 36` / `targetSdk = 36`
* ビルド済みAPKは `app/build/outputs/apk/debug/app-debug.apk` に出力されます。
