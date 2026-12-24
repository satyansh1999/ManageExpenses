package androidsamples.java.ManageExpenses.data.repository;

import static androidsamples.java.ManageExpenses.testing.RowsData.expense;
import static androidsamples.java.ManageExpenses.testing.RowsData.named;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import androidsamples.java.ManageExpenses.data.model.Expense;
import androidsamples.java.ManageExpenses.data.model.RecurringRule;
import androidsamples.java.ManageExpenses.data.model.SavedSearch;
import androidsamples.java.ManageExpenses.data.model.Tag;
import androidsamples.java.ManageExpenses.data.model.TagUses;
import androidsamples.java.ManageExpenses.data.model.TrashItem;
import androidsamples.java.ManageExpenses.logic.search.SearchContent;
import androidsamples.java.ManageExpenses.logic.search.SearchFilter;
import androidsamples.java.ManageExpenses.logic.search.SortOrder;
import androidsamples.java.ManageExpenses.testing.Await;
import androidsamples.java.ManageExpenses.testing.RowsData;

/** Renaming, merging, counting and deleting tags (TAG-34 to 38), with example E. */
@RunWith(AndroidJUnit4.class)
public class TagMergeTest {
    @Rule public final RowsData data = new RowsData();
    private Expense mFlight;
    private Expense mHotel;
    private Expense mTaxi;
    private Expense mLunch;
    private Expense mDinner;
    private Expense mSouvenir;
    private UUID mGoa;
    private UUID mWork;

    @Before
    public void add() {
        mFlight = add("Flight", 500_000, "Goa", "Work");
        mHotel = add("Hotel", 800_000, "Goa");
        mTaxi = add("Taxi", 40_000, "Work");
        mLunch = add("Lunch", 25_000);
        mDinner = add("Dinner", 90_000, "Goa");
        mSouvenir = add("Souvenir", 70_000, "Goa");
        data.delete(mSouvenir.id);
        mGoa = data.tag("Goa");
        mWork = data.tag("Work");
    }

    private Expense add(String title, long amount, String... tags) {
        return data.addTagged(expense(data.food, title, amount), tags).expense;
    }

    private RecurringRule rule(String... tags) {
        RecurringRule rule = RecurringRule.create("Rent", 1, null, null, null, data.food,
            RecurringRule.Unit.MONTH, 1, LocalDate.of(2027, 1, 1), null);
        Await.<RecurringResult>result(c -> data.repository.addRule(rule, named(tags), c));
        return rule;
    }

    private UUID search(String name, Collection<UUID> tags, boolean all) {
        SavedSearch search = new SavedSearch(UUID.randomUUID(), name, 0, SearchContent.write(
            SearchFilter.ALL.withText("x").withTags(tags, all), SortOrder.LARGEST_FIRST));
        data.database.savedSearchDao().insert(Collections.singletonList(search));
        return search.id;
    }

    private SearchFilter filterOf(UUID search) {
        return SearchContent.read(data.database.savedSearchDao().find(search).content).filter;
    }

    private TagResult rename(UUID id, String name) {
        return Await.result(c -> data.repository.renameTag(id, name, c));
    }

    private boolean merge(UUID from, UUID into) {
        return Await.<Boolean>result(c -> data.repository.mergeTags(from, into, c));
    }

    private String uses(UUID id) {
        TagUses uses = Await.result(c -> data.repository.countTag(id, c));
        return uses.expenses + " " + uses.inTrash + " " + uses.recurring + " " + uses.searches;
    }

    // Renaming

    /** TAG-34: the id stays, so everything that has the tag follows. */
    @Test
    public void rename_isEverywhere() {
        TagResult result = rename(mGoa, " #Goa  2026 ");
        assertTrue(result.isSaved());
        assertEquals(new Tag(mGoa, "Goa 2026"), result.tag);
        assertEquals(Arrays.asList("Goa 2026", "Work"), data.tagsOf(mFlight.id));
        assertEquals(Collections.singletonList("Goa 2026"), data.tagsOf(mSouvenir.id));
        assertEquals(TagResult.Status.SAVED, rename(mGoa, "GOA 2026").status);
        assertEquals(Arrays.asList("GOA 2026", "Work"), data.allTags());
        assertEquals("another tag", TagResult.Status.SAVED, rename(mGoa, "Wörk").status);
    }

    @Test
    public void namesThatAreRefused_changeNothing() {
        Map<String, List<String>> before = data.everything();
        assertEquals(TagResult.Status.NAME_MISSING, rename(mGoa, " # ").status);
        assertEquals(TagResult.Status.NAME_TOO_LONG,
            rename(mGoa, "1234567890123456789012345678901").status);
        assertEquals(TagResult.Status.NAME_NOT_ALLOWED, rename(mGoa, "Goa, Work").status);
        assertEquals(TagResult.Status.NAME_NOT_ALLOWED, rename(mGoa, "Goa;").status);
        TagResult taken = rename(mGoa, "work");
        assertEquals(TagResult.Status.NAME_TAKEN, taken.status);
        assertEquals(new Tag(mWork, "Work"), taken.tag);
        TagResult gone = rename(UUID.randomUUID(), "work");
        assertEquals(TagResult.Status.GONE, gone.status);
        assertNull(gone.tag);
        assertEquals(before, data.everything());
    }

    // Merging

