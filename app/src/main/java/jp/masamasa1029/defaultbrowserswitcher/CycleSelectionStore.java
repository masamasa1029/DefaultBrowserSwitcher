package jp.masamasa1029.defaultbrowserswitcher;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.List;

/**
 * 巡回対象に選んだブラウザの保存。
 * チェックした順番のまま、パッケージ名を改行区切りで持つ。
 */
final class CycleSelectionStore {

    private static final String PREFERENCES_NAME = "cycle_selection";
    private static final String KEY_PACKAGE_NAMES = "package_names";

    private CycleSelectionStore() {
    }

    /** 保存してある巡回対象を、選んだ順番で返す。 */
    static List<String> load(Context context) {
        SharedPreferences preferences = context.getSharedPreferences(
                PREFERENCES_NAME, Context.MODE_PRIVATE);
        String savedText = preferences.getString(KEY_PACKAGE_NAMES, "");
        List<String> packageNames = new ArrayList<>();
        if (savedText != null && !savedText.isEmpty()) {
            for (String packageName : savedText.split("\n")) {
                if (!packageName.isEmpty()
                        && !packageNames.contains(packageName)) {
                    packageNames.add(packageName);
                }
            }
        }
        return packageNames;
    }

    /** 巡回対象を順番ごと保存する。 */
    static void save(Context context, List<String> packageNames) {
        context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_PACKAGE_NAMES,
                        String.join("\n", packageNames))
                .apply();
    }
}
