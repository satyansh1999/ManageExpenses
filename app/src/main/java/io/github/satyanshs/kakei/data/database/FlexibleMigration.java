package io.github.satyanshs.kakei.data.database;

import android.database.Cursor;

import androidx.annotation.NonNull;
import androidx.room.migration.Migration;
import androidx.sqlite.db.SupportSQLiteDatabase;

import java.util.ArrayList;
import java.util.List;

/**
 * Database version 9 (app v13 to v15) to version 10 (app v16): a category says whether spending on it is
 * flexible, and an expense can say so itself. No table is copied. No expense says anything yet, so
 * the {@link io.github.satyanshs.kakei.logic.insights.FlexibleRule} decides for all of them.
 */
final class FlexibleMigration extends Migration {
    FlexibleMigration() {
        super(9, 10);
    }

    // Must match app/schemas/.../10.json, or Room refuses to open the database.
    @Override
    public void migrate(@NonNull SupportSQLiteDatabase db) {
        db.execSQL("ALTER TABLE expenses ADD COLUMN `flexible` INTEGER");
        db.execSQL("ALTER TABLE categories ADD COLUMN `flexible` INTEGER NOT NULL DEFAULT 1");
        setCategories(db);
    }

    /** Gives all categories what {@link BuiltInLabels#isFlexibleAtFirst} says. */
    static void setCategories(@NonNull SupportSQLiteDatabase db) {
        List<String> notFlexible = new ArrayList<>();
        try (Cursor categories = db.query("SELECT id, name FROM categories")) {
            while (categories.moveToNext()) {
                if (!BuiltInLabels.isFlexibleAtFirst(categories.getString(1))) {
                    notFlexible.add(categories.getString(0));
                }
            }
        }
        for (String id : notFlexible) {
            db.execSQL("UPDATE categories SET flexible = 0 WHERE id = ?", new Object[] {id});
        }
    }
}
