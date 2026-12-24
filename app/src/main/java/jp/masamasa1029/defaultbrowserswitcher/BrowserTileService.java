package jp.masamasa1029.defaultbrowserswitcher;

import android.content.ComponentName;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.Icon;
import android.os.Handler;
import android.os.SystemClock;
import android.util.Log;
import android.os.Looper;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;
import android.widget.Toast;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * クイック設定タイル。
 * タップするたびに、選んだブラウザの間でデフォルトを巡回させる。
 * アイコンとサブタイトルは現在のデフォルトブラウザのものにする。
 */
public class BrowserTileService extends TileService {

    /** 変換済みタイルアイコンの置き場。プロセスが生きている間だけ持つ。 */
    private static final Map<String, Icon> TILE_ICON_CACHE =
            new ConcurrentHashMap<>();

    /** ブラウザ表示名の置き場。プロセスが生きている間だけ持つ。 */
    private static final Map<String, String> LABEL_CACHE =
            new ConcurrentHashMap<>();

    /** 切り替えコマンドを順番に実行する作業列。 */
    private final ExecutorService switchExecutor =
            Executors.newSingleThreadExecutor();

    /** タイルに今表示しているブラウザ。先行表示の起点になる。 */
    private String displayedPackageName;

    /** 切り替え要求の通し番号。最後の要求だけ結果を知らせる。 */
    private int switchRequestCount;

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
        // 巡回対象の名前とアイコンを先に作っておくと、
        // タップ時の表示が速い。パネル表示の裏で進める。
        new Thread(() -> {
            for (String packageName : CycleSelectionStore.load(this)) {
                labelForPackageName(packageName);
                iconForPackageName(packageName);
            }
        }).start();
    }

    /** タップされたら巡回リストの次のブラウザへ切り替える。 */
    @Override
    public void onClick() {
        super.onClick();
        long clickStartMillis = SystemClock.elapsedRealtime();
        // タップ直後の表示を速くするため、存在確認はここではしない。
        // 入っていないブラウザは切り替え時に失敗として知らせる。
        List<String> cyclePackageNames = CycleSelectionStore.load(this);
        if (cyclePackageNames.size() < 2) {
            Toast.makeText(this,
                    "巡回するブラウザをアプリで2つ以上選んでね",
                    Toast.LENGTH_LONG).show();
            updateTileState();
            return;
        }
        // 連打でも巡回が進むよう、起点は表示中のブラウザにする。
        String startingPackageName = displayedPackageName != null
                ? displayedPackageName
                : BrowserCatalog.currentDefaultPackageName(this);
        String nextPackageName = CycleOrder.nextPackageName(
                cyclePackageNames, startingPackageName);
        if (nextPackageName == null) {
            updateTileState();
            return;
        }

        // コマンドの完了を待たずにタイルを先に切り替えて表示する。
        // 失敗したら本当の状態へ戻す。
        updateTileStateFor(nextPackageName);
        long tileUpdateMillis =
                SystemClock.elapsedRealtime() - clickStartMillis;
        Log.d("BrowserTileService", "tile updated in "
                + tileUpdateMillis + "ms");
        int requestNumber = ++switchRequestCount;
        Handler mainHandler = new Handler(Looper.getMainLooper());
        switchExecutor.execute(() -> {
            long switchStartMillis = SystemClock.elapsedRealtime();
            Exception failure = null;
            try {
                DefaultBrowserRole.switchDefaultBrowser(
                        this, nextPackageName);
            } catch (Exception exception) {
                failure = exception;
            }
            Exception resultFailure = failure;
            mainHandler.post(() -> {
                if (resultFailure != null) {
                    updateTileState();
                    Toast.makeText(this,
                            "切り替えられなかったよ。タイル長押しでアプリを開いて許可を確認してね",
                            Toast.LENGTH_LONG).show();
                } else if (requestNumber == switchRequestCount) {
                    // 遅さの切り分け用に、所要時間をしばらく表示する。
                    long switchMillis = SystemClock.elapsedRealtime()
                            - switchStartMillis;
                    Toast.makeText(this,
                            "デフォルトブラウザ: "
                                    + labelForPackageName(nextPackageName)
                                    + "（表示" + tileUpdateMillis
                                    + "ms・切替" + switchMillis + "ms）",
                            Toast.LENGTH_LONG).show();
                }
            });
        });
    }

    /** タイルのアイコン・名前・状態を現在のデフォルトに合わせる。 */
    private void updateTileState() {
        updateTileStateFor(
                BrowserCatalog.currentDefaultPackageName(this));
    }

    /** タイルのアイコン・名前・状態を指定したブラウザに合わせる。 */
    private void updateTileStateFor(String currentPackageName) {
        Tile tile = getQsTile();
        if (tile == null) {
            return;
        }
        displayedPackageName = currentPackageName;
        tile.setLabel("ブラウザ");
        if (currentPackageName == null) {
            tile.setState(Tile.STATE_INACTIVE);
            tile.setSubtitle("未設定");
            tile.setIcon(Icon.createWithResource(
                    this, R.drawable.ic_tile_browser));
            tile.setContentDescription(
                    "デフォルトブラウザは未設定。タップで切り替え");
        } else {
            String currentLabel = labelForPackageName(currentPackageName);
            tile.setState(Tile.STATE_ACTIVE);
            tile.setSubtitle(currentLabel);
            tile.setIcon(iconForPackageName(currentPackageName));
            tile.setContentDescription("現在のデフォルトブラウザは "
                    + currentLabel + "。タップで次のブラウザへ切り替え");
        }
        tile.updateTile();
    }

    /** ブラウザ表示名を、覚えたものがあればそれを使う。 */
    private String labelForPackageName(String packageName) {
        String cachedLabel = LABEL_CACHE.get(packageName);
        if (cachedLabel != null) {
            return cachedLabel;
        }
        String label = BrowserCatalog.labelForPackageName(this, packageName);
        LABEL_CACHE.put(packageName, label);
        return label;
    }

    /**
     * ブラウザ自身のアプリアイコンをタイル用アイコンにする。
     * 取れなければ地球儀のアイコンへ戻す。
     *
     * クイック設定のアイコンは単色に染められ、色は消えて
     * 透明度だけが残る。そのまま渡すと丸いアイコンはただの円盤に
     * なって見分けが付かないため、明るさを透明度へ変換して
     * アイコン内部の模様が残るようにする。
     * 明るい部分ほど透明に、暗い部分ほど濃くなる。
     */
    private Icon iconForPackageName(String packageName) {
        Icon cachedIcon = TILE_ICON_CACHE.get(packageName);
        if (cachedIcon != null) {
            return cachedIcon;
        }
        Drawable drawable =
                BrowserCatalog.iconForPackageName(this, packageName);
        if (drawable == null) {
            return Icon.createWithResource(this, R.drawable.ic_tile_browser);
        }
        int iconSizePixels = 96;
        Bitmap bitmap = Bitmap.createBitmap(
                iconSizePixels, iconSizePixels, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        drawable.setBounds(0, 0, iconSizePixels, iconSizePixels);
        drawable.draw(canvas);

        int[] pixels = new int[iconSizePixels * iconSizePixels];
        bitmap.getPixels(pixels, 0, iconSizePixels,
                0, 0, iconSizePixels, iconSizePixels);
        for (int index = 0; index < pixels.length; index++) {
            int pixel = pixels[index];
            int originalAlpha = (pixel >>> 24) & 0xFF;
            int red = (pixel >> 16) & 0xFF;
            int green = (pixel >> 8) & 0xFF;
            int blue = pixel & 0xFF;
            int luminance = (red * 299 + green * 587 + blue * 114) / 1000;
            int patternAlpha = Math.min(255, (255 - luminance) * 3 / 2);
            int alpha = originalAlpha * patternAlpha / 255;
            pixels[index] = (alpha << 24) | 0x00FFFFFF;
        }
        bitmap.setPixels(pixels, 0, iconSizePixels,
                0, 0, iconSizePixels, iconSizePixels);
        Icon tileIcon = Icon.createWithBitmap(bitmap);
        TILE_ICON_CACHE.put(packageName, tileIcon);
        return tileIcon;
    }
}
