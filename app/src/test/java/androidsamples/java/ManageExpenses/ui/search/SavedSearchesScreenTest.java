package androidsamples.java.ManageExpenses.ui.search;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Rect;
import android.os.Looper;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityManager;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.EditText;
import android.widget.TextView;

import androidx.appcompat.widget.Toolbar;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.RecyclerView;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.google.android.material.textfield.TextInputLayout;

import com.google.android.material.bottomsheet.BottomSheetDialogFragment;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.util.ReflectionHelpers;

import java.io.FileOutputStream;
import java.io.IOException;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

import androidsamples.java.ManageExpenses.MainActivity;
import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.data.database.ExpenseDatabase;
import androidsamples.java.ManageExpenses.data.model.Expense;
import androidsamples.java.ManageExpenses.data.model.ExpenseTag;
import androidsamples.java.ManageExpenses.data.model.SavedSearch;
import androidsamples.java.ManageExpenses.data.model.Tag;
import androidsamples.java.ManageExpenses.data.model.TrashItem;
import androidsamples.java.ManageExpenses.data.repository.ExpenseRepository;
import androidsamples.java.ManageExpenses.data.repository.RestoreResult;
import androidsamples.java.ManageExpenses.data.repository.SavedSearchResult;
import androidsamples.java.ManageExpenses.data.repository.UndoToken;
import androidsamples.java.ManageExpenses.logic.search.SearchContent;
import androidsamples.java.ManageExpenses.logic.search.SearchFilter;
import androidsamples.java.ManageExpenses.logic.search.SortOrder;
import androidsamples.java.ManageExpenses.logic.time.Period;
import androidsamples.java.ManageExpenses.testing.Await;
import androidsamples.java.ManageExpenses.testing.RowsScreen;
import androidsamples.java.ManageExpenses.testing.ScreenScan;
import androidsamples.java.ManageExpenses.testing.Screens;
import androidsamples.java.ManageExpenses.testing.Taps;
import androidsamples.java.ManageExpenses.ui.common.Ui;
import androidsamples.java.ManageExpenses.ui.theme.ColourTheme;
import androidsamples.java.ManageExpenses.ui.theme.ThemePrefs;

