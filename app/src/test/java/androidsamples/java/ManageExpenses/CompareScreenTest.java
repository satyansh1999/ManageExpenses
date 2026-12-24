package androidsamples.java.ManageExpenses;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.view.ViewCompat;
import androidx.core.view.ViewCompat;
import androidx.recyclerview.widget.RecyclerView;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.time.YearMonth;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

/** The tab Compare: which groups, the four views, and the way from a bar to the search. */
@RunWith(AndroidJUnit4.class)
public class CompareScreenTest {
    private static final UUID FOOD = BuiltInLabels.CATEGORIES.get(0).id;

    @Rule public final Screens screens = new Screens();

    private ExpenseRepository mRepository;
    private MainActivity mActivity;
    private UUID mJan;
    private UUID mFeb;
    private UUID mMar;
    private UUID mApr;

    @Before
    public void addGroups() {
        mRepository = ExpenseRepository.getInstance();
        mJan = addMonth(1);
        mFeb = addMonth(2);
        mMar = addMonth(3);
        mApr = addMonth(4);
        add(mFeb, 2, 3, 10_000, FOOD, BuiltInLabels.NEED);
        add(mFeb, 2, 20, 5_000, null, null);
        add(mMar, 3, 10, 40_000, FOOD, BuiltInLabels.WANT);
        add(mApr, 4, 30, 2_500, null, BuiltInLabels.NEED);
    }

    @Test
    public void startsWithTheLatestThree() {
        openCompare();
        assertEquals("Feb 2025, Mar 2025, Apr 2025", groups());
        assertEquals("Feb 2025: ₹150.00", bar(0).getContentDescription().toString());
        assertEquals("₹400.00", Taps.find(bar(1), "₹400.00").getText().toString());
        assertEquals("Compared groups: Feb 2025, Mar 2025, Apr 2025",
            mActivity.findViewById(R.id.groups).getContentDescription().toString());
    }

    @Test
    public void cards_startWithAHeadingForScreenReaders() {
        CompareChoice.setGroups(app(), List.of(mFeb, mMar));
        openCompare();
        tap(R.id.view_categories);
        View card = list().findViewHolderForAdapterPosition(1).itemView;
        assertTrue(ViewCompat.isAccessibilityHeading(card.findViewById(R.id.heading)));
        assertFalse(ViewCompat.isAccessibilityHeading(card));
        // The types of a group are read as one item, bars and all.
        tap(R.id.view_types);
        card = list().findViewHolderForAdapterPosition(1).itemView;
        assertTrue(ViewCompat.isAccessibilityHeading(card));
        assertFalse(ViewCompat.isAccessibilityHeading(card.findViewById(R.id.heading)));
        tap(R.id.view_days);
        assertTrue(ViewCompat.isAccessibilityHeading(mActivity.findViewById(R.id.title)));
    }

    @Test
    public void choice_isRememberedByTheNextStartOfTheApp() {
        openCompare();
        choose("Feb 2025", "Jan 2025");
        waitForGroups("Jan 2025, Mar 2025, Apr 2025");
        tap(R.id.view_types);
        Screens.close();
        openCompare();
        assertEquals("Jan 2025, Mar 2025, Apr 2025", groups());
        assertTrue(isShown(CompareChoice.View.TYPES));
        assertEquals(3, list().getAdapter().getItemCount());
    }

    @Test
    public void picker_needsTwoGroups_andASecondTapDoesNothing() {
        openCompare();
        Taps.twice(mActivity.findViewById(R.id.groups));
        assertEquals(1, Screens.screen(mActivity).getChildFragmentManager().getFragments().size());
        View sheet = Taps.dialogOf(Screens.screen(mActivity)).requireView();
        for (String name : new String[] {"Feb 2025", "Mar 2025"}) {
            Taps.rowIn(sheet, R.id.choices, name).performClick();
            Screens.settle();
        }
        assertFalse(sheet.findViewById(R.id.done).isEnabled());
        Taps.rowIn(sheet, R.id.choices, "Jan 2025").performClick();
        Screens.settle();
        mActivity = Screens.recreate();
        sheet = Taps.dialogOf(Screens.screen(mActivity)).requireView();
        Taps.rowIn(sheet, R.id.choices, "Jan 2025");
        Taps.twice(sheet.findViewById(R.id.done));
        waitForGroups("Jan 2025, Apr 2025");
    }

