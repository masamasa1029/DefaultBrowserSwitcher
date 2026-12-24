# DefaultBrowserSwitcher

デフォルトブラウザを切り替える小さなAndroidアプリ
（rootまたはShizukuが必要）。

- アプリ画面で、インストール済みブラウザの一覧から好きなものを
  タップしてデフォルトに切り替えられる。
- アプリ画面で複数のブラウザにチェックを付けると、クイック設定
  タイルを押すたびに、チェックした順番でデフォルトが巡回する。
- タイルのアイコンとサブタイトルは、現在のデフォルトブラウザの
  アイコンと名前になる。

通常アプリには他アプリをデフォルトブラウザにする口が無いため、
特権経由で `cmd role add-role-holder` を実行する。経路は2つあり、
Shizukuの許可が出ていればShizukuを、無ければrootを使う。

- Shizukuを使う場合: Shizukuを起動した状態でアプリ画面を開き、
  「Shizukuの許可を求める」から許可する。rootは要らない。
- rootを使う場合: root許可が必要で、許可の確認画面が出ない
  root環境では、先にroot管理アプリ側でこのアプリへ許可しておく。

通信権限は無く、ブラウザ一覧の取得に必要な範囲だけ
マニフェストの `queries` で宣言している。

クイック設定タイルは編集画面から「ブラウザ」を追加する。
タイルを長押しすると、このアプリの画面が開く。

対応はAndroid 12以降。

## ビルド

Javaアプリで、依存はShizuku APIライブラリだけ。Gradleを使わず、
Android SDKツールだけでAPKを作る `build-manual.sh` を使う
(ライブラリはMaven Centralから取得してSHA-256を照合する)。署名鍵は
環境変数 `SIGNING_KEYSTORE` と
`SIGNING_KEYSTORE_PASSWORD_FILE` で渡す。

GitHub Actionsでもビルドできる。Actionsタブ →「Build」→
「Run workflow」で、署名済みAPKがReleasesへ添付される
(署名鍵はリポジトリのSecretsから復元する)。
