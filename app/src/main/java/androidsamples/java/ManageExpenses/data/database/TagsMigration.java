package androidsamples.java.ManageExpenses.data.database;

import androidx.annotation.NonNull;
import androidx.room.migration.Migration;
import androidx.sqlite.db.SupportSQLiteDatabase;

/**
 * Database version 8 (app v12) to version 9 (app v13): adds tags and saved searches. Only adds tables,
 * and a column for rows that could not be read, so everything stays as it is. There are no tags
 * afterwards: none is made from words like "#goa" in a title.
 */
final class TagsMigration extends Migration {
    TagsMigration() {
        super(8, 9);
    }

    // Must match app/schemas/.../9.json, or Room refuses to open the database.
    @Override
    public void migrate(@NonNull SupportSQLiteDatabase db) {
        db.execSQL("CREATE TABLE IF NOT EXISTS `tags` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, "
            + "PRIMARY KEY(`id`))");
        createLinks(db, "expense_tags", "expense_id", "expenses");
        createLinks(db, "rule_tags", "rule_id", "recurring_rules");
        db.execSQL("CREATE TABLE IF NOT EXISTS `saved_searches` (`id` TEXT NOT NULL, "
            + "`name` TEXT NOT NULL, `position` INTEGER NOT NULL, `content` TEXT NOT NULL, "
            + "PRIMARY KEY(`id`))");
        db.execSQL("ALTER TABLE import_rows ADD COLUMN `tags` TEXT");
    }

    /** A table that says which rows of another one have which tags. */
    private static void createLinks(SupportSQLiteDatabase db, String table, String column,
                                    String owners) {
        db.execSQL("CREATE TABLE IF NOT EXISTS `" + table + "` (`" + column + "` TEXT NOT NULL, "
            + "`tag_id` TEXT NOT NULL, PRIMARY KEY(`" + column + "`, `tag_id`), "
            + "FOREIGN KEY(`" + column + "`) REFERENCES `" + owners + "`(`id`) "
            + "ON UPDATE NO ACTION ON DELETE CASCADE , "
            + "FOREIGN KEY(`tag_id`) REFERENCES `tags`(`id`) "
            + "ON UPDATE NO ACTION ON DELETE CASCADE )");
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_" + table + "_tag_id` "
            + "ON `" + table + "` (`tag_id`)");
    }
}