    @Test
    public void deletedGroup_isLeftOut_andComesBackWithUndo() {
        openCompare();
        choose("Feb 2025", "Jan 2025");
        waitForGroups("Jan 2025, Mar 2025, Apr 2025");
        UndoToken undo = Await.result(done -> mRepository.deleteGroup(mMar, done));
        waitForGroups("Jan 2025, Apr 2025");
        Await.<Boolean>result(done -> mRepository.undo(undo, done));
        waitForGroups("Jan 2025, Mar 2025, Apr 2025");
    }

    @Test
    public void whenTooFewOfTheChosenAreLeft_theLatestAreCompared() {
        CompareChoice.setGroups(app(), List.of(mJan, mFeb));
        openCompare();
        assertEquals("Jan 2025, Feb 2025", groups());
        Await.<UndoToken>result(done -> mRepository.deleteGroup(mJan, done));
        waitForGroups("Feb 2025, Mar 2025, Apr 2025");
        for (UUID group : List.of(mFeb, mMar)) {
            Await.<UndoToken>result(done -> mRepository.deleteGroup(group, done));
        }
        Screens.waitUntil(() -> mActivity.findViewById(R.id.empty).isShown());
        assertFalse(mActivity.findViewById(R.id.groups).isShown());
    }

    @Test
    public void byDay_isOnlyForMonths() {
        UUID trip = Screens.addGroup("Goa trip");
        CompareChoice.setGroups(app(), List.of(mFeb, mMar));
        CompareChoice.setView(app(), CompareChoice.View.DAYS);
        openCompare();
        assertTrue(isShown(CompareChoice.View.DAYS));
        assertTrue(mActivity.findViewById(R.id.chart).isShown());
        choose("Goa trip");
        Screens.waitUntil(() -> groups().contains("Goa trip"));
        assertFalse(mActivity.findViewById(R.id.view_days).isShown());
        assertTrue(isShown(CompareChoice.View.TOTALS));
        Await.<UndoToken>result(done -> mRepository.deleteGroup(trip, done));
        waitForGroups("Feb 2025, Mar 2025");
        assertTrue("the view that was chosen", isShown(CompareChoice.View.DAYS));
    }

    @Test
    public void day_isChosenByTouch_andStaysAfterARotation() {
        CompareChoice.setGroups(app(), List.of(mFeb, mMar));
        CompareChoice.setView(app(), CompareChoice.View.DAYS);
        openCompare();
        View chart = mActivity.findViewById(R.id.chart);
        assertEquals("Spent in the whole month, Feb 2025: ₹150.00, Mar 2025: ₹400.00", state(chart));
        assertEquals(View.INVISIBLE, mActivity.findViewById(R.id.reset).getVisibility());
        chart.performAccessibilityAction(AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD, null);
        assertEquals(mActivity.getString(R.string.compare_days_until, 30)
            + ", Feb 2025: ₹150.00, Mar 2025: ₹400.00", state(chart));

        touch(chart, chart.getWidth() / 6f);
        TextView title = mActivity.findViewById(R.id.title);
        String chosen = title.getText().toString();
        assertTrue(chosen, chosen.matches("Spent up to day [3-9]"));
        assertEquals(chosen + ", Feb 2025: ₹100.00, Mar 2025: ₹0.00", state(chart));

        mActivity = Screens.recreate();
        Screens.waitUntil(() -> mActivity.findViewById(R.id.title) != null);
        assertEquals(chosen, ((TextView) mActivity.findViewById(R.id.title)).getText().toString());
        tap(R.id.reset);
        assertTrue(state(mActivity.findViewById(R.id.chart)).startsWith("Spent in the whole month"));
    }

