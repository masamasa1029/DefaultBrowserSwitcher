# DefaultBrowserSwitcher

デフォルトブラウザを切り替える小さなAndroidアプリ（root必須）。

- アプリ画面で、インストール済みブラウザの一覧から好きなものを
  タップしてデフォルトに切り替えられる。
- アプリ画面で複数のブラウザにチェックを付けると、クイック設定
  タイルを押すたびに、チェックした順番でデフォルトが巡回する。
- タイルのアイコンとサブタイトルは、現在のデフォルトブラウザの
  アイコンと名前になる。

通常アプリには他アプリをデフォルトブラウザにする口が無いため、
root経由で `cmd role add-role-holder` を実行する。初回にroot許可が
必要。通信権限は無く、ブラウザ一覧の取得に必要な範囲だけ
マニフェストの `queries` で宣言している。

対応はAndroid 12以降。

## ビルド

依存ライブラリなしのJavaアプリ。Gradleを使わず、Android SDK
ツールだけでAPKを作る `build-manual.sh` を使う。署名鍵は
環境変数 `SIGNING_KEYSTORE` と
`SIGNING_KEYSTORE_PASSWORD_FILE` で渡す。

GitHub Actionsでもビルドできる。Actionsタブ →「Build」→
「Run workflow」で、署名済みAPKがReleasesへ添付される
(署名鍵はリポジトリのSecretsから復元する)。
