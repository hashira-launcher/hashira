# hashira アドオン

[English](addons.md) · [Español](addons.es.md) · **日本語**

アドオンは、**何かを確認して**ホーム画面にインジケーター（色付きのドット、絵文字、値）を表示する小さな JSON ファイルです。VPN は有効か？ 自分のサイトは動いているか？ 自宅サーバーは動いているか？ ビットコインの価格は？ といったことを表示できます。

アドオンはデータだけです。**コードは実行できません**。hashira は値を読み、比較し、描画するだけです。

## 2 分で作る最初のアドオン

1. 設定 → アドオン →「**アドオンを書く／貼り付ける**」を開きます。入力欄には、すぐに動く例が入っています。
2. 「**確認**」をタップします。問題があれば、その名前が正確に表示されます。問題がなければ、アドオンが何をするかが表示され、「**追加**」をタップするまで何もインストールされません。
3. ヘッダーの下にドットが表示されます。VPN が有効なら緑、そうでなければ赤です。

この例は `network` ソースを使うので、インターネットは不要です。以下の内容は、すべてこの例を土台にしています。

## 少しずつ作る

何かをする最小のアドオンから始めましょう。一度に 1 つずつ追加し、変更のたびに「**確認**」を使います。

**ステップ 1：値の取得元。** 必須なのは `name` と `source` だけです。

```json
{ "name": "My check", "source": { "type": "network" } }
```

**ステップ 2：何を表示するか。** `show.label` はドットの横のテキストです。`ok_when` はドットがいつ緑になるかを決めます。

```json
{
  "name": "My check",
  "source": { "type": "network" },
  "show": { "label": "VPN", "ok_when": { "field": "vpn", "equals": true } }
}
```

**ステップ 3：使える値を確認する。** 設定でアドオンをタップする（またはホーム画面でインジケーターを長押しする）と、下部の「**読み取る値**」に、見つかったすべての名前と値（例：`vpn = true`）が一覧表示されます。これが `field` や `text_field` で使える名前です。どんな Web API でも、最も早くアドオンを書く方法です。

**ステップ 4：色だけでなく値を表示する。** `text_field` はラベルの横に値を表示します。`ok_when` がなければ、インジケーターには良い・悪いの状態がなく、値だけが表示されます。

**ステップ 5：自分好みにする。** `icon` で絵文字、`format` で数値の書式、`on_tap` でタップ時の動作、`notify` で通知を指定できます。詳しくは下に説明があります。

ドットが灰色のときは、確認ができなかったということです。アドオンの詳細を開くと、「**直近の問題**」に理由（ネットワークなし、API がエラーを返した、項目が見つからないなど）が表示されます。

## レシピ

どれも「**アドオンを書く／貼り付ける**」にコピーして使えます。[`examples/addons`](../examples/addons) にも入っています。

### 通信は Mullvad を経由しているか？

```json
{
  "name": "Mullvad",
  "hosts": ["am.i.mullvad.net"],
  "source": { "type": "http_json", "url": "https://am.i.mullvad.net/json" },
  "show": {
    "label": "VPN",
    "text_field": "country",
    "ok_when": { "field": "mullvad_exit_ip", "equals": true }
  },
  "on_tap": { "type": "open_settings", "panel": "vpn" },
  "notify": { "when": "bad", "title": "Mullvad", "text": "通信が Mullvad を経由していません" }
}
```

### 自分のサイトは動いているか？（応答速度も）

`http_status` は HTTP ステータスだけを取得し、時間を測ります。ページの内容は読みません。

```json
{
  "name": "My site",
  "hosts": ["example.com"],
  "every_minutes": 5,
  "source": { "type": "http_status", "url": "https://example.com/" },
  "show": {
    "label": "Site",
    "icon": "🌐",
    "style": "both",
    "text_field": "ms",
    "format": { "suffix": " ms" },
    "ok_when": { "field": "up", "equals": true }
  },
  "notify": { "when": "bad", "text": "サイトがダウンしています" }
}
```

### 自宅サーバーは動いているか？

`tcp` はポートへの接続を開いてすぐに閉じるので、どんなサービスでも確認できます（ここでは 2283 番。たとえば Immich）。ホストは `hosts` にも書く必要があります。

