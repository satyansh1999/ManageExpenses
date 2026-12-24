package androidsamples.java.ManageExpenses.ui.insights.cards;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.TextView;

import androidx.core.view.ViewCompat;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModelProvider;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.GraphicsMode;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.UUID;

import androidsamples.java.ManageExpenses.MainActivity;
import androidsamples.java.ManageExpenses.R;
import androidsamples.java.ManageExpenses.data.model.Expense;
import androidsamples.java.ManageExpenses.data.model.RecurringRule;
import androidsamples.java.ManageExpenses.data.repository.ExpenseRepository;
import androidsamples.java.ManageExpenses.data.repository.RecurringResult;
import androidsamples.java.ManageExpenses.data.repository.UndoToken;
import androidsamples.java.ManageExpenses.logic.insights.FixedSpending;
import androidsamples.java.ManageExpenses.logic.insights.InsightsChoice;
import androidsamples.java.ManageExpenses.logic.insights.InsightsData;
import androidsamples.java.ManageExpenses.logic.insights.InsightsLayout;
import androidsamples.java.ManageExpenses.logic.insights.InsightsSection;
import androidsamples.java.ManageExpenses.logic.insights.MonthEstimate;
import androidsamples.java.ManageExpenses.logic.search.SearchFilter;
import androidsamples.java.ManageExpenses.testing.Await;
import androidsamples.java.ManageExpenses.testing.MonthSections;
import androidsamples.java.ManageExpenses.testing.NoWork;
import androidsamples.java.ManageExpenses.testing.Screens;
import androidsamples.java.ManageExpenses.testing.Taps;
import androidsamples.java.ManageExpenses.ui.common.Ui;
import androidsamples.java.ManageExpenses.ui.search.FoundExpensesFragment;
import androidsamples.java.ManageExpenses.ui.search.SearchViewModel;

/** Month-end estimate, Year against year, and Fixed or flexible: texts, taps, and real data. */
@RunWith(AndroidJUnit4.class)
public class MonthSectionsScreenTest {
    @Rule public final Screens screens = new Screens();

    private ExpenseRepository mRepository;
    private UUID mGroup;
    private MainActivity mActivity;
    private View mCard;

    @Before
    public void addExpense() {
        NoWork.start(ApplicationProvider.getApplicationContext()); // a new rule schedules some
        mRepository = ExpenseRepository.getInstance();
        mGroup = Screens.addGroup("Home");
        add(LocalDate.of(2023, 1, 5), 100);
    }

    // Month-end estimate

    @Test
    public void estimate_saysAllItsParts() {
        show(MonthSections.estimateExample(), InsightsSection.ESTIMATE);
        assertEquals("April 2026", text(R.id.month));
        assertEquals("₹38,994.00", text(R.id.total));
        assertEquals("Will probably cost: ₹38,994.00",
            mCard.findViewById(R.id.estimate).getContentDescription().toString());
        assertEquals(4, lines().getChildCount());
        assertLine(0, "Spent until today", "₹26,000.00", true);
        assertLine(1, "Entered for later days", "₹1,500.00", true);
        assertLine(2, "Recurring, still due", "₹1,494.00", false);
        assertLine(3, "At your pace, 20 more days", "₹10,000.00", false);
        assertEquals("Your pace so far: ₹500.00 a day, without recurring expenses and your most "
            + "expensive day.", text(R.id.pace));
        assertFalse(mCard.findViewById(R.id.left_out).isShown());
        assertTrue(mCard.findViewById(R.id.bar).isShown());
    }

    @Test
    public void estimate_opensWhatIsSpentAndEntered() {
        show(MonthSections.estimateExample(), InsightsSection.ESTIMATE);
        lines().getChildAt(0).performClick();
        assertOpened("2026-04-01", "2026-04-10");
        Screens.close();
        show(MonthSections.estimateExample(), InsightsSection.ESTIMATE);
        lines().getChildAt(1).performClick();
        assertOpened("2026-04-11", "2026-04-30");
    }

