package androidsamples.java.ManageExpenses.data.repository;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;

import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

import androidsamples.java.ManageExpenses.data.database.ExpenseDatabase;
import androidsamples.java.ManageExpenses.data.model.SavedSearch;
import androidsamples.java.ManageExpenses.data.repository.SavedSearchResult.Status;
import androidsamples.java.ManageExpenses.logic.search.SearchContent;
import androidsamples.java.ManageExpenses.logic.search.SearchFilter;
import androidsamples.java.ManageExpenses.logic.search.SortOrder;
import androidsamples.java.ManageExpenses.testing.Await;

/** Saving, replacing, renaming, ordering and deleting searches (SAVE-7 to SAVE-10, SAVE-17 to 19). */
@RunWith(AndroidJUnit4.class)
public class SearchStoreTest {
    private static final SearchFilter GOA = SearchFilter.ALL.withText("goa");
    private static final SearchFilter TEA = SearchFilter.ALL.withText("tea");
    private static final String FIFTY = String.join("", Collections.nCopies(50, "x"));

    private ExpenseDatabase mDatabase;
    private ExpenseRepository mRepository;

    @Before
    public void open() {
        Context context = ApplicationProvider.getApplicationContext();
        mDatabase = ExpenseDatabase.builder(context, null).allowMainThreadQueries().build();
        mRepository = new ExpenseRepository(
            context, mDatabase, () -> LocalDateTime.of(2026, 12, 24, 12, 0));
    }

    @After
    public void close() {
        mDatabase.close();
    }

    private SavedSearchResult add(String name, SearchFilter filter, boolean replaces) {
        return Await.result(callback -> mRepository.addSavedSearch(
            name, filter, SortOrder.OLDEST_FIRST, replaces, callback));
    }

    private SavedSearch added(String name) {
        SavedSearchResult result = add(name, GOA, false);
        assertTrue(name, result.isSaved());
        return result.search;
    }

    private SavedSearchResult rename(SavedSearch search, String name) {
        return Await.result(callback -> mRepository.renameSavedSearch(search.id, name, callback));
    }

    private void order(UUID... ids) {
        assertTrue(Await.<Boolean>result(
            callback -> mRepository.orderSavedSearches(List.of(ids), callback)));
    }

    private List<SavedSearch> all() {
        return mDatabase.savedSearchDao().all();
    }

    private List<String> names() {
        List<String> names = new ArrayList<>();
        for (SavedSearch search : all()) names.add(search.name);
        return names;
    }

    private static SearchContent content(SavedSearch search) {
        return SearchContent.read(search.content);
    }

    @Test
    public void newOnes_goToTheEnd_withACleanName() {
        SavedSearch goa = added("  Goa \u00A0 trip ");
        assertEquals("Goa trip", goa.name);
        assertEquals(GOA, content(goa).filter);
        assertEquals(SortOrder.OLDEST_FIRST, content(goa).order);
        added("#work; \uD83C\uDF34, Café");
        assertEquals(List.of("Goa trip", "#work; \uD83C\uDF34, Café"), names());
        assertEquals("what is returned is what is stored", goa, all().get(0));
        // Also after a restore that has left gaps.
        mDatabase.savedSearchDao().insert(List.of(
            new SavedSearch(UUID.randomUUID(), "Far", 70, goa.content)));
        added("Last");
        assertEquals(71, all().get(3).position);
    }

    @Test
    public void names_haveOneToFiftyCharacters() {
        for (String name : new String[] {"", "  ", "\u00A0"}) {
            assertEquals(Status.NAME_MISSING, add(name, GOA, false).status);
            assertEquals(Status.NAME_MISSING, add(name, GOA, true).status);
        }
        assertEquals(Status.NAME_TOO_LONG, add(FIFTY + "x", GOA, false).status);
        assertTrue(all().isEmpty());
        SavedSearch longest = added(" " + FIFTY + " ");
        assertEquals(Status.NAME_MISSING, rename(longest, " ").status);
        assertEquals(Status.NAME_TOO_LONG, rename(longest, FIFTY + "y").status);
        assertEquals(List.of(FIFTY), names());
    }

    @Test
    public void sameName_isReplacedOnlyIfAsked_andKeepsItsPlace() {
        SavedSearch goa = added("Goa");
        added("Work");
        SavedSearchResult taken = add(" GOA", TEA, false);
        assertEquals(Status.NAME_TAKEN, taken.status);
        assertEquals(goa, taken.search);
        assertEquals("nothing has changed", GOA, content(all().get(0)).filter);
        SavedSearchResult replaced = add(" GOA", TEA, true);
        assertTrue(replaced.isSaved());
        assertEquals(goa.id, replaced.search.id);
        assertEquals(List.of("GOA", "Work"), names());
        assertEquals(TEA, content(all().get(0)).filter);
        // Without one of that name there is nothing to replace.
        assertTrue(add("Goa 2", TEA, true).isSaved());
        assertEquals(List.of("GOA", "Work", "Goa 2"), names());
    }

