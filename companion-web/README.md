# MyNote Cross-Platform Companion (Windows / Mac / Web)

Windows・macOS・Linux・タブレット等のブラウザから、Android版 MyNote のノート一覧表示・全文検索・ライブ閲覧・手書き追記・コメント投稿・PDFダウンロードを行えるクロスプラットフォーム コンパニオンクライアントです。

## 使い方
1. Android側 MyNote で **「E-Ink / PC・Web連携」** またはエディタの **「共同編集・Webミラー・PC連携」** からローカルHTTPサーバーを起動します。
2. 表示された `http://<端末IP>:8765/companion` を PC / Mac のブラウザで開くか、`companion-web/index.html` を開いて上記URLを入力し「LAN接続」を押します。
3. オフライン時は「ローカルファイルを開く」から書き出した `.md` / `.json` ノートをそのまま閲覧できます。
