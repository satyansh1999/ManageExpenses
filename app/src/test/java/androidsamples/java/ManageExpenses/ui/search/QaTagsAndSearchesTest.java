package androidsamples.java.ManageExpenses.ui.search;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.text.Spanned;
import android.text.style.StyleSpan;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.TextView;

import androidx.fragment.app.Fragment;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.RecyclerView;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.junit.runner.RunWith;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;
import java.util.UUID;

import androidsamples.java.ManageExpenses.MainActivity;
import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.data.backup.BackupResult;
import androidsamples.java.ManageExpenses.data.database.ExpenseDatabase;
import androidsamples.java.ManageExpenses.data.model.Expense;
import androidsamples.java.ManageExpenses.data.model.ExpenseItem;
import androidsamples.java.ManageExpenses.data.model.RecurringRule;
import androidsamples.java.ManageExpenses.data.model.SavedSearch;
import androidsamples.java.ManageExpenses.data.repository.ExpenseRepository;
import androidsamples.java.ManageExpenses.data.repository.RecurringResult;
import androidsamples.java.ManageExpenses.data.repository.RowsRequest;
import androidsamples.java.ManageExpenses.data.repository.RowsResult;
import androidsamples.java.ManageExpenses.data.repository.SavedSearchResult;
import androidsamples.java.ManageExpenses.data.repository.TagResult;
import androidsamples.java.ManageExpenses.data.repository.UndoToken;
import androidsamples.java.ManageExpenses.logic.search.SearchContent;
import androidsamples.java.ManageExpenses.logic.search.SearchFilter;
import androidsamples.java.ManageExpenses.logic.search.SearchResult;
import androidsamples.java.ManageExpenses.logic.search.SortOrder;
import androidsamples.java.ManageExpenses.logic.tags.TagInput;
import androidsamples.java.ManageExpenses.logic.tags.Tags;
import androidsamples.java.ManageExpenses.logic.time.Period;
import androidsamples.java.ManageExpenses.testing.Await;
import androidsamples.java.ManageExpenses.testing.Screens;
import androidsamples.java.ManageExpenses.testing.Taps;
import androidsamples.java.ManageExpenses.ui.common.Ui;
import androidsamples.java.ManageExpenses.ui.expenses.ExpensesViewModel;
import androidsamples.java.ManageExpenses.ui.expenses.TagsSheet;
import androidsamples.java.ManageExpenses.ui.groups.GroupsFragmentDirections;

/** Where tags, the filter, saved searches and the selection of several expenses of v13 meet. */
@RunWith(AndroidJUnit4.class)
public class QaTagsAndSearchesTest {
    @Rule public final Screens screens = new Screens();
    @Rule public final TemporaryFolder folder = new TemporaryFolder();

    private LocalDateTime mNow = LocalDateTime.of(2026, 12, 24, 12, 0);
    private ExpenseDatabase mDatabase;
    private ExpenseRepository mRepository;
    private MainActivity mActivity;
    private UUID mHome;

    @Before
    public void startEmpty() {
        useNewApp();
        mHome = Screens.addGroup("Home");
    }

    private void useNewApp() {
        Context app = ApplicationProvider.getApplicationContext();
        mDatabase = ExpenseDatabase.builder(app, null).allowMainThreadQueries().build();
        mRepository = new ExpenseRepository(app, mDatabase, () -> mNow);
        ExpenseRepository.setInstance(mRepository);
    }

    // Data

    private Expense expense(String title, long amount, int day) {
        return new Expense(UUID.randomUUID(), mHome, title,
            LocalDate.of(2026, 12, day).atTime(9, 0), amount * 100);
    }

    /** As the editor saves it. */
    private Expense add(String title, long amount, int day, String... tags) {
        Expense expense = expense(title, amount, day);
        assertTrue(Await.<Boolean>result(
            c -> mRepository.addExpense(expense, List.of(), named(tags), c)));
        return expense;
    }

    private static List<TagInput> named(String... names) {
        List<TagInput> tags = new ArrayList<>();
        for (String name : names) tags.add(TagInput.named(name));
        return tags;
    }

    private UUID tag(String name) {
        return Tags.of(mDatabase.tagDao().all()).named(name).id;
    }

    private SearchFilter by(boolean all, String... tags) {
        List<UUID> ids = new ArrayList<>();
        for (String tag : tags) ids.add(tag(tag));
        return SearchFilter.ALL.withTags(ids, all);
    }

