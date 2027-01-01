package eu.neincoin.app.billing.expense;

import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;
import android.provider.OpenableColumns;

import java.io.File;
import java.io.IOException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import eu.neincoin.app.billing.data.BillingFiles;

final class ExpenseImport {
    static final String[] MIME_TYPES = {"application/pdf", "image/jpeg", "image/png"};

    private ExpenseImport() {}

    static List<Uri> uris(Intent data) {
        List<Uri> result = new ArrayList<>();
        if (data == null) return result;
        if (data.getClipData() != null) {
            for (int i = 0; i < data.getClipData().getItemCount(); i++) {
                Uri uri = data.getClipData().getItemAt(i).getUri();
                if (uri != null) result.add(uri);
            }
        } else if (data.getData() != null) {
            result.add(data.getData());
        }
        return result;
    }

    static boolean supported(Context context, Uri uri) {
        String type;
        try {
            type = context.getContentResolver().getType(uri);
        } catch (RuntimeException error) {
            type = null;
        }
        if ("application/pdf".equals(type) || "image/jpeg".equals(type) || "image/png".equals(type)) return true;
        String name = displayName(context, uri).toLowerCase(Locale.ROOT);
        return name.endsWith(".pdf") || name.endsWith(".jpg") || name.endsWith(".jpeg") || name.endsWith(".png");
    }

    static String copy(Context context, Uri uri) throws IOException {
        File folder = new File(BillingFiles.root(context), "expenses");
        Set<String> before = names(folder);
        try {
            return BillingFiles.copyImport(context, uri, "expenses");
        } catch (IOException | RuntimeException error) {
            if (folder.isDirectory()) {
                File[] files = folder.listFiles();
                if (files != null) for (File file : files) {
                    if (file.isFile() && !before.contains(file.getName())) file.delete();
                }
            }
            throw error;
        }
    }

    static Uri cameraUri(Context context) {
        ContentValues values = new ContentValues();
        values.put(MediaStore.Images.Media.DISPLAY_NAME, "expense-" + System.currentTimeMillis() + ".jpg");
        values.put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg");
        Uri collection = MediaStore.Images.Media.EXTERNAL_CONTENT_URI;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            values.put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/NEIN");
            collection = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY);
        }
        return context.getContentResolver().insert(collection, values);
    }

    static void delete(Context context, Uri uri) {
        if (uri == null) return;
        try {
            context.getContentResolver().delete(uri, null, null);
        } catch (RuntimeException ignored) {
        }
    }

    static String displayName(Context context, Uri uri) {
        String name = null;
        try (Cursor cursor = context.getContentResolver().query(uri,
                new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) name = cursor.getString(0);
        } catch (RuntimeException ignored) {
        }
        if (name == null) name = uri.getLastPathSegment();
        return name == null || name.isEmpty() ? "receipt.jpg" : name;
    }

    static String baseName(Context context, Uri uri) {
        String name = displayName(context, uri);
        int dot = name.lastIndexOf('.');
        return dot > 0 ? name.substring(0, dot) : name;
    }

    static String today() {
        return LocalDate.now().toString();
    }

    static boolean isPdf(String path) {
        return path != null && path.toLowerCase(Locale.ROOT).endsWith(".pdf");
    }

    private static Set<String> names(File folder) {
        Set<String> result = new HashSet<>();
        File[] files = folder.listFiles();
        if (files != null) for (File file : files) result.add(file.getName());
        return result;
    }
}
