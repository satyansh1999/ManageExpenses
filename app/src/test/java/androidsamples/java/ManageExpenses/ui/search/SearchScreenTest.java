package androidsamples.java.ManageExpenses.ui.search;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.content.Context;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.appcompat.view.menu.MenuItemImpl;
import androidx.appcompat.widget.ActionBarContextView;
import androidx.appcompat.widget.ActionMenuView;
import androidx.appcompat.widget.Toolbar;
import androidx.fragment.app.DialogFragment;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.RecyclerView;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.google.android.material.chip.Chip;
import com.google.android.material.textfield.TextInputLayout;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.GraphicsMode;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import androidsamples.java.ManageExpenses.MainActivity;
import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.data.database.BuiltInLabels;
import androidsamples.java.ManageExpenses.data.database.ExpenseDatabase;
import androidsamples.java.ManageExpenses.data.model.Category;
import androidsamples.java.ManageExpenses.data.model.Expense;
import androidsamples.java.ManageExpenses.data.model.ExpenseItem;
import androidsamples.java.ManageExpenses.data.repository.ExpenseRepository;
import androidsamples.java.ManageExpenses.data.repository.UndoToken;
import androidsamples.java.ManageExpenses.logic.search.SearchFilter;
import androidsamples.java.ManageExpenses.logic.search.SortOrder;
import androidsamples.java.ManageExpenses.logic.time.Period;
import androidsamples.java.ManageExpenses.testing.Await;
import androidsamples.java.ManageExpenses.testing.Screens;
import androidsamples.java.ManageExpenses.testing.Taps;
import androidsamples.java.ManageExpenses.ui.common.Ui;
import androidsamples.java.ManageExpenses.ui.editor.ExpenseEditorFragment;
import androidsamples.java.ManageExpenses.ui.expenses.ExpenseAdapter;

