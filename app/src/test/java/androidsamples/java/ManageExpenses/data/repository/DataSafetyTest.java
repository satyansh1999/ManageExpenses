package androidsamples.java.ManageExpenses.data.repository;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.net.Uri;

import androidx.lifecycle.MutableLiveData;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.File;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.TimeZone;
import java.util.UUID;
import java.util.stream.Collectors;

import androidsamples.java.ManageExpenses.data.database.BuiltInLabels;
import androidsamples.java.ManageExpenses.data.database.ExpenseDao;
import androidsamples.java.ManageExpenses.data.database.ExpenseDatabase;
import androidsamples.java.ManageExpenses.data.model.Category;
import androidsamples.java.ManageExpenses.data.model.Expense;
import androidsamples.java.ManageExpenses.data.model.ExpenseGroup;
import androidsamples.java.ManageExpenses.data.model.GroupSummary;
import androidsamples.java.ManageExpenses.data.model.ImportRow;
import androidsamples.java.ManageExpenses.data.model.SpendType;
import androidsamples.java.ManageExpenses.data.model.TitleSuggestion;
import androidsamples.java.ManageExpenses.data.model.TrashItem;
import androidsamples.java.ManageExpenses.logic.insights.Comparison;
import androidsamples.java.ManageExpenses.logic.money.Calculator;
import androidsamples.java.ManageExpenses.logic.money.Money;
import androidsamples.java.ManageExpenses.logic.money.Rates;
import androidsamples.java.ManageExpenses.logic.search.SearchFilter;
import androidsamples.java.ManageExpenses.logic.time.Months;
import androidsamples.java.ManageExpenses.testing.Await;
import androidsamples.java.ManageExpenses.testing.OldDatabase;

/** Independent checks of the data layer before the release: nothing may get lost or change. */
@RunWith(AndroidJUnit4.class)
public class DataSafetyTest {
    private static final LocalDateTime DAY = LocalDateTime.of(2026, 3, 1, 8, 0);
    private static final String[] ODD = {"Tea", "=1+1", "+91 98", "-5", "@x", "a,b", "say \"hi\"",
        "line\nbreak", "a\r\nb", "\uD83C\uDF55\uD83D\uDC68\u200D\uD83D\uDC69", "_", " x ", "", "'", "\\",
        "00000000-0000-4000-8000-000000000001", "Month", "Group,Date,Amount,Description"};

    private final Context mContext = ApplicationProvider.getApplicationContext();
    private final File mFile = new File(mContext.getCacheDir(), "data-safety.csv");
    private LocalDateTime mNow = LocalDateTime.of(2026, 3, 15, 12, 0);
    private ExpenseDatabase mDatabase;
    private ExpenseDao mDao;
    private ExpenseRepository mRepository;

    @Before
    public void open() {
        use(ExpenseDatabase.builder(mContext, null).allowMainThreadQueries().build());
    }

    private void use(ExpenseDatabase database) {
        mDatabase = database;
        mDao = database.expenseDao();
        mRepository = new ExpenseRepository(mContext, database, () -> mNow);
    }

    @After
    public void close() {
        mDatabase.close();
        mFile.delete();
    }

    private ExpenseGroup group(String name) {
        return Await.<GroupResult>result(c -> mRepository.addCustomGroup(name, null, null, c)).group;
    }

    private Expense expense(ExpenseGroup group, String title, long amount) {
        Expense e = new Expense(UUID.randomUUID(), group.id, title, DAY, amount);
        assertTrue(Await.<Boolean>result(c -> mRepository.addExpense(e, c)));
        return e;
    }

    private ExpenseRepository.TransferResult importText(String text) throws Exception {
        Files.write(mFile.toPath(), text.getBytes(StandardCharsets.UTF_8));
        ExpenseRepository.TransferResult r =
            Await.result(c -> mRepository.importCsv(Uri.fromFile(mFile), c));
        if (r.error != null) throw new AssertionError(r.error);
        return r;
    }

    private String exportText() throws Exception {
        ExpenseRepository.TransferResult r =
            Await.result(c -> mRepository.exportCsv(Uri.fromFile(mFile), c));
        assertNull(r.error);
        return new String(Files.readAllBytes(mFile.toPath()), StandardCharsets.UTF_8);
    }

    private void purge() {
        mRepository.purgeTrash();
        Await.<Expense>result(c -> mRepository.loadExpense(UUID.randomUUID(), c));
    }

    private static UndoToken trash(ExpenseRepository r, Expense e) {
        return Await.result(c -> r.deleteExpenses(Collections.singletonList(e.id), c));
    }

    private List<List<?>> everything() {
        return Arrays.asList(
            mDao.allGroupsAndTrash().stream().sorted((a, b) -> a.id.compareTo(b.id))
                .collect(Collectors.toList()),
            mDao.allExpensesAndTrash().stream().sorted((a, b) -> a.id.compareTo(b.id))
                .collect(Collectors.toList()),
            mDao.allCategories(), mDao.allTypes(), mDao.allImportRows().stream().map(r -> r.id)
                .sorted().collect(Collectors.toList()));
    }

    // Files, clocks and ids that are not as expected

    /** The import cuts huge unreadable rows for this reason, but not the titles of readable ones. */
    @Test
    public void hugeTitleOfAReadableRow_doesNotMakeTheAppUnusable() throws Exception {
        ExpenseGroup food = group("Food");
        Expense tea = expense(food, "Tea", 5);
        char[] text = new char[3_000_000];
        Arrays.fill(text, 'x');
        importText("Group,Date,Amount,Description\nFood,\"Sun, Mar 01, 2026 08:00:00\",1.00,"
            + new String(text) + "\n");
        assertTrue(mDao.allExpensesAndTrash().contains(tea));
        assertEquals(1, Await.value(mRepository.getExpenseItems(food.id)).size());
        // Not lost: it waits for the user, who can shorten the title.
        assertEquals(ImportRow.Reason.TOO_LONG, Await.value(mRepository.getImportRows()).get(0).reason);
        exportText();
    }

