package jp.masamasa1029.defaultbrowserswitcher;

import android.app.Activity;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.graphics.Insets;
import android.os.Handler;
import android.os.Looper;
import android.view.LayoutInflater;
import android.view.WindowInsets;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.ImageView;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import rikka.shizuku.Shizuku;

/**
 * ブラウザ一覧の画面。
 * 行をタップするとそのブラウザをデフォルトにし、
 * 右のチェックでクイック設定タイルの巡回対象と順番を選ぶ。
 */
public class MainActivity extends Activity {

    private static final int SHIZUKU_PERMISSION_REQUEST_CODE = 1;

    private TextView currentDefaultLabel;
    private TextView privilegeStatusLabel;
    private Button shizukuPermissionButton;
    private BrowserListAdapter browserListAdapter;
    private final List<BrowserCatalog.BrowserEntry> browsers =
            new ArrayList<>();
    private List<String> cyclePackageNames = new ArrayList<>();
    private String currentDefaultPackageName;
    private boolean switching;

    /** 画面を作り、一覧とボタンの動作を結び付ける。 */
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        // Android 15以降は画面がステータスバー裏まで広がるため、
        // バーの高さ分を余白へ足す。
        View rootLayout = findViewById(R.id.rootLayout);
        rootLayout.setOnApplyWindowInsetsListener((view, windowInsets) -> {
            int basePaddingPixels =
                    Math.round(16 * getResources().getDisplayMetrics().density);
            Insets systemBarInsets =
                    windowInsets.getInsets(WindowInsets.Type.systemBars());
            view.setPadding(
                    basePaddingPixels + systemBarInsets.left,
                    basePaddingPixels + systemBarInsets.top,
                    basePaddingPixels + systemBarInsets.right,
                    basePaddingPixels + systemBarInsets.bottom);
            return windowInsets;
        });

        currentDefaultLabel = findViewById(R.id.currentDefaultLabel);
        ListView browserListView = findViewById(R.id.browserListView);
        browserListAdapter = new BrowserListAdapter();
        browserListView.setAdapter(browserListAdapter);
        browserListView.setOnItemClickListener(
                (parent, view, position, id) ->
                        switchToBrowser(browsers.get(position)));

        Button reloadButton = findViewById(R.id.reloadButton);
        reloadButton.setOnClickListener(view -> reloadBrowsers());

        privilegeStatusLabel = findViewById(R.id.privilegeStatusLabel);
        shizukuPermissionButton =
                findViewById(R.id.shizukuPermissionButton);
        shizukuPermissionButton.setOnClickListener(view ->
                ShizukuSwitch.requestPermission(
                        SHIZUKU_PERMISSION_REQUEST_CODE));

