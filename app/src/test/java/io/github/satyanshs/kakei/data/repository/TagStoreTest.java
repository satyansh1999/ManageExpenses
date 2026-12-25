package io.github.satyanshs.kakei.data.repository;

import static io.github.satyanshs.kakei.testing.RowsData.expense;
import static io.github.satyanshs.kakei.testing.RowsData.named;
import static io.github.satyanshs.kakei.testing.RowsData.row;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

import io.github.satyanshs.kakei.data.model.Expense;
import io.github.satyanshs.kakei.data.model.ExpenseTag;
import io.github.satyanshs.kakei.data.model.Tag;
import io.github.satyanshs.kakei.logic.search.SearchFilter;
import io.github.satyanshs.kakei.logic.search.SortOrder;
import io.github.satyanshs.kakei.logic.tags.TagInput;
import io.github.satyanshs.kakei.logic.tags.TagNames;
import io.github.satyanshs.kakei.testing.Await;
import io.github.satyanshs.kakei.testing.RowsData;

/** The tags of one expense, and of several rows that are saved together. */
@RunWith(AndroidJUnit4.class)
public class TagStoreTest {
    @Rule public final RowsData data = new RowsData();

    private static final String[] ELEVEN =
        {"a", "b", "c", "d", "e", "f", "g", "h", "i", "j", "k"};

    private boolean update(Expense expense, List<TagInput> tags) {
        return Await.<Boolean>result(c -> data.repository.updateExpense(
            expense, Collections.emptyList(), tags, c));
    }

    private Exception failure(Expense expense, List<TagInput> tags) {
        return Await.error(c -> data.repository.updateExpense(
            expense, Collections.emptyList(), tags, RowsData.as(c)));
    }

    /** An expense with eleven tags, as only a file can bring one. */
    private Expense withEleven() {
        Expense e = data.add(expense(data.food, "many", 1)).expense;
        List<Tag> tags = new ArrayList<>();
        List<ExpenseTag> links = new ArrayList<>();
        for (String name : ELEVEN) {
            tags.add(new Tag(UUID.randomUUID(), name));
            links.add(new ExpenseTag(e.id, tags.get(tags.size() - 1).id));
        }
        data.database.tagDao().insert(tags);
        data.database.tagDao().insertOfExpenses(links);
        return e;
    }

    /** Example B; TAG-2, 3 and 10. */
    @Test
    public void typedNames_findTheirTag_orMakeOne() {
        data.addTagged(expense(data.food, "x", 1), "Goa", "Café");
        UUID goa = data.tag("Goa");
        Expense e = expense(data.food, "y", 2);
        data.addTagged(e, "#goa", " cafe", "  Road \u00A0 trip ");
        assertEquals(Arrays.asList("cafe", "Goa", "Road trip"), data.tagsOf(e.id));
        assertEquals(Arrays.asList("cafe", "Café", "Goa", "Road trip"), data.allTags());
        assertEquals(goa, data.tag("GOA"));
    }

    @Test
    public void sameTagTwice_isThereOnce() {
        Expense e = data.addTagged(expense(data.food, "x", 1), "Goa", "GOA", "New", "new").expense;
        assertEquals(Arrays.asList("Goa", "New"), data.tagsOf(e.id));
        List<TagInput> twice = new ArrayList<>(named("goa"));
        twice.add(TagInput.existing(data.tag("Goa")));
        assertTrue(update(e, twice));
        assertEquals(Collections.singletonList("Goa"), data.tagsOf(e.id));
        assertEquals("the other one stays, unused", Arrays.asList("Goa", "New"), data.allTags());
    }

    @Test
    public void emptyName_isNoTag_andOthersAreRefused() {
        Expense e = data.addTagged(expense(data.food, "x", 1), "Goa").expense;
        assertTrue(update(e, named(" # ", "Goa")));
        assertEquals(Collections.singletonList("Goa"), data.allTags());
        Map<String, List<String>> before = data.everything();
        for (String name : new String[] {"a,b", "a;b", "1234567890123456789012345678901"}) {
            assertTrue(failure(e.withNote("changed"), named("New", name))
                instanceof IllegalArgumentException);
            assertEquals(name, before, data.everything());
        }
    }

