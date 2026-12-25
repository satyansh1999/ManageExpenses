package io.github.satyanshs.kakei.data.database;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.net.Uri;

import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.After;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.UUID;

import io.github.satyanshs.kakei.data.model.Category;
import io.github.satyanshs.kakei.data.model.Expense;
import io.github.satyanshs.kakei.data.model.ExpenseGroup;
import io.github.satyanshs.kakei.data.model.ExpenseItem;
import io.github.satyanshs.kakei.data.model.ExpenseTag;
import io.github.satyanshs.kakei.data.model.RecurringRule;
import io.github.satyanshs.kakei.data.model.RuleTag;
import io.github.satyanshs.kakei.data.model.SpendType;
import io.github.satyanshs.kakei.data.model.Tag;
import io.github.satyanshs.kakei.data.repository.ExpenseRepository;
import io.github.satyanshs.kakei.data.repository.GroupResult;
import io.github.satyanshs.kakei.data.repository.RecurringResult;
import io.github.satyanshs.kakei.logic.money.Money;
import io.github.satyanshs.kakei.logic.money.Rates;
import io.github.satyanshs.kakei.testing.Await;
import io.github.satyanshs.kakei.testing.OldDatabase;

/** Upgrades databases of older versions and checks that every expense survives. */
@RunWith(AndroidJUnit4.class)
public class MigrationTest {
    private static final String DB = "migration-test";
    private static final LocalDateTime DAY = LocalDateTime.of(2024, 1, 1, 0, 0);

    private final Context mContext = ApplicationProvider.getApplicationContext();
    private final Map<String, ExpenseGroup> mGroups = new HashMap<>();
    private final Map<UUID, Expense> mExpenses = new HashMap<>();
    private ExpenseDatabase mDatabase;

    @After
    public void close() {
        if (mDatabase != null) mDatabase.close();
        mContext.deleteDatabase(DB);
    }

    private static UUID insert(SQLiteDatabase db, String group, String text, String date,
                               double amount) {
        UUID id = UUID.randomUUID();
        db.execSQL("INSERT INTO diary_table (id, `group`, text, date, amount) VALUES (?,?,?,?,?)",
            new Object[] {id.toString(), group, text, date, amount});
        return id;
    }

    /** Opens the database as the app does. Room then checks every table, column and index. */
    private void migrate() throws Exception {
        mDatabase = ExpenseDatabase.builder(mContext, DB).allowMainThreadQueries().build();
        ExpenseDao dao = mDatabase.expenseDao();
        for (ExpenseGroup group : dao.allGroupsAndTrash()) mGroups.put(group.name, group);
        for (Expense expense : dao.allExpensesAndTrash()) mExpenses.put(expense.id, expense);
        assertEquals("nothing in the trash", mExpenses.size(), dao.allExpenses().size());
        assertEquals(BuiltInLabels.CATEGORIES, dao.allCategories());
        assertEquals(BuiltInLabels.TYPES, dao.allTypes());
        try (Cursor c = mDatabase.query("PRAGMA foreign_key_check", null)) {
            assertEquals(0, c.getCount());
        }
        try (Cursor c = mDatabase.query("PRAGMA integrity_check", null)) {
            assertTrue(c.moveToFirst());
            assertEquals("ok", c.getString(0));
        }
    }

    private void assertExpense(UUID id, String group, String title, LocalDateTime date, long amount) {
        assertEquals(new Expense(id, mGroups.get(group).id, title, date, amount), mExpenses.get(id));
    }

