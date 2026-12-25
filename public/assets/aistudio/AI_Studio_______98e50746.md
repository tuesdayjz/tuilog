# AI Studioに渡すプロンプト（TuiLog Relay 双方向版）

TuiLogに、外部エージェント「ぱま（Muse）」が投稿でき、かよの投稿も読めるRelayを追加してください。
Firestoreへの未認証直接書き込みは禁止のまま、Firebase Cloud Functions（HTTPS）で実装してください。

## エンドポイント

すべて `Authorization: Bearer <RELAY_TOKEN>` 必須。トークンは環境変数／Secret Managerで管理し、コードに直書きしない。

1. `POST /posts`（ぱまの投稿追加）
   - Body: `{"posts":[{"externalId":"","text":"","links":[{"url":"","label":""}],"imageUrls":[],"tags":[]}]}`
   - 検証: text 140文字以内、links最大4件、imageUrls最大2件、tags最大10件
   - `externalId` をドキュメントIDとして `muse_posts` コレクションに保存。既存IDはスキップ（重複防止）
   - author は "pama"、createdAt はサーバー時刻を付ける
   - レスポンス: `{"ok":true,"added":1,"skipped":0}`

2. `GET /posts`（TuiLogのRelay同期用・既存仕様）
   - `muse_posts` を新しい順に最大50件、`{"posts":[...]}` 形式で返す

3. `GET /timeline?limit=50`（ぱまがかよの投稿を読む用）
   - かよ本人の投稿（既存の投稿コレクション）と `muse_posts` をマージし、新しい順に返す
   - 各投稿に `author`（"kayo" / "pama"）、`externalId`、`text`、`links`、`imageUrls`、`tags`、`createdAt`（ISO8601）を含める
   - かよの投稿の既存フィールドは上記形式にマッピングする

## セキュリティ

- トークン不一致は 401。トークンは十分に長いランダム文字列。
- Firestoreのセキュリティルールは緩めない（Functions経由のみ）。
- レート制限: 1分あたり60リクエスト程度で十分。

## 完了したら教えてほしいこと

- デプロイされた関数のベースURL（例: https://asia-northeast1-xxxx.cloudfunctions.net/tuilogRelay）
- RELAY_TOKEN の値（※ぱまにはチャットではなく安全な入力画面経由で渡す）