    @Test
    public void fifty_areTheMost_butReplacingAndUpdatingWork() {
        for (int i = 1; i <= 50; i++) added("Search " + i);
        SavedSearchResult result = add("One more", TEA, false);
        assertEquals(Status.TOO_MANY, result.status);
        assertNull(result.search);
        assertEquals(Status.TOO_MANY, add("One more", TEA, true).status);
        assertEquals(Status.NAME_TAKEN, add("search 7", TEA, false).status);
        assertTrue(add("search 7", TEA, true).isSaved());
        SavedSearch first = all().get(0);
        assertTrue(Await.<SavedSearchResult>result(callback -> mRepository.updateSavedSearch(
            first.id, TEA, SortOrder.LARGEST_FIRST, callback)).isSaved());
        assertEquals(50, all().size());
        assertTrue(rename(first, "First").isSaved());
        assertTrue(Await.<Boolean>result(
            callback -> mRepository.deleteSavedSearch(first.id, callback)));
        assertTrue(add("One more", TEA, false).isSaved());
    }

    @Test
    public void update_changesOnlyWhatIsSearched() {
        added("Goa");
        SavedSearch work = added("Work");
        SavedSearchResult result = Await.result(callback -> mRepository.updateSavedSearch(
            work.id, TEA, SortOrder.LARGEST_FIRST, callback));
        assertTrue(result.isSaved());
        assertEquals(result.search, all().get(1));
        assertEquals("Work", result.search.name);
        assertEquals(1, result.search.position);
        assertEquals(TEA, content(result.search).filter);
        assertEquals(SortOrder.LARGEST_FIRST, content(result.search).order);
    }

    @Test
    public void rename_refusesTheNameOfAnother_butCapitalLettersCanChange() {
        SavedSearch goa = added("Goa");
        SavedSearch work = added("Work");
        SavedSearchResult taken = rename(work, "goa ");
        assertEquals(Status.NAME_TAKEN, taken.status);
        assertEquals(goa, taken.search);
        assertEquals(List.of("Goa", "Work"), names());
        assertTrue(rename(work, "WORK").isSaved());
        assertTrue(rename(goa, "Goa").isSaved());
        assertEquals(List.of("Goa", "WORK"), names());
        assertEquals("what it searches for stays", work.content, all().get(1).content);
    }

    /** A restore can make "Name (2)" of a name that is as long as allowed. */
    @Test
    public void nameThatIsTooLongAlready_canStay() {
        SavedSearch search = new SavedSearch(UUID.randomUUID(), FIFTY + " (2)", 0, "{}");
        mDatabase.savedSearchDao().insert(List.of(search));
        assertTrue(rename(search, FIFTY + " (2)").isSaved());
        assertEquals(Status.NAME_TOO_LONG, rename(search, FIFTY + " (3)").status);
    }

    @Test
    public void whatIsGone_isSaid() {
        SavedSearch goa = added("Goa");
        assertTrue(Await.<Boolean>result(
            callback -> mRepository.deleteSavedSearch(goa.id, callback)));
        assertFalse(Await.<Boolean>result(
            callback -> mRepository.deleteSavedSearch(goa.id, callback)));
        assertEquals(Status.GONE, rename(goa, "Goa 2").status);
        assertEquals(Status.GONE, Await.<SavedSearchResult>result(callback ->
            mRepository.updateSavedSearch(goa.id, TEA, SortOrder.NEWEST_FIRST, callback)).status);
        assertTrue(all().isEmpty());
    }

    @Test
    public void order_takesEachOnce_andTheRestAtTheEnd() {
        SavedSearch a = added("a");
        SavedSearch b = added("b");
        SavedSearch c = added("c");
        SavedSearch d = added("d");
        order(d.id, b.id, UUID.randomUUID(), d.id);
        assertEquals(List.of("d", "b", "a", "c"), names());
        order(a.id, b.id, c.id, d.id);
        assertEquals(List.of("a", "b", "c", "d"), names());
        order();
        assertEquals(List.of(a, b, c, d), all());
        added("e");
        assertEquals("e", names().get(4));
    }

    @Test
    public void suggestedName_isFree_andNotTooLong() {
        assertEquals("Goa, This month", SearchStore.freeName(" Goa,  This month", all()));
        added("goa");
        assertEquals("Goa (2)", SearchStore.freeName("Goa", all()));
        added("Goa (2)");
        assertEquals("Goa (3)", SearchStore.freeName("Goa", all()));
        String cut = SearchStore.freeName(FIFTY + FIFTY, all());
        assertEquals(FIFTY, cut);
        added(cut);
        assertEquals(FIFTY.substring(4) + " (2)", SearchStore.freeName(FIFTY + FIFTY, all()));
        // Neither half an emoji nor a space at the end.
        assertEquals(FIFTY.substring(1),
            SearchStore.freeName(FIFTY.substring(1) + "\uD83C\uDF34", all()));
        assertEquals(FIFTY.substring(1), SearchStore.freeName(FIFTY.substring(1) + " y", all()));
    }
}
