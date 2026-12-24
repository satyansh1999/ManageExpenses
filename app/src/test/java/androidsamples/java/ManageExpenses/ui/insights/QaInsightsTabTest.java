package androidsamples.java.ManageExpenses.ui.insights;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.view.View;
import android.view.ViewGroup;
import android.widget.CompoundButton;
import android.widget.TextView;

import androidx.activity.ComponentDialog;
import androidx.annotation.NonNull;
import androidx.appcompat.widget.Toolbar;
import androidx.core.view.ViewCompat;
import androidx.fragment.app.DialogFragment;
import androidx.fragment.app.Fragment;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

import androidsamples.java.ManageExpenses.MainActivity;
import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.data.database.BuiltInLabels;
import androidsamples.java.ManageExpenses.data.model.Expense;
import androidsamples.java.ManageExpenses.data.model.RecurringRule;
import androidsamples.java.ManageExpenses.data.repository.ExpenseRepository;
import androidsamples.java.ManageExpenses.data.repository.RecurringResult;
import androidsamples.java.ManageExpenses.lock.AppLock;
import androidsamples.java.ManageExpenses.logic.insights.InsightsChoice;
import androidsamples.java.ManageExpenses.logic.insights.InsightsLayout;
import androidsamples.java.ManageExpenses.logic.insights.InsightsSection;
import androidsamples.java.ManageExpenses.testing.Await;
import androidsamples.java.ManageExpenses.testing.FakeSecurityClock;
import androidsamples.java.ManageExpenses.testing.LockTests;
import androidsamples.java.ManageExpenses.testing.NoWork;
import androidsamples.java.ManageExpenses.testing.Screens;
import androidsamples.java.ManageExpenses.testing.Taps;
import androidsamples.java.ManageExpenses.ui.charts.ChartView;
import androidsamples.java.ManageExpenses.ui.charts.MonthChartView;
import androidsamples.java.ManageExpenses.ui.common.Ui;
import androidsamples.java.ManageExpenses.ui.search.FoundExpensesFragment;
import androidsamples.java.ManageExpenses.ui.theme.ThemePrefs;

/**
 * QA of the tab Insights as a whole: all 14 sections together, what each keeps, and what surrounds
 * them. The numbers have their own tests.
 */
@RunWith(AndroidJUnit4.class)
public class QaInsightsTabTest {
    static final String ALL = "currencies,fixed,no_spend,category_weekdays,biggest,changes,shares,"
        + "year_ago,estimate,weekdays,calendar,types,categories,months";
    /** Those that have a time of their own. */
    private static final String WITHOUT_CHIPS = "category_weekdays,changes,estimate,weekdays,calendar";
    private static final YearMonth NOW = YearMonth.now();

    @Rule public final Screens screens = new Screens();

    private UUID mGroup;
    private MainActivity mActivity;

    @Before
    public void addGroup() {
        NoWork.start(ApplicationProvider.getApplicationContext());
        mGroup = Screens.addGroup("Home");
    }

    // Data

    private void add(String title, LocalDate date, long amount, int category, String currency,
                     String rate) {
        Expense expense = new Expense(UUID.randomUUID(), mGroup, title, date.atTime(12, 0), amount,
            category < 0 ? null : BuiltInLabels.CATEGORIES.get(category).id, BuiltInLabels.NEED);
        Expense added = currency == null ? expense : expense.withCurrency(currency, rate, "INR");
        assertTrue(Await.<Boolean>result(
            done -> ExpenseRepository.getInstance().addExpense(added, done)));
    }

    private void add(LocalDate date, long amount, int category) {
        add("Expense", date, amount, category, null, null);
    }

