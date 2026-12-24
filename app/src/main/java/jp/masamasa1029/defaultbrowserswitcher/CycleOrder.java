package jp.masamasa1029.defaultbrowserswitcher;

import java.util.List;

/**
 * クイック設定タイルで巡回する順番の計算。
 * Androidに依存しないので、そのまま単体で確かめられる。
 */
final class CycleOrder {

    private CycleOrder() {
    }

    /**
     * 次にデフォルトにするパッケージ名を返す。
     * 現在のデフォルトが巡回リストにあればその次 (末尾なら先頭)、
     * リストに無ければ先頭。リストが空なら null。
     */
    static String nextPackageName(
            List<String> cyclePackageNames, String currentPackageName) {
        if (cyclePackageNames.isEmpty()) {
            return null;
        }
        int currentIndex = currentPackageName == null
                ? -1
                : cyclePackageNames.indexOf(currentPackageName);
        if (currentIndex < 0) {
            return cyclePackageNames.get(0);
        }
        return cyclePackageNames.get(
                (currentIndex + 1) % cyclePackageNames.size());
    }
}
