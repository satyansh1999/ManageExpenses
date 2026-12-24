package androidsamples.java.ManageExpenses.data.database;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.room.Database;
import androidx.room.Room;
import androidx.room.RoomDatabase;
import androidx.room.TypeConverters;
import androidx.room.migration.Migration;
import androidx.sqlite.db.SupportSQLiteDatabase;

import java.util.concurrent.Callable;

import androidsamples.java.ManageExpenses.data.model.Category;
import androidsamples.java.ManageExpenses.data.model.CurrencyRate;
import androidsamples.java.ManageExpenses.data.model.Expense;
import androidsamples.java.ManageExpenses.data.model.ExpenseGroup;
import androidsamples.java.ManageExpenses.data.model.ExpensePhoto;
import androidsamples.java.ManageExpenses.data.model.ExpenseTag;
import androidsamples.java.ManageExpenses.data.model.ImportRow;
import androidsamples.java.ManageExpenses.data.model.RecurringOccurrence;
import androidsamples.java.ManageExpenses.data.model.RecurringRule;
import androidsamples.java.ManageExpenses.data.model.RuleTag;
import androidsamples.java.ManageExpenses.data.model.SavedSearch;
import androidsamples.java.ManageExpenses.data.model.SpendType;
import androidsamples.java.ManageExpenses.data.model.Tag;

/**
 * The app's database.
 *
 * <p>To change the tables: raise {@code version}, add a migration to {@link #MIGRATIONS}, build once
 * so that Room writes the new file in {@code app/schemas}, and extend {@code MigrationTest}.
 */
@Database(
    entities = {ExpenseGroup.class, Expense.class, Category.class, SpendType.class, ImportRow.class,
        ExpensePhoto.class, RecurringRule.class, RecurringOccurrence.class, CurrencyRate.class,
        Tag.class, ExpenseTag.class, RuleTag.class, SavedSearch.class},
    version = 9)
@TypeConverters(Converters.class)
public abstract class ExpenseDatabase extends RoomDatabase {
    /** Odd, but it must stay: installed apps already have their data in a file with this name. */
    public static final String FILE_NAME = "diary_table";

    public abstract ExpenseDao expenseDao();

    public abstract PhotoDao photoDao();

    public abstract RecurringDao recurringDao();

    public abstract CurrencyDao currencyDao();

    public abstract TagDao tagDao();

    public abstract SavedSearchDao savedSearchDao();

    /**
     * Runs several steps completely or not at all.
     *
     * <p>When the storage is full, SQLite ends the transaction itself, and Android then fails to end it
     * again. This throws the first exception, which tells the reason, instead of the second one.
     */
    public <T> T transact(@NonNull Callable<T> work) throws Exception {
        Exception[] reason = new Exception[1];
        try {
            return runInTransaction(() -> {
                try {
                    return work.call();
                } catch (Exception e) {
                    reason[0] = e;
                    throw e;
                }
            });
        } catch (Exception e) {
            throw reason[0] != null ? reason[0] : e;
        }
    }

    /** Adds indices. */
    static final Migration MIGRATION_1_2 = new Migration(1, 2) {
        @Override
        public void migrate(@NonNull SupportSQLiteDatabase db) {
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_diary_table_group` ON `diary_table` (`group`)");
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_diary_table_date` ON `diary_table` (`date`)");
        }
    };

    /** Adds a time (midnight) to the dates that had none. */
    static final Migration MIGRATION_2_3 = new Migration(2, 3) {
        @Override
        public void migrate(@NonNull SupportSQLiteDatabase db) {
            db.execSQL("UPDATE diary_table SET date = date || ' 00:00:00' "
                + "WHERE date NOT LIKE '% __:__:__'");
        }
    };

    static final Migration[] MIGRATIONS =
        {MIGRATION_1_2, MIGRATION_2_3, new LegacyMigration(), new CategoriesMigration(),
            new NotesMigration(), new CurrencyMigration(), new SplitMigration(),
            new TagsMigration()};

    private static final Callback FILL_NEW_DATABASE = new Callback() {
        @Override
        public void onCreate(@NonNull SupportSQLiteDatabase db) {
            BuiltInLabels.insertInto(db);
            CurrencyMigration.insertRupee(db);
        }
    };

    /** @param fileName null for a database in memory, for tests */
    @NonNull
    public static Builder<ExpenseDatabase> builder(@NonNull Context context, @Nullable String fileName) {
        return (fileName == null
            ? Room.inMemoryDatabaseBuilder(context, ExpenseDatabase.class)
            : Room.databaseBuilder(context, ExpenseDatabase.class, fileName))
            .addMigrations(MIGRATIONS)
            .addCallback(FILL_NEW_DATABASE);
    }
}
