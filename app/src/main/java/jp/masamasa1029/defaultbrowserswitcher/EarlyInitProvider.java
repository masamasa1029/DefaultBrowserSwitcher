package jp.masamasa1029.defaultbrowserswitcher;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.net.Uri;

import rikka.shizuku.ShizukuProvider;

/**
 * ShizukuProviderより先に起動して、Suiの自動初期化を止めるための窓口。
 *
 * SuiはMagiskモジュール版のShizukuで、入っていない環境では
 * プロセス起動のたびに無駄な確認が走る。このアプリはroot経由でも
 * 切り替えられるため、Suiが無くても困らない。
 * マニフェストの initOrder を大きくして、ShizukuProviderより
 * 先に作られるようにしてある。
 */
public class EarlyInitProvider extends ContentProvider {

    @Override
    public boolean onCreate() {
        ShizukuProvider.disableAutomaticSuiInitialization();
        return true;
    }

    @Override
    public Cursor query(Uri uri, String[] projection, String selection,
            String[] selectionArgs, String sortOrder) {
        return null;
    }

    @Override
    public String getType(Uri uri) {
        return null;
    }

    @Override
    public Uri insert(Uri uri, ContentValues values) {
        return null;
    }

    @Override
    public int delete(Uri uri, String selection, String[] selectionArgs) {
        return 0;
    }

    @Override
    public int update(Uri uri, ContentValues values, String selection,
            String[] selectionArgs) {
        return 0;
    }
}