    @Test
    public void estimate_tooEarly_orLastDay() {
        MonthSections sections = MonthSections.estimateExample();
        sections.today = LocalDate.of(2026, 4, 4);
        sections.addRule(500, "EUR", "2026-04-25");
        show(sections, InsightsSection.ESTIMATE);
        assertFalse(mCard.findViewById(R.id.estimate).isShown());
        assertFalse(mCard.findViewById(R.id.bar).isShown());
        assertEquals(3, lines().getChildCount());
        assertEquals("The estimate starts on " + Ui.formatDayAndMonth(
            mActivity, LocalDate.of(2026, 4, 5).atTime(12, 0)) + ".", text(R.id.pace));
        assertEquals("1 recurring expense is left out: no exchange rate for its currency.",
            text(R.id.left_out));
        Screens.close();
        sections.today = LocalDate.of(2026, 4, 30);
        show(sections, InsightsSection.ESTIMATE);
        assertEquals("₹27,500.00", text(R.id.total));
        assertEquals(1, lines().getChildCount());
        assertFalse(mCard.findViewById(R.id.pace).isShown());
        assertFalse("nothing is due any more", mCard.findViewById(R.id.left_out).isShown());
        Screens.close();
        MonthSections late = new MonthSections();
        late.add("2026-04-28", 100);
        late.today = LocalDate.of(2026, 4, 29);
        show(late, InsightsSection.ESTIMATE);
        assertEquals("Too few days for an estimate this month.", text(R.id.pace));
    }

    /**
     * INS-21 and INS-22 with the real database. The day is in the next year, so that nothing is
     * added yet, whenever the test runs.
     */
    @Test
    public void estimate_followsRulesRatesAndExpensesAtOnce() {
        LocalDate first = LocalDate.of(LocalDate.now().getYear() + 1, 4, 1);
        LocalDate today = first.withDayOfMonth(10);
        LiveData<MonthEstimate> estimate = EstimateCard.load(data(today));
        assertEquals(0, Await.value(estimate).total);

        Await.<Boolean>result(done -> mRepository.saveRate("USD", "84.5", done));
        RecurringRule rule = RecurringRule.create("Web", 1_000, null, null, null, null,
            RecurringRule.Unit.MONTH, 1, first.withDayOfMonth(25), null).withCurrency("USD");
        Await.<RecurringResult>result(done -> mRepository.addRule(rule, done));
        waitFor(estimate, 0, 84_500);
        Await.<Boolean>result(done -> mRepository.saveRate("USD", "90", done));
        waitFor(estimate, 0, 90_000);
        Await.<RecurringResult>result(done -> mRepository.updateRule(rule.edited("Web", 2_000, null,
            null, null, null, RecurringRule.Unit.MONTH, 1, rule.startDate, null), done));
        waitFor(estimate, 0, 180_000);
        Await.<RecurringResult>result(done -> mRepository.setRulePaused(rule.id, true, done));
        waitFor(estimate, 0, 0);

        UUID dentist = add(first.withDayOfMonth(20), 150_000);
        waitFor(estimate, 150_000, 0);
        RecurringRule again = Await.result(done -> mRepository.loadNewRuleFrom(dentist, done));
        Await.<RecurringResult>result(done -> mRepository.addRuleFrom(dentist, again, done));
        Await.value(mRepository.getExpenseItems(mGroup),
            items -> items.stream().anyMatch(item -> item.isRecurring));
        assertEquals("entered, and not also due", 150_000,
            Await.value(estimate, now -> now.entered == 150_000).total);
        Await.<UndoToken>result(done -> mRepository.deleteExpenses(
            Collections.singletonList(dentist), done));
        waitFor(estimate, 0, 0);
    }

    private static void waitFor(LiveData<MonthEstimate> estimate, long entered, long due) {
        Await.value(estimate, now -> now.entered == entered && now.due == due);
    }

