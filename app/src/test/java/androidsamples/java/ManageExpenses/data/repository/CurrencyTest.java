package androidsamples.java.ManageExpenses.data.repository;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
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
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

import androidsamples.java.ManageExpenses.data.backup.BackupResult;
import androidsamples.java.ManageExpenses.data.database.ExpenseDatabase;
import androidsamples.java.ManageExpenses.data.model.Expense;
import androidsamples.java.ManageExpenses.data.model.ExpenseGroup;
import androidsamples.java.ManageExpenses.logic.money.AppCurrency;
import androidsamples.java.ManageExpenses.logic.money.Rates;
import androidsamples.java.ManageExpenses.testing.Await;
import androidsamples.java.ManageExpenses.testing.Screens;

/** Expenses in several currencies in the database, in backups and in CSV files. */
@RunWith(AndroidJUnit4.class)
public class CurrencyTest {
    private static final LocalDateTime DAY = LocalDateTime.of(2026, 3, 1, 8, 0);
    private static final char[] PASSWORD = "correct horse".toCharArray();

    private final Context mContext = ApplicationProvider.getApplicationContext();
    private final File mFile = new File(mContext.getCacheDir(), "currency-test");
    private ExpenseDatabase mDatabase;
    private ExpenseRepository mRepository;
    private ExpenseGroup mTrip;

    @Before
    public void open() {
        newPhone();
        mTrip = new ExpenseGroup(UUID.randomUUID(), "Trip", DAY);
        mDatabase.expenseDao().insertGroup(mTrip);
    }

    @After
    public void close() {
        mDatabase.close();
        mFile.delete();
    }

    private void newPhone() {
        if (mDatabase != null) mDatabase.close();
        mDatabase = ExpenseDatabase.builder(mContext, null).allowMainThreadQueries().build();
        mRepository = new ExpenseRepository(mContext, mDatabase, () -> DAY);
    }

    private Expense add(String title, long amount, String currency, String rate) {
        Expense expense = new Expense(UUID.randomUUID(), mTrip.id, title, DAY, amount)
            .withCurrency(currency, rate, rate == null ? null : rates().main);
        assertTrue(Await.<Boolean>result(c -> mRepository.addExpense(expense, c)));
        return find(expense.id);
    }

    private Expense find(UUID id) {
        return mDatabase.expenseDao().findExpenseOrTrash(id);
    }

    private Rates rates() {
        return Await.value(mRepository.getRates());
    }

    private long total() {
        return Await.value(mRepository.getGroupSummaries()).get(0).totalMinor;
    }

    private boolean change(String currency, String rate) {
        return Await.<Boolean>result(c -> mRepository.changeCurrency(currency, rate, c));
    }

    // Adding

    @Test
    public void aRate_isRemembered_andEveryExpenseKeepsItsOwn() {
        add("Tea", 100_00, "INR", null);
        Expense first = add("Hotel", 10_00, "USD", "80");
        assertEquals(800_00, first.mainMinor);
        assertEquals("80", rates().of("USD"));
        Expense second = add("Taxi", 10_00, "USD", null);
        assertEquals("the latest one", 800_00, second.mainMinor);
        Await.<Boolean>result(c -> mRepository.saveRate("USD", "90", c));
        assertEquals(900_00, add("Dinner", 10_00, "USD", null).mainMinor);
        assertEquals(800_00, find(first.id).mainMinor);
        assertEquals(2_600_00, total());

        Expense changed = new Expense(first.id, mTrip.id, "Hotel", DAY, 20_00)
            .withCurrency("USD", null, null);
        assertTrue(Await.<Boolean>result(c -> mRepository.updateExpense(changed, c)));
        assertEquals("another amount at the same rate", 1_600_00, find(first.id).mainMinor);
    }

    @Test
    public void withoutARate_nothingIsSaved() {
        Expense expense = new Expense(UUID.randomUUID(), mTrip.id, "Hotel", DAY, 100)
            .withCurrency("USD", null, null);
        Boolean[] saved = new Boolean[1];
        mRepository.addExpense(expense, new ExpenseRepository.Callback<>() {
            @Override
            public void onResult(Boolean done) {
                saved[0] = done;
            }

            @Override
            public void onError(@androidx.annotation.NonNull Exception error) {
                saved[0] = false;
            }
        });
        Screens.waitUntil(() -> saved[0] != null);
        assertFalse(saved[0]);
        assertNull(find(expense.id));
    }

    // The currency of the app

    @Test
    public void anotherCurrencyOfTheApp_andBack_changesNoAmount() {
        Expense tea = add("Tea", 100_01, "INR", null);
        Expense hotel = add("Hotel", 10_00, "USD", "80");
        Expense lunch = add("Lunch", 7_77, "EUR", "91.37");
        long before = total();
        Await.<UndoToken>result(
            c -> mRepository.deleteExpenses(Collections.singletonList(lunch.id), c));

        assertTrue(change("USD", "80"));
        assertEquals("USD", AppCurrency.get(mContext));
        assertEquals("USD", rates().main);
        assertEquals(1_25, find(tea.id).mainMinor);
        assertEquals("INR", find(tea.id).currency);
        assertEquals(100_01, find(tea.id).amountMinor);
        assertEquals(10_00, find(hotel.id).mainMinor);
        assertEquals("also in the trash", 8_87, find(lunch.id).mainMinor);
        assertEquals(11_25, total());

        assertTrue(change("INR", null));
        assertEquals("INR", AppCurrency.get(mContext));
        assertEquals(tea.mainMinor, find(tea.id).mainMinor);
        assertEquals(hotel.mainMinor, find(hotel.id).mainMinor);
        assertEquals(before, total() + find(lunch.id).mainMinor);
    }