    /** Enough for a number in each section. */
    private void addMuch() {
        for (int month = 0; month < 16; month++) {
            add(NOW.minusMonths(month).atDay(1), 100_00 + month * 1_00, month % 11);
        }
        for (int category = 0; category < 11; category++) {
            add(NOW.minusMonths(1).atDay(2 + category), 2_000_00 - category * 90_00, category);
        }
        add("Refund", NOW.minusMonths(1).atDay(20), -30_00, 2, null, null);
        add("Flight", NOW.minusMonths(2).atDay(10), 300_00, 2, "USD", "84.5");
        RecurringRule rent = RecurringRule.create("Rent", 20_000_00,
            BuiltInLabels.CATEGORIES.get(3).id, BuiltInLabels.NEED, null, mGroup,
            RecurringRule.Unit.MONTH, 1, NOW.minusMonths(3).atDay(1), null);
        Await.<RecurringResult>result(done -> ExpenseRepository.getInstance().addRule(rent, done));
    }

    private void open(String layout, Consumer<InsightsChoice> change) {
        InsightsLayout.parse(layout).save(ApplicationProvider.getApplicationContext());
        new InsightsChoice().with(change).save(ApplicationProvider.getApplicationContext());
        mActivity = Screens.open();
        Ui.openTab(Screens.screen(mActivity), R.id.nav_insights, null);
        waitForTab();
    }

    private void waitForTab() {
        Screens.waitUntil(() -> mActivity.findViewById(R.id.charts) != null
            && (mActivity.findViewById(R.id.charts).isShown()
                || mActivity.findViewById(R.id.none_shown).isShown()));
    }

    /** From a list, or from the editor, which has a window of its own. */
    private void back() {
        Fragment screen = Screens.screen(mActivity);
        if (screen instanceof DialogFragment) {
            ((ComponentDialog) ((DialogFragment) screen).requireDialog())
                .getOnBackPressedDispatcher().onBackPressed();
        } else {
            mActivity.getOnBackPressedDispatcher().onBackPressed();
        }
        Screens.settle();
        waitForTab();
    }

    private View card(InsightsSection section) {
        return mActivity.findViewById(section.viewId);
    }

    private <T extends View> T in(InsightsSection section, int id) {
        return card(section).findViewById(id);
    }

    // Which sections there are

    @Test
    public void eachSectionAlone_hasWhatBelongsToIt() {
        addMuch();
        for (InsightsSection section : InsightsSection.values()) {
            open(section.key, choice -> {
                choice.span = InsightsChoice.Span.DATES; // more than 36 months
                choice.dates = new InsightsChoice.Days(LocalDate.now().minusYears(5), LocalDate.now());
            });
            String name = section.key;
            assertTrue(name, card(section).isShown());
            assertTrue(name, ViewCompat.isAccessibilityHeading(titleOf(card(section))));
            assertEquals(name, section.sharedTime, mActivity.findViewById(R.id.spans).isShown());
            assertEquals(name, section.sharedTime, mActivity.findViewById(R.id.shortened).isShown());
            assertTrue(name, mActivity.findViewById(R.id.insights_note).isShown());
            assertEquals(name, "13 more sections", ((TextView) mActivity.findViewById(
                R.id.more_sections).findViewById(R.id.title)).getText().toString());
            assertEquals(name, section.monthChart ? 1 : 0, hints());
            Screens.close();
        }
    }

    @Test
    public void onlySectionsWithTheirOwnTime_noChips() {
        addMuch();
        open(WITHOUT_CHIPS, choice -> {});
        assertFalse(mActivity.findViewById(R.id.spans).isShown());
        assertEquals("nobody has a chart by month", 0, hints());
        assertEquals("the first card is at the top", 0, topOf(mActivity.findViewById(R.id.charts))
            - topOf(card(InsightsSection.CATEGORY_WEEKDAYS)) + dp(4));
    }

    @Test
    public void allSections_areInTheOrderOfTheUser_withOneHint() {
        addMuch();
        open(ALL, choice -> {});
        int last = -1;
        for (String key : ALL.split(",")) {
            int top = mActivity.findViewById(InsightsSection.of(key).viewId).getTop();
            assertTrue(key, top > last);
            last = top;
        }
        assertEquals(1, hints());
        assertTrue(in(InsightsSection.FIXED, R.id.hint).isShown());
        assertNull(mActivity.findViewById(R.id.more_sections));
    }