    /** All data as the tab has it, on a day of our choice. */
    private InsightsData data(LocalDate today) {
        return mRepository.insightsData(new MutableLiveData<>(new InsightsChoice()),
            new MutableLiveData<>(null), new MutableLiveData<>(today),
            new MutableLiveData<>(InsightsLayout.DEFAULT),
            EnumSet.of(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY));
    }

    // Year against year

    @Test
    public void yearAgo_saysTheTotals_andEachMonth() {
        show(MonthSections.yearAgoExample(), InsightsSection.YEAR_AGO);
        assertLine(0, "Jan 1 – Apr 10, 2026", "₹105,000.00", true);
        assertLine(1, "Jan 1 – Apr 10, 2025", "₹100,000.00", true);
        assertEquals("₹5,000.00 more, +5%", text(R.id.difference));
        assertFalse(mCard.findViewById(R.id.shortened).isShown());
        assertEquals("April counts only until " + Ui.formatDayAndMonth(
            mActivity, LocalDate.of(2026, 4, 10).atTime(12, 0)) + ", in both years.",
            text(R.id.unfinished));
        assertEquals("No data a year before for Nov – Dec 2025.", text(R.id.no_data));
        assertEquals("Jan 1 – Apr 10, 2026: ₹105,000.00, Jan 1 – Apr 10, 2025: ₹100,000.00, "
            + "₹5,000.00 more, +5%", state());

        previousMonth();
        assertEquals("Apr 1 – 10, 2026: ₹12,000.00, Apr 1 – 10, 2025: ₹7,000.00, "
            + "₹5,000.00 more, +71%", state());
        previousMonth();
        assertEquals("March 2026: ₹35,000.00, March 2025: ₹40,000.00, ₹5,000.00 less, -13%",
            state());
        assertLine(0, "March 2026", "₹35,000.00", true);
        previousMonth();
        assertTrue(state().endsWith("The same amount."));
        previousMonth();
        previousMonth();
        assertEquals("December 2025: ₹26,000.00, December 2024: No data", state());
        assertLine(1, "December 2024", "No data", false);
        assertFalse(mCard.findViewById(R.id.difference).isShown());
    }

    @Test
    public void yearAgo_linesOpenTheirDays() {
        show(MonthSections.yearAgoExample(), InsightsSection.YEAR_AGO);
        lines().getChildAt(1).performClick();
        assertOpened("2025-01-01", "2025-04-10");
        Screens.close();
        show(MonthSections.yearAgoExample(), InsightsSection.YEAR_AGO);
        lines().getChildAt(0).performClick();
        assertOpened("2026-01-01", "2026-04-10");
    }

    @Test
    public void yearAgo_theButtonAsksWhichOfTheTwo() {
        show(MonthSections.yearAgoExample(), InsightsSection.YEAR_AGO);
        tapChart(0.8f);
        open();
        assertEquals("March 2026: ₹35,000.00", option(0));
        assertEquals("March 2025: ₹40,000.00", option(1));
        Taps.choose(Screens.screen(mActivity), 1);
        assertOpened("2025-03-01", "2025-03-31");
        Screens.close();
        show(MonthSections.yearAgoExample(), InsightsSection.YEAR_AGO);
        tapChart(0.99f);
        open();
        Taps.choose(Screens.screen(mActivity), 0);
        assertOpened("2026-04-01", "2026-04-10");
        Screens.close();
        show(MonthSections.yearAgoExample(), InsightsSection.YEAR_AGO);
        tapChart(0.1f);
        open();
        assertOpened("2025-11-01", "2025-11-30"); // without a question
    }

    @Test
    public void yearAgo_theButtonIsThere_whileAMonthIsSelected() {
        show(MonthSections.yearAgoExample(), InsightsSection.YEAR_AGO);
        View button = mCard.findViewById(R.id.see_expenses);
        assertFalse(button.isShown());
        tapChart(0.8f);
        assertTrue(button.isShown());
        tapChart(0.8f);
        assertFalse("the lines open all months", button.isShown());
    }

