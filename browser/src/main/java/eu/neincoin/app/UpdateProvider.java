package eu.neincoin.app;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;

import java.io.File;
import java.io.FileNotFoundException;

public final class UpdateProvider extends ContentProvider {
    private static final String APK_PATH = "nein-update.apk";

    static Uri apkUri() {
        return Uri.parse("content://" + BuildConfig.APPLICATION_ID + ".updates/" + APK_PATH);
    }

    @Override public boolean onCreate() {
        return true;
    }

    @Override public String getType(Uri uri) {
        checkUri(uri);
        return "application/vnd.android.package-archive";
    }

    @Override public Cursor query(Uri uri, String[] projection, String selection,
                                  String[] selectionArgs, String sortOrder) {
        File apk = apkFile(uri);
        MatrixCursor cursor = new MatrixCursor(new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE});
        cursor.addRow(new Object[]{APK_PATH, apk.length()});
        return cursor;
    }

    @Override public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        if (!"r".equals(mode)) throw new FileNotFoundException("Read only");
        return ParcelFileDescriptor.open(apkFile(uri), ParcelFileDescriptor.MODE_READ_ONLY);
    }

    @Override public Uri insert(Uri uri, ContentValues values) {
        throw new UnsupportedOperationException("Read only");
    }

    @Override public int delete(Uri uri, String selection, String[] selectionArgs) {
        throw new UnsupportedOperationException("Read only");
    }

    @Override public int update(Uri uri, ContentValues values, String selection, String[] selectionArgs) {
        throw new UnsupportedOperationException("Read only");
    }

    private File apkFile(Uri uri) {
        checkUri(uri);
        File apk = new File(new File(getContext().getCacheDir(), "updates"), APK_PATH);
        if (!apk.isFile()) throw new IllegalStateException("Update not found");
        return apk;
    }

    private static void checkUri(Uri uri) {
        if (uri == null || !apkUri().equals(uri)) throw new IllegalArgumentException("Unknown update URI");
    }
}
