package androidsamples.java.ManageExpenses.data.repository;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.net.Uri;

import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.work.Configuration;
import androidx.work.ListenableWorker;
import androidx.work.testing.TestWorkerBuilder;
import androidx.work.testing.WorkManagerTestInitHelper;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import androidsamples.java.ManageExpenses.Upkeep;
import androidsamples.java.ManageExpenses.data.backup.AutoBackup;
import androidsamples.java.ManageExpenses.data.backup.BackupResult;
import androidsamples.java.ManageExpenses.data.database.ExpenseDao;
import androidsamples.java.ManageExpenses.data.database.ExpenseDatabase;
import androidsamples.java.ManageExpenses.data.model.Expense;
import androidsamples.java.ManageExpenses.data.model.ExpenseGroup;
import androidsamples.java.ManageExpenses.data.model.ImportRow;
import androidsamples.java.ManageExpenses.data.model.RecurringOccurrence;
import androidsamples.java.ManageExpenses.data.model.RecurringRule;
import androidsamples.java.ManageExpenses.data.model.RecurringRule.Unit;
import androidsamples.java.ManageExpenses.testing.Await;

/**
 * As {@link DataSafetyTest}, for what version 7 added: notes, photos, recurring expenses, encrypted
 * backups and the background work.
 */
@RunWith(AndroidJUnit4.class)
public class DataSafetyV7Test {
    private static final LocalDateTime DAY = LocalDateTime.of(2026, 3, 1, 8, 0);
    private static final char[] PASSWORD = "correct horse".toCharArray();
    private static final String HEAD =
        "Group,Date,Amount,Description,ID,Category,Type,Kind,From,To,Note\n";

    private final Context mContext = ApplicationProvider.getApplicationContext();
    private final File mFile = new File(mContext.getCacheDir(), "safety-v7");
    private final ExpenseRepository mUsual = ExpenseRepository.getInstance();
    private LocalDateTime mNow = LocalDateTime.of(2026, 3, 15, 12, 0);
    private ExpenseDatabase mDatabase;
    private ExpenseDao mDao;
    private ExpenseRepository mRepository;
    private ExpenseGroup mFood;

    @Before
    public void open() {
        mDatabase =
            ExpenseDatabase.builder(mContext, "safety-v7").allowMainThreadQueries().build();
        mDao = mDatabase.expenseDao();
        mRepository = new ExpenseRepository(mContext, mDatabase, () -> mNow);
        start();
        mFood = Await.<GroupResult>result(
            c -> mRepository.addCustomGroup("Food", null, null, c)).group;
    }

    @After
    public void close() {
        ExpenseRepository.setInstance(mUsual);
        mDatabase.close();
        mContext.deleteDatabase("safety-v7");
        mFile.delete();
    }

    /** What {@link Upkeep} does when the app is opened. Returns the number of expenses added. */
    private int start() {
        mRepository.purgeTrash();
        return Await.<Integer>result(mRepository::addDueExpenses);
    }

    private int startAt(LocalDateTime time) {
        mNow = time;
        return start();
    }

    private void backgroundRunAt(LocalDateTime time) throws Exception {
        mNow = time;
        ExecutorService thread = Executors.newSingleThreadExecutor();
        try {
            Upkeep.UpkeepWorker worker =
                TestWorkerBuilder.from(mContext, Upkeep.UpkeepWorker.class, thread).build();
            assertEquals(ListenableWorker.Result.success(),
                thread.submit(worker::doWork).get(10, TimeUnit.SECONDS));
        } finally {
            thread.shutdown();
        }
    }

    private void prepareBackgroundRuns() {
        WorkManagerTestInitHelper.initializeTestWorkManager(mContext,
            new Configuration.Builder().build());
        ExpenseRepository.setInstance(mRepository);
        AutoBackup.init(mContext);
    }

