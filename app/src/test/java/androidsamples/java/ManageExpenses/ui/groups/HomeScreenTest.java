package androidsamples.java.ManageExpenses.ui.groups;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.view.View;
import android.widget.TextView;

import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.RecyclerView;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.GraphicsMode;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import androidsamples.java.ManageExpenses.MainActivity;
import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.data.repository.ExpenseRepository;
import androidsamples.java.ManageExpenses.data.repository.GroupResult;
import androidsamples.java.ManageExpenses.data.repository.UndoToken;
import androidsamples.java.ManageExpenses.logic.insights.CompareChoice;
import androidsamples.java.ManageExpenses.logic.search.SearchFilter;
import androidsamples.java.ManageExpenses.logic.time.Months;
import androidsamples.java.ManageExpenses.testing.Await;
import androidsamples.java.ManageExpenses.testing.Screens;
import androidsamples.java.ManageExpenses.testing.Taps;
import androidsamples.java.ManageExpenses.ui.common.SettingRow;
import androidsamples.java.ManageExpenses.ui.common.Ui;
import androidsamples.java.ManageExpenses.ui.compare.CompareFragment;
import androidsamples.java.ManageExpenses.ui.search.FoundExpensesFragment;
import androidsamples.java.ManageExpenses.ui.search.SearchViewModel;