    /** A phone with an empty battery can start in 1970 and get the right time later. */
    @Test
    public void deletedWhileTheClockWasWrong_isKeptFor30Days() {
        ExpenseGroup food = group("Food");
        Expense tea = expense(food, "Tea", 5);
        LocalDateTime right = mNow;
        mNow = LocalDateTime.of(1970, 1, 1, 0, 5);
        trash(mRepository, tea);
        mNow = right;
        purge();
        assertNotNull("purged minutes after it was deleted", mDao.findExpenseOrTrash(tea.id));
    }

    @Test
    public void clockAheadOnce_doesNotEmptyTheTrash() {
        ExpenseGroup food = group("Food");
        Expense tea = expense(food, "Tea", 5);
        trash(mRepository, tea);
        mNow = mNow.plusYears(1); // the date is wrong for one start of the app
        purge();
        assertNotNull(mDao.findExpenseOrTrash(tea.id));
    }

    /** Saved, but Android stopped the app before the editor closed; the user changes it and saves. */
    @Test
    public void savingANewExpenseAgainWithOtherContent_isNotReportedAsSavedAndDropped() {
        ExpenseGroup food = group("Food");
        Expense tea = expense(food, "Tea", 5);
        Expense changed = new Expense(tea.id, food.id, "Coffee", DAY, 7);
        boolean saved = Await.<Boolean>result(c -> mRepository.addExpense(changed, c));
        assertTrue(!saved || mDao.findExpense(tea.id).equals(changed));
    }

    /** The row waits; the expense comes back from the trash and is edited; then the row is added. */
    @Test
    public void addingAWaitingRow_doesNotOverwriteAnActiveExpense() throws Exception {
        ExpenseGroup food = group("Food");
        Expense tea = expense(food, "Tea", 500);
        trash(mRepository, tea);
        importText("Group,Date,Amount,Description,ID\nFood,someday,5.00,Tea," + tea.id + "\n");
        ImportRow row = Await.value(mRepository.getImportRows()).get(0);
        TrashItem item = Await.value(mRepository.getTrash()).get(0);
        assertTrue(Await.<RestoreResult>result(c -> mRepository.restore(item, c)).restored);
        Expense edited = new Expense(tea.id, food.id, "Tea with Anu", DAY.plusDays(3), 900);
        assertTrue(Await.<Boolean>result(c -> mRepository.updateExpense(edited, c)));
        Await.<Boolean>result(c -> mRepository.addImportRow(row, "Food", "Tea", DAY, 500, c));
        assertTrue("the edited expense is gone", mDao.allExpenses().contains(edited));
    }

    /** Two exports in one file can have the same damaged expense twice. */
    @Test
    public void addingTwoWaitingRowsWithTheSameId_doesNotOverwriteTheFirst() throws Exception {
        UUID id = UUID.randomUUID();
        String head = "Group,Date,Amount,Description,ID\n";
        importText(head + "Food,someday,5.00,Tea," + id + "\n" + head + "Food,someday,9.00,Bus," + id + "\n");
        List<ImportRow> rows = Await.value(mRepository.getImportRows());
        assertEquals(2, rows.size());
        assertTrue(Await.<Boolean>result(c -> mRepository.addImportRow(rows.get(0), "Food", "Tea", DAY, 500, c)));
        boolean second = Await.<Boolean>result(
            c -> mRepository.addImportRow(rows.get(1), "Food", "Bus", DAY, 900, c));
        assertTrue("said to be added, but it replaced the first",
            !second || mDao.allExpenses().size() == 2);
    }

    /** Dates and numbers in files and in the database do not depend on the language of the phone. */
    @Test
    public void otherLanguagesAndTimeZones() throws Exception {
        Locale language = Locale.getDefault();
        TimeZone zone = TimeZone.getDefault();
        try {
            for (String tag : new String[] {"ar-EG", "th-TH-u-ca-buddhist-nu-thai", "tr", "fa", "hi-IN-u-nu-deva", "de"}) {
                Locale.setDefault(Locale.forLanguageTag(tag));
                TimeZone.setDefault(TimeZone.getTimeZone("America/Sao_Paulo"));
                mDatabase.close();
                open();
                GroupResult month = Await.result(c -> mRepository.addMonthGroup(YearMonth.of(2026, 3), c));
                assertEquals("Mar 2026", month.group.name);
                assertEquals(YearMonth.of(2026, 3), Months.recognise("MARCH 2026"));
                assertEquals(YearMonth.of(2026, 4), Months.recognise("APRIL 26"));
                // Midnight did not exist on this day in this zone.
                Expense e = new Expense(UUID.randomUUID(), month.group.id, "I\u0130\u0131i",
                    LocalDateTime.of(2018, 11, 4, 0, 0), 123456, BuiltInLabels.CATEGORIES.get(10).id, null);
                assertTrue(Await.<Boolean>result(c -> mRepository.addExpense(e, c)));
                String file = exportText();
                assertTrue(file, file.contains("\"Sun, Nov 04, 2018 00:00:00\",1234.56,"));
                TimeZone.setDefault(TimeZone.getTimeZone("Pacific/Kiritimati"));
                mDatabase.close();
                open();
                assertEquals(1, importText(file).expenses);
                assertEquals(e, mDao.allExpenses().get(0));
                assertEquals(file, exportText());
            }
        } finally {
            Locale.setDefault(language);
            TimeZone.setDefault(zone);
        }
    }

