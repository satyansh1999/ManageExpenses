package androidsamples.java.ManageExpenses;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.appcompat.view.menu.MenuItemImpl;
import androidx.appcompat.widget.ActionBarContextView;
import androidx.appcompat.widget.ActionMenuView;
import androidx.fragment.app.DialogFragment;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.RecyclerView;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.google.android.material.chip.Chip;
import com.google.android.material.datepicker.MaterialDatePicker;
import com.google.android.material.textfield.TextInputLayout;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.GraphicsMode;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

/** The tab Search: filters, results, and changing several of them together. */
@RunWith(AndroidJUnit4.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class SearchScreenTest {
    private static final Category FOOD = BuiltInLabels.CATEGORIES.get(0);

    @Rule public final Screens screens = new Screens();

    private ExpenseRepository mRepository;
    private MainActivity mActivity;
    private UUID mTrip;
    private UUID mHome;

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
        Screens.settle();
    }

    @Test
    public void asksForASearchFirst_thenShowsCountTotalAndGroups() {
        assertTrue(mActivity.findViewById(R.id.empty).isShown());
        assertNull(Taps.find(root(), "Lunch box"));
        type("LUNCH");
        waitForTitles("Lunch box", "Café lunch");
        assertTrue(shows("224.00"));
        assertTrue(shows("2 expenses"));
        assertTrue(((TextView) row("Café lunch").findViewById(R.id.date)).getText().toString()
            .startsWith("Goa trip"));
        type("cafe");
        waitForTitles("Café lunch");
        assertTrue(shows("1 expense"));
        type("  ");
        Screens.waitUntil(() -> mActivity.findViewById(R.id.empty).isShown());
        assertTrue(shows("Find an expense"));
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
        assertFalse(mActivity.findViewById(R.id.total_header).isShown());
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
    public void filterSheet_setsEverything_andChipsTakeItAway() {
        type("e");
        Taps.twice(mActivity.findViewById(R.id.filter));
        assertEquals(1, screen().getChildFragmentManager().getFragments().size());
        chip(R.id.categories, "Not set").performClick();
        chip(R.id.types, "Need").performClick();
        set(R.id.min, "100");
        mActivity = Screens.recreate(); // everything entered survives
        assertTrue(chip(R.id.categories, "Not set").isChecked());
        assertTrue(chip(R.id.types, "Need").isChecked());
        assertEquals("100", field(R.id.min).getText().toString());
        set(R.id.max, "20000");
        sheet().requireView().findViewById(R.id.groups).performClick();
        View picker = Taps.dialogOf(sheet()).requireView();
        Taps.rowIn(picker, R.id.choices, "Home").performClick();
        picker.findViewById(R.id.done).performClick();
        Screens.settle();
        assertEquals("Home", text(R.id.groups));
        Taps.twice(sheet().requireView().findViewById(R.id.save));
        assertFalse(Taps.hasDialog(screen()));

        assertEquals(SearchFilter.ALL.withText("e").withAmounts(10_000L, 2_000_000L)
            .withGroups(List.of(mHome)).withTypes(List.of(BuiltInLabels.NEED))
            .withCategories(List.of(SearchFilter.NOT_SET)), filter());
        waitForTitles("Rent");
        assertEquals(List.of("100.00 – 20,000.00", "Home", "No category", "Need", "Remove all"),
            chips());
        assertEquals("Remove filter: Need", filterChip("Need").getContentDescription().toString());

        Taps.twice(filterChip("No category"));
        assertEquals(List.of("100.00 – 20,000.00", "Home", "Need", "Remove all"), chips());
        filterChip("Need").performCloseIconClick();
        filterChip("100.00 – 20,000.00").performClick();
        assertEquals("one filter needs no second cross", List.of("Home"), chips());
        waitForTitles("Rent"); // "e" is not in "Lunch box"
        filterChip("Home").performClick();
        assertEquals(SearchFilter.ALL.withText("e"), filter());
    }

    @Test
    public void removeAll_keepsTheText() {
        open(SearchFilter.ALL.withText("lunch").withGroups(List.of(mTrip))
            .withCategories(List.of(FOOD.id)));
        waitForTitles("Café lunch");
        filterChip("Remove all").performClick();
        waitForTitles("Lunch box", "Café lunch");
        assertEquals("lunch", text(root(), R.id.text));
        assertEquals(Collections.emptyList(), chips());
    }

    @Test
    public void dates_arePickedAndRemoved_andTheWrongWayRoundIsAnError() {
        mActivity.findViewById(R.id.filter).performClick();
        Screens.settle();
        assertEquals("From: any date", text(R.id.from));
        Taps.twice(sheet().requireView().findViewById(R.id.from));
        assertEquals(1, sheet().getChildFragmentManager().getFragments().size());
        mActivity = Screens.recreate(); // the calendar must still know who asked
        ok();
        LocalDate today = LocalDate.now();
        String date = ActiveFilters.formatDate(mActivity, today);
        assertEquals("From: " + date, text(R.id.from));
        save();
        assertEquals(List.of("From " + date), chips());

        open(SearchFilter.ALL.withDates(today.plusDays(2), today.minusDays(2)));
        mActivity.findViewById(R.id.filter).performClick();
        Screens.settle();
        assertTrue(sheet().requireView().findViewById(R.id.dates_error).isShown());
        save();
        assertTrue("stays open", Taps.hasDialog(screen()));
        sheet().requireView().findViewById(R.id.remove_from).performClick();
        save();
        assertFalse(Taps.hasDialog(screen()));
        assertEquals(SearchFilter.ALL.withDates(null, today.minusDays(2)), filter());
    }

    @Test
    public void wrongAmounts_areErrors() {
        mActivity.findViewById(R.id.filter).performClick();
        Screens.settle();
        set(R.id.min, "abc");
        set(R.id.max, "5");
        save();
        assertTrue(((TextInputLayout) sheet().requireView().findViewById(R.id.min_layout))
            .getError().length() > 0);
        set(R.id.min, "100");
        save();
        assertEquals("Enter at least 100.00", String.valueOf(((TextInputLayout)
            sheet().requireView().findViewById(R.id.max_layout)).getError()));
        set(R.id.max, "");
        save();
        assertEquals(SearchFilter.ALL.withAmounts(10_000L, null), filter());
    }

    @Test
    public void clearAll_andCancel() {
        SearchFilter before = SearchFilter.ALL.withTypes(List.of(BuiltInLabels.WANT))
            .withAmounts(1L, 2_000_000L).withGroups(List.of(mTrip));
        open(before);
        for (int button : new int[] {R.id.cancel, R.id.save}) {
            mActivity.findViewById(R.id.filter).performClick();
            Screens.settle();
            assertTrue(chip(R.id.types, "Want").isChecked());
            sheet().requireView().findViewById(R.id.clear).performClick();
            assertFalse(chip(R.id.types, "Want").isChecked());
            assertEquals("", field(R.id.max).getText().toString());
            assertEquals("All groups", text(R.id.groups));
            sheet().requireView().findViewById(button).performClick();
            Screens.settle();
            assertEquals(button == R.id.cancel ? before : SearchFilter.ALL, filter());
        }
    }

    @Test
    public void filter_survivesRotation_andOtherTabs() {
        open(SearchFilter.ALL.withGroups(List.of(mHome)));
        type("rent");
        waitForTitles("Rent");
        mActivity = Screens.recreate();
        waitForTitles("Rent");
        assertEquals(List.of("Home"), chips());
        Ui.openTab(screen(), R.id.nav_groups, null);
        Screens.settle();
        Ui.openTab(screen(), R.id.nav_search, null);
        waitForTitles("Rent");
        assertEquals("rent", text(root(), R.id.text));
    }

    @Test
    public void whatIsDeleted_isNamedAsSuch_andFindsNothing() {
        open(SearchFilter.ALL.withCategories(List.of(new UUID(1, 2))).withGroups(List.of(mTrip)));
        Screens.waitUntil(() -> chips().contains("Deleted category"));
        assertTrue(shows("Nothing found"));
        Await.<UndoToken>result(done -> mRepository.deleteGroup(mTrip, done));
        Screens.waitUntil(() -> chips().contains("Deleted group"));
        filterChip("Deleted group").performClick();
        filterChip("Deleted category").performClick();
        assertEquals(SearchFilter.ALL, filter());
    }

    @Test
    public void manyOfAKind_shareOneChip() {
        List<UUID> four = new ArrayList<>();
        for (Category category : BuiltInLabels.CATEGORIES.subList(0, 4)) four.add(category.id);
        open(SearchFilter.ALL.withCategories(four));
        Screens.waitUntil(() -> chips().equals(List.of("4 categories")));
        filterChip("4 categories").performClick();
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
        assertTrue(shows("15,000.00"));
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
        assertTrue(shows("224.00"));
    }

    @Test
    public void selection_survivesRotation_andEndsWithoutAFilter() {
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
        Screens.waitUntil(() -> bar() == null);
        assertTrue(mActivity.findViewById(R.id.empty).isShown());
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

    // Chips of the active filters

    private List<String> chips() {
        Screens.settle();
        List<String> texts = new ArrayList<>();
        ViewGroup chips = root().findViewById(R.id.filters);
        for (int i = 0; i < chips.getChildCount(); i++) {
            texts.add(((Chip) chips.getChildAt(i)).getText().toString());
        }
        return texts;
    }

    private Chip filterChip(String text) {
        Screens.settle();
        return (Chip) Taps.find(root().findViewById(R.id.filters), text);
    }

    // The sheet

    private DialogFragment sheet() {
        return Taps.dialogOf(screen());
    }

    private Chip chip(int group, String text) {
        View chips = sheet().requireView().findViewById(group);
        Screens.waitUntil(() -> Taps.find(chips, text) != null);
        return (Chip) Taps.find(chips, text);
    }

    private TextView field(int id) {
        return sheet().requireView().findViewById(id);
    }

    private void set(int id, String text) {
        field(id).setText(text);
    }

    private String text(int id) {
        return text(sheet().requireView(), id);
    }

    private static String text(View root, int id) {
        Screens.settle();
        return ((TextView) root.findViewById(id)).getText().toString();
    }

    private void save() {
        sheet().requireView().findViewById(R.id.save).performClick();
        Screens.settle();
    }

    /** Agrees to the day that the calendar has selected. */
    private void ok() {
        MaterialDatePicker<?> calendar = (MaterialDatePicker<?>) Taps.dialogOf(sheet());
        calendar.requireDialog().findViewById(com.google.android.material.R.id.confirm_button)
            .performClick();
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