```json
{
  "name": "Home server",
  "hosts": ["192.168.1.20"],
  "source": { "type": "tcp", "host": "192.168.1.20", "port": 2283 },
  "show": { "label": "Server", "icon": "🖥️", "ok_when": { "field": "up", "equals": true } },
  "notify": { "when": "change", "text": "自宅サーバーの状態が変わりました" }
}
```

### ビットコインの価格（動いたら矢印つき）

`ok_when` のない値表示です。`format` で `$76,975` のように書式を整え、`trend` で直近の変化の向きを ▲ か ▼ で示します。

```json
{
  "name": "Bitcoin",
  "hosts": ["api.coingecko.com"],
  "every_minutes": 15,
  "source": {
    "type": "http_json",
    "url": "https://api.coingecko.com/api/v3/simple/price?ids=bitcoin&vs_currencies=usd"
  },
  "show": {
    "label": "BTC",
    "icon": "₿",
    "text_field": "bitcoin.usd",
    "trend": true,
    "format": { "decimals": 0, "prefix": "$", "group": true }
  }
}
```

ある価格を超えたときに通知してほしい場合は、`"ok_when": { "field": "bitcoin.usd", "gt": 100000 }` と `"notify": { "when": "ok", "text": "ビットコインが 100,000 ドルを超えました" }` を追加します（`bitcoin-alert.json` を参照）。

### そのほかのアイデア

- **機内モードへのショートカット：** `network` ソース、`ok_when` は `online` が `true`、`on_tap` は `open_settings` で `airplane`。
- **バッテリー残量低下：** `battery` ソース、`ok_when` は `level` が `20` より大きい、`notify` は `bad` のとき。
- **JSON を返す任意の API：** `http_json` を使い、「**読み取る値**」で項目名を探します。

## リファレンス

### トップレベル

| キー | 意味 |
| --- | --- |
| `name` | 名前（1〜24 文字）。 |
| `id` | 省略可。小文字、数字、ハイフン。省略すると名前から作られます。同じ `id` のアドオンをインストールすると置き換えられます。 |
| `hosts` | アドオンが接続するサイトやサーバー（最大 5 つ）。ソースがインターネットを使う場合は必須です。 |
| `every_minutes` | ランチャーが表示されている間の確認間隔。既定は 15。あとからアドオンの詳細で変更できます。最小値は `http_json` と `http_status` が 5、それ以外は 1。 |
| `source` | 値の取得元。 |
| `show` | 見た目。 |
| `on_tap` | タップ時の動作。 |
| `notify` | 状態が変わったときの通知。 |

hashira は知らないキーを拒否し、使えるキーを教えてくれるので、タイプミスを見逃すことはありません。

### ソース

| `source.type` | 追加のキー | 使える値 | インターネット |
| --- | --- | --- | --- |
| `http_json` | `url`（https） | URL が返す JSON オブジェクトの任意の値。入れ子はドットで指定：`location.city`、`items.0.name`。 | 使う（`hosts` のサイトのみ） |
| `http_status` | `url`（https） | `up`（true または false）、`status`（HTTP コード）、`ms`（応答時間） | 使う |
| `tcp` | `host`、`port` | `up`（true または false）、`ms` | 使う（宣言したホスト） |
| `network` | なし | `online`、`wifi`、`cellular`、`vpn`（true または false） | 使わない |
| `battery` | なし | `level`（0〜100）、`charging`（true または false） | 使わない |

端末にネットワークがまったくないときは、インターネットを使うアドオンは赤ではなく灰色で表示されます。サイトやサーバーの問題ではないためです。

### Show

| キー | 意味 |
| --- | --- |
| `label` | 短いテキスト（最大 12 文字）。 |
| `icon` | 絵文字、または数文字。 |
| `style` | `dot`（既定）、`icon`（絵文字だけ。テキストの色が状態を示します）、`both`。`icon` を指定した場合の既定は `icon` です。 |
| `ok_when` | 緑にする条件。`field` と、`equals`、`not_equals`、`contains`（文字列）、`gt`（より大きい）、`lt`（より小さい）のうちちょうど 1 つを使います。省略すると、インジケーターは値だけを表示します。 |
| `text_field` | ラベルの横に表示する値。 |
| `format` | 数値用：`decimals`（0〜8）、`prefix`、`suffix`（最大 6 文字）、`group`（桁区切り）。 |
| `trend` | `true` にすると、値の直近の変化の向きを ▲ または ▼ で表示します。 |
| `ok_color`、`bad_color`、`neutral_color` | `green`、`red`、`yellow`、`blue`、`white`、`gray`、または `#RRGGBB`。既定は緑、赤、白。 |