    /** Totals, parts and lines of a comparison agree, whatever the amounts. */
    @Test
    public void comparison_addsUp() {
        Random random = new Random(9);
        List<Category> categories = BuiltInLabels.CATEGORIES;
        for (int run = 0; run < 300; run++) {
            List<ExpenseGroup> groups = new ArrayList<>();
            List<Expense> list = new ArrayList<>();
            int n = 2 + random.nextInt(11);
            for (int i = 0; i < n; i++) {
                ExpenseGroup g = ExpenseGroup.month(UUID.randomUUID(), "g" + i, DAY,
                    YearMonth.of(2026, 1).plusMonths(random.nextInt(6)));
                groups.add(g);
                for (int k = random.nextInt(9); k > 0; k--) {
                    long amount = run % 3 == 0 ? random.nextLong() % Money.MAX_STORED_MINOR : random.nextInt(9) - 2;
                    list.add(new Expense(UUID.randomUUID(), g.id, "", DAY.plusDays(random.nextInt(90) - 45), amount,
                        random.nextInt(4) == 0 ? null : categories.get(random.nextInt(12)).id,
                        random.nextInt(4) == 0 ? null : BuiltInLabels.TYPES.get(random.nextInt(3)).id));
                }
            }
            Comparison c = Comparison.create(groups, list, categories, BuiltInLabels.TYPES, DAY.toLocalDate());
            for (int i = 0; i < n; i++) {
                UUID id = c.groups.get(i).id;
                long total = list.stream().filter(e -> e.groupId.equals(id)).mapToLong(e -> e.amountMinor).sum();
                assertEquals(total, c.totals[i]);
                long[] line = c.cumulative.get(i);
                assertEquals(total, line.length == 0 ? 0 : line[line.length - 1]);
                for (List<Comparison.Part> parts : Arrays.asList(c.categories, c.types)) {
                    long sum = 0;
                    int percent = 0;
                    boolean any = false;
                    for (Comparison.Part p : parts) {
                        sum += p.amounts[i];
                        percent += p.percents[i];
                        any |= p.amounts[i] > 0;
                        assertTrue(p.percents[i] >= 0 && (p.amounts[i] > 0 || p.percents[i] == 0));
                    }
                    assertEquals(total, sum);
                    assertEquals(any ? 100 : 0, percent);
                }
            }
        }
    }

    /** The files of all old versions, through the real database: once, twice, and after "Delete all". */
    @Test
    public void oldExports_throughTheDatabase() throws Exception {
        for (String version : new String[] {"v3", "v4", "v5"}) {
            mDatabase.close();
            open();
            String text = new String(Files.readAllBytes(new File(
                "src/test/resources/export-" + version + ".csv").toPath()), StandardCharsets.UTF_8);
            int added = importText(text).expenses;
            assertEquals(version, version.equals("v5") ? 30 : version.equals("v4") ? 38 : 37, added);
            List<List<?>> first = everything();
            assertEquals(0, importText(text).expenses);
            assertEquals(first, everything());
            String own = exportText();
            assertEquals(0, importText(own).expenses);
            Await.<UndoToken>result(mRepository::deleteAll);
            assertEquals(version, added, importText(text).expenses);
            assertEquals(version, first, everything());
            Await.<UndoToken>result(mRepository::deleteAll);
            assertEquals(version, added, importText(own).expenses);
            assertEquals(version, first, everything());
        }
    }

    /** As above, for the file of v10 with its currencies. */
    @Test
    public void exportOfV10_throughTheDatabase() throws Exception {
        String text = new String(Files.readAllBytes(
            new File("src/test/resources/export-v10.csv").toPath()), StandardCharsets.UTF_8);
        assertEquals(47, importText(text).expenses);
        List<List<?>> first = everything();
        Rates rates = mDatabase.currencyDao().rates();
        long total = Await.value(mRepository.getOverallTotal());
        assertEquals(312_842_238, total);
        assertEquals(0, importText(text).expenses);
        assertEquals(first, everything());
        String own = exportText();
        assertEquals(0, importText(own).expenses);
        Await.<UndoToken>result(mRepository::deleteAll);
        assertEquals(47, importText(text).expenses);
        assertEquals(first, everything());
        mDatabase.close();
        open();
        assertEquals(47, importText(own).expenses);
        assertEquals(total, (long) Await.value(mRepository.getOverallTotal()));
        assertEquals(rates, mDatabase.currencyDao().rates());
        assertEquals(own, exportText());
    }

    @Test
    public void monthNames_allForms() {
        String[] full = {"January", "February", "March", "April", "May", "June", "July", "August",
            "September", "October", "November", "December"};
        for (int m = 1; m <= 12; m++) {
            String name = full[m - 1];
            String shortName = name.substring(0, 3);
            String number = (m < 10 ? "0" : "") + m;
            for (String text : new String[] {shortName + " 2026", name + " 2026", shortName + " 26",
                shortName + "'26", shortName + "-2026", "2026-" + number}) {
                for (String each : new String[] {text, text.toUpperCase(Locale.ROOT), text.toLowerCase(Locale.ROOT)}) {
                    assertEquals(each, YearMonth.of(2026, m), Months.recognise(each));
                }
            }
            assertNull(Months.recognise(name));
            assertNull(Months.recognise(shortName + " trip 2026"));
        }
        assertNull(Months.recognise("2026-13"));
        assertNull(Months.recognise("2026-00"));
    }

