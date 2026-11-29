# MyNote

ローカルファーストで動作する、自分専用の Android ネイティブ手書きノート・PDF注釈・AI学習アプリ（Kotlin + Jetpack Compose + `androidx.ink`）。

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
