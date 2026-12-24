package androidsamples.java.ManageExpenses.data.database;

import androidx.annotation.NonNull;
import androidx.room.migration.Migration;
import androidx.sqlite.db.SupportSQLiteDatabase;

/**
 * Database version 5 (app v6) to version 6 (app v7): adds notes, photos and recurring expenses. Only
 * adds columns and tables, so everything stays as it is.
 */
final class NotesMigration extends Migration {
    NotesMigration() {
        super(5, 6);
    }

    // Must match app/schemas/.../6.json, or Room refuses to open the database.
    @Override
    public void migrate(@NonNull SupportSQLiteDatabase db) {
        db.execSQL("ALTER TABLE expenses ADD COLUMN `note` TEXT");
        db.execSQL("ALTER TABLE import_rows ADD COLUMN `note` TEXT");

        db.execSQL("CREATE TABLE IF NOT EXISTS `expense_photos` (`id` TEXT NOT NULL, "
            + "`expense_id` TEXT NOT NULL, `position` INTEGER NOT NULL, PRIMARY KEY(`id`), "
            + "FOREIGN KEY(`expense_id`) REFERENCES `expenses`(`id`) "
            + "ON UPDATE NO ACTION ON DELETE CASCADE )");
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_expense_photos_expense_id` "
            + "ON `expense_photos` (`expense_id`)");

        db.execSQL("CREATE TABLE IF NOT EXISTS `recurring_rules` (`id` TEXT NOT NULL, "
            + "`title` TEXT NOT NULL, `amount_minor` INTEGER NOT NULL, `category_id` TEXT, "
            + "`type_id` TEXT, `note` TEXT, `group_id` TEXT, `unit` TEXT NOT NULL, "
            + "`every` INTEGER NOT NULL, `start_date` TEXT NOT NULL, `end_date` TEXT, "
            + "`active_from` TEXT NOT NULL, `paused` INTEGER NOT NULL, `created_at` TEXT NOT NULL, "
            + "PRIMARY KEY(`id`), "
            + "FOREIGN KEY(`category_id`) REFERENCES `categories`(`id`) "
            + "ON UPDATE NO ACTION ON DELETE SET NULL , "
            + "FOREIGN KEY(`type_id`) REFERENCES `spend_types`(`id`) "
            + "ON UPDATE NO ACTION ON DELETE SET NULL , "
            + "FOREIGN KEY(`group_id`) REFERENCES `expense_groups`(`id`) "
            + "ON UPDATE NO ACTION ON DELETE SET NULL )");
        for (String column : new String[] {"category_id", "type_id", "group_id"}) {
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_recurring_rules_" + column + "` "
                + "ON `recurring_rules` (`" + column + "`)");
        }

        db.execSQL("CREATE TABLE IF NOT EXISTS `recurring_occurrences` (`rule_id` TEXT NOT NULL, "
            + "`day` TEXT NOT NULL, `expense_id` TEXT NOT NULL, PRIMARY KEY(`rule_id`, `day`))");
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_recurring_occurrences_expense_id` "
            + "ON `recurring_occurrences` (`expense_id`)");
    }
}
