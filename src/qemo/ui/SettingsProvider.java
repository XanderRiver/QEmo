package qemo.ui;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;

/**
 * 极简设置存取：本进程用 SharedPreferences；
 * QQ 模块通过 qemo.QUERY 广播询问，值以广播回传（不需要任何权限）。
 * 另保留 content://qemo.settings 的 call("get") 以便调试。
 */
public class SettingsProvider extends ContentProvider {

    private static final String SP = "qemo";
    private static final String KEY = "show_placeholder";
    private static final String AUTHORITY = "qemo.settings";

    static SharedPreferences sp(Context c) {
        return c.getSharedPreferences(SP, Context.MODE_PRIVATE);
    }

    public static boolean isShowPlaceholder(Context c) {
        return sp(c).getBoolean(KEY, false);
    }

    public static void setShowPlaceholder(Context c, boolean v) {
        sp(c).edit().putBoolean(KEY, v).apply();
    }

    @Override
    public boolean onCreate() {
        return true;
    }

    @Override
    public Bundle call(String method, String arg, Bundle extras) {
        Bundle b = new Bundle();
        b.putBoolean(KEY, isShowPlaceholder(getContext()));
        return b;
    }

    @Override
    public Cursor query(Uri uri, String[] projection, String selection, String[] selectionArgs, String sortOrder) {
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
    public int update(Uri uri, ContentValues values, String selection, String[] selectionArgs) {
        return 0;
    }
}
