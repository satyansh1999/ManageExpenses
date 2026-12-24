package androidsamples.java.ManageExpenses.data.repository;

import static androidsamples.java.ManageExpenses.testing.RowsData.DAY;
import static androidsamples.java.ManageExpenses.testing.RowsData.GROCERIES;
import static androidsamples.java.ManageExpenses.testing.RowsData.dollars;
import static androidsamples.java.ManageExpenses.testing.RowsData.expense;
import static androidsamples.java.ManageExpenses.testing.RowsData.row;
import static androidsamples.java.ManageExpenses.testing.RowsData.typedRate;
import static androidsamples.java.ManageExpenses.testing.RowsData.withReceipt;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import androidsamples.java.ManageExpenses.data.database.BuiltInLabels;
import androidsamples.java.ManageExpenses.data.model.Expense;
import androidsamples.java.ManageExpenses.data.model.ExpenseItem;
import androidsamples.java.ManageExpenses.data.model.StoredExpense;
import androidsamples.java.ManageExpenses.logic.money.Rates;
import androidsamples.java.ManageExpenses.testing.Await;
import androidsamples.java.ManageExpenses.testing.RowsData;
import androidsamples.java.ManageExpenses.testing.Screens;

/** Several expenses in one step: all of them or none, and never twice. */
@RunWith(AndroidJUnit4.class)
public class SaveRowsTest {
    @Rule public final RowsData data = new RowsData();

    /** Example E1 of the specification. */
    @Test
    public void savesAllRows() {
        LocalDateTime last = LocalDateTime.of(2026, 3, 31, 10, 0);
        Expense milk = new Expense(UUID.randomUUID(), data.food, "Milk", last, 5_750, GROCERIES, null);
        Expense bus = new Expense(UUID.randomUUID(), data.food, "Bus", last.plusSeconds(1), 3_000);
        Expense shoes = new Expense(UUID.randomUUID(), data.food, "Refund shoes",
            LocalDateTime.of(2026, 4, 2, 10, 0, 2), -50_000);
        UUID photo = data.photo("milk");
        RowsUndo undo = data.save(data.plain(null, row(milk.withNote(" fresh "), photo),
            row(bus.withNote("  ")), row(shoes)));

        assertEquals(milk.withNote(" fresh "), data.stored(milk.id).expense);
        assertEquals(bus, data.stored(bus.id).expense);
        assertEquals(shoes, data.stored(shoes.id).expense);
        assertEquals(Collections.singletonList(photo), data.stored(milk.id).photoIds);
        assertEquals(-41_250, data.total(data.food));
        assertEquals(Arrays.asList(milk.id, bus.id, shoes.id), undo.addedIds);
        assertNull(undo.before);
        assertNull(undo.after);
        List<String> titles = new ArrayList<>();
        for (ExpenseItem item : Await.value(data.repository.getExpenseItems(data.food))) {
            titles.add(item.expense.title);
        }
        assertEquals(Arrays.asList("Refund shoes", "Bus", "Milk"), titles);
    }

    @Test
    public void thirtyFullRows() {
        UUID receipt = data.photo("receipt");
        char[] note = new char[Expense.MAX_NOTE_LENGTH];
        Arrays.fill(note, 'x');
        RowsRequest.Row[] rows = new RowsRequest.Row[30];
        for (int i = 0; i < rows.length; i++) {
            rows[i] = withReceipt(expense(data.food, "e" + i, i + 1).withNote(new String(note)),
                data.photo(i + "a"), data.photo(i + "b"), data.photo(i + "c"), data.photo(i + "d"));
        }
        data.save(data.plain(receipt, rows));
        assertEquals(30, data.dao.allExpenses().size());
        for (int i = 0; i < rows.length; i++) {
            assertEquals(Arrays.asList(i + "a", i + "b", i + "c", i + "d", "receipt"),
                data.photosOf(rows[i].expense.id));
            assertEquals(new String(note), data.stored(rows[i].expense.id).expense.note);
        }
        assertEquals(150, data.photoFiles().size());
    }

    /** All rows go to the group of the request, outside the trash, and are no part of anything. */
    @Test
    public void whatTheRowsSayAboutGroupLinkAndTrash_isIgnored() {
        Expense e = new Expense(UUID.randomUUID(), data.trip, "Milk", DAY, 5, null, null, DAY)
            .withSplit(UUID.randomUUID());
        data.save(data.plain(null, row(e)));
        assertEquals(e.restoredTo(data.food).withSplit(null), data.stored(e.id).expense);
    }

