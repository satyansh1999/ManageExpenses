package androidsamples.java.ManageExpenses.data.database;

import androidx.annotation.NonNull;
import androidx.room.migration.Migration;
import androidx.sqlite.db.SupportSQLiteDatabase;

import androidsamples.java.ManageExpenses.logic.money.Rates;

/**
 * Database version 6 (app v7) to version 7 (app v8): every amount gets a currency. Everything that is
 * there already is in rupees, so all totals stay as they are.
 */
final class CurrencyMigration extends Migration {
    CurrencyMigration() {
        super(6, 7);
    }

    // Must match app/schemas/.../7.json, or Room refuses to open the database.
    @Override
    public void migrate(@NonNull SupportSQLiteDatabase db) {
        db.execSQL("ALTER TABLE expenses ADD COLUMN `currency` TEXT NOT NULL DEFAULT 'INR'");
        db.execSQL("ALTER TABLE expenses ADD COLUMN `rate` TEXT");
        db.execSQL("ALTER TABLE expenses ADD COLUMN `rate_currency` TEXT");
        db.execSQL("ALTER TABLE expenses ADD COLUMN `main_minor` INTEGER NOT NULL DEFAULT 0");
        db.execSQL("UPDATE expenses SET main_minor = amount_minor");
        db.execSQL("ALTER TABLE recurring_rules ADD COLUMN `currency` TEXT NOT NULL DEFAULT 'INR'");
        for (String column : new String[] {"currency", "rate", "rate_currency"}) {
            db.execSQL("ALTER TABLE import_rows ADD COLUMN `" + column + "` TEXT");
        }
        db.execSQL("CREATE TABLE IF NOT EXISTS `currencies` (`code` TEXT NOT NULL, "
            + "`rate` TEXT NOT NULL, `is_main` INTEGER NOT NULL, PRIMARY KEY(`code`))");
        insertRupee(db);
    }

    /** The currency that every app starts with. */
    static void insertRupee(@NonNull SupportSQLiteDatabase db) {
        db.execSQL("INSERT INTO currencies (code, rate, is_main) VALUES ('" + Rates.RUPEE
            + "', '1', 1)");
    }
}