    private Expense expense(UUID id, String title, LocalDateTime date, long amount, String note) {
        return new Expense(id, mFood.id, title, date, amount, null, null, null, note);
    }

    private Expense add(String title, String note, UUID... photos) {
        Expense e = expense(UUID.randomUUID(), title, DAY, 500, note);
        assertTrue(add(e, photos));
        return e;
    }

    private boolean add(Expense e, UUID... photos) {
        return Await.<Boolean>result(c -> mRepository.addExpense(e, Arrays.asList(photos), c));
    }

    private UUID photo() throws Exception {
        UUID id = UUID.randomUUID();
        File file = mRepository.photos().file(id);
        file.getParentFile().mkdirs();
        Files.write(file.toPath(), new byte[] {1, 2, 3});
        return id;
    }

    private boolean exists(UUID photo) {
        return mRepository.photos().file(photo).exists();
    }

    private List<UUID> photosOf(UUID expense) {
        return Await.result(c -> mRepository.loadPhotoIds(expense, c));
    }

    private void trash(Expense e) {
        Await.<UndoToken>result(
            c -> mRepository.deleteExpenses(Collections.singletonList(e.id), c));
    }

    private ExpenseRepository.TransferResult importText(String text) throws Exception {
        Files.write(mFile.toPath(), text.getBytes(StandardCharsets.UTF_8));
        ExpenseRepository.TransferResult r =
            Await.result(c -> mRepository.importCsv(Uri.fromFile(mFile), c));
        if (r.error != null) throw new AssertionError(r.error);
        return r;
    }

    private void backUp() {
        assertNull(Await.<BackupResult>result(
            c -> mRepository.createBackup(Uri.fromFile(mFile), PASSWORD, c)).error);
    }

    private void restore() {
        assertNull(Await.<BackupResult>result(
            c -> mRepository.restoreBackup(Uri.fromFile(mFile), PASSWORD, c)).error);
    }

    private RecurringRule addDaily(LocalDate start) {
        RecurringRule rule = RecurringRule.create("Bus", 100, null, null, null, null, Unit.DAY, 1,
            start, null);
        assertTrue(Await.<RecurringResult>result(c -> mRepository.addRule(rule, c)).isSaved());
        return rule;
    }

    private RecurringRule stored(RecurringRule rule) {
        return mDatabase.recurringDao().findRule(rule.id);
    }

    private static String repeat(char c, int count) {
        char[] text = new char[count];
        Arrays.fill(text, c);
        return new String(text);
    }

    // Saving an expense that is there already

    @Test
    public void addingAgain_replacesContentNoteAndPhotos() throws Exception {
        UUID a = photo();
        UUID b = photo();
        UUID c = photo();
        Expense tea = add("Tea", "first", a, b);
        Expense changed = expense(tea.id, "Coffee", DAY.plusDays(1), 700, "second");
        assertTrue(add(changed, b, c));
        assertEquals(Collections.singletonList(changed), mDao.allExpensesAndTrash());
        assertEquals(Arrays.asList(b, c), photosOf(tea.id));
        assertFalse("taken away in the editor", exists(a));
        assertTrue(exists(b) && exists(c));

        assertTrue(add(expense(tea.id, "Coffee", DAY, 700, ""))); // the user emptied both
        assertNull(mDao.findExpense(tea.id).note);
        assertTrue(photosOf(tea.id).isEmpty());
        assertFalse(exists(b) || exists(c));
    }

    @Test
    public void doubleTap_addsOnce_andKeepsThePhotos() throws Exception {
        UUID a = photo();
        Expense tea = expense(UUID.randomUUID(), "Tea", DAY, 500, "note");
        mRepository.addExpense(tea, Collections.singletonList(a), saved -> {});
        assertTrue(add(tea, a));
        assertEquals(Collections.singletonList(tea), mDao.allExpensesAndTrash());
        assertEquals(Collections.singletonList(a), photosOf(tea.id));
        assertTrue(exists(a));
    }

