package io.github.satyanshs.kakei.ui.compare;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.view.ViewCompat;
import androidx.recyclerview.widget.RecyclerView;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.google.android.material.chip.Chip;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

import io.github.satyanshs.kakei.MainActivity;
import io.github.satyanshs.kakei.R;
import io.github.satyanshs.kakei.data.database.BuiltInLabels;
import io.github.satyanshs.kakei.data.model.Expense;
import io.github.satyanshs.kakei.data.model.Tag;
import io.github.satyanshs.kakei.data.repository.ExpenseRepository;
import io.github.satyanshs.kakei.data.repository.GroupResult;
import io.github.satyanshs.kakei.data.repository.UndoToken;
import io.github.satyanshs.kakei.logic.insights.CompareChoice;
import io.github.satyanshs.kakei.logic.search.SearchFilter;
import io.github.satyanshs.kakei.logic.tags.TagInput;
import io.github.satyanshs.kakei.logic.time.Months;
import io.github.satyanshs.kakei.testing.Await;
import io.github.satyanshs.kakei.testing.Finger;
import io.github.satyanshs.kakei.testing.Screens;
import io.github.satyanshs.kakei.testing.Taps;
import io.github.satyanshs.kakei.ui.charts.DayChartView;
import io.github.satyanshs.kakei.ui.common.Ui;
import io.github.satyanshs.kakei.ui.motion.Entrance;
import io.github.satyanshs.kakei.ui.search.FoundExpensesFragment;
import io.github.satyanshs.kakei.ui.search.SearchViewModel;