    /** What a search finds, by title, with the total. */
    private String found(SearchFilter filter) {
        SearchResult result = Await.value(mRepository.search(new MutableLiveData<>(filter)));
        TreeSet<String> titles = new TreeSet<>();
        for (ExpenseItem item : result.items) titles.add(item.expense.title);
        assertEquals("each once", titles.size(), result.items.size());
        return titles + " " + result.totalMinor / 100;
    }

    private SavedSearch store(String name, SearchFilter filter) {
        SavedSearchResult result = Await.result(c -> mRepository.addSavedSearch(
            name, filter, SortOrder.NEWEST_FIRST, false, c));
        assertTrue(result.isSaved());
        return result.search;
    }

    private SearchFilter stored(String name) {
        for (SavedSearch search : mDatabase.savedSearchDao().all()) {
            if (search.name.equals(name)) return SearchContent.read(search.content).filter;
        }
        throw new AssertionError(name);
    }

    // The screen

    private void openSearch() {
        mActivity = Screens.open();
        Ui.openTab(screen(), R.id.nav_search, null);
        Screens.waitUntil(() -> view(R.id.filter_group).isShown());
    }

    private Fragment screen() {
        return Screens.screen(mActivity);
    }

    private <T extends View> T view(int id) {
        Screens.settle();
        return screen().requireView().findViewById(id);
    }

    private void type(String text) {
        this.<EditText>view(R.id.text).setText(text);
        Screens.settle();
    }

    private SearchViewModel viewModel() {
        return new ViewModelProvider(screen()).get(SearchViewModel.class);
    }

    private View row(String text) {
        return Taps.rowIn(screen().requireView(), R.id.list, text);
    }

    private void waitForTitles(String... titles) {
        Screens.waitUntil(() -> titles().equals(List.of(titles)));
    }

    private List<String> titles() {
        RecyclerView list = view(R.id.list);
        List<String> shown = new ArrayList<>();
        for (int i = 0; list.isShown() && i < list.getChildCount(); i++) {
            TextView title = list.getChildAt(i).findViewById(R.id.title);
            if (title != null) shown.add(title.getText().toString());
        }
        return shown;
    }

    private String line() {
        TextView line = view(R.id.open_saved);
        return line.getContentDescription() == null
            ? line.getText().toString() : line.getContentDescription().toString();
    }

    private String chip() {
        return this.<TextView>view(R.id.filter_tag).getText().toString();
    }

    private String tagsOf(Expense expense) {
        return Tags.of(mDatabase.tagDao().all()).names(mDatabase.tagDao().of(expense.id)).toString();
    }

    // Tests

    /** SAVE-25: nobody has changed the search, and an update must not make it find nothing. */
    @Test
    public void tagMergedWhileASavedSearchWithItIsOpen() {
        add("Flight", 5000, 3, "Goa");
        add("Taxi", 400, 5, "Work");
        store("Trip", by(false, "Goa"));
        openSearch();
        row("Trip").performClick();
        waitForTitles("Flight");
        assertEquals("Trip", line());
        UUID goa = tag("Goa");
        UUID work = tag("Work");
        Ui.openTab(screen(), R.id.nav_groups, null); // on the way to the settings
        Screens.settle();
        assertTrue(Await.<Boolean>result(c -> mRepository.mergeTags(goa, work, c)));
        assertEquals("the stored one is right", by(false, "Work"), stored("Trip"));
        Ui.openTab(screen(), R.id.nav_search, null);
        Screens.waitUntil(() -> view(R.id.open_saved) != null && view(R.id.open_saved).isShown());
        Screens.settle();
        String shown = line() + " | " + chip() + " | " + titles();
        if (view(R.id.save_search).isShown()) { // what the line then offers
            view(R.id.save_search).performClick();
            Taps.choose(screen(), 0);
            assertEquals("“Trip” updated", Taps.message(mActivity));
        }
        assertEquals("Trip | Work | [Taxi, Flight] | [Flight, Taxi] 5400",
            shown + " | " + found(stored("Trip")));
    }

    private void merge(String from, String into) {
        UUID old = tag(from);
        UUID left = tag(into);
        assertTrue(Await.<Boolean>result(c -> mRepository.mergeTags(old, left, c)));
    }