    /** As with updateExpense: who does not know of photos and notes must not take them away. */
    @Test
    public void addingAgainWithoutPhotosAndNote_leavesThem() throws Exception {
        UUID a = photo();
        Expense tea = add("Tea", "note", a);
        Expense changed = new Expense(tea.id, mFood.id, "Coffee", DAY, 7);
        assertTrue(Await.<Boolean>result(c -> mRepository.addExpense(changed, c)));
        assertEquals("Coffee", mDao.findExpense(tea.id).title);
        assertEquals("note", mDao.findExpense(tea.id).note);
        assertEquals(Collections.singletonList(a), photosOf(tea.id));
        assertTrue(exists(a));
    }

    @Test
    public void addingAgain_takesTheExpenseOutOfTheTrash() throws Exception {
        UUID a = photo();
        Expense tea = add("Tea", "note", a);
        trash(tea);
        assertTrue(add(tea, a));
        assertEquals(Collections.singletonList(tea), mDao.allExpenses());
        assertTrue(exists(a));
    }

    @Test
    public void addingToAMonthAgain_changesTheExpense() throws Exception {
        UUID a = photo();
        UUID id = UUID.randomUUID();
        ExpenseGroup march = addToMonth(expense(id, "Tea", DAY, 5, "first"), a);
        assertEquals("Mar 2026", march.name);
        assertEquals(march, addToMonth(expense(id, "Coffee", DAY.plusDays(3), 7, "second"), a));
        Expense saved = mDao.findExpense(id);
        assertEquals("Coffee", saved.title);
        assertEquals("second", saved.note);
        assertEquals(DAY.plusDays(3), saved.date);
        assertEquals(Collections.singletonList(a), photosOf(id));

        // Moved in the meantime: it stays there, unless the date now is in another month.
        Await.<Boolean>result(
            c -> mRepository.moveExpenses(Collections.singletonList(id), mFood.id, c));
        assertEquals(mFood, addToMonth(expense(id, "Coffee", DAY, 8, null), a));
        assertEquals("second", mDao.findExpense(id).note);
        ExpenseGroup april = addToMonth(expense(id, "Coffee", DAY.plusMonths(1), 8, null), a);
        assertEquals("Apr 2026", april.name);
        assertEquals(april.id, mDao.findExpense(id).groupId);
        assertEquals(1, mDao.allExpensesAndTrash().size());
        assertTrue(exists(a));
    }

    private ExpenseGroup addToMonth(Expense e, UUID photo) {
        return Await.result(
            c -> mRepository.addExpenseToMonth(e, Collections.singletonList(photo), c));
    }

    // The trash, its photos and the clock

    @Test
    public void purge_deletesOnlyThePhotosOfWhatIsDue() throws Exception {
        UUID a = photo();
        UUID b = photo();
        UUID c = photo();
        Expense tea = add("Tea", null, a);
        Expense bus = add("Bus", null, b);
        add("Rent", null, c);
        trash(tea);
        startAt(mNow.plusDays(20));
        trash(bus);
        startAt(mNow.plusDays(11));
        assertTrue("due, but not confirmed", exists(a));
        startAt(mNow.plusDays(1));
        assertNull(mDao.findExpenseOrTrash(tea.id));
        assertFalse(exists(a));
        assertNotNull(mDao.findExpenseOrTrash(bus.id));
        assertTrue(exists(b) && exists(c));
    }

    @Test
    public void clockAheadOnce_keepsThePhotosInTheTrash() throws Exception {
        UUID a = photo();
        Expense tea = add("Tea", null, a);
        trash(tea);
        LocalDateTime right = mNow;
        startAt(right.plusYears(5));
        startAt(right.plusDays(1));
        startAt(right.plusDays(3));
        assertNotNull(mDao.findExpenseOrTrash(tea.id));
        assertTrue(exists(a));
    }

