package androidsamples.java.ManageExpenses.data.repository;

import static androidsamples.java.ManageExpenses.testing.RowsData.expense;
import static androidsamples.java.ManageExpenses.testing.RowsData.named;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import androidsamples.java.ManageExpenses.data.model.Expense;
import androidsamples.java.ManageExpenses.data.model.ExpenseTag;
import androidsamples.java.ManageExpenses.data.model.Tag;
import androidsamples.java.ManageExpenses.logic.tags.TagInput;
import androidsamples.java.ManageExpenses.testing.Await;
import androidsamples.java.ManageExpenses.testing.RowsData;

/** Changing the tags of several expenses at once, and taking it back (TAG-27 to 31). */
@RunWith(AndroidJUnit4.class)
public class TagsOfSeveralTest {
    @Rule public final RowsData data = new RowsData();

    private Expense add(String title, String... tags) {
        return data.addTagged(expense(data.food, title, 1), tags).expense;
    }

    private static List<UUID> ids(Expense... expenses) {
        List<UUID> ids = new ArrayList<>();
        for (Expense e : expenses) ids.add(e.id);
        return ids;
    }

    private TagsChanged change(List<UUID> ids, List<TagInput> added, UUID... removed) {
        TagChange change = new TagChange(added, Arrays.asList(removed));
        return Await.result(c -> data.repository.changeTags(ids, change, c));
    }

    private boolean undo(TagsChanged changed) {
        return Await.<Boolean>result(c -> data.repository.undoTags(changed, c));
    }

    private String tagsOf(Expense e) {
        return data.tagsOf(e.id).toString();
    }

    @Test
    public void exampleD() {
        Expense a = add("a", "Goa");
        Expense b = add("b", "Goa", "Work");
        Expense c = add("c");
        List<UUID> all = ids(a, b, c);
        Map<UUID, Integer> counts = Await.result(r -> data.repository.countTagsAmong(all, r));
        assertEquals(1, (int) counts.get(data.tag("Work")));
        assertEquals(2, (int) counts.get(data.tag("Goa")));

        TagsChanged changed = change(all, named("Trip"), data.tag("Work"));
        assertEquals(3, changed.count());
        assertEquals(0, changed.full);
        assertEquals("[Goa, Trip] [Goa, Trip] [Trip]",
            tagsOf(a) + " " + tagsOf(b) + " " + tagsOf(c));
        TagsChanged goa =
            change(all, Collections.singletonList(TagInput.existing(data.tag("Goa"))));
        assertEquals(1, goa.count());
        assertEquals("[Goa, Trip]", tagsOf(c));

        assertTrue(undo(goa));
        assertEquals("[Trip]", tagsOf(c));
        assertTrue(undo(changed));
        assertEquals("[Goa] [Goa, Work] []", tagsOf(a) + " " + tagsOf(b) + " " + tagsOf(c));
        assertEquals("the new one stays, unused", "[Goa, Trip, Work]", data.allTags().toString());
    }

    /** TAG-29: nothing else, also not the category and type, and no other expense. */
    @Test
    public void nothingElseChanges() {
        Expense a = add("a", "Goa");
        add("other", "Goa");
        Map<String, List<String>> before = data.everything();
        TagsChanged changed = change(ids(a), named("goa"), data.tag("Goa"));
        assertEquals("added wins, so nothing changes", 0, changed.count());
        assertEquals(before, data.everything());
        changed = change(ids(a), named(), data.tag("Goa"));
        Map<String, List<String>> after = data.everything();
        after.put("expense_tags", before.get("expense_tags"));
        assertEquals(before, after);
        assertTrue(undo(changed));
        assertEquals(before, data.everything());
    }

    /** TAG-30: entirely as it is, so that it also keeps what would be removed. */
    @Test
    public void expenseThatWouldHaveTooMany() {
        String[] ten = {"a", "b", "c", "d", "e", "f", "g", "h", "i", "j"};
        Expense full = add("full", ten);
        Expense other = add("other", "a");
        TagsChanged changed = change(ids(full, other), named("New", "Newer"), data.tag("a"));
        assertEquals(1, changed.count());
        assertEquals(1, changed.full);
        assertEquals(Arrays.asList(ten), data.tagsOf(full.id));
        assertEquals("[New, Newer]", tagsOf(other));
        // One out and one in is possible.
        changed = change(ids(full), named("New"), data.tag("a"));
        assertEquals(1, changed.count());
        assertEquals(10, data.tagsOf(full.id).size());

        changed = change(ids(full), named("Never"));
        assertEquals(0, changed.count());
        assertEquals(1, changed.full);
        assertTrue("TAG-11", !data.allTags().contains("Never"));
    }

