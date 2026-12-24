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

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

import androidsamples.java.ManageExpenses.data.backup.CsvBackup;
import androidsamples.java.ManageExpenses.data.database.ExpenseDao;
import androidsamples.java.ManageExpenses.data.database.ExpenseDatabase;
import androidsamples.java.ManageExpenses.data.model.Expense;
import androidsamples.java.ManageExpenses.data.model.ExpenseGroup;
import androidsamples.java.ManageExpenses.logic.money.Money;
import androidsamples.java.ManageExpenses.testing.Await;

/** Tests the repository together with the DAO and real files. */
@RunWith(AndroidJUnit4.class)
public class ExpenseRepositoryTest {
    private static final LocalDateTime DAY = LocalDateTime.of(2024, 1, 1, 0, 0);

    private final Context mContext = ApplicationProvider.getApplicationContext();
    private final File mFile = new File(mContext.getCacheDir(), "repository-test.csv");
    private LocalDateTime mNow = LocalDateTime.of(2026, 3, 15, 12, 0);
    private ExpenseDatabase mDatabase;
    private ExpenseDao mDao;
    private ExpenseRepository mRepository;

    @Before
    public void open() {
        mDatabase = ExpenseDatabase.builder(mContext, null).allowMainThreadQueries().build();
        mDao = mDatabase.expenseDao();
        mRepository = new ExpenseRepository(mContext, mDatabase, () -> mNow);
    }

    @After
    public void close() {
        mDatabase.close();
        mFile.delete();
    }

    private ExpenseGroup addGroup(String name, LocalDateTime createdAt) {
        ExpenseGroup group = new ExpenseGroup(UUID.randomUUID(), name, createdAt);
        mDao.insertGroup(group);
        return group;
    }

    private Expense addExpense(ExpenseGroup group, String title, LocalDateTime date, long amount) {
        Expense expense = new Expense(UUID.randomUUID(), group.id, title, date, amount);
        mDao.insertExpenses(Collections.singletonList(expense));
        return expense;
    }

    private boolean add(String name) {
        GroupResult result =
            Await.result(callback -> mRepository.addCustomGroup(name, null, null, callback));
        return result.isSaved();
    }

    private boolean rename(UUID id, String name) {
        GroupResult result = Await.result(
            callback -> mRepository.changeToCustomGroup(id, name, null, null, callback));
        return result.isSaved();
    }

    private Expense load(UUID id) {
        return Await.result(callback -> mRepository.loadExpense(id, callback));
    }

    private ExpenseRepository.TransferResult exportFile() {
        return Await.result(callback -> mRepository.exportCsv(Uri.fromFile(mFile), callback));
    }

    private ExpenseRepository.TransferResult importFile() {
        return Await.result(callback -> mRepository.importCsv(Uri.fromFile(mFile), callback));
    }

    private ExpenseRepository.TransferResult importText(String text) throws Exception {
        Files.write(mFile.toPath(), text.getBytes(StandardCharsets.UTF_8));
        return importFile();
    }

    private static void assertResult(ExpenseRepository.TransferResult result, int expenses,
                                     int alreadyPresent, int unreadable) {
        assertNull(result.error);
        assertEquals("expenses", expenses, result.expenses);
        assertEquals("already present", alreadyPresent, result.alreadyPresent);
        assertEquals("unreadable", unreadable, result.unreadable);
    }

    // Groups and expenses

    @Test
    public void groupNamesAreUnique() {
        assertTrue(add("Food"));
        assertFalse(add("Food"));
        assertTrue(add("food"));
        assertEquals(2, mDao.allGroups().size());
    }