    /** The process may live for weeks, so the background work has to look at the trash itself. */
    @Test
    public void backgroundRuns_countAsStarts() throws Exception {
        prepareBackgroundRuns();
        addDaily(mNow.toLocalDate()); // the work must not use up the check that the trash needs
        UUID a = photo();
        Expense tea = add("Tea", null, a);
        trash(tea);
        LocalDateTime deleted = mNow;
        for (int hours = 6; hours <= 30 * 24; hours += 6) backgroundRunAt(deleted.plusHours(hours));
        assertNotNull("30 days are over, but only just", mDao.findExpenseOrTrash(tea.id));
        for (int hours = 6; hours <= 48; hours += 6) {
            backgroundRunAt(deleted.plusDays(30).plusHours(hours));
        }
        assertNull(mDao.findExpenseOrTrash(tea.id));
        assertFalse(exists(a));
        assertEquals("one for each day", 33, mDao.allExpenses().size());
    }

    @Test
    public void backgroundRunWithAWrongClock_deletesNothing_andAddsNothing() throws Exception {
        prepareBackgroundRuns();
        addDaily(mNow.toLocalDate());
        UUID a = photo();
        Expense tea = add("Tea", null, a);
        trash(tea);
        LocalDateTime right = mNow;
        for (LocalDateTime wrong : new LocalDateTime[] {right.plusYears(10), LocalDateTime.of(1970, 1, 1, 0, 5)}) {
            backgroundRunAt(wrong);
            backgroundRunAt(wrong.plusHours(6));
            backgroundRunAt(right);
        }
        assertEquals(1, mDao.allExpenses().size());
        backgroundRunAt(right.plusDays(1));
        backgroundRunAt(right.plusDays(2));
        assertEquals(3, mDao.allExpenses().size());
        assertNotNull(mDao.findExpenseOrTrash(tea.id));
        assertTrue(exists(a));
    }

    // Recurring expenses and the clock

    @Test
    public void clockYearsAhead_addsNoRecurringExpenses_andLaterNoneIsMissing() {
        addDaily(mNow.toLocalDate());
        LocalDateTime right = mNow;
        assertEquals(0, startAt(right.plusYears(10)));
        assertEquals(0, startAt(right.plusYears(10).plusHours(20)));
        assertEquals("one group for March, and Food", 2, mDao.allGroups().size());
        assertEquals(2, startAt(right.plusDays(2)));
        assertEquals(1, startAt(right.plusDays(3)));
        assertEquals(4, mDao.allExpenses().size());
    }

    @Test
    public void longTimeWithoutTheApp_addsEverythingOnceTheClockIsConfirmed() {
        addDaily(mNow.toLocalDate());
        LocalDateTime right = mNow;
        assertEquals("up to a year at once", 366, startAt(right.plusDays(366)));
        startAt(right.plusDays(367));
        assertEquals(0, startAt(right.plusDays(367 + 400)));
        assertEquals(401, startAt(right.plusDays(367 + 401)));
        assertEquals(1 + 768, mDao.allExpenses().size());
    }

    /** Version 6 remembered the clock, too, but not whether it was confirmed. */
    @Test
    public void clockYearsAheadAtTheUpdateFromV6() {
        addDaily(mNow.toLocalDate());
        mContext.getSharedPreferences("trash", Context.MODE_PRIVATE).edit()
            .remove("confirmed_clock").commit();
        LocalDateTime right = mNow;
        assertEquals(0, startAt(right.plusYears(10)));
        assertEquals(1, startAt(right.plusDays(1)));
    }