    /** Against a second calculation with exact fractions, built together with the text. */
    @Test
    public void calculator_random() {
        Random random = new Random(11);
        int checked = 0;
        for (int i = 0; i < 20_000; i++) {
            Object[] sum = randomSum(random, 3);
            String text = (String) sum[0];
            BigInteger top = (BigInteger) sum[1];
            BigInteger bottom = (BigInteger) sum[2];
            Calculator.Result result = Calculator.evaluate(text);
            if (bottom.signum() == 0) {
                assertEquals(text, Calculator.Status.DIVISION_BY_ZERO, result.status);
                continue;
            }
            BigDecimal minor = new BigDecimal(top.multiply(BigInteger.valueOf(100)))
                .divide(new BigDecimal(bottom), 0, RoundingMode.HALF_UP);
            if (minor.abs().compareTo(BigDecimal.valueOf(Money.MAX_MINOR)) > 0) {
                assertEquals(text, Calculator.Status.TOO_LARGE, result.status);
                continue;
            }
            assertEquals(text, Calculator.Status.OK, result.status);
            assertEquals(text, minor.longValueExact(), result.amountMinor);
            checked++;
        }
        assertTrue(checked > 10_000);
    }

    /** @return text, numerator and denominator (0 for a division by zero) */
    private static Object[] randomSum(Random random, int depth) {
        if (depth == 0 || random.nextInt(3) == 0) {
            int value = random.nextInt(2000);
            int scale = random.nextInt(3);
            return new Object[] {new BigDecimal(BigInteger.valueOf(value), scale).toPlainString(),
                BigInteger.valueOf(value), BigInteger.TEN.pow(scale)};
        }
        Object[] a = randomSum(random, depth - 1);
        Object[] b = randomSum(random, depth - 1);
        BigInteger at = (BigInteger) a[1];
        BigInteger ab = (BigInteger) a[2];
        BigInteger bt = (BigInteger) b[1];
        BigInteger bb = (BigInteger) b[2];
        char op = "+-*/\u00D7\u00F7".charAt(random.nextInt(6));
        BigInteger top;
        BigInteger bottom = ab.multiply(bb);
        if (op == '+') top = at.multiply(bb).add(bt.multiply(ab));
        else if (op == '-') top = at.multiply(bb).subtract(bt.multiply(ab));
        else if (op == '*' || op == '\u00D7') top = at.multiply(bt);
        else {
            top = at.multiply(bb);
            bottom = ab.multiply(bb).signum() == 0 ? BigInteger.ZERO : ab.multiply(bt);
        }
        return new Object[] {"(" + a[0] + " " + op + b[0] + ")", top, bottom};
    }

    /** The question before deleting says "No expense uses it", but restored ones have lost it. */
    @Test
    public void countBeforeDeletingACategory_includesTheTrash() {
        ExpenseGroup food = group("Food");
        Expense tea = expense(food, "Tea", 5);
        UUID category = BuiltInLabels.CATEGORIES.get(0).id;
        Await.<Integer>result(c -> mRepository.setLabels(Collections.singletonList(tea.id),
            LabelChange.NONE.category(category), c));
        trash(mRepository, tea);
        int count = Await.<Integer>result(c -> mRepository.countExpensesWithCategory(category, c));
        Await.<Integer>result(c -> mRepository.deleteCategory(category, c));
        assertNull(mDao.findExpenseOrTrash(tea.id).categoryId);
        assertEquals(1, count);
    }

    /** As Excel saves "CSV" on Windows. Reading it as UTF-8 replaces letters without a word. */
    @Test
    public void fileThatIsNotUtf8_isNotImportedWithDamagedTitles() throws Exception {
        Files.write(mFile.toPath(), ("Group,Date,Amount,Description\n"
            + "Food,\"Sun, Mar 01, 2026 08:00:00\",1.00,Caf\u00E9\n").getBytes("windows-1252"));
        ExpenseRepository.TransferResult r =
            Await.result(c -> mRepository.importCsv(Uri.fromFile(mFile), c));
        for (Expense e : mDao.allExpenses()) assertEquals("Caf\u00E9", e.title);
        assertTrue(r.error != null || r.expenses + r.unreadable == 1);
    }

    /**
     * Brings back the group with the new row only. The 100 others are not lost, but from now on they
     * can only be restored one by one.
     */
    @Test
    public void importIntoATrashedGroup_losesNothing() throws Exception {
        ExpenseGroup food = group("Food");
        for (int i = 0; i < 100; i++) expense(food, "e" + i, i);
        Await.<UndoToken>result(c -> mRepository.deleteGroup(food.id, c));
        importText("Group,Date,Amount,Description\nFood,\"Sun, Mar 01, 2026 09:00:00\",1.00,new\n");
        assertEquals(1, mDao.allExpenses().size());
        assertEquals(101, mDao.allExpensesAndTrash().size());
        assertEquals(100, Await.value(mRepository.getTrash()).size());
    }

    // Failure in the middle

    /** Whatever statement of a change fails, all of it is taken back. */
    @Test
    public void everyChangeIsAllOrNothing() throws Exception {
        ExpenseGroup food = group("Food");
        ExpenseGroup trip = group("Trip");
        ExpenseGroup gone = group("Gone");
        List<UUID> many = new ArrayList<>();
        List<Expense> list = new ArrayList<>();
        for (int i = 0; i < 1200; i++) {
            Expense e = new Expense(new UUID(5, i), food.id, "e" + i, DAY.plusSeconds(i), i);
            many.add(e.id);
            list.add(e);
        }
        mDao.insertExpenses(list);
        String export = exportText();
        Expense taxi = expense(gone, "Taxi", 5);
        String goneExport = exportText();
        trash(mRepository, taxi);
        UndoToken goneToken = Await.result(c -> mRepository.deleteGroup(gone.id, c));
        String last = new UUID(5, 1100).toString();
        String[] triggers = {
            "BEFORE UPDATE ON expenses WHEN NEW.id = '" + last + "'",
            "BEFORE INSERT ON expenses", "BEFORE UPDATE ON expense_groups WHEN NEW.id = '" + trip.id + "'",
        };
        UUID cat = BuiltInLabels.CATEGORIES.get(0).id;
        for (String trigger : triggers) {
            sql("CREATE TRIGGER fail " + trigger + " BEGIN SELECT RAISE(ABORT, 'test'); END");
            List<List<?>> before = everything();
            if (trigger.contains("UPDATE ON expenses")) {
                Await.error(c -> mRepository.setLabels(many, LabelChange.NONE.category(cat), as(c)));
                assertEquals(before, everything());
                Await.error(c -> mRepository.moveExpenses(many, trip.id, as(c)));
                assertEquals(before, everything());
                Await.error(c -> mRepository.deleteExpenses(many, as(c)));
            } else if (trigger.contains("INSERT")) {
                Files.write(mFile.toPath(), ("Group,Date,Amount,Description,ID,Category,Type\n"
                    + "Brand new,\"Sun, Mar 01, 2026 08:00:00\",1.00,a,,New cat,New type\n")
                    .getBytes(StandardCharsets.UTF_8));
                assertNotNull(Await.<ExpenseRepository.TransferResult>result(
                    c -> mRepository.importCsv(Uri.fromFile(mFile), c)).error);
            } else {
                Await.error(c -> mRepository.deleteAll(as(c)));
            }
            assertEquals(before, everything());
            sql("DROP TRIGGER fail");
        }
        assertEquals(1, importText(goneExport).expenses);
        assertEquals(0, importText(export).expenses);
        assertTrue(!Await.<Boolean>result(c -> mRepository.undo(goneToken, c)));
        assertEquals(taxi, mDao.findExpense(taxi.id));
    }