    /** UX 1: otherwise nobody would see it after hiding Spending by month. */
    @Test
    public void hint_isThere_ifTheFirstOfTheSectionsHasNoChart() {
        add(LocalDate.now(), 500, 1);
        // Neither anything of a year ago nor recurring expenses, as for most users at first.
        for (String layout : new String[] {"year_ago,months", "fixed,months", "year_ago,fixed,types"}) {
            open(layout, choice -> {});
            assertEquals(layout, 1, hints());
            Screens.close();
        }
    }

    private int hints() {
        int shown = 0;
        for (TextView text : texts(mActivity.findViewById(R.id.column))) {
            if (text.getId() == R.id.hint && text.isShown()) shown++;
        }
        return shown;
    }

    // What each keeps

    /** Several cards have the same ids inside, so the state of one could end up in another. */
    @Test
    public void rotation_andTheEndOfTheProcess_changeNothingInAnySection() {
        addMuch();
        open(ALL, choice -> {
            choice.withoutRecurring = true;
            choice.noSpendWithoutRecurring = false;
            choice.gridWithoutRecurring = true;
            choice.biggestWithoutRecurring = false;
            choice.shares = true;
            choice.combined = false;
            choice.categories = Arrays.asList(
                BuiltInLabels.CATEGORIES.get(1).id, BuiltInLabels.CATEGORIES.get(2).id);
            choice.weekSpan = InsightsChoice.WeekSpan.ALL;
            choice.gridSpan = InsightsChoice.WeekSpan.TWELVE_MONTHS;
        });
        in(InsightsSection.SHARES, R.id.more).performClick();
        choosePlace(InsightsSection.TYPES, 2);
        choosePlace(InsightsSection.YEAR_AGO, 3);
        choosePlace(InsightsSection.FIXED, 4);
        Screens.settle();
        List<String> before = describe();
        assertTrue(before.size() > 100);

        mActivity = Screens.recreate();
        waitForTab();
        assertEquals(before, describe());
        mActivity = Screens.restart();
        waitForTab();
        assertEquals(before, describe());
        in(InsightsSection.SHARES, R.id.total).performClick();
        Screens.settle();
        assertTrue(Screens.screen(mActivity) instanceof FoundExpensesFragment);
        back();
        assertEquals(before, describe());
        Ui.openTab(Screens.screen(mActivity), R.id.nav_search, null);
        Screens.settle();
        Ui.openTab(Screens.screen(mActivity), R.id.nav_insights, null);
        waitForTab();
        assertEquals(before, describe());
    }

    private void choosePlace(InsightsSection section, int place) {
        ((ChartView) in(section, R.id.chart)).choose(place);
    }

    /** Every text on the tab, every switch, and what the charts say. */
    private List<String> describe() {
        Screens.settle();
        List<String> all = new ArrayList<>();
        for (InsightsSection section : InsightsSection.values()) {
            describe(section.key, card(section), all);
        }
        return all;
    }

    private static void describe(String path, View view, List<String> all) {
        if (view.getVisibility() != View.VISIBLE) return;
        if (view instanceof TextView) all.add(path + ": " + ((TextView) view).getText());
        if (view instanceof CompoundButton) all.add(path + " " + ((CompoundButton) view).isChecked());
        if (ViewCompat.getStateDescription(view) != null) {
            all.add(path + " says " + ViewCompat.getStateDescription(view));
        }
        if (view instanceof ViewGroup) {
            for (int i = 0; i < ((ViewGroup) view).getChildCount(); i++) {
                describe(path + "/" + i, ((ViewGroup) view).getChildAt(i), all);
            }
        }
    }

    @Test
    public void switches_ofOneSection_leaveTheOthersAlone() {
        addMuch();
        open(ALL, choice -> {});
        InsightsSection[] sections = {InsightsSection.WEEKDAYS, InsightsSection.BIGGEST,
            InsightsSection.CATEGORY_WEEKDAYS, InsightsSection.NO_SPEND};
        boolean[] on = {false, true, true, true};
        for (int i = 0; i < sections.length; i++) {
            in(sections[i], R.id.without_recurring).performClick();
            on[i] = !on[i];
            Screens.settle();
            mActivity = Screens.recreate();
            waitForTab();
            for (int j = 0; j < sections.length; j++) {
                assertEquals(sections[i] + " then " + sections[j], on[j],
                    ((CompoundButton) in(sections[j], R.id.without_recurring)).isChecked());
            }
        }
    }