    @Test
    public void renameGroup() {
        ExpenseGroup food = addGroup("Food", DAY);
        ExpenseGroup trip = addGroup("Trip", DAY);
        Expense expense = addExpense(food, "Lunch", DAY, 1);
        assertFalse(rename(food.id, "Trip"));
        assertEquals(food, mDao.findGroupByName("Food"));
        assertEquals(trip, mDao.findGroupByName("Trip"));
        assertTrue(rename(food.id, "Meals"));
        assertTrue(rename(food.id, "Meals"));
        assertEquals(food.id, mDao.findGroupByName("Meals").id);
        assertEquals(expense, mDao.findExpense(expense.id));
        assertFalse(rename(UUID.randomUUID(), "New"));
    }

    @Test
    public void deleteGroup_deletesOnlyItsExpenses() {
        ExpenseGroup food = addGroup("Food", DAY);
        ExpenseGroup trip = addGroup("Trip", DAY);
        Expense lunch = addExpense(food, "Lunch", DAY, 1);
        Expense train = addExpense(trip, "Train", DAY, 1);
        mRepository.deleteGroup(food.id, undo -> {});
        assertNull(load(lunch.id));
        assertEquals(Collections.singletonList(train), mDao.allExpenses());
        assertEquals(Collections.singletonList(trip), mDao.allGroups());
        mRepository.deleteAll(undo -> {});
        assertNull(load(train.id));
        assertTrue(mDao.allGroups().isEmpty());
    }

    @Test
    public void expenseCanBeChangedAndDeleted() {
        ExpenseGroup food = addGroup("Food", DAY);
        Expense lunch = new Expense(UUID.randomUUID(), food.id, "Lunch", DAY, -1);
        mRepository.addExpense(lunch, saved -> {});
        assertEquals(lunch, load(lunch.id));
        Expense dinner = new Expense(lunch.id, food.id, "Dinner", DAY.plusHours(20), Money.MAX_MINOR);
        mRepository.updateExpense(dinner, saved -> {});
        assertEquals(dinner, load(lunch.id));
        mRepository.deleteExpenses(Collections.singletonList(lunch.id), undo -> {});
        assertNull(load(lunch.id));
    }

    @Test
    public void listsShowTheNewestFirst() {
        ExpenseGroup old = addGroup("Old", DAY);
        ExpenseGroup recent = addGroup("Recent", DAY.plusYears(1));
        // Sorted as dates: as text of v4, "Fri" would come before "Mon".
        Expense monday = addExpense(old, "a", DAY, 1);
        Expense friday = addExpense(old, "b", DAY.plusDays(4), 1);
        Expense evening = addExpense(old, "c", DAY.plusHours(20), 1);
        assertEquals(Arrays.asList(recent, old), Await.value(mRepository.getGroups()));
        assertEquals(Arrays.asList(friday, evening, monday), Await.value(mRepository.getExpenses(old.id)));
        assertEquals(old, Await.value(mRepository.getGroup(old.id)));
        assertNull(Await.value(mRepository.getGroup(UUID.randomUUID())));
    }

    // Export and import

    @Test
    public void exportThenImport_restoresEverything() {
        ExpenseGroup food = addGroup("Food, \"daily\"", DAY.plusDays(3));
        addGroup("Empty", DAY);
        addExpense(food, "a, \"b\" \\ \n\r\n \uD83C\uDF55 ", DAY.plusSeconds(1), 1250);
        addExpense(food, "", DAY, 0);
        addExpense(food, "_", DAY, 0);
        addExpense(food, "_", DAY, 700);
        addExpense(food, "refund", DAY, -5);
        addExpense(food, "twin", DAY, 5);
        addExpense(food, "twin", DAY, 5);
        List<ExpenseGroup> groups = mDao.allGroups();
        List<Expense> expenses = mDao.allExpenses();

        assertResult(exportFile(), 7, 0, 0);
        assertResult(importFile(), 0, 7, 0);
        assertEquals(expenses, mDao.allExpenses());

        // First from the trash, then into an empty app.
        for (boolean empty : new boolean[] {false, true}) {
            mRepository.deleteAll(undo -> {});
            if (empty) Await.result(mRepository::emptyTrash);
            assertResult(importFile(), 7, 0, 0);
            assertEquals(groups, mDao.allGroups());
            assertEquals(expenses, mDao.allExpenses());
        }
        assertEquals(groups, mDao.allGroups());
        assertEquals(expenses, mDao.allExpenses());
        assertResult(importFile(), 0, 7, 0);
    }