    private void sql(String text) {
        mDatabase.getOpenHelper().getWritableDatabase().execSQL(text);
    }

    @SuppressWarnings("unchecked")
    private static <T> ExpenseRepository.Callback<T> as(ExpenseRepository.Callback<Object> c) {
        return (ExpenseRepository.Callback<T>) (ExpenseRepository.Callback<?>) c;
    }

    /** If the last step of the upgrade fails, the old database is as it was and can be upgraded later. */
    @Test
    public void upgradeThatFailsAtTheEnd_leavesTheOldDatabase() throws Exception {
        String name = "failed-upgrade";
        SQLiteDatabase old = OldDatabase.create(mContext, name, 4);
        UUID g = UUID.randomUUID();
        old.execSQL("INSERT INTO expense_groups VALUES (?,?,?)",
            new Object[] {g.toString(), "Mar 2026", "2026-03-01 08:00:00"});
        old.execSQL("INSERT INTO expenses VALUES (?,?,?,?,?)", new Object[] {
            UUID.randomUUID().toString(), g.toString(), "Tea", "2026-03-01 08:00:00", 5});
        old.execSQL("CREATE TRIGGER fail BEFORE UPDATE ON expense_groups "
            + "BEGIN SELECT RAISE(ABORT, 'test'); END");
        old.close();
        ExpenseDatabase first = ExpenseDatabase.builder(mContext, name).allowMainThreadQueries().build();
        boolean failed = false;
        try {
            first.expenseDao().allGroups();
        } catch (RuntimeException e) {
            failed = true;
        }
        first.close();
        assertTrue(failed);
        SQLiteDatabase again = mContext.openOrCreateDatabase(name, Context.MODE_PRIVATE, null);
        assertEquals(4, again.getVersion());
        again.execSQL("DROP TRIGGER fail");
        again.close();
        mDatabase.close();
        use(ExpenseDatabase.builder(mContext, name).allowMainThreadQueries().build());
        assertEquals(1, mDao.allExpenses().size());
        assertEquals(YearMonth.of(2026, 3), mDao.allGroups().get(0).month);
    }

    /** As above, for the step from 7 to 8: the new column is gone again. */
    @Test
    public void upgradeFrom7ThatFailsAtTheEnd_leavesTheOldDatabase() throws Exception {
        String name = "failed-upgrade-7";
        SQLiteDatabase old = OldDatabase.create(mContext, name, 7);
        UUID g = UUID.randomUUID();
        UUID tea = UUID.randomUUID();
        old.execSQL("INSERT INTO currencies VALUES ('INR', '1', 1)");
        old.execSQL("INSERT INTO currencies VALUES ('USD', '84.5', 0)");
        old.execSQL("INSERT INTO expense_groups (id, name, created_at, kind) VALUES (?,?,?,?)",
            new Object[] {g.toString(), "Trip", "2026-03-01 08:00:00", "CUSTOM"});
        old.execSQL("INSERT INTO expenses (id, group_id, title, date, amount_minor, note, currency, rate,"
            + " rate_currency, main_minor) VALUES (?,?,'Tea',?,200,'hot','USD','80','INR',16000)",
            new Object[] {tea.toString(), g.toString(), "2026-03-01 08:00:00"});
        // The last statement of the upgrade creates an index with this name.
        old.execSQL("CREATE TABLE index_expenses_split_id (x TEXT)");
        old.close();
        ExpenseDatabase first = ExpenseDatabase.builder(mContext, name).allowMainThreadQueries().build();
        boolean failed = false;
        try {
            first.expenseDao().allGroups();
        } catch (RuntimeException e) {
            failed = true;
        }
        first.close();
        assertTrue(failed);
        SQLiteDatabase again = mContext.openOrCreateDatabase(name, Context.MODE_PRIVATE, null);
        assertEquals(7, again.getVersion());
        try (Cursor c = again.rawQuery("SELECT * FROM expenses", null)) {
            assertEquals(1, c.getCount());
            assertEquals(-1, c.getColumnIndex("split_id"));
        }
        again.execSQL("DROP TABLE index_expenses_split_id");
        again.close();
        mDatabase.close();
        use(ExpenseDatabase.builder(mContext, name).allowMainThreadQueries().build());
        assertEquals(Collections.singletonList(new Expense(tea, g, "Tea", DAY, 200, null, null, null,
            "hot", "USD", "80", "INR", 16_000)), mDao.allExpenses());
    }

