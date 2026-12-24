// Shizuku経由で特権プロセス側に実行させる処理の窓口。
// 実体は BrowserRoleUserService で、shellまたはrootの権限で動く。
package jp.masamasa1029.defaultbrowserswitcher;

interface IBrowserRoleService {
    // 指定したブラウザをデフォルトにして、コマンドの終了コードを返す。
    int setDefaultBrowser(String packageName) = 1;

    // Shizukuの作法で、プロセス終了用にこの番号で宣言する。
    void destroy() = 16777114;
}