/** The tab Compare: which groups, the four views, and the way from a bar to its expenses. */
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
        assertEquals(mActivity.getString(R.string.compare_months_in_a_row,
            Ui.formatMonthRange(mActivity, YearMonth.of(2025, 2), YearMonth.of(2025, 4)),
            "3 months"), box());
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
    public void byDay_canBeFiltered_andTheOtherViewsStillCountAll() {
        Tag trip = new Tag(UUID.randomUUID(), "Trip");
        Await.<Boolean>result(done -> mRepository.addExpense(new Expense(UUID.randomUUID(), mFeb, "x",
            LocalDate.of(2025, 2, 25).atTime(9, 0), 700, null, null), Collections.emptyList(),
            List.of(TagInput.named(trip.name)), done));
        CompareChoice.setGroups(app(), List.of(mFeb, mMar));
        CompareChoice.setView(app(), CompareChoice.View.DAYS);
        openCompare();
        for (int chip : new int[] {R.id.filter_date, R.id.filter_amount, R.id.filter_group}) {
            assertFalse(mActivity.findViewById(chip).isShown());
        }
        assertNotNull("in the card", list().findViewById(R.id.filter_category));
        Taps.filter(mActivity, R.id.filter_category);
        Taps.pick(Screens.screen(mActivity), "Food");
        closePicker();
        waitForState("Spent in the whole month, Feb 2025: ₹100.00, Mar 2025: ₹400.00");
        Chip food = mActivity.findViewById(R.id.filter_category);
        assertEquals("can be seen on the chip",
            food.getCurrentTextColor(), food.getCloseIconTint().getDefaultColor());
        mActivity = Screens.restart();
        waitForState("Spent in the whole month, Feb 2025: ₹100.00, Mar 2025: ₹400.00");
        Taps.filter(mActivity, R.id.filter_type);
        Taps.pick(Screens.screen(mActivity), "Savings/Investment");
        closePicker();
        Screens.waitUntil(() -> Taps.find(list(),
            "No expenses with these filters in the compared months.") != null);
        tap(R.id.view_totals);
        assertNull("only in the card by day", list().findViewById(R.id.filter_category));
        assertEquals("Feb 2025: ₹157.00", bar(0).getContentDescription().toString());
        tap(R.id.view_days);
        mActivity.findViewById(R.id.filter_clear).performClick();
        waitForState("Spent in the whole month, Feb 2025: ₹157.00, Mar 2025: ₹400.00");
        Taps.filter(mActivity, R.id.filter_tag);
        Taps.pick(Screens.screen(mActivity), "Trip");
        closePicker();
        waitForState("Spent in the whole month, Feb 2025: ₹7.00, Mar 2025: ₹0.00");
    }

    private void closePicker() {
        Taps.dialogOf(Screens.screen(mActivity)).requireView().findViewById(R.id.done).performClick();
        Screens.waitUntil(() -> !Taps.hasDialog(Screens.screen(mActivity)));
    }

    private void waitForState(String state) {
        Screens.waitUntil(() -> {
            View chart = mActivity.findViewById(R.id.chart);
            return chart != null && chart.isShown() && state.equals(state(chart));
        });
    }

    @Test
    public void day_aSecondTapClearsIt_andAFingerAcrossOnlyReads() {
        CompareChoice.setGroups(app(), List.of(mFeb, mMar));
        CompareChoice.setView(app(), CompareChoice.View.DAYS);
        openCompare();
        DayChartView chart = mActivity.findViewById(R.id.chart);
        touch(chart, chart.getWidth() / 2f);
        int day = chart.selected();
        String chosen = state(chart);
        assertTrue(chosen, chosen.startsWith("Spent up to day " + day + ", "));

        float width = chart.getWidth() / chart.getResources().getDisplayMetrics().density;
        Finger finger = Finger.on((View) chart.getParent(), chart).move(-width / 4, 0, 160);
        String read = state(chart);
        assertTrue(read, chart.mPlace < day && read.startsWith("Spent up to day " + chart.mPlace));
        assertEquals("not chosen", day, chart.selected());
        finger.lift();
        assertEquals("back when the finger goes up", chosen, state(chart));

        touch(chart, chart.getWidth() / 2f);
        assertTrue(state(chart).startsWith("Spent in the whole month"));
    }

    @Test
    public void days_growOnce_andMoveWithTheNumbers() {
        Entrance.forgetAll();
        CompareChoice.setGroups(app(), List.of(mFeb, mMar));
        CompareChoice.setView(app(), CompareChoice.View.DAYS);
        mActivity = Screens.open();
        Screens.watchFrames();
        Ui.openTab(Screens.screen(mActivity), R.id.nav_compare, null);
        waitUntilMoves();
        Screens.pass(1_000);
        DayChartView chart = mActivity.findViewById(R.id.chart);
        assertFalse(chart.isMoving());

        add(mFeb, 2, 4, 90_000, FOOD, null);
        waitUntilMoves();
        assertSame("the same view, else nothing could move", chart, mActivity.findViewById(R.id.chart));
        assertTrue("the text is there at once", state(chart).contains("Feb 2025: ₹1,050.00"));
        Screens.pass(1_000);

        tap(R.id.view_totals);
        Screens.pass(1_000);
        tap(R.id.view_days);
        Screens.pass(100);
        assertFalse("not again", mActivity.<DayChartView>findViewById(R.id.chart).isMoving());
    }

    private void waitUntilMoves() {
        Screens.waitUntil(() -> {
            Screens.pass(16);
            DayChartView chart = mActivity.findViewById(R.id.chart);
            return chart != null && chart.isMoving();
        });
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
        rows.getChildAt(1).performClick();
        Screens.settle();
        assertTrue(rows.getChildAt(1).isSelected());
        View button = card.findViewById(R.id.see_expenses);
        assertEquals("See expenses: Food, Mar 2025", button.getContentDescription().toString());
        Taps.twice(button);
        assertFilter(SearchFilter.ALL.withGroups(List.of(mMar))
            .withCategories(Collections.singleton(FOOD)));

        mActivity.getOnBackPressedDispatcher().onBackPressed();
        waitForCompare();
        assertTrue(isShown(CompareChoice.View.CATEGORIES));
        Taps.rowIn(list(), R.id.list, "Not set").findViewById(R.id.heading).performClick();
        assertFilter(SearchFilter.ALL.withGroups(List.of(mFeb, mMar, mApr))
            .withCategories(Collections.singleton(SearchFilter.NOT_SET)));
        Screens.waitUntil(() -> Taps.find(mActivity.findViewById(R.id.result_line), "₹75.00") != null);
    }

    @Test
    public void barOfAGroup_opensItsExpenses() {
        openCompare();
        View button = list().getChildAt(0).findViewById(R.id.see_expenses);
        assertFalse(button.isShown());
        bar(0).performClick();
        bar(1).performClick();
        bar(0).performClick();
        assertTrue(bar(0).isSelected());
        assertFalse(bar(1).isSelected());
        button.performClick();
        assertFilter(SearchFilter.ALL.withGroups(List.of(mFeb)));

        mActivity.getOnBackPressedDispatcher().onBackPressed();
        waitForCompare();
        assertTrue("still chosen", bar(0).isSelected());
        bar(0).performClick();
        Screens.settle();
        assertFalse(bar(0).isSelected());
        assertFalse(list().getChildAt(0).findViewById(R.id.see_expenses).isShown());
    }

    @Test
    public void chosenBar_staysWithItsGroup() {
        openCompare();
        View mar = bar(1);
        mar.performClick();
        choose("Jan 2025");
        waitForGroups("Jan 2025, Feb 2025, Mar 2025, Apr 2025");
        assertSame("its row has moved", mar, bar(2));
        assertTrue(mar.isSelected());
        assertFalse(bar(1).isSelected());
        mActivity = Screens.restart();
        waitForCompare();
        assertTrue(bar(2).isSelected());
        View button = list().getChildAt(0).findViewById(R.id.see_expenses);
        assertEquals("See expenses: Mar 2025", button.getContentDescription().toString());
        choose("Mar 2025");
        waitForGroups("Jan 2025, Feb 2025, Apr 2025");
        assertFalse(button.isShown());
        for (int i = 0; i < 3; i++) {
            assertFalse(bar(i).isSelected());
            assertEquals(1, bar(i).findViewById(R.id.bar).getAlpha(), 0);
        }
    }

    // Choices that follow the calendar

    @Test
    public void latestMonths_moveOn_whenThereIsANewOne() {
        openCompare();
        assertEquals(List.of("Latest 3 months*", "Latest 6 months"), shortcuts());
        shortcut(R.string.compare_latest_6).performClick();
        waitForGroups("Jan 2025, Feb 2025, Mar 2025, Apr 2025");
        assertFalse("closed at once", Taps.hasDialog(Screens.screen(mActivity)));
        addMonth(5);
        waitForGroups("Jan 2025, Feb 2025, Mar 2025, Apr 2025, May 2025");
        Screens.close();
        openCompare();
        assertEquals("Jan 2025, Feb 2025, Mar 2025, Apr 2025, May 2025", groups());
        assertEquals(List.of("Latest 3 months", "Latest 6 months*"), shortcuts());
    }

    @Test
    public void groupsPickedByHand_stay_andTheRuleOnlyIfNothingIsChanged() {
        openCompare();
        tap(R.id.groups);
        Taps.dialogOf(Screens.screen(mActivity)).requireView().findViewById(R.id.done).performClick();
        Screens.settle();
        assertEquals("nothing was changed", CompareChoice.Rule.LATEST_3, CompareChoice.rule(app()));
        choose("Jan 2025");
        waitForGroups("Jan 2025, Feb 2025, Mar 2025, Apr 2025");
        assertNull(CompareChoice.rule(app()));
        addMonth(5);
        Screens.settle();
        assertEquals("Jan 2025, Feb 2025, Mar 2025, Apr 2025", groups());
        assertEquals(List.of("Latest 3 months", "Latest 6 months"), shortcuts());
    }

    @Test
    public void shortcut_isNoLongerChecked_onceAGroupIsTicked() {
        openCompare();
        tap(R.id.groups);
        View sheet = Taps.dialogOf(Screens.screen(mActivity)).requireView();
        assertTrue(((Chip) shortcut(R.string.compare_latest_3)).isChecked());
        Taps.rowIn(sheet, R.id.choices, "Jan 2025").performClick();
        Screens.settle();
        assertFalse(((Chip) shortcut(R.string.compare_latest_3)).isChecked());
        mActivity = Screens.recreate();
        assertFalse(((Chip) shortcut(R.string.compare_latest_3)).isChecked());
        Taps.twice(shortcut(R.string.compare_latest_3));
        waitForGroups("Feb 2025, Mar 2025, Apr 2025");
    }

    @Test
    public void thisMonthAndAYearAgo_isOfferedWhenBothExist() {
        YearMonth now = YearMonth.now();
        openCompare();
        assertEquals(List.of("Latest 3 months*", "Latest 6 months"), shortcuts());
        ((androidx.fragment.app.DialogFragment) Taps.dialogOf(Screens.screen(mActivity))).dismiss();
        for (YearMonth month : new YearMonth[] {now, now.minusYears(1)}) {
            Await.<GroupResult>result(done -> mRepository.addMonthGroup(month, done));
        }
        Screens.waitUntil(() -> groups().contains(Months.format(now)));
        shortcut(R.string.compare_year_ago).performClick();
        String both = Months.format(now.minusYears(1)) + ", " + Months.format(now);
        waitForGroups(both);
        assertEquals("not in a row", both, box());
    }

    @Test
    public void manyOtherGroups_sayHowManyTheyAre() {
        List<UUID> chosen = new java.util.ArrayList<>(List.of(mJan, mMar, mApr));
        CompareChoice.setGroups(app(), chosen);
        openCompare();
        assertEquals("Jan 2025, Mar 2025, Apr 2025", box());
        choose("Feb 2025", "Jan 2025");
        waitForGroups("Feb 2025, Mar 2025, Apr 2025");
        chosen.add(Screens.addGroup("Goa trip"));
        Screens.close();
        CompareChoice.setGroups(app(), chosen);
        openCompare();
        assertEquals(app().getResources().getQuantityString(
            R.plurals.compare_many_groups, 4, 4, groups()), box());
    }

    /** The chips in the picker, which this opens. The chosen one has a star. */
    private List<String> shortcuts() {
        tap(R.id.groups);
        Taps.rowIn(Taps.dialogOf(Screens.screen(mActivity)).requireView(), R.id.choices, "Apr 2025");
        ViewGroup chips = Taps.dialogOf(Screens.screen(mActivity)).requireView()
            .findViewById(R.id.shortcuts);
        List<String> names = new java.util.ArrayList<>();
        for (int i = 0; i < chips.getChildCount(); i++) {
            Chip chip = (Chip) chips.getChildAt(i);
            names.add(chip.getText() + (chip.isChecked() ? "*" : ""));
        }
        return names;
    }

    /** A chip in the picker, which this opens if necessary. */
    private View shortcut(int name) {
        if (!Taps.hasDialog(Screens.screen(mActivity))) tap(R.id.groups);
        View[] found = new View[1];
        Screens.waitUntil(() -> (found[0] = Taps.find(Taps.dialogOf(Screens.screen(mActivity))
            .requireView(), mActivity.getString(name))) != null);
        return found[0];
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

    /** The names of all compared groups, as TalkBack reads them. */
    private String groups() {
        return mActivity.findViewById(R.id.groups).getContentDescription().toString()
            .replaceFirst("^" + mActivity.getString(R.string.compare_groups_button, ""), "");
    }

    /** What can be seen in the box that opens the picker. */
    private String box() {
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
        assertTrue(Screens.screen(mActivity) instanceof FoundExpensesFragment);
        assertEquals(expected, new androidx.lifecycle.ViewModelProvider(Screens.screen(mActivity))
            .get(SearchViewModel.class).getFilter());
        assertFalse(mActivity.findViewById(R.id.text).isShown());
        assertNull(Taps.snackbar(mActivity));
    }
}
