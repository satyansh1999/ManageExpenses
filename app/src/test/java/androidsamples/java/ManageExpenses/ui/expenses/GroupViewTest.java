package androidsamples.java.ManageExpenses.ui.expenses;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.graphics.Rect;
import android.view.Menu;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.Button;
import android.widget.TextView;

import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.RecyclerView;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.google.android.material.chip.Chip;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.GraphicsMode;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import androidsamples.java.ManageExpenses.MainActivity;
import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.data.database.BuiltInLabels;
import androidsamples.java.ManageExpenses.data.model.Category;
import androidsamples.java.ManageExpenses.data.model.Expense;
import androidsamples.java.ManageExpenses.data.repository.ExpenseRepository;
import androidsamples.java.ManageExpenses.data.repository.GroupResult;
import androidsamples.java.ManageExpenses.logic.insights.CompareChoice;
import androidsamples.java.ManageExpenses.logic.search.SortOrder;
import androidsamples.java.ManageExpenses.logic.time.Months;
import androidsamples.java.ManageExpenses.testing.Await;
import androidsamples.java.ManageExpenses.testing.ScreenScan;
import androidsamples.java.ManageExpenses.testing.Screens;
import androidsamples.java.ManageExpenses.testing.Taps;
import androidsamples.java.ManageExpenses.ui.common.Ui;
import androidsamples.java.ManageExpenses.ui.compare.CompareFragment;
import androidsamples.java.ManageExpenses.ui.groups.GroupEditorFragment;
import androidsamples.java.ManageExpenses.ui.groups.GroupsFragment;
import androidsamples.java.ManageExpenses.ui.groups.GroupsFragmentDirections;
import androidsamples.java.ManageExpenses.ui.theme.ColourTheme;
import androidsamples.java.ManageExpenses.ui.theme.ThemePrefs;