    /** Only the tag is replaced, also twice in a row, and "Update" stores the other change. */
    @Test
    public void tagsMerged_whileASearchWithAnotherChangeIsOpen() {
        add("Flight", 5000, 3, "Goa", "Work");
        add("Taxi", 400, 5, "Work");
        add("Bus", 90, 6, "Trip");
        store("Trips", by(true, "Goa", "Work"));
        openSearch();
        row("Trips").performClick();
        waitForTitles("Flight");
        type("fl");
        assertEquals("Trips · Changed", line());
        Ui.openTab(screen(), R.id.nav_groups, null);
        Screens.settle();
        merge("Goa", "Work");
        merge("Work", "Trip");
        Ui.openTab(screen(), R.id.nav_search, null);
        waitForTitles("Flight");
        assertEquals("Trips · Changed | Trip", line() + " | " + chip());
        view(R.id.save_search).performClick();
        Taps.choose(screen(), 0);
        Screens.waitUntil(() -> line().equals("Trips"));
        assertEquals(by(false, "Trip").withText("fl"), stored("Trips"));
        type("");
        waitForTitles("Bus", "Taxi", "Flight");
    }

    /** The saved state still has the old tag then, and the app has forgotten all but its files. */
    @Test
    public void tagMerged_andTheProcessEnded_beforeTheReturnToTheSearch() {
        add("Flight", 5000, 3, "Goa");
        add("Taxi", 400, 5, "Work");
        store("Trip", by(false, "Goa"));
        openSearch();
        row("Trip").performClick();
        waitForTitles("Flight");
        SearchFilter old = viewModel().getFilter();
        Bundle state = Screens.leaveAndSaveState();
        merge("Goa", "Work");
        mRepository = new ExpenseRepository(
            ApplicationProvider.getApplicationContext(), mDatabase, () -> mNow);
        ExpenseRepository.setInstance(mRepository);
        mActivity = Screens.restartFrom(state);
        waitForTitles("Taxi", "Flight");
        Screens.waitUntil(() -> line().equals("Trip"));
        assertEquals("Work", chip());
        assertFalse(view(R.id.save_search).isShown());
        // Whoever stores the old filter, for example a sheet that was open all the time.
        SavedSearch trip = mDatabase.savedSearchDao().all().get(0);
        Await.<SavedSearchResult>result(
            c -> mRepository.updateSavedSearch(trip.id, old, SortOrder.NEWEST_FIRST, c));
        assertEquals(by(false, "Work"), stored("Trip"));
        assertEquals(by(false, "Work"), stored(store("Another", old).name));
    }

    @Test
    public void tagMerged_whileAGroupIsFilteredByIt() {
        add("Flight", 5000, 3, "Goa");
        add("Taxi", 400, 5, "Work");
        add("Lunch", 250, 10);
        SearchFilter goa = by(false, "Goa");
        mActivity = Screens.open();
        Ui.navigate(screen(), GroupsFragmentDirections.openGroup(mHome, "Home"));
        waitForTitles("Lunch", "Taxi", "Flight");
        new ViewModelProvider(screen()).get(ExpensesViewModel.class).setFilter(goa);
        mActivity = Screens.recreate();
        waitForTitles("Flight");
        assertEquals("Goa", chip());
        merge("Goa", "Work");
        waitForTitles("Taxi", "Flight");
        assertEquals("Work", chip());
        assertNotNull(Taps.find(screen().requireView(), "₹5,400.00"));
        mActivity = Screens.restart();
        waitForTitles("Taxi", "Flight");
        // What is deleted for good still finds nothing.
        Await.<Boolean>result(c -> mRepository.deleteTag(tag("Work"), c));
        Screens.waitUntil(() -> chip().equals("Deleted tag"));
        Screens.waitUntil(() -> titles().isEmpty());
    }

