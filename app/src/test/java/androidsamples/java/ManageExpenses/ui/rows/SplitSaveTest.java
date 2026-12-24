package androidsamples.java.ManageExpenses.ui.rows;

import static androidsamples.java.ManageExpenses.testing.RowsData.DAY;
import static androidsamples.java.ManageExpenses.testing.RowsData.GROCERIES;
import static androidsamples.java.ManageExpenses.testing.RowsData.HEALTH;
import static androidsamples.java.ManageExpenses.testing.RowsData.dollars;
import static androidsamples.java.ManageExpenses.testing.RowsData.expense;
import static androidsamples.java.ManageExpenses.testing.RowsData.firstPart;
import static androidsamples.java.ManageExpenses.testing.RowsData.named;
import static androidsamples.java.ManageExpenses.testing.RowsData.part;
import static androidsamples.java.ManageExpenses.testing.RowsData.row;
import static androidsamples.java.ManageExpenses.testing.RowsData.splitOf;
import static androidsamples.java.ManageExpenses.testing.RowsData.typedRate;
import static androidsamples.java.ManageExpenses.testing.RowsData.withReceipt;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.os.Bundle;

import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import androidsamples.java.ManageExpenses.data.database.BuiltInLabels;
import androidsamples.java.ManageExpenses.data.model.Expense;
import androidsamples.java.ManageExpenses.data.model.ExpenseItem;
import androidsamples.java.ManageExpenses.data.model.RecurringRule;
import androidsamples.java.ManageExpenses.data.model.StoredExpense;
import androidsamples.java.ManageExpenses.data.model.TrashItem;
import androidsamples.java.ManageExpenses.data.repository.RecurringResult;
import androidsamples.java.ManageExpenses.data.repository.RestoreResult;
import androidsamples.java.ManageExpenses.data.repository.RowsRequest;
import androidsamples.java.ManageExpenses.data.repository.RowsResult;
import androidsamples.java.ManageExpenses.data.repository.RowsUndo;
import androidsamples.java.ManageExpenses.data.repository.UndoToken;
import androidsamples.java.ManageExpenses.testing.Await;
import androidsamples.java.ManageExpenses.testing.RowsData;

/** Splitting an expense: what was spent stays the same, and the first part is the old expense. */
@RunWith(AndroidJUnit4.class)
public class SplitSaveTest {
    @Rule public final RowsData data = new RowsData();

    /** Example E4: groceries for 1,200.00 with a note and two photos. */
    private StoredExpense bigBasket() {
        return data.add(new Expense(UUID.randomUUID(), data.food, "BigBasket", DAY, 120_000, GROCERIES,
            BuiltInLabels.NEED, null, "Dec"), data.photo("one"), data.photo("two"));
    }

    private static UUID[] photos(StoredExpense stored) {
        return stored.photoIds.toArray(new UUID[0]);
    }

    private ExpenseItem item(UUID id) {
        return Await.value(data.repository.getExpenseItems(data.food)).stream()
            .filter(i -> i.expense.id.equals(id)).findFirst().get();
    }

    @Test
    public void originalIsTheFirstPart() {
        StoredExpense original = bigBasket();
        RecurringRule rule = Await.result(
            c -> data.repository.loadNewRuleFrom(original.expense.id, c));
        Await.<RecurringResult>result(
            c -> data.repository.addRuleFrom(original.expense.id, rule, c));
        assertTrue(item(original.expense.id).isRecurring);
        long total = data.total(data.food);

        Expense health = part(original, "BigBasket", 40_000).withLabels(HEALTH, null);
        RowsUndo undo = data.save(splitOf(original, null,
            row(firstPart(original, 80_000), photos(original)), row(health)));

        Expense first = data.stored(original.expense.id).expense;
        UUID link = first.splitId;
        assertNotNull(link);
        assertEquals("BigBasket", first.title);
        assertEquals(80_000, first.amountMinor);
        assertEquals(80_000, first.mainMinor);
        assertEquals("Dec", first.note);
        assertEquals(GROCERIES, first.categoryId);
        assertEquals(original.photoIds, data.stored(first.id).photoIds);
        assertEquals(health.withSplit(link), data.stored(health.id).expense);
        assertTrue(data.photosOf(health.id).isEmpty());
        assertEquals(total, data.total(data.food));
        assertTrue(item(first.id).isRecurring);
        assertTrue(!item(health.id).isRecurring);
        assertTrue(item(first.id).isSplit && item(health.id).isSplit);
        assertEquals(Collections.singletonList(health.id), undo.addedIds);
        assertEquals(original, undo.before);
        assertEquals(data.stored(first.id), undo.after);
    }

