package jp.masamasa1029.defaultbrowserswitcher;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.os.Handler;
import android.os.Looper;
import android.widget.RemoteViews;
import android.widget.Toast;

import java.util.List;

/**
 * ホーム画面ウィジェット。現在のデフォルトブラウザのアイコンと名前を出し、
 * タップで巡回対象の次のブラウザへ切り替える。
 *
 * タイルと違い、タップはブロードキャストで届くため、
 * SystemUIのタイル接続待ちを経由しない。
 */
public class BrowserWidgetProvider extends AppWidgetProvider {

    /** ウィジェットがタップされたときに届く合図。 */
    private static final String ACTION_CYCLE_BROWSER =
            "jp.masamasa1029.defaultbrowserswitcher.ACTION_CYCLE_BROWSER";

    @Override
    public void onUpdate(Context context, AppWidgetManager appWidgetManager,
            int[] appWidgetIds) {
        for (int appWidgetId : appWidgetIds) {
            appWidgetManager.updateAppWidget(appWidgetId,
                    buildRemoteViews(context));
        }
    }

    @Override
    public void onReceive(Context context, Intent intent) {
        super.onReceive(context, intent);
        if (!ACTION_CYCLE_BROWSER.equals(intent.getAction())) {
            return;
        }
        // 切り替えは時間がかかるため、別スレッドで進める。
        PendingResult pendingResult = goAsync();
        new Thread(() -> {
            try {
                cycleToNextBrowser(context);
            } finally {
                pendingResult.finish();
            }
        }).start();
    }

    /** 巡回対象の次のブラウザへ切り替えて、表示を更新する。 */
    private void cycleToNextBrowser(Context context) {
        List<String> cyclePackageNames = CycleSelectionStore.load(context);
        if (cyclePackageNames.isEmpty()) {
            showToast(context,
                    "巡回対象が選ばれていません。アプリで選んでください");
            return;
        }
        String currentPackageName =
                BrowserCatalog.currentDefaultPackageName(context);
        String nextPackageName = CycleOrder.nextPackageName(
                cyclePackageNames, currentPackageName);
        if (nextPackageName == null) {
            return;
        }
        try {
            DefaultBrowserRole.switchDefaultBrowser(context, nextPackageName);
            updateAllWidgets(context);
            showToast(context, "デフォルトブラウザ: "
                    + BrowserCatalog.labelForPackageName(
                            context, nextPackageName));
        } catch (Exception exception) {
            updateAllWidgets(context);
            showToast(context,
                    "切り替えに失敗しました。rootまたはShizukuの許可を確認してください");
        }
    }

    /** 置かれている全ウィジェットの表示を今の状態に合わせる。 */
    static void updateAllWidgets(Context context) {
        AppWidgetManager appWidgetManager =
                AppWidgetManager.getInstance(context);
        int[] appWidgetIds = appWidgetManager.getAppWidgetIds(
                new ComponentName(context, BrowserWidgetProvider.class));
        RemoteViews remoteViews = buildRemoteViews(context);
        for (int appWidgetId : appWidgetIds) {
            appWidgetManager.updateAppWidget(appWidgetId, remoteViews);
        }
    }

    /** 現在のデフォルトブラウザに合わせたウィジェット表示を作る。 */
    private static RemoteViews buildRemoteViews(Context context) {
        RemoteViews remoteViews = new RemoteViews(
                context.getPackageName(), R.layout.widget_browser);
        String currentPackageName =
                BrowserCatalog.currentDefaultPackageName(context);
        if (currentPackageName != null) {
            remoteViews.setTextViewText(R.id.widget_label,
                    BrowserCatalog.labelForPackageName(
                            context, currentPackageName));
            Bitmap iconBitmap = browserIconBitmap(context, currentPackageName);
            if (iconBitmap != null) {
                remoteViews.setImageViewBitmap(R.id.widget_icon, iconBitmap);
            }
        } else {
            remoteViews.setTextViewText(R.id.widget_label, "未設定");
        }
        Intent cycleIntent = new Intent(context, BrowserWidgetProvider.class)
                .setAction(ACTION_CYCLE_BROWSER);
        PendingIntent cyclePendingIntent = PendingIntent.getBroadcast(
                context, 0, cycleIntent,
                PendingIntent.FLAG_UPDATE_CURRENT
                        | PendingIntent.FLAG_IMMUTABLE);
        remoteViews.setOnClickPendingIntent(
                R.id.widget_root, cyclePendingIntent);
        return remoteViews;
    }

    /** ブラウザ自身のアプリアイコンを画像にする。取れなければnull。 */
    private static Bitmap browserIconBitmap(Context context,
            String packageName) {
        try {
            Drawable iconDrawable = context.getPackageManager()
                    .getApplicationIcon(packageName);
            int iconSizePixels = 144;
            Bitmap iconBitmap = Bitmap.createBitmap(iconSizePixels,
                    iconSizePixels, Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(iconBitmap);
            iconDrawable.setBounds(0, 0, iconSizePixels, iconSizePixels);
            iconDrawable.draw(canvas);
            return iconBitmap;
        } catch (Exception exception) {
            return null;
        }
    }

    /** メインスレッドでトーストを出す。 */
    private void showToast(Context context, String message) {
        new Handler(Looper.getMainLooper()).post(() ->
                Toast.makeText(context, message, Toast.LENGTH_SHORT).show());
    }
}