    @Test
    public void rulesChangedWhileTheClockIsYearsAhead_goOnAfterwards() {
        RecurringRule edited = addDaily(mNow.toLocalDate());
        RecurringRule paused = addDaily(mNow.toLocalDate());
        LocalDateTime right = mNow;
        startAt(right.plusYears(10));
        RecurringRule e = stored(edited);
        assertEquals(0, Await.<RecurringResult>result(c -> mRepository.updateRule(
            e.edited("Train", 200, null, null, null, null, Unit.DAY, 1, e.startDate, null), c)).added);
        assertEquals(0, Await.<RecurringResult>result(
            c -> mRepository.setRulePaused(paused.id, true, c)).added);
        assertEquals("only the edited one", 2, startAt(right.plusDays(2)));
        assertEquals(4, mDao.allExpenses().size());
        assertEquals("Train", mDao.allExpenses().get(3).title);
    }

    @Test
    public void recurringExpense_settlesItsWaitingRow() throws Exception {
        RecurringRule rule = addDaily(mNow.toLocalDate());
        UUID next = RecurringOccurrence.of(rule.id, mNow.toLocalDate().plusDays(1)).expenseId;
        importText(HEAD + "Food,someday,1.00,Bus," + next + ",,,,,,\n");
        assertEquals(1, Await.value(mRepository.getImportRows()).size());
        assertEquals(1, startAt(mNow.plusDays(1)));
        assertTrue(Await.value(mRepository.getImportRows()).isEmpty());
    }

    // Restoring a backup

    @Test
    public void restoredExpense_settlesItsWaitingRow() throws Exception {
        Expense tea = add("Tea", null);
        backUp();
        byte[] backup = Files.readAllBytes(mFile.toPath());
        trash(tea);
        importText(HEAD + "Food,someday,5.00,Tea," + tea.id + ",,,,,,\n");
        assertEquals(1, Await.value(mRepository.getImportRows()).size());
        Files.write(mFile.toPath(), backup);
        restore();
        assertEquals(Collections.singletonList(tea), mDao.allExpenses());
        assertTrue(Await.value(mRepository.getImportRows()).isEmpty());
    }

    /** Neither the clock at the backup nor the one at the restore can shorten the 30 days. */
    @Test
    public void restoredTrash_keepsItsTime_whateverTheClockWas() {
        LocalDateTime right = mNow;
        for (LocalDateTime atBackup : new LocalDateTime[] {right.plusYears(3), right.minusYears(3)}) {
            for (LocalDateTime atRestore : new LocalDateTime[] {right, right.plusYears(9),
                right.minusYears(9)}) {
                Expense tea = add("Tea", null);
                mNow = atBackup;
                trash(tea);
                backUp();
                Await.<Boolean>result(mRepository::emptyTrash);
                mNow = atRestore;
                restore();
                assertEquals(atRestore, mDao.findExpenseOrTrash(tea.id).trashedAt);
                startAt(right);
                startAt(right.plusDays(2));
                startAt(right.plusDays(4));
                assertNotNull(mDao.findExpenseOrTrash(tea.id));
                startAt(right.plusDays(29));
                startAt(right.plusDays(40));
                startAt(right.plusDays(42));
                assertNull("in the end it goes", mDao.findExpenseOrTrash(tea.id));
                startAt(right);
            }
        }
    }

    @Test
    public void restoreWithTheClockYearsAhead_addsNoRecurringExpenses() {
        addDaily(mNow.toLocalDate());
        backUp();
        LocalDateTime right = mNow;
        mNow = right.plusYears(10);
        restore();
        assertEquals(1, mDao.allExpenses().size());
        assertEquals(1, startAt(right.plusDays(1)));
    }

    @Test
    public void deleteAllAndUndo_withTheClockYearsAhead_addNoRecurringExpenses() {
        addDaily(mNow.toLocalDate());
        LocalDateTime right = mNow;
        mNow = right.plusYears(10);
        UndoToken token = Await.result(mRepository::deleteAll);
        assertEquals(1, token.pausedRuleCount());
        assertEquals(1, mDao.allExpensesAndTrash().size());
        Await.<Boolean>result(c -> mRepository.undo(token, c));
        assertEquals(1, mDao.allExpenses().size());
        assertEquals("goes on as before", 1, startAt(right.plusDays(1)));
    }