    @Test
    public void yearAgo_questionAndMonth_surviveRotation_andBack() {
        add(LocalDate.of(2023, 12, 3), 70_000);
        add(LocalDate.of(2024, 12, 3), 50_000);
        openTab("year_ago", "2024-11-01", "2025-02-28");
        previousMonth();
        previousMonth();
        previousMonth();
        assertEquals("December 2024: ₹500.00, December 2023: ₹700.00, ₹200.00 less, -29%",
            state());
        open();
        mActivity = Screens.recreate();
        waitForCard(InsightsSection.YEAR_AGO);
        Taps.choose(Screens.screen(mActivity), 1);
        assertOpened("2023-12-01", "2023-12-31");
        mActivity.getOnBackPressedDispatcher().onBackPressed();
        waitForCard(InsightsSection.YEAR_AGO);
        assertTrue(state().startsWith("December 2024: ₹500.00"));
    }

    @Test
    public void yearAgo_questionSurvivesTheEndOfTheProcess() {
        add(LocalDate.of(2024, 12, 3), 50_000);
        openTab("year_ago", "2024-11-01", "2025-02-28");
        tapChart(0.45f);
        open();
        mActivity = Screens.restart();
        waitForCard(InsightsSection.YEAR_AGO);
        Taps.choose(Screens.screen(mActivity), 1);
        assertOpened("2023-12-01", "2023-12-31");
    }

    @Test
    public void yearAgo_tooLittle() {
        MonthSections sections = new MonthSections();
        sections.add("2025-06-01", 100);
        show(sections, InsightsSection.YEAR_AGO);
        assertEquals("No expenses in this time.", text(R.id.nothing));
        assertFalse(chart().isShown());
        Screens.close();
        sections.add("2026-04-01", 100);
        show(sections, InsightsSection.YEAR_AGO);
        assertEquals("Needs expenses from more than a year ago.", text(R.id.nothing));
        Screens.close();
        sections.add("2026-05-03", 100);
        show(sections, InsightsSection.YEAR_AGO, "2026-05-01", "2026-05-31");
        assertEquals("This time has not begun yet.", text(R.id.nothing));
    }

    @Test
    public void yearAgo_saysThatMonthsWereCut() {
        show(MonthSections.yearAgoExample(), InsightsSection.YEAR_AGO, "2023-05-01", "2026-04-30");
        assertEquals("The latest 12 months.", text(R.id.shortened));
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE) // else the texts have no real width
    public void yearAgo_chartStaysInItsPlace_belowTheFinger() {
        RuntimeEnvironment.setFontScale(2);
        show(MonthSections.yearAgoExample(), InsightsSection.YEAR_AGO);
        int top = chart().getTop();
        touch(MotionEvent.ACTION_DOWN, 0.9f);
        for (float x = 0.8f; x > 0.1f; x -= 0.1f) {
            touch(MotionEvent.ACTION_MOVE, x);
            assertEquals(top, chart().getTop());
        }
        touch(MotionEvent.ACTION_UP, 0.1f);
        assertEquals(top, chart().getTop());
        assertEquals("₹5,000.00 more, +5%", text(R.id.difference));
    }

    // Fixed or flexible

    @Test
    public void fixed_saysItsParts_andTheExplanation() {
        showThisYear(MonthSections.fixedExample(), InsightsSection.FIXED);
        assertEquals("Total of 4 months: ₹113,000.00, Fixed · 78%: ₹88,000.00, "
            + "Flexible · 22%: ₹25,000.00", state());
        assertEquals("Total of 4 months", text(R.id.time));
        assertEquals("₹113,000.00", text(R.id.amount));
        assertEquals(mActivity.getString(R.string.insights_fixed_explanation),
            text(R.id.explanation));
        assertTrue(mCard.findViewById(R.id.explanation).isShown());
        assertEquals("Amounts below zero have no share.", text(R.id.note));
        assertFalse(mCard.findViewById(R.id.options).isShown());
        previousMonth();
        assertEquals("April 2026 so far: ₹20,000.00, Fixed · 100%: ₹22,000.00, "
            + "Flexible: -₹2,000.00", state());
    }

