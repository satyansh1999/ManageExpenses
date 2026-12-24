package androidsamples.java.ManageExpenses.data.repository;

import static androidsamples.java.ManageExpenses.testing.RowsData.DAY;
import static androidsamples.java.ManageExpenses.testing.RowsData.GROCERIES;
import static androidsamples.java.ManageExpenses.testing.RowsData.HEALTH;
import static androidsamples.java.ManageExpenses.testing.RowsData.expense;
import static androidsamples.java.ManageExpenses.testing.RowsData.firstPart;
import static androidsamples.java.ManageExpenses.testing.RowsData.named;
import static androidsamples.java.ManageExpenses.testing.RowsData.part;
import static androidsamples.java.ManageExpenses.testing.RowsData.row;
import static androidsamples.java.ManageExpenses.testing.RowsData.splitOf;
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
import androidsamples.java.ManageExpenses.data.model.StoredExpense;
import androidsamples.java.ManageExpenses.data.model.TrashItem;
import androidsamples.java.ManageExpenses.testing.Await;
import androidsamples.java.ManageExpenses.testing.RowsData;

/** Undo after saving several rows or a split: exactly what was there before is there again. */
@RunWith(AndroidJUnit4.class)
public class UndoRowsTest {
    @Rule public final RowsData data = new RowsData();

    /** An expense with a value in every column: from dollars, a part of an older split. */
    private StoredExpense full() {
        Expense e = new Expense(UUID.randomUUID(), data.food, "Tool", DAY, 1_000, GROCERIES,
            BuiltInLabels.NEED, null, "a note", "USD", "83.25", "INR", 83_250, UUID.randomUUID());
        data.add(e, data.photo("one"), data.photo("two"));
        data.saveRate("USD", "86");
        assertEquals(e, data.stored(e.id).expense);
        return data.stored(e.id);
    }

    private RowsRequest splitOfFull(StoredExpense original) {
        Expense first = new Expense(original.expense.id, data.food, "Other", DAY.plusDays(3), 600,
            HEALTH, null, null, "other").withCurrency("USD", null, null);
        return splitOf(original, data.photo("receipt"),
            withReceipt(first, original.photoIds.get(0), original.photoIds.get(1), data.photo("new")),
            withReceipt(part(original, "b", 300), data.photo("b")), row(part(original, "c", 100)));
    }

    /** All that the trash has, by table, without the rest. */
    private Map<String, List<String>> withoutTheTrash() {
        Await.<Boolean>result(data.repository::emptyTrash);
        return data.everything();
    }

    @Test
    public void addedRows_goToTheTrash_withNotesAndPhotos() {
        StoredExpense other = data.add(expense(data.food, "other", 7));
        Expense a = expense(data.food, "a", 1).withNote("note");
        Expense b = expense(data.food, "b", 2).withCurrency("USD", "85", "INR");
        RowsUndo undo = data.save(data.plain(data.photo("receipt"),
            withReceipt(a, data.photo("a")), typedRate(b)));
        assertTrue(data.undo(undo));

        assertEquals(Collections.singletonList(other.expense), data.dao.allExpenses());
        assertTrue(data.isInTrash(a.id) && data.isInTrash(b.id));
        assertEquals(data.now, data.dao.findExpenseOrTrash(a.id).trashedAt);
        assertEquals("note", data.dao.findExpenseOrTrash(a.id).note);
        assertEquals(Arrays.asList("a", "receipt"), data.photosOf(a.id));
        assertEquals("a rate that was learned stays", "85", data.latestRate("USD"));
        // They can be brought back, and then a second undo would find them.
        for (TrashItem item : Await.value(data.repository.getTrash())) {
            assertTrue(Await.<RestoreResult>result(c -> data.repository.restore(item, c)).restored);
        }
        assertEquals(3, data.dao.allExpenses().size());
    }

    /** ROW-29: as they are then; and what is in the trash already keeps its date. */
    @Test
    public void editedMovedAndDeletedRows() {
        Expense a = expense(data.food, "a", 1);
        Expense b = expense(data.food, "b", 2);
        Expense c = expense(data.food, "c", 3);
        Expense d = expense(data.food, "d", 4);
        RowsUndo undo = data.save(data.plain(null, row(a), row(b), row(c), row(d)));
        Await.<Boolean>result(done -> data.repository.updateExpense(a.withNote("edited"), done));
        Await.<Boolean>result(done -> data.repository.moveExpenses(
            Collections.singletonList(b.id), data.trip, done));
        data.delete(c.id);
        data.delete(d.id);
        TrashItem forGood = Await.value(data.repository.getTrash()).stream()
            .filter(i -> i.id.equals(d.id)).findFirst().get();
        Await.<Boolean>result(done -> data.repository.deleteForGood(forGood, done));
        LocalDateTime deleted = data.now;
        data.now = data.now.plusSeconds(5);
        assertTrue(data.undo(undo));
        assertTrue(data.dao.allExpenses().isEmpty());
        assertEquals("edited", data.dao.findExpenseOrTrash(a.id).note);
        assertEquals(data.trip, data.dao.findExpenseOrTrash(b.id).groupId);
        assertEquals(deleted, data.dao.findExpenseOrTrash(c.id).trashedAt);
        assertNull(data.dao.findExpenseOrTrash(d.id));
        // Twice is as once.
        Map<String, List<String>> before = data.everything();
        data.now = data.now.plusSeconds(1);
        assertTrue(data.undo(undo));
        assertEquals(before, data.everything());
    }