確認できなかったときは、インジケーターは灰色になります。

### タップ時の動作（`on_tap`）

| `type` | 追加のキー | 動作 |
| --- | --- | --- |
| `open_app` | `package` | インストール済みのアプリを開く。 |
| `open_url` | `url`（https） | ブラウザでリンクを開く。 |
| `open_settings` | `panel`：`internet`、`airplane`、`wifi`、`vpn`、`bluetooth` | その Android 設定画面を開く。 |
| `broadcast` | `package`、`action`、省略可の `extras`（文字列、最大 8 つ） | 1 つのアプリにシグナルを送る。たとえば Tasker のタスクを実行する。 |

`on_tap` がない場合、タップすると現在の状態が表示されます。

### 通知（`notify`）

`{ "when": "bad", "title": "省略可", "text": "メッセージ" }`。`when` は `bad`（正常でなくなった）、`ok`（正常に戻った）、`change`（変化した）のいずれかです。最初の確認では通知されません。通知を使うアドオンを承認すると、hashira が通知の許可を求めます。`notify` があるアドオンは、バックグラウンドでも約 15 分ごとに確認されます。

## 移動、一時停止、間隔の変更

設定でアドオンをタップするか、ホーム画面でインジケーターを**長押し**します。

- **確認の間隔：** どのくらいの頻度で確認するか。
- **表示する場所：** 標準、上または下（左・中央・右）、または**自由**。自由にすると、インジケーターを好きな場所にドラッグでき、その場所に残ります。
- **一時停止：** 確認をやめて非表示にします（削除はしません）。
- **今すぐ確認**、**削除**。

設定 → アドオンでは、標準のインジケーターを、ヘッダーの下、ドットの列、またはその両方のどれで表示するかも選べます。

## セキュリティ

- アドオンは**コードを実行できません**。hashira は値を読み、比較し、描画するだけです。
- 接続できるのは宣言したホストだけで、**https**（`tcp` を除く）のみ、Cookie・追加ヘッダー・リダイレクトなし、短いタイムアウトとサイズ制限（64 KB）があります。`http_status` と `tcp` は何も読み取りません。
- インストール前に、接続先、タップ時の動作、通知を確認して承認します。
- 取り込んだファイルはアプリの専用ストレージに保存され、設定のバックアップには含まれません。
- サイトやサーバーを確認すると、どのリクエストでも同じように、相手にあなたの IP アドレスが伝わります。内容を理解したアドオンだけをインストールしてください。

## アドオンにできないこと

- **機内モードの切り替え。** Android ではシステムアプリにしか許可されていません。タップで機内モードの画面を開くか、必要な権限を持つ自動化アプリにシグナルを送ることができます。
- **Wi-Fi ネットワーク名（SSID）の取得。** Android では位置情報の権限が必要で、hashira はそれを要求しません。`network.wifi` は、Wi-Fi に接続していることだけを示します。
- **暗号化されていない `http://` アドレスの確認。** https のみ許可されます。自分のネットワーク内のサービスには `tcp` を使ってください。

## Tasker

`broadcast` で Tasker にタスクの実行を依頼できます。

```json
"on_tap": {
  "type": "broadcast",
  "package": "<お使いの端末の Tasker のパッケージ名>",
  "action": "net.dinglisch.android.tasker.ACTION_TASK",
  "extras": { "task_name": "MyTask" }
}
```

Tasker の設定で「外部アクセスを許可」がオンで、かつ hashira が Tasker の `PERMISSION_RUN_TASKS` 権限を持っている場合のみ受け付けられます。hashira はこの権限を宣言していますが、Android が付与するのは Tasker が hashira より**先に**インストールされていた場合だけです（そうでなければ hashira を再インストールしてください）。Tasker を使わない場合は、ビルド時に `AndroidManifest.xml` からその行を削除できます。