    @Test
    public void anEmptyApp_needsNoRate() {
        assertTrue(Await.<Boolean>result(c -> mRepository.isEmpty(c)));
        assertTrue(change("EUR", null));
        assertEquals(List.of("EUR"), rates().codes());
        add("Tea", 5_00, "EUR", null);
        assertEquals(5_00, total());
        assertFalse(Await.<Boolean>result(c -> mRepository.isEmpty(c)));
    }

    // Totals between two dates

    @Test
    public void totalBetween_countsBothDays_andNotTheTrash() {
        add("Tea", 1_00, "INR", null);
        add("Hotel", 1_00, "USD", "80");
        Expense gone = add("Gone", 5_00, "INR", null);
        Await.<UndoToken>result(
            c -> mRepository.deleteExpenses(Collections.singletonList(gone.id), c));
        LocalDate day = DAY.toLocalDate();
        assertEquals(81_00L, Await.value(mRepository.getTotalBetween(day, day)).totalMinor);
        assertEquals(81_00L, Await.value(mRepository.getTotalBetween(null, null)).totalMinor);
        assertEquals(81_00L, Await.value(mRepository.getTotalBetween(day, null)).totalMinor);
        assertEquals(0L, Await.value(mRepository.getTotalBetween(day.plusDays(1), null)).totalMinor);
        assertEquals(0L, Await.value(mRepository.getTotalBetween(null, day.minusDays(1))).totalMinor);
    }

    // Backups and files

    @Test
    public void aBackup_bringsEverythingToANewPhone() {
        Expense tea = add("Tea", 100_00, "INR", null);
        Expense hotel = add("Hotel", 10_00, "USD", "80");
        Expense lunch = add("Lunch", 7_77, "EUR", "91.37");
        Rates before = rates();
        assertNull(Await.<BackupResult>result(
            c -> mRepository.createBackup(Uri.fromFile(mFile), PASSWORD, c)).error);
        newPhone();
        assertNull(Await.<BackupResult>result(
            c -> mRepository.restoreBackup(Uri.fromFile(mFile), PASSWORD, c)).error);
        for (Expense expense : List.of(tea, hotel, lunch)) {
            assertEquals(expense, find(expense.id));
        }
        assertEquals(before, rates());
    }

    @Test
    public void aCsvFile_bringsAmountsAndRates_toAnotherCurrencyToo() throws Exception {
        Expense tea = add("Tea", 100_00, "INR", null);
        Expense hotel = add("Hotel", 10_00, "USD", "80");
        assertNull(Await.<ExpenseRepository.TransferResult>result(
            c -> mRepository.exportCsv(Uri.fromFile(mFile), c)).error);
        newPhone();
        assertImport(2);
        assertEquals(tea.mainMinor, find(tea.id).mainMinor);
        assertEquals(hotel.mainMinor, find(hotel.id).mainMinor);
        assertEquals("USD", find(hotel.id).currency);
        assertEquals("80", rates().of("USD"));
        assertImport(0);

        newPhone();
        assertTrue(change("USD", null));
        assertImport(2);
        assertEquals(10_00, find(hotel.id).mainMinor);
        assertEquals("the file says what a dollar was worth", 1_25, find(tea.id).mainMinor);
    }

    @Test
    public void aCsvFileWithoutARate_addsNothing_untilTheUserHasEnteredIt() throws Exception {
        write("Group,Date,Amount,Description,ID,Category,Type,Kind,From,To,Note,Currency,Rate,"
            + "Rate currency\nTrip,\"Sun, Mar 01, 2026 08:00:00\",5.00,Tea,,,,,,,,GBP,,\n"
            + "Trip,\"Sun, Mar 01, 2026 08:00:00\",7.00,Bus,,,,,,,,INR,,\n");
        ExpenseRepository.TransferResult failed = importFile();
        assertTrue(failed.error instanceof Rates.MissingException);
        assertEquals("GBP", ((Rates.MissingException) failed.error).currency);
        assertTrue(mDatabase.expenseDao().allExpenses().isEmpty());
        Await.<Boolean>result(c -> mRepository.saveRate("GBP", "100", c));
        assertImport(2);
        assertEquals(507_00, total());
    }

    /** Files from before v8 have no currency: theirs are rupees, whatever the app shows. */
    @Test
    public void anOldFile_isInRupees() throws Exception {
        write("Group,Date,Amount,Description\n"
            + "Trip,\"Sun, Mar 01, 2026 08:00:00\",160.00,Tea\n");
        add("Hotel", 1_00, "USD", "80");
        assertTrue(change("USD", null));
        assertImport(1);
        assertEquals(3_00, total());
    }

    private void write(String text) throws Exception {
        Files.write(mFile.toPath(), text.getBytes(StandardCharsets.UTF_8));
    }

    private ExpenseRepository.TransferResult importFile() {
        return Await.result(c -> mRepository.importCsv(Uri.fromFile(mFile), c));
    }

    private void assertImport(int added) {
        ExpenseRepository.TransferResult result = importFile();
        if (result.error != null) throw new AssertionError(result.error);
        assertEquals(added, result.expenses);
        assertEquals(0, result.unreadable);
    }
}