        // Shizukuの許可結果と、起動・停止を画面へ反映する。
        Shizuku.addRequestPermissionResultListener(
                shizukuPermissionResultListener);
        Shizuku.addBinderReceivedListenerSticky(
                shizukuBinderReceivedListener);
        Shizuku.addBinderDeadListener(shizukuBinderDeadListener);
    }

    /** Shizukuの許可結果を受け取る。 */
    private final Shizuku.OnRequestPermissionResultListener
            shizukuPermissionResultListener = (requestCode, grantResult) -> {
        if (requestCode != SHIZUKU_PERMISSION_REQUEST_CODE) {
            return;
        }
        runOnUiThread(() -> {
            updatePrivilegeStatus();
            Toast.makeText(this,
                    grantResult == PackageManager.PERMISSION_GRANTED
                            ? "Shizukuの許可が出たよ"
                            : "Shizukuの許可が出なかったよ",
                    Toast.LENGTH_SHORT).show();
        });
    };

    /** Shizukuが起動したら状態表示を更新する。 */
    private final Shizuku.OnBinderReceivedListener
            shizukuBinderReceivedListener =
            () -> runOnUiThread(this::updatePrivilegeStatus);

    /** Shizukuが止まったら状態表示を更新する。 */
    private final Shizuku.OnBinderDeadListener shizukuBinderDeadListener =
            () -> runOnUiThread(this::updatePrivilegeStatus);

    /** 画面を閉じるときにShizukuのリスナーを外す。 */
    @Override
    protected void onDestroy() {
        Shizuku.removeRequestPermissionResultListener(
                shizukuPermissionResultListener);
        Shizuku.removeBinderReceivedListener(
                shizukuBinderReceivedListener);
        Shizuku.removeBinderDeadListener(shizukuBinderDeadListener);
        super.onDestroy();
    }

    /** rootとShizukuのどちらで切り替えるかを表示する。 */
    private void updatePrivilegeStatus() {
        if (ShizukuSwitch.isGranted()) {
            privilegeStatusLabel.setText("切り替え方法: Shizuku（許可済み）");
            shizukuPermissionButton.setVisibility(View.GONE);
        } else if (ShizukuSwitch.isAvailable()) {
            privilegeStatusLabel.setText(
                    "切り替え方法: root（Shizukuは未許可）");
            shizukuPermissionButton.setVisibility(View.VISIBLE);
        } else {
            privilegeStatusLabel.setText(
                    "切り替え方法: root（Shizukuは起動していない）");
            shizukuPermissionButton.setVisibility(View.GONE);
        }
    }

    /** 画面へ戻るたびに一覧と現在のデフォルトを読み直す。 */
    @Override
    protected void onResume() {
        super.onResume();
        reloadBrowsers();
    }

    /** ブラウザ一覧・現在のデフォルト・巡回対象を読み直して表示する。 */
    private void reloadBrowsers() {
        browsers.clear();
        browsers.addAll(BrowserCatalog.listBrowsers(this));
        currentDefaultPackageName =
                BrowserCatalog.currentDefaultPackageName(this);

        // 巡回対象から、もう入っていないブラウザを取り除く。
        Set<String> installedPackageNames = new HashSet<>();
        for (BrowserCatalog.BrowserEntry browser : browsers) {
            installedPackageNames.add(browser.packageName);
        }
        cyclePackageNames = CycleSelectionStore.load(this);
        if (cyclePackageNames.retainAll(installedPackageNames)) {
            CycleSelectionStore.save(this, cyclePackageNames);
        }

        if (currentDefaultPackageName == null) {
            currentDefaultLabel.setText("現在のデフォルト: 未設定");
        } else {
            currentDefaultLabel.setText("現在のデフォルト: "
                    + BrowserCatalog.labelForPackageName(
                            this, currentDefaultPackageName));
        }
        browserListAdapter.notifyDataSetChanged();
        updatePrivilegeStatus();
    }

    /** タップされたブラウザをデフォルトへ切り替える。 */
    private void switchToBrowser(BrowserCatalog.BrowserEntry browser) {
        if (switching) {
            return;
        }
        if (browser.packageName.equals(currentDefaultPackageName)) {
            Toast.makeText(this,
                    browser.label + " はもうデフォルトだよ",
                    Toast.LENGTH_SHORT).show();
            return;
        }
        switching = true;
        currentDefaultLabel.setText("切り替え中…");
        Handler mainHandler = new Handler(Looper.getMainLooper());
        new Thread(() -> {
            Exception failure = null;
            try {
                DefaultBrowserRole.switchDefaultBrowser(
                        this, browser.packageName);
            } catch (Exception exception) {
                failure = exception;
            }
            Exception resultFailure = failure;
            mainHandler.post(() -> {
                switching = false;
                reloadBrowsers();
                if (resultFailure == null) {
                    BrowserTileService.requestUpdate(this);
                    Toast.makeText(this,
                            "デフォルトを " + browser.label + " にしたよ",
                            Toast.LENGTH_SHORT).show();
                } else {
                    Toast.makeText(this,
                            "切り替えられなかったよ。rootかShizukuの許可を確認してね",
                            Toast.LENGTH_LONG).show();
                }
            });
        }).start();
    }

    /** 巡回対象のチェックが変わったら、順番ごと保存して番号を振り直す。 */
    private void onCycleCheckChanged(String packageName, boolean checked) {
        if (checked) {
            if (!cyclePackageNames.contains(packageName)) {
                cyclePackageNames.add(packageName);
            }
        } else {
            cyclePackageNames.remove(packageName);
        }
        CycleSelectionStore.save(this, cyclePackageNames);
        browserListAdapter.notifyDataSetChanged();
    }

    /** ブラウザ一覧の1行ずつを組み立てるアダプタ。 */
    private class BrowserListAdapter extends BaseAdapter {

        @Override
        public int getCount() {
            return browsers.size();
        }

        @Override
        public BrowserCatalog.BrowserEntry getItem(int position) {
            return browsers.get(position);
        }

        @Override
        public long getItemId(int position) {
            return position;
        }

        @Override
        public View getView(int position, View convertView,
                ViewGroup parent) {
            View rowView = convertView;
            if (rowView == null) {
                rowView = LayoutInflater.from(MainActivity.this)
                        .inflate(R.layout.row_browser, parent, false);
            }
            BrowserCatalog.BrowserEntry browser = getItem(position);

            ImageView iconImage = rowView.findViewById(R.id.browserIconImage);
            iconImage.setImageDrawable(browser.icon);

            TextView nameLabel = rowView.findViewById(R.id.browserNameLabel);
            nameLabel.setText(browser.label);

            TextView packageLabel =
                    rowView.findViewById(R.id.browserPackageLabel);
            packageLabel.setText(browser.packageName);

            TextView statusLabel =
                    rowView.findViewById(R.id.browserStatusLabel);
            boolean isCurrentDefault =
                    browser.packageName.equals(currentDefaultPackageName);
            statusLabel.setText(isCurrentDefault ? "現在のデフォルト" : "");
            statusLabel.setVisibility(
                    isCurrentDefault ? View.VISIBLE : View.GONE);

            int cycleIndex = cyclePackageNames.indexOf(browser.packageName);
            TextView cycleOrderLabel =
                    rowView.findViewById(R.id.cycleOrderLabel);
            cycleOrderLabel.setText(
                    cycleIndex >= 0 ? String.valueOf(cycleIndex + 1) : "");

            CheckBox cycleCheckBox = rowView.findViewById(R.id.cycleCheckBox);
            // 再利用された行で前のリスナーが誤って働かないよう、先に外す。
            cycleCheckBox.setOnCheckedChangeListener(null);
            cycleCheckBox.setChecked(cycleIndex >= 0);
            cycleCheckBox.setOnCheckedChangeListener(
                    (buttonView, isChecked) -> onCycleCheckChanged(
                            browser.packageName, isChecked));
            return rowView;
        }
    }
}
