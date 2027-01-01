package eu.neincoin.app.billing.io;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;

import java.io.File;
import java.io.FileNotFoundException;

public final class BillingShareProvider extends ContentProvider {
    @Override public boolean onCreate() {
        return true;
    }

    @Override public String getType(Uri uri) {
        String name = name(uri);
        if (name.endsWith(".pdf")) return "application/pdf";
        if (name.endsWith(".zip")) return "application/zip";
        if (name.endsWith(".neinbackup")) return "application/octet-stream";
        if (name.endsWith(".png")) return "image/png";
        if (name.endsWith(".jpg") || name.endsWith(".jpeg")) return "image/jpeg";
        return "application/octet-stream";
    }

    @Override public Cursor query(Uri uri, String[] projection, String selection,
                                  String[] selectionArgs, String sortOrder) {
        String name = name(uri);
        File file = file(getContext(), name);
        MatrixCursor cursor = new MatrixCursor(new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE});
        cursor.addRow(new Object[]{name, file.length()});
        return cursor;
    }

    @Override public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        if (!"r".equals(mode)) throw new FileNotFoundException("Read only");
        File file = file(getContext(), name(uri));
        if (!file.isFile()) throw new FileNotFoundException("Shared file not found");
        return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY);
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

    private static File file(android.content.Context context, String name) {
        File root = new File(context.getCacheDir(), "billing-share");
        try {
            String canonicalRoot = root.getCanonicalPath() + File.separator;
            File file = new File(root, name);
            if (!file.getCanonicalPath().startsWith(canonicalRoot)) throw new IllegalArgumentException("Unsafe path");
            return file;
        } catch (java.io.IOException error) {
            throw new IllegalArgumentException("Invalid path", error);
        }
    }

    private static String name(Uri uri) {
        String name = uri == null ? "" : uri.getLastPathSegment();
        if (name == null || !name.matches("[A-Za-z0-9._-]+") || name.contains("..")) {
            throw new IllegalArgumentException("Invalid shared file");
        }
        return name;
    }
}
