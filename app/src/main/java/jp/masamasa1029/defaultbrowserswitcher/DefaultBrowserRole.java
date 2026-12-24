package jp.masamasa1029.defaultbrowserswitcher;

import android.content.Context;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.regex.Pattern;

/**
 * デフォルトブラウザの切り替え。
 *
 * 用語ガイド:
 * - ロール (role): デフォルトブラウザのような「既定の担当」を表す
 *   Androidの仕組み。ブラウザ用は android.app.role.BROWSER
 * - cmd role: ロールの担当を変えるシェルコマンド
 *
 * 通常アプリには他アプリをデフォルトブラウザにする口が無いため、
 * 特権経由で cmd role を実行する。使える経路は2つで、
 * Shizukuの許可が出ていればそちらを、無ければrootを使う。
 * 末尾のフラグ 1 は、切り替え時にブラウザのプロセスを殺さない指定。
 */
final class DefaultBrowserRole {

    /** シェルへ渡してよいパッケージ名の形。 */
    private static final Pattern PACKAGE_NAME_PATTERN =
            Pattern.compile("[A-Za-z0-9_]+(\\.[A-Za-z0-9_]+)+");

    private DefaultBrowserRole() {
    }

    /**
     * 指定したブラウザをデフォルトにする。
     * 切り替え後に読み直して、実際に変わったことまで確認する。
     */
    static void switchDefaultBrowser(Context context, String packageName)
            throws Exception {
        if (!PACKAGE_NAME_PATTERN.matcher(packageName).matches()) {
            throw new IllegalArgumentException(
                    "package name is not valid: " + packageName);
        }
        Exception failure = null;
        boolean shizukuGranted = ShizukuSwitch.isGranted();
        if (shizukuGranted) {
            try {
                ShizukuSwitch.switchDefaultBrowser(context, packageName);
            } catch (Exception exception) {
                failure = exception;
            }
        }
        if (failure != null || !shizukuGranted) {
            try {
                switchViaRoot(packageName);
                failure = null;
            } catch (Exception exception) {
                if (failure == null) {
                    failure = exception;
                }
            }
        }
        if (failure != null) {
            throw failure;
        }

        String currentPackageName =
                BrowserCatalog.currentDefaultPackageName(context);
        if (!packageName.equals(currentPackageName)) {
            throw new IllegalStateException(
                    "default browser did not change to " + packageName
                            + " (current: " + currentPackageName + ")");
        }
    }

    /** root経由で cmd role を実行する。 */
    private static void switchViaRoot(String packageName) throws Exception {
        String command = "cmd role add-role-holder --user 0 "
                + "android.app.role.BROWSER " + packageName + " 1";
        Process process = new ProcessBuilder("su", "-c", command)
                .redirectErrorStream(true)
                .start();
        String output;
        try (InputStream inputStream = process.getInputStream()) {
            ByteArrayOutputStream outputBuffer = new ByteArrayOutputStream();
            byte[] chunk = new byte[4096];
            int readLength;
            while ((readLength = inputStream.read(chunk)) != -1) {
                outputBuffer.write(chunk, 0, readLength);
            }
            output = outputBuffer.toString(StandardCharsets.UTF_8.name());
        }
        if (process.waitFor() != 0) {
            throw new SecurityException(
                    "cmd role failed: " + output.trim());
        }
    }
}