    /** As above, for the step from 8 to 9: none of the new tables is there. */
    @Test
    public void upgradeFrom8ThatFailsAtTheEnd_leavesTheOldDatabase() throws Exception {
        String name = "failed-upgrade-8";
        SQLiteDatabase old = OldDatabase.create(mContext, name, 8);
        UUID g = UUID.randomUUID();
        UUID tea = UUID.randomUUID();
        UUID split = UUID.randomUUID();
        old.execSQL("INSERT INTO currencies VALUES ('INR', '1', 1)");
        old.execSQL("INSERT INTO expense_groups (id, name, created_at, kind) VALUES (?,?,?,?)",
            new Object[] {g.toString(), "Trip", "2026-03-01 08:00:00", "CUSTOM"});
        old.execSQL("INSERT INTO expenses (id, group_id, title, date, amount_minor, note, currency, rate,"
            + " rate_currency, main_minor, split_id) VALUES (?,?,'Tea',?,200,'hot','USD','80','INR',"
            + "16000,?)", new Object[] {tea.toString(), g.toString(), "2026-03-01 08:00:00",
            split.toString()});
        List<String> tables = tablesOf(old);
        List<String> createSql = strings(old,
            "SELECT sql FROM sqlite_master WHERE tbl_name = 'import_rows' ORDER BY type = 'index'");
        // The last statement of the upgrade adds a column with this name.
        old.execSQL("ALTER TABLE import_rows ADD COLUMN tags TEXT");
        old.close();
        ExpenseDatabase first = ExpenseDatabase.builder(mContext, name).allowMainThreadQueries().build();
        boolean failed = false;
        try {
            first.expenseDao().allGroups();
        } catch (RuntimeException e) {
            failed = true;
        }
        first.close();
        assertTrue(failed);
        SQLiteDatabase again = mContext.openOrCreateDatabase(name, Context.MODE_PRIVATE, null);
        assertEquals(8, again.getVersion());
        assertEquals(tables, tablesOf(again));
        try (Cursor c = again.rawQuery("SELECT * FROM expenses", null)) {
            assertEquals(1, c.getCount());
        }
        again.execSQL("DROP TABLE import_rows"); // empty, and SQLite here cannot drop a column
        for (String sql : createSql) again.execSQL(sql);
        again.close();
        mDatabase.close();
        use(ExpenseDatabase.builder(mContext, name).allowMainThreadQueries().build());
        assertEquals(Collections.singletonList(new Expense(tea, g, "Tea", DAY, 200, null, null, null,
            "hot", "USD", "80", "INR", 16_000, split)), mDao.allExpenses());
    }

    /** Also the indices. */
    private static List<String> tablesOf(SQLiteDatabase db) {
        return strings(db, "SELECT name FROM sqlite_master ORDER BY name");
    }

    private static List<String> strings(SQLiteDatabase db, String query) {
        List<String> values = new ArrayList<>();
        try (Cursor c = db.rawQuery(query, null)) {
            while (c.moveToNext()) values.add(c.getString(0));
        }
        return values;
    }

    // Random use of the app

    /**
     * Does what a user can do, in random order, and checks after every step that no expense is lost,
     * duplicated or changed, except by the step that says so.
     */
    @Test
    public void randomUse_losesNothing() throws Exception {
        for (int seed = 0; seed < 6; seed++) {
            mDatabase.close();
            open();
            mNow = LocalDateTime.of(2026, 3, 15, 12, 0);
            randomUse(new Random(seed), "seed " + seed);
        }
    }

