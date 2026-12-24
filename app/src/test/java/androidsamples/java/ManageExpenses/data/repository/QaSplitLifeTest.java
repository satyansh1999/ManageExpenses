package androidsamples.java.ManageExpenses.data.repository;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.net.Uri;

import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.File;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

import androidsamples.java.ManageExpenses.data.backup.BackupResult;
import androidsamples.java.ManageExpenses.data.database.ExpenseDatabase;
import androidsamples.java.ManageExpenses.data.model.Expense;
import androidsamples.java.ManageExpenses.data.model.RecurringRule;
import androidsamples.java.ManageExpenses.data.model.StoredExpense;
import androidsamples.java.ManageExpenses.testing.Await;
import androidsamples.java.ManageExpenses.testing.RowsData;

/** What happens to the parts of a split later: with the rest of the app, and on another phone. */
@RunWith(AndroidJUnit4.class)
public class QaSplitLifeTest {
    private static final char[] PASSWORD = "correct horse".toCharArray();

    @Rule public final RowsData data = new RowsData();

    /** Splits into three: two thirds with the receipt, and the rest without it. */
    private List<UUID> split(StoredExpense original, UUID receipt) {
        long third = original.expense.amountMinor / 3;
        RowsRequest.Row first = new RowsRequest.Row(
            RowsData.firstPart(original, third), original.photoIds, receipt != null, false);
        Expense second = RowsData.part(original, "Second", third);
        Expense last = RowsData.part(original, "Last", original.expense.amountMinor - 2 * third);
        data.save(RowsData.splitOf(original, receipt, first,
            receipt == null ? RowsData.row(second) : RowsData.withReceipt(second),
            RowsData.row(last)));
        return Arrays.asList(original.expense.id, second.id, last.id);
    }

    private int addDue() {
        return Await.<Integer>result(data.repository::addDueExpenses);
    }

    private void emptyTrash() {
        assertTrue(Await.<Boolean>result(data.repository::emptyTrash));
    }

    private List<String> contents() {
        return data.everything().get("files").stream()
            .map(f -> f.substring(f.lastIndexOf(": ") + 2)).sorted().collect(Collectors.toList());
    }

    @Test
    public void recurringExpense_isSplitOnce_andNeverAddedAgain() {
        RecurringRule rent = RecurringRule.create("Rent", 100_000, null, null, "flat", data.trip,
            RecurringRule.Unit.MONTH, 1, LocalDate.of(2026, 1, 5), null);
        assertEquals(3, Await.<RecurringResult>result(
            c -> data.repository.addRule(rent, c)).added);
        assertEquals(300_000, data.total(data.trip));
        Expense march = data.dao.allExpenses().stream()
            .filter(e -> e.date.getMonthValue() == 3).findFirst().get();
        List<UUID> parts = split(data.stored(march.id), null);
        assertEquals(300_000, data.total(data.trip));
        assertEquals(0, addDue());

        data.delete(parts.get(0));
        assertEquals(0, addDue());
        emptyTrash();
        assertEquals("the first part is gone for good, and stays so", 0, addDue());
        assertEquals(300_000 - 33_333, data.total(data.trip));

        data.now = LocalDateTime.of(2026, 4, 6, 9, 0);
        assertEquals(1, addDue());
        Expense april = data.dao.allExpenses().stream()
            .filter(e -> e.date.getMonthValue() == 4).findFirst().get();
        assertEquals("Rent", april.title);
        assertEquals("the next one is whole", 100_000, april.amountMinor);
        assertNull(april.splitId);
    }

    /** Each part has its own file, and it goes when that part goes for good, not earlier. */
    @Test
    public void filesOfTheReceipt_goWithTheirPart() {
        StoredExpense dinner = data.add(
            RowsData.expense(data.food, "Dinner", 1_000), data.photo("table"));
        List<UUID> parts = split(dinner, data.photo("receipt"));
        assertEquals(Arrays.asList("receipt", "receipt", "table"), contents());

        data.delete(parts.get(1));
        assertEquals(3, contents().size());
        emptyTrash();
        assertEquals(Arrays.asList("receipt", "table"), contents());
        assertEquals(Arrays.asList("table", "receipt"), data.photosOf(parts.get(0)));

        data.delete(parts.get(0), parts.get(2));
        assertEquals(2, contents().size());
        emptyTrash();
        assertEquals(Collections.emptyList(), contents());
        assertEquals(Collections.emptyList(), data.dao.allExpensesAndTrash());
    }

    @Test
    public void undoneSplit_leavesOnlyTheOldPhoto_onceTheTrashIsEmpty() {
        StoredExpense dinner = data.add(
            RowsData.expense(data.food, "Dinner", 1_000), data.photo("table"));
        UUID receipt = data.photo("receipt");
        RowsUndo undo = data.save(RowsData.splitOf(dinner, receipt,
            RowsData.withReceipt(RowsData.firstPart(dinner, 400), dinner.photoIds.get(0)),
            RowsData.withReceipt(RowsData.part(dinner, "Wine", 600))));
        assertTrue(data.undo(undo));
        assertEquals(dinner, data.stored(dinner.expense.id));
        emptyTrash();
        assertEquals(Collections.singletonList("table"), contents());
        assertEquals(1_000, data.total(data.food));
    }