    // Imported notes

    @Test
    public void rowsWithoutATime_matchAlsoWithTheNoteColumn() throws Exception {
        Expense tea = add("Tea", "with Anu"); // at 08:00:00
        String rows = HEAD + "Food,\"Sun, Mar 01, 2026\",5.00,Tea,,,,,,,with Anu\n"
            + "Food,\"Sun, Mar 01, 2026\",5.00,Tea,,,,,,,alone\n";
        assertEquals("two rows, one expense", 1, importText(rows).expenses);
        assertEquals(tea, mDao.findExpense(tea.id));
        List<Expense> before = mDao.allExpensesAndTrash();
        assertEquals(0, importText(rows).expenses);
        assertEquals(before, mDao.allExpensesAndTrash());

        trash(tea);
        assertEquals(1, importText(rows).expenses);
        assertEquals("out of the trash, with its note", tea, mDao.findExpense(tea.id));
        assertEquals(2, mDao.allExpensesAndTrash().size());
    }

    @Test
    public void longNotes_areCut_andNeverMakeARowUnreadable() throws Exception {
        String cut = repeat('n', Expense.MAX_NOTE_LENGTH);
        for (int length : new int[] {2_001, 100_001, 3_000_000}) {
            UUID id = UUID.randomUUID();
            String row = HEAD + "Food,\"Sun, Mar 01, 2026 08:00:00\",5.00,Tea," + id + ",,,,,,"
                + repeat('n', length) + "\n";
            ExpenseRepository.TransferResult r = importText(row);
            assertEquals(1, r.expenses);
            assertEquals(0, r.unreadable);
            assertEquals(cut, mDao.findExpense(id).note);
            assertEquals(0, importText(row).expenses);
        }
        assertEquals(3, Await.value(mRepository.getExpenseItems(mFood.id)).size());
    }

    @Test
    public void rowWithATooLongTitle_keepsItsNote() throws Exception {
        importText(HEAD + "Food,\"Sun, Mar 01, 2026 08:00:00\",5.00," + repeat('t', 100_001)
            + ",,,,,,," + repeat('n', 3_000_000) + "\n");
        ImportRow row = Await.value(mRepository.getImportRows()).get(0);
        assertEquals(ImportRow.Reason.TOO_LONG, row.reason);
        assertEquals(repeat('n', Expense.MAX_NOTE_LENGTH), row.note);
        assertTrue(Await.<Boolean>result(
            c -> mRepository.addImportRow(row, "Food", "Short", DAY, 500, c)));
        assertEquals(row.note, mDao.allExpenses().get(0).note);
    }

    @Test
    public void waitingRow_neverLosesItsNote() throws Exception {
        Expense active = add("Tea", "mine");
        Expense trashed = add("Bus", null);
        trash(trashed);
        // Both rows wait, because the first expense is back only later.
        trash(active);
        importText(HEAD + "Food,someday,5.00,Tea," + active.id + ",,,,,,other\n"
            + "Food,someday,5.00,Bus," + trashed.id + ",,,,,,ticket\n");
        List<ImportRow> rows = Await.value(mRepository.getImportRows());
        assertEquals(2, rows.size());
        mDao.restoreExpenses(Collections.singletonList(active.id));
        assertTrue(Await.<Boolean>result(
            c -> mRepository.addImportRow(rows.get(0), "Food", "Tea", DAY, 500, c)));
        assertEquals("mine", mDao.findExpense(active.id).note);
        assertEquals("a second one, with the other note", 2, mDao.allExpenses().size());
        assertTrue(Await.<Boolean>result(
            c -> mRepository.addImportRow(rows.get(1), "Food", "Bus", DAY, 500, c)));
        assertEquals("ticket", mDao.findExpense(trashed.id).note);
    }
}