    private void randomUse(Random random, String where) throws Exception {
        Map<UUID, Expense> known = new HashMap<>(); // as last saved, without place and trash
        List<String> exports = new ArrayList<>();
        List<Set<UUID>> exported = new ArrayList<>();
        UndoToken token = null;
        for (int step = 0; step < 120; step++) {
            String at = where + " step " + step;
            List<ExpenseGroup> groups = mDao.allGroups();
            List<Expense> active = mDao.allExpenses();
            List<Expense> before = mDao.allExpensesAndTrash();
            Set<UUID> mayGo = new HashSet<>();
            Expense any = active.isEmpty() ? null : active.get(random.nextInt(active.size()));
            ExpenseGroup g = groups.isEmpty() ? null : groups.get(random.nextInt(groups.size()));
            List<TrashItem> trash = Await.value(mRepository.getTrash());
            TrashItem item = trash.isEmpty() ? null : trash.get(random.nextInt(trash.size()));
            mNow = mNow.plusHours(random.nextInt(30));
            int what = random.nextInt(22);
            if (what < 2 || g == null) {
                String name = random.nextBoolean() ? "G" + random.nextInt(5)
                    : ODD[random.nextInt(ODD.length)] + "g";
                if (random.nextBoolean()) {
                    Await.<GroupResult>result(c -> mRepository.addCustomGroup(name,
                        random.nextBoolean() ? LocalDate.of(2026, 1, 5) : null, null, c));
                } else {
                    int month = 1 + random.nextInt(12);
                    Await.<GroupResult>result(
                        c -> mRepository.addMonthGroup(YearMonth.of(2026, month), c));
                }
            } else if (what < 8) {
                Expense e = new Expense(UUID.randomUUID(), g.id, ODD[random.nextInt(ODD.length)],
                    Months.dateForNewExpense(g, mNow), random.nextInt(5) * 1000L - 1000,
                    label(random, ids(true)), label(random, ids(false)));
                known.put(e.id, e);
                assertTrue(Await.<Boolean>result(c -> mRepository.addExpense(e, c)));
            } else if (what == 8 && any != null) {
                Expense e = new Expense(any.id, g.id, "edited " + step, mNow, step, any.categoryId, null);
                known.put(e.id, e);
                assertTrue(Await.<Boolean>result(c -> mRepository.updateExpense(e, c)));
            } else if (what == 9 && any != null) {
                List<UUID> ids = Arrays.asList(any.id, active.get(0).id);
                token = Await.result(c -> mRepository.deleteExpenses(ids, c));
            } else if (what == 10) {
                token = Await.result(c -> mRepository.deleteGroup(g.id, c));
            } else if (what == 11 && random.nextInt(4) == 0) {
                token = Await.result(mRepository::deleteAll);
            } else if (what == 12 && token != null) {
                UndoToken t = token;
                Await.<Boolean>result(c -> mRepository.undo(t, c));
                token = null;
            } else if (what == 13 && item != null) {
                assertTrue(at, Await.<RestoreResult>result(c -> mRepository.restore(item, c)).restored);
            } else if (what == 14 && any != null) {
                Await.<Boolean>result(
                    c -> mRepository.moveExpenses(Collections.singletonList(any.id), g.id, c));
            } else if (what == 15) {
                exports.add(exportText());
                exported.add(active.stream().map(e -> e.id).collect(Collectors.toSet()));
                List<List<?>> all = everything();
                assertEquals(at, 0, importText(exports.get(exports.size() - 1)).expenses);
                assertEquals(at, all, everything());
            } else if ((what == 16 || what == 17) && !exports.isEmpty()) {
                int i = random.nextInt(exports.size());
                Map<UUID, Expense> old = byId(before);
                importText(exports.get(i));
                Set<UUID> now = mDao.allExpenses().stream().map(e -> e.id).collect(Collectors.toSet());
                assertTrue(at, now.containsAll(exported.get(i)));
                for (UUID id : now) {
                    if (old.containsKey(id)) continue;
                    known.put(id, mDao.findExpense(id)); // back from an old file after a purge
                }
                for (Expense e : active) assertEquals(at, e, mDao.findExpense(e.id));
            } else if (what == 18 && item != null && random.nextInt(3) == 0) {
                for (Expense e : before) {
                    if (item.isGroup ? e.groupId.equals(item.id) : e.id.equals(item.id)) mayGo.add(e.id);
                }
                Await.<Boolean>result(c -> mRepository.deleteForGood(item, c));
            } else if (what == 19 && random.nextInt(4) == 0) {
                Set<UUID> stay = active.stream().map(e -> e.id).collect(Collectors.toSet());
                for (Expense e : before) if (!stay.contains(e.id)) mayGo.add(e.id);
                Await.<Boolean>result(mRepository::emptyTrash);
            } else if (what == 20) {
                mNow = mNow.plusDays(20);
                LocalDateTime limit = mNow.minusDays(30);
                Map<UUID, LocalDateTime> groupTimes = new HashMap<>();
                for (ExpenseGroup each : mDao.allGroupsAndTrash()) groupTimes.put(each.id, each.trashedAt);
                for (Expense e : before) {
                    LocalDateTime t = groupTimes.get(e.groupId);
                    if ((e.trashedAt != null && !e.trashedAt.isAfter(limit))
                        || (t != null && !t.isAfter(limit))) mayGo.add(e.id);
                }
                purge();
                for (Expense e : active) assertEquals(at, e, mDao.findExpense(e.id));
            } else if (what == 21) {
                boolean custom = random.nextBoolean();
                int month = 1 + random.nextInt(12);
                Await.<GroupResult>result(c -> {
                    if (custom) mRepository.changeToCustomGroup(g.id, "R" + random.nextInt(6), null, null, c);
                    else mRepository.changeToMonthGroup(g.id, YearMonth.of(2026, month), c);
                });
            }
            check(at + " (" + what + ")", before, known, mayGo);
        }
    }

    private static Map<UUID, Expense> byId(List<Expense> list) {
        Map<UUID, Expense> map = new HashMap<>();
        for (Expense e : list) map.put(e.id, e);
        return map;
    }

    private List<UUID> ids(boolean categories) {
        List<UUID> ids = new ArrayList<>();
        if (categories) for (Category c : mDao.allCategories()) ids.add(c.id);
        else for (SpendType t : mDao.allTypes()) ids.add(t.id);
        return ids;
    }

    private static UUID label(Random random, List<UUID> ids) {
        return random.nextInt(3) == 0 ? null : ids.get(random.nextInt(ids.size()));
    }

    private void check(String at, List<Expense> before, Map<UUID, Expense> known, Set<UUID> mayGo) {
        Map<UUID, Expense> now = byId(mDao.allExpensesAndTrash());
        for (Expense e : before) assertTrue(at + " lost", now.containsKey(e.id) || mayGo.contains(e.id));
        for (Expense e : now.values()) {
            Expense k = known.get(e.id);
            assertNotNull(at + " unknown expense", k);
            assertEquals(at, Arrays.asList(k.title, k.date, k.amountMinor, k.categoryId, k.typeId),
                Arrays.asList(e.title, e.date, e.amountMinor, e.categoryId, e.typeId));
        }
        Set<String> names = new HashSet<>();
        for (ExpenseGroup g : mDao.allGroups()) assertTrue(at + " name twice", names.add(g.name));
        long total = 0;
        for (Expense e : mDao.allExpenses()) total += e.amountMinor;
        assertEquals(at, total, (long) Await.value(mRepository.getOverallTotal()));
        long sums = 0;
        for (GroupSummary s : Await.value(mRepository.getGroupSummaries())) sums += s.totalMinor;
        assertEquals(at, total, sums);
        long found = Await.value(mRepository.search(
            new MutableLiveData<>(SearchFilter.ALL.withAmounts(-Money.MAX_MINOR, null)))).totalMinor;
        assertEquals(at, total, found);
    }

    // Export and import