    /** The rows that can go wrong. Dates are written without a time before version 3. */
    private void migrateDifficultRows(int version) throws Exception {
        String time = version < 3 ? "" : " 00:00:00";
        String day = "Mon, Jan 01, 2024" + time;
        SQLiteDatabase db = OldDatabase.create(mContext, DB, version);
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
    public void from1() throws Exception {
        migrateDifficultRows(1);
    }

    @Test
    public void from2() throws Exception {
        migrateDifficultRows(2);
    }

    @Test
    public void from3() throws Exception {
        migrateDifficultRows(3);
    }

    @Test
    public void from3_keepsTheTime() throws Exception {
        SQLiteDatabase db = OldDatabase.create(mContext, DB, 3);
        UUID id = insert(db, "Food", "Lunch", "Mon, Jan 01, 2024 13:45:07", 1);
        db.close();
        migrate();
        assertExpense(id, "Food", "Lunch", LocalDateTime.of(2024, 1, 1, 13, 45, 7), 100);
    }

    // From v5 of the app

    private static UUID insertGroup(SQLiteDatabase db, String name, LocalDateTime createdAt) {
        UUID id = UUID.randomUUID();
        db.execSQL("INSERT INTO expense_groups (id, name, created_at) VALUES (?,?,?)",
            new Object[] {id.toString(), name, Converters.fromDateTime(createdAt)});
        return id;
    }

    private static Expense insertExpense(SQLiteDatabase db, UUID group, String title,
                                         LocalDateTime date, long amount) {
        Expense expense = new Expense(UUID.randomUUID(), group, title, date, amount);
        db.execSQL("INSERT INTO expenses (id, group_id, title, date, amount_minor) VALUES (?,?,?,?,?)",
            new Object[] {expense.id.toString(), group.toString(), title,
                Converters.fromDateTime(date), amount});
        return expense;
    }

    @Test
    public void from4_keepsEverything() throws Exception {
        SQLiteDatabase db = OldDatabase.create(mContext, DB, 4);
        UUID march = insertGroup(db, "Mar 2026", DAY.plusSeconds(1));
        UUID marchToo = insertGroup(db, "march 2026", DAY.plusSeconds(2));
        UUID old = insertGroup(db, "Dec'25", DAY);
        UUID trip = insertGroup(db, "Goa trip 2026", DAY.plusDays(400));
        UUID may = insertGroup(db, "May", DAY);
        List<Expense> expenses = new ArrayList<>();
        for (UUID group : new UUID[] {march, marchToo, old, trip}) {
            expenses.add(insertExpense(db, group, "Tea", DAY.plusSeconds(7), 500));
            expenses.add(insertExpense(db, group, "Tea", DAY.plusSeconds(7), 500));
            expenses.add(insertExpense(db, group, "", DAY, -Money.MAX_STORED_MINOR));
            expenses.add(insertExpense(db, group, "a, \"b\"\n'c' \uD83C\uDF55", DAY, 0));
        }
        db.close();
        migrate();

        assertEquals(5, mGroups.size());
        assertEquals(ExpenseGroup.month(march, "Mar 2026", DAY.plusSeconds(1), YearMonth.of(2026, 3)),
            mGroups.get("Mar 2026"));
        assertEquals(ExpenseGroup.month(marchToo, "march 2026", DAY.plusSeconds(2),
            YearMonth.of(2026, 3)), mGroups.get("march 2026"));
        assertEquals(ExpenseGroup.month(old, "Dec'25", DAY, YearMonth.of(2025, 12)),
            mGroups.get("Dec'25"));
        assertEquals(new ExpenseGroup(trip, "Goa trip 2026", DAY.plusDays(400)),
            mGroups.get("Goa trip 2026"));
        assertEquals(new ExpenseGroup(may, "May", DAY), mGroups.get("May"));
        assertEquals(expenses.size(), mExpenses.size());
        for (Expense expense : expenses) assertEquals(expense, mExpenses.get(expense.id));
    }

    /** The old unique index would make it impossible to delete a group and create it again. */
    @Test
    public void from4_allowsTheNameOfAGroupInTheTrash() throws Exception {
        SQLiteDatabase db = OldDatabase.create(mContext, DB, 4);
        UUID food = insertGroup(db, "Food", DAY);
        db.close();
        migrate();
        ExpenseRepository repository =
            new ExpenseRepository(mContext, mDatabase, LocalDateTime::now);
        repository.deleteGroup(food, undo -> {});
        GroupResult again = Await.result(
            callback -> repository.addCustomGroup("Food", LocalDate.of(2026, 1, 1), null, callback));
        assertTrue(again.isSaved());
        assertEquals(Collections.singletonList(again.group), mDatabase.expenseDao().allGroups());
        assertFalse(again.group.id.equals(food));
    }

    // From v6 of the app

    @Test
    public void from5_keepsEverything() throws Exception {
        SQLiteDatabase db = OldDatabase.create(mContext, DB, 5);
        String type = BuiltInLabels.WANT.toString();
        String food = UUID.randomUUID().toString();
        db.execSQL("INSERT INTO spend_types VALUES (?, 'Wish', 'pink', 7)", new Object[] {type});
        db.execSQL("INSERT INTO categories VALUES (?, 'My food', 'pets', 'red', ?, 3)",
            new Object[] {food, type});
        String day = "2026-03-01 08:00:01";
        UUID march = UUID.randomUUID();
        UUID trip = UUID.randomUUID();
        db.execSQL("INSERT INTO expense_groups VALUES (?,'March 2026',?,'MONTH','2026-03',NULL,NULL,NULL)",
            new Object[] {march.toString(), day});
        db.execSQL("INSERT INTO expense_groups VALUES (?,'Goa',?,'CUSTOM',NULL,'2026-03-05','2026-03-09',?)",
            new Object[] {trip.toString(), day, day});
        String[] ids = new String[4];
        for (int i = 0; i < ids.length; i++) {
            ids[i] = UUID.randomUUID().toString();
            db.execSQL("INSERT INTO expenses VALUES (?,?,?,?,?,?,?,?)", new Object[] {ids[i],
                (i < 2 ? march : trip).toString(), "Tea " + i, day, i * 100 - 50, i == 0 ? null : food,
                i == 1 ? null : type, i % 2 == 0 ? null : day});
        }
        db.execSQL("INSERT INTO import_rows VALUES "
            + "(5,3,'raw','DATE','g','d','1.00','t',NULL,'c','y',NULL)");
        db.execSQL("INSERT INTO import_rows VALUES "
            + "(6,4,'raw2','AMOUNT','g','d','x','t',NULL,NULL,NULL,?)", new Object[] {ids[0]});
        db.close();

        mDatabase = ExpenseDatabase.builder(mContext, DB).allowMainThreadQueries().build();
        ExpenseDao dao = mDatabase.expenseDao();
        LocalDateTime date = LocalDateTime.of(2026, 3, 1, 8, 0, 1);
        UUID category = UUID.fromString(food);
        assertEquals(Collections.singletonList(
            new SpendType(BuiltInLabels.WANT, "Wish", "pink", 7)), dao.allTypes());
        assertEquals(Collections.singletonList(
            new Category(category, "My food", "pets", "red", BuiltInLabels.WANT, 3)),
            dao.allCategories());
        assertEquals(2, dao.allGroupsAndTrash().size());
        assertEquals(ExpenseGroup.month(march, "March 2026", date, YearMonth.of(2026, 3)),
            dao.findGroup(march));
        assertEquals(new ExpenseGroup(trip, "Goa", date, ExpenseGroup.Kind.CUSTOM, null,
            LocalDate.of(2026, 3, 5), LocalDate.of(2026, 3, 9), date), dao.findTrashedGroup(trip));
        for (int i = 0; i < ids.length; i++) {
            assertEquals(new Expense(UUID.fromString(ids[i]), i < 2 ? march : trip, "Tea " + i, date,
                i * 100 - 50, i == 0 ? null : category, i == 1 ? null : BuiltInLabels.WANT,
                i % 2 == 0 ? null : date, null), dao.findExpenseOrTrash(UUID.fromString(ids[i])));
        }
        assertEquals(2, dao.allImportRows().size());
        assertEquals("raw", dao.findImportRow(5).rawText);
        assertTrue(mDatabase.photoDao().all().isEmpty());
        assertTrue(mDatabase.recurringDao().allRules().isEmpty());
        assertTrue(mDatabase.recurringDao().allOccurrences().isEmpty());
        try (Cursor c = mDatabase.query("PRAGMA foreign_key_check", null)) {
            assertEquals(0, c.getCount());
        }

        // The new tables work.
        ExpenseRepository repository = new ExpenseRepository(mContext, mDatabase, () -> date);
        RecurringResult rule = Await.result(c -> repository.addRule(RecurringRule.create("Rent", 5,
            category, null, "note", null, RecurringRule.Unit.MONTH, 1, date.toLocalDate(), null), c));
        assertEquals(1, rule.added);
        assertEquals(2, dao.allExpenses().size());
    }

    // From v7 of the app

    @Test
    public void from6_everythingIsInRupees_andWorthTheSame() throws Exception {
        SQLiteDatabase db = OldDatabase.create(mContext, DB, 6);
        String day = "2026-03-01 08:00:01";
        UUID trip = UUID.randomUUID();
        db.execSQL("INSERT INTO expense_groups (id, name, created_at, kind) VALUES (?,'Goa',?,'CUSTOM')",
            new Object[] {trip.toString(), day});
        UUID[] ids = {UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID()};
        long[] amounts = {12_345, -700, 5};
        for (int i = 0; i < ids.length; i++) {
            db.execSQL("INSERT INTO expenses (id, group_id, title, date, amount_minor, trashed_at, note)"
                + " VALUES (?,?,?,?,?,?,?)", new Object[] {ids[i].toString(), trip.toString(),
                "Tea " + i, day, amounts[i], i == 2 ? day : null, i == 0 ? "with Sam" : null});
        }
        db.execSQL("INSERT INTO import_rows VALUES "
            + "(5,3,'raw','DATE','g','d','1.00','t',NULL,'c','y',NULL,NULL)");
        db.close();

        mDatabase = ExpenseDatabase.builder(mContext, DB).allowMainThreadQueries().build();
        LocalDateTime date = LocalDateTime.of(2026, 3, 1, 8, 0, 1);
        for (int i = 0; i < ids.length; i++) {
            Expense expense = mDatabase.expenseDao().findExpenseOrTrash(ids[i]);
            assertEquals(new Expense(ids[i], trip, "Tea " + i, date, amounts[i], null, null,
                i == 2 ? date : null, i == 0 ? "with Sam" : null), expense);
            assertEquals("INR", expense.currency);
            assertEquals(amounts[i], expense.mainMinor);
            assertNull(expense.rate);
        }
        assertNull(mDatabase.expenseDao().findImportRow(5).currency);
        assertEquals(Rates.NEW_APP, mDatabase.currencyDao().rates());
        ExpenseRepository repository = new ExpenseRepository(mContext, mDatabase, () -> date);
        assertEquals(11_645, Await.value(repository.getGroupSummaries()).get(0).totalMinor);
    }

    // From v8 to v11 of the app, and from v12

    /**
     * Every value of every table is as before. Compares what is in the file, not what the app makes of
     * it, so no column can be forgotten.
     */
    @Test
    public void from7_keepsEverything_withoutLinks() throws Exception {
        SQLiteDatabase db = OldDatabase.create(mContext, DB, 7);
        fillEverything(db, 7);
        Map<String, List<String>> before = allRows(db);
        db.close();

        mDatabase = ExpenseDatabase.builder(mContext, DB).allowMainThreadQueries().build();
        ExpenseDao dao = mDatabase.expenseDao();
        List<Expense> expenses = dao.allExpensesAndTrash();
        assertEquals(48, expenses.size());
        for (Expense e : expenses) assertNull(e.splitId);
        assertSameRows(before, "|split_id=null|flexible=null");
        assertSound();

        // What the app makes of it.
        LocalDateTime date = LocalDateTime.of(2026, 3, 1, 8, 0, 1);
        assertEquals(new Expense(new UUID(3, 14), new UUID(2, 3), "Tea, \"x\"\n\uD83C\uDF55 14", date,
            14 * 1_000_003L - 5_000_000, new UUID(1, 1), null, null, null, "EUR", "91.25",
            "INR", 14 * 77 - 100), dao.findExpenseOrTrash(new UUID(3, 14)));
        assertEquals("USD", mDatabase.currencyDao().rates().main);
        ExpenseRepository repository = new ExpenseRepository(mContext, mDatabase, () -> date);
        long total = 0;
        for (int i = 0; i < 48; i++) if (i % 3 != 2 && i % 6 != 0) total += i * 77L - 100;
        assertEquals(total, (long) Await.value(repository.getOverallTotal()));
        for (ExpenseItem item : Await.value(repository.getExpenseItems(new UUID(2, 1)))) {
            assertFalse(item.isSplit);
        }
    }

    /**
     * As above for version 8, with the links between the parts of a split. The new tables are empty,
     * also if titles and notes have words that look like tags.
     */
    @Test
    public void from8_keepsEverything_withoutTags() throws Exception {
        SQLiteDatabase db = OldDatabase.create(mContext, DB, 8);
        fillEverything(db, 8);
        UUID split = new UUID(7, 1);
        UUID otherSplit = new UUID(7, 2);
        for (int i = 0; i < 48; i++) { // of the second split one part is in the trash
            if (i % 8 == 1) link(db, i, split);
            if (i == 3 || i == 6) link(db, i, otherSplit);
        }
        db.execSQL("UPDATE expenses SET title = '#goa ' || title, note = '#work, #goa' WHERE id IN (?,?)",
            new Object[] {new UUID(3, 1).toString(), new UUID(3, 6).toString()});
        Map<String, List<String>> before = allRows(db);
        db.close();

        mDatabase = ExpenseDatabase.builder(mContext, DB).allowMainThreadQueries().build();
        assertSameRows(before, "|flexible=null");
        assertSound();
        TagDao tags = mDatabase.tagDao();
        assertTrue(tags.all().isEmpty());
        assertTrue(tags.allOfExpenses().isEmpty());
        assertTrue(tags.allOfRules().isEmpty());
        assertTrue(mDatabase.savedSearchDao().all().isEmpty());

        // What the app makes of it.
        ExpenseDao dao = mDatabase.expenseDao();
        LocalDateTime date = LocalDateTime.of(2026, 3, 1, 8, 0, 1);
        assertEquals(new Expense(new UUID(3, 1), new UUID(2, 2), "#goa Tea, \"x\"\n\uD83C\uDF55 1", date,
            1_000_003L - 5_000_000, new UUID(1, 1), BuiltInLabels.WANT, null, "#work, #goa", "INR",
            "0.0125", "USD", 77 - 100, split, null), dao.findExpenseOrTrash(new UUID(3, 1)));
        assertNull(dao.findImportRow(5).tags);
        assertEquals("GBP", dao.findImportRow(5).currency);
        ExpenseRepository repository = new ExpenseRepository(mContext, mDatabase, () -> date);
        long total = 0;
        for (int i = 0; i < 48; i++) if (i % 3 != 2 && i % 6 != 0) total += i * 77L - 100;
        assertEquals(total, (long) Await.value(repository.getOverallTotal()));
        assertTrue(Await.value(repository.getTags()).isEmpty());
        List<ExpenseItem> items = Await.value(dao.observeAllItems());
        assertEquals(24, items.size());
        for (ExpenseItem item : items) {
            assertEquals(split.equals(item.expense.splitId), item.isSplit);
            assertTrue(item.tagIds().isEmpty());
        }
    }

    private static void link(SQLiteDatabase db, int expense, UUID split) {
        db.execSQL("UPDATE expenses SET split_id = ? WHERE id = ?",
            new Object[] {split.toString(), new UUID(3, expense).toString()});
    }

    /** What a new app says of the built-in categories, also for one of the user with such a name. */
    @Test
    public void from9_categoriesSayWhatIsFlexible() throws Exception {
        SQLiteDatabase db = OldDatabase.create(mContext, DB, 9);
        fillAsNew(db, 9);
        UUID mine = UUID.randomUUID();
        db.execSQL("DELETE FROM categories WHERE name = 'Rent'");
        db.execSQL("INSERT INTO categories VALUES (?,' RENT','home','red',NULL,50)",
            new Object[] {mine.toString()});
        db.close();
        mDatabase = ExpenseDatabase.builder(mContext, DB).allowMainThreadQueries().build();
        Set<String> notFlexible = new TreeSet<>();
        for (Category c : mDatabase.expenseDao().allCategories()) {
            if (!c.flexible) notFlexible.add(c.name.trim());
        }
        assertEquals(Set.of("Bills", "Health", "RENT"), notFlexible);
    }

    /** The new tables work in an upgraded database, and go with what they belong to. */
    @Test
    public void from8_newTagsWork() throws Exception {
        SQLiteDatabase db = OldDatabase.create(mContext, DB, 8);
        fillEverything(db, 8);
        db.close();
        mDatabase = ExpenseDatabase.builder(mContext, DB).allowMainThreadQueries().build();
        TagDao dao = mDatabase.tagDao();
        Tag goa = new Tag(UUID.randomUUID(), "Goa");
        Tag work = new Tag(UUID.randomUUID(), "Work");
        dao.insert(List.of(goa, work));
        UUID active = new UUID(3, 1);
        UUID inTrash = new UUID(3, 6);
        UUID rule = new UUID(5, 1);
        dao.insertOfExpenses(List.of(new ExpenseTag(active, goa.id), new ExpenseTag(active, work.id),
            new ExpenseTag(inTrash, goa.id)));
        dao.insertOfRules(List.of(new RuleTag(rule, goa.id), new RuleTag(rule, work.id)));
        assertEquals(3, dao.allOfExpenses().size());
        assertSound();

        assertEquals(1, dao.delete(work.id));
        assertEquals(1, mDatabase.expenseDao().deleteTrashedExpense(inTrash));
        assertEquals(List.of(new ExpenseTag(active, goa.id)), dao.allOfExpenses());
        assertEquals(List.of(goa.id), dao.ofRule(rule));
        mDatabase.recurringDao().deleteRule(rule);
        assertTrue(dao.allOfRules().isEmpty());
        assertEquals(List.of(goa), dao.all());
        assertSound();
    }

    /** Something in every table, with every kind of value. For version 7 and 8 of the database. */
    private static void fillEverything(SQLiteDatabase db, int version) {
        String type = BuiltInLabels.WANT.toString();
        String food = new UUID(1, 1).toString();
        String day = "2026-03-01 08:00:01";
        String trashed = "2026-03-10 09:00:00";
        db.execSQL("INSERT INTO spend_types VALUES (?,'Wish','pink',7), (?,'Must','blue',0)",
            new Object[] {type, BuiltInLabels.NEED.toString()});
        db.execSQL("INSERT INTO categories VALUES (?,'My food','pets','red',?,3), (?,'Bus','bus','teal',NULL,0)",
            new Object[] {food, type, new UUID(1, 2).toString()});
        db.execSQL("INSERT INTO currencies VALUES ('USD','1',1), ('INR','0.0118',0), ('EUR','1.08',0)");
        String march = new UUID(2, 1).toString();
        String trip = new UUID(2, 2).toString();
        String gone = new UUID(2, 3).toString();
        db.execSQL("INSERT INTO expense_groups VALUES (?,'March 2026',?,'MONTH','2026-03',NULL,NULL,NULL),"
            + "(?,'Goa',?,'CUSTOM',NULL,'2026-03-05','2026-03-09',NULL),"
            + "(?,'Goa',?,'CUSTOM',NULL,'2026-03-05',NULL,?)",
            new Object[] {march, day, trip, day, gone, day, trashed});
        String expense = "INSERT INTO expenses VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?"
            + (version == 7 ? ")" : ",NULL)");
        String[] groups = {march, trip, gone};
        Object[][] money = {{"USD", null, null}, {"INR", "0.0125", "USD"}, {"EUR", "91.25", "INR"},
            {"INR", null, null}};
        for (int i = 0; i < 48; i++) {
            Object[] m = money[i % 4];
            db.execSQL(expense, new Object[] {new UUID(3, i).toString(), groups[i % 3],
                i == 5 ? "" : "Tea, \"x\"\n\uD83C\uDF55 " + i, day, i * 1_000_003L - 5_000_000,
                i % 5 == 0 ? null : food, i % 7 == 0 ? null : type, i % 6 == 0 ? trashed : null,
                i % 4 == 0 ? "with Sam\n" + i : null, m[0], m[1], m[2], i * 77L - 100});
        }
        db.execSQL("INSERT INTO expense_photos VALUES (?,?,0), (?,?,1), (?,?,0)", new Object[] {
            new UUID(4, 1).toString(), new UUID(3, 1).toString(), new UUID(4, 2).toString(),
            new UUID(3, 1).toString(), new UUID(4, 3).toString(), new UUID(3, 6).toString()});
        db.execSQL("INSERT INTO recurring_rules VALUES "
            + "(?,'Rent',5,?,?,'n',?,'MONTH',2,'2026-01-31','2026-12-31','2026-02-01',0,?,'EUR'),"
            + "(?,'Web',-7,NULL,NULL,NULL,NULL,'WEEK',1,'2026-01-05',NULL,'2026-01-05',1,?,'INR')",
            new Object[] {new UUID(5, 1).toString(), food, type, trip, day,
                new UUID(5, 2).toString(), day});
        db.execSQL("INSERT INTO recurring_occurrences VALUES (?,'2026-01-31',?), (?,'2026-03-31',?)",
            new Object[] {new UUID(5, 1).toString(), new UUID(3, 2).toString(),
                new UUID(5, 1).toString(), "an expense that is gone"});
        db.execSQL("INSERT INTO import_rows VALUES "
            + "(5,3,'raw','DATE','g','d','1.00','t',?,'c','y',NULL,'n','GBP','1.2','USD'),"
            + "(6,4,'raw2','AMOUNT','g','d','x','t',NULL,NULL,NULL,?,NULL,NULL,NULL,NULL)",
            new Object[] {new UUID(6, 1).toString(), new UUID(3, 4).toString()});
    }

    private static Map<String, List<String>> allRows(SQLiteDatabase db) {
        Map<String, List<String>> all = new TreeMap<>();
        for (String table : TABLES) all.put(table, rows(db.rawQuery("SELECT * FROM " + table, null)));
        for (List<String> rows : all.values()) assertFalse(rows.isEmpty());
        return all;
    }

    /** @param newInExpenses what an expense of the old version has got, as {@link #rows} writes it */
    private void assertSameRows(Map<String, List<String>> before, String newInExpenses) {
        for (String table : TABLES) {
            List<String> now = rows(mDatabase.query("SELECT * FROM " + table, null));
            String added = table.equals("expenses") ? newInExpenses
                : table.equals("import_rows") ? "|tags=null"
                : table.equals("categories") ? "|flexible=1:1" : "";
            for (String row : now) assertTrue(row, row.endsWith(added));
            now.replaceAll(row -> row.substring(0, row.length() - added.length()));
            assertEquals(table, before.get(table), now);
        }
    }

    private void assertSound() {
        try (Cursor c = mDatabase.query("PRAGMA foreign_key_check", null)) {
            assertEquals(0, c.getCount());
        }
        try (Cursor c = mDatabase.query("PRAGMA integrity_check", null)) {
            assertTrue(c.moveToFirst());
            assertEquals("ok", c.getString(0));
        }
    }

    private static final String[] TABLES = {"expense_groups", "expenses", "categories", "spend_types",
        "import_rows", "expense_photos", "recurring_rules", "recurring_occurrences", "currencies"};

    /** Every row as text with the names and kinds of its values, in the order of the table. */
    private static List<String> rows(Cursor cursor) {
        List<String> rows = new ArrayList<>();
        try (Cursor c = cursor) {
            while (c.moveToNext()) {
                StringBuilder row = new StringBuilder();
                for (int i = 0; i < c.getColumnCount(); i++) {
                    row.append('|').append(c.getColumnName(i)).append('=').append(c.getString(i));
                    if (!c.isNull(i)) row.append(':').append(c.getType(i));
                }
                rows.add(row.toString());
            }
        }
        return rows;
    }

    /** The links work in an upgraded database, and the index is there. */
    @Test
    public void from7_newLinksWork() throws Exception {
        SQLiteDatabase db = OldDatabase.create(mContext, DB, 7);
        fillAsNew(db, 7);
        UUID group = insertGroup7(db);
        Expense tea = insertExpense(db, group, "Tea", DAY, 500);
        db.execSQL("UPDATE expenses SET main_minor = amount_minor");
        db.close();
        migrate();
        ExpenseDao dao = mDatabase.expenseDao();
        UUID split = UUID.randomUUID();
        Expense milk = new Expense(UUID.randomUUID(), group, "Milk", DAY, 100).withSplit(split);
        dao.updateExpense(tea.withSplit(split));
        dao.insertExpenses(Collections.singletonList(milk));
        assertEquals(tea.withSplit(split), dao.findExpense(tea.id));
        List<ExpenseItem> parts = Await.value(dao.observeParts(split));
        assertEquals(2, parts.size());
        assertTrue(parts.get(0).isSplit && parts.get(1).isSplit);
        try (Cursor c = mDatabase.query("EXPLAIN QUERY PLAN SELECT * FROM expenses WHERE split_id = 'x'",
            null)) {
            assertTrue(c.moveToFirst());
            assertTrue(c.getString(3), c.getString(3).contains("index_expenses_split_id"));
        }
    }

    private static UUID insertGroup7(SQLiteDatabase db) {
        UUID id = UUID.randomUUID();
        db.execSQL("INSERT INTO expense_groups (id, name, created_at, kind) VALUES (?,'Food',?,'CUSTOM')",
            new Object[] {id.toString(), Converters.fromDateTime(DAY)});
        return id;
    }

    /** What the app of a version puts into its new database. */
    private static void fillAsNew(SQLiteDatabase db, int version) {
        if (version >= 5) {
            for (SpendType t : BuiltInLabels.TYPES) {
                db.execSQL("INSERT INTO spend_types VALUES (?,?,?,?)",
                    new Object[] {t.id.toString(), t.name, t.colour, t.position});
            }
            for (Category c : BuiltInLabels.CATEGORIES) {
                db.execSQL("INSERT INTO categories VALUES (?,?,?,?,?,?)", new Object[] {c.id.toString(),
                    c.name, c.icon, c.colour, Converters.fromUuid(c.usualTypeId), c.position});
            }
        }
        if (version >= 7) db.execSQL("INSERT INTO currencies VALUES ('INR', '1', 1)");
    }

    /** A new database and an upgraded one must have the same tables. */
    @Test
    public void newDatabaseStartsWithTheBuiltInLabels() throws Exception {
        migrate();
        assertTrue(mGroups.isEmpty() && mExpenses.isEmpty());
    }

    @Test
    public void emptyDatabases() throws Exception {
        for (int version = 1; version <= 9; version++) {
            SQLiteDatabase db = OldDatabase.create(mContext, DB, version);
            fillAsNew(db, version);
            db.close();
            migrate();
            assertEquals(10, mDatabase.getOpenHelper().getReadableDatabase().getVersion());
            assertEquals(Rates.NEW_APP, mDatabase.currencyDao().rates());
            assertTrue(mGroups.isEmpty() && mExpenses.isEmpty());
            mDatabase.close();
            mContext.deleteDatabase(DB);
        }
    }

    /** 20,000 rows do not fit in one CursorWindow. */
    @Test
    public void manyRows() throws Exception {
        SQLiteDatabase db = OldDatabase.create(mContext, DB, 3);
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
        SQLiteDatabase db = OldDatabase.create(mContext, DB, 1);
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

        ExpenseRepository repository =
            new ExpenseRepository(mContext, mDatabase, LocalDateTime::now);
        File file = new File(mContext.getCacheDir(), "old.csv");
        for (String csv : new String[] {v3.toString(), v4.toString()}) {
            Files.write(file.toPath(), csv.getBytes(StandardCharsets.UTF_8));
            ExpenseRepository.TransferResult result = Await.result(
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
