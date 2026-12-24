package androidsamples.java.ManageExpenses.data.database;

import android.database.Cursor;

import androidx.annotation.NonNull;
import androidx.room.migration.Migration;
import androidx.sqlite.db.SupportSQLiteDatabase;

import java.time.YearMonth;
import java.util.HashMap;
import java.util.Map;

import androidsamples.java.ManageExpenses.logic.time.Months;

/**
 * Database version 4 (app v5) to version 5 (app v6): adds categories, types, month groups, the trash
 * and the list of unreadable import rows. Only adds columns and tables, so every group and expense
 * stays as it is, with its id.
 */
final class CategoriesMigration extends Migration {
    CategoriesMigration() {
        super(4, 5);
    }

    // Must match app/schemas/.../5.json, or Room refuses to open the database.
    @Override
    public void migrate(@NonNull SupportSQLiteDatabase db) {
        db.execSQL("CREATE TABLE IF NOT EXISTS `spend_types` (`id` TEXT NOT NULL, "
            + "`name` TEXT NOT NULL, `colour` TEXT NOT NULL, `position` INTEGER NOT NULL, "
            + "PRIMARY KEY(`id`))");
        db.execSQL("CREATE TABLE IF NOT EXISTS `categories` (`id` TEXT NOT NULL, "
            + "`name` TEXT NOT NULL, `icon` TEXT NOT NULL, `colour` TEXT NOT NULL, "
            + "`usual_type_id` TEXT, `position` INTEGER NOT NULL, PRIMARY KEY(`id`), "
            + "FOREIGN KEY(`usual_type_id`) REFERENCES `spend_types`(`id`) "
            + "ON UPDATE NO ACTION ON DELETE SET NULL )");
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_categories_usual_type_id` "
            + "ON `categories` (`usual_type_id`)");
        BuiltInLabels.insertInto(db);

        db.execSQL("ALTER TABLE expenses ADD COLUMN `category_id` TEXT "
            + "REFERENCES `categories`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL");
        db.execSQL("ALTER TABLE expenses ADD COLUMN `type_id` TEXT "
            + "REFERENCES `spend_types`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL");
        db.execSQL("ALTER TABLE expenses ADD COLUMN `trashed_at` TEXT");
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_expenses_category_id` "
            + "ON `expenses` (`category_id`)");
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_expenses_type_id` ON `expenses` (`type_id`)");

        db.execSQL("CREATE TABLE IF NOT EXISTS `import_rows` "
            + "(`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `line_number` INTEGER NOT NULL, "
            + "`raw_text` TEXT NOT NULL, `reason` TEXT NOT NULL, `group_name` TEXT, "
            + "`date_text` TEXT, `amount_text` TEXT, `title` TEXT, `expense_id` TEXT, "
            + "`category_name` TEXT, `type_name` TEXT, `fixed_expense_id` TEXT, "
            + "FOREIGN KEY(`fixed_expense_id`) REFERENCES `expenses`(`id`) "
            + "ON UPDATE NO ACTION ON DELETE CASCADE )");
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_import_rows_fixed_expense_id` "
            + "ON `import_rows` (`fixed_expense_id`)");

        // A group in the trash may have the same name as another one.
        db.execSQL("DROP INDEX `index_expense_groups_name`");
        db.execSQL("ALTER TABLE expense_groups ADD COLUMN `kind` TEXT NOT NULL DEFAULT 'CUSTOM'");
        db.execSQL("ALTER TABLE expense_groups ADD COLUMN `month` TEXT");
        db.execSQL("ALTER TABLE expense_groups ADD COLUMN `start_date` TEXT");
        db.execSQL("ALTER TABLE expense_groups ADD COLUMN `end_date` TEXT");
        db.execSQL("ALTER TABLE expense_groups ADD COLUMN `trashed_at` TEXT");
        recogniseMonths(db);
    }

    /** Groups named like a month become month groups. They keep their name as it is written. */
    private static void recogniseMonths(SupportSQLiteDatabase db) {
        Map<String, YearMonth> months = new HashMap<>();
        try (Cursor c = db.query("SELECT id, name FROM expense_groups")) {
            while (c.moveToNext()) {
                YearMonth month = Months.recognise(c.getString(1));
                if (month != null) months.put(c.getString(0), month);
            }
        }
        for (Map.Entry<String, YearMonth> entry : months.entrySet()) {
            db.execSQL("UPDATE expense_groups SET kind = 'MONTH', month = ? WHERE id = ?",
                new Object[] {Converters.fromMonth(entry.getValue()), entry.getKey()});
        }
    }
}