    /** All ways to give tags end in the same search, once and with the right total. */
    @Test
    public void tagsFromEverywhere_areFound_throughEditMoveTrashAndUndo() {
        Expense flight = add("Flight", 5000, 3, "#Goa", "Work");
        Expense taxi = expense("Taxi", 400, 5);
        Expense bus = expense("Bus", 90, 6);
        Await.<RowsResult>result(c -> mRepository.saveRows(new RowsRequest(mHome, List.of(
            new RowsRequest.Row(taxi, List.of(), false, false, named("goa")),
            new RowsRequest.Row(bus, List.of(), false, false, named("New", "GOA"))),
            null, false, null), c));
        RecurringRule rule = RecurringRule.create("Rent", 100_000, null, null, null,
            mHome, RecurringRule.Unit.MONTH, 1, LocalDate.of(2026, 12, 1), null);
        Await.<RecurringResult>result(c -> mRepository.addRule(rule, named("Goa", "Flat"), c));
        String all = "[Bus, Flight, Rent, Taxi] 6490";
        assertEquals(all, found(by(false, "Goa")));
        assertEquals(all, found(by(false, "Goa", "Work", "New", "Flat")));
        assertEquals(all, found(SearchFilter.ALL.withText("#goa")));
        assertEquals("[Flight] 5000", found(by(true, "Goa", "Work")));

        UUID other = Screens.addGroup("Other");
        Await.<Boolean>result(c -> mRepository.moveExpenses(List.of(flight.id, taxi.id), other, c));
        assertEquals(all, found(by(false, "Goa")));
        UndoToken token = Await.result(
            c -> mRepository.deleteExpenses(List.of(flight.id, bus.id), c));
        assertEquals("[Rent, Taxi] 1400", found(by(false, "Goa")));
        // Changes while they are in the trash reach them there.
        UUID goa = tag("Goa");
        UUID work = tag("Work");
        Await.<Boolean>result(c -> mRepository.mergeTags(goa, work, c));
        Await.<Boolean>result(c -> mRepository.undo(token, c));
        assertEquals(all, found(by(false, "Work")));
        assertEquals("[Work]", tagsOf(flight));
        assertEquals("[] 0", found(SearchFilter.ALL.withTags(List.of(goa), false)));
        assertEquals("[] 0", found(SearchFilter.ALL.withText("goa")));
    }

    /** FIL-2 on the real screen, also after the text and the name of the tag change. */
    @Test
    public void foundTag_isFirst_andMarked() {
        add("Flight", 5000, 3, "Goa", "Work");
        openSearch();
        waitForTitles("Flight");
        assertEquals("Goa, Work", tagLine().toString());
        type("#wor");
        Screens.waitUntil(() -> tagLine().toString().equals("Work, Goa"));
        assertEquals("Wor", marked());
        type("fli");
        Screens.waitUntil(() -> tagLine().toString().equals("Goa, Work"));
        assertEquals("", marked());
        type("wor");
        Screens.waitUntil(() -> marked().equals("Wor"));
        UUID work = tag("Work");
        Await.<TagResult>result(c -> mRepository.renameTag(work, "Homework", c));
        Screens.waitUntil(() -> tagLine().toString().equals("Homework, Goa"));
        assertEquals("wor", marked());
    }

    private CharSequence tagLine() {
        waitForTitles("Flight");
        return row("Flight").<TextView>findViewById(R.id.tags).getText();
    }

    private String marked() {
        CharSequence text = tagLine();
        if (!(text instanceof Spanned)) return "";
        Spanned spanned = (Spanned) text;
        for (StyleSpan span : spanned.getSpans(0, text.length(), StyleSpan.class)) {
            if (span.getStyle() == Typeface.BOLD) {
                return text.subSequence(
                    spanned.getSpanStart(span), spanned.getSpanEnd(span)).toString();
            }
        }
        return "";
    }

    /** Only what the filter still shows is changed, and what leaves the list by that comes back. */
    @Test
    public void tagsOfSeveral_behindATagFilter() {
        Expense flight = add("Flight", 5000, 3, "Goa");
        Expense hotel = add("Hotel", 8000, 4, "Goa", "Work");
        Expense taxi = add("Taxi", 400, 5, "Goa");
        openSearch();
        viewModel().setFilter(by(false, "Goa"));
        waitForTitles("Taxi", "Hotel", "Flight");
        row("Taxi").performLongClick();
        row("Hotel").performClick();
        row("Flight").performClick();
        type("t"); // the taxi, the hotel and the flight
        type("a"); // the taxi, and all others by their tag
        type("ho");
        waitForTitles("Hotel");
        type("");
        waitForTitles("Taxi", "Hotel", "Flight");
        TagsSheet.show(screen(), "selection_tags");
        Screens.waitUntil(() -> Taps.hasDialog(screen())
            && inSheet(R.id.tags_layout).isEnabled());
        assertEquals("For 1 selected expense", this.<TextView>inSheet(R.id.hint).getText().toString());
        ((ViewGroup) inSheet(R.id.tags)).getChildAt(0).performClick(); // Goa, which all have
        Screens.settle();
        Taps.twice(inSheet(R.id.save));
        waitForTitles("Taxi", "Flight");
        assertEquals("[Work]", tagsOf(hotel));
        assertEquals("[Goa]", tagsOf(taxi));
        assertEquals("[Goa]", tagsOf(flight));
        assertEquals("Tags changed for 1 expense.", Taps.message(mActivity));
        Taps.messageButton(mActivity).performClick();
        waitForTitles("Taxi", "Hotel", "Flight");
        assertEquals("[Goa, Work]", tagsOf(hotel));
    }