/** What v8 added to the first screen: the total, years that close, and the menu of a group. */
@RunWith(AndroidJUnit4.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class HomeScreenTest {
    @Rule public final Screens screens = new Screens();

    private static final LocalDate TODAY = LocalDate.now();
    private static final int YEAR = TODAY.getYear();

    private ExpenseRepository mRepository;
    private MainActivity mActivity;
    private UUID mOld;
    private UUID mTrip;

    @Before
    public void addGroups() {
        mRepository = ExpenseRepository.getInstance();
        UUID now = month(YearMonth.from(TODAY));
        mOld = month(YearMonth.of(YEAR - 1, 5));
        month(YearMonth.of(YEAR - 1, 4));
        mTrip = Screens.addGroup("Goa trip");
        Screens.addExpense(now, "Lunch", TODAY.atTime(12, 0), 100_00);
        // The total goes by the date of an expense, not by its group.
        Screens.addExpense(mTrip, "Taxi", TODAY.withDayOfMonth(1).atTime(12, 0), 50_00);
        Screens.addExpense(mTrip, "Hotel", TODAY.withDayOfMonth(1).minusDays(1).atTime(12, 0), 7_00);
        Screens.addExpense(mOld, "Rent", LocalDate.of(YEAR - 1, 5, 2).atTime(12, 0), 1_000_00);
    }

    // The total

    @Test
    public void theTotal_isAboutTheChosenDays() {
        open();
        assertTotal("Total this month", "₹150.00");
        Screens.picture(mActivity, "home");
        chooseTotal(1);
        assertTotal("Total last month", "₹7.00");
        chooseTotal(2);
        assertTotal("Total this year", TODAY.getMonthValue() == 1 ? "₹150.00" : "₹157.00");
        chooseTotal(4);
        assertTotal("Total of all time", "₹1,157.00");

        chooseTotal(3);
        mActivity = Screens.recreate(); // the calendar must still know who asked
        Taps.confirmDate(screen()); // starts with today
        assertTotal("Total since " + Ui.formatShortDate(mActivity, TODAY),
            TODAY.getDayOfMonth() == 1 ? "₹150.00" : "₹100.00");
        Screens.close();
        open();
        assertTotal("Total since " + Ui.formatShortDate(mActivity, TODAY),
            TODAY.getDayOfMonth() == 1 ? "₹150.00" : "₹100.00");
    }

    @Test
    public void theTotal_canBeHidden_andBroughtBackInTheSettings() {
        open();
        chooseTotal(5);
        assertFalse(header().isShown());
        Ui.openTab(screen(), R.id.nav_settings, null);
        Screens.settle();
        SettingRow row = mActivity.findViewById(R.id.home_total);
        assertTrue(Taps.find(row, mActivity.getString(R.string.home_total_off)) != null);
        Taps.choose(screen(), row, 2);
        assertTrue(Taps.find(row, "This year") != null);
        Ui.openTab(screen(), R.id.nav_groups, null);
        Screens.waitUntil(() -> header().isShown()
            && Taps.find(header(), "Total this year") != null);
    }

    @Test
    public void theTotal_followsWhatIsAdded() {
        open();
        Screens.addExpense(mTrip, "Tea", TODAY.atTime(13, 0), 1_00);
        assertTotal("Total this month", "₹151.00");
    }

    @Test
    public void theTotal_saysWhatIsInOtherGroups() {
        open();
        assertDetail(2, "₹50.00");
        chooseTotal(1); // last month has no group, so there are no others
        assertDetail(1, null);
        chooseTotal(4);
        assertDetail(4, null);
        chooseTotal(0);
        assertDetail(2, "₹50.00");
        month(YearMonth.from(TODAY).minusMonths(1));
        chooseTotal(1);
        assertDetail(1, "₹7.00");
        Await.<UndoToken>result(done -> mRepository.deleteGroup(mTrip, done));
        assertDetail(0, null);
        chooseTotal(0);
        assertDetail(1, null);
    }

    private void assertDetail(int count, String elsewhere) {
        String text = mActivity.getResources().getQuantityString(
            R.plurals.expense_count, count, count);
        String detail = elsewhere == null ? text
            : mActivity.getString(R.string.home_total_elsewhere, text, elsewhere);
        Screens.waitUntil(() -> Taps.find(header(), detail) != null);
    }

    @Test
    public void theAmount_opensItsExpenses_andTheLabelTheChoice() {
        open();
        View label = header().findViewById(R.id.total_label);
        float dp = mActivity.getResources().getDisplayMetrics().density;
        assertTrue(label.getHeight() >= 48 * dp);
        assertTrue(label.isClickable() && header().isClickable());
        assertDetail(2, "₹50.00");
        assertEquals("read aloud", "Total this month: ₹150.00, 2 expenses, ₹50.00 of it in other groups",
            String.valueOf(header().getContentDescription()));
        Taps.twice(header());
        assertFound("Taxi", "Lunch");
        assertEquals(SearchFilter.ALL.withDates(TODAY.withDayOfMonth(1),
            TODAY.withDayOfMonth(TODAY.lengthOfMonth())), found().getFilter());
        mActivity.getOnBackPressedDispatcher().onBackPressed();
        Screens.waitUntil(() -> screen() instanceof GroupsFragment);

        chooseTotal(4);
        assertTotal("Total of all time", "₹1,157.00");
        header().performClick();
        assertFound("Rent", "Hotel", "Taxi", "Lunch");
        mActivity.onSupportNavigateUp();
        Screens.waitUntil(() -> screen() instanceof GroupsFragment);
    }

    private SearchViewModel found() {
        return new androidx.lifecycle.ViewModelProvider(screen()).get(SearchViewModel.class);
    }

    private void assertFound(String... titles) {
        Screens.waitUntil(() -> screen() instanceof FoundExpensesFragment);
        for (String title : titles) Taps.rowIn(root(), R.id.list, title);
        assertEquals(titles.length,
            ((RecyclerView) root().findViewById(R.id.list)).getAdapter().getItemCount());
    }

    // The years

    @Test
    public void earlierYears_areClosed_andAChoiceIsRemembered() {
        open();
        String now = Months.format(YearMonth.from(TODAY));
        String old = String.valueOf(YEAR - 1);
        assertRows(String.valueOf(YEAR), now, old + " · 2 groups", "Custom", "Goa trip");
        tap(old + " · 2 groups");
        assertRows(String.valueOf(YEAR), now, old, "May " + old, "Apr " + old, "Custom", "Goa trip");
        Screens.picture(mActivity, "home_all_open");
        tap(String.valueOf(YEAR));
        tap("Custom");
        List<String> rows = List.of(YEAR + " · 1 group", old, "May " + old, "Apr " + old,
            "Custom · 1 group");
        assertRows(rows.toArray(new String[0]));
        Screens.close();
        open();
        assertRows(rows.toArray(new String[0]));
    }

    @Test
    public void aNewYear_closesTheOneBefore_andASavedGroupIsNotHidden() {
        open();
        month(YearMonth.of(YEAR + 1, 1));
        assertRows(String.valueOf(YEAR + 1), "Jan " + (YEAR + 1), YEAR + " · 1 group",
            YEAR - 1 + " · 2 groups", "Custom", "Goa trip");
        OpenSections.setOpen(mActivity, null, false);
        assertRows(String.valueOf(YEAR + 1), "Jan " + (YEAR + 1), YEAR + " · 1 group",
            YEAR - 1 + " · 2 groups", "Custom · 1 group");
        mActivity.findViewById(R.id.new_group).performClick();
        Screens.waitUntil(() -> sheetView(R.id.save).isEnabled());
        sheetView(R.id.kind_custom).performClick();
        ((TextView) sheetView(R.id.name)).setText("Flat");
        sheetView(R.id.save).performClick();
        Screens.waitUntil(() -> screen() instanceof GroupsFragment);
        assertRows(String.valueOf(YEAR + 1), "Jan " + (YEAR + 1), YEAR + " · 1 group",
            YEAR - 1 + " · 2 groups", "Custom", "Flat", "Goa trip");
    }

    @Test
    public void headers_sayWhatATapDoes() {
        open();
        View closed = (View) Taps.rowIn(root(), R.id.list, YEAR - 1 + " · 2 groups");
        assertTrue(closed.isClickable());
        assertTrue(closed.getHeight() >= 48 * mActivity.getResources().getDisplayMetrics().density);
    }

    // The menu of a group

    @Test
    public void longPress_opensTheMenu_onlyOnce() {
        open();
        longPress("Goa trip");
        View row = Taps.rowIn(root(), R.id.list, "Goa trip");
        row.performLongClick();
        assertEquals(1, screen().getChildFragmentManager().getFragments().size());
        assertTrue(Taps.find(menu(), "Goa trip") != null);
        Screens.picture(mActivity, "group_menu");
        mActivity = Screens.recreate();
        menu().findViewById(R.id.edit_group).performClick();
        Screens.waitUntil(() -> screen() instanceof GroupEditorFragment);
        Screens.waitUntil(() ->
            "Goa trip".contentEquals(((TextView) sheetView(R.id.name)).getText()));
    }

    @Test
    public void menu_deletesAfterAQuestion_withUndo() {
        open();
        longPress("Goa trip");
        menu().findViewById(R.id.delete_group).performClick();
        Taps.confirm(screen());
        assertEquals("Group “Goa trip” deleted", Taps.message(mActivity));
        String now = Months.format(YearMonth.from(TODAY));
        assertRows(String.valueOf(YEAR), now, YEAR - 1 + " · 2 groups");
        assertTotal("Total this month", "₹100.00");
        Taps.messageButton(mActivity).performClick();
        assertRows(String.valueOf(YEAR), now, YEAR - 1 + " · 2 groups", "Custom", "Goa trip");
    }

    @Test
    public void menu_comparesWithOthers() {
        open();
        longPress("Goa trip");
        menu().findViewById(R.id.compare_group).performClick();
        Taps.pick(screen(), "May " + (YEAR - 1));
        Taps.dialogOf(screen()).requireView().findViewById(R.id.done).performClick();
        Screens.waitUntil(() -> screen() instanceof CompareFragment);
        assertEquals(2, CompareChoice.groups(mActivity).size());
        assertTrue(CompareChoice.groups(mActivity).containsAll(List.of(mOld, mTrip)));
        assertNull("picked by hand", CompareChoice.rule(mActivity));
    }

    @Test
    public void largeFont() {
        RuntimeEnvironment.setFontScale(2);
        open();
        Screens.picture(mActivity, "large_font_home");
        longPress(Months.format(YearMonth.from(TODAY)));
        Screens.picture(mActivity, "large_font_group_menu");
    }

    // Helpers

    private void open() {
        mActivity = Screens.open();
        Screens.waitUntil(() -> !rows().isEmpty() && header() != null);
    }

    private UUID month(YearMonth month) {
        return Await.<GroupResult>result(done -> mRepository.addMonthGroup(month, done)).group.id;
    }

    private Fragment screen() {
        return Screens.screen(mActivity);
    }

    private View root() {
        return screen().requireView();
    }

    private View sheetView(int id) {
        return screen().requireView().findViewById(id);
    }

    private View menu() {
        return Taps.dialogOf(screen()).requireView();
    }

    private View header() {
        return mActivity.findViewById(R.id.total_header);
    }

    private void chooseTotal(int index) {
        header().findViewById(R.id.total_label).performClick();
        Taps.choose(screen(), index);
    }

    private void assertTotal(String label, String amount) {
        Screens.waitUntil(() -> Taps.find(header(), label) != null
            && Taps.find(header(), amount) != null);
    }

    private void longPress(String name) {
        Taps.rowIn(root(), R.id.list, name).performLongClick();
        Screens.settle();
    }

    private void tap(String row) {
        Taps.rowIn(root(), R.id.list, row).performClick();
        Screens.settle();
    }

    private List<String> rows() {
        Screens.settle();
        RecyclerView list = root().findViewById(R.id.list);
        List<String> rows = new ArrayList<>();
        for (int i = 0; i < list.getChildCount(); i++) {
            View row = list.getChildAt(i);
            TextView title = row.findViewById(R.id.section_title);
            if (title == null) title = row.findViewById(R.id.name);
            rows.add(title.getText().toString());
        }
        return rows;
    }

    private void assertRows(String... expected) {
        try {
            Screens.waitUntil(() -> rows().equals(List.of(expected)));
        } catch (AssertionError e) {
            assertEquals(List.of(expected), rows());
        }
    }
}