    /** Everything in the first row can be changed, and a note of null still means "as it is". */
    @Test
    public void changesInTheFirstRow_areSaved() {
        StoredExpense original = bigBasket();
        UUID added = data.photo("three");
        Expense first = new Expense(original.expense.id, data.food, "Rice", DAY.plusDays(2), 100_000,
            HEALTH, null, null, "Jan");
        data.save(splitOf(original, null, row(first, original.photoIds.get(0),
            original.photoIds.get(1), added), row(part(original, "Soap", 20_000))));
        Expense saved = data.stored(first.id).expense;
        assertEquals(first.withSplit(saved.splitId), saved);
        assertEquals(Arrays.asList("one", "two", "three"), data.photosOf(first.id));

        StoredExpense again = data.stored(first.id);
        data.save(splitOf(again, null, row(firstPart(again, 1).withNote(null), photos(again)),
            row(part(again, "x", 99_999))));
        assertEquals("Jan", data.stored(first.id).expense.note);
        StoredExpense third = data.stored(first.id);
        data.save(splitOf(third, null, row(firstPart(third, 2).withNote(""), photos(third)),
            row(part(third, "y", -1))));
        assertNull(data.stored(first.id).expense.note);
    }

    /** Example E10: a part that is split again. */
    @Test
    public void splittingAPart_joinsTheSameSplit() {
        StoredExpense original = bigBasket();
        Expense second = part(original, "b", 40_000);
        data.save(splitOf(original, null,
            row(firstPart(original, 80_000), photos(original)), row(second)));
        StoredExpense part = data.stored(original.expense.id);
        Expense third = part(part, "c", 30_000);
        RowsUndo undo = data.save(splitOf(part, null,
            row(firstPart(part, 50_000), photos(part)), row(third)));

        UUID link = part.expense.splitId;
        List<ExpenseItem> parts = Await.value(data.repository.getParts(link));
        assertEquals(3, parts.size());
        assertEquals(120_000, parts.stream().mapToLong(i -> i.expense.amountMinor).sum());
        data.delete(second.id, third.id);
        assertTrue(!item(original.expense.id).isSplit);
        TrashItem trashed = Await.value(data.repository.getTrash()).stream()
            .filter(i -> i.id.equals(third.id)).findFirst().get();
        Await.<RestoreResult>result(c -> data.repository.restore(trashed, c));
        assertTrue(item(original.expense.id).isSplit && item(third.id).isSplit);

        // Undo takes back only the last split.
        assertTrue(data.undo(undo));
        assertEquals(part, data.stored(original.expense.id));
        assertTrue(data.isInTrash(third.id));
    }

    // Money

    /** Example E5: the parts keep the old rate, and the latest one does not change. */
    @Test
    public void partsHaveTheRateOfTheOriginal() {
        StoredExpense original = data.add(dollars(data.food, "Tool", 999, "84.5"));
        assertEquals(84_416, original.expense.mainMinor);
        data.saveRate("USD", "86");
        Expense b = part(original, "b", 333);
        Expense c = dollars(data.food, "c", 333, "99"); // a rate that no screen would send
        data.save(splitOf(original, null, row(firstPart(original, 333)), row(b), typedRate(c)));
        for (UUID id : new UUID[] {original.expense.id, b.id, c.id}) {
            Expense part = data.stored(id).expense;
            assertEquals("USD", part.currency);
            assertEquals("84.5", part.rate);
            assertEquals("INR", part.rateCurrency);
            assertEquals(28_139, part.mainMinor);
        }
        assertEquals(84_417, data.total(data.food));
        assertEquals("86", data.latestRate("USD"));
    }

    @Test
    public void withoutLoss_ifTheWorthCanBeDivided() {
        StoredExpense original = data.add(dollars(data.food, "Tool", 1_000, "84.5"));
        data.saveRate("USD", "86");
        Expense b = part(original, "b", 400);
        data.save(splitOf(original, null, row(firstPart(original, 600)), row(b)));
        assertEquals(50_700, data.stored(original.expense.id).expense.mainMinor);
        assertEquals(33_800, data.stored(b.id).expense.mainMinor);
    }