    /**
     * Parts in dollars with their own rate and photos; one is in the trash, one in a group in the
     * trash, and three look the same. All of it is on another phone afterwards, and only once.
     */
    @Test
    public void everything_comesToAnotherPhone_once() throws Exception {
        List<UUID> hotel = split(data.add(RowsData.dollars(data.trip, "Hotel", 10_001, "91.237"),
            data.photo("room")), data.photo("bill"));
        List<UUID> refund = split(data.add(RowsData.dollars(data.food, "Refund", -10_000, "0.3")), null);
        StoredExpense tea = data.add(new Expense(UUID.randomUUID(), data.food, "Tea",
            LocalDateTime.of(2026, 3, 1, 23, 59, 59), 300));
        data.save(RowsData.splitOf(tea, null, RowsData.row(RowsData.firstPart(tea, 100)),
            RowsData.row(same(tea)), RowsData.row(same(tea))));
        Await.<Object>result(c -> data.repository.moveExpenses(
            Collections.singletonList(refund.get(2)), data.trip, RowsData.as(c)));
        data.delete(refund.get(1));

        // The currency of the app is changed and changed back.
        List<Expense> before = data.dao.allExpensesAndTrash();
        assertTrue(Await.<Boolean>result(c -> data.repository.changeCurrency("USD", "85", c)));
        assertTrue(Await.<Boolean>result(c -> data.repository.changeCurrency("INR", null, c)));
        assertEquals(sorted(before), sorted(data.dao.allExpensesAndTrash()));

        List<Expense> active = data.dao.allExpenses();
        File csv = new File(data.context.getCacheDir(), "qa-life.csv");
        assertNull(Await.<ExpenseRepository.TransferResult>result(
            c -> data.repository.exportCsv(Uri.fromFile(csv), c)).error);
        Await.<UndoToken>result(c -> data.repository.deleteGroup(data.trip, c));
        assertNotNull(data.dao.findExpenseOrTrash(hotel.get(1)).splitId);
        File backup = new File(data.context.getCacheDir(), "qa-life.mebackup");
        assertNull(Await.<BackupResult>result(
            c -> data.repository.createBackup(Uri.fromFile(backup), PASSWORD, c)).error);
        Object everything = data.everything();

        otherPhone();
        for (int i = 0; i < 2; i++) {
            BackupResult restored = Await.result(
                c -> data.repository.restoreBackup(Uri.fromFile(backup), PASSWORD, c));
            assertNull(restored.error);
            assertEquals(i == 0, restored.expenses > 0);
            assertEquals(everything, data.everything());
        }

        otherPhone();
        for (int i = 0; i < 2; i++) {
            ExpenseRepository.TransferResult read = Await.result(
                c -> data.repository.importCsv(Uri.fromFile(csv), c));
            assertNull(read.error);
            assertEquals(i == 0 ? active.size() : 0, read.expenses);
            assertEquals(sorted(active), sorted(data.dao.allExpenses()));
        }
        assertTrue(csv.delete() & backup.delete());
    }

    private static Expense same(StoredExpense tea) {
        return new Expense(UUID.randomUUID(), tea.expense.groupId, "Tea", tea.expense.date, 100);
    }

    private static List<Expense> sorted(List<Expense> expenses) {
        List<Expense> sorted = new ArrayList<>(expenses);
        sorted.sort((a, b) -> a.id.compareTo(b.id));
        return sorted;
    }

    /** Nothing in it but what a new app has. */
    private void otherPhone() {
        data.database.close();
        for (File file : data.photoFiles()) assertTrue(file.delete());
        data.database = ExpenseDatabase.builder(data.context, null).allowMainThreadQueries().build();
        data.dao = data.database.expenseDao();
        data.repository = new ExpenseRepository(data.context, data.database, () -> data.now);
        assertFalse(data.dao.allExpensesAndTrash().iterator().hasNext());
    }

    @Test
    public void largestAmounts_andThirtyRows() {
        long most = 99_999_999_999L;
        StoredExpense house = data.add(RowsData.dollars(data.food, "House", most, "0.5"));
        RowsRequest.Row[] rows = new RowsRequest.Row[30];
        rows[0] = RowsData.row(RowsData.firstPart(house, 1));
        for (int i = 1; i < 29; i++) {
            rows[i] = RowsData.row(RowsData.part(house, "Part " + i, i % 2 == 0 ? most : -most));
        }
        rows[29] = RowsData.row(RowsData.part(house, "Part 29", most - 1));
        data.save(RowsData.splitOf(house, null, rows));
        assertEquals(most, data.dao.allExpenses().stream().mapToLong(e -> e.amountMinor).sum());
        assertEquals((most + 1) / 2, data.total(data.food));
        assertEquals(30, data.dao.allExpenses().size());
    }
}
