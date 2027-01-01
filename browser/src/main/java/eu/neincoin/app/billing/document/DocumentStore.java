package eu.neincoin.app.billing.document;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import net.zetetic.database.sqlcipher.SQLiteDatabase;

import java.util.ArrayList;
import java.util.List;

import eu.neincoin.app.billing.data.BillingDb;

final class DocumentStore {
    private final SQLiteDatabase db;

    DocumentStore(Context context) {
        db = BillingDb.get(context).db();
    }

    long insert(DocumentItem item) {
        ContentValues values = new ContentValues();
        values.put("title", item.title);
        values.put("date", item.date);
        values.put("imagePath", item.imagePath);
        item.id = db.insertOrThrow("documents", null, values);
        return item.id;
    }

    DocumentItem find(long id) {
        try (Cursor cursor = db.query("documents", null, "id=?",
                new String[]{String.valueOf(id)}, null, null, null, "1")) {
            return cursor.moveToFirst() ? read(cursor) : null;
        }
    }

    List<DocumentItem> list() {
        try (Cursor cursor = db.query("documents", null, null, null,
                null, null, "title COLLATE NOCASE ASC, id ASC")) {
            List<DocumentItem> result = new ArrayList<>();
            while (cursor.moveToNext()) result.add(read(cursor));
            return result;
        }
    }

    void delete(long id) {
        db.delete("documents", "id=?", new String[]{String.valueOf(id)});
    }

    private static DocumentItem read(Cursor cursor) {
        DocumentItem item = new DocumentItem();
        item.id = cursor.getLong(cursor.getColumnIndexOrThrow("id"));
        item.title = string(cursor, "title");
        item.date = string(cursor, "date");
        item.imagePath = string(cursor, "imagePath");
        return item;
    }

    private static String string(Cursor cursor, String column) {
        int index = cursor.getColumnIndexOrThrow(column);
        return cursor.isNull(index) ? "" : cursor.getString(index);
    }
}