    /** With the whole group in the trash, the rows are there too, and come back with it. */
    @Test
    public void groupDeletedMeanwhile() {
        Expense a = expense(data.food, "a", 1);
        RowsUndo undo = data.save(data.plain(null, row(a)));
        Await.<UndoToken>result(c -> data.repository.deleteGroup(data.food, c));
        Map<String, List<String>> before = data.everything();
        assertTrue(data.undo(undo));
        assertEquals(before, data.everything());
    }

    /** SPLIT-23: every column, the photos in their order, and all other tables. */
    @Test
    public void splitExpense_isExactlyAsBefore() {
        StoredExpense original = full();
        Map<String, List<String>> before = data.everything();
        RowsUndo undo = data.save(splitOfFull(original));
        assertTrue(!original.equals(data.stored(original.expense.id)));
        assertTrue(data.undo(undo));
        assertEquals(original, data.stored(original.expense.id));
        assertEquals(Arrays.asList("one", "two"), data.photosOf(original.expense.id));
        for (UUID id : undo.addedIds) assertTrue(data.isInTrash(id));
        assertEquals("and no file is left over", before, withoutTheTrash());
    }

    @Test
    public void ordinaryExpense_hasNoLinkAgain() {
        StoredExpense original = data.add(expense(data.food, "Tea", 500));
        Map<String, List<String>> before = data.everything();
        RowsRequest request = splitOf(original, null, row(firstPart(original, 200)),
            row(part(original, "b", 300)));
        assertTrue(data.undo(data.save(request)));
        assertEquals(before, withoutTheTrash());
        // And it can be split again.
        data.save(splitOf(data.stored(original.expense.id), null, row(firstPart(original, 100)),
            row(part(original, "b", 400))));
        assertEquals(500, data.total(data.food));
    }

    @Test
    public void splitOfANewExpense_goesToTheTrash() {
        Expense a = expense(data.food, "a", 1);
        Expense b = expense(data.food, "b", 2);
        assertTrue(data.undo(data.save(data.splitOfNew(row(a), row(b)))));
        assertTrue(data.isInTrash(a.id) && data.isInTrash(b.id));
    }

    /** Parts that were edited go to the trash; only the original decides whether an undo is possible. */
    @Test
    public void editedPart_doesNotStopTheUndo() {
        StoredExpense original = full();
        RowsUndo undo = data.save(splitOfFull(original));
        UUID part = undo.addedIds.get(0);
        Await.<Boolean>result(c -> data.repository.updateExpense(
            data.stored(part).expense.withNote("edited"), c));
        Await.<Boolean>result(c -> data.repository.moveExpenses(
            Collections.singletonList(part), data.trip, c));
        assertTrue(data.undo(undo));
        assertEquals(original, data.stored(original.expense.id));
        assertTrue(data.isInTrash(part));
    }

    /** Whatever happened to the original meanwhile: nothing at all changes. */
    @Test
    public void originalChangedSince_changesNothing() {
        List<Changed> changes = new ArrayList<>();
        changes.add(e -> Await.<Boolean>result(c -> data.repository.updateExpense(
            e.expense.withNote("changed"), c)));
        changes.add(e -> Await.<Boolean>result(c -> data.repository.updateExpense(e.expense,
            e.photoIds.subList(1, e.photoIds.size()), c)));
        changes.add(e -> Await.<Boolean>result(c -> data.repository.moveExpenses(
            Collections.singletonList(e.expense.id), data.trip, c)));
        changes.add(e -> Await.<Integer>result(c -> data.repository.setLabels(
            Collections.singletonList(e.expense.id), LabelChange.NONE.category(null), c)));
        changes.add(e -> data.save(splitOf(e, null,
            row(firstPart(e, 1), e.photoIds.toArray(new UUID[0])), row(part(e, "x", 599)))));
        changes.add(e -> Await.<Boolean>result(c -> data.repository.changeCurrency("USD", "80", c)));
        changes.add(e -> data.delete(e.expense.id));
        for (int i = 0; i < changes.size(); i++) {
            StoredExpense original = full();
            RowsUndo undo = data.save(splitOfFull(original));
            changes.get(i).to(undo.after);
            Map<String, List<String>> before = data.everything();
            assertTrue("change " + i, !data.undo(undo));
            assertEquals("change " + i, before, data.everything());
            if (data.latestRate("INR").equals("1")) continue;
            assertTrue(Await.<Boolean>result(c -> data.repository.changeCurrency("INR", null, c)));
        }
    }