    @Test
    public void exampleE_merge() {
        UUID search = search("Trip", Arrays.asList(mGoa, mWork), true);
        assertEquals("3 1 0 1", uses(mGoa));
        assertTrue(merge(mGoa, mWork));

        assertEquals(Collections.singletonList("Work"), data.allTags());
        for (Expense e : Arrays.asList(mFlight, mHotel, mTaxi, mDinner, mSouvenir)) {
            assertEquals(e.title, Collections.singletonList("Work"), data.tagsOf(e.id));
        }
        assertTrue(data.tagsOf(mLunch.id).isEmpty());
        assertEquals("4 1 0 1", uses(mWork));
        long total = 0;
        for (Expense e : data.dao.allExpenses()) {
            if (!data.tagsOf(e.id).isEmpty()) total += e.amountMinor;
        }
        assertEquals(1_430_000, total);

        TrashItem souvenir = Await.value(data.repository.getTrash()).get(0);
        Await.<RestoreResult>result(c -> data.repository.restore(souvenir, c));
        assertEquals("5 0 0 1", uses(mWork));

        SavedSearch saved = data.database.savedSearchDao().find(search);
        assertEquals("Trip", saved.name);
        SearchContent content = SearchContent.read(saved.content);
        assertEquals(SearchFilter.ALL.withText("x").withTags(Collections.singleton(mWork), false),
            content.filter);
        assertEquals(SortOrder.LARGEST_FIRST, content.order);
    }

    /** SAVE-25, and nothing changes in searches without the tag, or that cannot be read. */
    @Test
    public void merge_inRecurringExpensesAndSavedSearches() {
        RecurringRule both = rule("Goa", "Work");
        RecurringRule one = rule("Goa");
        UUID any = search("any", Arrays.asList(mGoa, SearchFilter.NOT_SET), false);
        UUID other = search("other", Collections.singleton(mWork), false);
        SavedSearch damaged = new SavedSearch(UUID.randomUUID(), "damaged", 7,
            "{\"tags\":[5,\"" + mGoa + "\"],\"later\":{\"a\":1}}");
        SavedSearch broken = new SavedSearch(UUID.randomUUID(), "broken", 8, "{" + mGoa);
        data.database.savedSearchDao().insert(Arrays.asList(damaged, broken));
        SavedSearch otherBefore = data.database.savedSearchDao().find(other);
        assertEquals("3 1 2 2", uses(mGoa));

        assertTrue(merge(mGoa, mWork));
        for (RecurringRule rule : Arrays.asList(both, one)) {
            assertEquals(
                Collections.singletonList(mWork), data.database.tagDao().ofRule(rule.id));
        }
        assertEquals(SearchFilter.ALL.withText("x")
            .withTags(Arrays.asList(mWork, SearchFilter.NOT_SET), false), filterOf(any));
        assertEquals(otherBefore, data.database.savedSearchDao().find(other));
        assertEquals("{\"tags\":[5,\"" + mWork + "\"],\"later\":{\"a\":1}}",
            data.database.savedSearchDao().find(damaged.id).content);
        assertEquals(broken, data.database.savedSearchDao().find(broken.id));
    }

    @Test
    public void mergeThatIsNotPossible_changesNothing() {
        Map<String, List<String>> before = data.everything();
        assertTrue(!merge(mGoa, mGoa));
        assertTrue(!merge(mGoa, UUID.randomUUID()));
        assertTrue(!merge(UUID.randomUUID(), mGoa));
        assertEquals(before, data.everything());
    }

    @Test
    public void mergeThatFails_changesNothing() {
        rule("Goa");
        search("Trip", Arrays.asList(mGoa, mWork), true);
        Map<String, List<String>> before = data.everything();
        for (String write : new String[] {"INSERT ON expense_tags", "INSERT ON rule_tags",
            "UPDATE ON saved_searches", "DELETE ON tags"}) {
            data.failBefore(write);
            Await.error(c -> data.repository.mergeTags(mGoa, mWork, RowsData.as(c)));
            assertEquals(write, before, data.everything());
            data.repair();
        }
    }

    // Deleting

    /** TAG-37 and 38, SAVE-22: expenses stay as they are, and a saved search keeps the tag. */
    @Test
    public void delete() {
        RecurringRule rule = rule("Goa", "Work");
        search("Trip", Arrays.asList(mGoa, mWork), true);
        Map<String, List<String>> before = data.everything();
        assertEquals("3 1 1 1", uses(mGoa));
        assertTrue(Await.<Boolean>result(c -> data.repository.deleteTag(mGoa, c)));
        assertTrue(!Await.<Boolean>result(c -> data.repository.deleteTag(mGoa, c)));

        assertEquals(Collections.singletonList("Work"), data.allTags());
        assertEquals(Collections.singletonList("Work"), data.tagsOf(mFlight.id));
        assertEquals(Collections.singletonList(mWork), data.database.tagDao().ofRule(rule.id));
        Map<String, List<String>> after = data.everything();
        for (String table : before.keySet()) {
            if (!table.equals("tags") && !table.endsWith("_tags")) {
                assertEquals(table, before.get(table), after.get(table));
            }
        }
        TrashItem souvenir = Await.value(data.repository.getTrash()).get(0);
        Await.<RestoreResult>result(c -> data.repository.restore(souvenir, c));
        assertTrue(data.tagsOf(mSouvenir.id).isEmpty());
        assertEquals("0 0 0 1", uses(mGoa));
        assertEquals("a new one of this name is another one", Collections.singletonList("Goa"),
            data.tagsOf(add("New", 1, "Goa").id));
        assertTrue(!data.tag("Goa").equals(mGoa));
    }
}