    @Test
    public void deletedCategoryAndType_becomeNotSet() {
        Expense e = new Expense(UUID.randomUUID(), data.food, "Milk", DAY, 5, GROCERIES,
            BuiltInLabels.NEED);
        Await.<Integer>result(c -> data.repository.deleteCategory(GROCERIES, c));
        Await.<Integer>result(c -> data.repository.deleteType(BuiltInLabels.NEED, c));
        data.save(data.plain(null, row(e)));
        assertEquals(e.withLabels(null, null), data.stored(e.id).expense);
    }

    // Rates

    /** Example E3: each row has the rate that it shows; the last one typed becomes the latest. */
    @Test
    public void everyRowHasItsOwnRate() {
        Expense first = dollars(data.food, "a", 1_000, "85");
        Expense second = dollars(data.food, "b", 1_000, "84.5");
        data.save(data.plain(null, typedRate(first), typedRate(second)));
        assertEquals(85_000, data.stored(first.id).expense.mainMinor);
        assertEquals("85", data.stored(first.id).expense.rate);
        assertEquals(84_500, data.stored(second.id).expense.mainMinor);
        assertEquals("84.5", data.latestRate("USD"));
    }

    @Test
    public void aRateThatNobodyTyped_doesNotBecomeTheLatest() {
        Expense first = dollars(data.food, "a", 1_000, "85");
        Expense second = dollars(data.food, "b", 1_000, "84.5");
        Expense third = dollars(data.food, "c", 1_000, null);
        data.save(data.plain(null, typedRate(first), row(second), row(third)));
        assertEquals(85_000, data.stored(first.id).expense.mainMinor);
        assertEquals(84_500, data.stored(second.id).expense.mainMinor);
        assertEquals("the latest one before, not the one that was just typed", 84_500,
            data.stored(third.id).expense.mainMinor);
        assertEquals("85", data.latestRate("USD"));

        data.save(data.plain(null, row(dollars(data.food, "d", 1_000, "90"))));
        assertEquals("85", data.latestRate("USD"));
    }

    @Test
    public void severalCurrencies_alsoNewOnes() {
        Expense rupees = expense(data.food, "a", 100).withCurrency("INR", "1", "INR");
        Expense euros = expense(data.food, "b", 100).withCurrency("EUR", "91", "INR");
        Expense yen = expense(data.food, "c", 100).withCurrency("JPY", "0.55", "INR");
        data.save(data.plain(null, typedRate(rupees), typedRate(euros), row(yen)));
        assertNull("none in the currency of the app", data.stored(rupees.id).expense.rate);
        assertEquals(9_100, data.stored(euros.id).expense.mainMinor);
        assertEquals(55, data.stored(yen.id).expense.mainMinor);
        assertEquals("91", data.latestRate("EUR"));
        assertEquals("the app has to know every currency in use", "0.55", data.latestRate("JPY"));
        assertEquals("84.5", data.latestRate("USD"));
    }

    @Test
    public void missingRate_savesNothing() {
        Map<String, List<String>> before = data.everything();
        Exception error = data.failure(data.plain(null, row(expense(data.food, "a", 100)),
            row(expense(data.food, "b", 100).withCurrency("EUR", null, null))));
        assertTrue(error instanceof Rates.MissingException);
        assertEquals(before, data.everything());
    }

    // Never twice

    @Test
    public void savingTwice_addsNothing() {
        UUID receipt = data.photo("receipt");
        RowsRequest request = data.plain(receipt,
            withReceipt(expense(data.food, "a", 1), data.photo("a")),
            withReceipt(expense(data.food, "b", 2)), typedRate(dollars(data.food, "c", 3, "85")));
        // A double tap: the second call comes before the first has answered.
        List<RowsResult> results = new ArrayList<>();
        data.repository.saveRows(request, results::add);
        data.repository.saveRows(request, results::add);
        Screens.waitUntil(() -> results.size() == 2);
        Map<String, List<String>> once = data.everything();
        assertEquals(3, once.get("expenses").size());
        assertEquals(3, once.get("files").size());
        for (RowsResult result : results) {
            assertTrue(result.isSaved());
            assertEquals(results.get(0).undo.addedIds, result.undo.addedIds);
        }

        // Once more, after something has happened with them. Nothing comes back.
        UUID first = request.rows.get(0).expense.id;
        data.delete(first);
        data.saveRate("USD", "99");
        Await.<Boolean>result(c -> data.repository.updateExpense(
            request.rows.get(1).expense.withNote("edited"), c));
        Map<String, List<String>> later = data.everything();
        assertEquals(results.get(0).undo.addedIds, data.save(request).addedIds);
        assertEquals(later, data.everything());
        // Not even if the group is gone, or only one of them is left.
        Await.<Boolean>result(data.repository::emptyTrash);
        Await.<UndoToken>result(c -> data.repository.deleteGroup(data.food, c));
        later = data.everything();
        data.save(request);
        assertEquals(later, data.everything());
    }

