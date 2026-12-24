package androidsamples.java.ManageExpenses.data.repository;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.net.Uri;

import androidx.lifecycle.MutableLiveData;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.Collections;
import java.util.UUID;

import androidsamples.java.ManageExpenses.data.database.BuiltInLabels;
import androidsamples.java.ManageExpenses.data.database.ExpenseDao;
import androidsamples.java.ManageExpenses.data.database.ExpenseDatabase;
import androidsamples.java.ManageExpenses.data.model.Expense;
import androidsamples.java.ManageExpenses.data.model.ExpenseGroup;
import androidsamples.java.ManageExpenses.data.model.ExpenseItem;
import androidsamples.java.ManageExpenses.data.model.ImportRow;
import androidsamples.java.ManageExpenses.logic.search.SearchFilter;
import androidsamples.java.ManageExpenses.testing.Await;

/** Notes of expenses in the repository, and quick adding to a month. */
@RunWith(AndroidJUnit4.class)
public class NotesTest {
    private static final LocalDateTime DAY = LocalDateTime.of(2026, 3, 1, 8, 0);

    private final Context mContext = ApplicationProvider.getApplicationContext();
    private ExpenseDatabase mDatabase;
    private ExpenseDao mDao;
    private ExpenseRepository mRepository;
    private ExpenseGroup mGroup;

    @Before
    public void open() {
        mDatabase = ExpenseDatabase.builder(mContext, null).allowMainThreadQueries().build();
        mDao = mDatabase.expenseDao();
        mRepository = new ExpenseRepository(mContext, mDatabase, () -> DAY);
        mGroup = new ExpenseGroup(UUID.randomUUID(), "Food", DAY);
        mDao.insertGroup(mGroup);
    }

    @After
    public void close() {
        mDatabase.close();
    }

    private Expense add(String title, String note) {
        Expense expense = new Expense(UUID.randomUUID(), mGroup.id, title, DAY, 100).withNote(note);
        assertTrue(Await.<Boolean>result(c -> mRepository.addExpense(expense, c)));
        return mDao.findExpense(expense.id);
    }

    @Test
    public void addAndChange() {
        Expense tea = add("Tea", "with milk\n");
        assertEquals("with milk\n", tea.note);
        assertTrue(tea.hasNote());
        assertNull("blank is none", add("Tea", " \n").note);

        // What a screen of v6 does: it knows nothing of notes, and must not delete them.
        Expense old = new Expense(tea.id, mGroup.id, "Green tea", DAY, 200, null, null);
        assertTrue(Await.<Boolean>result(c -> mRepository.updateExpense(old, c)));
        assertEquals(old.withNote("with milk\n"), mDao.findExpense(tea.id));

        assertTrue(Await.<Boolean>result(c -> mRepository.updateExpense(old.withNote("x"), c)));
        assertEquals("x", mDao.findExpense(tea.id).note);
        assertTrue(Await.<Boolean>result(c -> mRepository.updateExpense(old.withNote(""), c)));
        assertNull(mDao.findExpense(tea.id).note);
    }

    @Test
    public void everyOtherChangeKeepsTheNote() {
        Expense tea = add("Tea", "note");
        assertEquals("note", Await.<Expense>result(c -> mRepository.loadDuplicate(tea.id, c)).note);
        Await.<Integer>result(c -> mRepository.setLabels(Collections.singletonList(tea.id),
            LabelChange.NONE.type(BuiltInLabels.NEED), c));
        UndoToken undo = Await.result(
            c -> mRepository.deleteExpenses(Collections.singletonList(tea.id), c));
        Await.<Boolean>result(c -> mRepository.undo(undo, c));
        assertEquals("note", mDao.findExpense(tea.id).note);
    }

    @Test
    public void searchFindsNotes() {
        add("Tea", "Caf\u00e9 at the corner");
        add("Cafeteria", "");
        add("Bus", "ticket");
        assertEquals(2, Await.value(mRepository.search(
            new MutableLiveData<>(SearchFilter.ALL.withText("CAFE")))).items.size());
        assertEquals("Bus", Await.value(mRepository.search(
            new MutableLiveData<>(SearchFilter.ALL.withText("ticket")))).items.get(0).expense.title);
    }

    @Test
    public void rowsShowThatThereIsANote() {
        add("Tea", "note");
        ExpenseItem item = Await.value(mRepository.getExpenseItems(mGroup.id)).get(0);
        assertTrue(item.hasNoteOrPhotos());
        assertFalse(item.isRecurring);
        assertEquals(0, item.photoCount);
    }

    @Test
    public void csv_andCorrectedRows() throws Exception {
        Expense tea = add("Tea", "a, \"b\"\nc");
        Uri uri = Uri.fromFile(new File(mContext.getCacheDir(), "notes.csv"));
        assertNull(Await.<ExpenseRepository.TransferResult>result(
            c -> mRepository.exportCsv(uri, c)).error);
        mDatabase.clearAllTables();
        assertEquals(1, Await.<ExpenseRepository.TransferResult>result(
            c -> mRepository.importCsv(uri, c)).expenses);
        assertEquals(tea.note, mDao.findExpense(tea.id).note);

        Files.write(new File(uri.getPath()).toPath(), ("Group,Date,Amount,Description,ID,Category,Type,"
            + "Kind,From,To,Note\nFood,someday,1.00,Bus,,,,,,,to work\n").getBytes(StandardCharsets.UTF_8));
        assertEquals(1, Await.<ExpenseRepository.TransferResult>result(
            c -> mRepository.importCsv(uri, c)).unreadable);
        ImportRow row = Await.value(mRepository.getImportRows()).get(0);
        assertEquals("to work", row.note);
        assertTrue(Await.<Boolean>result(
            c -> mRepository.addImportRow(row, "Food", "Bus", DAY.minusDays(1), 100, c)));
        assertEquals("to work", mDao.allExpenses().get(0).note);
    }

    @Test
    public void addToMonth_createsTheGroupOnce() {
        Expense tea = new Expense(UUID.randomUUID(), new UUID(0, 0), "Tea", DAY, 250);
        for (int i = 0; i < 2; i++) { // double tap
            ExpenseGroup group = Await.result(
                c -> mRepository.addExpenseToMonth(tea, Collections.emptyList(), c));
            assertEquals("Mar 2026", group.name);
            assertEquals(YearMonth.of(2026, 3), group.month);
        }
        Expense bus = new Expense(UUID.randomUUID(), new UUID(0, 0), "Bus", DAY.plusDays(30), 50);
        Await.<ExpenseGroup>result(
            c -> mRepository.addExpenseToMonth(bus, Collections.emptyList(), c));
        assertEquals(2, mDao.allGroups().size());
        assertEquals(300L, (long) Await.<Long>result(
            c -> mRepository.loadMonthTotal(YearMonth.of(2026, 3), c)));
        assertEquals(0L, (long) Await.<Long>result(
            c -> mRepository.loadMonthTotal(YearMonth.of(2026, 4), c)));
    }
}