    /** Entered in rupees, before dollars became the currency of the app: it has no rate of its own. */
    @Test
    public void originalWithoutARate_getsTheLatest() {
        UUID id = data.add(expense(data.food, "Tea", 10_000)).expense.id;
        assertTrue(Await.<Boolean>result(c -> data.repository.changeCurrency("USD", "80", c)));
        StoredExpense original = data.stored(id);
        assertNull(original.expense.rate);
        assertEquals(125, original.expense.mainMinor);
        data.saveRate("INR", "0.02");
        Expense b = part(original, "b", 4_000);
        data.save(splitOf(original, null, row(firstPart(original, 6_000)), row(b)));
        assertEquals(120, data.stored(id).expense.mainMinor);
        assertEquals(80, data.stored(b.id).expense.mainMinor);
        assertEquals("0.02", data.stored(b.id).expense.rate);
        assertEquals("0.02", data.latestRate("INR"));
    }

    /** Example E8: a refund, and a discount. */
    @Test
    public void negativeAmounts() {
        StoredExpense refund = data.add(expense(data.food, "Refund", -50_000));
        data.save(splitOf(refund, null, row(firstPart(refund, -30_000)),
            row(part(refund, "b", -20_000))));
        StoredExpense goods = data.add(expense(data.trip, "Goods", 90_000));
        data.save(splitOf(goods, null, row(firstPart(goods, 100_000)),
            row(part(goods, "Discount", -10_000))));
        assertEquals(-50_000, data.total(data.food));
        assertEquals(90_000, data.total(data.trip));
    }

    // A new expense

    @Test
    public void newExpense_isLinked_andItsRateIsTheLatest() {
        Expense a = dollars(data.food, "a", 100, "90");
        Expense b = dollars(data.food, "b", 200, "90");
        RowsUndo undo = data.save(data.splitOfNew(typedRate(a), typedRate(b)));
        UUID link = data.stored(a.id).expense.splitId;
        assertNotNull(link);
        assertEquals(link, data.stored(b.id).expense.splitId);
        assertEquals(18_000, data.stored(b.id).expense.mainMinor);
        assertEquals("90", data.latestRate("USD"));
        assertEquals(Arrays.asList(a.id, b.id), undo.addedIds);
        assertNull(undo.before);

        Expense c = dollars(data.food, "c", 100, null);
        Expense d = dollars(data.food, "d", 200, null);
        data.save(data.splitOfNew(row(c), row(d)));
        assertEquals(9_000, data.stored(c.id).expense.mainMinor);
        assertNotEquals("another split", link, data.stored(c.id).expense.splitId);
    }

    /** SPLIT-17 */
    @Test
    public void newExpenseInOnePiece_isAnOrdinaryOne() {
        Expense a = expense(data.food, "a", 100);
        data.save(data.splitOfNew(row(a)));
        assertEquals(a, data.stored(a.id).expense);
    }

    // Changed meanwhile, twice, and failures

    @Test
    public void originalChangedOrDeleted_savesNothing() {
        StoredExpense original = bigBasket();
        RowsRequest request = splitOf(original, data.photo("receipt"),
            row(firstPart(original, 80_000), photos(original)),
            withReceipt(part(original, "b", 40_000)));
        UUID id = original.expense.id;
        Runnable[] changes = {
            () -> Await.<Boolean>result(c -> data.repository.updateExpense(
                original.expense.withNote("other"), c)),
            () -> Await.<Boolean>result(c -> data.repository.updateExpense(original.expense,
                Collections.singletonList(original.photoIds.get(1)), c)),
            () -> Await.<Boolean>result(c -> data.repository.moveExpenses(
                Collections.singletonList(id), data.trip, c)),
            () -> data.delete(id),
            () -> Await.<Boolean>result(data.repository::emptyTrash),
        };
        for (int i = 0; i < changes.length; i++) {
            changes[i].run();
            Map<String, List<String>> before = data.everything();
            RowsResult result = data.answer(request);
            assertEquals("change " + i, RowsResult.Status.ORIGINAL_CHANGED, result.status);
            assertNull(result.undo);
            assertEquals("change " + i, before, data.everything());
        }
    }

