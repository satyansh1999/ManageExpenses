package androidsamples.java.ManageExpenses;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.room.Database;
import androidx.room.Room;
import androidx.room.RoomDatabase;
import androidx.room.TypeConverters;
import androidx.room.migration.Migration;
import androidx.sqlite.db.SupportSQLiteDatabase;

/**
 * The app's database.
 *
 * <p>To change the tables: raise {@code version}, add a migration to {@link #MIGRATIONS}, build once
 * so that Room writes the new file in {@code app/schemas}, and extend {@code MigrationTest}.
 */
@Database(
    entities = {ExpenseGroup.class, Expense.class, Category.class, SpendType.class, ImportRow.class},
    version = 5)
@TypeConverters(Converters.class)
public abstract class ExpenseDatabase extends RoomDatabase {
    /** Odd, but it must stay: installed apps already have their data in a file with this name. */
    static final String FILE_NAME = "diary_table";

    public abstract ExpenseDao expenseDao();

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
        {MIGRATION_1_2, MIGRATION_2_3, new LegacyMigration(), new CategoriesMigration()};

    private static final Callback FILL_NEW_DATABASE = new Callback() {
        @Override
        public void onCreate(@NonNull SupportSQLiteDatabase db) {
            BuiltInLabels.insertInto(db);
        }
    };

    /** @param fileName null for a database in memory, for tests */
    @NonNull
    static Builder<ExpenseDatabase> builder(@NonNull Context context, @Nullable String fileName) {
        return (fileName == null
            ? Room.inMemoryDatabaseBuilder(context, ExpenseDatabase.class)
            : Room.databaseBuilder(context, ExpenseDatabase.class, fileName))
            .addMigrations(MIGRATIONS)
            .addCallback(FILL_NEW_DATABASE);
    }
}