    /** TAG-13: it is not made again. */
    @Test
    public void tagDeletedMeanwhile_isLeftOut() {
        Expense e = data.addTagged(expense(data.food, "x", 1), "Goa", "Work").expense;
        List<TagInput> chosen =
            TagInput.existing(Arrays.asList(data.tag("Goa"), data.tag("Work")));
        data.database.tagDao().delete(data.tag("Goa"));
        assertTrue(update(e, chosen));
        assertEquals(Collections.singletonList("Work"), data.tagsOf(e.id));
        assertEquals(Collections.singletonList("Work"), data.allTags());
    }

    /** TAG-5. */
    @Test
    public void elevenTags() {
        Expense e = data.addTagged(
            expense(data.food, "x", 1), Arrays.copyOf(ELEVEN, 10)).expense;
        assertEquals(10, data.tagsOf(e.id).size());
        Map<String, List<String>> before = data.everything();
        assertTrue(failure(e, named(ELEVEN)) instanceof IllegalArgumentException);
        assertTrue(Await.error(c -> data.repository.addExpense(expense(data.food, "new", 1),
            Collections.emptyList(), named(ELEVEN), RowsData.as(c)))
            instanceof IllegalArgumentException);
        assertEquals(before, data.everything());
    }

    /** They stay, also on what is made from the expense, but there can be no more. */
    @Test
    public void elevenTagsFromAFile() {
        Expense e = withEleven();
        assertTrue(update(e.withNote("saved"), named(ELEVEN)));
        assertEquals(11, data.tagsOf(e.id).size());
        List<TagInput> chosen = TagInput.existing(data.database.tagDao().of(e.id));

        Expense duplicate = expense(data.food, "duplicate", 1);
        assertTrue(Await.<Boolean>result(c -> data.repository.addExpense(
            duplicate, Collections.emptyList(), chosen, c)));
        assertEquals(11, data.tagsOf(duplicate.id).size());

        List<TagInput> other = new ArrayList<>(chosen.subList(0, 10));
        other.addAll(named("other"));
        assertTrue("as many as before", update(e, other));
        other.addAll(named("one more"));
        assertTrue(failure(e, other) instanceof IllegalArgumentException);
        assertTrue(update(e, chosen.subList(0, 9)));
        assertTrue(failure(e, chosen) instanceof IllegalArgumentException);
        assertTrue(update(e, chosen.subList(1, 11)));
        assertEquals(10, data.tagsOf(e.id).size());
    }

    /** TAG-11: what is not saved leaves no tag. */
    @Test
    public void groupOrExpenseGone_addsNoTag() {
        assertTrue(!Await.<Boolean>result(c -> data.repository.addExpense(
            expense(UUID.randomUUID(), "x", 1), Collections.emptyList(), named("Goa"), c)));
        assertTrue(!update(expense(data.food, "x", 1), named("Goa")));
        assertTrue(data.allTags().isEmpty());
    }

    /** After Android closed the app, the editor saves once more what is there already. */
    @Test
    public void savingANewExpenseTwice_leavesTheLastTags() {
        Expense e = expense(data.food, "x", 1);
        data.addTagged(e, "Goa", "Work");
        data.addTagged(e, "Goa", "Fun");
        assertEquals(Arrays.asList("Fun", "Goa"), data.tagsOf(e.id));
        data.addTagged(e);
        assertTrue(data.tagsOf(e.id).isEmpty());
        assertEquals(1, data.dao.allExpenses().size());
    }

    @Test
    public void aWriteThatFails_changesNothing() {
        Expense e = data.addTagged(expense(data.food, "x", 1), "Goa").expense;
        Map<String, List<String>> before = data.everything();
        for (String write : new String[] {"INSERT ON tags", "INSERT ON expense_tags",
            "DELETE ON expense_tags"}) {
            data.failBefore(write);
            failure(e.withNote("changed"), named("Goa", "New"));
            assertEquals(write, before, data.everything());
            data.repair();
        }
    }