    @Test
    public void exportIntoAnEmptyApp_givesTheSameApp() throws Exception {
        Await.<LabelResult>result(c -> mRepository.addCategory("Caf\u00E9, \"bar\"", "star", "red", null, c));
        Await.<LabelResult>result(c -> mRepository.addType("=Fun", "red", c));
        Random random = new Random(3);
        UUID[] splits = {null, null, UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID()};
        for (String name : ODD) {
            if (name.trim().isEmpty()) continue;
            ExpenseGroup g = group(name);
            for (String title : ODD) {
                Expense e = new Expense(UUID.randomUUID(), g.id, title, mNow.plusMinutes(random.nextInt(99999)),
                    random.nextLong() % Money.MAX_STORED_MINOR, label(random, ids(true)), label(random, ids(false)))
                    .withSplit(splits[random.nextInt(splits.length)]);
                assertTrue(Await.<Boolean>result(c -> mRepository.addExpense(e, c)));
            }
        }
        Await.<GroupResult>result(c -> mRepository.addMonthGroup(YearMonth.of(2024, 2), c));
        Await.<GroupResult>result(c -> mRepository.addCustomGroup("Dates",
            LocalDate.of(2024, 2, 29), LocalDate.of(2024, 3, 1), c));
        List<ExpenseGroup> groups = mDao.allGroups();
        Map<UUID, UUID> links = links();
        assertEquals(new HashSet<>(Arrays.asList(splits)), new HashSet<>(links.values()));
        String file = exportText();
        mDatabase.close();
        open();
        ExpenseRepository.TransferResult result = importText(file);
        assertEquals(0, result.unreadable);
        assertEquals(links, links());
        assertEquals(new HashSet<>(groups), new HashSet<>(mDao.allGroups()));
        assertEquals(file, exportText());
    }

    /** The split of every expense. */
    private Map<UUID, UUID> links() {
        Map<UUID, UUID> links = new HashMap<>();
        for (Expense e : mDao.allExpenses()) links.put(e.id, e.splitId);
        return links;
    }

    /** Groups and labels renamed, expenses edited, moved: the old export changes nothing. */
    @Test
    public void ownExportAfterRenames_changesNothing() throws Exception {
        ExpenseGroup food = group("Food");
        ExpenseGroup trip = group("Trip");
        Expense tea = expense(food, "Tea", 500);
        Expense bus = expense(trip, "Bus", 500);
        Category cat = mDao.allCategories().get(0);
        Await.<Integer>result(c -> mRepository.setLabels(Arrays.asList(tea.id, bus.id),
            LabelChange.NONE.category(cat.id).type(BuiltInLabels.NEED), c));
        String file = exportText();
        // The names of the groups are swapped.
        Await.<GroupResult>result(c -> mRepository.changeToCustomGroup(food.id, "x", null, null, c));
        Await.<GroupResult>result(c -> mRepository.changeToCustomGroup(trip.id, "Food", null, null, c));
        Await.<GroupResult>result(c -> mRepository.changeToCustomGroup(food.id, "Trip", null, null, c));
        Await.<LabelResult>result(c -> mRepository.updateCategory(
            new Category(cat.id, "Meals", cat.icon, cat.colour, null, 0), c));
        Await.<Boolean>result(c -> mRepository.updateExpense(
            new Expense(tea.id, trip.id, "Coffee", DAY, 700), c));
        List<List<?>> before = everything();
        ExpenseRepository.TransferResult result = importText(file);
        assertEquals(0, result.expenses);
        assertEquals(2, result.alreadyPresent);
        assertEquals(before, everything());
    }

    // Speed

    @Test
    public void tenThousandExpenses() throws Exception {
        String[] titles = {"Lunch at the caf\u00E9", "Groceries", "Taxi home", "Electricity bill"};
        for (int m = 0; m < 48; m++) {
            YearMonth month = YearMonth.of(2022, 1).plusMonths(m);
            Await.<GroupResult>result(c -> mRepository.addMonthGroup(month, c));
        }
        List<ExpenseGroup> groups = mDao.allGroups();
        List<Expense> list = new ArrayList<>();
        for (int i = 0; i < 10_000; i++) {
            ExpenseGroup g = groups.get(i % 48);
            list.add(new Expense(UUID.randomUUID(), g.id, titles[i % 4] + " " + i / 7,
                g.month.atDay(1 + i % 28).atStartOfDay(), i, BuiltInLabels.CATEGORIES.get(i % 12).id,
                BuiltInLabels.NEED));
        }
        mDao.insertExpenses(list);
        List<UUID> ids = list.stream().map(e -> e.id).collect(Collectors.toList());
        String[] file = new String[1];
        time("export", () -> file[0] = exportText());
        time("import onto itself", () -> assertEquals(0, importText(file[0]).expenses));
        time("search", () -> Await.value(mRepository.search(
            new MutableLiveData<>(SearchFilter.ALL.withText("cafe")))));
        time("suggest", () -> Await.<List<TitleSuggestion>>result(
            c -> mRepository.suggestTitles("zzz", 5, c)));
        time("summaries", () -> Await.value(mRepository.getGroupSummaries()));
        time("label all", () -> Await.<Integer>result(
            c -> mRepository.setLabels(ids, LabelChange.NONE.category(null), c)));
        UndoToken[] token = new UndoToken[1];
        time("delete all", () -> token[0] = Await.result(c -> mRepository.deleteExpenses(ids, c)));
        time("undo", () -> assertTrue(Await.<Boolean>result(c -> mRepository.undo(token[0], c))));
        mDatabase.close();
        open();
        time("import into empty", () -> assertEquals(10_000, importText(file[0]).expenses));
    }

    private interface Work {
        void run() throws Exception;
    }

    private static void time(String what, Work work) throws Exception {
        long start = System.nanoTime();
        work.run();
        long ms = (System.nanoTime() - start) / 1_000_000;
        System.out.println(what + ": " + ms + " ms");
        assertTrue(what + " took " + ms + " ms", ms < 5000);
    }
}
