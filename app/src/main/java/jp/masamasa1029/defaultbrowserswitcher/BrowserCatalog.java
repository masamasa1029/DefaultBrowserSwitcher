package jp.masamasa1029.defaultbrowserswitcher;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Build;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * インストール済みブラウザの一覧と、現在のデフォルトブラウザの取得。
 *
 * 用語ガイド:
 * - BROWSABLE: ブラウザから開けることを示すIntentカテゴリ
 * - ResolveInfo: Intentを受け取れるアプリの情報
 *
 * ブラウザ候補は、Android自身がデフォルトブラウザの資格判定に使う
 * 方法で集める。queryIntentActivities は通常、デフォルトブラウザが
 * 設定済みだとその1件しか返さないため、MATCH_ALL 等のフラグを付けて
 * 全候補を取り、exported で全Web URLを受け取れるものだけに絞る。
 * 他アプリが見える範囲はマニフェストの queries 宣言でブラウザに限ってある。
 */
final class BrowserCatalog {

    /** ブラウザ1件分の表示情報。 */
    static final class BrowserEntry {
        final String packageName;
        final String label;
        final Drawable icon;

        BrowserEntry(String packageName, String label, Drawable icon) {
            this.packageName = packageName;
            this.label = label;
            this.icon = icon;
        }
    }

    private BrowserCatalog() {
    }

    /** 汎用URLを開くためのIntentを作る。 */
    private static Intent browseIntent(String scheme) {
        Intent intent = new Intent(Intent.ACTION_VIEW,
                Uri.parse(scheme + "://example.com/"));
        intent.addCategory(Intent.CATEGORY_BROWSABLE);
        return intent;
    }

    /**
     * デフォルトブラウザの資格があるアプリ一覧を取る。
     * Android自身の資格判定と同じIntentとフラグを使う。
     * MATCH_ALL が無いと、デフォルト設定済みのブラウザ1件しか返らない。
     */
    private static List<ResolveInfo> queryBrowserActivities(
            PackageManager packageManager) {
        Intent browserIntent = new Intent(Intent.ACTION_VIEW);
        browserIntent.addCategory(Intent.CATEGORY_BROWSABLE);
        browserIntent.setData(Uri.fromParts("http", "", null));
        int queryFlags = PackageManager.MATCH_ALL
                | PackageManager.MATCH_DIRECT_BOOT_AWARE
                | PackageManager.MATCH_DIRECT_BOOT_UNAWARE
                | PackageManager.MATCH_DEFAULT_ONLY;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            return packageManager.queryIntentActivities(browserIntent,
                    PackageManager.ResolveInfoFlags.of(queryFlags));
        }
        return packageManager.queryIntentActivities(
                browserIntent, queryFlags);
    }

    /** Intentの既定の受け取り先を取る。無ければ null。 */
    private static ResolveInfo resolveDefaultActivity(
            PackageManager packageManager, Intent intent) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            return packageManager.resolveActivity(intent,
                    PackageManager.ResolveInfoFlags.of(
                            PackageManager.MATCH_DEFAULT_ONLY));
        }
        return packageManager.resolveActivity(
                intent, PackageManager.MATCH_DEFAULT_ONLY);
    }

    /**
     * インストール済みブラウザを名前順に返す。
     * 自分自身と、選択ダイアログを出す android パッケージは除く。
     */
    static List<BrowserEntry> listBrowsers(Context context) {
        PackageManager packageManager = context.getPackageManager();
        Map<String, BrowserEntry> browserByPackageName = new HashMap<>();
        for (ResolveInfo resolveInfo
                : queryBrowserActivities(packageManager)) {
            String packageName = resolveInfo.activityInfo.packageName;
            if (!resolveInfo.activityInfo.exported
                    || !handlesAllWebDataUris(resolveInfo)
                    || packageName.equals(context.getPackageName())
                    || packageName.equals("android")
                    || browserByPackageName.containsKey(packageName)) {
                continue;
            }
            CharSequence label = resolveInfo.loadLabel(packageManager);
            browserByPackageName.put(packageName, new BrowserEntry(
                    packageName,
                    label != null ? label.toString() : packageName,
                    resolveInfo.loadIcon(packageManager)));
        }

        List<BrowserEntry> browsers =
                new ArrayList<>(browserByPackageName.values());
        browsers.sort(Comparator
                .comparing((BrowserEntry entry) -> entry.label,
                        String.CASE_INSENSITIVE_ORDER)
                .thenComparing(entry -> entry.packageName));
        return browsers;
    }

    /**
     * 全てのWeb URLを受け取れるアプリかどうか。
     * Androidの資格判定が使う handleAllWebDataURI は公開SDKに無いため
     * リフレクションで読み、読めない端末では候補から外さない。
     * 資格が無いアプリを選んだ場合は、切り替え時に失敗として知らせる。
     */
    private static boolean handlesAllWebDataUris(ResolveInfo resolveInfo) {
        try {
            return ResolveInfo.class
                    .getField("handleAllWebDataURI")
                    .getBoolean(resolveInfo);
        } catch (Exception exception) {
            return true;
        }
    }

    /**
     * 現在のデフォルトブラウザのパッケージ名を返す。
     * デフォルトが未設定で選択ダイアログが出る状態なら null。
     */
    static String currentDefaultPackageName(Context context) {
        ResolveInfo resolveInfo = resolveDefaultActivity(
                context.getPackageManager(), browseIntent("https"));
        if (resolveInfo == null
                || resolveInfo.activityInfo == null
                || "android".equals(resolveInfo.activityInfo.packageName)) {
            return null;
        }
        return resolveInfo.activityInfo.packageName;
    }

    /** そのパッケージが今も入っているかどうか。 */
    static boolean isInstalled(Context context, String packageName) {
        try {
            context.getPackageManager().getApplicationInfo(packageName, 0);
            return true;
        } catch (PackageManager.NameNotFoundException exception) {
            return false;
        }
    }

    /** パッケージ名から表示名を取る。取れなければパッケージ名そのもの。 */
    static String labelForPackageName(Context context, String packageName) {
        try {
            PackageManager packageManager = context.getPackageManager();
            return packageManager.getApplicationLabel(
                    packageManager.getApplicationInfo(packageName, 0))
                    .toString();
        } catch (PackageManager.NameNotFoundException exception) {
            return packageName;
        }
    }

    /** パッケージ名からアプリアイコンを取る。取れなければ null。 */
    static Drawable iconForPackageName(Context context, String packageName) {
        try {
            return context.getPackageManager()
                    .getApplicationIcon(packageName);
        } catch (PackageManager.NameNotFoundException exception) {
            return null;
        }
    }
}