    /** With each of the dialogs open, Android closes the app, and the answer still goes to its own. */
    @Test
    public void dialogs_answerTheirOwnSection_alsoAfterTheEndOfTheProcess() {
        addMuch();
        open(ALL, choice -> {});
        in(InsightsSection.WEEKDAYS, R.id.duration).performClick();
        mActivity = Screens.restart();
        Taps.choose(Screens.screen(mActivity), InsightsChoice.WeekSpan.ALL.ordinal());
        assertEquals(InsightsChoice.WeekSpan.ALL, choice().weekSpan);
        assertEquals(InsightsChoice.WeekSpan.THREE_MONTHS, choice().gridSpan);

        in(InsightsSection.CATEGORY_WEEKDAYS, R.id.duration).performClick();
        mActivity = Screens.restart();
        Taps.choose(Screens.screen(mActivity), InsightsChoice.WeekSpan.FOUR_WEEKS.ordinal());
        assertEquals(InsightsChoice.WeekSpan.ALL, choice().weekSpan);
        assertEquals(InsightsChoice.WeekSpan.FOUR_WEEKS, choice().gridSpan);
        assertEquals(InsightsChoice.Span.SIX_MONTHS, choice().span);

        // Dates: the calendar of one section must not set those of another, nor the chips.
        Taps.choose(Screens.screen(mActivity),
            in(InsightsSection.CATEGORY_WEEKDAYS, R.id.duration),
            InsightsChoice.WeekSpan.DATES.ordinal());
        assertNotNull(Taps.dialogOf(Screens.screen(mActivity)));
        assertEquals("until there are dates", InsightsChoice.WeekSpan.FOUR_WEEKS, choice().gridSpan);
        mActivity = Screens.restart();
        pickToday();
        assertEquals(InsightsChoice.WeekSpan.DATES, choice().gridSpan);
        assertNotNull(choice().gridDates);
        assertNull(choice().weekDates);
        assertNull(choice().dates);

        mActivity.findViewById(R.id.span_dates).performClick();
        mActivity = Screens.restart();
        pickToday();
        assertEquals(InsightsChoice.Span.DATES, choice().span);
        assertNull(choice().weekDates);
        assertEquals(InsightsChoice.WeekSpan.ALL, choice().weekSpan);
    }

    private void pickToday() {
        com.google.android.material.datepicker.MaterialDatePicker<?> calendar =
            (com.google.android.material.datepicker.MaterialDatePicker<?>)
                Taps.dialogOf(Screens.screen(mActivity));
        com.google.android.material.datepicker.DateSelector<androidx.core.util.Pair<Long, Long>>
            selector = org.robolectric.util.ReflectionHelpers.callInstanceMethod(
                calendar, "getDateSelector");
        long today = LocalDate.now().atStartOfDay(java.time.ZoneOffset.UTC).toInstant()
            .toEpochMilli();
        selector.setSelection(new androidx.core.util.Pair<>(today - 20 * 86_400_000L, today));
        Taps.confirmDate(Screens.screen(mActivity));
        Screens.settle();
    }

    private static InsightsChoice choice() {
        return InsightsChoice.load(ApplicationProvider.getApplicationContext());
    }

    // The place in the tab

    @Test
    public void afterAList_theTabIsWhereItWas_fromEverySection() {
        addMuch();
        open(ALL, choice -> {});
        for (InsightsSection section : InsightsSection.values()) {
            MonthChartView chart = section == InsightsSection.YEAR_AGO ? null // its lines open too
                : card(section).findViewById(R.id.chart);
            if (chart != null) chart.choose(1);
            View tapped = chart != null ? in(section, R.id.see_expenses) : firstThatOpens(card(section));
            if (tapped == null) continue; // No-spend days and Days of the week open nothing
            View tab = mActivity.findViewById(R.id.charts);
            tab.scrollTo(0, card(section).getTop() + 7);
            Screens.settle();
            int place = tab.getScrollY();
            tapped.performClick();
            Screens.settle();
            assertNotEquals(section.key, InsightsFragment.class,
                Screens.screen(mActivity).getClass());
            back();
            Screens.settle();
            assertEquals(section.key, place, mActivity.findViewById(R.id.charts).getScrollY());
        }
    }