/** The screen of one group: where the money went, other months, the order and the menu. */
@RunWith(AndroidJUnit4.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class GroupViewTest {
    @Rule public final Screens screens = new Screens();

    /** In this year, so that dates in it need no year. */
    private static final YearMonth MAY = YearMonth.of(LocalDate.now().getYear(), 5);
    private static final Category FOOD = BuiltInLabels.CATEGORIES.get(0);
    private static final Category TRAVEL = BuiltInLabels.CATEGORIES.get(2);
    private static final Category RENT = BuiltInLabels.CATEGORIES.get(3);
    private static final UUID NEED = BuiltInLabels.NEED;
    private static final UUID WANT = BuiltInLabels.TYPES.get(1).id;

    private ExpenseRepository mRepository;
    private MainActivity mActivity;
    private UUID mMay;

    @Before
    public void addExpenses() {
        mRepository = ExpenseRepository.getInstance();
        mMay = month(MAY);
        add(mMay, "Flat", MAY.atDay(1), 1_800_000, RENT.id, NEED);
        add(mMay, "Lunch", MAY.atDay(14), 125_000, FOOD.id, WANT);
        add(mMay, "Groceries for the party", MAY.atDay(12), 485_050, FOOD.id,
            NEED);
        add(mMay, "Train", MAY.atDay(9), 74_000, TRAVEL.id, WANT);
        add(mMay, "Something", MAY.atDay(3), 20_000, null, null);
        // Dated outside the month of its group.
        add(mMay, "Hotel", MAY.minusMonths(1).atDay(28), 96_000, TRAVEL.id, null);
    }

    // Where the money went

    @Test
    public void theLargestCategories_areInOneLine_whichOpensAll() {
        openMay();
        assertTrue(view(R.id.shares).isShown());
        assertEquals("Rent\u00A069% · Food\u00A023% · Travel\u00A07%", text(R.id.shares_text));
        assertEquals("By category: Rent 69%, Food 23%, Travel 7%",
            view(R.id.shares).getContentDescription().toString().replace('\u00A0', ' '));
        AccessibilityNodeInfo info = view(R.id.shares).createAccessibilityNodeInfo();
        assertEquals(Button.class.getName(), info.getClassName().toString());
        Taps.twice(view(R.id.shares));
        assertEquals(1, screen().getChildFragmentManager().getFragments().size());
        assertEquals(List.of("Rent · 69%|₹18,000.00", "Food · 23%|₹6,100.50",
            "Travel · 7%|₹1,700.00", "Not set · 1%|₹200.00"), rows(R.id.categories));
        assertEquals(List.of("Need · 88%|₹22,850.50", "Want · 8%|₹1,990.00",
            "Not set · 4%|₹1,160.00"), rows(R.id.types));
        assertEquals(View.GONE, sheet(R.id.below_zero).getVisibility());
        Screens.picture(mActivity, "group_shares");
    }

    @Test
    public void aCategoryOrAType_becomesTheFilter() {
        openMay();
        view(R.id.shares).performClick();
        mActivity = Screens.recreate();
        tapRow(R.id.types, "Need · 88%");
        assertFalse(Taps.hasDialog(screen()));
        waitFor("2 of 6 expenses");
        assertEquals("Need", chip(R.id.filter_type));
        assertEquals("the shares follow the filter", "Rent\u00A079% · Food\u00A021%",
            text(R.id.shares_text));
        view(R.id.shares).performClick();
        assertEquals(List.of("Rent · 79%|₹18,000.00", "Food · 21%|₹4,850.50"),
            rows(R.id.categories));
        mActivity = Screens.closeInBackgroundAndReturn();
        Screens.waitUntil(() -> !rows(R.id.categories).isEmpty());
        tapRow(R.id.categories, "Food · 21%");
        waitFor("1 of 6 expenses");
        assertEquals("Food", chip(R.id.filter_category));
        assertEquals("Need", chip(R.id.filter_type));
        assertEquals("a single category", View.GONE, view(R.id.shares).getVisibility());
    }

    @Test
    public void notSet_becomesTheFilterToo() {
        openMay();
        view(R.id.shares).performClick();
        tapRow(R.id.categories, "Not set · 1%");
        waitFor("1 of 6 expenses");
        assertEquals(mActivity.getString(R.string.filter_no_category), chip(R.id.filter_category));
    }

    @Test
    public void amountsBelowZero_haveNoShare_andThisIsSaid() {
        UUID trip = Screens.addGroup("Trip");
        add(trip, "Lunch", MAY.atDay(1), 1_000, FOOD.id, null);
        add(trip, "Refund", MAY.atDay(1), -400, TRAVEL.id, null);
        open(trip, "Trip");
        row("Lunch"); // the shares come with the rows
        assertEquals("Food\u00A0100%", text(R.id.shares_text));
        view(R.id.shares).performClick();
        assertEquals(List.of("Food · 100%|₹10.00", "Travel|-₹4.00"), rows(R.id.categories));
        assertEquals(View.VISIBLE, sheet(R.id.below_zero).getVisibility());
        assertEquals("nobody has set a type", View.GONE, sheet(R.id.types).getVisibility());
        Screens.picture(mActivity, "group_shares_below_zero");
    }

    // Other months

    @Test
    public void months_leadToTheNearestOnes_andBackLeadsHome() {
        UUID jan = month(MAY.withMonth(1));
        month(MAY.withMonth(8));
        Screens.addGroup("Trip");
        openMay();
        String name = Months.format(MAY.withMonth(1));
        Screens.waitUntil(() -> view(R.id.previous_month).isEnabled());
        assertEquals("Previous month: " + name, description(R.id.previous_month));
        assertEquals("Next month: " + Months.format(MAY.withMonth(8)), description(R.id.next_month));
        Taps.twice(view(R.id.previous_month));
        Screens.waitUntil(() -> name.contentEquals(toolbar().getTitle()));
        Screens.waitUntil(() -> view(R.id.next_month).isEnabled());
        assertFalse(view(R.id.previous_month).isEnabled());
        assertEquals("Previous month", description(R.id.previous_month));
        assertEquals("Next month: " + Months.format(MAY), description(R.id.next_month));
        assertEquals(jan, ExpensesFragmentArgs.fromBundle(screen().requireArguments()).getGroupId());
        mActivity = Screens.recreate();
        Screens.waitUntil(() -> view(R.id.next_month).isEnabled());
        view(R.id.next_month).performClick();
        Screens.waitUntil(() -> Months.format(MAY).contentEquals(toolbar().getTitle()));
        mActivity.getOnBackPressedDispatcher().onBackPressed();
        assertTrue(screen() instanceof GroupsFragment);
    }

    @Test
    public void aCustomGroup_hasNoOtherMonths() {
        open(Screens.addGroup("Trip"), "Trip");
        waitFor(mActivity.getString(R.string.no_expenses));
        assertEquals(View.GONE, view(R.id.month_steps).getVisibility());
        assertEquals(View.GONE, view(R.id.shares).getVisibility());
    }

    // The rows

    @Test
    public void rows_areShort_andSpokenInFull() {
        openMay();
        String day = Ui.formatDay(MAY.atDay(14).atTime(12, 0)).replace(' ', '\u00A0');
        assertRow("Lunch", day + " · Food · ●\u00A0Want",
            Ui.formatDate(mActivity, MAY.atDay(14).atTime(12, 0)) + ", Food, Want");
        assertRow("Hotel", "Apr\u00A028 · Travel",
            Ui.formatDate(mActivity, MAY.withMonth(4).atDay(28).atTime(12, 0)) + ", Travel");
        assertRow("Something", Ui.formatDay(MAY.atDay(3).atTime(12, 0)).replace(' ', '\u00A0'),
            Ui.formatDate(mActivity, MAY.atDay(3).atTime(12, 0)));
        assertEquals(View.GONE, row("Lunch").findViewById(R.id.labels).getVisibility());
    }

    @Test
    public void anotherYear_isNamed() {
        UUID trip = Screens.addGroup("Trip");
        add(trip, "Taxi", LocalDate.of(2020, 2, 14), 5_000, null, WANT);
        open(trip, "Trip");
        assertRow("Taxi", "Feb\u00A014,\u00A02020 · ●\u00A0Want", "Fri, Feb 14, 2020, Want");
    }

    // The order and the menu

    @Test
    public void theOrder_isChosen_andKept() {
        openMay();
        assertEquals("Lunch", firstRow());
        sort(SortOrder.LARGEST_FIRST);
        Screens.waitUntil(() -> firstRow().equals("Flat"));
        sort(SortOrder.OLDEST_FIRST);
        Screens.waitUntil(() -> firstRow().equals("Hotel"));
        assertNull("no message", org.robolectric.shadows.ShadowToast.getLatestToast());
        mActivity = Screens.recreate();
        Screens.waitUntil(() -> firstRow().equals("Hotel"));
        action(R.id.sort);
        assertEquals(SortOrder.OLDEST_FIRST.ordinal(),
            Taps.options(screen()).getCheckedItemPosition());
        Screens.picture(mActivity, "group_sort");
    }

    @Test
    public void theToolbar_hasAddSeveralSortAndTheMenu() {
        openMay();
        Menu menu = toolbar().getMenu();
        List<String> visible = new ArrayList<>();
        for (int i = 0; i < menu.size(); i++) {
            if (menu.getItem(i).isVisible()) visible.add(menu.getItem(i).getTitle().toString());
        }
        assertEquals(List.of("Add several", "Sort", "More"), visible);
        action(R.id.more);
        action(R.id.more);
        assertEquals(1, screen().getChildFragmentManager().getFragments().size());
        Screens.picture(mActivity, "group_menu_inside");
        mActivity = Screens.recreate();
        Taps.dialogOf(screen()).requireView().findViewById(R.id.edit_group).performClick();
        Screens.settle();
        assertTrue(screen() instanceof GroupEditorFragment);
    }

    @Test
    public void theMenu_compares() {
        UUID jan = month(MAY.withMonth(1));
        openMay();
        Taps.inGroupMenu(mActivity, R.id.compare_group);
        Taps.pick(screen(), Months.format(MAY.withMonth(1)));
        Taps.dialogOf(screen()).requireView().findViewById(R.id.done).performClick();
        Screens.waitUntil(() -> screen() instanceof CompareFragment);
        assertEquals(Set.of(jan, mMay), new HashSet<>(CompareChoice.groups(mActivity)));
    }

    // For screen readers

    @Test
    public void theTotalOfAFilter_isAnnounced() {
        openMay();
        TextView detail = mActivity.findViewById(R.id.total_detail);
        assertEquals(View.ACCESSIBILITY_LIVE_REGION_POLITE, detail.getAccessibilityLiveRegion());
        view(R.id.shares).performClick();
        tapRow(R.id.categories, "Travel · 7%");
        waitFor("2 of 6 expenses");
        assertEquals("₹1,700.00, 2 of 6 expenses", detail.getContentDescription());
        assertEquals("Total of these expenses, ₹1,700.00, 2 of 6 expenses",
            description(R.id.total_header));
        mActivity.onSupportNavigateUp();
        Screens.settle();
        TextView home = mActivity.findViewById(R.id.total_detail);
        assertEquals(View.ACCESSIBILITY_LIVE_REGION_NONE, home.getAccessibilityLiveRegion());
    }

    // Pictures

    @Test
    public void pictures() {
        month(MAY.minusMonths(1));
        for (ThemePrefs.Mode mode : new ThemePrefs.Mode[] {
            ThemePrefs.Mode.LIGHT, ThemePrefs.Mode.DARK}) {
            Screens.use(ColourTheme.NAVY, mode);
            draw("group_" + mode.key);
        }
    }

    @Test
    public void landscape_showsExpenses() {
        month(MAY.minusMonths(1));
        RuntimeEnvironment.setQualifiers(Screens.LANDSCAPE);
        openMay();
        Screens.waitUntil(() -> view(R.id.previous_month).isEnabled());
        Screens.picture(mActivity, "group_landscape");
        RecyclerView list = mActivity.findViewById(R.id.list);
        Rect first = new Rect();
        assertTrue(list.getChildAt(0).getGlobalVisibleRect(first));
        assertEquals("the first row is not whole", list.getChildAt(0).getHeight(), first.height());
        assertTrue("there is no second row", list.getChildAt(1).getGlobalVisibleRect(new Rect()));
        view(R.id.shares).performClick();
        Screens.picture(mActivity, "group_landscape_shares");
    }

    @Test
    public void largeFont_cutsNothingOff() {
        month(MAY.minusMonths(1));
        ScreenScan scan = new ScreenScan();
        for (String size : new String[] {Screens.PHONE, Screens.LANDSCAPE}) {
            RuntimeEnvironment.setQualifiers(size);
            RuntimeEnvironment.setFontScale(2);
            scan.setTheme("font 2 " + size);
            String name = size.equals(Screens.PHONE) ? "group_large_font" : "group_large_landscape";
            openMay();
            Screens.waitUntil(() -> view(R.id.previous_month).isEnabled());
            scan.scan(mActivity, "group");
            Screens.picture(mActivity, name);
            Rect next = new Rect();
            assertTrue(view(R.id.next_month).getGlobalVisibleRect(next));
            assertEquals("pushed out", view(R.id.next_month).getWidth(), next.width());
            view(R.id.shares).performClick();
            scan.scan(mActivity, "shares");
            Screens.picture(mActivity, name + "_shares");
            Screens.close();
        }
        scan.assertNoProblems();
    }

    @Test
    public void scan_inLightAndDark() {
        month(MAY.minusMonths(1));
        ScreenScan scan = new ScreenScan();
        for (ThemePrefs.Mode mode : new ThemePrefs.Mode[] {
            ThemePrefs.Mode.LIGHT, ThemePrefs.Mode.DARK}) {
            Screens.use(ColourTheme.NAVY, mode);
            scan.setTheme(mode.key);
            openMay();
            Screens.waitUntil(() -> view(R.id.previous_month).isEnabled());
            scan.scan(mActivity, "group");
            view(R.id.shares).performClick();
            scan.scan(mActivity, "shares");
            Screens.close();
        }
        scan.assertNoProblems();
    }

    private void draw(String name) {
        openMay();
        Screens.waitUntil(() -> view(R.id.previous_month).isEnabled());
        Screens.picture(mActivity, name);
        view(R.id.shares).performClick();
        Screens.picture(mActivity, name + "_shares");
        tapRow(R.id.types, "Need · 88%");
        waitFor("2 of 6 expenses");
        Screens.picture(mActivity, name + "_filtered");
        Screens.close();
    }

    // Helpers

    private UUID month(YearMonth month) {
        return Await.<GroupResult>result(done -> mRepository.addMonthGroup(month, done)).group.id;
    }

    private void add(UUID group, String title, LocalDate date, long amount, UUID category,
                     UUID type) {
        Await.<Boolean>result(done -> mRepository.addExpense(new Expense(UUID.randomUUID(), group,
            title, date.atTime(12, 0), amount, category, type), done));
    }

    private void openMay() {
        open(mMay, Months.format(MAY));
        row("Lunch");
    }

    private void open(UUID id, String name) {
        mActivity = Screens.open();
        Ui.navigate(screen(), GroupsFragmentDirections.openGroup(id, name));
        Screens.settle();
    }

    private Fragment screen() {
        return Screens.screen(mActivity);
    }

    private View view(int id) {
        return screen().requireView().findViewById(id);
    }

    private String text(int id) {
        return ((TextView) view(id)).getText().toString();
    }

    private String description(int id) {
        return view(id).getContentDescription().toString();
    }

    private String chip(int id) {
        return ((Chip) view(id)).getText().toString();
    }

    private View sheet(int id) {
        return Taps.dialogOf(screen()).requireView().findViewById(id);
    }

    private androidx.appcompat.widget.Toolbar toolbar() {
        return mActivity.findViewById(R.id.toolbar);
    }

    private void action(int id) {
        toolbar().getMenu().performIdentifierAction(id, 0);
        Screens.settle();
    }

    private void sort(SortOrder order) {
        action(R.id.sort);
        Taps.choose(screen(), order.ordinal());
    }

    private View row(String title) {
        return Taps.rowIn(screen().requireView(), R.id.list, title);
    }

    private void assertRow(String title, String line, String spoken) {
        RecyclerView list = view(R.id.list).findViewById(R.id.list);
        Screens.waitUntil(() -> list.getAdapter().getItemCount() > 0);
        TextView date = row(title).findViewById(R.id.date);
        assertEquals(line, date.getText().toString());
        assertEquals(spoken, date.getContentDescription().toString());
    }

    private String firstRow() {
        Screens.settle();
        View row = ((RecyclerView) view(R.id.list)).getChildAt(0);
        return row == null ? "" : ((TextView) row.findViewById(R.id.title)).getText().toString();
    }

    private void waitFor(String text) {
        Screens.waitUntil(() -> Taps.find(screen().requireView(), text) != null);
        assertNotNull(text);
    }

    /** The rows of the sheet: "Food · 23%|₹6,100.50". */
    private List<String> rows(int list) {
        android.view.ViewGroup rows = (android.view.ViewGroup) sheet(list);
        List<String> texts = new ArrayList<>();
        for (int i = 0; i < rows.getChildCount(); i++) {
            texts.add(((TextView) rows.getChildAt(i).findViewById(R.id.name)).getText() + "|"
                + ((TextView) rows.getChildAt(i).findViewById(R.id.amount)).getText());
        }
        return texts;
    }

    private void tapRow(int list, String name) {
        TextView[] found = new TextView[1];
        Screens.waitUntil(() -> (found[0] = Taps.find(sheet(list), name)) != null);
        ((View) found[0].getParent().getParent()).performClick();
        Screens.settle();
    }
}
