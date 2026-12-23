package androidsamples.java.ManageExpenses;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.net.Uri;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.Observer;
import androidx.room.Room;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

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
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

/** Tests the repository together with the DAO and real files. */
@RunWith(AndroidJUnit4.class)
public class ExpenseRepositoryTest {
    private static final LocalDateTime DAY = LocalDateTime.of(2024, 1, 1, 0, 0);

    private final Context mContext = InstrumentationRegistry.getInstrumentation().getTargetContext();
    private final File mFile = new File(mContext.getCacheDir(), "repository-test.csv");
    private ExpenseDatabase mDatabase;
    private ExpenseDao mDao;
    private ExpenseRepository mRepository;

    @Before
    public void open() {
        mDatabase = Room.inMemoryDatabaseBuilder(mContext, ExpenseDatabase.class).build();
        mDao = mDatabase.expenseDao();
        mRepository = new ExpenseRepository(mContext, mDatabase);
    }

    @After
    public void close() {
        mDatabase.close();
        mFile.delete();
    }

    /** Runs a repository method and waits for its callback. */
    static <T> T await(Consumer<ExpenseRepository.Callback<T>> method) throws InterruptedException {
        CountDownLatch done = new CountDownLatch(1);
        AtomicReference<T> value = new AtomicReference<>();
        method.accept(result -> {
            value.set(result);
            done.countDown();
        });
        assertTrue("no callback", done.await(30, TimeUnit.SECONDS));
        return value.get();
    }

    private static <T> T firstValue(LiveData<T> data) throws InterruptedException {
        AtomicReference<Observer<T>> observer = new AtomicReference<>();
        try {
            return await(callback -> {
                observer.set(callback::onResult);
                InstrumentationRegistry.getInstrumentation()
                    .runOnMainSync(() -> data.observeForever(observer.get()));
            });
        } finally {
            InstrumentationRegistry.getInstrumentation()
                .runOnMainSync(() -> data.removeObserver(observer.get()));
        }
    }

    private ExpenseGroup addGroup(String name, LocalDateTime createdAt) {
        ExpenseGroup group = new ExpenseGroup(UUID.randomUUID(), name, createdAt);
        assertTrue(mDao.insertGroup(group) != -1);
        return group;
    }

    private Expense addExpense(ExpenseGroup group, String title, LocalDateTime date, long amount) {
        Expense expense = new Expense(UUID.randomUUID(), group.id, title, date, amount);
        mDao.insertExpense(expense);
        return expense;
    }

    private Expense load(UUID id) throws InterruptedException {
        return await(callback -> mRepository.loadExpense(id, callback));
    }

    private ExpenseRepository.TransferResult exportFile() throws InterruptedException {
        return await(callback -> mRepository.exportCsv(Uri.fromFile(mFile), callback));
    }

    private ExpenseRepository.TransferResult importFile() throws InterruptedException {
        return await(callback -> mRepository.importCsv(Uri.fromFile(mFile), callback));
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
    public void groupNamesAreUnique() throws InterruptedException {
        assertTrue(await(callback -> mRepository.addGroup("Food", callback)));
        assertFalse(await(callback -> mRepository.addGroup("Food", callback)));
        assertTrue(await(callback -> mRepository.addGroup("food", callback)));
        assertEquals(2, mDao.allGroups().size());
    }

    @Test
    public void renameGroup() throws InterruptedException {
        ExpenseGroup food = addGroup("Food", DAY);
        ExpenseGroup trip = addGroup("Trip", DAY);
        Expense expense = addExpense(food, "Lunch", DAY, 1);
        assertFalse(await(callback -> mRepository.renameGroup(food.id, "Trip", callback)));
        assertEquals(food, mDao.findGroupByName("Food"));
        assertEquals(trip, mDao.findGroupByName("Trip"));
        assertTrue(await(callback -> mRepository.renameGroup(food.id, "Meals", callback)));
        assertTrue(await(callback -> mRepository.renameGroup(food.id, "Meals", callback)));
        assertEquals(food.id, mDao.findGroupByName("Meals").id);
        assertEquals(expense, mDao.findExpense(expense.id));
        assertFalse(await(callback -> mRepository.renameGroup(UUID.randomUUID(), "New", callback)));
    }

    @Test
    public void deleteGroup_deletesOnlyItsExpenses() throws InterruptedException {
        ExpenseGroup food = addGroup("Food", DAY);
        ExpenseGroup trip = addGroup("Trip", DAY);
        Expense lunch = addExpense(food, "Lunch", DAY, 1);
        Expense train = addExpense(trip, "Train", DAY, 1);
        mRepository.deleteGroup(food.id);
        assertNull(load(lunch.id));
        assertEquals(Collections.singletonList(train), mDao.allExpenses());
        assertEquals(Collections.singletonList(trip), mDao.allGroups());
        mRepository.deleteAll();
        assertNull(load(train.id));
        assertTrue(mDao.allGroups().isEmpty());
    }

    @Test
    public void expenseCanBeChangedAndDeleted() throws InterruptedException {
        ExpenseGroup food = addGroup("Food", DAY);
        Expense lunch = new Expense(UUID.randomUUID(), food.id, "Lunch", DAY, -1);
        mRepository.addExpense(lunch);
        assertEquals(lunch, load(lunch.id));
        Expense dinner = new Expense(lunch.id, food.id, "Dinner", DAY.plusHours(20), Money.MAX_MINOR);
        mRepository.updateExpense(dinner);
        assertEquals(dinner, load(lunch.id));
        mRepository.deleteExpense(lunch.id);
        assertNull(load(lunch.id));
    }

    @Test
    public void listsShowTheNewestFirst() throws InterruptedException {
        ExpenseGroup old = addGroup("Old", DAY);
        ExpenseGroup recent = addGroup("Recent", DAY.plusYears(1));
        // Sorted as dates: as text of v4, "Fri" would come before "Mon".
        Expense monday = addExpense(old, "a", DAY, 1);
        Expense friday = addExpense(old, "b", DAY.plusDays(4), 1);
        Expense evening = addExpense(old, "c", DAY.plusHours(20), 1);
        assertEquals(Arrays.asList(recent, old), firstValue(mRepository.getGroups()));
        assertEquals(Arrays.asList(friday, evening, monday), firstValue(mRepository.getExpenses(old.id)));
        assertEquals(old, firstValue(mRepository.getGroup(old.id)));
        assertNull(firstValue(mRepository.getGroup(UUID.randomUUID())));
    }

    // Export and import

    @Test
    public void exportThenImport_restoresEverything() throws InterruptedException {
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

        mRepository.deleteAll();
        assertResult(importFile(), 7, 0, 0);
        assertEquals(groups, mDao.allGroups());
        assertEquals(expenses, mDao.allExpenses());
        assertResult(importFile(), 0, 7, 0);
    }

    @Test
    public void export_replacesALongerFile() throws Exception {
        Files.write(mFile.toPath(), new byte[100_000]);
        assertResult(exportFile(), 0, 0, 0);
        assertEquals("Group,Date,Amount,Description,ID\n",
            new String(Files.readAllBytes(mFile.toPath()), StandardCharsets.UTF_8));
        assertResult(importFile(), 0, 0, 0);
    }

    @Test
    public void export_reportsAFileThatCannotBeWritten() throws InterruptedException {
        Uri nowhere = Uri.fromFile(new File(mContext.getCacheDir(), "missing/folder/x.csv"));
        ExpenseRepository.TransferResult result =
            await(callback -> mRepository.exportCsv(nowhere, callback));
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