    private <T extends View> T inSheet(int id) {
        return Taps.dialogOf(screen()).requireView().findViewById(id);
    }

    /** SAVE-13: from the middle of a long result, by way of the list of all. */
    @Test
    public void openingAnother_startsAtTheTop() {
        for (int i = 1; i <= 24; i++) {
            add("Bus " + i, i, i, i % 2 == 0 ? new String[] {"Goa"} : new String[] {"Work"});
        }
        store("Work", by(false, "Work"));
        store("Both", by(false, "Goa", "Work"));
        openSearch();
        row("Work").performClick();
        Screens.waitUntil(() -> !titles().isEmpty() && titles().get(0).equals("Bus 23"));
        this.<RecyclerView>view(R.id.list).scrollToPosition(11);
        Screens.waitUntil(() -> titles().contains("Bus 1"));
        view(R.id.open_saved).performClick();
        Screens.waitUntil(() -> screen() instanceof SavedSearchesFragment);
        row("Both").performClick();
        Screens.waitUntil(() -> screen() instanceof SearchFragment && line().equals("Both"));
        Screens.waitUntil(() -> !titles().isEmpty() && titles().get(0).equals("Bus 24"));
    }

    /** SAVE-2, 4 and 14: saved with a double tap, and opened again by Android in the next month. */
    @Test
    public void savedThisMonth_afterTheEndOfTheProcess_inTheNextMonth() {
        add("Flight", 5000, 3, "Goa");
        openSearch();
        viewModel().setFilter(by(false, "Goa").withPeriod(Period.THIS_MONTH));
        waitForTitles("Flight");
        Taps.twice(view(R.id.save_search));
        assertEquals(1, screen().getChildFragmentManager().getFragments().size());
        Taps.twice(inSheet(R.id.save));
        Screens.waitUntil(() -> !Taps.hasDialog(screen()));
        assertEquals("This month, Goa", line());
        assertEquals(1, mDatabase.savedSearchDao().all().size());
        mNow = LocalDateTime.of(2027, 1, 2, 9, 0);
        mActivity = Screens.restart();
        Screens.waitUntil(() -> view(R.id.empty).isShown());
        assertEquals("This month, Goa", line());
        assertEquals("This month", this.<TextView>view(R.id.filter_date).getText().toString());
        assertEquals(View.GONE, view(R.id.save_search).getVisibility());
    }

    /** SAVE-27, 28 and BAK-4: the saved searches of a backup find the tags that the app has. */
    @Test
    public void restoreIntoAnAppWithTagsOfTheSameName() {
        add("Flight", 5000, 3, "Goa", "Work");
        add("Hotel", 8000, 4, "Goa");
        store("Trip", by(true, "Goa", "Work").withPeriod(Period.THIS_MONTH));
        store("Same", by(false, "Goa"));
        Uri file = Uri.fromFile(new java.io.File(folder.getRoot(), "a.mebackup"));
        char[] password = "correct horse".toCharArray();
        assertNull(Await.<BackupResult>result(
            c -> mRepository.createBackup(file, password.clone(), c)).error);

        useNewApp();
        mHome = Screens.addGroup("Mine");
        add("Lunch", 250, 10, "GOA");
        store("trip", by(false, "Goa"));
        store("same", by(false, "Goa"));
        for (int i = 0; i < 2; i++) {
            assertNull(Await.<BackupResult>result(
                c -> mRepository.restoreBackup(file, password.clone(), c)).error);
            List<String> names = new ArrayList<>();
            for (SavedSearch search : mDatabase.savedSearchDao().all()) names.add(search.name);
            assertEquals(List.of("trip", "same", "Trip (2)"), names);
            assertEquals(by(true, "Goa", "Work").withPeriod(Period.THIS_MONTH), stored("Trip (2)"));
            assertEquals("[Flight] 5000", found(stored("Trip (2)")));
            assertEquals("[Flight, Hotel, Lunch] 13250", found(stored("same")));
            assertEquals(2, mDatabase.tagDao().all().size());
        }
    }
}