    /** A line or row, not a chart, whose tap can ask, nor a chip or a button. */
    private View firstThatOpens(View view) {
        if (view.getVisibility() != View.VISIBLE) return null;
        if (view.isClickable() && view instanceof ViewGroup
            && !(view instanceof com.google.android.material.card.MaterialCardView)) return view;
        if (!(view instanceof ViewGroup)) return null;
        for (int i = 0; i < ((ViewGroup) view).getChildCount(); i++) {
            View found = firstThatOpens(((ViewGroup) view).getChildAt(i));
            if (found != null) return found;
        }
        return null;
    }

    // Quick double taps

    @Test
    public void doubleTaps_openOnlyOneThing() {
        addMuch();
        open(ALL, choice -> {});
        int count = clickable().size();
        assertTrue("" + count, count > 50);
        for (int i = 0; i < count; i++) {
            View view = clickable().get(i);
            if (view instanceof CompoundButton && view.getId() != R.id.duration
                && view.getId() != R.id.choose && view.getId() != R.id.span_dates) continue;
            if (view.getId() == R.id.more || view.getId() == R.id.previous
                || view.getId() == R.id.next) continue;
            String name = i + " " + view;
            Taps.twice(view);
            Fragment screen = Screens.screen(mActivity);
            if (screen instanceof InsightsFragment) {
                if (!Taps.hasDialog(screen)) continue;
                assertEquals(name, 1, screen.getChildFragmentManager().getFragments().size());
                Taps.dialogOf(screen).dismiss();
                Screens.settle();
                assertFalse(name, Taps.hasDialog(screen));
            } else {
                back();
            }
            assertTrue(name, Screens.screen(mActivity) instanceof InsightsFragment);
        }
    }

    private List<View> clickable() {
        List<View> all = new ArrayList<>();
        addClickable(mActivity.findViewById(R.id.column), all);
        return all;
    }

    private static void addClickable(View view, List<View> all) {
        if (view.getVisibility() != View.VISIBLE) return;
        if (view.isClickable() && view.isEnabled()
            && !(view instanceof com.google.android.material.card.MaterialCardView)) all.add(view);
        if (!(view instanceof ViewGroup)) return;
        for (int i = 0; i < ((ViewGroup) view).getChildCount(); i++) {
            addClickable(((ViewGroup) view).getChildAt(i), all);
        }
    }

    // The app lock (INS-12)

    @Test
    public void lock_hidesTheTab_itsDialogs_andCustomise() {
        LockTests.startProcess(new FakeSecurityClock());
        try {
            addMuch();
            open(ALL, choice -> {});
            LockTests.turnOn();
            assertTrue(LockTests.isSecure(mActivity.getWindow()));
            View tab = mActivity.findViewById(R.id.charts);
            tab.scrollTo(0, card(InsightsSection.SHARES).getTop());
            Screens.settle();
            int place = tab.getScrollY();
            MonthChartView chart = in(InsightsSection.YEAR_AGO, R.id.chart);
            if (chart.selected() == 0) chart.performClick(); // the last month
            in(InsightsSection.YEAR_AGO, R.id.see_expenses).performClick(); // its choices have amounts
            android.app.Dialog question =
                Taps.dialogOf(Screens.screen(mActivity)).requireDialog();
            assertTrue(LockTests.isSecure(question.getWindow()));
            AppLock.lockNow();
            Screens.settle();
            assertFalse(tab.isShown());
            LockTests.assertCovered(question);
            AppLock.unlock();
            Screens.settle();
            assertTrue(tab.isShown());
            LockTests.assertUncovered(question);
            assertEquals(place, tab.getScrollY());
            Taps.dialogOf(Screens.screen(mActivity)).dismiss();
            Screens.settle();

            // Android has closed the app meanwhile, so it starts with the lock screen.
            AppLock.lockNow();
            mActivity = Screens.restart();
            Screens.settle();
            assertTrue(LockTests.isCovered(mActivity));
            assertFalse(mActivity.findViewById(R.id.charts).isShown());
            AppLock.unlock();
            waitForTab();
            assertEquals(place, mActivity.findViewById(R.id.charts).getScrollY());

            ((Toolbar) mActivity.findViewById(R.id.toolbar)).getMenu()
                .performIdentifierAction(R.id.customise, 0);
            Screens.settle();
            View list = mActivity.findViewById(R.id.list);
            assertTrue(list.isShown());
            AppLock.lockNow();
            assertFalse(list.isShown());
            AppLock.unlock();
            assertTrue(list.isShown());
        } finally {
            Screens.close();
            LockTests.startProcess(new FakeSecurityClock());
        }
    }