/** Saved searches in the tab Search: saving, opening, changing, and the list of all. */
@RunWith(AndroidJUnit4.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class SavedSearchesScreenTest {
    private static final SearchFilter ALL = SearchFilter.ALL;

    @Rule public final Screens screens = new Screens();

    private final Tag mGoa = new Tag(UUID.randomUUID(), "Goa");
    private final Tag mWork = new Tag(UUID.randomUUID(), "Work");
    private ExpenseDatabase mDatabase;
    private ExpenseRepository mRepository;
    private LocalDateTime mNow = LocalDateTime.of(2026, 12, 24, 12, 0);
    private MainActivity mActivity;
    private UUID mHome;

    @Before
    public void addExpenses() {
        mDatabase = ExpenseDatabase.builder(app(), null).allowMainThreadQueries().build();
        mRepository = new ExpenseRepository(app(), mDatabase, () -> mNow);
        ExpenseRepository.setInstance(mRepository);
        mHome = Screens.addGroup("Home");
        mDatabase.tagDao().insert(List.of(mGoa, mWork));
        add(mHome, "Flight", 5000, LocalDate.of(2025, 3, 3), mGoa, mWork);
        add(mHome, "Hotel", 8000, LocalDate.of(2025, 3, 4), mGoa);
        add(mHome, "Lunch", 250, LocalDate.of(2025, 3, 10));
    }

    private void add(UUID group, String title, long amount, LocalDate day, Tag... tags) {
        Expense expense =
            new Expense(UUID.randomUUID(), group, title, day.atTime(9, 0), amount * 100);
        mDatabase.expenseDao().insertExpenses(List.of(expense));
        List<ExpenseTag> links = new ArrayList<>();
        for (Tag tag : tags) links.add(new ExpenseTag(expense.id, tag.id));
        mDatabase.tagDao().insertOfExpenses(links);
    }

    private SavedSearch store(String name, SearchFilter filter, SortOrder order) {
        SavedSearchResult result = Await.result(
            callback -> mRepository.addSavedSearch(name, filter, order, false, callback));
        assertTrue(result.isSaved());
        return result.search;
    }

    private SavedSearch store(String name, SearchFilter filter) {
        return store(name, filter, SortOrder.NEWEST_FIRST);
    }

    private static SearchFilter tags(boolean all, Tag... tags) {
        List<UUID> ids = new ArrayList<>();
        for (Tag tag : tags) ids.add(tag.id);
        return ALL.withTags(ids, all);
    }

    // The start of the tab

    @Test
    public void withoutAny_theStartIsAsItWas() {
        openTab();
        waitForTitles("Lunch", "Hotel", "Flight");
        assertTrue(view(R.id.latest).isShown());
        assertNull(find("Saved searches"));
        assertFalse(view(R.id.saved_line).isShown());
        type("lunch");
        waitForTitles("Lunch");
        assertEquals("Save search", saveButton());
        assertFalse(view(R.id.open_saved).isShown());
        type(" ");
        waitForTitles("Lunch", "Hotel", "Flight");
        assertFalse("nothing to save", view(R.id.saved_line).isShown());
        // An order alone cannot be saved either.
        assertTrue(viewModel().getFilter().isEmpty());
    }

    @Test
    public void theFirstFour_areAboveTheLatest() {
        store("Trip", tags(false, mGoa, mWork).withText("lunch").withPeriod(Period.THIS_MONTH)
            .withAmounts(100_000L, null, "INR"), SortOrder.LARGEST_FIRST);
        openTab();
        waitForRow("Trip");
        assertEquals(List.of("Saved searches", "Trip", "Edit saved searches", "Latest expenses",
            "Lunch", "Hotel", "Flight"), startRows());
        assertFalse("its heading is in the list now", view(R.id.latest).isShown());
        assertEquals("“lunch” · This month · Any of Goa, Work · At least ₹1,000.00 · Largest first",
            finds("Trip"));
        assertEquals("Trip, saved search, " + finds("Trip"), description(row("Trip")));
        AccessibilityNodeInfo info = row("Trip").createAccessibilityNodeInfo();
        assertTrue(actions(info).contains("open"));
        for (String heading : new String[] {"Saved searches", "Latest expenses"}) {
            assertTrue(ViewCompat.isAccessibilityHeading(Objects.requireNonNull(find(heading))));
        }
        for (int i = 2; i <= 12; i++) store("Search " + i, ALL.withText("" + i));
        Screens.waitUntil(() -> find("All saved searches (12)") != null);
        assertEquals(List.of("Saved searches", "Trip", "Search 2", "Search 3", "Search 4",
            "All saved searches (12)", "Latest expenses"), startRows().subList(0, 7));
    }

    @Test
    public void withoutExpenses_theSectionStays() {
        Await.<UndoToken>result(callback -> mRepository.deleteGroup(mHome, callback));
        store("Trip", tags(false, mGoa));
        openTab();
        waitForRow("Trip");
        assertEquals(List.of("Saved searches", "Trip", "Edit saved searches"), startRows());
        assertFalse(view(R.id.empty).isShown());
        row("Trip").performClick();
        Screens.waitUntil(() -> view(R.id.empty).isShown());
        assertNotNull(find("Nothing found"));
    }

    @Test
    public void whileExpensesAreSelected_theRowsAreOff() {
        store("Trip", tags(false, mGoa));
        openTab();
        waitForRow("Trip");
        row("Lunch").performLongClick();
        Screens.settle();
        assertFalse(row("Trip").isEnabled());
        assertFalse(find("Edit saved searches").isEnabled());
        mActivity = Screens.recreate();
        waitForRow("Trip");
        assertFalse(row("Trip").isEnabled());
        row("Lunch").performClick();
        Screens.settle();
        assertTrue(row("Trip").isEnabled());
    }

    // Saving

    @Test
    public void saving_suggestsAName_andMakesItTheOpenOne() {
        openTab();
        type(" lunch ");
        apply(viewModel().getFilter().withPeriod(Period.THIS_YEAR).withTags(List.of(mGoa.id), false));
        saveClick();
        EditText name = inSheet(R.id.name);
        assertEquals("lunch, This year, Goa", name.getText().toString());
        assertEquals("selected", 0, name.getSelectionStart());
        assertEquals(name.length(), name.getSelectionEnd());
        assertEquals("“lunch” · This year · Goa", text(inSheet(R.id.finds)));
        assertEquals("“This year” always means the current year.", text(inSheet(R.id.note)));
        name.setText("  ");
        press(R.id.save);
        Screens.waitUntil(() -> "Enter a name".contentEquals(error()));
        name.setText(String.join("", java.util.Collections.nCopies(51, "x")));
        press(R.id.save);
        Screens.waitUntil(() -> "Use at most 50 characters".contentEquals(error()));
        name.setText(" My  lunch");
        mActivity = Screens.recreate();
        assertEquals(" My  lunch", text(inSheet(R.id.name)));
        heardSoFar();
        press(R.id.save);
        Screens.waitUntil(() -> !Taps.hasDialog(screen()));
        waitForLine("My lunch", null);
        assertTrue(heardSoFar().contains("Saved as My lunch"));
        SearchContent stored = SearchContent.read(all().get(0).content);
        assertEquals("lunch", stored.filter.text());
        assertEquals("what is on the screen stays", " lunch ", text(view(R.id.text)));
        type("lunch");
        waitForLine("My lunch", null);
    }

    @Test
    public void aNameThatIsTaken_isReplacedOnlyAfterAQuestion() {
        SavedSearch goa = store("Goa", tags(false, mGoa));
        store("Other", ALL.withText("x"));
        openTab();
        apply(tags(true, mGoa, mWork));
        saveClick();
        assertEquals("All of 2 tags", text(inSheet(R.id.name)));
        this.<EditText>inSheet(R.id.name).setText("GOA");
        press(R.id.save);
        Fragment sheet = Taps.dialogOf(screen());
        Screens.waitUntil(() -> Taps.hasDialog(sheet));
        assertEquals("nothing yet", goa, all().get(0));
        mActivity = Screens.recreate();
        Taps.confirm(Taps.dialogOf(screen()));
        waitForLine("GOA", null);
        assertEquals(2, all().size());
        assertEquals("in its place", goa.id, all().get(0).id);
        assertEquals("GOA", all().get(0).name);
        assertEquals(tags(true, mGoa, mWork), SearchContent.read(all().get(0).content).filter);
        // The suggestion is free from the start.
        apply(tags(true, mGoa, mWork).withText("other"));
        apply(ALL.withText("other"));
        saveClick();
        Taps.choose(screen(), 1);
        assertEquals("other (2)", text(inSheet(R.id.name)));
        press(R.id.cancel);
        assertEquals(2, all().size());
    }

    @Test
    public void withFifty_thereIsAMessageInsteadOfTheSheet() {
        for (int i = 1; i <= 50; i++) store("Search " + i, ALL.withText("x" + i));
        openTab();
        apply(ALL.withText("lunch"));
        saveClick();
        assertEquals("There can be up to 50 saved searches. Delete one first.",
            Taps.message(mActivity));
        assertFalse(Taps.hasDialog(screen()));
        Taps.messageButton(mActivity).performClick();
        Screens.waitUntil(() -> screen() instanceof SavedSearchesFragment);
        openFromList("Search 1");
        // Updating still works.
        type("y");
        waitForLine("Search 1 · Changed", "Save…");
        update();
        waitForLine("Search 1", null);
        assertEquals(ALL.withText("y"), SearchContent.read(all().get(0).content).filter);
    }

    // Opening and changing

    @Test
    public void opening_replacesTextFiltersAndOrder() {
        store("Trip", tags(false, mGoa).withText("t"), SortOrder.OLDEST_FIRST);
        store("Lunches", ALL.withText("lunch"));
        openTab();
        waitForRow("Trip");
        view(R.id.text).requestFocus();
        row("Trip").performClick();
        waitForTitles("Flight", "Hotel");
        assertEquals("t", text(view(R.id.text)));
        assertFalse(view(R.id.text).isFocused());
        assertEquals(SortOrder.OLDEST_FIRST, viewModel().getOrder());
        assertNotNull(find("₹13,000.00"));
        waitForLine("Trip", null);
        assertNull("the section has gone", find("Edit saved searches"));

        // Another one, from the list of all, without a question about the change.
        type("fl");
        waitForLine("Trip · Changed", "Save…");
        openList();
        openFromList("Lunches");
        waitForTitles("Lunch");
        waitForLine("Lunches", null);
        assertEquals(SortOrder.NEWEST_FIRST, viewModel().getOrder());
        assertFalse(view(R.id.text).isFocused());
        openList();
        openFromList("Trip");
        waitForTitles("Flight", "Hotel");
        assertEquals("the stored text", "t", text(view(R.id.text)));
    }

    @Test
    public void changed_untilAllIsPutBack() {
        store("Trip", tags(false, mGoa));
        openTab();
        waitForRow("Trip");
        row("Trip").performClick();
        waitForTitles("Hotel", "Flight");
        waitForLine("Trip", null);
        type("flight");
        waitForLine("Trip · Changed", "Save…");
        type("  ");
        waitForLine("Trip", null);
        sort(SortOrder.OLDEST_FIRST);
        waitForTitles("Flight", "Hotel");
        waitForLine("Trip · Changed", "Save…");
        sort(SortOrder.NEWEST_FIRST);
        waitForLine("Trip", null);
        // The same days, but not the same meaning.
        apply(tags(false, mGoa).withPeriod(Period.THIS_YEAR));
        waitForLine("Trip · Changed", "Save…");
        // Opening it again gives the stored state.
        openList();
        openFromList("Trip");
        waitForLine("Trip", null);
        assertEquals(tags(false, mGoa), viewModel().getFilter());
        assertEquals("nothing was stored", tags(false, mGoa),
            SearchContent.read(all().get(0).content).filter);
    }

    @Test
    public void saveChanges_updates_orMakesANewOne() {
        store("Trip", tags(false, mGoa));
        openTab();
        waitForRow("Trip");
        row("Trip").performClick();
        type("fl");
        waitForLine("Trip · Changed", "Save…");
        update();
        waitForLine("Trip", null);
        assertEquals("“Trip” updated", Taps.message(mActivity));
        assertEquals(tags(false, mGoa).withText("fl"), SearchContent.read(all().get(0).content).filter);
        type("ho");
        waitForLine("Trip · Changed", "Save…");
        saveClick();
        assertEquals("Save as a new one", Taps.options(screen()).getAdapter().getItem(1));
        Taps.choose(screen(), 1);
        this.<EditText>inSheet(R.id.name).setText("Hotels");
        press(R.id.save);
        waitForLine("Hotels", null);
        assertEquals("the old one stays", tags(false, mGoa).withText("fl"),
            SearchContent.read(all().get(0).content).filter);
        assertEquals("Hotels", all().get(1).name);
    }

    @Test
    public void itIsNotOpenAnyMore_whenNothingIsSearched_orWhenItIsDeleted() {
        SavedSearch trip = store("Trip", tags(false, mGoa).withText("fl"));
        openTab();
        waitForRow("Trip");
        row("Trip").performClick();
        waitForTitles("Flight");
        mDatabase.savedSearchDao().delete(trip.id);
        Screens.waitUntil(() -> "Save search".equals(saveButton()));
        waitForTitles("Flight");
        assertFalse(view(R.id.open_saved).isShown());

        SavedSearch other = store("Lunches", ALL.withText("lunch"));
        openAgain(other);
        waitForLine("Lunches", null);
        type("");
        waitForRow("Lunches");
        type("lunch");
        waitForLine("Saved searches", "Save search");
    }

    /** As a visit to the list of all, where it is deleted. */
    @Test
    public void deletedInTheList_itsResultsStay() {
        store("Trip", tags(false, mGoa));
        openTab();
        waitForRow("Trip");
        row("Trip").performClick();
        waitForTitles("Hotel", "Flight");
        openList();
        unfold("Trip").findViewById(R.id.delete).performClick();
        assertEquals(1, all().size());
        mActivity = Screens.recreate();
        Taps.confirm(screen());
        Screens.waitUntil(() -> view(R.id.empty).isShown());
        assertNotNull(find("No saved searches"));
        back();
        waitForTitles("Hotel", "Flight");
        assertEquals("Save search", saveButton());
        assertFalse(view(R.id.open_saved).isShown());
    }

    @Test
    public void theOpenOne_survivesRotation_otherTabs_andTheEndOfTheProcess() {
        store("Trip", tags(false, mGoa), SortOrder.OLDEST_FIRST);
        openTab();
        waitForRow("Trip");
        row("Trip").performClick();
        waitForTitles("Flight", "Hotel");
        mActivity = Screens.recreate();
        waitForLine("Trip", null);
        type("fl");
        mActivity = Screens.restart();
        waitForTitles("Flight");
        waitForLine("Trip · Changed", "Save…");
        type("");
        Ui.openTab(screen(), R.id.nav_groups, null);
        Screens.settle();
        Ui.openTab(screen(), R.id.nav_search, null);
        waitForTitles("Flight", "Hotel");
        waitForLine("Trip", null);
        // Also below the list of all.
        openList();
        mActivity = Screens.restart();
        waitForRow("Trip");
        openFromList("Trip");
        waitForLine("Trip", null);
        waitForTitles("Flight", "Hotel");
    }

    // What changes around it

    /** Example G. */
    @Test
    public void dates_moveOn_andThatIsNoChange() {
        add(mHome, "Train", 700, LocalDate.of(2026, 12, 20), mGoa);
        SearchFilter goa = tags(false, mGoa);
        store("This", goa.withPeriod(Period.THIS_MONTH));
        store("Last", goa.withPeriod(Period.LAST_MONTH));
        store("Fixed", goa.withDates(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31)));
        openTab();
        waitForRow("Fixed");
        assertEquals("This month · Goa", finds("This"));
        assertEquals("Dec 1 – 31, 2026 · Goa", finds("Fixed").replace('\u2009', ' '));
        row("This").performClick();
        waitForTitles("Train");
        String[][] december = {{"This", "Train"}, {"Last", null}, {"Fixed", "Train"}};
        assertFound(december);
        openList();
        openFromList("This");
        waitForTitles("Train");
        mNow = LocalDateTime.of(2027, 1, 2, 9, 0);
        app().sendBroadcast(new Intent(Intent.ACTION_DATE_CHANGED));
        Screens.waitUntil(() -> view(R.id.empty).isShown());
        waitForLine("This", null);
        assertFound(new String[][] {{"This", null}, {"Last", "Train"}, {"Fixed", "Train"}});
    }

    private void assertFound(String[][] expected) {
        for (String[] one : expected) {
            openList();
            openFromList(one[0]);
            waitForLine(one[0], null);
            if (one[1] == null) Screens.waitUntil(() -> view(R.id.empty).isShown());
            else waitForTitles(one[1]);
            if (!one[0].equals("Fixed")) {
                assertEquals(one[0] + " month", text(view(R.id.filter_date)));
            }
        }
    }

    /** Example H. */
    @Test
    public void amounts_areConverted_andThatIsNoChange() {
        store("Large", ALL.withAmounts(100_000L, null, "INR"));
        openTab();
        waitForRow("Large");
        row("Large").performClick();
        waitForTitles("Hotel", "Flight");
        assertEquals("At least ₹1,000.00", text(view(R.id.filter_amount)));
        changeCurrency("USD", "80");
        Screens.waitUntil(() -> text(view(R.id.filter_amount)).contains("12.50"));
        waitForLine("Large", null);
        waitForTitles("Hotel", "Flight");
        changeCurrency("INR", null);
        Screens.waitUntil(() -> text(view(R.id.filter_amount)).equals("At least ₹1,000.00"));
        waitForLine("Large", null);
        assertEquals(ALL.withAmounts(100_000L, null, "INR"),
            SearchContent.read(all().get(0).content).filter);
    }

    private void changeCurrency(String currency, String rate) {
        assertTrue(Await.<Boolean>result(
            callback -> mRepository.changeCurrency(currency, rate, callback)));
    }

    @Test
    public void aDeletedTag_isMarked_andFindsNothing() {
        store("Any", tags(false, mGoa, mWork));
        store("One", tags(false, mGoa));
        store("All", tags(true, mGoa, mWork));
        mDatabase.tagDao().update(new Tag(mWork.id, "Office"));
        openTab();
        waitForRow("All");
        Screens.waitUntil(() -> finds("Any").equals("Any of Goa, Office"));
        assertFalse(row("Any").findViewById(R.id.warning).isShown());
        mDatabase.tagDao().delete(mGoa.id);
        Screens.waitUntil(() -> finds("Any").equals("Any of Office, Deleted tag"));
        assertEquals("Deleted tag", finds("One"));
        assertEquals("All of Office, Deleted tag", finds("All"));
        assertTrue(row("One").findViewById(R.id.warning).isShown());
        assertEquals("One, saved search, Something it looks for was deleted. Deleted tag",
            description(row("One")));
        row("Any").performClick();
        waitForTitles("Flight");
        openList();
        assertEquals("Any, 1 of 3, Something it looks for was deleted. Any of Office, Deleted tag",
            description(row("Any")));
        openFromList("One");
        Screens.waitUntil(() -> view(R.id.empty).isShown());
        assertEquals("Deleted tag", text(view(R.id.filter_tag)));
        waitForLine("One", null);
        openList();
        openFromList("All");
        Screens.waitUntil(() -> view(R.id.empty).isShown());
    }

    @Test
    public void aGroupInTheTrash_countsAsDeleted_untilItIsRestored() {
        UUID trip = Screens.addGroup("Trip");
        add(trip, "Bus", 90, LocalDate.of(2025, 5, 5));
        SavedSearch saved = store("Buses", ALL.withGroups(List.of(trip)));
        openTab();
        waitForRow("Buses");
        row("Buses").performClick();
        waitForTitles("Bus");
        Await.<UndoToken>result(callback -> mRepository.deleteGroup(trip, callback));
        Screens.waitUntil(() -> view(R.id.empty).isShown());
        assertEquals("Deleted group", text(view(R.id.filter_group)));
        waitForLine("Buses", null);
        openList();
        assertTrue(row("Buses").findViewById(R.id.warning).isShown());
        List<TrashItem> trash = Await.value(mRepository.getTrash(), items -> !items.isEmpty());
        Await.<RestoreResult>result(callback -> mRepository.restore(trash.get(0), callback));
        Screens.waitUntil(() -> finds("Buses").equals("Trip"));
        assertFalse(row("Buses").findViewById(R.id.warning).isShown());
        openFromList("Buses");
        waitForTitles("Bus");
        waitForLine("Buses", null);
        assertEquals(List.of(saved), all());
    }

    // The list of all

    @Test
    public void moving_withTheButtons_andTheNewPlaceIsSaid() {
        for (String name : new String[] {"a", "b", "c"}) store(name, ALL.withText(name));
        openTab();
        openListFromStart();
        assertEquals("Saved searches",
            mActivity.<Toolbar>findViewById(R.id.toolbar).getTitle().toString());
        assertEquals("b, 2 of 3, “b”", description(row("b")));
        View row = unfold("b");
        heardSoFar();
        row.findViewById(R.id.move_up).performClick();
        settleAnimations();
        waitForOrder("b", "a", "c");
        assertEquals(List.of("b, now 1 of 3"), heardSoFar());
        assertTrue("the same view, still unfolded", row == row("b"));
        assertTrue(row.findViewById(R.id.rename).isShown());
        assertFalse(row.findViewById(R.id.move_up).isEnabled());
        // Faster than the database.
        row.findViewById(R.id.move_down).performClick();
        row.findViewById(R.id.move_down).performClick();
        assertEquals(List.of("a", "c", "b"), shownNames());
        waitForOrder("a", "c", "b");
        settleAnimations();
        assertEquals(List.of("a", "c", "b"), shownNames());
        assertFalse(row("b").findViewById(R.id.move_down).isEnabled());
        assertEquals("b, 3 of 3, “b”", description(row("b")));
        mActivity = Screens.recreate();
        waitForRow("b");
        assertTrue("still unfolded", row("b").findViewById(R.id.rename).isShown());
        row("b").findViewById(R.id.more).performClick();
        Screens.settle();
        assertFalse(row("b").findViewById(R.id.rename).isShown());
    }

    @Test
    public void screenReader_hasTheButtonsAsActions() {
        for (String name : new String[] {"a", "b"}) store(name, ALL.withText(name));
        openTab();
        openListFromStart();
        assertEquals(List.of("open", "Move down", "Rename", "Delete"), actions(row("a")));
        assertEquals(List.of("open", "Move up", "Rename", "Delete"), actions(row("b")));
        assertEquals(View.IMPORTANT_FOR_ACCESSIBILITY_NO,
            row("a").findViewById(R.id.handle).getImportantForAccessibility());
        row("a").performAccessibilityAction(R.id.move_down, null);
        waitForOrder("b", "a");
        settleAnimations();
        assertFalse(row("a").performAccessibilityAction(R.id.move_down, null));
        row("a").performAccessibilityAction(R.id.delete, null);
        assertTrue(Taps.hasDialog(screen()));
        Taps.confirm(screen());
        waitForOrder("b");
        // The list gets it after the database.
        Screens.waitUntil(() -> shownNames().equals(List.of("b")));
    }

    @Test
    public void dragging_storesTheOrder_andACancelledOneDoesNot() {
        for (String name : new String[] {"a", "b", "c"}) store(name, ALL.withText(name));
        openTab();
        openListFromStart();
        dragDown("a", 2);
        assertEquals("not before the finger goes up", List.of("a", "b", "c"), names());
        touch(MotionEvent.ACTION_UP);
        waitForOrder("b", "c", "a");
        settleAnimations();
        assertEquals("a, 3 of 3, “a”", description(row("a")));
        dragDown("b", 1);
        touch(MotionEvent.ACTION_CANCEL);
        settleAnimations();
        assertEquals(List.of("b", "c", "a"), shownNames());
        assertEquals(List.of("b", "c", "a"), names());
        // A change from outside waits for the end of a drag.
        dragDown("b", 1);
        store("d", ALL.withText("d"));
        settleAnimations();
        assertEquals(3, shownNames().size());
        touch(MotionEvent.ACTION_UP);
        waitForOrder("c", "b", "a", "d");
        Screens.waitUntil(() -> shownNames().equals(List.of("c", "b", "a", "d")));
        back();
        waitForRow("d");
        assertEquals(List.of("Saved searches", "c", "b", "a", "d"), startRows().subList(0, 5));
    }

    @Test
    public void renaming_refusesTheNameOfAnother() {
        store("Goa", tags(false, mGoa));
        store("Work", tags(false, mWork));
        openTab();
        openListFromStart();
        unfold("Work").findViewById(R.id.rename).performClick();
        assertEquals("Rename saved search", text(inSheet(R.id.heading)));
        assertEquals("Work", text(inSheet(R.id.name)));
        assertFalse(inSheet(R.id.note).isShown());
        this.<EditText>inSheet(R.id.name).setText("goa");
        press(R.id.save);
        Screens.waitUntil(() ->
            "There is already a saved search with this name".contentEquals(error()));
        this.<EditText>inSheet(R.id.name).setText("WORK");
        press(R.id.save);
        Screens.waitUntil(() -> !Taps.hasDialog(screen()));
        waitForRow("WORK");
        assertEquals(List.of("Goa", "WORK"), names());
    }

    @Test
    public void deleting_asksFirst() {
        store("Goa", tags(false, mGoa));
        openTab();
        openListFromStart();
        unfold("Goa").findViewById(R.id.delete).performClick();
        View question = Objects.requireNonNull(
            Taps.dialogOf(screen()).requireDialog().getWindow()).getDecorView();
        assertNotNull(Taps.find(question, "Delete “Goa”?"));
        assertNotNull(Taps.find(question, "No expense is deleted. This cannot be undone."));
        assertEquals(1, all().size());
        Taps.confirm(screen());
        Screens.waitUntil(() -> view(R.id.empty).isShown());
        back();
        waitForTitles("Lunch", "Hotel", "Flight");
        assertTrue(view(R.id.latest).isShown());
    }

    @Test
    public void doubleTap_opensOnlyOnce() {
        store("Goa", tags(false, mGoa));
        openTab();
        openListFromStart();
        Taps.twice(row("Goa"));
        waitForTitles("Hotel", "Flight");
        assertTrue(screen() instanceof SearchFragment);
    }

    // Pictures

    @Test
    public void light() {
        pictures("light");
    }

    @Test
    public void dark() {
        Screens.use(ColourTheme.DRACULA, ThemePrefs.Mode.DARK);
        pictures("dark");
    }

    @Test
    public void solarized() {
        Screens.use(ColourTheme.SOLARIZED, ThemePrefs.Mode.LIGHT);
        pictures("solarized");
    }

    @Test
    public void largeFont() {
        RuntimeEnvironment.setFontScale(2);
        pictures("large_font");
    }

    @Test
    public void landscape() {
        RuntimeEnvironment.setQualifiers(Screens.LANDSCAPE);
        pictures("landscape");
    }

    @Test
    public void largeFont_inLandscape() {
        RuntimeEnvironment.setQualifiers(Screens.LANDSCAPE);
        RuntimeEnvironment.setFontScale(2);
        pictures("landscape_large_font");
    }

    private static final String LONG = "Dinners with the whole team in \uD83C\uDF34 Goa, paid by me";

    private void pictures(String name) {
        ScreenScan scan = new ScreenScan();
        scan.setTheme(name.contains("large") ? "font 2" : name);
        // Two lines of each are what the design allows.
        // The same for the line above the results, of which "Save…" is never cut.
        scan.ignoreCutOff(name.equals("landscape_large_font") ? "Goa trip" : "", LONG, "“dinner” · This year · Any of Goa, Work, Deleted tag · "
            + "At least ₹1,000.00 · Largest first");
        openTab();
        apply(ALL.withText("t").withPeriod(Period.THIS_MONTH));
        picture(scan, name + "_none_saved");
        saveClick();
        picture(scan, name + "_sheet");
        Screens.showBars(mActivity, 0);
        press(R.id.cancel);
        store("Goa trip", tags(false, mGoa, mWork));
        store(LONG, ALL.withText("dinner").withPeriod(Period.THIS_YEAR)
            .withTags(List.of(mGoa.id, mWork.id, UUID.randomUUID()), false)
            .withAmounts(100_000L, null, "INR"), SortOrder.LARGEST_FIRST);
        store("Lunches", ALL.withText("lunch"));
        apply(ALL);
        waitForRow("Goa trip");
        picture(scan, name + "_start_3");
        for (int i = 4; i <= 12; i++) store("Search " + i, ALL.withText("" + i));
        Screens.waitUntil(() -> !textsOf(R.id.list).contains("Edit saved searches"));
        picture(scan, name + "_start_12");
        row("Goa trip").performClick();
        waitForLine("Goa trip", null);
        Screens.waitUntil(() -> row("Hotel") != null);
        picture(scan, name + "_open");
        type("ho");
        waitForLine("Goa trip · Changed", "Save…");
        Screens.waitUntil(() -> find("1 expense") != null);
        picture(scan, name + "_changed");
        openList();
        waitForRow("Goa trip");
        list().scrollToPosition(1);
        openFromList(LONG);
        type("ho");
        waitForLine(LONG + " · Changed", "Save…");
        String shown = text(view(R.id.open_saved));
        // On its side and with large letters there is only room for the name.
        assertTrue(shown, shown.endsWith("… · Changed")
            || name.equals("landscape_large_font") && shown.equals(LONG));
        picture(scan, name + "_changed_long");
        openList();
        waitForRow("Goa trip");
        settleAnimations();
        picture(scan, name + "_all");
        unfold("Goa trip");
        picture(scan, name + "_all_unfolded");
        scan.assertNoProblems();
    }

    private void picture(ScreenScan scan, String name) {
        Screens.picture(mActivity, "saved_searches_" + name);
        scan.scan(mActivity, "saved searches " + name);
    }

    /** The buttons stay above the keyboard, and the field can be seen. */
    @Test
    public void sheet_withTheKeyboard() {
        for (String size : new String[] {"portrait", "landscape", "landscape_large_font"}) {
            RuntimeEnvironment.setFontScale(size.equals("landscape") ? 1 : 2);
            RuntimeEnvironment.setQualifiers(
                size.equals("portrait") ? Screens.PHONE : Screens.LANDSCAPE);
            int keyboard = size.equals("portrait") ? 300 : 180;
            openTab();
            apply(ALL.withText("dinner").withPeriod(Period.THIS_MONTH));
            saveClick();
            showKeyboard(keyboard);
            View window = window();
            float dp = window.getResources().getDisplayMetrics().density;
            Rect save = new Rect();
            inSheet(R.id.save).getGlobalVisibleRect(save);
            assertTrue(size + " " + save + " of " + window.getHeight(), save.bottom <= window.getHeight() - keyboard * dp);
            assertTrue(size, save.height() >= 48 * dp - 1);
            Rect name = new Rect();
            assertTrue(size, inSheet(R.id.name).getGlobalVisibleRect(name));
            Bitmap bitmap = Bitmap.createBitmap(
                window.getWidth(), window.getHeight(), Bitmap.Config.ARGB_8888);
            window.draw(new Canvas(bitmap));
            try (FileOutputStream out = new FileOutputStream(
                "build/screens/saved_searches_keyboard_" + size + ".png")) {
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out);
            } catch (IOException e) {
                throw new AssertionError(e);
            }
            assertTrue(size + " " + name, name.height() >= 24 * dp);
            Screens.close();
        }
    }

    private View window() {
        return Objects.requireNonNull(
            Taps.dialogOf(screen()).requireDialog().getWindow()).getDecorView();
    }

    /** As in {@link RowsScreen}. */
    private void showKeyboard(int height) {
        BottomSheetDialogFragment sheet = (BottomSheetDialogFragment) Taps.dialogOf(screen());
        View window = window();
        float dp = window.getResources().getDisplayMetrics().density;
        Insets bottom = Insets.of(0, 0, 0, Math.round(height * dp));
        WindowInsetsCompat bars = new WindowInsetsCompat.Builder()
            .setInsets(WindowInsetsCompat.Type.statusBars(), Insets.of(0, Math.round(24 * dp), 0, 0))
            .setInsets(WindowInsetsCompat.Type.navigationBars(), bottom)
            .setInsets(WindowInsetsCompat.Type.ime(), bottom).build();
        ViewCompat.dispatchApplyWindowInsets(window, bars);
        // What a view gets that asks for them later.
        ReflectionHelpers.setField(
            window.getRootView().getParent(), "mLastWindowInsets", bars.toWindowInsets());
        Object callback = ReflectionHelpers.getField(sheet.requireDialog(), "edgeToEdgeCallback");
        if (callback != null) ReflectionHelpers.setField(callback, "insetsCompat", bars);
        sheet.requireDialog().findViewById(com.google.android.material.R.id.design_bottom_sheet)
            .requestLayout();
        Screens.settle();
        Screens.settle();
    }

    // Helpers

    private static Context app() {
        return ApplicationProvider.getApplicationContext();
    }

    private List<SavedSearch> all() {
        return mDatabase.savedSearchDao().all();
    }

    private List<String> names() {
        List<String> names = new ArrayList<>();
        for (SavedSearch search : all()) names.add(search.name);
        return names;
    }

    private void waitForOrder(String... names) {
        Screens.waitUntil(() -> names().equals(List.of(names)));
    }

    private void openTab() {
        mActivity = Screens.open();
        Ui.openTab(screen(), R.id.nav_search, null);
        Screens.waitUntil(() -> view(R.id.filter_group).isShown());
    }

    private void openAgain(SavedSearch search) {
        Screens.waitUntil(() -> view(R.id.open_saved).isShown());
        openList();
        openFromList(search.name);
    }

    private void openList() {
        Screens.waitUntil(() -> view(R.id.open_saved).isShown());
        view(R.id.open_saved).performClick();
        Screens.waitUntil(() -> screen() instanceof SavedSearchesFragment);
        Screens.waitUntil(() -> !shownNames().isEmpty());
    }

    private void openListFromStart() {
        Screens.waitUntil(() -> find("Edit saved searches") != null);
        find("Edit saved searches").performClick();
        Screens.waitUntil(() -> screen() instanceof SavedSearchesFragment);
        Screens.waitUntil(() -> !shownNames().isEmpty());
    }

    private void openFromList(String name) {
        waitForRow(name);
        row(name).performClick();
        Screens.waitUntil(() -> screen() instanceof SearchFragment);
        settleAnimations();
    }

    private View unfold(String name) {
        waitForRow(name);
        row(name).findViewById(R.id.more).performClick();
        settleAnimations();
        assertTrue(row(name).findViewById(R.id.delete).isShown());
        return row(name);
    }

    private void back() {
        mActivity.getOnBackPressedDispatcher().onBackPressed();
        Screens.waitUntil(() -> screen() instanceof SearchFragment);
    }

    private void type(String text) {
        this.<EditText>view(R.id.text).setText(text);
        Screens.settle();
    }

    /** As the chips do. */
    private void apply(SearchFilter filter) {
        type(filter.text());
        viewModel().setFilter(filter);
        Screens.settle();
    }

    private void sort(SortOrder order) {
        Screens.waitUntil(() -> mActivity.<Toolbar>findViewById(R.id.toolbar).getMenu()
            .findItem(R.id.sort).isVisible());
        mActivity.<Toolbar>findViewById(R.id.toolbar).getMenu()
            .performIdentifierAction(R.id.sort, 0);
        Taps.choose(screen(), order.ordinal());
    }

    private void saveClick() {
        Screens.waitUntil(() -> view(R.id.save_search).isShown());
        view(R.id.save_search).performClick();
        Screens.settle();
    }

    private void update() {
        saveClick();
        assertEquals("Update this saved search", Taps.options(screen()).getAdapter().getItem(0));
        Taps.choose(screen(), 0);
    }

    private SearchViewModel viewModel() {
        Screens.settle();
        return new ViewModelProvider(screen()).get(SearchViewModel.class);
    }

    private Fragment screen() {
        return Screens.screen(mActivity);
    }

    private <T extends View> T view(int id) {
        Screens.settle();
        return screen().requireView().findViewById(id);
    }

    private <T extends View> T inSheet(int id) {
        return Taps.dialogOf(screen()).requireView().findViewById(id);
    }

    private void press(int button) {
        inSheet(button).performClick();
        Screens.settle();
    }

    private CharSequence error() {
        CharSequence error = this.<TextInputLayout>inSheet(R.id.name_layout).getError();
        return error == null ? "" : error;
    }

    private static String text(View view) {
        return ((TextView) view).getText().toString();
    }

    private TextView find(String text) {
        Screens.settle();
        return Taps.find(screen().requireView(), text);
    }

    private static String description(View view) {
        return String.valueOf(view.getContentDescription());
    }

    private static List<String> actions(AccessibilityNodeInfo info) {
        List<String> actions = new ArrayList<>();
        for (AccessibilityNodeInfo.AccessibilityAction action : info.getActionList()) {
            if (action.getLabel() != null) actions.add(action.getLabel().toString());
        }
        return actions;
    }

    private static List<String> actions(View view) {
        return actions(view.createAccessibilityNodeInfo());
    }

    /** What the line says; no text for a button that is not there. */
    private void waitForLine(String name, String button) {
        Screens.waitUntil(() -> view(R.id.open_saved) != null && view(R.id.open_saved).isShown()
            && lineName().equals(name) && Objects.equals(saveButton(), button));
    }

    /** All of it, also if there is no room to show it. */
    private String lineName() {
        View line = view(R.id.open_saved);
        return line.getContentDescription() == null ? text(line) : description(line);
    }

    private String saveButton() {
        View save = view(R.id.save_search);
        return save.isShown() ? text(save) : null;
    }

    private RecyclerView list() {
        return view(R.id.list);
    }

    /** The row of a list whose title or name this is. */
    private View row(String title) {
        Screens.settle();
        RecyclerView list = list();
        for (int i = 0; i < list.getChildCount(); i++) {
            if (title.equals(titleOf(list.getChildAt(i)))) return list.getChildAt(i);
        }
        return null;
    }

    private void waitForRow(String title) {
        Screens.waitUntil(() -> list() != null && row(title) != null);
    }

    private String finds(String name) {
        return text(row(name).findViewById(R.id.finds));
    }

    /** Of an expense the title, of a saved search the name, of anything else the text. */
    private static String titleOf(View row) {
        View text = row.findViewById(R.id.title);
        if (text == null) text = row.findViewById(R.id.name);
        return text(text == null ? row : text);
    }

    private List<String> textsOf(int id) {
        RecyclerView list = view(id);
        List<String> texts = new ArrayList<>();
        for (int i = 0; i < list.getChildCount(); i++) texts.add(titleOf(list.getChildAt(i)));
        return texts;
    }

    private List<String> startRows() {
        return textsOf(R.id.list);
    }

    private List<String> shownNames() {
        List<String> names = new ArrayList<>();
        for (SavedSearch search : ((SavedSearchAdapter) list().getAdapter()).getSearches()) {
            names.add(search.name);
        }
        return names;
    }

    /** Only the expenses. */
    private void waitForTitles(String... titles) {
        Screens.waitUntil(() -> {
            if (!(screen() instanceof SearchFragment)) return false;
            List<String> shown = new ArrayList<>();
            for (int i = 0; i < list().getChildCount(); i++) {
                View title = list().getChildAt(i).findViewById(R.id.title);
                if (title != null) shown.add(text(title));
            }
            return shown.equals(List.of(titles));
        });
    }

    private static void settleAnimations() {
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(2));
    }

    /** What a screen reader was told since the last call. */
    private List<String> heardSoFar() {
        AccessibilityManager accessibility = app().getSystemService(AccessibilityManager.class);
        shadowOf(accessibility).setEnabled(true);
        shadowOf(accessibility).setTouchExplorationEnabled(true);
        List<AccessibilityEvent> events = shadowOf(accessibility).getSentAccessibilityEvents();
        List<String> heard = new ArrayList<>();
        for (AccessibilityEvent event : events.subList(Math.min(mHeard, events.size()), events.size())) {
            if (event.getEventType() != AccessibilityEvent.TYPE_ANNOUNCEMENT) continue;
            for (CharSequence text : event.getText()) heard.add(text.toString());
        }
        mHeard = events.size();
        return heard;
    }

    private int mHeard;

    // One finger on the list

    private float mX;
    private float mY;
    private long mDown;

    private void touch(int action) {
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(16));
        long now = SystemClock.uptimeMillis();
        if (action == MotionEvent.ACTION_DOWN) mDown = now;
        MotionEvent event = MotionEvent.obtain(mDown, now, action, mX, mY, 0);
        list().dispatchTouchEvent(event);
        event.recycle();
        Screens.settle();
    }

    /** Drags it by the handle over so many others, and keeps the finger there. */
    private void dragDown(String name, int places) {
        // As on a phone: only when it is drawn, the list forgets the row that was dropped before.
        list().draw(new Canvas(Bitmap.createBitmap(9, 9, Bitmap.Config.ARGB_8888)));
        View row = row(name);
        View handle = row.findViewById(R.id.handle);
        mX = row.getLeft() + handle.getWidth() / 2f;
        mY = row.getTop() + handle.getHeight() / 2f;
        touch(MotionEvent.ACTION_DOWN);
        float step = row.getHeight() / 8f;
        for (int i = 0; i < places * 10; i++) {
            mY += step;
            touch(MotionEvent.ACTION_MOVE);
        }
    }
}