    @Test
    public void fixed_followsAPart_butOpensWholeMonths() {
        showThisYear(MonthSections.fixedExample(), InsightsSection.FIXED);
        tapChart(0.6f);
        ViewGroup rows = mCard.findViewById(R.id.rows);
        rows.getChildAt(1).performClick();
        assertEquals("Flexible · March 2026", text(R.id.time));
        assertEquals("₹13,000.00", text(R.id.amount));
        assertEquals("the list cannot leave out the others", "See all expenses", text(R.id.see_expenses));
        assertEquals("See all expenses: March 2026", plain(
            mCard.findViewById(R.id.see_expenses).getContentDescription()));
        open();
        assertOpened("2026-03-01", "2026-03-31");
    }

    @Test
    public void fixed_tooLittle() {
        MonthSections sections = new MonthSections();
        sections.add("2026-04-01", 100);
        showThisYear(sections, InsightsSection.FIXED);
        assertEquals("No recurring expenses in this time. You can set them up in the settings, "
            + "under Organise.", text(R.id.nothing));
        assertFalse(chart().isShown() || mCard.findViewById(R.id.explanation).isShown());
        Screens.close();
        show(sections, InsightsSection.FIXED, "2025-01-01", "2025-01-31");
        assertEquals("No expenses in this time.", text(R.id.nothing));
    }

    /** INS-34 with the real database. */
    @Test
    public void fixed_staysFixed_andCountsTheExpenseThatWasRepeated() {
        LocalDate today = LocalDate.now();
        LiveData<FixedSpending> spending = FixedCard.load(data(today));
        UUID typed = add(today, 7_000);
        Await.value(spending, now -> sum(now.flexible) == 7_000 && !now.hasRecurring);
        RecurringRule rent = RecurringRule.create("Rent", 20_000, null, null, null, null,
            RecurringRule.Unit.MONTH, 1, today, null);
        Await.<RecurringResult>result(done -> mRepository.addRule(rent, done));
        Await.value(spending, now -> sum(now.fixed) == 20_000 && sum(now.flexible) == 7_000);
        Await.<Boolean>result(done -> mRepository.deleteRule(rent.id, done));
        RecurringRule repeated = Await.result(done -> mRepository.loadNewRuleFrom(typed, done));
        Await.<RecurringResult>result(done -> mRepository.addRuleFrom(typed, repeated, done));
        FixedSpending now = Await.value(spending, each -> sum(each.flexible) == 0);
        assertEquals("the rent as well, whose rule is gone", 27_000, sum(now.fixed));
        assertEquals("only the repeated one is left", 1,
            Await.<List<RecurringRule>>value(data(today).rules).size());
    }

    private static long sum(long[] amounts) {
        long sum = 0;
        for (long amount : amounts) sum += amount;
        return sum;
    }

    // The tab

    @Test
    public void hint_isShownInEither_andTheTotalsAreThoseOfTheOpenedList() {
        add(LocalDate.of(2023, 12, 3), 70_000);
        add(LocalDate.of(2024, 12, 3), 50_000);
        openTab("fixed,year_ago,estimate", "2024-11-01", "2025-02-28");
        waitForCard(InsightsSection.YEAR_AGO);
        assertTrue("the first one has no chart, because nothing is recurring",
            mCard.findViewById(R.id.hint).isShown());
        Screens.close();
        openTab("estimate,year_ago,fixed", "2024-11-01", "2025-02-28");
        assertTrue(mActivity.findViewById(R.id.insights_estimate).isShown());
        waitForCard(InsightsSection.YEAR_AGO);
        assertTrue(mCard.findViewById(R.id.hint).isShown());
        assertLine(1, "Nov 1, 2023 – Feb 29, 2024", "₹700.00", true);
        lines().getChildAt(1).performClick(); // INS-8
        Screens.waitUntil(() -> Taps.find(
            Screens.screen(mActivity).requireView(), "₹700.00") != null);
    }