    // The update from 10.0.0

    /** What InsightsChoice.save of 10.0.0 has written, with nothing as at first. */
    @Test
    public void settingsOf10_areTheSameAfterTheUpdate_andAfterTheNextChange() {
        addMuch();
        String category = BuiltInLabels.CATEGORIES.get(2).id.toString();
        android.content.SharedPreferences settings = ApplicationProvider.getApplicationContext()
            .getSharedPreferences(ThemePrefs.FILE, android.content.Context.MODE_PRIVATE);
        LocalDate from = NOW.minusMonths(2).atDay(1);
        LocalDate until = NOW.atDay(1);
        settings.edit().putString("insights_span", "dates")
            .putString("insights_categories", category).putBoolean("insights_combined", true)
            .putBoolean("insights_shares", true).putString("insights_week_span", "4_weeks")
            .putBoolean("insights_without_recurring", true)
            .putString("insights_from", from.toString())
            .putString("insights_until", until.toString()).commit();
        mActivity = Screens.open();
        Ui.openTab(Screens.screen(mActivity), R.id.nav_insights, null);
        waitForTab();
        assertEquals(Ui.formatDateRange(mActivity, from, until),
            ((TextView) mActivity.findViewById(R.id.span_dates)).getText().toString());
        assertEquals("its last month is cut", Ui.formatDateRange(mActivity, from, until),
            ((TextView) in(InsightsSection.MONTHS, R.id.time)).getText().toString());
        assertEquals(BuiltInLabels.CATEGORIES.get(2).name,
            ((TextView) in(InsightsSection.CATEGORIES, R.id.choose)).getText().toString());
        assertTrue(((CompoundButton) in(InsightsSection.TYPES, R.id.second_way)).isChecked());
        assertEquals("Last 4 weeks",
            ((TextView) in(InsightsSection.WEEKDAYS, R.id.duration)).getText().toString());
        assertTrue(((CompoundButton) in(InsightsSection.WEEKDAYS, R.id.without_recurring))
            .isChecked());
        assertFalse("nothing is stored by looking", settings.contains("insights_sections"));
        assertFalse(settings.contains("insights_grid_span"));
        in(InsightsSection.TYPES, R.id.first_way).performClick();
        Screens.settle();
        InsightsChoice after = choice();
        assertFalse(after.shares);
        assertTrue(after.combined && after.withoutRecurring);
        assertEquals(new InsightsChoice.Days(from, until), after.dates);
        assertEquals(Collections.singletonList(UUID.fromString(category)), after.categories);
    }

    // Helpers

    private static View titleOf(View card) {
        return texts(card).get(0);
    }

    private int dp(int dp) {
        return Math.round(dp * mActivity.getResources().getDisplayMetrics().density);
    }

    private static int topOf(View view) {
        int[] place = new int[2];
        view.getLocationInWindow(place);
        return place[1];
    }

    @NonNull
    private static List<TextView> texts(View view) {
        List<TextView> all = new ArrayList<>();
        if (view instanceof TextView) all.add((TextView) view);
        if (view instanceof ViewGroup) {
            for (int i = 0; i < ((ViewGroup) view).getChildCount(); i++) {
                all.addAll(texts(((ViewGroup) view).getChildAt(i)));
            }
        }
        return all;
    }
}
