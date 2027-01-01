package eu.neincoin.app.billing.work;

import android.content.ContentValues;
import android.database.Cursor;
import net.zetetic.database.sqlcipher.SQLiteDatabase;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;

import eu.neincoin.app.billing.settings.BillingFormat;

final class WorkStore {
    private WorkStore() {}

    static Map<String, BigDecimal> year(SQLiteDatabase db, int year) {
        Map<String, BigDecimal> result = new LinkedHashMap<>();
        String start = String.format(java.util.Locale.ROOT, "%04d-01-01", year);
        String end = String.format(java.util.Locale.ROOT, "%04d-01-01", year + 1);
        try (Cursor cursor = db.query("work_days", new String[]{"date", "hours"},
                "date>=? AND date<?", new String[]{start, end}, null, null, "date ASC")) {
            while (cursor.moveToNext()) {
                result.put(cursor.getString(0),
                        BillingFormat.parseDecimal(cursor.getString(1), BigDecimal.ZERO));
            }
        }
        return result;
    }

    static BigDecimal defaultHours(SQLiteDatabase db) {
        BigDecimal value = BigDecimal.valueOf(8);
        try (Cursor cursor = db.query("settings", new String[]{"value"}, "key=?",
                new String[]{"daily_hours"}, null, null, null)) {
            if (cursor.moveToFirst()) {
                value = BillingFormat.parseDecimal(cursor.getString(0), BigDecimal.valueOf(8));
            }
        }
        return value.signum() < 0 ? BigDecimal.valueOf(8) : value;
    }

    static void setDay(SQLiteDatabase db, String date, BigDecimal hours) {
        ContentValues values = new ContentValues();
        values.put("date", date);
        values.put("hours", hours.toPlainString());
        db.insertWithOnConflict("work_days", null, values, SQLiteDatabase.CONFLICT_REPLACE);
    }

    static void deleteDay(SQLiteDatabase db, String date) {
        db.delete("work_days", "date=?", new String[]{date});
    }
}
