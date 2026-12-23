package androidsamples.java.ManageExpenses;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.net.Uri;

import androidx.room.Room;
import androidx.room.testing.MigrationTestHelper;
import androidx.sqlite.db.SupportSQLiteDatabase;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/** Upgrades databases of older versions and checks that every expense survives. */
@RunWith(AndroidJUnit4.class)
public class MigrationTest {
    private static final String DB = "migration-test";
    private static final LocalDateTime DAY = LocalDateTime.of(2024, 1, 1, 0, 0);

    @Rule
    public final MigrationTestHelper mHelper = new MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(), ExpenseDatabase.class);

    private final Context mContext = InstrumentationRegistry.getInstrumentation().getTargetContext();
    private final Map<String, ExpenseGroup> mGroups = new HashMap<>();
    private final Map<UUID, Expense> mExpenses = new HashMap<>();
    private ExpenseDatabase mDatabase;

    @After
    public void close() {
        if (mDatabase != null) mDatabase.close();
        mContext.deleteDatabase(DB);
    }

    private static UUID insert(SupportSQLiteDatabase db, String group, String text, String date,
                               double amount) {
        UUID id = UUID.randomUUID();
        db.execSQL("INSERT INTO diary_table (id, `group`, text, date, amount) VALUES (?,?,?,?,?)",
            new Object[] {id.toString(), group, text, date, amount});
        return id;
    }

    /** Validates the new tables, then opens the database as the app does. */
    private void migrate() throws IOException {
        mHelper.runMigrationsAndValidate(DB, 4, true, ExpenseDatabase.MIGRATIONS).close();
        mDatabase = Room.databaseBuilder(mContext, ExpenseDatabase.class, DB)
            .addMigrations(ExpenseDatabase.MIGRATIONS).build();
        for (ExpenseGroup group : mDatabase.expenseDao().allGroups()) mGroups.put(group.name, group);
        for (Expense expense : mDatabase.expenseDao().allExpenses()) mExpenses.put(expense.id, expense);
    }

    private void assertExpense(UUID id, String group, String title, LocalDateTime date, long amount) {
        assertEquals(new Expense(id, mGroups.get(group).id, title, date, amount), mExpenses.get(id));
    }

    /** The rows that can go wrong. Dates are written without a time before version 3. */
    private void migrateDifficultRows(int version) throws IOException {
        String time = version < 3 ? "" : " 00:00:00";
        String day = "Mon, Jan 01, 2024" + time;
        SupportSQLiteDatabase db = mHelper.createDatabase(DB, version);
        if (version == 1) {
            // The app never created these in version 1, although 1.json lists them.
            db.execSQL("DROP INDEX index_diary_table_group");
            db.execSQL("DROP INDEX index_diary_table_date");
        }
        insert(db, "Food", "_", "Wed, Jan 03, 2024" + time, 0);
        insert(db, "Food", "_", "Fri, Jan 05, 2024" + time, 0);
        insert(db, "Food", "_", "Thu, Jan 04, 2024" + time, 0);
        UUID lunch = insert(db, "Food", "Lunch", "Sat, Jan 06, 2024" + time, 12.5);
        UUID twinA = insert(db, "Food", "Tea", day, 5);
        UUID twinB = insert(db, "Food", "Tea", day, 5);
        UUID underscore = insert(db, "Food", "_", day, 7);
        UUID nullText = insert(db, "Food", null, day, 1);
        UUID quotes = insert(db, "Food", "a'b \"c\" \\ , \uD83C\uDF55", day, 1);
        insert(db, "Empty", "_", day, 0);
        UUID noMark = insert(db, "No mark", "x", day, 1);
        UUID noMarkNewer = insert(db, "No mark", "y", "Tue, Jan 02, 2024" + time, 1);
        UUID nullGroup = insert(db, null, "x", day, 1);
        UUID blankGroup = insert(db, "  ", "x", day, 1);
        UUID emptyGroup = insert(db, "", "x", day, 1);
        UUID badDate = insert(db, "Dates", "x", "someday" + time, 1);
        UUID badDateNoText = insert(db, "Dates", "", "someday" + time, 1);
        UUID nullDate = insert(db, "Dates", "x", null, 1);
        UUID emptyDate = insert(db, "Dates", "x", "", 1);
        UUID sept = insert(db, "Dates", "x", "Tue, Sept 05, 2023" + time, 1);
        insert(db, "No date", "_", "someday", 0);
        UUID rounded = insert(db, "Amounts", "x", day, 12.345);
        UUID sum = insert(db, "Amounts", "x", day, 0.1 + 0.2);
        UUID tiny = insert(db, "Amounts", "_", day, 0.001);
        UUID negative = insert(db, "Amounts", "x", day, -12.345);
        UUID large = insert(db, "Amounts", "x", day, 12_345_678_901.23);
        UUID huge = insert(db, "Amounts", "x", day, 1e15);
        UUID infinite = insert(db, "Amounts", "x", day, Double.POSITIVE_INFINITY);
        db.close();
        migrate();

        assertEquals(7, mGroups.size());
        assertEquals(23, mExpenses.size());
        assertEquals(LocalDateTime.of(2024, 1, 5, 0, 0), mGroups.get("Food").createdAt);
        assertEquals(DAY, mGroups.get("Empty").createdAt);
        assertEquals(DAY.plusDays(1), mGroups.get("No mark").createdAt);
        assertEquals(LegacyMigration.UNKNOWN_DATE, mGroups.get("No date").createdAt);

        assertExpense(lunch, "Food", "Lunch", DAY.plusDays(5), 1250);
        assertExpense(twinA, "Food", "Tea", DAY, 500);
        assertExpense(twinB, "Food", "Tea", DAY, 500);
        assertExpense(underscore, "Food", "_", DAY, 700);
        assertExpense(nullText, "Food", "", DAY, 100);
        assertExpense(quotes, "Food", "a'b \"c\" \\ , \uD83C\uDF55", DAY, 100);
        assertExpense(noMark, "No mark", "x", DAY, 100);
        assertExpense(noMarkNewer, "No mark", "y", DAY.plusDays(1), 100);
        for (UUID id : new UUID[] {nullGroup, blankGroup, emptyGroup}) {
            assertExpense(id, LegacyMigration.UNNAMED_GROUP, "x", DAY, 100);
        }
        assertExpense(badDate, "Dates", "x (someday)", LegacyMigration.UNKNOWN_DATE, 100);
        assertExpense(badDateNoText, "Dates", "(someday)", LegacyMigration.UNKNOWN_DATE, 100);
        assertExpense(nullDate, "Dates", "x", LegacyMigration.UNKNOWN_DATE, 100);
        assertExpense(emptyDate, "Dates", "x", LegacyMigration.UNKNOWN_DATE, 100);
        assertExpense(sept, "Dates", "x", LocalDateTime.of(2023, 9, 5, 0, 0), 100);
        assertExpense(rounded, "Amounts", "x", DAY, 1235);
        assertExpense(sum, "Amounts", "x", DAY, 30);
        assertExpense(tiny, "Amounts", "_", DAY, 0);
        assertExpense(negative, "Amounts", "x", DAY, -1235);
        assertExpense(large, "Amounts", "x", DAY, 1_234_567_890_123L);
        assertExpense(huge, "Amounts", "x (1.0E15)", DAY, Money.MAX_STORED_MINOR);
        assertExpense(infinite, "Amounts", "x (Infinity)", DAY, Money.MAX_STORED_MINOR);
    }

    @Test
    public void from1() throws IOException {
        migrateDifficultRows(1);
    }

    @Test
    public void from2() throws IOException {
        migrateDifficultRows(2);
    }

    @Test
    public void from3() throws IOException {
        migrateDifficultRows(3);
    }

    @Test
    public void from3_keepsTheTime() throws IOException {
        SupportSQLiteDatabase db = mHelper.createDatabase(DB, 3);
        UUID id = insert(db, "Food", "Lunch", "Mon, Jan 01, 2024 13:45:07", 1);
        db.close();
        migrate();
        assertExpense(id, "Food", "Lunch", LocalDateTime.of(2024, 1, 1, 13, 45, 7), 100);
    }

    @Test
    public void emptyDatabases() throws IOException {
        for (int version = 1; version <= 3; version++) {
            mHelper.createDatabase(DB, version).close();
            migrate();
            assertTrue(mGroups.isEmpty() && mExpenses.isEmpty());
            mDatabase.close();
            mContext.deleteDatabase(DB);
        }
    }

    /** 20,000 rows do not fit in one CursorWindow. */
    @Test
    public void manyRows() throws IOException {
        SupportSQLiteDatabase db = mHelper.createDatabase(DB, 3);
        db.beginTransaction();
        for (int i = 0; i < 20_000; i++) {
            insert(db, "Group " + i % 50, "A title of ordinary length, number " + i,
                "Mon, Jan 01, 2024 13:45:07", i / 100.0);
        }
        db.setTransactionSuccessful();
        db.endTransaction();
        db.close();
        migrate();
        assertEquals(50, mGroups.size());
        assertEquals(20_000, mExpenses.size());
        long total = 0;
        for (Expense expense : mExpenses.values()) total += expense.amountMinor;
        assertEquals(20_000L * 19_999 / 2, total);
    }

    /** Exports as v3 and v4 did, upgrades, and imports: everything is there already. */
    @Test
    public void oldExportsAddNothingAfterTheUpgrade() throws Exception {
        String[] groups = {"Food", "Trip, Goa", " spaces ", ""};
        String[] texts = {"Lunch", "Lunch", "a, b", "", "say \"hi\"", "back\\slash", " x ", "_",
            "\uD83C\uDF55"};
        double[] amounts = {12.5, 12.345, 0.1 + 0.2, 1.005, 2.675, 0.615, 1e7 + 0.125, 1234567.895, 3};
        StringBuilder v3 = new StringBuilder();
        StringBuilder v4 = new StringBuilder("Group,Date,Amount,Description\n");
        SupportSQLiteDatabase db = mHelper.createDatabase(DB, 1);
        int count = 0;
        for (String group : groups) {
            for (int i = -1; i < texts.length * amounts.length; i++) {
                String text = i < 0 ? "_" : texts[i % texts.length];
                double amount = i < 0 ? 0 : amounts[i / texts.length];
                String date = "Tue, Jan 02, 2024";
                insert(db, group, text, date, amount);
                if (i >= 0) count++;
                v3.append(group).append(',').append(date).append(',').append(amount).append(',')
                    .append(text).append('\n');
                v4.append(String.format(Locale.US, "%s,%s,%.2f,%s\n", v4Quote(group),
                    v4Quote(date + " 00:00:00"), amount, v4Quote(text)));
            }
        }
        db.close();
        migrate();
        assertEquals(count, mExpenses.size());

        ExpenseRepository repository = new ExpenseRepository(mContext, mDatabase);
        File file = new File(mContext.getCacheDir(), "old.csv");
        for (String csv : new String[] {v3.toString(), v4.toString()}) {
            Files.write(file.toPath(), csv.getBytes(StandardCharsets.UTF_8));
            ExpenseRepository.TransferResult result = ExpenseRepositoryTest.await(
                callback -> repository.importCsv(Uri.fromFile(file), callback));
            assertNull(result.error);
            assertEquals(0, result.expenses);
            assertEquals(count, result.alreadyPresent);
            assertEquals(0, result.unreadable);
            List<ExpenseGroup> after = mDatabase.expenseDao().allGroups();
            assertEquals(groups.length, after.size());
        }
        file.delete();
    }

    private static String v4Quote(String text) {
        return text.contains(",") || text.contains("\"") || text.contains("\n")
            ? "\"" + text.replace("\"", "\"\"") + "\"" : text;
    }
}