    /** What a screen does that Android has closed before it heard that the rows were saved. */
    @Test
    public void findSavedRows() {
        RowsRequest request = data.plain(null, row(expense(data.food, "a", 1)),
            row(expense(data.food, "b", 2)));
        assertNull(Await.<RowsResult>result(c -> data.repository.findSavedRows(request, c)));
        RowsUndo undo = data.save(request);
        Map<String, List<String>> saved = data.everything();
        RowsResult found = Await.result(c -> data.repository.findSavedRows(request, c));
        assertTrue(found.isSaved());
        assertEquals(undo.addedIds, found.undo.addedIds);
        assertEquals(saved, data.everything());
        assertTrue(data.undo(found.undo));
        assertTrue(data.dao.allExpenses().isEmpty());
        assertTrue("also in the trash", Await.<RowsResult>result(
            c -> data.repository.findSavedRows(request, c)).isSaved());
    }

    // All or nothing

    @Test
    public void deletedGroup_savesNothing() {
        RowsRequest request = data.plain(data.photo("receipt"),
            withReceipt(expense(data.food, "a", 1), data.photo("a")));
        UndoToken token = Await.result(c -> data.repository.deleteGroup(data.food, c));
        Map<String, List<String>> before = data.everything();
        RowsResult result = data.answer(request);
        assertEquals(RowsResult.Status.GROUP_GONE, result.status);
        assertNull(result.undo);
        assertEquals("the photos stay for another try", before, data.everything());
        // The user can choose another group, or bring this one back.
        Await.<Boolean>result(c -> data.repository.undo(token, c));
        data.save(new RowsRequest(data.trip, request.rows, request.receiptId, false, null));
        assertEquals(1, data.total(data.trip));
    }

    @Test
    public void aWriteThatFails_changesNothing() {
        UUID receipt = data.photo("receipt");
        Expense last = dollars(data.food, "c", 3, "85");
        RowsRequest request = data.plain(receipt,
            withReceipt(expense(data.food, "a", 1), data.photo("a")),
            withReceipt(expense(data.food, "b", 2)),
            new RowsRequest.Row(last, Collections.singletonList(data.photo("c")), true, true));
        // The very last write takes this row off the list, as its expense is in the app then.
        data.sql("INSERT INTO import_rows (line_number, raw_text, reason, group_name, date_text, "
            + "amount_text, title, expense_id) VALUES (1, 'x', 'DATE', 'Food', 'x', '1', 'c', '"
            + last.id + "')");
        Map<String, List<String>> before = data.everything();
        for (String write : new String[] {"INSERT ON expenses WHEN NEW.id = '" + last.id + "'",
            "INSERT ON currencies WHEN NEW.code = 'USD'",
            "INSERT ON expense_photos WHEN NEW.expense_id = '" + last.id + "'",
            "DELETE ON import_rows"}) {
            data.failBefore(write);
            data.failure(request);
            assertEquals(write, before, data.everything());
            data.repair();
        }
        // Save can be tapped again.
        data.save(request);
        assertEquals(3, data.dao.allExpenses().size());
        assertEquals(Arrays.asList("c", "receipt"), data.photosOf(last.id));
        assertEquals("85", data.latestRate("USD"));
        assertTrue(data.dao.allImportRows().isEmpty());
    }

    /** Requests that no screen makes. They must not damage anything. */
    @Test
    public void impossibleRequests_saveNothing() {
        Expense e = expense(data.food, "a", 1);
        UUID photo = data.photo("a");
        StoredExpense other = data.add(expense(data.food, "other", 5), data.photo("other"));
        Map<String, List<String>> before = data.everything();
        for (RowsRequest request : Arrays.asList(data.plain(null), data.plain(null, row(e), row(e)),
            data.plain(null, withReceipt(e)),
            data.plain(photo, withReceipt(e, UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                UUID.randomUUID(), UUID.randomUUID())),
            new RowsRequest(data.food, Collections.singletonList(row(e)), null, false, other),
            // Photos that belong to another expense, or to two rows
            data.plain(null, row(e, other.photoIds.get(0))),
            data.plain(null, row(e, photo), row(expense(data.food, "b", 1), photo)))) {
            data.failure(request);
            assertEquals(before, data.everything());
        }
    }
}
