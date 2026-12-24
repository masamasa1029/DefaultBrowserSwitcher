package jp.masamasa1029.defaultbrowserswitcher;

import android.content.ComponentName;
import android.content.Context;
import android.content.ServiceConnection;
import android.content.pm.PackageManager;
import android.os.IBinder;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import rikka.shizuku.Shizuku;

/**
 * Shizuku経由の切り替え。
 *
 * 用語ガイド:
 * - Shizuku: rootなしでも、adb (shell) 権限のプロセスを常駐させて
 *   アプリへ貸してくれる仕組み。利用者がShizukuアプリを起動して
 *   このアプリへ許可しておく必要がある。
 * - UserService: Shizukuが特権プロセスで動かしてくれる自前の処理。
 *   ここでは BrowserRoleUserService が cmd role を実行する。
 */
final class ShizukuSwitch {

    private ShizukuSwitch() {
    }

    /** Shizukuが起動していて、使える状態かどうか。 */
    static boolean isAvailable() {
        try {
            return Shizuku.pingBinder() && !Shizuku.isPreV11();
        } catch (Exception exception) {
            return false;
        }
    }

    /** このアプリへShizukuの許可が出ているかどうか。 */
    static boolean isGranted() {
        if (!isAvailable()) {
            return false;
        }
        try {
            return Shizuku.checkSelfPermission()
                    == PackageManager.PERMISSION_GRANTED;
        } catch (Exception exception) {
            return false;
        }
    }

    /** Shizukuの許可を求める画面を出す。結果はリスナーへ届く。 */
    static void requestPermission(int requestCode) {
        Shizuku.requestPermission(requestCode);
    }

    /**
     * UserServiceへつないで切り替えを実行する。
     * 呼び出し側は別スレッドで呼ぶこと (接続待ちで止まるため)。
     */
    static void switchDefaultBrowser(Context context, String packageName)
            throws Exception {
        Shizuku.UserServiceArgs userServiceArgs =
                new Shizuku.UserServiceArgs(new ComponentName(
                        context.getPackageName(),
                        BrowserRoleUserService.class.getName()))
                        .daemon(false)
                        .processNameSuffix("browser-role")
                        .debuggable(false)
                        .version(1);

        CountDownLatch connectedLatch = new CountDownLatch(1);
        AtomicReference<IBinder> serviceBinder = new AtomicReference<>();
        ServiceConnection serviceConnection = new ServiceConnection() {
            @Override
            public void onServiceConnected(
                    ComponentName name, IBinder binder) {
                serviceBinder.set(binder);
                connectedLatch.countDown();
            }

            @Override
            public void onServiceDisconnected(ComponentName name) {
                connectedLatch.countDown();
            }
        };

        Shizuku.bindUserService(userServiceArgs, serviceConnection);
        try {
            if (!connectedLatch.await(10, TimeUnit.SECONDS)
                    || serviceBinder.get() == null) {
                throw new IllegalStateException(
                        "ShizukuのUserServiceへつなげなかった");
            }
            IBrowserRoleService browserRoleService =
                    IBrowserRoleService.Stub.asInterface(serviceBinder.get());
            int exitCode = browserRoleService.setDefaultBrowser(packageName);
            if (exitCode != 0) {
                throw new SecurityException(
                        "Shizuku経由のcmd roleが失敗した (終了コード "
                                + exitCode + ")");
            }
        } finally {
            try {
                Shizuku.unbindUserService(
                        userServiceArgs, serviceConnection, true);
            } catch (Exception ignored) {
                // 切り離しに失敗しても、切り替え結果には影響しない。
            }
        }
    }
}
