package eu.neincoin.app.billing.expense;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import net.zetetic.database.sqlcipher.SQLiteDatabase;

import java.util.ArrayList;
import java.util.List;

import eu.neincoin.app.billing.data.BillingDb;

public final class ExpenseStore {
    private final SQLiteDatabase db;

    public ExpenseStore(Context context) {
        this(BillingDb.get(context).db());
    }

    ExpenseStore(SQLiteDatabase db) {
        this.db = db;
    }

    public long insert(Expense expense) {
        long id = db.insertOrThrow("expenses", null, values(expense));
        expense.id = id;
        return id;
    }

    public void update(Expense expense) {
        db.update("expenses", values(expense), "id=?", new String[]{String.valueOf(expense.id)});
    }

    public void delete(long id) {
        db.delete("expenses", "id=?", new String[]{String.valueOf(id)});
    }

    public Expense find(long id) {
        try (Cursor cursor = db.query("expenses", null, "id=?",
                new String[]{String.valueOf(id)}, null, null, null, "1")) {
            return cursor.moveToFirst() ? read(cursor) : null;
        }
    }

    public List<Expense> list(String category, Integer year) {
        Filter filter = new Filter(category, year);
        try (Cursor cursor = db.query("expenses", null, filter.where, filter.args,
                null, null, "date ASC, id ASC")) {
            List<Expense> result = new ArrayList<>();
            while (cursor.moveToNext()) result.add(read(cursor));
            return result;
        }
    }

    public double netTotal(String category, Integer year) {
        Filter filter = new Filter(category, year);
        String sql = "SELECT SUM(COALESCE(amount,0)-COALESCE(excluded,0)) FROM expenses";
        if (filter.where != null) sql += " WHERE " + filter.where;
        try (Cursor cursor = db.rawQuery(sql, filter.args)) {
            return cursor.moveToFirst() && !cursor.isNull(0) ? cursor.getDouble(0) : 0;
        }
    }

    static double netTotal(Iterable<Expense> expenses) {
        double total = 0;
        for (Expense expense : expenses) total += expense.net();
        return total;
    }

    private static ContentValues values(Expense expense) {
        ContentValues values = new ContentValues();
        values.put("title", expense.title);
        values.put("date", expense.date);
        if (expense.amount == null) values.putNull("amount");
        else values.put("amount", expense.amount);
        values.put("excluded", expense.excluded);
        values.put("category", expense.category);
        values.put("imagePath", expense.imagePath);
        return values;
    }

    private static Expense read(Cursor cursor) {
        Expense expense = new Expense();
        expense.id = cursor.getLong(cursor.getColumnIndexOrThrow("id"));
        expense.title = value(cursor, "title");
        expense.date = value(cursor, "date");
        int amount = cursor.getColumnIndexOrThrow("amount");
        expense.amount = cursor.isNull(amount) ? null : cursor.getDouble(amount);
        int excluded = cursor.getColumnIndexOrThrow("excluded");
        expense.excluded = cursor.isNull(excluded) ? 0 : cursor.getDouble(excluded);
        expense.category = value(cursor, "category");
        expense.imagePath = value(cursor, "imagePath");
        return expense;
    }

    private static String value(Cursor cursor, String column) {
        int index = cursor.getColumnIndexOrThrow(column);
        return cursor.isNull(index) ? "" : cursor.getString(index);
    }

    private static final class Filter {
        final String where;
        final String[] args;

        Filter(String category, Integer year) {
            if (category != null && year != null) {
                where = "category=? AND date LIKE ?";
                args = new String[]{category, year + "-%"};
            } else if (category != null) {
                where = "category=?";
                args = new String[]{category};
            } else if (year != null) {
                where = "date LIKE ?";
                args = new String[]{year + "-%"};
            } else {
                where = null;
                args = null;
            }
        }
    }
}