/** The tab Search: filters, results, and changing several of them together. */
@RunWith(AndroidJUnit4.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class SearchScreenTest {
    private static final Category FOOD = BuiltInLabels.CATEGORIES.get(0);
    private static final List<String> NO_FILTER =
        List.of("Date", "Category", "Type", "Amount", "Group");

    @Rule public final Screens screens = new Screens();

    private ExpenseRepository mRepository;
    private MainActivity mActivity;
    private UUID mTrip;
    private UUID mHome;
    private LocalDateTime mNow;

    @Before
    public void openSearch() {
        mRepository = ExpenseRepository.getInstance();
        mTrip = Screens.addGroup("Goa trip");
        mHome = Screens.addGroup("Home");
        add(mTrip, "Café lunch", 1, 12_500, FOOD.id, BuiltInLabels.WANT);
        add(mTrip, "Taxi", 2, 34_050, null, null);
        add(mHome, "Lunch box", 3, 9_900, FOOD.id, null);
        add(mHome, "Rent", 4, 1_500_000, null, BuiltInLabels.NEED);
        mActivity = Screens.open();
        Ui.openTab(Screens.screen(mActivity), R.id.nav_search, null);
        // Only then the chips know the names, and can be tapped.
        Screens.waitUntil(() -> mActivity.findViewById(R.id.filter_group).isShown());
    }

    @Test
    public void showsTheLatestFirst_thenCountTotalAndGroups() {
        waitForTitles("Rent", "Lunch box", "Taxi", "Café lunch");
        assertTrue(shows(mActivity.getString(R.string.search_latest)));
        assertFalse(mActivity.findViewById(R.id.result_line).isShown());
        type("LUNCH");
        waitForTitles("Lunch box", "Café lunch");
        assertTrue(shows("₹224.00"));
        assertTrue(shows("2 expenses"));
        assertTrue(((TextView) row("Café lunch").findViewById(R.id.date)).getText().toString()
            .startsWith("Goa trip"));
        type("cafe");
        waitForTitles("Café lunch");
        assertTrue(shows("1 expense"));
        type("  ");
        waitForTitles("Rent", "Lunch box", "Taxi", "Café lunch");
        assertTrue(shows(mActivity.getString(R.string.search_latest)));
        assertFalse(mActivity.findViewById(R.id.result_line).isShown());
    }

    @Test
    public void results_canBeSorted_butNotTheLatest() {
        Toolbar toolbar = mActivity.findViewById(R.id.toolbar);
        assertFalse(toolbar.getMenu().findItem(R.id.sort).isVisible());
        type("e");
        waitForTitles("Rent", "Café lunch");
        assertTrue(toolbar.getMenu().findItem(R.id.sort).isVisible());
        toolbar.getMenu().performIdentifierAction(R.id.sort, 0);
        Screens.settle();
        Taps.choose(screen(), SortOrder.OLDEST_FIRST.ordinal());
        waitForTitles("Café lunch", "Rent");
        mActivity = Screens.recreate();
        waitForTitles("Café lunch", "Rent");
        type("lunch");
        waitForTitles("Café lunch", "Lunch box");
        type("");
        waitForTitles("Rent", "Lunch box", "Taxi", "Café lunch");
        toolbar = mActivity.findViewById(R.id.toolbar);
        assertFalse(toolbar.getMenu().findItem(R.id.sort).isVisible());
        type("nothing like it");
        waitForTitles();
        assertFalse(toolbar.getMenu().findItem(R.id.sort).isVisible());
    }

    @Test
    public void whereTheMoneyWent_followsTheText_andNotTheLatest() {
        waitForTitles("Rent", "Lunch box", "Taxi", "Café lunch");
        assertFalse(sharesBar().isShown());
        type("a");
        waitForTitles("Taxi", "Café lunch");
        assertTrue(sharesBar().isShown());
        assertEquals("Not set\u00A073% · Food\u00A027%", sharesText());
        type("lunch");
        waitForTitles("Lunch box", "Café lunch");
        assertFalse("a single category", sharesBar().isShown());
        type("e");
        waitForTitles("Rent", "Café lunch");
        assertEquals("Not set\u00A099% · Food\u00A01%", sharesText());
        type("nothing like it");
        waitForTitles();
        assertFalse(sharesBar().isShown());
        type("");
        waitForTitles("Rent", "Lunch box", "Taxi", "Café lunch");
        assertFalse(sharesBar().isShown());
    }

    @Test
    public void aCategoryOrAType_ofTheResults_becomesTheFilter() {
        type("a");
        waitForTitles("Taxi", "Café lunch");
        Taps.twice(sharesBar());
        assertEquals(1, screen().getChildFragmentManager().getFragments().size());
        assertEquals(List.of("Food · 27%|₹125.00", "Not set · 73%|₹340.50"),
            shareRows(R.id.categories));
        assertEquals(List.of("Want · 27%|₹125.00", "Not set · 73%|₹340.50"),
            shareRows(R.id.types));
        mActivity = Screens.recreate();
        Screens.waitUntil(() -> !shareRows(R.id.categories).isEmpty());
        mActivity = Screens.closeInBackgroundAndReturn();
        Screens.waitUntil(() -> !shareRows(R.id.categories).isEmpty());
        tapShare(R.id.types, "Want · 27%");
        waitForTitles("Café lunch");
        assertFalse(Taps.hasDialog(screen()));
        assertEquals(SearchFilter.ALL.withText("a").withTypes(List.of(BuiltInLabels.WANT)),
            filter());
        assertTrue(chips().contains("Want"));

        filterChip("Want").performCloseIconClick();
        waitForTitles("Taxi", "Café lunch");
        sharesBar().performClick();
        tapShare(R.id.categories, "Not set · 73%");
        waitForTitles("Taxi");
        assertEquals(SearchFilter.ALL.withText("a").withCategories(List.of(SearchFilter.NOT_SET)),
            filter());
    }

    @Test
    public void theLatest_areTwenty_andNotInTheFuture() {
        LocalDate today = LocalDate.now();
        for (int i = 0; i < 19; i++) {
            Screens.addExpense(mHome, "Day " + i, today.minusDays(i).atTime(12, 0), 100);
        }
        Screens.addExpense(mHome, "Tomorrow", today.plusDays(1).atStartOfDay(), 100);
        List<String> expected = new ArrayList<>();
        for (int i = 0; i < 19; i++) expected.add("Day " + i);
        expected.add("Rent");
        waitForTitles(expected.toArray(new String[0]));
        type("tomorrow");
        waitForTitles("Tomorrow");
    }

    @Test
    public void withoutAnyExpense_theScreenSaysWhatItIsFor() {
        for (UUID group : List.of(mTrip, mHome)) {
            Await.<UndoToken>result(done -> mRepository.deleteGroup(group, done));
        }
        Screens.waitUntil(() -> mActivity.findViewById(R.id.empty).isShown());
        assertTrue(shows(mActivity.getString(R.string.search_empty)));
        assertFalse(mActivity.findViewById(R.id.latest).isShown());
    }

    @Test
    public void tappingTheTabAgain_startsTyping() {
        type("lunch");
        TextView text = root().findViewById(R.id.text);
        text.clearFocus();
        View tab = mActivity.findViewById(R.id.tabs).findViewById(R.id.nav_search);
        tab.performClick();
        Screens.settle();
        assertTrue(text.isFocused());
        assertEquals("the cursor is at the end", 5, text.getSelectionStart());
        assertEquals("lunch", text.getText().toString());
    }

    @Test
    public void matchInTheNote_isShownInTheRow() {
        Expense tea = new Expense(UUID.randomUUID(), mTrip, "Tea",
            LocalDate.of(2025, 5, 5).atTime(12, 0), 2_000)
            .withNote("We sat by the window of the Café\nand had cake for lunch with everybody else");
        assertTrue(Await.<Boolean>result(done -> mRepository.addExpense(tea, done)));
        type("lunch");
        waitForTitles("Tea", "Lunch box", "Café lunch");
        assertTrue(shows("Note: …had cake for lunch with everybody else"));
        assertEquals(View.GONE, foundInNote("Lunch box").getVisibility());
        Screens.picture(mActivity, "search_note");
        type("cafe");
        waitForTitles("Tea", "Café lunch");
        assertEquals("Note: …window of the Café and had cake for lunch with everybody else",
            foundInNote("Tea").getText().toString());
        assertEquals("Has a note", row("Tea").findViewById(R.id.note_or_photos)
            .getContentDescription());
        type("tea");
        waitForTitles("Tea");
        assertEquals(View.GONE, foundInNote("Tea").getVisibility());
        type("CAKE");
        Screens.waitUntil(() -> foundInNote("Tea").isShown());
        mActivity = Screens.recreate();
        waitForTitles("Tea");
        assertTrue(foundInNote("Tea").isShown());
        Screens.close();
        RuntimeEnvironment.setFontScale(2);
        mActivity = Screens.open();
        Ui.openTab(Screens.screen(mActivity), R.id.nav_search, null);
        Screens.settle();
        type("lunch");
        waitForTitles("Tea", "Lunch box", "Café lunch");
        Screens.picture(mActivity, "large_font_search_note");
    }

    private TextView foundInNote(String title) {
        return row(title).findViewById(R.id.found_in_note);
    }

    @Test
    public void nothingFound_saysSo() {
        type("zzz");
        Screens.waitUntil(() -> shows("Nothing found"));
        assertFalse(mActivity.findViewById(R.id.result_line).isShown());
    }

    @Test
    public void tap_opensTheEditor() {
        type("taxi");
        waitForTitles("Taxi");
        Taps.twice(row("Taxi"));
        TextView title = Screens.screen(mActivity).requireView().findViewById(R.id.title);
        Screens.waitUntil(() -> title.getText().toString().equals("Taxi"));
        assertTrue(Screens.screen(mActivity) instanceof ExpenseEditorFragment);
    }

    @Test
    public void chips_openTheirChoices_andTheCrossTakesThemAway() {
        type("e");
        assertEquals(NO_FILTER, chips());
        Taps.twice(filterChip("Category"));
        assertEquals(1, screen().getChildFragmentManager().getFragments().size());
        Taps.pick(screen(), "Not set");
        mActivity = Screens.recreate(); // what is chosen survives
        done();
        filterChip("Type").performCloseIconClick(); // the arrow is part of the chip
        Taps.pick(screen(), "Need");
        done();
        filterChip("Amount").performClick();
        set(R.id.min, "100");
        set(R.id.max, "20000");
        Taps.twice(sheet().requireView().findViewById(R.id.save));
        assertFalse(Taps.hasDialog(screen()));
        filterChip("Group").performClick();
        Taps.pick(screen(), "Home");
        done();

        assertEquals(SearchFilter.ALL.withText("e").withAmounts(10_000L, 2_000_000L)
            .withGroups(List.of(mHome)).withTypes(List.of(BuiltInLabels.NEED))
            .withCategories(List.of(SearchFilter.NOT_SET)), filter());
        waitForTitles("Rent");
        assertEquals(List.of("Date", "No category", "Need", "₹100.00 – ₹20,000.00", "Home",
            "Clear all"), chips());
        assertEquals("Type: Need", filterChip("Need").getContentDescription().toString());
        assertTrue(filterChip("Need").isSelected());
        assertFalse(filterChip("Date").isSelected());

        filterChip("Need").performClick();
        assertTrue("shows what is chosen", Taps.rowIn(sheet().requireView(), R.id.choices, "Need")
            .<android.widget.CheckBox>findViewById(R.id.check).isChecked());
        sheet().dismiss();
        for (String chip : List.of("No category", "Need", "₹100.00 – ₹20,000.00")) {
            filterChip(chip).performCloseIconClick();
        }
        assertEquals("one filter needs no button for all",
            List.of("Date", "Category", "Type", "Amount", "Home"), chips());
        waitForTitles("Rent"); // "e" is not in "Lunch box"
        filterChip("Home").performCloseIconClick();
        assertEquals(SearchFilter.ALL.withText("e"), filter());
    }

    @Test
    public void clearAll_keepsTheText() {
        open(SearchFilter.ALL.withText("lunch").withGroups(List.of(mTrip))
            .withCategories(List.of(FOOD.id)));
        waitForTitles("Café lunch");
        filterChip("Clear all").performClick();
        waitForTitles("Lunch box", "Café lunch");
        assertEquals("lunch", text(root(), R.id.text));
        assertEquals(NO_FILTER, chips());
    }

    @Test
    public void dates_comeFromTheMenuAndTheCalendar() {
        LocalDate today = LocalDate.now();
        chooseDate("This month");
        assertEquals(SearchFilter.ALL.withPeriod(Period.THIS_MONTH), filter());
        assertEquals("This month", chips().get(0));
        chooseDate("Last month");
        assertEquals(SearchFilter.ALL.withPeriod(Period.LAST_MONTH), filter());
        chooseDate("This year");
        assertEquals("This year", chips().get(0));

        chooseDate("From a date…");
        mActivity = Screens.recreate(); // the calendar must still know who asked
        Taps.confirmDate(screen());
        LocalDate picked = filter().fromDate();
        assertNull(filter().toDate());
        assertEquals("From " + Ui.formatShortDate(mActivity, picked), chips().get(0));
        chooseDate("Any date");
        assertEquals(SearchFilter.ALL, filter());

        open(SearchFilter.ALL.withDates(today.minusDays(40), today.minusDays(38)));
        chooseDate("Between two dates…");
        Taps.confirmDate(screen());
        assertEquals(SearchFilter.ALL.withDates(today.minusDays(40), today.minusDays(38)), filter());
        assertEquals(Ui.formatDateRange(mActivity, today.minusDays(40), today.minusDays(38)),
            chips().get(0));
        filterChip(chips().get(0)).performCloseIconClick();
        assertEquals(SearchFilter.ALL, filter());

        LocalDate november = LocalDate.of(2024, 11, 1);
        open(SearchFilter.ALL.withDates(november, LocalDate.of(2024, 12, 24)));
        assertEquals("the year only once", "Nov 1 – Dec 24, 2024", plain(chips().get(0)));
        open(SearchFilter.ALL.withDates(november, LocalDate.of(2025, 1, 2)));
        assertEquals("Nov 1, 2024 – Jan 2, 2025", plain(chips().get(0)));
        open(SearchFilter.ALL.withDates(november, november));
        assertEquals("Nov 1, 2024", plain(chips().get(0)));
    }

    // Dates that move on with the calendar

    @Test
    public void thisMonth_moves_whileTheScreenIsOpen_andAfterTheEndOfTheProcess() {
        openAt(LocalDateTime.of(2026, 12, 31, 23, 59, 50));
        addOn("Dinner", LocalDate.of(2026, 12, 11));
        addOn("New year", LocalDate.of(2027, 1, 1));
        chooseDate("This month");
        waitForTitles("Dinner");
        SearchFilter chosen = filter();

        mNow = LocalDateTime.of(2027, 1, 1, 0, 0, 2);
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(12));
        waitForTitles("New year");
        assertEquals("This month", chips().get(0));
        assertEquals("a new day is no change", chosen, filter());

        chooseDate("Last month");
        waitForTitles("Dinner");
        mNow = LocalDateTime.of(2027, 2, 3, 9, 0);
        mActivity = Screens.restart();
        waitForTitles("New year");
        assertEquals("Last month", chips().get(0));
    }

    /** The tab Search in an empty app, with a clock that the test sets. */
    private void openAt(LocalDateTime now) {
        Screens.close();
        mNow = now;
        Context context = ApplicationProvider.getApplicationContext();
        mRepository = new ExpenseRepository(context,
            ExpenseDatabase.builder(context, null).allowMainThreadQueries().build(), () -> mNow);
        ExpenseRepository.setInstance(mRepository);
        mTrip = Screens.addGroup("Goa trip");
        mActivity = Screens.open();
        Ui.openTab(screen(), R.id.nav_search, null);
        Screens.waitUntil(() -> mActivity.findViewById(R.id.filter_group).isShown());
    }

    private void addOn(String title, LocalDate day) {
        assertTrue(Await.<Boolean>result(done -> mRepository.addExpense(
            new Expense(UUID.randomUUID(), mTrip, title, day.atTime(12, 0), 90_000), done)));
    }

    /** Newer phones put thin spaces around the dash. */
    private static String plain(String text) {
        return text.replaceAll("[\\u2009\\u202f\\u00a0]", " ");
    }

    private void chooseDate(String choice) {
        filterChip(chips().get(0)).performClick();
        android.widget.ListView options = Taps.options(screen());
        for (int i = 0; i < options.getCount(); i++) {
            if (!options.getItemAtPosition(i).equals(choice)) continue;
            Taps.choose(screen(), i);
            return;
        }
        throw new AssertionError(choice);
    }

    @Test
    public void wrongAmounts_areErrors() {
        filterChip("Amount").performClick();
        set(R.id.min, "abc");
        set(R.id.max, "5");
        save();
        assertTrue(((TextInputLayout) sheet().requireView().findViewById(R.id.min_layout))
            .getError().length() > 0);
        set(R.id.min, "100");
        save();
        assertEquals("Enter at least ₹100.00", String.valueOf(((TextInputLayout)
            sheet().requireView().findViewById(R.id.max_layout)).getError()));
        set(R.id.max, "");
        save();
        assertEquals(SearchFilter.ALL.withAmounts(10_000L, null), filter());
        assertEquals("At least ₹100.00", chips().get(3));
        filterChip("At least ₹100.00").performClick();
        assertEquals("100.00", field(R.id.min).getText().toString());
        set(R.id.min, "7");
        sheet().requireView().findViewById(R.id.cancel).performClick();
        assertEquals(SearchFilter.ALL.withAmounts(10_000L, null), filter());
    }

    @Test
    public void filter_survivesRotation_andOtherTabs() {
        open(SearchFilter.ALL.withGroups(List.of(mHome)));
        type("rent");
        waitForTitles("Rent");
        mActivity = Screens.recreate();
        waitForTitles("Rent");
        assertEquals(List.of("Date", "Category", "Type", "Amount", "Home"), chips());
        Ui.openTab(screen(), R.id.nav_groups, null);
        Screens.settle();
        Ui.openTab(screen(), R.id.nav_search, null);
        waitForTitles("Rent");
        assertEquals("rent", text(root(), R.id.text));
    }

    @Test
    public void whatIsDeleted_isNamedAsSuch_andFindsNothing() {
        open(SearchFilter.ALL.withCategories(List.of(new UUID(1, 2))).withGroups(List.of(mTrip)));
        // The chips and the result come from queries of their own.
        Screens.waitUntil(() -> chips().contains("Deleted category") && shows("Nothing found"));
        Await.<UndoToken>result(done -> mRepository.deleteGroup(mTrip, done));
        Screens.waitUntil(() -> chips().contains("Deleted group"));
        filterChip("Deleted group").performCloseIconClick();
        filterChip("Deleted category").performCloseIconClick();
        assertEquals(SearchFilter.ALL, filter());
    }

    @Test
    public void manyOfAKind_shareOneChip() {
        List<UUID> four = new ArrayList<>();
        for (Category category : BuiltInLabels.CATEGORIES.subList(0, 4)) four.add(category.id);
        open(SearchFilter.ALL.withCategories(four));
        Screens.waitUntil(() -> chips().contains("4 categories"));
        filterChip("4 categories").performCloseIconClick();
        assertEquals(SearchFilter.ALL, filter());
    }

    // Changing several results together

    @Test
    public void selectAll_setsTheCategory_acrossGroups() {
        type("lunch");
        waitForTitles("Lunch box", "Café lunch");
        row("Lunch box").performLongClick();
        assertEquals("1", bar());
        action(R.id.selection_all);
        assertEquals("2", bar());
        Screens.picture(mActivity, "find_search_selection");
        action(R.id.selection_labels);
        Fragment labels = Taps.dialogOf(screen());
        labels.requireView().findViewById(R.id.category).performClick();
        Taps.pick(labels, "Travel");
        labels.requireView().findViewById(R.id.save).performClick();
        assertEquals("2 expenses changed", Taps.message(mActivity));
        assertNull(bar());
        for (UUID group : List.of(mTrip, mHome)) {
            List<ExpenseItem> items = Await.value(mRepository.getExpenseItems(group));
            for (ExpenseItem item : items) {
                if (!item.expense.title.toLowerCase().contains("lunch")) continue;
                assertEquals("Travel", item.categoryName);
            }
        }
        ExpenseItem lunch = Await.value(mRepository.getExpenseItems(mTrip)).get(1);
        assertEquals("the type stays", BuiltInLabels.WANT, lunch.expense.typeId);
    }

    @Test
    public void changedExpenses_leaveTheResults_ifTheyNoLongerMatch() {
        open(SearchFilter.ALL.withCategories(List.of(SearchFilter.NOT_SET)));
        waitForTitles("Rent", "Taxi");
        row("Taxi").performLongClick();
        action(R.id.selection_labels);
        Fragment labels = Taps.dialogOf(screen());
        labels.requireView().findViewById(R.id.category).performClick();
        Taps.pick(labels, "Travel");
        labels.requireView().findViewById(R.id.save).performClick();
        waitForTitles("Rent");
        assertTrue(shows("₹15,000.00"));
    }

    @Test
    public void rows_showGroupAndDate_withoutRepeatingTheMonth() {
        UUID may = Screens.addGroup("May 2025");
        UUID june = Screens.addGroup("Jun 2025");
        add(may, "Cinema", 9, 100, null, null);
        add(june, "Cinema early", 8, 100, null, null);
        type("cinema");
        waitForTitles("Cinema", "Cinema early");
        assertEquals("May 2025 · 9 Fri", text(row("Cinema"), R.id.date));
        assertEquals("Jun 2025 · May 8, 2025", text(row("Cinema early"), R.id.date));
        assertEquals("May 2025, Fri, May 9, 2025",
            row("Cinema").findViewById(R.id.date).getContentDescription());
    }

    @Test
    public void move_andDeleteWithUndo() {
        type("lunch");
        waitForTitles("Lunch box", "Café lunch");
        row("Café lunch").performLongClick();
        action(R.id.selection_move);
        Taps.pick(screen(), "Home");
        assertEquals("1 expense moved to “Home”", Taps.message(mActivity));
        Screens.waitUntil(() -> text(row("Café lunch"), R.id.date).startsWith("Home"));

        row("Café lunch").performLongClick();
        row("Lunch box").performClick();
        action(R.id.selection_delete);
        Taps.confirm(screen());
        Screens.waitUntil(() -> shows("Nothing found"));
        Taps.messageButton(mActivity).performClick();
        waitForTitles("Lunch box", "Café lunch");
        assertTrue(shows("₹224.00"));
    }

    @Test
    public void selection_survivesRotation_andKeepsOnlyWhatCanBeSeen() {
        type("lunch");
        waitForTitles("Lunch box", "Café lunch");
        row("Café lunch").performLongClick();
        row("Lunch box").performClick();
        mActivity = Screens.recreate();
        waitForTitles("Lunch box", "Café lunch");
        assertEquals("2", bar());
        type("lunch b");
        waitForTitles("Lunch box");
        assertEquals("only what can be seen", "1", bar());
        type("");
        waitForTitles("Rent", "Lunch box", "Taxi", "Café lunch");
        assertEquals("still among the latest", "1", bar());
        type("rent");
        Screens.waitUntil(() -> bar() == null);
    }

    // Helpers

    private void add(UUID group, String title, int day, long amount, UUID category, UUID type) {
        Boolean saved = Await.result(callback -> mRepository.addExpense(new Expense(UUID.randomUUID(),
            group, title, LocalDate.of(2025, 5, day).atTime(12, 0), amount, category, type), callback));
        assertTrue(saved);
    }

    /** As Compare does. */
    private void open(SearchFilter filter) {
        Ui.openTab(screen(), R.id.nav_groups, null);
        Screens.settle();
        Ui.openTab(screen(), R.id.nav_search,
            new SearchFragmentArgs.Builder().setFilter(filter).build().toBundle());
        Screens.settle();
    }

    private Fragment screen() {
        return Screens.screen(mActivity);
    }

    private View root() {
        return screen().requireView();
    }

    private void type(String text) {
        ((TextView) root().findViewById(R.id.text)).setText(text);
        Screens.settle();
    }

    private boolean shows(String text) {
        return Taps.find(root(), text) != null;
    }

    private SearchFilter filter() {
        Screens.settle();
        return new ViewModelProvider(screen()).get(SearchViewModel.class).getFilter();
    }

    private View sharesBar() {
        return root().findViewById(R.id.shares);
    }

    private String sharesText() {
        return ((TextView) root().findViewById(R.id.shares_text)).getText().toString();
    }

    private List<String> shareRows(int list) {
        ViewGroup rows = sheet().requireView().findViewById(list);
        List<String> texts = new ArrayList<>();
        for (int i = 0; i < rows.getChildCount(); i++) {
            View row = rows.getChildAt(i);
            texts.add(((TextView) row.findViewById(R.id.name)).getText() + "|"
                + ((TextView) row.findViewById(R.id.amount)).getText());
        }
        return texts;
    }

    private void tapShare(int list, String name) {
        TextView found = Taps.find(sheet().requireView().findViewById(list), name);
        ((View) found.getParent().getParent()).performClick();
        Screens.settle();
    }

    private View row(String title) {
        return Taps.rowIn(root(), R.id.list, title);
    }

    private void waitForTitles(String... titles) {
        RecyclerView list = root().findViewById(R.id.list);
        Screens.waitUntil(() -> {
            List<String> shown = new ArrayList<>();
            if (list.isShown()) {
                for (ExpenseItem item : ((ExpenseAdapter) list.getAdapter()).getCurrentList()) {
                    shown.add(item.expense.title);
                }
            }
            return shown.equals(List.of(titles)) && list.getChildCount() > 0;
        });
        Screens.settle();
    }

    // The chips

    private List<String> chips() {
        Screens.settle();
        List<String> texts = new ArrayList<>();
        ViewGroup chips = (ViewGroup) ((ViewGroup) root().findViewById(R.id.filters)).getChildAt(0);
        for (int i = 0; i < chips.getChildCount(); i++) {
            if (chips.getChildAt(i).getVisibility() != View.VISIBLE) continue;
            texts.add(((Chip) chips.getChildAt(i)).getText().toString());
        }
        return texts;
    }

    private Chip filterChip(String text) {
        Screens.settle();
        return (Chip) Taps.find(root().findViewById(R.id.filters), text);
    }

    // The sheets

    private DialogFragment sheet() {
        return Taps.dialogOf(screen());
    }

    private void done() {
        sheet().requireView().findViewById(R.id.done).performClick();
        Screens.settle();
    }

    private TextView field(int id) {
        return sheet().requireView().findViewById(id);
    }

    private void set(int id, String text) {
        field(id).setText(text);
    }

    private static String text(View root, int id) {
        Screens.settle();
        return ((TextView) root.findViewById(id)).getText().toString();
    }

    private void save() {
        sheet().requireView().findViewById(R.id.save).performClick();
        Screens.settle();
    }

    // The bar of the selection

    private ActionBarContextView barView() {
        Screens.settle();
        return mActivity.findViewById(androidx.appcompat.R.id.action_mode_bar);
    }

    /** Its title, or null if there is no bar. */
    private String bar() {
        ActionBarContextView bar = barView();
        return bar == null || bar.getVisibility() != View.VISIBLE || bar.getTitle() == null
            ? null : bar.getTitle().toString();
    }

    private void action(int id) {
        ActionBarContextView bar = barView();
        for (int i = 0; i < bar.getChildCount(); i++) {
            if (!(bar.getChildAt(i) instanceof ActionMenuView)) continue;
            ((MenuItemImpl) ((ActionMenuView) bar.getChildAt(i)).getMenu().findItem(id)).invoke();
        }
        Screens.settle();
    }
}