    @Test
    public void export_replacesALongerFile() throws Exception {
        Files.write(mFile.toPath(), new byte[100_000]);
        assertResult(exportFile(), 0, 0, 0);
        assertEquals("Group,Date,Amount,Description,ID,Category,Type,Kind,From,To,Note,"
                + "Currency,Rate,Rate currency,Split,Tags\n",
            new String(Files.readAllBytes(mFile.toPath()), StandardCharsets.UTF_8));
        assertResult(importFile(), 0, 0, 0);
    }

    @Test
    public void export_reportsAFileThatCannotBeWritten() {
        Uri nowhere = Uri.fromFile(new File(mContext.getCacheDir(), "missing/folder/x.csv"));
        ExpenseRepository.TransferResult result =
            Await.result(callback -> mRepository.exportCsv(nowhere, callback));
        assertTrue(result.error instanceof IOException);
    }

    @Test
    public void import_countsUnreadableRows() throws Exception {
        assertResult(importText("Group,Date,Amount,Description\n"
            + "Food,\"Mon, Jan 01, 2024 13:45:00\",NaN,a\n"
            + "Food,\"Mon, Jan 01, 2024 13:45:00\",Infinity,b\n"
            + "Food,someday,1.00,c\n"
            + "Food,\"Mon, Jan 01, 2024 13:45:00\",1.00,d\n"), 1, 0, 3);
        assertEquals(1, mDao.allExpenses().size());
        assertEquals(LocalDateTime.of(2024, 1, 1, 13, 45), mDao.findGroupByName("Food").createdAt);
    }

    @Test
    public void import_v3File() throws Exception {
        String text = "Food,Mon, Jan 01, 2024,0.0,_\nFood,Mon, Jan 01, 2024,12.5,Lunch, with commas\n";
        assertResult(importText(text), 1, 0, 0);
        assertResult(importText(text), 0, 1, 0);
        Expense lunch = mDao.allExpenses().get(0);
        assertEquals("Lunch, with commas", lunch.title);
        assertEquals(1250, lunch.amountMinor);
        assertEquals(DAY, lunch.date);
    }

    @Test
    public void import_refusesOtherFiles() throws Exception {
        assertTrue(importText("not an export\n").error instanceof CsvBackup.UnknownFormatException);
        assertTrue(importText("").error instanceof CsvBackup.UnknownFormatException);
        assertTrue(mFile.delete());
        assertTrue(importFile().error instanceof IOException);
        assertTrue(mDao.allGroups().isEmpty());
    }

    @Test
    public void import_thatFailsHalfway_changesNothing() throws Exception {
        ExpenseGroup food = addGroup("Food", DAY);
        Expense lunch = addExpense(food, "Lunch", DAY, 1);
        mDatabase.getOpenHelper().getWritableDatabase().execSQL("CREATE TRIGGER fail BEFORE INSERT "
            + "ON expenses WHEN NEW.title = 'boom' BEGIN SELECT RAISE(ABORT, 'test'); END");
        ExpenseRepository.TransferResult result = importText("Group,Date,Amount,Description\n"
            + "New,\"Mon, Jan 01, 2024\",0.00,_\n"
            + "New,\"Mon, Jan 01, 2024\",1.00,fine\n"
            + "New,\"Mon, Jan 01, 2024\",1.00,boom\n");
        assertNotNull(result.error);
        assertEquals(0, result.expenses);
        assertEquals(Collections.singletonList(food), mDao.allGroups());
        assertEquals(Collections.singletonList(lunch), mDao.allExpenses());
    }
}