    /** From a file it can have more: taking some off is always possible. */
    @Test
    public void expenseWithElevenTags_canLoseSome() {
        Expense e = add("x", "a", "b", "c", "d", "e", "f", "g", "h", "i", "j");
        Tag eleventh = new Tag(UUID.randomUUID(), "k");
        data.database.tagDao().insert(Collections.singletonList(eleventh));
        data.database.tagDao().insertOfExpenses(
            Collections.singletonList(new ExpenseTag(e.id, eleventh.id)));
        TagsChanged changed = change(ids(e), named("l"), data.tag("a"));
        assertEquals("as many as before", 1, changed.count());
        assertEquals(1, change(ids(e), named("m")).full);
        assertTrue(undo(changed));
        assertEquals(11, data.tagsOf(e.id).size());
    }

    @Test
    public void deletedMeanwhile_isIgnored() {
        Expense a = add("a", "Goa");
        Expense trashed = add("trashed", "Goa");
        data.delete(trashed.id);
        UUID goa = data.tag("Goa");
        TagsChanged changed = change(
            Arrays.asList(a.id, a.id, trashed.id, UUID.randomUUID()), named("New"), goa);
        assertEquals(1, changed.count());
        assertEquals("[Goa]", tagsOf(trashed));
        // A tag that is gone is not made again, neither now nor by Undo.
        assertTrue(Await.<Boolean>result(c -> data.repository.deleteTag(goa, c)));
        assertEquals(0,
            change(ids(a), Collections.singletonList(TagInput.existing(goa))).count());
        assertTrue(undo(changed));
        assertEquals("[]", tagsOf(a));
        assertEquals("[New]", data.allTags().toString());
    }

    @Test
    public void undo_afterTheExpensesWereDeleted() {
        Expense a = add("a", "Goa");
        Expense b = add("b", "Goa");
        TagsChanged changed = change(ids(a, b), named(), data.tag("Goa"));
        data.delete(a.id);
        assertTrue(undo(changed));
        assertEquals("in the trash, too", "[Goa]", tagsOf(a));
        Await.<Boolean>result(data.repository::emptyTrash);
        assertTrue(!undo(changed));
        assertEquals("[Goa]", tagsOf(b));
    }

    /** TAG-31, with a failure at one of the last of them. */
    @Test
    public void fiveThousandExpenses_allOrNothing() {
        List<Expense> expenses = new ArrayList<>();
        for (int i = 0; i < 5_000; i++) expenses.add(expense(data.food, "x" + i, 1));
        data.dao.insertExpenses(expenses);
        Expense first = data.addTagged(expenses.get(0), "Goa").expense;
        Expense last = data.addTagged(expenses.get(4_999), "Goa", "Work").expense;
        List<UUID> ids = ids(expenses.toArray(new Expense[0]));
        TagChange change = new TagChange(named("New"), Collections.singleton(data.tag("Work")));

        Map<String, List<String>> before = data.everything();
        data.failBefore("INSERT ON expense_tags WHEN NEW.expense_id = '" + last.id + "'");
        Await.error(c -> data.repository.changeTags(ids, change, RowsData.as(c)));
        data.repair();
        assertEquals(before, data.everything());

        TagsChanged changed = Await.result(c -> data.repository.changeTags(ids, change, c));
        assertEquals(5_000, changed.count());
        assertEquals("[Goa, New]", tagsOf(first));
        assertEquals("[Goa, New]", tagsOf(last));
        assertEquals("[New]", tagsOf(expenses.get(2_500)));
        assertTrue(undo(changed));
        assertEquals(before.get("expense_tags"), data.everything().get("expense_tags"));
    }

    /** FIL-13: open lists hear of it. */
    @Test
    public void listsFollow() {
        Expense a = add("a", "Goa");
        change(ids(a), named("New"), data.tag("Goa"));
        UUID added = data.tag("New");
        Await.value(data.repository.getExpenseItems(data.food),
            items -> items.get(0).tagIds().equals(Collections.singletonList(added)));
    }
}