    // Helpers

    private UUID add(LocalDate date, long amount) {
        UUID id = UUID.randomUUID();
        assertTrue(Await.<Boolean>result(done -> mRepository.addExpense(
            new Expense(id, mGroup, "Expense", date.atTime(12, 0), amount), done)));
        return id;
    }

    private void show(MonthSections sections, InsightsSection section) {
        mActivity = MonthSections.openEmptyTab();
        mCard = sections.show(mActivity, section, choice -> {});
    }

    private void showThisYear(MonthSections sections, InsightsSection section) {
        mActivity = MonthSections.openEmptyTab();
        mCard = sections.show(mActivity, section, MonthSections::thisYear);
    }

    private void show(MonthSections sections, InsightsSection section, String from, String until) {
        mActivity = MonthSections.openEmptyTab();
        mCard = sections.show(mActivity, section, MonthSections.dates(from, until));
    }

    /** With the data of the app. The card is that of the first section. */
    private void openTab(String layout, String from, String until) {
        InsightsLayout.parse(layout).save(ApplicationProvider.getApplicationContext());
        new InsightsChoice().with(MonthSections.dates(from, until))
            .save(ApplicationProvider.getApplicationContext());
        mActivity = Screens.open();
        Ui.openTab(Screens.screen(mActivity), R.id.nav_insights, null);
        waitForCard(InsightsLayout.parse(layout).shown().get(0));
    }

    private void waitForCard(InsightsSection section) {
        Screens.waitUntil(() -> mActivity.findViewById(section.viewId) != null
            && mActivity.findViewById(section.viewId).isShown());
        mCard = mActivity.findViewById(section.viewId);
    }

    private String text(int id) {
        return textOf(mCard.findViewById(id));
    }

    private static String textOf(TextView view) {
        return plain(view.getText());
    }

    /** Android puts narrow spaces around the dash between two days. */
    private static String plain(Object text) {
        return String.valueOf(text).replace('\u2009', ' ');
    }

    /** A choice of the open question. */
    private String option(int index) {
        return plain(Taps.options(Screens.screen(mActivity)).getAdapter().getItem(index));
    }

    private ViewGroup lines() {
        return mCard.findViewById(R.id.lines);
    }

    private void assertLine(int index, String name, String amount, boolean opens) {
        View line = lines().getChildAt(index);
        assertEquals(name, textOf(line.findViewById(R.id.name)));
        assertEquals(amount, textOf(line.findViewById(R.id.amount)));
        assertEquals(opens, line.isClickable());
    }

    private View chart() {
        return mCard.findViewById(R.id.chart);
    }

    private String state() {
        Screens.settle();
        return plain(ViewCompat.getStateDescription(chart()));
    }

    /** As with TalkBack. */
    private void previousMonth() {
        chart().performAccessibilityAction(AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD, null);
    }

    private void tapChart(float x) {
        touch(MotionEvent.ACTION_DOWN, x);
        touch(MotionEvent.ACTION_UP, x);
    }

    private void open() {
        mCard.findViewById(R.id.see_expenses).performClick();
    }

    private void touch(int action, float x) {
        MotionEvent event = MotionEvent.obtain(0, 0, action, chart().getWidth() * x,
            chart().getHeight() * 0.6f, 0);
        chart().dispatchTouchEvent(event);
        event.recycle();
        Screens.settle();
    }

    private void assertOpened(String from, String until) {
        Screens.settle();
        assertTrue(Screens.screen(mActivity) instanceof FoundExpensesFragment);
        assertEquals(
            SearchFilter.ALL.withDates(LocalDate.parse(from), LocalDate.parse(until)),
            new ViewModelProvider(Screens.screen(mActivity)).get(SearchViewModel.class)
                .getFilter());
    }
}