    /** TAG-22: each row has its own; one that is new in two rows is made once. */
    @Test
    public void severalRows() {
        data.addTagged(expense(data.food, "x", 1), "Work");
        Expense a = expense(data.food, "a", 1);
        Expense b = expense(data.food, "b", 2);
        Expense c = expense(data.food, "c", 3);
        RowsRequest request = data.plain(null, row(a, named("Trip", "work")),
            row(b, named("TRIP")), row(c, named()));
        RowsUndo undo = data.save(request);
        assertEquals(Arrays.asList("Trip", "Work"), data.tagsOf(a.id));
        assertEquals(Collections.singletonList("Trip"), data.tagsOf(b.id));
        assertTrue(data.tagsOf(c.id).isEmpty());
        assertEquals(Arrays.asList("Trip", "Work"), data.allTags());
        Map<String, List<String>> before = data.everything();
        data.save(request);
        assertEquals("saving twice", before, data.everything());

        assertTrue(data.undo(undo));
        assertEquals("in the trash", Arrays.asList("Trip", "Work"), data.tagsOf(a.id));
        assertTrue(Await.<Boolean>result(data.repository::emptyTrash));
        assertEquals("TAG-33", Arrays.asList("Trip", "Work"), data.allTags());
    }

    /** Hidden at once, but only deleted when nothing can bring them back. */
    @Test
    public void tagsThatNothingHas_areHidden_thenDeleted() {
        Expense e = data.addTagged(expense(data.food, "x", 1), "Goa", "Searched", "Fun").expense;
        Expense trashed = data.addTagged(expense(data.food, "y", 1), "Trash").expense;
        Await.<SavedSearchResult>result(c -> data.repository.addSavedSearch("s", SearchFilter.ALL
            .withTags(Collections.singletonList(data.tag("Searched")), false),
            SortOrder.NEWEST_FIRST, false, c));
        assertTrue(update(e, named("Fun")));
        UndoToken undo = Await.result(c -> data.repository.deleteExpenses(Collections.singletonList(trashed.id), c));
        assertEquals(1, Await.value(data.repository.getTags(), tags -> tags.all().size() == 1)
            .all().size());
        data.repository.deleteUnusedTags();
        assertTrue(update(e, named("Fun"))); // waits for it
        assertEquals(Arrays.asList("Fun", "Searched", "Trash"), data.allTags());
        assertTrue(Await.<Boolean>result(c -> data.repository.undo(undo, c)));
        Await.value(data.repository.getTags(), tags -> tags.all().size() == 2);
    }

    @Test
    public void rowsThatCannotBeSaved_addNoTag() {
        Map<String, List<String>> before = data.everything();
        data.failBefore("INSERT ON expense_tags");
        data.failure(data.plain(null, row(expense(data.food, "a", 1), named("Trip"))));
        data.repair();
        data.failure(data.plain(null, row(expense(data.food, "a", 1), named("Trip")),
            row(expense(data.food, "b", 1), named(ELEVEN))));
        assertEquals(before, data.everything());
    }

    /** Whatever is typed: never two tags of the same name. */
    @Test
    public void randomNames_giveNoTwoTagsOfTheSameName() {
        String[] names = {"goa", "Goa", "#GOA", " goa ", "cafe", "Café", "Cafe\u0301", "CAFÉ",
            "Road trip", "road\u00A0 trip", "C#", "c#"};
        Random random = new Random(13);
        List<Expense> expenses = new ArrayList<>();
        for (int i = 0; i < 60; i++) {
            List<String> typed = new ArrayList<>();
            for (int n = random.nextInt(5); n > 0; n--) typed.add(names[random.nextInt(names.length)]);
            boolean isNew = expenses.isEmpty() || random.nextBoolean();
            Expense e = isNew ? expense(data.food, "x" + i, 1)
                : expenses.get(random.nextInt(expenses.size()));
            if (isNew) expenses.add(e);
            data.addTagged(e, typed.toArray(new String[0]));
            Set<String> expected = new HashSet<>();
            for (String name : typed) expected.add(TagNames.key(name));
            Set<String> actual = new HashSet<>();
            for (String name : data.tagsOf(e.id)) actual.add(TagNames.key(name));
            assertEquals(expected, actual);
        }
        assertEquals(5, data.allTags().size());
    }
}
