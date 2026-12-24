package jp.masamasa1029.defaultbrowserswitcher;

import android.content.Context;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

/**
 * Shizukuが起動する特権プロセス側で動く処理。
 *
 * このクラスのコードはアプリ本体ではなく、Shizukuが用意した
 * shellまたはroot権限のプロセスで実行される。そのため、
 * 通常アプリでは通らない cmd role コマンドが通る。
 * 画面や通常のAndroid APIはここでは使わない。
 */
public class BrowserRoleUserService extends IBrowserRoleService.Stub {

    /** Shizukuの作法で、Contextを受け取るコンストラクタが要る。 */
    public BrowserRoleUserService(Context context) {
    }

    /** cmd role を実行して、終了コードを返す。 */
    @Override
    public int setDefaultBrowser(String packageName) {
        try {
            Process process = new ProcessBuilder(
                    "cmd", "role", "add-role-holder", "--user", "0",
                    "android.app.role.BROWSER", packageName, "1")
                    .redirectErrorStream(true)
                    .start();
            // 出力を読み切らないと、コマンド側が詰まることがある。
            try (InputStream inputStream = process.getInputStream()) {
                ByteArrayOutputStream outputBuffer =
                        new ByteArrayOutputStream();
                byte[] chunk = new byte[4096];
                int readLength;
                while ((readLength = inputStream.read(chunk)) != -1) {
                    outputBuffer.write(chunk, 0, readLength);
                }
                outputBuffer.toString(StandardCharsets.UTF_8.name());
            }
            return process.waitFor();
        } catch (Exception exception) {
            return -1;
        }
    }

    /** Shizukuから切り離されたら、プロセスごと終わる。 */
    @Override
    public void destroy() {
        System.exit(0);
    }
}