    /** SPLIT-25 goes before ROW-35. */
    @Test
    public void groupOfTheOriginalDeleted_countsAsAChange() {
        StoredExpense original = bigBasket();
        RowsRequest request = splitOf(original, null,
            row(firstPart(original, 80_000), photos(original)), row(part(original, "b", 40_000)));
        UndoToken token = Await.result(c -> data.repository.deleteGroup(data.food, c));
        assertEquals(RowsResult.Status.ORIGINAL_CHANGED, data.answer(request).status);
        Await.<Boolean>result(c -> data.repository.undo(token, c));
        data.save(request);
    }

    /** The save itself does not count as a change of the original. */
    @Test
    public void savingTwice_addsNothing_andCanBeUndone() {
        StoredExpense original = bigBasket();
        RowsRequest request = splitOf(original, data.photo("receipt"),
            new RowsRequest.Row(firstPart(original, 80_000).withNote("Jan"),
                Arrays.asList(original.photoIds.get(0), original.photoIds.get(1), data.photo("new")),
                true, false),
            withReceipt(part(original, "b", 40_000)));
        assertNull(Await.<RowsResult>result(c -> data.repository.findSavedRows(request, c)));
        RowsUndo first = data.save(request);
        Map<String, List<String>> once = data.everything();
        for (RowsUndo again : Arrays.asList(data.save(request),
            Await.<RowsResult>result(c -> data.repository.findSavedRows(request, c)).undo)) {
            assertEquals(once, data.everything());
            assertEquals(first.addedIds, again.addedIds);
            assertEquals(first.before, again.before);
            assertEquals(first.after, again.after);
        }
        // An undo after that works as if nothing had happened, but not over a later change.
        RowsUndo found = data.save(request);
        Await.<Boolean>result(c -> data.repository.updateExpense(
            data.stored(original.expense.id).expense.withNote("Feb"), c));
        Map<String, List<String>> edited = data.everything();
        assertTrue(!data.undo(data.save(request)));
        assertTrue(!data.undo(found));
        assertEquals(edited, data.everything());
        Await.<Boolean>result(c -> data.repository.updateExpense(
            data.stored(original.expense.id).expense.withNote("Jan"), c));
        assertTrue(data.undo(data.save(request)));
        assertEquals(original, data.stored(original.expense.id));
    }

    @Test
    public void aWriteThatFails_changesNothing() {
        StoredExpense original = bigBasket();
        Expense last = part(original, "c", 10_000);
        RowsRequest request = splitOf(original, data.photo("receipt"),
            withReceipt(firstPart(original, 80_000), photos(original)),
            withReceipt(part(original, "b", 30_000), data.photo("b")), withReceipt(last));
        Expense a = expense(data.food, "a", 1);
        Expense b = expense(data.food, "b", 1);
        RowsRequest ofNew = data.splitOfNew(row(a, data.photo("a")), row(b, data.photo("b")));
        Map<String, List<String>> before = data.everything();
        for (String write : new String[] {
            "UPDATE ON expenses WHEN NEW.id = '" + original.expense.id + "'",
            "INSERT ON expenses WHEN NEW.id = '" + last.id + "'",
            "INSERT ON expense_photos WHEN NEW.expense_id = '" + last.id + "'"}) {
            data.failBefore(write);
            data.failure(request);
            assertEquals(write, before, data.everything());
            data.repair();
        }
        for (String write : new String[] {"INSERT ON expenses WHEN NEW.id = '" + b.id + "'",
            "INSERT ON expense_photos WHEN NEW.expense_id = '" + b.id + "'"}) {
            data.failBefore(write);
            data.failure(ofNew);
            assertEquals(write, before, data.everything());
            data.repair();
        }
        data.save(request);
        data.save(ofNew);
        assertEquals(120_002, data.total(data.food));
    }