    private interface Changed {
        void to(StoredExpense expense);
    }

    /**
     * A new currency of the app can leave the worth of the first part as it was, but not that of the
     * whole: 0.01 stays 0.01 at a rate of 0.9.
     */
    @Test
    public void anotherCurrencyOfTheApp_isNoticedEvenIfThePartIsWorthTheSame() {
        StoredExpense original = data.add(
            expense(data.food, "a", 100_000).withCurrency("USD", "1", "INR"));
        RowsUndo undo = data.save(splitOf(original, null, row(firstPart(original, 1)),
            row(part(original, "b", 99_999))));
        assertTrue(Await.<Boolean>result(c -> data.repository.changeCurrency("EUR", "1.1", c)));
        assertEquals(undo.after, data.stored(original.expense.id));
        Map<String, List<String>> before = data.everything();
        assertTrue(!data.undo(undo));
        assertEquals(before, data.everything());
    }

    @Test
    public void categoryAndTypeDeletedSince_becomeNotSet() {
        StoredExpense original = full();
        RowsUndo undo = data.save(splitOfFull(original));
        Await.<Integer>result(c -> data.repository.deleteCategory(GROCERIES, c));
        Await.<Integer>result(c -> data.repository.deleteType(BuiltInLabels.NEED, c));
        assertTrue(data.undo(undo));
        assertEquals(original.expense.withLabels(null, null),
            data.stored(original.expense.id).expense);
    }

    @Test
    public void aWriteThatFails_changesNothing() {
        StoredExpense original = full();
        RowsUndo undo = data.save(splitOfFull(original));
        Map<String, List<String>> before = data.everything();
        UUID last = undo.addedIds.get(1);
        for (String write : new String[] {"UPDATE ON expenses WHEN NEW.id = '" + last + "'",
            "INSERT ON expense_photos", "UPDATE ON expenses WHEN NEW.id = '" + original.expense.id
            + "'"}) {
            data.failBefore(write);
            Await.error(c -> data.repository.undoRows(undo, RowsData.as(c)));
            assertEquals(write, before, data.everything());
            data.repair();
        }
        assertTrue(data.undo(undo));
        assertEquals(original, data.stored(original.expense.id));
    }

    /** TAG-23: exactly the old tags, and those that were new stay in the app, unused (TAG-33). */
    @Test
    public void tagsOfTheOriginal_areAsBefore() {
        StoredExpense original = data.addTagged(expense(data.food, "Bill", 100), "Goa", "Work");
        RowsUndo undo = data.save(splitOf(original, null,
            row(firstPart(original, 60), named("Work", "New")),
            row(part(original, "b", 40), named("Goa"))));
        assertTrue(!original.equals(data.stored(original.expense.id)));
        assertTrue(data.undo(undo));
        assertEquals(original, data.stored(original.expense.id));
        assertEquals(Arrays.asList("Goa", "New", "Work"), data.allTags());
        assertEquals("a part keeps them in the trash", Collections.singletonList("Goa"),
            data.tagsOf(undo.addedIds.get(0)));
    }

    @Test
    public void tagsChangedSince_changeNothing() {
        StoredExpense original = data.addTagged(expense(data.food, "Bill", 100), "Goa");
        RowsUndo undo = data.save(splitOf(original, null,
            row(firstPart(original, 60)), row(part(original, "b", 40))));
        Await.<Boolean>result(c -> data.repository.updateExpense(undo.after.expense,
            Collections.emptyList(), named("Goa", "Work"), c));
        Map<String, List<String>> before = data.everything();
        assertTrue(!data.undo(undo));
        assertEquals(before, data.everything());
    }

    /** One that the first part did not have any more, so that it is as the split has left it. */
    @Test
    public void tagDeletedSince_doesNotComeBack() {
        StoredExpense original = data.addTagged(expense(data.food, "Bill", 100), "Goa", "Work");
        RowsUndo undo = data.save(splitOf(original, null,
            row(firstPart(original, 60), named("Work")), row(part(original, "b", 40), named())));
        data.database.tagDao().delete(data.tag("Goa"));
        assertTrue(data.undo(undo));
        assertEquals(Collections.singletonList("Work"), data.tagsOf(original.expense.id));
        assertEquals(Collections.singletonList("Work"), data.allTags());
    }
}