    @Test
    public void barOfACategory_opensThoseExpenses_alsoWhenSearchHasOtherFilters() {
        mActivity = Screens.open();
        Ui.openTab(Screens.screen(mActivity), R.id.nav_search, null);
        TextView text = Screens.screen(mActivity).requireView().findViewById(R.id.text);
        text.setText("something else");
        Ui.openTab(Screens.screen(mActivity), R.id.nav_compare, null);
        waitForCompare();
        tap(R.id.view_categories);

        View card = Taps.rowIn(list(), R.id.list, "Food");
        ViewGroup rows = card.findViewById(R.id.rows);
        assertEquals("Food, Mar 2025: ₹400.00", rows.getChildAt(1).getContentDescription().toString());
        assertFalse("nothing to show", rows.getChildAt(2).isClickable());
        Taps.twice(rows.getChildAt(1));
        assertFilter(SearchFilter.ALL.withGroups(List.of(mMar))
            .withCategories(Collections.singleton(FOOD)));

        // Again, now that the search has a filter of its own from Compare.
        Ui.openTab(Screens.screen(mActivity), R.id.nav_compare, null);
        waitForCompare();
        Taps.rowIn(list(), R.id.list, "Not set").findViewById(R.id.heading).performClick();
        assertFilter(SearchFilter.ALL.withGroups(List.of(mFeb, mMar, mApr))
            .withCategories(Collections.singleton(SearchFilter.NOT_SET)));
        Screens.waitUntil(() -> Taps.find(mActivity.findViewById(R.id.result_line), "₹75.00") != null);
    }

    @Test
    public void barOfAGroup_opensItsExpenses() {
        openCompare();
        bar(0).performClick();
        assertFilter(SearchFilter.ALL.withGroups(List.of(mFeb)));
    }

    // Helpers

    private static android.content.Context app() {
        return androidx.test.core.app.ApplicationProvider.getApplicationContext();
    }

    private UUID addMonth(int month) {
        GroupResult result = Await.result(callback ->
            mRepository.addMonthGroup(YearMonth.of(2025, month), callback));
        return result.group.id;
    }

    private void add(UUID group, int month, int day, long amount, UUID category, UUID type) {
        Boolean saved = Await.result(callback -> mRepository.addExpense(new Expense(
            UUID.randomUUID(), group, "Expense", YearMonth.of(2025, month).atDay(day).atTime(12, 0),
            amount, category, type), callback));
        assertTrue(saved);
    }

    private void openCompare() {
        mActivity = Screens.open();
        Ui.openTab(Screens.screen(mActivity), R.id.nav_compare, null);
        waitForCompare();
    }

    private void waitForCompare() {
        Screens.waitUntil(() -> mActivity.findViewById(R.id.groups) != null
            && mActivity.findViewById(R.id.groups).isShown() && list().getChildCount() > 0);
    }

    /** Ticks groups that are not compared yet, and unticks those that are. */
    private void choose(String... names) {
        tap(R.id.groups);
        View sheet = Taps.dialogOf(Screens.screen(mActivity)).requireView();
        for (String name : names) {
            Taps.rowIn(sheet, R.id.choices, name).performClick();
            Screens.settle();
        }
        sheet.findViewById(R.id.done).performClick();
        Screens.settle();
    }

    private void tap(int id) {
        mActivity.findViewById(id).performClick();
        Screens.settle();
    }

    private String groups() {
        return ((TextView) mActivity.findViewById(R.id.groups)).getText().toString();
    }

    private void waitForGroups(String names) {
        Screens.waitUntil(() -> groups().equals(names));
    }

    private boolean isShown(CompareChoice.View view) {
        Screens.settle();
        return ((com.google.android.material.chip.Chip) mActivity.findViewById(view.chip)).isChecked();
    }

    private RecyclerView list() {
        return Screens.screen(mActivity).requireView().findViewById(R.id.list);
    }

    private View bar(int index) {
        return ((ViewGroup) list().getChildAt(0).findViewById(R.id.rows)).getChildAt(index);
    }

    @NonNull
    private static String state(View chart) {
        Screens.settle();
        return String.valueOf(ViewCompat.getStateDescription(chart));
    }

    private static void touch(View view, float x) {
        for (int action : new int[] {MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP}) {
            MotionEvent event = MotionEvent.obtain(0, 0, action, x, view.getHeight() / 2f, 0);
            view.dispatchTouchEvent(event);
            event.recycle();
        }
        Screens.settle();
    }

    private void assertFilter(SearchFilter expected) {
        Screens.settle();
        assertTrue(Screens.screen(mActivity) instanceof SearchFragment);
        assertEquals(expected, new androidx.lifecycle.ViewModelProvider(Screens.screen(mActivity))
            .get(SearchViewModel.class).getFilter());
        assertEquals("", ((TextView) mActivity.findViewById(R.id.text)).getText().toString());
        assertNull(Taps.snackbar(mActivity));
    }
}