    /** Requests that no screen makes. They must not change what was spent, or lose a photo. */
    @Test
    public void impossibleRequests_saveNothing() {
        StoredExpense original = bigBasket();
        Expense first = firstPart(original, 80_000);
        Expense second = part(original, "b", 40_000);
        UUID[] photos = photos(original);
        Map<String, List<String>> before = data.everything();
        for (RowsRequest request : Arrays.asList(
            splitOf(original, null, row(firstPart(original, 120_000), photos)),
            splitOf(original, null, row(first, photos), row(part(original, "b", 39_999))),
            splitOf(original, null, row(second), row(first, photos)),
            splitOf(original, null, row(first, photos[0]), row(second)),
            splitOf(original, null, row(first, photos),
                row(second.withCurrency("USD", null, null))),
            new RowsRequest(data.trip, Arrays.asList(row(first, photos), row(second)), null, true,
                original),
            data.splitOfNew(row(expense(data.food, "a", 1)), row(dollars(data.food, "b", 1, null))),
            data.splitOfNew(row(dollars(data.food, "a", 1, "85")),
                row(dollars(data.food, "b", 1, "86"))))) {
            data.failure(request);
            assertEquals(before, data.everything());
        }
    }

    // Tags

    /** TAG-23: each part has its own, and later changes of one leave the others alone. */
    @Test
    public void tagsOfTheParts() {
        StoredExpense original = data.addTagged(expense(data.food, "Bill", 100), "Goa");
        Expense second = part(original, "b", 30);
        Expense third = part(original, "c", 20);
        RowsUndo undo = data.save(splitOf(original, null,
            row(firstPart(original, 50), named("Goa", "New")), row(second, named("new")),
            row(third)));
        assertEquals(Arrays.asList("Goa", "New"), data.tagsOf(original.expense.id));
        assertEquals(Collections.singletonList("New"), data.tagsOf(second.id));
        assertTrue(data.tagsOf(third.id).isEmpty());
        assertEquals(data.stored(original.expense.id), undo.after);
        assertEquals(Arrays.asList("Goa", "New"), data.allTags());

        Await.<Boolean>result(c -> data.repository.updateExpense(data.stored(second.id).expense,
            Collections.emptyList(), named("Other"), c));
        assertEquals(Arrays.asList("Goa", "New"), data.tagsOf(original.expense.id));
        assertTrue(data.tagsOf(third.id).isEmpty());
    }

    /** A request that says nothing of tags leaves those of the original. */
    @Test
    public void withoutTagsInTheRequest_theOriginalKeepsThem() {
        StoredExpense original = data.addTagged(expense(data.food, "Bill", 100), "Goa");
        RowsRequest request = splitOf(original, null, row(firstPart(original, 60)),
            row(part(original, "b", 40)));
        RowsUndo undo = data.save(request);
        assertEquals(Collections.singletonList("Goa"), data.tagsOf(original.expense.id));
        assertEquals(undo.after, data.save(request).after); // asked again, after the app was closed
    }

    @Test
    public void tagsChangedMeanwhile_refuseTheSplit() {
        StoredExpense original = data.addTagged(expense(data.food, "Bill", 100), "Goa");
        Await.<Boolean>result(c -> data.repository.updateExpense(
            original.expense, Collections.emptyList(), named("Goa", "Work"), c));
        assertEquals(RowsResult.Status.ORIGINAL_CHANGED, data.answer(splitOf(original, null,
            row(firstPart(original, 60)), row(part(original, "b", 40)))).status);
    }

    /** What the screen hears if it asks again is what it heard, or would have heard, at first. */
    @Test
    public void savedAlready_withTagsThatWereNew() {
        StoredExpense original = data.addTagged(expense(data.food, "Bill", 100), "Goa");
        RowsRequest request = splitOf(original, null,
            row(firstPart(original, 60), named("New", "goa")),
            row(part(original, "b", 40), named("New")));
        RowsUndo undo = data.save(request);
        RowsResult again = Await.result(c -> data.repository.findSavedRows(request, c));
        assertEquals(undo.after, again.undo.after);
        assertTrue(data.undo(again.undo));
        assertEquals(original, data.stored(original.expense.id));
    }

    /** UPD-4: the state of a screen of version 12 says nothing of tags. */
    @Test
    public void storedExpense_inTheStateOfAScreen() {
        StoredExpense original = data.addTagged(expense(data.food, "Bill", 100), "Goa", "Work");
        assertEquals(original, StoredExpense.fromBundle(original.toBundle()));
        Bundle old = original.toBundle();
        old.remove("tag_ids");
        assertEquals(new StoredExpense(original.expense, original.photoIds),
            StoredExpense.fromBundle(old));
    }
}
