package androidsamples.java.ManageExpenses.data.database;

import androidx.annotation.NonNull;
import androidx.room.migration.Migration;
import androidx.sqlite.db.SupportSQLiteDatabase;

/**
 * Database version 7 (app v8 to v11) to version 8 (app v12): an expense can say which split it is part
 * of. No table is copied, and what is there already is part of none.
 */
final class SplitMigration extends Migration {
    SplitMigration() {
        super(7, 8);
    }

    // Must match app/schemas/.../8.json, or Room refuses to open the database.
    @Override
    public void migrate(@NonNull SupportSQLiteDatabase db) {
        db.execSQL("ALTER TABLE expenses ADD COLUMN `split_id` TEXT");
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_expenses_split_id` ON `expenses` (`split_id`)");
    }
}
