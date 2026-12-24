package jp.masamasa1029.defaultbrowserswitcher;

import android.content.ComponentName;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.Icon;
import android.os.Handler;
import android.os.Looper;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * クイック設定タイル。
 * タップするたびに、選んだブラウザの間でデフォルトを巡回させる。
 * アイコンとサブタイトルは現在のデフォルトブラウザのものにする。
 */
public class BrowserTileService extends TileService {

    private boolean switching;

    /** アプリ側で切り替えた後などに、タイル表示の更新を頼む。 */
    static void requestUpdate(Context context) {
        TileService.requestListeningState(context,
                new ComponentName(context, BrowserTileService.class));
    }

    /** タイルが追加されたら現在の状態を反映する。 */
    @Override
    public void onTileAdded() {
        super.onTileAdded();
        updateTileState();
    }

    /** パネルが開いてタイルが見えるたびに現在の状態を反映する。 */
    @Override
    public void onStartListening() {
        super.onStartListening();
        updateTileState();
    }

    /** タップされたら巡回リストの次のブラウザへ切り替える。 */
    @Override
    public void onClick() {
        super.onClick();
        if (switching) {
            return;
        }
        List<String> cyclePackageNames = installedCyclePackageNames();
        if (cyclePackageNames.size() < 2) {
            Toast.makeText(this,
                    "巡回するブラウザをアプリで2つ以上選んでね",
                    Toast.LENGTH_LONG).show();
            updateTileState();
            return;
        }
        String nextPackageName = CycleOrder.nextPackageName(
                cyclePackageNames,
                BrowserCatalog.currentDefaultPackageName(this));
        if (nextPackageName == null) {
            updateTileState();
            return;
        }

        switching = true;
        Handler mainHandler = new Handler(Looper.getMainLooper());
        new Thread(() -> {
            Exception failure = null;
            try {
                DefaultBrowserRole.switchDefaultBrowser(
                        this, nextPackageName);
            } catch (Exception exception) {
                failure = exception;
            }
            Exception resultFailure = failure;
            mainHandler.post(() -> {
                switching = false;
                updateTileState();
                if (resultFailure == null) {
                    Toast.makeText(this,
                            "デフォルトブラウザ: "
                                    + BrowserCatalog.labelForPackageName(
                                            this, nextPackageName),
                            Toast.LENGTH_SHORT).show();
                } else {
                    Toast.makeText(this,
                            "切り替えられなかったよ。root許可を確認してね",
                            Toast.LENGTH_LONG).show();
                }
            });
        }).start();
    }

    /** 巡回対象のうち、今も入っているブラウザだけを順番どおりに返す。 */
    private List<String> installedCyclePackageNames() {
        Set<String> installedPackageNames = new HashSet<>();
        for (BrowserCatalog.BrowserEntry browser
                : BrowserCatalog.listBrowsers(this)) {
            installedPackageNames.add(browser.packageName);
        }
        List<String> cyclePackageNames = new ArrayList<>();
        for (String packageName : CycleSelectionStore.load(this)) {
            if (installedPackageNames.contains(packageName)) {
                cyclePackageNames.add(packageName);
            }
        }
        return cyclePackageNames;
    }

    /** タイルのアイコン・名前・状態を現在のデフォルトに合わせる。 */
    private void updateTileState() {
        Tile tile = getQsTile();
        if (tile == null) {
            return;
        }
        String currentPackageName =
                BrowserCatalog.currentDefaultPackageName(this);
        tile.setLabel("ブラウザ切替");
        if (currentPackageName == null) {
            tile.setState(Tile.STATE_INACTIVE);
            tile.setSubtitle("未設定");
            tile.setIcon(Icon.createWithResource(
                    this, R.drawable.ic_tile_browser));
            tile.setContentDescription(
                    "デフォルトブラウザは未設定。タップで切り替え");
        } else {
            String currentLabel = BrowserCatalog.labelForPackageName(
                    this, currentPackageName);
            tile.setState(Tile.STATE_ACTIVE);
            tile.setSubtitle(currentLabel);
            tile.setIcon(iconForPackageName(currentPackageName));
            tile.setContentDescription("現在のデフォルトブラウザは "
                    + currentLabel + "。タップで次のブラウザへ切り替え");
        }
        tile.updateTile();
    }

    /**
     * ブラウザ自身のアプリアイコンをタイル用アイコンにする。
     * 取れなければ地球儀のアイコンへ戻す。
     */
    private Icon iconForPackageName(String packageName) {
        Drawable drawable =
                BrowserCatalog.iconForPackageName(this, packageName);
        if (drawable == null) {
            return Icon.createWithResource(this, R.drawable.ic_tile_browser);
        }
        int iconSizePixels = 144;
        Bitmap bitmap = Bitmap.createBitmap(
                iconSizePixels, iconSizePixels, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        drawable.setBounds(0, 0, iconSizePixels, iconSizePixels);
        drawable.draw(canvas);
        return Icon.createWithBitmap(bitmap);
    }
}
